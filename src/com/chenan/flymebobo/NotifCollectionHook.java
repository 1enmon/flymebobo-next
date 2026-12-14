package com.chenan.flymebobo;

import android.app.Application;
import android.app.Notification;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import android.service.notification.NotificationListenerService.RankingMap;
import android.util.Log;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Method;

// v176 (method 1): notification acquisition via NotifCollection hook.
//
// The module used to read notifications through its own listener
// service (a separate process) and forward them to SystemUI over a
// broadcast (ACTION_NOTIFY). That path can deliver a notification
// twice (receiver registered twice, service bound twice) and every
// fix so far (v174 static receiver, v175 music 2s dedup) has been a
// patch on one specific cause. Hooking NotifCollection inside
// SystemUI removes the broadcast hop entirely: one notification
// reaches the collection exactly once, so a double pop becomes
// structurally impossible.
//
// Same hook point as Flyme Island 1.0.38, and the same signature
// 1.x's NotifCollectionHook used as a safety net
// (onNotificationPosted(StatusBarNotification, RankingMap)).
// Only the hook point is shared — the intake, detection and
// NotifData assembly below are fresh 2.0 code.
//
// Calls are NOT popped here and are not handled anywhere in
// the module (v831: classic mode removed, calls are 100%
// system-native). The hook's isCall guard skips call
// notifications, and NotificationService ignores them with a
// matching bare guard, so call UI is never touched.
//
// Music and downloads ARE popped here. The heavy lifting (lyric
// resolution, progress tick) stays in NotificationService, which
// keeps sending ACTION_LYRIC / ACTION_MUSIC_PROGRESS /
// ACTION_DOWNLOAD updates — those refine what the hook popped.
// The hook sets the initial lyric to the song name (the same
// fallback NotificationService uses when no lyric is resolved
// yet); the live lyric arrives via ACTION_LYRIC.
//
// If the hook cannot install (class/method missing on some ROM),
// it logs and leaves BubbleWindow's hook flag false — the
// broadcast path (ACTION_NOTIFY) keeps working as before.
public final class NotifCollectionHook {
    private static final String TAG = "flymebobo";
    private final XposedInterface bridge;
    private final Application app;
    private boolean done;

    // v203 (1.0.5): sticky state for music titles (see the title
    // block in onNotificationPosted).
    private static final java.util.Map<String, String> musicLastTitleByKey =
            new java.util.HashMap<>();
    private static final java.util.Map<String, Long> musicLastDurationByKey =
            new java.util.HashMap<>();
    // v223: last session position per key - the backward-jump
    // evidence for the hook sticky (mirrors the v216 broadcast rule).
    private static final java.util.Map<String, Long> musicLastPositionByKey =
            new java.util.HashMap<>();
    // v224: last raw session ARTIST per key - the artist-change
    // evidence for the hook sticky (mirrors the v216 broadcast rule).
    private static final java.util.Map<String, String> musicLastRawArtistByKey =
            new java.util.HashMap<>();

    public NotifCollectionHook(XposedInterface xposed, Application app) {
        this.bridge = xposed;
        this.app = app;
    }

    // v841: SystemUI 侧裁决输入一律现读镜像文件
    // （SettingsStore.fileFeature 每次调用都现读落盘
    // 文件、无缓存）。FeatureFlags 的 keepOriginal /
    // notif / dl 静态由 FEATURE_TOGGLE 广播维护，自
    // v841 起退出一切裁决（只剩 UI 显示）——四轮补丁
    // 的教训是广播维护的静态与落盘值迟早分裂，分裂
    // 时行为分裂且无日志可查。文件里没有该键（镜像
    // 还没写过 / 文件不可读）时用功能出厂默认兜底
    // （总开关 true、保留原通知 false、下载 true，
    // 与 FeatureFlags 的默认一致），不回头读静态。
    private static boolean liveFeature(String key,
            boolean def) {
        Boolean v = SettingsStore.fileFeature(key);
        return v != null ? v.booleanValue() : def;
    }

    private static boolean liveMasterOn() {
        return liveFeature("notif", true);
    }

    private static boolean liveKeepOriginal() {
        return liveFeature("keepOriginal", false);
    }

    /** v983: 锁屏保留（与 NS 裁决同输入同公式）：
     * 开关「锁屏显示通知」现读镜像 + 这一刻的锁屏
     * 状态（PrivacyMask.isLocked，SystemUI 进程内
     * Keyguard 口径）。成立时原通知按保留走——
     * visibility 不降、补播门不开，与 NS 随广播带
     * 出的 origCancelled 裁决构造上一致。 */
    private boolean liveLockKeep() {
        return liveFeature("lockShowNotif", false)
                && PrivacyMask.isLocked(app);
    }

    // v989(P4): NS 卡死判据（兜底撤除的门）——读
    // AppWatchdog 的卡死标记文件：文件在、45 秒内
    // 写过、且内容 blockedMs ≥ 20000（NS 自救第一
    // 级重绑已先行）才算数。结论缓存 5 秒，免得每
    // 条通知都读盘。开关 nsFallbackCancel 关时恒
    // false（现读镜像，默认开）。
    private static volatile long nsGateCheckedAt;
    private static volatile boolean nsGateHot;

