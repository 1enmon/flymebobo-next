package com.chenan.flymebobo;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Random;
import java.util.HashMap;
import java.util.Map;
import java.util.Comparator;
import java.util.List;

/**
 * flymebobo 2.0 — 气泡窗口 (BubbleWindow).
 *
 * Owns the overlay window and the free-layout dock. Capsules and the
 * pile are positioned by coordinates in the dock (no vertical
 * LinearLayout), so the pile and a pinned capsule can share a row.
 *
 * Capsule stack rule (user 2026-11-18 "不同胶囊根据时间向下排列"):
 * different capsules are arranged DOWNWARD by time — newest at the
 * top, older ones below, in notification-time order. A new capsule
 * never sinks the ones already out; it takes its time-ordered slot.
 *
 * Fresh code for 2.0 (not copied from 1.x).
 */
public class BubbleWindow {
    private static final BubbleWindow INSTANCE = new BubbleWindow();

    // v176 (method 1): true once the NotifCollection hook installed
    // successfully in SystemUI. While true, the ACTION_NOTIFY
    // broadcast path is a fallback only — XposedEntry drops its
    // deliveries so a notification popped by the hook is not popped
    // again by the broadcast. False (hook missing on this ROM) means
    // the broadcast path is the live one.
    private static volatile boolean notifCollectionHookActive = false;

    public static void setNotifCollectionHookActive(boolean active) {
        notifCollectionHookActive = active;
    }

    /** v194: true when any active or docked group already holds
     * this notification key. Used by XposedEntry to drop a
     * broadcast delivery the hook already popped, so restoring
     * the broadcast fallback (v190) cannot double-pop. The KEY
     * is the same on both paths even when their title/text
     * parsing differs, so a key check is reliable where the
     * content fingerprints are not. */
    public boolean hasNotificationKey(String key) {
        if (key == null) {
            return false;
        }
        for (NotifData d : lightStack) {
            if (d != null && key.equals(d.key)) {
                return true;
            }
        }
        for (NotifData d : recallStack) {
            if (d != null && key.equals(d.key)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isNotifCollectionHookActive() {
        return notifCollectionHookActive;
    }


    private Context app;
    // v647: 手动识别悬浮卡 / 提示药丸 / 输入小窗。
    private View manualOverlay;
    private View manualInputOverlay;
    private android.widget.TextView manualPill;
    private NotifData manualPending;
    private int manualPillSeq;
    private View scanOverlay;
    private volatile boolean scanRunning;
    private int scanSeq;
    // v728: 本轮识屏探针的来源（tile / aibar），日志区分用。
    private volatile String ocrSrc = "";
    // v758: 上一次已送 AI 的 OCR 全文哈希
    // （SHA-256）——同屏重复识别去重用。
    private volatile String lastOcrHash = "";
    // v790: Pick 本地落卡后的 AI 复核待办（单槽，
    // 后点覆盖先点）：复核结果回来按 fp/id 找已
    // 落的那张卡补空字段。
    private volatile String pickReviewFp = null;
    private volatile String pickReviewId = null;
    private volatile String pickReviewKind = null;
    private WindowManager wm;
    // v476: 充电全屏动画——插充电器播一次，从右上角（电池位置）
    // 向对角线拓展至全屏。窗口全屏、FLAG_NOT_TOUCHABLE（不挡
    // 点击，点直接穿透到下面），播完就撤。
    private android.view.View chargingRoot;
    private ChargingAnimView chargingView;
    private WindowManager.LayoutParams chargingParams;
    private boolean chargingWindowAdded;
    private boolean chargingAnimPlaying;
    // v478: 反方向的钟——音乐跑马灯。放音乐时屏幕边缘一圈 LED
    // 灯珠（MusicLedView），窗口全屏、FLAG_NOT_TOUCHABLE，不挡点击。
    // 开关（musicLed）+ 播放状态双控：开关开着且正在放音乐才亮，
    // 音乐一停就灭。
    private MusicLedView musicLedView;
    private WindowManager.LayoutParams musicLedParams;
    private boolean musicLedWindowAdded;
    private boolean musicLedPlaying;
    private final Handler handler = new Handler(Looper.getMainLooper());
    // Scene guard (user 2026-11-23): landscape game / video scene —
    // bubbles hidden while it lasts, notifications queued and
    // flushed on exit. See ImmersiveSceneGuard.
    private ImmersiveSceneGuard sceneGuard;
    private boolean sceneSuppressed;
    private final java.util.ArrayDeque<NotifData> suppressedQueue =
            new java.util.ArrayDeque<>();
    // v555: 连发突破计数（安静规则三件套之一）——同一发送者
    // （pkg + 会话标题）在 5 分钟滚动窗内的到达记录，按通知
    // key 去重（同一条通知双投递只算一次）。窗内第 3 条起，
    // 场景/静默闸门本要排队时改为突破直弹。记录在每次
    // onNotification 到达时更新（含已弹的也算，见
    // recordBurstHit）；过期条目随每次记录顺手清，发送者表
    // 上限 64 个、空表即删，不留泄漏。
    private static final long BURST_WINDOW_MS = 5 * 60 * 1000L;
    private static final int BURST_THRESHOLD = 3;
    private static final class BurstHit {
        final String notifKey;
        final long at;

        BurstHit(String notifKey, long at) {
            this.notifKey = notifKey;
            this.at = at;
        }
    }
    private final java.util.HashMap<String,
            java.util.ArrayDeque<BurstHit>> burstHits =
            new java.util.HashMap<>();
    // v539: 边缘回看胶囊（wei 2026-11-26 审预览拍板）。普通气泡
    // 被手动左滑消散时，快照进回看栈（头=最近，最多 5 条）；
    // 栈非空时屏幕左边缘出竖向小把手（↩ + 橙色角标 +「回看」
    // 竖字），点它逐个经 onNotification 原样重弹（照样过场景/
    // 静默的门）。把手停留时长无人点 → 清栈淡出（v543 起可调：
    // FeatureFlags.recallTtlMin 分钟，默认 3）。重弹的快照
    // 打 recalled 标记，再划掉不入栈。开关 recallCapsule 默认
    // 关（主动开关）：关着不入栈、不出把手；开→关立即清栈。
    private final java.util.ArrayDeque<NotifData> recallStack =
            new java.util.ArrayDeque<>();
    private static final int RECALL_MAX = 5;
    private final Runnable recallExpiryRunnable = new Runnable() {
        @Override
        public void run() {
            if (!recallStack.isEmpty()) {
                FileLog.i("Recall expire n=" + recallStack.size());
            }
            recallStack.clear();
        }
    };
    // v546: 长按菜单（快捷回复）——通知动作暂存。NotifCollection
    // Hook 在 SystemUI 里读到真实 Notification 时抽取（回复
    // RemoteInput / 已读动作），按通知 key 存这里；胶囊长按时
    // 按 key 取。只在 SystemUI 进程内流转，不进广播 extras。
    // 胶囊消散 / 通知被移除时清掉对应条目。
    private static final java.util.Map<String, NotifActions>
            ACTIONS_BY_KEY = new java.util.HashMap<>();
    // v546: 长按菜单窗口（一屏一菜单，根=全屏透明层，点别处
    // 收起；面板挂在被长按胶囊的下方）。
    private android.widget.LinearLayout menuReplyBox;
    private android.widget.EditText menuReplyInput;
    private android.widget.TextView menuReplyError;
    private NotifData menuData;
    // v547: 菜单正淡出关闭中——重复 dismiss 直接忽略；
    // 新浮层打开走 closeOverlays 立即拆，不等动画。
    private boolean menuClosing;
    // v547: 菜单锚点（被长按胶囊的屏幕坐标与尺寸）和放置
    // 方向；回复框展开后面板变高，按同一锚点重算位置。
    // v546: 稍后提醒——快照 + 10 分钟后重投的定时器（走本类
    // handler，不新起服务）。key -> runnable，同 key 重设覆盖。
    private final java.util.Map<String, Runnable> snoozeTimers =
            new java.util.HashMap<>();
    private static final long SNOOZE_DELAY_MS = 10 * 60_000L;
    // v197: synchronous duplicate-delivery guard. The v194 smart
    // guard (XposedEntry drops the broadcast when the hook already
    // popped the key) has a race: onNotification posts popCapsule
    // to a handler, so the key is not in any group yet when the
    // broadcast arrives a few ms later, and BOTH deliveries pop.
    // This map is written SYNCHRONOUSLY in onNotification (before
    // the handler.post), so whichever path arrives second sees the
    // key and is dropped on the spot, in either order. Only for
    // regular notifications: music/downloads have their own
    // update logic in popCapsule (same key = an update) and must
    // not be dropped here. 2s window: a duplicate delivery
    // arrives within milliseconds; a legitimate re-post is
    // seconds later. Entries older than 60s are pruned.
    private final java.util.Map<String, Long> seenNotifKeys =
            new java.util.HashMap<>();
    private static final long SEEN_KEY_WINDOW_MS = 2000L;
    private static final long SEEN_KEY_TTL_MS = 60_000L;

    public static BubbleWindow getInstance() {
        return INSTANCE;
    }

    // v374: hide the bubble windows while the screen is off so
    // they never show on top of the always-on display (息屏显示).
    // TYPE_SYSTEM_ERROR sits above everything, including the AOD,
    // so the windows are gated on screen on/off instead: visible
    // on the lock screen (screen on) and hidden on the AOD
    // (screen off). Capsules that pop while the screen is off are
    // added to the hidden root and appear when the screen turns on.
    public void setScreenOn(final boolean on) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                // v547: 长按菜单也别残留在息屏/锁屏上。
                // v557: 息屏走硬摘版——这种最该摘干净的
                // 时刻不走动画异步路径（动画收尾一旦被
                // 跳过，全屏层就漏在屏上吃触摸）。
                try {
                    if (!on) {
                        dismissMenuNow();
                    }
                } catch (Throwable ignored) {
                }
                // v564: 轻气泡小签/面板跟屏状态走（息屏收、
                // 亮屏按栈状态重评；锁屏中 refreshLightDot
                // 内部守卫会继续藏，解锁广播再调一次）。
                try {
                    refreshLightDot();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /** v818: 常驻窗口（经典胶囊坞 / 堆叠、轻气泡呼
     * 吸灯 / 呼出带 / 光晕、充电动画）的窗口类型跟
     * 随锁屏状态。v817 实验实锤：TYPE_SYSTEM_ERROR
     * 注册会让 Flyme 无视视频应用写在自己窗口上的
     * 亮度（退回系统亮度、应用内拖亮度条没反应）；
     * 换 TYPE_APPLICATION_OVERLAY 立刻恢复——但
     * OVERLAY 在锁屏下面一层，气泡 / 细边在锁屏上
     * 就没了。两个场景永不重叠，所以：解锁 → OVER-
     * LAY（亮度安全），锁屏 → SYSTEM_ERROR（浮得
     * 上锁屏）。锁状态在 init 注册的屏幕开 / 关 /
     * 解锁广播里重评（applyPersistentWindowTypes），
     * 已挂窗口原地换型重挂。瞬时窗口（面板 / 菜单 /
     * 舞台 / 来电 / 时光机 / 面纱）不走这里、恒
     * SYSTEM_ERROR。isKeyguardLocked() 异常时回
     * false（按未锁处理，亮度优先）。 */
    private int persistentWindowType() {
        return isKeyguardLocked()
                ? WindowManager.LayoutParams.TYPE_SYSTEM_ERROR
                : WindowManager.LayoutParams
                        .TYPE_APPLICATION_OVERLAY;
    }

    /** v818: 锁状态变化后把已挂的常驻窗口换到当前
     * 应有类型——只改 params.type 后整窗重挂（remove-
     * ViewImmediate + addView 同一对 view/params），
     * 其余字段（gravity、v816 横屏 NOT_TOUCHABLE
     * 旗等）原样保留。重挂失败时退回旧类型再挂一
     * 次，宁可类型不对也不能把窗口弄丢。实际换了
     * 几个回几。 */
    private int retypePersistentWindow(View v,
            WindowManager.LayoutParams lp, boolean added,
            int desired) {
        if (!added || v == null || lp == null
                || lp.type == desired) {
            return 0;
        }
        int old = lp.type;
        try {
            lp.type = desired;
            wm.removeViewImmediate(v);
            wm.addView(v, lp);
            return 1;
        } catch (Throwable t) {
            try {
                lp.type = old;
                wm.addView(v, lp);
            } catch (Throwable ignored) {
            }
            return 0;
        }
    }

    /** v818: 屏幕开 / 关 / 解锁时统一重评常驻窗口
     * 类型（见 persistentWindowType 的 v818 注）。
     * 只处理当下真挂着的窗口；没挂的下次构建时自
     * 然用新类型。真换了型才打一行对账。 */
    private void applyPersistentWindowTypes(String reason) {
        if (wm == null || app == null) {
            return;
        }
        boolean locked = isKeyguardLocked();
        int desired = locked
                ? WindowManager.LayoutParams.TYPE_SYSTEM_ERROR
                : WindowManager.LayoutParams
                        .TYPE_APPLICATION_OVERLAY;
        int changed = 0;
        changed += retypePersistentWindow(lightDotRoot,
                lightDotParams, lightDotAdded, desired);
        changed += retypePersistentWindow(lightSwipeZone,
                lightSwipeParams, lightSwipeZoneAdded,
                desired);
        changed += retypePersistentWindow(lightGlowRoot,
                lightGlowParams, lightGlowAdded, desired);
        if (changed > 0) {
            FileLog.i("WinType apply type=" + desired
                    + " locked=" + locked
                    + " reason=" + reason
                    + " changed=" + changed);
        }
    }

    public void init(Context app) {
        if (this.app != null) {
            return;
        }
        this.app = app.getApplicationContext();
        wm = (WindowManager) this.app.getSystemService(Context.WINDOW_SERVICE);
        // v818: 本进程常驻窗口的初始类型打一行（构
        // 建时按当下锁状态定，见 persistentWindow-
        // Type 的 v818 注），排查视频亮度时日志里能
        // 直接对账。
        FileLog.i("WinType init type="
                + persistentWindowType()
                + " locked=" + isKeyguardLocked());
        // Scene guard init (same pattern as the screen-off hide
        // above): entering a landscape game/video scene hides both
        // windows; leaving it restores them (unless the screen is
        // off) and flushes the notifications queued meanwhile.
        try {
            this.sceneGuard = new ImmersiveSceneGuard(this.app, this.handler);
            this.sceneGuard.setListener(new ImmersiveSceneGuard.Listener() {
                @Override
                public void onShellTopShown(String pkg, String cls) {
                    // v557: 顶层切到桌面/最近任务——三个全屏
                    // 浮层先收掉，别在概览里吃掉任务卡片的
                    // 左右滑（2026-11-26 23:54 事故）。
                    BubbleWindow.this.closeOverlays();
                }

                @Override
                public void onTopChanged(String pkg, String cls,
                        boolean shell) {
                    // v718: 顶层已经离开壳界面、概览让位却
                    // 还挂着（hidden 边没到）——立刻恢复，
                    // 别等看门狗。在壳界面内不动。
                    if (!shell) {
                        BubbleWindow.this
                                .onOverviewDownStale("shelltop");
                    }
                }

                @Override
                public void onSceneChanged(boolean immersive) {
                    BubbleWindow.this.sceneSuppressed = immersive;
                    if (immersive) {
                        // v507: the music LED is its own window —
                        // the scene hide above never covered it,
                        // so it kept glowing through games.
                        BubbleWindow.this.hideMusicLed();
                        // v783: 轻气泡侧让位——呼出带两种
                        // 形态都撤（24×150 全吃触摸，栈空
                        // 看视频照样挡亮度手势，概览让位有
                        // 同样先例）；小签形态连呼吸灯一起
                        // 藏（hideLightDot 顺带撤光晕），细
                        // 边形态不管（wei 04:50 定版）。
                        BubbleWindow.this.hideLightSwipeZone();
                        if (!FeatureFlags.lightSlimDot) {
                            BubbleWindow.this.lightSceneHidden
                                    = true;
                            FileLog.i("Light dot scene hide");
                            BubbleWindow.this.hideLightDot();
                        }
                        // v820: 进场即按横屏滑杆比例落位
                        // ——wei 实测「返回桌面再进去又回到
                        // 之前固定的位置」：进场（多半伴随
                        // 旋转到横屏）此前没有任何一条路重
                        // 算横屏 y，窗口抱着竖屏时算出的旧
                        // y 赖着不动，直到通知到达顺路
                        // refresh 才纠正。这里当场落一次。
                        BubbleWindow.this.applyLightDotPosLive(
                                "scene-in");
                        // v788: 跟随场景模式开着且摘要/心
                        // 语正闪——进场先把药丸收下（文本
                        // 不清，出场续闪），别在视频/游戏
                        // 里接着闪。
                        if (FeatureFlags.aiFlashSceneFollow) {
                            BubbleWindow.this
                                    .pauseLightSummaryFlashForScene();
                        }
                        // v531: scene-entry receipt — the same
                        // v2 fullscreen animation the settings
                        // switch plays (guard: sceneMode on,
                        // screen on, unlocked; once per entry).
                        BubbleWindow.this.maybePlaySceneEnterAnim();
                    } else {
                        // v507: restore the LED with the windows
                        // if music is still playing.
                        if (BubbleWindow.this.musicLedPlaying
                                && FeatureFlags.musicLed) {
                            BubbleWindow.this.showMusicLed();
                        }
                        // v532: the flush runs first, synchronously
                        // — the exit animation below is only its
                        // receipt and must never delay it. The
                        // flushed count feeds the exit subtitle.
                        int flushed =
                                BubbleWindow.this.flushSuppressedQueue();
                        BubbleWindow.this.maybePlaySceneExitAnim(flushed);
                        // v783: 轻气泡侧恢复——清场景标记，
                        // 重跑显隐同步：呼吸灯该出才出（栈
                        // 空且非常亮就不出），呼出带由
                        // refreshLightDot 内的自守卫条件决
                        // 定是否回来，不无条件重挂。
                        if (BubbleWindow.this.lightSceneHidden) {
                            BubbleWindow.this.lightSceneHidden
                                    = false;
                            FileLog.i("Light dot scene restore");
                        }
                        BubbleWindow.this.refreshLightDot();
                        // v820: 出场同样直达落位一次（与进
                        // 场 scene-in 对称），别只靠 refresh
                        // 顺路。
                        BubbleWindow.this.applyLightDotPosLive(
                                "scene-out");
                        // v788: 出场续闪——进场时被跟随场
                        // 景模式收下的摘要/心语（文本还留
                        // 着）在这里接着闪；开关关时这只
                        // 是又一个常规恢复点，无副作用。
                        BubbleWindow.this.maybeFlashLightSummary();
                    }
                }
            });
            this.sceneGuard.start();
        } catch (Throwable ignored) {
        }
        // v525: a timed silence can survive a SystemUI restart
        // (its state was loaded by XposedEntry before init) —
        // arm the expiry flush for whatever is left of it.
        // v533: seed the exit-receipt session flag the same
        // way, so a silence already in force at (re)start
        // still gets its exit animation when it ends.
        try {
            silenceSessionOn = TempSilence.suppressionOn(app);
            scheduleSilenceFlush();
        } catch (Throwable ignored) {
        }
        // v476: 充电器插入监听——只在插上那一刻播一次全屏动画
        // （ACTION_POWER_CONNECTED）。充电中反复收到电池广播
        // 也不重播，只有“插上”这个动作才触发。
        try {
            android.content.BroadcastReceiver powerReceiver =
                    new android.content.BroadcastReceiver() {
                        @Override
                        public void onReceive(Context c, Intent i) {
                            if (Intent.ACTION_POWER_CONNECTED
                                    .equals(i.getAction())) {
                                showChargingAnim();
                            }
                        }
                    };
            android.content.IntentFilter powerFilter =
                    new android.content.IntentFilter(
                            Intent.ACTION_POWER_CONNECTED);
            app.registerReceiver(powerReceiver, powerFilter);
        } catch (Throwable ignored) {
        }
        // v818: 锁状态监听——屏幕关 / 开 / 解锁三口都
        // 重评常驻窗口类型（锁屏要 SYSTEM_ERROR 浮
        // 得上、解锁要 OVERLAY 不抢视频亮度，见
        // applyPersistentWindowTypes）。onReceive 只
        // 转投主线程，换型在 handler 里做。
        try {
            android.content.BroadcastReceiver lockReceiver =
                    new android.content.BroadcastReceiver() {
                        @Override
                        public void onReceive(Context c,
                                Intent i) {
                            final String reason;
                            if (Intent.ACTION_SCREEN_OFF
                                    .equals(i.getAction())) {
                                reason = "screenoff";
                            } else if (Intent
                                    .ACTION_USER_PRESENT
                                    .equals(i.getAction())) {
                                reason = "present";
                            } else {
                                reason = "screenon";
                            }
                            handler.post(new Runnable() {
                                @Override
                                public void run() {
                                    applyPersistentWindowTypes(
                                            reason);
                                }
                            });
                        }
                    };
            android.content.IntentFilter lockFilter =
                    new android.content.IntentFilter();
            lockFilter.addAction(Intent.ACTION_SCREEN_OFF);
            lockFilter.addAction(Intent.ACTION_SCREEN_ON);
            lockFilter.addAction(Intent.ACTION_USER_PRESENT);
            app.registerReceiver(lockReceiver, lockFilter);
        } catch (Throwable ignored) {
        }
        // v820: 旋转直达落位——v711 的 ComponentCallbacks
        // 在真机上没稳定兑现（wei 实测横竖切完位置不动、
        // 要等通知/场景事件顺路 refresh 才挪）。补一条
        // ACTION_CONFIGURATION_CHANGED 广播路：转完当
        // 场落一次，度量可能滞后，再补 350ms / 900ms
        // 两拍落定（apply 幂等，重复落位无副作用）。
        try {
            android.content.BroadcastReceiver configReceiver =
                    new android.content.BroadcastReceiver() {
                        @Override
                        public void onReceive(Context c,
                                Intent i) {
                            applyLightDotPosLive("config");
                            handler.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    applyLightDotPosLive(
                                            "config+350");
                                }
                            }, 350);
                            handler.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    applyLightDotPosLive(
                                            "config+900");
                                }
                            }, 900);
                        }
                    };
            app.registerReceiver(configReceiver,
                    new android.content.IntentFilter(
                            Intent.ACTION_CONFIGURATION_CHANGED));
        } catch (Throwable ignored) {
        }
    }

    /** v476: 插充电器播一次的全屏动画——从右上角（电池）向对角线
     * 拓展至全屏。窗口全屏、FLAG_NOT_TOUCHABLE，不挡点击；播完
     * （约 1 秒）自动撤窗。正在播就不再重播（快速反复插拔只播
     * 一次，等播完再插才播）。 */
    public void showChargingAnim() {
        if (chargingAnimPlaying || app == null || wm == null) {
            return;
        }
        chargingAnimPlaying = true;
        try {
            if (chargingRoot == null) {
                chargingView = new ChargingAnimView(app);
                chargingView.setOnDone(new Runnable() {
                    @Override
                    public void run() {
                        hideChargingAnim();
                    }
                });
                chargingRoot = chargingView;
                chargingParams = new WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                        persistentWindowType(),
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams
                                        .FLAG_NOT_TOUCHABLE
                                | WindowManager.LayoutParams
                                        .FLAG_LAYOUT_NO_LIMITS
                                | WindowManager.LayoutParams
                                        .FLAG_SHOW_WHEN_LOCKED,
                        PixelFormat.TRANSLUCENT);
                chargingParams.gravity = android.view.Gravity.TOP
                        | android.view.Gravity.LEFT;
                chargingParams.setTitle("flymebobo-charging");
            }
            if (!chargingWindowAdded) {
                wm.addView(chargingRoot, chargingParams);
                chargingWindowAdded = true;
            }
            chargingRoot.setVisibility(View.VISIBLE);
            chargingView.start();
        } catch (Throwable ignored) {
            chargingAnimPlaying = false;
        }
    }

    private void hideChargingAnim() {
        chargingAnimPlaying = false;
        try {
            if (chargingRoot != null && chargingWindowAdded) {
                wm.removeView(chargingRoot);
                chargingWindowAdded = false;
            }
        } catch (Throwable ignored) {
        }
    }

    /** v478: 反方向的钟——开关翻动。开着：正在放音乐就亮跑马灯；
     * 关着：灯灭（正在跑也灭）。只响应开关翻动。 */
    public void setMusicLed(boolean on) {
        if (!on) {
            hideMusicLed();
            return;
        }
        if (musicLedPlaying && !sceneSuppressed) {
            showMusicLed();
        }
    }

    /** v478: 反方向的钟——放音乐时亮跑马灯（屏幕边缘一圈 LED）。
     * 窗口全屏、FLAG_NOT_TOUCHABLE，不挡点击。 */
    public void showMusicLed() {
        if (app == null || wm == null) {
            return;
        }
        try {
            if (musicLedView == null) {
                musicLedView = new MusicLedView(app);
                // v483: v481 的往上顶（y=-状态栏高、高度=整屏高）撤了——
                // 它把底排灯珠顶没了（高度跟窗口管理器实际给的不
                // 对上，底排被裁掉），状态栏那边也没变。根因还是
                // Flyme 的窗口管理器对 TYPE_SYSTEM_ERROR 的窗口按
                // 状态栏内缩。换 TYPE_APPLICATION_OVERLAY（2038，
                // 比 TYPE_SYSTEM_ERROR 还高，是专门给悬浮窗用的），
                // 宽高回到 MATCH_PARENT、y 回 0，让窗口管理器自己
                // 按全屏铺——顶排压状态栏、底排回到底边，两头都顾上。
                musicLedParams = new WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams
                                        .FLAG_NOT_TOUCHABLE
                                | WindowManager.LayoutParams
                                        .FLAG_LAYOUT_IN_SCREEN
                                | WindowManager.LayoutParams
                                        .FLAG_LAYOUT_NO_LIMITS
                                | WindowManager.LayoutParams
                                        .FLAG_SHOW_WHEN_LOCKED,
                        PixelFormat.TRANSLUCENT);
                musicLedParams.gravity = android.view.Gravity.TOP
                        | android.view.Gravity.LEFT;
                musicLedParams.setTitle("flymebobo-musicled");
            }
            if (!musicLedWindowAdded) {
                wm.addView(musicLedView, musicLedParams);
                musicLedWindowAdded = true;
            }
            musicLedView.setVisibility(View.VISIBLE);
            musicLedView.start();
        } catch (Throwable ignored) {
        }
    }

    /** v478: 反方向的钟——音乐停了灯就灭。 */
    public void hideMusicLed() {
        try {
            if (musicLedView != null) {
                musicLedView.stop();
            }
            if (musicLedView != null && musicLedWindowAdded) {
                wm.removeView(musicLedView);
                musicLedWindowAdded = false;
            }
        } catch (Throwable ignored) {
        }
    }

    /** A notification was read — pop its capsule. */
    public void onNotification(final NotifData data) {
        if (data == null || app == null) {
            return;
        }
        // v555: 安静规则突破判定（连发 / @我）——只影响下面
        // 场景、静默两个排队闸门的决定：本要排队的，命中突破
        // 就照常往下走直弹，并把该发送者已排队的旧条目一并
        // 补弹（onGateBreakThrough，只触发一次）。不排队时
        // （闸门没拦）这两个标志位不产生任何副作用。计数在
        // recordBurstHit 里对每条到达的普通通知更新（含已弹
        // 的也算——连发的语义是"这个人短时间发了很多条"，
        // 不管前面的弹没弹）。
        final boolean brkMention = FeatureFlags.mentionBreak
                && isMentionHit(data);
        final int burstCount = recordBurstHit(data);
        final boolean brkBurst = FeatureFlags.burstBreak
                && burstCount >= BURST_THRESHOLD;
        final boolean brk = brkMention || brkBurst;
        final boolean[] brkFired = new boolean[]{false};
        // Scene guard: in a landscape game/video scene, queue the
        // notification instead of popping it; flushed on scene exit
        // by flushSuppressedQueue(). This runs BEFORE the seen-key
        // dedup below on purpose — a queued notification must not
        // consume its dedup slot, or the flush would be swallowed.
        // Calls are exempt: a ringing call still shows in-game.
        // v508: scene exceptions break through — an excepted
        // app's notification skips the queue and pops normally.
        // v509 diagnostics: every in-scene decision is logged —
        // v508 shipped this gate silent and a "no effect" report
        // could not be settled from the log.
        if (!data.isCall && this.sceneGuard != null
                && this.sceneGuard.isSuppressed()) {
            FileLog.i("SceneGate pkg=" + data.pkg
                    + " sceneMode=" + FeatureFlags.sceneMode
                    + " excepted=" + SceneExceptions.isExcepted(data.pkg)
                    + " stored=" + SceneExceptions.flatten(
                            SceneExceptions.snapshot()));
        }
        if (!data.isCall && FeatureFlags.sceneMode
                && this.sceneGuard != null
                && this.sceneGuard.isSuppressed()
                && !SceneExceptions.isExcepted(data.pkg)
                && !(FeatureFlags.lightMode
                        && isOrdinaryForLight(data))) {
            // v555: 命中突破 → 不排队，照常往下走（静默门
            // 同样放行，见 brk 的共用判定）。
            if (brk) {
                onGateBreakThrough(data, brkBurst, brkMention,
                        brkFired);
            } else {
                enqueueSuppressed(data);
                return;
            }
        }
        // v525: temporary silence / DND linkage — while silenced
        // (timed silence running, or system DND on with the
        // linkage switch on), ordinary notifications queue in
        // the same suppressed queue and re-pop in order on
        // restore (maybeFlushSilenceQueue). Same pre-dedup
        // placement as the scene gate, same reason. Music /
        // downloads / live activities are exempt inside
        // TempSilence.shouldQueue; calls follow the call-break
        // switch.
        if (TempSilence.shouldQueue(app, data)) {
            FileLog.i("TempSilence queue pkg=" + data.pkg
                    + " call=" + data.isCall
                    + " timed=" + TempSilence.isActive()
                    + " linkDnd=" + TempSilence.linkDnd);
            // v555: 命中突破 → 不排队，直弹（同场景门）。
            if (brk) {
                onGateBreakThrough(data, brkBurst, brkMention,
                        brkFired);
            } else {
                enqueueSuppressed(data);
                return;
            }
        }
        // v197: synchronous duplicate-delivery guard (see
        // seenNotifKeys). Both the hook and the broadcast funnel
        // here; the second delivery of the same key within 2s is
        // the same notification arriving twice, not an update.
        // This runs BEFORE the handler.post, so there is no race
        // with the async popCapsule. Music/downloads are exempt
        // (same key = a legitimate update in popCapsule). Live
        // activities are exempt too (v222: the timer re-posts the
        // same key every second; double delivery is still stopped
        // by the v194 hook-popped guard in XposedEntry).
        // v307: WeChat/QQ exempt from the 2s seen guard too (user
        // 2026-11-21). Same person sends two messages: both show in
        // the shade, but the second was counted as a duplicate and
        // dropped — only the first capsule ever popped. WeChat reuses
        // the same notification key per conversation, so the same-key
        // guard swallows the second message. The v146 key+content
        // backstop still catches true duplicates.
        // v542: recalled snapshots exempt too — a recall tap
        // re-delivers within the 2s window by design (onRecallTap
        // also removes the seen slot; belt and braces).
        if (!data.isMusic && !data.isDownload && !data.isLive
                && !data.recalled
                && data.key != null
                && !"com.tencent.mm".equals(data.pkg)
                && !"com.tencent.mobileqq".equals(data.pkg)) {
            long now = System.currentTimeMillis();
            synchronized (seenNotifKeys) {
                Long at = seenNotifKeys.get(data.key);
                if (at != null && now - at < SEEN_KEY_WINDOW_MS) {
                    return;
                }
                seenNotifKeys.put(data.key, now);
                if (seenNotifKeys.size() > 256) {
                    java.util.Iterator<java.util.Map.Entry<String, Long>> it =
                            seenNotifKeys.entrySet().iterator();
                    while (it.hasNext()) {
                        if (now - it.next().getValue() > SEEN_KEY_TTL_MS) {
                            it.remove();
                        }
                    }
                }
            }
        }
        handler.post(new Runnable() {
            @Override
            public void run() {
                popCapsule(data);
            }
        });
    }

    /** v555: 连发计数的发送者口径：pkg + 会话标题/发送者名
     * （聊天通知的标题就是对方名字或群名）。 */
    private static String burstSenderKey(NotifData data) {
        String who = data.title == null ? "" : data.title.trim();
        return data.pkg + "\u0001" + who;
    }

    /** v555: 突破只管普通通知——来电/音乐/下载/实况/导航/
     * 公交各有自己的路，不参与连发计数与 @ 判定（它们本来
     * 也基本不走这两个排队闸门）。回看/稍后重投的快照带
     * recalled 标记，不重复计数。 */
    private static boolean burstCountable(NotifData data) {
        return data != null && data.pkg != null
                && !data.isCall && !data.isMusic && !data.isDownload
                && !data.isLive && !data.isNavi && !data.isBus
                && !data.recalled;
    }

    /** v555: 记一次到达并返回该发送者 5 分钟窗内的计数。
     * 按通知 key 去重：同一条通知被 Hook 和广播双投递、或
     * 排队补弹时二次经过 onNotification，都只算一次。顺手
     * 清过期记录和空表；发送者表超过 64 个时再全表扫一遍
     * 扔掉全过期的。不合计数口径的返回 0。 */
    private int recordBurstHit(NotifData data) {
        if (!burstCountable(data)) {
            return 0;
        }
        long now = System.currentTimeMillis();
        String sender = burstSenderKey(data);
        synchronized (burstHits) {
            java.util.ArrayDeque<BurstHit> dq = burstHits.get(sender);
            if (dq == null) {
                dq = new java.util.ArrayDeque<>();
                burstHits.put(sender, dq);
            }
            // 清窗外旧记录。
            while (!dq.isEmpty()
                    && now - dq.peekFirst().at > BURST_WINDOW_MS) {
                dq.pollFirst();
            }
            // 同 key 已记过 = 同一条通知的重复投递，不重复计。
            boolean dup = false;
            if (data.key != null) {
                for (BurstHit h : dq) {
                    if (data.key.equals(h.notifKey)) {
                        dup = true;
                        break;
                    }
                }
            }
            if (!dup) {
                dq.addLast(new BurstHit(data.key, now));
            }
            int count = dq.size();
            // 表膨胀兜底：全表清一遍全过期的发送者。
            if (burstHits.size() > 64) {
                java.util.Iterator<java.util.Map.Entry<String,
                        java.util.ArrayDeque<BurstHit>>> it =
                        burstHits.entrySet().iterator();
                while (it.hasNext()) {
                    java.util.ArrayDeque<BurstHit> q =
                            it.next().getValue();
                    while (!q.isEmpty() && now - q.peekFirst().at
                            > BURST_WINDOW_MS) {
                        q.pollFirst();
                    }
                    if (q.isEmpty()) {
                        it.remove();
                    }
                }
            }
            return count;
        }
    }

    /** v555: @ 模式清单——标题+正文任一命中即算被 @。
     * 「有人@我」被「@我」子串覆盖，列全只为可读。全角＠
     * （U+FF20）变体一并认。NotifData 不带原始 extras，
     * 没有标准 mention 标记可读；微信/QQ 的 @ 通知本来就
     * 把「有人@我」写在正文里，文本模式即覆盖真实场景。 */
    private static final String[] MENTION_PATTERNS = {
            "@我", "＠我", "有人@我", "有人＠我",
            "@了你", "＠了你", "@了我", "＠了我"};

    private static boolean isMentionHit(NotifData data) {
        if (!burstCountable(data)) {
            return false;
        }
        String hay = (data.title == null ? "" : data.title)
                + "\n" + (data.text == null ? "" : data.text);
        for (String p : MENTION_PATTERNS) {
            if (hay.contains(p)) {
                return true;
            }
        }
        return false;
    }

    /** v555: 闸门处命中突破的统一动作（两个闸门共用，
     * fired 保证一次到达只触发一次）：打日志，并把该发送者
     * 已排队的旧条目一并补弹——从队列里摘出来直接走
     * popCapsule（它们当初就是被闸门拦下的，突破的语义是
     * 现在全放行；popCapsule 内部的应用规则/去重照常把关）。
     * 触发条目本身不走这里——它由 onNotification 的主流程
     * 继续往下弹。 */
    private void onGateBreakThrough(NotifData data, boolean burst,
            boolean mention, boolean[] fired) {
        if (fired[0]) {
            return;
        }
        fired[0] = true;
        if (mention) {
            FileLog.i("MentionBreak pkg=" + data.pkg);
        }
        if (burst) {
            String who = data.title == null
                    ? "" : data.title.trim();
            FileLog.i("BurstBreak pkg=" + data.pkg + " who=" + who);
        }
        String sender = burstSenderKey(data);
        java.util.ArrayList<NotifData> mine =
                new java.util.ArrayList<>();
        synchronized (this.suppressedQueue) {
            java.util.Iterator<NotifData> it =
                    this.suppressedQueue.iterator();
            while (it.hasNext()) {
                NotifData qd = it.next();
                if (qd.pkg != null
                        && sender.equals(burstSenderKey(qd))) {
                    mine.add(qd);
                    it.remove();
                }
            }
        }
        if (!mine.isEmpty()) {
            for (final NotifData qd : mine) {
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        popCapsule(qd);
                    }
                });
            }
        }
    }

    /** Queue a notification for later re-delivery (scene guard
     * and temporary silence share the queue). Same-key entries
     * are replaced so an update does not pop twice on flush;
     * the queue is FIFO and capped at 20. */
    private void enqueueSuppressed(NotifData data) {
        synchronized (this.suppressedQueue) {
            java.util.Iterator<NotifData> qit =
                    this.suppressedQueue.iterator();
            while (qit.hasNext()) {
                NotifData old = qit.next();
                if (old.key != null && old.key.equals(data.key)) {
                    qit.remove();
                }
            }
            this.suppressedQueue.add(data);
            while (this.suppressedQueue.size() > 20) {
                this.suppressedQueue.poll();
            }
        }
    }

    // ---- v539: 边缘回看胶囊 ----
    // Manual left-swipe dissipate is the ONLY way in (the three
    // capsule onSwipeLeft runnables call manualDissipate instead
    // of dissipateOne directly; auto-dissipate and blank-tap
    // dissipation call dissipateOne themselves and never land
    // here). Ordinary capsules only: music / download / live /
    // navi / bus / call never stack.

    private void armRecallTimer() {
        handler.removeCallbacks(recallExpiryRunnable);
        if (!recallStack.isEmpty()) {
            // v543: 保留时长读设置（分钟），不再写死。
            handler.postDelayed(recallExpiryRunnable,
                    FeatureFlags.recallTtlMin * 60_000L);
        }
    }

    /** v543: 保留时长刚被改（广播到达，FeatureFlags 已更新）：
     * 栈里还有条目时按新值重新计时（从现在起算）。 */
    public void onRecallTtlChanged() {
        handler.post(new Runnable() {
            @Override
            public void run() {
                armRecallTimer();
            }
        });
    }

    // ============================================================
    // v564 (2.5.0): 轻气泡设计模式（wei 2026-11-27 定稿，预览
    // 已过：切换页与动画 + 音乐收纳卡片）。开启后（FeatureFlags
    // .lightMode）普通通知不弹胶囊：静默收进 lightStack，边缘
    // 小签是试验田「通知收纳」v0.5-v0.7 验证过的简洁模式形态
    // （栈空全隐藏 / 到达药丸只显示最新一条来源 / 落回呼吸点 /
    // 位置可拖可设）；音乐不弹胶囊也不进通知栏，只在收纳面板
    // 里置顶一张音乐卡，播放时呼吸灯变色流转；场景里被压住的
    // 普通通知并入收纳、面板只读。来电完全不碰。经典路径在
    // lightMode 关时零改动（所有新分支都先判 lightMode）。
    // ============================================================
    private final java.util.ArrayDeque<NotifData> lightStack =
            new java.util.ArrayDeque<>();
    private static final int LIGHT_MAX = 20;
    // 小签窗口（根=FrameLayout，内含横排 body 与角标）。
    private FrameLayout lightDotRoot;
    private android.widget.LinearLayout lightDotBody;
    private View lightDotTab;
    private android.graphics.drawable.GradientDrawable lightTabBg;
    private android.widget.LinearLayout lightPill;
    private android.widget.ImageView lightPillIcon;
    private android.widget.TextView lightPillLabel;
    // v569: 副药丸——放歌开词时新通知先在歌词下面闪烁、
    // 闪完再收纳（wei 定），不抢主药丸的歌词位。副药丸
    // 挂在主药丸下方的药丸列里，自带闪烁与计时。
    private android.widget.LinearLayout lightPillCol;
    private android.widget.LinearLayout lightSubPill;
    private android.widget.ImageView lightSubPillIcon;
    private android.widget.TextView lightSubPillLabel;
    private android.animation.ValueAnimator lightSubBlink;
    private boolean lightSubShowing;
    private final Runnable lightSubEndRunnable = new Runnable() {
        @Override
        public void run() {
            dismissLightSubPill();
            if (!lightPulsing && lightDotTab != null) {
                lightDotTab.setVisibility(View.VISIBLE);
            }
            refreshLightDot();
        }
    };
    private android.widget.TextView lightBadge;
    private WindowManager.LayoutParams lightDotParams;
    // v815: 横屏落位日志去重（applyLightDotPos 会被
    // 反复调，只在 y 真变了时打一行对账日志）。
    private int lastLandDotLogY = Integer.MIN_VALUE;
    // v816: 横屏手势监听（见 LandGestureMonitor）——
    // 注册成功后横屏的呼吸灯窗口/呼出带改只显示不吃
    // 手势；对象没建或没就绪时横屏行为逐字照旧。
    private LandGestureMonitor landMonitor;
    // v710: 上次落位时的屏宽高——refresh 时发现变了
    // （旋转）就按新尺寸重落呼吸灯位置。
    private int lightMetricsW;
    private int lightMetricsH;
    private boolean lightDotAdded;
    // v720: 入口裁决日志状态（见 logIntakeDecision）——
    // 本进程前 20 条普通通知必打一行，之后只在裁决
    // （light / collected 组合）变化时打，让「重启后
    // 变经典」这类问题在日志里自证：旗子当时到底是
    // 开还是关、这条到底收没收纳。
    private int intakeLogCount;
    private boolean intakeLogHasLast;
    private boolean intakeLogLastLight;
    private boolean intakeLogLastCollected;
    // v655: 边缘呼出带（小签隐藏时才在）+ 呼出面板
    // 标记（呼出的空面板不被显隐同步误关）。
    // v690/v691: 最近任务（概览）让位中——呼吸灯全家撤
    // 下、手势失效，退出概览再恢复。信号来自 Overview-
    // Proxy 的 shown/hidden 回调（NotifCollectionHook
    // 挂），只认概览、不认桌面：v690 第一版拿启动器顶
    // 层当信号，把桌面上的呼吸灯也撤了（wei 报「桌面
    // 也看不见胶囊了」），已改。
    private boolean lightShellDown;
    // v783: 场景让位（横屏视频/游戏）中——仅小签形态
    // 置位：呼吸灯+光晕藏起，别吃视频的亮度手势
    // （TC_MENG 反馈、wei 04:50 定版）。细边形态不置
    // 位（内侧触摸扩区为零、不构成问题，不管它）。
    // 退出场景时 onSceneChanged 清标记并重跑
    // refreshLightDot 按现行规则恢复。
    private boolean lightSceneHidden;
    // v718: 让位看门狗——v693 上线后实测 hidden 边从来
    // 不到（启动器探针只报 shown、从不报 hidden），让位
    // 成了单向陷阱：进过一次最近任务，呼吸灯要等
    // SystemUI 重启才回来，还扛得住设置重载。down 后
    // 5 秒自动恢复（每次新的 down 重置计时），另有
    // shelltop / reload 两条更快的恢复路（见
    // restoreOverviewDown）。
    private static final long OVERVIEW_DOWN_WATCHDOG_MS =
            5000L;
    private final Runnable lightOverviewWatchdog =
            new Runnable() {
                @Override
                public void run() {
                    restoreOverviewDown("timeout");
                }
            };
    // v719: 药丸看门狗——治「孤儿药丸」（wei 2026-11-29
    // 实测：验证码药丸一直挂在屏幕上不消失，下一条通知
    // 到了才被顶掉）。病根一类：药丸还亮着、收尾却没了
    // ——到达闪的收尾回调被概览让位（hideLightDot 撤回
    // 调）等路径摘掉后，让位恢复只把窗口挂回来，药丸的
    // VISIBLE 状态跟着回来，却没有任何收尾在排队。修
    // 法：药丸每次亮出（六个闪入口 + refreshLightDot
    // 的重显同步）都挂 12 秒看门狗（比一轮闪的 11.2 秒
    // 略长）；到点还亮着、且没有任何正主标记（闪周期
    // 进行中 / 到达钥匙 / 摘要·提醒·早报的显示标记 /
    // 面板开启）时，走正常收尾（lightPulseEndRunnable）
    // 把它收掉，日志「Light pill watchdog dismiss」。
    // 正主的周期自己会收尾，看门狗不干预。
    private static final long LIGHT_PILL_WATCHDOG_MS =
            12000L;
    private long lightPillShownAt;
    private final Runnable lightPillWatchdog =
            new Runnable() {
                @Override
                public void run() {
                    if (lightPill == null
                            || lightPill.getVisibility()
                                    != View.VISIBLE) {
                        return;
                    }
                    if (lightPulsing || lightFlashKey != null
                            || lightAiPillShowing
                            || lightNudgeShowing
                            || lightMorningPillShowing
                            || lightPanelAdded) {
                        return;
                    }
                    FileLog.i("Light pill watchdog dismiss");
                    lightPulseEndRunnable.run();
                }
            };
    // v811: 药丸窗口高布局后自检——label 的 Layout
    // 全高大于其视图高 = 文字正被窗框竖切（量算口
    // 径再准也可能被字体缩放/头像占位/宽度漂移吃
    // 掉半行），当场把窗口长高差额并记账。由
    // applyLightDotPos 在药丸可见时 post（布局落
    // 定后才跑，读到的都是实际值）。
    private final Runnable lightPillHCheckRunnable =
            new Runnable() {
                @Override
                public void run() {
                    try {
                        if (lightDotRoot == null
                                || lightDotParams == null
                                || !lightDotAdded
                                || lightPill == null
                                || lightPill.getVisibility()
                                        != View.VISIBLE
                                || lightPillLabel == null) {
                            return;
                        }
                        android.text.Layout lay =
                                lightPillLabel.getLayout();
                        if (lay == null) {
                            return;
                        }
                        int need = lay.getHeight();
                        int have = lightPillLabel
                                .getHeight();
                        if (have > 0 && need > have) {
                            int grow = need - have;
                            lightDotParams.height += grow;
                            wm.updateViewLayout(
                                    lightDotRoot,
                                    lightDotParams);
                            FileLog.i("Light pill h grow +"
                                    + grow + " lines="
                                    + lay.getLineCount()
                                    + " win="
                                    + lightDotParams.height);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
    private View lightSwipeZone;
    private boolean lightSwipeZoneAdded;
    private WindowManager.LayoutParams lightSwipeParams;
    private boolean lightPanelSummoned;
    private android.animation.ValueAnimator lightBreath;
    private boolean lightPulsing;
    // v575: 正在闪的到达药丸/副药丸是哪一条——点开它时
    // 立即停闪（wei：点开后立即收纳、不要再继续闪烁）。
    private String lightFlashKey;
    private String lightSubFlashKey;
    // v611: AI 摘要循环闪（wei 定：摘要完成了就发出
    // 摘要通知一直闪；打开面板才停；放歌跟词时不显
    // 示——歌词优先，音乐停了/词关了再接着闪）。
    private String lightAiFlashText;
    // v703: 主动提醒「闪几下」档的已闪轮数（新提醒
    // 到达时清零）；早报用它自己的 lightMorning-
    // PulseCount。
    private int lightNudgeRounds;
    // v701: 「闪几下」档的已闪轮数（一轮 = 一次亮出
    // 到收起，约 11 秒）；新摘要到达时清零。
    private int lightAiFlashRounds;
    private boolean lightAiPillShowing;
    // v640: AI 管家傍晚主动提醒药丸。
    private String lightNudgeText;
    private boolean lightNudgeShowing;
    private final Runnable lightPulseEndRunnable = new Runnable() {
        @Override
        public void run() {
            // v719: 正常收尾——药丸看门狗一并撤掉。
            handler.removeCallbacks(lightPillWatchdog);
            boolean wasArrival = lightFlashKey != null;
            lightPulsing = false;
            lightFlashKey = null;
            lightAiPillShowing = false;
            lightNudgeShowing = false;
            lightMorningPillShowing = false;
            if (lightPill != null) {
                lightPill.setVisibility(View.GONE);
            }
            if (lightDotTab != null && !lightSubShowing) {
                lightDotTab.setVisibility(View.VISIBLE);
            }
            refreshLightDot();
            // v630: 摘要闪的这一轮结束了：先恢复角标，
            // 下面若续闪会再藏回去。
            updateLightBadge();
            // v577: 刚才是通知在闪——它闪完收纳了，歌词
            // 回来把当前行再亮出来，接着跟随（歌词自己的
            // 闪结束时 wasArrival=false，不会自循环）。
            if (wasArrival && lightLyricFollow
                    && lightMusicData != null
                    && lightMusicLyric != null
                    && !lightMusicLyric.isEmpty()
                    && !"找不到当前歌词".equals(lightMusicLyric)) {
                flashLightLyricPill(lightMusicLyric);
            }
            // v611: AI 摘要续闪——没被到达/歌词占住就
            // 接着闪（放歌跟词时 maybe 里让路、不闪）。
            maybeFlashLightSummary();
            // v640: 主动提醒续闪（摘要之后、早报之前）。
            maybeFlashLightNudge();
            // v631: 早报续闪排最后（到达/歌词/摘要优先，
            // 都空了才轮到它，最多 4 轮）。
            maybeFlashMorning();
        }
    };
    // 收纳面板（根=全屏透明层，盒在小签同侧）。
    private FrameLayout lightPanelRoot;
    private android.widget.LinearLayout lightPanelBox;
    private boolean lightPanelAdded;
    private boolean lightPanelRecallMode;
    private boolean lightPanelReadOnly;
    // v570: 面板内嵌长按菜单（展开在被长按行下方、挤开其他
    // 行）与面板窗口参数（回复框要输入法时临时改可聚焦）。
    private android.widget.LinearLayout lightInlineMenu;
    private String lightInlineForKey;
    private WindowManager.LayoutParams lightPanelLp;
    // v574: 面板滚动区与行容器的活引用——内嵌菜单展开时
    // 把面板可视高撑开（applyLightScrollCap）要原地改它。
    private android.widget.ScrollView lightPanelScroll;
    private android.widget.LinearLayout lightPanelRows;
    private android.animation.ValueAnimator lightCapAnim;
    // v773: 内嵌菜单展开/收起前钉住的滚动位置——菜单改
    // 高时 applyLightScrollCap 全程把 scrollY 钉回这个
    // 值，被长按行与其上方内容纹丝不动（-1 = 不钉，回复
    // 框那条路不经这里、行为照旧）。
    private int lightMenuPinScrollY = -1;
    // 面板音乐卡的活引用（进度 tick 原地刷新，不整表重建）。
    private android.widget.ProgressBar lightMusicBar;
    private android.widget.TextView lightMusicTime;
    private LightMusicBtn lightMusicPlayBtn;
    private LightMusicBtn lightMusicFavBtn;
    private LightMusicBtn lightMusicLyricBtn;
    private android.widget.TextView lightMusicLyricView;
    private final Runnable lightMusicTickRunnable = new Runnable() {
        @Override
        public void run() {
            updateLightMusicProgressViews();
            if (lightPanelAdded && lightMusicData != null) {
                handler.postDelayed(this, 1000);
            }
        }
    };
    // 音乐状态（轻气泡自有，不依赖经典音乐胶囊是否存在）。
    private NotifData lightMusicData;
    // v576: 下载状态（轻气泡自有）——经典下载胶囊在轻气
    // 泡下不弹，下载进面板当卡片（音乐卡之下、收纳列表
    // 之上），进度原地刷新，完成停留 3 秒自动撤（同经典
    // 口径）。面板卡的活引用按 key 存，进度广播来了原地
    // 刷，不整表重建。
    private final java.util.LinkedHashMap<String, NotifData>
            lightDownloads = new java.util.LinkedHashMap<>();
    private final java.util.HashMap<String,
            android.widget.ProgressBar> lightDlBars =
                    new java.util.HashMap<>();
    private final java.util.HashMap<String,
            android.widget.TextView> lightDlTitles =
                    new java.util.HashMap<>();
    private final java.util.HashMap<String,
            android.widget.TextView> lightDlTexts =
                    new java.util.HashMap<>();
    private final java.util.HashMap<String,
            android.widget.TextView> lightDlPcts =
                    new java.util.HashMap<>();
    // v599: 每张下载卡最后一次拿到新数据的时间（防僵
    // 尸卡清扫用，见 sweepStaleLightDownloads）。
    // v813: 退休阈值改 12 秒（wei 2026-11-30 定），
    // 并配每 4 秒一次的周期清扫（下方 runnable）：
    // 表空即停，新卡进表时由 lightDownloadIn 拉起。
    private final java.util.HashMap<String, Long>
            lightDlSeen = new java.util.HashMap<>();
    private final Runnable lightDlSweepRunnable =
            new Runnable() {
        @Override
        public void run() {
            if (lightDownloads.isEmpty()) {
                return;
            }
            if (sweepStaleLightDownloads()) {
                if (lightPanelAdded
                        && !lightPanelRecallMode) {
                    rebuildLightPanelRows();
                }
                refreshLightDot();
            }
            if (!lightDownloads.isEmpty()) {
                handler.postDelayed(this, 4000);
            }
        }
    };
    // v814: 暂停中的下载卡 key（暂停判定见
    // lightDlTextPaused）——暂停卡不被 v813 的 12
    // 秒清扫退休，卡面状态文案显「已暂停」；卡移
    // 除/退休/完成时同步清名防泄漏。
    private final java.util.HashSet<String>
            lightDlPaused = new java.util.HashSet<>();
    private final java.util.HashSet<String>
            lightDlDonePending = new java.util.HashSet<>();
    // v600: 轻气泡 AI（摘要+打标）——SystemUI 只管发
    // 请求与渲染：收纳栈变化（签名变）才广播给 App
    // 进程分析，结果回来存这里。标签值 suspect /
    // promo / important，按通知 key 存。
    private String lightAiSummary;
    // v735: 今日卡改版——实时天气（NS 代拉、30 分
    // 钟缓存，落盘 weather_live.txt）、今日一句
    // （后台随机自刷新，落盘 today_line.txt）、今
    // 日已处理计数（落盘 today_handled.txt）。
    private String[] lightTodayWx;
    private long lightTodayWxAt;
    private long lightTodayWxReqAt;
    private boolean lightTodayWxLoaded;
    private String lightTodayLine;
    private long lightTodayLineAt;
    private boolean lightTodayLineLoaded;
    private boolean lightTodayLineBootAsked;
    // v801: 最近一次心语生成（fireTodayLinePrep）
    // 的发出时刻——结果回来时若槽里摘要的落槽时
    // 刻晚于它，判同批同时落地、摘要优先。
    private long lightTodayLinePrepSentAt;
    // v738: 今日卡本次构建是完整形态还是细条（卡
    // 脚计数移出卡外时按它决定带不带那行）。
    private boolean lightTodayFullForm;
    // v742: 中段分页器——各页内容最新时间戳（页序与
    // 默认页按它排：谁最新先露谁）；lightPagerCurKind
    // 是本次开面板期间用户手动停留的页（重建不抢回，
    // 关面板清掉，下次打开重新按最新定位；v751 起
    // 存的是 PagerSpec.key，票页带卡 id 以便多张票
    // 精确认页，变量名沿用）；
    // lightPagerMorningBuilt 标记本次构建早报页进了
    // 分页器（关面板时按原口径算看过）。
    private long lightMorningAtMs;
    private long lightMusicAtMs;
    private long lightDlLatestAt;
    private String lightPagerCurKind;
    private boolean lightPagerMorningBuilt;
    // v751: v748 的票组停留页 lightTicketPageIdx 随
    // 嵌套票组一并下线——票已是外层分页的页，停留
    // 页身份走 PagerSpec.key（带卡 id）。
    // v738: 今日一句分等与看过状态——摘要驱动生成
    // 的（主料是真摘要）为高，随机闲时句为低；卡
    // 上是未看过的高等句时闲时句让路（摘要优先）。
    private boolean lightTodayLineFromSummary;
    private boolean lightTodayLineSeen = true;
    private String lightHandledDay = "";
    private int lightHandledCount;
    private boolean lightHandledLoaded;
    // v631: 每日早报（App 进程广播送达）——面板早报卡
    // + 小签闪（排在到达/歌词/摘要之后）；面板看过一
    // 次（关闭时标记 seen）就不再出现，闪最多 4 轮。
    private String lightMorningLine;
    private String lightMorningBody;
    private String lightMorningDate;
    private String lightMorningCity;
    private boolean lightMorningSeen = true;
    // v766: 早报/昨日回顾/周总结三页的手动「删
    // 除」标记——删掉只关本期这一张页（内存标
    // 记，与这三页数据本身同寿命），不碰流水与
    // 生成；下一期报告到达时在 onMorningReport
    // 里一并复位，明日/下期照常出。
    private boolean lightMorningGone;
    private boolean lightMorningDigestGone;
    private boolean lightMorningWeeklyGone;
    private boolean lightMorningShown;
    private String lightMorningDigestHead;
    private String lightMorningWeeklyHead;
    private String lightMorningWeekly;
    private String lightMorningDigest;
    private String[] lightMorningChips;
    // v753: 回顾/周总结页的统计段（MorningReceiver
    // 随报告下发）：digest=[昨日收纳, 昨日已处理
    // (-1=取不到), 昨日日期, 昨日待办(可选)]；
    // weekly=[上周收纳, 最忙星期, 高频应用, 周期]。
    private String[] lightMorningDigestStats;
    private String[] lightMorningWeeklyStats;
    // v753: 回顾/周总结页「看全文」展开态（关面板
    // 清掉，见 dismissLightPanel）。
    private boolean lightPagerDigestExpanded;
    private boolean lightPagerWeeklyExpanded;
    private boolean lightMorningPillShowing;
    private int lightMorningPulseCount;
    // v632: 早报过期（wei 定：中午 12 点自动收）。
    private final Runnable lightMorningExpireRunnable =
            new Runnable() {
                @Override
                public void run() {
                    if (!lightMorningSeen
                            && lightMorningBody != null) {
                        lightMorningSeen = true;
                        FileLog.i("Morning expired (noon)");
                        if (lightPanelAdded
                                && !lightPanelRecallMode) {
                            rebuildLightPanelRows();
                        }
                    }
                }
            };
    // v628: 摘要形象（wei 定：默认什么都没有，用户在
    // AI 卡「摘要形象」里自己设）：头像
    // /sdcard/flymebobo/persona.png + 名字 persona.txt，
    // 这里按 mtime 懒加载，摘要卡与摘要药丸用。
    private android.graphics.Bitmap lightPersonaBmp;
    private String lightPersonaName = "";
    private long lightPersonaPngMtime = -1;
    private long lightPersonaTxtMtime = -1;

    private void refreshLightPersona() {
        try {
            java.io.File png = null;
            java.io.File txt = null;
            for (String dir : new String[]{
                    SettingsStore.DIR_PUBLIC,
                    SettingsStore.DIR_PUBLIC_ALT}) {
                if (png == null) {
                    java.io.File f = new java.io.File(
                            dir, "persona.png");
                    if (f.isFile()) {
                        png = f;
                    }
                }
                if (txt == null) {
                    java.io.File f = new java.io.File(
                            dir, "persona.txt");
                    if (f.isFile()) {
                        txt = f;
                    }
                }
            }
            long pm = png == null ? -1 : png.lastModified();
            if (pm != lightPersonaPngMtime) {
                lightPersonaPngMtime = pm;
                lightPersonaBmp = null;
                if (png != null) {
                    android.graphics.Bitmap raw =
                            android.graphics.BitmapFactory
                                    .decodeFile(
                                            png.getAbsolutePath());
                    if (raw != null) {
                        lightPersonaBmp = circleBitmap(raw);
                    }
                }
            }
            long tm = txt == null ? -1 : txt.lastModified();
            if (tm != lightPersonaTxtMtime) {
                lightPersonaTxtMtime = tm;
                lightPersonaName = "";
                if (txt != null) {
                    byte[] buf = new byte[(int) Math.min(
                            txt.length(), 256)];
                    java.io.FileInputStream in =
                            new java.io.FileInputStream(txt);
                    int n = in.read(buf);
                    in.close();
                    if (n > 0) {
                        lightPersonaName = new String(
                                buf, 0, n, "UTF-8").trim();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static android.graphics.Bitmap circleBitmap(
            android.graphics.Bitmap src) {
        int w = src.getWidth(), h = src.getHeight();
        int side = Math.min(w, h);
        android.graphics.Bitmap sq =
                android.graphics.Bitmap.createBitmap(
                        src, (w - side) / 2, (h - side) / 2,
                        side, side);
        int size = 96;
        android.graphics.Bitmap out =
                android.graphics.Bitmap.createBitmap(size, size,
                        android.graphics.Bitmap.Config
                                .ARGB_8888);
        android.graphics.Canvas canvas =
                new android.graphics.Canvas(out);
        android.graphics.Paint paint =
                new android.graphics.Paint(
                        android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new android.graphics.BitmapShader(
                android.graphics.Bitmap.createScaledBitmap(
                        sq, size, size, true),
                android.graphics.Shader.TileMode.CLAMP,
                android.graphics.Shader.TileMode.CLAMP));
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        return out;
    }
    private final java.util.HashMap<String, String>
            lightAiTags = new java.util.HashMap<>();
    private String lightAiReqSig;
    // v693: 在途请求签名+时刻——同一签名还在等结果时
    // 不许重发（2026-11-28 22:55 实测：音乐单发请求
    // 慢回，开面板刷新又把同一签名发了一遍，两份结
    // 果前后脚回来、摘要连闪两遍）。
    // v708: 请求序号——每次真发出的分析请求 +1，结
    // 果带序号回来。摘要按序号认新旧：迟到的摘要只
    // 要比已采用的那份新就收下，不再按签名一刀切判
    // stale（Aicy 慢时请求排队超车，旧逻辑能把连串
    // 摘要全扔掉，wei 实测「有时候不会摘要」）。
    private int lightAiReqSeq;
    private int lightAiSummarySeq;
    private String lightAiInFlightSig;
    private long lightAiInFlightAt;
    // v796: 已采用过结果的签名集——同签名内容没
    // 变，结果必然一样，再发一遍纯属浪费（日志
    // 136 实锤同签名成对重复）。落盘 light_ai_
    // done.txt（与 today_line.txt 同目录同存法），
    // SystemUI 重启后仍记得；封顶 50 条先进先出。
    private final java.util.LinkedHashSet<String>
            lightAiDoneSigs =
            new java.util.LinkedHashSet<>();
    private boolean lightAiDoneLoaded;
    // v663: 已送去分析过的通知 key——AI 只认新面孔
    // （wei 定：有新通知了再触发）。
    private final java.util.HashSet<String>
            lightAiKnownKeys = new java.util.HashSet<>();
    // v709: 已分析内容指纹（key→标题+全文哈希），
    // 不随离栈/清空剪除（>200 条整表清空）——修
    // 「清空后同一条通知被应用重发，又当新面孔整
    // 轮重跑、摘要再生成一遍」（日志 22 实证）。
    private final java.util.HashMap<String, Integer>
            lightAiSeenHashes = new java.util.HashMap<>();
    // v709: 上次摘要边缘闪时刻——迟到/重启收下的
    // 摘要离上次闪不足 120 秒时只更新面板不再闪。
    private long lightAiLastFlashAt;
    // v665: 被手动删掉的下载卡 key——删了就别再被
    // 后续进度/重发拉回来（通知真撤时清名）。
    private final java.util.HashSet<String>
            lightDlDismissed = new java.util.HashSet<>();
    private Runnable lightAiDebounce;
    // v601: 信息卡片（本地解析）——收纳到的普通通知里
    // 认出火车票/机票/快递/账单的，在面板里成票面卡
    // 替代普通行（同码卡片口径）。按解析 id 存卡，
    // 另存通知 key -> 卡 id（行跳过、打开/移除联动）。
    // 持久化到 /sdcard/flymebobo/info_cards.txt，
    // SystemUI 重启后恢复（源通知可能已不在栈里，卡
    // 独立显示，靠卡上「删除」收）。
    private final java.util.LinkedHashMap<String,
            InfoParse.Card> lightInfoCards =
                    new java.util.LinkedHashMap<>();
    private final java.util.HashMap<String, String>
            lightInfoKeyToId = new java.util.HashMap<>();
    private boolean lightInfoLoaded;
    // v769: 已删信息卡名单（落盘 /sdcard/flymebobo/
    // info_deleted.txt）——用户亲手删掉的卡（检票/
    // 删除键）把身份记进来，所有落卡路径落卡前先
    // 查，命中不落。字段与清理口径见 noteInfoCard-
    // Deleted / pruneInfoDeleted。
    private static class InfoDeletedRec {
        String fp;
        String id;
        final java.util.ArrayList<String> keys =
                new java.util.ArrayList<>();
        long eventTime;
        long deletedAt;
    }

    private final java.util.ArrayList<InfoDeletedRec>
            lightInfoDeleted = new java.util.ArrayList<>();
    private boolean lightInfoDeletedLoaded;
    // v810: 已删信息卡的时光机快照（落盘 /sdcard/
    // flymebobo/info_timemachine.txt）——用户亲手
    // 删卡（删除键/删除签，不含「检票」）时除记已
    // 删名单外，再把卡的完整快照存一份进时光机当
    // 后悔药：时光机期间指纹照旧在已删名单里拦复
    // 活；点按快照行 = 恢复（卡落回面板、指纹摘
    // 名单）；左滑 = 真删（快照清掉、指纹留名单
    // 永久拦）。新→旧序（最新删的排最前）。
    private static class InfoTmRec {
        InfoParse.Card card;
        String srcKey;
        long deletedAt;
    }

    private final java.util.ArrayList<InfoTmRec>
            lightInfoTm = new java.util.ArrayList<>();
    private boolean lightInfoTmLoaded;
    // v605: 信息卡 AI 兜底+核对（wei 定：开了 AI 就
    // 启用，本地+AI 同时核对）——待核对队列（防抖批
    // 发）、已核对签名（key@postTime，防重复烧钱）。
    private final java.util.LinkedHashMap<String,
            NotifData> lightInfoAiPending =
                    new java.util.LinkedHashMap<>();
    private final java.util.HashSet<String>
            lightInfoAiChecked = new java.util.HashSet<>();
    private Runnable lightInfoAiDebounce;
    // v774: 核心分层挂起表——票类本地核心 <4 的卡
    // 先挂这里等 AI 确认（确认才落、否了作废、
    // 45 秒不回按现行口径兜底落卡），按通知 key
    // 存；计时器句柄同表存放便于取消。
    private final java.util.HashMap<String,
            InfoParse.Card> lightInfoHeldCards =
                    new java.util.HashMap<>();
    private final java.util.HashMap<String,
            Runnable> lightInfoHeldTimers =
                    new java.util.HashMap<>();
    // v593: 码卡片倒计时（原文写了有效期才有）的活引
    // 用与到期点，按 key 存，面板开时 1 秒一刷。
    private final java.util.HashMap<String,
            android.widget.TextView> lightCdTexts =
                    new java.util.HashMap<>();
    private final java.util.HashMap<String, View>
            lightCdFills = new java.util.HashMap<>();
    private final java.util.HashMap<String, View>
            lightCdSpaces = new java.util.HashMap<>();
    private final java.util.HashMap<String, Long>
            lightCdDeadline = new java.util.HashMap<>();
    private final java.util.HashMap<String, Long>
            lightCdTotal = new java.util.HashMap<>();
    private final Runnable lightCodeTickRunnable =
            new Runnable() {
                @Override
                public void run() {
                    if (!lightPanelAdded
                            || lightCdDeadline.isEmpty()) {
                        return;
                    }
                    updateLightCountdowns();
                    handler.postDelayed(this, 1000);
                }
            };

    /** v593: 倒计时一刷：文字「还剩 m:ss 过期」/「已
     * 过期」，细条按剩余比例缩。 */
    private void updateLightCountdowns() {
        long now = System.currentTimeMillis();
        for (java.util.Map.Entry<String, Long> e
                : lightCdDeadline.entrySet()) {
            String key = e.getKey();
            long remain = e.getValue() - now;
            android.widget.TextView t = lightCdTexts.get(key);
            if (t != null) {
                if (remain <= 0) {
                    t.setText("已过期");
                    t.setTextColor(Color.rgb(248, 113, 113));
                } else {
                    long sec = (remain + 999) / 1000;
                    t.setText("还剩 " + (sec / 60) + ":"
                            + String.format(
                                    java.util.Locale.US, "%02d",
                                    sec % 60) + " 过期");
                }
            }
            Long total = lightCdTotal.get(key);
            View fill = lightCdFills.get(key);
            View space = lightCdSpaces.get(key);
            if (total != null && total > 0 && fill != null
                    && space != null) {
                float frac = remain <= 0 ? 0f
                        : Math.min(1f, remain / (float) total);
                setLightWeight(fill, frac);
                setLightWeight(space, 1f - frac);
            }
        }
    }

    private static void setLightWeight(View v, float w) {
        android.widget.LinearLayout.LayoutParams lp =
                (android.widget.LinearLayout.LayoutParams)
                        v.getLayoutParams();
        if (lp.weight != w) {
            lp.weight = w;
            v.setLayoutParams(lp);
        }
    }
    private String lightMusicTitle;
    private String lightMusicArtist;
    private String lightMusicLyric;
    private android.graphics.Bitmap lightMusicArt;
    private long lightMusicPosMs;
    private long lightMusicDurMs;
    private boolean lightMusicPlaying;
    // v565: 收藏状态（会话真值优先，hasFavorite=false 时本地
    // 翻转兜底）与歌词跟随开关、封面取色缓存。
    private boolean lightMusicFavorite;
    private boolean lightMusicHasFavorite;
    private boolean lightLyricFollow;
    private int lightMusicTint;
    private android.graphics.Bitmap lightMusicTintSrc;
    // 应用名/图标缓存（按展示包名，推送还原后按真实包名）。
    private final java.util.HashMap<String, String> lightLabelCache =
            new java.util.HashMap<>();
    private final java.util.HashMap<String,
            android.graphics.drawable.Drawable> lightIconCache =
            new java.util.HashMap<>();

    /** v564: 轻气泡眼里的「普通通知」：音乐/下载/实况/导航/
     * 公交/来电都不是（与已移除收纳点的 isOrdinaryForCollect
     * 同口径）。 */
    private static boolean isOrdinaryForLight(NotifData d) {
        return d != null && d.pkg != null
                && !d.isMusic && !d.isDownload && !d.isLive
                && !d.isNavi && !d.isBus && !d.isCall;
    }

    /** v800: 模块自家 AI 类通知认亲（断自循环，wei
     * 07:24「一直都在弹心语」、日志 149 实锤）——今
     * 日心语的新句通知（渠道 today_line_notice）被
     * 当普通通知收进栈 → 栈变触发新 AI 请求 → 新摘
     * 要跟刷再生一句（v800 已下线跟刷，这是双保险
     * 的另一半）→ 又发一条自家通知，15–35 秒一轮、
     * 栈里自家条目越积越多（签名每轮都变，v796 去
     * 重拦不住）。落卡通知（ocr_card_notice；v806
     * 起新发的换成 ocr_card_notice2——渠道换
     * IMPORTANCE_HIGH 的新 id，旧 id 保留认亲防
     * 在途通知漏网）与行程提醒（info_remind）同为
     * 自家 AI 功能产物，
     * 进栈进签名只会让 AI 摘自己，一并同口径拦。
     * 认亲 = 包名 + 渠道 ID（两条投递路径都带
     * channelId）。被拦的通知本身照常显示、留在通
     * 知栏，只是模块不收自己。更新提示（flymebobo
     * _update）是正经自家通知，不在此列、维持现
     * 状；早报渠道 morning_report 只在经典模式发、
     * 轻气泡下不发系统通知，无需拦；主动提醒不发
     * 系统通知（只有边缘药丸闪），无此问题。 */
    private static boolean isOwnAiNotice(NotifData d) {
        if (d == null
                || !"com.chenan.flymebobo".equals(d.pkg)
                || d.channelId == null) {
            return false;
        }
        return "today_line_notice".equals(d.channelId)
                || "ocr_card_notice".equals(d.channelId)
                || "ocr_card_notice2".equals(d.channelId)
                || "info_remind".equals(d.channelId);
    }

    /** v564: 展示包名——推送服务送达的已还原真实来源时用
     * 真实包名取图标/名字，还原不到回退 pkg 本值。 */
    private static String lightDisplayPkg(NotifData d) {
        if (d != null && d.srcPkg != null && !d.srcPkg.isEmpty()) {
            return d.srcPkg;
        }
        return d == null ? null : d.pkg;
    }

    private String lightAppLabel(String pkg, NotifData d) {
        if (d != null && d.srcLabel != null
                && pkg != null && pkg.equals(d.srcPkg)) {
            return d.srcLabel;
        }
        if (pkg == null) {
            return "";
        }
        String cached = lightLabelCache.get(pkg);
        if (cached != null) {
            return cached;
        }
        String label = pkg;
        try {
            android.content.pm.PackageManager pm =
                    app.getPackageManager();
            android.content.pm.ApplicationInfo ai =
                    pm.getApplicationInfo(pkg, 0);
            CharSequence cs = pm.getApplicationLabel(ai);
            if (cs != null && cs.length() > 0) {
                label = cs.toString();
            }
        } catch (Throwable ignored) {
        }
        lightLabelCache.put(pkg, label);
        return label;
    }

    private android.graphics.drawable.Drawable lightAppIcon(
            String pkg, NotifData d) {
        if (pkg != null) {
            android.graphics.drawable.Drawable cached =
                    lightIconCache.get(pkg);
            if (cached != null) {
                return cached;
            }
            try {
                android.graphics.drawable.Drawable dr =
                        app.getPackageManager()
                                .getApplicationIcon(pkg);
                if (dr != null) {
                    lightIconCache.put(pkg, dr);
                    return dr;
                }
            } catch (Throwable ignored) {
            }
        }
        if (d != null && d.icon != null) {
            return new android.graphics.drawable.BitmapDrawable(
                    app.getResources(), d.icon);
        }
        return null;
    }

    /** v564: 相对时间（面板行右侧）：刚刚 / N分钟前 / N小时前。 */
    private static String lightAgoText(long postTime) {
        long diff = System.currentTimeMillis() - postTime;
        if (diff < 60_000L) {
            return "刚刚";
        }
        if (diff < 3600_000L) {
            return (diff / 60_000L) + "分钟前";
        }
        if (diff < 86400_000L) {
            return (diff / 3600_000L) + "小时前";
        }
        return (diff / 86400_000L) + "天前";
    }

    /** v750: 具体时间（收纳行右下小栈下行）：HH:mm；
     * 跨天加日期前缀，如「11月28日 23:05」。 */
    private static String lightClockText(long postTime) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(postTime);
        java.util.Calendar now = java.util.Calendar.getInstance();
        String hm = new java.text.SimpleDateFormat("HH:mm",
                java.util.Locale.US).format(
                        new java.util.Date(postTime));
        if (c.get(java.util.Calendar.YEAR)
                == now.get(java.util.Calendar.YEAR)
                && c.get(java.util.Calendar.DAY_OF_YEAR)
                        == now.get(java.util.Calendar.DAY_OF_YEAR)) {
            return hm;
        }
        return (c.get(java.util.Calendar.MONTH) + 1) + "月"
                + c.get(java.util.Calendar.DAY_OF_MONTH)
                + "日 " + hm;
    }

    /** v564: 普通通知入轻气泡收纳栈（popCapsule 的轻气泡
     * 分支调用，已在主线程）。同 key 替换、上限 20、溢出最老
     * 一条进时光机（回看栈）。 */
    // v572: 轻气泡 App 三栏（收纳 / 时光机）的镜像通道——
    // SystemUI 侧每次收纳栈 / 时光机栈 / 音乐变化后，把快照
    // 写到 /sdcard/flymebobo/light_mirror.txt 并广播，App
    // 侧两栏读它渲染（试验田 v0.3 同款路子）。格式：每行
    // 一条、制表符分隔、字段 URL 编码：
    //   V\t1 / S\t<场景中0/1> / M\t<播放中0/1>\t<歌名>\t<歌手>\t<包名>
    //   C\t<包名>\t<标题>\t<正文>\t<时间ms>（收纳，新→旧）
    //   R\t<同上>（时光机，新→旧）
    // 应用名与图标由 App 侧按包名自己解析，不进镜像。
    static final String ACTION_LIGHT_MIRROR =
            "com.chenan.flymebobo.LIGHT_MIRROR";
    private static final String LIGHT_MIRROR_PATH =
            "/sdcard/flymebobo/light_mirror.txt";

    private static String mirrorField(String s) {
        if (s == null) {
            return "";
        }
        try {
            return java.net.URLEncoder.encode(s, "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    private void writeLightMirror() {
        if (!FeatureFlags.lightMode) {
            return;
        }
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("V\t1\n");
            sb.append("S\t").append(sceneGuard != null
                    && sceneGuard.isSuppressed() ? 1 : 0)
                    .append('\n');
            if (lightMusicData != null) {
                sb.append("M\t")
                        .append(lightMusicPlaying ? 1 : 0)
                        .append('\t')
                        .append(mirrorField(lightMusicData.title))
                        .append('\t')
                        .append(mirrorField(lightMusicData.text))
                        .append('\t')
                        .append(mirrorField(lightMusicData.pkg))
                        .append('\n');
            }
            for (NotifData d : lightStack) {
                sb.append("C\t")
                        .append(mirrorField(lightDisplayPkg(d)))
                        .append('\t')
                        .append(mirrorField(d.title)).append('\t')
                        .append(mirrorField(d.text)).append('\t')
                        .append(d.postTime).append('\t')
                        .append(mirrorField(d.key)).append('\n');
            }
            for (NotifData d : recallStack) {
                sb.append("R\t")
                        .append(mirrorField(lightDisplayPkg(d)))
                        .append('\t')
                        .append(mirrorField(d.title)).append('\t')
                        .append(mirrorField(d.text)).append('\t')
                        .append(d.postTime).append('\t')
                        .append(mirrorField(d.key)).append('\n');
            }
            java.io.File dir = new java.io.File("/sdcard/flymebobo");
            if (!dir.exists()) {
                dir.mkdirs();
            }
            java.io.FileOutputStream fos =
                    new java.io.FileOutputStream(LIGHT_MIRROR_PATH);
            fos.write(sb.toString().getBytes("UTF-8"));
            fos.close();
            android.content.Intent mi =
                    new android.content.Intent(ACTION_LIGHT_MIRROR);
            mi.setPackage("com.chenan.flymebobo");
            app.sendBroadcast(mi);
        } catch (Throwable ignored) {
        }
    }

    /** v634: 按日流水——收纳到的新通知逐条追加到
     * /sdcard/flymebobo/journal-yyyy-MM-dd.txt（时间、
     * 包名、应用名、标题、正文、带码标记），保留 7
     * 天滚动删除。早报进程据此做昨日回顾统计。 */
    private static String lightJournalDay = "";

    /** v716: 流水写失败最近一次打日志的日期（一天最多打
     * 一行，防刷屏）。写侧现在是好的，这行是保险——将来
     * 写坏了能从日志直接看见，不用再靠猜。 */
    private static String lightJournalFailDay = "";

    private static String safeJ(String v) {
        return v == null ? "" : v.replace('\u0001', ' ')
                .replace('\n', ' ').replace('\r', ' ');
    }

    private void journalAppend(NotifData d) {
        try {
            long when = d.postTime > 0 ? d.postTime
                    : System.currentTimeMillis();
            String day = new java.text.SimpleDateFormat(
                    "yyyy-MM-dd", java.util.Locale.US)
                    .format(new java.util.Date(when));
            if (!day.equals(lightJournalDay)) {
                lightJournalDay = day;
                pruneJournalFiles();
            }
            String line = when + "\u0001" + safeJ(d.pkg)
                    + "\u0001"
                    + safeJ(lightAppLabel(
                            lightDisplayPkg(d), d))
                    + "\u0001" + safeJ(d.title)
                    + "\u0001" + safeJ(d.text)
                    + "\u0001" + (d.code != null ? "1" : "0")
                    + "\n";
            java.io.FileWriter w = new java.io.FileWriter(
                    new java.io.File(SettingsStore.DIR_PUBLIC
                            + "/journal-" + day + ".txt"),
                    true);
            w.write(line);
            w.close();
        } catch (Throwable t) {
            // v716: 写失败一天打一行（成功不打，太吵）。
            try {
                String today = new java.text.SimpleDateFormat(
                        "yyyy-MM-dd", java.util.Locale.US)
                        .format(new java.util.Date());
                if (!today.equals(lightJournalFailDay)) {
                    lightJournalFailDay = today;
                    FileLog.i("Journal write fail: "
                            + t.getClass().getSimpleName());
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private void pruneJournalFiles() {
        try {
            java.io.File[] fs = new java.io.File(
                    SettingsStore.DIR_PUBLIC).listFiles();
            if (fs == null) {
                return;
            }
            String cutoff = new java.text.SimpleDateFormat(
                    "yyyy-MM-dd", java.util.Locale.US)
                    .format(new java.util.Date(
                            System.currentTimeMillis()
                                    - 7L * 86400000L));
            for (java.io.File f : fs) {
                String n = f.getName();
                if (n.startsWith("journal-")
                        && n.endsWith(".txt")
                        && n.length() >= 22
                        && n.substring(8, 18)
                                .compareTo(cutoff) < 0) {
                    f.delete();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void lightCollect(final NotifData d) {
        // v800: 自家 AI 通知不收自己（断自循环，见
        // isOwnAiNotice）——不进栈、不进签名、不触
        // 发 AI 请求、不记流水。
        if (isOwnAiNotice(d)) {
            FileLog.i("Light intake skip own ai-notif ch="
                    + d.channelId);
            return;
        }
        if (d == null || !FeatureFlags.lightMode
                || !isOrdinaryForLight(d)) {
            return;
        }
        boolean wasUpdate = false;
        if (d.key != null) {
            java.util.Iterator<NotifData> it =
                    lightStack.iterator();
            while (it.hasNext()) {
                NotifData o = it.next();
                if (o != null && d.key.equals(o.key)) {
                    it.remove();
                    wasUpdate = true;
                }
            }
        }
        lightStack.addFirst(d);
        while (lightStack.size() > LIGHT_MAX) {
            NotifData old = lightStack.removeLast();
            if (old != null && old != d) {
                lightPushRecall(old);
            }
        }
        FileLog.i("Light collect pkg=" + d.pkg
                + " n=" + lightStack.size());
        // v634: 按日流水（昨日回顾的数据源）——只记
        // 新条目，同 key 更新不重复计。
        if (!wasUpdate) {
            journalAppend(d);
        }
        maybeMakeInfoCard(d);
        refreshLightDot();
        // v595: wei 定——安静规则设了「收纳」(EDGE，含走
        // 「全部应用」默认落到收纳的）的新通知直接进面
        // 板、只提示角标，不闪药丸；跟随的照旧闪。
        // v631: 消息提醒（wei 定版）——消息类应用且能
        // 认出发送者时，形象药丸报「X 给你发消息了」，
        // 取代到达闪；收纳档也照样报（只报谁、不露内
        // 容时无隐私问题）。其余仍按 v595 两档走。
        if (FeatureFlags.msgRemind && isLightMsgApp(d.pkg)
                && d.title != null
                && !d.title.trim().isEmpty()) {
            flashLightMsgRemind(d);
        } else if (AppRules.modeFor(d.pkg)
                == AppRules.EDGE) {
            FileLog.i("Light collect quiet pkg=" + d.pkg);
        } else {
            flashLightPill(d);
        }
        if (lightPanelAdded && !lightPanelRecallMode) {
            rebuildLightPanelRows();
        }
        writeLightMirror();
    }

    /** v578: 「音乐卡片」关时的音乐落点——按普通通知
     * 收纳，但音乐通知会同 key 反复重投（切歌/进度），
     * 已在栈的只原地更新内容、不重复闪药丸；新 key 入
     * 栈才闪一次（新会话到达）。 */
    private void lightCollectMusicOff(NotifData d) {
        if (d == null || d.key == null) {
            return;
        }
        for (NotifData o : lightStack) {
            if (o != null && d.key.equals(o.key)) {
                o.title = d.title;
                o.text = d.text;
                if (lightPanelAdded && !lightPanelRecallMode) {
                    rebuildLightPanelRows();
                }
                writeLightMirror();
                return;
            }
        }
        lightStack.addFirst(d);
        while (lightStack.size() > LIGHT_MAX) {
            NotifData old = lightStack.removeLast();
            if (old != null && old != d) {
                lightPushRecall(old);
            }
        }
        FileLog.i("Light collect(music as notif) pkg="
                + d.pkg + " n=" + lightStack.size());
        refreshLightDot();
        // v595: 同 lightCollect——规则是「收纳」的只提
        // 示角标，不闪药丸。
        if (AppRules.modeFor(d.pkg) != AppRules.EDGE) {
            flashLightPill(d);
        }
        if (lightPanelAdded && !lightPanelRecallMode) {
            rebuildLightPanelRows();
        }
        writeLightMirror();
    }

    /** v578: 「音乐卡片」开关翻动（XposedEntry 转发）——
     * 关：立即清音乐状态（面板音乐卡、歌词跟随、变色呼
     * 吸都收），之后的音乐走普通收纳；开：不预置状态，
     * 下一次音乐通知进来自然点亮卡片。 */
    public void onLightMusicCardChanged(final boolean on) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                FileLog.i("Light musicCard changed -> " + on);
                if (!on) {
                    String goneKey = lightMusicData != null
                            ? lightMusicData.key : null;
                    lightMusicData = null;
                    lightMusicArt = null;
                    lightMusicPlaying = false;
                    lightMusicFavorite = false;
                    lightMusicHasFavorite = false;
                    if (lightLyricFollow) {
                        lightLyricFollow = false;
                        FileLog.i("Light lyric off");
                        sendLightLyricListen(false, goneKey);
                    }
                    dismissLightSubPill();
                }
                refreshLightDot();
                if (lightPanelAdded && !lightPanelRecallMode) {
                    rebuildLightPanelRows();
                }
                writeLightMirror();
            }
        });
    }

    /** v598: 下载文案防闪（wei 录屏逐帧定位）——酷安
     * 这类源成对重投下载通知：一份全量文案（正在下载
     * 17% · 327MB/1.9GB）、一份简版（正在下载），卡面
     * 文案跟着来回跳，看到就是一闪。同一下载的文案只
     * 许换全、不许变短：新文案比旧的短且是旧的前缀时，
     * 保留旧文案。 */
    private static String lightDlTextGuard(String oldT,
            String newT) {
        if (newT == null) {
            return oldT;
        }
        if (oldT == null || oldT.isEmpty()) {
            return newT;
        }
        if (newT.length() < oldT.length()
                && oldT.startsWith(newT)) {
            return oldT;
        }
        return newT;
    }

    /** v599: 下载僵尸卡清扫（wei 04:29 截图+日志定
     * 位）——英雄联盟手游这类源 04:00:23 发了一条「0%」
     * 通知之后再也不更新、也不撤（下载在游戏内走，通
     * 知是摆设），卡在面板里挂了半小时。
     * v813: 退休口径改版（wei 2026-11-30 定：「下载判
     * 定一下，12s 没有刷新就自动去掉」）——阈值由 10
     * 分钟改 12 秒；且不再只靠 refreshLightDot 与开面
     * 板时顺带扫：lightDlSweepRunnable 在下载表非空时
     * 每 4 秒主动扫一遍，退休时面板开着由周期清扫方
     * 重建行、小签显隐走 refreshLightDot 收敛（本函
     * 数仍只动数据不动视图）。退休不进
     * lightDlDismissed——源头真恢复下载会重新发通
     * 知，卡会自己回来。
     * v814: 暂停中的卡跳过退休——暂停本就没有刷新，
     * 不是僵尸（见 lightDlTextPaused）。 */
    private boolean sweepStaleLightDownloads() {
        if (lightDownloads.isEmpty()) {
            return false;
        }
        boolean changed = false;
        long now = android.os.SystemClock.uptimeMillis();
        java.util.Iterator<String> it =
                lightDownloads.keySet().iterator();
        while (it.hasNext()) {
            String k = it.next();
            if (lightDlPaused.contains(k)) {
                continue;
            }
            Long seen = lightDlSeen.get(k);
            if (seen == null) {
                lightDlSeen.put(k, now);
                continue;
            }
            if (now - seen.longValue() > 12 * 1000L) {
                it.remove();
                lightDlPaused.remove(k);
                lightDlSeen.remove(k);
                lightDlBars.remove(k);
                lightDlTitles.remove(k);
                lightDlTexts.remove(k);
                lightDlPcts.remove(k);
                FileLog.i("Light download stale retire key="
                        + k);
                changed = true;
            }
        }
        return changed;
    }

    /** v576: 下载进轻气泡——不弹经典胶囊，存进下载表，
     * 面板里进今日卡中段下载页（见 buildPagerDownloadPage）；
     * 度细更新走 updateDownloadProgress 的广播，这里只
     * 管到达与整表刷新口径。新 key 才重建面板，已有 key
     * 原地刷卡片视图。 */
    private void lightDownloadIn(NotifData d) {
        if (d == null || d.key == null) {
            return;
        }
        // v665: 手动删过的卡不再回来。
        if (lightDlDismissed.contains(d.key)) {
            return;
        }
        boolean isNew = !lightDownloads.containsKey(d.key);
        if (isNew) {
            lightDownloads.put(d.key, d);
            FileLog.i("Light download in pkg=" + d.pkg);
            // v813: 新卡进表拉起 12 秒退休的周期清扫。
            handler.removeCallbacks(lightDlSweepRunnable);
            handler.postDelayed(lightDlSweepRunnable, 4000);
        } else {
            NotifData old = lightDownloads.get(d.key);
            if (old != null && old != d) {
                old.title = lightDlTextGuard(old.title,
                        d.title);
                old.text = lightDlTextGuard(old.text, d.text);
                if (d.downloadPct >= 0) {
                    old.downloadPct = d.downloadPct;
                }
            }
        }
        lightDlSeen.put(d.key,
                android.os.SystemClock.uptimeMillis());
        lightDlLatestAt = System.currentTimeMillis();
        // v652: 完成通知换 key 直达时也排撤卡。
        NotifData cur = lightDownloads.get(d.key);
        // v814: 按合并后的文案对账暂停状态。
        if (cur != null) {
            lightDlSyncPaused(d.key,
                    lightDlTextPaused(cur.title,
                            cur.text));
        }
        if (lightDlLooksComplete(cur)) {
            scheduleLightDownloadDoneRemove(d.key);
        }
        refreshLightDot();
        if (lightPanelAdded && !lightPanelRecallMode) {
            if (isNew) {
                rebuildLightPanelRows();
            } else {
                updateLightDownloadViews(d.key);
            }
        }
    }

    /** v576: 进度广播（NS 的下载 tick）在轻气泡下的落
     * 点：更新下载表 + 面板卡原地刷新；完成时先把完成文
     * 案亮出来，3 秒后撤卡（同经典 v242 口径）。 */
    private void lightDownloadProgress(String key, String title,
            String text, int pct, boolean completed) {
        NotifData d = lightDownloads.get(key);
        if (d == null) {
            return;
        }
        d.title = lightDlTextGuard(d.title, title);
        d.text = lightDlTextGuard(d.text, text);
        // v814: 进度广播带的文案同样过暂停判定。
        lightDlSyncPaused(key,
                lightDlTextPaused(d.title, d.text));
        lightDlLatestAt = System.currentTimeMillis();
        lightDlSeen.put(key,
                android.os.SystemClock.uptimeMillis());
        if (pct >= 0) {
            d.downloadPct = pct;
        }
        if (lightPanelAdded && !lightPanelRecallMode) {
            updateLightDownloadViews(key);
        }
        if (completed) {
            scheduleLightDownloadDoneRemove(key);
        }
    }

    /** v814: 下载暂停判定（wei 2026-11-30 点头加）
     * ——标题/正文命中暂停文案即判暂停，信号词集中
     * 在此：中文「已暂停」「暂停」、英文「Paused」。
     * 通知 action 按钮（继续/恢复）这条信号在
     * SystemUI 进气口拿不到（onNotification 只递
     * NotifData，没有 SBN），不硬造通道，只靠文案。 */
    private static boolean lightDlTextPaused(
            String title, String text) {
        String[] words = {"已暂停", "暂停", "Paused",
                "paused"};
        for (String w : words) {
            if ((title != null && title.contains(w))
                    || (text != null
                            && text.contains(w))) {
                return true;
            }
        }
        return false;
    }

    /** v814: 暂停状态对账——状态翻转时进/出各记
     * 一行日志，返回当前是否暂停中。 */
    private boolean lightDlSyncPaused(String key,
            boolean paused) {
        if (key == null) {
            return false;
        }
        if (paused) {
            if (lightDlPaused.add(key)) {
                FileLog.i("Light download paused key="
                        + key);
            }
            return true;
        }
        if (lightDlPaused.remove(key)) {
            FileLog.i("Light download resumed key="
                    + key);
        }
        return false;
    }

    /** v814: 下载卡状态文案——暂停中且源文案没带
     * 暂停字样时显「已暂停」（不再露冻结的速度/剩
     * 余时间）；源文案已带就不改，原样显示。 */
    private String lightDlDisplayText(String key,
            NotifData d) {
        if (key != null && lightDlPaused.contains(key)
                && !lightDlTextPaused(d.title, d.text)) {
            return "已暂停";
        }
        return d.text != null ? d.text : "";
    }

    /** v652: 完成文案判定（与 NS isDownloadComplete
     * 同口径关键词）。v664: 已取消/失败也算结束
     * （wei 定：跟完成同等待遇，3 秒撤卡）——商店
     * 取消后不撤通知时卡不会赖着。 */
    private static boolean lightDlLooksComplete(
            NotifData d) {
        if (d == null) {
            return false;
        }
        if (d.downloadPct >= 100) {
            return true;
        }
        String[] words = {"下载完成", "安装完成",
                "已完成", "下载完毕", "已下载", "下载成功",
                "已取消", "下载失败", "安装失败", "下载出错"};
        for (String w : words) {
            if ((d.title != null && d.title.contains(w))
                    || (d.text != null
                            && d.text.contains(w))) {
                return true;
            }
        }
        return false;
    }

    /** v652: 完成撤卡排期（3 秒后，同经典 v242
     * 口径）——同一 key 只排一次。完成信号有两条
     * 路：进度 tick 的 completed，和完成通知换新
     * key 直达 lightDownloadIn（后者以前没人撤，
     * 卡在 100% 永驻，wei 报）。 */
    private void scheduleLightDownloadDoneRemove(
            final String key) {
        if (key == null
                || !lightDlDonePending.add(key)) {
            return;
        }
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                lightDlDonePending.remove(key);
                lightDlPaused.remove(key);
                if (lightDownloads.remove(key) != null) {
                    FileLog.i("Light download done remove");
                    refreshLightDot();
                    if (lightPanelAdded
                            && !lightPanelRecallMode) {
                        rebuildLightPanelRows();
                    }
                }
            }
        }, 3000);
    }

    /** v576: 面板下载卡原地刷新（标题/状态/进度条/百分比）。
     * v590: 全部字段先比对再写——tick 每 500ms 一发，值
     * 没变也 setText 会让文字重绘一遍，录屏里就是闪。 */
    private void updateLightDownloadViews(String key) {
        NotifData d = lightDownloads.get(key);
        if (d == null) {
            return;
        }
        android.widget.TextView t = lightDlTitles.get(key);
        if (t != null) {
            String nt = d.title != null ? d.title : "";
            if (!nt.contentEquals(t.getText())) {
                t.setText(nt);
            }
        }
        android.widget.TextView x = lightDlTexts.get(key);
        if (x != null) {
            // v814: 暂停中显「已暂停」（源文案已带则不改）。
            String nx = lightDlDisplayText(key, d);
            if (!nx.contentEquals(x.getText())) {
                x.setText(nx);
            }
        }
        android.widget.ProgressBar b = lightDlBars.get(key);
        if (b != null && d.downloadPct >= 0
                && b.getProgress() != d.downloadPct) {
            b.setProgress(d.downloadPct);
        }
        android.widget.TextView p = lightDlPcts.get(key);
        if (p != null) {
            String np = d.downloadPct >= 0
                    ? d.downloadPct + "%" : "";
            if (!np.contentEquals(p.getText())) {
                p.setText(np);
            }
        }
    }

    // v591: 出示页（取件/取餐码全屏大码）的窗口引用。
    private android.widget.FrameLayout lightStageRoot;

    /** v591: 码的种类色——验证码蓝、取件绿、取餐橙
     * （预览定稿）。 */
    private static int lightCodeAccent(NotifData d) {
        if (d != null && d.isPickupCode) {
            if ("取餐码".equals(d.codeLabel)) {
                return Color.rgb(234, 88, 12);
            }
            return Color.rgb(22, 163, 74);
        }
        return Color.rgb(59, 130, 246);
    }

    private static String lightCodeKind(NotifData d) {
        if (d != null && d.codeLabel != null
                && !d.codeLabel.isEmpty()) {
            return d.codeLabel;
        }
        return d != null && d.isPickupCode ? "取件码" : "验证码";
    }

    /** v591: 打码时码的展示形：等长圆点。 */
    private static String lightCodeMasked(String code) {
        if (code == null || code.isEmpty()) {
            return "••••••";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < code.length(); i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append('•');
        }
        return sb.toString();
    }

    /** v591: 手动复制（卡上按钮/出示页）——显式动作，
     * 不过自动复制开关；打码时 Toast 不露码，剪贴板
     * 里永远是真码（经典同口径）。 */
    private void copyCodeManual(String code) {
        if (code == null || app == null) {
            return;
        }
        try {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager)
                    app.getSystemService(
                            android.content.Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(
                        android.content.ClipData.newPlainText(
                                "验证码", code));
                android.widget.Toast.makeText(app,
                        PrivacyMask.shouldMask(app)
                                ? "已复制" : "验证码 " + code
                                        + " 已复制",
                        android.widget.Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
        }
    }

    /** v591: 码卡片——音乐卡之下、普通行之上的置顶卡。
     * v592: 按预览定稿重排（wei 对照截图指出不一样）：
     * 卡面带种类色描边、头部「应用名 · 种类」+ 右侧
     * 时间、绿色状态药丸一行、码居中特大、原文一行、
     * 底部双大按钮（主按钮实心种类色 + 看原文描边）。
     * 点卡身同点行（打开并进时光机）；长按出内嵌菜
     * 单；场景只读时动作全灭、只看。v593 起带倒计
     * 时：原文写明有效期（parseCodeValidityMs）才显
     * 示，按到达时间 + 有效期真走秒，认不出不显示。 */
    private View buildLightCodeCard(final NotifData d) {
        final boolean masked = PrivacyMask.shouldMask(app);
        final int accent = lightCodeAccent(d);
        android.widget.LinearLayout card =
                new android.widget.LinearLayout(app);
        card.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        if (lpWhite()) {
            bg.setColor(
                    Color.rgb(248, 250, 252));
        } else {
            bg.setColor(Color.argb(242,
                    Color.red(accent) / 6 + 22,
                    Color.green(accent) / 6 + 26,
                    Color.blue(accent) / 6 + 40));
        }
        bg.setStroke(dp(1), Color.argb(190,
                Color.red(accent), Color.green(accent),
                Color.blue(accent)));
        bg.setCornerRadius(dp(14));
        card.setBackground(bg);
        card.setPadding(dp(14), dp(11), dp(14), dp(12));
        android.widget.LinearLayout.LayoutParams cardLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        cardLp.bottomMargin = dp(8);
        card.setLayoutParams(cardLp);
        // 头部：图标 + 「应用名 · 种类」+ 右侧时间。
        android.widget.LinearLayout head =
                new android.widget.LinearLayout(app);
        head.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.ImageView icon =
                new android.widget.ImageView(app);
        String dpkg = lightDisplayPkg(d);
        if (d.largeIcon != null) {
            icon.setImageBitmap(d.largeIcon);
            icon.setScaleType(
                    android.widget.ImageView.ScaleType
                            .CENTER_CROP);
        } else {
            android.graphics.drawable.Drawable dr =
                    lightAppIcon(dpkg, d);
            if (dr != null) {
                icon.setImageDrawable(dr);
            }
        }
        icon.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        dp(28), dp(28)));
        head.addView(icon);
        android.widget.TextView who =
                new android.widget.TextView(app);
        who.setText(lightAppLabel(dpkg, d) + " · "
                + lightCodeKind(d));
        who.setTextSize(13);
        who.setTextColor(lpTitleC());
        who.setSingleLine(true);
        who.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        android.widget.LinearLayout.LayoutParams whoLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT, 1f);
        whoLp.leftMargin = dp(9);
        who.setLayoutParams(whoLp);
        head.addView(who);
        android.widget.TextView ago =
                new android.widget.TextView(app);
        ago.setText(lightAgoText(d.postTime));
        ago.setTextSize(11);
        ago.setTextColor(lpAgoC());
        head.addView(ago);
        card.addView(head);
        // 状态药丸：验证码已自动复制 / 取件带柜号。
        String pillText = null;
        if (!d.isPickupCode && FeatureFlags.autoCopyCode) {
            pillText = "✓ 已自动复制，去粘贴就行";
        } else if (d.isPickupCode && d.cabinet != null
                && !d.cabinet.isEmpty()) {
            pillText = "柜号 · " + d.cabinet;
        }
        if (pillText != null) {
            android.widget.LinearLayout pillRow =
                    new android.widget.LinearLayout(app);
            android.widget.LinearLayout.LayoutParams prLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams
                                    .MATCH_PARENT,
                            android.widget.LinearLayout.LayoutParams
                                    .WRAP_CONTENT);
            prLp.topMargin = dp(9);
            pillRow.setLayoutParams(prLp);
            android.widget.TextView pill =
                    new android.widget.TextView(app);
            pill.setText(pillText);
            pill.setTextSize(11.5f);
            pill.setTextColor(Color.rgb(34, 197, 94));
            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setColor(Color.argb(38, 34, 197, 94));
            pillBg.setCornerRadius(dp(999));
            pill.setBackground(pillBg);
            pill.setPadding(dp(10), dp(4), dp(10), dp(4));
            pillRow.addView(pill);
            card.addView(pillRow);
        }
        // 码：居中特大（预览的视觉主角）。
        android.widget.TextView code =
                new android.widget.TextView(app);
        code.setText(masked ? lightCodeMasked(d.code) : d.code);
        code.setTextSize(40);
        code.setTypeface(code.getTypeface(),
                android.graphics.Typeface.BOLD);
        code.setLetterSpacing(0.2f);
        code.setTextColor(lpTitleC());
        code.setGravity(Gravity.CENTER);
        code.setSingleLine(true);
        android.widget.LinearLayout.LayoutParams cdLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        cdLp.topMargin = dp(10);
        code.setLayoutParams(cdLp);
        card.addView(code);
        // 原文一行（真实通知正文，居中、超长省略）。
        // v840: 打码时同走打码（高-8）——此前大码是
        // 圆点、这一行却是明文，锁屏/录屏下整卡被
        // 一行字绕过。正文含码的把码替换成圆点串；
        // 不含码原文的整行按隐藏文案。
        if (d.text != null && !d.text.isEmpty()) {
            android.widget.TextView ctx =
                    new android.widget.TextView(app);
            ctx.setText(masked
                    ? (d.code != null && !d.code.isEmpty()
                            && d.text.contains(d.code)
                            ? d.text.replace(d.code,
                                    lightCodeMasked(d.code))
                            : PrivacyMask.HIDDEN_TEXT)
                    : d.text);
            ctx.setTextSize(11.5f);
            ctx.setTextColor(lpTextC());
            ctx.setGravity(Gravity.CENTER);
            ctx.setSingleLine(true);
            ctx.setEllipsize(
                    android.text.TextUtils.TruncateAt.END);
            android.widget.LinearLayout.LayoutParams cxLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams
                                    .MATCH_PARENT,
                            android.widget.LinearLayout.LayoutParams
                                    .WRAP_CONTENT);
            cxLp.topMargin = dp(6);
            ctx.setLayoutParams(cxLp);
            card.addView(ctx);
        }
        // v593: 倒计时（原文写明有效期才有）——「还剩
        // m:ss 过期」+ 一条细进度条，面板开时每秒刷。
        long validityMs = parseCodeValidityMs(d.title, d.text);
        if (validityMs > 0 && d.key != null) {
            android.widget.TextView cd =
                    new android.widget.TextView(app);
            cd.setTextSize(11.5f);
            cd.setTextColor(lpTextC());
            cd.setGravity(Gravity.CENTER);
            android.widget.LinearLayout.LayoutParams cdLp2 =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams
                                    .MATCH_PARENT,
                            android.widget.LinearLayout.LayoutParams
                                    .WRAP_CONTENT);
            cdLp2.topMargin = dp(6);
            cd.setLayoutParams(cdLp2);
            card.addView(cd);
            android.widget.LinearLayout track =
                    new android.widget.LinearLayout(app);
            track.setOrientation(
                    android.widget.LinearLayout.HORIZONTAL);
            GradientDrawable trackBg = new GradientDrawable();
            trackBg.setColor(lpWhite()
                    ? Color.rgb(226, 232, 240)
                    : Color.argb(50, 255, 255, 255));
            trackBg.setCornerRadius(dp(999));
            track.setBackground(trackBg);
            android.widget.LinearLayout.LayoutParams trLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams
                                    .MATCH_PARENT, dp(3));
            trLp.topMargin = dp(5);
            track.setLayoutParams(trLp);
            View fill = new View(app);
            GradientDrawable fillBg = new GradientDrawable();
            fillBg.setColor(accent);
            fillBg.setCornerRadius(dp(999));
            fill.setBackground(fillBg);
            track.addView(fill, new android.widget.LinearLayout
                    .LayoutParams(0,
                            android.widget.LinearLayout.LayoutParams
                                    .MATCH_PARENT, 1f));
            View space = new View(app);
            track.addView(space, new android.widget.LinearLayout
                    .LayoutParams(0,
                            android.widget.LinearLayout.LayoutParams
                                    .MATCH_PARENT, 0f));
            card.addView(track);
            lightCdTexts.put(d.key, cd);
            lightCdFills.put(d.key, fill);
            lightCdSpaces.put(d.key, space);
            lightCdDeadline.put(d.key,
                    d.postTime + validityMs);
            lightCdTotal.put(d.key, validityMs);
        }
        // 双大按钮：主按钮实心种类色，次按钮描边。
        android.widget.LinearLayout btns =
                new android.widget.LinearLayout(app);
        btns.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        android.widget.LinearLayout.LayoutParams btLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        btLp.topMargin = dp(12);
        btns.setLayoutParams(btLp);
        android.widget.TextView main =
                new android.widget.TextView(app);
        main.setText(d.isPickupCode ? "出示大码"
                : "复制" + lightCodeKind(d));
        main.setTextSize(14);
        main.setTextColor(Color.WHITE);
        main.setTypeface(main.getTypeface(),
                android.graphics.Typeface.BOLD);
        main.setGravity(Gravity.CENTER);
        GradientDrawable mainBg = new GradientDrawable();
        mainBg.setColor(accent);
        mainBg.setCornerRadius(dp(10));
        main.setBackground(mainBg);
        main.setPadding(dp(10), dp(11), dp(10), dp(11));
        btns.addView(main, new android.widget.LinearLayout
                .LayoutParams(0,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT, 1f));
        android.widget.TextView orig =
                new android.widget.TextView(app);
        orig.setText("看原文");
        orig.setTextSize(14);
        orig.setTextColor(lpTitleC());
        orig.setGravity(Gravity.CENTER);
        GradientDrawable origBg = new GradientDrawable();
        origBg.setColor(Color.TRANSPARENT);
        origBg.setStroke(dp(1), lpWhite()
                ? Color.rgb(203, 213, 225)
                : Color.argb(120, 255, 255, 255));
        origBg.setCornerRadius(dp(10));
        orig.setBackground(origBg);
        orig.setPadding(dp(10), dp(11), dp(10), dp(11));
        android.widget.LinearLayout.LayoutParams orLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT, 1f);
        orLp.leftMargin = dp(10);
        orig.setLayoutParams(orLp);
        btns.addView(orig);
        card.addView(btns);
        if (!lightPanelReadOnly) {
            main.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (d.isPickupCode) {
                        showLightCodeStage(d);
                    } else {
                        copyCodeManual(d.code);
                    }
                }
            });
            orig.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    lightOpenItem(d);
                }
            });
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    lightOpenItem(d);
                }
            });
            card.setOnLongClickListener(
                    new View.OnLongClickListener() {
                        @Override
                        public boolean onLongClick(View v) {
                            toggleLightInlineMenu(card, d);
                            return true;
                        }
                    });
        }
        FileLog.i("Light code card pkg=" + d.pkg
                + " kind=" + lightCodeKind(d)
                + " masked=" + masked);
        return card;
    }

    /** v591: 出示页——全屏白页、大码居中、窗口亮度拉
     * 满，给柜机/店员看；点任意处关闭。打码时只显示
     * 圆点（复制键仍复制真码）。不画假条码：柜机真要
     * 扫码的场景，码本身是给人读的数字/字母。 */
    private void showLightCodeStage(final NotifData d) {
        if (app == null || wm == null || d == null
                || d.code == null) {
            return;
        }
        dismissLightCodeStage();
        final boolean masked = PrivacyMask.shouldMask(app);
        final int accent = lightCodeAccent(d);
        lightStageRoot = new android.widget.FrameLayout(app);
        lightStageRoot.setBackgroundColor(Color.WHITE);
        android.widget.LinearLayout col =
                new android.widget.LinearLayout(app);
        col.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        android.widget.FrameLayout.LayoutParams colLp =
                new android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.FrameLayout.LayoutParams
                                .WRAP_CONTENT);
        colLp.gravity = Gravity.CENTER;
        colLp.leftMargin = dp(28);
        colLp.rightMargin = dp(28);
        col.setLayoutParams(colLp);
        android.widget.TextView who =
                new android.widget.TextView(app);
        who.setText(lightAppLabel(lightDisplayPkg(d), d)
                + " · " + lightCodeKind(d));
        who.setTextSize(15);
        who.setTextColor(Color.rgb(100, 116, 139));
        who.setGravity(Gravity.CENTER);
        col.addView(who);
        android.widget.TextView big =
                new android.widget.TextView(app);
        big.setText(masked ? lightCodeMasked(d.code) : d.code);
        big.setTextSize(52);
        big.setTypeface(android.graphics.Typeface.MONOSPACE,
                android.graphics.Typeface.BOLD);
        big.setLetterSpacing(0.08f);
        big.setTextColor(Color.rgb(15, 23, 42));
        big.setGravity(Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams bigLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        bigLp.topMargin = dp(18);
        big.setLayoutParams(bigLp);
        col.addView(big);
        if (d.cabinet != null && !d.cabinet.isEmpty()) {
            android.widget.TextView cab =
                    new android.widget.TextView(app);
            cab.setText("柜号 · " + d.cabinet);
            cab.setTextSize(17);
            cab.setTextColor(Color.rgb(51, 65, 85));
            cab.setGravity(Gravity.CENTER);
            android.widget.LinearLayout.LayoutParams cbLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams
                                    .MATCH_PARENT,
                            android.widget.LinearLayout.LayoutParams
                                    .WRAP_CONTENT);
            cbLp.topMargin = dp(10);
            cab.setLayoutParams(cbLp);
            col.addView(cab);
        }
        if (masked) {
            android.widget.TextView mh =
                    new android.widget.TextView(app);
            mh.setText("按隐私设置已打码 · 复制按钮仍可复制真码");
            mh.setTextSize(12);
            mh.setTextColor(Color.rgb(148, 163, 184));
            mh.setGravity(Gravity.CENTER);
            android.widget.LinearLayout.LayoutParams mhLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams
                                    .MATCH_PARENT,
                            android.widget.LinearLayout.LayoutParams
                                    .WRAP_CONTENT);
            mhLp.topMargin = dp(12);
            mh.setLayoutParams(mhLp);
            col.addView(mh);
        }
        android.widget.LinearLayout btns =
                new android.widget.LinearLayout(app);
        btns.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams btLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        btLp.topMargin = dp(30);
        btns.setLayoutParams(btLp);
        android.widget.TextView copy =
                new android.widget.TextView(app);
        copy.setText("复制");
        copy.setTextSize(14);
        copy.setTextColor(Color.WHITE);
        copy.setTypeface(copy.getTypeface(),
                android.graphics.Typeface.BOLD);
        copy.setGravity(Gravity.CENTER);
        GradientDrawable copyBg = new GradientDrawable();
        copyBg.setColor(accent);
        copyBg.setCornerRadius(dp(999));
        copy.setBackground(copyBg);
        copy.setPadding(dp(26), dp(10), dp(26), dp(10));
        copy.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                copyCodeManual(d.code);
            }
        });
        btns.addView(copy);
        android.widget.TextView close =
                new android.widget.TextView(app);
        close.setText("关闭");
        close.setTextSize(14);
        close.setTextColor(Color.rgb(51, 65, 85));
        close.setGravity(Gravity.CENTER);
        GradientDrawable closeBg = new GradientDrawable();
        closeBg.setColor(Color.rgb(241, 245, 249));
        closeBg.setCornerRadius(dp(999));
        close.setBackground(closeBg);
        close.setPadding(dp(26), dp(10), dp(26), dp(10));
        android.widget.LinearLayout.LayoutParams clLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        clLp.leftMargin = dp(14);
        close.setLayoutParams(clLp);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissLightCodeStage();
            }
        });
        btns.addView(close);
        col.addView(btns);
        lightStageRoot.addView(col);
        lightStageRoot.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dismissLightCodeStage();
                    }
                });
        WindowManager.LayoutParams lp = new WindowManager
                .LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.TYPE_SYSTEM_ERROR,
                        WindowManager.LayoutParams
                                .FLAG_LAYOUT_IN_SCREEN
                                | WindowManager.LayoutParams
                                        .FLAG_LAYOUT_NO_LIMITS,
                        PixelFormat.TRANSLUCENT);
        lp.setTitle("flymebobo-lightstage");
        lp.screenBrightness = 1f;
        try {
            wm.addView(lightStageRoot, lp);
        } catch (Throwable t) {
            lightStageRoot = null;
            return;
        }
        FileLog.i("Light code stage pkg=" + d.pkg
                + " masked=" + masked);
    }

    private void dismissLightCodeStage() {
        if (lightStageRoot != null && wm != null) {
            try {
                wm.removeViewImmediate(lightStageRoot);
            } catch (Throwable ignored) {
            }
        }
        lightStageRoot = null;
    }

    /** v564: 从收纳栈摘一条（引用或同 key）。摘到才刷新。 */
    private boolean lightRemove(NotifData d) {
        if (d == null) {
            return false;
        }
        boolean removed = false;
        java.util.Iterator<NotifData> it = lightStack.iterator();
        while (it.hasNext()) {
            NotifData o = it.next();
            if (o == d || (o != null && d.key != null
                    && d.key.equals(o.key))) {
                it.remove();
                removed = true;
                break;
            }
        }
        if (removed) {
            FileLog.i("Light remove pkg=" + d.pkg
                    + " n=" + lightStack.size());
            refreshLightDot();
            if (lightPanelAdded && !lightPanelRecallMode) {
                rebuildLightPanelRows();
            }
            writeLightMirror();
        }
        return removed;
    }

    /** v564: 轻气泡版入回看——与原经典入栈同栈同口径
     * （同 key 去重、上限 RECALL_MAX、armRecallTimer 统一
     * 过期），只是闸门换成 lightMode（经典回看胶囊开关关着
     * 时轻气泡的「时光机」照样工作，面板里读的是同一个
     * recallStack）。排除类型与原经典入栈一致。 */
    private void lightPushRecall(NotifData d) {
        lightPushRecall(d, false);
    }

    private void lightPushRecall(NotifData d,
            boolean keepInfoCard) {
        if (d == null || !FeatureFlags.lightMode || d.recalled) {
            return;
        }
        // v601: 进时光机的通知若成过信息卡，卡联动收
        // （提醒一并取消）。v649: 全部清除时例外——
        // 票务卡不是普通通知，不跟着清，提醒也留着。
        if (!keepInfoCard) {
            removeInfoCardForKey(d.key);
        }
        if (d.isMusic || d.isDownload || d.isLive || d.isNavi
                || d.isBus || d.isCall) {
            return;
        }
        if (d.key != null) {
            java.util.Iterator<NotifData> it =
                    recallStack.iterator();
            while (it.hasNext()) {
                NotifData o = it.next();
                if (o != null && d.key.equals(o.key)) {
                    it.remove();
                }
            }
        }
        recallStack.addFirst(d);
        while (recallStack.size() > RECALL_MAX) {
            recallStack.removeLast();
        }
        FileLog.i("Light recall push pkg=" + d.pkg
                + " n=" + recallStack.size());
        armRecallTimer();
        if (lightPanelAdded && lightPanelRecallMode) {
            rebuildLightPanelRows();
        }
        writeLightMirror();
    }

    /** v564: 点行打开应用——先试通知自带的 contentIntent
     * （通知已被系统侧撤除时它会被回收、send 抛异常），
     * 失效就拉起该应用主界面兜底（试验田 v0.2 定版口径）。
     * v571: 打开方式是通用元素（wei 定）——不再裸 send /
     * 裸 startActivity，改走经典同款打开通道（openPending
     * Intent / openIntent），小窗还是全屏看通用设置
     * miniwindow（默认小窗）。 */
    private void lightFireOpen(NotifData d) {
        if (d == null) {
            return;
        }
        if (d.contentIntent != null) {
            boolean ok = false;
            try {
                ok = openPendingIntent(d.contentIntent, d.pkg,
                        FeatureFlags.miniwindow);
            } catch (Throwable ignored) {
            }
            if (ok) {
                FileLog.i("Light open pkg=" + d.pkg
                        + " via=pi mini="
                        + FeatureFlags.miniwindow);
                return;
            }
            FileLog.i("Light open FAIL pkg=" + d.pkg + " pi");
        }
        String pkg = lightDisplayPkg(d);
        try {
            android.content.Intent launch =
                    app.getPackageManager()
                            .getLaunchIntentForPackage(pkg);
            if (launch != null
                    && openIntent(launch,
                            FeatureFlags.miniwindow)) {
                FileLog.i("Light open pkg=" + d.pkg
                        + " via=launch mini="
                        + FeatureFlags.miniwindow);
                return;
            }
            FileLog.i("Light open FAIL pkg=" + d.pkg
                    + " launch");
        } catch (Throwable t) {
            FileLog.i("Light open FAIL pkg=" + d.pkg
                    + " launch: " + t);
        }
    }

    /** v575: 点开的就是正在闪的那条 → 立即停闪收回
     * （wei：新通知点开后立即收纳、不要再继续闪烁）。
     * 主药丸走 pulse 收尾，副药丸走 sub 收尾，各自会把
     * 小签/呼吸点按当前栈状态摆正。 */
    private void stopLightFlashFor(NotifData d) {
        if (d == null || d.key == null) {
            return;
        }
        if (d.key.equals(lightFlashKey)) {
            handler.removeCallbacks(lightPulseEndRunnable);
            lightPulseEndRunnable.run();
            FileLog.i("Light flash stop on open pkg=" + d.pkg);
        }
        if (d.key.equals(lightSubFlashKey)) {
            lightSubEndRunnable.run();
            FileLog.i("Light subflash stop on open pkg="
                    + d.pkg);
        }
    }

    /** v564: 面板点行（收纳视图）：出栈 → 进时光机 → 开应用。 */
    private void lightOpenItem(NotifData d) {
        if (d == null) {
            return;
        }
        stopLightFlashFor(d);
        lightRemove(d);
        lightPushRecall(d);
        noteTodayHandled(1);
        dismissLightPanel();
        lightFireOpen(d);
    }

    /** v575: App 收纳页点行（广播按 key 转入）——与面板
     * 点行完全同路：出栈、进时光机、停闪、按打开方式开。 */
    public void lightOpenByKey(final String key) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (key == null) {
                    return;
                }
                for (NotifData d : lightStack) {
                    if (key.equals(d.key)) {
                        lightOpenItem(d);
                        return;
                    }
                }
                FileLog.i("Light openByKey miss");
            }
        });
    }

    /** v575: App 时光机页点行（广播按 key 转入）。 */
    public void lightRecallOpenByKey(final String key) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (key == null) {
                    return;
                }
                for (NotifData d : recallStack) {
                    if (key.equals(d.key)) {
                        lightRecallOpen(d);
                        return;
                    }
                }
                FileLog.i("Light recallOpenByKey miss");
            }
        });
    }

    /** v564: 时光机点行：出回看栈 → 开应用（不再二次入栈）。 */
    private void lightRecallOpen(NotifData d) {
        if (d == null) {
            return;
        }
        recallStack.remove(d);
        noteTodayHandled(1);
        FileLog.i("Light recall pop pkg=" + d.pkg
                + " left=" + recallStack.size());
        armRecallTimer();
        writeLightMirror();
        dismissLightPanel();
        lightFireOpen(d);
    }

    /** v564: 时光机左滑：彻底删除，不再回来。 */
    private void lightRecallDrop(NotifData d) {
        if (d == null) {
            return;
        }
        if (recallStack.remove(d)) {
            noteTodayHandled(1);
            FileLog.i("Light recall drop pkg=" + d.pkg
                    + " left=" + recallStack.size());
            armRecallTimer();
            if (lightPanelAdded) {
                if (recallStack.isEmpty()
                        && lightInfoTm.isEmpty()
                        && lightPanelRecallMode) {
                    lightPanelRecallMode = false;
                }
                rebuildLightPanelRows();
            }
            writeLightMirror();
        }
    }

    /** v564: 全部清除——逐条进时光机（栈序），再清栈。 */
    private void lightClearAll() {
        if (lightStack.isEmpty()) {
            return;
        }
        java.util.ArrayList<NotifData> copy =
                new java.util.ArrayList<>(lightStack);
        lightStack.clear();
        for (NotifData d : copy) {
            boolean hasInfo = d.key != null
                    && lightInfoKeyToId.containsKey(d.key);
            lightPushRecall(d, hasInfo);
        }
        noteTodayHandled(copy.size());
        FileLog.i("Light clearAll -> recall n="
                + recallStack.size());
        refreshLightDot();
        if (lightPanelAdded) {
            rebuildLightPanelRows();
        }
        writeLightMirror();
    }

    /** v564: 模式开关翻动（XposedEntry 转发）——开：小签按
     * 当前栈/音乐状态刷新；在屏的经典胶囊不强拆（几秒内
     * 自然消散，新通知从此走收纳）。关：面板与小签立即收，
     * 音乐状态清掉（音乐通知回到经典路径）；收纳栈保留，
     * 下次开启接着用。 */
    public void onLightModeChanged(final boolean on) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                FileLog.i("Light mode changed -> " + on);
                // v718: 手动切开关 = 明确的人工恢复信号——
                // 让位若还挂着（hidden 边丢了），一并清掉，
                // 别让呼吸灯继续装死。
                restoreOverviewDown("reload");
                if (on) {
                    refreshLightDot();
                    // v565: 开轻气泡的瞬间，经典回看边缘
                    // 签若正挂着要立即摘掉。
                    // v572: 刚开轻气泡先把镜像刷一份，
                    // App 三栏打开就有现成内容。
                    writeLightMirror();
                } else {
                    dismissLightPanel();
                    hideLightDot();
                    String lightGoneKey = lightMusicData != null
                            ? lightMusicData.key : null;
                    lightMusicData = null;
                    // v576: 下载表也清掉，切回轻气泡不复活
                    // 旧下载卡（进行中的下载会重新到达）。
                    lightDownloads.clear();
                    // v814: 暂停记名随表一并清掉。
                    lightDlPaused.clear();
                    // v611: 摘要待闪一并清掉，别漏到经典去。
                    lightAiFlashText = null;
                    lightAiPillShowing = false;
                    lightMusicArt = null;
                    lightMusicPlaying = false;
                    lightMusicFavorite = false;
                    lightMusicHasFavorite = false;
                    if (lightLyricFollow) {
                        lightLyricFollow = false;
                        FileLog.i("Light lyric off");
                        sendLightLyricListen(false,
                                lightGoneKey);
                    }
                }
            }
        });
    }
    /** v564: 小签显隐总闸（试验田定版口径）：轻气泡关 /
     * 栈空且无音乐 → 全隐藏；灭屏 → 隐藏；其余出签并
     * 呼吸。v565: 锁屏不再挡——小签与面板窗口都是
     * TYPE_SYSTEM_ERROR，与经典胶囊同在锁屏之上，锁屏上
     * 也要能显示/打开（音乐卡控制、面板查看都可用；点行
     * 打开应用在锁屏上按系统规矩走解锁流程）。屏状态
     * 变化由 setScreenOn / 解锁广播顺带调。 */
    public void refreshLightDot() {
        if (app == null || wm == null) {
            return;
        }
        if (!FeatureFlags.lightMode) {
            hideLightDot();
            hideLightSwipeZone();
            if (lightPanelAdded) {
                dismissLightPanel();
            }
            return;
        }
        // v690: 壳界面让位中——呼吸灯不回来（到达闪也
        // 先攒着，出壳后 refresh 会统一重评）。
        if (lightShellDown) {
            hideLightDot();
            hideLightSwipeZone();
            if (lightPanelAdded) {
                dismissLightPanel();
            }
            return;
        }
        // v783: 场景让位中（仅小签形态置位）——呼吸灯
        // 与呼出带都不回来，免得在横屏视频里吃掉亮度
        // 手势；退出场景时 onSceneChanged 清标记并重
        // 跑本函数，按现行规则该出才出。细边形态永不
        // 置位，此守卫对它天然无效。
        if (lightSceneHidden && !FeatureFlags.lightSlimDot) {
            hideLightDot();
            hideLightSwipeZone();
            return;
        }
        // v710: 旋转检测——屏宽高变了按新尺寸重落位。
        if (lightDotParams != null) {
            android.util.DisplayMetrics dm = app
                    .getResources().getDisplayMetrics();
            if (dm.widthPixels != lightMetricsW
                    || dm.heightPixels != lightMetricsH) {
                lightMetricsW = dm.widthPixels;
                lightMetricsH = dm.heightPixels;
                applyLightDotPos();
                applyLightGlowPos();
            }
        }
        // v601: 信息卡懒加载（重启后恢复一次）。
        loadLightInfoCards();
        // v810: 已删卡时光机快照同点位懒加载。
        ensureInfoTmLoaded();
        // v599: 先清扫僵尸下载卡，下面的显隐判断用清
        // 扫后的表（卡退休了小签该藏就藏）；面板正开
        // 着时顺手把行重建了。
        if (sweepStaleLightDownloads() && lightPanelAdded
                && !lightPanelRecallMode) {
            rebuildLightPanelRows();
        }
        // v597: 常亮（wei 定正：常亮 = 一直显示，不是
        // 不呼吸）开着时，栈空也不隐藏小签——照常呼吸、
        // 照常发光，只是永远在。
        if (!FeatureFlags.lightDotSteady
                && lightStack.isEmpty() && lightMusicData == null
                && lightDownloads.isEmpty()
                && lightInfoCards.isEmpty()) {
            hideLightDot();
            if (lightPanelAdded && !lightPanelSummoned) {
                dismissLightPanel();
            }
            showLightSwipeZone();
            return;
        }
        if (!isScreenInteractive()) {
            hideLightDot();
            hideLightSwipeZone();
            if (lightPanelAdded) {
                dismissLightPanel();
            }
            return;
        }
        hideLightSwipeZone();
        ensureLightDot();
        if (!lightDotAdded && lightDotRoot != null) {
            try {
                wm.addView(lightDotRoot, lightDotParams);
                lightDotAdded = true;
            } catch (Throwable ignored) {
            }
        }
        applyLightDotPos();
        updateLightBadge();
        startLightBreathing();
        syncLightGlow();
        maybeRequestAi();
        // v719: 窗口（重）挂好后药丸若还亮着（让位恢复
        // 等不走闪入口的重显），把药丸看门狗挂上——孤
        // 儿药丸有兜底收尾；正主在闪时只是重置计时，其
        // 自己的收尾（11.2 秒）仍先于看门狗（12 秒）。
        if (lightPill != null
                && lightPill.getVisibility() == View.VISIBLE) {
            armLightPillWatchdog();
        }
    }

    /** v600: 收纳栈签名——栈里普通条目（带码的除外）
     * 的 key+时间拼串哈希，栈一变签名就变。 */
    private String lightAiSignature() {
        StringBuilder sb = new StringBuilder();
        for (NotifData d : lightStack) {
            if (d.code != null || d.key == null) {
                continue;
            }
            sb.append(d.key).append('@')
                    .append(d.postTime).append(';');
        }
        // v667: 下载与音乐也进签名——新下载到、切歌
        // 了签名跟着变；进度 tick 不换 key，不扰动。
        for (String dk : lightDownloads.keySet()) {
            sb.append('d').append(dk).append(';');
        }
        if (lightMusicTitle != null) {
            sb.append('m').append(lightMusicTitle)
                    .append('|')
                    .append(lightMusicArtist == null
                            ? "" : lightMusicArtist)
                    .append(';');
        }
        return Integer.toHexString(sb.toString().hashCode())
                + ":" + lightStack.size();
    }

    /** v600: AI 请求节流口——refreshLightDot 是收纳栈
     * 变动的汇合点，这里统一判断：AI 开着、栈里有可
     * 分析条目、签名没请求过，才排一次防抖（4 秒，
     * v602 由 12 秒缩短；连续进出栈只发最后一发）。
     * 验证码条目在组包时剔除，永不外送（wei 定红
     * 线）。 */
    private void maybeRequestAi() {
        if (!FeatureFlags.lightMode || !FeatureFlags.aiEnabled
                || (!FeatureFlags.aiSummary
                        && !FeatureFlags.aiTags)) {
            return;
        }
        boolean any = false;
        for (NotifData d : lightStack) {
            if (d.code == null) {
                any = true;
                break;
            }
        }
        // v667: 栈空但有下载/在放歌，也算有东西可报。
        if (!any && lightDownloads.isEmpty()
                && lightMusicTitle == null) {
            return;
        }
        // v663: 没有新面孔就不触发（wei 定）——纯
        // 移除/同条更新/开面板都不再反复识别。顺手
        // 把已离栈的 key 从已知集合清掉，它日后重
        // 新出现仍算新通知。
        java.util.HashSet<String> curKeys =
                new java.util.HashSet<>();
        java.util.HashMap<String, Integer> curHashes =
                new java.util.HashMap<>();
        for (NotifData d : lightStack) {
            if (d.code == null && d.key != null) {
                curKeys.add(d.key);
                String t = d.title == null ? "" : d.title;
                String x = d.fullText() == null
                        ? "" : d.fullText();
                if (x.length() > 160) {
                    x = x.substring(0, 160);
                }
                curHashes.put(d.key,
                        (t + "\u0001" + x).hashCode());
            }
        }
        // v667: 下载/音乐的伪 key 一并算面孔：新下载
        // 、新歌算新面孔，进度 tick 不算。
        for (String dk : lightDownloads.keySet()) {
            curKeys.add("dl:" + dk);
        }
        if (lightMusicTitle != null) {
            curKeys.add("music:" + lightMusicTitle + "|"
                    + (lightMusicArtist == null
                            ? "" : lightMusicArtist));
        }
        lightAiKnownKeys.retainAll(curKeys);
        boolean hasNew = false;
        for (String k : curKeys) {
            if (lightAiKnownKeys.contains(k)) {
                continue;
            }
            // v709: 离过栈又被重发的老通知——指纹没
            // 变就不算新面孔，补回已知集合保持安静。
            Integer seen = lightAiSeenHashes.get(k);
            if (seen != null
                    && seen.equals(curHashes.get(k))) {
                lightAiKnownKeys.add(k);
                continue;
            }
            hasNew = true;
            break;
        }
        if (!hasNew) {
            return;
        }
        final String sig = lightAiSignature();
        if (sig.equals(lightAiReqSig)) {
            return;
        }
        // v796: 这签名已经采用过结果了（哪怕其间签
        // 名变过又变回来），不再排队重发。
        if (aiDoneSigs().contains(sig)) {
            return;
        }
        if (lightAiDebounce != null) {
            handler.removeCallbacks(lightAiDebounce);
        }
        lightAiDebounce = new Runnable() {
            @Override
            public void run() {
                // v796: 执行即摘牌（根因修复）——此前
                // 字段不清，开面板的 v602 即刷 flush
                // 只判非空就把这只已执行过的 Runnable
                // 再 run 一遍，绕过 maybeRequestAi 的
                // 新面孔门/reqSig 门直达 sendAiRequest
                // 同签名重发（日志 136：每签名恰好两
                // 遍、第二遍恒在开面板前数十毫秒）。
                // 与信息卡链 sendInfoAiRequest 入口自
                // 清防抖字段同款。
                if (lightAiDebounce == this) {
                    lightAiDebounce = null;
                }
                sendAiRequest(sig);
            }
        };
        // v602: 防抖 12 秒 -> 4 秒（wei 嫌打标慢）；连
        // 续进出栈仍只发最后一发，成本可控。
        // v614: 再缩到 1.2 秒（wei 仍嫌慢）——打标已
        // 走小模型，调用便宜，响应优先。
        handler.postDelayed(lightAiDebounce, 1200);
    }

    /** v796: 已采用结果的签名集（懒加载落盘表，
     * 与 today_line.txt 同法：DIR_PUBLIC 下文本
     * 文件、一行一个签名）。 */
    private java.util.LinkedHashSet<String> aiDoneSigs() {
        if (!lightAiDoneLoaded) {
            lightAiDoneLoaded = true;
            try {
                String s = SettingsStore.readTextRobust(
                        SettingsStore.DIR_PUBLIC
                                + "/light_ai_done.txt");
                if (s != null) {
                    for (String line : s.split("\n")) {
                        String v = line.trim();
                        if (!v.isEmpty()) {
                            lightAiDoneSigs.add(v);
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return lightAiDoneSigs;
    }

    /** v796: 结果采用后把签名记入已办集并落盘
     * （封顶 50 条，挤掉最老的）。 */
    private void markAiSigDone(String sig) {
        if (sig == null) {
            return;
        }
        java.util.LinkedHashSet<String> done = aiDoneSigs();
        if (!done.add(sig)) {
            return;
        }
        while (done.size() > 50) {
            java.util.Iterator<String> it = done.iterator();
            it.next();
            it.remove();
        }
        saveAiDoneSigs();
    }

    private void saveAiDoneSigs() {
        try {
            java.io.FileWriter w = new java.io.FileWriter(
                    new java.io.File(SettingsStore.DIR_PUBLIC
                            + "/light_ai_done.txt"), false);
            for (String v : lightAiDoneSigs) {
                w.write(v);
                w.write("\n");
            }
            w.close();
        } catch (Throwable ignored) {
        }
    }

    private void sendAiRequest(String sig) {
        if (app == null || !sig.equals(lightAiSignature())) {
            return; // 栈又变了，等下一轮防抖
        }
        // v796: 请求侧签名去重总闸——所有发送路径
        // （防抖到点/开面板 flush）必经这里。同签名
        // 已采用过结果就跳过；签名一变不在集里，照
        // 常跑。在途去重在下面组包后另有一道（v693）。
        if (aiDoneSigs().contains(sig)) {
            FileLog.i("Light ai request skipped (dup sig)"
                    + " sig=" + sig);
            return;
        }
        StringBuilder blob = new StringBuilder();
        int n = 0;
        for (NotifData d : lightStack) {
            if (d.code != null || d.key == null) {
                continue;
            }
            String t = d.title == null ? "" : d.title;
            // v602: AI 也看全文（fullText），摘要/打标
            // 不再被短正文截断误导。
            String x = d.fullText() == null ? "" : d.fullText();
            if ((t + x).contains("验证码")
                    || (t + x).contains("校验码")) {
                continue;
            }
            if (x.length() > 160) {
                x = x.substring(0, 160);
            }
            blob.append(d.key).append("\u0001")
                    .append(t.replace("\u0001", " ")
                            .replace("\n", " "))
                    .append("\u0001")
                    .append(x.replace("\u0001", " ")
                            .replace("\n", " "))
                    .append("\n");
            // v663: 真送出去了才记为已知（中途签名
            // 变了没发成的，下轮还当新面孔）。
            lightAiKnownKeys.add(d.key);
            lightAiSeenHashes.put(d.key,
                    (t + "\u0001" + x).hashCode());
            if (++n >= 20) {
                break;
            }
        }
        // v667: 下载与正在放的歌也报给摘要（wei
        // 定）——伪 key 只借道组包，标签回填只认栈
        // 内 key，它们不会被打标。
        for (NotifData dd : lightDownloads.values()) {
            if (dd.key == null) {
                continue;
            }
            String t = "下载：" + (dd.title == null
                    ? "" : dd.title);
            String x = (dd.text == null ? "" : dd.text)
                    + (dd.downloadPct >= 0
                            ? " " + dd.downloadPct + "%"
                            : "");
            blob.append("dl:").append(dd.key)
                    .append("\u0001")
                    .append(t.replace("\u0001", " ")
                            .replace("\n", " "))
                    .append("\u0001")
                    .append(x.replace("\u0001", " ")
                            .replace("\n", " "))
                    .append("\n");
            lightAiKnownKeys.add("dl:" + dd.key);
        }
        if (lightMusicTitle != null) {
            String t = "音乐：" + lightMusicTitle;
            String x = (lightMusicArtist == null
                    ? "" : lightMusicArtist)
                    + (lightMusicPlaying ? "（播放中）"
                            : "（已暂停）");
            blob.append("music:now")
                    .append("\u0001")
                    .append(t.replace("\u0001", " ")
                            .replace("\n", " "))
                    .append("\u0001")
                    .append(x.replace("\u0001", " ")
                            .replace("\n", " "))
                    .append("\n");
            lightAiKnownKeys.add("music:" + lightMusicTitle
                    + "|" + (lightMusicArtist == null
                            ? "" : lightMusicArtist));
        }
        if (lightAiSeenHashes.size() > 200) {
            lightAiSeenHashes.clear();
        }
        if (blob.length() == 0) {
            return;
        }
        // v693: 同签名在途去重（90 秒内的重发一律跳
        // 过；超时没回的允许再发，防把通道堵死）。
        if (sig.equals(lightAiInFlightSig)
                && System.currentTimeMillis()
                        - lightAiInFlightAt < 90000) {
            FileLog.i("Light ai request skipped"
                    + " (in flight) sig=" + sig);
            return;
        }
        lightAiInFlightSig = sig;
        lightAiInFlightAt = System.currentTimeMillis();
        lightAiReqSig = sig;
        int seq = ++lightAiReqSeq;
        android.content.Intent intent =
                new android.content.Intent(
                        NotificationService.ACTION_AI_ANALYZE);
        intent.putExtra("sig", sig);
        intent.putExtra("seq", seq);
        intent.putExtra("blob", blob.toString());
        intent.putExtra("summary", FeatureFlags.aiSummary);
        intent.putExtra("tags", FeatureFlags.aiTags);
        try {
            app.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
        FileLog.i("Light ai request sig=" + sig + " n=" + n);
    }

    /** v600: AI 结果回填（XposedEntry 收到广播后调）：
     * 签名对得上当前栈才收；标签只留栈里还存在的
     * key。面板开着就重建行。 */
    public void onAiResult(String sig, String summary,
            String tagsBlob, int seq) {
        if (sig == null) {
            return;
        }
        boolean adoptedStale = false;
        boolean restartAdopted = false;
        if (!sig.equals(lightAiReqSig)) {
            // v668: 本进程还没发过请求（lightAiReqSig
            // 为空）却收到结果 = 上一代进程发的请求在
            // SystemUI 重启后才回来（日志 0 实证：请求
            // 发出 1 秒后重启、结果被判 stale 扔掉，
            // wei 感觉「没触发」）。这份结果说的就是
            // 当前这批通知，收下并认领签名；真有更新
            // 的请求在途时仍按过期处理。
            if (lightAiReqSig != null) {
                if (sig.equals(lightAiInFlightSig)) {
                    lightAiInFlightSig = null;
                }
                // v708: 迟到的摘要——比已采用的那份新
                // 就收下（只收摘要，标签仍按签名严判）。
                if (summary != null && !summary.isEmpty()
                        && seq > 0
                        && seq > lightAiSummarySeq) {
                    adoptedStale = true;
                    FileLog.i("Light ai summary adopted"
                            + " (stale seq=" + seq + ")");
                } else {
                    FileLog.i("Light ai result stale sig="
                            + sig);
                    return;
                }
            }
            restartAdopted = true;
            lightAiReqSig = sig;
            FileLog.i("Light ai result adopted"
                    + " after restart sig=" + sig);
        }
        if (sig.equals(lightAiInFlightSig)) {
            lightAiInFlightSig = null;
        }
        // v796: 走到这里 = 这份结果被采用了（正常回
        // 递/重启领回/迟到摘要三条路都经此），把签
        // 名记入已办集——同签名之后再被触发（开面
        // 板 flush、签名变回旧值等）一律 dup 跳过。
        // 真 stale 被上面 return 掉的不会走到这里。
        markAiSigDone(sig);
        String prevSummary = lightAiSummary;
        if (summary != null && !summary.isEmpty()) {
            lightAiSummary = summary;
            if (seq > lightAiSummarySeq) {
                lightAiSummarySeq = seq;
            }
        }
        // v611: 新摘要就绪 → 边缘药丸循环闪（wei 定：
        // 一直闪到打开面板；放歌跟词时先挂着不闪）。
        // 与上一份摘要相同就不重复打扰。
        // v693: 栈空时这份摘要说的只是下载/音乐（音乐
        // 卡自己在面板里躺着），不值得边缘闪一遍——
        // 2026-11-28 22:56 实测音乐单发摘要先闪一遍、
        // 19 秒后真通知的摘要又闪一遍，wei 看就是
        // 「摘要弹了 2 遍」。面板里的摘要卡照常更新。
        // v709: 收下的（迟到/重启）摘要离上次闪太近
        // 就只更新面板，不再闪第二遍。
        boolean adoptedQuiet = (adoptedStale
                || restartAdopted)
                && System.currentTimeMillis()
                        - lightAiLastFlashAt < 120000;
        if (lightAiSummary != null
                && !lightAiSummary.equals(prevSummary)
                && FeatureFlags.aiSummary
                && !lightPanelAdded
                && !lightStack.isEmpty()
                && !adoptedQuiet
                && !"never".equals(
                        FeatureFlags.aiSummaryShow)) {
            lightAiFlashRounds = 0;
            lightAiFlashText = lightAiSummary;
            lightAiLastFlashAt =
                    System.currentTimeMillis();
            maybeFlashLightSummary();
            FileLog.i("Light ai summary flash start");
        } else if (adoptedQuiet
                && lightAiSummary != null
                && !lightAiSummary.equals(prevSummary)) {
            FileLog.i("Light ai summary adopted"
                    + " silently (recent flash)");
        }
        // v800: 跟刷（新摘要触发心语重生成）整条下
        // 线，此点保留。
        // v801: 摘要直放进框（wei 07:37 改单，纠正
        // v800「框只剩心语」）——今日卡那行是摘要
        // 与心语的共享槽、摘要优先：新摘要原文直接
        // 占槽（只搬运、不生成、不另闪，药丸上那遍
        // 闪在上面已处理）；同批同时落地时摘要占
        // 槽、心语作罢（判定在 onTodayLine）。
        if (summary != null && !summary.isEmpty()
                && !summary.equals(prevSummary)) {
            putSummaryIntoTodayLine(summary);
        }
        if (!adoptedStale && tagsBlob != null
                && !tagsBlob.isEmpty()) {
            java.util.HashSet<String> live =
                    new java.util.HashSet<>();
            for (NotifData d : lightStack) {
                if (d.key != null) {
                    live.add(d.key);
                }
            }
            for (String line : tagsBlob.split("\n")) {
                String[] parts = line.split("\u0001", -1);
                if (parts.length == 2
                        && live.contains(parts[0])) {
                    lightAiTags.put(parts[0], parts[1]);
                }
            }
        }
        FileLog.i("Light ai applied tags="
                + lightAiTags.size() + " part="
                + ((tagsBlob != null && !tagsBlob.isEmpty())
                        ? "tags"
                        : (summary != null
                                && !summary.isEmpty())
                                        ? "summary"
                                        : "none"));
        scheduleAiResultPanelRebuild();
    }

    /** v798: AI 结果分两份回递（NS 打标/摘要两条
     * 线程各广播一份 ACTION_AI_RESULT），onAiResult
     * 每请求跑两遍、面板开着时全量重建跟着跑两遍
     * （v796 审核遗留②）。两份内容仍各自即时落地
     * （不合并等待、慢的那份不拖快的），只合并重
     * 建：250ms 内连发的第二份把待重建并掉；两份
     * 间隔远时各自到点重建，新内容可见延迟 ≤250
     * ms。Runnable 执行即摘牌（v796 同款，防字段
     * 残留被误执行）。 */
    private Runnable lightAiRebuildDebounce;

    private void scheduleAiResultPanelRebuild() {
        if (!lightPanelAdded || lightPanelRecallMode) {
            return;
        }
        if (lightAiRebuildDebounce != null) {
            handler.removeCallbacks(
                    lightAiRebuildDebounce);
        }
        final Runnable r = new Runnable() {
            @Override
            public void run() {
                if (lightAiRebuildDebounce == this) {
                    lightAiRebuildDebounce = null;
                }
                if (lightPanelAdded
                        && !lightPanelRecallMode) {
                    rebuildLightPanelRows();
                }
            }
        };
        lightAiRebuildDebounce = r;
        handler.postDelayed(r, 250);
    }

    /** v600: AI 开关翻动（XposedEntry 调）：总开关关
     * 掉就清空摘要与标签并重建面板；打开则把签名清
     * 掉，让下一轮 refresh 重新请求。 */
    public void onAiSettingsChanged() {
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (!FeatureFlags.aiEnabled) {
                    lightAiSummary = null;
                    lightAiTags.clear();
                    stopLightSummaryFlash();
                    stopLightNudgeFlash();
                }
                // v701: 切到「不显示」时，正在闪的摘要
                // 立即收掉。v703: 主动提醒与早报同档，
                // 一并收（早报只停闪、不算看过）。
                if ("never".equals(
                        FeatureFlags.aiSummaryShow)) {
                    stopLightSummaryFlash();
                    stopLightNudgeFlash();
                    stopLightMorningFlash();
                }
                lightAiReqSig = null;
                lightAiInFlightSig = null;
                // v796: 已办签名集一并清——与清 reqSig
                // 同口径（开关翻动就是要按当前栈重新请
                // 求一次，不清的话同签名永远被 dup 门
                // 拦住）。
                aiDoneSigs().clear();
                saveAiDoneSigs();
                if (lightPanelAdded && !lightPanelRecallMode) {
                    rebuildLightPanelRows();
                }
                maybeRequestAi();
            }
        });
    }

    /** v601: 信息卡片生成口——收纳到一条普通通知时
     * 本地解析（InfoParse），认出票/单号/账单就成卡：
     * 记映射（行渲染时跳过它）、落盘、带时间的票卡给
     * App 进程排自动提醒。本模块自己的通知（提醒本
     * 身）不解析，防自产自销。 */
    private void maybeMakeInfoCard(NotifData d) {
        if (!FeatureFlags.infoCards || d.key == null
                || "com.chenan.flymebobo".equals(d.pkg)) {
            return;
        }
        // v738: 取件码走一票一卡合并判定（并进已有
        // 快递信息卡，或为它先立卡）；其余码（取餐/
        // 验证码）照旧不走信息卡。
        if (d.code != null) {
            if (d.isPickupCode) {
                maybeMergePickupCode(d);
            }
            return;
        }
        // v602: 解析看全文（fullText）——短正文会被应
        // 用截断（实测顺丰单号短正文只到第 11 位数）。
        InfoParse.Card ic = InfoParse.tryParse(d.pkg,
                d.title, d.fullText(), d.postTime);
        // v643: 本地没认出 → 先查自学规则（AI 以前教
        // 过的形状），命中就按种类本地提取出卡。
        if (ic == null) {
            String lk = LearnedRules.matchKind(d.pkg,
                    d.title);
            if (lk != null) {
                ic = InfoParse.tryParseAs(lk, d.pkg,
                        d.title, d.fullText(), d.postTime);
                if (ic != null) {
                    FileLog.i("Info card by learned rule "
                            + lk + " " + d.pkg);
                }
            }
        }
        if (ic == null) {
            // v774: 内容更新后不再是票——挂起中的低
            // 核心卡一并作废，别等 AI/计时器再落。
            cancelHeldInfoCard(d.key);
            // 同 key 重投后内容变了、不再是信息卡：把旧
            // 映射摘掉，行恢复普通显示。
            if (lightInfoKeyToId.containsKey(d.key)) {
                removeInfoCardForKey(d.key);
            }
            // v605: 本地没认出 → AI 兜底（开了 AI 才排队）。
            queueInfoAiCheck(d);
            return;
        }
        // v769: 已删名单拦截——用户亲手删过的卡
        // （指纹同就算改签后的新内容）不许再落，
        // AI 核对也不再给它排队。
        if (isInfoCardDeleted(ic, d.key)) {
            cancelHeldInfoCard(d.key);
            FileLog.i("Light info card blocked (deleted)"
                    + " kind=" + ic.kind + " fp=" + ic.fp);
            return;
        }
        // v606: 退票/取消短信（wei 定要区分同一张
        // 票）——撤掉对应票卡、提醒一并取消，不另
        // 出卡。只认强信号词，购票短信里的「如需退
        // 票」不误伤。
        String full = d.fullText() == null
                ? "" : d.fullText();
        if (("train".equals(ic.kind)
                || "flight".equals(ic.kind)
                || "movie".equals(ic.kind)
                || "show".equals(ic.kind)
                || "bus".equals(ic.kind)
                || "ticket".equals(ic.kind))
                && (full.contains("退票成功")
                        || full.contains("已退票")
                        || full.contains("退款成功")
                        || full.contains("已取消")
                        || full.contains("取消成功"))) {
            InfoParse.Card tgt = lightInfoCards.get(ic.id);
            if (tgt == null && ic.fp != null) {
                for (InfoParse.Card e
                        : lightInfoCards.values()) {
                    if (ic.fp.equals(e.fp)) {
                        tgt = e;
                        break;
                    }
                }
            }
            if (tgt != null) {
                lightInfoCards.remove(tgt.id);
                if (tgt.eventTime > 0) {
                    sendInfoRemind(false, tgt);
                }
                saveLightInfoCards();
                FileLog.i("Light info cancel kind="
                        + ic.kind + " id=" + tgt.id);
            }
            return;
        }
        // v606: 同票合并——指纹相同 = 同一张票，新短
        // 信更新原卡（改签换时间/座位也并进来、提醒
        // 跟着重排），不再出一张重复卡。
        if (!lightInfoCards.containsKey(ic.id)
                && ic.fp != null) {
            for (InfoParse.Card e : lightInfoCards.values()) {
                if (!ic.fp.equals(e.fp)) {
                    continue;
                }
                long oldEv = e.eventTime;
                boolean evChanged = oldEv != ic.eventTime;
                if (evChanged && oldEv > 0
                        && FeatureFlags.infoRemind) {
                    sendInfoRemind(false, e);
                }
                e.title = ic.title;
                e.sub = ic.sub;
                e.extra = ic.extra;
                e.copyText = ic.copyText;
                e.eventTime = ic.eventTime;
                e.ai = false;
                String prevId2 = lightInfoKeyToId.put(
                        d.key, e.id);
                if (prevId2 != null
                        && !prevId2.equals(e.id)
                        && !lightInfoKeyToId.containsValue(
                                prevId2)) {
                    lightInfoCards.remove(prevId2);
                }
                FileLog.i("Light info merge fp=" + ic.fp
                        + " into=" + e.id);
                saveLightInfoCards();
                if (evChanged && e.eventTime > 0
                        && FeatureFlags.infoRemind) {
                    sendInfoRemind(true, e);
                }
                // v738: 同票并卡后顺手把栈里的取件
                // 码并进来（码先到、卡后到）。
                mergeStackCodesIntoCard(e);
                queueInfoAiCheck(d);
                return;
            }
        }
        // v774: 核心分层——票类本地实际抠到的核心
        // 字段（标识/时间/地点组/座位/码，共 5 样）
        // 不足 4 个的新卡不直接落：先挂起送 AI 检
        // 测确认（见 holdInfoCardForAi /
        // onAiInfoResult 的挂起支）。AI 没开时回现
        // 行口径直接落卡，没开 AI 的用户不丢卡；
        // 已在册的同票更新不挂起、照常更新。
        if (isTicketKind(ic.kind) && ic.cores < 4
                && !lightInfoCards.containsKey(ic.id)
                && FeatureFlags.aiEnabled) {
            holdInfoCardForAi(d, ic);
            return;
        }
        landLocalInfoCard(d, ic);
    }

    /** v774: 票类种类判定（核心分层只管票类；
     * 快递/账单维持现行落卡口径）。 */
    private static boolean isTicketKind(String kind) {
        return "train".equals(kind)
                || "flight".equals(kind)
                || "movie".equals(kind)
                || "show".equals(kind)
                || "bus".equals(kind)
                || "ticket".equals(kind);
    }

    /** v774: 本地卡落卡（从 maybeMakeInfoCard 尾
     * 段抽出，正常落卡/挂起确认/兜底落卡共用）。 */
    private void landLocalInfoCard(NotifData d,
            InfoParse.Card ic) {
        cancelHeldInfoCard(d.key);
        String prevId = lightInfoKeyToId.put(d.key, ic.id);
        if (prevId != null && !prevId.equals(ic.id)
                && !lightInfoKeyToId.containsValue(prevId)) {
            lightInfoCards.remove(prevId);
        }
        boolean isNew = !lightInfoCards.containsKey(ic.id);
        lightInfoCards.put(ic.id, ic);
        FileLog.i("Light info card kind=" + ic.kind
                + " new=" + isNew);
        saveLightInfoCards();
        if (isNew && ic.eventTime > 0
                && FeatureFlags.infoRemind) {
            sendInfoRemind(true, ic);
        }
        // v738: 新卡落定后顺手把栈里的取件码并进来
        // （码先到、卡后到）。
        mergeStackCodesIntoCard(ic);
        // v605: 本地认出了 → AI 同时核对（补时间/验
        // 种类，开了 AI 才排队）。
        queueInfoAiCheck(d);
    }

    /** v774: 低核心票卡挂起——先不落卡，送 AI 检
     * 测；AI 确认同种且字段对得上原文才落（见
     * onAiInfoResult 挂起支），AI 否了/判别种就
     * 作废当普通通知；45 秒没等到回递（没 Key/
     * 借道不可用/AI 沉默）按现行口径兜底落卡——
     * 这张卡本就过了现行硬门，不让用户丢卡。 */
    private void holdInfoCardForAi(NotifData d,
            InfoParse.Card ic) {
        cancelHeldInfoCard(d.key);
        lightInfoHeldCards.put(d.key, ic);
        FileLog.i("Light info card held cores="
                + ic.cores + " kind=" + ic.kind
                + " key=" + d.key);
        queueInfoAiCheck(d);
        final String key = d.key;
        Runnable r = new Runnable() {
            @Override
            public void run() {
                lightInfoHeldTimers.remove(key);
                InfoParse.Card held =
                        lightInfoHeldCards.remove(key);
                if (held == null) {
                    return;
                }
                NotifData cur = null;
                for (NotifData e : lightStack) {
                    if (key.equals(e.key)) {
                        cur = e;
                        break;
                    }
                }
                if (cur == null
                        || lightInfoKeyToId
                                .containsKey(key)) {
                    return;
                }
                FileLog.i("Light info held fallback land"
                        + " kind=" + held.kind
                        + " key=" + key);
                landLocalInfoCard(cur, held);
            }
        };
        lightInfoHeldTimers.put(d.key, r);
        handler.postDelayed(r, 45000);
    }

    /** v774: 撤挂起（确认落卡/作废/条目离栈/内容
     * 更新都经这里），连计时器一并取消。 */
    private void cancelHeldInfoCard(String key) {
        if (key == null) {
            return;
        }
        lightInfoHeldCards.remove(key);
        Runnable r = lightInfoHeldTimers.remove(key);
        if (r != null && handler != null) {
            handler.removeCallbacks(r);
        }
    }

    // v738: 快递一票一卡（wei 在合并预览里点准）——
    // 对票口径（保守，宁可不并、不可误并，误并两票
    // 比多一张卡严重）：① 运单号一致——码条目全文
    // 按快递规则解析出的运单号 == 卡的 copyText；
    // ② 次级——卡还没有码 + 同快递公司（码文案认得
    // 出公司名且卡标题含该公司）+ 同来源包 + 时间相
    // 差 ≤72 小时 + 全场唯一候选。合并关系随信息卡
    // 落盘（Card 的 code* 字段），重启不丢。

    /** 码条目能对上哪张快递卡（见上口径）。 */
    private InfoParse.Card findCourierCardForCode(
            NotifData d) {
        InfoParse.Card parsed = InfoParse.tryParse(
                d.pkg, d.title, d.fullText(), d.postTime);
        String wb = parsed != null
                && "courier".equals(parsed.kind)
                ? parsed.copyText : null;
        if (wb != null && !wb.isEmpty()) {
            for (InfoParse.Card c
                    : lightInfoCards.values()) {
                if ("courier".equals(c.kind)
                        && wb.equals(c.copyText)) {
                    return c;
                }
            }
            return null;
        }
        String comp = courierCompanyOf(
                d.title + " " + d.fullText());
        if (comp == null) {
            return null;
        }
        InfoParse.Card found = null;
        int n = 0;
        for (InfoParse.Card c : lightInfoCards.values()) {
            if (!"courier".equals(c.kind)
                    || c.code != null
                    || c.title == null
                    || !c.title.contains(comp)) {
                continue;
            }
            boolean samePkg = d.pkg != null
                    && d.pkg.equals(c.source)
                    || d.srcPkg != null
                            && d.srcPkg.equals(c.source);
            if (!samePkg) {
                continue;
            }
            if (Math.abs(d.postTime - c.createdAt)
                    > 72L * 3600L * 1000L) {
                continue;
            }
            found = c;
            n++;
        }
        return n == 1 ? found : null;
    }

    private static String courierCompanyOf(String text) {
        if (text == null) {
            return null;
        }
        String[] names = {"顺丰", "圆通", "中通", "韵达",
                "申通", "极兔", "京东", "邮政", "德邦",
                "菜鸟"};
        for (String nm : names) {
            if (text.contains(nm)) {
                return nm;
            }
        }
        return null;
    }

    /** 把码并进卡：更新的码覆盖旧码（以 postTime
     * 论新旧），映射与落盘同步。码条目本身留在收纳
     * 栈里（今日卡待取件、联动都还认它），只是面板
     * 不再单独出码卡。 */
    private void attachCodeToCard(InfoParse.Card card,
            NotifData d) {
        if (d.code == null || d.key == null) {
            return;
        }
        if (card.code != null
                && d.postTime <= card.codeTime) {
            return;
        }
        if (card.codeSrcKey != null
                && !card.codeSrcKey.equals(d.key)
                && card.id.equals(lightInfoKeyToId.get(
                        card.codeSrcKey))) {
            lightInfoKeyToId.remove(card.codeSrcKey);
        }
        card.code = d.code;
        card.codeLabel = d.codeLabel;
        card.cabinet = d.cabinet;
        card.codeSrcKey = d.key;
        card.codeTime = d.postTime;
        lightInfoKeyToId.put(d.key, card.id);
        saveLightInfoCards();
        FileLog.i("Light courier code merged card="
                + card.id + " label=" + d.codeLabel);
    }

    private boolean isCodeMergedIntoCard(NotifData d) {
        if (d.key == null) {
            return false;
        }
        for (InfoParse.Card c : lightInfoCards.values()) {
            if (c.code != null
                    && d.key.equals(c.codeSrcKey)) {
                return true;
            }
        }
        return false;
    }

    /** 信息卡（本地/AI/OCR 任一路径）落定后，把栈
     * 里能对上它的取件码顺手并进来。 */
    private void mergeStackCodesIntoCard(
            InfoParse.Card card) {
        if (card == null
                || !"courier".equals(card.kind)) {
            return;
        }
        for (NotifData e : lightStack) {
            if (e.code == null || !e.isPickupCode
                    || isCodeMergedIntoCard(e)) {
                continue;
            }
            if (findCourierCardForCode(e) == card) {
                attachCodeToCard(card, e);
            }
        }
    }

    /** 取件码条目的落卡判定：运单号在码文案里认得
     * 出，就先按指纹立/并快递卡（码先到也一票一
     * 卡）再把码并进去；认不出走次级对票。 */
    private void maybeMergePickupCode(NotifData d) {
        InfoParse.Card parsed = InfoParse.tryParse(
                d.pkg, d.title, d.fullText(), d.postTime);
        if (parsed != null
                && "courier".equals(parsed.kind)
                && parsed.copyText != null
                && !parsed.copyText.isEmpty()) {
            InfoParse.Card target =
                    lightInfoCards.get(parsed.id);
            if (target == null && parsed.fp != null) {
                for (InfoParse.Card e
                        : lightInfoCards.values()) {
                    if (parsed.fp.equals(e.fp)) {
                        target = e;
                        break;
                    }
                }
            }
            if (target == null) {
                // v769: 这张快递卡被用户删过就不再
                // 借取件码立卡（码条目本身照旧在栈里
                // 当普通码行显示）。
                if (isInfoCardDeleted(parsed, d.key)) {
                    FileLog.i("Light info card blocked"
                            + " (deleted) kind=courier fp="
                            + parsed.fp);
                    return;
                }
                target = parsed;
                lightInfoCards.put(target.id, target);
                saveLightInfoCards();
            }
            attachCodeToCard(target, d);
            return;
        }
        InfoParse.Card target = findCourierCardForCode(d);
        if (target != null) {
            attachCodeToCard(target, d);
        }
    }

    /** 合并卡渲染/出示页用的码条目：栈里还在就用
     * 真条目（有效期倒计时等都齐），不在就按卡上
     * 落盘的码字段拼一个等价条目。 */
    private NotifData mergedCodeData(InfoParse.Card ic) {
        if (ic.codeSrcKey != null) {
            for (NotifData e : lightStack) {
                if (ic.codeSrcKey.equals(e.key)) {
                    return e;
                }
            }
        }
        NotifData sn = new NotifData(ic.codeSrcKey,
                ic.source, "", "", ic.codeTime, null, null);
        sn.code = ic.code;
        sn.codeLabel = ic.codeLabel;
        sn.cabinet = ic.cabinet;
        sn.isPickupCode = true;
        return sn;
    }

    /** v605: 信息卡 AI 兜底+核对排队（wei 定：开了
     * AI 就启用，本地+AI 同时核对）。红线同 AI 组
     * 包：带码条目与含验证码字样的永不外送。3 秒防
     * 抖批发；同 key@postTime 只核对一次。 */
    private void queueInfoAiCheck(NotifData d) {
        if (!FeatureFlags.aiEnabled
                || !FeatureFlags.infoCards
                || d == null || d.key == null
                || d.code != null) {
            return;
        }
        String sig = d.key + "@" + d.postTime;
        if (lightInfoAiChecked.contains(sig)) {
            return;
        }
        String hay = (d.title == null ? "" : d.title)
                + (d.fullText() == null ? "" : d.fullText());
        if (hay.contains("验证码") || hay.contains("校验码")) {
            return;
        }
        lightInfoAiPending.put(d.key, d);
        if (lightInfoAiDebounce != null) {
            handler.removeCallbacks(lightInfoAiDebounce);
        }
        lightInfoAiDebounce = new Runnable() {
            @Override
            public void run() {
                sendInfoAiRequest();
            }
        };
        handler.postDelayed(lightInfoAiDebounce, 3000);
    }

    private void sendInfoAiRequest() {
        lightInfoAiDebounce = null;
        if (lightInfoAiPending.isEmpty()) {
            return;
        }
        if (lightInfoAiChecked.size() > 300) {
            lightInfoAiChecked.clear();
        }
        StringBuilder blob = new StringBuilder();
        int n = 0;
        for (NotifData d : lightInfoAiPending.values()) {
            if (n >= 8) {
                break;
            }
            String id = lightInfoKeyToId.get(d.key);
            InfoParse.Card cur = id != null
                    ? lightInfoCards.get(id) : null;
            String t = d.title == null ? "" : d.title;
            String x = d.fullText() == null
                    ? "" : d.fullText();
            if (x.length() > 220) {
                x = x.substring(0, 220);
            }
            blob.append(d.key).append('\u0001')
                    .append(cur != null ? cur.kind : "")
                    .append('\u0001')
                    .append(t).append('\u0001')
                    .append(x).append('\u0001')
                    .append(d.pkg == null ? "" : d.pkg)
                    .append('\n');
            lightInfoAiChecked.add(d.key + "@" + d.postTime);
            n++;
        }
        lightInfoAiPending.clear();
        if (n == 0) {
            return;
        }
        android.content.Intent intent =
                new android.content.Intent(
                        NotificationService.ACTION_AI_ANALYZE);
        intent.putExtra("infoBlob", blob.toString());
        try {
            app.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
        FileLog.i("Light info ai request n=" + n);
    }

    /** v605: AI 信息核对结果回递（XposedEntry 调）。
     * 每行：key\u0001kind\u0001title\u0001sub\u0001eventMillis
     * \u0001copyText。处置口径：本地没认出而 AI 认
     * 出 → 补卡（标 AI 识别）；本地已认出 → AI 只补
     * 本地缺的事件时间（提醒跟着排），种类对不上只
     * 记日志不翻本地的卡（本地规则对已知格式是确
     * 定性的，AI 会看错）。 */
    public void onAiInfoResult(String blob) {
        if (blob == null || blob.isEmpty()) {
            return;
        }
        boolean changed = false;
        for (String line : blob.split("\n")) {
            String[] p = line.split("\u0001", -1);
            if (p.length < 6) {
                continue;
            }
            String key = p[0];
            String kind = p[1];
            long ev = 0;
            try {
                ev = Long.parseLong(p[4]);
            } catch (Throwable ignored) {
            }
            NotifData d = null;
            for (NotifData e : lightStack) {
                if (key.equals(e.key)) {
                    d = e;
                    break;
                }
            }
            if (d == null) {
                continue;
            }
            // v769: 这条通知的卡被用户亲手删过——
            // 回递整行作废，别再按「本地没认出」把
            // 卡补回来（wei 实测的回流主链）。
            if (isInfoKeyDeleted(key)) {
                FileLog.i("Light info ai blocked (deleted)"
                        + " key=" + key);
                continue;
            }
            // v774: 挂起中的低核心票卡——AI 确认同
            // 种且字段对得上原文（aiCardPlausible）
            // 才落挂起的本地卡（标 AI 识别，本地缺
            // 时间时用 AI 的补上）；AI 否了/判成别
            // 的种/对不上，挂起卡作废、不落，且不
            // 走下面 AI 自拼卡的路（防种类冲突翻
            // 案）。确认与作废都连兜底计时器一并撤。
            InfoParse.Card held =
                    lightInfoHeldCards.get(key);
            if (held != null) {
                String gateText = (d.title == null
                        ? "" : d.title) + " "
                        + (d.text == null ? "" : d.text)
                        + " " + (d.bigText == null
                                ? "" : d.bigText);
                if (kind.equals(held.kind)
                        && InfoParse.aiCardPlausible(kind,
                                gateText)) {
                    cancelHeldInfoCard(key);
                    if (held.eventTime <= 0 && ev > 0) {
                        held.eventTime = ev;
                    }
                    held.ai = true;
                    FileLog.i("Light info held confirmed"
                            + " kind=" + kind
                            + " key=" + key);
                    landLocalInfoCard(d, held);
                    changed = true;
                } else {
                    cancelHeldInfoCard(key);
                    FileLog.i("Light info held dropped"
                            + " local=" + held.kind
                            + " ai=" + kind
                            + " key=" + key);
                }
                continue;
            }
            String id = lightInfoKeyToId.get(key);
            InfoParse.Card cur = id != null
                    ? lightInfoCards.get(id) : null;
            if ("none".equals(kind)) {
                if (cur != null) {
                    FileLog.i("Light info ai disagree(none)"
                            + " local=" + cur.kind
                            + " key=" + key);
                }
                continue;
            }
            if (!"train".equals(kind) && !"flight".equals(kind)
                    && !"courier".equals(kind)
                    && !"movie".equals(kind)
                    && !"show".equals(kind)
                    && !"bus".equals(kind)
                    && !"ticket".equals(kind)
                    && !"bill".equals(kind)) {
                continue;
            }
            if (cur == null) {
                // v714: AI 补卡出卡前再过一道可信度
                // 门——原文里没有对应种类的硬证据
                // （单号/车次/航班号/金额+账单词）
                // 就不出卡，防 AI 把促销文案认成快
                // 递这类看错（NS 回递前已拦一道，
                // 这里是出卡口的最后一道）。
                String gateText = (d.title == null
                        ? "" : d.title) + " "
                        + (d.text == null ? "" : d.text)
                        + " " + (d.bigText == null
                                ? "" : d.bigText);
                if (!InfoParse.aiCardPlausible(kind,
                        gateText)) {
                    FileLog.i("Light info ai card"
                            + " rejected kind=" + kind
                            + " (gate)");
                    continue;
                }
                InfoParse.Card ic = new InfoParse.Card();
                ic.kind = kind;
                ic.ai = true;
                ic.title = p[2].isEmpty() ? kind : p[2];
                ic.sub = p[3];
                ic.extra = "";
                ic.source = d.pkg;
                ic.copyText = p[5].isEmpty() ? null : p[5];
                ic.eventTime = ev;
                ic.createdAt = d.postTime;
                ic.id = "ai:" + kind + ":"
                        + (ic.copyText != null
                                ? ic.copyText : ic.title)
                        + "|" + ev;
                ic.fp = "ai|" + kind + "|" + ic.title
                        + "|" + ev;
                // v769: 兜底再查一次身份（指纹/id)，
                // 防同一张卡换 key 回递时绕过 key 堵点。
                if (isInfoCardDeleted(ic, key)) {
                    FileLog.i("Light info ai card blocked"
                            + " (deleted) kind=" + kind);
                    continue;
                }
                lightInfoCards.put(ic.id, ic);
                lightInfoKeyToId.put(key, ic.id);
                // v738: AI 补出的快递卡同样并码。
                mergeStackCodesIntoCard(ic);
                FileLog.i("Light info ai card kind=" + kind
                        + " key=" + key);
                if (ev > 0 && FeatureFlags.infoRemind
                        && ("train".equals(kind)
                                || "flight".equals(kind)
                                || "movie".equals(kind)
                                || "show".equals(kind)
                                || "bus".equals(kind)
                                || "ticket".equals(kind))) {
                    sendInfoRemind(true, ic);
                }
                changed = true;
            } else if (!kind.equals(cur.kind)) {
                FileLog.i("Light info ai disagree kind"
                        + " local=" + cur.kind + " ai=" + kind
                        + " key=" + key);
            } else if (cur.eventTime <= 0 && ev > 0) {
                cur.eventTime = ev;
                FileLog.i("Light info ai fill time kind="
                        + kind + " key=" + key);
                if (FeatureFlags.infoRemind
                        && ("train".equals(kind)
                                || "flight".equals(kind)
                                || "movie".equals(kind)
                                || "show".equals(kind)
                                || "bus".equals(kind)
                                || "ticket".equals(kind))) {
                    sendInfoRemind(true, cur);
                }
                changed = true;
            } else {
                FileLog.i("Light info ai verified kind="
                        + kind + " key=" + key);
            }
        }
        if (changed) {
            saveLightInfoCards();
            if (lightPanelAdded && !lightPanelRecallMode) {
                rebuildLightPanelRows();
            }
            refreshLightDot();
        }
    }

    /** v601: 通知离开收纳（打开/左滑/溢出/清除都经
     * lightPushRecall，或源通知被移除）时联动收卡：
     * 同一张卡还有别的通知 key 映射着就不删卡。 */
    private void removeInfoCardForKey(String key) {
        if (key == null) {
            return;
        }
        // v774: 条目离栈——挂起中的低核心卡与兜底
        // 计时器一并作废。
        cancelHeldInfoCard(key);
        String id = lightInfoKeyToId.remove(key);
        // v738: 被摘掉的若是并进卡里的码，码区随源
        // 通知一起撤（卡本体留不留由下面的映射计数
        // 决定，这里只清码并落盘）。
        if (id != null) {
            InfoParse.Card mc = lightInfoCards.get(id);
            if (mc != null && key.equals(mc.codeSrcKey)
                    && mc.code != null) {
                mc.code = null;
                mc.codeLabel = null;
                mc.cabinet = null;
                mc.codeSrcKey = null;
                mc.codeTime = 0;
                saveLightInfoCards();
                FileLog.i("Light courier code unmerged card="
                        + id);
            }
        }
        if (id == null
                || lightInfoKeyToId.containsValue(id)) {
            return;
        }
        InfoParse.Card ic = lightInfoCards.remove(id);
        if (ic != null) {
            saveLightInfoCards();
            if (ic.eventTime > 0) {
                sendInfoRemind(false, ic);
            }
        }
    }

    /** v601: 提醒排期/取消广播给 App 进程（NS 转
     * InfoRemindReceiver 排精确闹钟）。 */
    private void sendInfoRemind(boolean schedule,
            InfoParse.Card ic) {
        if (app == null || ic == null) {
            return;
        }
        android.content.Intent intent =
                new android.content.Intent(schedule
                        ? NotificationService.ACTION_INFO_REMIND
                        : NotificationService
                                .ACTION_INFO_REMIND_CANCEL);
        intent.putExtra("id", ic.id);
        intent.putExtra("title", ic.title);
        intent.putExtra("sub", ic.sub);
        intent.putExtra("kind", ic.kind);
        intent.putExtra("event", ic.eventTime);
        try {
            app.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
    }

    /** v601: 信息卡开关翻动（XposedEntry 调）：关掉
     * 就清掉全部信息卡（提醒一并取消）并重建面板。 */
    public void onInfoCardsChanged() {
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (!FeatureFlags.infoCards) {
                    for (InfoParse.Card ic
                            : lightInfoCards.values()) {
                        if (ic.eventTime > 0) {
                            sendInfoRemind(false, ic);
                        }
                    }
                    lightInfoCards.clear();
                    lightInfoKeyToId.clear();
                    saveLightInfoCards();
                }
                if (lightPanelAdded && !lightPanelRecallMode) {
                    rebuildLightPanelRows();
                }
                refreshLightDot();
            }
        });
    }

    private static final String INFO_CARDS_PATH =
            "/sdcard/flymebobo/info_cards.txt";

    /** v601: 信息卡落盘（镜像同款格式：每行一条、制
     * 表符分隔、字段 URL 编码）。 */
    private void saveLightInfoCards() {
        try {
            StringBuilder sb = new StringBuilder();
            for (InfoParse.Card ic : lightInfoCards.values()) {
                String srcKey = "";
                for (java.util.Map.Entry<String, String> e
                        : lightInfoKeyToId.entrySet()) {
                    if (e.getValue().equals(ic.id)) {
                        srcKey = e.getKey();
                        // v738: 一票一卡的卡挂着两个
                        // key（信息源 + 码源）时，落盘
                        // 的源 key 优先记信息源那个；
                        // 码源 key 另存 codeSrcKey 字
                        // 段、载入时补回映射。
                        if (!e.getKey().equals(
                                ic.codeSrcKey)) {
                            break;
                        }
                    }
                }
                sb.append("I\t")
                        .append(mirrorField(ic.id)).append('\t')
                        .append(mirrorField(ic.kind)).append('\t')
                        .append(mirrorField(ic.title)).append('\t')
                        .append(mirrorField(ic.sub)).append('\t')
                        .append(mirrorField(ic.extra)).append('\t')
                        .append(mirrorField(ic.copyText))
                        .append('\t')
                        .append(ic.eventTime).append('\t')
                        .append(mirrorField(srcKey)).append('\t')
                        .append(ic.createdAt).append('\t')
                        .append(ic.ai ? "1" : "").append('\t')
                        .append(mirrorField(ic.fp))
                        .append('\t')
                        .append(mirrorField(ic.code))
                        .append('\t')
                        .append(mirrorField(ic.codeLabel))
                        .append('\t')
                        .append(mirrorField(ic.cabinet))
                        .append('\t')
                        .append(mirrorField(ic.codeSrcKey))
                        .append('\t')
                        .append(ic.codeTime)
                        .append('\n');
            }
            java.io.File f = new java.io.File(INFO_CARDS_PATH);
            if (f.getParentFile() != null) {
                f.getParentFile().mkdirs();
            }
            java.io.FileOutputStream fos =
                    new java.io.FileOutputStream(f);
            fos.write(sb.toString().getBytes("UTF-8"));
            fos.close();
        } catch (Throwable ignored) {
        }
    }

    /** v601: 启动后恢复信息卡（refreshLightDot 里懒
     * 加载一次）。事件时间已过 24 小时的卡丢弃。 */
    private void loadLightInfoCards() {
        if (lightInfoLoaded) {
            return;
        }
        lightInfoLoaded = true;
        try {
            java.io.File f = new java.io.File(INFO_CARDS_PATH);
            if (!f.exists()) {
                return;
            }
            java.io.BufferedReader br =
                    new java.io.BufferedReader(
                            new java.io.InputStreamReader(
                                    new java.io.FileInputStream(f),
                                    "UTF-8"));
            String line;
            long cutoff = System.currentTimeMillis()
                    - 24L * 3600 * 1000;
            while ((line = br.readLine()) != null) {
                String[] p = line.split("\t", -1);
                if (p.length < 10 || !"I".equals(p[0])) {
                    continue;
                }
                InfoParse.Card ic = new InfoParse.Card();
                ic.id = mirrorUnfield(p[1]);
                ic.kind = mirrorUnfield(p[2]);
                ic.title = mirrorUnfield(p[3]);
                ic.sub = mirrorUnfield(p[4]);
                ic.extra = mirrorUnfield(p[5]);
                String cp = mirrorUnfield(p[6]);
                ic.copyText = cp.isEmpty() ? null : cp;
                try {
                    ic.eventTime = Long.parseLong(p[7]);
                    ic.createdAt = Long.parseLong(p[9]);
                } catch (Throwable ignored) {
                }
                // v605: AI 产出标记（旧文件无此字段，缺省本地）。
                ic.ai = p.length > 10 && "1".equals(p[10]);
                // v606: 票据指纹（旧文件无此字段则为 null，
                // 同票合并对老卡不生效，新短信来了自然补）。
                if (p.length > 11) {
                    String fpv = mirrorUnfield(p[11]);
                    ic.fp = fpv.isEmpty() ? null : fpv;
                }
                // v738: 并入的取件码（旧文件无此段）。
                if (p.length > 16) {
                    String cv = mirrorUnfield(p[12]);
                    ic.code = cv.isEmpty() ? null : cv;
                    String cl = mirrorUnfield(p[13]);
                    ic.codeLabel = cl.isEmpty()
                            ? null : cl;
                    String cb = mirrorUnfield(p[14]);
                    ic.cabinet = cb.isEmpty() ? null : cb;
                    String ck = mirrorUnfield(p[15]);
                    ic.codeSrcKey = ck.isEmpty()
                            ? null : ck;
                    try {
                        ic.codeTime = Long.parseLong(p[16]);
                    } catch (Throwable ignored) {
                    }
                }
                if (ic.eventTime > 0 && ic.eventTime < cutoff) {
                    continue;
                }
                lightInfoCards.put(ic.id, ic);
                String srcKey = mirrorUnfield(p[8]);
                if (!srcKey.isEmpty()) {
                    lightInfoKeyToId.put(srcKey, ic.id);
                }
                // v738: 码源 key 的映射从 codeSrcKey
                // 补回（落盘的单 srcKey 只记一个）。
                if (ic.codeSrcKey != null
                        && !ic.codeSrcKey.isEmpty()) {
                    lightInfoKeyToId.put(ic.codeSrcKey,
                            ic.id);
                }
            }
            br.close();
            FileLog.i("Light info cards loaded n="
                    + lightInfoCards.size());
        } catch (Throwable ignored) {
        }
    }

    private static final String INFO_DELETED_PATH =
            "/sdcard/flymebobo/info_deleted.txt";

    /** v769: 已删名单懒加载（与信息卡落盘同格式：
     * 每行一条、制表符分隔、字段 URL 编码；源 key
     * 逐个编码后逗号拼接）。 */
    private void ensureInfoDeletedLoaded() {
        if (lightInfoDeletedLoaded) {
            return;
        }
        lightInfoDeletedLoaded = true;
        try {
            java.io.File f = new java.io.File(
                    INFO_DELETED_PATH);
            if (!f.exists()) {
                return;
            }
            java.io.BufferedReader br =
                    new java.io.BufferedReader(
                            new java.io.FileReader(f));
            String line;
            while ((line = br.readLine()) != null) {
                String[] p = line.split("\t", -1);
                if (p.length < 6 || !"D".equals(p[0])) {
                    continue;
                }
                InfoDeletedRec r = new InfoDeletedRec();
                String fpv = mirrorUnfield(p[1]);
                r.fp = fpv.isEmpty() ? null : fpv;
                String idv = mirrorUnfield(p[2]);
                r.id = idv.isEmpty() ? null : idv;
                if (!p[3].isEmpty()) {
                    for (String ek : p[3].split(",")) {
                        String k = mirrorUnfield(ek);
                        if (!k.isEmpty()) {
                            r.keys.add(k);
                        }
                    }
                }
                try {
                    r.eventTime = Long.parseLong(p[4]);
                    r.deletedAt = Long.parseLong(p[5]);
                } catch (Throwable ignored) {
                }
                if (r.fp != null || r.id != null
                        || !r.keys.isEmpty()) {
                    lightInfoDeleted.add(r);
                }
            }
            br.close();
            pruneInfoDeleted();
            FileLog.i("Light info deleted loaded n="
                    + lightInfoDeleted.size());
        } catch (Throwable ignored) {
        }
    }

    /** v769: 名单清理——事件时间已过 24 小时清；
     * 无事件时间的记满 7 天清；总量上限 200 条、
     * 超了删最旧。源通知真消失的清理由
     * clearInfoDeletedForKey 在移除回调里做。 */
    private void pruneInfoDeleted() {
        long now = System.currentTimeMillis();
        java.util.Iterator<InfoDeletedRec> it =
                lightInfoDeleted.iterator();
        while (it.hasNext()) {
            InfoDeletedRec r = it.next();
            if (r.eventTime > 0
                    && now > r.eventTime + 86400000L) {
                it.remove();
            } else if (r.eventTime <= 0
                    && r.deletedAt > 0
                    && now - r.deletedAt > 7L * 86400000L) {
                it.remove();
            }
        }
        while (lightInfoDeleted.size() > 200) {
            lightInfoDeleted.remove(0);
        }
    }

    private void saveInfoDeleted() {
        pruneInfoDeleted();
        try {
            StringBuilder sb = new StringBuilder();
            for (InfoDeletedRec r : lightInfoDeleted) {
                StringBuilder ks = new StringBuilder();
                for (String k : r.keys) {
                    if (ks.length() > 0) {
                        ks.append(',');
                    }
                    ks.append(mirrorField(k));
                }
                sb.append("D\t")
                        .append(mirrorField(r.fp)).append('\t')
                        .append(mirrorField(r.id)).append('\t')
                        .append(ks.toString()).append('\t')
                        .append(r.eventTime).append('\t')
                        .append(r.deletedAt)
                        .append('\n');
            }
            java.io.File f = new java.io.File(
                    INFO_DELETED_PATH);
            if (f.getParentFile() != null) {
                f.getParentFile().mkdirs();
            }
            java.io.FileOutputStream fos =
                    new java.io.FileOutputStream(f);
            fos.write(sb.toString().getBytes("UTF-8"));
            fos.close();
        } catch (Throwable ignored) {
        }
    }

    /** v769: 用户亲手删卡（检票/删除键、分页删除
     * 签都走 onInfoCardDelete；分离式卡面删除钮在
     * 各自点击体里调）时记名——必须在映射拆掉之前
     * 调：身份取指纹优先、id 兜底，连同当时挂在卡
     * 上的全部源通知 key（信息源+并入码源）。同
     * 身份重复记名只留最新一条。 */
    private void noteInfoCardDeleted(InfoParse.Card ic) {
        if (ic == null) {
            return;
        }
        ensureInfoDeletedLoaded();
        InfoDeletedRec r = new InfoDeletedRec();
        r.fp = ic.fp;
        r.id = ic.id;
        for (java.util.Map.Entry<String, String> e
                : lightInfoKeyToId.entrySet()) {
            if (e.getKey() != null
                    && e.getValue() != null
                    && e.getValue().equals(ic.id)
                    && !r.keys.contains(e.getKey())) {
                r.keys.add(e.getKey());
            }
        }
        if (ic.codeSrcKey != null
                && !r.keys.contains(ic.codeSrcKey)) {
            r.keys.add(ic.codeSrcKey);
        }
        r.eventTime = ic.eventTime;
        r.deletedAt = System.currentTimeMillis();
        java.util.Iterator<InfoDeletedRec> it =
                lightInfoDeleted.iterator();
        while (it.hasNext()) {
            InfoDeletedRec o = it.next();
            if ((r.fp != null && r.fp.equals(o.fp))
                    || (r.id != null
                            && r.id.equals(o.id))) {
                it.remove();
            }
        }
        lightInfoDeleted.add(r);
        saveInfoDeleted();
        FileLog.i("Light info deleted noted kind="
                + ic.kind + " fp=" + ic.fp
                + " keys=" + r.keys.size());
    }

    /** v769: 落卡前查已删名单——指纹同（改签也是
     * 同一张，用户删了就是删了，不许借改签复
     * 活）、id 同、或源 key 同且指纹不冲突，任一
     * 命中就不落。真正的新票指纹不同，不受影响。 */
    private boolean isInfoCardDeleted(InfoParse.Card ic,
            String srcKey) {
        if (ic == null) {
            return false;
        }
        ensureInfoDeletedLoaded();
        for (InfoDeletedRec r : lightInfoDeleted) {
            if (ic.fp != null && ic.fp.equals(r.fp)) {
                return true;
            }
            if (ic.id != null && ic.id.equals(r.id)) {
                return true;
            }
            if (srcKey != null
                    && r.keys.contains(srcKey)
                    && (r.fp == null || ic.fp == null
                            || r.fp.equals(ic.fp))) {
                return true;
            }
        }
        return false;
    }

    /** v769: AI 核对回递是按通知 key 处置的——key
     * 在已删名单里就整行跳过（补卡、补时间都不
     * 做），这是删卡后 AI 回递把卡补回来的主堵
     * 点。 */
    private boolean isInfoKeyDeleted(String key) {
        if (key == null) {
            return false;
        }
        ensureInfoDeletedLoaded();
        for (InfoDeletedRec r : lightInfoDeleted) {
            if (r.keys.contains(key)) {
                return true;
            }
        }
        return false;
    }

    /** v769: 源通知真正消失（被划掉/应用撤回，移
     * 除回调里调）时把该 key 从名单里摘掉；一条
     * 记录的 key 全摘完才整条清掉。 */
    private void clearInfoDeletedForKey(String key) {
        if (key == null) {
            return;
        }
        ensureInfoDeletedLoaded();
        boolean changed = false;
        java.util.Iterator<InfoDeletedRec> it =
                lightInfoDeleted.iterator();
        while (it.hasNext()) {
            InfoDeletedRec r = it.next();
            if (r.keys.remove(key)) {
                changed = true;
                if (r.keys.isEmpty()) {
                    it.remove();
                }
            }
        }
        if (changed) {
            saveInfoDeleted();
            FileLog.i("Light info deleted clear key");
        }
    }

    private static final String INFO_TM_PATH =
            "/sdcard/flymebobo/info_timemachine.txt";

    /** v810: 时光机快照懒加载（与信息卡落盘同格
     * 式：每行一条、制表符分隔、字段 URL 编码；
     * 字段序与 info_cards.txt 的 I 行对齐，尾部
     * 追加 deletedAt 与 source 两字段）。存量已
     * 删名单里没有快照的旧条目不生成时光机条
     * 目、保持拉黑，口径不变。 */
    private void ensureInfoTmLoaded() {
        if (lightInfoTmLoaded) {
            return;
        }
        lightInfoTmLoaded = true;
        try {
            java.io.File f = new java.io.File(
                    INFO_TM_PATH);
            if (!f.exists()) {
                return;
            }
            java.io.BufferedReader br =
                    new java.io.BufferedReader(
                            new java.io.InputStreamReader(
                                    new java.io.FileInputStream(f),
                                    "UTF-8"));
            String line;
            while ((line = br.readLine()) != null) {
                String[] p = line.split("\t", -1);
                if (p.length < 10 || !"T".equals(p[0])) {
                    continue;
                }
                InfoParse.Card ic = new InfoParse.Card();
                ic.id = mirrorUnfield(p[1]);
                ic.kind = mirrorUnfield(p[2]);
                ic.title = mirrorUnfield(p[3]);
                ic.sub = mirrorUnfield(p[4]);
                ic.extra = mirrorUnfield(p[5]);
                String cp = mirrorUnfield(p[6]);
                ic.copyText = cp.isEmpty() ? null : cp;
                try {
                    ic.eventTime = Long.parseLong(p[7]);
                    ic.createdAt = Long.parseLong(p[9]);
                } catch (Throwable ignored) {
                }
                ic.ai = p.length > 10 && "1".equals(p[10]);
                if (p.length > 11) {
                    String fpv = mirrorUnfield(p[11]);
                    ic.fp = fpv.isEmpty() ? null : fpv;
                }
                if (p.length > 16) {
                    String cv = mirrorUnfield(p[12]);
                    ic.code = cv.isEmpty() ? null : cv;
                    String cl = mirrorUnfield(p[13]);
                    ic.codeLabel = cl.isEmpty()
                            ? null : cl;
                    String cb = mirrorUnfield(p[14]);
                    ic.cabinet = cb.isEmpty()
                            ? null : cb;
                    String ck = mirrorUnfield(p[15]);
                    ic.codeSrcKey = ck.isEmpty()
                            ? null : ck;
                    try {
                        ic.codeTime = Long.parseLong(p[16]);
                    } catch (Throwable ignored) {
                    }
                }
                InfoTmRec r = new InfoTmRec();
                r.card = ic;
                String sk = mirrorUnfield(p[8]);
                r.srcKey = sk.isEmpty() ? null : sk;
                if (p.length > 17) {
                    try {
                        r.deletedAt = Long.parseLong(p[17]);
                    } catch (Throwable ignored) {
                    }
                }
                if (p.length > 18) {
                    String sv = mirrorUnfield(p[18]);
                    ic.source = sv.isEmpty() ? null : sv;
                }
                if (ic.id != null && !ic.id.isEmpty()) {
                    lightInfoTm.add(r);
                }
            }
            br.close();
            pruneInfoTm();
            FileLog.i("Light info tm loaded n="
                    + lightInfoTm.size());
        } catch (Throwable ignored) {
        }
    }

    /** v810: 快照清理——与已删名单同口径：事件
     * 时间已过 24 小时清；无事件时间的记满 7 天
     * 清；总量上限 200 条、超了删最旧（列表尾
     * 部）。快照清掉后指纹仍按已删名单自己的口
     * 径存续，两边过期节奏一致。 */
    private void pruneInfoTm() {
        long now = System.currentTimeMillis();
        java.util.Iterator<InfoTmRec> it =
                lightInfoTm.iterator();
        while (it.hasNext()) {
            InfoTmRec r = it.next();
            long ev = r.card != null
                    ? r.card.eventTime : 0;
            if (ev > 0 && now > ev + 86400000L) {
                it.remove();
            } else if (ev <= 0 && r.deletedAt > 0
                    && now - r.deletedAt > 7L * 86400000L) {
                it.remove();
            }
        }
        while (lightInfoTm.size() > 200) {
            lightInfoTm.remove(lightInfoTm.size() - 1);
        }
    }

    private void saveInfoTm() {
        pruneInfoTm();
        try {
            StringBuilder sb = new StringBuilder();
            for (InfoTmRec r : lightInfoTm) {
                InfoParse.Card ic = r.card;
                if (ic == null) {
                    continue;
                }
                sb.append("T\t")
                        .append(mirrorField(ic.id)).append('\t')
                        .append(mirrorField(ic.kind)).append('\t')
                        .append(mirrorField(ic.title)).append('\t')
                        .append(mirrorField(ic.sub)).append('\t')
                        .append(mirrorField(ic.extra)).append('\t')
                        .append(mirrorField(ic.copyText))
                        .append('\t')
                        .append(ic.eventTime).append('\t')
                        .append(mirrorField(r.srcKey))
                        .append('\t')
                        .append(ic.createdAt).append('\t')
                        .append(ic.ai ? "1" : "").append('\t')
                        .append(mirrorField(ic.fp))
                        .append('\t')
                        .append(mirrorField(ic.code))
                        .append('\t')
                        .append(mirrorField(ic.codeLabel))
                        .append('\t')
                        .append(mirrorField(ic.cabinet))
                        .append('\t')
                        .append(mirrorField(ic.codeSrcKey))
                        .append('\t')
                        .append(ic.codeTime).append('\t')
                        .append(r.deletedAt).append('\t')
                        .append(mirrorField(ic.source))
                        .append('\n');
            }
            java.io.File f = new java.io.File(
                    INFO_TM_PATH);
            if (f.getParentFile() != null) {
                f.getParentFile().mkdirs();
            }
            java.io.FileOutputStream fos =
                    new java.io.FileOutputStream(f);
            fos.write(sb.toString().getBytes("UTF-8"));
            fos.close();
        } catch (Throwable ignored) {
        }
    }

    /** v810: 整卡深拷贝（删卡流程后面会改活卡的
     * 并入码字段，快照必须在记名当口冻住）。 */
    private static InfoParse.Card copyInfoCard(
            InfoParse.Card ic) {
        InfoParse.Card c = new InfoParse.Card();
        c.id = ic.id;
        c.kind = ic.kind;
        c.title = ic.title;
        c.sub = ic.sub;
        c.extra = ic.extra;
        c.source = ic.source;
        c.copyText = ic.copyText;
        c.ai = ic.ai;
        c.fp = ic.fp;
        c.eventTime = ic.eventTime;
        c.cores = ic.cores;
        c.createdAt = ic.createdAt;
        c.code = ic.code;
        c.codeLabel = ic.codeLabel;
        c.cabinet = ic.cabinet;
        c.codeSrcKey = ic.codeSrcKey;
        c.codeTime = ic.codeTime;
        return c;
    }

    /** v810: 删卡记时光机快照——必须在映射拆掉
     * 之前调（与 noteInfoCardDeleted 同点位）：
     * 源 key 按信息卡落盘同口径取（优先信息源、
     * 非并入的码源）。同身份重复记名只留最新一
     * 条、排到最前。 */
    private void noteInfoCardTimeMachine(
            InfoParse.Card ic) {
        if (ic == null || ic.id == null) {
            return;
        }
        ensureInfoTmLoaded();
        InfoTmRec r = new InfoTmRec();
        r.card = copyInfoCard(ic);
        for (java.util.Map.Entry<String, String> e
                : lightInfoKeyToId.entrySet()) {
            if (e.getValue() != null
                    && e.getValue().equals(ic.id)) {
                r.srcKey = e.getKey();
                if (!e.getKey().equals(ic.codeSrcKey)) {
                    break;
                }
            }
        }
        r.deletedAt = System.currentTimeMillis();
        java.util.Iterator<InfoTmRec> it =
                lightInfoTm.iterator();
        while (it.hasNext()) {
            InfoTmRec o = it.next();
            if ((ic.fp != null && o.card != null
                    && ic.fp.equals(o.card.fp))
                    || (o.card != null
                            && ic.id.equals(o.card.id))) {
                it.remove();
            }
        }
        lightInfoTm.add(0, r);
        saveInfoTm();
        FileLog.i("Light info tm noted kind=" + ic.kind
                + " fp=" + ic.fp);
    }

    /** v810: 恢复时把该卡的已删记录整条摘掉（指
     * 纹或 id 命中即摘）——卡要回来，名单里这条
     * 的指纹/id/源 key 拦截一并解除。 */
    private void removeInfoDeletedForCard(
            InfoParse.Card ic) {
        if (ic == null) {
            return;
        }
        ensureInfoDeletedLoaded();
        boolean changed = false;
        java.util.Iterator<InfoDeletedRec> it =
                lightInfoDeleted.iterator();
        while (it.hasNext()) {
            InfoDeletedRec r = it.next();
            if ((ic.fp != null && ic.fp.equals(r.fp))
                    || (ic.id != null
                            && ic.id.equals(r.id))) {
                it.remove();
                changed = true;
            }
        }
        if (changed) {
            saveInfoDeleted();
        }
    }

    /** v810: 时光机点按快照行 = 恢复——快照出
     * 时光机、指纹摘已删名单、卡按落卡同口径落
     * 回面板分页（源 key 映射补回）；事件时间还
     * 在未来且票类提醒开着，重挂提醒。恢复后回
     * 收纳视图，让用户直接看见卡落回分页。 */
    private void restoreInfoTmCard(InfoTmRec rec) {
        if (rec == null || rec.card == null) {
            return;
        }
        ensureInfoTmLoaded();
        if (!lightInfoTm.remove(rec)) {
            return;
        }
        saveInfoTm();
        InfoParse.Card ic = rec.card;
        removeInfoDeletedForCard(ic);
        String prevId = null;
        if (rec.srcKey != null && !rec.srcKey.isEmpty()) {
            prevId = lightInfoKeyToId.put(rec.srcKey,
                    ic.id);
        }
        if (ic.codeSrcKey != null
                && !ic.codeSrcKey.isEmpty()) {
            String prev2 = lightInfoKeyToId.put(
                    ic.codeSrcKey, ic.id);
            if (prevId == null) {
                prevId = prev2;
            }
        }
        if (prevId != null && !prevId.equals(ic.id)
                && !lightInfoKeyToId.containsValue(prevId)) {
            lightInfoCards.remove(prevId);
        }
        lightInfoCards.put(ic.id, ic);
        saveLightInfoCards();
        if (ic.eventTime > System.currentTimeMillis()
                && FeatureFlags.infoRemind) {
            sendInfoRemind(true, ic);
        }
        FileLog.i("Light info card restored fp="
                + ic.fp);
        refreshLightDot();
        if (lightPanelAdded) {
            lightPanelRecallMode = false;
            rebuildLightPanelRows();
        }
    }

    /** v810: 时光机左滑快照行 = 真删——快照清
     * 掉，指纹留在已删名单里继续永久拦（名单一
     * 字不动）。 */
    private void purgeInfoTmCard(InfoTmRec rec) {
        if (rec == null || rec.card == null) {
            return;
        }
        ensureInfoTmLoaded();
        if (!lightInfoTm.remove(rec)) {
            return;
        }
        saveInfoTm();
        FileLog.i("Light info card purged fp="
                + rec.card.fp);
        if (lightPanelAdded) {
            if (recallStack.isEmpty()
                    && lightInfoTm.isEmpty()
                    && lightPanelRecallMode) {
                lightPanelRecallMode = false;
            }
            rebuildLightPanelRows();
        }
    }

    private static String mirrorUnfield(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        try {
            return java.net.URLDecoder.decode(s, "UTF-8");
        } catch (Throwable t) {
            return "";
        }
    }

    // v591: 呼吸灯边缘发光——独立小窗（不触摸、只发
    // 光）：径向渐变光晕贴在小签所在的屏幕边缘，透明
    // 度跟呼吸动画同拍，放歌时颜色跟签一起流转。
    // v828: 细贴边形态的边缘发光按 wei 令整套取消
    // （绑定窄带已删、独立光晕窗口在细贴边下恒撤），
    // 本组字段只剩小签形态（已下线）的死分支还在用。
    private View lightGlowRoot;
    private GradientDrawable lightGlowBg;
    // v687/v688: 细条窗口定宽块（透明、不可点——触摸
    // 穿过它落到根的手势监听上）。作用是把窗口宽度钉
    // 在细条本身的 12dp：不放大（不挡后面应用的点击，
    // wei 定）、也不缩水（划动手势的起点稳稳落在窗
    // 口里）。
    private View lightTouchCatcher;
    private WindowManager.LayoutParams lightGlowParams;
    private boolean lightGlowAdded;

    /** v595: 光晕按当前呼吸灯颜色重设渐变（放歌流转时
     * 不调——流转自己在写颜色）。 */
    private void applyLightGlowColors() {
        if (lightGlowBg == null) {
            return;
        }
        int dc = FeatureFlags.lightDotColorInt();
        // v673: 细贴边时光晕调淡（wei 定：淡淡的）。
        // v678: 105 太淡、亮壁纸上看不见（wei 报「没
        // 有吗」）——提浓到 150，仍比小签的 165 略收。
        int ga = FeatureFlags.lightSlimDot ? 150 : 165;
        lightGlowBg.setColors(new int[]{
                Color.argb(ga, Color.red(dc), Color.green(dc),
                        Color.blue(dc)),
                Color.argb(0, Color.red(dc), Color.green(dc),
                        Color.blue(dc))});
    }

    private void ensureLightGlow() {
        if (lightGlowRoot != null) {
            return;
        }
        lightGlowBg = new GradientDrawable();
        lightGlowBg.setGradientType(
                GradientDrawable.RADIAL_GRADIENT);
        lightGlowBg.setGradientRadius(dp(80));
        applyLightGlowColors();
        lightGlowRoot = new View(app);
        lightGlowRoot.setBackground(lightGlowBg);
        lightGlowParams = new WindowManager.LayoutParams(
                dp(84), dp(170),
                persistentWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams
                                .FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams
                                .FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lightGlowParams.setTitle("flymebobo-lightglow");
        edgeToEdgeLp(lightGlowParams);
    }

    /** v710: 让边缘窗口真正贴到屏幕边——默认挖孔
     * 策略只许窗口在「短边」进挖孔区：竖屏时左右边
     * 是短边、贴得上；横屏时左右边变长边，窗口被
     * 挖孔内边距整窗顶离边缘（wei 实测细条悬空约
     * 13dp）。配方同 fullscreenAnimParams。 */
    private static void edgeToEdgeLp(
            WindowManager.LayoutParams lp) {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            lp.layoutInDisplayCutoutMode = WindowManager
                    .LayoutParams
                    .LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            try {
                lp.setFitInsetsTypes(0);
            } catch (Throwable ignored) {
            }
        } else if (android.os.Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager
                    .LayoutParams
                    .LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
    }

    private void applyLightGlowPos() {
        if (lightGlowRoot == null || lightGlowParams == null
                || lightDotParams == null) {
            return;
        }
        boolean right = lightDotRightEff();
        lightGlowParams.gravity = (right ? Gravity.END
                : Gravity.START) | Gravity.TOP;
        // v749: 横屏时光晕跟小签一起离边悬浮（x 与
        // lightDotParams 的横屏锚点同值），竖屏归零。
        lightGlowParams.x = lightLandscapeNow()
                ? dp(10) : 0;
        // v596: 签顶 = 窗口 y + 12（触摸扩区 padding），
        // 光晕中心按签中心对齐：y + 12 + 19。
        // v828: 细贴边的线性窄带分支已删（边缘发光取
        // 消）——本方法只剩小签形态的径向光晕在走。
        lightGlowBg.setGradientType(
                GradientDrawable.RADIAL_GRADIENT);
        lightGlowBg.setGradientRadius(dp(80));
        lightGlowParams.width = dp(84);
        lightGlowParams.height = dp(170);
        // v689: 小签移到屏幕顶时光晕跟不上去（wei
        // 报）——光晕窗高 170、中心要对齐签中心时窗
        // 口 y 算出负数，被系统钳回屏内、中心就落到
        // 签下方了。改法：窗口 y 钳在屏内，改为移动
        // 渐变中心在窗内的相对位置，让光团中心始终
        // 钉在签中心上，顶/底都跟得住。
        int centerAbs = lightDotParams.y + dp(12)
                + dp(19);
        int sh = app.getResources().getDisplayMetrics()
                .heightPixels;
        int gy = centerAbs - dp(85);
        if (gy < 0) {
            gy = 0;
        }
        if (gy > sh - dp(170)) {
            gy = sh - dp(170);
        }
        lightGlowParams.y = gy;
        float cy = (float) (centerAbs - gy)
                / (float) dp(170);
        lightGlowBg.setGradientCenter(
                right ? 1f : 0f, cy);
        if (!lightMusicPlaying) {
            applyLightGlowColors();
        }
        if (lightGlowAdded && wm != null) {
            try {
                wm.updateViewLayout(lightGlowRoot,
                        lightGlowParams);
            } catch (Throwable ignored) {
            }
        }
    }

    private void syncLightGlow() {
        // v690: 壳界面让位中光晕不许自己回来。
        if (lightShellDown) {
            removeLightGlow();
            return;
        }
        // v783: 场景让位中（仅小签形态置位）光晕同理，
        // 不能单独飘在视频上。
        if (lightSceneHidden && !FeatureFlags.lightSlimDot) {
            removeLightGlow();
            return;
        }
        if (FeatureFlags.lightSlimDot) {
            // v828: 细贴边无边缘发光（wei 令取消）——
            // 独立光晕窗口恒撤，细条本体单独渲染。
            removeLightGlow();
            return;
        }
        if (!lightDotAdded
                || app == null || wm == null) {
            removeLightGlow();
            return;
        }
        ensureLightGlow();
        applyLightGlowPos();
        if (!lightGlowAdded && lightGlowRoot != null) {
            try {
                wm.addView(lightGlowRoot, lightGlowParams);
                lightGlowAdded = true;
            } catch (Throwable ignored) {
            }
        }
    }

    private void removeLightGlow() {
        if (lightGlowAdded && lightGlowRoot != null
                && wm != null) {
            try {
                wm.removeViewImmediate(lightGlowRoot);
            } catch (Throwable ignored) {
            }
        }
        lightGlowAdded = false;
    }

    /** v655: 边缘呼出带——小签因栈空隐藏时，在它
     * 原来的位置留一条看不见的窄带，从边缘向内滑
     * 一下呼出面板（wei 定：没通知时也能呼出来看
     * 东西）。小签在时不建，免得跟点小签打架。 */
    private void ensureLightSwipeZone() {
        if (lightSwipeZone != null) {
            return;
        }
        lightSwipeZone = new View(app);
        lightSwipeZone.setOnTouchListener(
                new View.OnTouchListener() {
            private float downX;
            private float downY;
            private boolean fired;
            @Override
            public boolean onTouch(View v,
                    android.view.MotionEvent e) {
                if (lightPanelAdded) {
                    return true;
                }
                boolean right = FeatureFlags.lightDotRight();
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        fired = false;
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (!fired) {
                            float dx = e.getRawX() - downX;
                            float dy = e.getRawY() - downY;
                            float inward = right ? -dx : dx;
                            if (inward > dp(18)
                                    && Math.abs(dy) < dp(60)) {
                                fired = true;
                                FileLog.i("Light summon swipe");
                                hideLightSwipeZone();
                                showLightPanelSummoned();
                            }
                        }
                        return true;
                    case android.view.MotionEvent.ACTION_UP:
                        // v676: MOVE 被系统吃掉时用总
                        // 位移兜底（边缘手势区先天弱）。
                        if (!fired) {
                            float dx = e.getRawX() - downX;
                            float dy = e.getRawY() - downY;
                            float inward = right ? -dx : dx;
                            if (inward > dp(18)
                                    && Math.abs(dy) < dp(60)) {
                                fired = true;
                                FileLog.i("Light summon"
                                        + " swipe (up)");
                                hideLightSwipeZone();
                                showLightPanelSummoned();
                            }
                        }
                        return true;
                    default:
                        return true;
                }
            }
        });
        lightSwipeParams = new WindowManager.LayoutParams(
                dp(24), dp(150),
                persistentWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams
                                .FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lightSwipeParams.setTitle("flymebobo-swzone");
        // v816: 呼出带建好顺手注册横屏手势监听（栈空
        // 只剩呼出带时监听也得在，band 分支靠它）。
        ensureLandMonitor();
    }

    private void showLightSwipeZone() {
        if (app == null || wm == null
                || !FeatureFlags.lightMode
                // v786: 呼出带常开（wei 定，开关已删、
                // lightSummonSwipe 恒真，不再守卫）。
                // v783: 场景让位中不许回来（面板收起等
                // 路径会顺手调本函数）；退出场景清标记后
                // 由其余自守卫条件决定是否重挂。
                || lightSceneHidden
                || lightDotAdded || lightPanelAdded
                || !isScreenInteractive()
                || !lightStack.isEmpty()
                || lightMusicData != null
                || !lightDownloads.isEmpty()
                || !lightInfoCards.isEmpty()) {
            return;
        }
        ensureLightSwipeZone();
        if (lightSwipeZone == null || lightSwipeZoneAdded) {
            return;
        }
        boolean right = FeatureFlags.lightDotRight();
        int h = app.getResources().getDisplayMetrics()
                .heightPixels;
        lightSwipeParams.gravity = (right ? Gravity.END
                : Gravity.START) | Gravity.TOP;
        lightSwipeParams.y = Math.max(0, Math.round(
                h * FeatureFlags.lightDotYFrac()) - dp(75));
        // v816: 横屏且手势监听就绪——呼出带同样改不
        // 吃手势，呼出由监听的 band 分支接管（横划才
        // pilfer、竖划整串穿透）；竖屏/监听不可用时
        // 清旗照旧（本函数每次 show 都重评，旗不会
        // 残留到不该在的场合）。
        if (lightLandscapeNow() && landMonitor != null
                && landMonitor.isOk()) {
            lightSwipeParams.flags |= WindowManager
                    .LayoutParams.FLAG_NOT_TOUCHABLE;
        } else {
            lightSwipeParams.flags &= ~WindowManager
                    .LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        try {
            wm.addView(lightSwipeZone, lightSwipeParams);
            lightSwipeZoneAdded = true;
            FileLog.i("Light swipe zone shown");
        } catch (Throwable ignored) {
        }
    }

    private void hideLightSwipeZone() {
        if (lightSwipeZoneAdded && lightSwipeZone != null
                && wm != null) {
            try {
                wm.removeViewImmediate(lightSwipeZone);
            } catch (Throwable ignored) {
            }
        }
        lightSwipeZoneAdded = false;
    }

    /** v691: 概览（最近任务）显示——呼吸灯全家让位：
     * 在任务卡片上左右滑是人家的手势，呼吸灯的横划呼
     * 出、点按、呼出带都不许在场（2026-11-28 22:41
     * 实测：启动器顶层时两次 summon 把面板压在任务界
     * 面上）。回调在 Binder 线程，先 post 回主线程。 */
    public void onOverviewShown() {
        handler.post(new Runnable() {
            @Override
            public void run() {
                lightShellDown = true;
                // v718: 挂上看门狗——hidden 边不可靠，
                // 5 秒没等到就自动恢复；每次新的 down
                // 都重置计时。
                armOverviewWatchdog();
                hideLightSwipeZone();
                hideLightDot();
                if (lightPanelAdded) {
                    dismissLightPanel();
                }
                FileLog.i("Light overview down");
            }
        });
    }

    /** v691: 概览退出——呼吸灯按栈状态恢复。 */
    public void onOverviewHidden() {
        handler.post(new Runnable() {
            @Override
            public void run() {
                restoreOverviewDown("hook");
            }
        });
    }

    /** v718: 让位恢复统一出口（须在主线程调用）：清标
     * 记、撤看门狗、按当前栈状态重显呼吸灯。reason 记
     * 进日志对账：hook = 真 hidden 边到了 / timeout =
     * 看门狗 / shelltop = 顶层已离开壳界面 / reload =
     * 设置重载或手动切开关。没在让位时调用是无操作
     * （不打日志、不刷新）。 */
    private void restoreOverviewDown(String reason) {
        if (!lightShellDown) {
            handler.removeCallbacks(lightOverviewWatchdog);
            return;
        }
        lightShellDown = false;
        handler.removeCallbacks(lightOverviewWatchdog);
        refreshLightDot();
        FileLog.i("Light overview up reason=" + reason);
    }

    private void armOverviewWatchdog() {
        handler.removeCallbacks(lightOverviewWatchdog);
        handler.postDelayed(lightOverviewWatchdog,
                OVERVIEW_DOWN_WATCHDOG_MS);
    }

    /** v719: 药丸亮出/重显时挂（重置）看门狗，并记亮
     * 出时刻。正常收尾与整窗撤下时撤掉（见
     * lightPulseEndRunnable 与 hideLightDot）。 */
    private void armLightPillWatchdog() {
        lightPillShownAt =
                android.os.SystemClock.uptimeMillis();
        handler.removeCallbacks(lightPillWatchdog);
        handler.postDelayed(lightPillWatchdog,
                LIGHT_PILL_WATCHDOG_MS);
    }

    /** v718: 外部信号（设置重载 / 顶层变化）要求清掉可
     * 能过期的让位——post 回主线程走统一恢复出口。 */
    public void onOverviewDownStale(final String reason) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                restoreOverviewDown(reason);
            }
        });
    }

    private void hideLightDot() {
        removeLightGlow();
        handler.removeCallbacks(lightPulseEndRunnable);
        // v719: 整窗撤下——药丸看门狗也撤（窗口重挂时
        // refreshLightDot 的重显同步会重新挂上）。
        handler.removeCallbacks(lightPillWatchdog);
        dismissLightSubPill();
        lightPulsing = false;
        lightFlashKey = null;
        if (lightBreath != null) {
            try {
                lightBreath.cancel();
            } catch (Throwable ignored) {
            }
            lightBreath = null;
        }
        if (lightDotAdded && lightDotRoot != null && wm != null) {
            try {
                wm.removeViewImmediate(lightDotRoot);
            } catch (Throwable ignored) {
            }
        }
        lightDotAdded = false;
    }

    /** v761: 当前主药丸是不是歌词/摘要占着——只有这
     * 两类要把窗口可触区收回到药丸本体（wei 定）。
     * 到达/消息提醒（lightFlashKey）、主动提醒、早报
     * 都有各自的标记且不在本次范围；到达还会抢占摘
     * 要的药丸（钥匙置位而摘要标记未清），所以先查
     * 钥匙与那两面旗，剩下的脉冲显示只有歌词。 */
    private boolean lightPillTouchShrinkOn() {
        if (lightPill == null
                || lightPill.getVisibility() != View.VISIBLE) {
            return false;
        }
        if (lightFlashKey != null || lightNudgeShowing
                || lightMorningPillShowing) {
            return false;
        }
        if (lightAiPillShowing) {
            return true;
        }
        return lightPulsing;
    }

    /** v761: 把一个子 view 在小签窗口坐标系里的可见
     * 矩形并进 region（沿父链累加 left/top 到根为止；
     * 不可见或没尺寸的跳过）。 */
    private void unionLightTouchRect(
            android.graphics.Region region, View v) {
        if (region == null || v == null
                || v.getVisibility() != View.VISIBLE
                || v.getWidth() <= 0 || v.getHeight() <= 0) {
            return;
        }
        int l = 0;
        int t = 0;
        View cur = v;
        while (cur != null && cur != lightDotRoot) {
            l += cur.getLeft();
            t += cur.getTop();
            Object p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        if (cur == null) {
            return;
        }
        region.union(new android.graphics.Rect(l, t,
                l + v.getWidth(), t + v.getHeight()));
    }

    // v761: 可触区反射句柄——ViewTreeObserver 的
    // OnComputeInternalInsetsListener/InternalInsets-
    // Info 是隐藏 API，SDK 里没有符号；小签代码跑在
    // SystemUI 进程内，按本工程钩子类的既有做法反射
    // 接入。接入失败就整窗照旧（现状），不影响其他。
    private java.lang.reflect.Method lightInfoSetInsets;
    private java.lang.reflect.Field lightInfoRegionField;
    private int lightInsetsFrameVal = 0;
    private int lightInsetsRegionVal = 3;

    /** v761: 给小签窗口挂可触区监听：歌词/摘要药丸
     * 在场时可触区收回到可见本体并集（签+主药丸+副
     * 药丸+角标），根 padding 的透明扩圈（上下/内侧
     * 各 12dp）不再吃点击、穿透给下层（wei 定）。其
     * 余时候整窗照旧，呼吸灯本人的 +12dp 扩区口径
     * （v596/v702）不受影响。可触区随每次窗口布局
     * 重算，药丸换行/改高/收起自动跟随。 */
    private void installLightPillTouchRegion() {
        try {
            Class<?> infoCls = Class.forName(
                    "android.view.ViewTreeObserver"
                            + "$InternalInsetsInfo");
            Class<?> listenerCls = Class.forName(
                    "android.view.ViewTreeObserver"
                            + "$OnComputeInternalInsetsListener");
            lightInfoSetInsets = infoCls.getMethod(
                    "setTouchableInsets", int.class);
            lightInfoRegionField = infoCls.getField(
                    "touchableRegion");
            try {
                lightInsetsFrameVal = infoCls.getField(
                        "TOUCHABLE_INSETS_FRAME")
                        .getInt(null);
                lightInsetsRegionVal = infoCls.getField(
                        "TOUCHABLE_INSETS_REGION")
                        .getInt(null);
            } catch (Throwable ignored) {
            }
            java.lang.reflect.InvocationHandler handler =
                    new java.lang.reflect.InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy,
                                java.lang.reflect.Method method,
                                Object[] args) {
                            String name = method.getName();
                            if ("onComputeInternalInsets"
                                    .equals(name)
                                    && args != null
                                    && args.length == 1) {
                                applyLightPillTouchRegion(
                                        args[0]);
                                return null;
                            }
                            if ("hashCode".equals(name)) {
                                return System
                                        .identityHashCode(
                                                proxy);
                            }
                            if ("equals".equals(name)) {
                                return args != null
                                        && args.length == 1
                                        && proxy == args[0];
                            }
                            if ("toString".equals(name)) {
                                return "flymebobo-light-insets";
                            }
                            return null;
                        }
                    };
            Object proxy = java.lang.reflect.Proxy
                    .newProxyInstance(
                            listenerCls.getClassLoader(),
                            new Class<?>[]{listenerCls},
                            handler);
            java.lang.reflect.Method add = Class.forName(
                    "android.view.ViewTreeObserver")
                    .getMethod(
                            "addOnComputeInternalInsetsListener",
                            listenerCls);
            add.invoke(lightDotRoot.getViewTreeObserver(),
                    proxy);
            FileLog.i("Light pill touch region armed");
        } catch (Throwable t) {
            FileLog.i("Light pill touch region off: " + t);
        }
    }

    /** v761: 可触区监听的回调体（info 是隐藏类
     * InternalInsetsInfo，只能反射操作）。 */
    private void applyLightPillTouchRegion(Object info) {
        if (info == null || lightInfoSetInsets == null
                || lightInfoRegionField == null) {
            return;
        }
        try {
            if (!lightPillTouchShrinkOn()) {
                lightInfoSetInsets.invoke(info,
                        lightInsetsFrameVal);
                return;
            }
            android.graphics.Region region =
                    (android.graphics.Region)
                            lightInfoRegionField.get(info);
            if (region == null) {
                lightInfoSetInsets.invoke(info,
                        lightInsetsFrameVal);
                return;
            }
            region.setEmpty();
            unionLightTouchRect(region, lightDotTab);
            unionLightTouchRect(region, lightPill);
            unionLightTouchRect(region, lightSubPill);
            unionLightTouchRect(region, lightBadge);
            lightInfoSetInsets.invoke(info,
                    region.isEmpty() ? lightInsetsFrameVal
                            : lightInsetsRegionVal);
        } catch (Throwable ignored) {
            try {
                lightInfoSetInsets.invoke(info,
                        lightInsetsFrameVal);
            } catch (Throwable ignored2) {
            }
        }
    }

    /** v816: 注册横屏手势监听（幂等）：呼吸灯窗口
     * 与呼出带任一建好时调一次。注册成功后立刻重跑
     * 一次落位，让横屏的 NOT_TOUCHABLE 旗马上生效
     * （呼出带若已在场，下次 show 时按新旗重挂）。 */
    private void ensureLandMonitor() {
        if (landMonitor != null || app == null) {
            return;
        }
        landMonitor = new LandGestureMonitor(
                new LandGestureMonitor.Host() {
                    @Override
                    public boolean gateOpen() {
                        return FeatureFlags.lightMode
                                && !lightPanelAdded
                                && lightLandscapeNow()
                                && (lightDotAdded
                                        || lightSwipeZoneAdded);
                    }

                    @Override
                    public int[] pillRect() {
                        boolean main = lightPill != null
                                && lightPill.getVisibility()
                                        == View.VISIBLE;
                        boolean sub = lightSubPill != null
                                && lightSubPill
                                                .getVisibility()
                                        == View.VISIBLE;
                        if ((!main && !sub)
                                || lightPillCol == null) {
                            return null;
                        }
                        return screenRectOf(lightPillCol);
                    }

                    @Override
                    public int[] stripRect() {
                        if (!lightDotAdded
                                || lightDotRoot == null) {
                            return null;
                        }
                        return screenRectOf(lightDotRoot);
                    }

                    @Override
                    public int[] bandRect() {
                        if (!lightSwipeZoneAdded
                                || lightSwipeParams == null
                                || app == null) {
                            return null;
                        }
                        int sw = app.getResources()
                                .getDisplayMetrics()
                                        .widthPixels;
                        int bw = lightSwipeParams.width;
                        int bh = lightSwipeParams.height;
                        boolean end = (lightSwipeParams
                                .gravity & Gravity.END)
                                == Gravity.END;
                        int x = end ? sw - bw
                                - lightSwipeParams.x
                                : lightSwipeParams.x;
                        int y = lightSwipeParams.y;
                        return new int[]{x, y, x + bw, y + bh};
                    }

                    @Override
                    public boolean bandRight() {
                        return lightSwipeParams != null
                                && (lightSwipeParams.gravity
                                        & Gravity.END)
                                        == Gravity.END;
                    }

                    @Override
                    public void forwardToDot(
                            final android.view.MotionEvent
                                    copy) {
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    if (lightDotRoot != null) {
                                        int[] loc = new int[2];
                                        lightDotRoot
                                                .getLocationOnScreen(
                                                        loc);
                                        copy.offsetLocation(
                                                -loc[0], -loc[1]);
                                        lightDotRoot
                                                .dispatchTouchEvent(
                                                        copy);
                                    }
                                } catch (Throwable ignored) {
                                } finally {
                                    try {
                                        copy.recycle();
                                    } catch (Throwable
                                            ignored) {
                                    }
                                }
                            }
                        });
                    }

                    @Override
                    public void summonFromBand() {
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                // 与呼出带自己的触摸判定
                                // 成立时逐字同效。
                                FileLog.i("Light summon swipe");
                                hideLightSwipeZone();
                                showLightPanelSummoned();
                            }
                        });
                    }

                    @Override
                    public int dp(int v) {
                        return BubbleWindow.this.dp(v);
                    }
                });
        if (landMonitor.start(app)) {
            applyLightDotPos();
        }
    }

    /** v816: 视图的屏幕矩形 {l,t,r,b}；没尺寸返回
     * null。监听线程里调用，只读位置/尺寸快照。 */
    private static int[] screenRectOf(View v) {
        if (v == null || v.getWidth() <= 0
                || v.getHeight() <= 0) {
            return null;
        }
        int[] loc = new int[2];
        try {
            v.getLocationOnScreen(loc);
        } catch (Throwable t) {
            return null;
        }
        return new int[]{loc[0], loc[1],
                loc[0] + v.getWidth(),
                loc[1] + v.getHeight()};
    }

    /** v564: 建小签窗口：贴边竖签（13×38dp）+ 到达药丸
     * （图标+应用名）+ 红角标，窗口参数与已移除的收纳点
     * 同款（TYPE_SYSTEM_ERROR、不可聚焦）。 */
    private void ensureLightDot() {
        if (lightDotRoot != null) {
            return;
        }
        lightDotRoot = new FrameLayout(app);
        lightDotBody = new android.widget.LinearLayout(app);
        lightDotBody.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        lightDotBody.setGravity(Gravity.CENTER_VERTICAL);
        lightDotRoot.addView(lightDotBody, new FrameLayout
                .LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        FrameLayout.LayoutParams.WRAP_CONTENT));
        // 竖签。
        lightTabBg = new GradientDrawable();
        lightTabBg.setColor(FeatureFlags.lightDotColorInt());
        lightDotTab = new View(app);
        lightDotTab.setBackground(lightTabBg);
        android.widget.LinearLayout.LayoutParams tabLp =
                new android.widget.LinearLayout.LayoutParams(
                        dp(13), dp(38));
        lightDotTab.setLayoutParams(tabLp);
        lightDotBody.addView(lightDotTab);
        // 到达药丸：深底圆角，应用图标 18dp + 应用名。
        lightPill = new android.widget.LinearLayout(app);
        lightPill.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        lightPill.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pillBg = new GradientDrawable();
        // v572: 白色模式白底 + 黑色描边。
        if (lpWhite()) {
            pillBg.setColor(Color.argb(245, 255, 255, 255));
            pillBg.setStroke(dp(1), Color.BLACK);
        } else {
            pillBg.setColor(Color.argb(240, 20, 24, 38));
        }
        pillBg.setCornerRadius(dp(999));
        lightPill.setBackground(pillBg);
        lightPill.setPadding(dp(8), dp(5), dp(10), dp(5));
        lightPill.setVisibility(View.GONE);
        lightPillIcon = new android.widget.ImageView(app);
        android.widget.LinearLayout.LayoutParams icLp =
                new android.widget.LinearLayout.LayoutParams(
                        dp(18), dp(18));
        lightPillIcon.setLayoutParams(icLp);
        lightPill.addView(lightPillIcon);
        lightPillLabel = new android.widget.TextView(app);
        lightPillLabel.setTextColor(lpWhite()
                ? Color.rgb(15, 23, 42) : Color.WHITE);
        lightPillLabel.setTextSize(11);
        lightPillLabel.setSingleLine(true);
        lightPillLabel.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        lightPillLabel.setMaxWidth(dp(110));
        android.widget.LinearLayout.LayoutParams lbLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        lbLp.leftMargin = dp(5);
        lightPillLabel.setLayoutParams(lbLp);
        lightPill.addView(lightPillLabel);
        // v569: 药丸列（竖排）：主药丸在上（歌词/普通到达），
        // 副药丸在下——放歌开词时新通知在歌词下面闪。
        lightPillCol = new android.widget.LinearLayout(app);
        lightPillCol.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        lightPillCol.addView(lightPill);
        lightSubPill = new android.widget.LinearLayout(app);
        lightSubPill.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        lightSubPill.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable subBg = new GradientDrawable();
        if (lpWhite()) {
            subBg.setColor(Color.argb(245, 255, 255, 255));
            subBg.setStroke(dp(1), Color.BLACK);
        } else {
            subBg.setColor(Color.argb(240, 20, 24, 38));
        }
        subBg.setCornerRadius(dp(999));
        lightSubPill.setBackground(subBg);
        lightSubPill.setPadding(dp(8), dp(5), dp(10), dp(5));
        lightSubPill.setVisibility(View.GONE);
        android.widget.LinearLayout.LayoutParams subLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        subLp.topMargin = dp(6);
        lightSubPill.setLayoutParams(subLp);
        lightSubPillIcon = new android.widget.ImageView(app);
        lightSubPillIcon.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        dp(18), dp(18)));
        lightSubPill.addView(lightSubPillIcon);
        lightSubPillLabel = new android.widget.TextView(app);
        lightSubPillLabel.setTextColor(lpWhite()
                ? Color.rgb(15, 23, 42) : Color.WHITE);
        lightSubPillLabel.setTextSize(11);
        lightSubPillLabel.setSingleLine(true);
        lightSubPillLabel.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        lightSubPillLabel.setMaxWidth(dp(110));
        android.widget.LinearLayout.LayoutParams subLbLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        subLbLp.leftMargin = dp(5);
        lightSubPillLabel.setLayoutParams(subLbLp);
        lightSubPill.addView(lightSubPillLabel);
        lightPillCol.addView(lightSubPill);
        lightDotBody.addView(lightPillCol);
        // 角标：恒红，白字加粗（与收纳点同款）。
        lightBadge = new android.widget.TextView(app);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(Color.rgb(239, 68, 68));
        badgeBg.setCornerRadius(dp(999));
        lightBadge.setBackground(badgeBg);
        lightBadge.setTextColor(Color.WHITE);
        lightBadge.setTextSize(9);
        lightBadge.setTypeface(android.graphics.Typeface
                .DEFAULT_BOLD);
        lightBadge.setGravity(Gravity.CENTER);
        lightBadge.setMinWidth(dp(15));
        lightBadge.setPadding(dp(3), 0, dp(3), 0);
        FrameLayout.LayoutParams badgeLp = new FrameLayout
                .LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT,
                        dp(15));
        lightBadge.setLayoutParams(badgeLp);
        lightBadge.setVisibility(View.GONE);
        lightDotRoot.addView(lightBadge);
        // 触摸：轻点开面板、按住竖拖改档位（95b7303 两点同款）。
        lightDotRoot.setOnTouchListener(
                new View.OnTouchListener() {
                    private float downRawY;
                    private float downRawX;
                    private int startY;
                    private long downAt;
                    private boolean dragging;
                    // v677: 拖动改长按解锁（wei 定）——
                    // 按住约 380ms 震一下才进拖动态，普通
                    // 划动/点按不再误触拖动，横划呼出也
                    // 不再跟拖动抢手势。
                    private boolean dragArmed;
                    private boolean fingerDown;
                    private final Runnable armDragRunnable =
                            new Runnable() {
                                @Override
                                public void run() {
                                    if (!fingerDown || dragging) {
                                        return;
                                    }
                                    // v677: 只能拖呼吸灯本
                                    // 体（wei 定）——药丸显
                                    // 示中（到达/歌词/摘要/
                                    // 早报/提醒）不解锁拖动。
                                    if (lightPill != null
                                            && lightPill
                                                    .getVisibility()
                                                    == View.VISIBLE) {
                                        return;
                                    }
                                    if (lightSubPill != null
                                            && lightSubPill
                                                    .getVisibility()
                                                    == View.VISIBLE) {
                                        return;
                                    }
                                    // v749: 横屏位置钉死左
                                    // 上——不解锁拖动（拖
                                    // 动落盘按屏高算比例，
                                    // 会污染竖屏的自由停
                                    // 放位置）；横屏落位
                                    // 由 applyLightDotPos
                                    // 的横屏锚点管。
                                    if (lightLandscapeNow()) {
                                        return;
                                    }
                                    dragArmed = true;
                                    try {
                                        android.os.Vibrator vib =
                                                (android.os.Vibrator)
                                                        app.getSystemService(
                                                                android.content.Context
                                                                        .VIBRATOR_SERVICE);
                                        if (vib != null) {
                                            vib.vibrate(android.os
                                                    .VibrationEffect
                                                    .createOneShot(28,
                                                            android.os
                                                                    .VibrationEffect
                                                                    .DEFAULT_AMPLITUDE));
                                        }
                                    } catch (Throwable ignored) {
                                    }
                                    if (lightDotTab != null) {
                                        lightDotTab.setScaleX(1.18f);
                                        lightDotTab.setScaleY(1.10f);
                                    }
                                }
                            };

                    @Override
                    public boolean onTouch(View v,
                            android.view.MotionEvent e) {
                        if (lightDotParams == null) {
                            return false;
                        }
                        switch (e.getAction()) {
                            case android.view.MotionEvent
                                    .ACTION_DOWN:
                                downRawY = e.getRawY();
                                downRawX = e.getRawX();
                                startY = lightDotParams.y;
                                downAt = System.currentTimeMillis();
                                dragging = false;
                                dragArmed = false;
                                fingerDown = true;
                                handler.removeCallbacks(
                                        armDragRunnable);
                                handler.postDelayed(
                                        armDragRunnable, 380);
                                return true;
                            case android.view.MotionEvent
                                    .ACTION_MOVE: {
                                float dy = e.getRawY() - downRawY;
                                if (!dragging && !dragArmed
                                        && (Math.abs(dy) > dp(10)
                                                || Math.abs(
                                                        e.getRawX()
                                                                - downRawX)
                                                        > dp(10))) {
                                    // 没长按解锁就滑动：撤
                                    // 长按计时，交给 UP 的点
                                    // 按/横划判定。
                                    handler.removeCallbacks(
                                            armDragRunnable);
                                }
                                if (!dragging && dragArmed
                                        && Math.abs(dy) > dp(6)) {
                                    dragging = true;
                                    handler.removeCallbacks(
                                            lightPulseEndRunnable);
                                    lightPulsing = false;
                                    dismissLightSubPill();
                                    if (lightPill != null) {
                                        lightPill.setVisibility(
                                                View.GONE);
                                    }
                                    if (lightDotTab != null) {
                                        lightDotTab.setVisibility(
                                                View.VISIBLE);
                                    }
                                    if (lightPanelAdded) {
                                        dismissLightPanel();
                                    }
                                }
                                if (dragging) {
                                    int h = app.getResources()
                                            .getDisplayMetrics()
                                            .heightPixels;
                                    int ny = startY
                                            + Math.round(dy);
                                    if (ny < 0) {
                                        ny = 0;
                                    }
                                    if (ny > h
                                            - lightDotParams
                                                    .height) {
                                        ny = h
                                                - lightDotParams
                                                        .height;
                                    }
                                    lightDotParams.y = ny;
                                    if (lightDotAdded) {
                                        try {
                                            wm.updateViewLayout(
                                                    lightDotRoot,
                                                    lightDotParams);
                                        } catch (Throwable ignored) {
                                        }
                                    }
                                    // v671: 光晕拖动中同步跟随
                                    // （wei 报：移动呼吸灯时光效
                                    // 还在原地——此前只在松手落
                                    // 盘时才对齐一次）。
                                    applyLightGlowPos();
                                }
                                return true;
                            }
                            case android.view.MotionEvent
                                    .ACTION_UP:
                            case android.view.MotionEvent
                                    .ACTION_CANCEL: {
                                handler.removeCallbacks(
                                        armDragRunnable);
                                fingerDown = false;
                                dragArmed = false;
                                if (lightDotTab != null) {
                                    lightDotTab.setScaleX(1f);
                                    lightDotTab.setScaleY(1f);
                                }
                                // v632: 早报闪着时朝屏幕外
                                // 横划一下 = 划掉（wei 定）。
                                if (e.getAction()
                                        == android.view.MotionEvent
                                                .ACTION_UP
                                        && lightMorningPillShowing
                                        && !dragging) {
                                    float dx = e.getRawX()
                                            - downRawX;
                                    boolean outward =
                                            FeatureFlags
                                                    .lightDotRight()
                                                    ? dx > dp(40)
                                                    : dx < -dp(40);
                                    if (outward) {
                                        dragging = false;
                                        dismissLightMorningBySwipe();
                                        return true;
                                    }
                                }
                                // v640: 主动提醒闪着时同款横
                                // 划划掉。
                                if (e.getAction()
                                        == android.view.MotionEvent
                                                .ACTION_UP
                                        && lightNudgeShowing
                                        && !dragging) {
                                    float dx = e.getRawX()
                                            - downRawX;
                                    boolean outward =
                                            FeatureFlags
                                                    .lightDotRight()
                                                    ? dx > dp(40)
                                                    : dx < -dp(40);
                                    if (outward) {
                                        dragging = false;
                                        dismissLightNudgeBySwipe();
                                        return true;
                                    }
                                }
                                // v703: 摘要闪着时同款横划
                                // 划掉（wei 定：会闪的气泡都
                                // 给横划消掉——早报/主动提醒
                                // 已有，摘要补上）。
                                if (e.getAction()
                                        == android.view.MotionEvent
                                                .ACTION_UP
                                        && lightAiPillShowing
                                        && !dragging) {
                                    float dx = e.getRawX()
                                            - downRawX;
                                    boolean outward =
                                            FeatureFlags
                                                    .lightDotRight()
                                                    ? dx > dp(40)
                                                    : dx < -dp(40);
                                    if (outward) {
                                        dragging = false;
                                        dismissLightSummaryBySwipe();
                                        return true;
                                    }
                                }
                                // v705: 药丸亮着时向内横划
                                // 也是划掉（wei 报：摘要右
                                // 滑还是会展开面板——他定的
                                // 是左右滑都消掉）。呼出面
                                // 板的手势只管呼吸灯本人；
                                // 药丸在场时横划一律先消药
                                // 丸，点按才开面板。
                                if (e.getAction()
                                        == android.view.MotionEvent
                                                .ACTION_UP
                                        && !dragging
                                        && (lightAiPillShowing
                                                || lightNudgeShowing
                                                || lightMorningPillShowing)) {
                                    float sdx2 = e.getRawX()
                                            - downRawX;
                                    float sdy2 = e.getRawY()
                                            - downRawY;
                                    boolean inward2 =
                                            FeatureFlags
                                                    .lightDotRight()
                                                    ? sdx2 < -dp(36)
                                                    : sdx2 > dp(36);
                                    if (inward2
                                            && Math.abs(sdy2)
                                                    < dp(40)) {
                                        dragging = false;
                                        if (lightAiPillShowing) {
                                            dismissLightSummaryBySwipe();
                                        } else if (
                                                lightNudgeShowing) {
                                            dismissLightNudgeBySwipe();
                                        } else {
                                            dismissLightMorningBySwipe();
                                        }
                                        return true;
                                    }
                                }
                                // v676: 向内横划呼吸灯本体
                                // 也呼出面板（wei 报细条边
                                // 缘呼不出来——细条看着就像
                                // 拉手，且原先横划落在点按
                                // 与拖动的缝里没人接）。
                                if (e.getAction()
                                        == android.view.MotionEvent
                                                .ACTION_UP
                                        && !dragging
                                        && !lightPanelAdded) {
                                    float sdx = e.getRawX()
                                            - downRawX;
                                    float sdy = e.getRawY()
                                            - downRawY;
                                    boolean inwardSwipe =
                                            FeatureFlags
                                                    .lightDotRight()
                                                    ? sdx < -dp(36)
                                                    : sdx > dp(36);
                                    if (inwardSwipe
                                            && Math.abs(sdy)
                                                    < dp(40)) {
                                        dragging = false;
                                        FileLog.i("Light summon"
                                                + " swipe on dot");
                                        showLightPanelSummoned();
                                        return true;
                                    }
                                }
                                boolean wasDrag = dragging;
                                dragging = false;
                                if (wasDrag) {
                                    persistLightPosFromDrag();
                                } else if (e.getAction()
                                        == android.view.MotionEvent
                                                .ACTION_UP
                                        && System.currentTimeMillis()
                                                - downAt < 400
                                        && Math.abs(e.getRawY()
                                                - downRawY) < dp(10)
                                        && Math.abs(e.getRawX()
                                                - downRawX) < dp(10)) {
                                    // v687: 细贴边形态点按不
                                    // 开面板（wei 定：展开只
                                    // 能手势——向内横划呼出）；
                                    // 小签形态点按照旧。
                                    // v702: wei 纠正「只去掉呼
                                    // 吸灯的，不要去掉其他的」
                                    // ——闸只管呼吸灯本人（没
                                    // 药丸时点细条）；药丸亮着
                                    // 时点药丸照常开面板（摘
                                    // 要气泡点不开就是被这道
                                    // 闸连坐了）。
                                    boolean pillUp = lightPill
                                            != null
                                            && lightPill
                                                    .getVisibility()
                                                    == View.VISIBLE;
                                    if (!FeatureFlags
                                            .lightSlimDot
                                            || pillUp) {
                                        if (lightPanelAdded) {
                                            dismissLightPanel();
                                        } else {
                                            showLightPanel();
                                        }
                                    }
                                }
                                return true;
                            }
                            default:
                                return true;
                        }
                    }
                });
        // v761: 歌词/摘要药丸在场时把窗口可触区收回到
        // 可见本体（见 installLightPillTouchRegion）。
        installLightPillTouchRegion();
        // v596: 窗口高 64 = 竖签 38 + 上下各 12 透明触摸
        // 扩区（applyLightDotPos 里给根加的 padding）。
        lightDotParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, dp(64),
                persistentWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams
                                .FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lightDotParams.setTitle("flymebobo-lightdot");
        edgeToEdgeLp(lightDotParams);
        applyLightDotPos();
        // v711: 盯住配置变化（旋转）——一翻转就立刻
        // 按新尺寸重落位，再补一拍 250ms 的落定重落，
        // 把「停在错位置等人纠正」压到最短。
        try {
            app.registerComponentCallbacks(
                    new android.content.ComponentCallbacks() {
                        @Override
                        public void onConfigurationChanged(
                                android.content.res.Configuration c) {
                            handler.post(new Runnable() {
                                @Override
                                public void run() {
                                    applyLightDotPos();
                                    applyLightGlowPos();
                                }
                            });
                            handler.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    applyLightDotPos();
                                    applyLightGlowPos();
                                }
                            }, 250);
                        }

                        @Override
                        public void onLowMemory() {
                        }
                    });
        } catch (Throwable ignored) {
        }
        // v816: 呼吸灯 UI 建好后注册横屏手势监听
        // （幂等；失败自带日志与回退，这里不判结果）。
        ensureLandMonitor();
    }

    /** v749: 当前是否横屏——窗口管理器边界宽大于高
     * （与 v711 落位同源；取不到边界时退显示度量）。 */
    private boolean lightLandscapeNow() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 30
                    && wm != null) {
                android.graphics.Rect b = wm
                        .getCurrentWindowMetrics()
                        .getBounds();
                return b.width() > b.height();
            }
        } catch (Throwable ignored) {
        }
        if (app == null) {
            return false;
        }
        android.util.DisplayMetrics dm = app.getResources()
                .getDisplayMetrics();
        return dm.widthPixels > dm.heightPixels;
    }

    /** v749: 呼吸灯实际贴边方向——横屏钉死左侧（wei
     * 定：横屏固定显示在左上），不吃设置的左右；竖屏
     * 照设置。落位/光晕/角标/细条带共用这一口径。 */
    private boolean lightDotRightEff() {
        return !lightLandscapeNow()
                && FeatureFlags.lightDotRight();
    }

    /** v564: 按 FeatureFlags.lightDotPos 落小签位置：贴边
     * 方向、档位高度、签的圆角朝向、药丸/角标的左右顺序。 */
    private void applyLightDotPos() {
        if (lightDotRoot == null || lightDotParams == null) {
            return;
        }
        // v711: 高度取窗口管理器的当前显示边界，不用
        // 应用上下文的度量——旋转后上下文度量会滞后，
        // 旧高度先落位、新高度再纠正，就是 wei 看到
        // 的「先居中再蹦上去 / 先上浮再下沉」。
        int w = 0;
        int h;
        if (android.os.Build.VERSION.SDK_INT >= 30
                && wm != null) {
            try {
                android.graphics.Rect b = wm
                        .getCurrentWindowMetrics()
                        .getBounds();
                w = b.width();
                h = b.height();
            } catch (Throwable e) {
                h = app.getResources().getDisplayMetrics()
                        .heightPixels;
            }
        } else {
            h = app.getResources().getDisplayMetrics()
                    .heightPixels;
        }
        if (w <= 0) {
            w = app.getResources().getDisplayMetrics()
                    .widthPixels;
        }
        // v749: 横屏钉死左上（wei 定）——方向不吃设置
        // 的左右，高度不吃自由停放/档位（y 在下面分流）。
        boolean land = w > h;
        boolean right = !land
                && FeatureFlags.lightDotRight();
        lightDotParams.gravity = (right ? Gravity.END
                : Gravity.START) | Gravity.TOP;
        // v816: 横屏且手势监听就绪——窗口改只显示不
        // 吃手势，竖划（调亮度等）整串穿透给应用，
        // 咱们的手势由监听 pilfer 回灌；竖屏或监听
        // 不可用时把旗清掉、逐字照旧。params 是同一
        // 对象，本函数末尾的 updateViewLayout 会带上。
        if (land && landMonitor != null
                && landMonitor.isOk()) {
            lightDotParams.flags |= WindowManager
                    .LayoutParams.FLAG_NOT_TOUCHABLE;
        } else {
            lightDotParams.flags &= ~WindowManager
                    .LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        // v588: body 与角标在根里的水平贴边方向跟随左右
        // ——根宽由最宽子view 定：药丸藏着时角标（约
        // 21dp）比竖签（13dp）宽，body 默认靠左停放，
        // 右侧模式下竖签就被顶得离右边缘约 8dp（wei：
        // 「选右边的时候好像没有贴边」）。两侧都把
        // body/角标钉到外侧，竖签才真正贴边。
        if (lightDotBody != null) {
            android.widget.FrameLayout.LayoutParams blp =
                    (android.widget.FrameLayout.LayoutParams)
                            lightDotBody.getLayoutParams();
            if (blp != null) {
                blp.gravity = Gravity.TOP
                        | (right ? Gravity.END : Gravity.START);
                lightDotBody.setLayoutParams(blp);
            }
        }
        positionLightBadge();
        // v596: 触碰范围加一点（wei 定）——根窗口上下
        // 与内侧各留 12dp 透明 padding 当触摸区，竖签本
        // 身大小不变；y 补偿掉上 padding，签仍落在原来
        // 的档位高度上（面板锚点/光晕/拖拽落档都按「签
        // 顶 = 窗口 y + 12」对齐）。
        int touchExt = dp(12);
        // v688: 细条形态内侧 padding 归零（wei 定：呼
        // 吸灯不能挡他点后面的应用）——窗口横向只剩光
        // 带本身的 12dp，点/划只有落在光带上才归呼吸
        // 灯，其余全部透给后面的应用。小签形态照旧。
        int innerExt = FeatureFlags.lightSlimDot
                ? 0 : touchExt;
        lightDotRoot.setPadding(right ? innerExt : 0,
                touchExt, right ? 0 : innerExt, touchExt);
        if (land) {
            // v749: 横屏锚点：固定显示在左上角、不可拖；
            // 签顶离顶 56dp——比竖屏上档 0.16 换
            // 到横屏高（约合 73dp）再往上提一段，又留
            // 足间距不顶到角。横屏挖孔在长边中段（离
            // 顶约半屏高处），56dp 处与之不相干。y 仍
            // 按「签顶 = y + 触摸扩区」对齐（v596）。
            // v812: 横向改贴边 x=0（与竖屏一致）——
            // v749 的离左 10dp 是实现自作主张，wei 没
            // 定过，他明确要贴边。
            // v815: 纵向改读 lightDotYLand（设置页横屏
            // 滑杆，签顶占屏高比例 0.06–0.94；没设过
            // 回默认 ≈ v812 写死的离顶 56dp）。横屏细
            // 边太细抓不住，仍不开放拖动，只在设置里
            // 调。x 仍钉 0 贴边。
            lightDotParams.x = 0;
            float landFrac = FeatureFlags
                    .lightDotYLandFrac();
            lightDotParams.y = Math.round(
                    h * landFrac) - touchExt;
            if (lightDotParams.y != lastLandDotLogY) {
                lastLandDotLogY = lightDotParams.y;
                FileLog.i("Light dot land y="
                        + lightDotParams.y
                        + " frac=" + landFrac);
            }
        } else {
            lightDotParams.x = 0;
            lightDotParams.y = Math.round(
                    h * FeatureFlags.lightDotYFrac())
                    - touchExt;
        }
        // body 子顺序：贴左=[签,药丸列]，贴右=[药丸列,签]。
        if (lightPillCol != null) {
            lightPillCol.setGravity(
                    right ? Gravity.END : Gravity.START);
        }
        if (lightDotBody != null && lightDotTab != null
                && lightPillCol != null) {
            int tabIdx = lightDotBody.indexOfChild(lightDotTab);
            int pillIdx = lightDotBody.indexOfChild(lightPillCol);
            if ((!right && tabIdx > pillIdx)
                    || (right && tabIdx < pillIdx)) {
                lightDotBody.removeView(lightDotTab);
                lightDotBody.removeView(lightPillCol);
                if (right) {
                    lightDotBody.addView(lightPillCol);
                    lightDotBody.addView(lightDotTab);
                } else {
                    lightDotBody.addView(lightDotTab);
                    lightDotBody.addView(lightPillCol);
                }
            }
        }
        // v673: 形态切换——细贴边时签换细条（长
        // 度 v686 定 72dp）、窗口随之长高（72+上下
        // 触摸扩区 24=96），面板锚点仍按签顶
        // （y+12）算，不受影响。
        boolean slim = FeatureFlags.lightSlimDot;
        if (lightDotTab != null) {
            android.widget.LinearLayout.LayoutParams tlp =
                    (android.widget.LinearLayout.LayoutParams)
                            lightDotTab.getLayoutParams();
            // v685: 芯收细到 3dp（4dp 读成管子，3dp
            // 才是线）。
            int tw = slim ? dp(3) : dp(13);
            // v684: 细条长度对齐预览 96dp；v686:
            // wei 实测后定短一点，收到 72；v706: 长度
            // 自定义（FeatureFlags.lightSlimLen）。
            int th = slim ? dp(FeatureFlags.lightSlimLen)
                    : dp(38);
            if (tlp != null && (tlp.width != tw
                    || tlp.height != th)) {
                tlp.width = tw;
                tlp.height = th;
                lightDotTab.setLayoutParams(tlp);
            }
        }
        // v706: 窗口高随细条长（长 + 上下触摸扩区 24）。
        // v795: 药丸在场时窗口高不再被签长钉死——根视
        // 图被窗口固定高 EXACTLY 测量、层层 AT_MOST 传
        // 到药丸 label，细条长 +24 就是药丸的天花板：
        // v791 把 label 的 maxLines 放开也没用，摘要/
        // 心语永远只露约两行、第三行被窗框齐齐切掉
        // （wei 06:36 截图实证）。改法：药丸可见时实测
        // 药丸列的自然高度（UNSPECIFIED 测），窗口高
        // 取「签高」与「药丸列高 + 上下扩区 24」的较
        // 大者；药丸收起后本函数照旧把高度收回签高
        // （收尾路径都走 refreshLightDot → 本函数）。
        int dotBaseH = slim
                ? dp(FeatureFlags.lightSlimLen + 24)
                : dp(64);
        int pillNeedH = 0;
        if (lightPillCol != null && lightPill != null
                && lightPill.getVisibility()
                        == View.VISIBLE) {
            try {
                int scrW = app.getResources()
                        .getDisplayMetrics().widthPixels;
                int wSpec = View.MeasureSpec
                        .makeMeasureSpec(scrW,
                                View.MeasureSpec.AT_MOST);
                int hSpec = View.MeasureSpec
                        .makeMeasureSpec(0,
                                View.MeasureSpec
                                        .UNSPECIFIED);
                lightPillCol.measure(wSpec, hSpec);
                int colH = lightPillCol
                        .getMeasuredHeight();
                // v811: 列测之外再按 label 本人定宽实
                // 测一遍、两测取大——v795 的列测在长
                // 摘要（3 行）时低估约半行，窗口随之
                // 矮半行、第三行字被窗框竖切（wei
                // 10:04 截图实证：3 行摘要只露 2.5
                // 行）。label 定宽 = 它最终真拿到的
                // 宽：屏宽减签与列边距（14）、药丸内
                // 边距（18）、label 左距（5）、头像
                // 在场再减图标宽（18），并 min 过它
                // 自己的 maxWidth；高 UNSPECIFIED
                // 全量折行。短文本测出来就是一行高，
                // 窗口仍由 dotBaseH 托底，不撑大。
                int labelH = 0;
                int lines = 0;
                if (lightPillLabel != null) {
                    boolean iconOn = lightPillIcon != null
                            && lightPillIcon.getVisibility()
                                    == View.VISIBLE;
                    int inner = scrW - dp(14) - dp(18)
                            - dp(5) - (iconOn ? dp(18) : 0);
                    int lw = Math.min(
                            lightPillLabel.getMaxWidth(),
                            inner);
                    if (lw > 0) {
                        lightPillLabel.measure(
                                View.MeasureSpec
                                        .makeMeasureSpec(lw,
                                                View.MeasureSpec
                                                        .EXACTLY),
                                hSpec);
                        labelH = lightPillLabel
                                .getMeasuredHeight();
                        if (lightPillLabel.getLayout()
                                != null) {
                            lines = lightPillLabel
                                    .getLayout()
                                    .getLineCount();
                        }
                    }
                    int pillH = Math.max(labelH,
                            iconOn ? dp(18) : 0) + dp(10);
                    int subH = 0;
                    if (lightSubPill != null
                            && lightSubPill.getVisibility()
                                    == View.VISIBLE) {
                        subH = lightSubPill
                                .getMeasuredHeight()
                                + dp(6);
                    }
                    pillNeedH = Math.max(colH,
                            pillH + subH) + dp(24);
                } else {
                    pillNeedH = colH + dp(24);
                }
                FileLog.i("Light pill measure col=" + colH
                        + " label=" + labelH
                        + " lines=" + lines
                        + " need=" + pillNeedH
                        + " base=" + dotBaseH);
            } catch (Throwable ignored) {
            }
        }
        lightDotParams.height = Math.max(dotBaseH,
                pillNeedH);
        // v688: 窗口横向钉在 12dp（细条画布本身的宽
        // 度）：落在光带上的划动归呼吸灯接住，12dp 之
        // 外的点击全部透给后面的应用，呼吸灯不再挡人
        // 家（wei 实测纠正 v687 的 30dp 撑宽方向反了）。
        // 药丸展开时窗口按内容自然更宽，不受影响。
        if (slim) {
            if (lightTouchCatcher == null) {
                lightTouchCatcher = new View(app);
                lightTouchCatcher.setClickable(false);
                lightTouchCatcher.setFocusable(false);
                FrameLayout.LayoutParams clp2 =
                        new FrameLayout.LayoutParams(dp(12),
                                FrameLayout.LayoutParams
                                        .MATCH_PARENT);
                lightTouchCatcher.setLayoutParams(clp2);
                lightDotRoot.addView(lightTouchCatcher, 0);
            }
            FrameLayout.LayoutParams clp2 = (FrameLayout
                    .LayoutParams) lightTouchCatcher
                            .getLayoutParams();
            if (clp2 != null) {
                clp2.gravity = Gravity.TOP | (right
                        ? Gravity.END : Gravity.START);
                lightTouchCatcher.setLayoutParams(clp2);
            }
            lightTouchCatcher.setVisibility(View.VISIBLE);
        } else if (lightTouchCatcher != null) {
            lightTouchCatcher.setVisibility(View.GONE);
        }
        // v686: 胶囊离呼吸灯的距离跟卡片一样（wei
        // 定）——面板卡片离屏边 14dp，药丸也按 14dp
        // 落位：药丸列与签之间留 14-签宽 的空（细条
        // 3→11、小签 13→1），右边模式镜像到右侧距。
        if (lightPillCol != null) {
            android.widget.LinearLayout.LayoutParams clp =
                    (android.widget.LinearLayout.LayoutParams)
                            lightPillCol.getLayoutParams();
            if (clp != null) {
                int gap = dp(14) - (slim ? dp(3) : dp(13));
                clp.leftMargin = right ? 0 : gap;
                clp.rightMargin = right ? gap : 0;
                lightPillCol.setLayoutParams(clp);
            }
        }
        // 签只圆内侧两角；细贴边时整条全圆（细线感）。
        if (lightTabBg != null) {
            float r = dp(9);
            if (slim) {
                float r2 = dp(2);
                lightTabBg.setCornerRadii(new float[]{
                        r2, r2, r2, r2, r2, r2, r2, r2});
            } else if (right) {
                lightTabBg.setCornerRadii(new float[]{
                        r, r, 0, 0, 0, 0, r, r});
            } else {
                lightTabBg.setCornerRadii(new float[]{
                        0, 0, r, r, r, r, 0, 0});
            }
            if (!lightMusicPlaying) {
                lightTabBg.setColor(
                        FeatureFlags.lightDotColorInt());
            }
        }
        // v629: 角标位置统一走 positionLightBadge
        // （药丸展开时挪到外侧那头，不压头像）。
        positionLightBadge();
        if (lightDotAdded) {
            try {
                wm.updateViewLayout(lightDotRoot, lightDotParams);
            } catch (Throwable ignored) {
            }
        }
        // v811: 药丸在场时排一次布局后自检（见
        // lightPillHCheckRunnable）——量算给的窗口
        // 高若仍矮于文字实际全高，布局落定后补长。
        if (lightDotAdded && lightPill != null
                && lightPill.getVisibility() == View.VISIBLE) {
            lightDotRoot.removeCallbacks(
                    lightPillHCheckRunnable);
            lightDotRoot.post(lightPillHCheckRunnable);
        }
        // v591: 光晕跟着小签走（拖动/换边/换档位）。
        if (lightGlowAdded) {
            applyLightGlowPos();
        }
        updateLightGestureExclusion();
    }

    /** v712: 呼吸灯区域屏蔽系统手势（wei 定）——
     * 把灯窗口整幅登记为系统手势豁免区：从灯的位
     * 置起手滑动只归呼吸灯（呼出面板/拖动），不再
     * 被系统抢去当返回。布局完成后按实际宽高登记，
     * 每次落位刷新。 */
    private void updateLightGestureExclusion() {
        if (lightDotRoot == null
                || android.os.Build.VERSION.SDK_INT < 29) {
            return;
        }
        lightDotRoot.post(new Runnable() {
            @Override
            public void run() {
                try {
                    int w = lightDotRoot.getWidth();
                    int h = lightDotRoot.getHeight();
                    if (w <= 0 || h <= 0) {
                        return;
                    }
                    java.util.List<android.graphics.Rect>
                            rects = new java.util.ArrayList<>();
                    rects.add(new android.graphics.Rect(
                            0, 0, w, h));
                    lightDotRoot
                            .setSystemGestureExclusionRects(
                                    rects);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /** v564: 拖动落盘→广播让 App 进程存并回推
     * （ACTION_SET_LIGHT_DOT_POS）。v666: 不再吸附
     * 档位（wei 选自由停放）——松手停在哪就记哪：签
     * 顶占屏高比例存 lightDotY，档位只按最近一档记
     * 给设置页 chips 显示；设置页点档位会清掉自定义
     * 高度、回到档位。 */
    private void persistLightPosFromDrag() {
        if (lightDotParams == null) {
            return;
        }
        // v749: 横屏不落盘（双保险，同 armDragRunnable
        // 的守卫）——横屏锚点是钉死的，且别拿横屏屏高
        // 算出的比例覆盖竖屏的自由停放位置。
        if (lightLandscapeNow()) {
            return;
        }
        int h = app.getResources().getDisplayMetrics()
                .heightPixels;
        float topFrac = h > 0
                ? (lightDotParams.y + dp(12)) / (float) h
                : 0.46f;
        if (topFrac < 0.01f) {
            topFrac = 0.01f;
        }
        if (topFrac > 0.95f) {
            topFrac = 0.95f;
        }
        String yStr = String.format(java.util.Locale.US,
                "%.3f", topFrac);
        FeatureFlags.lightDotY = yStr;
        float centerFrac = h > 0
                ? (lightDotParams.y + dp(12) + dp(19))
                        / (float) h : 0.46f;
        int band = centerFrac < 0.31f ? 0
                : (centerFrac < 0.59f ? 1 : 2);
        String pos = (FeatureFlags.lightDotRight() ? "R" : "L")
                + band;
        FeatureFlags.lightDotPos = pos;
        FileLog.i("Light pos drag -> " + pos
                + " y=" + yStr);
        applyLightDotPos();
        try {
            Intent intent = new Intent(
                    NotificationService.ACTION_SET_LIGHT_DOT_POS);
            intent.setPackage("com.chenan.flymebobo");
            intent.putExtra("pos", pos);
            intent.putExtra("yfrac", yStr);
            app.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
    }

    /** v629: 角标位置（wei 实测截图：药丸展开时角标
     * 压住左端头像）——收起时贴小签外上角；药丸展开时
     * 挪到药丸外侧那一头的上角，不压图标/头像。药丸
     * 显隐的必经之路（updateLightBadge / refreshLightDot）
     * 都过这里，位置始终跟得上。 */
    private void positionLightBadge() {
        if (lightBadge == null) {
            return;
        }
        FrameLayout.LayoutParams blp = (FrameLayout
                .LayoutParams) lightBadge.getLayoutParams();
        if (blp == null) {
            return;
        }
        // v632: 角标只在呼吸点上出现，位置恒定在点
        // 的外侧上角（不再随药丸移动）。
        boolean right = lightDotRightEff();
        blp.gravity = Gravity.TOP
                | (right ? Gravity.END : Gravity.START);
        blp.leftMargin = right ? 0 : dp(5);
        blp.rightMargin = right ? dp(5) : 0;
        blp.topMargin = 0;
        lightBadge.setLayoutParams(blp);
    }

    private void updateLightBadge() {
        if (lightBadge == null) {
            return;
        }
        // v632: wei 定——角标只存在于呼吸灯（收起）
        // 状态：任何药丸展开时（到达/歌词/摘要/消息
        // 提醒/早报/副药丸）角标都不出现；药丸收回后
        // 由收尾路径再调本方法恢复。推翻 v629 的药丸
        // 远端角标与 v630 的摘要单例。
        boolean pillShowing = (lightPill != null
                && lightPill.getVisibility() == View.VISIBLE)
                || (lightSubPill != null
                && lightSubPill.getVisibility()
                        == View.VISIBLE);
        if (pillShowing) {
            lightBadge.setVisibility(View.GONE);
            return;
        }
        int n = lightStack.size();
        if (n <= 0) {
            lightBadge.setVisibility(View.GONE);
            return;
        }
        lightBadge.setText(n > 9 ? "9+" : String.valueOf(n));
        lightBadge.setVisibility(View.VISIBLE);
        positionLightBadge();
    }

    /** v564: 呼吸（约 3.2 秒一周期）；音乐播放时签底色随
     * 色相流转（约 9 秒一圈，试验田 v0.7 口径），与呼吸
     * 同拍。 */
    private void startLightBreathing() {
        if (lightDotBody == null) {
            return;
        }
        if (lightBreath != null && lightBreath.isRunning()) {
            return;
        }
        lightBreath = android.animation.ValueAnimator.ofFloat(
                0.25f, 1f);
        lightBreath.setDuration(1600);
        lightBreath.setRepeatCount(
                android.animation.ValueAnimator.INFINITE);
        lightBreath.setRepeatMode(
                android.animation.ValueAnimator.REVERSE);
        lightBreath.addUpdateListener(
                new android.animation.ValueAnimator
                        .AnimatorUpdateListener() {
                    @Override
                    public void onAnimationUpdate(
                            android.animation.ValueAnimator a) {
                        if (lightDotBody != null) {
                            lightDotBody.setAlpha(
                                    (Float) a.getAnimatedValue());
                        }
                        // v591: 光晕同拍——透明度跟签身，
                        // 放歌时颜色跟签一起流转。
                        if (lightGlowRoot != null
                                && lightGlowAdded) {
                            lightGlowRoot.setAlpha(
                                    (Float) a.getAnimatedValue());
                        }
                        if (lightMusicPlaying
                                && lightTabBg != null) {
                            float hue = (System
                                    .currentTimeMillis() % 9000L)
                                    / 9000f * 360f;
                            int hc = Color.HSVToColor(
                                    new float[]{hue, 0.55f,
                                            0.95f});
                            lightTabBg.setColor(hc);
                            if (lightGlowBg != null
                                    && lightGlowAdded) {
                                lightGlowBg.setColors(new int[]{
                                        Color.argb(FeatureFlags
                                                        .lightSlimDot
                                                        ? 150 : 165,
                                                Color.red(hc),
                                                Color.green(hc),
                                                Color.blue(hc)),
                                        Color.argb(0,
                                                Color.red(hc),
                                                Color.green(hc),
                                                Color.blue(hc))});
                            }
                        }
                    }
                });
        lightBreath.start();
    }

    /** v820: 呼吸灯位置即时生效（XposedEntry 滑杆 /
     * 旋转广播 / 场景进出转发）——wei 实测旧行为是
     * 「拖完滑杆不刷新，要有通知来了才刷新位置」：
     * 旧链只有 refreshLightDot 顺路走到 applyLight
     * DotPos 才重落位，而它在一串守卫下会提前返回，
     * 旋转的 ComponentCallbacks 落位在真机上也没稳
     * 定兑现。这里给一条直达路：主线程上当场按当前
     * 方向的比例重算 x/y 并 updateViewLayout（窗口
     * 没挂时只更新 params，下次挂窗即新值），落位
     * 时机打进日志可验。 */
    public void applyLightDotPosLive(final String reason) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (lightDotRoot == null
                        || lightDotParams == null) {
                    return;
                }
                applyLightDotPos();
                boolean land = lightLandscapeNow();
                FileLog.i("Light dot pos live reason="
                        + reason
                        + " land=" + land
                        + " frac=" + (land
                                ? FeatureFlags
                                        .lightDotYLandFrac()
                                : FeatureFlags
                                        .lightDotYFrac())
                        + " y=" + lightDotParams.y
                        + " added=" + lightDotAdded);
            }
        });
    }

    /** v564: 到达药丸——展开成最新一条来源的「真实图标+
     * 应用名」，跟着呼吸闪约 3.5 个周期（11200ms）后落回
     * 小点；新到达直接换脸并重置计时（永远只显示最新）。 */
    private void flashLightPill(NotifData d) {
        if (d == null) {
            return;
        }
        // v577: wei 改规矩——不再歌词/通知同时显示（原
        // v569 副药丸方案作废）：新通知直接上主药丸闪，
        // 歌词给通知让路，通知闪完收纳后歌词再回来（见
        // lightPulseEndRunnable 的续显）。
        if (!lightDotAdded) {
            refreshLightDot();
        }
        if (lightPill == null || lightDotTab == null) {
            return;
        }
        String dpkg = lightDisplayPkg(d);
        android.graphics.drawable.Drawable icon =
                lightAppIcon(dpkg, d);
        if (icon != null) {
            lightPillIcon.setImageDrawable(icon);
            lightPillIcon.setVisibility(View.VISIBLE);
        } else {
            lightPillIcon.setVisibility(View.GONE);
        }
        setLightPillLyricMode(false);
        // v591: 带码通知的药丸直接闪码（预览口径）——
        // 「验证码 834201」一眼看到；打码状态下只闪来
        // 源应用，码不外露（PrivacyMask 同口径）。
        if (d.code != null && !PrivacyMask.shouldMask(app)) {
            lightPillLabel.setText((d.codeLabel != null
                    ? d.codeLabel : "验证码") + " " + d.code);
        } else {
            lightPillLabel.setText(lightAppLabel(dpkg, d));
        }
        lightPill.setVisibility(View.VISIBLE);
        // v795: 药丸亮起后按内容实测重算窗口高（见
        // applyLightDotPos 的 v795 注），摘要/心语多
        // 行药丸才不会被签高窗框裁掉。
        applyLightDotPos();
        // v679: 呼吸灯不消失（wei 定：胶囊类通知出来时灯留着，不再藏签）。
        updateLightBadge();
        lightPulsing = true;
        lightFlashKey = d.key;
        handler.removeCallbacks(lightPulseEndRunnable);
        handler.postDelayed(lightPulseEndRunnable, 11200);
        armLightPillWatchdog();
        FileLog.i("Light pill pkg=" + d.pkg
                + (d.srcPkg != null ? " src=" + d.srcPkg : ""));
    }

    /** v569: 副药丸闪新通知——放歌开词时用：歌词留在主
     * 药丸不被打断，新通知在它下面闪（图标+应用名，
     * 透明度一明一暗地闪烁），约 3.5 个呼吸周期后收回
     * =收纳完成（通知本体到达时已入栈、角标已计数）。
     * 再来一条直接换脸并重置计时（永远只显示最新）。
     * v577 起 wei 改规矩（歌词给通知让路、不同时显示），
     * 到达不再走副药丸——本方法保留但已无调用方。 */
    private void flashLightSubPill(NotifData d) {
        if (!lightDotAdded) {
            refreshLightDot();
        }
        if (lightSubPill == null || lightDotTab == null
                || !lightDotAdded) {
            return;
        }
        String dpkg = lightDisplayPkg(d);
        android.graphics.drawable.Drawable icon =
                lightAppIcon(dpkg, d);
        if (icon != null) {
            lightSubPillIcon.setImageDrawable(icon);
            lightSubPillIcon.setVisibility(View.VISIBLE);
        } else {
            lightSubPillIcon.setVisibility(View.GONE);
        }
        lightSubPillLabel.setText(lightAppLabel(dpkg, d));
        lightSubPill.setVisibility(View.VISIBLE);
        // v679: 呼吸灯不消失（wei 定：胶囊类通知出来时灯留着，不再藏签）。
        updateLightBadge();
        lightSubShowing = true;
        lightSubFlashKey = d.key;
        startLightSubBlink();
        handler.removeCallbacks(lightSubEndRunnable);
        handler.postDelayed(lightSubEndRunnable, 11200);
        FileLog.i("Light subpill pkg=" + d.pkg
                + (d.srcPkg != null ? " src=" + d.srcPkg : ""));
    }

    private void startLightSubBlink() {
        stopLightSubBlink();
        if (lightSubPill == null) {
            return;
        }
        lightSubBlink = android.animation.ValueAnimator
                .ofFloat(1f, 0.3f);
        lightSubBlink.setDuration(800);
        lightSubBlink.setRepeatCount(
                android.animation.ValueAnimator.INFINITE);
        lightSubBlink.setRepeatMode(
                android.animation.ValueAnimator.REVERSE);
        lightSubBlink.addUpdateListener(
                new android.animation.ValueAnimator
                        .AnimatorUpdateListener() {
                    @Override
                    public void onAnimationUpdate(
                            android.animation.ValueAnimator a) {
                        if (lightSubPill != null) {
                            lightSubPill.setAlpha(
                                    (Float) a.getAnimatedValue());
                        }
                    }
                });
        lightSubBlink.start();
    }

    private void stopLightSubBlink() {
        if (lightSubBlink != null) {
            try {
                lightSubBlink.cancel();
            } catch (Throwable ignored) {
            }
            lightSubBlink = null;
        }
        if (lightSubPill != null) {
            lightSubPill.setAlpha(1f);
        }
    }

    /** v569: 收起副药丸（闪完/拖动/关模式共用）。 */
    private void dismissLightSubPill() {
        handler.removeCallbacks(lightSubEndRunnable);
        stopLightSubBlink();
        lightSubShowing = false;
        lightSubFlashKey = null;
        if (lightSubPill != null) {
            lightSubPill.setVisibility(View.GONE);
        }
    }
    /** v564: 点小签开收纳面板（全局单浮层口径：先 closeOverlays
     * 收掉菜单等）。场景中打开 = 只读（行点不动，防跳出游戏/
     * 视频，wei 定）。 */
    private void showLightPanel() {
        showLightPanelInternal(false);
    }

    /** v655: 主动呼出（边缘内滑）——没通知时也能开
     * 面板看今日卡/时光机，全空也开。 */
    private void showLightPanelSummoned() {
        // v690: 壳界面里横划是任务卡片的，不呼面板。
        if (lightShellDown) {
            return;
        }
        showLightPanelInternal(true);
    }

    private void showLightPanelInternal(boolean summoned) {
        if (app == null || wm == null
                || !FeatureFlags.lightMode) {
            return;
        }
        // v840: 总开关关时面板不开（开关审计 §0.2）
        // ——此前呼出路径不查 notif，关着开关照样能
        // 开面板看存量。存量已在 onNotifMasterDisabled
        // 清掉，这里再堵呼出入口，双保险。
        if (!FeatureFlags.notif) {
            return;
        }
        // v599: 开面板前先清扫僵尸下载卡，别让它顶在
        // 面板第一张装死。
        sweepStaleLightDownloads();
        // v611: 面板打开 = 摘要已经看上了，循环闪停。
        // v735: 摘要卡下线后同理——今日卡就在面板顶
        // 部、今日一句在卡里，打开面板即算看过，停闪。
        stopLightSummaryFlash();
        // v738: 今日一句同理——面板打开 = 卡上那句
        // 看过了，摘要优先的让路判定随之解除。
        lightTodayLineSeen = true;
        // v640: 主动提醒同理，开面板即停。
        stopLightNudgeFlash();
        // v659: 到达闪同理——新通知点开面板就是看
        // 过了，不再继续闪（wei 定）。
        stopLightArrivalFlash();
        loadLightInfoCards();
        if (!summoned && !FeatureFlags.lightTodayCard
                && lightStack.isEmpty()
                && lightMusicData == null
                && lightDownloads.isEmpty()
                && lightInfoCards.isEmpty()) {
            return;
        }
        // v602: 打标提速——面板打开时若有挂起的 AI 请
        // 求，立即发，不等 4 秒防抖到点。
        if (lightAiDebounce != null) {
            handler.removeCallbacks(lightAiDebounce);
            Runnable pending = lightAiDebounce;
            lightAiDebounce = null;
            pending.run();
        }
        // v589: 先抢下小签此刻的真实窗口 y——下面
        // dismissLightPanel 带的 refresh 会把小签 y 按
        // 档位重算，抢晚了面板又锚回档位位置。
        final int dotLiveY = (lightDotParams != null
                && lightDotAdded) ? lightDotParams.y : -1;
        closeOverlays();
        dismissLightPanel();
        // v655: 标记要在 dismiss 之后落（dismiss 会清）。
        lightPanelSummoned = summoned;
        lightPanelRecallMode = false;
        lightPanelReadOnly = sceneGuard != null
                && sceneGuard.isSuppressed();
        FileLog.i("Light panel open n=" + lightStack.size()
                + " music=" + (lightMusicData != null)
                + " readOnly=" + lightPanelReadOnly);
        lightPanelRoot = new FrameLayout(app);
        lightPanelBox = new android.widget.LinearLayout(app);
        lightPanelBox.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        GradientDrawable boxBg = new GradientDrawable();
        // v567: 面板透明度/圆角走外观设置（lightPanelStyle）。
        // v572: 白色模式白底 + 黑色描边（wei 定）。
        int panelAlpha = Math.round(255f
                * FeatureFlags.lightPanelAlphaPct() / 100f);
        if (lpWhite()) {
            boxBg.setColor(Color.argb(
                    panelAlpha, 255, 255, 255));
            boxBg.setStroke(dp(2), Color.BLACK);
        } else {
            boxBg.setColor(Color.argb(
                    panelAlpha, 20, 24, 38));
        }
        boxBg.setCornerRadius(
                dp(FeatureFlags.lightPanelRadiusDp()));
        lightPanelBox.setBackground(boxBg);
        lightPanelBox.setPadding(dp(10), dp(10), dp(10),
                dp(10));
        boolean right = FeatureFlags.lightDotRight();
        FrameLayout.LayoutParams boxLp = new FrameLayout
                .LayoutParams(dp(FeatureFlags.lightPanelWidthDp()),
                        FrameLayout.LayoutParams.WRAP_CONTENT);
        boxLp.gravity = Gravity.TOP
                | (right ? Gravity.END : Gravity.START);
        // v589: 面板顶端锚小签的真实窗口 y（拖动后的实
        // 际位置），不再按档位比例重算——两者不一致时
        // 面板离小签老远（wei：「离呼吸灯也远」）。小
        // 签不在时才回落到档位比例。
        // v596: dotLiveY 是窗口顶，签顶还要 +12（触摸
        // 扩区 padding），锚点按签顶算、与 v589 口径一致。
        int anchorY = dotLiveY >= 0 ? dotLiveY + dp(12)
                : Math.round(app.getResources()
                        .getDisplayMetrics().heightPixels
                        * FeatureFlags.lightDotYFrac());
        boxLp.topMargin = Math.max(dp(24), anchorY - dp(30));
        if (right) {
            boxLp.rightMargin = dp(14);
        } else {
            boxLp.leftMargin = dp(14);
        }
        lightPanelBox.setLayoutParams(boxLp);
        lightPanelRoot.addView(lightPanelBox);
        // 点盒外关闭（根点击 + DOWN 落在盒外，v557 同款防漏关）。
        lightPanelRoot.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissLightPanel();
            }
        });
        lightPanelRoot.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v,
                    android.view.MotionEvent e) {
                if (e.getAction()
                        == android.view.MotionEvent.ACTION_DOWN
                        && lightPanelBox != null) {
                    int[] loc = new int[2];
                    lightPanelBox.getLocationOnScreen(loc);
                    float x = e.getRawX();
                    float y = e.getRawY();
                    if (x < loc[0] || x > loc[0]
                            + lightPanelBox.getWidth()
                            || y < loc[1] || y > loc[1]
                            + lightPanelBox.getHeight()) {
                        dismissLightPanel();
                        return true;
                    }
                }
                return false;
            }
        });
        WindowManager.LayoutParams lp = new WindowManager
                .LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.TYPE_SYSTEM_ERROR,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams
                                        .FLAG_LAYOUT_IN_SCREEN
                                | WindowManager.LayoutParams
                                        .FLAG_LAYOUT_NO_LIMITS,
                        PixelFormat.TRANSLUCENT);
        lp.setTitle("flymebobo-lightpanel");
        lightPanelLp = lp;
        try {
            wm.addView(lightPanelRoot, lp);
            lightPanelAdded = true;
        } catch (Throwable t) {
            lightPanelRoot = null;
            lightPanelBox = null;
            lightPanelLp = null;
            return;
        }
        rebuildLightPanelRows();
        // 入场：从小签侧轻轻长出来（收纳面板同款）。
        // v567: 终点缩放 = 外观设置的整体比例（默认 100%），
        // 支点在小签侧上角，面板从小签那角长出来。
        float styleScale = FeatureFlags.lightPanelScalePct()
                / 100f;
        lightPanelBox.setAlpha(0f);
        lightPanelBox.setScaleX(0.96f * styleScale);
        lightPanelBox.setScaleY(0.96f * styleScale);
        // v589: 支点别读 getWidth()——刚 addView 还没布
        // 局，读到的是 0，右侧模式支点落到左边缘，比例
        // 一缩放面板整体往左漂、离小签更远。直接用
        // LayoutParams 里写死的盒宽。
        lightPanelBox.setPivotX(right ? boxLp.width : 0);
        lightPanelBox.setPivotY(0);
        lightPanelBox.animate().alpha(1f)
                .scaleX(styleScale).scaleY(styleScale)
                .setDuration(180)
                .setInterpolator(
                        new android.view.animation
                                .DecelerateInterpolator())
                .start();
    }

    /** v570: 轻气泡面板内嵌长按菜单（wei 定）——长按行后
     * 菜单直接在面板里、被长按行下方展开，其他行被自然
     * 挤开，不再走全屏浮层。再长按同一行收起；点任意条目
     * 走 dismissMenu() 一并收起。条目与经典菜单共用
     * buildMenuItems（「放入时光机」恒有；「这个应用以
     * 后收纳」v595 起轻气泡也出现）。 */
    private void toggleLightInlineMenu(View row, final NotifData d) {
        if (row == null || d == null
                || !(row.getParent() instanceof android.view.ViewGroup)) {
            return;
        }
        boolean same = lightInlineMenu != null && d.key != null
                && d.key.equals(lightInlineForKey);
        dismissMenu();
        if (same) {
            return;
        }
        try {
            android.widget.LinearLayout menu =
                    new android.widget.LinearLayout(app);
            menu.setOrientation(
                    android.widget.LinearLayout.VERTICAL);
            menu.setPadding(dp(8), dp(8), dp(8), dp(8));
            GradientDrawable mbg = new GradientDrawable();
            // v572: 白色模式下内嵌菜单换浅底（在白面板里）。
            if (lpWhite()) {
                mbg.setColor(Color.argb(248, 248, 250, 252));
                mbg.setStroke(dp(1), Color.rgb(226, 232, 240));
            } else {
                mbg.setColor(Color.argb(245, 24, 28, 40));
            }
            mbg.setCornerRadius(dp(16));
            menu.setBackground(mbg);
            android.widget.LinearLayout.LayoutParams mlp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams
                                    .MATCH_PARENT,
                            android.widget.LinearLayout.LayoutParams
                                    .WRAP_CONTENT);
            mlp.leftMargin = dp(2);
            mlp.rightMargin = dp(2);
            mlp.topMargin = dp(4);
            mlp.bottomMargin = dp(6);
            menu.setLayoutParams(mlp);
            menuForLightPanel = true;
            buildMenuItems(menu, d, actionsFor(d.key));
            android.view.ViewGroup rows = (android.view.ViewGroup) row.getParent();
            int idx = rows.indexOfChild(row);
            if (idx < 0) {
                return;
            }
            // v773: 插入菜单前先钉住滚动位置——菜单只向
            // 下展开，展开全程被长按行不许位移。
            if (lightPanelScroll != null) {
                lightMenuPinScrollY =
                        lightPanelScroll.getScrollY();
            }
            rows.addView(menu, idx + 1);
            lightInlineMenu = menu;
            lightInlineForKey = d.key;
            // v574: 空间不够时面板自动拓展开，把菜单全露
            // 出来（高度动画在 applyLightScrollCap 里）。
            applyLightScrollCap();
            FileLog.i("Light inline menu pkg=" + d.pkg);
            // v773: 原先这里 menu.post 里调
            // requestRectangleOnScreen 把菜单整块卷进可
            // 视区——它在滚动区撑高动画跑完之前就抢先滚
            // 动，被长按行连同它上面的行被瞬间卷上去，
            // 随后撑高动画又把 scrollY 一路钳回来，画面
            // 一窜一落（wei：「长按展开的时候他会把上面
            // 顶开」）。撑高由 applyLightScrollCap 全权
            // 负责，这里不许再滚。
        } catch (Throwable t) {
            FileLog.i("Light inline menu fail err=" + t);
            lightInlineMenu = null;
            lightInlineForKey = null;
        }
    }

    /** v570: 收起内嵌菜单（摘视图 + 清回复框引用 + 面板
     * 窗口恢复不可聚焦）。行数据的刷新由各动作自己的路径
     * 负责（menuConsume → lightRemove 会重建面板行）。 */
    private void collapseLightInlineMenu() {
        if (lightInlineMenu == null) {
            return;
        }
        // v773: 摘菜单前先钉住滚动位置——摘除会让内容
        // 瞬间变矮，布局钳位可能抢在缩高动画之前把
        // scrollY 拉走，收起同样不许跳。
        if (lightPanelScroll != null) {
            lightMenuPinScrollY =
                    lightPanelScroll.getScrollY();
        }
        android.view.ViewParent parent = lightInlineMenu.getParent();
        if (parent instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) parent).removeView(lightInlineMenu);
        }
        lightInlineMenu = null;
        lightInlineForKey = null;
        menuReplyBox = null;
        menuReplyInput = null;
        menuReplyError = null;
        setLightPanelFocusable(false);
        // v574: 菜单收起，面板高度缩回 N 行。
        applyLightScrollCap();
    }

    /** v570: 面板窗口聚焦开关——平时不可聚焦（不抢输入
     * 法），内嵌菜单的回复框展开时临时可聚焦，收起恢复。 */
    private void setLightPanelFocusable(boolean focusable) {
        if (!lightPanelAdded || lightPanelRoot == null
                || lightPanelLp == null || wm == null) {
            return;
        }
        int want = focusable
                ? (lightPanelLp.flags
                        & ~WindowManager.LayoutParams
                                .FLAG_NOT_FOCUSABLE)
                : (lightPanelLp.flags
                        | WindowManager.LayoutParams
                                .FLAG_NOT_FOCUSABLE);
        if (lightPanelLp.flags == want) {
            return;
        }
        lightPanelLp.flags = want;
        try {
            wm.updateViewLayout(lightPanelRoot, lightPanelLp);
        } catch (Throwable ignored) {
        }
    }

    private void dismissLightPanel() {
        lightPanelSummoned = false;
        // v742: 分页器会话页签清掉——下次打开按最新页定位。
        lightPagerCurKind = null;
        // v753: 回顾/周总结展开态一并清掉。
        lightPagerDigestExpanded = false;
        lightPagerWeeklyExpanded = false;
        // v631: 早报在面板里露过面，关掉就算看过。
        if (lightMorningShown) {
            lightMorningSeen = true;
            lightMorningShown = false;
        }
        dismissLightCodeStage();
        handler.removeCallbacks(lightMusicTickRunnable);
        handler.removeCallbacks(lightCodeTickRunnable);
        lightInlineMenu = null;
        lightInlineForKey = null;
        lightPanelScroll = null;
        lightPanelRows = null;
        if (lightCapAnim != null) {
            lightCapAnim.cancel();
            lightCapAnim = null;
        }
        if (!lightPanelAdded || lightPanelRoot == null) {
            lightPanelRoot = null;
            lightPanelBox = null;
            lightPanelLp = null;
            lightPanelAdded = false;
            return;
        }
        if (removeOverlayView(lightPanelRoot, "lightpanel")) {
            lightPanelAdded = false;
            lightPanelRoot = null;
            lightPanelBox = null;
            lightPanelLp = null;
            lightMusicBar = null;
            lightMusicTime = null;
            lightMusicPlayBtn = null;
            lightMusicFavBtn = null;
            lightMusicLyricBtn = null;
            lightMusicLyricView = null;
        }
        showLightSwipeZone();
    }

    /** v564: 面板内容重建——音乐卡永远置顶（收纳视图），
     * 其下头部计数 + 可滑列表（可视 5 条高）；底部时光机
     * 入口。时光机视图是同一个盒换内容。 */
    /** v738: 快递卡下段的码区——与码卡同口径：种
     * 类色片 + 柜号绿药丸 + 大字码（打码跟随隐私开
     * 关）+ 复制 / 出示大码（全屏出示页沿用码卡的
     * showLightCodeStage）。数据走 mergedCodeData
     * （栈里真条目优先，倒计时等行为都齐）。 */
    private View buildMergedCodeSection(
            final InfoParse.Card ic) {
        final NotifData cd = mergedCodeData(ic);
        final int accent = lightCodeAccent(cd);
        android.widget.LinearLayout sec =
                new android.widget.LinearLayout(app);
        sec.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams slp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        slp.topMargin = dp(10);
        sec.setLayoutParams(slp);
        View div = new View(app);
        div.setBackgroundColor(Color.argb(36,
                Color.red(accent), Color.green(accent),
                Color.blue(accent)));
        div.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT, dp(1)));
        sec.addView(div);
        android.widget.LinearLayout headRow =
                new android.widget.LinearLayout(app);
        headRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams hlp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        hlp.topMargin = dp(8);
        headRow.setLayoutParams(hlp);
        android.widget.TextView chip =
                new android.widget.TextView(app);
        chip.setText(cd.codeLabel != null
                ? cd.codeLabel : "取件码");
        chip.setTextSize(11);
        chip.setTextColor(Color.WHITE);
        chip.setTypeface(chip.getTypeface(),
                android.graphics.Typeface.BOLD);
        chip.setPadding(dp(8), dp(3), dp(8), dp(3));
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setColor(accent);
        chipBg.setCornerRadius(dp(9));
        chip.setBackground(chipBg);
        headRow.addView(chip);
        if (cd.cabinet != null && !cd.cabinet.isEmpty()) {
            android.widget.TextView pill =
                    new android.widget.TextView(app);
            pill.setText("柜号 · " + cd.cabinet);
            pill.setTextSize(11.5f);
            pill.setTextColor(Color.rgb(34, 197, 94));
            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setColor(Color.argb(38, 34, 197, 94));
            pillBg.setCornerRadius(dp(999));
            pill.setBackground(pillBg);
            pill.setPadding(dp(10), dp(4), dp(10), dp(4));
            android.widget.LinearLayout.LayoutParams plp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams
                                    .WRAP_CONTENT,
                            android.widget.LinearLayout.LayoutParams
                                    .WRAP_CONTENT);
            plp.leftMargin = dp(8);
            pill.setLayoutParams(plp);
            headRow.addView(pill);
        }
        sec.addView(headRow);
        final boolean masked = PrivacyMask.shouldMask(app);
        android.widget.TextView big =
                new android.widget.TextView(app);
        big.setText(masked ? "•• •• ••" : cd.code);
        big.setTextSize(34);
        big.setTypeface(big.getTypeface(),
                android.graphics.Typeface.BOLD);
        big.setTextColor(Color.rgb(15, 23, 42));
        big.setGravity(Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams blp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        blp.topMargin = dp(6);
        big.setLayoutParams(blp);
        sec.addView(big);
        if (!lightPanelReadOnly) {
            android.widget.LinearLayout btnRow =
                    new android.widget.LinearLayout(app);
            btnRow.setOrientation(
                    android.widget.LinearLayout.HORIZONTAL);
            android.widget.LinearLayout.LayoutParams brlp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams
                                    .MATCH_PARENT,
                            android.widget.LinearLayout.LayoutParams
                                    .WRAP_CONTENT);
            brlp.topMargin = dp(8);
            btnRow.setLayoutParams(brlp);
            android.widget.TextView show =
                    new android.widget.TextView(app);
            show.setText(masked ? "出示（已打码）"
                    : "出示大码");
            show.setTextSize(14);
            show.setTextColor(Color.WHITE);
            show.setTypeface(show.getTypeface(),
                    android.graphics.Typeface.BOLD);
            show.setGravity(Gravity.CENTER);
            GradientDrawable showBg = new GradientDrawable();
            showBg.setColor(accent);
            showBg.setCornerRadius(dp(12));
            show.setBackground(showBg);
            show.setPadding(0, dp(11), 0, dp(11));
            show.setLayoutParams(
                    new android.widget.LinearLayout.LayoutParams(
                            0, android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            1f));
            show.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            showLightCodeStage(
                                    mergedCodeData(ic));
                        }
                    });
            btnRow.addView(show);
            android.widget.TextView copy =
                    new android.widget.TextView(app);
            copy.setText("复制");
            copy.setTextSize(14);
            copy.setTextColor(accent);
            copy.setGravity(Gravity.CENTER);
            GradientDrawable copyBg = new GradientDrawable();
            copyBg.setColor(Color.TRANSPARENT);
            copyBg.setStroke(dp(1), accent);
            copyBg.setCornerRadius(dp(12));
            copy.setBackground(copyBg);
            copy.setPadding(0, dp(11), 0, dp(11));
            android.widget.LinearLayout.LayoutParams copyLp =
                    new android.widget.LinearLayout.LayoutParams(
                            0, android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            1f);
            copyLp.leftMargin = dp(8);
            copy.setLayoutParams(copyLp);
            copy.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            copyCodeManual(
                                    mergedCodeData(ic).code);
                        }
                    });
            btnRow.addView(copy);
            sec.addView(btnRow);
        }
        return sec;
    }

    /** v601: 信息卡片渲染（票面风格，wei 定：票就是
     * 票的样子，不跟面板黑白模式）——火车票蓝磁票
     * 底、机票白卡蓝带、快递/账单白卡。点卡=打开源
     * 通知（还在栈里时）；「删除」=源通知进时光机、
     * 卡收掉（重启恢复的孤儿卡只收卡）。 */
    private View buildLightInfoCard(final InfoParse.Card ic) {
        final android.widget.LinearLayout card =
                new android.widget.LinearLayout(app);
        card.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        int accent;
        String kindLabel;
        if ("train".equals(ic.kind)) {
            bg.setColor(
                    Color.rgb(219, 234, 254));
            accent = Color.rgb(29, 78, 216);
            kindLabel = "火车票";
        } else if ("flight".equals(ic.kind)) {
            bg.setColor(Color.WHITE);
            accent = Color.rgb(37, 99, 235);
            kindLabel = "登机牌";
        } else if ("courier".equals(ic.kind)) {
            bg.setColor(Color.WHITE);
            bg.setStroke(dp(1), Color.rgb(187, 247, 208));
            accent = Color.rgb(22, 163, 74);
            kindLabel = "快递";
        } else {
            bg.setColor(Color.WHITE);
            bg.setStroke(dp(1), Color.rgb(254, 215, 170));
            accent = Color.rgb(194, 65, 12);
            kindLabel = "账单";
        }
        bg.setCornerRadius(dp(14));
        card.setBackground(bg);
        card.setPadding(dp(12), dp(9), dp(12), dp(10));
        android.widget.LinearLayout.LayoutParams cardLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        cardLp.bottomMargin = dp(8);
        card.setLayoutParams(cardLp);
        if ("flight".equals(ic.kind)) {
            android.widget.TextView band =
                    new android.widget.TextView(app);
            band.setText("登机牌 BOARDING PASS");
            band.setTextColor(Color.WHITE);
            band.setTextSize(10.5f);
            band.setPadding(dp(8), dp(3), dp(8), dp(3));
            GradientDrawable bb = new GradientDrawable();
            bb.setColor(Color.rgb(37, 99, 235));
            bb.setCornerRadius(dp(5));
            band.setBackground(bb);
            card.addView(band);
        }
        android.widget.LinearLayout topRow =
                new android.widget.LinearLayout(app);
        topRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.TextView kl =
                new android.widget.TextView(app);
        kl.setText(kindLabel
                + (ic.ai ? " · AI 识别" : " · 本地识别"));
        kl.setTextSize(11);
        kl.setTextColor(accent);
        kl.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        kl.setLayoutParams(new android.widget.LinearLayout
                .LayoutParams(0,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT, 1f));
        topRow.addView(kl);
        android.widget.TextView del =
                new android.widget.TextView(app);
        del.setText("删除");
        del.setTextSize(11.5f);
        del.setTextColor(Color.rgb(220, 38, 38));
        del.setPadding(dp(8), dp(2), dp(2), dp(2));
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // v769: 与 onInfoCardDelete 同口径，
                // 先记已删名单再移除。
                noteInfoCardDeleted(ic);
                // v810: 删除键路径同样存时光机快照。
                noteInfoCardTimeMachine(ic);
                NotifData src = findLightInfoSource(ic);
                // v738: 并入的码跟随卡走——删卡时码条
                // 目一并离开收纳栈、进时光机。
                NotifData codeEntry = null;
                if (ic.codeSrcKey != null) {
                    for (NotifData e : lightStack) {
                        if (ic.codeSrcKey.equals(e.key)) {
                            codeEntry = e;
                            break;
                        }
                    }
                }
                if (codeEntry != null && codeEntry != src) {
                    lightRemove(codeEntry);
                    lightPushRecall(codeEntry);
                }
                if (src != null) {
                    // v840: 先摘栈再进时光机（高-7）——
                    // 此前只 lightPushRecall，源通知还
                    // 留在收纳栈里，卡映射一拆就以普通
                    // 行复活且双计。
                    lightRemove(src);
                    lightPushRecall(src);
                } else {
                    lightInfoCards.remove(ic.id);
                    java.util.Iterator<java.util.Map.Entry<
                            String, String>> it =
                            lightInfoKeyToId.entrySet()
                                    .iterator();
                    while (it.hasNext()) {
                        if (it.next().getValue()
                                .equals(ic.id)) {
                            it.remove();
                        }
                    }
                    if (ic.eventTime > 0) {
                        sendInfoRemind(false, ic);
                    }
                    saveLightInfoCards();
                }
                refreshLightDot();
                if (lightPanelAdded && !lightPanelRecallMode) {
                    rebuildLightPanelRows();
                }
            }
        });
        topRow.addView(del);
        card.addView(topRow);
        android.widget.TextView t =
                new android.widget.TextView(app);
        t.setText(ic.title);
        t.setTextSize(15.5f);
        t.setTextColor(Color.rgb(15, 23, 42));
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(3), 0, 0);
        applyLightScroll(t);
        card.addView(t);
        if (ic.sub != null && !ic.sub.isEmpty()) {
            android.widget.TextView s =
                    new android.widget.TextView(app);
            s.setText(ic.sub);
            s.setTextSize(12.5f);
            s.setTextColor(Color.rgb(51, 65, 85));
            s.setPadding(0, dp(2), 0, 0);
            card.addView(s);
        }
        if (ic.extra != null && !ic.extra.isEmpty()) {
            android.widget.TextView e =
                    new android.widget.TextView(app);
            e.setText(ic.extra);
            e.setTextSize(11.5f);
            e.setTextColor(Color.rgb(100, 116, 139));
            e.setPadding(0, dp(2), 0, 0);
            card.addView(e);
        }
        if (ic.eventTime > 0 && ("train".equals(ic.kind)
                || "flight".equals(ic.kind))) {
            long diff = ic.eventTime
                    - System.currentTimeMillis();
            String when = new java.text.SimpleDateFormat(
                    "MM-dd HH:mm", java.util.Locale.CHINA)
                    .format(new java.util.Date(ic.eventTime));
            String txt;
            if (diff <= 0) {
                txt = "时间：" + when + "（已过）";
            } else {
                long mins = diff / 60000L;
                String d = mins >= 1440
                        ? (mins / 1440) + " 天 "
                                + (mins % 1440) / 60 + " 小时"
                        : mins >= 60
                                ? (mins / 60) + " 小时 "
                                        + (mins % 60) + " 分"
                                : mins + " 分钟";
                txt = ("train".equals(ic.kind) ? "距发车 "
                        : "距起飞 ") + d + " · " + when;
            }
            android.widget.TextView cdv =
                    new android.widget.TextView(app);
            cdv.setText(txt);
            cdv.setTextSize(12);
            cdv.setTextColor(accent);
            cdv.setPadding(0, dp(3), 0, 0);
            card.addView(cdv);
        }
        if (ic.copyText != null) {
            final android.widget.TextView cp =
                    new android.widget.TextView(app);
            cp.setText("复制单号");
            cp.setTextSize(12.5f);
            cp.setTextColor(Color.WHITE);
            cp.setGravity(Gravity.CENTER);
            cp.setPadding(0, dp(6), 0, dp(6));
            GradientDrawable cb = new GradientDrawable();
            cb.setColor(Color.rgb(22, 163, 74));
            cb.setCornerRadius(dp(8));
            cp.setBackground(cb);
            android.widget.LinearLayout.LayoutParams clp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams
                                    .MATCH_PARENT,
                            android.widget.LinearLayout.LayoutParams
                                    .WRAP_CONTENT);
            clp.topMargin = dp(7);
            cp.setLayoutParams(clp);
            cp.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        android.content.ClipboardManager cm =
                                (android.content.ClipboardManager)
                                        app.getSystemService(
                                                android.content.Context
                                                        .CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(
                                    android.content.ClipData
                                            .newPlainText("单号",
                                                    ic.copyText));
                            cp.setText("已复制");
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            card.addView(cp);
        }
        // v738: 一票一卡——并入的码在卡面下段出码区
        // （种类色片/大字码/柜号/复制/出示页全沿用
        // 码卡行为与打码口径）。
        if ("courier".equals(ic.kind) && ic.code != null
                && !ic.code.isEmpty()) {
            card.addView(buildMergedCodeSection(ic));
        }
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                NotifData src = findLightInfoSource(ic);
                if (src != null) {
                    dismissLightPanel();
                    lightOpenItem(src);
                }
            }
        });
        return card;
    }

    /** v601: 按信息卡反查还在收纳栈里的源通知。 */
    private NotifData findLightInfoSource(InfoParse.Card ic) {
        String srcKey = null;
        for (java.util.Map.Entry<String, String> e
                : lightInfoKeyToId.entrySet()) {
            if (e.getValue().equals(ic.id)) {
                srcKey = e.getKey();
                break;
            }
        }
        if (srcKey == null) {
            return null;
        }
        for (NotifData d : lightStack) {
            if (srcKey.equals(d.key)) {
                return d;
            }
        }
        return null;
    }

    /** v600: AI 摘要卡（预览定稿样式）——浅蓝底、蓝
     * 色小标「AI 摘要」、一句话正文、底部小字注明 AI
     * 生成。白色模式浅蓝底深字，黑色模式深蓝底浅字。 */
    private View buildLightAiCard() {
        android.widget.LinearLayout card =
                new android.widget.LinearLayout(app);
        card.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(lpWhite() ? Color.rgb(239, 246, 255)
                : Color.rgb(23, 37, 63));
        bg.setCornerRadius(dp(14));
        if (lpWhite()) {
            bg.setStroke(dp(1), Color.rgb(191, 219, 254));
        }
        card.setBackground(bg);
        card.setPadding(dp(12), dp(9), dp(12), dp(9));
        android.widget.LinearLayout.LayoutParams cardLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        cardLp.bottomMargin = dp(8);
        card.setLayoutParams(cardLp);
        android.widget.TextView label =
                new android.widget.TextView(app);
        label.setTextSize(11);
        label.setTextColor(lpWhite()
                ? Color.rgb(37, 99, 235)
                : Color.rgb(147, 197, 253));
        label.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        // v628: 设了摘要形象就带头像+名字出面，没设保持原样。
        refreshLightPersona();
        if (lightPersonaBmp != null
                || !lightPersonaName.isEmpty()) {
            android.widget.LinearLayout head =
                    new android.widget.LinearLayout(app);
            head.setOrientation(
                    android.widget.LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            if (lightPersonaBmp != null) {
                android.widget.ImageView av =
                        new android.widget.ImageView(app);
                av.setImageBitmap(lightPersonaBmp);
                android.widget.LinearLayout.LayoutParams
                        avLp = new android.widget.LinearLayout
                                .LayoutParams(dp(22), dp(22));
                avLp.rightMargin = dp(6);
                av.setLayoutParams(avLp);
                head.addView(av);
            }
            label.setText(lightPersonaName.isEmpty()
                    ? "AI 摘要"
                    : lightPersonaName + " 的摘要");
            head.addView(label);
            card.addView(head);
        } else {
            label.setText("✦ AI 摘要");
            card.addView(label);
        }
        android.widget.TextView body =
                new android.widget.TextView(app);
        body.setText(lightAiSummary);
        body.setTextSize(13);
        body.setTextColor(lpTitleC());
        body.setLineSpacing(0, 1.25f);
        android.widget.LinearLayout.LayoutParams blp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        blp.topMargin = dp(3);
        body.setLayoutParams(blp);
        card.addView(body);
        android.widget.TextView foot =
                new android.widget.TextView(app);
        foot.setText("AI 生成 · 仅供参考");
        foot.setTextSize(10);
        foot.setTextColor(lpFaintC());
        android.widget.LinearLayout.LayoutParams flp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        flp.topMargin = dp(4);
        foot.setLayoutParams(flp);
        card.addView(foot);
        return card;
    }

    /** v772: 分页是唯一布局（wei：「不做分离式了，
     * 就保留这一种」）——原「中段分页卡片」开关与
     * v741 分离式摆法一并下线；本口径只剩「今日卡
     * 在场」一重条件，今日卡关时面板回纯列表。 */
    private boolean lightPagerOn() {
        return FeatureFlags.lightTodayCard;
    }

    /** 普通通知列表可视行数——分页布局下按 wei 定
     * 版封顶 5 条（与「面板外观」行数滑杆冲突时以 5
     * 为准）；今日卡关（无分页）时照旧走滑杆值。 */
    private int lightRowsCap() {
        return lightPagerOn() ? 5
                : FeatureFlags.lightPanelRows();
    }

    private void rebuildLightPanelRows() {
        if (lightPanelBox == null || !lightPanelAdded) {
            return;
        }
        // v810: 时光机快照计数在收纳/回看两视图都
        // 要用，重建前先确保懒加载已过。
        ensureInfoTmLoaded();
        // v570: 整表重建会丢弃内嵌菜单视图，引用先清掉。
        lightInlineMenu = null;
        lightInlineForKey = null;
        lightPanelScroll = null;
        lightPanelRows = null;
        if (lightCapAnim != null) {
            lightCapAnim.cancel();
            lightCapAnim = null;
        }
        lightDlBars.clear();
        lightDlTitles.clear();
        lightDlTexts.clear();
        lightDlPcts.clear();
        lightCdTexts.clear();
        lightCdFills.clear();
        lightCdSpaces.clear();
        lightCdDeadline.clear();
        lightCdTotal.clear();
        lightMusicBar = null;
        lightMusicTime = null;
        lightMusicPlayBtn = null;
        lightMusicFavBtn = null;
        lightMusicLyricBtn = null;
        lightMusicLyricView = null;
        lightPanelBox.removeAllViews();
        if (lightPanelRecallMode) {
            ensureInfoTmLoaded();
            // v810: 时光机里除了通知条目还有已删信
            // 息卡快照——两边都空才退出回看模式。
            if (recallStack.isEmpty()
                    && lightInfoTm.isEmpty()) {
                lightPanelRecallMode = false;
            } else {
                buildLightPanelHeader("时光机 "
                        + (recallStack.size()
                                + lightInfoTm.size())
                        + " 条", "‹ 收纳",
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                lightPanelRecallMode = false;
                                rebuildLightPanelRows();
                            }
                        });
                android.widget.LinearLayout rows =
                        new android.widget.LinearLayout(app);
                rows.setOrientation(
                        android.widget.LinearLayout.VERTICAL);
                for (NotifData d : recallStack) {
                    rows.addView(buildLightRow(d, true));
                }
                // v810: 已删信息卡快照行跟在通知条
                // 目后面（点按恢复、左滑真删）。
                for (InfoTmRec rec : lightInfoTm) {
                    rows.addView(buildLightInfoTmRow(rec));
                }
                android.widget.ScrollView scroll =
                        new android.widget.ScrollView(app);
                scroll.addView(rows);
                lightPanelScroll = scroll;
                lightPanelRows = rows;
                lightPanelBox.addView(scroll);
                capLightScrollHeight(scroll, rows);
                return;
            }
        }
        if (lightStack.isEmpty() && lightMusicData == null
                && lightDownloads.isEmpty()
                && !FeatureFlags.lightTodayCard) {
            dismissLightPanel();
            hideLightDot();
            return;
        }
        // v655: 今日卡常驻置顶（wei 预览定版）。
        // v741: 横排 strip 建过没有——建了，下面的收
        // 纳标题行与底部时光机入口行不再重复建。
        boolean countsStripBuilt = false;
        if (FeatureFlags.lightTodayCard) {
            lightPanelBox.addView(buildLightTodayCard());
            // v742: 早报页进了分页器也算在面板里露过
            // 面——关面板时按原口径置看过（见
            // dismissLightPanel 的 lightMorningShown）。
            if (lightPagerMorningBuilt) {
                lightMorningShown = true;
            }
            // v738: 卡脚计数移出卡外；v741: 三行并
            // 一横排（wei：「这三个不能并排吗」），见
            // buildLightCountsStrip。v744: wei 看截图
            // 定版分家——计数行三段「永远沉底」：不再
            // 贴卡下，改在本函数末尾挂到面板最底部作
            // 最后一行；「全部清除」不跟计数行走，单
            // 独贴今日卡正下方（栈非空才有，见
            // buildLightClearAllRow）。细条形态不带
            // 计数行（v738 口径）。
            if (lightTodayFullForm) {
                countsStripBuilt = true;
                if (!lightStack.isEmpty()) {
                    lightPanelBox.addView(
                            buildLightClearAllRow());
                }
            }
        }
        // v735: 摘要卡下线（wei 定）——摘要生成照旧
        // 跑（是今日一句的主料），但面板不再单独渲
        // 染摘要卡；今日卡之下第一张内容卡归音乐卡，
        // 其余卡序不变。buildLightAiCard 就此闲置。
        // 音乐卡第一（今日卡之下）。
        // v745: wei 定「音乐卡单独」——音乐退出分页
        // 区，两种摆法都恢复独立卡，置于今日卡正下
        // 方、普通通知列表之上，内容与行为沿用现有
        // 音乐卡，不受分页「最多两条」口径影响。
        // v771: wei 定面板纵向顺序收口——今日卡（含
        // 分页区）→ 音乐卡（紧贴今日卡下方）→ 其余
        // 卡 → 普通通知单独成区。分页关时早报卡此前
        // 排在音乐之前（v631「早报排最前」），音乐并
        // 非紧贴今日卡；本版起音乐块挪到早报块之前，
        // 音乐在卡片区永远置顶的口径落到实处。「全
        // 部清除」行位置不动（完整形态下仍在今日卡
        // 正下方、音乐卡之上）。
        if (lightMusicData != null) {
            lightPanelBox.addView(buildLightMusicCard());
        }
        // v772: 分离式下线——早报/码卡/信息卡/下载卡不再
        // 在面板里独立成卡，恒进今日卡中段分页（早报页/
        // 行程页/下载页）；普通行列表照旧跳过带码条目与
        // 信息卡源通知（见下）。
        // v741: 横排 strip 已含收纳段，不再重复建
        // 收纳标题行（细条形态/今日卡关时照旧建，
        // 列表标题与清除入口不能丢）。v744: 完整
        // 形态下「全部清除」已由卡下独立行承担。
        if (!countsStripBuilt) {
            buildLightPanelHeader("收纳 "
                    + lightStack.size() + " 条",
                    lightStack.isEmpty() ? null : "全部清除",
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            lightClearAll();
                        }
                    });
        }
        if (lightPanelReadOnly) {
            android.widget.TextView hint =
                    new android.widget.TextView(app);
            hint.setText("场景中只能查看");
            hint.setTextSize(11);
            hint.setTextColor(lpFaintC());
            hint.setPadding(dp(6), 0, dp(6), dp(4));
            lightPanelBox.addView(hint);
        }
        android.widget.LinearLayout rows =
                new android.widget.LinearLayout(app);
        rows.setOrientation(android.widget.LinearLayout.VERTICAL);
        // v605: 普通通知按时间排列（wei 定）——按通知
        // 自身时间 postTime 从新到旧渲染（推送补投/迟
        // 到的通知不再乱序）；栈的到达序不动，出栈与
        // 溢出逻辑照旧。
        java.util.List<NotifData> byTime =
                new java.util.ArrayList<>(lightStack);
        java.util.Collections.sort(byTime,
                new java.util.Comparator<NotifData>() {
                    @Override
                    public int compare(NotifData a,
                            NotifData b) {
                        return Long.compare(b.postTime,
                                a.postTime);
                    }
                });
        for (NotifData d : byTime) {
            // v591: 带码的已进分页成卡，行里跳过。
            if (d.code != null) {
                continue;
            }
            // v601: 成了信息卡的源通知也在分页成卡，跳过。
            if (d.key != null
                    && lightInfoKeyToId.containsKey(d.key)) {
                continue;
            }
            rows.addView(buildLightRow(d, false));
        }
        android.widget.ScrollView scroll =
                new android.widget.ScrollView(app);
        scroll.addView(rows);
        lightPanelScroll = scroll;
        lightPanelRows = rows;
        lightPanelBox.addView(scroll);
        capLightScrollHeight(scroll, rows);
        // 底部：时光机入口（回看在轻气泡里叫时光机）。
        // v741: 横排 strip 已含时光机段时不再重复建。
        if (!countsStripBuilt
                && (!recallStack.isEmpty()
                        || !lightInfoTm.isEmpty())) {
            android.widget.TextView entry =
                    new android.widget.TextView(app);
            entry.setText("时光机 " + (recallStack.size()
                    + lightInfoTm.size()) + " 条  ›");
            entry.setTextSize(12);
            entry.setTextColor(lpLinkC());
            entry.setPadding(dp(6), dp(8), dp(6), dp(2));
            entry.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    lightPanelRecallMode = true;
                    rebuildLightPanelRows();
                }
            });
            lightPanelBox.addView(entry);
        }
        // v744: 计数行沉底——面板最后一行，无论列
        // 表长短、栈空与否都贴在面板底边（wei：
        // 「前三条永远沉底」「给他贴在最下面」）。
        if (countsStripBuilt) {
            lightPanelBox.addView(buildLightCountsStrip());
        }
        if (lightMusicData != null) {
            handler.removeCallbacks(lightMusicTickRunnable);
            handler.postDelayed(lightMusicTickRunnable, 1000);
        }
        // v593: 有倒计时的码卡先刷一帧，再起每秒 tick。
        if (!lightCdDeadline.isEmpty()) {
            updateLightCountdowns();
            handler.removeCallbacks(lightCodeTickRunnable);
            handler.postDelayed(lightCodeTickRunnable, 1000);
        }
        // v798: v746 的面板子 View 高度诊断日志已
        // 删（根因 v747 已确认并修复，wei 早定要删）。
    }

    /** v741: 一横排（wei：「这三个不能并排吗」）——
     * 「今日已处理 N 条 · 收纳 N 条 · 时光机 N 条 ›」
     * 一行小字，段间以「·」细隔。时光机段可点进时
     * 光机（回看为空时灰字不可点，行形不变）；收纳
     * 段是收纳列表的标题（纯展示）。v744: 本行沉底
     * ——只在今日卡完整形态由 rebuildLightPanelRows
     * 挂到面板最底部作最后一行；「全部清除」已分家
     * 到卡下独立行（buildLightClearAllRow），本行不
     * 再带。本行在场时原计数行/收纳标题行/底部时光
     * 机入口行都不再建。v768: wei 定——收纳段挪到
     * 「全部清除」行最前面（见 buildLightClearAllRow），
     * 本行只剩今日已处理与时光机两段。v771: wei 定
     * ——两段分列两端：今日已处理贴左端、时光机贴
     * 右端（「N 条 ›」与可点行为不变），中间留空，
     * 不再并排挨着（段间「·」随之去掉）。 */
    private android.widget.LinearLayout buildLightCountsStrip() {
        android.widget.LinearLayout strip =
                new android.widget.LinearLayout(app);
        strip.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams slp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        slp.leftMargin = dp(6);
        slp.rightMargin = dp(6);
        slp.bottomMargin = dp(8);
        strip.setLayoutParams(slp);
        strip.addView(lightStripSeg("今日已处理 "
                + todayHandledCount() + " 条", lpFaintC(),
                null));
        // v771: 中间留空——弹性 spacer 把时光机段
        // 顶到右端；高度给死 1px（v747 教训：横行
        // 里的裸 View 高度写活会被 AT_MOST 量子吞
        // 掉剩余高把行撑爆，同 buildLightClearAllRow
        // 的 spacer 写法）。
        View stripSpacer = new View(app);
        strip.addView(stripSpacer,
                new android.widget.LinearLayout.LayoutParams(
                        0, 1, 1f));
        // v810: 时光机计数含已删卡快照（快照在时
        // 通知栈空也可点进时光机恢复）。
        boolean hasRecall = !recallStack.isEmpty()
                || !lightInfoTm.isEmpty();
        strip.addView(lightStripSeg("时光机 "
                + (recallStack.size() + lightInfoTm.size())
                + " 条 ›",
                hasRecall ? lpLinkC() : lpFaintC(),
                hasRecall ? new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        lightPanelRecallMode = true;
                        rebuildLightPanelRows();
                    }
                } : null));
        return strip;
    }

    /** v744: 「全部清除」独立行（wei 定版：不跟计
     * 数行走）——栈非空时贴在今日卡正下方单独出
     * 现，就它自己靠右，红色口径与点击行为（走
     * lightClearAll）与原收纳标题行右端时一字不
     * 变；栈空不建。只在今日卡完整形态由
     * rebuildLightPanelRows 挂上。
     * v747: 修本行吸高——横向 spacer 的高度必须
     * 给死值（1px，同 lightCtrlSpacer 写法）。裸
     * View 高度写 WRAP_CONTENT 时，其 onMeasure
     * 走 View.getDefaultSize：AT_MOST 下直接回
     * spec 全长。盒子按剩余可用高 AT_MOST 逐个
     * 量子 View，本行轮到时 spacer 把剩余高（实
     * 测 1563–1654px）全吞了，行高跟着爆掉，还
     * 把后面的列表 ScrollView 与沉底计数行压成
     * 0 高（BubbleNotify_62 日志 Light panel
     * kids 坐实；栈空时本行不建、面板正常，与
     * wei 的 A/B 吻合）。 */
    private android.widget.LinearLayout buildLightClearAllRow() {
        android.widget.LinearLayout row =
                new android.widget.LinearLayout(app);
        row.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        android.widget.LinearLayout.LayoutParams rlp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        rlp.leftMargin = dp(6);
        rlp.rightMargin = dp(6);
        row.setLayoutParams(rlp);
        // v768: wei 定——收纳段从沉底计数行挪到本
        // 行最前面（左端），样式与计数行里时一致
        // （lightStripSeg 同款 12sp 弱色、纯展示不
        // 可点）；栈空时本行不建，收纳段随之不显
        // 示（计数本就是 0，不在别处补）。
        row.addView(lightStripSeg("收纳 "
                + lightStack.size() + " 条", lpFaintC(),
                null));
        View spacer = new View(app);
        row.addView(spacer,
                new android.widget.LinearLayout.LayoutParams(
                        0, 1, 1f));
        android.widget.TextView clear =
                new android.widget.TextView(app);
        clear.setText("全部清除");
        clear.setTextSize(12.5f);
        clear.setTextColor(Color.rgb(248, 113, 113));
        clear.setPadding(dp(4), dp(4), 0, dp(4));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                lightClearAll();
            }
        });
        row.addView(clear);
        return row;
    }

    private android.widget.TextView lightStripSeg(
            String text, int color,
            View.OnClickListener click) {
        android.widget.TextView t =
                new android.widget.TextView(app);
        t.setText(text);
        t.setTextSize(12);
        t.setTextColor(color);
        if (click != null) {
            t.setPadding(dp(2), dp(4), dp(2), dp(4));
            t.setOnClickListener(click);
        }
        return t;
    }

    private android.widget.TextView lightStripDot() {
        android.widget.TextView t =
                new android.widget.TextView(app);
        t.setText("·");
        t.setTextSize(12);
        t.setTextColor(lpFaintC());
        t.setPadding(dp(5), 0, dp(5), 0);
        return t;
    }

    private void buildLightPanelHeader(String left, String right,
            View.OnClickListener rightClick) {
        android.widget.LinearLayout head =
                new android.widget.LinearLayout(app);
        head.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(6), dp(2), dp(6), dp(6));
        android.widget.TextView l =
                new android.widget.TextView(app);
        l.setText(left);
        l.setTextSize(12);
        l.setTextColor(lpFaintC());
        head.addView(l, new android.widget.LinearLayout
                .LayoutParams(0,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT, 1f));
        if (right != null) {
            android.widget.TextView r =
                    new android.widget.TextView(app);
            r.setText(right);
            r.setTextSize(12.5f);
            r.setTextColor("全部清除".equals(right)
                    ? Color.rgb(248, 113, 113)
                    : lpLinkC());
            if (rightClick != null) {
                r.setOnClickListener(rightClick);
            }
            head.addView(r);
        }
        lightPanelBox.addView(head);
    }

    /** v746: 列表可视高 = 前 min(cap, 实际条数) 行的实
     * 测高之和（wei：「最多显示两条」同口径推广到列表：
     * 1 条就 1 行高，不留空行）。显式 measure 每一行，
     * 不读布局后的 getHeight()——v745 实测：开面板后打
     * 标/今日一句连发重建时，getHeight() 读到的高度不
     * 可靠，视口被撑成大片空白（wei：「面板异常拉长
     * 了」「卡下面的空白」）。 */
    private int lightRowsVisibleHeight(
            android.widget.LinearLayout rows, int cap) {
        int width = rows.getWidth();
        if (width <= 0) {
            width = dp(FeatureFlags.lightPanelWidthDp())
                    - dp(20);
        }
        if (width <= 0) {
            width = dp(260);
        }
        int wSpec = View.MeasureSpec.makeMeasureSpec(
                width, View.MeasureSpec.EXACTLY);
        int hSpec = View.MeasureSpec.makeMeasureSpec(
                0, View.MeasureSpec.UNSPECIFIED);
        int h = 0;
        int counted = 0;
        for (int i = 0; i < rows.getChildCount()
                && counted < cap; i++) {
            View child = rows.getChildAt(i);
            // v570: 内嵌菜单不是通知行，量高时跳过它。
            if (child == lightInlineMenu) {
                continue;
            }
            child.measure(wSpec, hSpec);
            int ch = child.getMeasuredHeight();
            android.view.ViewGroup.LayoutParams clp =
                    child.getLayoutParams();
            if (clp instanceof android.view.ViewGroup
                    .MarginLayoutParams) {
                android.view.ViewGroup.MarginLayoutParams
                        m = (android.view.ViewGroup
                                .MarginLayoutParams) clp;
                ch += m.topMargin + m.bottomMargin;
            }
            h += ch;
            counted++;
        }
        return h;
    }

    /** 列表里的真实通知行数（不含内嵌菜单）。 */
    private int lightRowsCount(
            android.widget.LinearLayout rows) {
        int totalRows = 0;
        for (int i = 0; i < rows.getChildCount(); i++) {
            if (rows.getChildAt(i) != lightInlineMenu) {
                totalRows++;
            }
        }
        return totalRows;
    }

    /** v564: 列表可视高度封顶（拿真实行高求和，不用估
     * 高）。v746: 行高改显式 measure（见
     * lightRowsVisibleHeight），条数按 min(cap, 实际
     * 条数) 取。 */
    private void capLightScrollHeight(
            final android.widget.ScrollView scroll,
            final android.widget.LinearLayout rows) {
        scroll.post(new Runnable() {
            private int tries;

            @Override
            public void run() {
                int n = Math.min(lightRowsCap(),
                        lightRowsCount(rows));
                if (n <= 0) {
                    return;
                }
                int h = lightRowsVisibleHeight(rows, n);
                if (h <= 0) {
                    if (++tries <= 5) {
                        scroll.postDelayed(this, 50);
                    }
                    return;
                }
                android.view.ViewGroup.LayoutParams lp =
                        scroll.getLayoutParams();
                if (lp.height != h) {
                    lp.height = h;
                    scroll.setLayoutParams(lp);
                }
            }
        });
    }

    /** v574: 内嵌菜单展开/收起、回复框展开时重算滚动区
     * 高度。菜单在场：可视高撑到「N 行 + 菜单整高」，菜单
     * 一次全露出来，不用在小面板里再滑（wei 实测：只有
     * 一条通知时长按，菜单被一行高的小面板裁得只剩第
     * 一项）；上限屏高 72%，超了才滚。菜单不在场回到
     * N 行高。高度变化带 180ms 动画，像被菜单撑开。
     * v773: 展开/收起只许向下让位——调用方在改动菜单前
     * 把 scrollY 钉进 lightMenuPinScrollY，本函数全程钉
     * 回，被长按行与它上方的内容不许位移（病根是旧代码
     * 另调 requestRectangleOnScreen 抢先滚动，已删）。 */
    private void applyLightScrollCap() {
        final android.widget.ScrollView scroll = lightPanelScroll;
        final android.widget.LinearLayout rows = lightPanelRows;
        if (scroll == null || rows == null || !lightPanelAdded) {
            return;
        }
        scroll.post(new Runnable() {
            private int tries;

            @Override
            public void run() {
                if (lightPanelScroll != scroll) {
                    return;
                }
                // v773: 消费展开/收起前钉住的滚动位置
                // （toggleLightInlineMenu /
                // collapseLightInlineMenu 在改动菜单前
                // 存进 lightMenuPinScrollY），本次改高全
                // 程把它钉回去。回复框那条路没钉（-1），
                // 行为照旧。
                final int pinY = lightMenuPinScrollY;
                lightMenuPinScrollY = -1;
                // v746: 行高改显式 measure 的前
                // min(cap, 条数) 行之和（见
                // lightRowsVisibleHeight），不再读布
                // 局后的 getHeight()。
                int n = Math.min(lightRowsCap(),
                        lightRowsCount(rows));
                int h = n <= 0 ? 0
                        : lightRowsVisibleHeight(rows, n);
                if (h <= 0) {
                    if (++tries <= 5) {
                        scroll.postDelayed(this, 50);
                    }
                    return;
                }
                int target = h;
                if (lightInlineMenu != null) {
                    int mh = lightInlineMenu.getHeight();
                    if (mh <= 0) {
                        if (++tries <= 5) {
                            scroll.postDelayed(this, 50);
                        }
                        return;
                    }
                    android.view.ViewGroup.LayoutParams mlp =
                            lightInlineMenu.getLayoutParams();
                    if (mlp instanceof android.view.ViewGroup
                            .MarginLayoutParams) {
                        android.view.ViewGroup.MarginLayoutParams
                                m2 = (android.view.ViewGroup
                                        .MarginLayoutParams) mlp;
                        mh += m2.topMargin + m2.bottomMargin;
                    }
                    target = h + mh;
                }
                int maxH = (int) (app.getResources()
                        .getDisplayMetrics().heightPixels * 0.72f);
                if (target > maxH) {
                    target = maxH;
                }
                final android.view.ViewGroup.LayoutParams lp =
                        scroll.getLayoutParams();
                final int from = lp.height;
                if (from == target) {
                    // v773: 高度不用变也把钉位断言一次
                    // （收起时内容变矮的钳位可能已先动过）。
                    if (pinY >= 0
                            && scroll.getScrollY() != pinY) {
                        scroll.scrollTo(0, pinY);
                    }
                    return;
                }
                if (from <= 0) {
                    lp.height = target;
                    scroll.setLayoutParams(lp);
                    if (pinY >= 0
                            && scroll.getScrollY() != pinY) {
                        scroll.scrollTo(0, pinY);
                    }
                    return;
                }
                if (lightCapAnim != null) {
                    lightCapAnim.cancel();
                }
                final int to = target;
                lightCapAnim = android.animation.ValueAnimator
                        .ofInt(from, to);
                lightCapAnim.setDuration(180);
                lightCapAnim.addUpdateListener(
                        new android.animation.ValueAnimator
                                .AnimatorUpdateListener() {
                            @Override
                            public void onAnimationUpdate(
                                    android.animation.ValueAnimator a) {
                                if (lightPanelScroll != scroll) {
                                    a.cancel();
                                    return;
                                }
                                lp.height = (Integer) a
                                        .getAnimatedValue();
                                scroll.setLayoutParams(lp);
                                // v773: 每帧布局后把钉位断
                                // 言回去——撑/缩高途中的布
                                // 局钳位不许把内容带走。
                                if (pinY >= 0
                                        && scroll.getScrollY()
                                                != pinY) {
                                    scroll.scrollTo(0, pinY);
                                }
                            }
                        });
                lightCapAnim.addListener(
                        new android.animation
                                .AnimatorListenerAdapter() {
                            @Override
                            public void onAnimationEnd(
                                    android.animation.Animator a) {
                                // v773: 收尾再断言一次钉位，
                                // 保证动画落点处被长按行回到
                                // （并保持在）展开前的位置。
                                if (pinY >= 0
                                        && lightPanelScroll == scroll
                                        && scroll.getScrollY()
                                                != pinY) {
                                    scroll.scrollTo(0, pinY);
                                }
                            }
                        });
                lightCapAnim.start();
                FileLog.i("Light panel grow -> " + to);
            }
        });
    }

    /** v564: 面板行——图标（真实来源）+ 标题 + 摘要 + 时间。
     * 手势是试验田 v0.5/v0.7 的方向判定状态机：竖滑让列表
     * 滚动（拦截不生效时手动兜底）、横滑过阈值删除（收纳行
     * 进时光机、时光机行彻底删）、小位移抬手=点开、长按
     * 500ms 出胶囊同款菜单（仅收纳行）。只读（场景中）时
     * 全部手势不接。 */
    /** v568: 内容滚动是通用元素（wei 定）——同一个
     * scroll 开关、同款做法：ellipsize 恒设 MARQUEE，
     * 开关只切换 selected——选中时长内容滚动，不选时
     * 显示省略号。面板行与音乐卡的标题/正文都走这里。 */
    private void applyLightScroll(android.widget.TextView tv) {
        tv.setEllipsize(
                android.text.TextUtils.TruncateAt.MARQUEE);
        tv.setSelected(FeatureFlags.scroll);
    }

    // v572: 轻气泡黑 / 白双模式（wei 定）——白色模式的
    // 浮层一律白底 + 黑色描边、文字转深色系；黑色模式 =
    // 现行深色长相。以下色板助手供面板 / 药丸 / 音乐卡 /
    // 内嵌菜单共用。
    private boolean menuForLightPanel;
    static boolean lpWhite() {
        return FeatureFlags.lightPanelWhite;
    }
    private static int lpTitleC() {
        return lpWhite() ? Color.rgb(15, 23, 42)
                : Color.argb(224, 255, 255, 255);
    }
    private static int lpTextC() {
        return lpWhite() ? Color.rgb(71, 85, 105)
                : Color.argb(150, 255, 255, 255);
    }
    private static int lpFaintC() {
        return lpWhite() ? Color.rgb(100, 116, 139)
                : Color.argb(140, 255, 255, 255);
    }
    private static int lpAgoC() {
        return lpWhite() ? Color.rgb(148, 163, 184)
                : Color.argb(102, 255, 255, 255);
    }
    private static int lpLinkC() {
        return lpWhite() ? Color.rgb(37, 99, 235)
                : Color.rgb(147, 197, 253);
    }
    /** v572: 当前要建的是轻气泡内嵌菜单（白色模式）——
     * 菜单行/回复框据此换深字。经典全屏菜单永假。 */
    private boolean lpMenuLight() {
        return FeatureFlags.lightMode && lpWhite()
                && menuForLightPanel;
    }

    /** v595: 呼吸灯颜色翻动（XposedEntry 转发）——签身
     * 与光晕立即换成新色；放歌流转中不动它（停歌回落
     * 时按新色，见音乐出栈处的回落写色）。 */
    public void onLightDotColorChanged() {
        handler.post(new Runnable() {
            @Override
            public void run() {
                FileLog.i("Light dotColor applied -> "
                        + FeatureFlags.lightDotColor);
                if (lightMusicPlaying) {
                    return;
                }
                if (lightTabBg != null) {
                    lightTabBg.setColor(
                            FeatureFlags.lightDotColorInt());
                }
                applyLightGlowColors();
            }
        });
    }

    /** v572: 黑/白模式翻动（XposedEntry 转发）——小签拆掉
     * 按新皮重建，面板开着就关掉重开（整套颜色在构建时
     * 定死，重建最稳）。 */
    public void onLightPanelThemeChanged() {
        handler.post(new Runnable() {
            @Override
            public void run() {
                FileLog.i("Light theme -> "
                        + (lpWhite() ? "white" : "black"));
                boolean wasPanel = lightPanelAdded;
                if (lightPanelAdded) {
                    dismissLightPanel();
                }
                if (lightDotRoot != null && lightDotAdded) {
                    try {
                        wm.removeView(lightDotRoot);
                    } catch (Throwable ignored) {
                    }
                    lightDotAdded = false;
                    lightDotRoot = null;
                }
                refreshLightDot();
                if (wasPanel) {
                    showLightPanel();
                }
            }
        });
    }

    /** v670: 标签中文名（15 类，wei 定细化）。不在
     * 表内 = 不显示 chip。 */
    private static String lightTagLabel(String tag) {
        if (tag == null) {
            return null;
        }
        switch (tag) {
            case "suspect": return "疑似诈骗";
            case "important": return "重要";
            case "promo": return "促销";
            case "express": return "快递";
            case "travel": return "出行";
            case "bill": return "账单";
            case "social": return "社交";
            case "work": return "工作";
            case "life": return "生活";
            case "job": return "招聘";
            case "news": return "资讯";
            case "video": return "视频";
            case "game": return "游戏";
            case "health": return "健康";
            case "study": return "学习";
            default: return null;
        }
    }

    /** v670: 标签配色 {底, 字}——白卡浅底深字、黑卡
     * 深底浅字，与既有三色同体系。 */
    private static int[] lightTagColors(String tag,
            boolean white) {
        int lb, li, db, di;
        switch (tag == null ? "" : tag) {
            case "suspect":
                lb = 0xFEE2E2; li = 0xB91C1C;
                db = 0x451A1A; di = 0xFCA5A5; break;
            case "important":
                lb = 0xDBEAFE; li = 0x1D4ED8;
                db = 0x1E3A5F; di = 0x93C5FD; break;
            case "promo":
                lb = 0xF1F5F9; li = 0x64748B;
                db = 0x334155; di = 0xCBD5E1; break;
            case "express":
                lb = 0xFFEDD5; li = 0xC2410C;
                db = 0x431C0C; di = 0xFDBA74; break;
            case "travel":
                lb = 0xCFFAFE; li = 0x0E7490;
                db = 0x163D48; di = 0x67E8F9; break;
            case "bill":
                lb = 0xEDE9FE; li = 0x6D28D9;
                db = 0x2E1C52; di = 0xC4B5FD; break;
            case "social":
                lb = 0xDCFCE7; li = 0x15803D;
                db = 0x143522; di = 0x86EFAC; break;
            case "work":
                lb = 0xE0E7FF; li = 0x4338CA;
                db = 0x26235C; di = 0xA5B4FC; break;
            case "life":
                lb = 0xFCE7F3; li = 0xBE185D;
                db = 0x4A1830; di = 0xF9A8D4; break;
            case "job":
                lb = 0xFEF3C7; li = 0x92400E;
                db = 0x452A07; di = 0xFCD34D; break;
            case "news":
                lb = 0xE9DDD2; li = 0x784814;
                db = 0x39261A; di = 0xDEB887; break;
            case "video":
                lb = 0xFFE4E6; li = 0xBE123C;
                db = 0x4C1423; di = 0xFDA4AF; break;
            case "game":
                lb = 0xECFCCB; li = 0x4D7C0F;
                db = 0x283A0E; di = 0xBEF264; break;
            case "health":
                lb = 0xCCFBF1; li = 0x0F766E;
                db = 0x103630; di = 0x5EEAD4; break;
            case "study":
                lb = 0xE0F2FE; li = 0x0369A1;
                db = 0x0C304C; di = 0x7DD3FC; break;
            default:
                lb = 0xF1F5F9; li = 0x64748B;
                db = 0x334155; di = 0xCBD5E1; break;
        }
        return white ? new int[]{0xFF000000 | lb,
                0xFF000000 | li}
                : new int[]{0xFF000000 | db,
                        0xFF000000 | di};
    }

    private View buildLightRow(final NotifData d,
            final boolean recall) {
        final android.widget.LinearLayout row =
                new android.widget.LinearLayout(app);
        row.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(6), dp(7), dp(6), dp(7));
        row.setClickable(true);
        String dpkg = lightDisplayPkg(d);
        // v840: 面板行与时光机行共用本构造，打码一并
        // 在这里收口（高-8/中-38）——带码条目（时光
        // 机列表不过滤、删进时光机的验证码在此露码）
        // 打码时正文里的码换成圆点串；普通通知在
        // maskApps 开时正文整行隐藏，与经典侧同口径。
        final boolean rowMaskCode = d.code != null
                && PrivacyMask.shouldMask(app);
        final boolean rowMaskOrd = !rowMaskCode
                && PrivacyMask.shouldMaskOrdinary(app, d);
        android.widget.ImageView icon =
                new android.widget.ImageView(app);
        android.graphics.drawable.Drawable dr =
                lightAppIcon(dpkg, d);
        if (dr != null) {
            icon.setImageDrawable(dr);
        }
        android.widget.LinearLayout.LayoutParams icLp =
                new android.widget.LinearLayout.LayoutParams(
                        dp(28), dp(28));
        icon.setLayoutParams(icLp);
        row.addView(icon);
        android.widget.LinearLayout mid =
                new android.widget.LinearLayout(app);
        mid.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams midLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT, 1f);
        midLp.leftMargin = dp(8);
        mid.setLayoutParams(midLp);
        android.widget.TextView title =
                new android.widget.TextView(app);
        String label = lightAppLabel(dpkg, d);
        title.setText(d.title != null && !d.title.isEmpty()
                ? d.title : label);
        title.setTextSize(13);
        title.setTextColor(lpTitleC());
        title.setSingleLine(true);
        applyLightScroll(title);
        // 定宽 MATCH_PARENT，长标题才滚得起来（经典 v355
        // 教训：WRAP_CONTENT 量宽超父容器会被直接裁掉）。
        mid.addView(title, new android.widget.LinearLayout
                .LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT));
        if (d.text != null && !d.text.isEmpty()
                && !d.text.equals(d.title)) {
            android.widget.TextView text =
                    new android.widget.TextView(app);
            String rowText = d.text;
            if (rowMaskCode) {
                rowText = d.code != null
                        && rowText.contains(d.code)
                        ? rowText.replace(d.code,
                                lightCodeMasked(d.code))
                        : PrivacyMask.HIDDEN_TEXT;
            } else if (rowMaskOrd) {
                rowText = PrivacyMask.HIDDEN_TEXT;
            }
            text.setText(rowText);
            text.setTextSize(11.5f);
            text.setTextColor(lpTextC());
            text.setSingleLine(true);
            applyLightScroll(text);
            mid.addView(text, new android.widget.LinearLayout
                    .LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT));
        }
        row.addView(mid);
        // v750: 行右端改上下两行小栈（wei 定版：「标签
        // 后面的通知时间显示具体通知时间」「和标签上下
        // 行」）：上行标签 chip、下行具体时间（HH:mm，
        // 跨天带日期），不再用相对时间。时光机行共用
        // 本构造、不打标，栈里只有时间一行，样式一致。
        android.widget.LinearLayout tail =
                new android.widget.LinearLayout(app);
        tail.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams tailLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        tailLp.leftMargin = dp(6);
        tail.setLayoutParams(tailLp);
        boolean hasChip = false;
        // v600: AI 语义标签 chip（打标开且这条有标签
        // 时）——疑似诈骗红、重要蓝、促销灰。时光机行
        // 不打标（recall 直接跳过）。
        if (!recall && FeatureFlags.aiEnabled
                && FeatureFlags.aiTags && d.key != null) {
            String tag = lightAiTags.get(d.key);
            // v670: 标签细化到 15 类，名字/配色走
            // lightTagLabel/lightTagColors 一处。
            String tagLabel = lightTagLabel(tag);
            int tagBg = 0, tagInk = 0;
            if (tagLabel != null) {
                int[] tc = lightTagColors(tag, lpWhite());
                tagBg = tc[0];
                tagInk = tc[1];
            }
            if (tagLabel != null) {
                android.widget.TextView chip =
                        new android.widget.TextView(app);
                chip.setText(tagLabel);
                chip.setTextSize(10);
                chip.setTextColor(tagInk);
                chip.setPadding(dp(5), dp(1), dp(5), dp(1));
                GradientDrawable cg = new GradientDrawable();
                cg.setColor(tagBg);
                cg.setCornerRadius(dp(6));
                chip.setBackground(cg);
                android.widget.LinearLayout.LayoutParams clp =
                        new android.widget.LinearLayout
                                .LayoutParams(
                                        android.widget.LinearLayout
                                                .LayoutParams
                                                .WRAP_CONTENT,
                                        android.widget.LinearLayout
                                                .LayoutParams
                                                .WRAP_CONTENT);
                clp.gravity = Gravity.RIGHT;
                chip.setLayoutParams(clp);
                tail.addView(chip);
                hasChip = true;
            }
        }
        android.widget.TextView ago =
                new android.widget.TextView(app);
        ago.setText(lightClockText(d.postTime));
        ago.setTextSize(11);
        ago.setTextColor(lpAgoC());
        android.widget.LinearLayout.LayoutParams alp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        alp.gravity = Gravity.RIGHT;
        if (hasChip) {
            alp.topMargin = dp(2);
        }
        ago.setLayoutParams(alp);
        tail.addView(ago);
        row.addView(tail);
        if (lightPanelReadOnly) {
            return row;
        }
        final int[] state = new int[]{0}; // 0 none 1 horz 2 vert 3 vert-manual
        final float[] down = new float[2];
        final float[] last = new float[1];
        final boolean[] longFired = new boolean[]{false};
        final Runnable[] lpRunnable = new Runnable[1];
        lpRunnable[0] = new Runnable() {
            @Override
            public void run() {
                if (state[0] != 0 || recall
                        || !FeatureFlags.longPressMenu) {
                    return;
                }
                longFired[0] = true;
                FileLog.i("Light longmenu pkg=" + d.pkg);
                // v570: 菜单在面板里内嵌展开（wei 定），不走
                // 全屏浮层。
                toggleLightInlineMenu(row, d);
            }
        };
        row.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v,
                    android.view.MotionEvent e) {
                switch (e.getAction()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        down[0] = e.getRawX();
                        down[1] = e.getRawY();
                        last[0] = e.getRawY();
                        state[0] = 0;
                        longFired[0] = false;
                        if (!recall) {
                            handler.postDelayed(lpRunnable[0],
                                    500);
                        }
                        return false;
                    case android.view.MotionEvent.ACTION_MOVE: {
                        float dx = e.getRawX() - down[0];
                        float dy = e.getRawY() - down[1];
                        if (state[0] == 0) {
                            if (dx < -dp(10)
                                    && Math.abs(dx) > Math.abs(dy)) {
                                state[0] = 1;
                                handler.removeCallbacks(
                                        lpRunnable[0]);
                                v.getParent()
                                        .requestDisallowInterceptTouchEvent(
                                                true);
                            } else if (Math.abs(dy) > dp(10)
                                    && Math.abs(dy) >= Math.abs(dx)) {
                                state[0] = 2;
                                handler.removeCallbacks(
                                        lpRunnable[0]);
                            }
                        }
                        if (state[0] == 1) {
                            v.setTranslationX(Math.min(0, dx));
                        } else if (state[0] == 2
                                && Math.abs(dy) > dp(28)) {
                            // ScrollView 拦截没生效 → 手动兜底滚。
                            state[0] = 3;
                        } else if (state[0] == 3) {
                            android.widget.ScrollView sv =
                                    findLightScrollAncestor(v);
                            if (sv != null) {
                                sv.scrollBy(0,
                                        Math.round(last[0]
                                                - e.getRawY()));
                            }
                        }
                        last[0] = e.getRawY();
                        return state[0] == 1 || state[0] == 3;
                    }
                    case android.view.MotionEvent.ACTION_UP: {
                        handler.removeCallbacks(lpRunnable[0]);
                        float dx = e.getRawX() - down[0];
                        if (longFired[0]) {
                            longFired[0] = false;
                            return true;
                        }
                        if (state[0] == 1) {
                            if (dx < -dp(56)) {
                                if (recall) {
                                    lightRecallDrop(d);
                                } else {
                                    lightRemove(d);
                                    lightPushRecall(d);
                                    noteTodayHandled(1);
                                }
                            } else {
                                v.animate().translationX(0)
                                        .setDuration(150).start();
                            }
                            state[0] = 0;
                            return true;
                        }
                        if (state[0] == 0) {
                            if (recall) {
                                lightRecallOpen(d);
                            } else {
                                lightOpenItem(d);
                            }
                            return true;
                        }
                        state[0] = 0;
                        return true;
                    }
                    case android.view.MotionEvent.ACTION_CANCEL:
                        handler.removeCallbacks(lpRunnable[0]);
                        state[0] = 0;
                        if (v.getTranslationX() != 0) {
                            v.animate().translationX(0)
                                    .setDuration(120).start();
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        return row;
    }

    /** v810: 时光机里的已删信息卡行——样式跟随
     * 时光机通知行（buildLightRow）：左图标、中
     * 标题+小字、右时间。图标优先来源应用图标，
     * 没有就用种类色圆角方块 + 种类名首字。小字
     * 恒为「已删除的卡片 · 点按恢复」。手势同回
     * 看行：点按 = 恢复（restoreInfoTmCard）、
     * 左滑过线 = 真删（purgeInfoTmCard）；无长
     * 按菜单。场景只读时只展示、不挂手势。 */
    private View buildLightInfoTmRow(
            final InfoTmRec rec) {
        final InfoParse.Card ic = rec.card;
        final android.widget.LinearLayout row =
                new android.widget.LinearLayout(app);
        row.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(6), dp(7), dp(6), dp(7));
        row.setClickable(true);
        android.graphics.drawable.Drawable dr =
                ic.source != null
                        ? lightAppIcon(ic.source, null)
                        : null;
        if (dr != null) {
            android.widget.ImageView icon =
                    new android.widget.ImageView(app);
            icon.setImageDrawable(dr);
            icon.setLayoutParams(
                    new android.widget.LinearLayout
                            .LayoutParams(dp(28), dp(28)));
            row.addView(icon);
        } else {
            android.widget.TextView glyph =
                    new android.widget.TextView(app);
            String kn = infoKindName(ic.kind);
            glyph.setText(kn.substring(0, 1));
            glyph.setTextSize(13);
            glyph.setTextColor(Color.WHITE);
            glyph.setTypeface(
                    android.graphics.Typeface.DEFAULT_BOLD);
            glyph.setGravity(Gravity.CENTER);
            GradientDrawable gb = new GradientDrawable();
            gb.setColor(infoKindAccent(ic.kind));
            gb.setCornerRadius(dp(7));
            glyph.setBackground(gb);
            glyph.setLayoutParams(
                    new android.widget.LinearLayout
                            .LayoutParams(dp(28), dp(28)));
            row.addView(glyph);
        }
        android.widget.LinearLayout mid =
                new android.widget.LinearLayout(app);
        mid.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams midLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT, 1f);
        midLp.leftMargin = dp(8);
        mid.setLayoutParams(midLp);
        android.widget.TextView title =
                new android.widget.TextView(app);
        title.setText(ic.title != null && !ic.title.isEmpty()
                ? ic.title : infoKindName(ic.kind));
        title.setTextSize(13);
        title.setTextColor(lpTitleC());
        title.setSingleLine(true);
        applyLightScroll(title);
        mid.addView(title, new android.widget.LinearLayout
                .LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT));
        android.widget.TextView hint =
                new android.widget.TextView(app);
        hint.setText("已删除的卡片 · 点按恢复");
        hint.setTextSize(11.5f);
        hint.setTextColor(lpTextC());
        hint.setSingleLine(true);
        mid.addView(hint, new android.widget.LinearLayout
                .LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT));
        row.addView(mid);
        android.widget.TextView ago =
                new android.widget.TextView(app);
        ago.setText(lightClockText(rec.deletedAt));
        ago.setTextSize(11);
        ago.setTextColor(lpAgoC());
        android.widget.LinearLayout.LayoutParams alp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        alp.leftMargin = dp(6);
        alp.gravity = Gravity.RIGHT;
        ago.setLayoutParams(alp);
        row.addView(ago);
        if (lightPanelReadOnly) {
            return row;
        }
        final int[] state = new int[]{0}; // 0 none 1 horz 2 vert 3 vert-manual
        final float[] down = new float[2];
        final float[] last = new float[1];
        row.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v,
                    android.view.MotionEvent e) {
                switch (e.getAction()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        down[0] = e.getRawX();
                        down[1] = e.getRawY();
                        last[0] = e.getRawY();
                        state[0] = 0;
                        return false;
                    case android.view.MotionEvent.ACTION_MOVE: {
                        float dx = e.getRawX() - down[0];
                        float dy = e.getRawY() - down[1];
                        if (state[0] == 0) {
                            if (dx < -dp(10)
                                    && Math.abs(dx) > Math.abs(dy)) {
                                state[0] = 1;
                                v.getParent()
                                        .requestDisallowInterceptTouchEvent(
                                                true);
                            } else if (Math.abs(dy) > dp(10)
                                    && Math.abs(dy) >= Math.abs(dx)) {
                                state[0] = 2;
                            }
                        }
                        if (state[0] == 1) {
                            v.setTranslationX(Math.min(0, dx));
                        } else if (state[0] == 2
                                && Math.abs(dy) > dp(28)) {
                            state[0] = 3;
                        } else if (state[0] == 3) {
                            android.widget.ScrollView sv =
                                    findLightScrollAncestor(v);
                            if (sv != null) {
                                sv.scrollBy(0,
                                        Math.round(last[0]
                                                - e.getRawY()));
                            }
                        }
                        last[0] = e.getRawY();
                        return state[0] == 1 || state[0] == 3;
                    }
                    case android.view.MotionEvent.ACTION_UP: {
                        float dx = e.getRawX() - down[0];
                        if (state[0] == 1) {
                            if (dx < -dp(56)) {
                                purgeInfoTmCard(rec);
                            } else {
                                v.animate().translationX(0)
                                        .setDuration(150).start();
                            }
                            state[0] = 0;
                            return true;
                        }
                        if (state[0] == 0) {
                            restoreInfoTmCard(rec);
                            return true;
                        }
                        state[0] = 0;
                        return true;
                    }
                    case android.view.MotionEvent.ACTION_CANCEL:
                        state[0] = 0;
                        if (v.getTranslationX() != 0) {
                            v.animate().translationX(0)
                                    .setDuration(120).start();
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        return row;
    }

    /** v810: 时光机卡片行的种类色（与卡面
     * buildLightInfoCard 的 accent 同族）。 */
    private static int infoKindAccent(String kind) {
        if ("train".equals(kind)) {
            return Color.rgb(29, 78, 216);
        }
        if ("flight".equals(kind)) {
            return Color.rgb(37, 99, 235);
        }
        if ("courier".equals(kind)) {
            return Color.rgb(22, 163, 74);
        }
        if ("bill".equals(kind)) {
            return Color.rgb(194, 65, 12);
        }
        if ("movie".equals(kind)) {
            return Color.rgb(190, 24, 93);
        }
        if ("show".equals(kind)) {
            return Color.rgb(124, 58, 237);
        }
        if ("bus".equals(kind)) {
            return Color.rgb(8, 145, 178);
        }
        if ("ticket".equals(kind)) {
            return Color.rgb(202, 138, 4);
        }
        return Color.rgb(100, 116, 139);
    }

    private android.widget.ScrollView findLightScrollAncestor(
            View v) {
        android.view.ViewParent p = v.getParent();
        while (p instanceof View) {
            if (p instanceof android.widget.ScrollView) {
                return (android.widget.ScrollView) p;
            }
            p = ((View) p).getParent();
        }
        return null;
    }

    /** v564: 面板音乐卡（预览 A 完整卡）：封面 + 歌名/歌手
     * + 歌词行 + 进度 + 上一首/播放暂停/下一首。数据来自
     * 轻气泡自有音乐状态（通知本体 + 会话广播喂），控制走
     * 经典 sendMusicControl 同一条广播通道。 */
    /** v565: 封面主色（12×12 缩略后取鲜艳像素均值），给
     * 音乐卡按钮底色微微染色；同一张封面只算一次。 */
    private int lightArtTint(android.graphics.Bitmap bmp) {
        if (bmp == null) {
            return 0;
        }
        if (bmp == lightMusicTintSrc) {
            return lightMusicTint;
        }
        lightMusicTintSrc = bmp;
        lightMusicTint = 0;
        try {
            android.graphics.Bitmap small =
                    android.graphics.Bitmap.createScaledBitmap(
                            bmp, 12, 12, true);
            long r = 0, g = 0, b = 0, n = 0;
            for (int y = 0; y < small.getHeight(); y++) {
                for (int x = 0; x < small.getWidth(); x++) {
                    int px = small.getPixel(x, y);
                    if (Color.alpha(px) < 128) {
                        continue;
                    }
                    int pr = Color.red(px), pg = Color.green(px),
                            pb = Color.blue(px);
                    int mx = Math.max(pr, Math.max(pg, pb));
                    int mn = Math.min(pr, Math.min(pg, pb));
                    if (mx - mn < 24) {
                        continue;
                    }
                    r += pr;
                    g += pg;
                    b += pb;
                    n++;
                }
            }
            if (n > 0) {
                lightMusicTint = Color.rgb(
                        (int) (r / n), (int) (g / n),
                        (int) (b / n));
            }
        } catch (Throwable ignored) {
        }
        return lightMusicTint;
    }

    /** v565: 轻气泡音乐卡的自绘按钮（wei 点名重做：
     * v564 的 emoji 字形三键风格不统一，暂停键被系统渲染
     * 成蓝灰瓦片）。五种键共用一套自绘字形（双三角/三角/
     * 竖线/爱心/「词」），中间播放键靠尺寸分主次。
     * v567: 按 wei「不要这个蒙版玻璃」「按钮就单单是
     * 按钮」，v565 的毛玻璃圆底 + 描边环已去掉，只剩
     * 字形；按下只有 0.9 缩放；收藏空心/实心、歌词跟随
     * 开/关（变蓝）都在本类按状态重绘。 */
    private final class LightMusicBtn extends View {
        static final int PREV = 0;
        static final int TOGGLE = 1;
        static final int NEXT = 2;
        static final int FAV = 3;
        static final int LYRIC = 4;

        final int kind;
        boolean playing;
        boolean favorite;
        boolean active;
        boolean down;
        int tint;
        private final android.graphics.Paint fillPaint =
                new android.graphics.Paint(
                        android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint ringPaint =
                new android.graphics.Paint(
                        android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint glyphPaint =
                new android.graphics.Paint(
                        android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint glyphStroke =
                new android.graphics.Paint(
                        android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint textPaint =
                new android.graphics.Paint(
                        android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path path =
                new android.graphics.Path();

        LightMusicBtn(int kind) {
            super(app);
            this.kind = kind;
            setClickable(true);
            ringPaint.setStyle(
                    android.graphics.Paint.Style.STROKE);
            glyphPaint.setStyle(
                    android.graphics.Paint.Style.FILL);
            // v572: 白色模式下按钮字形转深色（爱心粉、词键
            // 蓝是字形自身色，在 onDraw 里另行指定，不受
            // 这里的基础色影响）。
            int glyphBase = lpWhite()
                    ? Color.rgb(15, 23, 42) : Color.WHITE;
            glyphPaint.setColor(glyphBase);
            glyphStroke.setStyle(
                    android.graphics.Paint.Style.STROKE);
            glyphStroke.setColor(glyphBase);
            glyphStroke.setStrokeCap(
                    android.graphics.Paint.Cap.ROUND);
            glyphStroke.setStrokeJoin(
                    android.graphics.Paint.Join.ROUND);
            textPaint.setColor(glyphBase);
            textPaint.setTextAlign(
                    android.graphics.Paint.Align.CENTER);
            textPaint.setTypeface(
                    android.graphics.Typeface.DEFAULT_BOLD);
        }

        void setPlaying(boolean p) {
            if (playing != p) {
                playing = p;
                invalidate();
            }
        }

        void setFavorite(boolean f) {
            if (favorite != f) {
                favorite = f;
                invalidate();
            }
        }

        void setActive(boolean a) {
            if (active != a) {
                active = a;
                invalidate();
            }
        }

        void setTint(int t) {
            if (tint != t) {
                tint = t;
                invalidate();
            }
        }

        @Override
        public boolean onTouchEvent(
                android.view.MotionEvent e) {
            switch (e.getAction()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    down = true;
                    setScaleX(0.9f);
                    setScaleY(0.9f);
                    invalidate();
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                    boolean inside = down
                            && e.getX() >= 0 && e.getY() >= 0
                            && e.getX() <= getWidth()
                            && e.getY() <= getHeight();
                    down = false;
                    setScaleX(1f);
                    setScaleY(1f);
                    invalidate();
                    if (inside) {
                        performClick();
                    }
                    return true;
                case android.view.MotionEvent.ACTION_CANCEL:
                    down = false;
                    setScaleX(1f);
                    setScaleY(1f);
                    invalidate();
                    return true;
                default:
                    return super.onTouchEvent(e);
            }
        }

        @Override
        public boolean performClick() {
            super.performClick();
            return true;
        }

        @Override
        protected void onDraw(android.graphics.Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            float cx = w / 2f, cy = h / 2f;
            // v567: 不要毛玻璃圆底（wei：「不要这个蒙版
            // 玻璃」「按钮就单单是按钮」）——圆盘填充和描边
            // 环都去掉，只画字形本身；按下反馈只剩 onTouch
            // 的 0.9 缩放。收藏爱心粉/描边、词键开启变蓝
            // 都是字形自身的颜色，保留。
            // 字形走 24 网格坐标（同 Material 图标的视口），
            // 居中缩放绘制。
            float u = Math.min(w, h) / 24f;
            c.save();
            c.translate(cx - 12f * u, cy - 12f * u);
            c.scale(u, u);
            // v580: 字形填充色按模式走——原先这里写死白色，
            // 白色模式下上一首/下一首/暂停全成白字白卡看
            // 不见（wei 逮住）；构造器里按模式定的基础色
            // 也被这行覆盖了。白色模式用墨色，黑色模式白。
            glyphPaint.setColor(lpWhite()
                    ? Color.rgb(15, 23, 42) : Color.WHITE);
            path.reset();
            switch (kind) {
                case PREV:
                    tri(18.5f, 6.8f, 12.8f, 12f, 18.5f, 17.2f);
                    tri(12.8f, 6.8f, 7.2f, 12f, 12.8f, 17.2f);
                    path.addRect(new android.graphics.RectF(
                            4.6f, 6.8f, 6.4f, 17.2f),
                            android.graphics.Path.Direction.CW);
                    c.drawPath(path, glyphPaint);
                    break;
                case NEXT:
                    tri(5.5f, 6.8f, 11.2f, 12f, 5.5f, 17.2f);
                    tri(11.2f, 6.8f, 16.8f, 12f, 11.2f, 17.2f);
                    path.addRect(new android.graphics.RectF(
                            17.6f, 6.8f, 19.4f, 17.2f),
                            android.graphics.Path.Direction.CW);
                    c.drawPath(path, glyphPaint);
                    break;
                case TOGGLE:
                    if (playing) {
                        path.addRoundRect(
                                new android.graphics.RectF(
                                        7.4f, 6.6f, 10.6f, 17.4f),
                                1.4f, 1.4f,
                                android.graphics.Path.Direction.CW);
                        path.addRoundRect(
                                new android.graphics.RectF(
                                        13.4f, 6.6f, 16.6f, 17.4f),
                                1.4f, 1.4f,
                                android.graphics.Path.Direction.CW);
                        c.drawPath(path, glyphPaint);
                    } else {
                        tri(9.2f, 6.6f, 9.2f, 17.4f, 17.8f, 12f);
                        c.drawPath(path, glyphPaint);
                        glyphStroke.setStrokeWidth(1.1f);
                        c.drawPath(path, glyphStroke);
                    }
                    break;
                case FAV:
                    path.moveTo(12f, 20.6f);
                    path.cubicTo(4.2f, 14.6f, 2.6f, 11.2f,
                            2.6f, 8.4f);
                    path.cubicTo(2.6f, 5.7f, 4.7f, 3.9f,
                            7.1f, 3.9f);
                    path.cubicTo(9.1f, 3.9f, 11f, 5.1f,
                            12f, 7.1f);
                    path.cubicTo(13f, 5.1f, 14.9f, 3.9f,
                            16.9f, 3.9f);
                    path.cubicTo(19.3f, 3.9f, 21.4f, 5.7f,
                            21.4f, 8.4f);
                    path.cubicTo(21.4f, 11.2f, 19.8f, 14.6f,
                            12f, 20.6f);
                    path.close();
                    // v576: 爱心比其他字形小一圈（wei：收藏
                    // 图标再小一点）——它的路径在 24 网格里
                    // 几乎占满（高约 16.7），上一首/暂停等只
                    // 有约 10.8，绕中心缩到 0.78 才齐平。
                    c.save();
                    c.translate(12f, 12f);
                    c.scale(0.78f, 0.78f);
                    c.translate(-12f, -12f);
                    if (favorite) {
                        glyphPaint.setColor(
                                Color.rgb(255, 64, 129));
                        c.drawPath(path, glyphPaint);
                    } else {
                        glyphStroke.setStrokeWidth(1.6f);
                        c.drawPath(path, glyphStroke);
                    }
                    c.restore();
                    break;
                case LYRIC:
                    // v580: 同上——白色模式下未激活的「词」原
                    // 先写死白色看不见，激活的浅蓝也太淡；
                    // 白色模式未激活用墨色、激活用深蓝。
                    textPaint.setColor(active
                            ? (lpWhite()
                                    ? Color.rgb(37, 99, 235)
                                    : Color.rgb(147, 197, 253))
                            : (lpWhite()
                                    ? Color.rgb(15, 23, 42)
                                    : Color.WHITE));
                    textPaint.setTextSize(11f);
                    android.graphics.Paint.FontMetrics fm =
                            textPaint.getFontMetrics();
                    float ty = 12f - (fm.ascent + fm.descent)
                            / 2f;
                    c.drawText("词", 12f, ty, textPaint);
                    break;
                default:
                    break;
            }
            c.restore();
        }

        private void tri(float x1, float y1, float x2,
                float y2, float x3, float y3) {
            path.moveTo(x1, y1);
            path.lineTo(x2, y2);
            path.lineTo(x3, y3);
            path.close();
        }
    }

    private View buildLightMusicCard() {
        android.widget.LinearLayout card =
                new android.widget.LinearLayout(app);
        card.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        // v572: 白色模式下音乐卡换浅底细线。
        if (lpWhite()) {
            bg.setColor(
                    Color.argb(245, 248, 250, 252));
            bg.setStroke(dp(1), Color.rgb(226, 232, 240));
        } else {
            bg.setColor(
                    Color.argb(242, 30, 36, 52));
        }
        bg.setCornerRadius(dp(14));
        card.setBackground(bg);
        card.setPadding(dp(10), dp(10), dp(10), dp(8));
        android.widget.LinearLayout.LayoutParams cardLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        cardLp.bottomMargin = dp(8);
        card.setLayoutParams(cardLp);
        android.widget.LinearLayout top =
                new android.widget.LinearLayout(app);
        top.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.ImageView art =
                new android.widget.ImageView(app);
        android.graphics.Bitmap artBmp = lightMusicArt != null
                ? lightMusicArt
                : (lightMusicData != null
                        ? lightMusicData.largeIcon : null);
        if (artBmp != null) {
            art.setImageBitmap(artBmp);
            art.setScaleType(
                    android.widget.ImageView.ScaleType
                            .CENTER_CROP);
        } else {
            android.graphics.drawable.Drawable dr =
                    lightMusicData != null
                            ? lightAppIcon(lightMusicData.pkg,
                                    lightMusicData)
                            : null;
            if (dr != null) {
                art.setImageDrawable(dr);
            }
        }
        android.widget.LinearLayout.LayoutParams artLp =
                new android.widget.LinearLayout.LayoutParams(
                        dp(44), dp(44));
        art.setLayoutParams(artLp);
        top.addView(art);
        android.widget.LinearLayout mid =
                new android.widget.LinearLayout(app);
        mid.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams midLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT, 1f);
        midLp.leftMargin = dp(10);
        mid.setLayoutParams(midLp);
        android.widget.TextView title =
                new android.widget.TextView(app);
        title.setText(lightMusicTitle != null
                ? lightMusicTitle : "");
        title.setTextSize(13.5f);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setTextColor(lpWhite()
                ? Color.rgb(15, 23, 42) : Color.WHITE);
        title.setSingleLine(true);
        applyLightScroll(title);
        mid.addView(title, new android.widget.LinearLayout
                .LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT));
        android.widget.TextView artist =
                new android.widget.TextView(app);
        artist.setText(lightMusicArtist != null
                ? lightMusicArtist : "");
        artist.setTextSize(11.5f);
        artist.setTextColor(lpTextC());
        artist.setSingleLine(true);
        applyLightScroll(artist);
        mid.addView(artist, new android.widget.LinearLayout
                .LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT));
        lightMusicLyricView = new android.widget.TextView(app);
        lightMusicLyricView.setText(lightMusicLyric != null
                ? lightMusicLyric : "");
        lightMusicLyricView.setTextSize(11.5f);
        lightMusicLyricView.setTextColor(lpWhite()
                ? Color.rgb(71, 85, 105)
                : Color.argb(200, 255, 255, 255));
        lightMusicLyricView.setSingleLine(true);
        // v568: 歌词行同经典钉住胶囊的歌词口径——恒滚动
        // （不跟 scroll 开关，那个开关管的是标题/正文）。
        lightMusicLyricView.setEllipsize(
                android.text.TextUtils.TruncateAt.MARQUEE);
        lightMusicLyricView.setMarqueeRepeatLimit(-1);
        lightMusicLyricView.setSelected(true);
        lightMusicLyricView.setVisibility(
                lightMusicLyric != null
                        && !lightMusicLyric.isEmpty()
                        ? View.VISIBLE : View.GONE);
        mid.addView(lightMusicLyricView);
        top.addView(mid);
        // v565: 右上角不再写「音乐 · 置顶」——卡片自己
        // 置顶就够了（wei 点名去掉）。
        card.addView(top);
        // 进度行（有真实时长才显示，不编造）。
        if (lightMusicDurMs > 0) {
            android.widget.LinearLayout prog =
                    new android.widget.LinearLayout(app);
            prog.setOrientation(
                    android.widget.LinearLayout.HORIZONTAL);
            prog.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.LinearLayout.LayoutParams progLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams
                                    .MATCH_PARENT,
                            android.widget.LinearLayout.LayoutParams
                                    .WRAP_CONTENT);
            progLp.topMargin = dp(6);
            prog.setLayoutParams(progLp);
            lightMusicBar = new android.widget.ProgressBar(app,
                    null,
                    android.R.attr.progressBarStyleHorizontal);
            lightMusicBar.setMax((int) Math.min(
                    lightMusicDurMs, Integer.MAX_VALUE));
            lightMusicBar.setProgress((int) Math.min(
                    Math.max(lightMusicPosMs, 0),
                    Integer.MAX_VALUE));
            android.widget.LinearLayout.LayoutParams barLp =
                    new android.widget.LinearLayout.LayoutParams(
                            0, android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            1f);
            lightMusicBar.setLayoutParams(barLp);
            prog.addView(lightMusicBar);
            lightMusicTime = new android.widget.TextView(app);
            lightMusicTime.setTextSize(10.5f);
            lightMusicTime.setTextColor(lpTextC());
            android.widget.LinearLayout.LayoutParams timeLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams
                                    .WRAP_CONTENT,
                            android.widget.LinearLayout.LayoutParams
                                    .WRAP_CONTENT);
            timeLp.leftMargin = dp(8);
            lightMusicTime.setLayoutParams(timeLp);
            prog.addView(lightMusicTime);
            card.addView(prog);
        }
        // 控制行（v565 重做、v567 去毛玻璃圆底）：纯字形
        // 键一排——收藏
        // 在左头、词在右头（同系统音乐卡的摆法），中间
        // 上一首/播放暂停/下一首，播放键大一圈。v566:
        // 面板加宽到 292dp、侧键 40dp / 播放键 52dp /
        // 间距 8dp——v565 的 256dp 固定宽塞不进 224dp
        // 卡内宽，下一首被裁一半、词键整个出界（wei
        // 截图指出），这版五键完整不裁。
        android.widget.LinearLayout ctrls =
                new android.widget.LinearLayout(app);
        ctrls.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        ctrls.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams ctrLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        ctrLp.topMargin = dp(4);
        ctrls.setLayoutParams(ctrLp);
        final int tint = lightArtTint(artBmp);
        lightMusicFavBtn = buildLightMusicBtn(
                LightMusicBtn.FAV, tint, dp(40));
        lightMusicFavBtn.setFavorite(lightMusicFavorite);
        lightMusicFavBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        onLightMusicFavTap();
                    }
                });
        ctrls.addView(lightMusicFavBtn);
        ctrls.addView(lightCtrlSpacer());
        LightMusicBtn prevBtn = buildLightMusicBtn(
                LightMusicBtn.PREV, tint, dp(40));
        prevBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        FileLog.i("Light music action prev");
                        sendMusicControl("prev", -1);
                    }
                });
        ctrls.addView(prevBtn);
        lightMusicPlayBtn = buildLightMusicBtn(
                LightMusicBtn.TOGGLE, tint, dp(52));
        android.widget.LinearLayout.LayoutParams playLp =
                (android.widget.LinearLayout.LayoutParams)
                        lightMusicPlayBtn.getLayoutParams();
        playLp.leftMargin = dp(8);
        playLp.rightMargin = dp(8);
        lightMusicPlayBtn.setLayoutParams(playLp);
        lightMusicPlayBtn.setPlaying(lightMusicPlaying);
        lightMusicPlayBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        FileLog.i("Light music action toggle");
                        sendMusicControl("toggle", -1);
                    }
                });
        ctrls.addView(lightMusicPlayBtn);
        LightMusicBtn nextBtn = buildLightMusicBtn(
                LightMusicBtn.NEXT, tint, dp(40));
        nextBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        FileLog.i("Light music action next");
                        sendMusicControl("next", -1);
                    }
                });
        ctrls.addView(nextBtn);
        ctrls.addView(lightCtrlSpacer());
        lightMusicLyricBtn = buildLightMusicBtn(
                LightMusicBtn.LYRIC, tint, dp(40));
        lightMusicLyricBtn.setActive(lightLyricFollow);
        lightMusicLyricBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        onLightLyricToggle();
                    }
                });
        ctrls.addView(lightMusicLyricBtn);
        card.addView(ctrls);
        updateLightMusicProgressViews();
        return card;
    }

    private LightMusicBtn buildLightMusicBtn(int kind,
            int tint, int sizeDp) {
        LightMusicBtn b = new LightMusicBtn(kind);
        b.setTint(tint);
        b.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        sizeDp, sizeDp));
        return b;
    }

    private View lightCtrlSpacer() {
        View s = new View(app);
        s.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        0, 1, 1f));
        return s;
    }

    /** v565: 收藏键——走经典音乐卡同款的会话通道
     * （sendMusicControl 的 favorite 命令，NS 侧用
     * setRating 真收藏）；本地先翻转爱心兜底，会话进度
     * tick 带回真值时再对齐。会话没暴露收藏状态
     * （hasFavorite=false）时打 noAction 日志，方便定位
     * 是哪个播放器不支持。 */
    private void onLightMusicFavTap() {
        FileLog.i("Light music fav tap hasFav="
                + lightMusicHasFavorite);
        lightMusicFavorite = !lightMusicFavorite;
        if (lightMusicFavBtn != null) {
            lightMusicFavBtn.setFavorite(lightMusicFavorite);
        }
        sendMusicControl("favorite", -1);
        if (!lightMusicHasFavorite) {
            FileLog.i("Light music fav noAction");
        }
    }

    /** v565: 「词」键——开/关歌词跟随显示。开后每行新
     * 歌词按到达药丸同款在边缘亮一次（flashLightLyricPill，
     * 数据走现有 ACTION_LYRIC 通道）；关即停。 */
    /** v566: 轻气泡歌词跟随自带监听开关——直接命令 NS
     * 的歌词监听（ACTION_LYRIC_LISTEN），不再借经典路径
     * syncLyricListen 的状态：它只认经典胶囊钉住/开卡，
     * 轻气泡下没人保活，v565 实测播放到一半监听掉了、
     * 歌词就再也不亮。开时顺带把 NS 的 musicKey 对齐
     * 到当前音乐 key（播放器重发通知换 key 也不怕）。 */
    private void sendLightLyricListen(boolean on, String key) {
        if (app == null) {
            return;
        }
        if (on && key == null) {
            return;
        }
        android.content.Intent intent = new android.content.Intent(
                NotificationService.ACTION_LYRIC_LISTEN);
        if (key != null) {
            intent.putExtra("key", key);
        }
        intent.putExtra("listen", on);
        try {
            app.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
        FileLog.i("Light lyric listen -> " + on);
    }

    private void onLightLyricToggle() {
        lightLyricFollow = !lightLyricFollow;
        FileLog.i(lightLyricFollow ? "Light lyric on"
                : "Light lyric off");
        sendLightLyricListen(lightLyricFollow,
                lightMusicData != null
                        ? lightMusicData.key : null);
        if (!lightLyricFollow) {
            // v569: 词关了，歌词下面的副药丸一并收。
            lightSubEndRunnable.run();
            // v713: 主药丸正显示歌词时立即收掉（wei
            // 定：音乐卡片关歌词马上清理歌词气泡，不
            // 等它自己闪完）；到达/摘要/提醒/早报占着
            // 药丸时不动它们。
            if (lightPill != null
                    && lightPill.getVisibility()
                            == View.VISIBLE
                    && lightPulsing
                    && lightFlashKey == null
                    && !lightAiPillShowing
                    && !lightNudgeShowing
                    && !lightMorningPillShowing) {
                handler.removeCallbacks(
                        lightPulseEndRunnable);
                lightPulseEndRunnable.run();
            }
            // v611: 词关了——挂着的 AI 摘要可以闪了。
            maybeFlashLightSummary();
        }
        if (lightMusicLyricBtn != null) {
            lightMusicLyricBtn.setActive(lightLyricFollow);
        }
        if (lightLyricFollow && lightMusicLyric != null
                && !lightMusicLyric.isEmpty()) {
            flashLightLyricPill(lightMusicLyric);
        }
    }

    /** v565: 歌词行到达展示——复用小签药丸：展开成
     * 「音乐图标 + 当前歌词行」，跟着呼吸闪约 3.5 个周期
     * 后落回小点；新行直接换内容并重置计时（同到达药丸
     * 「永远只显示最新」的口径）。 */
    private void flashLightLyricPill(String line) {
        if (line == null || line.isEmpty()) {
            return;
        }
        // v577: 通知正在主药丸上闪时歌词不抢——等它闪完
        // 收纳，收尾逻辑会把当前歌词行再亮出来。
        if (lightFlashKey != null) {
            return;
        }
        if (!lightDotAdded) {
            refreshLightDot();
        }
        if (lightPill == null || lightDotTab == null
                || !lightDotAdded) {
            return;
        }
        android.graphics.drawable.Drawable icon =
                lightMusicData != null
                        ? lightAppIcon(
                                lightDisplayPkg(lightMusicData),
                                lightMusicData)
                        : null;
        if (icon != null) {
            lightPillIcon.setImageDrawable(icon);
            lightPillIcon.setVisibility(View.VISIBLE);
        } else {
            lightPillIcon.setVisibility(View.GONE);
        }
        setLightPillLyricMode(true);
        lightPillLabel.setText(line);
        lightPill.setVisibility(View.VISIBLE);
        applyLightDotPos();
        // v679: 呼吸灯不消失（wei 定：胶囊类通知出来时灯留着，不再藏签）。
        updateLightBadge();
        lightPulsing = true;
        handler.removeCallbacks(lightPulseEndRunnable);
        handler.postDelayed(lightPulseEndRunnable, 11200);
        armLightPillWatchdog();
        FileLog.i("Light lyric line " + line);
    }

    /** v631: 消息类应用名单（能认出发送者的）。 */
    private static boolean isLightMsgApp(String pkg) {
        if (pkg == null) {
            return false;
        }
        switch (pkg) {
            case "com.tencent.mm":
            case "com.tencent.mobileqq":
            case "com.tencent.tim":
            case "com.tencent.wework":
            case "com.alibaba.android.rimet":
            case "org.telegram.messenger":
            case "com.whatsapp":
            case "com.android.mms":
            case "com.google.android.apps.messaging":
                return true;
            default:
                return false;
        }
    }

    /** v631: 拆发送者与内容——群聊时标题是群名、正文
     * 前缀「名字：」是发言人，拼成「群名 · 名字」。 */
    private static String[] msgSenderParts(NotifData d) {
        String title = d.title == null
                ? "" : d.title.trim();
        String text = d.text == null ? "" : d.text;
        String sender = title;
        String content = text;
        int idx = -1;
        int sepLen = 1;
        int c1 = text.indexOf('：');
        if (c1 > 0 && c1 <= 12) {
            idx = c1;
            sepLen = 1;
        }
        int c2 = text.indexOf(": ");
        if (c2 > 0 && c2 <= 12 && (idx < 0 || c2 < idx)) {
            idx = c2;
            sepLen = 2;
        }
        if (idx > 0) {
            String maybe = text.substring(0, idx).trim();
            if (!maybe.isEmpty() && !maybe.equals(title)) {
                sender = title + " · " + maybe;
                content = text.substring(idx + sepLen)
                        .trim();
            }
        }
        return new String[]{sender, content};
    }

    /** v631: 消息提醒药丸——形象打头，只报谁（带内容
     * 开关开了且未打码才带一句内容）。占位与收尾走
     * 到达闪同一套（lightFlashKey / 脉冲收尾）。 */
    private void flashLightMsgRemind(NotifData d) {
        if (!lightDotAdded) {
            refreshLightDot();
        }
        if (lightPill == null || lightDotTab == null) {
            return;
        }
        String[] parts = msgSenderParts(d);
        String label;
        if (FeatureFlags.msgRemindContent
                && !PrivacyMask.shouldMask(app)
                && parts[1] != null
                && !parts[1].isEmpty()) {
            String c = parts[1].length() > 18
                    ? parts[1].substring(0, 18) + "…"
                    : parts[1];
            label = parts[0] + "：" + c;
        } else {
            label = parts[0] + " 给你发消息了";
        }
        refreshLightPersona();
        if (lightPersonaBmp != null) {
            lightPillIcon.setImageBitmap(lightPersonaBmp);
            lightPillIcon.setVisibility(View.VISIBLE);
        } else {
            String dpkg = lightDisplayPkg(d);
            android.graphics.drawable.Drawable icon =
                    lightAppIcon(dpkg, d);
            if (icon != null) {
                lightPillIcon.setImageDrawable(icon);
                lightPillIcon.setVisibility(View.VISIBLE);
            } else {
                lightPillIcon.setVisibility(View.GONE);
            }
        }
        setLightPillLyricMode(true);
        lightPillLabel.setText(label);
        lightPill.setVisibility(View.VISIBLE);
        applyLightDotPos();
        // v679: 呼吸灯不消失（wei 定：胶囊类通知出来时灯留着，不再藏签）。
        updateLightBadge();
        lightPulsing = true;
        lightFlashKey = d.key;
        handler.removeCallbacks(lightPulseEndRunnable);
        handler.postDelayed(lightPulseEndRunnable, 11200);
        armLightPillWatchdog();
        FileLog.i("Light msg remind pkg=" + d.pkg);
    }

    /** v659: 到达闪（含消息提醒闪）收尾——清钥匙、
     * 撤收尾回调、药丸藏回、小签恢复、角标刷新。
     * 歌词闪不设 lightFlashKey，不受影响。 */
    private void stopLightArrivalFlash() {
        if (lightFlashKey == null) {
            return;
        }
        lightFlashKey = null;
        handler.removeCallbacks(lightPulseEndRunnable);
        lightPulsing = false;
        if (lightPill != null) {
            lightPill.setVisibility(View.GONE);
        }
        if (lightDotTab != null && !lightSubShowing) {
            lightDotTab.setVisibility(View.VISIBLE);
        }
        // v795: 药丸收了，窗口高跟着收回签高。
        applyLightDotPos();
        updateLightBadge();
    }

    /** v631: 早报送达（XposedEntry 转发）——存卡 + 排
     * 队闪（优先级最低，空了才上）。 */
    public void onMorningReport(String line, String body,
            String dateStr, String city, String digestHead,
            String digestText, String digestChips,
            String weeklyHead, String weeklyText,
            String digestStats, String weeklyStats) {
        if (body == null || body.isEmpty()) {
            return;
        }
        // v635: AI 富化版可能迟到——同一天的早报已经
        // 看过就别再拿迟到的版本把它顶出来。
        // v767: 守卫例外——迟到报告带着当前没有的新
        // 段（周总结/昨日回顾）时放行合并，否则新段
        // 被静默吞掉（wei 实测：先点昨日回顾样本看
        // 过，再点周总结样本，报告同 dateStr 被守卫
        // 丢弃、周总结页永远不出现，日志里连第二条
        // report 都没有）。真实周一流程里规则版与
        // AI 富化版同源同段，不会触发此例外，原口
        // 径不变。
        if (lightMorningSeen && dateStr != null
                && dateStr.equals(lightMorningDate)) {
            boolean newSeg = (weeklyText != null
                    && !weeklyText.isEmpty()
                    && (lightMorningWeekly == null
                            || lightMorningWeekly
                                    .isEmpty()))
                    || (digestText != null
                            && !digestText.isEmpty()
                            && (lightMorningDigest == null
                                    || lightMorningDigest
                                            .isEmpty()));
            if (!newSeg) {
                FileLog.i("Morning report drop"
                        + " (seen, same day)");
                return;
            }
            FileLog.i("Morning report merge"
                    + " (late, new segment)");
        }
        lightMorningLine = line;
        lightMorningBody = body;
        lightMorningDate = dateStr;
        lightMorningCity = city;
        lightMorningDigestHead = digestHead;
        lightMorningWeeklyHead = weeklyHead;
        lightMorningWeekly = weeklyText;
        lightMorningDigest = digestText;
        lightMorningChips = digestChips == null
                || digestChips.isEmpty() ? null
                : digestChips.split("\u0001", -1);
        lightMorningDigestStats = digestStats == null
                || digestStats.isEmpty() ? null
                : digestStats.split("\u0001", -1);
        lightMorningWeeklyStats = weeklyStats == null
                || weeklyStats.isEmpty() ? null
                : weeklyStats.split("\u0001", -1);
        lightMorningSeen = false;
        lightMorningGone = false;
        lightMorningDigestGone = false;
        lightMorningWeeklyGone = false;
        lightMorningAtMs = System.currentTimeMillis();
        lightMorningPulseCount = 0;
        // v632: 排到下一个中午 12 点自动过期。
        handler.removeCallbacks(lightMorningExpireRunnable);
        java.util.Calendar nc =
                java.util.Calendar.getInstance();
        nc.set(java.util.Calendar.HOUR_OF_DAY, 12);
        nc.set(java.util.Calendar.MINUTE, 0);
        nc.set(java.util.Calendar.SECOND, 0);
        nc.set(java.util.Calendar.MILLISECOND, 0);
        long nowMs = System.currentTimeMillis();
        if (nc.getTimeInMillis() <= nowMs) {
            nc.add(java.util.Calendar.DAY_OF_YEAR, 1);
        }
        handler.postDelayed(lightMorningExpireRunnable,
                nc.getTimeInMillis() - nowMs);
        FileLog.i("Morning report in");
        if (lightPanelAdded && !lightPanelRecallMode) {
            rebuildLightPanelRows();
        } else {
            maybeFlashMorning();
        }
    }

    private void maybeFlashMorning() {
        // v632: wei 定——早报跟摘要一样一直闪，直到打
        // 开面板看过、被划掉、或中午过期才停。
        // v703: 与摘要共用显示三档——「不显示」时只进
        // 面板不边缘闪；「闪几下」闪满三轮停（不停
        // seen，面板里的早报卡照旧）。
        if ("never".equals(FeatureFlags.aiSummaryShow)) {
            return;
        }
        if ("few".equals(FeatureFlags.aiSummaryShow)
                && lightMorningPulseCount >= 3) {
            return;
        }
        if (lightMorningBody == null || lightMorningSeen
                || lightPanelAdded
                || lightFlashKey != null || lightPulsing) {
            return;
        }
        if (lightMusicData != null && lightLyricFollow) {
            return;
        }
        flashMorningPill();
    }

    private void flashMorningPill() {
        if (!lightDotAdded) {
            refreshLightDot();
        }
        if (lightPill == null || lightDotTab == null
                || !lightDotAdded) {
            return;
        }
        refreshLightPersona();
        if (lightPersonaBmp != null) {
            lightPillIcon.setImageBitmap(lightPersonaBmp);
            lightPillIcon.setVisibility(View.VISIBLE);
        } else {
            lightPillIcon.setVisibility(View.GONE);
        }
        setLightPillLyricMode(true);
        lightPillLabel.setText(
                (lightPersonaName.isEmpty()
                        ? "早报：" : lightPersonaName + "：")
                        + (lightMorningLine == null
                                ? "" : lightMorningLine));
        lightPill.setVisibility(View.VISIBLE);
        applyLightDotPos();
        // v679: 呼吸灯不消失（wei 定：胶囊类通知出来时灯留着，不再藏签）。
        updateLightBadge();
        lightPulsing = true;
        lightMorningPillShowing = true;
        lightMorningPulseCount++;
        handler.removeCallbacks(lightPulseEndRunnable);
        handler.postDelayed(lightPulseEndRunnable, 11200);
        armLightPillWatchdog();
    }

    /** v632: 早报被划掉——停闪 + 卡片一并收（与看
     * 过同效，用 seen 标记）。 */
    private void dismissLightMorningBySwipe() {
        lightMorningSeen = true;
        lightMorningPillShowing = false;
        handler.removeCallbacks(lightPulseEndRunnable);
        lightPulsing = false;
        if (lightPill != null) {
            lightPill.setVisibility(View.GONE);
        }
        if (lightDotTab != null) {
            lightDotTab.setVisibility(View.VISIBLE);
        }
        refreshLightDot();
        updateLightBadge();
        FileLog.i("Morning swiped away");
    }

    /** v631: 早报卡（面板第一张；看过关闭后不再出）。 */
    /** v655: 读早报天气快照（MorningReceiver 落盘，
     * 当天有效）。返回 {城市, 状况, 最低, 最高}。 */
    private String[] readWeatherCache() {
        try {
            java.io.File f = new java.io.File(
                    SettingsStore.DIR_PUBLIC
                            + "/weather_cache.txt");
            if (!f.exists()) {
                return null;
            }
            java.io.BufferedReader br =
                    new java.io.BufferedReader(
                            new java.io.FileReader(f));
            String line = br.readLine();
            br.close();
            if (line == null) {
                return null;
            }
            String[] parts = line.split("\u0001");
            if (parts.length < 5) {
                return null;
            }
            String today = new java.text.SimpleDateFormat(
                    "yyyy-MM-dd", java.util.Locale.CHINA)
                            .format(new java.util.Date());
            if (!today.equals(parts[4])) {
                return null;
            }
            return new String[]{parts[0], parts[1],
                    parts[2], parts[3]};
        } catch (Throwable t) {
            return null;
        }
    }

    /** v655: 最近行程行——信息卡里最近的未来火车/
     * 飞机事件。没有返回 null。 */
    private String nearestTripLine() {
        long now = System.currentTimeMillis();
        InfoParse.Card best = null;
        for (InfoParse.Card c : lightInfoCards.values()) {
            if (c != null && c.eventTime > now
                    && ("train".equals(c.kind)
                            || "flight".equals(c.kind))
                    && (best == null
                            || c.eventTime < best.eventTime)) {
                best = c;
            }
        }
        if (best == null) {
            return null;
        }
        long mins = (best.eventTime - now) / 60000L;
        String dur;
        if (mins >= 60) {
            dur = (mins / 60) + " 小时 " + (mins % 60) + " 分";
        } else {
            dur = Math.max(1, mins) + " 分钟";
        }
        String verb = "train".equals(best.kind)
                ? "发车" : "起飞";
        String head = best.title != null ? best.title : "";
        return "距 " + head + " " + verb + "还有 " + dur;
    }

    // ---------- v735: 今日卡改版（wei 预览定稿） ----------
    // 天气实时拉（NS 代拉、30 分钟缓存）、中段行程
    // +待取件两行、今日一句（后台随机自刷新）、卡
    // 脚计数、全空清闲版；细条仍按 v658 透明无底。

    private static final long TODAY_WX_TTL = 30 * 60000L;

    /** 今日卡天气：内存 → 落盘缓存 → 托 NS 代拉。
     * 过期先用旧值顶着，拉回来自会重建面板。 */
    private String[] todayWeather() {
        long now = System.currentTimeMillis();
        if (lightTodayWx != null
                && now - lightTodayWxAt < TODAY_WX_TTL) {
            return lightTodayWx;
        }
        if (!lightTodayWxLoaded) {
            lightTodayWxLoaded = true;
            try {
                String s = SettingsStore.readTextRobust(
                        SettingsStore.DIR_PUBLIC
                                + "/weather_live.txt");
                if (s != null) {
                    String[] p = s.trim().split("\u0001", -1);
                    if (p.length >= 7) {
                        lightTodayWx = new String[]{p[0],
                                p[1], p[2], p[3], p[4],
                                p[5]};
                        lightTodayWxAt = Long.parseLong(
                                p[6].trim());
                    }
                }
            } catch (Throwable ignored) {
            }
            if (lightTodayWx != null
                    && now - lightTodayWxAt < TODAY_WX_TTL) {
                return lightTodayWx;
            }
        }
        // 天气拉取节流：60 秒内不重复发请求（这只是
        // 天气自己的节流，与今日一句无关）。
        if (now - lightTodayWxReqAt > 60000L) {
            lightTodayWxReqAt = now;
            try {
                app.sendBroadcast(new Intent(
                        MorningReceiver
                                .ACTION_TODAY_WEATHER_REQ));
            } catch (Throwable ignored) {
            }
        }
        return lightTodayWx;
    }

    /** NS 代拉的天气回送——存内存，面板开着就重建。 */
    public void onTodayWeather(String city, String cond,
            String tmin, String tmax, String aqi,
            String cur) {
        if (cond == null || cond.isEmpty()) {
            return;
        }
        lightTodayWx = new String[]{city, cond, tmin,
                tmax, aqi, cur};
        lightTodayWxAt = System.currentTimeMillis();
        lightTodayWxLoaded = true;
        FileLog.i("Today weather in city=" + city
                + " cond=" + cond + " cur=" + cur);
        if (lightPanelAdded && !lightPanelRecallMode) {
            rebuildLightPanelRows();
        }
    }

    private static String wxAqiText(String aqiStr) {
        try {
            int aqi = Integer.parseInt(aqiStr.trim());
            if (aqi <= 0) {
                return "";
            }
            if (aqi <= 50) {
                return " · 空气优 " + aqi;
            }
            if (aqi <= 100) {
                return " · 空气良 " + aqi;
            }
            if (aqi <= 150) {
                return " · 空气轻度污染 " + aqi;
            }
            return " · 空气污染 " + aqi;
        } catch (Throwable t) {
            return "";
        }
    }

    /** 喂给今日一句的天气上下文一句话。 */
    private static String weatherContextText(String[] w) {
        if (w == null) {
            return "";
        }
        return w[0] + " " + w[1] + " " + w[2] + "~"
                + w[3] + "°C，现在 " + w[5] + "°"
                + wxAqiText(w[4]).replace(" · ", "，");
    }

    /** 时段名（今日一句上下文 + 清闲版文案用）。 */
    private static String todayPeriodName() {
        int h = java.util.Calendar.getInstance()
                .get(java.util.Calendar.HOUR_OF_DAY);
        if (h >= 5 && h < 8) {
            return "清晨";
        }
        if (h >= 8 && h < 12) {
            return "上午";
        }
        if (h >= 12 && h < 14) {
            return "中午";
        }
        if (h >= 14 && h < 18) {
            return "下午";
        }
        if (h >= 18 && h < 23) {
            return "晚上";
        }
        return "深夜";
    }

    /** 农历（预览定稿保留）：农历十月初十。拿不到
     * 返回 null，日期行就不带。 */
    private static String lunarText(long ms) {
        try {
            android.icu.util.ChineseCalendar cc =
                    new android.icu.util.ChineseCalendar();
            cc.setTimeInMillis(ms);
            int m = cc.get(android.icu.util.Calendar
                    .MONTH) + 1;
            boolean leap = cc.get(
                    android.icu.util.ChineseCalendar
                            .IS_LEAP_MONTH) != 0;
            int d = cc.get(android.icu.util.Calendar
                    .DAY_OF_MONTH);
            String[] months = {"正", "二", "三", "四",
                    "五", "六", "七", "八", "九", "十",
                    "冬", "腊"};
            String[] days = {"初一", "初二", "初三",
                    "初四", "初五", "初六", "初七",
                    "初八", "初九", "初十", "十一",
                    "十二", "十三", "十四", "十五",
                    "十六", "十七", "十八", "十九",
                    "二十", "廿一", "廿二", "廿三",
                    "廿四", "廿五", "廿六", "廿七",
                    "廿八", "廿九", "三十"};
            if (m < 1 || m > 12 || d < 1 || d > 30) {
                return null;
            }
            return "农历" + (leap ? "闰" : "")
                    + months[m - 1] + "月" + days[d - 1];
        } catch (Throwable t) {
            return null;
        }
    }

    /** 最近的未来行程信息卡（火车/飞机）。 */
    private InfoParse.Card nearestTripCard() {
        long now = System.currentTimeMillis();
        InfoParse.Card best = null;
        for (InfoParse.Card c : lightInfoCards.values()) {
            if (c != null && c.eventTime > now
                    && ("train".equals(c.kind)
                            || "flight".equals(c.kind))
                    && (best == null
                            || c.eventTime < best.eventTime)) {
                best = c;
            }
        }
        return best;
    }

    private static String tripDayWord(long eventMs) {
        java.util.Calendar e =
                java.util.Calendar.getInstance();
        e.setTimeInMillis(eventMs);
        java.util.Calendar t =
                java.util.Calendar.getInstance();
        if (e.get(java.util.Calendar.YEAR)
                == t.get(java.util.Calendar.YEAR)
                && e.get(java.util.Calendar.DAY_OF_YEAR)
                        == t.get(java.util.Calendar
                                .DAY_OF_YEAR)) {
            return "今天";
        }
        t.add(java.util.Calendar.DAY_OF_YEAR, 1);
        if (e.get(java.util.Calendar.YEAR)
                == t.get(java.util.Calendar.YEAR)
                && e.get(java.util.Calendar.DAY_OF_YEAR)
                        == t.get(java.util.Calendar
                                .DAY_OF_YEAR)) {
            return "明天";
        }
        return new java.text.SimpleDateFormat("M月d日",
                java.util.Locale.CHINA)
                        .format(new java.util.Date(eventMs));
    }

    private static String tripWhenText(InfoParse.Card c) {
        String hm = new java.text.SimpleDateFormat(
                "HH:mm", java.util.Locale.CHINA)
                        .format(new java.util.Date(
                                c.eventTime));
        return tripDayWord(c.eventTime) + " " + hm;
    }

    private static String tripContextText(
            InfoParse.Card c) {
        return (c.title == null ? "" : c.title) + "，"
                + tripWhenText(c)
                + ("train".equals(c.kind) ? "发车" : "起飞");
    }

    /** 最近的一条待取件（收纳栈里的取件/取餐码条
     * 目，栈头最新）。 */
    private NotifData nearestPickup() {
        for (NotifData d : lightStack) {
            if (d != null && d.code != null
                    && d.isPickupCode) {
                return d;
            }
        }
        // v738: 码并进快递卡后，栈里的码条目若已离
        // 场，从卡上落盘的码字段兜底，别漏显待取件。
        InfoParse.Card best = null;
        for (InfoParse.Card c : lightInfoCards.values()) {
            if ("courier".equals(c.kind) && c.code != null
                    && (best == null
                            || c.codeTime > best.codeTime)) {
                best = c;
            }
        }
        return best != null ? mergedCodeData(best) : null;
    }

    private String pickupContextText(NotifData d) {
        StringBuilder sb = new StringBuilder();
        sb.append(lightAppLabel(lightDisplayPkg(d), d));
        if (d.cabinet != null && !d.cabinet.isEmpty()) {
            sb.append(" ").append(d.cabinet);
        }
        sb.append(" 取件码 ").append(d.code)
                .append("（")
                .append(lightAgoText(d.postTime))
                .append("放的）");
        return sb.toString();
    }

    // ---------- 今日一句 ----------

    /** v739: 显示端拆包——与 NS 侧 cleanLineReply
     * 同款逻辑（NS 在 App 进程、这里在 SystemUI，
     * 不能共享代码，各存一份）：剥 markdown 围
     * 栏 → JSON 对象取 message/summary/text/
     * content/line 第一个非空字段 → 正则抽最像
     * 句子的中文段 → 终检（4–100 字、含中文、无
     * 结构残渣）。全失败回 null，调用方整句丢
     * 弃，带壳原文绝不上卡。 */
    private static String washTodayLineText(
            String r) {
        if (r == null) {
            return null;
        }
        String t = r.trim();
        // 1. 剥 markdown 代码围栏（```json / ```）。
        t = t.replace("```json", " ")
                .replace("```", " ").trim();
        // 2. JSON 对象：取第一个非空的句字段。
        if (t.startsWith("{")) {
            try {
                org.json.JSONObject o =
                        new org.json.JSONObject(t);
                String[] keys = {"message", "summary",
                        "text", "content", "line"};
                for (String k : keys) {
                    String v = o.optString(k, "");
                    if (v != null
                            && v.trim().length() >= 4) {
                        t = v.trim();
                        break;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        // 3. 结构残渣还在（JSON 没拆开）：正则抽第
        // 一段像句子的中文（够长优先，否则最长段）。
        if (t.indexOf('{') >= 0 || t.indexOf('}') >= 0) {
            java.util.regex.Matcher m =
                    java.util.regex.Pattern.compile(
                            "[\\u4e00-\\u9fa5]"
                            + "[\\u4e00-\\u9fa5\\uff0c\\u3002"
                            + "\\uff01\\uff1f\\u3001\\uff1b"
                            + "\\uff1a\\u00b7\\u00b0%~\\\\-"
                            + " a-zA-Z0-9]*")
                            .matcher(t);
            String first = null;
            String longest = null;
            while (m.find()) {
                String g = m.group().trim();
                if (g.length() < 4) {
                    continue;
                }
                if (first == null
                        && g.length() >= 8) {
                    first = g;
                }
                if (longest == null
                        || g.length()
                                > longest.length()) {
                    longest = g;
                }
            }
            String pick = first != null
                    ? first : longest;
            if (pick != null) {
                t = pick;
            }
        }
        // 4. 统一成一行，去掉整段包裹的引号。
        t = t.replace("\n", " ").trim();
        while (t.length() >= 2
                && ((t.startsWith("\"")
                        && t.endsWith("\""))
                        || (t.startsWith("「")
                                && t.endsWith("」")))) {
            t = t.substring(1, t.length() - 1).trim();
        }
        // 5. 终检：长度、含中文、无结构残渣。
        if (t.length() < 4 || t.length() > 100) {
            return null;
        }
        if (t.indexOf('{') >= 0 || t.indexOf('}') >= 0
                || t.contains("```")) {
            return null;
        }
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= '一' && c <= '龥') {
                return t;
            }
        }
        return null;
    }

    private void loadTodayLineFile() {
        try {
            String s = SettingsStore.readTextRobust(
                    SettingsStore.DIR_PUBLIC
                            + "/today_line.txt");
            if (s == null) {
                return;
            }
            int sep = s.indexOf('\u0001');
            if (sep <= 0) {
                return;
            }
            long at = Long.parseLong(
                    s.substring(0, sep).trim());
            String rest = s.substring(sep + 1);
            int sep2 = rest.lastIndexOf('\u0001');
            boolean fromSum = sep2 > 0
                    && "1".equals(rest.substring(sep2 + 1)
                            .trim());
            String text = (sep2 > 0
                    ? rest.substring(0, sep2) : rest).trim();
            if (!text.isEmpty()
                    && isSameDay(at,
                            System.currentTimeMillis())) {
                // v739: 显示端再洗一道（纵深防御）——
                // NS 生成端 v736 起已拆包，但修复前落
                // 盘的脏句会被这里原样端出、一直脏
                // 下去（wei 21:52 截图实证）。洗出变
                // 化就回写落盘保持干净；洗不出人话
                // 整句丢弃、走原有兜底，脏原文绝不
                // 上卡。日志打清来源便于截图对账。
                String clean = washTodayLineText(text);
                if (clean == null) {
                    FileLog.i("Today line load dropped"
                            + " dirty savedAt=" + at
                            + " rawLen=" + text.length());
                    return;
                }
                lightTodayLine = clean;
                lightTodayLineAt = at;
                // v738: 落盘的句是哪一等也恢复（旧文
                // 件没这段则按闲时句待）。
                lightTodayLineFromSummary = fromSum;
                FileLog.i("Today line load savedAt="
                        + at + " washed="
                        + (!clean.equals(text))
                        + " len=" + clean.length());
                if (!clean.equals(text)) {
                    saveTodayLineFile();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isSameDay(long a, long b) {
        java.util.Calendar ca =
                java.util.Calendar.getInstance();
        ca.setTimeInMillis(a);
        java.util.Calendar cb =
                java.util.Calendar.getInstance();
        cb.setTimeInMillis(b);
        return ca.get(java.util.Calendar.YEAR)
                == cb.get(java.util.Calendar.YEAR)
                && ca.get(java.util.Calendar.DAY_OF_YEAR)
                        == cb.get(java.util.Calendar
                                .DAY_OF_YEAR);
    }

    private void saveTodayLineFile() {
        try {
            java.io.FileWriter w = new java.io.FileWriter(
                    new java.io.File(SettingsStore.DIR_PUBLIC
                            + "/today_line.txt"), false);
            w.write(lightTodayLineAt + "\u0001"
                    + lightTodayLine.replace('\u0001', ' ')
                    + "\u0001"
                    + (lightTodayLineFromSummary
                            ? "1" : "0"));
            w.close();
        } catch (Throwable ignored) {
        }
    }

    /** v801: 摘要原文直放进今日卡那行（共享槽、
     * 摘要优先）。只搬运不生成：不走
     * fireTodayLinePrep、不闪、不发新句通知；落
     * 盘沿用 today_line.txt，尾标 1 = 槽里坐的是
     * 摘要（同批优先判定与重启恢复都靠它）。摘
     * 要是 NS 已洗好的成品句，不再过
     * washTodayLineText（那道洗带 100 字上限、
     * 是给心语生成原文兜底的）。 */
    private void putSummaryIntoTodayLine(String summary) {
        if (!FeatureFlags.aiTodayLine) {
            return;
        }
        String clean = summary.replace('\n', ' ')
                .replace('\u0001', ' ').trim();
        if (clean.isEmpty()) {
            return;
        }
        boolean changed = !clean.equals(lightTodayLine)
                || !lightTodayLineFromSummary;
        lightTodayLine = clean;
        lightTodayLineAt = System.currentTimeMillis();
        lightTodayLineLoaded = true;
        lightTodayLineFromSummary = true;
        if (changed) {
            lightTodayLineSeen = false;
        }
        saveTodayLineFile();
        FileLog.i("Today line in (summary) len="
                + clean.length());
        if (lightPanelAdded && !lightPanelRecallMode) {
            rebuildLightPanelRows();
        }
    }

    /** 今日一句生成结果回送——存内存 + 落盘，面板
     * 开着就重建换新句（异步换上，不闪空）。 */
    public void onTodayLine(boolean ok, String text,
            boolean fromSummary) {
        if (!ok || text == null || text.isEmpty()) {
            FileLog.i("Today line ai unavailable");
            return;
        }
        // v739: 入口同样过显示端拆包（与落盘读入同
        // 一道洗）：NS 侧漏网的带壳原文到这里也拦
        // 下——洗不出人话就当没来，保留上一句。
        String cleanIn = washTodayLineText(text);
        if (cleanIn == null) {
            FileLog.i("Today line in dropped dirty"
                    + " rawLen=" + text.length());
            return;
        }
        text = cleanIn;
        // v738: 今日一句独立开关——关掉不落卡（生成
        // 侧已在 fireTodayLinePrep 拦，这里兜底）。
        if (!FeatureFlags.aiTodayLine) {
            return;
        }
        // v801: 共享槽规则（wei 07:39 定版）——谁
        // 后到谁进、后到覆盖先到；唯一例外是同批
        // 同时落地优先摘要：本次心语生成在途时摘
        // 要占了槽（槽里摘要的落槽时刻晚于本次生
        // 成发出时刻），说明两边同一批到，心语这
        // 次作罢（不落盘、不闪、不发通知）。没有
        // 「没看过不许覆盖」那套判定。
        if (lightTodayLineFromSummary
                && lightTodayLinePrepSentAt > 0
                && lightTodayLineAt
                        >= lightTodayLinePrepSentAt) {
            FileLog.i("Today line drop"
                    + " (summary same batch)");
            return;
        }
        boolean changed = !text.equals(lightTodayLine);
        lightTodayLine = text;
        lightTodayLineAt = System.currentTimeMillis();
        lightTodayLineLoaded = true;
        if (changed) {
            lightTodayLineFromSummary = fromSummary;
            lightTodayLineSeen = false;
        }
        saveTodayLineFile();
        FileLog.i("Today line in (ai) len="
                + text.length() + " fromSummary="
                + fromSummary);
        if (lightPanelAdded && !lightPanelRecallMode) {
            rebuildLightPanelRows();
        }
        if (!changed) {
            return;
        }
        // v738: 今日心语整体按摘要对待（wei 原话
        // 「你就把它当成摘要就是了」）——生成新句既
        // 按摘要口径闪边缘药丸，也新发一条通知。
        // v800: 跟刷下线后到这里的只有心语本体（随
        // 机闹钟/今日卡首建生成），无条件走
        // maybeFlashTodayLine；v799 的跟刷不闪分支
        // （TodayLine follow (no flash)）随之消失。
        maybeFlashTodayLine(text);
        sendTodayLineNotice(text);
    }

    /** v787: 今日心语（原今日一句）的闪 = 摘要闪
     * 本身（wei 定：和摘要一模一样，只是刷新机制
     * 不一样）——新心语文本直接喂进摘要闪的同一
     * 通道（lightAiFlashText + maybeFlashLightSummary）：
     * 同样的药丸呈现（摘要形象 /「✦ AI 摘要：」前
     * 缀照摘要规则）、同样闪到打开面板为止、同样
     * 的显示三档（aiSummaryShow）与占位让行（到达
     * / 歌词优先）。两边共用单通道，同时待闪时后
     * 到覆盖先到，不做双队列；v738 的「摘要刚闪
     * 过 120 秒内不叠闪」让行已废除。唯一区别是
     * 触发源：摘要由收纳栈变化触发，心语由它自
     * 己的刷新在 onTodayLine 判定文本变了才喂
     * 进来。v800 起跟刷整条下线，本方法只剩心
     * 语本体（随机定时生成/今日卡首建催生）一
     * 个喂入源；日志 TodayLine flash via
     * summary channel 只代表心语本体在闪。 */
    private void maybeFlashTodayLine(String text) {
        if (!FeatureFlags.aiSummary
                || "never".equals(FeatureFlags.aiSummaryShow)
                || lightPanelAdded) {
            return;
        }
        lightAiFlashRounds = 0;
        lightAiFlashText = text;
        lightAiLastFlashAt = System.currentTimeMillis();
        maybeFlashLightSummary();
        FileLog.i("TodayLine flash via summary channel");
    }

    /** v738: 今日一句的新句通知——回托 NS 新发一
     * 条模块自己的通知（独立新 ID、正文就是这句、
     * 点开进面板/今日卡），发法同识屏落卡通知
     * （sendOcrCardNotice 的镜像）。优先级判定在
     * 这边做完才回托，让路时根本不会发。 */
    private void sendTodayLineNotice(String text) {
        try {
            Intent it = new Intent(
                    NotificationService
                            .ACTION_TODAY_LINE_NOTICE);
            it.putExtra("text", text);
            app.sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    /** 后台随机刷新到点（App 进程闹钟 → ASK 广
     * 播）：组今日上下文托 NS 生成。 */
    public void onTodayLineAsk() {
        if (!FeatureFlags.lightMode
                || !FeatureFlags.lightTodayCard) {
            return;
        }
        fireTodayLinePrep();
    }

    /** 把今日上下文（摘要为主料）托给 NS 生成今日
     * 心语。v800 起只有心语本体两路调用：随机闹钟
     * （onTodayLineAsk）与今日卡首建催生；新摘要
     * 不再触发（跟刷已下线，见 onAiResult）。 */
    private void fireTodayLinePrep() {
        // v738: 今日一句独立开关——关掉不生成（随机
        // 调度照常到点，走到这里被拦下即可）；摘要
        // 本体的生成不走这里、不受影响。
        if (!FeatureFlags.aiTodayLine) {
            return;
        }
        lightTodayLinePrepSentAt =
                System.currentTimeMillis();
        try {
            Intent it = new Intent(MorningReceiver
                    .ACTION_TODAY_LINE_PREP);
            it.putExtra("period", todayPeriodName());
            String[] w = todayWeather();
            it.putExtra("weather",
                    w == null ? "" : weatherContextText(w));
            InfoParse.Card trip = nearestTripCard();
            it.putExtra("trip", trip == null ? ""
                    : tripContextText(trip));
            NotifData pk = nearestPickup();
            it.putExtra("pickup", pk == null ? ""
                    : pickupContextText(pk));
            it.putExtra("counts", "收纳 "
                    + lightStack.size() + " 条，时光机 "
                    + recallStack.size() + " 条，今日已处理 "
                    + todayHandledCount() + " 条");
            it.putExtra("summary",
                    lightAiSummary == null ? ""
                            : lightAiSummary);
            app.sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    /** 卡上实际显示的那句（限当天）：共享槽里
     * 当前坐着的那句——摘要直放（putSummary
     * IntoTodayLine）与心语生成（onTodayLine）
     * 轮流坐、后到覆盖先到，同批同时落地摘要
     * 优先（v801）。槽空时这行不显示
     * （今日卡首建会催生一句心语，不会长期空
     * 着）。busy 参数自此不用，保留签名免动调
     * 用方。 */
    private String displayTodayLine(boolean busy) {
        if (!lightTodayLineLoaded) {
            lightTodayLineLoaded = true;
            loadTodayLineFile();
        }
        if (FeatureFlags.aiTodayLine
                && lightTodayLine != null
                && isSameDay(lightTodayLineAt,
                        System.currentTimeMillis())) {
            return lightTodayLine;
        }
        return null;
    }

    // ---------- 今日已处理计数 ----------

    /** 今日已处理：用户处置掉的收纳/时光机条数
     * （打开/左滑删除/全部清除/时光机里打开或彻底
     * 删除；自动溢出进时光机、菜单稍后不算）。按日
     * 落盘 today_handled.txt，跨天归零。 */
    private int todayHandledCount() {
        String today = new java.text.SimpleDateFormat(
                "yyyy-MM-dd", java.util.Locale.US)
                        .format(new java.util.Date());
        if (!lightHandledLoaded
                || !today.equals(lightHandledDay)) {
            lightHandledLoaded = true;
            lightHandledDay = today;
            lightHandledCount = 0;
            try {
                String s = SettingsStore.readTextRobust(
                        SettingsStore.DIR_PUBLIC
                                + "/today_handled.txt");
                if (s != null) {
                    String[] p = s.trim()
                            .split("\u0001", -1);
                    if (p.length >= 2
                            && today.equals(p[0])) {
                        lightHandledCount = Integer
                                .parseInt(p[1].trim());
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return lightHandledCount;
    }

    private void noteTodayHandled(int n) {
        if (n <= 0) {
            return;
        }
        int c = todayHandledCount() + n;
        lightHandledCount = c;
        try {
            java.io.FileWriter w = new java.io.FileWriter(
                    new java.io.File(SettingsStore.DIR_PUBLIC
                            + "/today_handled.txt"), false);
            w.write(lightHandledDay + "\u0001" + c);
            w.close();
        } catch (Throwable ignored) {
        }
    }

    // ---------- 今日卡构建 ----------

    /** 中段事件行（预览定稿）：左图标片 + 主/副文
     * 或码片 + 右侧时间列。 */
    private android.widget.LinearLayout buildTodayEventRow(
            String chipText, String t1, String t2,
            String codeChip, String w1, String w2,
            int ink, int faint, int chipBg) {
        android.widget.LinearLayout row =
                new android.widget.LinearLayout(app);
        row.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.TextView chip =
                new android.widget.TextView(app);
        chip.setText(chipText);
        chip.setTextSize(15);
        chip.setTextColor(ink);
        chip.setGravity(Gravity.CENTER);
        GradientDrawable chipDrawable =
                new GradientDrawable();
        chipDrawable.setColor(chipBg);
        chipDrawable.setCornerRadius(dp(10));
        chip.setBackground(chipDrawable);
        row.addView(chip, new android.widget.LinearLayout
                .LayoutParams(dp(34), dp(34)));
        android.widget.LinearLayout body =
                new android.widget.LinearLayout(app);
        body.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams bodyLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        1f);
        bodyLp.leftMargin = dp(11);
        body.setLayoutParams(bodyLp);
        android.widget.TextView title =
                new android.widget.TextView(app);
        title.setText(t1);
        title.setTextSize(14);
        title.setTextColor(ink);
        title.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        title.setSingleLine(true);
        title.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        body.addView(title);
        if (codeChip != null) {
            android.widget.TextView code =
                    new android.widget.TextView(app);
            code.setText(codeChip);
            code.setTextSize(13);
            code.setTextColor(ink);
            code.setTypeface(
                    android.graphics.Typeface.DEFAULT_BOLD);
            code.setLetterSpacing(0.12f);
            GradientDrawable codeBg = new GradientDrawable();
            codeBg.setColor(chipBg);
            codeBg.setCornerRadius(dp(7));
            code.setBackground(codeBg);
            code.setPadding(dp(9), dp(2), dp(9), dp(2));
            android.widget.LinearLayout.LayoutParams codeLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            codeLp.topMargin = dp(5);
            code.setLayoutParams(codeLp);
            body.addView(code);
        } else if (t2 != null && !t2.isEmpty()) {
            android.widget.TextView sub =
                    new android.widget.TextView(app);
            sub.setText(t2);
            sub.setTextSize(12);
            sub.setTextColor(faint);
            sub.setSingleLine(true);
            sub.setEllipsize(
                    android.text.TextUtils.TruncateAt.END);
            android.widget.LinearLayout.LayoutParams subLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            subLp.topMargin = dp(2);
            sub.setLayoutParams(subLp);
            body.addView(sub);
        }
        row.addView(body);
        android.widget.LinearLayout when =
                new android.widget.LinearLayout(app);
        when.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        when.setGravity(Gravity.RIGHT);
        android.widget.TextView wv1 =
                new android.widget.TextView(app);
        wv1.setText(w1);
        wv1.setTextSize(13.5f);
        wv1.setTextColor(ink);
        wv1.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        wv1.setGravity(Gravity.RIGHT);
        when.addView(wv1);
        if (w2 != null && !w2.isEmpty()) {
            android.widget.TextView wv2 =
                    new android.widget.TextView(app);
            wv2.setText(w2);
            wv2.setTextSize(11);
            wv2.setTextColor(faint);
            wv2.setGravity(Gravity.RIGHT);
            android.widget.LinearLayout.LayoutParams w2Lp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            w2Lp.topMargin = dp(2);
            wv2.setLayoutParams(w2Lp);
            when.addView(wv2);
        }
        row.addView(when);
        return row;
    }

    /** v735: 今日卡（wei 预览定稿）——面板顶部常
     * 驻。完整版：大字时间 + 日期（含农历）+ 右上
     * 常驻天气（实时拉，不读早报快照）+ 中段行程/
     * 待取件两行 + 今日一句 + 卡脚计数；全空走清
     * 闲版。有待处理通知/音乐/下载/未看早报时收成
     * 一行细条（v658 定版：透明无底）。 */
    /** v742: 分页器一页的规格——种类 + 内容最新时
     * 间戳（页序与默认页按它排，谁最新谁在最前）。
     * v751: 票页（train/flight）携带它那张信息卡，
     * 一票独占一页；key 是停留页身份——票页带卡
     * id，多张同 kind 的票也能精确认回停留那页。
     * v753: 快递/账单页同理带卡；码页（code）携带
     * 它那条码条目，key 带通知 key。 */
    private static final class PagerSpec {
        final String kind;
        final long at;
        final InfoParse.Card card;
        final NotifData codeEntry;
        final String key;

        PagerSpec(String kind, long at) {
            this(kind, at, null, null);
        }

        PagerSpec(String kind, long at,
                InfoParse.Card card) {
            this(kind, at, card, null);
        }

        PagerSpec(String kind, long at,
                NotifData codeEntry) {
            this(kind, at, null, codeEntry);
        }

        private PagerSpec(String kind, long at,
                InfoParse.Card card,
                NotifData codeEntry) {
            this.kind = kind;
            this.at = at;
            this.card = card;
            this.codeEntry = codeEntry;
            this.key = card != null
                    ? kind + ":" + card.id
                    : codeEntry != null
                            ? kind + ":" + codeEntry.key
                            : kind;
        }
    }

    /** v742: 中段分页器——横向轨道 + 页码小点。横向
     * 拖动占优才拦截，页内按钮点击与纵向内滚不受影
     * 响；落位把停留页记进 lightPagerCurKind，本次
     * 开面板期间重建不抢回（关面板时清掉）。 */
    private final class LightPagerView
            extends android.widget.LinearLayout {
        private final android.widget.FrameLayout viewport;
        private final android.widget.LinearLayout track;
        private final android.widget.LinearLayout dots;
        private final java.util.List<String> kinds =
                new java.util.ArrayList<>();
        private int pageCount;
        private int cur;
        private int pageW;
        private float downX;
        private float downY;
        private float startTx;
        private boolean claimed;

        LightPagerView() {
            super(app);
            setOrientation(VERTICAL);
            viewport = new android.widget.FrameLayout(app);
            viewport.addView(track =
                    new android.widget.LinearLayout(app),
                    new android.widget.FrameLayout.LayoutParams(
                            android.widget.FrameLayout.LayoutParams
                                    .WRAP_CONTENT,
                            android.widget.FrameLayout.LayoutParams
                                    .MATCH_PARENT));
            track.setOrientation(HORIZONTAL);
            addView(viewport,
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams
                                    .MATCH_PARENT, 0, 1f));
            dots = new android.widget.LinearLayout(app);
            dots.setOrientation(HORIZONTAL);
            dots.setGravity(Gravity.CENTER);
            addView(dots,
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams
                                    .MATCH_PARENT, dp(14)));
        }

        /** v745: 高度不钉死——分页器总高 = 当前页可
         * 视高 + 小点行。可视高按当前页实际条数取
         * min(条数, 2) 行（wei：「假如不够两条，就
         * 成一条，不要留白」）：列表页（行程/下载）
         * 累前两条行高，长文页（早报/回顾/周总结）
         * 取标题 + 正文前两行；页内超出部分由页自
         * 己的 ScrollView 纵向滚。 */
        @Override
        protected void onMeasure(int widthSpec,
                int heightSpec) {
            int w = MeasureSpec.getSize(widthSpec);
            int visH = 0;
            if (pageCount > 0 && w > 0
                    && cur < track.getChildCount()) {
                View page = track.getChildAt(cur);
                page.measure(MeasureSpec.makeMeasureSpec(
                                w, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(0,
                                MeasureSpec.UNSPECIFIED));
                visH = page.getMeasuredHeight();
                if (page instanceof
                        android.widget.ScrollView) {
                    visH = Math.min(visH,
                            pagerTwoItemHeight(page));
                }
            }
            int dotsH = pageCount > 1 ? dp(14) : 0;
            super.onMeasure(widthSpec,
                    MeasureSpec.makeMeasureSpec(
                            visH + dotsH,
                            MeasureSpec.EXACTLY));
        }

        /** v745: 当前页「两条」的可视高（页根是
         * ScrollView、内容是纵向 LinearLayout 时）：
         * 列表页累前两条子行高；长文页取第一行（标
         * 题）+ 第二行（正文）的前两行文本高。子行
         * 不足两条就按实际条数（不补占位）。
         * v748: 改行权累计（wei：「就算两行吧」）——
         * 普通条目 1 行；火车票票面条目/票组带
         * Integer(2) 标记、按 2 行计，累计到 2 为
         * 止；装不下的整条不算（靠页内滚），第一条
         * 本身超预算时也至少算它自己。
         * v751: 票已独占成页、不再经此路（页根不是
         * ScrollView，按自身高度量）；行权机制保留
         * 给列表页的通用口径。 */
        private int pagerTwoItemHeight(View page) {
            android.widget.ScrollView sv =
                    (android.widget.ScrollView) page;
            if (sv.getChildCount() == 0) {
                return page.getMeasuredHeight();
            }
            View col = sv.getChildAt(0);
            if (!(col instanceof
                    android.widget.LinearLayout)) {
                return page.getMeasuredHeight();
            }
            android.widget.LinearLayout ll =
                    (android.widget.LinearLayout) col;
            String kind = cur < kinds.size()
                    ? kinds.get(cur) : "";
            boolean textPage = "morning".equals(kind)
                    || "digest".equals(kind)
                    || "weekly".equals(kind);
            int h = ll.getPaddingTop()
                    + ll.getPaddingBottom();
            int n = ll.getChildCount();
            int used = 0;
            for (int i = 0; i < n && used < 2; i++) {
                View c = ll.getChildAt(i);
                int wgt = 1;
                Object tg = c.getTag();
                if (tg instanceof Integer) {
                    wgt = Math.max(1,
                            ((Integer) tg).intValue());
                }
                if (used > 0 && used + wgt > 2) {
                    break;
                }
                int ch = c.getMeasuredHeight();
                if (textPage && i == 1
                        && c instanceof
                                android.widget.TextView) {
                    int lh = ((android.widget.TextView) c)
                            .getLineHeight();
                    if (lh > 0) {
                        ch = Math.min(ch, lh * 2);
                    }
                }
                h += ch;
                android.view.ViewGroup.LayoutParams clp =
                        c.getLayoutParams();
                if (clp instanceof
                        android.view.ViewGroup
                                .MarginLayoutParams) {
                    android.view.ViewGroup
                            .MarginLayoutParams mlp =
                            (android.view.ViewGroup
                                    .MarginLayoutParams) clp;
                    h += mlp.topMargin
                            + mlp.bottomMargin;
                }
                used += wgt;
            }
            return h;
        }

        void setPages(java.util.List<View> views,
                java.util.List<String> pageKinds,
                int initial) {
            kinds.clear();
            kinds.addAll(pageKinds);
            pageCount = views.size();
            cur = pageCount == 0 ? 0
                    : Math.max(0, Math.min(initial,
                            pageCount - 1));
            for (View v : views) {
                track.addView(v,
                        new android.widget.LinearLayout.LayoutParams(
                                0, android.widget.LinearLayout
                                        .LayoutParams.MATCH_PARENT));
            }
            if (pageCount <= 1) {
                dots.setVisibility(GONE);
            }
            buildDots();
        }

        private void buildDots() {
            dots.removeAllViews();
            for (int i = 0; i < pageCount; i++) {
                final int idx = i;
                android.widget.FrameLayout wrap =
                        new android.widget.FrameLayout(app);
                wrap.setLayoutParams(
                        new android.widget.LinearLayout.LayoutParams(
                                dp(18), dp(14)));
                View dot = new View(app);
                android.widget.FrameLayout.LayoutParams dlp =
                        new android.widget.FrameLayout.LayoutParams(
                                dp(i == cur ? 14 : 6), dp(6));
                dlp.gravity = Gravity.CENTER;
                dot.setLayoutParams(dlp);
                GradientDrawable g = new GradientDrawable();
                g.setColor(i == cur
                        ? (lpWhite()
                                ? Color.rgb(217, 147, 13)
                                : Color.rgb(255, 217, 138))
                        : Color.argb(90, 150, 150, 150));
                g.setCornerRadius(dp(3));
                dot.setBackground(g);
                wrap.addView(dot);
                wrap.setOnClickListener(
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                goTo(idx, true);
                            }
                        });
                dots.addView(wrap);
            }
        }

        private void goTo(int idx, boolean animate) {
            if (pageCount == 0) {
                return;
            }
            cur = Math.max(0, Math.min(idx, pageCount - 1));
            if (pageW > 0) {
                if (animate) {
                    track.animate()
                            .translationX(-cur * pageW)
                            .setDuration(180).start();
                } else {
                    track.setTranslationX(-cur * pageW);
                }
            }
            buildDots();
            if (cur < kinds.size()) {
                lightPagerCurKind = kinds.get(cur);
            }
            // v745: 高度随当前页内容自适应——翻页后
            // 重新量高（min(条数, 2) 行口径）。
            requestLayout();
        }

        @Override
        protected void onLayout(boolean changed, int l,
                int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            int w = viewport.getWidth();
            if (w > 0 && w != pageW && pageCount > 0) {
                pageW = w;
                android.view.ViewGroup.LayoutParams tlp =
                        track.getLayoutParams();
                tlp.width = pageW * pageCount;
                track.setLayoutParams(tlp);
                for (int i = 0; i < track.getChildCount();
                        i++) {
                    View child = track.getChildAt(i);
                    android.view.ViewGroup.LayoutParams clp =
                            child.getLayoutParams();
                    if (clp.width != pageW) {
                        clp.width = pageW;
                        child.setLayoutParams(clp);
                    }
                }
                track.setTranslationX(-cur * pageW);
            }
        }

        @Override
        public boolean onInterceptTouchEvent(
                android.view.MotionEvent ev) {
            if (pageCount <= 1 || pageW <= 0) {
                return false;
            }
            switch (ev.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    downY = ev.getY();
                    claimed = false;
                    break;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (!claimed) {
                        float dx = ev.getX() - downX;
                        float dy = ev.getY() - downY;
                        if (Math.abs(dx) > dp(10)
                                && Math.abs(dx)
                                        > Math.abs(dy) * 1.2f) {
                            claimed = true;
                            startTx = track
                                    .getTranslationX();
                            downX = ev.getX();
                            return true;
                        }
                    }
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    claimed = false;
                    break;
                default:
                    break;
            }
            return claimed;
        }

        @Override
        public boolean onTouchEvent(
                android.view.MotionEvent ev) {
            if (pageCount <= 1 || pageW <= 0) {
                return false;
            }
            switch (ev.getActionMasked()) {
                case android.view.MotionEvent.ACTION_MOVE:
                    float tx = startTx
                            + (ev.getX() - downX);
                    float min = -(pageCount - 1) * pageW;
                    if (tx > 0) {
                        tx = tx / 3f;
                    } else if (tx < min) {
                        tx = min + (tx - min) / 3f;
                    }
                    track.setTranslationX(tx);
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    int target = Math.round(
                            -track.getTranslationX()
                                    / (float) pageW);
                    claimed = false;
                    goTo(target, true);
                    return true;
                default:
                    break;
            }
            return claimed;
        }
    }

    /** v742: 分页器页表——按内容存在建页，页序按各
     * 页内容最新时间戳从新到旧（wei 定：谁是最新的
     * 就显示谁）；同刻并列按行程→下载→早报→昨日
     * 回顾→周总结的固定次序（稳定排序）。
     * v745: wei 定「音乐卡单独」——音乐退出分页区，
     * 恢复独立卡（见 rebuildLightPanelRows），页表
     * 只剩行程/下载/早报/昨日回顾/周总结五类。
     * v751: wei 定「火车票这个单独站了2行之后其他
     * 的就不要和他一起占了」+「机票也设计一下，也
     * 是2行」——能解出区间的火车票/航段的机票各自
     * 独占一页（带卡、按自己的时间戳参与排序）；
     * 其余行程条目（解不出区间的票、快递/账单卡、
     * 独立取件码）合为一页「trip」，时间戳取其内
     * 最新条目；只有票时不出空的其余行程页，反之
     * 亦然。
     * v753: wei 定「都设计成2行吧」+ 预览点准——快
     * 递（公司+单号齐）、账单（解得出金额）也各独
     * 占一页；未并入卡的码条目（取件/取餐/验证码）
     * 各独占一页（pagerCodeSolo）；其余行程页只剩
     * 解不出关键字段的杂项退回。 */
    private java.util.List<PagerSpec> collectPagerPages() {
        java.util.List<PagerSpec> list =
                new java.util.ArrayList<>();
        long tripAt = 0;
        boolean hasTrip = false;
        if (FeatureFlags.infoCards) {
            for (InfoParse.Card ic
                    : lightInfoCards.values()) {
                long at = Math.max(ic.createdAt,
                        ic.codeTime);
                String solo = pagerCardSoloKind(ic);
                if (solo != null) {
                    list.add(new PagerSpec(solo, at,
                            ic));
                } else {
                    hasTrip = true;
                    tripAt = Math.max(tripAt, at);
                }
            }
        }
        for (NotifData d : lightStack) {
            if (pagerCodeSolo(d)) {
                list.add(new PagerSpec("code",
                        d.postTime, d));
            } else if (d != null && d.code != null
                    && !isCodeMergedIntoCard(d)) {
                hasTrip = true;
                tripAt = Math.max(tripAt, d.postTime);
            }
        }
        if (hasTrip) {
            list.add(new PagerSpec("trip", tripAt));
        }
        if (!lightDownloads.isEmpty()) {
            list.add(new PagerSpec("download",
                    lightDlLatestAt));
        }
        if (lightMorningBody != null
                && !lightMorningSeen
                && !lightMorningGone) {
            list.add(new PagerSpec("morning",
                    lightMorningAtMs));
        }
        if (lightMorningDigest != null
                && !lightMorningDigest.isEmpty()
                && !lightMorningDigestGone) {
            list.add(new PagerSpec("digest",
                    lightMorningAtMs));
        }
        if (lightMorningWeekly != null
                && !lightMorningWeekly.isEmpty()
                && !lightMorningWeeklyGone) {
            list.add(new PagerSpec("weekly",
                    lightMorningAtMs));
        }
        java.util.Collections.sort(list,
                new java.util.Comparator<PagerSpec>() {
                    @Override
                    public int compare(PagerSpec a,
                            PagerSpec b) {
                        return Long.compare(b.at, a.at);
                    }
                });
        return list;
    }

    /** v742: 今日卡中段（分页摆法）——有页时是分
     * 页器（默认停最新页，本次开面板期间手动停留
     * 过的页优先）。
     * v745: 高度不钉死（wei：「不钉死了」）——中段
     * 随内容自适应：分页器总高按当前页 min(条数,
     * 2) 行量（见 LightPagerView.onMeasure），卡总
     * 高随内容浮动、不留空。
     * v748: 空态口径（wei：「没有东西的话，这里就
     * 缩到摘要卡吧」）——一页都没有时整段不渲染、
     * 返回 null，清闲版填充文案下线；调用方据 null
     * 不挂区，今日卡缩到头部+今日一句为止。 */
    private View buildLightTodayZone(
            java.util.List<PagerSpec> pages, String[] w,
            int ink, int faint) {
        lightPagerMorningBuilt = false;
        android.widget.LinearLayout.LayoutParams zoneLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        if (pages == null || pages.isEmpty()) {
            return null;
        }
        java.util.List<View> views =
                new java.util.ArrayList<>();
        java.util.List<String> kinds =
                new java.util.ArrayList<>();
        int initial = 0;
        for (int i = 0; i < pages.size(); i++) {
            PagerSpec sp = pages.get(i);
            kinds.add(sp.key);
            if (sp.key.equals(lightPagerCurKind)) {
                initial = i;
            }
            if ("morning".equals(sp.kind)) {
                lightPagerMorningBuilt = true;
            }
            views.add(buildPagerPage(sp, ink, faint));
        }
        LightPagerView pager = new LightPagerView();
        pager.setLayoutParams(zoneLp);
        pager.setPages(views, kinds, initial);
        FileLog.i("Light pager pages=" + kinds
                + " initial=" + initial);
        return pager;
    }

    private View buildPagerPage(PagerSpec sp, int ink,
            int faint) {
        if ("train".equals(sp.kind)) {
            // v751: 火车票独占一页——票面本身就是整页，
            // 不套 ScrollView，分页器按它自身高度量。
            return buildPagerTrainTicket(sp.card, ink,
                    faint);
        }
        if ("flight".equals(sp.kind)) {
            // v751: 机票同等待遇，独占一页。
            return buildPagerFlightTicket(sp.card, ink,
                    faint);
        }
        if ("courier".equals(sp.kind)) {
            // v753: 快递独占一页（预览点准的两行版）。
            return buildPagerCourierPage(sp.card, ink,
                    faint);
        }
        if ("bill".equals(sp.kind)) {
            // v753: 账单独占一页（同上）。
            return buildPagerBillPage(sp.card, ink,
                    faint);
        }
        if ("movie".equals(sp.kind)) {
            // v766: 电影票独占一页——走车票骨架
            // （wei 定：所有票类一律车票那种）。
            return buildPagerMovieTicket(sp.card, ink,
                    faint);
        }
        if ("show".equals(sp.kind)) {
            // v774: 演出票独占一页——同走车票骨架。
            return buildPagerShowTicket(sp.card, ink,
                    faint);
        }
        if ("bus".equals(sp.kind)) {
            // v774: 汽车票独占一页——同走车票骨架。
            return buildPagerBusTicket(sp.card, ink,
                    faint);
        }
        if ("ticket".equals(sp.kind)) {
            // v774: 门票独占一页——同走车票骨架。
            return buildPagerGateTicket(sp.card, ink,
                    faint);
        }
        if ("code".equals(sp.kind)) {
            // v753: 码条目独占一页（取件/取餐/验证
            // 码同图纸，页内按种类分支）。
            return buildPagerCodePage(sp.codeEntry,
                    ink, faint);
        }
        if ("trip".equals(sp.kind)) {
            return buildPagerTripPage(ink, faint);
        }
        if ("download".equals(sp.kind)) {
            return buildPagerDownloadPage();
        }
        if ("morning".equals(sp.kind)) {
            return buildPagerMorningPage();
        }
        if ("digest".equals(sp.kind)) {
            return buildPagerDigestPage();
        }
        return buildPagerWeeklyPage();
    }

    /** v742: 音乐页——独立音乐卡的紧凑版（封面/歌
     * 名/歌手跑马灯/歌词行/进度/纯字形五键），活引
     * 用与 tick 共用同一套 lightMusic* 字段，行为与
     * 独立卡一致。 */
    private View buildPagerMusicPage() {
        android.widget.LinearLayout page =
                new android.widget.LinearLayout(app);
        page.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        page.setPadding(dp(2), dp(2), dp(2), 0);
        android.widget.LinearLayout top =
                new android.widget.LinearLayout(app);
        top.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.ImageView art =
                new android.widget.ImageView(app);
        android.graphics.Bitmap artBmp = lightMusicArt != null
                ? lightMusicArt
                : (lightMusicData != null
                        ? lightMusicData.largeIcon : null);
        if (artBmp != null) {
            art.setImageBitmap(artBmp);
            art.setScaleType(
                    android.widget.ImageView.ScaleType
                            .CENTER_CROP);
        } else {
            android.graphics.drawable.Drawable dr =
                    lightMusicData != null
                            ? lightAppIcon(lightMusicData.pkg,
                                    lightMusicData)
                            : null;
            if (dr != null) {
                art.setImageDrawable(dr);
            }
        }
        art.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        dp(38), dp(38)));
        top.addView(art);
        android.widget.LinearLayout mid =
                new android.widget.LinearLayout(app);
        mid.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams midLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        1f);
        midLp.leftMargin = dp(10);
        mid.setLayoutParams(midLp);
        android.widget.TextView title =
                new android.widget.TextView(app);
        title.setText(lightMusicTitle != null
                ? lightMusicTitle : "");
        title.setTextSize(13);
        title.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        title.setTextColor(lpWhite()
                ? Color.rgb(15, 23, 42) : Color.WHITE);
        title.setSingleLine(true);
        applyLightScroll(title);
        mid.addView(title);
        android.widget.TextView artist =
                new android.widget.TextView(app);
        artist.setText(lightMusicArtist != null
                ? lightMusicArtist : "");
        artist.setTextSize(11);
        artist.setTextColor(lpTextC());
        artist.setSingleLine(true);
        applyLightScroll(artist);
        mid.addView(artist);
        lightMusicLyricView =
                new android.widget.TextView(app);
        lightMusicLyricView.setText(lightMusicLyric != null
                ? lightMusicLyric : "");
        lightMusicLyricView.setTextSize(11);
        lightMusicLyricView.setTextColor(lpWhite()
                ? Color.rgb(71, 85, 105)
                : Color.argb(200, 255, 255, 255));
        lightMusicLyricView.setSingleLine(true);
        lightMusicLyricView.setEllipsize(
                android.text.TextUtils.TruncateAt.MARQUEE);
        lightMusicLyricView.setMarqueeRepeatLimit(-1);
        lightMusicLyricView.setSelected(true);
        lightMusicLyricView.setVisibility(
                lightMusicLyric != null
                        && !lightMusicLyric.isEmpty()
                        ? View.VISIBLE : View.GONE);
        mid.addView(lightMusicLyricView);
        top.addView(mid);
        final int tint = lightArtTint(artBmp);
        lightMusicFavBtn = buildLightMusicBtn(
                LightMusicBtn.FAV, tint, dp(32));
        lightMusicFavBtn.setFavorite(lightMusicFavorite);
        lightMusicFavBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        onLightMusicFavTap();
                    }
                });
        top.addView(lightMusicFavBtn);
        page.addView(top);
        if (lightMusicDurMs > 0) {
            android.widget.LinearLayout prog =
                    new android.widget.LinearLayout(app);
            prog.setOrientation(
                    android.widget.LinearLayout.HORIZONTAL);
            prog.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.LinearLayout.LayoutParams progLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            progLp.topMargin = dp(5);
            prog.setLayoutParams(progLp);
            lightMusicBar = new android.widget.ProgressBar(
                    app, null,
                    android.R.attr.progressBarStyleHorizontal);
            lightMusicBar.setMax((int) Math.min(
                    lightMusicDurMs, Integer.MAX_VALUE));
            lightMusicBar.setProgress((int) Math.min(
                    Math.max(lightMusicPosMs, 0),
                    Integer.MAX_VALUE));
            prog.addView(lightMusicBar,
                    new android.widget.LinearLayout.LayoutParams(
                            0, android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            1f));
            lightMusicTime = new android.widget.TextView(app);
            lightMusicTime.setTextSize(10);
            lightMusicTime.setTextColor(lpTextC());
            android.widget.LinearLayout.LayoutParams timeLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            timeLp.leftMargin = dp(8);
            lightMusicTime.setLayoutParams(timeLp);
            prog.addView(lightMusicTime);
            page.addView(prog);
        }
        android.widget.LinearLayout ctrls =
                new android.widget.LinearLayout(app);
        ctrls.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        ctrls.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams ctrLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        ctrLp.topMargin = dp(3);
        ctrls.setLayoutParams(ctrLp);
        ctrls.addView(lightCtrlSpacer());
        LightMusicBtn prevBtn = buildLightMusicBtn(
                LightMusicBtn.PREV, tint, dp(30));
        prevBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        FileLog.i("Light music action prev");
                        sendMusicControl("prev", -1);
                    }
                });
        ctrls.addView(prevBtn);
        lightMusicPlayBtn = buildLightMusicBtn(
                LightMusicBtn.TOGGLE, tint, dp(34));
        android.widget.LinearLayout.LayoutParams playLp =
                (android.widget.LinearLayout.LayoutParams)
                        lightMusicPlayBtn.getLayoutParams();
        playLp.leftMargin = dp(8);
        playLp.rightMargin = dp(8);
        lightMusicPlayBtn.setLayoutParams(playLp);
        lightMusicPlayBtn.setPlaying(lightMusicPlaying);
        lightMusicPlayBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        FileLog.i("Light music action toggle");
                        sendMusicControl("toggle", -1);
                    }
                });
        ctrls.addView(lightMusicPlayBtn);
        LightMusicBtn nextBtn = buildLightMusicBtn(
                LightMusicBtn.NEXT, tint, dp(30));
        nextBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        FileLog.i("Light music action next");
                        sendMusicControl("next", -1);
                    }
                });
        ctrls.addView(nextBtn);
        ctrls.addView(lightCtrlSpacer());
        lightMusicLyricBtn = buildLightMusicBtn(
                LightMusicBtn.LYRIC, tint, dp(30));
        lightMusicLyricBtn.setActive(lightLyricFollow);
        lightMusicLyricBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        onLightLyricToggle();
                    }
                });
        ctrls.addView(lightMusicLyricBtn);
        page.addView(ctrls);
        updateLightMusicProgressViews();
        return page;
    }

    private static int tripGroup(InfoParse.Card ic) {
        if ("train".equals(ic.kind)
                || "flight".equals(ic.kind)) {
            return 0;
        }
        if ("courier".equals(ic.kind)) {
            return 1;
        }
        return 2;
    }

    /** v742: 行程页——信息卡与取件码统一归到这里，
     * 紧凑行呈现：独立码在前（栈序新到旧），票按发
     * 车/起飞时间近者优先，快递/账单随后。页内纵
     * 向可滚。
     * v748: 火车票改 B 票面式并抽组置顶，取件码/机
     * 票等其余条目排在票组下方。
     * v751: 拆开（wei：「火车票这个单独站了2行之
     * 后其他的就不要和他一起占了」「机票也设计一
     * 下，也是2行」）——能解出区间/航段的火车票与
     * 机票已各自独占外层分页一页（见 collectPager
     * Pages），本页只剩其余行程条目：独立码在前，
     * 解不出的票与快递/账单卡随后，纵排、两行口
     * 径、超了页内滚，都不变。 */
    private View buildPagerTripPage(int ink, int faint) {
        int chipBg = lpWhite() ? Color.argb(14, 0, 0, 0)
                : Color.argb(24, 255, 255, 255);
        android.widget.LinearLayout col =
                new android.widget.LinearLayout(app);
        col.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        java.util.List<InfoParse.Card> cards =
                new java.util.ArrayList<>();
        if (FeatureFlags.infoCards) {
            cards.addAll(lightInfoCards.values());
        }
        java.util.Collections.sort(cards,
                new java.util.Comparator<InfoParse.Card>() {
                    @Override
                    public int compare(InfoParse.Card a,
                            InfoParse.Card b) {
                        int ga = tripGroup(a);
                        int gb = tripGroup(b);
                        if (ga != gb) {
                            return Integer.compare(ga, gb);
                        }
                        if (ga == 0) {
                            long ea = a.eventTime > 0
                                    ? a.eventTime
                                    : Long.MAX_VALUE;
                            long eb = b.eventTime > 0
                                    ? b.eventTime
                                    : Long.MAX_VALUE;
                            return Long.compare(ea, eb);
                        }
                        return Long.compare(b.createdAt,
                                a.createdAt);
                    }
                });
        java.util.List<InfoParse.Card> others =
                new java.util.ArrayList<>();
        for (InfoParse.Card ic : cards) {
            if (pagerCardSoloKind(ic) != null) {
                // v751/v753: 已独占成页，不在本页重复。
                continue;
            }
            others.add(ic);
        }
        for (NotifData d : lightStack) {
            if (d != null && d.code != null
                    && !isCodeMergedIntoCard(d)
                    && !pagerCodeSolo(d)) {
                col.addView(buildPagerCodeRow(d, ink,
                        faint));
            }
        }
        for (InfoParse.Card ic : others) {
            col.addView(buildPagerInfoRow(ic, ink, faint,
                    chipBg));
        }
        android.widget.ScrollView sv =
                new android.widget.ScrollView(app);
        sv.setFillViewport(true);
        sv.addView(col);
        return sv;
    }

    /** v742: 行程页里的独立码行——码卡的紧凑版：种
     * 类色片 + 柜号 + 大字码 + 出示/复制（行为沿用
     * 码卡），点行看原文。 */
    private View buildPagerCodeRow(final NotifData d,
            int ink, int faint) {
        final boolean masked = PrivacyMask.shouldMask(app);
        final int accent = lightCodeAccent(d);
        android.widget.LinearLayout box =
                new android.widget.LinearLayout(app);
        box.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        box.setPadding(dp(2), dp(5), dp(2), dp(5));
        android.widget.LinearLayout head =
                new android.widget.LinearLayout(app);
        head.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.TextView chip =
                new android.widget.TextView(app);
        chip.setText(lightCodeKind(d));
        chip.setTextSize(10.5f);
        chip.setTextColor(Color.WHITE);
        chip.setTypeface(chip.getTypeface(),
                android.graphics.Typeface.BOLD);
        chip.setPadding(dp(7), dp(2), dp(7), dp(2));
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setColor(accent);
        chipBg.setCornerRadius(dp(8));
        chip.setBackground(chipBg);
        head.addView(chip);
        if (d.cabinet != null && !d.cabinet.isEmpty()) {
            android.widget.TextView pill =
                    new android.widget.TextView(app);
            pill.setText("柜号 · " + d.cabinet);
            pill.setTextSize(11);
            pill.setTextColor(Color.rgb(34, 197, 94));
            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setColor(Color.argb(38, 34, 197, 94));
            pillBg.setCornerRadius(dp(999));
            pill.setBackground(pillBg);
            pill.setPadding(dp(9), dp(3), dp(9), dp(3));
            android.widget.LinearLayout.LayoutParams plp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            plp.leftMargin = dp(7);
            pill.setLayoutParams(plp);
            head.addView(pill);
        }
        android.widget.TextView ago =
                new android.widget.TextView(app);
        ago.setText(lightAgoText(d.postTime));
        ago.setTextSize(10.5f);
        ago.setTextColor(faint);
        android.widget.LinearLayout.LayoutParams agoLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        1f);
        ago.setGravity(Gravity.RIGHT);
        ago.setLayoutParams(agoLp);
        head.addView(ago);
        box.addView(head);
        android.widget.LinearLayout codeRow =
                new android.widget.LinearLayout(app);
        codeRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        codeRow.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams crLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        crLp.topMargin = dp(3);
        codeRow.setLayoutParams(crLp);
        android.widget.TextView code =
                new android.widget.TextView(app);
        code.setText(masked ? lightCodeMasked(d.code)
                : d.code);
        code.setTextSize(21);
        code.setTypeface(code.getTypeface(),
                android.graphics.Typeface.BOLD);
        code.setLetterSpacing(0.12f);
        code.setTextColor(ink);
        codeRow.addView(code,
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        1f));
        android.widget.TextView main =
                new android.widget.TextView(app);
        main.setText(d.isPickupCode ? "出示大码"
                : "复制" + lightCodeKind(d));
        main.setTextSize(12);
        main.setTextColor(Color.WHITE);
        main.setTypeface(main.getTypeface(),
                android.graphics.Typeface.BOLD);
        main.setGravity(Gravity.CENTER);
        GradientDrawable mainBg = new GradientDrawable();
        mainBg.setColor(accent);
        mainBg.setCornerRadius(dp(8));
        main.setBackground(mainBg);
        main.setPadding(dp(10), dp(6), dp(10), dp(6));
        codeRow.addView(main);
        android.widget.TextView orig =
                new android.widget.TextView(app);
        orig.setText("看原文");
        orig.setTextSize(12);
        orig.setTextColor(ink);
        orig.setGravity(Gravity.CENTER);
        GradientDrawable origBg = new GradientDrawable();
        origBg.setColor(Color.TRANSPARENT);
        origBg.setStroke(dp(1), lpWhite()
                ? Color.rgb(203, 213, 225)
                : Color.argb(120, 255, 255, 255));
        origBg.setCornerRadius(dp(8));
        orig.setBackground(origBg);
        orig.setPadding(dp(10), dp(6), dp(10), dp(6));
        android.widget.LinearLayout.LayoutParams orLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        orLp.leftMargin = dp(7);
        orig.setLayoutParams(orLp);
        codeRow.addView(orig);
        box.addView(codeRow);
        if (!lightPanelReadOnly) {
            main.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if (d.isPickupCode) {
                                showLightCodeStage(d);
                            } else {
                                copyCodeManual(d.code);
                            }
                        }
                    });
            orig.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            lightOpenItem(d);
                        }
                    });
            box.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            lightOpenItem(d);
                        }
                    });
        }
        return box;
    }

    /** v753: 快递卡并入码段（大字码 + 复制/出
     * 示）——行程紧凑行与快递票面页共用同一段构
     * 造，leftMarginDp 是码段左缩进（紧凑行 45、
     * 票面页 0）。卡没并入码时返回 null。 */
    private View buildMergedCodeSection(
            final InfoParse.Card ic, int ink,
            int leftMarginDp) {
        View section = null;
        if ("courier".equals(ic.kind) && ic.code != null
                && !ic.code.isEmpty()) {
            final boolean masked =
                    PrivacyMask.shouldMask(app);
            android.widget.LinearLayout codeRow =
                    new android.widget.LinearLayout(app);
            codeRow.setOrientation(
                    android.widget.LinearLayout.HORIZONTAL);
            codeRow.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.LinearLayout.LayoutParams crLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            crLp.topMargin = dp(3);
            crLp.leftMargin = dp(leftMarginDp);
            codeRow.setLayoutParams(crLp);
            android.widget.TextView big =
                    new android.widget.TextView(app);
            big.setText(masked ? "•• •• ••" : ic.code);
            big.setTextSize(20);
            big.setTypeface(big.getTypeface(),
                    android.graphics.Typeface.BOLD);
            big.setTextColor(ink);
            codeRow.addView(big,
                    new android.widget.LinearLayout.LayoutParams(
                            0, android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            1f));
            android.widget.TextView copy =
                    new android.widget.TextView(app);
            copy.setText("复制");
            copy.setTextSize(12);
            copy.setTextColor(Color.rgb(22, 163, 74));
            copy.setPadding(dp(8), dp(5), dp(8), dp(5));
            copy.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            copyCodeManual(
                                    mergedCodeData(ic).code);
                        }
                    });
            codeRow.addView(copy);
            android.widget.TextView show =
                    new android.widget.TextView(app);
            show.setText(masked ? "出示（已打码）"
                    : "出示大码");
            show.setTextSize(12);
            show.setTextColor(Color.WHITE);
            show.setTypeface(show.getTypeface(),
                    android.graphics.Typeface.BOLD);
            GradientDrawable showBg =
                    new GradientDrawable();
            showBg.setColor(Color.rgb(22, 163, 74));
            showBg.setCornerRadius(dp(8));
            show.setBackground(showBg);
            show.setPadding(dp(10), dp(5), dp(10), dp(5));
            show.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            showLightCodeStage(
                                    mergedCodeData(ic));
                        }
                    });
            codeRow.addView(show);
            section = codeRow;
        }
        return section;
    }

    /** v742: 行程页里的信息卡行——今日卡事件行的紧
     * 凑摆法（种类字片 + 标题/要点 + 右侧时间），点
     * 行打开源通知（沿用信息卡），行尾带「删除」
     * （沿用信息卡的删卡口径）；快递带并入码时在
     * 行下出紧凑码区（大字码 + 复制/出示）。 */
    private View buildPagerInfoRow(
            final InfoParse.Card ic, int ink, int faint,
            int chipBg) {
        android.widget.LinearLayout box =
                new android.widget.LinearLayout(app);
        box.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        box.setPadding(dp(2), dp(5), dp(2), dp(5));
        String chipText;
        String w1 = null;
        String w2 = null;
        if ("train".equals(ic.kind)) {
            chipText = "车";
            w1 = tripWhenText(ic);
            w2 = "发车";
        } else if ("flight".equals(ic.kind)) {
            chipText = "飞";
            w1 = tripWhenText(ic);
            w2 = "起飞";
        } else if ("courier".equals(ic.kind)) {
            chipText = "递";
        } else {
            chipText = "账";
            if (ic.eventTime > 0) {
                w1 = new java.text.SimpleDateFormat(
                        "M月d日", java.util.Locale.CHINA)
                        .format(new java.util.Date(
                                ic.eventTime));
                w2 = "到期";
            }
        }
        android.widget.LinearLayout row =
                buildTodayEventRow(chipText, ic.title,
                        ic.sub, null, w1, w2, ink, faint,
                        chipBg);
        row.addView(buildInfoDeleteView(ic));
        box.addView(row);
        if ("courier".equals(ic.kind)
                && ic.copyText != null) {
            android.widget.TextView cp =
                    new android.widget.TextView(app);
            cp.setText("复制单号 " + ic.copyText);
            cp.setTextSize(11.5f);
            cp.setTextColor(lpWhite()
                    ? Color.rgb(22, 163, 74)
                    : Color.rgb(74, 222, 128));
            cp.setPadding(dp(45), dp(2), 0, 0);
            cp.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            copyCodeManual(ic.copyText);
                        }
                    });
            box.addView(cp);
        }
        View mergedSection =
                buildMergedCodeSection(ic, ink, 45);
        if (mergedSection != null) {
            box.addView(mergedSection);
        }
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                NotifData src = findLightInfoSource(ic);
                if (src != null) {
                    dismissLightPanel();
                    lightOpenItem(src);
                }
            }
        });
        return box;
    }

    /** v748: 信息卡「删除」入口——紧凑行与火车票
     * 票面共用同一删卡口径（源通知进时光机、并入
     * 码联动、无源时本地摘卡撤提醒）。 */
    private android.widget.TextView buildInfoDeleteView(
            final InfoParse.Card ic) {
        android.widget.TextView del =
                new android.widget.TextView(app);
        del.setText("删除");
        del.setTextSize(11.5f);
        del.setTextColor(Color.rgb(220, 38, 38));
        del.setPadding(dp(8), dp(4), dp(2), dp(4));
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onInfoCardDelete(ic);
            }
        });
        return del;
    }

    /** v760: 删卡口径本体（v748 自 buildInfo-
     * DeleteView 的点击体抽出，删除键与票面
     * 「检票」键共用）——源通知进时光机、并入
     * 码联动、无源时本地摘卡撤提醒。 */
    private void onInfoCardDelete(
            final InfoParse.Card ic) {
        onInfoCardDelete(ic, false);
    }

    /** v810: viaCheck 区分两条共用删卡链的路——
     * 「检票」是消费动作（卡用掉了），维持 v769
     * 现状只记已删名单、不进时光机；删除键/删除
     * 签是「删掉」动作，记名单之外再存时光机快
     * 照当后悔药。 */
    private void onInfoCardDelete(
            final InfoParse.Card ic, boolean viaCheck) {
        // v769: 先记已删名单（映射还没拆，源 key
        // 收得全），再走下面的移除口径。
        noteInfoCardDeleted(ic);
        // v810: 快照必须在移除流程动手改卡（并入
        // 码联动会清码字段）之前存，深拷贝整卡。
        if (!viaCheck) {
            noteInfoCardTimeMachine(ic);
        }
        NotifData src = findLightInfoSource(ic);
        NotifData codeEntry = null;
        if (ic.codeSrcKey != null) {
            for (NotifData e : lightStack) {
                if (ic.codeSrcKey.equals(e.key)) {
                    codeEntry = e;
                    break;
                }
            }
        }
        if (codeEntry != null
                && codeEntry != src) {
            lightRemove(codeEntry);
            lightPushRecall(codeEntry);
        }
        if (src != null) {
            // v840: 先摘栈再进时光机（高-7，同上）。
            lightRemove(src);
            lightPushRecall(src);
        } else {
            lightInfoCards.remove(ic.id);
            java.util.Iterator<java.util.Map.Entry<
                    String, String>> it =
                    lightInfoKeyToId.entrySet()
                            .iterator();
            while (it.hasNext()) {
                if (it.next().getValue()
                        .equals(ic.id)) {
                    it.remove();
                }
            }
            if (ic.eventTime > 0) {
                sendInfoRemind(false, ic);
            }
            saveLightInfoCards();
        }
        refreshLightDot();
        if (lightPanelAdded
                && !lightPanelRecallMode) {
            rebuildLightPanelRows();
        }
    }

    /** v760: 票面座位行右端「检票」键——撕口
     * 小标签样式（虚线边圆角片，预览最终版点
     * 准，wei 定名「检票」）：点它即视为已检
     * 票、卡移除，走 onInfoCardDelete 同一删
     * 卡口径（含关联提醒撤销）。 */
    private android.widget.TextView buildTicketCheckView(
            final InfoParse.Card ic, int ink,
            final View face, final View stub,
            final View stamp,
            final java.util.concurrent.atomic
                    .AtomicBoolean busy) {
        android.widget.TextView chk =
                new android.widget.TextView(app);
        chk.setText("检票");
        chk.setTextSize(11.5f);
        chk.setTextColor(ink);
        chk.setSingleLine(true);
        chk.setPadding(dp(10), dp(3), dp(10), dp(3));
        android.graphics.drawable.GradientDrawable tab =
                new android.graphics.drawable
                        .GradientDrawable();
        tab.setCornerRadius(dp(4));
        tab.setColor(lpWhite()
                ? Color.argb(10, 0, 0, 0)
                : Color.argb(16, 255, 255, 255));
        tab.setStroke(dp(1), lpWhite()
                        ? Color.argb(90, 0, 0, 0)
                        : Color.argb(90, 255, 255, 255),
                dp(3), dp(2));
        chk.setBackground(tab);
        chk.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // v763: 先播检票动画再删卡；busy
                // 一次性标志防连点重复触发。
                if (!busy.compareAndSet(false, true)) {
                    return;
                }
                v.setEnabled(false);
                playTicketCheckAnim(ic, face, stub,
                        stamp);
            }
        });
        return chk;
    }

    /** v764: 给票面根 box 装「检票」键的透明扩
     * 展点击区（wei 01:44「把那个检票的点击范
     * 围加大一点」）：按 chk 在 box 坐标系里的
     * 实际位置外扩——左右各 10dp、上下各 9dp，
     * 总高不足 40dp 时上下再补齐——最后夹回票
     * 面范围内，挂 TouchDelegate 转发给 chk 本
     * 人：点的还是同一个键、走同一条 v763 动
     * 画 + onInfoCardDelete 移除链，busy 防连
     * 点不变。扩张区只占座位行右缘一小块：左扩
     * 10dp 只吃座位跑马灯的最右缘，不吞其主体；
     * 票面其余区域点下去仍是 box 本行开原通知。
     * 还没布局好（宽为 0）返回 false，调用方在
     * 下一次全局布局再试。 */
    private boolean installTicketCheckDelegate(
            View box, View chk) {
        if (box.getWidth() <= 0
                || chk.getWidth() <= 0) {
            return false;
        }
        android.graphics.Rect r =
                new android.graphics.Rect();
        chk.getHitRect(r);
        View p = (View) chk.getParent();
        while (p != null && p != box) {
            r.offset(p.getLeft(), p.getTop());
            android.view.ViewParent up = p.getParent();
            p = (up instanceof View) ? (View) up : null;
        }
        if (p != box) {
            return false;
        }
        r.left -= dp(10);
        r.right += dp(10);
        r.top -= dp(9);
        r.bottom += dp(9);
        int minH = dp(40);
        if (r.height() < minH) {
            int extra = minH - r.height();
            r.top -= extra / 2;
            r.bottom += extra - extra / 2;
        }
        if (r.left < 0) {
            r.left = 0;
        }
        if (r.top < 0) {
            r.top = 0;
        }
        if (r.right > box.getWidth()) {
            r.right = box.getWidth();
        }
        if (r.bottom > box.getHeight()) {
            r.bottom = box.getHeight();
        }
        box.setTouchDelegate(
                new android.view.TouchDelegate(r, chk));
        return true;
    }

    /** v763: 「已检票」红章——纯代码绘制（红
     * 色圆环 + 「已检票」三字 + 当天日期小字
     * 叠放），不引图片资源；整体预旋转 -12°、
     * 初始 1.6 倍 + 透明，待动画盖下。黑白双
     * 模式章都是红（白卡面上照样红）。 */
    private View buildTicketStamp() {
        int red = Color.rgb(220, 38, 38);
        android.widget.LinearLayout stamp =
                new android.widget.LinearLayout(app);
        stamp.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        stamp.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable ring =
                new android.graphics.drawable
                        .GradientDrawable();
        ring.setShape(android.graphics.drawable
                .GradientDrawable.OVAL);
        ring.setColor(Color.argb(14, 220, 38, 38));
        ring.setStroke(dp(2), red);
        stamp.setBackground(ring);
        android.widget.TextView t1 =
                new android.widget.TextView(app);
        t1.setText("已检票");
        t1.setTextSize(14);
        t1.setTextColor(red);
        t1.setTypeface(t1.getTypeface(),
                android.graphics.Typeface.BOLD);
        t1.setSingleLine(true);
        t1.setGravity(Gravity.CENTER);
        stamp.addView(t1);
        android.widget.TextView t2 =
                new android.widget.TextView(app);
        t2.setText(new java.text.SimpleDateFormat(
                "yyyy.MM.dd", java.util.Locale.CHINA)
                .format(new java.util.Date()));
        t2.setTextSize(7.5f);
        t2.setTextColor(red);
        t2.setSingleLine(true);
        t2.setGravity(Gravity.CENTER);
        stamp.addView(t2);
        stamp.setRotation(-12f);
        stamp.setAlpha(0f);
        stamp.setScaleX(1.6f);
        stamp.setScaleY(1.6f);
        stamp.setVisibility(View.INVISIBLE);
        return stamp;
    }

    /** v763: 检票动画本体（预览 jian-piao-
     * dong-hua-yu-lan，wei 01:44「可以」点
     * 准）：①存根沿撕线脱开——带 -11° 旋转向
     * 左下方滑出并淡出（约 430ms）；②几乎同
     * 时主体票面上斜盖红章「已检票」——110ms
     * 后从 1.6 倍带回弹缩到 1 倍砰地落下；
     * ③停顿约 350ms 后整卡淡出 + 微微上滑，
     * 随后走 onInfoCardDelete 完成移除（口径
     * 与 v760 一致）。总时长约 1.2s。移除至多
     * 执行一次：淡出 end action 与主线程兜底
     * 定时器共用一次性标志——面板在动画中被
     * 关掉/重建、视图动画被取消时，定时器保
     * 证移除落地且不重复，删卡异常也吞掉不
     * 带崩 SystemUI。 */
    private void playTicketCheckAnim(
            final InfoParse.Card ic, final View face,
            final View stub, final View stamp) {
        stub.animate()
                .translationX(-dp(24))
                .translationY(dp(30))
                .rotation(-11f)
                .alpha(0f)
                .setDuration(430)
                .setInterpolator(
                        new android.view.animation
                                .AccelerateInterpolator())
                .start();
        stamp.setVisibility(View.VISIBLE);
        stamp.animate()
                .alpha(1f).scaleX(1f).scaleY(1f)
                .setStartDelay(110)
                .setDuration(300)
                .setInterpolator(
                        new android.view.animation
                                .OvershootInterpolator(2.2f))
                .start();
        final java.util.concurrent.atomic.AtomicBoolean
                deleted = new java.util.concurrent
                        .atomic.AtomicBoolean(false);
        final Runnable del = new Runnable() {
            @Override
            public void run() {
                if (deleted.compareAndSet(false, true)) {
                    try {
                        // v810: 检票是消费、不进时光机。
                        onInfoCardDelete(ic, true);
                    } catch (Throwable t) {
                        // 面板已重建等场景下删卡
                        // 失败不能把 SystemUI 带崩。
                    }
                }
            }
        };
        face.animate()
                .alpha(0f).translationY(-dp(10))
                .setStartDelay(800)
                .setDuration(330)
                .withEndAction(del)
                .start();
        handler.postDelayed(del, 1600);
    }

    /** v748: 从火车票卡标题反解车次与区间——标题
     * 由 InfoParse 按「车次 次 · 出发 → 到达」拼，
     * 解不出（无「 次」/车次无数字）返回 null，调
     * 用方退回紧凑行。返回 [车次, 出发站, 到达站]，
     * 站名可为空串。 */
    private static String[] trainRouteOf(
            InfoParse.Card ic) {
        if (ic == null || ic.title == null) {
            return null;
        }
        String t = ic.title;
        int idx = t.indexOf(" 次");
        if (idx <= 0) {
            return null;
        }
        String no = t.substring(0, idx).trim();
        boolean digit = false;
        for (int i = 0; i < no.length(); i++) {
            if (Character.isDigit(no.charAt(i))) {
                digit = true;
                break;
            }
        }
        if (no.isEmpty() || !digit) {
            return null;
        }
        String from = "";
        String to = "";
        String rest = t.substring(idx + 2);
        if (rest.startsWith(" · ")) {
            String route = rest.substring(3);
            int arrow = route.indexOf(" → ");
            if (arrow >= 0) {
                from = route.substring(0, arrow)
                        .trim();
                to = route.substring(arrow + 3)
                        .trim();
            } else {
                from = route.trim();
            }
        }
        return new String[]{no, from, to};
    }

    /** v751: 从机票卡标题反解航班号与航段——标题
     * 由 InfoParse 按「航班号 · 出发 → 到达」拼，
     * 无航段（标题是「航班号 航班」）返回 null，
     * 调用方退回紧凑行。返回 [航班号, 出发地, 到
     * 达地]，两端地名都不能为空。 */
    private static String[] flightRouteOf(
            InfoParse.Card ic) {
        if (ic == null || ic.title == null) {
            return null;
        }
        String t = ic.title;
        int idx = t.indexOf(" · ");
        if (idx <= 0) {
            return null;
        }
        String no = t.substring(0, idx).trim();
        boolean digit = false;
        boolean letter = false;
        for (int i = 0; i < no.length(); i++) {
            char ch = no.charAt(i);
            if (Character.isDigit(ch)) {
                digit = true;
            }
            if (Character.isLetter(ch)) {
                letter = true;
            }
        }
        if (no.isEmpty() || !digit || !letter) {
            return null;
        }
        String route = t.substring(idx + 3);
        int arrow = route.indexOf(" → ");
        if (arrow < 0) {
            return null;
        }
        String from = route.substring(0, arrow)
                .trim();
        String to = route.substring(arrow + 3)
                .trim();
        if (from.isEmpty() || to.isEmpty()) {
            return null;
        }
        return new String[]{no, from, to};
    }

    /** v748: 车次首字母的车型词（G 高铁 / D 动车 /
     * C 城际 / Z 直达 / T 特快 / K 快速），纯数字车
     * 次与未知前缀返回 null、不硬凑。 */
    private static String trainTypeWord(String no) {
        if (no == null || no.isEmpty()) {
            return null;
        }
        switch (no.charAt(0)) {
            case 'G':
                return "高铁";
            case 'D':
                return "动车";
            case 'C':
                return "城际";
            case 'Z':
                return "直达";
            case 'T':
                return "特快";
            case 'K':
                return "快速";
            default:
                return null;
        }
    }

    /** v757: 票面撕线——存根与主体之间一条竖虚
     * 线，上下带半圆缺口（预览 huo-che-piao-yu-
     * ji-piao-piao-mian-zhong-she-ji 点准）。缺口
     * 用今日卡底色盖圆：撕线 View 贴票面上下边
     * （票面盒无竖内边距、由存根/主体列自带），
     * 圆心落在 View 上下边缘，画布只露内侧半圆，
     * 正好在票面脸上咬出缺口；票面自身带一层微
     * 提亮的脸（ticketFace），缺口才看得出来。 */
    private static class TearView extends View {
        private final android.graphics.Paint linePaint =
                new android.graphics.Paint(
                        android.graphics.Paint
                                .ANTI_ALIAS_FLAG);
        private final android.graphics.Paint notchPaint =
                new android.graphics.Paint(
                        android.graphics.Paint
                                .ANTI_ALIAS_FLAG);

        TearView(android.content.Context ctx) {
            super(ctx);
            float den = ctx.getResources()
                    .getDisplayMetrics().density;
            linePaint.setStyle(
                    android.graphics.Paint.Style.STROKE);
            linePaint.setStrokeWidth(1.5f * den);
            linePaint.setColor(lpWhite()
                    ? Color.argb(64, 0, 0, 0)
                    : Color.argb(64, 255, 255, 255));
            linePaint.setPathEffect(
                    new android.graphics.DashPathEffect(
                            new float[]{5f * den, 4f * den},
                            0));
            notchPaint.setStyle(
                    android.graphics.Paint.Style.FILL);
            notchPaint.setColor(lpWhite()
                    ? Color.WHITE
                    : Color.rgb(19, 28, 46));
        }

        @Override
        protected void onDraw(android.graphics.Canvas c) {
            float den = getResources()
                    .getDisplayMetrics().density;
            float cx = getWidth() / 2f;
            float r = 5f * den;
            c.drawLine(cx, 0, cx, getHeight(), linePaint);
            c.drawCircle(cx, 0, r, notchPaint);
            c.drawCircle(cx, getHeight(), r,
                    notchPaint);
        }
    }

    /** v765: 票面半块脸——存根/主体各带一块，
     * 拼合起来与 v757 一整块 ticketFace 同色同
     * 圆角（14dp）：外侧两角圆、接缝侧直切。
     * 填充走闭合路径；白模式描边沿外轮廓走不
     * 闭合路径（且内缩半个线宽，与整块时的
     * GradientDrawable 描边观感一致），接缝竖
     * 边天然不描——拼合不发重、撕开不留假边。
     * v763 检票动画只滑存根 View 时底色整块留
     * 下（wei 实测「票根背景没有撕开」），拆成
     * 两块后存根连底一起撕走、原位透出面板底。 */
    private static class TicketHalfDrawable
            extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint fillPaint =
                new android.graphics.Paint(
                        android.graphics.Paint
                                .ANTI_ALIAS_FLAG);
        private final android.graphics.Paint strokePaint;
        private final float radius;
        private final float strokeWidth;
        private final boolean stubSide;
        private final android.graphics.Path fillPath =
                new android.graphics.Path();
        private final android.graphics.Path strokePath =
                new android.graphics.Path();

        TicketHalfDrawable(int fillColor, int strokeColor,
                float radiusPx, float strokePx,
                boolean stubSide) {
            this.radius = radiusPx;
            this.strokeWidth = strokePx;
            this.stubSide = stubSide;
            fillPaint.setStyle(
                    android.graphics.Paint.Style.FILL);
            fillPaint.setColor(fillColor);
            if (strokeColor != 0) {
                strokePaint = new android.graphics.Paint(
                        android.graphics.Paint
                                .ANTI_ALIAS_FLAG);
                strokePaint.setStyle(
                        android.graphics.Paint.Style.STROKE);
                strokePaint.setStrokeWidth(strokePx);
                strokePaint.setColor(strokeColor);
            } else {
                strokePaint = null;
            }
        }

        @Override
        protected void onBoundsChange(
                android.graphics.Rect b) {
            super.onBoundsChange(b);
            buildPaths(b);
        }

        private void buildPaths(android.graphics.Rect b) {
            fillPath.reset();
            strokePath.reset();
            if (b.width() <= 0 || b.height() <= 0) {
                return;
            }
            traceOuter(fillPath, b.left, b.top,
                    b.right, b.bottom, radius);
            fillPath.close();
            if (strokePaint != null) {
                float in = strokeWidth / 2f;
                traceOuter(strokePath, b.left + in,
                        b.top + in, b.right - in,
                        b.bottom - in,
                        Math.max(1f, radius - in));
            }
        }

        /** 沿外轮廓走一圈（不闭合）：圆角只在外
         * 侧两角，接缝侧只经过上下两端点、不沿
         * 竖边走——描边沿此路画，接缝边不描。 */
        private void traceOuter(android.graphics.Path p,
                float l, float t, float rgt, float bot,
                float r) {
            if (stubSide) {
                p.moveTo(rgt, t);
                p.lineTo(l + r, t);
                p.arcTo(new android.graphics.RectF(
                        l, t, l + 2 * r, t + 2 * r),
                        -90, -90);
                p.lineTo(l, bot - r);
                p.arcTo(new android.graphics.RectF(
                        l, bot - 2 * r, l + 2 * r, bot),
                        180, -90);
                p.lineTo(rgt, bot);
            } else {
                p.moveTo(l, t);
                p.lineTo(rgt - r, t);
                p.arcTo(new android.graphics.RectF(
                        rgt - 2 * r, t, rgt, t + 2 * r),
                        -90, 90);
                p.lineTo(rgt, bot - r);
                p.arcTo(new android.graphics.RectF(
                        rgt - 2 * r, bot - 2 * r, rgt,
                        bot), 0, 90);
                p.lineTo(l, bot);
            }
        }

        @Override
        public void draw(android.graphics.Canvas c) {
            if (fillPath.isEmpty()) {
                buildPaths(getBounds());
            }
            c.drawPath(fillPath, fillPaint);
            if (strokePaint != null) {
                c.drawPath(strokePath, strokePaint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
            if (strokePaint != null) {
                strokePaint.setAlpha(alpha);
            }
            invalidateSelf();
        }

        @Override
        public void setColorFilter(
                android.graphics.ColorFilter cf) {
            fillPaint.setColorFilter(cf);
            if (strokePaint != null) {
                strokePaint.setColorFilter(cf);
            }
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat
                    .TRANSLUCENT;
        }
    }

    /** v765: 半块脸工厂——颜色/圆角与整块
     * ticketFace 完全一致（黑：微提亮深蓝；白：
     * 近白 + 31/255 黑描边），stubSide=true 给
     * 存根块（左圆右直）、false 给主体块。 */
    private TicketHalfDrawable ticketHalf(
            boolean stubSide) {
        if (lpWhite()) {
            return new TicketHalfDrawable(
                    Color.rgb(248, 250, 252),
                    Color.argb(31, 0, 0, 0),
                    dp(14), dp(1), stubSide);
        }
        return new TicketHalfDrawable(
                Color.rgb(25, 35, 55), 0,
                dp(14), 0, stubSide);
    }

    /** v757: 票面自身的脸——比今日卡底色微提一
     * 层，撕线缺口（今日卡底色）才咬得出来。
     * v765 起票面改用两块 ticketHalf 拼合，本
     * 方法保留备查。 */
    private android.graphics.drawable.GradientDrawable
            ticketFace() {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        if (lpWhite()) {
            bg.setColor(Color.rgb(248, 250, 252));
            bg.setStroke(dp(1),
                    Color.argb(31, 0, 0, 0));
        } else {
            bg.setColor(Color.rgb(25, 35, 55));
        }
        return bg;
    }

    /** v757: 航司小字——按航班号前两位的 IATA
     * 承运人代码查（航班号本身是 InfoParse 的解
     * 析结果，代码定航司是公开映射）；查不到返
     * 回 null，存根退回「航班」二字、不硬凑。 */
    private static String flightAirlineOf(String no) {
        if (no == null || no.length() < 2) {
            return null;
        }
        switch (no.substring(0, 2)) {
            case "CA":
                return "中国国航";
            case "MU":
                return "东方航空";
            case "CZ":
                return "南方航空";
            case "HU":
                return "海南航空";
            case "ZH":
                return "深圳航空";
            case "MF":
                return "厦门航空";
            case "3U":
                return "四川航空";
            case "SC":
                return "山东航空";
            case "9C":
                return "春秋航空";
            case "JD":
                return "首都航空";
            case "KN":
                return "联合航空";
            case "EU":
                return "成都航空";
            case "G5":
                return "华夏航空";
            case "PN":
                return "西部航空";
            case "GS":
                return "天津航空";
            case "8L":
                return "祥鹏航空";
            case "BK":
                return "奥凯航空";
            case "NS":
                return "河北航空";
            case "QW":
                return "青岛航空";
            case "DR":
                return "瑞丽航空";
            case "FU":
                return "福州航空";
            case "Y8":
                return "金鹏航空";
            case "GJ":
                return "长龙航空";
            default:
                return null;
        }
    }

    /** v757: 票面倒计时——与信息卡同一套算法，
     * 按当前时刻与绝对事件时间现算（重建即刷新、
     * 不漂）；verb = 发车 / 起飞。已过点走「时
     * 间：…（已过）」口径。v759：未过点的倒计
     * 时去掉「 · MM-dd HH:mm」日期尾巴（上面
     * 两行已有日期时间，尾巴纯冗余还挤宽）。 */
    private static String ticketCountdown(
            InfoParse.Card ic, String verb) {
        if (ic == null || ic.eventTime <= 0) {
            return null;
        }
        long diff = ic.eventTime
                - System.currentTimeMillis();
        if (diff <= 0) {
            // 已过点仍带具体时间（v759：只有这一
            // 支保留日期尾巴，方便对时间）。
            String when = new java.text
                    .SimpleDateFormat(
                    "MM-dd HH:mm",
                    java.util.Locale.CHINA)
                    .format(new java.util.Date(
                            ic.eventTime));
            return "时间：" + when + "（已过）";
        }
        long mins = diff / 60000L;
        String d = mins >= 1440
                ? (mins / 1440) + " 天 "
                        + (mins % 1440) / 60 + " 小时"
                : mins >= 60
                        ? (mins / 60) + " 小时 "
                                + (mins % 60) + " 分"
                        : mins + " 分钟";
        return "距" + verb + " " + d;
    }

    /** v757: 按字号/粗细量文字宽（px）。
     * v760: 量宽挪位机制整套删除后，仅剩存根
     * 大字防溢出量测在用。 */
    private float ticketTextWidth(String s, float sp,
            boolean bold) {
        android.graphics.Paint p =
                new android.graphics.Paint();
        p.setTextSize(sp * app.getResources()
                .getDisplayMetrics().scaledDensity);
        p.setTypeface(bold
                ? android.graphics.Typeface.DEFAULT_BOLD
                : android.graphics.Typeface.DEFAULT);
        return p.measureText(s);
    }




    /** v757: 站名——单行 + 面板通用跑马灯口径
     * （applyLightScroll：开关开时超宽自动滚、
     * 放得下静止，wei 00:29「站名那点可以用滚
     * 动播放」）。MATCH_PARENT 宽让跑马灯有界。 */
    private android.widget.TextView ticketNameTv(
            String name, int ink, boolean right) {
        android.widget.TextView tv =
                new android.widget.TextView(app);
        tv.setText(name);
        tv.setTextSize(16.5f);
        tv.setTextColor(ink);
        tv.setTypeface(tv.getTypeface(),
                android.graphics.Typeface.BOLD);
        tv.setSingleLine(true);
        if (right) {
            tv.setGravity(Gravity.RIGHT);
        }
        tv.setLayoutParams(
                new android.widget.LinearLayout
                        .LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT));
        applyLightScroll(tv);
        return tv;
    }

    /** v760: 火车票——车次/区间/日期/座位/
     * 检票口从卡面字段反解后交共用骨架
     * buildTicketFace（版式见其注释）；车型
     * 词按车次首字母推、查不到退「列车」。 */
    private View buildPagerTrainTicket(
            final InfoParse.Card ic, int ink, int faint) {
        String[] route = trainRouteOf(ic);
        String no = route[0];
        String from = route[1];
        String to = route[2];
        String date = null;
        String time = null;
        String seat = "";
        if (ic.sub != null) {
            java.util.regex.Matcher dm =
                    java.util.regex.Pattern.compile(
                            "(\\d{4}年\\d{1,2}月\\d{1,2}日"
                                    + "|\\d{1,2}月\\d{1,2}日)")
                            .matcher(ic.sub);
            if (dm.find()) {
                date = dm.group(1);
            }
            java.util.regex.Matcher tm =
                    java.util.regex.Pattern.compile(
                            "(\\d{1,2}:\\d{2})")
                            .matcher(ic.sub);
            if (tm.find()) {
                time = tm.group(1);
            }
            String[] segs = ic.sub.split(" · ");
            if (segs.length > 1) {
                StringBuilder sb = new StringBuilder();
                for (int i = 1; i < segs.length; i++) {
                    if (sb.length() > 0) {
                        sb.append(" · ");
                    }
                    sb.append(segs[i]);
                }
                seat = sb.toString();
            }
        }
        if (time == null && ic.eventTime > 0) {
            time = new java.text.SimpleDateFormat(
                    "HH:mm", java.util.Locale.CHINA)
                    .format(new java.util.Date(
                            ic.eventTime));
        }
        String gate = null;
        if (ic.extra != null) {
            for (String seg : ic.extra.split(" · ")) {
                String s2 = seg.trim();
                if (s2.startsWith("检票口")) {
                    String gv = s2.substring(3).trim();
                    gate = gv.isEmpty() ? null : gv;
                    break;
                }
            }
        }
        String weekday = ic.eventTime > 0
                ? new java.text.SimpleDateFormat(
                        "E", java.util.Locale.CHINA)
                        .format(new java.util.Date(
                                ic.eventTime))
                : null;
        String tw = trainTypeWord(no);
        return buildTicketFace(ic, ink, faint, no,
                tw != null ? tw : "列车", "检票口",
                gate, from, to, date, weekday, time,
                seat, "发车");
    }

    /** v760: 票面共用骨架（火车票/机票同图纸，
     * 预览 huo-che-piao-yu-ji-piao-piao-mian-
     * zai-she-ji-yu-lan-jian-ji-gu-jia-ban 最
     * 终版，wei 01:30「做出来」）——简洁骨架求
     * 稳：废 v757/v759 的量宽挪位机制（座位挪
     * 日期行、量测存根宽全删），票面宽随分页
     * 页宽（与摘要框同列同宽），存根定宽 74dp，
     * 主体普通纵向堆叠，没有任何一行会被量测
     * 判定挤没。存根四段：号大字 + 型/航司小
     * 字 + 日期词（琥珀）+ 检票口/登机口小字
     * （略强调，没解析到整段塌陷）；撕线沿
     * v757 TearView（虚线 + 上下缺口）。主体
     * 四行：①站名对排（超宽跑马灯）＋时间小
     * 字独立成行（v762；仅出发侧有解析时间，
     * 到达侧没解析、不排不编造）②日期行只放
     * 完整日
     * 期带星期 ③座位行（座位靠左、超宽同样跑
     * 马灯；右端撕口小标签「检票」，点它走删
     * 卡口径）④倒计时独占一行（琥珀、左对齐、
     * 现算）。卡高约 140dp，随内容自然撑起，
     * 分页器按页自身高度量、不裁。点票面打开
     * 源通知。v765: 卡面背景拆两块——存根单
     * 元（内容列 + 撕线）自带左半块、主体自带
     * 右半块（ticketHalf），检票动画滑存根单
     * 元连底一起撕走、原位透出面板底。 */
    private View buildTicketFace(
            final InfoParse.Card ic, int ink, int faint,
            String no, String typeWord,
            String gateLabel, String gate,
            String from, String to, String date,
            String weekday, String time, String seat,
            String verb) {
        String cd = ticketCountdown(ic, verb);
        int amber = lpWhite()
                ? Color.rgb(217, 147, 13)
                : Color.rgb(255, 217, 138);
        android.widget.LinearLayout box =
                new android.widget.LinearLayout(app);
        box.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        // v765: box 不再挂整块背景——背景拆给
        // 存根单元与主体各一块（ticketHalf），
        // 检票时存根连底一起撕走。
        // v763: 检票动画舞台——票面外包一层
        // FrameLayout 叠红章（章要压在主体上，
        // LinearLayout 叠不了层）；busy 是检票
        // 的一次性标志，防连点与动画中误触。
        final android.widget.FrameLayout face =
                new android.widget.FrameLayout(app);
        final View stamp = buildTicketStamp();
        final java.util.concurrent.atomic.AtomicBoolean
                checkBusy = new java.util.concurrent
                        .atomic.AtomicBoolean(false);
        // 盒内边距全归零（撕线缺口要贴票面上下
        // 边），由存根/主体列自带；原左侧 12dp
        // v765 起挪进存根列自己的左内边距。
        box.setPadding(0, 0, 0, 0);
        // 左存根内容列：号大字 + 型/航司 + 日期
        // 词 + 检票口/登机口，四段纵排。v765 起
        // 列宽 86dp = 内容 74dp + 左内边距 12dp
        // （原 box 的左内边距挪进来），内容区宽
        // 度与排版与拆背景前一模一样。
        android.widget.LinearLayout left =
                new android.widget.LinearLayout(app);
        left.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_HORIZONTAL
                | Gravity.CENTER_VERTICAL);
        left.setPadding(dp(12), dp(10), 0, dp(10));
        left.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        dp(86),
                        android.widget.LinearLayout
                                .LayoutParams.MATCH_PARENT));
        android.widget.TextView noTv =
                new android.widget.TextView(app);
        noTv.setText(no);
        // 定宽栏防溢出：大字按 22sp 量宽，真塞
        // 不下才等比收小（只收字号、不动结构）。
        float noSp = 22f;
        float noW = ticketTextWidth(no, 22f, true);
        float noAvail = dp(74) - dp(8);
        if (noW > noAvail) {
            noSp = Math.max(15f, 22f * noAvail / noW);
        }
        noTv.setTextSize(noSp);
        noTv.setTextColor(ink);
        noTv.setTypeface(noTv.getTypeface(),
                android.graphics.Typeface.BOLD);
        noTv.setSingleLine(true);
        noTv.setGravity(Gravity.CENTER);
        noTv.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT));
        left.addView(noTv);
        android.widget.TextView typeTv =
                new android.widget.TextView(app);
        typeTv.setText(typeWord);
        typeTv.setTextSize(11);
        typeTv.setTextColor(faint);
        android.widget.LinearLayout.LayoutParams typeLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT);
        typeLp.topMargin = dp(2);
        typeTv.setLayoutParams(typeLp);
        left.addView(typeTv);
        if (ic.eventTime > 0) {
            android.widget.TextView dayTv =
                    new android.widget.TextView(app);
            dayTv.setText(tripDayWord(ic.eventTime));
            dayTv.setTextSize(11);
            dayTv.setTextColor(amber);
            android.widget.LinearLayout.LayoutParams dayLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            dayLp.topMargin = dp(4);
            dayTv.setLayoutParams(dayLp);
            left.addView(dayTv);
        }
        if (gate != null) {
            android.widget.TextView gateTv =
                    new android.widget.TextView(app);
            gateTv.setText(gateLabel + " " + gate);
            gateTv.setTextSize(11);
            gateTv.setTextColor(ink);
            gateTv.setTypeface(gateTv.getTypeface(),
                    android.graphics.Typeface.BOLD);
            gateTv.setSingleLine(true);
            android.widget.LinearLayout.LayoutParams gateLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            gateLp.topMargin = dp(4);
            gateTv.setLayoutParams(gateLp);
            left.addView(gateTv);
        }
        // v765: 存根单元——内容列（86dp）+ 撕线
        // （13dp）打包进一个横向容器，自带存根
        // 半块背景（宽 99dp、右缘在撕线外侧直
        // 切）：检票动画滑走的就是这个单元，背
        // 景连底一起走、原位透出面板底成真缺
        // 口；拼合时与主体半块同色无缝，撕线缺
        // 口圆全落在存根块范围内、咬口观感不变。
        final android.widget.LinearLayout stubUnit =
                new android.widget.LinearLayout(app);
        stubUnit.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        stubUnit.setBackground(ticketHalf(true));
        stubUnit.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        dp(99),
                        android.widget.LinearLayout
                                .LayoutParams.MATCH_PARENT));
        stubUnit.addView(left);
        TearView tear = new TearView(app);
        tear.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        dp(13), android.widget.LinearLayout
                                .LayoutParams.MATCH_PARENT));
        stubUnit.addView(tear);
        box.addView(stubUnit);
        // 主体四行纵向堆叠，右内边距 12dp。
        android.widget.LinearLayout right =
                new android.widget.LinearLayout(app);
        right.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        right.setPadding(0, dp(10), dp(12), dp(10));
        // v765: 主体自带右半块背景（右圆左直，
        // 与存根块在 x=99dp 处拼合）。
        right.setBackground(ticketHalf(false));
        right.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        1f));
        // ① 站名行：出发左/到达右对排 + 中间小
        // 箭头；时间小字 v762 起独立成行（见下）。
        if (!from.isEmpty() || !to.isEmpty()) {
            android.widget.LinearLayout routeRow =
                    new android.widget.LinearLayout(app);
            routeRow.setOrientation(
                    android.widget.LinearLayout.HORIZONTAL);
            if (!from.isEmpty()) {
                android.widget.LinearLayout fromBlock =
                        new android.widget.LinearLayout(app);
                fromBlock.setOrientation(
                        android.widget.LinearLayout.VERTICAL);
                fromBlock.setLayoutParams(
                        new android.widget.LinearLayout.LayoutParams(
                                0, android.widget.LinearLayout
                                        .LayoutParams.WRAP_CONTENT,
                                1f));
                fromBlock.addView(
                        ticketNameTv(from, ink, false));
                routeRow.addView(fromBlock);
            }
            if (!from.isEmpty() && !to.isEmpty()) {
                android.widget.TextView arrow =
                        new android.widget.TextView(app);
                arrow.setText("→");
                arrow.setTextSize(15);
                arrow.setTextColor(faint);
                arrow.setPadding(dp(6), dp(2), dp(6), 0);
                routeRow.addView(arrow);
            }
            if (!to.isEmpty()) {
                android.widget.LinearLayout toBlock =
                        new android.widget.LinearLayout(app);
                toBlock.setOrientation(
                        android.widget.LinearLayout.VERTICAL);
                toBlock.setGravity(Gravity.RIGHT);
                toBlock.setLayoutParams(
                        new android.widget.LinearLayout.LayoutParams(
                                0, android.widget.LinearLayout
                                        .LayoutParams.WRAP_CONTENT,
                                1f));
                toBlock.addView(
                        ticketNameTv(to, ink, true));
                routeRow.addView(toBlock);
            }
            right.addView(routeRow);
            // v762: 时间小字独立成行——v760 把它
            // 塞在出发站名列里，列宽被站名占着，
            // 「02:51 起飞」比站名宽就折成两行
            // （wei 实测截图）。改成脱离站名列、
            // 自己一行吃满主体宽、singleLine 不
            // 拆，与出发站名左对齐；到达侧将来排
            // 到达时间同口径。仅出发侧有解析时间
            // 才排（到达侧不排、不编造，旧口径）。
            if (time != null && !from.isEmpty()) {
                android.widget.TextView ftTv =
                        new android.widget.TextView(app);
                ftTv.setText(time + " " + verb);
                ftTv.setTextSize(11.5f);
                ftTv.setTextColor(faint);
                ftTv.setSingleLine(true);
                android.widget.LinearLayout.LayoutParams ftLp =
                        new android.widget.LinearLayout.LayoutParams(
                                android.widget.LinearLayout
                                        .LayoutParams.MATCH_PARENT,
                                android.widget.LinearLayout
                                        .LayoutParams.WRAP_CONTENT);
                ftLp.topMargin = dp(2);
                ftTv.setLayoutParams(ftLp);
                right.addView(ftTv);
            }
        }
        // ② 日期行：只放完整日期带星期。
        if (date != null) {
            android.widget.TextView dTv =
                    new android.widget.TextView(app);
            dTv.setText(date + (weekday != null
                    ? " " + weekday : ""));
            dTv.setTextSize(12);
            dTv.setTextColor(faint);
            dTv.setSingleLine(true);
            android.widget.LinearLayout.LayoutParams dLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            dLp.topMargin = dp(7);
            dTv.setLayoutParams(dLp);
            right.addView(dTv);
        }
        // ③ 座位行：座位靠左（超宽跑马灯），右
        // 端「检票」撕口小标签。
        android.widget.LinearLayout seatRow =
                new android.widget.LinearLayout(app);
        seatRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        seatRow.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams seatLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT);
        seatLp.topMargin = dp(7);
        seatRow.setLayoutParams(seatLp);
        if (!seat.isEmpty()) {
            android.widget.TextView seatTv =
                    new android.widget.TextView(app);
            seatTv.setText(seat);
            seatTv.setTextSize(12.5f);
            seatTv.setTextColor(ink);
            seatTv.setTypeface(seatTv.getTypeface(),
                    android.graphics.Typeface.BOLD);
            seatTv.setSingleLine(true);
            applyLightScroll(seatTv);
            seatRow.addView(seatTv,
                    new android.widget.LinearLayout.LayoutParams(
                            0, android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            1f));
        } else {
            View sp = new View(app);
            seatRow.addView(sp,
                    new android.widget.LinearLayout.LayoutParams(
                            0, dp(1), 1f));
        }
        final android.widget.TextView checkView =
                buildTicketCheckView(ic, ink,
                        face, stubUnit, stamp, checkBusy);
        seatRow.addView(checkView);
        right.addView(seatRow);
        // ④ 倒计时行：独占一行，琥珀左对齐，现
        // 算（距发车/距起飞；已过走时间口径）。
        if (cd != null) {
            android.widget.TextView cdTv =
                    new android.widget.TextView(app);
            cdTv.setText(cd);
            cdTv.setTextSize(12);
            cdTv.setTextColor(amber);
            cdTv.setSingleLine(true);
            cdTv.setEllipsize(
                    android.text.TextUtils.TruncateAt.END);
            android.widget.LinearLayout.LayoutParams cdLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            cdLp.topMargin = dp(5);
            cdTv.setLayoutParams(cdLp);
            right.addView(cdTv);
        }
        box.addView(right);
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // v763: 检票动画进行中整卡点击
                // 不再响应（动画走完卡就移除）。
                if (checkBusy.get()) {
                    return;
                }
                NotifData src = findLightInfoSource(ic);
                if (src != null) {
                    dismissLightPanel();
                    lightOpenItem(src);
                }
            }
        });
        // v763: 票面装进动画舞台，红章叠在主体
        // 中部偏右（压在站名/座位一带），初始
        // 隐藏，点检票才盖下。
        face.addView(box,
                new android.widget.FrameLayout.LayoutParams(
                        android.widget.FrameLayout
                                .LayoutParams.MATCH_PARENT,
                        android.widget.FrameLayout
                                .LayoutParams.WRAP_CONTENT));
        android.widget.FrameLayout.LayoutParams stampLp =
                new android.widget.FrameLayout.LayoutParams(
                        dp(78), dp(78));
        stampLp.gravity = Gravity.CENTER_VERTICAL
                | Gravity.RIGHT;
        stampLp.rightMargin = dp(30);
        face.addView(stamp, stampLp);
        // v764: 「检票」键太小不好点（wei 01:44）
        // ——视觉尺寸不变，给票面根 box 挂
        // TouchDelegate 把键周围一圈透明区转发
        // 给它（装法见 installTicketCheckDelegate）。
        // 坐标要等布局完成才准：挂一次性全局布局
        // 监听，装成功才自摘，没布局好就等下一次。
        face.getViewTreeObserver()
                .addOnGlobalLayoutListener(
                        new android.view.ViewTreeObserver
                                .OnGlobalLayoutListener() {
                            @Override
                            public void onGlobalLayout() {
                                if (installTicketCheckDelegate(
                                        box, checkView)) {
                                    face.getViewTreeObserver()
                                            .removeOnGlobalLayoutListener(
                                                    this);
                                }
                            }
                        });
        return face;
    }

    /** v760: 机票——航班号/航段/日期/座位/
     * 登机口从卡面字段反解后交共用骨架
     * buildTicketFace（版式见其注释）；航司
     * 按 IATA 承运人代码推、查不到退「航班」。 */
    private View buildPagerFlightTicket(
            final InfoParse.Card ic, int ink, int faint) {
        String[] route = flightRouteOf(ic);
        String no = route[0];
        String from = route[1];
        String to = route[2];
        String date = null;
        String time = null;
        String gate = null;
        String seat = "";
        if (ic.sub != null) {
            java.util.regex.Matcher dm =
                    java.util.regex.Pattern.compile(
                            "(\\d{4}年\\d{1,2}月\\d{1,2}日"
                                    + "|\\d{1,2}月\\d{1,2}日)")
                            .matcher(ic.sub);
            if (dm.find()) {
                date = dm.group(1);
            }
            java.util.regex.Matcher tm =
                    java.util.regex.Pattern.compile(
                            "(\\d{1,2}:\\d{2})")
                            .matcher(ic.sub);
            if (tm.find()) {
                time = tm.group(1);
            }
            String[] segs = ic.sub.split(" · ");
            StringBuilder sb = new StringBuilder();
            for (int i = 1; i < segs.length; i++) {
                String s2 = segs[i].trim();
                if (s2.startsWith("登机口")) {
                    String gv = s2.substring(3).trim();
                    gate = gv.isEmpty() ? null : gv;
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append(" · ");
                }
                sb.append(segs[i]);
            }
            seat = sb.toString();
        }
        if (time == null && ic.eventTime > 0) {
            time = new java.text.SimpleDateFormat(
                    "HH:mm", java.util.Locale.CHINA)
                    .format(new java.util.Date(
                            ic.eventTime));
        }
        String weekday = ic.eventTime > 0
                ? new java.text.SimpleDateFormat(
                        "E", java.util.Locale.CHINA)
                        .format(new java.util.Date(
                                ic.eventTime))
                : null;
        String tw = flightAirlineOf(no);
        return buildTicketFace(ic, ink, faint, no,
                tw != null ? tw : "航班", "登机口",
                gate, from, to, date, weekday, time,
                seat, "起飞");
    }

    /** v753: 信息卡独占成页的种类判定——火车票/
     * 机票沿 v751（解出区间/航段），快递要公司 +
     * 单号齐（courierCompanyOf 非空），账单要标题
     * 里解得出金额；解不出的返回 null，调用方退
     * 回其余行程页走紧凑行。 */
    private static String pagerCardSoloKind(
            InfoParse.Card ic) {
        if (ic == null || ic.kind == null) {
            return null;
        }
        if ("train".equals(ic.kind)) {
            return trainRouteOf(ic) != null
                    ? "train" : null;
        }
        if ("flight".equals(ic.kind)) {
            return flightRouteOf(ic) != null
                    ? "flight" : null;
        }
        if ("courier".equals(ic.kind)) {
            return courierCompanyOf(ic) != null
                    ? "courier" : null;
        }
        if ("bill".equals(ic.kind)) {
            return billAmountOf(ic) != null
                    ? "bill" : null;
        }
        if ("movie".equals(ic.kind)) {
            // v766: 电影票独占一页——解析门已保证
            // 片名 + 开场时间齐，这里只复核两样在卡
            // 上还在（AI 补卡也走这道复核）。
            return ic.title != null
                    && !ic.title.isEmpty()
                    && ic.eventTime > 0 ? "movie" : null;
        }
        if ("show".equals(ic.kind)) {
            // v774: 演出票独占一页——复核口径同电影票。
            return ic.title != null
                    && !ic.title.isEmpty()
                    && ic.eventTime > 0 ? "show" : null;
        }
        if ("bus".equals(ic.kind)) {
            // v774: 汽车票独占一页——要解得出班次
            // 与双站（同机票口径）。
            return busRouteOf(ic) != null
                    ? "bus" : null;
        }
        if ("ticket".equals(ic.kind)) {
            // v774: 门票独占一页——复核口径同电影票
            // （只有日期的卡 eventTime 是当天 09:00，
            // 同样 > 0）。
            return ic.title != null
                    && !ic.title.isEmpty()
                    && ic.eventTime > 0 ? "ticket" : null;
        }
        return null;
    }

    /** v753: 快递公司名——标题由 InfoParse 按
     * 「公司 · 单号 X」拼，公司取「 · 」前段；没
     * 有单号（copyText 空）或标题没这结构返回
     * null（关键字段不齐，不独占成页）。 */
    private static String courierCompanyOf(
            InfoParse.Card ic) {
        if (ic == null || ic.copyText == null
                || ic.copyText.isEmpty()
                || ic.title == null) {
            return null;
        }
        int idx = ic.title.indexOf(" · ");
        if (idx <= 0) {
            return null;
        }
        String c = ic.title.substring(0, idx).trim();
        return c.isEmpty() ? null : c;
    }

    /** v753: 公司简称——剥「速运/速递/快递/物流」
     * 后缀（剥完至少剩 2 字才剥），左栏大字用。 */
    private static String courierShortName(
            String company) {
        if (company == null) {
            return null;
        }
        String[] suffixes = {"速运", "速递", "快递",
                "物流"};
        for (String s : suffixes) {
            if (company.endsWith(s)
                    && company.length() - s.length()
                            >= 2) {
                return company.substring(0,
                        company.length() - s.length());
            }
        }
        return company;
    }

    /** v753: 快递状态词——从卡面 sub（原文）里按
     * 终态优先找现成的状态短语，找不到返回 null、
     * 不硬凑。 */
    private static String courierStatusOf(
            InfoParse.Card ic) {
        if (ic == null || ic.sub == null) {
            return null;
        }
        String[] words = {"已签收", "已揽收", "派送中",
                "正在派送", "已派送", "运输中", "已到达",
                "已发货"};
        for (String w : words) {
            if (ic.sub.contains(w)) {
                return w;
            }
        }
        return null;
    }

    /** v753: 账单金额——标题里第一个 ¥ 金额（账
     * 单卡的关键字段），解不出返回 null。 */
    private static String billAmountOf(
            InfoParse.Card ic) {
        if (ic == null || ic.title == null) {
            return null;
        }
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile(
                        "[¥￥]\\s*[\\d,]+(?:\\.\\d+)?")
                        .matcher(ic.title);
        if (!m.find()) {
            return null;
        }
        return m.group().replace(" ", "");
    }

    /** v753: 码条目独占成页判定——未并入快递卡、
     * 码号非空的码条目（取件/取餐/验证码）都独占
     * 一页；并入卡的码随快递页走、不单出。 */
    private boolean pagerCodeSolo(NotifData d) {
        return d != null && d.code != null
                && !d.code.isEmpty()
                && !isCodeMergedIntoCard(d);
    }

    /** v753: 驿站名——从码通知原文里摘「X驿站」
     * （可带括号门店名），摘不到返回 null。 */
    /** v767: 驿站名摘取重写——旧正则 {2,10} 字前
     * 缀太贪：「您有一个包裹已到菜鸟驿站（小区东
     * 门店）」驿站前恰好 10 个字，整句被吞成站名
     * （wei 实测顶行变成原始标题、时间被挤没）。
     * 改两路：①品牌锚（菜鸟/兔喜等品牌词 + 驿站
     * + 可选括号门店名）；②引入语锚（已到/到达/
     * 送达/放在/位于之后到首个「驿站」的短段，限
     * 长且不含句读，再拼括号门店名）。都摘不到回
     * null，顶行退来源应用名。 */
    private static String codeStationOf(NotifData d) {
        String s = d.fullText();
        if (s == null) {
            return null;
        }
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile(
                        "((?:菜鸟|兔喜|妈妈|百世|邻里"
                                + "|京东|顺丰|中通|圆通"
                                + "|申通|韵达)"
                                + "[\\u4e00-\\u9fa5]{0,2}"
                                + "驿站"
                                + "(?:（[^）]{1,16}）"
                                + "|\\([^)]{1,16}\\))?)")
                        .matcher(s);
        if (m.find()) {
            return m.group(1);
        }
        int yz = s.indexOf("驿站");
        if (yz > 0) {
            String[] leads = {"已到", "到达", "送达",
                    "已放在", "放在", "位于"};
            int start = -1;
            for (String lead : leads) {
                int li = s.lastIndexOf(lead, yz);
                if (li >= 0) {
                    start = Math.max(start,
                            li + lead.length());
                }
            }
            if (start >= 0 && start < yz) {
                String seg = s.substring(start, yz + 2);
                java.util.regex.Matcher pm =
                        java.util.regex.Pattern.compile(
                                "^[（(]([^）)]{1,16})[）)]")
                                .matcher(s.substring(yz + 2));
                if (pm.find()) {
                    seg = seg + "（" + pm.group(1)
                            + "）";
                }
                if (seg.length() >= 3
                        && seg.length() <= 22
                        && !seg.contains("，")
                        && !seg.contains("。")
                        && !seg.contains("：")
                        && !seg.contains(":")) {
                    return seg;
                }
            }
        }
        return null;
    }

    /** v753: 货架位——原文里的「N号架N层」类写
     * 法，摘不到返回 null。 */
    private static String codeShelfOf(NotifData d) {
        String s = d.fullText();
        if (s == null) {
            return null;
        }
        String[] pats = {
                "(\\d{1,2}号架\\s*第?\\d{1,2}层)",
                "(\\d{1,2}架\\s*\\d{1,2}层)",
                "(第\\d{1,2}货架)"};
        for (String p : pats) {
            java.util.regex.Matcher m =
                    java.util.regex.Pattern.compile(p)
                            .matcher(s);
            if (m.find()) {
                return m.group(1);
            }
        }
        return null;
    }

    /** v753: 取餐口——原文里的取餐口/窗口写法，
     * 摘不到返回 null（柜号字段优先，见取餐页）。 */
    private static String mealCounterOf(NotifData d) {
        String s = d.fullText();
        if (s == null) {
            return null;
        }
        String[] pats = {
                "(取餐口[:：]?\\s*[0-9A-Za-z]{1,4}号?)",
                "(第\\d{1,2}取餐口)",
                "(\\d{1,2}号取餐窗口)"};
        for (String p : pats) {
            java.util.regex.Matcher m =
                    java.util.regex.Pattern.compile(p)
                            .matcher(s);
            if (m.find()) {
                return m.group(1);
            }
        }
        return null;
    }

    /** v753: 票面式左/右栏之间的竖分隔线（与火
     * 车票/机票页同款）。 */
    private View pagerTicketDivider() {
        View div = new View(app);
        div.setBackgroundColor(lpWhite()
                ? Color.argb(26, 0, 0, 0)
                : Color.argb(26, 255, 255, 255));
        android.widget.LinearLayout.LayoutParams divLp =
                new android.widget.LinearLayout.LayoutParams(
                        dp(1), android.widget.LinearLayout
                                .LayoutParams.MATCH_PARENT);
        divLp.leftMargin = dp(8);
        divLp.rightMargin = dp(10);
        div.setLayoutParams(divLp);
        return div;
    }

    /** v753: 票面式左栏——大字 + 种类小字，定宽
     * 竖排（与火车票 B 同构）。 */
    private android.widget.LinearLayout pagerLeftCol(
            String big, float bigSize, String kindWord,
            int widthDp, int ink, int faint) {
        android.widget.LinearLayout left =
                new android.widget.LinearLayout(app);
        left.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_HORIZONTAL);
        left.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        dp(widthDp),
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT));
        android.widget.TextView bigTv =
                new android.widget.TextView(app);
        bigTv.setText(big);
        bigTv.setTextSize(bigSize);
        bigTv.setTextColor(ink);
        bigTv.setTypeface(bigTv.getTypeface(),
                android.graphics.Typeface.BOLD);
        bigTv.setSingleLine(true);
        left.addView(bigTv);
        if (kindWord != null) {
            android.widget.TextView kindTv =
                    new android.widget.TextView(app);
            kindTv.setText(kindWord);
            kindTv.setTextSize(11);
            kindTv.setTextColor(faint);
            android.widget.LinearLayout.LayoutParams kLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            kLp.topMargin = dp(2);
            kindTv.setLayoutParams(kLp);
            left.addView(kindTv);
        }
        return left;
    }

    /** v753: 票面式右栏容器（竖排、占满剩余宽）。 */
    private android.widget.LinearLayout pagerRightCol() {
        android.widget.LinearLayout right =
                new android.widget.LinearLayout(app);
        right.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        right.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        1f));
        return right;
    }

    /** v753: 票面式页根（横排：左栏 | 分隔 | 右栏）。 */
    private android.widget.LinearLayout pagerTicketBox() {
        android.widget.LinearLayout box =
                new android.widget.LinearLayout(app);
        box.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        box.setPadding(dp(2), dp(6), dp(2), dp(6));
        return box;
    }

    /** v753: 票面式底部细行（横排居中对齐，上距
     * 7dp）——各页往里加自己的小字与入口。 */
    private android.widget.LinearLayout pagerBottomRow() {
        android.widget.LinearLayout botRow =
                new android.widget.LinearLayout(app);
        botRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        botRow.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams botLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        botLp.topMargin = dp(7);
        botRow.setLayoutParams(botLp);
        return botRow;
    }

    /** v753: 底部细行里的弹性占位。 */
    private View pagerSpacer() {
        View sp = new View(app);
        sp.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        0, 1, 1f));
        return sp;
    }

    /** v753: 信息卡页的点开行为（与火车票页同口
     * 径：打开源通知）。 */
    private void pagerCardOpenOnClick(
            android.widget.LinearLayout box,
            final InfoParse.Card ic) {
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                NotifData src = findLightInfoSource(ic);
                if (src != null) {
                    dismissLightPanel();
                    lightOpenItem(src);
                }
            }
        });
    }

    /** v753: 码页「删除」——与收纳行左滑删除同一
     * 口径（移除 + 进时光机 + 今日已处理计数）。 */
    private android.widget.TextView buildCodeDeleteView(
            final NotifData d) {
        android.widget.TextView del =
                new android.widget.TextView(app);
        del.setText("删除");
        del.setTextSize(11.5f);
        del.setTextColor(Color.rgb(220, 38, 38));
        del.setPadding(dp(8), dp(4), dp(2), dp(4));
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                lightRemove(d);
                lightPushRecall(d);
                noteTodayHandled(1);
                refreshLightDot();
                if (lightPanelAdded
                        && !lightPanelRecallMode) {
                    rebuildLightPanelRows();
                }
            }
        });
        return del;
    }

    /** v753: 快递票面页（预览 qi-ta-qia-pian 点
     * 准）——左栏公司简称大字；右栏上行运单尾号 +
     * 状态词、下行最新物流一句（卡面 sub 原文，
     * 最多两行）；已并入的取件码段仍排卡内底部
     * （v738 一票一卡老口径）；底部细行到达时间 +
     * 删除。字段有才排：状态词/物流句缺了整段不
     * 出。点卡打开源通知。 */
    private View buildPagerCourierPage(
            final InfoParse.Card ic, int ink, int faint) {
        String company = courierCompanyOf(ic);
        String shortName = courierShortName(company);
        String tail = ic.copyText.length() > 4
                ? ic.copyText.substring(
                        ic.copyText.length() - 4)
                : ic.copyText;
        String status = courierStatusOf(ic);
        android.widget.LinearLayout box =
                pagerTicketBox();
        box.addView(pagerLeftCol(shortName,
                shortName.length() <= 2 ? 22 : 17.5f,
                "快递", 64, ink, faint));
        box.addView(pagerTicketDivider());
        android.widget.LinearLayout right =
                pagerRightCol();
        android.widget.LinearLayout line1 =
                new android.widget.LinearLayout(app);
        line1.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        line1.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.TextView tailTv =
                new android.widget.TextView(app);
        tailTv.setText("运单尾号 " + tail);
        tailTv.setTextSize(15);
        tailTv.setTextColor(ink);
        tailTv.setTypeface(tailTv.getTypeface(),
                android.graphics.Typeface.BOLD);
        tailTv.setSingleLine(true);
        line1.addView(tailTv);
        if (status != null) {
            android.widget.TextView stTv =
                    new android.widget.TextView(app);
            stTv.setText(status);
            stTv.setTextSize(12.5f);
            stTv.setTextColor(Color.rgb(22, 163, 74));
            stTv.setTypeface(stTv.getTypeface(),
                    android.graphics.Typeface.BOLD);
            android.widget.LinearLayout.LayoutParams sLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            sLp.leftMargin = dp(8);
            stTv.setLayoutParams(sLp);
            line1.addView(stTv);
        }
        right.addView(line1);
        if (ic.sub != null && !ic.sub.isEmpty()) {
            android.widget.TextView subTv =
                    new android.widget.TextView(app);
            subTv.setText(ic.sub);
            subTv.setTextSize(13);
            subTv.setTextColor(ink);
            subTv.setMaxLines(2);
            subTv.setEllipsize(
                    android.text.TextUtils.TruncateAt.END);
            android.widget.LinearLayout.LayoutParams uLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            uLp.topMargin = dp(3);
            subTv.setLayoutParams(uLp);
            right.addView(subTv);
        }
        View mergedSection = buildMergedCodeSection(
                ic, ink, 0);
        if (mergedSection != null) {
            right.addView(mergedSection);
        }
        android.widget.LinearLayout botRow =
                pagerBottomRow();
        android.widget.TextView timeTv =
                new android.widget.TextView(app);
        timeTv.setText(new java.text.SimpleDateFormat(
                "M月d日 HH:mm", java.util.Locale.CHINA)
                .format(new java.util.Date(
                        ic.createdAt)));
        timeTv.setTextSize(11.5f);
        timeTv.setTextColor(faint);
        botRow.addView(timeTv);
        botRow.addView(pagerSpacer());
        botRow.addView(buildInfoDeleteView(ic));
        right.addView(botRow);
        box.addView(right);
        pagerCardOpenOnClick(box, ic);
        return box;
    }

    // ---------- v766 分页小工具 ----------

    /** v766: 分页时间口径——今天 HH:mm、昨天
     * HH:mm、再早 M月d日 HH:mm。 */
    private static String pagerTimeText(long ms) {
        if (ms <= 0) {
            return "";
        }
        java.util.Calendar c = java.util.Calendar
                .getInstance();
        c.setTimeInMillis(ms);
        java.util.Calendar now = java.util.Calendar
                .getInstance();
        boolean sameDay = c.get(
                java.util.Calendar.YEAR) == now.get(
                        java.util.Calendar.YEAR)
                && c.get(java.util.Calendar.DAY_OF_YEAR)
                        == now.get(java.util.Calendar
                                .DAY_OF_YEAR);
        now.add(java.util.Calendar.DAY_OF_YEAR, -1);
        boolean yday = c.get(java.util.Calendar.YEAR)
                == now.get(java.util.Calendar.YEAR)
                && c.get(java.util.Calendar.DAY_OF_YEAR)
                        == now.get(java.util.Calendar
                                .DAY_OF_YEAR);
        String hm = new java.text.SimpleDateFormat(
                "HH:mm", java.util.Locale.CHINA)
                .format(new java.util.Date(ms));
        if (sameDay) {
            return "今天 " + hm;
        }
        if (yday) {
            return "昨天 " + hm;
        }
        return new java.text.SimpleDateFormat(
                "M月d日 HH:mm", java.util.Locale.CHINA)
                .format(new java.util.Date(ms));
    }

    /** v766: 虚线分隔（早报附加段上方、取件码
     * 格口上方用），色与 pagerTicketDivider 同。 */
    private View pagerDashLine() {
        final int color = lpWhite()
                ? Color.argb(26, 0, 0, 0)
                : Color.argb(26, 255, 255, 255);
        View v = new View(app) {
            @Override
            protected void onDraw(
                    android.graphics.Canvas canvas) {
                super.onDraw(canvas);
                android.graphics.Paint p =
                        new android.graphics.Paint();
                p.setColor(color);
                p.setStrokeWidth(Math.max(1,
                        getHeight()));
                p.setPathEffect(
                        new android.graphics.DashPathEffect(
                                new float[]{dp(4), dp(3)},
                                0));
                float y = getHeight() / 2f;
                canvas.drawLine(0, y, getWidth(), y, p);
            }
        };
        return v;
    }

    /** v766: 验证码大码分组——6 位 3+3、8 位
     * 4+4，其余原样；打码时不分组（星号串）。 */
    private static String pagerGroupCode(String code,
            boolean masked) {
        if (code == null) {
            return "";
        }
        if (masked) {
            return code;
        }
        if (code.length() == 6) {
            return code.substring(0, 3) + " "
                    + code.substring(3);
        }
        if (code.length() == 8) {
            return code.substring(0, 4) + " "
                    + code.substring(4);
        }
        return code;
    }

    /** v766: 有效期总时长人话（「5 分钟」）。 */
    private static String pagerValidityText(long ms) {
        long sec = ms / 1000;
        if (sec >= 3600 && sec % 3600 == 0) {
            return (sec / 3600) + " 小时";
        }
        if (sec >= 60 && sec % 60 == 0) {
            return (sec / 60) + " 分钟";
        }
        if (sec >= 60) {
            return (sec / 60) + " 分 " + (sec % 60)
                    + " 秒";
        }
        return sec + " 秒";
    }

    /** v766: 取餐排队状态一句——只摘通知原文
     * 里现成的子句（带前方/排队/等待/预计的第
     * 一句），原文没有就不排（不编造）。 */
    private static String pagerMealQueue(
            NotifData d) {
        String full = ((d.title == null ? "" : d.title)
                + "，" + (d.text == null ? "" : d.text));
        String[] parts = full.split("[，,。；;]");
        for (String p : parts) {
            String t = p == null ? "" : p.trim();
            if (t.isEmpty()) {
                continue;
            }
            if (t.contains("前方") || t.contains("排队")
                    || t.contains("等待")
                    || t.contains("预计")) {
                return t.length() > 26
                        ? t.substring(0, 26) : t;
            }
        }
        return null;
    }

    /** v766: 取件码页的快递公司——原文里认得
     * 出的公司名才排，认不出不排。 */
    private static String pagerPickupCompany(
            NotifData d) {
        String full = (d.title == null ? "" : d.title)
                + " " + (d.text == null ? "" : d.text);
        String[] names = {"顺丰", "中通", "圆通", "韵达",
                "申通", "极兔", "京东", "邮政", "EMS",
                "菜鸟", "德邦", "百世", "天天", "丹鸟"};
        for (String n : names) {
            if (full.contains(n)) {
                return n;
            }
        }
        return null;
    }

    /** v766: 取件保管提醒一句——原文里带收费/
     * 保管/逾期的现成子句，没有就不排。 */
    private static String pagerPickupNote(
            NotifData d) {
        String full = ((d.title == null ? "" : d.title)
                + "，" + (d.text == null ? "" : d.text));
        String[] parts = full.split("[，,。；;]");
        for (String p : parts) {
            String t = p == null ? "" : p.trim();
            if (t.isEmpty()) {
                continue;
            }
            if (t.contains("收费") || t.contains("保管")
                    || t.contains("逾期")) {
                return t.length() > 26
                        ? t.substring(0, 26) : t;
            }
        }
        return null;
    }

    /** v766: 从下载状态文本里认「已下 / 总量」
     * 大小对（如 128 MB / 189 MB）；认不出返
     * 回 null（不排、不编造）。 */
    private static String[] pagerDlPair(String text) {
        if (text == null) {
            return null;
        }
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile(
                "([0-9]+(?:\\.[0-9]+)?\\s*(?:KB|MB|GB|B))"
                        + "\\s*/\\s*"
                        + "([0-9]+(?:\\.[0-9]+)?\\s*(?:KB|MB|GB|B))")
                .matcher(text);
        if (m.find()) {
            return new String[]{
                    m.group(1).replace(" ", ""),
                    m.group(2).replace(" ", "")};
        }
        return null;
    }

    /** v766: 单个大小值（下载已完成态右侧）。 */
    private static String pagerDlSingle(String text) {
        if (text == null) {
            return null;
        }
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile(
                "([0-9]+(?:\\.[0-9]+)?\\s*(?:KB|MB|GB|B))")
                .matcher(text);
        return m.find()
                ? m.group(1).replace(" ", "") : null;
    }

    /** v766: 早报 AI 附加段一行——标签粗（次
     * 级色）+ 正文弱化，单行省略。 */
    private android.widget.TextView pagerAiLine(
            String label, String text) {
        String full = label + "  " + text;
        android.text.SpannableString ss =
                new android.text.SpannableString(full);
        ss.setSpan(new android.text.style.StyleSpan(
                android.graphics.Typeface.BOLD), 0,
                label.length(),
                android.text.Spanned
                        .SPAN_EXCLUSIVE_EXCLUSIVE);
        ss.setSpan(
                new android.text.style
                        .ForegroundColorSpan(lpTextC()),
                0, label.length(),
                android.text.Spanned
                        .SPAN_EXCLUSIVE_EXCLUSIVE);
        android.widget.TextView tv =
                new android.widget.TextView(app);
        tv.setText(ss);
        tv.setTextSize(11.5f);
        tv.setTextColor(lpFaintC());
        tv.setSingleLine(true);
        tv.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        return tv;
    }

    /** v766: 分页「删除」小标签——与票面「检票」
     * 键同族（同款描边小签，字改红系），各页放
     * 底行右端；点击区走 v764 同款外扩（见
     * armPagerTabDelegate）。删除无动画（动画
     * 只留票类检票，wei 定）。 */
    private android.widget.TextView buildPagerDeleteTab(
            final View.OnClickListener onDel) {
        android.widget.TextView tab =
                new android.widget.TextView(app);
        tab.setText("删除");
        tab.setTextSize(11.5f);
        tab.setTextColor(lpWhite()
                ? Color.rgb(185, 28, 28)
                : Color.rgb(248, 113, 113));
        tab.setSingleLine(true);
        tab.setPadding(dp(10), dp(3), dp(10), dp(3));
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable
                        .GradientDrawable();
        bg.setCornerRadius(dp(4));
        bg.setColor(lpWhite()
                ? Color.argb(10, 0, 0, 0)
                : Color.argb(16, 255, 255, 255));
        bg.setStroke(dp(1), lpWhite()
                ? Color.argb(90, 0, 0, 0)
                : Color.argb(90, 255, 255, 255),
                dp(3), dp(2));
        tab.setBackground(bg);
        tab.setOnClickListener(onDel);
        armPagerTabDelegate(tab);
        return tab;
    }

    /** v766: 给分页小签装 v764 同款点击区外扩
     * ——布局完成后找它所在的页根（分页器的直
     * 接子视图），用 installTicketCheckDelegate
     * 把命中区左右 ±10dp、上下 ±9dp、最小高
     * 40dp、夹在页内。装不上就保留签自身命中
     * 区（不影响功能）。 */
    private void armPagerTabDelegate(
            final android.widget.TextView tab) {
        tab.getViewTreeObserver()
                .addOnGlobalLayoutListener(
                        new android.view.ViewTreeObserver
                                .OnGlobalLayoutListener() {
                            @Override
                            public void onGlobalLayout() {
                                View root = tab;
                                View p = (View) tab
                                        .getParent();
                                while (p != null
                                        && !(p instanceof
                                                LightPagerView)) {
                                    root = p;
                                    android.view.ViewParent
                                            up = p
                                                    .getParent();
                                    p = (up instanceof View)
                                            ? (View) up
                                            : null;
                                }
                                if (p instanceof
                                        LightPagerView
                                        && installTicketCheckDelegate(
                                                root, tab)) {
                                    tab.getViewTreeObserver()
                                            .removeOnGlobalLayoutListener(
                                                    this);
                                }
                            }
                        });
    }

    /** v766: 电影票分页——走车票骨架（wei 定：
     * 所有票类一律车票那种）。字段映射（与
     * InfoParse.tryMovie 的落位约定对应）：
     * 存根 no=开场时刻 HH:mm、typeWord=影厅、
     * 日词=开场日（骨架内 tripDayWord 现算）、
     * gateLabel=「座位」、gate=紧缩座位（首座
     * + 其余张数）；主体 from=《片名》（大字、
     * 超宽跑马灯）、to 空、date 行=「日期 周X
     * HH:mm」、time 行不排（时刻已并入 date
     * 行，verb 留给倒计时）、座位行=影院（有
     * 取票码再接「· 取票码 XXXX XXXX」，码按
     * 4 位分组）、verb=开场（倒计时独占一行
     * 琥珀，与车票同口径）；检票键、v763 检票
     * 动画、v764 点击区、v765 两块底全走
     * buildTicketFace 既有通道。AI 补卡 sub
     * 段序不保证：按段特征归类（带「厅」→影
     * 厅，带「排/座」→座位，其余首段→影院）。 */
    private View buildPagerMovieTicket(
            final InfoParse.Card ic, int ink,
            int faint) {
        String name = ic.title == null ? "" : ic.title;
        String cinema = null, hall = null, seat = null;
        String dateStr = null, timeStr = null;
        if (ic.sub != null) {
            String[] segs = ic.sub.split(" · ");
            for (int i = 0; i < segs.length; i++) {
                String sg = segs[i] == null ? ""
                        : segs[i].trim();
                if (sg.isEmpty()) {
                    continue;
                }
                if (i == 0) {
                    java.util.regex.Matcher dm =
                            java.util.regex.Pattern.compile(
                            "(\\d{1,2}月\\d{1,2}日|今天|明天|后天)")
                            .matcher(sg);
                    if (dm.find()) {
                        dateStr = dm.group(1);
                    }
                    java.util.regex.Matcher tm =
                            java.util.regex.Pattern.compile(
                            "(\\d{1,2}:\\d{2})")
                            .matcher(sg);
                    if (tm.find()) {
                        timeStr = tm.group(1);
                    }
                    continue;
                }
                if (sg.contains("厅") && hall == null) {
                    hall = sg;
                } else if ((sg.contains("排")
                        || sg.contains("座"))
                        && seat == null) {
                    seat = sg;
                } else if (cinema == null) {
                    cinema = sg;
                }
            }
        }
        // AI 补卡可能把影院写进 title（《片名》
        // · 影院）：拆出来兜底。
        if (name.contains(" · ")) {
            String[] tp = name.split(" · ", 2);
            name = tp[0];
            if (cinema == null && tp.length > 1) {
                cinema = tp[1];
            }
        }
        if (dateStr == null && ic.eventTime > 0) {
            dateStr = new java.text.SimpleDateFormat(
                    "M月d日", java.util.Locale.CHINA)
                    .format(new java.util.Date(
                            ic.eventTime));
        }
        if (timeStr == null && ic.eventTime > 0) {
            timeStr = new java.text.SimpleDateFormat(
                    "HH:mm", java.util.Locale.CHINA)
                    .format(new java.util.Date(
                            ic.eventTime));
        }
        String weekday = ic.eventTime > 0
                ? new java.text.SimpleDateFormat("E",
                        java.util.Locale.CHINA)
                        .format(new java.util.Date(
                                ic.eventTime))
                : "";
        String code = null;
        if (ic.extra != null) {
            java.util.regex.Matcher cm =
                    java.util.regex.Pattern.compile(
                    "取票码\\s*(\\S+)").matcher(ic.extra);
            if (cm.find()) {
                code = cm.group(1);
            }
        }
        if ((code == null || code.isEmpty())
                && ic.copyText != null
                && !ic.copyText.isEmpty()) {
            code = ic.copyText;
        }
        String seatLine = cinema;
        if (code != null && !code.isEmpty()) {
            String cs = "取票码 "
                    + pagerGroupCode(code, false);
            seatLine = seatLine == null
                    || seatLine.isEmpty()
                    ? cs : seatLine + " · " + cs;
        }
        if (seatLine == null) {
            seatLine = seat != null ? seat : "";
        }
        String gate = null;
        if (seat != null && !seat.isEmpty()) {
            String[] seats = seat.split("、");
            gate = seats.length > 1
                    ? seats[0] + "+" + (seats.length - 1)
                    : seats[0];
        }
        return buildTicketFace(ic, ink, faint,
                timeStr != null ? timeStr : "电影",
                hall != null ? hall : "电影",
                "座位", gate,
                name, "",
                dateStr != null ? dateStr : "",
                weekday + (timeStr != null
                        ? " " + timeStr : ""),
                null, seatLine, "开场");
    }

    /** v774: 演出票分页——走车票骨架（与电影票
     * 同图纸）。字段映射（与 InfoParse.tryShow
     * 的落位约定对应）：存根 no=开演时刻 HH:mm、
     * typeWord=场馆简称（剥体育场/剧院等后缀）、
     * gateLabel=「座位」、gate=座位原文；主体
     * from=《演出名》（大字、超宽跑马灯）、to
     * 空、date 行=「日期 周X HH:mm」、座位行=
     * 场馆全名（有取票码再接「· 取票码 XXXX
     * XXXX」）、verb=开演（倒计时独占一行）。
     * AI 补卡 sub 段序不保证：按段特征归类（带
     * 排/座→座位，带馆/场/剧院/中心/厅→场馆，
     * 带区→座位兜底）。 */
    private View buildPagerShowTicket(
            final InfoParse.Card ic, int ink,
            int faint) {
        String name = ic.title == null ? "" : ic.title;
        String venue = null, seat = null;
        String dateStr = null, timeStr = null;
        if (ic.sub != null) {
            String[] segs = ic.sub.split(" · ");
            for (int i = 0; i < segs.length; i++) {
                String sg = segs[i] == null ? ""
                        : segs[i].trim();
                if (sg.isEmpty()) {
                    continue;
                }
                if (i == 0) {
                    java.util.regex.Matcher dm =
                            java.util.regex.Pattern.compile(
                            "(\\d{1,2}月\\d{1,2}日|今天|明天|后天)")
                            .matcher(sg);
                    if (dm.find()) {
                        dateStr = dm.group(1);
                    }
                    java.util.regex.Matcher tm =
                            java.util.regex.Pattern.compile(
                            "(\\d{1,2}:\\d{2})")
                            .matcher(sg);
                    if (tm.find()) {
                        timeStr = tm.group(1);
                    }
                    continue;
                }
                if ((sg.contains("排")
                        || sg.contains("座"))
                        && seat == null) {
                    seat = sg;
                } else if ((sg.contains("馆")
                        || sg.contains("场")
                        || sg.contains("剧院")
                        || sg.contains("中心")
                        || sg.contains("厅"))
                        && venue == null) {
                    venue = sg;
                } else if (sg.contains("区")
                        && seat == null) {
                    seat = sg;
                } else if (venue == null) {
                    venue = sg;
                } else if (seat == null) {
                    seat = sg;
                }
            }
        }
        // AI 补卡可能把场馆写进 title（《演出名》
        // · 场馆）：拆出来兜底。
        if (name.contains(" · ")) {
            String[] tp = name.split(" · ", 2);
            name = tp[0];
            if (venue == null && tp.length > 1) {
                venue = tp[1];
            }
        }
        if (dateStr == null && ic.eventTime > 0) {
            dateStr = new java.text.SimpleDateFormat(
                    "M月d日", java.util.Locale.CHINA)
                    .format(new java.util.Date(
                            ic.eventTime));
        }
        if (timeStr == null && ic.eventTime > 0) {
            timeStr = new java.text.SimpleDateFormat(
                    "HH:mm", java.util.Locale.CHINA)
                    .format(new java.util.Date(
                            ic.eventTime));
        }
        String weekday = ic.eventTime > 0
                ? new java.text.SimpleDateFormat("E",
                        java.util.Locale.CHINA)
                        .format(new java.util.Date(
                                ic.eventTime))
                : "";
        String code = null;
        if (ic.extra != null) {
            java.util.regex.Matcher cm =
                    java.util.regex.Pattern.compile(
                    "取票码\\s*(\\S+)").matcher(ic.extra);
            if (cm.find()) {
                code = cm.group(1);
            }
        }
        if ((code == null || code.isEmpty())
                && ic.copyText != null
                && !ic.copyText.isEmpty()) {
            code = ic.copyText;
        }
        String seatLine = venue;
        if (code != null && !code.isEmpty()) {
            String cs = "取票码 "
                    + pagerGroupCode(code, false);
            seatLine = seatLine == null
                    || seatLine.isEmpty()
                    ? cs : seatLine + " · " + cs;
        }
        if (seatLine == null) {
            seatLine = seat != null ? seat : "";
        }
        String venueShort = "演出";
        if (venue != null && !venue.isEmpty()) {
            venueShort = venue.replaceAll(
                    "(体育场|体育馆|大剧院|剧院|音乐厅"
                            + "|剧场|演艺中心|文化中心"
                            + "|会展中心|大舞台)$", "");
            if (venueShort.isEmpty()) {
                venueShort = venue;
            }
        }
        return buildTicketFace(ic, ink, faint,
                timeStr != null ? timeStr : "演出",
                venueShort,
                "座位", seat,
                name, "",
                dateStr != null ? dateStr : "",
                weekday + (timeStr != null
                        ? " " + timeStr : ""),
                null, seatLine, "开演");
    }

    /** v774: 从汽车票卡标题反解班次与站点——标
     * 题由 InfoParse 按「班次 · 出发站 → 到达
     * 站」拼，无航段返回 null，调用方退回紧凑
     * 行。返回 [班次, 出发站, 到达站]。 */
    private static String[] busRouteOf(
            InfoParse.Card ic) {
        if (ic == null || ic.title == null) {
            return null;
        }
        String t = ic.title;
        int idx = t.indexOf(" · ");
        if (idx <= 0) {
            return null;
        }
        String no = t.substring(0, idx).trim();
        if (no.isEmpty()) {
            return null;
        }
        String route = t.substring(idx + 3);
        int arrow = route.indexOf(" → ");
        if (arrow < 0) {
            return null;
        }
        String from = route.substring(0, arrow)
                .trim();
        String to = route.substring(arrow + 3)
                .trim();
        if (from.isEmpty() || to.isEmpty()) {
            return null;
        }
        return new String[]{no, from, to};
    }

    /** v774: 汽车票分页——走车票骨架（与火车票
     * 同图纸）。字段映射（与 InfoParse.tryBus
     * 的落位约定对应）：存根 no=班次、typeWord
     * =客运、gateLabel=「检票口」、gate 从 extra
     * 反解；主体 from/to=出发/到达站对排、time
     * =发车时刻（站名下小字行，仅出发侧）、座
     * 位行=座位（extra 里有取票码/乘车码再接
     * 上）、verb=发车（倒计时独占一行）。 */
    private View buildPagerBusTicket(
            final InfoParse.Card ic, int ink,
            int faint) {
        String[] route = busRouteOf(ic);
        String no = route[0];
        String from = route[1];
        String to = route[2];
        String date = null;
        String time = null;
        String seat = "";
        if (ic.sub != null) {
            java.util.regex.Matcher dm =
                    java.util.regex.Pattern.compile(
                            "(\\d{4}年\\d{1,2}月\\d{1,2}日"
                                    + "|\\d{1,2}月\\d{1,2}日)")
                            .matcher(ic.sub);
            if (dm.find()) {
                date = dm.group(1);
            }
            java.util.regex.Matcher tm =
                    java.util.regex.Pattern.compile(
                            "(\\d{1,2}:\\d{2})")
                            .matcher(ic.sub);
            if (tm.find()) {
                time = tm.group(1);
            }
            String[] segs = ic.sub.split(" · ");
            if (segs.length > 1) {
                StringBuilder sb = new StringBuilder();
                for (int i = 1; i < segs.length; i++) {
                    if (sb.length() > 0) {
                        sb.append(" · ");
                    }
                    sb.append(segs[i]);
                }
                seat = sb.toString();
            }
        }
        if (time == null && ic.eventTime > 0) {
            time = new java.text.SimpleDateFormat(
                    "HH:mm", java.util.Locale.CHINA)
                    .format(new java.util.Date(
                            ic.eventTime));
        }
        String gate = null;
        String codeSeg = null;
        if (ic.extra != null) {
            for (String seg : ic.extra.split(" · ")) {
                String s2 = seg.trim();
                if (s2.startsWith("检票口")) {
                    String gv = s2.substring(3).trim();
                    gate = gv.isEmpty() ? null : gv;
                } else if (s2.startsWith("取票码")
                        || s2.startsWith("乘车码")) {
                    codeSeg = s2;
                }
            }
        }
        if (codeSeg != null) {
            seat = seat.isEmpty() ? codeSeg
                    : seat + " · " + codeSeg;
        }
        String weekday = ic.eventTime > 0
                ? new java.text.SimpleDateFormat(
                        "E", java.util.Locale.CHINA)
                        .format(new java.util.Date(
                                ic.eventTime))
                : null;
        return buildTicketFace(ic, ink, faint, no,
                "客运", "检票口",
                gate, from, to, date, weekday, time,
                seat, "发车");
    }

    /** v774: 门票分页——走车票骨架（与电影票同
     * 图纸）。字段映射（与 InfoParse.tryTicket
     * 的落位约定对应）：存根 no=入园时刻 HH:mm
     * （sub 里真写了时刻才放；只有日期的卡
     * eventTime 是当天 09:00 占位，no 改放「门
     * 票」、不编造时刻）、typeWord=门票/入园、
     * gateLabel=「份数」、gate=份数；主体 from
     * =门票名称（大字、超宽跑马灯）、to 空、
     * date 行=「日期 周X [HH:mm]」、座位行=地
     * 点（有入园码/取票码再接）；verb 按内容
     * 选：赛事→开场、入园→入园、认不出→使用。 */
    private View buildPagerGateTicket(
            final InfoParse.Card ic, int ink,
            int faint) {
        String name = ic.title == null ? "" : ic.title;
        String place = null, count = null;
        String dateStr = null, timeStr = null;
        if (ic.sub != null) {
            String[] segs = ic.sub.split(" · ");
            for (int i = 0; i < segs.length; i++) {
                String sg = segs[i] == null ? ""
                        : segs[i].trim();
                if (sg.isEmpty()) {
                    continue;
                }
                if (i == 0) {
                    java.util.regex.Matcher dm =
                            java.util.regex.Pattern.compile(
                            "(\\d{1,2}月\\d{1,2}日|今天|明天|后天)")
                            .matcher(sg);
                    if (dm.find()) {
                        dateStr = dm.group(1);
                    }
                    java.util.regex.Matcher tm =
                            java.util.regex.Pattern.compile(
                            "(\\d{1,2}:\\d{2})")
                            .matcher(sg);
                    if (tm.find()) {
                        timeStr = tm.group(1);
                    }
                    continue;
                }
                if (sg.matches("\\d{1,2}[张份]")
                        && count == null) {
                    count = sg;
                } else if (place == null) {
                    place = sg;
                }
            }
        }
        if (name.contains(" · ")) {
            String[] tp = name.split(" · ", 2);
            name = tp[0];
            if (place == null && tp.length > 1) {
                place = tp[1];
            }
        }
        if (dateStr == null && ic.eventTime > 0) {
            dateStr = new java.text.SimpleDateFormat(
                    "M月d日", java.util.Locale.CHINA)
                    .format(new java.util.Date(
                            ic.eventTime));
        }
        // timeStr 只认 sub 里真写的时刻：只有日期
        // 的卡 eventTime 是 09:00 占位，不反解。
        String weekday = ic.eventTime > 0
                ? new java.text.SimpleDateFormat("E",
                        java.util.Locale.CHINA)
                        .format(new java.util.Date(
                                ic.eventTime))
                : "";
        String codeLabel = null;
        String code = null;
        if (ic.extra != null) {
            java.util.regex.Matcher cm =
                    java.util.regex.Pattern.compile(
                    "(入园码|取票码)\\s*(\\S+)")
                    .matcher(ic.extra);
            if (cm.find()) {
                codeLabel = cm.group(1);
                code = cm.group(2);
            }
        }
        if ((code == null || code.isEmpty())
                && ic.copyText != null
                && !ic.copyText.isEmpty()) {
            codeLabel = "入园码";
            code = ic.copyText;
        }
        String seatLine = place;
        if (code != null && !code.isEmpty()) {
            String cs = codeLabel + " "
                    + pagerGroupCode(code, false);
            seatLine = seatLine == null
                    || seatLine.isEmpty()
                    ? cs : seatLine + " · " + cs;
        }
        if (seatLine == null) {
            seatLine = "";
        }
        String hay = name + " "
                + (ic.sub == null ? "" : ic.sub);
        String verb = "使用";
        if (hay.contains("开赛") || hay.contains("赛事")
                || hay.contains("球赛")) {
            verb = "开场";
        } else if (hay.contains("入园")) {
            verb = "入园";
        }
        return buildTicketFace(ic, ink, faint,
                timeStr != null ? timeStr : "门票",
                timeStr != null ? "门票" : "入园",
                "份数", count,
                name, "",
                dateStr != null ? dateStr : "",
                weekday + (timeStr != null
                        ? " " + timeStr : ""),
                null, seatLine, verb);
    }

    /** v766: 账单页按定稿预览重排——商户行
     * （银行粗 + 账单名，右=来源应用）、金额大
     * 字主角（¥ 小一号）、底行左时间右状态
     * （已还款/已支付绿，待还款带到期日）+
     * 「删除」小签（检票同族，走 onInfoCardDelete
     * 同链）。金额/账单名/银行仍走 v753 的摘
     * 法，不编造正负号（信用卡账单口径）。点
     * 卡打开源通知。 */
    private View buildPagerBillPage(
            final InfoParse.Card ic, int ink,
            int faint) {
        String amount = billAmountOf(ic);
        String core = ic.title.replaceAll(
                "[¥￥]\\s*[\\d,]+(?:\\.\\d+)?", "")
                .trim();
        while (core.startsWith("·")
                || core.startsWith(" ")) {
            core = core.substring(1).trim();
        }
        while (core.endsWith("·")) {
            core = core.substring(0, core.length() - 1)
                    .trim();
        }
        if (core.isEmpty()) {
            core = "账单";
        }
        String bank = null;
        String hay = ic.title + " "
                + (ic.sub == null ? "" : ic.sub);
        java.util.regex.Matcher bm =
                java.util.regex.Pattern.compile(
                        "([\\u4e00-\\u9fa5]{2,6}银行)")
                        .matcher(hay);
        if (bm.find()) {
            bank = bm.group(1);
        }
        android.widget.LinearLayout col =
                new android.widget.LinearLayout(app);
        col.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        col.setPadding(dp(10), dp(8), dp(10), dp(8));
        // 商户行：银行粗 + 账单名，右=来源应用。
        android.widget.LinearLayout top =
                new android.widget.LinearLayout(app);
        top.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.TextView bt =
                new android.widget.TextView(app);
        bt.setText(bank != null ? bank : core);
        bt.setTextSize(12.5f);
        bt.setTextColor(ink);
        bt.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        bt.setSingleLine(true);
        top.addView(bt);
        if (bank != null && !core.equals(bank)) {
            android.widget.TextView ct =
                    new android.widget.TextView(app);
            ct.setText(" " + core);
            ct.setTextSize(12.5f);
            ct.setTextColor(lpTextC());
            ct.setSingleLine(true);
            ct.setEllipsize(
                    android.text.TextUtils.TruncateAt.END);
            top.addView(ct);
        }
        String srcApp = lightAppLabel(ic.source, null);
        if (srcApp != null && !srcApp.isEmpty()) {
            android.widget.TextView st =
                    new android.widget.TextView(app);
            st.setText(srcApp);
            st.setTextSize(11);
            st.setTextColor(faint);
            st.setGravity(Gravity.RIGHT);
            top.addView(st,
                    new android.widget.LinearLayout
                            .LayoutParams(0,
                            android.widget.LinearLayout
                                    .LayoutParams
                                    .WRAP_CONTENT, 1f));
        }
        col.addView(top);
        // 金额大字（¥ 小一号）。
        android.widget.TextView at =
                new android.widget.TextView(app);
        at.setTextSize(35);
        at.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        at.setTextColor(ink);
        if (amount != null && amount.startsWith("¥")
                && amount.length() > 1) {
            android.text.SpannableString ss =
                    new android.text.SpannableString(
                            amount);
            ss.setSpan(
                    new android.text.style
                            .RelativeSizeSpan(0.55f),
                    0, 1,
                    android.text.Spanned
                            .SPAN_EXCLUSIVE_EXCLUSIVE);
            at.setText(ss);
        } else {
            at.setText(amount == null ? "" : amount);
        }
        android.widget.LinearLayout.LayoutParams aLp =
                new android.widget.LinearLayout
                        .LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT);
        aLp.topMargin = dp(4);
        at.setLayoutParams(aLp);
        col.addView(at);
        // 底行：时间 + 状态 + 删除签。
        android.widget.LinearLayout botRow =
                pagerBottomRow();
        android.widget.TextView tt =
                new android.widget.TextView(app);
        tt.setText(pagerTimeText(ic.createdAt));
        tt.setTextSize(11.5f);
        tt.setTextColor(lpAgoC());
        // v767: 时间段改弹性收口（wei 实测贴字）：
        // 时间+状态+删除签自然宽之和约 233dp 超
        // 底行可用 214dp，旧弹性 spacer 先缩到 0，
        // 时间与状态直接粘连、删除签还被顶出。
        // 改：时间吃权重可省略，状态段留固定 8dp
        // 左距保间隔，删除签位置不变。
        tt.setSingleLine(true);
        tt.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        botRow.addView(tt,
                new android.widget.LinearLayout
                        .LayoutParams(0,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        1f));
        String full = (ic.title == null ? "" : ic.title)
                + (ic.sub == null ? "" : ic.sub);
        boolean paid = full.contains("已还款")
                || full.contains("已支付")
                || full.contains("已还清");
        String status;
        if (paid) {
            status = full.contains("已支付")
                    ? "已支付" : "已还款";
        } else if (ic.eventTime > 0) {
            status = "待还款 · "
                    + new java.text.SimpleDateFormat(
                            "M月d日", java.util.Locale.CHINA)
                            .format(new java.util.Date(
                                    ic.eventTime)) + " 到期";
        } else {
            status = "待还款";
        }
        android.widget.TextView stv =
                new android.widget.TextView(app);
        stv.setText(status);
        stv.setTextSize(11.5f);
        stv.setTextColor(paid
                ? (lpWhite() ? Color.rgb(22, 163, 74)
                        : Color.rgb(74, 222, 128))
                : lpTextC());
        if (paid) {
            stv.setTypeface(
                    android.graphics.Typeface.DEFAULT_BOLD);
        }
        // v767: 状态段单行 + 固定 8dp 左距，与时
        // 间段永远隔开（见上）。
        stv.setSingleLine(true);
        android.widget.LinearLayout.LayoutParams stLp =
                new android.widget.LinearLayout
                        .LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT);
        stLp.leftMargin = dp(8);
        botRow.addView(stv, stLp);
        android.widget.TextView del =
                buildPagerDeleteTab(
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                onInfoCardDelete(ic);
                            }
                        });
        android.widget.LinearLayout.LayoutParams dLp =
                new android.widget.LinearLayout
                        .LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT);
        dLp.leftMargin = dp(8);
        del.setLayoutParams(dLp);
        botRow.addView(del);
        col.addView(botRow);
        pagerCardOpenOnClick(col, ic);
        return col;
    }

    /** v766: 码页按定稿预览重排——大码是主
     * 角：顶部来源行（机构粗 + 次信息，右=时
     * 间）、大码居中；取件码虚线下格口/位置 +
     * 快递公司/保管提醒弱行，底行出示大码/复
     * 制 + 删除签；取餐码凭码行 + 排队状态一
     * 句（只摘原文现成子句）；验证码分组大码
     * + 有效期倒计时行与细剩余条（仍走 v593
     * 的 lightCd* 注册表，口径=通知自报有效
     * 期，没有就不排）。删除签走码类既有移除
     * 口径（移除 + 进时光机 + 今日已处理）。
     * 点卡：取件/取餐打开源条目、验证码点按
     * 复制（只读场景都不挂）。 */
    private View buildPagerCodePage(final NotifData d,
            int ink, int faint) {
        final boolean masked = PrivacyMask.shouldMask(app);
        final int accent = lightCodeAccent(d);
        final boolean vcode = !d.isPickupCode;
        final boolean meal = d.isPickupCode
                && "取餐码".equals(d.codeLabel);
        final String appLabel = lightAppLabel(
                lightDisplayPkg(d), d);
        String full = ((d.title == null ? "" : d.title)
                + " " + (d.text == null ? "" : d.text))
                .trim();
        final View.OnClickListener delAct =
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        lightRemove(d);
                        lightPushRecall(d);
                        noteTodayHandled(1);
                        refreshLightDot();
                        if (lightPanelAdded
                                && !lightPanelRecallMode) {
                            rebuildLightPanelRows();
                        }
                    }
                };
        android.widget.LinearLayout col =
                new android.widget.LinearLayout(app);
        col.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        col.setPadding(dp(10), dp(8), dp(10), dp(8));
        // 顶部来源行。
        String org;
        String second = null;
        if (vcode) {
            org = appLabel.isEmpty()
                    ? lightCodeKind(d) : appLabel;
            if (full.contains("登录")) {
                second = "登录验证";
            } else if (full.contains("支付")) {
                second = "支付验证";
            } else if (full.contains("注册")) {
                second = "注册验证";
            } else if (full.contains("身份")) {
                second = "身份验证";
            }
        } else if (meal) {
            org = d.title != null && !d.title.isEmpty()
                    ? d.title : appLabel;
        } else {
            String station = codeStationOf(d);
            org = station != null ? station
                    : d.cabinet != null
                            && !d.cabinet.isEmpty()
                            ? d.cabinet : appLabel;
        }
        android.widget.LinearLayout top =
                new android.widget.LinearLayout(app);
        top.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.TextView ot =
                new android.widget.TextView(app);
        ot.setText(org);
        ot.setTextSize(12.5f);
        ot.setTextColor(ink);
        ot.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        ot.setSingleLine(true);
        ot.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        top.addView(ot);
        if (second != null) {
            android.widget.TextView st =
                    new android.widget.TextView(app);
            st.setText(" " + second);
            st.setTextSize(12.5f);
            st.setTextColor(lpTextC());
            top.addView(st);
        }
        String pt = pagerTimeText(d.postTime);
        String timeLab = pt;
        if (vcode && pt.startsWith("今天")) {
            timeLab = lightClockText(d.postTime) + " 收到";
        }
        android.widget.TextView tt =
                new android.widget.TextView(app);
        tt.setText(timeLab);
        tt.setTextSize(11);
        tt.setTextColor(lpAgoC());
        tt.setGravity(Gravity.RIGHT);
        // v767: 时间必须单行——它吃弹性宽，机构名
        // 过长时宽度被挤到近 0，没单行约束就会逐字
        // 折成多行、把顶行撑高几十 dp，整页看着被
        // 拉散（wei 实测取件页大码上方大片空白）。
        tt.setSingleLine(true);
        tt.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        top.addView(tt,
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        1f));
        col.addView(top);
        // 大码居中。
        android.widget.TextView big =
                new android.widget.TextView(app);
        big.setText(vcode
                ? pagerGroupCode(masked
                        ? lightCodeMasked(d.code) : d.code,
                        masked)
                : (masked ? lightCodeMasked(d.code)
                        : d.code));
        int clen = d.code == null ? 0 : d.code.length();
        big.setTextSize(vcode
                ? (clen <= 6 ? 32 : clen <= 8 ? 28 : 24)
                : (clen <= 6 ? 34 : clen <= 9 ? 30 : 24));
        big.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        big.setTextColor(ink);
        big.setGravity(Gravity.CENTER);
        big.setLetterSpacing(0.08f);
        big.setSingleLine(true);
        android.widget.LinearLayout.LayoutParams bigLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT);
        bigLp.topMargin = dp(6);
        big.setLayoutParams(bigLp);
        col.addView(big);
        if (vcode) {
            long validityMs = parseCodeValidityMs(
                    d.title, d.text);
            if (validityMs > 0 && d.key != null) {
                long deadline = d.postTime + validityMs;
                android.widget.LinearLayout cdRow =
                        new android.widget.LinearLayout(app);
                cdRow.setOrientation(
                        android.widget.LinearLayout.HORIZONTAL);
                cdRow.setGravity(Gravity.CENTER_VERTICAL);
                android.widget.LinearLayout.LayoutParams
                        cdLp = new android.widget.LinearLayout
                                .LayoutParams(
                                android.widget.LinearLayout
                                        .LayoutParams.MATCH_PARENT,
                                android.widget.LinearLayout
                                        .LayoutParams.WRAP_CONTENT);
                cdLp.topMargin = dp(6);
                cdRow.setLayoutParams(cdLp);
                android.widget.TextView cd =
                        new android.widget.TextView(app);
                cd.setTextSize(12);
                cd.setTypeface(
                        android.graphics.Typeface.DEFAULT_BOLD);
                cd.setTextColor(lpWhite()
                        ? Color.rgb(220, 38, 38)
                        : Color.rgb(248, 113, 113));
                cdRow.addView(cd,
                        new android.widget.LinearLayout
                                .LayoutParams(0,
                                android.widget.LinearLayout
                                        .LayoutParams.WRAP_CONTENT,
                                1f));
                android.widget.TextView tot =
                        new android.widget.TextView(app);
                tot.setText("有效期 "
                        + pagerValidityText(validityMs));
                tot.setTextSize(11);
                tot.setTextColor(faint);
                cdRow.addView(tot);
                col.addView(cdRow);
                android.widget.LinearLayout track =
                        new android.widget.LinearLayout(app);
                track.setOrientation(
                        android.widget.LinearLayout.HORIZONTAL);
                android.graphics.drawable.GradientDrawable
                        trackBg = new android.graphics.drawable
                                .GradientDrawable();
                trackBg.setColor(lpWhite()
                        ? Color.rgb(226, 232, 240)
                        : Color.argb(50, 255, 255, 255));
                trackBg.setCornerRadius(dp(999));
                track.setBackground(trackBg);
                android.widget.LinearLayout.LayoutParams
                        trLp = new android.widget.LinearLayout
                                .LayoutParams(
                                android.widget.LinearLayout
                                        .LayoutParams.MATCH_PARENT,
                                dp(3));
                trLp.topMargin = dp(5);
                track.setLayoutParams(trLp);
                long remain = deadline
                        - System.currentTimeMillis();
                float frac = Math.max(0f, Math.min(1f,
                        remain / (float) validityMs));
                View fill = new View(app);
                android.graphics.drawable.GradientDrawable
                        fillBg = new android.graphics.drawable
                                .GradientDrawable();
                fillBg.setColor(Color.rgb(248, 113, 113));
                fillBg.setCornerRadius(dp(999));
                fill.setBackground(fillBg);
                track.addView(fill,
                        new android.widget.LinearLayout
                                .LayoutParams(0,
                                android.widget.LinearLayout
                                        .LayoutParams.MATCH_PARENT,
                                frac));
                View space = new View(app);
                track.addView(space,
                        new android.widget.LinearLayout
                                .LayoutParams(0,
                                android.widget.LinearLayout
                                        .LayoutParams.MATCH_PARENT,
                                1f - frac));
                col.addView(track);
                lightCdTexts.put(d.key, cd);
                lightCdFills.put(d.key, fill);
                lightCdSpaces.put(d.key, space);
                lightCdDeadline.put(d.key, deadline);
                lightCdTotal.put(d.key, validityMs);
                updateLightCountdowns();
            }
            android.widget.LinearLayout botRow =
                    pagerBottomRow();
            android.widget.TextView hint =
                    new android.widget.TextView(app);
            hint.setText(FeatureFlags.autoCopyCode
                    ? "已自动复制 · 点按再复制"
                    : "点按复制");
            hint.setTextSize(11);
            hint.setTextColor(faint);
            botRow.addView(hint);
            botRow.addView(pagerSpacer());
            botRow.addView(buildPagerDeleteTab(delAct));
            col.addView(botRow);
            if (!lightPanelReadOnly) {
                col.setOnClickListener(
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                copyCodeManual(d.code);
                            }
                        });
            }
            return col;
        }
        if (meal) {
            String counter = d.cabinet != null
                    && !d.cabinet.isEmpty() ? d.cabinet
                    : mealCounterOf(d);
            android.widget.TextView i1 =
                    new android.widget.TextView(app);
            i1.setText(counter != null
                    ? "凭码到" + counter : "凭码取餐");
            i1.setTextSize(12.5f);
            i1.setTextColor(lpTextC());
            i1.setGravity(Gravity.CENTER);
            android.widget.LinearLayout.LayoutParams i1Lp =
                    new android.widget.LinearLayout
                            .LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            i1Lp.topMargin = dp(6);
            i1.setLayoutParams(i1Lp);
            col.addView(i1);
            String q = pagerMealQueue(d);
            if (q != null) {
                android.widget.TextView i2 =
                        new android.widget.TextView(app);
                i2.setText(q);
                i2.setTextSize(11.5f);
                i2.setTextColor(faint);
                i2.setGravity(Gravity.CENTER);
                android.widget.LinearLayout.LayoutParams
                        i2Lp = new android.widget.LinearLayout
                                .LayoutParams(
                                android.widget.LinearLayout
                                        .LayoutParams.MATCH_PARENT,
                                android.widget.LinearLayout
                                        .LayoutParams.WRAP_CONTENT);
                i2Lp.topMargin = dp(2);
                i2.setLayoutParams(i2Lp);
                col.addView(i2);
            }
            android.widget.LinearLayout botRow =
                    pagerBottomRow();
            android.widget.TextView srcTv =
                    new android.widget.TextView(app);
            srcTv.setText(appLabel);
            srcTv.setTextSize(11.5f);
            srcTv.setTextColor(faint);
            botRow.addView(srcTv);
            botRow.addView(pagerSpacer());
            botRow.addView(buildPagerDeleteTab(delAct));
            col.addView(botRow);
            if (!lightPanelReadOnly) {
                col.setOnClickListener(
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                lightOpenItem(d);
                            }
                        });
            }
            return col;
        }
        // 取件码：虚线 + 格口/位置 + 公司/提醒弱行。
        View dash = pagerDashLine();
        android.widget.LinearLayout.LayoutParams dashLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.MATCH_PARENT,
                        dp(1));
        dashLp.topMargin = dp(8);
        dash.setLayoutParams(dashLp);
        col.addView(dash);
        String shelf = codeShelfOf(d);
        String loc = null;
        if (shelf != null && d.cabinet != null
                && !d.cabinet.isEmpty()
                && !d.cabinet.equals(shelf)) {
            loc = shelf + " · " + d.cabinet;
        } else if (shelf != null) {
            loc = shelf;
        } else if (d.cabinet != null
                && !d.cabinet.isEmpty()) {
            loc = d.cabinet;
        }
        if (loc != null) {
            android.widget.TextView i1 =
                    new android.widget.TextView(app);
            i1.setText(loc);
            i1.setTextSize(12.5f);
            i1.setTextColor(lpTextC());
            android.widget.LinearLayout.LayoutParams i1Lp =
                    new android.widget.LinearLayout
                            .LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            i1Lp.topMargin = dp(7);
            i1.setLayoutParams(i1Lp);
            col.addView(i1);
        }
        String comp = pagerPickupCompany(d);
        String note = pagerPickupNote(d);
        String line2 = null;
        if (comp != null && note != null) {
            line2 = comp + " · " + note;
        } else if (comp != null) {
            line2 = comp;
        } else if (note != null) {
            line2 = note;
        }
        if (line2 != null) {
            android.widget.TextView i2 =
                    new android.widget.TextView(app);
            i2.setText(line2);
            i2.setTextSize(11.5f);
            i2.setTextColor(faint);
            android.widget.LinearLayout.LayoutParams i2Lp =
                    new android.widget.LinearLayout
                            .LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            i2Lp.topMargin = dp(2);
            i2.setLayoutParams(i2Lp);
            col.addView(i2);
        }
        android.widget.LinearLayout botRow =
                pagerBottomRow();
        android.widget.TextView showBtn =
                new android.widget.TextView(app);
        showBtn.setText(masked ? "出示（已打码）"
                : "出示大码");
        showBtn.setTextSize(12.5f);
        showBtn.setTextColor(accent);
        showBtn.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        showBtn.setPadding(dp(2), dp(4), dp(8), dp(4));
        android.widget.TextView copyBtn =
                new android.widget.TextView(app);
        copyBtn.setText("复制");
        copyBtn.setTextSize(12.5f);
        copyBtn.setTextColor(accent);
        copyBtn.setPadding(dp(2), dp(4), dp(8), dp(4));
        if (!lightPanelReadOnly) {
            showBtn.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            showLightCodeStage(d);
                        }
                    });
            copyBtn.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            copyCodeManual(d.code);
                        }
                    });
        }
        botRow.addView(showBtn);
        botRow.addView(copyBtn);
        botRow.addView(pagerSpacer());
        botRow.addView(buildPagerDeleteTab(delAct));
        col.addView(botRow);
        if (!lightPanelReadOnly) {
            col.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            lightOpenItem(d);
                        }
                    });
        }
        return col;
    }

    /** v766: 下载页按定稿预览重排——进行中：
     * 来源行（应用名粗 + 文件名省略）、百分比
     * 大字 + 右侧已下/总量（状态文本里认得出
     * 大小对才排）、进度条、状态行（左=状态文
     * 本、右=删除签）；已完成：绿勾 +「已完
     * 成」+ 大小、满条绿、左完成时间右「点按
     * 打开」。活引用仍注册同一套 lightDl* 表
     * （tick 刷新口径不变），删卡走 v753 既有
     * 口径换小签样式。每块按 2 行计（页内滚）。 */
    private View buildPagerDownloadPage() {
        android.widget.LinearLayout col =
                new android.widget.LinearLayout(app);
        col.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        boolean first = true;
        for (final NotifData d : lightDownloads.values()) {
            if (!first) {
                View div = new View(app);
                div.setBackgroundColor(lpWhite()
                        ? Color.argb(26, 0, 0, 0)
                        : Color.argb(26, 255, 255, 255));
                android.widget.LinearLayout.LayoutParams
                        divLp = new android.widget.LinearLayout
                                .LayoutParams(
                                android.widget.LinearLayout
                                        .LayoutParams.MATCH_PARENT,
                                1);
                divLp.topMargin = dp(4);
                divLp.bottomMargin = dp(4);
                col.addView(div, divLp);
            }
            first = false;
            col.addView(buildPagerDownloadBlock(d));
        }
        android.widget.ScrollView sv =
                new android.widget.ScrollView(app);
        sv.setFillViewport(true);
        sv.addView(col);
        return sv;
    }

    /** v766: 下载页进度条——圆角轨道 + 圆角进
     * 度（ClipDrawable 裁），仍是 ProgressBar，
     * lightDlBars 的 tick 口径（setProgress）不
     * 变。 */
    private android.widget.ProgressBar pagerDlBar(
            int pct, boolean done) {
        android.widget.ProgressBar bar =
                new android.widget.ProgressBar(app, null,
                        android.R.attr
                                .progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setProgress(Math.max(0, pct));
        android.graphics.drawable.GradientDrawable track =
                new android.graphics.drawable
                        .GradientDrawable();
        track.setColor(Color.argb(46, 140, 150, 165));
        track.setCornerRadius(dp(3));
        android.graphics.drawable.GradientDrawable prog =
                new android.graphics.drawable
                        .GradientDrawable();
        prog.setColor(done ? Color.rgb(34, 197, 94)
                : Color.rgb(96, 165, 250));
        prog.setCornerRadius(dp(3));
        android.graphics.drawable.ClipDrawable clip =
                new android.graphics.drawable.ClipDrawable(
                        prog, Gravity.LEFT,
                        android.graphics.drawable.ClipDrawable
                                .HORIZONTAL);
        android.graphics.drawable.LayerDrawable ld =
                new android.graphics.drawable.LayerDrawable(
                        new android.graphics.drawable.Drawable[]{
                                track, clip});
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.progress);
        bar.setProgressDrawable(ld);
        return bar;
    }

    private View buildPagerDownloadBlock(
            final NotifData d) {
        final String key = d.key;
        final boolean done = lightDlLooksComplete(d);
        android.widget.LinearLayout box =
                new android.widget.LinearLayout(app);
        box.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        box.setPadding(dp(10), dp(8), dp(10), dp(8));
        box.setTag(Integer.valueOf(2));
        final View.OnClickListener delAct =
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (key != null) {
                            lightDlDismissed.add(key);
                            lightDlPaused.remove(key);
                            lightDownloads.remove(key);
                            lightDlBars.remove(key);
                            lightDlTitles.remove(key);
                            lightDlTexts.remove(key);
                            lightDlPcts.remove(key);
                            FileLog.i("Light download"
                                    + " card deleted"
                                    + " by hand");
                        }
                        refreshLightDot();
                        if (lightPanelAdded
                                && !lightPanelRecallMode) {
                            rebuildLightPanelRows();
                        }
                    }
                };
        if (done) {
            android.widget.LinearLayout head =
                    new android.widget.LinearLayout(app);
            head.setOrientation(
                    android.widget.LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.TextView tick =
                    new android.widget.TextView(app);
            tick.setText("✓");
            tick.setTextSize(13);
            tick.setTextColor(Color.WHITE);
            tick.setGravity(Gravity.CENTER);
            android.graphics.drawable.GradientDrawable
                    circ = new android.graphics.drawable
                            .GradientDrawable();
            circ.setShape(android.graphics.drawable
                    .GradientDrawable.OVAL);
            circ.setColor(Color.rgb(34, 197, 94));
            tick.setBackground(circ);
            head.addView(tick,
                    new android.widget.LinearLayout
                            .LayoutParams(dp(22), dp(22)));
            android.widget.TextView dt =
                    new android.widget.TextView(app);
            dt.setText(" 已完成");
            dt.setTextSize(20);
            dt.setTypeface(
                    android.graphics.Typeface.DEFAULT_BOLD);
            dt.setTextColor(lpTitleC());
            head.addView(dt);
            String one = pagerDlSingle(d.text);
            if (one != null) {
                android.widget.TextView sz =
                        new android.widget.TextView(app);
                sz.setText(one);
                sz.setTextSize(13);
                sz.setTextColor(lpTextC());
                sz.setGravity(Gravity.RIGHT);
                head.addView(sz,
                        new android.widget.LinearLayout
                                .LayoutParams(0,
                                android.widget.LinearLayout
                                        .LayoutParams
                                        .WRAP_CONTENT, 1f));
            }
            box.addView(head);
            android.widget.ProgressBar bar =
                    pagerDlBar(100, true);
            android.widget.LinearLayout.LayoutParams barLp =
                    new android.widget.LinearLayout
                            .LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            dp(6));
            barLp.topMargin = dp(8);
            bar.setLayoutParams(barLp);
            box.addView(bar);
            if (key != null) {
                lightDlBars.put(key, bar);
            }
            android.widget.LinearLayout meta =
                    new android.widget.LinearLayout(app);
            meta.setOrientation(
                    android.widget.LinearLayout.HORIZONTAL);
            meta.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.LinearLayout.LayoutParams
                    metaLp = new android.widget.LinearLayout
                            .LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            metaLp.topMargin = dp(7);
            meta.setLayoutParams(metaLp);
            android.widget.TextView mt =
                    new android.widget.TextView(app);
            mt.setText(pagerTimeText(d.postTime));
            mt.setTextSize(11);
            mt.setTextColor(lpFaintC());
            meta.addView(mt,
                    new android.widget.LinearLayout
                            .LayoutParams(0,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            1f));
            android.widget.TextView open =
                    new android.widget.TextView(app);
            open.setText("点按打开");
            open.setTextSize(11);
            open.setTextColor(lpFaintC());
            meta.addView(open);
            android.widget.TextView del =
                    buildPagerDeleteTab(delAct);
            android.widget.LinearLayout.LayoutParams dLp =
                    new android.widget.LinearLayout
                            .LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            dLp.leftMargin = dp(8);
            del.setLayoutParams(dLp);
            meta.addView(del);
            box.addView(meta);
            box.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            lightOpenItem(d);
                        }
                    });
            return box;
        }
        // 来源行：应用名粗 + 文件名省略。
        android.widget.LinearLayout src =
                new android.widget.LinearLayout(app);
        src.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        src.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.TextView appTv =
                new android.widget.TextView(app);
        appTv.setText(lightAppLabel(
                lightDisplayPkg(d), d));
        appTv.setTextSize(12.5f);
        appTv.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        appTv.setTextColor(lpTitleC());
        appTv.setSingleLine(true);
        src.addView(appTv);
        android.widget.TextView fn =
                new android.widget.TextView(app);
        fn.setText(d.title != null ? d.title : "");
        fn.setTextSize(12.5f);
        fn.setTextColor(lpTextC());
        fn.setSingleLine(true);
        fn.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        android.widget.LinearLayout.LayoutParams fnLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        1f);
        fnLp.leftMargin = dp(6);
        fn.setLayoutParams(fnLp);
        src.addView(fn);
        box.addView(src);
        // 百分比行：大字 + 右侧大小对。
        android.widget.LinearLayout prow =
                new android.widget.LinearLayout(app);
        prow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        prow.setGravity(Gravity.BOTTOM);
        android.widget.LinearLayout.LayoutParams prowLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT);
        prowLp.topMargin = dp(4);
        prow.setLayoutParams(prowLp);
        android.widget.TextView pct =
                new android.widget.TextView(app);
        pct.setText(d.downloadPct >= 0
                ? d.downloadPct + "%" : "");
        pct.setTextSize(30);
        pct.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        pct.setTextColor(lpTitleC());
        prow.addView(pct);
        String[] pair = pagerDlPair(d.text);
        if (pair != null) {
            android.widget.TextView sz =
                    new android.widget.TextView(app);
            sz.setText(pair[0] + " / " + pair[1]);
            sz.setTextSize(13);
            sz.setTextColor(lpTextC());
            sz.setGravity(Gravity.RIGHT);
            prow.addView(sz,
                    new android.widget.LinearLayout
                            .LayoutParams(0,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            1f));
        }
        box.addView(prow);
        android.widget.ProgressBar bar = pagerDlBar(
                Math.max(0, d.downloadPct), false);
        android.widget.LinearLayout.LayoutParams barLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.MATCH_PARENT,
                        dp(6));
        barLp.topMargin = dp(7);
        bar.setLayoutParams(barLp);
        box.addView(bar);
        // 状态行：左状态文本（tick 刷新）、右删除签。
        android.widget.LinearLayout meta =
                new android.widget.LinearLayout(app);
        meta.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams metaLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = dp(7);
        meta.setLayoutParams(metaLp);
        android.widget.TextView st =
                new android.widget.TextView(app);
        // v814: 暂停中显「已暂停」（源文案已带则不改）。
        st.setText(lightDlDisplayText(key, d));
        st.setTextSize(11);
        st.setTextColor(lpFaintC());
        st.setSingleLine(true);
        st.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        meta.addView(st,
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        1f));
        android.widget.TextView del =
                buildPagerDeleteTab(delAct);
        android.widget.LinearLayout.LayoutParams dLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT);
        dLp.leftMargin = dp(8);
        del.setLayoutParams(dLp);
        meta.addView(del);
        box.addView(meta);
        if (key != null) {
            lightDlBars.put(key, bar);
            lightDlTitles.put(key, fn);
            lightDlTexts.put(key, st);
            lightDlPcts.put(key, pct);
        }
        return box;
    }

    /** v766: 早报页按定稿预览重排——天气是主
     * 体：大温度 + 状况/城市、高低温与空气行；
     * 虚线下挂 AI 附加段（昨日回顾一句 + 提醒
     * 一句，弱化、单行省略，最多两句，句子从
     * 已落盘内容里摘现成的）；页脚左日期时间、
     * 右「早报」描边签 + 「删除」小签（删掉当
     * 天这张、明日照常）。数据源全是现成的：
     * 实时天气 todayWeather()、早报落盘正文与
     * 回顾；拿不到实时天气时退回正文版兜底
     * （buildPagerMorningBodyPage，不硬凑）。 */
    private View buildPagerMorningPage() {
        String[] wx = todayWeather();
        if (wx == null) {
            return buildPagerMorningBodyPage();
        }
        android.widget.LinearLayout col =
                new android.widget.LinearLayout(app);
        col.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        col.setPadding(dp(10), dp(8), dp(10), dp(8));
        // 主体行：大温度 + 状况/城市/范围/空气。
        android.widget.LinearLayout hero =
                new android.widget.LinearLayout(app);
        hero.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.BOTTOM);
        android.widget.TextView temp =
                new android.widget.TextView(app);
        temp.setText(wx[5] + "°");
        temp.setTextSize(40);
        temp.setTypeface(android.graphics.Typeface.create(
                "sans-serif-light",
                android.graphics.Typeface.NORMAL));
        temp.setTextColor(lpTitleC());
        hero.addView(temp);
        android.widget.LinearLayout side =
                new android.widget.LinearLayout(app);
        side.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams sideLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        1f);
        sideLp.leftMargin = dp(10);
        sideLp.bottomMargin = dp(3);
        side.setLayoutParams(sideLp);
        android.widget.TextView cond =
                new android.widget.TextView(app);
        cond.setText(wx[1] + (wx[0] == null
                || wx[0].isEmpty() ? "" : " · " + wx[0]));
        cond.setTextSize(15);
        cond.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        cond.setTextColor(lpTitleC());
        cond.setSingleLine(true);
        cond.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        side.addView(cond);
        android.widget.TextView range =
                new android.widget.TextView(app);
        range.setText(wx[2] + "° ~ " + wx[3] + "°");
        range.setTextSize(12);
        range.setTextColor(lpTextC());
        android.widget.LinearLayout.LayoutParams rLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT);
        rLp.topMargin = dp(2);
        range.setLayoutParams(rLp);
        side.addView(range);
        String aqi = wxAqiText(wx[4]);
        if (aqi != null && !aqi.replace(" · ", "")
                .trim().isEmpty()) {
            android.widget.TextView aq =
                    new android.widget.TextView(app);
            aq.setText(aqi.replace(" · ", "").trim());
            aq.setTextSize(11.5f);
            aq.setTextColor(lpFaintC());
            android.widget.LinearLayout.LayoutParams
                    aqLp = new android.widget.LinearLayout
                            .LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            aqLp.topMargin = dp(1);
            aq.setLayoutParams(aqLp);
            side.addView(aq);
        }
        hero.addView(side);
        col.addView(hero);
        // 虚线 + AI 附加段（最多两句，弱化；句子
        // 都从已落盘的回顾/正文里摘现成的，不新编）。
        String line1 = null, line2 = null;
        if (lightMorningDigest != null
                && !lightMorningDigest.isEmpty()) {
            String t = lightMorningDigest;
            int cut = t.indexOf("。");
            line1 = cut > 0 ? t.substring(0, cut) : t;
        } else if (lightMorningDigestHead != null
                && lightMorningDigestHead.contains("共")) {
            int p = lightMorningDigestHead.indexOf("共");
            int q = lightMorningDigestHead.indexOf("条",
                    p);
            if (p >= 0 && q > p) {
                line1 = "昨日共收 "
                        + lightMorningDigestHead
                                .substring(p + 1, q)
                        + " 条通知";
            }
        }
        if (lightMorningBody != null) {
            String b2 = lightMorningBody;
            int first = b2.indexOf("。");
            if (first > 0 && first + 1 < b2.length()) {
                String rest = b2.substring(first + 1)
                        .trim();
                int cut = rest.indexOf("。");
                line2 = cut > 0
                        ? rest.substring(0, cut) : rest;
                if (line2 != null && line2.isEmpty()) {
                    line2 = null;
                }
            }
        }
        if (line1 != null || line2 != null) {
            View dash = pagerDashLine();
            android.widget.LinearLayout.LayoutParams
                    dashLp = new android.widget.LinearLayout
                            .LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            dp(1));
            dashLp.topMargin = dp(8);
            dash.setLayoutParams(dashLp);
            col.addView(dash);
            if (line1 != null) {
                android.widget.TextView l1 =
                        pagerAiLine("昨日回顾", line1);
                android.widget.LinearLayout.LayoutParams
                        l1Lp = new android.widget.LinearLayout
                                .LayoutParams(
                                android.widget.LinearLayout
                                        .LayoutParams.MATCH_PARENT,
                                android.widget.LinearLayout
                                        .LayoutParams.WRAP_CONTENT);
                l1Lp.topMargin = dp(5);
                l1.setLayoutParams(l1Lp);
                col.addView(l1);
            }
            if (line2 != null) {
                refreshLightPersona();
                String lab2 = lightPersonaName.isEmpty()
                        ? "提醒" : lightPersonaName;
                android.widget.TextView l2 =
                        pagerAiLine(lab2, line2);
                android.widget.LinearLayout.LayoutParams
                        l2Lp = new android.widget.LinearLayout
                                .LayoutParams(
                                android.widget.LinearLayout
                                        .LayoutParams.MATCH_PARENT,
                                android.widget.LinearLayout
                                        .LayoutParams.WRAP_CONTENT);
                l2Lp.topMargin = dp(2);
                l2.setLayoutParams(l2Lp);
                col.addView(l2);
            }
        }
        // 页脚：左日期时间、右「早报」签 + 删除签。
        android.widget.LinearLayout foot =
                pagerBottomRow();
        android.widget.TextView ft =
                new android.widget.TextView(app);
        String when = lightMorningDate == null
                ? "" : lightMorningDate;
        if (lightMorningAtMs > 0) {
            when += " · "
                    + new java.text.SimpleDateFormat(
                            "HH:mm",
                            java.util.Locale.CHINA)
                            .format(new java.util.Date(
                                    lightMorningAtMs));
        }
        ft.setText(when);
        ft.setTextSize(11);
        ft.setTextColor(lpAgoC());
        foot.addView(ft);
        foot.addView(pagerSpacer());
        android.widget.TextView tag =
                new android.widget.TextView(app);
        tag.setText("早报");
        tag.setTextSize(10.5f);
        tag.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        tag.setTextColor(lpFaintC());
        tag.setPadding(dp(7), dp(2), dp(7), dp(2));
        android.graphics.drawable.GradientDrawable tg =
                new android.graphics.drawable
                        .GradientDrawable();
        tg.setCornerRadius(dp(8));
        tg.setStroke(dp(1), lpWhite()
                ? Color.argb(90, 0, 0, 0)
                : Color.argb(90, 255, 255, 255));
        tag.setBackground(tg);
        foot.addView(tag);
        android.widget.TextView del =
                buildPagerDeleteTab(
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                // v766: 删掉当天这张
                                // 早报页——置 gone +
                                // seen（边缘闪一并停），
                                // 当日不再出；明日新报
                                // 到达时复位照常出。
                                lightMorningGone = true;
                                lightMorningSeen = true;
                                if (lightPanelAdded
                                        && !lightPanelRecallMode) {
                                    rebuildLightPanelRows();
                                }
                            }
                        });
        android.widget.LinearLayout.LayoutParams dLp =
                new android.widget.LinearLayout
                        .LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT);
        dLp.leftMargin = dp(8);
        del.setLayoutParams(dLp);
        foot.addView(del);
        col.addView(foot);
        return col;
    }

    /** v766: 早报页兜底版（v742 正文版）——拿不到实时天气时用，正文照旧。 */
    private View buildPagerMorningBodyPage() {
        android.widget.LinearLayout col =
                new android.widget.LinearLayout(app);
        col.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        col.setPadding(dp(2), dp(2), dp(2), 0);
        android.widget.LinearLayout head =
                new android.widget.LinearLayout(app);
        head.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        refreshLightPersona();
        if (lightPersonaBmp != null) {
            android.widget.ImageView av =
                    new android.widget.ImageView(app);
            av.setImageBitmap(lightPersonaBmp);
            android.widget.LinearLayout.LayoutParams avLp =
                    new android.widget.LinearLayout.LayoutParams(
                            dp(20), dp(20));
            avLp.rightMargin = dp(6);
            av.setLayoutParams(avLp);
            head.addView(av);
        }
        android.widget.TextView label =
                new android.widget.TextView(app);
        label.setText(lightPersonaName.isEmpty()
                ? "每日早报"
                : lightPersonaName + " 的早报");
        label.setTextSize(11);
        label.setTextColor(lpWhite()
                ? Color.rgb(37, 99, 235)
                : Color.rgb(147, 197, 253));
        label.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        head.addView(label);
        if (lightMorningDate != null) {
            android.widget.TextView date =
                    new android.widget.TextView(app);
            date.setText(lightMorningDate);
            date.setTextSize(10.5f);
            date.setTextColor(lpFaintC());
            android.widget.LinearLayout.LayoutParams dLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            dLp.leftMargin = dp(6);
            date.setLayoutParams(dLp);
            head.addView(date);
        }
        col.addView(head);
        android.widget.TextView body =
                new android.widget.TextView(app);
        body.setText(lightMorningBody);
        body.setTextSize(12.5f);
        body.setTextColor(lpTitleC());
        body.setLineSpacing(0, 1.3f);
        android.widget.LinearLayout.LayoutParams blp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        blp.topMargin = dp(3);
        body.setLayoutParams(blp);
        col.addView(body);
        android.widget.ScrollView sv =
                new android.widget.ScrollView(app);
        sv.setFillViewport(true);
        sv.addView(col);
        return sv;
    }

    /** v753: 统计段数字解析（下发段是字符串，解
     * 不出返回 -1，调用方不排那段）。 */
    private static int parseStatInt(String s) {
        if (s == null) {
            return -1;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (Throwable t) {
            return -1;
        }
    }

    /** v753: 从回顾标题里摘总数（规则版标题恒为
     * 「昨日回顾 · 共 N 条」），摘不到返回 -1。 */
    private static int headCountOf(String head) {
        if (head == null) {
            return -1;
        }
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile(
                        "共\\s*(\\d+)\\s*条").matcher(head);
        return m.find() ? parseStatInt(m.group(1)) : -1;
    }

    /** v753: 回顾类页左栏——大字数字 + 「条 · 昨
     * 日/本周」+ 口径小字（已处理/收纳，蓝字）。 */
    private android.widget.LinearLayout pagerStatLeftCol(
            int num, String unitWord, String label,
            int ink, int faint) {
        android.widget.LinearLayout left =
                new android.widget.LinearLayout(app);
        left.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_HORIZONTAL);
        left.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        dp(64), android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT));
        android.widget.TextView numTv =
                new android.widget.TextView(app);
        numTv.setText(String.valueOf(num));
        numTv.setTextSize(26);
        numTv.setTextColor(ink);
        numTv.setTypeface(numTv.getTypeface(),
                android.graphics.Typeface.BOLD);
        numTv.setSingleLine(true);
        left.addView(numTv);
        android.widget.TextView unitTv =
                new android.widget.TextView(app);
        unitTv.setText(unitWord);
        unitTv.setTextSize(11);
        unitTv.setTextColor(faint);
        android.widget.LinearLayout.LayoutParams uLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT);
        uLp.topMargin = dp(2);
        unitTv.setLayoutParams(uLp);
        left.addView(unitTv);
        android.widget.TextView labelTv =
                new android.widget.TextView(app);
        labelTv.setText(label);
        labelTv.setTextSize(11);
        labelTv.setTextColor(lpWhite()
                ? Color.rgb(37, 99, 235)
                : Color.rgb(147, 197, 253));
        android.widget.LinearLayout.LayoutParams lLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT);
        lLp.topMargin = dp(1);
        labelTv.setLayoutParams(lLp);
        left.addView(labelTv);
        return left;
    }

    /** v753: 回顾类页右栏正文（AI 正文；AI 缺失
     * 时 lightMorning* 里已是规则版本地统计句，
     * 天然退回）——最多两行、超出省略。 */
    private android.widget.TextView pagerStatBody(
            String text, int ink) {
        android.widget.TextView body =
                new android.widget.TextView(app);
        body.setText(text);
        body.setTextSize(13);
        body.setTextColor(ink);
        body.setLineSpacing(0, 1.25f);
        body.setMaxLines(2);
        body.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        return body;
    }

    /** v753: 回顾类页底部细行——左日期、右「看全
     * 文 ›」（展开态下是「收起 ›」）。 */
    private android.widget.LinearLayout pagerStatBottom(
            String dateText, boolean expanded,
            int faint, final boolean weekly) {
        android.widget.LinearLayout botRow =
                pagerBottomRow();
        android.widget.TextView dateTv =
                new android.widget.TextView(app);
        dateTv.setText(dateText);
        dateTv.setTextSize(11.5f);
        dateTv.setTextColor(faint);
        // v767: 日期段改弹性收口（wei 实测删除签被
        // 裁）：右栏宽 = 页宽 − 左栏 64 − 分隔 19 −
        // box 边距，约 147dp，而日期+看全文+删除签
        // 自然宽之和约 183dp；旧摆法日期不缩、弹性
        // spacer 先缩到 0，溢出全压在最右的删除签
        // 上。改：日期吃权重可省略、看全文保原宽、
        // 删除签保全宽且右端贴页内右边距，整行不
        // 许超宽。正文段是 maxLines=2 的设计内截
        // 断、宽度受右栏约束，不是挤爆底行的原因。
        dateTv.setSingleLine(true);
        dateTv.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        botRow.addView(dateTv,
                new android.widget.LinearLayout
                        .LayoutParams(0,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        1f));
        android.widget.TextView more =
                new android.widget.TextView(app);
        more.setText(expanded ? "收起 ›" : "看全文 ›");
        more.setSingleLine(true);
        more.setTextSize(11.5f);
        more.setTextColor(lpWhite()
                ? Color.rgb(37, 99, 235)
                : Color.rgb(147, 197, 253));
        more.setPadding(dp(6), dp(2), dp(2), dp(2));
        more.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (weekly) {
                    lightPagerWeeklyExpanded =
                            !lightPagerWeeklyExpanded;
                } else {
                    lightPagerDigestExpanded =
                            !lightPagerDigestExpanded;
                }
                if (lightPanelAdded) {
                    rebuildLightPanelRows();
                }
            }
        });
        botRow.addView(more);
        // v766: 「删除」小签（检票同族）——关掉
        // 本期这一张页，不碰流水与下期生成；下
        // 一期报告到达时标记复位、照常出。
        android.widget.TextView del =
                buildPagerDeleteTab(
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                if (weekly) {
                                    lightMorningWeeklyGone =
                                            true;
                                } else {
                                    lightMorningDigestGone =
                                            true;
                                }
                                if (lightPanelAdded) {
                                    rebuildLightPanelRows();
                                }
                            }
                        });
        android.widget.LinearLayout.LayoutParams dLp =
                new android.widget.LinearLayout
                        .LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT);
        dLp.leftMargin = dp(8);
        del.setLayoutParams(dLp);
        botRow.addView(del);
        return botRow;
    }

    /** v753: 昨日回顾页改票面式两行版（预览
     * hui-gu-yu-zhou-zong-jie 点准）——左栏大字 =
     * 昨日已处理（MorningReceiver 按 today_
     * handled.txt 日期验真下发，取不到退昨日收纳
     * 总数、口径小字改「收纳」不冒充）；右栏上行
     * 回顾正文最多两行，下行本地统计「收纳 N ·
     * 待办 N」（有哪项排哪项——时光机无按日数据
     * 不排；英雄数已是收纳时下行不再重复收纳）；
     * 底部日期（带星期）+ 看全文（点卡展开）。
     * 数字全无时退回长文版，不硬凑版式。 */
    private View buildPagerDigestPage() {
        if (lightPagerDigestExpanded) {
            return buildPagerDigestFullPage();
        }
        int ink = lpTitleC();
        int faint = lpFaintC();
        String[] st = lightMorningDigestStats;
        int total = st != null && st.length > 0
                ? parseStatInt(st[0]) : -1;
        if (total < 0) {
            total = headCountOf(lightMorningDigestHead);
        }
        int handled = st != null && st.length > 1
                ? parseStatInt(st[1]) : -1;
        int todos = st != null && st.length > 3
                ? parseStatInt(st[3]) : -1;
        String dateText = st != null && st.length > 2
                && !st[2].isEmpty() ? st[2]
                : new java.text.SimpleDateFormat(
                        "M月d日 E", java.util.Locale.CHINA)
                        .format(new java.util.Date(
                                (lightMorningAtMs > 0
                                        ? lightMorningAtMs
                                        : System
                                                .currentTimeMillis())
                                        - 86400000L));
        if (total < 0 && handled < 0) {
            return buildPagerDigestFullPage();
        }
        int hero = handled >= 0 ? handled : total;
        String heroLabel = handled >= 0 ? "已处理"
                : "收纳";
        android.widget.LinearLayout box =
                pagerTicketBox();
        box.addView(pagerStatLeftCol(hero, "条 · 昨日",
                heroLabel, ink, faint));
        box.addView(pagerTicketDivider());
        android.widget.LinearLayout right =
                pagerRightCol();
        right.addView(pagerStatBody(lightMorningDigest,
                ink));
        StringBuilder stats = new StringBuilder();
        if (handled >= 0 && total >= 0) {
            stats.append("收纳 ").append(total);
        }
        if (todos >= 0) {
            if (stats.length() > 0) {
                stats.append(" · ");
            }
            stats.append("待办 ").append(todos);
        }
        if (stats.length() > 0) {
            android.widget.TextView stTv =
                    new android.widget.TextView(app);
            stTv.setText(stats.toString());
            stTv.setTextSize(11.5f);
            stTv.setTextColor(faint);
            android.widget.LinearLayout.LayoutParams sLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            sLp.topMargin = dp(4);
            stTv.setLayoutParams(sLp);
            right.addView(stTv);
        }
        right.addView(pagerStatBottom(dateText, false,
                faint, false));
        box.addView(right);
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                lightPagerDigestExpanded = true;
                if (lightPanelAdded) {
                    rebuildLightPanelRows();
                }
            }
        });
        return box;
    }

    /** v753: 昨日回顾全文（点「看全文」展开）——
     * v742 长文版内容（标题 + 正文 + 统计 chips）
     * 不套 ScrollView 整页展开，底部带「收起」。 */
    private View buildPagerDigestFullPage() {
        int faint = lpFaintC();
        android.widget.LinearLayout col =
                new android.widget.LinearLayout(app);
        col.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        col.setPadding(dp(2), dp(2), dp(2), 0);
        android.widget.TextView head =
                new android.widget.TextView(app);
        head.setText(lightMorningDigestHead != null
                ? lightMorningDigestHead : "昨日回顾");
        head.setTextSize(11.5f);
        head.setTextColor(lpWhite()
                ? Color.rgb(37, 99, 235)
                : Color.rgb(147, 197, 253));
        head.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        col.addView(head);
        android.widget.TextView body =
                new android.widget.TextView(app);
        body.setText(lightMorningDigest);
        body.setTextSize(12.5f);
        body.setTextColor(lpTitleC());
        body.setLineSpacing(0, 1.3f);
        android.widget.LinearLayout.LayoutParams blp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        blp.topMargin = dp(3);
        body.setLayoutParams(blp);
        col.addView(body);
        if (lightMorningChips != null) {
            for (String chip : lightMorningChips) {
                if (chip == null || chip.isEmpty()) {
                    continue;
                }
                android.widget.TextView cv =
                        new android.widget.TextView(app);
                cv.setText("· " + chip);
                cv.setTextSize(11);
                cv.setTextColor(lpFaintC());
                android.widget.LinearLayout.LayoutParams
                        cvLp =
                        new android.widget.LinearLayout
                                .LayoutParams(
                                android.widget.LinearLayout
                                        .LayoutParams.MATCH_PARENT,
                                android.widget.LinearLayout
                                        .LayoutParams.WRAP_CONTENT);
                cvLp.topMargin = dp(2);
                cv.setLayoutParams(cvLp);
                col.addView(cv);
            }
        }
        android.widget.LinearLayout foldRow =
                new android.widget.LinearLayout(app);
        foldRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        foldRow.setGravity(Gravity.RIGHT);
        android.widget.TextView fold =
                new android.widget.TextView(app);
        fold.setText("收起 ›");
        fold.setTextSize(11.5f);
        fold.setTextColor(lpWhite()
                ? Color.rgb(37, 99, 235)
                : Color.rgb(147, 197, 253));
        fold.setPadding(dp(6), dp(4), dp(2), dp(2));
        fold.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                lightPagerDigestExpanded = false;
                if (lightPanelAdded) {
                    rebuildLightPanelRows();
                }
            }
        });
        foldRow.addView(fold);
        col.addView(foldRow);
        return col;
    }

    /** v753: 周总结页改票面式两行版（预览同上）——
     * 左栏大字 = 上周收纳总数（流水口径，已处理无
     * 按周存档、口径小字老实标「收纳」）；右栏上
     * 行周总结正文最多两行，下行「最忙 周X · 高频
     * 应用…」（统计里有才排）；底部周期起止 + 看
     * 全文。总数字取不到时退回长文版。 */
    private View buildPagerWeeklyPage() {
        if (lightPagerWeeklyExpanded) {
            return buildPagerWeeklyFullPage();
        }
        int ink = lpTitleC();
        int faint = lpFaintC();
        String[] st = lightMorningWeeklyStats;
        int total = st != null && st.length > 0
                ? parseStatInt(st[0]) : -1;
        if (total < 0
                && lightMorningWeekly != null) {
            java.util.regex.Matcher m =
                    java.util.regex.Pattern.compile(
                            "上周共收\\s*(\\d+)\\s*条")
                            .matcher(lightMorningWeekly);
            if (m.find()) {
                total = parseStatInt(m.group(1));
            }
        }
        if (total < 0) {
            return buildPagerWeeklyFullPage();
        }
        String busiest = st != null && st.length > 1
                && !st[1].isEmpty() ? st[1] : null;
        String topApps = st != null && st.length > 2
                && !st[2].isEmpty() ? st[2] : null;
        String range = st != null && st.length > 3
                && !st[3].isEmpty() ? st[3] : null;
        if (range == null
                && lightMorningWeeklyHead != null) {
            int idx = lightMorningWeeklyHead.indexOf(
                    " · ");
            if (idx >= 0) {
                range = lightMorningWeeklyHead
                        .substring(idx + 3).trim()
                        .replace("–", " – ");
            }
        }
        if (range == null) {
            long base = lightMorningAtMs > 0
                    ? lightMorningAtMs
                    : System.currentTimeMillis();
            java.text.SimpleDateFormat md =
                    new java.text.SimpleDateFormat(
                            "M月d日", java.util.Locale.CHINA);
            range = md.format(new java.util.Date(
                    base - 7L * 86400000L)) + " – "
                    + md.format(new java.util.Date(
                            base - 86400000L));
        }
        android.widget.LinearLayout box =
                pagerTicketBox();
        box.addView(pagerStatLeftCol(total, "条 · 本周",
                "收纳", ink, faint));
        box.addView(pagerTicketDivider());
        android.widget.LinearLayout right =
                pagerRightCol();
        right.addView(pagerStatBody(lightMorningWeekly,
                ink));
        StringBuilder stats = new StringBuilder();
        if (busiest != null) {
            stats.append("最忙 ").append(busiest);
        }
        if (topApps != null) {
            if (stats.length() > 0) {
                stats.append(" · ");
            }
            stats.append("高频 ").append(topApps);
        }
        if (stats.length() > 0) {
            android.widget.TextView stTv =
                    new android.widget.TextView(app);
            stTv.setText(stats.toString());
            stTv.setTextSize(11.5f);
            stTv.setTextColor(faint);
            android.widget.LinearLayout.LayoutParams sLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            sLp.topMargin = dp(4);
            stTv.setLayoutParams(sLp);
            right.addView(stTv);
        }
        right.addView(pagerStatBottom(range, false,
                faint, true));
        box.addView(right);
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                lightPagerWeeklyExpanded = true;
                if (lightPanelAdded) {
                    rebuildLightPanelRows();
                }
            }
        });
        return box;
    }

    /** v753: 周总结全文（点「看全文」展开）——
     * v742 长文版内容（标题 + 正文）整页展开，底
     * 部带「收起」。 */
    private View buildPagerWeeklyFullPage() {
        android.widget.LinearLayout col =
                new android.widget.LinearLayout(app);
        col.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        col.setPadding(dp(2), dp(2), dp(2), 0);
        android.widget.TextView head =
                new android.widget.TextView(app);
        head.setText(lightMorningWeeklyHead != null
                ? lightMorningWeeklyHead : "上周小结");
        head.setTextSize(11.5f);
        head.setTextColor(lpWhite()
                ? Color.rgb(37, 99, 235)
                : Color.rgb(147, 197, 253));
        head.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        col.addView(head);
        android.widget.TextView body =
                new android.widget.TextView(app);
        body.setText(lightMorningWeekly);
        body.setTextSize(12.5f);
        body.setTextColor(lpTitleC());
        body.setLineSpacing(0, 1.3f);
        android.widget.LinearLayout.LayoutParams blp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        blp.topMargin = dp(3);
        body.setLayoutParams(blp);
        col.addView(body);
        android.widget.LinearLayout foldRow =
                new android.widget.LinearLayout(app);
        foldRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        foldRow.setGravity(Gravity.RIGHT);
        android.widget.TextView fold =
                new android.widget.TextView(app);
        fold.setText("收起 ›");
        fold.setTextSize(11.5f);
        fold.setTextColor(lpWhite()
                ? Color.rgb(37, 99, 235)
                : Color.rgb(147, 197, 253));
        fold.setPadding(dp(6), dp(4), dp(2), dp(2));
        fold.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                lightPagerWeeklyExpanded = false;
                if (lightPanelAdded) {
                    rebuildLightPanelRows();
                }
            }
        });
        foldRow.addView(fold);
        col.addView(foldRow);
        return col;
    }

    private android.widget.LinearLayout buildLightTodayCard() {
        android.widget.LinearLayout card =
                new android.widget.LinearLayout(app);
        card.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams cardLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        cardLp.bottomMargin = dp(8);
        card.setLayoutParams(cardLp);
        int ink = lpWhite() ? Color.rgb(15, 23, 42)
                : Color.WHITE;
        java.util.Date now = new java.util.Date();
        long nowMs = System.currentTimeMillis();
        String hhmm = new java.text.SimpleDateFormat(
                "HH:mm", java.util.Locale.CHINA).format(now);
        String dateStr = new java.text.SimpleDateFormat(
                "M月d日 E", java.util.Locale.CHINA)
                        .format(now);
        String lunar = lunarText(nowMs);
        if (lunar != null) {
            dateStr = dateStr + " · " + lunar;
        }
        // 天气：实时口径（过期自动托 NS 代拉）。
        String[] w = todayWeather();
        InfoParse.Card trip = nearestTripCard();
        NotifData pickup = nearestPickup();
        // v743: wei 定版——今日卡常驻完整形态，不再
        // 收细条：无论有没有待处理普通通知、栈空不
        // 空，打开面板就是完整卡。
        // v772: 分离式下线后此为唯一口径（原 v741 细
        // 条判定只活在分离式布局内）——下方细条渲染
        // 分支保留未删，但 full 恒真、面板内不再触发；
        // 中段恒走分页器。
        java.util.List<PagerSpec> pagerPages =
                collectPagerPages();
        boolean full = true;
        lightPagerMorningBuilt = false;
        if (!full) {
            // 细条（v658 定版）：透明无底，只留一行
            // 字直接落在面板上；内容补齐天气与最近
            // 一件事（预览定稿的细条口径）。
            card.setPadding(dp(12), dp(7), dp(12), dp(7));
            StringBuilder sb = new StringBuilder(hhmm);
            if (w != null) {
                sb.append(" · ").append(w[5]).append("° ")
                        .append(w[1]);
            }
            if (trip != null) {
                sb.append(" · ")
                        .append(tripDayWord(trip.eventTime))
                        .append(" ")
                        .append(new java.text.SimpleDateFormat(
                                "HH:mm",
                                java.util.Locale.CHINA)
                                        .format(new java.util.Date(
                                                trip.eventTime)))
                        .append("train".equals(trip.kind)
                                ? " 有车" : " 有航班");
            } else if (pickup != null) {
                sb.append(" · 有待取件");
            }
            sb.append(" · 收纳 ").append(lightStack.size());
            android.widget.TextView t =
                    new android.widget.TextView(app);
            t.setText(sb.toString());
            t.setTextSize(12);
            t.setTextColor(lpFaintC());
            t.setSingleLine(true);
            t.setEllipsize(
                    android.text.TextUtils.TruncateAt.END);
            card.addView(t);
            lightTodayFullForm = false;
            return card;
        }
        // ---- 完整版 ----
        lightTodayFullForm = true;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(lpWhite()
                ? Color.rgb(255, 255, 255)
                : Color.rgb(19, 28, 46));
        bg.setCornerRadius(dp(16));
        if (lpWhite()) {
            bg.setStroke(dp(1), Color.rgb(25, 28, 32));
        }
        card.setBackground(bg);
        card.setPadding(dp(16), dp(14), dp(16), dp(12));
        int faint = lpFaintC();
        int chipBg = lpWhite() ? Color.argb(14, 0, 0, 0)
                : Color.argb(24, 255, 255, 255);
        // 头部：左时间/日期，右天气。
        android.widget.LinearLayout topRow =
                new android.widget.LinearLayout(app);
        topRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        android.widget.LinearLayout leftCol =
                new android.widget.LinearLayout(app);
        leftCol.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        leftCol.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        1f));
        android.widget.TextView clock =
                new android.widget.TextView(app);
        clock.setText(hhmm);
        clock.setTextSize(40);
        clock.setTextColor(ink);
        clock.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        leftCol.addView(clock);
        android.widget.TextView date =
                new android.widget.TextView(app);
        date.setText(dateStr);
        date.setTextSize(12.5f);
        date.setTextColor(faint);
        android.widget.LinearLayout.LayoutParams dateLp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT,
                        android.widget.LinearLayout
                                .LayoutParams.WRAP_CONTENT);
        dateLp.topMargin = dp(3);
        date.setLayoutParams(dateLp);
        leftCol.addView(date);
        topRow.addView(leftCol);
        if (w != null) {
            android.widget.LinearLayout wxCol =
                    new android.widget.LinearLayout(app);
            wxCol.setOrientation(
                    android.widget.LinearLayout.VERTICAL);
            wxCol.setGravity(Gravity.RIGHT);
            android.widget.TextView temp =
                    new android.widget.TextView(app);
            temp.setText(w[5] + "°");
            temp.setTextSize(26);
            temp.setTextColor(lpWhite()
                    ? Color.rgb(217, 147, 13)
                    : Color.rgb(255, 217, 138));
            temp.setTypeface(
                    android.graphics.Typeface.DEFAULT_BOLD);
            temp.setGravity(Gravity.RIGHT);
            wxCol.addView(temp);
            android.widget.TextView cond =
                    new android.widget.TextView(app);
            cond.setText(w[1] + wxAqiText(w[4]));
            cond.setTextSize(12.5f);
            cond.setTextColor(ink);
            cond.setGravity(Gravity.RIGHT);
            android.widget.LinearLayout.LayoutParams condLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            condLp.topMargin = dp(3);
            cond.setLayoutParams(condLp);
            wxCol.addView(cond);
            android.widget.TextView place =
                    new android.widget.TextView(app);
            place.setText(w[0] + " · " + w[2] + "°–"
                    + w[3] + "°");
            place.setTextSize(11.5f);
            place.setTextColor(faint);
            place.setGravity(Gravity.RIGHT);
            android.widget.LinearLayout.LayoutParams placeLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            placeLp.topMargin = dp(2);
            place.setLayoutParams(placeLp);
            wxCol.addView(place);
            topRow.addView(wxCol);
        }
        card.addView(topRow);
        boolean busy = trip != null || pickup != null
                || !lightStack.isEmpty()
                || !lightInfoCards.isEmpty();
        View pagerZone = null;
        View pagerDiv = null;
        {
            // v745: 分页摆法——分隔线常在；其下先今日
            // 一句、再中段分页器（wei：「摘要和行程换
            // 个位置」），分页区先建后挂，等今日一句
            // 落位再 addView 到它下面。分页区高度随
            // 当前页内容自适应、不钉死（v745）。
            // v748: 分隔线改先建后挂——它下面真有东
            // 西（今日一句或分页区）时才挂；全空时连
            // 线也不留，卡缩到只剩头部（空态口径）。
            View div = new View(app);
            div.setBackgroundColor(lpWhite()
                    ? Color.argb(26, 0, 0, 0)
                    : Color.argb(26, 255, 255, 255));
            android.widget.LinearLayout.LayoutParams divLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            dp(1));
            divLp.topMargin = dp(12);
            divLp.bottomMargin = dp(10);
            div.setLayoutParams(divLp);
            pagerDiv = div;
            pagerZone = buildLightTodayZone(pagerPages,
                    w, ink, faint);
        }
        // 今日卡那行（共享槽）：显示槽里当前那句
        // （摘要或心语，v801）；还没有就不占位。
        String line = displayTodayLine(busy);
        if (line == null && FeatureFlags.aiEnabled
                && !lightTodayLineBootAsked) {
            // 一句都还没有（新装/新一天）——催一次
            // 生成，别让这行长期空着。
            lightTodayLineBootAsked = true;
            fireTodayLinePrep();
        }
        if (pagerDiv != null
                && (line != null || pagerZone != null)) {
            card.addView(pagerDiv);
        }
        if (line != null) {
            refreshLightPersona();
            String who = lightPersonaName != null
                    && !lightPersonaName.isEmpty()
                            ? lightPersonaName : "姐姐";
            String prefix = who + "说  ";
            android.text.SpannableStringBuilder ssb =
                    new android.text.SpannableStringBuilder(
                            prefix + line);
            ssb.setSpan(new android.text.style
                    .StyleSpan(
                            android.graphics.Typeface.BOLD),
                    0, prefix.length(),
                    android.text.Spanned
                            .SPAN_EXCLUSIVE_EXCLUSIVE);
            android.widget.TextView lv =
                    new android.widget.TextView(app);
            lv.setText(ssb);
            lv.setTextSize(13);
            lv.setTextColor(ink);
            lv.setLineSpacing(0, 1.45f);
            GradientDrawable lineBg = new GradientDrawable();
            lineBg.setColor(chipBg);
            lineBg.setCornerRadius(dp(12));
            lv.setBackground(lineBg);
            lv.setPadding(dp(12), dp(9), dp(12), dp(9));
            android.widget.LinearLayout.LayoutParams lvLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout
                                    .LayoutParams.MATCH_PARENT,
                            android.widget.LinearLayout
                                    .LayoutParams.WRAP_CONTENT);
            lvLp.topMargin = 0;
            lv.setLayoutParams(lvLp);
            card.addView(lv);
        }
        if (pagerZone != null) {
            // v745: 分页区落在今日一句之下（换位）：
            // 有今日一句时与摘要框留 10dp；没有时紧
            // 贴分隔线（其下边距已留 10dp），不留空。
            android.widget.LinearLayout.LayoutParams zLp =
                    (android.widget.LinearLayout.LayoutParams)
                            pagerZone.getLayoutParams();
            if (zLp != null && line != null) {
                zLp.topMargin = dp(10);
                pagerZone.setLayoutParams(zLp);
            }
            card.addView(pagerZone);
        }
        // v738: 卡脚计数移出卡外——贴在卡下方、落
        // 在面板底板上的一行（v740 起只留今日已处
        // 理），见 rebuildLightPanelRows。卡身随之
        // 收矮，那行不带卡面、直接落在底板上。
        return card;
    }

    /** v611: AI 摘要药丸（wei 定：摘要完成就闪、一
     * 直闪到打开面板）。内容 =「✦ AI 摘要：」+ 摘要
     * 文，整行模式（同歌词药丸）可折行。续闪由收尾
     * 逻辑 lightPulseEndRunnable 驱动。 */
    private void flashLightSummaryPill() {
        if (lightAiFlashText == null) {
            return;
        }
        lightAiFlashRounds++;
        if (!lightDotAdded) {
            refreshLightDot();
        }
        if (lightPill == null || lightDotTab == null
                || !lightDotAdded) {
            return;
        }
        // v628: 设了摘要形象，药丸带圆形头像、署名说话。
        refreshLightPersona();
        if (lightPersonaBmp != null) {
            lightPillIcon.setImageBitmap(lightPersonaBmp);
            lightPillIcon.setVisibility(View.VISIBLE);
        } else {
            lightPillIcon.setVisibility(View.GONE);
        }
        setLightPillLyricMode(true);
        lightPillLabel.setText((lightPersonaName.isEmpty()
                ? "✦ AI 摘要：" : lightPersonaName + "：")
                + lightAiFlashText);
        lightPill.setVisibility(View.VISIBLE);
        applyLightDotPos();
        // v679: 呼吸灯不消失（wei 定：胶囊类通知出来时灯留着，不再藏签）。
        // v630: 先置位再刷角标，角标才会当场藏起来。
        lightAiPillShowing = true;
        updateLightBadge();
        lightPulsing = true;
        handler.removeCallbacks(lightPulseEndRunnable);
        handler.postDelayed(lightPulseEndRunnable, 11200);
        armLightPillWatchdog();
    }

    /** v611: 摘要待闪的统一入口——占位/时机不对就
     * 先挂着，条件齐了再亮：面板开着不闪、到达闪与
     * 歌词闪占着药丸时不抢、放歌跟词时不显示（wei
     * 定歌词优先）。 */
    private void maybeFlashLightSummary() {
        if (lightAiFlashText == null || lightPanelAdded
                || lightFlashKey != null || lightPulsing) {
            return;
        }
        // v788: 「跟随场景模式」（默认开）——场景中摘
        // 要/心语不在边缘闪（心语经同一通道喂入，自
        // 动受门）；文本留着，出场景由 onSceneChanged
        // 恢复续闪。本入口只有摘要（onAiSummary）与
        // 心语（maybeFlashTodayLine）两个喂入源——
        // 主动提醒走 lightNudge 通道、早报走
        // lightMorning 通道，都不经此门。
        if (FeatureFlags.aiFlashSceneFollow
                && sceneSuppressed) {
            FileLog.i("Summary flash skipped (scene follow)");
            return;
        }
        // v701: 「闪几下」档——闪满三轮就收，不再续。
        if ("few".equals(FeatureFlags.aiSummaryShow)
                && lightAiFlashRounds >= 3) {
            stopLightSummaryFlash();
            return;
        }
        if (lightMusicData != null && lightLyricFollow) {
            return;
        }
        flashLightSummaryPill();
    }

    /** v788: 进场景时把正在闪的摘要/心语药丸收下
     * （跟随场景模式开时）——只收药丸、不清文本，
     * 出场由 onSceneChanged 调 maybeFlashLightSummary
     * 续闪（与打开面板的 stopLightSummaryFlash 清文
     * 本不同）。到达闪占着药丸时（lightFlashKey 非
     * 空）不动。 */
    private void pauseLightSummaryFlashForScene() {
        if (!lightAiPillShowing || lightAiFlashText == null
                || lightFlashKey != null) {
            return;
        }
        lightAiPillShowing = false;
        handler.removeCallbacks(lightPulseEndRunnable);
        lightPulsing = false;
        if (lightPill != null) {
            lightPill.setVisibility(View.GONE);
        }
        if (lightDotTab != null && !lightSubShowing) {
            lightDotTab.setVisibility(View.VISIBLE);
        }
        // 角标恢复（与 stopLightSummaryFlash 同款配对）。
        // v795: 窗口高收回签高。
        applyLightDotPos();
        updateLightBadge();
        FileLog.i("Summary flash paused (scene follow)");
    }

    /** v611: 停掉摘要循环闪（打开面板/关 AI 时）。 */
    private void stopLightSummaryFlash() {
        if (lightAiFlashText == null) {
            return;
        }
        boolean wasShowing = lightAiPillShowing;
        lightAiFlashText = null;
        if (lightAiPillShowing) {
            lightAiPillShowing = false;
            handler.removeCallbacks(lightPulseEndRunnable);
            lightPulsing = false;
            if (lightPill != null) {
                lightPill.setVisibility(View.GONE);
            }
            if (lightDotTab != null && !lightSubShowing) {
                lightDotTab.setVisibility(View.VISIBLE);
            }
        }
        // v630: 摘要闪停了，角标恢复（v630 隐藏的配对）。
        if (wasShowing) {
            // v795: 窗口高收回签高。
            applyLightDotPos();
            updateLightBadge();
        }
    }

    /** v703: 摘要被横划划掉——停闪（摘要已经揉进面
     * 板今日卡的今日一句里，随时能看）。 */
    private void dismissLightSummaryBySwipe() {
        stopLightSummaryFlash();
        refreshLightDot();
        FileLog.i("Light summary swiped away");
    }

    /** v703: 早报停闪（不算看过）——面板里的早报卡
     * 还在，只是不再边缘闪（切到「不显示」档时用）。 */
    private void stopLightMorningFlash() {
        if (!lightMorningPillShowing) {
            return;
        }
        lightMorningPillShowing = false;
        handler.removeCallbacks(lightPulseEndRunnable);
        lightPulsing = false;
        if (lightPill != null) {
            lightPill.setVisibility(View.GONE);
        }
        if (lightDotTab != null && !lightSubShowing) {
            lightDotTab.setVisibility(View.VISIBLE);
        }
        updateLightBadge();
    }

    /** v640: 管家主动提醒入口（傍晚巡检挑出的那件
     * 事）——一直闪到打开面板或划掉，优先级低于摘
     * 要、高于早报。 */
    /** v645: 识屏 OCR 探针（验证包）——收到 Aicy
     * AIBar 的截屏 OCR 广播时记一行日志：来源应用 +
     * 全文长度 + 开头一截。验证完即拆。 */
    public void onScreenOcrProbe(String appName,
            String ocrData) {
        String head = "";
        if (ocrData != null) {
            head = ocrData.replace('\n', ' ')
                    .replace('\r', ' ');
            if (head.length() > 120) {
                head = head.substring(0, 120);
            }
        }
        FileLog.i("OcrProbe app=" + appName + " len="
                + (ocrData == null ? -1 : ocrData.length())
                + " head=" + head);
    }

    public void onButlerNudge(String text) {
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        lightNudgeText = text.trim();
        lightNudgeRounds = 0;
        maybeFlashLightNudge();
    }

    private void maybeFlashLightNudge() {
        if (lightNudgeText == null || lightPanelAdded
                || lightFlashKey != null || lightPulsing) {
            return;
        }
        // v703: 与摘要共用显示三档（wei 定：所有会闪
        // 的气泡共用摘要这一档）。
        if ("never".equals(FeatureFlags.aiSummaryShow)) {
            return;
        }
        if ("few".equals(FeatureFlags.aiSummaryShow)
                && lightNudgeRounds >= 3) {
            stopLightNudgeFlash();
            return;
        }
        if (lightAiFlashText != null) {
            return;
        }
        if (lightMusicData != null && lightLyricFollow) {
            return;
        }
        flashLightNudgePill();
    }

    private void flashLightNudgePill() {
        if (lightNudgeText == null) {
            return;
        }
        if (!lightDotAdded) {
            refreshLightDot();
        }
        if (lightPill == null || lightDotTab == null
                || !lightDotAdded) {
            return;
        }
        refreshLightPersona();
        if (lightPersonaBmp != null) {
            lightPillIcon.setImageBitmap(lightPersonaBmp);
            lightPillIcon.setVisibility(View.VISIBLE);
        } else {
            lightPillIcon.setVisibility(View.GONE);
        }
        setLightPillLyricMode(true);
        lightNudgeRounds++;
        lightPillLabel.setText((lightPersonaName.isEmpty()
                ? "提醒：" : lightPersonaName + "：")
                + lightNudgeText);
        lightPill.setVisibility(View.VISIBLE);
        applyLightDotPos();
        // v679: 呼吸灯不消失（wei 定：胶囊类通知出来时灯留着，不再藏签）。
        lightNudgeShowing = true;
        updateLightBadge();
        lightPulsing = true;
        handler.removeCallbacks(lightPulseEndRunnable);
        handler.postDelayed(lightPulseEndRunnable, 11200);
        armLightPillWatchdog();
    }

    private void stopLightNudgeFlash() {
        if (lightNudgeText == null) {
            return;
        }
        boolean wasShowing = lightNudgeShowing;
        lightNudgeText = null;
        if (lightNudgeShowing) {
            lightNudgeShowing = false;
            handler.removeCallbacks(lightPulseEndRunnable);
            lightPulsing = false;
            if (lightPill != null) {
                lightPill.setVisibility(View.GONE);
            }
            if (lightDotTab != null && !lightSubShowing) {
                lightDotTab.setVisibility(View.VISIBLE);
            }
        }
        if (wasShowing) {
            // v795: 窗口高收回签高。
            applyLightDotPos();
            updateLightBadge();
        }
    }

    private void dismissLightNudgeBySwipe() {
        stopLightNudgeFlash();
        refreshLightDot();
    }

    /** v566: 药丸文字模式——到达药丸（应用名）保持紧凑
     * 单行省略；歌词药丸要整行显示（wei 定「显示完整
     * 歌词、不用省略」）：放开宽度到屏幕宽减边距、允许
     * 折到第二行、不省略。两种闪法共用一个 label，每次
     * 亮之前先切模式。 */
    private void setLightPillLyricMode(boolean lyric) {
        if (lightPillLabel == null || app == null) {
            return;
        }
        if (lyric) {
            lightPillLabel.setSingleLine(false);
            // v790: 摘要药丸放宽到三行（歌词/摘要/
            // 心语共用此模式），文字自动折行装完。
            // v791: 三行仍不够（wei 05:57 截图实证
            // 字被切）——去掉行数上限，框随文字自动
            // 长高、整段折行装完。歌词行短、同模式
            // 共用不受影响。
            lightPillLabel.setMaxLines(
                    Integer.MAX_VALUE);
            lightPillLabel.setEllipsize(null);
            int max = app.getResources().getDisplayMetrics()
                    .widthPixels - dp(64);
            lightPillLabel.setMaxWidth(
                    Math.max(dp(110), max));
        } else {
            lightPillLabel.setSingleLine(true);
            lightPillLabel.setMaxLines(1);
            lightPillLabel.setEllipsize(
                    android.text.TextUtils.TruncateAt.END);
            lightPillLabel.setMaxWidth(dp(110));
        }
    }

    private static String lightFormatMs(long ms) {
        if (ms < 0) {
            ms = 0;
        }
        long s = ms / 1000;
        return (s / 60) + ":" + String.format(
                java.util.Locale.US, "%02d", s % 60);
    }

    private void updateLightMusicProgressViews() {
        if (lightMusicBar != null && lightMusicDurMs > 0) {
            lightMusicBar.setMax((int) Math.min(lightMusicDurMs,
                    Integer.MAX_VALUE));
            lightMusicBar.setProgress((int) Math.min(
                    Math.max(lightMusicPosMs, 0),
                    Integer.MAX_VALUE));
        }
        if (lightMusicTime != null && lightMusicDurMs > 0) {
            lightMusicTime.setText(
                    lightFormatMs(lightMusicPosMs) + " / "
                            + lightFormatMs(lightMusicDurMs));
        }
        if (lightMusicPlayBtn != null) {
            lightMusicPlayBtn.setPlaying(lightMusicPlaying);
        }
        if (lightMusicFavBtn != null) {
            lightMusicFavBtn.setFavorite(lightMusicFavorite);
        }
        if (lightMusicLyricBtn != null) {
            lightMusicLyricBtn.setActive(lightLyricFollow);
        }
    }

    /** v564: 音乐到达（popCapsule 轻气泡分支）——不弹胶囊，
     * 只更新轻气泡音乐状态；系统音乐通知由钩子侧藏掉
     * （NotifCollectionHook 的只藏不撤），音乐从此只活在
     * 面板音乐卡里。 */
    private void lightMusicIn(NotifData d) {
        if (d == null) {
            return;
        }
        boolean newSong = lightMusicData == null
                || !d.key.equals(lightMusicData.key)
                || (lightMusicTitle == null
                        ? d.title != null
                        : !lightMusicTitle.equals(d.title));
        lightMusicData = d;
        if (d.title != null && !d.title.isEmpty()) {
            lightMusicTitle = d.title;
        }
        if (d.text != null && !d.text.isEmpty()) {
            lightMusicArtist = d.text;
        }
        if (d.largeIcon != null) {
            lightMusicArt = d.largeIcon;
        }
        if (d.lyrics != null && !d.lyrics.isEmpty()) {
            lightMusicLyric = d.lyrics;
        }
        if (newSong) {
            lightMusicAtMs = System.currentTimeMillis();
            lightMusicPosMs = 0;
            // v565: 新歌的收藏状态重新等 tick 报真值。
            lightMusicFavorite = false;
            lightMusicHasFavorite = false;
        }
        FileLog.i("Light music in pkg=" + d.pkg
                + " title=" + lightMusicTitle);
        // v566: 歌词跟随开着时，每次音乐通知进来都把
        // NS 监听按最新 key 重新武装一次——播放器中途
        // 重发通知/换 key，监听也能自己接回来。
        if (lightLyricFollow) {
            sendLightLyricListen(true, d.key);
        }
        refreshLightDot();
        if (lightPanelAdded) {
            rebuildLightPanelRows();
        }
        writeLightMirror();
    }

    /** v564: 音乐通知被移除（NS 转发 ACTION_MUSIC_GONE）——
     * 音乐卡撤下、小签按栈状态决定去留。 */
    public void onLightMusicGone(final String key) {
        if (key == null) {
            return;
        }
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (lightMusicData != null
                        && key.equals(lightMusicData.key)) {
                    FileLog.i("Light music out key=" + key);
                    lightMusicData = null;
                    lightMusicArt = null;
                    lightMusicPlaying = false;
                    lightMusicPosMs = 0;
                    lightMusicDurMs = 0;
                    writeLightMirror();
                    // v565: 音乐没了，收藏与歌词跟随一并收。
                    lightMusicFavorite = false;
                    lightMusicHasFavorite = false;
                    if (lightLyricFollow) {
                        lightLyricFollow = false;
                        FileLog.i("Light lyric off");
                        sendLightLyricListen(false, key);
                    }
                    if (lightTabBg != null) {
                        lightTabBg.setColor(
                                FeatureFlags.lightDotColorInt());
                    }
                    refreshLightDot();
                    if (lightPanelAdded) {
                        rebuildLightPanelRows();
                    }
                    // v611: 音乐停了——挂着的 AI 摘要
                    // 可以接着闪了。
                    maybeFlashLightSummary();
                }
            }
        });
    }

    private boolean isScreenInteractive() {
        try {
            android.os.PowerManager pm = (android.os.PowerManager)
                    app.getSystemService(Context.POWER_SERVICE);
            return pm == null || pm.isInteractive();
        } catch (Throwable ignored) {
            return true;
        }
    }

    private boolean isKeyguardLocked() {
        try {
            android.app.KeyguardManager km =
                    (android.app.KeyguardManager) app.getSystemService(
                            Context.KEYGUARD_SERVICE);
            return km != null && km.isKeyguardLocked();
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ---- v546: 长按菜单（快捷回复） ----
    // 轻气泡面板行长按触发后走这里（内嵌菜单，见
    // toggleLightInlineMenu）。菜单项按通知实际能力出现：
    // 有 RemoteInput 才有「回复」，有已读动作才有「标为
    // 已读」，都没有就用「打开应用回复」兜底；「稍后提醒 /
    // 放入时光机 / 这个应用不再弹」是自有能力。条目被系统
    // 移除时 onNotificationRemoved 里有联动收菜单。

    /** Hook 侧抽到动作时暂存（SystemUI 进程内，静态）。 */
    public static void stashActions(String key, String pkg,
            android.app.Notification n) {
        if (key == null || n == null) {
            return;
        }
        NotifActions a = NotifActions.extract(n, pkg);
        synchronized (ACTIONS_BY_KEY) {
            if (a == null) {
                ACTIONS_BY_KEY.remove(key);
            } else {
                if (ACTIONS_BY_KEY.size() > 300) {
                    ACTIONS_BY_KEY.clear();
                }
                ACTIONS_BY_KEY.put(key, a);
            }
        }
    }

    private static NotifActions actionsFor(String key) {
        if (key == null) {
            return null;
        }
        synchronized (ACTIONS_BY_KEY) {
            return ACTIONS_BY_KEY.get(key);
        }
    }

    /** 菜单动作（回复发送/标已读/稍后/收进回看/不再弹/
     * 打开应用）执行后的「消费」这条通知：走 dissipateOne
     * 老路摘掉在屏胶囊（连带清它的通知动作暂存）。 */
    private void menuConsume(NotifData d) {
        // v564: 轻气泡面板里长按出的菜单，消费的是收纳栈
        // 里的条目（不在屏上，dissipateOne 摘不到）——在栈
        // 里就从栈里摘（处理完即走，不进时光机：时光机只
        // 收「打开/删除/清除」，wei 口径）。不在栈里（经典
        // 胶囊）才走老路。
        if (FeatureFlags.lightMode && lightRemove(d)) {
            return;
        }
    }

    /** v558: 菜单「这个应用以后收纳」点完后，当前这条按
     * 收纳待遇落地：在屏上的走 pileIntoFan 落点收进扇子，
     * 再把可见胶囊摘掉。不走 menuConsume——这条是要
     * 「收起来」，不是「处理掉」。 */
    private void collectCurrentIntoFan(NotifData d) {
        if (d == null) {
            return;
        }
        // v564: 轻气泡下没有扇子落点——这条本来就在收纳栈
        // 里（面板菜单触发），「以后收纳」对它就是保持收纳。
        if (FeatureFlags.lightMode && isOrdinaryForLight(d)) {
            lightCollect(d);
            return;
        }
    }

    /** v570: 菜单条目构建（经典浮层菜单与轻气泡面板内嵌
     * 菜单共用一份）。条目口径：回复/打开应用回复/标为已读
     * 按通知自带能力出现；稍后提醒固定有；放入时光机——经
     * 典看时光机（原回看）开关、轻气泡恒有；这个应用以后
     * 收纳——两边都出现（v595 起轻气泡恢复：收纳档与跟
     * 随档待遇有别，不是死按钮）；这个应用不再弹固定有。条目点击里调
     * 的 dismissMenu() 同时管浮层菜单与内嵌菜单的收起。 */
    private void buildMenuItems(
            android.widget.LinearLayout panel, final NotifData d,
            final NotifActions acts) {
        // 1) 回复（有 RemoteInput 才有）/ 打开应用回复（兜底）。
        if (acts != null && acts.hasReply()) {
            panel.addView(buildMenuRow("↩", "回复", "不用打开应用",
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            toggleMenuReplyBox();
                        }
                    }));
            buildMenuReplyBox(panel, d, acts);
        } else if (d.contentIntent != null) {
            panel.addView(buildMenuRow("➤", "打开应用回复",
                    "该应用不支持直接回复",
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            dismissMenu();
                            openAppForReply(d);
                        }
                    }));
        }
        // 2) 标为已读（通知自带已读动作才有）。
        if (acts != null && acts.hasMarkRead()) {
            panel.addView(buildMenuRow("✓", "标为已读", null,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            dismissMenu();
                            try {
                                acts.markReadIntent.send();
                                FileLog.i("MarkRead sent pkg="
                                        + d.pkg);
                            } catch (Throwable t) {
                                FileLog.i("MarkRead fail pkg="
                                        + d.pkg + " err=" + t);
                            }
                            menuConsume(d);
                        }
                    }));
        }
        // 3) 稍后提醒（自有能力，固定有）。
        panel.addView(buildMenuRow("◷", "稍后提醒", "10 分钟后",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dismissMenu();
                        snoozeNotif(d);
                        menuConsume(d);
                    }
                }));
        // 4) 放入时光机（v570 改名，原「收进回看」；经典看
        // 时光机开关、关着就不出现保持菜单干净；轻气泡里
        // 时光机是本体，恒有）。
        if (FeatureFlags.lightMode) {
            panel.addView(buildMenuRow("↩", "放入时光机", null,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            dismissMenu();
                            lightPushRecall(d);
                            menuConsume(d);
                        }
                    }));
        }
        // 5) v558: 这个应用以后收纳（原「只贴边」待遇，
        // 改名后统一叫收纳）。当前有效规则还是跟随才
        // 显示——已是收纳/永不弹的（含走了「全部应用」
        // 默认条目的）不显示，避免死按钮。落盘与不再弹
        // 同路：广播给 App 进程走 AppRules 单一数据源。
        // v559: 有效值是 POP（显式弹出例外，绕过默认
        // 收纳）时它现在也是照常弹的，同样显示这一行。
        int effRule = AppRules.modeFor(d.pkg);
        // v595: wei 改规矩——轻气泡里「收纳」档的新通知
        // 直接进面板、只提示角标，跟随的照旧闪药丸，两
        // 档待遇有别，这一行在轻气泡下恢复显示（v570 的
        // 移除作废）。
        if (effRule == AppRules.DEFAULT
                || effRule == AppRules.POP) {
            panel.addView(buildMenuRow("⇥", "这个应用以后收纳",
                    null, new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            dismissMenu();
                            try {
                                android.content.Intent ri =
                                        new android.content.Intent(
                                                NotificationService
                                                        .ACTION_SET_APP_RULE);
                                ri.setPackage(
                                        "com.chenan.flymebobo");
                                ri.putExtra("pkg", d.pkg);
                                ri.putExtra("mode",
                                        AppRules.VALUE_EDGE);
                                app.sendBroadcast(ri);
                                FileLog.i("QuickMenu setEdge pkg="
                                        + d.pkg);
                            } catch (Throwable ignored) {
                            }
                            collectCurrentIntoFan(d);
                        }
                    }));
        }
        // 6) 这个应用不再弹（走 AppRules 单一数据源：广播
        // 给 App 进程落盘 + 回广播刷新 SystemUI 的规则表）。
        panel.addView(buildMenuRow("✕", "这个应用不再弹", null,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        dismissMenu();
                        try {
                            android.content.Intent ri =
                                    new android.content.Intent(
                                            NotificationService
                                                    .ACTION_SET_APP_RULE);
                            ri.setPackage("com.chenan.flymebobo");
                            ri.putExtra("pkg", d.pkg);
                            ri.putExtra("mode",
                                    AppRules.VALUE_NEVER);
                            app.sendBroadcast(ri);
                            FileLog.i("QuickMenu never pkg="
                                    + d.pkg);
                        } catch (Throwable ignored) {
                        }
                        menuConsume(d);
                    }
                }));
    }

    /** 菜单行：符号 + 标题 + 右侧小字（照定稿预览）。 */
    private android.widget.LinearLayout buildMenuRow(String glyph,
            String label, String sub, View.OnClickListener onClick) {
        android.widget.LinearLayout row =
                new android.widget.LinearLayout(app);
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));
        // v548: 行宽 MATCH_PARENT——权重分配要有确定的总宽
        // 可分，否则行按内容宽（WRAP_CONTENT）量，label 会被
        // 长 sub 挤没（见下面 label 的注释）。
        row.setLayoutParams(new android.widget.LinearLayout
                .LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT));
        android.widget.TextView g = new android.widget.TextView(app);
        g.setText(glyph);
        g.setTextColor(lpMenuLight()
                ? Color.rgb(15, 23, 42) : Color.WHITE);
        g.setTextSize(15);
        g.setGravity(Gravity.CENTER);
        row.addView(g, new android.widget.LinearLayout.LayoutParams(
                dp(26), android.widget.LinearLayout.LayoutParams
                        .WRAP_CONTENT));
        android.widget.TextView t = new android.widget.TextView(app);
        t.setText(label);
        t.setTextColor(lpMenuLight()
                ? Color.rgb(15, 23, 42) : Color.WHITE);
        t.setTextSize(14);
        // v548: 必须 singleLine + ellipsize。原来 label 没设
        // singleLine：sub 先按期望宽占位（如「该应用不支持
        // 直接回复」10 个字），label+sub 期望宽超过面板内宽
        // 时，带权重的 label 在二次分配里被压到约一个字宽，
        // 中文逐字换行就竖成了一列（wei 截图 4443）。设了
        // 单行省略后，最坏情况是 label 尾部省略，绝不竖排。
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        android.widget.LinearLayout.LayoutParams tlp =
                new android.widget.LinearLayout.LayoutParams(
                        0, android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(10);
        row.addView(t, tlp);
        if (sub != null) {
            android.widget.TextView s =
                    new android.widget.TextView(app);
            s.setText(sub);
            s.setTextColor(lpMenuLight()
                    ? Color.rgb(100, 116, 139)
                    : Color.argb(115, 255, 255, 255));
            s.setTextSize(11.5f);
            s.setSingleLine(true);
            s.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(s, new android.widget.LinearLayout
                    .LayoutParams(
                            android.widget.LinearLayout.LayoutParams
                                    .WRAP_CONTENT,
                            android.widget.LinearLayout.LayoutParams
                                    .WRAP_CONTENT));
        }
        row.setOnClickListener(onClick);
        return row;
    }

    /** 回复输入区（挂在「回复」行下面，初始收起）。 */
    private void buildMenuReplyBox(
            android.widget.LinearLayout panel, final NotifData d,
            final NotifActions acts) {
        final android.widget.LinearLayout box =
                new android.widget.LinearLayout(app);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable bbg = new GradientDrawable();
        bbg.setColor(Color.argb(24, 255, 255, 255));
        bbg.setCornerRadius(dp(14));
        box.setBackground(bbg);
        android.widget.LinearLayout.LayoutParams blp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        blp.leftMargin = dp(2);
        blp.rightMargin = dp(2);
        blp.topMargin = dp(4);
        blp.bottomMargin = dp(2);
        box.setLayoutParams(blp);
        box.setVisibility(View.GONE);

        android.widget.LinearLayout inRow =
                new android.widget.LinearLayout(app);
        inRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        inRow.setGravity(Gravity.CENTER_VERTICAL);
        final android.widget.EditText input =
                new android.widget.EditText(app);
        input.setHint("输入回复…");
        input.setHintTextColor(lpMenuLight()
                ? Color.rgb(148, 163, 184)
                : Color.argb(128, 255, 255, 255));
        input.setTextColor(lpMenuLight()
                ? Color.rgb(15, 23, 42) : Color.WHITE);
        input.setTextSize(13.5f);
        input.setSingleLine(true);
        GradientDrawable ibg = new GradientDrawable();
        ibg.setColor(lpMenuLight()
                ? Color.rgb(241, 245, 249)
                : Color.argb(36, 255, 255, 255));
        ibg.setCornerRadius(dp(999));
        input.setBackground(ibg);
        input.setPadding(dp(13), dp(8), dp(13), dp(8));
        inRow.addView(input, new android.widget.LinearLayout
                .LayoutParams(0, android.widget.LinearLayout
                        .LayoutParams.WRAP_CONTENT, 1f));
        android.widget.TextView send =
                new android.widget.TextView(app);
        send.setText("发送");
        send.setTextColor(Color.WHITE);
        send.setTextSize(13);
        send.setTypeface(send.getTypeface(),
                android.graphics.Typeface.BOLD);
        send.setGravity(Gravity.CENTER);
        GradientDrawable sbg = new GradientDrawable();
        sbg.setColor(Color.rgb(34, 197, 94));
        sbg.setCornerRadius(dp(999));
        send.setBackground(sbg);
        send.setPadding(dp(16), dp(9), dp(16), dp(9));
        android.widget.LinearLayout.LayoutParams slp =
                new android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT,
                        android.widget.LinearLayout.LayoutParams
                                .WRAP_CONTENT);
        slp.leftMargin = dp(8);
        inRow.addView(send, slp);
        box.addView(inRow);

        final android.widget.TextView err =
                new android.widget.TextView(app);
        err.setTextColor(Color.rgb(248, 113, 113));
        err.setTextSize(12);
        err.setPadding(dp(4), dp(6), dp(4), 0);
        err.setVisibility(View.GONE);
        box.addView(err);

        send.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                CharSequence txt = input.getText();
                String text = txt == null ? "" : txt.toString().trim();
                if (text.isEmpty()) {
                    return;
                }
                try {
                    android.os.Bundle results = new android.os.Bundle();
                    results.putCharSequence(
                            acts.remoteInput.getResultKey(), text);
                    android.content.Intent clip =
                            new android.content.Intent();
                    android.app.RemoteInput.addResultsToIntent(
                            new android.app.RemoteInput[]{
                                    acts.remoteInput}, clip, results);
                    acts.replyIntent.send(app, 0, clip);
                    FileLog.i("QuickReply sent pkg=" + d.pkg);
                    dismissMenu();
                    menuConsume(d);
                } catch (Throwable t) {
                    FileLog.i("QuickReply fail pkg=" + d.pkg
                            + " err=" + t);
                    err.setText("发送失败，再试一次或打开应用回复");
                    err.setVisibility(View.VISIBLE);
                }
            }
        });
        menuReplyBox = box;
        menuReplyInput = input;
        menuReplyError = err;
        panel.addView(box);
    }

    private void toggleMenuReplyBox() {
        if (menuReplyBox == null) {
            return;
        }
        boolean show = menuReplyBox.getVisibility() != View.VISIBLE;
        menuReplyBox.setVisibility(show ? View.VISIBLE : View.GONE);
        // v570: 内嵌菜单里的回复框要输入法——面板窗口临时
        // 改可聚焦，收起回复框时恢复（经典浮层菜单窗口本
        // 来就可聚焦，不受影响）。
        if (lightInlineMenu != null) {
            setLightPanelFocusable(show);
            // v574: 回复框展开/收起，菜单变高/变矮，面板
            // 跟着撑开/缩回。
            applyLightScrollCap();
        }
        if (show && menuReplyInput != null) {
            menuReplyInput.requestFocus();
            try {
                android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager)
                                app.getSystemService(
                                        Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.showSoftInput(menuReplyInput,
                            android.view.inputmethod
                                    .InputMethodManager.SHOW_IMPLICIT);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /** 「打开应用回复」：走卡片同款的打开通道；打开成功后按
     * 卡片的老规矩撤销原通知（音乐除外——菜单只对普通胶囊
     * 出现，这里恒为普通通知，仍照规矩判断一次）。 */
    private void openAppForReply(NotifData d) {
        boolean ok = false;
        try {
            ok = openPendingIntent(d.contentIntent, d.pkg,
                    FeatureFlags.miniwindow);
        } catch (Throwable ignored) {
        }
        if (!ok) {
            try {
                android.content.Intent li = app.getPackageManager()
                        .getLaunchIntentForPackage(d.pkg);
                if (li != null) {
                    ok = openIntent(li, FeatureFlags.miniwindow);
                }
            } catch (Throwable ignored) {
            }
        }
        FileLog.i("QuickMenu openApp pkg=" + d.pkg + " ok=" + ok);
        if (ok && !d.isMusic) {
            try {
                android.content.Intent di = new android.content.Intent(
                        NotificationService.ACTION_DISMISS);
                di.putExtra("key", d.key);
                app.sendBroadcast(di);
            } catch (Throwable ignored) {
            }
        }
        if (ok) {
            menuConsume(d);
        }
    }

    /** v547: 统一浮层管理点——长按菜单全局同时只许一个
     * 在屏。show 入口打开前先调它：已开的菜单（包括正
     * 淡出动画中的）立即拆干净，不等动画、不残留透明层
     * 挡触摸或叠暗。 */
    private void closeOverlays() {
        dismissMenuNow();
        // v564: 轻气泡收纳面板也是全局单浮层的一员。
        dismissLightPanel();
    }

    /** v557: 长按菜单开关被关（FEATURE_TOGGLE 分发调用）——
     * 正开着的菜单立即硬摘。旧版 FEATURE_TOGGLE 漏了
     * longPressMenu 分支，关开关收不掉开着的菜单。 */
    public void onLongPressMenuDisabled() {
        dismissMenuNow();
    }

    /** v557: 通知气泡总开关被关（FEATURE_TOGGLE 分发
     * 调用）——全屏浮层一并收掉，别留透明层在屏上。
     * v840: 关开关清存量（开关审计 §0.2）——此前只
     * 收浮层：收纳栈、今日卡摘要行、呼吸灯全留着，
     * 面板照样能开、里面还是关开关之前的内容，用
     * 户视角与开关失效无异。现对齐「全部清除」口
     * 径：栈逐条进时光机（不硬删，重新打开总开关
     * 后还能从时光机找回）、摘要行内存值清掉（落
     * 盘保留，下次生成/到达自会覆盖）、在飞的各类
     * 闪全停、呼吸灯随栈空收起。 */
    public void onNotifMasterDisabled() {
        closeOverlays();
        handler.post(new Runnable() {
            @Override
            public void run() {
                stopLightSummaryFlash();
                stopLightNudgeFlash();
                stopLightArrivalFlash();
                lightTodayLine = null;
                if (!lightStack.isEmpty()) {
                    lightClearAll();
                } else {
                    refreshLightDot();
                    if (lightPanelAdded) {
                        rebuildLightPanelRows();
                    }
                }
                FileLog.i("Light master off -> state"
                        + " cleared");
            }
        });
    }

    /** v557: 菜单锚在场校验——批量路径（场景 flush 等）
     * 走完后调一次：锚数据还在收纳栈或时光机栈里任一处
     * 就算在场；都不在了说明锚被批量路径顺带清掉，菜单
     * 立即收掉，别留一块冲着空气的菜单。 */
    private void dismissMenuIfAnchorGone() {
        if (menuData == null) {
            return;
        }
        NotifData anchor = menuData;
        boolean present = false;
        for (NotifData d : lightStack) {
            if (d == anchor || (d != null && anchor.key != null
                    && anchor.key.equals(d.key))) {
                present = true;
                break;
            }
        }
        if (!present) {
            for (NotifData d : recallStack) {
                if (d == anchor || (d != null && anchor.key != null
                        && anchor.key.equals(d.key))) {
                    present = true;
                    break;
                }
            }
        }
        if (!present) {
            FileLog.i("QuickMenu anchor gone -> dismiss");
            dismissMenuNow();
        }
    }

    private void hideMenuIme() {
        if (menuReplyInput != null) {
            try {
                android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager)
                                app.getSystemService(
                                        Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.hideSoftInputFromWindow(
                            menuReplyInput.getWindowToken(), 0);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /** v557: 全屏浮层统一摘除口——removeViewImmediate 同步
     * 摘，成功才允许调用方清标志/置 null；失败打日志并返回
     * false，调用方保留句柄下次再试。事故复盘（2026-11-26
     * 23:54）：旧写法 removeView 失败被吞、句柄却无条件扔
     * 掉，窗口还挂在 WindowManager 里再没人能摘，全屏透明
     * 层吃掉最近任务的左右滑，只能靠 LSPosed 禁用/启用
     * 模块（进程级清理）才恢复。 */
    private boolean removeOverlayView(View root, String name) {
        if (root == null || wm == null) {
            return true;
        }
        try {
            wm.removeViewImmediate(root);
            FileLog.i("Overlay remove name=" + name);
            return true;
        } catch (Throwable t) {
            FileLog.i("Overlay remove FAIL name=" + name
                    + " err=" + t);
            return false;
        }
    }

    /** v547: 立即拆菜单（无动画）：回复框/锚点字段全清。
     * 经典浮层菜单窗口已随经典模式下线，这里只剩轻气泡
     * 内嵌菜单共用的字段清理。closeOverlays 与菜单收尾
     * 都走这里，保证任何路径关完都不留状态。 */
    private void dismissMenuNow() {
        hideMenuIme();
        menuClosing = false;
        menuReplyBox = null;
        menuReplyInput = null;
        menuReplyError = null;
        menuData = null;
    }

    /** 关菜单：轻气泡内嵌菜单收起 + 共用字段清理。
     * 条目点击里调的 dismissMenu() 管的是面板内嵌菜单
     * （经典浮层菜单窗口已随经典模式下线）。 */
    public void dismissMenu() {
        // v570: 轻气泡内嵌菜单归这里收——摘掉内嵌菜单
        // 本体，行刷新由动作路径（lightRemove 等）自己负责。
        collapseLightInlineMenu();
        dismissMenuNow();
    }

    /** 稍后提醒：快照留住，10 分钟后经 onNotification 重投
     * （打 recalled 标记绕过去重；场景/静默闸门照常过）。 */
    private void snoozeNotif(final NotifData d) {
        if (d == null) {
            return;
        }
        if (d.key != null) {
            Runnable old = snoozeTimers.remove(d.key);
            if (old != null) {
                handler.removeCallbacks(old);
            }
        }
        Runnable r = new Runnable() {
            @Override
            public void run() {
                if (d.key != null) {
                    snoozeTimers.remove(d.key);
                }
                d.recalled = true;
                if (d.key != null) {
                    synchronized (seenNotifKeys) {
                        seenNotifKeys.remove(d.key);
                    }
                }
                FileLog.i("Snooze fire pkg=" + d.pkg);
                onNotification(d);
            }
        };
        if (d.key != null) {
            snoozeTimers.put(d.key, r);
        }
        handler.postDelayed(r, SNOOZE_DELAY_MS);
        FileLog.i("Snooze set pkg=" + d.pkg + " delayMin=10");
    }

    // ---- v525: temporary silence flush plumbing ----
    // The silence state carries its own end timestamp, so the
    // flush does not depend on the APP process: a delayed
    // runnable fires at expiry, and DND-off / state-change
    // broadcasts call maybeFlushSilenceQueue too. Flushing goes
    // back through onNotification, so if another suppression
    // (scene, a fresh silence) is up by then, items simply
    // re-queue — never pop early.

    private final Runnable tsExpiryRunnable = new Runnable() {
        @Override
        public void run() {
            maybeFlushSilenceQueue("expiry", null);
        }
    };

    /** The APP pushed a new silence state (start / end /
     * settings change): re-arm the expiry flush, and flush at
     * once if nothing suppresses anymore (early cancel). */
    public void onTempSilenceStateChanged() {
        onTempSilenceStateChanged(null);
    }

    /** v533: endReason is the APP-side end reason ("cancel" /
     * "expired" / "dndOff") on an end broadcast, null for
     * starts and settings changes. It routes the silence-exit
     * animation: an in-app "cancel" is receipted by the APP
     * itself (MainActivity plays it with the flushed count
     * this process broadcasts back); every other road is
     * receipted here in SystemUI. */
    public void onTempSilenceStateChanged(
            final String endReason) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                scheduleSilenceFlush();
                maybeFlushSilenceQueue("state", endReason);
            }
        });
    }

    /** v531: fullscreen-anim window params, truly edge-to-edge.
     * v529's recipe (TYPE_APPLICATION_OVERLAY + LAYOUT_IN_
     * SCREEN + LAYOUT_NO_LIMITS) still left a bright strip of
     * wallpaper at the very top and bottom on Flyme (wei's
     * screenshot 4366): the window was framed inside the
     * display cutout / system-bar insets. The missing pieces
     * are layoutInDisplayCutoutMode (SHORT_EDGES pre-30,
     * ALWAYS on 30+) and, on API 30+, fitInsetsTypes=0 so no
     * inset type eats into the frame. MATCH_PARENT both ways.
     * v533 (wei): FLAG_NOT_TOUCHABLE — the animation is not
     * tappable and must play to completion; touches fall
     * through to whatever the user is operating underneath. */
    private static WindowManager.LayoutParams
            fullscreenAnimParams(String title) {
        WindowManager.LayoutParams lp =
                new WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams
                                .TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams
                                        .FLAG_NOT_TOUCHABLE
                                | WindowManager.LayoutParams
                                        .FLAG_LAYOUT_IN_SCREEN
                                | WindowManager.LayoutParams
                                        .FLAG_LAYOUT_NO_LIMITS,
                        PixelFormat.TRANSLUCENT);
        lp.gravity = android.view.Gravity.TOP
                | android.view.Gravity.LEFT;
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            lp.layoutInDisplayCutoutMode = WindowManager
                    .LayoutParams
                    .LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            try {
                lp.setFitInsetsTypes(0);
            } catch (Throwable ignored) {
            }
        } else if (android.os.Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager
                    .LayoutParams
                    .LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        lp.setTitle(title);
        return lp;
    }

    /** v529: the DND-linkage start animation veil, while up.
     * v533: the silence-exit animation shares this slot, so a
     * start and an exit receipt never stack. */
    private View silenceAnimVeil;

    /** v533: a silence session (timed, or DND-linkage) is
     * currently suppressing, as last evaluated by
     * maybeFlushSilenceQueue / init. The falling edge is what
     * fires the exit-animation receipt — exactly once per
     * session, whichever road ends it. */
    private boolean silenceSessionOn;

    /** v531: the scene-enter animation veil, while up. */
    private View sceneAnimVeil;

    /** v529: the silence was pulled up by the DND linkage
     * (user opened system Do Not Disturb elsewhere) — play the
     * same start animation the in-app button plays, as the
     * "it really turned on" receipt, on a fullscreen overlay
     * window here in SystemUI. Skipped (never queued for
     * later) while the screen is off or the keyguard is up:
     * a receipt nobody can see is just noise. The window type
     * follows the v483 music-LED recipe — TYPE_APPLICATION_
     * OVERLAY + LAYOUT_IN_SCREEN is what Flyme's window
     * manager actually铺 full-screen. v533: the window is
     * NOT_TOUCHABLE — no tap-to-dismiss, it plays to
     * completion while touches pass through. */
    public void maybePlayDndSilenceAnim() {
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (app == null || wm == null) {
                    return;
                }
                try {
                    android.os.PowerManager pm =
                            (android.os.PowerManager) app
                                    .getSystemService(
                                            Context.POWER_SERVICE);
                    if (pm == null || !pm.isInteractive()) {
                        FileLog.i("TempSilence anim skip"
                                + " (screen off)");
                        return;
                    }
                    if (PrivacyMask.isLocked(app)) {
                        FileLog.i("TempSilence anim skip"
                                + " (locked)");
                        return;
                    }
                    if (silenceAnimVeil != null) {
                        return;
                    }
                    final SilenceAnim.Handle[] hh =
                            new SilenceAnim.Handle[1];
                    SilenceAnim.Handle h = SilenceAnim.create(
                            app, SilenceAnim.subtitleDnd(),
                            new Runnable() {
                                @Override
                                public void run() {
                                    if (hh[0] != null
                                            && silenceAnimVeil
                                                    == hh[0].veil) {
                                        silenceAnimVeil = null;
                                        try {
                                            wm.removeView(
                                                    hh[0].veil);
                                        } catch (Throwable
                                                ignored) {
                                        }
                                    }
                                }
                            });
                    hh[0] = h;
                    WindowManager.LayoutParams lp =
                            fullscreenAnimParams(
                                    "flymebobo-silence-anim");
                    silenceAnimVeil = h.veil;
                    wm.addView(h.veil, lp);
                    h.play();
                    FileLog.i("TempSilence anim play (dnd link)");
                } catch (Throwable t) {
                    silenceAnimVeil = null;
                }
            }
        });
    }

    /** v531: entering a game/video scene — play the SAME v2
     * fullscreen animation the settings switch plays (wei:
     * both scene triggers must look identical), here in
     * SystemUI on the edge-to-edge overlay window. Called
     * from the scene guard listener, which only fires on
     * transitions — entering plays once per scene session,
     * leaving resets, re-entering plays again. Skipped when
     * the scene-mode master switch is off (the gate is off
     * anyway), and while the screen is off or the keyguard
     * is up (never queued for later — same rule as the DND
     * silence receipt). */
    public void maybePlaySceneEnterAnim() {
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (app == null || wm == null) {
                    return;
                }
                if (!FeatureFlags.sceneMode) {
                    return;
                }
                try {
                    android.os.PowerManager pm =
                            (android.os.PowerManager) app
                                    .getSystemService(
                                            Context.POWER_SERVICE);
                    if (pm == null || !pm.isInteractive()) {
                        FileLog.i("SceneAnim skip (screen off)");
                        return;
                    }
                    if (PrivacyMask.isLocked(app)) {
                        FileLog.i("SceneAnim skip (locked)");
                        return;
                    }
                    if (sceneAnimVeil != null) {
                        return;
                    }
                    // v541: 场景动画 30 分钟合并冷却（开/退
                    // 共用），冷却中只跳过动画，场景功能本身
                    // 不受影响；既有规则跳过的不走到这里、不
                    // 消耗机会。
                    long cdEnter = SceneAnimCooldown.remainingMs();
                    if (cdEnter > 0) {
                        FileLog.i("SceneAnim cooldown skip"
                                + " (enter), "
                                + (cdEnter / 60000) + " min left");
                        return;
                    }
                    final SilenceAnim.Handle[] hh =
                            new SilenceAnim.Handle[1];
                    SilenceAnim.Handle h = SilenceAnim.create(
                            app, SilenceAnim.SCENE,
                            SilenceAnim.subtitleScene(),
                            new Runnable() {
                                @Override
                                public void run() {
                                    if (hh[0] != null
                                            && sceneAnimVeil
                                                    == hh[0].veil) {
                                        sceneAnimVeil = null;
                                        try {
                                            wm.removeView(
                                                    hh[0].veil);
                                        } catch (Throwable
                                                ignored) {
                                        }
                                    }
                                }
                            });
                    hh[0] = h;
                    sceneAnimVeil = h.veil;
                    wm.addView(h.veil, fullscreenAnimParams(
                            "flymebobo-scene-anim"));
                    // v541: 确实要播了才记冷却时间。
                    SceneAnimCooldown.markPlayed();
                    h.play();
                    FileLog.i("SceneAnim play (enter scene)");
                } catch (Throwable t) {
                    sceneAnimVeil = null;
                }
            }
        });
    }

    /** v532: leaving a game/video scene — the EXIT receipt,
     * the same v2 fullscreen animation as the entry (wei:
     * exit gets the fullscreen treatment too, only the copy
     * changes). Title 「场景模式已退出」; the subtitle reports
     * the exit flush that just ran in the scene listener —
     * "N 条消息已补弹" with the real flushed count, or
     * "通知恢复正常" when nothing was queued. Called from
     * the scene guard listener right AFTER flushSuppressedQueue
     * ran synchronously, so the animation never delays the
     * re-delivery it receipts. The guard only fires on
     * transitions, so one exit plays once. Same guards as
     * the entry receipt: sceneMode off, screen off or
     * keyguard up → skip, never queued (logged). */
    public void maybePlaySceneExitAnim(final int flushed) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (app == null || wm == null) {
                    return;
                }
                if (!FeatureFlags.sceneMode) {
                    return;
                }
                try {
                    android.os.PowerManager pm =
                            (android.os.PowerManager) app
                                    .getSystemService(
                                            Context.POWER_SERVICE);
                    if (pm == null || !pm.isInteractive()) {
                        FileLog.i("SceneAnim exit skip"
                                + " (screen off)");
                        return;
                    }
                    if (PrivacyMask.isLocked(app)) {
                        FileLog.i("SceneAnim exit skip (locked)");
                        return;
                    }
                    if (sceneAnimVeil != null) {
                        return;
                    }
                    // v541: 与开启共用同一个 30 分钟冷却。
                    long cdExit = SceneAnimCooldown.remainingMs();
                    if (cdExit > 0) {
                        FileLog.i("SceneAnim cooldown skip"
                                + " (exit), "
                                + (cdExit / 60000) + " min left");
                        return;
                    }
                    final SilenceAnim.Handle[] hh =
                            new SilenceAnim.Handle[1];
                    SilenceAnim.Handle h = SilenceAnim.create(
                            app, SilenceAnim.SCENE_EXIT,
                            flushed > 0
                                    ? SilenceAnim
                                            .subtitleSceneExitFlushed(
                                                    flushed)
                                    : SilenceAnim
                                            .subtitleSceneExitEmpty(),
                            new Runnable() {
                                @Override
                                public void run() {
                                    if (hh[0] != null
                                            && sceneAnimVeil
                                                    == hh[0].veil) {
                                        sceneAnimVeil = null;
                                        try {
                                            wm.removeView(
                                                    hh[0].veil);
                                        } catch (Throwable
                                                ignored) {
                                        }
                                    }
                                }
                            });
                    hh[0] = h;
                    sceneAnimVeil = h.veil;
                    wm.addView(h.veil, fullscreenAnimParams(
                            "flymebobo-scene-anim"));
                    // v541: 确实要播了才记冷却时间。
                    SceneAnimCooldown.markPlayed();
                    h.play();
                    FileLog.i("SceneAnim play (exit scene)"
                            + " flushed=" + flushed);
                } catch (Throwable t) {
                    sceneAnimVeil = null;
                }
            }
        });
    }

    /** The system interruption filter changed (any source):
     * if DND just went off and no timed silence is running,
     * whatever it queued can pop now. */
    public void onDndChanged() {
        handler.post(new Runnable() {
            @Override
            public void run() {
                maybeFlushSilenceQueue("dnd", null);
            }
        });
    }

    private void scheduleSilenceFlush() {
        handler.removeCallbacks(tsExpiryRunnable);
        long delay = TempSilence.untilMs
                - System.currentTimeMillis();
        if (delay > 0) {
            handler.postDelayed(tsExpiryRunnable, delay + 500);
        }
    }

    /** v533: the flush evaluation, now also the silence
     * session tracker. While suppression holds it only marks
     * the session on; on the falling edge it flushes first
     * (the re-delivery is never delayed by the animation),
     * then receipts the end:
     *  - the flushed count is broadcast back to the APP on
     *    every session end, so an in-app cancel can print
     *    the real count in its own exit animation;
     *  - unless the end was that in-app cancel (endReason
     *    "cancel" — the APP plays the receipt), SystemUI
     *    plays the exit animation itself: expiry (APP alarm
     *    or this process's own runnable), a manual DND-off
     *    early cancel, and a pure DND-linkage session ending
     *    all land here. */
    private void maybeFlushSilenceQueue(String why,
            String endReason) {
        if (app == null) {
            return;
        }
        if (TempSilence.suppressionOn(app)) {
            silenceSessionOn = true;
            return;
        }
        boolean wasSession = silenceSessionOn;
        silenceSessionOn = false;
        int flushed = 0;
        boolean has;
        synchronized (this.suppressedQueue) {
            has = !this.suppressedQueue.isEmpty();
        }
        if (has) {
            FileLog.i("TempSilence flush why=" + why);
            flushed = flushSuppressedQueue();
        }
        if (!wasSession) {
            return;
        }
        broadcastSilenceFlushed(flushed);
        if (!"cancel".equals(endReason)) {
            maybePlaySilenceExitAnim(flushed);
        }
    }

    /** v533: tell the APP an end-of-silence flush ran and
     * how much it re-delivered (0 included — the APP needs
     * the "nothing was queued" answer too, to print
     * 「通知恢复正常」 without guessing). */
    private void broadcastSilenceFlushed(int n) {
        try {
            Intent i = new Intent(NotificationService
                    .ACTION_TEMP_SILENCE_FLUSHED);
            i.setPackage("com.chenan.flymebobo");
            i.putExtra(TempSilence.EXTRA_FLUSHED, n);
            app.sendBroadcast(i);
            FileLog.i("TempSilence flushed receipt n=" + n);
        } catch (Throwable ignored) {
        }
    }

    /** v533: the silence EXIT receipt — the same v2
     * fullscreen animation as the start (wei: 跟场景退出
     * 同款), moon illustration, title 「临时静默已结束」;
     * the subtitle reports the flush that just ran —
     * "N 条消息已补弹" with the real count, or
     * "通知恢复正常" when nothing was queued. Played by
     * SystemUI for every end road except the in-app cancel
     * (the APP receipts that one itself — see
     * maybeFlushSilenceQueue). Same guards as the start
     * receipt: screen off or keyguard up → skip, never
     * queued for later. Shares the silenceAnimVeil slot
     * with the start animation so the two never stack. */
    public void maybePlaySilenceExitAnim(final int flushed) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (app == null || wm == null) {
                    return;
                }
                try {
                    android.os.PowerManager pm =
                            (android.os.PowerManager) app
                                    .getSystemService(
                                            Context.POWER_SERVICE);
                    if (pm == null || !pm.isInteractive()) {
                        FileLog.i("TempSilence exit anim skip"
                                + " (screen off)");
                        return;
                    }
                    if (PrivacyMask.isLocked(app)) {
                        FileLog.i("TempSilence exit anim skip"
                                + " (locked)");
                        return;
                    }
                    if (silenceAnimVeil != null) {
                        return;
                    }
                    final SilenceAnim.Handle[] hh =
                            new SilenceAnim.Handle[1];
                    SilenceAnim.Handle h = SilenceAnim.create(
                            app, SilenceAnim.SILENCE_EXIT,
                            flushed > 0
                                    ? SilenceAnim
                                            .subtitleSilenceExitFlushed(
                                                    flushed)
                                    : SilenceAnim
                                            .subtitleSilenceExitEmpty(),
                            new Runnable() {
                                @Override
                                public void run() {
                                    if (hh[0] != null
                                            && silenceAnimVeil
                                                    == hh[0].veil) {
                                        silenceAnimVeil = null;
                                        try {
                                            wm.removeView(
                                                    hh[0].veil);
                                        } catch (Throwable
                                                ignored) {
                                        }
                                    }
                                }
                            });
                    hh[0] = h;
                    silenceAnimVeil = h.veil;
                    wm.addView(h.veil, fullscreenAnimParams(
                            "flymebobo-silence-anim"));
                    h.play();
                    FileLog.i("TempSilence exit anim play"
                            + " flushed=" + flushed);
                } catch (Throwable t) {
                    silenceAnimVeil = null;
                }
            }
        });
    }

    /** Scene guard: re-deliver everything queued during a
     * game/video scene. Goes back through onNotification so the
     * normal dedup / grouping / pop logic applies unchanged.
     * v532: returns how many were flushed — the scene-exit
     * animation prints the real count in its subtitle. */
    private int flushSuppressedQueue() {
        java.util.ArrayList<NotifData> copy;
        synchronized (this.suppressedQueue) {
            copy = new java.util.ArrayList<>(this.suppressedQueue);
            this.suppressedQueue.clear();
        }
        if (!copy.isEmpty()) {
            FileLog.i("SceneFlush n=" + copy.size());
        }
        for (NotifData d : copy) {
            onNotification(d);
        }
        // v557: flush 完校验一次菜单锚还在不在场。
        dismissMenuIfAnchorGone();
        return copy.size();
    }

    public void onNotificationRemoved(final String key) {
        if (key == null || app == null) {
            return;
        }
        // v546: 通知被移除——动作暂存清掉，冲它开的菜单收起。
        synchronized (ACTIONS_BY_KEY) {
            ACTIONS_BY_KEY.remove(key);
        }
        if (menuData != null && key.equals(menuData.key)) {
            dismissMenu();
        }
        handler.post(new Runnable() {
            @Override
            public void run() {
                // v576: 轻气泡下载卡随通知移除一起撤。
                if (FeatureFlags.lightMode) {
                    // v665: 通知真撤了，手动删除的记名
                    // 一并清掉。
                    lightDlDismissed.remove(key);
                    // v814: 暂停记名一并清掉防泄漏。
                    lightDlPaused.remove(key);
                    // v769: 已删信息卡名单同口径清理。
                    clearInfoDeletedForKey(key);
                }
                if (FeatureFlags.lightMode
                        && lightDownloads.remove(key) != null) {
                    FileLog.i("Light download removed");
                    refreshLightDot();
                    if (lightPanelAdded
                            && !lightPanelRecallMode) {
                        rebuildLightPanelRows();
                    }
                }
                // v601: 源通知被移除时信息卡联动收（若
                // 它还在收纳栈里，removeNotifByKey 那条
                // 路也会经 lightPushRecall 再收一次，幂
                // 等无碍）。
                if (FeatureFlags.lightMode
                        && lightInfoKeyToId.containsKey(key)) {
                    removeInfoCardForKey(key);
                    refreshLightDot();
                    if (lightPanelAdded
                            && !lightPanelRecallMode) {
                        rebuildLightPanelRows();
                    }
                }
            }
        });
    }

    /** v244: verification-code keywords (auto-copy). */
    private static final String[] VERIFY_KEYWORDS =
            new String[]{"验证码", "校验码", "动态码"};
    /** v244: pickup-code keywords (auto-pin). Meituan
     * self-pickup is 取餐码 / 自提码; couriers and lockers use
     * 取件码 / 取货码 / 提货码. */
    private static final String[] PICKUP_KEYWORDS = new String[]{
            "取货码", "取件码", "提货码", "取餐码", "自提码",
            "寄存码", "领取码"};

    /** v244: find a code near one of the keywords. Returns
     * {code, matchedKeyword} or null. A code is 4-8 digits
     * within ~12 chars after the keyword ("验证码是 123456")
     * or before it ("123456是您的验证码"); pickup codes may
     * also be alphanumeric as long as they contain a digit
     * ("取件码 A1234"). Pickup keywords are tried first —
     * they are more specific than the generic verify words. */
    private static String[] extractCode(String title, String text) {
        String s = (title != null ? title : "")
                + "\n" + (text != null ? text : "");
        if (s.trim().isEmpty()) {
            return null;
        }
        String[] r = findCodeNear(s, PICKUP_KEYWORDS, true);
        if (r != null) {
            return r;
        }
        r = findCodeNear(s, VERIFY_KEYWORDS, false);
        if (r != null) {
            return r;
        }
        // v245: locker / courier phrasing with no code keyword —
        // "请凭173351...取件" (百为智能) and "凭10-18-0413取件"
        // (菜鸟驿站). The code sits right after 凭: plain 4-8
        // digits, or hyphenated groups (10-18-0413). A time
        // like 19:00 is safe — it sits BEFORE 凭, and the
        // pattern only reads what follows it.
        java.util.regex.Matcher pm = java.util.regex.Pattern.compile(
                "凭\\s*([0-9]{4,8}|[0-9]{2,4}(?:-[0-9]{2,4}){1,2})")
                .matcher(s);
        if (pm.find()) {
            return new String[]{pm.group(1), "取件码"};
        }
        // v248: English (WeChat verifying / Meta confirmation
        // code / two-factor authentication). Tried last, after
        // all Chinese patterns.
        return findEnglishCode(s);
    }

    /** v593: 从通知原文里认有效期——「有效期1分钟」
     * 「5分钟内有效」「10分钟后过期」「valid for 5
     * minutes」这类通知自己写明时长的，才有倒计时数
     * 据；认不出返回 0（不编倒计时）。 */
    private static long parseCodeValidityMs(String title,
            String text) {
        String s = (title != null ? title : "")
                + "\n" + (text != null ? text : "");
        String[][] pats = new String[][]{
                {"有效期[^0-9]{0,4}([0-9]+)\\s*(小时|分钟|分|秒)"},
                {"([0-9]+)\\s*(小时|分钟|分)内有效"},
                {"([0-9]+)\\s*(小时|分钟|分)后(过期|失效)"},
                {"(?i)valid for ([0-9]+)\\s*(hours?|minutes?|mins?|seconds?)"},
                {"(?i)expires? in ([0-9]+)\\s*(hours?|minutes?|mins?)"}};
        for (String[] p : pats) {
            try {
                java.util.regex.Matcher m =
                        java.util.regex.Pattern.compile(p[0])
                                .matcher(s);
                if (m.find()) {
                    long n = Long.parseLong(m.group(1));
                    String u = m.group(2);
                    if (u.startsWith("小")
                            || u.toLowerCase().startsWith("h")) {
                        return n * 3600_000L;
                    }
                    if (u.startsWith("秒")
                            || u.toLowerCase().startsWith("s")) {
                        return n * 1000L;
                    }
                    return n * 60_000L;
                }
            } catch (Throwable ignored) {
            }
        }
        return 0;
    }

    /** v245: smart-locker cabinet/box number. "第17箱" (百为智能),
     * "2-01智能柜" (韵达), "1号快递柜". Returns the cabinet
     * string (e.g. "第17箱", "2-01柜", "1号柜") or null.
     * The hyphenated cabinet (2-01) is only matched when 柜
     * follows it, so a hyphenated pickup code (10-18-0413)
     * is never mistaken for a cabinet. */
    private static String extractCabinet(String title, String text) {
        String s = (title != null ? title : "")
                + "\n" + (text != null ? text : "");
        if (s.trim().isEmpty()) {
            return null;
        }
        java.util.regex.Matcher m1 = java.util.regex.Pattern.compile(
                "第([0-9]+)箱").matcher(s);
        if (m1.find()) {
            return "第" + m1.group(1) + "箱";
        }
        java.util.regex.Matcher m2 = java.util.regex.Pattern.compile(
                "([0-9]+-[0-9]+)[智能]*柜").matcher(s);
        if (m2.find()) {
            return m2.group(1) + "柜";
        }
        java.util.regex.Matcher m3 = java.util.regex.Pattern.compile(
                "([0-9]+)号快递柜").matcher(s);
        if (m3.find()) {
            return m3.group(1) + "号柜";
        }
        return null;
    }

    private static String[] findCodeNear(String s, String[] keywords,
            boolean allowAlpha) {
        for (String kw : keywords) {
            int idx = s.indexOf(kw);
            if (idx < 0) {
                continue;
            }
            // Code after the keyword: "验证码是 123456".
            String after = s.substring(idx + kw.length());
            java.util.regex.Matcher m =
                    java.util.regex.Pattern.compile("[0-9]{4,8}")
                            .matcher(after);
            if (m.find() && m.start() < 12) {
                return new String[]{m.group(), kw};
            }
            // Code before the keyword: "123456是您的验证码".
            String before = s.substring(0, idx);
            java.util.regex.Matcher m2 =
                    java.util.regex.Pattern.compile("[0-9]{4,8}")
                            .matcher(before);
            String last = null;
            int lastStart = -1;
            while (m2.find()) {
                last = m2.group();
                lastStart = m2.start();
            }
            if (last != null && before.length() - lastStart < 16) {
                return new String[]{last, kw};
            }
            // Alphanumeric pickup code: "取件码 A1234".
            if (allowAlpha) {
                java.util.regex.Matcher m3 = java.util.regex.Pattern
                        .compile("[A-Za-z0-9]{4,8}").matcher(after);
                while (m3.find() && m3.start() < 12) {
                    String c = m3.group();
                    if (c.matches(".*[0-9].*")) {
                        return new String[]{c, kw};
                    }
                }
            }
        }
        return null;
    }

    /** v248: English code recognition. Keywords are matched
     * case-insensitively; the window is 25 non-digit chars
     * because English puts words between the keyword and the
     * code ("verifying mobile number (335403)"). Both orders
     * are covered: code after the keyword ("Your OTP is
     * 482915") and code before it ("332641 is your Meta
     * confirmation code.", "Use 838516 for two-factor
     * authentication"). Returns {code, "验证码"} or {code,
     * "取件码"} (Chinese labels, so the rest of the pipeline
     * works unchanged), or null. */
    private static String[] findEnglishCode(String s) {
        String verify = "(?:verif\\w*|otp|one[\\s-]time code|"
                + "authentication code|two-factor authentication|"
                + "two-factor|2fa|security code|confirmation code|"
                + "confirm code|passcode)";
        String pickup = "(?:pickup code|pick[\\s-]up code|"
                + "collection code|parcel code|delivery code)";
        java.util.regex.Matcher m;
        // Code after the keyword (pickup first — more specific).
        m = java.util.regex.Pattern.compile(
                "(?i)" + pickup + "[^0-9]{0,25}([0-9]{4,8})")
                .matcher(s);
        if (m.find()) {
            return new String[]{m.group(1), "取件码"};
        }
        m = java.util.regex.Pattern.compile(
                "(?i)" + verify + "[^0-9]{0,25}([0-9]{4,8})")
                .matcher(s);
        if (m.find()) {
            return new String[]{m.group(1), "验证码"};
        }
        // Code before the keyword.
        m = java.util.regex.Pattern.compile(
                "(?i)([0-9]{4,8})[^0-9]{0,25}" + pickup)
                .matcher(s);
        if (m.find()) {
            return new String[]{m.group(1), "取件码"};
        }
        m = java.util.regex.Pattern.compile(
                "(?i)([0-9]{4,8})[^0-9]{0,25}" + verify)
                .matcher(s);
        if (m.find()) {
            return new String[]{m.group(1), "验证码"};
        }
        return null;
    }

    /** v244: is this keyword a pickup keyword? (Decides
     * auto-copy: verification codes copy, pickup codes do not.) */
    private static boolean isPickupKeyword(String kw) {
        if (kw == null) {
            return false;
        }
        for (String k : PICKUP_KEYWORDS) {
            if (k.equals(kw)) {
                return true;
            }
        }
        return false;
    }

    /** v244: copy a verification code to the clipboard and
     * confirm with a short Toast. Runs in SystemUI, which may
     * write the clipboard.
     * v540: 入口先过「自动复制验证码」开关（FeatureFlags
     * .autoCopyCode，默认开 = 老行为）——关掉后验证码只显示
     * 不复制，识别/钉住都不受影响。 */
    private void autoCopyVerifyCode(String code) {
        if (!FeatureFlags.autoCopyCode) {
            return;
        }
        if (code == null || app == null) {
            return;
        }
        try {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager)
                    app.getSystemService(
                            android.content.Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(
                        android.content.ClipData.newPlainText(
                                "验证码", code));
                // v524: 打码状态下 Toast 也不露码（剪贴板还是真码）。
                String toast = PrivacyMask.shouldMask(app)
                        ? "验证码已复制"
                        : "验证码 " + code + " 已复制";
                android.widget.Toast.makeText(app,
                        toast,
                        android.widget.Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
        }
    }

    /** v720: 入口裁决日志——popCapsule 对普通通知的
     * 每个决定点调用（收纳 / 经典真弹 / 轻气泡放行）。
     * 本进程前 20 条必打，之后只在裁决组合变化时打。
     * wei 2026-11-29 实测「重启后变经典、开一次 App
     * 才恢复」：日志里载入行全是 mode=true，却没有任何
     * 一行记录入口当时按哪个模式处理——这行就是补上
     * 的那只眼睛。再复现时看它：light=false 是旗子被
     * 写回了关；light=true collected=false 是分支里
     * 另有闸门。只在主线程（handler）跑，无需同步。 */
    private void logIntakeDecision(NotifData d, boolean collected) {
        if (d == null) {
            return;
        }
        boolean light = FeatureFlags.lightMode;
        boolean changed = !intakeLogHasLast
                || light != intakeLogLastLight
                || collected != intakeLogLastCollected;
        if (!changed && intakeLogCount >= 20) {
            return;
        }
        intakeLogCount++;
        intakeLogHasLast = true;
        intakeLogLastLight = light;
        intakeLogLastCollected = collected;
        FileLog.i("Intake light=" + light
                + " collected=" + collected
                + " pkg=" + d.pkg);
    }

    private void popCapsule(NotifData data) {
        // v504 (2.4.2): per-app rules (AppRulesActivity, backlog
        // #5). NEVER = this app's notifications never enter the
        // light stack (the system notification itself is
        // untouched). Calls are exempt. EDGE (收纳) vs POP
        // (放行) is decided inside the light intake below.
        if (data != null && !data.isCall && data.pkg != null) {
            int rule = AppRules.modeFor(data.pkg);
            if (rule == AppRules.NEVER) {
                return;
            }
        }
        // v564: 轻气泡分支（在经典开关与后续全部逻辑之前；
        // lightMode 关时整段不存在）。普通通知：安静规则
        // NEVER 已在上面否决；「弹出」(POP) = 放行系统正常
        // 通知——不收不弹（NS 侧同步不撤这条，见
        // NotificationService 的 Light release）；「收纳」
        // (EDGE) 与默认一律入轻气泡收纳栈。音乐：不弹胶囊，
        // 只更新面板音乐卡状态。v576: 下载同样不弹经典胶
        // 囊，进面板当卡片；实况/导航/公交不接入轻气泡、
        // 也不弹经典胶囊（wei：轻气泡切换后不能显示经典
        // 模式内容），系统通知原样留在通知栏。
        if (FeatureFlags.lightMode && data != null
                && !data.isCall && data.pkg != null) {
            if (data.isMusic) {
                if (FeatureFlags.lightMusicCard) {
                    if (FeatureFlags.notif
                            && FeatureFlags.music) {
                        lightMusicIn(data);
                    }
                    return;
                }
                // v578: 「音乐卡片」关——不显示卡片，音乐
                // 按普通通知收纳（POP 仍放行；NEVER 已在
                // 上面否决）。
                if (!FeatureFlags.notif) {
                    return;
                }
                if (AppRules.modeFor(data.pkg)
                        == AppRules.POP) {
                    FileLog.i("Light release pkg=" + data.pkg);
                    return;
                }
                lightCollectMusicOff(data);
                return;
            }
            if (data.isDownload) {
                if (FeatureFlags.notif && FeatureFlags.dl) {
                    lightDownloadIn(data);
                }
                return;
            }
            if (data.isLive || data.isNavi || data.isBus) {
                return;
            }
            if (isOrdinaryForLight(data)) {
                // v800: 自家 AI 通知在 intake 就拦下（断
                // 自循环，见 isOwnAiNotice）——不识别码、
                // 不收纳、不触发 AI；通知本身照常留在通
                // 知栏。
                if (isOwnAiNotice(data)) {
                    FileLog.i("Light intake skip own ai-notif"
                            + " ch=" + data.channelId);
                    return;
                }
                if (!FeatureFlags.notif) {
                    logIntakeDecision(data, false);
                    return;
                }
                if (AppRules.modeFor(data.pkg) == AppRules.POP) {
                    FileLog.i("Light release pkg=" + data.pkg);
                    logIntakeDecision(data, false);
                    return;
                }
                // v587: 验证码识别搬进轻气泡——经典路径的
                // 识别点在本分支之后，轻气泡以前从没给
                // data.code 赋过值。同款识别（含柜号），
                // 识别完再收纳。
                if (FeatureFlags.code && data.code == null) {
                    // v602: 识别看全文（fullText）——取件
                    // 码/验证码常在 bigText 里，短正文会被
                    // 应用截断（实测菜鸟取件码短正文只到
                    // 「取件码：8」）。
                    String[] found = extractCode(data.title,
                            data.fullText());
                    if (found != null) {
                        data.code = found[0];
                        data.codeLabel = found[1];
                        data.isPickupCode =
                                isPickupKeyword(found[1]);
                        if (data.isPickupCode) {
                            data.cabinet = extractCabinet(
                                    data.title, data.fullText());
                        }
                    }
                }
                boolean freshLight = true;
                if (data.key != null) {
                    for (NotifData e : lightStack) {
                        if (data.key.equals(e.key)) {
                            freshLight = false;
                            break;
                        }
                    }
                }
                logIntakeDecision(data, true);
                lightCollect(data);
                // v587: 验证码自动复制搬过来（wei 定）——
                // 与经典同口径：只复制验证码不复制取件码，
                // 只在新条目上复制一次（同 key 更新不重
                // 复），开关在 autoCopyVerifyCode 里。
                if (freshLight && data.code != null
                        && !data.isPickupCode) {
                    autoCopyVerifyCode(data.code);
                }
                // v586: 轻气泡新通知也响一声（wei 定：
                // 「轻气泡新通知提示一下」）。
                // v723: 模块自有提示音整个取消——改由
                // OrigSound 补播原通知自带的声音（系统那个
                // 声）：原通知被撤除时系统音跟着消失，这里
                // 补回来；静音/勿扰/1 秒节流在 OrigSound
                // 里。补播门（origCancelled）：只在原通知
                // 真被撤除时补播；放行/保留原通知/未接管时
                // 原通知还在、系统自己会响，不补（v830 口
                // 径）。菜单重收（collectCurrentIntoFan）
                // 不走这里，不会响。
                OrigSound.replay(app, data);
                return;
            }
        }
    }

    /** Live download progress (v95, v98, v99): update the capsule's
     * lines in place (same key), so the percent ticks up in real time.
     * Title is "正在下载 45%", text is the content. */
    public void updateDownloadProgress(final String key,
            final String title, final String text, final int pct,
            final boolean completed) {
        if (key == null || title == null) {
            return;
        }
        handler.post(new Runnable() {
            @Override
            public void run() {
                // v576: 轻气泡下载——进度进面板下载卡，
                // 原地刷新（无经典下载胶囊）。
                lightDownloadProgress(key, title, text, pct,
                        completed);
            }
        });
    }

    public void updateMusicLyric(final String key, final String lyric,
            final String lyricSrc) {
        if (key == null || lyric == null) {
            return;
        }
        // v617: 歌词来源记在 SystemUI 侧——NS 进程的
        // FileLog 不落这个文件（两份日志实测零条），
        // 来源随 ACTION_LYRIC 广播带过来在这边记。
        FileLog.i("Lyric line src="
                + (lyricSrc == null ? "unknown" : lyricSrc)
                + " -> " + lyric);
        handler.post(new Runnable() {
            @Override
            public void run() {
                // v564: 轻气泡音乐卡歌词行跟随。
                if (FeatureFlags.lightMode
                        && lightMusicData != null
                        && key.equals(lightMusicData.key)) {
                    lightMusicLyric = lyric;
                    if (lightMusicData != null) {
                        lightMusicData.lyrics = lyric;
                    }
                    if (lightMusicLyricView != null
                            && lightPanelAdded) {
                        lightMusicLyricView.setText(lyric);
                        // v568: 换行后重选一次，跑马灯从新
                        // 行起滚（经典重绑同款做法）。
                        lightMusicLyricView.setSelected(false);
                        lightMusicLyricView.setSelected(true);
                        lightMusicLyricView.setVisibility(
                                lyric.isEmpty() ? View.GONE
                                        : View.VISIBLE);
                    }
                    // v565: 歌词跟随开着时，新行按到达
                    // 药丸同款在边缘亮一次；NS 的「找不到
                    // 当前歌词」是占位提示，不是歌词，不亮。
                    if (lightLyricFollow && !lyric.isEmpty()
                            && !"找不到当前歌词".equals(lyric)) {
                        flashLightLyricPill(lyric);
                    }
                }
                // v566 诊断：跟随开着、NS 也发了歌词，却
                // 对不上当前音乐 key——打一条，下次中途
                // 停能分清是 key 漂移还是 NS 没发。
                if (FeatureFlags.lightMode && lightLyricFollow
                        && lightMusicData != null
                        && !key.equals(lightMusicData.key)) {
                    FileLog.i("Light lyric keymiss got=" + key
                            + " want=" + lightMusicData.key);
                }
            }
        });
    }

    // ---- v376: right-side call window ----

    /** v171: send a music control command to the module process. */
    private void sendMusicControl(String command, long seekMs) {
        try {
            android.content.Intent intent = new android.content.Intent(
                    NotificationService.ACTION_MUSIC_CONTROL);
            intent.putExtra("command", command);
            if (seekMs >= 0) {
                intent.putExtra("seek_position", seekMs);
            }
            app.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
    }

    /** v171: progress tick from the module — update the open music
     * card's bar, times and play/pause icon (only when the open
     * card is the music notification for this key). */
    public void onMusicProgress(String key, long positionMs,
            long durationMs, boolean playing, boolean favorite,
            boolean hasFavorite) {
        try {
            // v478: 反方向的钟——播放状态变了就同步跑马灯：开关开着
            // 且正在放音乐才亮，暂停/停了就灭。
            if (playing != musicLedPlaying) {
                musicLedPlaying = playing;
                if (playing) {
                    // v507: not while a game/video scene is up.
                    if (FeatureFlags.musicLed && !sceneSuppressed) {
                        showMusicLed();
                    }
                } else {
                    hideMusicLed();
                }
            }
            // v332: the old cardKey gate ("only update while a card
            // is open") starved the COLLAPSED music capsule — with
            // no card open cardKey is null, so updateMusicProgress
            // was never called and the capsule's volume bars sat at
            // minimum ("....", user 2026-11-21 "音量条没动" three
            // times, across the Handler and the ValueAnimator
            // rewrites — the animator was never the problem). The
            // capsule's motion (notes F, volume bars, breathing C)
            // lives on the collapsed capsule and needs the 1s tick
            // whether a card is open or not. Find the music capsule
            // by key and update it either way; the card UI (seek /
            // time) is harmless when the card is closed.
            // v564: 轻气泡音乐状态跟随会话广播（面板音乐卡
            // 的进度/播放态、呼吸灯变色都读这份状态）。
            if (FeatureFlags.lightMode && lightMusicData != null
                    && key != null
                    && key.equals(lightMusicData.key)) {
                lightMusicPosMs = positionMs;
                lightMusicDurMs = durationMs;
                if (playing != lightMusicPlaying) {
                    lightMusicPlaying = playing;
                    if (lightPanelAdded) {
                        updateLightMusicProgressViews();
                    }
                }
                // v565: 收藏真值随 tick 对齐（会话暴露了
                // heart rating 才有这一路；没有就保留本地
                // 翻转的状态）。
                if (hasFavorite) {
                    lightMusicHasFavorite = true;
                    if (favorite != lightMusicFavorite) {
                        lightMusicFavorite = favorite;
                        if (lightPanelAdded) {
                            updateLightMusicProgressViews();
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }




    /** v204: full music state from the session (1.0.5
     * sendMusicStateFromController) — a manual skip changes the
     * session metadata immediately, so the card's title/artist
     * follow without waiting for a new notification. Only the
     * matching music capsule is updated, and only when the
     * broadcast title/artist actually differ.
     * v212 (user 2026-11-20, Flyme only): the old guard returned
     * early unless a card was open, so the dock capsule stayed on
     * the old song until the user expanded the card and shrank it
     * back ("要我展开卡片之后缩小他才变"). For Flyme, update the
     * capsule even with no card open.
     * v217 (user 2026-11-20, generic): the same staleness was
     * reported for QQ Original / NetEase / Qishui ("胶囊切歌不
     * 刷新" / "只有点卡卡片才会一起刷新") — the session knew the
     * new song but the capsule never heard it without an open
     * card. The guard is gone for ALL music now: the capsule
     * follows the session whether or not a card is open. The
     * key+isMusic match below still scopes the update to the
     * one music capsule for this key. */
    public void onMusicState(String key, String title, String artist) {
        try {
            // v564: 轻气泡音乐卡的歌名/歌手跟随会话（切歌
            // 立刻换，不等新通知）。
            if (FeatureFlags.lightMode && lightMusicData != null
                    && key != null
                    && key.equals(lightMusicData.key)) {
                boolean changed = false;
                if (title != null && !title.isEmpty()
                        && !title.equals(lightMusicTitle)) {
                    lightMusicTitle = title;
                    changed = true;
                }
                if (artist != null && !artist.isEmpty()
                        && !artist.equals(lightMusicArtist)) {
                    lightMusicArtist = artist;
                    changed = true;
                }
                if (changed && lightPanelAdded) {
                    rebuildLightPanelRows();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public void onMusicArt(String key,
            android.graphics.Bitmap art) {
        try {
            // v564: 轻气泡音乐卡封面跟随会话。
            if (FeatureFlags.lightMode && lightMusicData != null
                    && key != null && art != null
                    && key.equals(lightMusicData.key)) {
                lightMusicArt = art;
                if (lightPanelAdded) {
                    rebuildLightPanelRows();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    // ---- Open app (v143, ported whole from 1.x BubbleManager,
    // fixed14/88/143 — user 2026-11-18 "把代码完整拿过来，别做改变
    // 了" / "照搬改成我们能用的"). freeform = small window. ----
    private boolean openPendingIntent(
            android.app.PendingIntent pi, String pkg, boolean freeform) {
        if (pi == null) {
            return false;
        }
        try {
            android.os.Bundle opts = makeFreeformOptions(pkg, freeform);
            try {
                if (opts != null) {
                    pi.send(app, 0, null, null, null, null, opts);
                } else {
                    pi.send();
                }
                return true;
            } catch (Throwable th) {
                try {
                    pi.send();
                    return true;
                } catch (Throwable ignored) {
                    return false;
                }
            }
        } catch (Throwable ignored) {
            return false;
        }
    }

    private boolean openIntent(
            android.content.Intent intent, boolean freeform) {
        if (intent == null) {
            return false;
        }
        try {
            intent.addFlags(
                    android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            String targetPkg = intent.getPackage();
            if (targetPkg == null && intent.getComponent() != null) {
                targetPkg = intent.getComponent().getPackageName();
            }
            android.os.Bundle opts =
                    makeFreeformOptions(targetPkg, freeform);
            if (opts != null) {
                app.startActivity(intent, opts);
            } else {
                app.startActivity(intent);
            }
            return true;
        } catch (Throwable th) {
            try {
                app.startActivity(intent);
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }
    }

    private boolean prepareFlymeMiniWindow(String pkg) {
        if (pkg == null) {
            return false;
        }
        try {
            Class<?> cls =
                    Class.forName("flyme.view.WindowManagerExt");
            Object inst = cls.getMethod("getInstance",
                    Context.class).invoke(null, app);
            if (inst == null) {
                return false;
            }
            cls.getMethod("setStartWindowMode", String.class)
                    .invoke(inst, pkg);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void clearFlymeMiniWindow(String pkg) {
        if (pkg == null) {
            return;
        }
        try {
            Class<?> cls =
                    Class.forName("flyme.view.WindowManagerExt");
            Object inst = cls.getMethod("getInstance",
                    Context.class).invoke(null, app);
            if (inst == null) {
                return;
            }
            try {
                cls.getMethod("setStartWindowMode", String.class,
                        Boolean.TYPE).invoke(inst, pkg, Boolean.FALSE);
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }
    }

    private android.os.Bundle makeFreeformOptions(
            String pkg, boolean freeform) {
        final int WINDOWING_MODE_FULLSCREEN = 1;
        final int WINDOWING_MODE_FREEFORM = 5;
        if (!freeform) {
            // Fullscreen: clear any persisted mini-window mode, then
            // launch with explicit fullscreen windowing mode (fixed143
            // all-ROM background-start opt-in).
            clearFlymeMiniWindow(pkg);
            try {
                android.app.ActivityOptions opts =
                        android.app.ActivityOptions.makeBasic();
                try {
                    android.app.ActivityOptions.class.getMethod(
                            "setLaunchWindowingMode", Integer.TYPE)
                            .invoke(opts, WINDOWING_MODE_FULLSCREEN);
                } catch (Throwable ignored) {
                }
                if (android.os.Build.VERSION.SDK_INT >= 34) {
                    try {
                        opts.setPendingIntentBackgroundActivityStartMode(1);
                    } catch (Throwable ignored) {
                    }
                } else {
                    try {
                        android.app.ActivityOptions.class.getMethod(
                                "setPendingIntentBackgroundActivityStartMode",
                                Integer.TYPE).invoke(opts, 1);
                    } catch (Throwable ignored) {
                    }
                }
                return opts.toBundle();
            } catch (Throwable ignored) {
                return null;
            }
        }
        try {
            android.app.ActivityOptions opts =
                    android.app.ActivityOptions.makeBasic();
            // Flyme path first: proprietary small window.
            if (prepareFlymeMiniWindow(pkg)) {
                if (android.os.Build.VERSION.SDK_INT >= 34) {
                    try {
                        opts.setPendingIntentBackgroundActivityStartMode(1);
                    } catch (Throwable ignored) {
                    }
                }
                android.os.Bundle bundle = opts.toBundle();
                bundle.putBoolean("start_windowmode", true);
                return bundle;
            }
            // Standard Android freeform fallback (non-Flyme devices).
            float f = 1080f;
            float f2 = 2400f;
            try {
                android.util.DisplayMetrics dm =
                        app.getResources().getDisplayMetrics();
                f = dm.widthPixels;
                f2 = dm.heightPixels;
            } catch (Throwable ignored) {
            }
            android.graphics.Rect rect = new android.graphics.Rect(
                    Math.round(0.075f * f), Math.round(0.175f * f2),
                    Math.round(f * 0.925f), Math.round(f2 * 0.825f));
            opts.setLaunchBounds(rect);
            try {
                android.app.ActivityOptions.class.getMethod(
                        "setLaunchWindowingMode", Integer.TYPE)
                        .invoke(opts, WINDOWING_MODE_FREEFORM);
            } catch (Throwable ignored) {
            }
            return opts.toBundle();
        } catch (Throwable ignored) {
            return null;
        }
    }





    // ---------- v647 手动识别（识屏 / 文字） ----------

    /** 识屏入口（磁贴 / Flyme 识屏栏「识别」钮
     * 共用）：点一下识别当前屏。
     * v728 探针口径：起扫光动画 → 本进程截屏存
     * PNG 到共享目录 → 广播 ACTION_OCR_REQUEST
     * （src + 图片路径）给 Aicy 进程里的
     * OcrDirectProbe：方案 A 直调
     * PlatformOcrEngine 取字，快速失败退方案 B
     * 广播中继（ScreenOcrRelay）；结果经
     * onScreenOcrDeliver 回来。v733 起回执不再
     * 停在报字数：探针日志保留，全文直喂 AI
     * 识别（见 onScreenOcrDeliver）。截屏在广播后 500ms
     * 做，给控制中心面板 / 识屏栏留出收起时间；
     * 截屏失败也照发请求（无图），Aicy 侧会直接
     * 退方案 B。这边 16 秒超时再兜一层。 */
    public void startScreenRecognize(String src) {
        if (!FeatureFlags.manualRecognize || scanRunning) {
            return;
        }
        scanRunning = true;
        ocrSrc = src == null ? "" : src;
        final int seq = ++scanSeq;
        final String fsrc = ocrSrc;
        // v781: src=explain（识屏菜单「识别」）
        // 这条链全程无框——不显示扫光蓝框
        // overlay，识别本体照常跑；其他来源
        // （磁贴已撤、分享/快捷方式链）照旧
        // 有框，不动。
        if ("explain".equals(fsrc)) {
            FileLog.i("Scan frame skipped src=explain");
        } else {
            showScanAnimation();
        }
        FileLog.i("Tile recognize start src=" + fsrc);
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!scanRunning || seq != scanSeq) {
                    return;
                }
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        String shotPath = "";
                        try {
                            android.graphics.Bitmap bmp =
                                    ScreenCapture.capture();
                            if (bmp != null) {
                                java.io.File f = new java.io
                                        .File(SettingsStore
                                                .DIR_PUBLIC,
                                                "ocr_probe.png");
                                if (ScreenCapture.savePng(
                                        bmp, f) != null) {
                                    shotPath =
                                            f.getAbsolutePath();
                                    FileLog.i("OCR probe shot ok "
                                            + bmp.getWidth()
                                            + "x"
                                            + bmp.getHeight()
                                            + " via "
                                            + ScreenCapture
                                                    .lastPath
                                            + " src=" + fsrc);
                                } else {
                                    FileLog.i("OCR probe shot save fail "
                                            + ScreenCapture
                                                    .lastError
                                            + " src=" + fsrc);
                                }
                                bmp.recycle();
                            } else {
                                FileLog.i("OCR probe shot fail "
                                        + ScreenCapture
                                                .lastError
                                        + " src=" + fsrc);
                            }
                        } catch (Throwable t) {
                            FileLog.i("OCR probe shot err "
                                    + t + " src=" + fsrc);
                        }
                        try {
                            Intent it = new Intent(
                                    ScreenOcrRelay
                                            .ACTION_OCR_REQUEST);
                            it.putExtra("src", fsrc);
                            it.putExtra("shot", shotPath);
                            app.sendBroadcast(it);
                            FileLog.i("OCR probe request sent src="
                                    + fsrc + " shot="
                                    + shotPath);
                        } catch (Throwable t) {
                            FileLog.i("Tile recognize send fail "
                                    + t);
                        }
                    }
                }, "ocr-shot").start();
            }
        }, 500);
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (scanRunning && seq == scanSeq) {
                    stopScanAnimation();
                    FileLog.i("OCR probe timeout src="
                            + fsrc);
                    showManualPill(
                            "没拿到当前屏的文字，再试一次",
                            false);
                }
            }
        }, 16000);
    }

    /** v733: OCR 全文投递口（磁贴截屏+中继、
     * 识屏栏缓存直达共用）。探针日志保留
     * （OCR relay got len= + OCR sample），
     * 但回执不再停在报字数：全文直喂 AI 识别
     * ——广播给 NS 的 OCR 专线（现有 AI 通道
     * + 手动识别提示词，不走 onScreenOcrText
     * 的本地规则前置解析）。验证码红线在外
     * 送前本地拦一道（短文本 + 验证码语义命
     * 中就不发，本地药丸提示；NS 侧再拦一
     * 道）。迟到/重复的磁贴回执（本轮已收
     * 尾、src 又不是 aibar 直达）照旧忽略。 */
    public void onScreenOcrDeliver(String srcApp,
            String text, String srcExtra) {
        String src = (srcExtra != null
                && !srcExtra.isEmpty())
                ? srcExtra : ocrSrc;
        if (!scanRunning && !"aibar".equals(srcExtra)) {
            return;
        }
        if (scanRunning) {
            stopScanAnimation();
        }
        String body = text == null ? "" : text.trim();
        String sample = body.length() > 200
                ? body.substring(0, 200) : body;
        sample = sample.replace("\n", " ")
                .replace("\r", " ");
        FileLog.i("OCR relay got len=" + body.length()
                + " src=" + src + " app=" + srcApp);
        if (!body.isEmpty()) {
            FileLog.i("OCR sample: " + sample);
        }
        if (!FeatureFlags.manualRecognize) {
            return;
        }
        if (body.isEmpty()) {
            showManualPill(
                    "没拿到当前屏的文字，再试一次",
                    false);
            return;
        }
        if (looksLikeOcrVcode(body)) {
            FileLog.i("OCR ai blocked vcode-like len="
                    + body.length());
            showManualPill("含验证码，按规矩不外送",
                    false);
            return;
        }
        if (!FeatureFlags.aiEnabled) {
            showManualPill("AI 没开，先去设置里打开",
                    false);
            return;
        }
        // v758 去重：与上一次已送 AI 的全文完
        // 全相同（SHA-256 比对）就不再重复送、
        // 不再重复落卡——同屏连点只认一次。
        String ocrHash = ocrTextHash(body);
        if (ocrHash != null
                && ocrHash.equals(lastOcrHash)) {
            FileLog.i("OCR dedupe skip same-as-last"
                    + " len=" + body.length()
                    + " src=" + src);
            showManualPill("这一屏已经识别过了",
                    false);
            return;
        }
        if (ocrHash != null) {
            lastOcrHash = ocrHash;
        }
        showManualPill("识别中…", true);
        try {
            Intent it = new Intent(
                    NotificationService
                            .ACTION_OCR_AI_RECOGNIZE);
            it.putExtra("text", body);
            app.sendBroadcast(it);
            FileLog.i("OCR ai recognize sent len="
                    + body.length() + " src=" + src);
        } catch (Throwable t) {
            FileLog.i("OCR ai send fail " + t);
            showManualPill("识别没成功，再试一次",
                    false);
        }
    }

    /** v758: OCR 全文的 SHA-256 哈希（去重
     * 比对用）；算不出返回 null（不拦投递）。 */
    private static String ocrTextHash(String body) {
        try {
            java.security.MessageDigest md =
                    java.security.MessageDigest
                            .getInstance("SHA-256");
            byte[] d = md.digest(
                    body.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    /** 验证码特征（wei 的老红线，AI 组包同款
     * 口径）：短文本（≤300 字）+ 含验证码语义
     * 词 + 含 4–8 位数字码。整段命中就整段不
     * 外送，宁可错拦。 */
    private static boolean looksLikeOcrVcode(
            String body) {
        if (body == null || body.length() > 300) {
            return false;
        }
        if (!body.contains("验证码")
                && !body.contains("校验码")
                && !body.contains("动态码")
                && !body.contains("验证代码")) {
            return false;
        }
        return java.util.regex.Pattern
                .compile("\\d{4,8}")
                .matcher(body).find();
    }

    /** v733: NS 的 OCR 专线 AI 结果回来——认出
     * 票/码就自动落卡进面板（全程后台办完，只
     * 新发一条模块通知告知）；没认出信息就把
     * AI 的普通回复出成悬浮卡给用户看一眼。
     * v782: src=explain（识屏菜单「识别」）恢复
     * 与其他来源一致——识别完照常弹结果框
     * （ManualCard），落卡+通知照旧（wei
     * 04:44 定「结果框加回来」；v781 的去蓝
     * 框保留不动）。 */
    public void onScreenOcrAiResult(Intent intent) {
        // v790: AI 复核结果静默分流——不弹第二次
        // 反馈、不动药丸，只补已落卡的空字段。
        if (intent.getBooleanExtra("review", false)) {
            handlePickAiReview(intent);
            return;
        }
        hideManualPill();
        if (!FeatureFlags.manualRecognize) {
            return;
        }
        try {
            String kind = intent.getStringExtra("kind");
            String text = intent.getStringExtra("text");
            if (text == null) {
                text = "";
            }
            // v805: 文字链结果对账行——NS 经回执
            // extras 带回 aiKind 与字段验真去留
            // （fv），导出日志可见（NS 本地行不
            // 进导出，v803 图片链同款做法）。
            // v806: 加 via（borrow=借道免费腿 /
            // summary=摘要路线腿）与 miss（借道
            // 回退原因），对账单看 via=borrow 的
            // 那次不应产生硅基流动扣费。
            String aiRaw = intent
                    .getStringExtra("aiRaw");
            String aiVia = intent
                    .getStringExtra("aiVia");
            String aiMiss = intent
                    .getStringExtra("aiMiss");
            FileLog.i("Pick text reply kind="
                    + kind
                    + " aiKind=" + intent
                            .getStringExtra("aiKind")
                    + " fields=" + intent
                            .getIntExtra("aiFields",
                                    0)
                    + " cores=" + intent
                            .getIntExtra("aiCores",
                                    0)
                    + " model=" + intent
                            .getStringExtra("aiModel")
                    + " ms=" + intent
                            .getLongExtra("aiMs", -1)
                    + " fast=" + intent
                            .getBooleanExtra("aiFast",
                                    false)
                    + " via=" + (aiVia == null
                            ? "" : aiVia)
                    + (aiMiss == null
                            || aiMiss.isEmpty()
                            ? ""
                            : " miss=" + aiMiss)
                    + " fv=" + intent
                            .getStringExtra("aiFv")
                    + ("none".equals(kind)
                            && aiRaw != null
                            && !aiRaw.isEmpty()
                            ? " raw=" + aiRaw
                            : ""));
            if ("vcode".equals(kind)) {
                showManualPill("含验证码，按规矩不外送",
                        false);
                return;
            }
            if (intent.getBooleanExtra("aiOff", false)) {
                showManualPill("AI 没开，先去设置里打开",
                        false);
                return;
            }
            if (intent.getBooleanExtra("aiFail", false)) {
                showManualPill("识别没成功，再试一次",
                        false);
                return;
            }
            if ("train".equals(kind)
                    || "flight".equals(kind)
                    || "courier".equals(kind)
                    || "movie".equals(kind)
                    || "show".equals(kind)
                    || "bus".equals(kind)
                    || "ticket".equals(kind)
                    || "bill".equals(kind)) {
                InfoParse.Card card = new InfoParse.Card();
                card.kind = kind;
                card.id = intent.getStringExtra("cId");
                card.title = intent.getStringExtra("cTitle");
                card.sub = intent.getStringExtra("cSub");
                card.extra = intent.getStringExtra("cExtra");
                card.copyText =
                        intent.getStringExtra("cCopy");
                card.eventTime = intent.getLongExtra(
                        "cEvent", 0L);
                card.fp = intent.getStringExtra("cFp");
                card.ai = true;
                card.source = "screen";
                int landRc = FeatureFlags.lightMode
                        && FeatureFlags.infoCards
                        ? landOcrInfoCard(card) : 0;
                if (landRc > 0) {
                    sendOcrCardNotice("识别到"
                            + infoKindName(kind)
                            + "，已添加到面板");
                    if (landRc == 2) {
                        autoOpenPanelForPickLand(kind);
                    }
                } else {
                    showManualCard(
                            buildManualInfoContent(card),
                            manualEntry(text, card.title),
                            MANUAL_SRC_BOTH,
                            isManualTicketKind(kind));
                }
                return;
            }
            if ("code".equals(kind)) {
                String code = intent.getStringExtra("code");
                String label =
                        intent.getStringExtra("codeLabel");
                if (code == null || code.isEmpty()) {
                    showManualPill("没认出票或码", false);
                    return;
                }
                NotifData d = manualEntry(text,
                        label == null || label.isEmpty()
                                ? "取件码" : label);
                d.code = code;
                d.codeLabel = label == null
                        || label.isEmpty()
                        ? "取件码" : label;
                d.cabinet = intent.getStringExtra("cabinet");
                d.isPickupCode =
                        "取件码".equals(d.codeLabel);
                if (FeatureFlags.lightMode) {
                    boolean codeNew = landOcrCodeEntry(d);
                    sendOcrCardNotice("识别到"
                            + d.codeLabel
                            + "，已添加到面板");
                    if (codeNew) {
                        autoOpenPanelForPickLand("code");
                    }
                } else {
                    showManualCard(
                            buildLightCodeCard(d), d,
                            MANUAL_SRC_BOTH, false);
                }
                return;
            }
            // none：AI 的普通回复出悬浮卡看一眼。
            String reply = intent.getStringExtra("reply");
            boolean hasReply = reply != null
                    && !reply.trim().isEmpty();
            if (!hasReply) {
                reply = "这段文字里没认出票务或码。";
            }
            reply = reply.trim();
            if (reply.length() > 500) {
                reply = reply.substring(0, 500);
            }
            android.widget.TextView tv =
                    new android.widget.TextView(app);
            tv.setText(reply);
            tv.setTextSize(14.5f);
            tv.setTextColor(lpTitleC());
            tv.setLineSpacing(0, 1.25f);
            showManualCard(tv,
                    manualEntry(text, "识别结果"),
                    hasReply ? MANUAL_SRC_AI_TEXT
                            : MANUAL_SRC_NONE,
                    false);
        } catch (Throwable t) {
            FileLog.i("OCR ai result err " + t);
        }
    }

    /** v802: 图片识别回执（NS 走 BYOK 识图模
     * 型处理完广播回来）。stage=start 只亮识别
     * 中药丸（点按发生在 Aicy 进程，SystemUI
     * 看不到，只能靠 NS 的开始回执）；stage=
     * result 按文字链同口径收尾：认出票/码自
     * 动落卡（landOcrInfoCard/landOcrCodeEntry）
     * + 落卡通知，并照预览出结果卡（来源 chip
     * 「图片识别」；已落卡时主按钮只关卡、不重
     * 复收）。验证码类只展示不落卡。没 Key 回
     * noKey 出明确提示卡，指去设置填 Key 与手
     * 动识别模型。 */
    public void onPickImageResult(Intent intent) {
        if ("recv".equals(
                intent.getStringExtra("stage"))) {
            // v803: NS 已收到图的对账行——
            // 广播有没有到 NS 看这一行，不
            // 动药丸（药丸等 stage=start）。
            FileLog.i("Pick image recv ok");
            return;
        }
        if ("start".equals(
                intent.getStringExtra("stage"))) {
            // v805: 图片链门改判图片入口开关
            // （manualRecognizeImage），与文字
            // 入口分开。
            if (FeatureFlags.manualRecognizeImage) {
                showManualPill("识别中…", true);
            }
            return;
        }
        hideManualPill();
        if (!FeatureFlags.manualRecognizeImage) {
            return;
        }
        try {
            // v803: 回执对账行——结果到了没、
            // 失败原因原文（NS 经 err 带回）。
            FileLog.i("Pick image reply kind="
                    + intent.getStringExtra("kind")
                    + " aiFail=" + intent
                            .getBooleanExtra("aiFail",
                                    false)
                    + " aiOff=" + intent
                            .getBooleanExtra("aiOff",
                                    false)
                    + " noKey=" + intent
                            .getBooleanExtra("noKey",
                                    false)
                    + " err=" + intent
                            .getStringExtra("err")
                    + " ms=" + intent
                            .getLongExtra("aiMs",
                                    -1)
                    + " fast=" + intent
                            .getBooleanExtra("aiFast",
                                    false));
            String kind = intent.getStringExtra("kind");
            if (intent.getBooleanExtra("aiOff", false)) {
                showManualPill("AI 没开，先去设置里打开",
                        false);
                return;
            }
            if (intent.getBooleanExtra("noKey", false)) {
                android.widget.TextView tv =
                        new android.widget.TextView(app);
                tv.setText("图片识别走你自己的识图模"
                        + "型：先去设置里填好 Key，再在"
                        + "「手动识别模型」里选一个能识"
                        + "图的模型。");
                tv.setTextSize(14.5f);
                tv.setTextColor(lpTitleC());
                tv.setLineSpacing(0, 1.25f);
                showManualCard(tv,
                        manualEntry("", "图片识别"),
                        MANUAL_SRC_IMAGE, false);
                return;
            }
            if (intent.getBooleanExtra("aiFail", false)) {
                showManualPill("识别没成功，再试一次",
                        false);
                return;
            }
            if ("vcode".equals(kind)) {
                // 预览第⑤条：验证码只展示不落卡
                // ——内容给用户看一眼，pending 传
                // null：主按钮点了只关卡，什么都
                // 不收、不落码卡。
                String code = intent.getStringExtra(
                        "code");
                String label = intent.getStringExtra(
                        "codeLabel");
                NotifData d = manualEntry("",
                        label == null || label.isEmpty()
                                ? "验证码" : label);
                d.code = code;
                d.codeLabel = label == null
                        || label.isEmpty()
                        ? "验证码" : label;
                d.isPickupCode = false;
                showManualCard(buildLightCodeCard(d),
                        null, MANUAL_SRC_IMAGE, false);
                FileLog.i("Pick image vcode shown only");
                return;
            }
            if ("train".equals(kind)
                    || "flight".equals(kind)
                    || "courier".equals(kind)
                    || "movie".equals(kind)
                    || "show".equals(kind)
                    || "bus".equals(kind)
                    || "ticket".equals(kind)
                    || "bill".equals(kind)) {
                InfoParse.Card card = new InfoParse.Card();
                card.kind = kind;
                card.id = intent.getStringExtra("cId");
                card.title = intent.getStringExtra(
                        "cTitle");
                card.sub = intent.getStringExtra("cSub");
                card.extra = intent.getStringExtra(
                        "cExtra");
                card.copyText = intent.getStringExtra(
                        "cCopy");
                card.eventTime = intent.getLongExtra(
                        "cEvent", 0L);
                card.fp = intent.getStringExtra("cFp");
                card.ai = true;
                card.source = "image";
                boolean landed = false;
                if (FeatureFlags.lightMode
                        && FeatureFlags.infoCards) {
                    int landRc = landOcrInfoCard(card);
                    landed = landRc > 0;
                    if (landed) {
                        sendOcrCardNotice("识别到"
                                + infoKindName(kind)
                                + "，已添加到面板");
                        if (landRc == 2) {
                            autoOpenPanelForPickLand(kind);
                        }
                    }
                }
                showManualCard(
                        buildManualInfoContent(card),
                        landed ? null
                                : manualEntry("",
                                        card.title),
                        MANUAL_SRC_IMAGE,
                        isManualTicketKind(kind));
                return;
            }
            if ("code".equals(kind)) {
                String code = intent.getStringExtra(
                        "code");
                String label = intent.getStringExtra(
                        "codeLabel");
                if (code == null || code.isEmpty()) {
                    showManualPill("没认出票或码", false);
                    return;
                }
                NotifData d = manualEntry("",
                        label == null || label.isEmpty()
                                ? "取件码" : label);
                d.code = code;
                d.codeLabel = label == null
                        || label.isEmpty()
                        ? "取件码" : label;
                d.cabinet = intent.getStringExtra(
                        "cabinet");
                d.isPickupCode =
                        "取件码".equals(d.codeLabel);
                boolean landed = false;
                if (FeatureFlags.lightMode) {
                    boolean codeNew = landOcrCodeEntry(d);
                    landed = true;
                    sendOcrCardNotice("识别到"
                            + d.codeLabel
                            + "，已添加到面板");
                    if (codeNew) {
                        autoOpenPanelForPickLand("code");
                    }
                }
                showManualCard(buildLightCodeCard(d),
                        landed ? null : d,
                        MANUAL_SRC_IMAGE, false);
                return;
            }
            // none：AI 对这张图的一句话概括出卡。
            String reply = intent.getStringExtra(
                    "reply");
            boolean hasReply = reply != null
                    && !reply.trim().isEmpty();
            if (!hasReply) {
                reply = "这张图里没认出票务或码。";
            }
            reply = reply.trim();
            if (reply.length() > 500) {
                reply = reply.substring(0, 500);
            }
            android.widget.TextView tv =
                    new android.widget.TextView(app);
            tv.setText(reply);
            tv.setTextSize(14.5f);
            tv.setTextColor(lpTitleC());
            tv.setLineSpacing(0, 1.25f);
            showManualCard(tv,
                    manualEntry("", "识别结果"),
                    MANUAL_SRC_IMAGE, false);
        } catch (Throwable t) {
            FileLog.i("Pick image result err " + t);
        }
    }

    private static String infoKindName(String kind) {
        if ("train".equals(kind)) {
            return "火车票";
        }
        if ("flight".equals(kind)) {
            return "机票";
        }
        if ("courier".equals(kind)) {
            return "快递";
        }
        if ("bill".equals(kind)) {
            return "账单";
        }
        if ("movie".equals(kind)) {
            return "电影票";
        }
        if ("show".equals(kind)) {
            return "演出票";
        }
        if ("bus".equals(kind)) {
            return "汽车票";
        }
        if ("ticket".equals(kind)) {
            return "门票";
        }
        return "信息";
    }

    /** v733: 识屏 AI 认出的信息卡自动落面板——
     * 与 maybeMakeInfoCard 同一套落卡规矩（指
     * 纹合并、落盘、带时间自动排提醒），只是
     * 卡不挂收纳条目：面板按 lightInfoCards
     * 直接渲染，卡独立持久化、靠卡上删除钮
     * 收（与 lightInfoCards 既有口径一致）。
     * v808: 返回值改 int——0 没落（拦/失败）、
     * 1 落了但不是新卡（指纹并卡/同 id 更新）、
     * 2 新落卡；手动识别链据此在新落卡时自动
     * 打开面板（wei 定：识别成功了也弹个面板）。 */
    private int landOcrInfoCard(
            InfoParse.Card ic) {
        try {
            if (ic == null || ic.id == null) {
                return 0;
            }
            // v769: 识屏落卡同样先查已删名单。
            if (isInfoCardDeleted(ic, null)) {
                FileLog.i("OCR info card blocked (deleted)"
                        + " kind=" + ic.kind);
                return 0;
            }
            if (ic.fp != null) {
                for (InfoParse.Card e
                        : lightInfoCards.values()) {
                    if (!ic.fp.equals(e.fp)) {
                        continue;
                    }
                    long oldEv = e.eventTime;
                    boolean evChanged =
                            oldEv != ic.eventTime;
                    if (evChanged && oldEv > 0
                            && FeatureFlags.infoRemind) {
                        sendInfoRemind(false, e);
                    }
                    e.title = ic.title;
                    e.sub = ic.sub;
                    e.extra = ic.extra;
                    e.copyText = ic.copyText;
                    e.eventTime = ic.eventTime;
                    saveLightInfoCards();
                    if (evChanged && e.eventTime > 0
                            && FeatureFlags.infoRemind) {
                        sendInfoRemind(true, e);
                    }
                    // v738: OCR 落的快递卡同样并码。
                    mergeStackCodesIntoCard(e);
                    FileLog.i("OCR info card merge fp="
                            + ic.fp);
                    if (lightPanelAdded
                            && !lightPanelRecallMode) {
                        rebuildLightPanelRows();
                    }
                    refreshLightDot();
                    return 1;
                }
            }
            boolean isNew =
                    !lightInfoCards.containsKey(ic.id);
            lightInfoCards.put(ic.id, ic);
            saveLightInfoCards();
            if (isNew && ic.eventTime > 0
                    && FeatureFlags.infoRemind) {
                sendInfoRemind(true, ic);
            }
            // v738: OCR 落的快递卡同样并码。
            mergeStackCodesIntoCard(ic);
            FileLog.i("OCR info card landed kind="
                    + ic.kind + " new=" + isNew);
            if (lightPanelAdded
                    && !lightPanelRecallMode) {
                rebuildLightPanelRows();
            }
            refreshLightDot();
            return isNew ? 2 : 1;
        } catch (Throwable t) {
            FileLog.i("OCR info land err " + t);
            return 0;
        }
    }

    /** v733: 识屏 AI 认出的码自动落面板——往收
     * 纳栈塞一条带码条目（面板按 code 渲染码
     * 卡片），但不走 lightCollect：不闪到达药
     * 丸、不记按日流水（防屏幕文字污染昨日回
     * 顾的数据源）、不触发本地解析（带码条目
     * 本就跳过）。v808: 返回是否新落（同 key
     * 顶替 = 更新，不算新）。 */
    private boolean landOcrCodeEntry(NotifData d) {
        boolean replaced = false;
        try {
            if (d.key != null) {
                java.util.Iterator<NotifData> it =
                        lightStack.iterator();
                while (it.hasNext()) {
                    NotifData o = it.next();
                    if (o != null
                            && d.key.equals(o.key)) {
                        it.remove();
                        replaced = true;
                    }
                }
            }
            lightStack.addFirst(d);
            while (lightStack.size() > LIGHT_MAX) {
                NotifData old = lightStack.removeLast();
                if (old != null && old != d) {
                    lightPushRecall(old);
                }
            }
            // v738: OCR 落的取件码同样走一票一卡合并
            // 判定（能对上快递卡就不单独出码卡）。
            if (d.isPickupCode) {
                maybeMergePickupCode(d);
            }
            FileLog.i("OCR code card landed label="
                    + d.codeLabel + " n="
                    + lightStack.size());
            refreshLightDot();
            if (lightPanelAdded
                    && !lightPanelRecallMode) {
                rebuildLightPanelRows();
            }
            writeLightMirror();
        } catch (Throwable t) {
            FileLog.i("OCR code land err " + t);
            return false;
        }
        return !replaced;
    }

    /** v808: 手动识别新落一张卡 → 自动打开轻
     * 气泡面板（wei 09:24 定「识别成功了也弹个
     * 面板」：落卡通知在 Flyme 上始终不弹横幅，
     * 他改要自家反馈——面板当场打开、亲眼看见
     * 卡落位，像识图那样当场可见）。只由手动识
     * 别链（识屏选字「识别」/识屏识图/分享/长按
     * 图标）在新落卡时调；合并更新、本地已落卡
     * 的 AI 复核补字段、通知链自动认出的票/码
     * 一律不走这里。面板已开着时既有重建已把新
     * 卡刷上，不重复开。打开走 showLightPanel，
     * 与点药丸/横划呼吸灯同一条路（场景中只读
     * 等既有规矩都在里面）。系统落卡通知保留
     * 作通知栏记录，不动。 */
    private void autoOpenPanelForPickLand(
            String kind) {
        try {
            if (!FeatureFlags.lightMode
                    || lightPanelAdded) {
                return;
            }
            FileLog.i("Light panel auto-open"
                    + " (pick landed kind=" + kind
                    + ")");
            showLightPanel();
        } catch (Throwable t) {
            FileLog.i("Pick auto-open err " + t);
        }
    }

    /** v733: 落卡反馈——广播给 App 进程新发一
     * 条模块自己的普通通知（每次新发、不用固
     * 定 ID 复用），文案由落卡方按卡种给。 */
    private void sendOcrCardNotice(String text) {
        try {
            Intent it = new Intent(
                    NotificationService
                            .ACTION_OCR_CARD_NOTICE);
            // v798: 改显式投递（与 sendCallControl
            // 同款 setPackage）——这条广播此前不带
            // 包名，是全工程少数隐式跨进程广播之
            // 一；显式投递排除隐式广播被系统/厂商
            // 管控拦截的可能。发送落点记日志，与接
            // 收方 OCR card notice recv 对账。
            it.setPackage("com.chenan.flymebobo");
            it.putExtra("text", text);
            app.sendBroadcast(it);
            FileLog.i("OCR card notice sent text="
                    + text);
        } catch (Throwable ignored) {
        }
    }

    /** 扫光动画：全屏细框 + 一道蓝光从上往下
     * 反复扫（约 1.5 秒一趟），不挡触摸。 */
    private void showScanAnimation() {
        stopScanAnimationViewOnly();
        try {
            final FrameLayout rootF = new FrameLayout(app);
            android.graphics.drawable.GradientDrawable frame =
                    new android.graphics.drawable
                            .GradientDrawable();
            frame.setColor(Color.TRANSPARENT);
            frame.setStroke(dp(2),
                    Color.argb(180, 59, 130, 246));
            frame.setCornerRadius(dp(22));
            FrameLayout.LayoutParams frameLp =
                    new FrameLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT);
            int inset = dp(10);
            frameLp.setMargins(inset, inset, inset, inset);
            View frameV = new View(app);
            frameV.setBackground(frame);
            rootF.addView(frameV, frameLp);
            final View line = new View(app);
            android.graphics.drawable.GradientDrawable lg =
                    new android.graphics.drawable
                            .GradientDrawable(
                                    android.graphics.drawable
                                            .GradientDrawable
                                            .Orientation
                                            .TOP_BOTTOM,
                                    new int[]{
                                            Color.argb(0, 59, 130, 246),
                                            Color.argb(110, 59, 130, 246),
                                            Color.argb(0, 59, 130, 246)});
            line.setBackground(lg);
            final int lineH = dp(72);
            FrameLayout.LayoutParams lineLp =
                    new FrameLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            lineH);
            rootF.addView(line, lineLp);
            WindowManager.LayoutParams lp =
                    new WindowManager.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            WindowManager.LayoutParams
                                    .TYPE_APPLICATION_OVERLAY,
                            WindowManager.LayoutParams
                                    .FLAG_NOT_FOCUSABLE
                                    | WindowManager.LayoutParams
                                            .FLAG_NOT_TOUCHABLE,
                            android.graphics.PixelFormat
                                    .TRANSLUCENT);
            wm.addView(rootF, lp);
            scanOverlay = rootF;
            final int screenH = app.getResources()
                    .getDisplayMetrics().heightPixels;
            final long start =
                    android.os.SystemClock.uptimeMillis();
            final Runnable tick = new Runnable() {
                @Override
                public void run() {
                    if (!scanRunning
                            || scanOverlay != rootF) {
                        return;
                    }
                    long el = android.os.SystemClock
                            .uptimeMillis() - start;
                    float phase = (el % 1500L) / 1500f;
                    line.setTranslationY(
                            phase * (screenH - lineH));
                    handler.postDelayed(this, 16);
                }
            };
            handler.post(tick);
        } catch (Throwable t) {
            FileLog.i("Scan anim err " + t);
        }
    }

    private void stopScanAnimationViewOnly() {
        if (scanOverlay != null) {
            try {
                wm.removeView(scanOverlay);
            } catch (Throwable ignored) {
            }
            scanOverlay = null;
        }
    }

    private void stopScanAnimation() {
        scanRunning = false;
        stopScanAnimationViewOnly();
    }

    /** 识别入口：识屏 OCR 全文（AiBarButtonHook 转发）
     * 或 RecognizeActivity 送来的文字。本地规则先认
     * （信息卡 / 码），都没认出且 AI 开着时托 NS 兜底。 */
    public void onScreenOcrText(String srcApp, String text) {
        stopScanAnimation();
        if (!FeatureFlags.manualRecognize) {
            return;
        }
        try {
            if (text == null || text.trim().isEmpty()) {
                showManualPill("没拿到屏幕文字", false);
                FileLog.i("Manual ocr empty app=" + srcApp);
                return;
            }
            final String body = text.trim();
            FileLog.i("Manual ocr len=" + body.length()
                    + " app=" + srcApp);
            InfoParse.Card card = InfoParse.tryParse(
                    "screen", "", body,
                    System.currentTimeMillis());
            if (card != null) {
                showManualCard(
                        buildManualInfoContent(card),
                        manualEntry(body, card.title),
                        MANUAL_SRC_LOCAL,
                        isManualTicketKind(card.kind));
                return;
            }
            String[] code = extractCode("", body);
            if (code != null) {
                NotifData d = manualEntry(body, code[1]);
                d.code = code[0];
                d.codeLabel = code[1];
                d.cabinet = code.length > 2 ? code[2] : "";
                d.isPickupCode = "取件码".equals(code[1]);
                showManualCard(buildLightCodeCard(d), d,
                        MANUAL_SRC_LOCAL, false);
                return;
            }
            // v840: 验证码红线补门（全盘审计高-1）——
            // 本地没认出、准备托 AI 之前先拦一道（与
            // 选字链 onPickedText 同口径）：含验证码
            // 特征整段不外送。分享/输入窗这条链此前
            // 无门，验证码原文会被送去搜索与 AI。
            if (looksLikeOcrVcode(body)) {
                FileLog.i("Manual ai blocked vcode-like"
                        + " len=" + body.length());
                showManualPill("含验证码，按规矩不外送",
                        false);
                return;
            }
            if (FeatureFlags.aiEnabled) {
                showManualPill("识别中…", true);
                Intent it = new Intent(
                        NotificationService
                                .ACTION_MANUAL_RECOGNIZE);
                it.putExtra("text", body);
                app.sendBroadcast(it);
                FileLog.i("Manual recognize to ai");
            } else {
                showManualPill("没认出票或码", false);
            }
        } catch (Throwable t) {
            FileLog.i("Manual ocr err " + t);
        }
    }

    /** v755: 系统文本选择栏「识别」（PROCESS_TEXT）
     * 送来的选中文字。wei 定口径：系统已经识别好
     * 了，咱们的活是「收」——本地规则先认（信息
     * 卡 / 码），认出就照识屏链口径落卡进面板 +
     * 新发一条通知告知；本地没认出才托 OCR 专线
     * AI 兜底（结果走 onScreenOcrAiResult 同一套
     * 落卡）。验证码红线不变：本地能收则收，整段
     * 绝不外送 AI。经典模式 / 信息卡关时退回悬浮
     * 卡（与识屏链同口径）。 */
    public void onPickedText(String text) {
        if (!FeatureFlags.manualRecognize) {
            return;
        }
        try {
            if (text == null || text.trim().isEmpty()) {
                showManualPill("没拿到文字", false);
                return;
            }
            final String body = text.trim();
            FileLog.i("Pick text len=" + body.length());
            InfoParse.Card card = InfoParse.tryParse(
                    "screen", "", body,
                    System.currentTimeMillis());
            if (card != null) {
                int landRc = FeatureFlags.lightMode
                        && FeatureFlags.infoCards
                        ? landOcrInfoCard(card) : 0;
                if (landRc > 0) {
                    String msg = "识别到"
                            + infoKindName(card.kind)
                            + "，已添加到面板";
                    sendOcrCardNotice(msg);
                    // v790: 落卡成功（新落卡与同票并
                    // 卡都走这里）此前只有一条通知，
                    // 轻气泡下通知静默、屏幕上毫无动
                    // 静，看着像没触发——再弹一个同
                    // 文案的可见药丸，即时反馈。
                    showManualPill(msg, false);
                    // v790: 本地先落卡，AI 在后台复
                    // 核补字段（共同判断，静默）。
                    maybeSendPickAiReview(card, body);
                    if (landRc == 2) {
                        autoOpenPanelForPickLand(card.kind);
                    }
                } else {
                    showManualCard(
                            buildManualInfoContent(card),
                            manualEntry(body, card.title),
                            MANUAL_SRC_LOCAL,
                            isManualTicketKind(card.kind));
                }
                return;
            }
            String[] code = extractCode("", body);
            if (code != null) {
                NotifData d = manualEntry(body, code[1]);
                d.code = code[0];
                d.codeLabel = code[1];
                d.cabinet = code.length > 2 ? code[2] : "";
                d.isPickupCode = "取件码".equals(code[1]);
                if (FeatureFlags.lightMode) {
                    boolean codeNew = landOcrCodeEntry(d);
                    String msg = "识别到"
                            + d.codeLabel
                            + "，已添加到面板";
                    sendOcrCardNotice(msg);
                    // v790: 同信息卡分支——落码成功
                    // 也补一个屏幕可见的即时反馈，
                    // 不再只有静默通知。
                    showManualPill(msg, false);
                    if (codeNew) {
                        autoOpenPanelForPickLand("code");
                    }
                } else {
                    showManualCard(
                            buildLightCodeCard(d), d,
                            MANUAL_SRC_LOCAL, false);
                }
                return;
            }
            if (looksLikeOcrVcode(body)) {
                FileLog.i("Pick ai blocked vcode-like len="
                        + body.length());
                showManualPill("含验证码，按规矩不外送",
                        false);
                return;
            }
            if (!FeatureFlags.aiEnabled) {
                showManualPill("没认出票或码", false);
                return;
            }
            showManualPill("识别中…", true);
            Intent it = new Intent(
                    NotificationService
                            .ACTION_OCR_AI_RECOGNIZE);
            it.putExtra("text", body);
            app.sendBroadcast(it);
            FileLog.i("Pick ai recognize sent len="
                    + body.length());
        } catch (Throwable t) {
            FileLog.i("Pick text err " + t);
        }
    }

    /** v790: 本地落卡后把原文再送 AI 复核（本地
     * 与 AI 共同判断）：走既有 OCR AI 通道加
     * review 标记（NS 侧判断逻辑不变、带联网搜
     * 索参考），结果回来只补已落卡的空字段，全
     * 程静默。验证码类不送（既有红线）；AI 没
     * 开不送。 */
    private void maybeSendPickAiReview(
            InfoParse.Card card, String body) {
        try {
            if (!FeatureFlags.aiEnabled) {
                return;
            }
            if (looksLikeOcrVcode(body)) {
                return;
            }
            pickReviewFp = card.fp;
            pickReviewId = card.id;
            pickReviewKind = card.kind;
            Intent it = new Intent(
                    NotificationService
                            .ACTION_OCR_AI_RECOGNIZE);
            it.putExtra("text", body);
            it.putExtra("review", true);
            app.sendBroadcast(it);
            FileLog.i("Pick ai review sent kind="
                    + card.kind);
        } catch (Throwable t) {
            FileLog.i("Pick ai review send err " + t);
        }
    }

    /** v790: AI 复核结果分流（onScreenOcrAiResult
     * 按 review 标记转来）：种类与本地一致 → 拿
     * AI 卡补已落卡的空字段（事件时间、sub、
     * extra、copyText，只填本地为空的），落盘 +
     * 面板开着刷新行；事件时间变化时按并卡
     * evChanged 同规矩重排提醒。种类冲突 → 以
     * 本地为准不翻卡；AI 回 none/码/验证码类 →
     * 不动本地卡。全程静默，不弹反馈不发通知。 */
    private void handlePickAiReview(Intent intent) {
        try {
            String localKind = pickReviewKind;
            String fp = pickReviewFp;
            String id = pickReviewId;
            pickReviewFp = null;
            pickReviewId = null;
            pickReviewKind = null;
            if (localKind == null) {
                return;
            }
            String aiKind = intent.getStringExtra("kind");
            boolean ticketKind = "train".equals(aiKind)
                    || "flight".equals(aiKind)
                    || "courier".equals(aiKind)
                    || "movie".equals(aiKind)
                    || "show".equals(aiKind)
                    || "bus".equals(aiKind)
                    || "ticket".equals(aiKind)
                    || "bill".equals(aiKind);
            if (!ticketKind) {
                FileLog.i("Pick ai review none"
                        + " (keep local)");
                return;
            }
            if (!aiKind.equals(localKind)) {
                FileLog.i("Pick ai review conflict"
                        + " local=" + localKind
                        + " ai=" + aiKind
                        + " keep local");
                return;
            }
            InfoParse.Card e = null;
            if (fp != null) {
                for (InfoParse.Card c
                        : lightInfoCards.values()) {
                    if (fp.equals(c.fp)) {
                        e = c;
                        break;
                    }
                }
            }
            if (e == null && id != null) {
                e = lightInfoCards.get(id);
            }
            if (e == null) {
                FileLog.i("Pick ai review target gone"
                        + " (keep local)");
                return;
            }
            long oldEv = e.eventTime;
            boolean changed = false;
            long aiEv = intent.getLongExtra(
                    "cEvent", 0L);
            if (e.eventTime == 0 && aiEv > 0) {
                e.eventTime = aiEv;
                changed = true;
            }
            String aiSub = intent.getStringExtra("cSub");
            if ((e.sub == null || e.sub.isEmpty())
                    && aiSub != null
                    && !aiSub.isEmpty()) {
                e.sub = aiSub;
                changed = true;
            }
            String aiExtra =
                    intent.getStringExtra("cExtra");
            if ((e.extra == null || e.extra.isEmpty())
                    && aiExtra != null
                    && !aiExtra.isEmpty()) {
                e.extra = aiExtra;
                changed = true;
            }
            String aiCopy =
                    intent.getStringExtra("cCopy");
            if ((e.copyText == null
                    || e.copyText.isEmpty())
                    && aiCopy != null
                    && !aiCopy.isEmpty()) {
                e.copyText = aiCopy;
                changed = true;
            }
            // v791: 核查纠正（wei 定）——本地非空但被
            // 截断的字段（如座位「07车14号」丢了下铺，
            // 补空够不着），AI 值原文可验且本地是其子
            // 串/前缀时才替换（判定在 InfoParse
            // .reviewCorrectField，种类冲突仍以本地为
            // 准、走到这里种类已一致）。title/sub/
            // extra/copyText 四个卡面字段同一条判定；
            // eventTime 是派生长整型、其文本载体 sub
            // 已纳入纠正，本身仍只补空。
            String body = intent.getStringExtra("text");
            if (body != null && !body.isEmpty()) {
                String cTitle = InfoParse
                        .reviewCorrectField(e.title,
                                intent.getStringExtra(
                                        "cTitle"),
                                body);
                if (cTitle != null) {
                    e.title = cTitle;
                    changed = true;
                    FileLog.i("Pick ai review correct"
                            + " kind=" + aiKind
                            + " field=title");
                }
                String cSub = InfoParse
                        .reviewCorrectField(e.sub, aiSub,
                                body);
                if (cSub != null) {
                    e.sub = cSub;
                    changed = true;
                    FileLog.i("Pick ai review correct"
                            + " kind=" + aiKind
                            + " field=sub");
                }
                String cExtra = InfoParse
                        .reviewCorrectField(e.extra,
                                aiExtra, body);
                if (cExtra != null) {
                    e.extra = cExtra;
                    changed = true;
                    FileLog.i("Pick ai review correct"
                            + " kind=" + aiKind
                            + " field=extra");
                }
                String cCopy = InfoParse
                        .reviewCorrectField(e.copyText,
                                aiCopy, body);
                if (cCopy != null) {
                    e.copyText = cCopy;
                    changed = true;
                    FileLog.i("Pick ai review correct"
                            + " kind=" + aiKind
                            + " field=copyText");
                }
            }
            if (!changed) {
                FileLog.i("Pick ai review supplement"
                        + " kind=" + aiKind
                        + " (no empty fields)");
                return;
            }
            boolean evChanged = oldEv != e.eventTime;
            if (evChanged && oldEv > 0
                    && FeatureFlags.infoRemind) {
                sendInfoRemind(false, e);
            }
            saveLightInfoCards();
            if (evChanged && e.eventTime > 0
                    && FeatureFlags.infoRemind) {
                sendInfoRemind(true, e);
            }
            if (lightPanelAdded
                    && !lightPanelRecallMode) {
                rebuildLightPanelRows();
            }
            FileLog.i("Pick ai review supplement kind="
                    + aiKind);
        } catch (Throwable t) {
            FileLog.i("Pick ai review err " + t);
        }
    }

    /** NS 的 AI 兜底结果回来：拼卡弹悬浮卡，
     * none 就给个短提示。 */
    public void onManualResult(Intent intent) {
        hideManualPill();
        if (!FeatureFlags.manualRecognize) {
            return;
        }
        try {
            String kind = intent.getStringExtra("kind");
            String text = intent.getStringExtra("text");
            if (text == null) {
                text = "";
            }
            // v805: 文字链结果对账行（同
            // onScreenOcrAiResult 口径）。
            // v806: 加 via / miss（同上）。
            String aiRaw = intent
                    .getStringExtra("aiRaw");
            String aiVia = intent
                    .getStringExtra("aiVia");
            String aiMiss = intent
                    .getStringExtra("aiMiss");
            FileLog.i("Pick text reply kind="
                    + kind
                    + " aiKind=" + intent
                            .getStringExtra("aiKind")
                    + " fields=" + intent
                            .getIntExtra("aiFields",
                                    0)
                    + " cores=" + intent
                            .getIntExtra("aiCores",
                                    0)
                    + " model=" + intent
                            .getStringExtra("aiModel")
                    + " ms=" + intent
                            .getLongExtra("aiMs", -1)
                    + " fast=" + intent
                            .getBooleanExtra("aiFast",
                                    false)
                    + " via=" + (aiVia == null
                            ? "" : aiVia)
                    + (aiMiss == null
                            || aiMiss.isEmpty()
                            ? ""
                            : " miss=" + aiMiss)
                    + " fv=" + intent
                            .getStringExtra("aiFv")
                    + ("none".equals(kind)
                            && aiRaw != null
                            && !aiRaw.isEmpty()
                            ? " raw=" + aiRaw
                            : ""));
            if ("vcode".equals(kind)) {
                // v840: 验证码只展示不落卡（与图片链
                // 同口径，高-1）——NS 入口门拦下的没
                // 有码，只提示；AI 报码且 label 是验
                // 证码类的，内容给用户看一眼，pending
                // 传 null：主按钮点了只关卡，不收不落。
                String vcode = intent.getStringExtra(
                        "code");
                String vlabel = intent.getStringExtra(
                        "codeLabel");
                if (vcode == null || vcode.isEmpty()) {
                    showManualPill(
                            "含验证码，按规矩不外送",
                            false);
                    return;
                }
                NotifData vd = manualEntry(text,
                        vlabel == null || vlabel.isEmpty()
                                ? "验证码" : vlabel);
                vd.code = vcode;
                vd.codeLabel = vlabel == null
                        || vlabel.isEmpty()
                        ? "验证码" : vlabel;
                vd.isPickupCode = false;
                showManualCard(buildLightCodeCard(vd),
                        null, MANUAL_SRC_BOTH, false);
                FileLog.i("Manual vcode shown only");
                return;
            }
            // v775: 补上 movie，与识屏侧
            // onScreenOcrAiResult 的种类门对齐（八类齐）。
            if ("train".equals(kind) || "flight".equals(kind)
                    || "courier".equals(kind)
                    || "movie".equals(kind)
                    || "show".equals(kind)
                    || "bus".equals(kind)
                    || "ticket".equals(kind)
                    || "bill".equals(kind)) {
                InfoParse.Card card = new InfoParse.Card();
                card.kind = kind;
                card.id = intent.getStringExtra("cId");
                card.title = intent.getStringExtra("cTitle");
                card.sub = intent.getStringExtra("cSub");
                card.extra = intent.getStringExtra("cExtra");
                card.copyText =
                        intent.getStringExtra("cCopy");
                card.eventTime = intent.getLongExtra(
                        "cEvent", 0L);
                card.fp = intent.getStringExtra("cFp");
                card.ai = true;
                card.source = "screen";
                showManualCard(
                        buildManualInfoContent(card),
                        manualEntry(text, card.title),
                        MANUAL_SRC_BOTH,
                        isManualTicketKind(kind));
            } else if ("code".equals(kind)) {
                String code = intent.getStringExtra("code");
                String label =
                        intent.getStringExtra("codeLabel");
                if (code == null || code.isEmpty()) {
                    showManualPill("没认出票或码", false);
                    return;
                }
                NotifData d = manualEntry(text, label);
                d.code = code;
                d.codeLabel = label == null
                        ? "取件码" : label;
                d.cabinet = intent.getStringExtra("cabinet");
                d.isPickupCode = "取件码".equals(d.codeLabel);
                showManualCard(buildLightCodeCard(d), d,
                        MANUAL_SRC_BOTH, false);
            } else {
                showManualPill("没认出票或码", false);
            }
        } catch (Throwable t) {
            FileLog.i("Manual result err " + t);
        }
    }

    private NotifData manualEntry(String body,
            String titleHint) {
        String disp = body.length() > 120
                ? body.substring(0, 120) : body;
        NotifData d = new NotifData(
                "screenocr:" + System.currentTimeMillis(),
                "com.kai.screenocr",
                titleHint == null || titleHint.isEmpty()
                        ? "识屏识别" : titleHint,
                disp, System.currentTimeMillis(), null, null);
        d.bigText = body;
        d.srcPkg = "com.chenan.flymebobo";
        d.srcLabel = "识屏识别";
        return d;
    }

    private android.graphics.drawable.GradientDrawable
            manualCardBg(int radiusDp) {
        android.graphics.drawable.GradientDrawable g =
                new android.graphics.drawable
                        .GradientDrawable();
        g.setColor(lpWhite() ? Color.WHITE
                : Color.rgb(30, 36, 48));
        g.setCornerRadius(dp(radiusDp));
        if (lpWhite()) {
            g.setStroke(dp(1), Color.rgb(15, 23, 42));
        }
        return g;
    }

    private android.widget.TextView manualButton(
            String label, boolean accent) {
        android.widget.TextView b =
                new android.widget.TextView(app);
        b.setText(label);
        b.setTextSize(14);
        b.setGravity(android.view.Gravity.CENTER);
        b.setPadding(dp(16), dp(10), dp(16), dp(10));
        android.graphics.drawable.GradientDrawable g =
                new android.graphics.drawable
                        .GradientDrawable();
        if (accent) {
            g.setColor(Color.rgb(37, 99, 235));
            b.setTextColor(Color.WHITE);
        } else {
            g.setColor(lpWhite()
                    ? Color.rgb(241, 245, 249)
                    : Color.rgb(51, 65, 85));
            b.setTextColor(lpTitleC());
        }
        g.setCornerRadius(dp(12));
        b.setBackground(g);
        return b;
    }

    // v791: 识别结果卡来源 chip 种别（预览
    // shi-bie-jie-guo-qia 定版）。
    private static final int MANUAL_SRC_LOCAL = 0;
    private static final int MANUAL_SRC_BOTH = 1;
    private static final int MANUAL_SRC_AI_TEXT = 2;
    private static final int MANUAL_SRC_NONE = 3;
    // v802: 图片识别链的结果卡来源（预览
    // tu-pian-shi-bie-yu-lan 定版）。
    private static final int MANUAL_SRC_IMAGE = 4;

    /** v791: 票类判定——主按钮文案「收进行程」用
     * （火车票/机票/电影票/演出票/汽车票/门票，进
     * 面板后归今日卡行程页的那几类）。 */
    private static boolean isManualTicketKind(
            String kind) {
        return "train".equals(kind)
                || "flight".equals(kind)
                || "movie".equals(kind)
                || "show".equals(kind)
                || "bus".equals(kind)
                || "ticket".equals(kind);
    }

    /** v791: 结果卡卡面——与轻气泡面板同一套取
     * 值（面板代码同款）：底色黑 rgb(20,24,38) /
     * 白 rgb(255,255,255)，alpha = 面板不透明度，
     * 圆角 = 面板圆角，白色款黑色描边 dp(2)。取
     * 代旧写死深蓝 rgb(30,36,48) / 圆角 24。 */
    private android.graphics.drawable.GradientDrawable
            manualResultBg() {
        android.graphics.drawable.GradientDrawable g =
                new android.graphics.drawable
                        .GradientDrawable();
        int alpha = Math.round(255f
                * FeatureFlags.lightPanelAlphaPct()
                / 100f);
        if (lpWhite()) {
            g.setColor(Color.argb(alpha, 255, 255, 255));
            g.setStroke(dp(2), Color.BLACK);
        } else {
            g.setColor(Color.argb(alpha, 20, 24, 38));
        }
        g.setCornerRadius(
                dp(FeatureFlags.lightPanelRadiusDp()));
        return g;
    }

    /** v791: 来源标签 chip（预览定版）：本地识别 /
     * 本地 + AI 核对 = 绿片，AI 概括 = 蓝片，未识
     * 别 = 红片；黑白两款配色与预览 CSS 一一对应。 */
    private android.widget.TextView manualChip(
            int src) {
        String label;
        int bgC;
        int txC;
        if (src == MANUAL_SRC_BOTH) {
            label = "本地 + AI 核对";
            bgC = lpWhite() ? Color.rgb(230, 244, 234)
                    : Color.argb(41, 120, 200, 140);
            txC = lpWhite() ? Color.rgb(46, 125, 70)
                    : Color.rgb(124, 201, 143);
        } else if (src == MANUAL_SRC_AI_TEXT) {
            label = "AI 概括";
            bgC = lpWhite() ? Color.rgb(232, 241, 254)
                    : Color.argb(46, 77, 163, 255);
            txC = lpWhite() ? Color.rgb(47, 125, 246)
                    : Color.rgb(109, 179, 255);
        } else if (src == MANUAL_SRC_NONE) {
            label = "未识别";
            bgC = lpWhite() ? Color.rgb(253, 236, 234)
                    : Color.argb(41, 255, 120, 110);
            txC = lpWhite() ? Color.rgb(194, 59, 49)
                    : Color.rgb(255, 141, 132);
        } else if (src == MANUAL_SRC_IMAGE) {
            // v802: 图片识别 = 紫片（与本地绿/AI
            // 概括蓝/未识别红区分）。
            label = "图片识别";
            bgC = lpWhite() ? Color.rgb(240, 234, 254)
                    : Color.argb(46, 150, 110, 255);
            txC = lpWhite() ? Color.rgb(109, 72, 196)
                    : Color.rgb(178, 132, 255);
        } else {
            label = "本地识别";
            bgC = lpWhite() ? Color.rgb(230, 244, 234)
                    : Color.argb(41, 120, 200, 140);
            txC = lpWhite() ? Color.rgb(46, 125, 70)
                    : Color.rgb(124, 201, 143);
        }
        android.widget.TextView tv =
                new android.widget.TextView(app);
        tv.setText(label);
        tv.setTextSize(11);
        tv.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        tv.setTextColor(txC);
        tv.setPadding(dp(8), dp(3), dp(8), dp(3));
        android.graphics.drawable.GradientDrawable g =
                new android.graphics.drawable
                        .GradientDrawable();
        g.setColor(bgC);
        g.setCornerRadius(dp(999));
        tv.setBackground(g);
        return tv;
    }

    /** v791: 卡头图标——呼吸灯所选色圆角方 + 白色
     * 放大镜（预览定版），黑白款同款。 */
    private View manualHeadIcon() {
        final int dot = FeatureFlags.lightDotColorInt();
        View v = new View(app) {
            @Override
            protected void onDraw(
                    android.graphics.Canvas canvas) {
                super.onDraw(canvas);
                android.graphics.Paint p =
                        new android.graphics.Paint(
                                android.graphics.Paint
                                        .ANTI_ALIAS_FLAG);
                p.setStyle(android.graphics.Paint
                        .Style.FILL);
                p.setColor(dot);
                android.graphics.RectF rf =
                        new android.graphics.RectF(0, 0,
                                getWidth(), getHeight());
                canvas.drawRoundRect(rf, dp(10), dp(10),
                        p);
                p.setStyle(android.graphics.Paint
                        .Style.STROKE);
                p.setColor(Color.WHITE);
                p.setStrokeWidth(dp(2));
                float cx = getWidth() * 0.44f;
                float cy = getHeight() * 0.44f;
                float r = getWidth() * 0.19f;
                canvas.drawCircle(cx, cy, r, p);
                canvas.drawLine(cx + r * 0.72f,
                        cy + r * 0.72f,
                        getWidth() * 0.76f,
                        getHeight() * 0.76f, p);
            }
        };
        v.setLayoutParams(
                new android.widget.LinearLayout
                        .LayoutParams(dp(30), dp(30)));
        return v;
    }

    /** v791: 结果卡按钮（预览定版）：主按钮跟随呼
     * 吸灯所选色、白字加粗；「完成」面板式轻底。
     * 圆角 16、竖 padding 12、按压 0.97 缩放（与
     * 音乐卡按钮同手感）。 */
    private android.widget.TextView manualResultButton(
            String label, boolean primary) {
        android.widget.TextView b =
                new android.widget.TextView(app);
        b.setText(label);
        b.setTextSize(15);
        b.setGravity(android.view.Gravity.CENTER);
        b.setPadding(dp(12), dp(12), dp(12), dp(12));
        android.graphics.drawable.GradientDrawable g =
                new android.graphics.drawable
                        .GradientDrawable();
        if (primary) {
            g.setColor(FeatureFlags.lightDotColorInt());
            b.setTextColor(Color.WHITE);
            b.setTypeface(
                    android.graphics.Typeface
                            .DEFAULT_BOLD);
        } else {
            g.setColor(lpWhite()
                    ? Color.rgb(240, 240, 236)
                    : Color.argb(23, 255, 255, 255));
            b.setTextColor(lpTitleC());
        }
        g.setCornerRadius(dp(16));
        b.setBackground(g);
        b.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v,
                    android.view.MotionEvent ev) {
                int a = ev.getActionMasked();
                if (a == android.view.MotionEvent
                        .ACTION_DOWN) {
                    v.setScaleX(0.97f);
                    v.setScaleY(0.97f);
                } else if (a == android.view.MotionEvent
                        .ACTION_UP
                        || a == android.view.MotionEvent
                                .ACTION_CANCEL) {
                    v.setScaleX(1f);
                    v.setScaleY(1f);
                }
                return false;
            }
        });
        return b;
    }

    /** v791: 结果卡里的票类内容（预览定版）——不
     * 再套面板信息卡的白底内卡，直接在结果卡卡面
     * 上排：标识大字行（title 整行，车次与站点都
     * 在里面）+ sub 元行（日期时间/座位）+ extra
     * 元行（检票口/订单号）+ 有事件时间时的倒计
     * 时行（呼吸灯色，措辞与面板信息卡一致）+
     * 单号行。 */
    private View buildManualInfoContent(
            final InfoParse.Card ic) {
        android.widget.LinearLayout col =
                new android.widget.LinearLayout(app);
        col.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        android.widget.TextView t =
                new android.widget.TextView(app);
        t.setText(ic.title == null ? "" : ic.title);
        t.setTextSize(18);
        t.setTextColor(lpTitleC());
        t.setTypeface(
                android.graphics.Typeface.DEFAULT_BOLD);
        col.addView(t);
        if (ic.sub != null && !ic.sub.isEmpty()) {
            android.widget.TextView s =
                    new android.widget.TextView(app);
            s.setText(ic.sub);
            s.setTextSize(13.5f);
            s.setTextColor(lpTextC());
            android.widget.LinearLayout.LayoutParams
                    slp = new android.widget.LinearLayout
                            .LayoutParams(
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .MATCH_PARENT,
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .WRAP_CONTENT);
            slp.topMargin = dp(4);
            s.setLayoutParams(slp);
            col.addView(s);
        }
        if (ic.extra != null && !ic.extra.isEmpty()) {
            android.widget.TextView e =
                    new android.widget.TextView(app);
            e.setText(ic.extra);
            e.setTextSize(12.5f);
            e.setTextColor(lpFaintC());
            android.widget.LinearLayout.LayoutParams
                    elp = new android.widget.LinearLayout
                            .LayoutParams(
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .MATCH_PARENT,
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .WRAP_CONTENT);
            elp.topMargin = dp(3);
            e.setLayoutParams(elp);
            col.addView(e);
        }
        if (ic.eventTime > 0 && ("train".equals(ic.kind)
                || "flight".equals(ic.kind))) {
            long diff = ic.eventTime
                    - System.currentTimeMillis();
            String when = new java.text.SimpleDateFormat(
                    "MM-dd HH:mm", java.util.Locale.CHINA)
                    .format(new java.util.Date(
                            ic.eventTime));
            String txt;
            if (diff <= 0) {
                txt = "时间：" + when + "（已过）";
            } else {
                long mins = diff / 60000L;
                String d = mins >= 1440
                        ? (mins / 1440) + " 天 "
                                + (mins % 1440) / 60 + " 小时"
                        : mins >= 60
                                ? (mins / 60) + " 小时 "
                                        + (mins % 60) + " 分"
                                : mins + " 分钟";
                txt = ("train".equals(ic.kind)
                        ? "距发车 " : "距起飞 ")
                        + d + " · " + when;
            }
            android.widget.TextView cdv =
                    new android.widget.TextView(app);
            cdv.setText(txt);
            cdv.setTextSize(12.5f);
            cdv.setTextColor(
                    FeatureFlags.lightDotColorInt());
            android.widget.LinearLayout.LayoutParams
                    clp = new android.widget.LinearLayout
                            .LayoutParams(
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .MATCH_PARENT,
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .WRAP_CONTENT);
            clp.topMargin = dp(6);
            cdv.setLayoutParams(clp);
            col.addView(cdv);
        }
        if (ic.copyText != null
                && !ic.copyText.isEmpty()) {
            android.widget.TextView cp =
                    new android.widget.TextView(app);
            cp.setText("单号 " + ic.copyText);
            cp.setTextSize(12.5f);
            cp.setTextColor(lpFaintC());
            android.widget.LinearLayout.LayoutParams
                    plp = new android.widget.LinearLayout
                            .LayoutParams(
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .MATCH_PARENT,
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .WRAP_CONTENT);
            plp.topMargin = dp(3);
            cp.setLayoutParams(plp);
            col.addView(cp);
        }
        return col;
    }

    /** 悬浮结果卡旧签名（保留给未迁移的调用点）：
     * 按本地识别、非票类委托新实现。 */
    private void showManualCard(View cardView,
            NotifData pending) {
        showManualCard(cardView, pending,
                MANUAL_SRC_LOCAL, false);
    }

    /** 悬浮结果卡（v791 预览定版，与轻气泡面板统
     * 一）：卡面底色/圆角/不透明度跟随面板外观
     * （manualResultBg），卡头 = 呼吸灯色图标 +
     * 「识别结果」+ 来源 chip + 右端具体时间
     * （HH:mm），主按钮跟随呼吸灯色（票类文案
     * 「收进行程」），「完成」面板式轻底。宽 = 面
     * 板宽。45 秒没管自动收，出场/退场/收进落点
     * 等行为规矩与旧版一致。 */
    private void showManualCard(View cardView,
            NotifData pending, int src,
            boolean ticket) {
        hideManualPill();
        dismissManualCard();
        if (cardView == null) {
            showManualPill("没认出票或码", false);
            return;
        }
        manualPending = pending;
        try {
            android.widget.LinearLayout col = new android.widget.LinearLayout(app);
            col.setOrientation(android.widget.LinearLayout.VERTICAL);
            // v795: 内容一律从顶排（真机上卡头曾飘到窗
            // 口正中——根布局重力没钉死时会被宿主环境
            // 影响），重力显式钉 TOP。
            col.setGravity(android.view.Gravity.TOP);
            col.setBackground(manualResultBg());
            col.setPadding(dp(16), dp(14), dp(16), dp(12));
            android.widget.LinearLayout head =
                    new android.widget.LinearLayout(app);
            head.setOrientation(
                    android.widget.LinearLayout.HORIZONTAL);
            head.setGravity(
                    android.view.Gravity.CENTER_VERTICAL);
            head.addView(manualHeadIcon());
            android.widget.TextView title =
                    new android.widget.TextView(app);
            title.setText("识别结果");
            title.setTextSize(14);
            title.setTextColor(lpTitleC());
            title.setTypeface(
                    android.graphics.Typeface
                            .DEFAULT_BOLD);
            android.widget.LinearLayout.LayoutParams
                    titleLp = new android.widget
                            .LinearLayout.LayoutParams(
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .WRAP_CONTENT,
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .WRAP_CONTENT);
            titleLp.leftMargin = dp(9);
            title.setLayoutParams(titleLp);
            head.addView(title);
            android.widget.TextView chip =
                    manualChip(src);
            android.widget.LinearLayout.LayoutParams
                    chipLp = new android.widget
                            .LinearLayout.LayoutParams(
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .WRAP_CONTENT,
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .WRAP_CONTENT);
            chipLp.leftMargin = dp(8);
            chip.setLayoutParams(chipLp);
            head.addView(chip);
            View spacer = new View(app);
            head.addView(spacer,
                    new android.widget.LinearLayout
                            .LayoutParams(0,
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .WRAP_CONTENT,
                                    1f));
            android.widget.TextView time =
                    new android.widget.TextView(app);
            time.setText(new java.text.SimpleDateFormat(
                    "HH:mm", java.util.Locale.CHINA)
                    .format(new java.util.Date()));
            time.setTextSize(12);
            time.setTextColor(lpFaintC());
            // v795: 时间显式 WRAP×WRAP——不给默认参数
            // （LinearLayout 默认给 MATCH_PARENT 宽，
            // 在横排卡头里会把测量搅乱）。
            time.setLayoutParams(
                    new android.widget.LinearLayout
                            .LayoutParams(
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .WRAP_CONTENT,
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .WRAP_CONTENT));
            head.addView(time);
            // v795: 卡头显式参数入列，不走默认参数。
            col.addView(head,
                    new android.widget.LinearLayout
                            .LayoutParams(
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .MATCH_PARENT,
                                    android.view.ViewGroup
                                            .LayoutParams
                                            .WRAP_CONTENT));
            android.widget.LinearLayout.LayoutParams cardLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.topMargin = dp(10);
            col.addView(cardView, cardLp);
            android.widget.LinearLayout row = new android.widget.LinearLayout(app);
            row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            android.widget.LinearLayout.LayoutParams rowLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = dp(14);
            if (FeatureFlags.lightMode) {
                android.widget.TextView keep =
                        manualResultButton(
                                ticket ? "收进行程"
                                        : "收进面板",
                                true);
                keep.setOnClickListener(
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                NotifData d = manualPending;
                                dismissManualCard();
                                if (d != null) {
                                    lightCollect(d);
                                    android.widget.Toast
                                            .makeText(app,
                                                    "已收进面板",
                                                    android.widget
                                                            .Toast
                                                            .LENGTH_SHORT)
                                            .show();
                                }
                            }
                        });
                android.widget.LinearLayout.LayoutParams kLp =
                        new android.widget.LinearLayout.LayoutParams(0,
                                android.view.ViewGroup.LayoutParams
                                        .WRAP_CONTENT, 1.25f);
                row.addView(keep, kLp);
            }
            android.widget.TextView done =
                    manualResultButton("完成", false);
            done.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            dismissManualCard();
                        }
                    });
            android.widget.LinearLayout.LayoutParams dLp =
                    new android.widget.LinearLayout.LayoutParams(0,
                            android.view.ViewGroup.LayoutParams
                                    .WRAP_CONTENT, 1f);
            if (FeatureFlags.lightMode) {
                dLp.leftMargin = dp(10);
            }
            row.addView(done, dLp);
            col.addView(row, rowLp);
            // v795: 窗口高不再写 WRAP_CONTENT 托给系统
            // 测——v791 真机上这张卡被撑成约 94% 屏高、
            // 卡头飘在正中、内容与按钮不见（wei 06:30
            // 截图实证）：WRAP_CONTENT 窗在 SystemUI 里
            // 走 AT_MOST 全屏高测量，v791 新卡头复合排
            // 版下量出的高失控。改法：先按卡宽 EXACTLY、
            // 高 UNSPECIFIED 自己实测整棵树的自然高，
            // 窗口高就写这个实测值（封顶 90% 屏高防病
            // 态），系统没得再撑。子件高一并记日志，
            // 下次看日志就能对账是哪件在量。
            int cardW = dp(FeatureFlags
                    .lightPanelWidthDp());
            col.measure(
                    View.MeasureSpec.makeMeasureSpec(
                            cardW,
                            View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,
                            View.MeasureSpec
                                    .UNSPECIFIED));
            int wantH = col.getMeasuredHeight();
            int maxH = (int) (app.getResources()
                    .getDisplayMetrics().heightPixels
                    * 0.9f);
            if (wantH > maxH) {
                wantH = maxH;
            }
            // v797: 渲染≠测量根因（日志 139 第 1516
            // 行 + wei 07:00 截图像素级对账）：v795
            // 把窗口高写对了——截图实测窗口就是
            // 609、居中无误，没有全屏触摸层、lp 也
            // 没被覆盖；坏在窗口内部布局那一遍：卡
            // 头行被撑成根列的全部内高（518 = 窗高
            // 609 − 上下 padding 91），卡头自己的
            // 内容在里面垂直居中（图标中心与窗口中
            // 心实测只差 1px），正文与按钮行被顶到
            // 窗口底边之外裁掉——这才是「卡头飘在
            // 正中、下方全空、内容按钮不见」。手
            // 工实测那一遍高是 UNSPECIFIED、卡头
            // 量出自然高 110，两遍不一致才藏得住
            // （v791 的 WRAP_CONTENT 窗口同理：窗
            // 口被撑到约 94% 屏高，卡头照样吸满内
            // 高居中）。修法：实测之后把卡头/正文/
            // 按钮行三个子件的高全部钉死为实测值
            // 再上窗，窗口布局那一遍没得再撑；三
            // 件钉死后总高 601 ≤ 窗高 609，余量按
            // 根重力 TOP 落在底部。
            ((android.widget.LinearLayout.LayoutParams)
                    head.getLayoutParams()).height =
                    head.getMeasuredHeight();
            ((android.widget.LinearLayout.LayoutParams)
                    cardView.getLayoutParams()).height =
                    cardView.getMeasuredHeight();
            ((android.widget.LinearLayout.LayoutParams)
                    row.getLayoutParams()).height =
                    row.getMeasuredHeight();
            WindowManager.LayoutParams lp =
                    new WindowManager.LayoutParams(
                            cardW,
                            wantH,
                            WindowManager.LayoutParams
                                    .TYPE_APPLICATION_OVERLAY,
                            WindowManager.LayoutParams
                                    .FLAG_NOT_FOCUSABLE,
                            android.graphics.PixelFormat
                                    .TRANSLUCENT);
            lp.gravity = android.view.Gravity.CENTER;
            wm.addView(col, lp);
            FileLog.i("Manual card measure h=" + wantH
                    + " head=" + head.getMeasuredHeight()
                    + " body=" + cardView
                            .getMeasuredHeight()
                    + " row=" + row.getMeasuredHeight());
            // v797: 窗口实际落值 + 布局后子件位置
            // 对账（wei 下一份日志直接验渲染是否
            // 跟测量一致）。
            FileLog.i("Manual card window h="
                    + lp.height);
            final android.widget.LinearLayout laidCol =
                    col;
            col.post(new Runnable() {
                @Override
                public void run() {
                    if (manualOverlay != laidCol) {
                        return;
                    }
                    FileLog.i("Manual card laid colH="
                            + laidCol.getHeight()
                            + " head=" + head.getTop()
                            + "/" + head.getHeight()
                            + " body=" + cardView.getTop()
                            + "/" + cardView.getHeight()
                            + " row=" + row.getTop()
                            + "/" + row.getHeight());
                }
            });
            manualOverlay = col;
            final View shown = col;
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (manualOverlay == shown) {
                        dismissManualCard();
                    }
                }
            }, 45000);
            FileLog.i("Manual card shown");
        } catch (Throwable t) {
            FileLog.i("Manual card err " + t);
            manualOverlay = null;
        }
    }

    private void dismissManualCard() {
        if (manualOverlay != null) {
            try {
                wm.removeView(manualOverlay);
            } catch (Throwable ignored) {
            }
            manualOverlay = null;
        }
        manualPending = null;
    }

    /** 中央小提示（识别中… / 没认出票或码 等）。 */
    private void showManualPill(String msg,
            boolean sticky) {
        hideManualPill();
        try {
            android.widget.TextView tv =
                    new android.widget.TextView(app);
            tv.setText(msg);
            tv.setTextSize(13.5f);
            tv.setTextColor(Color.WHITE);
            tv.setPadding(dp(16), dp(9), dp(16), dp(9));
            android.graphics.drawable.GradientDrawable g =
                    new android.graphics.drawable
                            .GradientDrawable();
            g.setColor(Color.argb(225, 15, 23, 42));
            g.setCornerRadius(dp(20));
            tv.setBackground(g);
            WindowManager.LayoutParams lp =
                    new WindowManager.LayoutParams(
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                            WindowManager.LayoutParams
                                    .TYPE_APPLICATION_OVERLAY,
                            WindowManager.LayoutParams
                                    .FLAG_NOT_FOCUSABLE
                                    | WindowManager.LayoutParams
                                            .FLAG_NOT_TOUCHABLE,
                            android.graphics.PixelFormat
                                    .TRANSLUCENT);
            lp.gravity = android.view.Gravity.CENTER;
            wm.addView(tv, lp);
            manualPill = tv;
            if (!sticky) {
                final int seq = ++manualPillSeq;
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (seq == manualPillSeq) {
                            hideManualPill();
                        }
                    }
                }, 2600);
            }
        } catch (Throwable t) {
            FileLog.i("Manual pill err " + t);
        }
    }

    private void hideManualPill() {
        if (manualPill != null) {
            try {
                wm.removeView(manualPill);
            } catch (Throwable ignored) {
            }
            manualPill = null;
        }
    }

    /** 快捷方式「输入文字识别」的悬浮小窗：
     * 粘贴订单/票务文字进来认。 */
    public void showManualInput() {
        if (!FeatureFlags.manualRecognize) {
            return;
        }
        dismissManualInput();
        try {
            android.widget.LinearLayout col = new android.widget.LinearLayout(app);
            col.setOrientation(android.widget.LinearLayout.VERTICAL);
            col.setBackground(manualCardBg(24));
            col.setPadding(dp(16), dp(14), dp(16), dp(14));
            android.widget.TextView head =
                    new android.widget.TextView(app);
            head.setText("粘贴文字识别票和码");
            head.setTextSize(14);
            head.setTextColor(lpTitleC());
            col.addView(head);
            final android.widget.EditText edit =
                    new android.widget.EditText(app);
            edit.setHint("把订单 / 票务文字粘贴到这里");
            edit.setTextSize(13.5f);
            edit.setMinLines(3);
            edit.setMaxLines(6);
            edit.setGravity(android.view.Gravity.TOP
                    | android.view.Gravity.START);
            android.widget.LinearLayout.LayoutParams eLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            eLp.topMargin = dp(10);
            col.addView(edit, eLp);
            android.widget.LinearLayout row = new android.widget.LinearLayout(app);
            row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            android.widget.LinearLayout.LayoutParams rowLp =
                    new android.widget.LinearLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = dp(12);
            android.widget.TextView paste =
                    manualButton("粘贴", false);
            paste.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            try {
                                android.content.ClipboardManager
                                        cm =
                                        (android.content
                                                .ClipboardManager)
                                                app.getSystemService(
                                                        Context
                                                                .CLIPBOARD_SERVICE);
                                if (cm != null
                                        && cm.hasPrimaryClip()
                                        && cm.getPrimaryClip()
                                                != null
                                        && cm.getPrimaryClip()
                                                .getItemCount()
                                                > 0) {
                                    CharSequence cs =
                                            cm.getPrimaryClip()
                                                    .getItemAt(0)
                                                    .coerceToText(
                                                            app);
                                    if (cs != null) {
                                        edit.setText(cs);
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
            android.widget.LinearLayout.LayoutParams pLp =
                    new android.widget.LinearLayout.LayoutParams(0,
                            android.view.ViewGroup.LayoutParams
                                    .WRAP_CONTENT, 1f);
            row.addView(paste, pLp);
            android.widget.TextView go =
                    manualButton("识别", true);
            go.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            String t = edit.getText() == null
                                    ? "" : edit.getText()
                                            .toString();
                            dismissManualInput();
                            onScreenOcrText("manual", t);
                        }
                    });
            android.widget.LinearLayout.LayoutParams gLp =
                    new android.widget.LinearLayout.LayoutParams(0,
                            android.view.ViewGroup.LayoutParams
                                    .WRAP_CONTENT, 1f);
            gLp.leftMargin = dp(10);
            row.addView(go, gLp);
            android.widget.TextView cancel =
                    manualButton("取消", false);
            cancel.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            dismissManualInput();
                        }
                    });
            android.widget.LinearLayout.LayoutParams cLp =
                    new android.widget.LinearLayout.LayoutParams(0,
                            android.view.ViewGroup.LayoutParams
                                    .WRAP_CONTENT, 1f);
            cLp.leftMargin = dp(10);
            row.addView(cancel, cLp);
            col.addView(row, rowLp);
            WindowManager.LayoutParams lp =
                    new WindowManager.LayoutParams(
                            dp(330),
                            android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                            WindowManager.LayoutParams
                                    .TYPE_APPLICATION_OVERLAY,
                            0,
                            android.graphics.PixelFormat
                                    .TRANSLUCENT);
            lp.gravity = android.view.Gravity.CENTER;
            lp.softInputMode = WindowManager.LayoutParams
                    .SOFT_INPUT_STATE_VISIBLE;
            wm.addView(col, lp);
            manualInputOverlay = col;
            edit.requestFocus();
        } catch (Throwable t) {
            FileLog.i("Manual input err " + t);
        }
    }

    private void dismissManualInput() {
        if (manualInputOverlay != null) {
            try {
                wm.removeView(manualInputOverlay);
            } catch (Throwable ignored) {
            }
            manualInputOverlay = null;
        }
    }

    private int dp(int v) {
        return Math.round(v * app.getResources().getDisplayMetrics().density);
    }

}