    private static boolean nsBlockedGateHot() {
        if (!liveFeature("nsFallbackCancel", true)) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - nsGateCheckedAt < 5000L) {
            return nsGateHot;
        }
        nsGateCheckedAt = now;
        boolean hot = false;
        try {
            java.io.File f = new java.io.File(
                    "/sdcard/Android/data/com.chenan.flymebobo"
                            + "/files/ns_blocked.txt");
            if (f.isFile() && now - f.lastModified() < 45000L) {
                java.io.BufferedReader r =
                        new java.io.BufferedReader(
                                new java.io.FileReader(f));
                try {
                    String line = r.readLine();
                    if (line != null
                            && line.startsWith("blockedMs=")) {
                        hot = Long.parseLong(
                                line.substring("blockedMs=".length())
                                        .trim()) >= 20000L;
                    }
                } finally {
                    r.close();
                }
            }
        } catch (Throwable ignored) {
        }
        nsGateHot = hot;
        return hot;
    }

    public void install() {
        if (done) {
            return;
        }
        installOverviewHook();
        try {
            Class<?> collection = Class.forName(
                    "com.android.systemui.statusbar.notification.collection.NotifCollection",
                    false, app.getClassLoader());
            Class<?> ranking = Class.forName(
                    "android.service.notification.NotificationListenerService$RankingMap",
                    false, app.getClassLoader());
            Method posted = collection.getDeclaredMethod("onNotificationPosted",
                    StatusBarNotification.class, ranking);
            bridge.hook(posted).intercept(new XposedInterface.Hooker() {
                @Override
                public Object intercept(XposedInterface.Chain chain) throws Throwable {
                    // v370: hide the notification from the lock screen
                    // so only the bubble shows there. Set visibility
                    // SECRET before SystemUI processes it. The shade
                    // still shows it, and the module's own listener
                    // (separate process) is unaffected, so music lyric
                    // / download progress re-reads keep working. Only
                    // when the master switch is on; otherwise the lock
                    // screen would lose notifications with no bubble
                    // to show. Calls are skipped by the isCall
                    // guard below (and in onPosted), which keeps
                    // call notifications out of this collection.
                    // v829: keepOriginal 开时不改 visibility——保留
                    // 下来的原通知要像普通通知一样在锁屏弹出/显示，
                    // 可见性完全按发通知应用自己的设置为准。此前
                    // 这块没看 keepOriginal，NS 不撤了它也被我们
                    // 自己的手改成 SECRET，锁屏上照样看不见
                    // （wei 真机实锤：保留原通知开着，锁屏没原
                    // 通知）。
                    // v841: 这块的门改现读镜像 + KeepDecision
                    // 唯一公式（总开关/保留原通知都现读落盘，
                    // 「放行」档 v840 已补的豁免并入公式）：
                    // 保留判定成立时对原通知什么都不做。
                    // FeatureFlags 静态不再参与（见 liveFeature）。
                    try {
                        StatusBarNotification sbn =
                                (StatusBarNotification) chain.getArg(0);
                        if (sbn != null
                                && sbn.getNotification() != null) {
                            String pkg = sbn.getPackageName();
                            // v983: 保留判定再或锁屏保留
                            // （开关开 + 此刻锁屏）——与
                            // v829 keepOriginal 同理：保留
                            // 下来的原通知 visibility 不动，
                            // 锁屏上按应用自己的设置显示。
                            boolean keep = pkg != null
                                    && KeepDecision.keepShade(
                                            liveKeepOriginal(),
                                            AppRules.modeFor(pkg) == 3,
                                            liveLockKeep());
                            if (pkg != null
                                    && liveMasterOn()
                                    && !keep
                                    && !pkg.equals("com.chenan.flymebobo")
                                    && !pkg.equals("com.android.systemui")
                                    && !pkg.equals("android")
                                    && !isMeituanLiveSbn(sbn)
                                    && !isCall(sbn,
                                            sbn.getNotification())) {
                                sbn.getNotification().visibility =
                                        Notification.VISIBILITY_SECRET;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    // v564: 轻气泡开启时，音乐通知只藏不撤——
                    // 不 proceed 就不进 SystemUI 集合（通知栏/
                    // 锁屏都不出现），但 onPosted 照常走，音乐
                    // 数据进轻气泡面板的置顶音乐卡；NS 监听器
                    // 是另一条管线，歌词/进度读取不受影响
                    // （与 isCall 守卫同款口径：只藏不进集合）。
                    try {
                        // v840: 补查总开关 notif（全盘审计
                        // 高-13 / 开关审计 §0.4）——此前只
                        // 查 lightMode 与 keepOriginal，总
                        // 开关关着时音乐通知被藏出通知栏、
                        // 面板又不收（入口查 notif 直接
                        // return），两头不到凭空消失。补
                        // 上后关总开关 = 音乐通知完全走系
                        // 统。lightMusicCard 不入此门：关
                        // 卡片时 BubbleWindow 把音乐按普通
                        // 通知收纳，藏匿与收纳口径一致
                        // （开关审计 §6B 口径未定项，按现
                        // 行一致性保留）。
                        // v841: 门里的总开关/保留原通知改现读
                        // 镜像 + KeepDecision（见 liveFeature）；
                        // 保留原通知开着 = 音乐不藏、留系统卡。
                        if (FeatureFlags.lightMode
                                && liveMasterOn()
                                && !KeepDecision.keepShade(
                                        liveKeepOriginal(), false)) {
                            StatusBarNotification msbn =
                                    (StatusBarNotification)
                                            chain.getArg(0);
                            if (msbn != null
                                    && msbn.getNotification() != null
                                    && isMusic(msbn,
                                            msbn.getNotification())) {
                                try {
                                    onPosted(msbn);
                                } catch (Throwable ignored) {
                                }
                                log("Light music hidden from"
                                        + " collection pkg="
                                        + msbn.getPackageName());
                                return null;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    // v587: 下载同音乐口径——轻气泡下只藏不
                    // 撤：不 proceed 就不进 SystemUI 集合
                    // （通知栏里不再挂一条下载通知）。开关
                    // 门对齐面板的接管条件（notif + dl），
                    // 关着时不藏，免得通知两头不到。
                    // v988(P3): 此处不再顺带 onPosted 喂卡
                    // （见分支内注释）——卡等 NS 成品帧。
                    try {
                        // v841: 门改现读镜像 + KeepDecision
                        // （总开关/保留原通知/下载开关都现读
                        // 落盘，见 liveFeature）。
                        if (FeatureFlags.lightMode
                                && !KeepDecision.keepShade(
                                        liveKeepOriginal(), false)
                                && liveMasterOn()
                                && liveFeature("dl", true)) {
                            StatusBarNotification dsbn =
                                    (StatusBarNotification)
                                            chain.getArg(0);
                            if (dsbn != null
                                    && dsbn.getNotification() != null
                                    && isDownloadNotif(dsbn,
                                            dsbn.getNotification())) {
                                // v988(P3): 双路收口——hook
                                // 对下载只剩藏栏判定，不再
                                // onPosted 喂卡：下载卡只吃
                                // NS 成品帧（ACTION_NOTIFY
                                // intake + DownloadTracker
                                // 的 ACTION_DOWNLOAD 帧）。
                                logDownloadHidden(dsbn);
                                return null;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    // v989(P4): NS 假死兜底撤除——看门狗
                    // 的卡死标记在场且已卡 ≥20 秒（NS 自
                    // 救已先行一级）时，本应由 NS 撤除的
                    // 普通通知由 hook 侧代为执行：照常
                    // onPosted 收进面板，但不放进系统集
                    // 合，横幅不漏出来。音乐/下载有各自
                    // 的藏栏分支在前面管，不进本分支；判
                    // 据 = 标记新鲜 + 卡死时长 + 开关
                    // （nsFallbackCancel，默认开）三重把
                    // 关，NS 恢复后标记即清、自动停用。
                    try {
                        if (nsBlockedGateHot()) {
                            StatusBarNotification fsbn =
                                    (StatusBarNotification)
                                            chain.getArg(0);
                            if (fsbn != null
                                    && fsbn.getNotification() != null
                                    && !isMusic(fsbn,
                                            fsbn.getNotification())
                                    && !isDownloadNotif(fsbn,
                                            fsbn.getNotification())) {
                                String fpkg =
                                        fsbn.getPackageName();
                                boolean freleased =
                                        FeatureFlags.lightMode
                                                && AppRules.modeFor(fpkg) == 3;
                                boolean fcancel =
                                        KeepDecision.origCancelled(
                                                liveMasterOn(),
                                                liveKeepOriginal(),
                                                freleased,
                                                false, false,
                                                liveLockKeep());
                                if (fcancel) {
                                    try {
                                        onPosted(fsbn);
                                    } catch (Throwable ignored) {
                                    }
                                    log("NS fallback cancel pkg="
                                            + fpkg + " key="
                                            + fsbn.getKey());
                                    return null;
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    Object result = chain.proceed();
                    try {
                        RankingMap rm = null;
                        try {
                            rm = (RankingMap) chain.getArg(1);
                        } catch (Throwable ignored) {
                        }
                        onPosted((StatusBarNotification)
                                chain.getArg(0), rm);
                    } catch (Throwable ignored) {
                    }
                    return result;
                }
            });
            // v177: onNotificationRemoved hook REMOVED. It was the
            // v176 regression: NotifCollection fires a removal for
            // the same key right after the post (update / ranking
            // change / old-entry replace), and the hook's
            // removeNotifByKey + rebuildDock wiped the capsule that
            // had just popped — "pop once, then all gone", docked
            // icons gone too. Capsule removal goes back to user
            // action (swipe) as before; the shade-dismiss sync is
            // not worth breaking the pop. Only the post hook stays.
            done = true;
            BubbleWindow.setNotifCollectionHookActive(true);
            log("NotifCollectionHook: installed (method 1)");
        } catch (Throwable th) {
            log("NotifCollectionHook install failed (broadcast fallback stays): " + th);
        }
    }

    // v691: 概览（最近任务）显隐钩——启动器进程经
    // ISystemUiProxy 把 onOverviewShown/Hidden 报给
    // SystemUI，这是区分「最近任务」与「桌面」的唯一
    // 可靠信号（两者顶层 Activity 都是 Quickstep-
    // Launcher，v690 拿顶层判把桌面呼吸灯误撤了）。
    // 候选类挨个试，挂上哪个算哪个，日志留痕；全落空
    // 只是退回没有概览让位，不影响其余功能。
    // v1100: 本钩保留为信号源之一，边改转交场景引擎
    // （BubbleWindow.onOverviewEdge）；旧让位状态机
    // 已退役，钩全落空时场景引擎还有顶层轮询对账与
    // 息屏两路，fail-open 不误藏。
    private boolean overviewHookDone;

    private void installOverviewHook() {
        if (overviewHookDone) {
            return;
        }
        String[][] candidates = new String[][]{
                {"com.android.systemui.recents"
                        + ".OverviewProxyService"},
                {"com.android.systemui.recents"
                        + ".SystemUiProxyWrapper"},
        };
        for (String[] cand : candidates) {
            try {
                Class<?> cls = Class.forName(cand[0], false,
                        app.getClassLoader());
                int hooked = 0;
                for (java.lang.reflect.Method m
                        : cls.getDeclaredMethods()) {
                    String name = m.getName();
                    final boolean shown;
                    if (name.equals("onOverviewShown")) {
                        shown = true;
                    } else if (name.equals("onOverviewHidden")) {
                        shown = false;
                    } else {
                        continue;
                    }
                    try {
                        bridge.hook(m).intercept(
                                new XposedInterface.Hooker() {
                                    @Override
                                    public Object intercept(
                                            XposedInterface.Chain chain)
                                            throws Throwable {
                                        Object r = chain.proceed();
                                        try {
                                            BubbleWindow bw =
                                                    BubbleWindow
                                                            .getInstance();
                                            if (bw != null) {
                                                // v1100: 边只转交
                                                // 场景引擎记账（旧
                                                // 让位状态机已退
                                                // 役）。
                                                bw.onOverviewEdge(
                                                        shown);
                                            }
                                        } catch (Throwable ignored) {
                                        }
                                        return r;
                                    }
                                });
                        hooked++;
                    } catch (Throwable ignored) {
                    }
                }
                if (hooked > 0) {
                    overviewHookDone = true;
                    log("OverviewHook: hooked " + cand[0]
                            + " n=" + hooked);
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
        log("OverviewHook: no candidate class found");
    }

    private void onPosted(StatusBarNotification sbn) {
        onPosted(sbn, null);
    }

    private void onPosted(StatusBarNotification sbn,
            RankingMap rm) {
        if (sbn == null || sbn.getKey() == null || sbn.getNotification() == null) {
            return;
        }
        String pkg = sbn.getPackageName();
        if (pkg == null || pkg.equals("com.chenan.flymebobo")
                || pkg.equals("com.android.systemui") || pkg.equals("android")) {
            return;
        }
        Notification n = sbn.getNotification();
        Bundle extras = n.extras;
        // Calls stay with NotificationService (stateful). Skip them.
        if (isCall(sbn, n)) {
            return;
        }
        // v546: 长按菜单的动作暂存——趁手里有真实 Notification，
        // 把回复（RemoteInput）/已读动作抽出来按 key 存进
        // BubbleWindow（SystemUI 进程内）。放在所有 return 之前：
        // 就算这条最后走广播路径弹出，暂存也已经在了。
        BubbleWindow.stashActions(sbn.getKey(), pkg, n);
        boolean ongoing = (n.flags & Notification.FLAG_ONGOING_EVENT) != 0
                || (n.flags & Notification.FLAG_FOREGROUND_SERVICE) != 0;
        int progress = extras != null ? extras.getInt("android.progress", 0) : 0;
        int progressMax = extras != null ? extras.getInt("android.progressMax", 0) : 0;
        boolean hasProgress = progressMax > 0
                || (extras != null
                        && extras.getBoolean("android.progressIndeterminate", false));
        boolean isMusic = isMusic(sbn, n);
        // v187: one line per notification the hook sees — the
        // diagnosis for "never pops" lives here, not in logcat.
        log("HookPosted pkg=" + pkg + " key=" + sbn.getKey()
                + " ongoing=" + ongoing + " hasProgress=" + hasProgress
                + " isMusic=" + isMusic
                + " flags=" + n.flags
                + " cat=" + n.category);
        // v522 (user 2026-11-25): Meituan live pass-through —
        // the system renders its native Flyme live window from
        // this notification; do not convert it into a capsule.
        if (isMeituanLiveSbn(sbn)) {
            log("HookLivePass meituan key=" + sbn.getKey());
            return;
        }
        // v206: QQ Original placeholder — a bare status notification
        // ("QQ音乐 / 当前列表为空") with no session and no MediaStyle,
        // posted ~0.5s before the real player notification on the
        // same key. It is not a song; do not pop a capsule for it.
        if (isMusic && "com.tencent.qqmusic".equals(pkg)) {
            boolean hasSession = false;
            try {
                if (extras != null
                        && extras.getParcelable(Notification.EXTRA_MEDIA_SESSION) != null) {
                    hasSession = true;
                }
            } catch (Throwable ignored) {
            }
            if (!hasSession) {
                String t0 = getText(extras, "android.title");
                String x0 = getText(extras, "android.text");
                boolean titleIsLabel = false;
                try {
                    CharSequence label = app.getPackageManager().getApplicationLabel(
                            app.getPackageManager().getApplicationInfo(pkg, 0));
                    titleIsLabel = t0 != null && label != null
                            && label.toString().equals(t0);
                } catch (Throwable ignored) {
                }
                if (titleIsLabel && isStatusMessage(x0)) {
                    log("HookDrop qq-placeholder pkg=" + pkg
                            + " key=" + sbn.getKey());
                    return;
                }
            }
        }
        boolean isDownload = false;
        // v988(P3): hook 不再算下载百分比喂卡——
        // data.downloadPct 恒 -1，卡面进度只吃 NS 成
        // 品帧（ACTION_NOTIFY 的 download_pct 与
        // DownloadTracker 的 ACTION_DOWNLOAD 帧）。
        // isDownload 判定本身保留：KeepDecision、
        // ongoing 豁免、推送撤除豁免都要用。
        // v613: 夸克式下载 extras 里没进度（0/0）、没
        // 有百分号，百分比只在标题的大小对里（「下载
        // 中 73.92M/318.35M」）——先算出来当进度用，
        // 否则整条下载识别链（判定/常驻豁免/轻气泡
        // 藏栏）都够不着它（wei 2026-11-28 实测报）。
        int textDlPct = -1;
        if (!isMusic && !hasProgress) {
            // v986(P1): 大小对百分比走 DownloadParse
            // 唯一实现（旧本类副本已于 v987/P2 删净）。
            textDlPct = DownloadParse.sizePairPct(
                    getText(extras, "android.title"));
            if (textDlPct < 0) {
                textDlPct = DownloadParse.sizePairPct(
                        getText(extras, "android.text"));
            }
        }
        if (!isMusic) {
            String channelId = null;
            try {
                channelId = n.getChannelId();
            } catch (Throwable ignored) {
            }
            String t0 = getText(extras, "android.title");
            String x0 = getText(extras, "android.text");
            // v986(P1): 判定收口到 DownloadSignal 一
            // 份（与 NS 侧同函数同规则）：一/二级信
            // 号优先，文案只作三级兜底（须成组+语
            // 境）。融合百分比沿 v239/v613 口径：
            // extras 优先、文案大小对兜底。
            int structuredLevel = 0;
            if (progressMax > 0 || "progress".equals(n.category)) {
                structuredLevel = 2;
            } else if (extras != null && extras.getBoolean(
                    "android.progressIndeterminate", false)) {
                structuredLevel = 1;
            }
            int fusedPct = -1;
            if (progressMax > 0) {
                fusedPct = (progress * 100) / progressMax;
                if (fusedPct > 100) {
                    fusedPct = 100;
                }
            } else if (textDlPct >= 0) {
                fusedPct = textDlPct;
            }
            DownloadParse.TextFrame dlFrame = structuredLevel < 2
                    ? DownloadParse.textFrame(sbn.getKey(), t0, x0,
                            null, null)
                    : null;
            int dlSig = DownloadSignal.judge(pkg, channelId, t0, x0,
                    structuredLevel, false, fusedPct,
                    dlFrame != null ? dlFrame.textPct : -1,
                    dlFrame != null ? dlFrame.textHits : 0);
            isDownload = dlSig != DownloadSignal.NO;
        }
        // Ongoing filter: background-service notifications
        // stay out; music and downloads are exempt (their cards
        // live in the light panel).
        if (ongoing && !hasProgress && !isMusic
                && !isDownload) {
            log("HookDrop ongoing-filter pkg=" + pkg
                    + " key=" + sbn.getKey());
            return;
        }
        // Title/text with the full fallback chain (1.x fixed33).
        String title = getText(extras, "android.title");
        String text = getText(extras, "android.text");
        if (text == null || text.isEmpty()) {
            text = getText(extras, "android.bigText");
        }
        if (text == null || text.isEmpty()) {
            text = getLastTextLine(extras);
        }
        if (text == null || text.isEmpty()) {
            text = getLatestMessageText(extras);
        }
        if (text == null || text.isEmpty()) {
            CharSequence ticker = n.tickerText;
            if (ticker != null && !ticker.toString().trim().isEmpty()) {
                text = ticker.toString();
            }
        }
        if (text == null || text.isEmpty()) {
            text = getText(extras, "android.subText");
        }
        // v203 (1.0.5): the notification's own title is
        // authoritative. If it is non-empty, not a credit/lyric
        // line and not the app label, it IS the song name.
        // Only when the title is the app label / a credit line /
        // empty do we resolve: session metadata TITLE first, then
        // parse bigText/text (NOT ticker - ticker is stale on
        // updates, it is a lyric candidate only, never a title
        // source). Then 1.0.5 sticky: same duration (>0 and
        // equal), or no duration but position past 5s, means the
        // same song - keep the old title instead of a flickered one.
        if (isMusic) {
            try {
                CharSequence label = null;
                try {
                    label = app.getPackageManager().getApplicationLabel(
                            app.getPackageManager().getApplicationInfo(pkg, 0));
                } catch (Throwable ignored) {
                }
                boolean titleIsLabel = title != null && !title.isEmpty()
                        && label != null && label.toString().equals(title);
                String candidate = null;
                String candidateArtist = null;
                // v230: true when the candidate IS the
                // notification title (non-Flyme only) — the
                // notification title is the song name for
                // these apps, so a change is a song change
                // by itself (see keepOld below).
                boolean candidateFromNotifTitle = false;
                // v206: Flyme (com.meizu.media.music) is handled
                // separately — its title is the current line
                // (lyric/credits), never the song, and its text /
                // session ARTIST are "song-artist" (song FIRST),
                // the reverse of the "artist-song" other apps use.
                // parseMusicSongArtist would swap them, so resolve
                // Flyme first and skip the generic logic when it
                // yields anything usable.
                boolean flymeResolved = false;
                if ("com.meizu.media.music".equals(pkg)) {
                    String[] flyme = resolveFlymeSongArtist(n, extras, text);
                    if (flyme != null) {
                        candidate = flyme[0];
                        candidateArtist = flyme[1];
                        flymeResolved = true;
                    }
                }
                if (!flymeResolved && title != null && !title.isEmpty()
                        && !titleIsLabel && !isCreditOrLyricTitle(title)) {
                    candidate = title;
                    candidateFromNotifTitle = true;
                } else if (!flymeResolved) {
                    String[] sessionMeta = readSessionMetadata(n);
                    if (sessionMeta != null && sessionMeta[0] != null
                            && !sessionMeta[0].isEmpty()
                            && !isCreditOrLyricTitle(sessionMeta[0])) {
                        candidate = sessionMeta[0];
                        candidateArtist = sessionMeta[1];
                    } else {
                        String[] parsed = parseMusicSongArtist(n, extras, text);
                        if (parsed != null) {
                            candidateArtist = parsed[0];
                            candidate = parsed[1];
                        }
                    }
                }
                if (candidate != null && !candidate.isEmpty()) {
                    String k = sbn.getKey();
                    String lastTitle = k != null
                            ? musicLastTitleByKey.get(k) : null;
                    Long lastDur = k != null
                            ? musicLastDurationByKey.get(k) : null;
                    Long lastPos = k != null
                            ? musicLastPositionByKey.get(k) : null;
                    String lastRawArtist = k != null
                            ? musicLastRawArtistByKey.get(k) : null;
                    long[] dp = readSessionDurationPosition(n);
                    // v224: raw session ARTIST (mirrors v216).
                    // For Flyme it is "song-artist", so it
                    // changes on every skip even when the
                    // position is still near 0 (rapid skips)
                    // and the duration is unchanged.
                    String rawArtist = null;
                    String[] sm = readSessionMetadata(n);
                    if (sm != null && sm.length > 1) {
                        rawArtist = sm[1];
                    }
                    boolean artistChanged = lastRawArtist != null
                            && rawArtist != null
                            && !rawArtist.equals(lastRawArtist);
                    boolean keepOld = false;
                    if (lastTitle != null && !lastTitle.isEmpty()
                            && !lastTitle.equals(candidate) && dp != null) {
                        long dur = dp[0];
                        long pos = dp[1];
                        // v223: a backward position jump (>2s) is
                        // song-change evidence (mirrors v216) - it
                        // beats the duration check, which is still
                        // stale right after a song change (notably
                        // on "previous").
                        boolean posJumpedBack = pos >= 0 && lastPos != null
                                && lastPos.longValue() > 0
                                && pos + 2000 < lastPos.longValue();
                        // v230: a non-Flyme notification title
                        // IS the song name — a change is a song
                        // change by itself. On rapid skips the
                        // session evidence is unavailable (same
                        // artist, position never advanced past
                        // ~0, duration stale), so requiring it
                        // locks the previous song's name.
                        if (!candidateFromNotifTitle && !artistChanged
                                && !posJumpedBack
                                && ((dur > 0 && lastDur != null
                                        && dur == lastDur)
                                        || (dur <= 0 && pos > 5000))) {
                            keepOld = true;
                        }
                    }
                    if (keepOld) {
                        title = lastTitle;
                    } else {
                        title = candidate;
                        if (candidateArtist != null
                                && !candidateArtist.isEmpty()) {
                            text = candidateArtist;
                        }
                        if (k != null) {
                            musicLastTitleByKey.put(k, title);
                            if (dp != null && dp[0] > 0) {
                                musicLastDurationByKey.put(k, dp[0]);
                            }
                            if (dp != null && dp[1] >= 0) {
                                musicLastPositionByKey.put(k, dp[1]);
                            }
                            if (rawArtist != null && !rawArtist.isEmpty()) {
                                musicLastRawArtistByKey.put(k, rawArtist);
                            }
                            if (musicLastTitleByKey.size() > 64) {
                                musicLastTitleByKey.clear();
                                musicLastDurationByKey.clear();
                                musicLastPositionByKey.clear();
                                musicLastRawArtistByKey.clear();
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        // v188 (1.0.5 method, user 2026-11-20 "用1.0.5的方法来
        // 写吧"): the notification's own title/text are
        // authoritative and are NEVER overwritten with MediaSession
        // metadata. Both apps here share ONE system MediaSession,
        // so the session's metadata is whichever app last wrote to
        // it — v182's overwrite is why the card showed the wrong
        // song / song name only. The session is used only for
        // lyric resolution, never for song/artist. Only a MISSING
        // artist may be filled from the session metadata (same
        // rule as NotificationService).
        // v183: the session read is wrapped so a failure here (e.g.
        // SystemUI cannot create a MediaController for this token)
        // can never drop the notification — it falls back to the
        // notification title/text above.
        if (isMusic && (text == null || text.isEmpty())) {
            try {
                String[] sessionMeta = readSessionMetadata(n);
                if (sessionMeta != null && sessionMeta[1] != null
                        && !sessionMeta[1].isEmpty()
                        && !isStatusMessage(sessionMeta[1])) {
                    text = sessionMeta[1];
                }
            } catch (Throwable ignored) {
            }
        }
        // v189 (1.0.5): DISPLAY_SUBTITLE is another "Song - Artist"
        // source. If the artist is still missing after the
        // notification parse and the session ARTIST, split the
        // subtitle the same way resolveMusicLyric does.
        if (isMusic && (text == null || text.isEmpty())) {
            try {
                String subArtist = readSessionSubtitleArtist(n);
                if (subArtist != null && !subArtist.isEmpty()
                        && !isStatusMessage(subArtist)) {
                    text = subArtist;
                }
            } catch (Throwable ignored) {
            }
        }
        if ((title == null || title.isEmpty())
                && (text == null || text.isEmpty())) {
            return;
        }
        // Initial lyric: none yet (v184). The live lyric arrives
        // via ACTION_LYRIC from NotificationService; until then the
        // pinned capsule shows song + singer, not the song name
        // disguised as a lyric.
        // v206: Flyme is the exception — its title IS the current
        // line (a lyric when it is not a credits/status line), so
        // use it as the initial lyric; other apps' titles are song
        // names and must never become a lyric.
        String lyrics = null;
        if ("com.meizu.media.music".equals(pkg) && isMusic) {
            String rawTitle = getText(extras, "android.title");
            if (rawTitle != null && !rawTitle.isEmpty()
                    && !isCreditOrLyricTitle(rawTitle)
                    && !isStatusMessage(rawTitle)
                    && (title == null || !rawTitle.equals(title))) {
                lyrics = rawTitle;
            }
        }
        String displayPkg = pkg;
        // v328: push-service delegation — when a notification is
        // posted by a push service (e.g. com.meizu.cloud) on behalf
        // of another app, the key's 2nd field is the real app
        // package (e.g. com.hpbr.bosszhipin for BOSS). Use it for
        // display so the capsule shows the real app (BOSS直聘)
        // instead of "推送服务". Only when the key package
        // differs from the posting pkg and is an installed app
        // (appLabel resolves) — normal notifications have
        // keyPkg == pkg, so nothing changes for them.
        if (displayPkg.equals(pkg)) {
            String keyPkg = keyPackage(sbn.getKey());
            if (keyPkg != null && !keyPkg.isEmpty()
                    && !keyPkg.equals(pkg)
                    && appLabel(keyPkg) != null) {
                displayPkg = keyPkg;
                log("HookPushDelegated pkg=" + pkg
                        + " displayPkg=" + displayPkg
                        + " key=" + sbn.getKey());
            }
        }
        Bitmap largeIcon = null;
        // v218: art status for the HookMusic log, so the Qishui /
        // Flyme Icon path can be diagnosed from the log instead of
        // guessed at (session art? largeIcon kind? unwrap ok?).
        boolean artSession = false;
        String artLargeIconKind = "null";
        boolean artIconOk = false;
        // v220: notification largeIcon FIRST. The session-first
        // order (v182) read stale art: at post time the session
        // metadata can still be the previous song, so the old
        // cover won and the notification's own (current) cover
        // was never read — "switched songs but still the
        // previous album" (user 2026-11-20). The notification
        // largeIcon is the current song's cover on every post
        // (all five apps, 154x154), so read it first; session
        // ALBUM_ART is only the fallback when the notification
        // carries no image. The v218 push still upgrades to
        // the bigger session art later.
        if (largeIcon == null) {
            try {
                if (extras != null) {
                    Object li = extras.getParcelable("android.largeIcon");
                    if (li instanceof Bitmap) {
                        artLargeIconKind = "Bitmap";
                        largeIcon = (Bitmap) li;
                    } else if (li instanceof android.graphics.drawable.Icon) {
                        artLargeIconKind = "Icon";
                        // v207 (universal): the largeIcon is an Icon,
                        // not a raw Bitmap, for every music app
                        // (Original/Flyme/Migu/NetEase/Qishui all
                        // post Icon typ=BITMAP 154x154). The system
                        // player unwraps it; so do we — this gives
                        // Flyme and Qishui album art, whose sessions
                        // carry no ALBUM_ART.
                        largeIcon = iconToBitmap(
                                (android.graphics.drawable.Icon) li);
                        artIconOk = largeIcon != null;
                    } else if (li != null) {
                        artLargeIconKind = "other";
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        // v220: session art is only the fallback now (see above).
        // v183: same guard as above — a session-read failure must
        // not drop the notification.
        if (largeIcon == null && isMusic) {
            try {
                largeIcon = readSessionAlbumArt(n);
                artSession = largeIcon != null;
            } catch (Throwable ignored) {
                largeIcon = null;
            }
        }
        // v203 (H1): log the resolved title/text for music, so a
        // "title did not refresh" report can be settled from the log.
        if (isMusic) {
            log("HookMusic pkg=" + pkg + " key=" + sbn.getKey()
                    + " title=" + title + " text=" + text
                    + " artSession=" + artSession
                    + " artLargeIcon=" + artLargeIconKind
                    + " artIconOk=" + artIconOk
                    + " art=" + (largeIcon != null));
        }
        NotifData data = new NotifData(sbn.getKey(), displayPkg, title, text,
                sbn.getPostTime(), null, largeIcon, isMusic, lyrics, isDownload);
        // v602: 完整正文单独存一份（见 NotifData.bigText
        // 注释）——上面的 text 链条只有 text 为空时才用
        // bigText，识别类功能会漏读全文。
        data.bigText = getText(extras, "android.bigText");
        // v800: 渠道 ID 随行（自家 AI 通知认亲用，见
        // BubbleWindow.isOwnAiNotice）。
        try {
            data.channelId = n.getChannelId();
        } catch (Throwable ignored) {
        }
        try {
            data.contentIntent = n.contentIntent;
        } catch (Throwable ignored) {
        }
        // v723: 原声 + 撤除标记（与 NS 广播路径同口径，供
        // OrigSound 回放）：声音从 notification.sound /
        // Ranking 解析。
        // v830: 补播只在原通知真被撤时发生（保留时系统
        // 自己会响，补播再叠一声 = 双响）。
        // v841: 撤除标记不再在这里自算第二份公式——
        // 输入现读镜像文件、公式走 KeepDecision，与 NS
        // 裁决（随 ACTION_NOTIFY 广播带出的权威
        // origCancelled）同代码同输入，两路构造上一致；
        // FeatureFlags 的 notif / keepOriginal 静态退出
        // 裁决。裁决打一行 KeepDecide（src=hook），与
        // NS 的 src=ns 行同 key 对照——下次再坏，一眼
        // 看出哪层读到了什么。
        try {
            android.net.Uri snd = OrigSound.resolveSound(rm,
                    sbn.getKey(), n);
            if (snd != null) {
                data.soundUri = snd.toString();
            }
            boolean masterLive = liveMasterOn();
            boolean koLive = liveKeepOriginal();
            boolean released = FeatureFlags.lightMode
                    && AppRules.modeFor(pkg) == 3;
            // v983: 锁屏保留同入公式（与 NS 裁决同
            // 输入，见 liveLockKeep）。
            boolean lkLive = liveLockKeep();
            data.origCancelled = KeepDecision.origCancelled(
                    masterLive, koLive, released,
                    isMusic, isDownload, lkLive);
            FileLog.i("KeepDecide src=hook key=" + sbn.getKey()
                    + " pkg=" + pkg
                    + " keep=" + (!data.origCancelled)
                    + " ko=" + koLive
                    + " rel=" + released
                    + " lk=" + lkLive
                    + " master=" + masterLive);
        } catch (Throwable ignored) {
        }
        // v564: 推送来源还原补强——v328 已用 key 第 2 段把
        // 真实包名还原进 data.pkg（常态）；若发帖包是推送
        // 服务、且 data.pkg 仍是推送服务本身（key 没带真实
        // 包），再扫 extras 找像包名的已安装应用，填
        // srcPkg/srcLabel 给轻气泡小签/面板展示用；扫不到
        // 就把 extras 的键名打进日志，供下一轮按真实形状补。
        if (isPushService(pkg) && pkg.equals(data.pkg)) {
            resolvePushSourceFallback(sbn, data);
        }
        // v988(P3): 双路收口——轻气泡下下载不从 hook
        // 这条路交付（与藏栏分支同口径）：本函数前面
        // 的判定/裁决/原声记账照常走完，只跳最后交付；
        // 下载卡只吃 NS 成品帧。NS 假死时卡晚到/不到
        // 的洞由 P4 韧性补，不靠双路重复劳动保底。
        if (!(FeatureFlags.lightMode && isDownload)) {
            BubbleWindow.getInstance().onNotification(data);
        }
        // v425 (diagnostic, user 2026-11-22 "查"): restore the v422
        // hook-side push cancel. Push-service notifications
        // (com.meizu.cloud posting for the real app) pop a bubble
        // but their system card stays — cancel it here, in the
        // same hook that popped the bubble. Music/downloads are
        // exempt (they keep their system card).
        if (isPushService(pkg) && !isMusic && !isDownload) {
            cancelViaSystemUI(sbn);
        }
    }

    // v422 (restored in v425): a push-service notification is
    // one whose posting package is com.meizu.cloud, or whose app
    // label is "推送服务".
    private boolean isPushService(String pkg) {
        if (pkg == null) {
            return false;
        }
        if ("com.meizu.cloud".equals(pkg)) {
            return true;
        }
        try {
            if (app != null) {
                android.content.pm.PackageManager pm =
                        app.getPackageManager();
                if (pm != null) {
                    android.content.pm.ApplicationInfo ai =
                            pm.getApplicationInfo(pkg, 0);
                    CharSequence label = pm.getApplicationLabel(ai);
                    if (label != null
                            && "推送服务".equals(label.toString())) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    // v564: 推送来源还原的兜底——扫通知 extras 里的字符串
    // 值，找第一个「像包名且是已安装应用」的值作真实来源
    // （展示用，填进 NotifData.srcPkg/srcLabel）。找到打
    // Light source 日志；找不到把 extras 键名打出来，供
    // 下一轮按真实形状补规则。
    private void resolvePushSourceFallback(
            StatusBarNotification sbn, NotifData data) {
        try {
            Bundle ex = sbn.getNotification() != null
                    ? sbn.getNotification().extras : null;
            if (ex == null) {
                return;
            }
            String found = null;
            StringBuilder keys = new StringBuilder();
            for (String k : ex.keySet()) {
                if (keys.length() > 0) {
                    keys.append(',');
                }
                keys.append(k);
                if (found != null) {
                    continue;
                }
                Object v = null;
                try {
                    v = ex.get(k);
                } catch (Throwable ignored) {
                }
                if (v instanceof String) {
                    String s = ((String) v).trim();
                    if (s.length() > 3 && s.indexOf('.') > 0
                            && s.indexOf(' ') < 0
                            && !s.equals(data.pkg)
                            && appLabel(s) != null) {
                        found = s;
                    }
                }
            }
            if (found != null) {
                data.srcPkg = found;
                data.srcLabel = appLabel(found);
                log("Light source pkg=" + data.pkg
                        + " real=" + found);
            } else {
                log("Light source unresolved pkg=" + data.pkg
                        + " extrasKeys=" + keys);
            }
        } catch (Throwable ignored) {
        }
    }

    // v422 (restored in v425, diagnostic): cancel the push
    // notification through the system's own INotificationManager,
    // from the SystemUI hook. The bubble is popped by this hook,
    // so the cancel happens in the same place. v425 change: the
    // catch logs the FULL cause chain — BubbleNotify_46 showed
    // v488 (user 2026-11-23 "到底怎么屏蔽"): cancel the push
    // notification through the module's own NotificationListenerService
    // instead of INotificationManager. The old path (v422/v425)
    // called cancelNotificationWithTag, which doesn't exist on this
    // Flyme version, then fell back to cancelAllNotifications — and
    // the system refused it: "Package com.meizu.cloud is not owned
    // by uid 10082" (cancelAllNotifications requires the caller to
    // own the package). The listener service can cancel ANY
    // notification by key (BIND_NOTIFICATION_LISTENER_SERVICE), so
    // send it the same ACTION_DISMISS broadcast BubbleWindow uses
    // when a card opens an app. No reflection, no ownership check.
    // v490: also send the POSTING package (com.meizu.cloud) — the
    // key only carries the ORIGINAL package (e.g. com.baidu.netdisk),
    // and the service needs both to try all three cancels (see
    // NotificationService.cancelByKey).
    // v492 (user 2026-11-23 "still didn't intercept", after v488 +
    // v490 both failed in the field): the listener-service cancels
    // never remove a delegated push — the system registers it under
    // the push service and the listener's cancelNotification can't
    // reach it (v488 single-key: CancelDiag stillActive=true;
    // v490 three-way: the shade still shows them). So first try the
    // FlymeIsland route, proven on this exact case: call
    // IStatusBarService.onNotificationClear(pkg, userId, key, 1, 0,
    // visibility) directly from SystemUI — the status bar's own
    // "user swiped the notification away" path, no ownership check.
    // The hook already runs inside SystemUI, so no broadcast is
    // needed. Only if the reflection throws do we fall back to the
    // old ACTION_DISMISS broadcast (listener three-way cancel).
    private void cancelViaSystemUI(
            android.service.notification.StatusBarNotification sbn) {
        if (sbn == null) {
            return;
        }
        String key;
        String postPkg;
        try {
            key = sbn.getKey();
            postPkg = sbn.getPackageName();
        } catch (Throwable t) {
            log("HookCancel threw: " + t);
            return;
        }
        if (key == null) {
            return;
        }
        log("HookCancel key=" + key + " postPkg=" + postPkg);
        try {
            if (clearViaStatusBar(key)) {
                log("HookCancel cleared via onNotificationClear key="
                        + key);
                return;
            }
        } catch (Throwable t) {
            log("HookCancel onNotificationClear threw: " + t);
        }
        try {
            android.content.Intent di = new android.content.Intent(
                    NotificationService.ACTION_DISMISS);
            di.putExtra("key", key);
            if (postPkg != null) {
                di.putExtra("postPkg", postPkg);
            }
            app.sendBroadcast(di);
            log("HookCancel sent dismiss key=" + key);
        } catch (Throwable t) {
            log("HookCancel threw: " + t);
        }
    }

    // v492: IStatusBarService.onNotificationClear, the FlymeIsland
    // route (decompiled from its CoolapkSystemClear). key format is
    // "userId|pkg|id|tag|uid" — the pkg in the key is the ORIGINAL
    // app (e.g. com.baidu.netdisk), which is what onNotificationClear
    // wants. Returns false on any failure so the caller falls back.
    private boolean clearViaStatusBar(String key) {
        try {
            String[] parts = key.split("\\|");
            if (parts.length < 2) {
                return false;
            }
            int userId = Integer.parseInt(parts[0]);
            String origPkg = parts[1];
            Object binder = Class.forName("android.os.ServiceManager")
                    .getMethod("getService", String.class)
                    .invoke(null, "statusbar");
            Class<?> stub = Class.forName(
                    "com.android.internal.statusbar"
                            + ".IStatusBarService$Stub");
            Class<?> svc = Class.forName(
                    "com.android.internal.statusbar.IStatusBarService");
            Object bar = stub.getMethod("asInterface",
                    android.os.IBinder.class).invoke(null, binder);
            Class<?> visCls = Class.forName(
                    "com.android.internal.statusbar"
                            + ".NotificationVisibility");
            Object vis = visCls.getMethod("obtain", String.class,
                    Integer.TYPE, Integer.TYPE, Boolean.TYPE)
                    .invoke(null, key, 0, 1, true);
            svc.getMethod("onNotificationClear", String.class,
                    Integer.TYPE, String.class, Integer.TYPE,
                    Integer.TYPE, visCls)
                    .invoke(bar, origPkg, userId, key, 1, 0, vis);
            return true;
        } catch (Throwable t) {
            log("HookCancel clearViaStatusBar threw: " + t);
            return false;
        }
    }

    // v219: unwrap a notification largeIcon Icon to the
    // bitmap it carries. The v207 reflection on the private
    // mBitmap field never yielded art on the device, and the
    // v210 ActivityThread reflection was unnecessary — the
    // hook already holds the application Context (app). Now
    // just Icon.loadDrawable(app), the supported path, exactly
    // how the system player and our own NotifDiag 1.6 read the
    // same Icon (Flyme/Qishui covers proved live 2026-11-20:
    // notification largeIcon 154x154, session art null). A
    // non-BitmapDrawable result is drawn onto a canvas instead
    // of being dropped, so any drawable yields art.
    private Bitmap iconToBitmap(android.graphics.drawable.Icon icon) {
        if (icon == null || app == null) {
            return null;
        }
        try {
            android.graphics.drawable.Drawable d =
                    icon.loadDrawable(app);
            if (d == null) {
                return null;
            }
            if (d instanceof android.graphics.drawable.BitmapDrawable) {
                return ((android.graphics.drawable.BitmapDrawable) d)
                        .getBitmap();
            }
            int w = d.getIntrinsicWidth();
            int h = d.getIntrinsicHeight();
            if (w <= 0 || h <= 0) {
                w = 154;
                h = 154;
            }
            android.graphics.Bitmap bm = android.graphics.Bitmap
                    .createBitmap(w, h,
                            android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c =
                    new android.graphics.Canvas(bm);
            d.setBounds(0, 0, w, h);
            d.draw(c);
            return bm;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private String appLabel(String p) {
        if (p == null || app == null) {
            return null;
        }
        try {
            CharSequence l = app.getPackageManager().getApplicationLabel(
                    app.getPackageManager().getApplicationInfo(p, 0));
            return l != null ? l.toString() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** v328: the owning app package from a notification key.
     * Key format: "0|com.hpbr.bosszhipin|-1439767870|null|10105"
     * — the 2nd field is the app the notification is for, which
     * differs from the posting package when a push service posts
     * on the app's behalf. Null when the key has no such field. */
    private static String keyPackage(String key) {
        if (key == null) {
            return null;
        }
        String[] parts = key.split("\\|");
        return parts.length >= 2 ? parts[1] : null;
    }

    // --- MediaSession metadata (v182, Flyme Island style) ---
    // Read the song/artist from the notification's MediaSession
    // instead of the notification's title/text. Returns
    // [title, artist] or null when there is no usable session.

    /** v189 (1.0.5): the session DISPLAY_SUBTITLE often holds
     * "Song - Artist". Returns the artist half, or null. */
    private String readSessionSubtitleArtist(Notification n) {
        if (n == null || app == null) {
            return null;
        }
        try {
            Bundle ex = n.extras;
            if (ex == null) {
                return null;
            }
            Object tokenObj = ex.getParcelable(
                    Notification.EXTRA_MEDIA_SESSION);
            if (!(tokenObj
                    instanceof android.media.session.MediaSession.Token)) {
                return null;
            }
            android.media.session.MediaSession.Token token =
                    (android.media.session.MediaSession.Token) tokenObj;
            android.media.session.MediaController controller =
                    new android.media.session.MediaController(app, token);
            android.media.MediaMetadata metadata =
                    controller.getMetadata();
            if (metadata == null) {
                return null;
            }
            String subtitle = metadata.getString(
                    android.media.MediaMetadata
                            .METADATA_KEY_DISPLAY_SUBTITLE);
            if (subtitle == null || subtitle.isEmpty()) {
                return null;
            }
            // v206: a "song–artist" subtitle (Flyme) has the artist
            // in the second half; a plain subtitle (e.g. "刘嘉亮")
            // is the artist itself. Previously this returned
            // parsed[0] (the song) or null (plain artist).
            String[] parsed = parseArtistSong(subtitle);
            if (parsed == null) {
                return subtitle;
            }
            return parsed[1];
        } catch (Throwable ignored) {
            return null;
        }
    }

    // v203 (1.0.5): a title that starts with one of these prefixes
    // is a credits/lyric line, never a song name.
    private static boolean isCreditOrLyricTitle(String s) {
        if (s == null) {
            return false;
        }
        String t = s.trim();
        String[] prefixes = {"\u8bcd\uff1a", "\u66f2\uff1a", "\u8bcd:", "\u66f2:",
                "\u4f5c\u8bcd", "\u4f5c\u66f2", "\u7f16\u66f2", "\u6f14\u5531",
                "\u539f\u5531", "\u8bcd\u66f2", "\u4f5c\u8bcd\uff1a",
                "\u4f5c\u66f2\uff1a", "\u7f16\u66f2\uff1a", "\u6f14\u5531\uff1a",
                "\u539f\u5531\uff1a"};
        for (String p : prefixes) {
            if (t.startsWith(p)) {
                return true;
            }
        }
        return false;
    }

    // v203 (1.0.5): session [durationMs, positionMs] for the sticky
    // check. Position is corrected by elapsedRealtime like 1.0.5.
    // Returns null when there is no usable session (e.g. QQ Flyme
    // has no MediaSession token) - then no sticky applies.
    private long[] readSessionDurationPosition(Notification n) {
        if (n == null || app == null) {
            return null;
        }
        try {
            Bundle ex = n.extras;
            if (ex == null) {
                return null;
            }
            Object tokenObj = ex.getParcelable(
                    Notification.EXTRA_MEDIA_SESSION);
            if (!(tokenObj
                    instanceof android.media.session.MediaSession.Token)) {
                return null;
            }
            android.media.session.MediaSession.Token token =
                    (android.media.session.MediaSession.Token) tokenObj;
            android.media.session.MediaController controller =
                    new android.media.session.MediaController(app, token);
            long dur = -1;
            try {
                android.media.MediaMetadata metadata =
                        controller.getMetadata();
                if (metadata != null) {
                    dur = metadata.getLong(
                            android.media.MediaMetadata.METADATA_KEY_DURATION);
                }
            } catch (Throwable ignored) {
            }
            long pos = -1;
            try {
                android.media.session.PlaybackState state =
                        controller.getPlaybackState();
                if (state != null) {
                    pos = state.getPosition();
                    if (pos >= 0) {
                        long last = state.getLastPositionUpdateTime();
                        if (last > 0) {
                            pos += android.os.SystemClock.elapsedRealtime() - last;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            return new long[]{dur, pos};
        } catch (Throwable ignored) {
            return null;
        }
    }

    private String[] readSessionMetadata(Notification n) {
        if (n == null || app == null) {
            return null;
        }
        try {
            Bundle ex = n.extras;
            if (ex == null) {
                return null;
            }
            Object tokenObj = ex.getParcelable(
                    Notification.EXTRA_MEDIA_SESSION);
            if (!(tokenObj
                    instanceof android.media.session.MediaSession.Token)) {
                return null;
            }
            android.media.session.MediaSession.Token token =
                    (android.media.session.MediaSession.Token) tokenObj;
            android.media.session.MediaController controller =
                    new android.media.session.MediaController(app, token);
            android.media.MediaMetadata metadata =
                    controller.getMetadata();
            if (metadata == null) {
                return null;
            }
            String song = metadata.getString(
                    android.media.MediaMetadata.METADATA_KEY_TITLE);
            String artist = metadata.getString(
                    android.media.MediaMetadata.METADATA_KEY_ARTIST);
            if (artist == null || artist.isEmpty()) {
                artist = metadata.getString(
                        android.media.MediaMetadata
                                .METADATA_KEY_ALBUM_ARTIST);
            }
            if ((song == null || song.isEmpty())
                    && (artist == null || artist.isEmpty())) {
                return null;
            }
            return new String[]{song, artist};
        } catch (Throwable ignored) {
            return null;
        }
    }

    private android.graphics.Bitmap readSessionAlbumArt(
            Notification n) {
        if (n == null || app == null) {
            return null;
        }
        try {
            Bundle ex = n.extras;
            if (ex == null) {
                return null;
            }
            Object tokenObj = ex.getParcelable(
                    Notification.EXTRA_MEDIA_SESSION);
            if (!(tokenObj
                    instanceof android.media.session.MediaSession.Token)) {
                return null;
            }
            android.media.session.MediaSession.Token token =
                    (android.media.session.MediaSession.Token) tokenObj;
            android.media.session.MediaController controller =
                    new android.media.session.MediaController(app, token);
            android.media.MediaMetadata metadata =
                    controller.getMetadata();
            if (metadata == null) {
                return null;
            }
            return metadata.getBitmap(
                    android.media.MediaMetadata.METADATA_KEY_ALBUM_ART);
        } catch (Throwable ignored) {
            return null;
        }
    }

    // --- detection (ported from NotificationService, SystemUI side) ---

    // v231: QQ Music song-recognition ("\u542c\u6b4c\u8bc6\u66f2") posts an ongoing
    // foreground-service notification ("\u53ef\u8bc6\u522b\u5176\u5b83APP\u91cc\u64ad\u653e\u7684\u6b4c\u66f2")
    // from a known music package, so isKnownMusicApp misclassified
    // it as music. It is listening, not playing -- no MediaSession,
    // no MediaStyle. A title/text containing \u542c\u6b4c\u8bc6\u66f2 or \u53ef\u8bc6\u522b
    // is never music.
    private static boolean isSongRecognition(Notification n) {
        if (n == null || n.extras == null) {
            return false;
        }
        CharSequence t = n.extras.getCharSequence(Notification.EXTRA_TITLE);
        if (t != null) {
            String s = t.toString();
            if (s.contains("\u542c\u6b4c\u8bc6\u66f2") || s.contains("\u53ef\u8bc6\u522b")) {
                return true;
            }
        }
        CharSequence x = n.extras.getCharSequence(Notification.EXTRA_TEXT);
        if (x != null) {
            String s = x.toString();
            if (s.contains("\u542c\u6b4c\u8bc6\u66f2") || s.contains("\u53ef\u8bc6\u522b")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isMusic(StatusBarNotification sbn, Notification n) {
        if (n == null) {
            return false;
        }
        if (isSongRecognition(n)) {
            return false;
        }
        boolean music;
        if (Notification.CATEGORY_TRANSPORT.equals(n.category)) {
            music = true;
        } else {
            Bundle ex = n.extras;
            boolean hasSession = false;
            if (ex != null) {
                try {
                    hasSession = ex.getParcelable(Notification.EXTRA_MEDIA_SESSION) != null;
                } catch (Throwable ignored) {
                }
            }
            music = hasSession
                    || isKnownMusicApp(sbn != null ? sbn.getPackageName() : null, n);
        }
        // v532: 视频App开关（FeatureFlags.musicVideo，默认开 =
        // 现状）。判别口径：上面的音乐信号（TRANSPORT 类别 /
        // MediaSession token）是媒体播放的通用信号，不分音频
        // 视频，链路里没有"这是视频"的现成类型信号，所以用
        // 下面的内置视频 App 包名集合判别来源。开关关时，视频
        // App 的播放不算音乐——它就按普通通知走后面的流程
        // （ongoing 该拦还拦，与任何普通通知同等待遇，不误伤
        // 通知本身）；正经音乐 App 不在集合里，不受影响。
        if (music && !FeatureFlags.musicVideo
                && isVideoApp(sbn != null ? sbn.getPackageName() : null)) {
            return false;
        }
        return music;
    }

    // v532: 内置视频 App 包名集合（主流长视频/短视频平台）。
    // 与 NotificationService.isVideoApp 保持一致，改一处改两处。
    private static final java.util.Set<String> VIDEO_APP_PACKAGES =
            new java.util.HashSet<>(java.util.Arrays.asList(
                    "tv.danmaku.bili",            // 哔哩哔哩
                    "com.bilibili.app.in",        // 哔哩哔哩国际版
                    "tv.danmaku.bilibilihd",      // 哔哩哔哩 HD
                    "com.ss.android.ugc.aweme",   // 抖音
                    "com.ss.android.ugc.aweme.lite", // 抖音极速版
                    "com.smile.gifmaker",         // 快手
                    "com.kuaishou.nebula",        // 快手极速版
                    "com.tencent.qqlive",         // 腾讯视频
                    "com.qiyi.video",             // 爱奇艺
                    "com.youku.phone",            // 优酷
                    "com.ss.android.article.video", // 西瓜视频
                    "com.hunantv.imgo.activity",  // 芒果TV
                    "com.google.android.youtube", // YouTube
                    "com.netflix.mediaclient",    // Netflix
                    "com.sohu.sohuvideo",         // 搜狐视频
                    "com.letv.android.client",    // 乐视视频
                    "com.baidu.video",            // 百度视频
                    "com.baidu.haokan"            // 好看视频
            ));

    private static boolean isVideoApp(String pkg) {
        return pkg != null && VIDEO_APP_PACKAGES.contains(pkg);
    }

    // v186: the ongoing requirement is dropped for the hook path.
    // com.meizu.media.music (Flyme QQ Music) posts a player
    // notification that was not recognised as ongoing, so
    // isKnownMusicApp returned false, isMusic was false, and the
    // ongoing filter dropped it — it never popped. A known music
    // app's notification is music regardless of the ongoing flag;
    // the ongoing filter must never block it.
    private static boolean isKnownMusicApp(String pkg, Notification n) {
        if (pkg == null || n == null) {
            return false;
        }
        return "com.tencent.qqmusic".equals(pkg)
                || "com.netease.cloudmusic".equals(pkg)
                || "com.kugou.android".equals(pkg)
                || "cn.kuwo.player".equals(pkg)
                || "cmccwm.mobilemusic".equals(pkg)
                || "com.ximalaya.ting.android".equals(pkg)
                || "com.luna.music".equals(pkg)
                || "com.meizu.media.music".equals(pkg)
                || pkg.contains("qqmusic")
                || pkg.contains("kugou")
                || pkg.contains("kuwo");
    }

    // Call check (subset of NotificationService.isCallNotification):
    // enough to recognise a call so the hook skips it. The full
    // call state machine stays in NotificationService.
    /** v522: Meituan's Flyme live-activity notification — the
     * system's own live window renders from it, so the module
     * leaves it completely alone (no lock-screen SECRET rewrite,
     * no capsule conversion). */
    private static boolean isMeituanLiveSbn(StatusBarNotification sbn) {
        try {
            if (sbn == null || sbn.getNotification() == null
                    || sbn.getNotification().extras == null) {
                return false;
            }
            android.os.Bundle e = sbn.getNotification().extras;
            boolean live = e.getBoolean("is_live", false)
                    || e.getBundle("notification.live.capsule") != null;
            if (!live) {
                return false;
            }
            String delegated = e.getString(
                    "notification.live.app.pkg.delegated");
            return "com.sankuai.meituan".equals(delegated)
                    || "com.sankuai.meituan".equals(sbn.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isCall(StatusBarNotification sbn, Notification n) {
        if (n == null) {
            return false;
        }
        if (sbn != null && "com.android.incallui".equals(sbn.getPackageName())) {
            return true;
        }
        if ("call".equals(n.category)) {
            return true;
        }
        if (n.fullScreenIntent != null && sbn != null) {
            String pkg = sbn.getPackageName();
            if (pkg != null) {
                String lower = pkg.toLowerCase();
                if (lower.contains("dialer") || lower.contains("phone")
                        || lower.contains("telecom") || lower.contains("incallui")
                        || lower.contains("call")) {
                    return true;
                }
            }
        }
        return false;
    }

    // v587: intercept 阶段的下载判定——与 onPosted 里的
    // 识别同口径（有进度条 + 下载信号），供轻气泡藏通知
    // 栏用。getText 在本类已有同名工具。
    // v988(P3): 藏栏日志按 key 每分钟聚合一行——旧版
    // 每帧一行（一晚 243–323 行，sky22333 一家占大
    // 半）。窗口内同 key 只累计被压住的帧数，下个窗口
    // 的首行带 suppressed=N 带出；表超 64 条顺手清
    // 掉过期窗口，防长跑膨胀。
    private static final java.util.Map<String, long[]> dlHideLog =
            new java.util.HashMap<String, long[]>();

    private void logDownloadHidden(StatusBarNotification sbn) {
        try {
            String key = sbn.getKey();
            long now = System.currentTimeMillis();
            synchronized (dlHideLog) {
                if (dlHideLog.size() > 64) {
                    java.util.Iterator<java.util.Map.Entry<String, long[]>>
                            it = dlHideLog.entrySet().iterator();
                    while (it.hasNext()) {
                        if (now - it.next().getValue()[0] >= 60000L) {
                            it.remove();
                        }
                    }
                }
                long[] st = dlHideLog.get(key);
                if (st == null || now - st[0] >= 60000L) {
                    long suppressed = st == null ? 0 : st[1];
                    dlHideLog.put(key, new long[]{now, 0});
                    log("Light download hidden from collection pkg="
                            + sbn.getPackageName()
                            + (suppressed > 0
                                    ? " suppressed=" + suppressed
                                    : ""));
                    return;
                }
                st[1]++;
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isDownloadNotif(
            StatusBarNotification sbn, Notification n) {
        try {
            if (isMusic(sbn, n)) {
                return false;
            }
            Bundle extras = n.extras;
            int progressMax = extras != null
                    ? extras.getInt("android.progressMax", 0) : 0;
            int progress = extras != null
                    ? extras.getInt("android.progress", 0) : 0;
            String dlTitle = getText(extras, "android.title");
            String dlText = getText(extras, "android.text");
            // v986(P1): 大小对走 DownloadParse 唯一实现。
            int pairPct = DownloadParse.sizePairPct(dlTitle);
            if (pairPct < 0) {
                pairPct = DownloadParse.sizePairPct(dlText);
            }
            boolean hasProgress = progressMax > 0
                    || (extras != null && extras.getBoolean(
                            "android.progressIndeterminate",
                            false))
                    // v613: 夸克式——标题大小对也算进度，
                    // 否则轻气泡藏通知栏这步够不着它。
                    || pairPct >= 0;
            if (!hasProgress) {
                return false;
            }
            String channelId = null;
            try {
                channelId = n.getChannelId();
            } catch (Throwable ignored) {
            }
            // v986(P1): 判定走 DownloadSignal 唯一函
            // 数（与 onPosted / NS 同口径）。
            int structuredLevel = 0;
            if (progressMax > 0 || "progress".equals(n.category)) {
                structuredLevel = 2;
            } else if (extras != null && extras.getBoolean(
                    "android.progressIndeterminate", false)) {
                structuredLevel = 1;
            }
            int fusedPct = pairPct;
            if (progressMax > 0) {
                fusedPct = (progress * 100) / progressMax;
                if (fusedPct > 100) {
                    fusedPct = 100;
                }
            }
            DownloadParse.TextFrame dlFrame = DownloadParse.textFrame(
                    sbn.getKey(), dlTitle, dlText, null, null);
            return DownloadSignal.judge(sbn.getPackageName(),
                    channelId, dlTitle, dlText, structuredLevel,
                    false, fusedPct, dlFrame.textPct,
                    dlFrame.textHits) != DownloadSignal.NO;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** v184: a status message is never a song/artist. QQ Music
     * Flyme's EXTRA_TEXT is "当前列表为空，点击选择歌曲播放" — it
     * must not be used as the song, the artist, or a lyric, or the
     * capsule/card show it and a song change (same status text)
     * is deduped away as a duplicate. */
    private static boolean isStatusMessage(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        return s.contains("列表为空") || s.contains("点击选择")
                || s.contains("点击播放") || s.contains("暂无")
                || s.contains("未播放") || s.contains("没有正在播放");
    }

    /** v186: the artist often lives in android.subText while the
     * song is in bigText/ticker. Returns it when it is a real name,
     * else "" (never a status message). */
    private static String subTextArtist(Bundle extras) {
        String sub = getText(extras, "android.subText");
        if (sub == null || sub.isEmpty() || isStatusMessage(sub)) {
            return "";
        }
        return sub;
    }

    // v206: Flyme (com.meizu.media.music) song/artist. Its title
    // is the current line (lyric/credits), never the song, and its
    // text / session ARTIST are "song-artist" (song FIRST) — the
    // reverse of the "artist-song" other apps use. Sources, in
    // order: DISPLAY_SUBTITLE "song–artist" (en dash) or a plain
    // artist name; session ARTIST "song-artist"; notification text
    // ("artist - song" or "song-artist - song"). The session ALBUM
    // is NEVER used for the song name (v214, user 2026-11-20
    // "有些歌他读的是专辑名"): for some songs ALBUM holds the real
    // album title, not the song. Returns [song, artist] (either may
    // be null) or null when nothing usable is found.
    private String[] resolveFlymeSongArtist(Notification n,
            Bundle extras, String text) {
        String song = null;
        String artist = null;
        String subtitle = readSessionSubtitle(n);
        if (subtitle != null && !subtitle.isEmpty()
                && !isStatusMessage(subtitle)
                && !isCreditOrLyricTitle(subtitle)) {
            String[] p = parseArtistSong(subtitle);
            if (p != null) {
                song = p[0];
                artist = p[1];
            } else {
                artist = subtitle;
            }
        }
        // v211 (user 2026-11-20 "artist"): Flyme's session ARTIST
        // is "song-artist" (song FIRST) and it carries the new song
        // at song-change time, while the ALBUM can still hold the
        // previous song. Parse ARTIST before ALBUM so the song name
        // comes from the artist field, not the stale album.
        if (song == null) {
            String[] meta = readSessionMetadata(n);
            String metaArtist = (meta != null) ? meta[1] : null;
            if (metaArtist != null && !metaArtist.isEmpty()
                    && !isStatusMessage(metaArtist)
                    && !isCreditOrLyricTitle(metaArtist)) {
                String[] p = parseArtistSong(metaArtist);
                if (p != null) {
                    song = p[0];
                    if (artist == null) {
                        artist = p[1];
                    }
                }
            }
        }
        // v214: the notification text is the fallback when the
        // session ARTIST is only an artist name. The text is
        // "artist - song" (artist first) or "song-artist - song";
        // when we already know the artist, the song is the part
        // after the artist. Otherwise fall back to song-first
        // parsing.
        if (song == null) {
            String src = text;
            if (src != null && !src.isEmpty() && !isStatusMessage(src)) {
                if (artist != null && !artist.isEmpty()) {
                    int idx = src.indexOf(artist);
                    if (idx >= 0) {
                        String rest = src.substring(
                                idx + artist.length());
                        rest = rest.trim();
                        int i = 0;
                        while (i < rest.length()) {
                            char c = rest.charAt(i);
                            if (c == ' ' || c == '-'
                                    || c == 0x2013 || c == 0x2014) {
                                i++;
                            } else {
                                break;
                            }
                        }
                        rest = rest.substring(i).trim();
                        int dash = rest.indexOf(" - ");
                        if (dash > 0) {
                            rest = rest.substring(0, dash).trim();
                        }
                        if (!rest.isEmpty()
                                && !isCreditOrLyricTitle(rest)
                                && !rest.equals(artist)) {
                            song = rest;
                        }
                    }
                }
                if (song == null) {
                    String[] p = parseArtistSong(src);
                if (p != null) {
                    song = p[0];
                    if (artist == null) {
                        String after = p[1];
                        int sep = after.indexOf(" - ");
                        artist = (sep > 0)
                                ? after.substring(0, sep).trim()
                                : after.trim();
                    }
                }
                }
            }
        }
        if ((song == null || song.isEmpty())
                && (artist == null || artist.isEmpty())) {
            return null;
        }
        return new String[]{song, artist};
    }

    // v206: the session DISPLAY_SUBTITLE as a plain string, or
    // null when there is no session / no subtitle.
    private String readSessionSubtitle(Notification n) {
        if (n == null || app == null) {
            return null;
        }
        try {
            Bundle ex = n.extras;
            if (ex == null) {
                return null;
            }
            Object tokenObj = ex.getParcelable(
                    Notification.EXTRA_MEDIA_SESSION);
            if (!(tokenObj
                    instanceof android.media.session.MediaSession.Token)) {
                return null;
            }
            android.media.session.MediaSession.Token token =
                    (android.media.session.MediaSession.Token) tokenObj;
            android.media.session.MediaController controller =
                    new android.media.session.MediaController(app, token);
            android.media.MediaMetadata metadata =
                    controller.getMetadata();
            if (metadata == null) {
                return null;
            }
            return metadata.getString(
                    android.media.MediaMetadata
                            .METADATA_KEY_DISPLAY_SUBTITLE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** v184: robust song/artist extraction for a music notification
     * whose title is the app name. Tries, in order: the
     * "Artist - Song" dash format in ticker / bigText / text;
     * bigText split into lines (first line song, second artist);
     * textLines the same way. Returns [artist, song] or null. */
    private static String[] parseMusicSongArtist(Notification n,
            Bundle extras, String text) {
        // v203 (1.0.5): ticker is NOT a title source - it is stale
        // on updates (music apps refresh bigText/text, not ticker),
        // so it is removed from the title candidates. It stays a
        // lyric candidate elsewhere.
        String[] candidates = new String[]{
                getText(extras, "android.bigText"),
                text,
        };
        for (String c : candidates) {
            if (c == null || c.isEmpty() || isStatusMessage(c)) {
                continue;
            }
            String[] parsed = parseArtistSong(c);
            if (parsed != null) {
                return parsed;
            }
            // Multi-line bigText: first non-empty line is the song,
            // second is the artist.
            String[] lines = c.split("\n");
            String first = null;
            String second = null;
            for (String ln : lines) {
                if (ln == null) {
                    continue;
                }
                String t = ln.trim();
                if (t.isEmpty() || isStatusMessage(t)) {
                    continue;
                }
                if (first == null) {
                    first = t;
                } else if (second == null) {
                    second = t;
                    break;
                }
            }
            if (first != null && second != null) {
                return new String[]{second, first};
            }
            if (first != null) {
                return new String[]{subTextArtist(extras), first};
            }
        }
        // textLines array, same line logic.
        try {
            if (extras != null) {
                CharSequence[] lines =
                        extras.getCharSequenceArray("android.textLines");
                if (lines != null) {
                    String first = null;
                    String second = null;
                    for (CharSequence ln : lines) {
                        if (ln == null) {
                            continue;
                        }
                        String t = ln.toString().trim();
                        if (t.isEmpty() || isStatusMessage(t)) {
                            continue;
                        }
                        if (first == null) {
                            first = t;
                        } else if (second == null) {
                            second = t;
                            break;
                        }
                    }
                    if (first != null && second != null) {
                        return new String[]{second, first};
                    }
                    if (first != null) {
                        return new String[]{subTextArtist(extras), first};
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String[] parseArtistSong(String s) {
        if (s == null || s.isEmpty()) {
            return null;
        }
        int dash = s.indexOf('\u2013');
        if (dash < 0) {
            dash = s.indexOf('-');
        }
        if (dash < 0) {
            // Migu sends "Artist · Album" (U+00B7 middle dot) —
            // the second part is the ALBUM name, not the song.
            // Split on it so the artist comes out clean.
            dash = s.indexOf('\u00b7');
        }
        if (dash <= 0 || dash >= s.length() - 1) {
            return null;
        }
        String a = s.substring(0, dash).trim();
        String b = s.substring(dash + 1).trim();
        if (a.isEmpty() || b.isEmpty()) {
            return null;
        }
        return new String[]{a, b};
    }

    private static String getText(Bundle bundle, String str) {
        if (bundle == null) {
            return null;
        }
        try {
            CharSequence cs = bundle.getCharSequence(str);
            return cs != null ? cs.toString() : null;
        } catch (Throwable th) {
            return null;
        }
    }

    private static String getLastTextLine(Bundle bundle) {
        if (bundle == null) {
            return null;
        }
        try {
            CharSequence[] lines = bundle.getCharSequenceArray("android.textLines");
            if (lines != null) {
                for (int i = lines.length - 1; i >= 0; i--) {
                    if (lines[i] != null && !lines[i].toString().trim().isEmpty()) {
                        return lines[i].toString();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String getLatestMessageText(Bundle bundle) {
        if (bundle == null) {
            return null;
        }
        try {
            android.os.Parcelable[] messages =
                    bundle.getParcelableArray("android.messages");
            if (messages != null) {
                for (int i = messages.length - 1; i >= 0; i--) {
                    Object msg = messages[i];
                    if (msg == null) {
                        continue;
                    }
                    if ("android.app.Notification$MessagingStyle$Message"
                            .equals(msg.getClass().getName())) {
                        try {
                            java.lang.reflect.Method getText =
                                    msg.getClass().getMethod("getText");
                            Object t = getText.invoke(msg);
                            if (t instanceof CharSequence
                                    && !t.toString().trim().isEmpty()) {
                                return t.toString();
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private void log(String msg) {
        // v187: FileLog (file + logcat). The hook is the pop path
        // since v177 but only wrote to logcat, so the exportable
        // log file never got a single hook line — the user had no
        // log at all to send when a notification did not pop.
        try {
            FileLog.i(msg);
        } catch (Throwable ignored) {
        }
    }
}
