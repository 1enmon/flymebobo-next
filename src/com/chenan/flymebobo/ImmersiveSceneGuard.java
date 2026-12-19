package com.chenan.flymebobo;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Handler;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 场景识别：横屏打游戏 / 横屏看视频时，不显示气泡通知。
 *
 * 判定规则 (v1, 三个条件同时满足):
 *   1. 当前是横屏 (Configuration.ORIENTATION_LANDSCAPE)
 *   2. 前台不是桌面 / 不是 SystemUI / 不是模块自己
 *   3. 前台应用是游戏 (ApplicationInfo.CATEGORY_GAME, API 26+),
 *      或是已知视频应用, 或前台 Activity 名字带 Player/Video/Cinema 等特征
 *
 * 为什么不只看横屏: 横屏刷微博、横屏看文档也会横屏, 只看方向会误伤。
 * 为什么不只维护名单: 游戏靠系统 category 判断, 不用逐个加包名;
 *                  视频应用长尾太多, 名单 + Activity 特征兜底。
 *
 * 使用方式见 INTEGRATION.md: 在 BubbleWindow 里持有一个本类实例,
 * onNotification 入口问一次 isSuppressed(), 再靠 Listener 处理
 * "进入场景收起已有气泡 / 退出场景恢复并补弹"。
 *
 * 本类只做识别, 不直接操作气泡 View, 方便单独调试:
 * 把 DEBUG_LOG 打开后, 每次场景变化都会写 FileLog。
 *
 * v1191 判定加强三刀 (口径见《场景判定加强方案》):
 *   A1 取顶改看「最顶层全屏任务」——小窗 (freeform) /
 *      画中画 (pinned) 任务看透, 扫不到全屏任务时维持
 *      上一结论、不进不出 (游戏中小窗回消息不再倒排队);
 *   A2 系统 Activity 浮层 (权限授予 / 来电界面) 压顶时
 *      冻结判定——不进场也不退场, 浮层消失后恢复;
 *   B1 横屏门只留给视频支: 游戏支不看方向 (竖屏游戏
 *      进场), 视频支横屏要求原样保留 (竖屏刷短视频
 *      永不进场)。上方 v1 规则第 1 条自此只管视频支,
 *      游戏支以 detectKind() 为准。
 */
public class ImmersiveSceneGuard {

    public interface Listener {
        /** @param immersive true = 进入游戏/视频场景, 气泡应隐藏; false = 退出, 应恢复 */
        void onSceneChanged(boolean immersive);

        /** v557: 顶层切到桌面 / 最近任务（概览）时回调。
         * 全屏浮层（长按菜单、瞄一眼/收纳面板）在概览里会
         * 吃掉任务卡片的左右滑，一进壳界面就先把它们收掉。 */
        void onShellTopShown(String pkg, String cls);

        /** v1100: overview（最近任务）场景进出——本守卫
         * 持有状态（进入/退出成对、只在翻转时回调）。
         * 进出信号三路：启动器探针/OverviewProxy 的显
         * 隐边（noteOverviewEdge）、本守卫 800ms 轮询的
         * 顶层对账（reconcileOverview）、息屏
         * （noteScreenOff）。消费方（BubbleWindow）据
         * 此藏/恢复呼吸灯，不再自维护让位标记。
         * v1101: 退出侧再加一路探针状态直读（noteOver-
         * viewState，见该方法注释）；退出走哪条腿由
         * overviewExitVia() 在回调前置好，消费方打锚
         * 时带上 via= 对账。
         * v1102: 再加一路启动器状态机边（noteOverview-
         * SmEdge）——状态机切换是确切事件，出场零防
         * 抖即退、优先级高于其余各腿；其余腿原样兜
         * 底（状态机钩全落空时行为与 v1101 一致）。 */
        void onOverviewSceneChanged(boolean inOverview);
    }

    private static final boolean DEBUG_LOG = true;
    private static final long POLL_MS = 800L;

    /** 已知视频应用包名 (兜底名单, 可自行增删)。短视频竖屏播放不在本场景范围内。 */
    private static final Set<String> VIDEO_PACKAGES = new HashSet<>(Arrays.asList(
            "tv.danmaku.bili",              // 哔哩哔哩
            "com.bilibili.app.in",          // 哔哩哔哩国际版
            "com.qiyi.video",               // 爱奇艺
            "com.tencent.qqlive",           // 腾讯视频
            "com.youku.phone",              // 优酷
            "com.google.android.youtube",   // YouTube
            "tv.danmaku.bilibilihd",        // 哔哩哔哩 HD
            "com.netflix.mediaclient",      // Netflix
            "com.letv.android.client",      // 乐视视频
            "com.sohu.sohuvideo",           // 搜狐视频
            "com.baidu.video"               // 百度视频
    ));

    /** v510: known game packages — the fallback for games that
     * declare no appCategory and whose top Activity carries no
     * engine keyword. 金铲铲之战 (com.tencent.jkchess) is the
     * proven case (user 2026-11-24): landscape, foreground for
     * long stretches, yet detect() never fired — no category,
     * no engine hint in its Activity names. */
    // v511: 与线上 games.txt 同步的内置名单 (断网兜底;
    // 线上名单由 GamePackages 叠加, 以线上为准持续扩充)。
    private static final Set<String> GAME_PACKAGES = new HashSet<>(Arrays.asList(
            // 腾讯
            "com.tencent.tmgp.sgame",       // 王者荣耀
            "com.tencent.tmgp.pubgmhd",     // 和平精英
            "com.tencent.jkchess",          // 金铲铲之战
            "com.tencent.lolm",             // 英雄联盟手游
            "com.tencent.tmgp.cf",          // 穿越火线手游
            "com.tencent.tmgp.cod",         // 使命召唤手游
            "com.tencent.tmgp.dfm",         // 三角洲行动
            "com.tencent.tmgp.codev",       // 无畏契约: 源能行动
            "com.tencent.mf.uam",           // 暗区突围
            "com.tencent.tmgp.dnf",         // 地下城与勇士: 起源
            "com.tencent.KiHan",            // 火影忍者
            "com.tencent.tmgp.speedmobile", // QQ飞车
            "com.tencent.tmgp.wuxia",       // 天涯明月刀
            "com.tencent.letsgo",           // 元梦之星
            "com.tencent.toaa",             // 黎明觉醒: 生机
            "com.tencent.tmgp.dragonraja",  // 龙族幻想
            "com.tencent.tmgp.hotta",       // 幻塔 (应用宝渠道)
            // 网易
            "com.netease.onmyoji",          // 阴阳师
            "com.netease.dwrg",             // 第五人格
            "com.netease.nshm",             // 逆水寒
            "com.netease.wyclx",            // 一梦江湖
            "com.netease.my",               // 梦幻西游
            "com.netease.party",            // 蛋仔派对
            "com.netease.sky",              // 光·遇
            "com.bilibili.sky",             // 光·遇 (B站版)
            "com.netease.moba",             // 决战! 平安京
            "com.netease.hyxd",             // 荒野行动
            "com.netease.mrzh",             // 明日之后
            "com.netease.pes",              // 实况足球
            "com.netease.harrypotter",      // 哈利波特: 魔法觉醒
            "com.netease.aceracer",         // 王牌竞速
            "com.netease.race",             // 巅峰极速
            "com.netease.x19",              // 我的世界
            // 米哈游
            "com.miHoYo.Yuanshen",          // 原神
            "com.miHoYo.bh3",               // 崩坏3
            "com.miHoYo.hkrpg",             // 崩坏: 星穹铁道
            "com.miHoYo.Nap",               // 绝区零
            // 其他国内
            "com.kurogame.haru.hero",       // 战双帕弥什
            "com.kurogame.wutheringwaves",  // 鸣潮
            "com.hypergryph.arknights",     // 明日方舟
            "com.bilibili.azurlane",        // 碧蓝航线
            "com.bilibili.fatego",          // 命运-冠位指定
            "com.bilibili.deadcells.mobile",// 重生细胞
            "com.shenlan.m.reverse1999",    // 重返未来: 1999
            "com.pwrd.hotta.laohu",         // 幻塔 (官服)
            "com.aligames.sgzzlb",          // 三国志·战略版
            "com.aligames.sgzzlb.aligames", // 三国志·战略版 (渠道)
            "com.sofunny.chicken",          // 香肠派对
            "com.sofunny.chickendinnerfirst", // 香肠派对 (先行服)
            "com.minitech.miniworld",       // 迷你世界
            "com.ztgame.bob",               // 球球大作战
            // 国际版
            "com.levelinfinite.sgameGlobal",
            "com.tencent.ig",
            "com.miHoYo.GenshinImpact",
            "com.HoYoverse.hkrpgoversea",
            "com.HoYoverse.Nap",
            "com.kurogame.wutheringwaves.global",
            "com.bluepoch.m.en.reverse1999",
            "com.levelinfinite.hotta.gp",
            "com.zloong.eu.dr.gp",
            "com.netease.racerna",
            "com.riotgames.league.wildrift",
            "com.riotgames.league.teamfighttactics",
            "com.activision.callofduty.shooter",
            "com.epicgames.fortnite",
            "com.supercell.clashofclans",
            "com.supercell.brawlstars",
            "com.blizzard.wtcg.hearthstone",
            "com.blizzard.diablo.immortal",
            "com.innersloth.spacemafia",
            "com.chucklefish.stardewvalley",
            "com.playdigious.deadcells",
            "com.mojang.minecraftpe",
            "com.roblox.client",
            "com.mobile.legends",
            "com.dts.freefireth",
            "com.dts.freefiremax",
            "com.ea.gp.fifamobile",
            "com.konami.pesam"
    ));

    /** 前台 Activity 类名里出现这些片段, 按视频播放场景处理 (名单外的播放器靠它兜底)。 */
    private static final String[] VIDEO_ACTIVITY_HINTS = {
            "Player", "Video", "Cinema", "Playback", "FullScreen", "Landscape"
    };

    /** 这些包名前台时永远不算游戏/视频场景。 */
    private static final Set<String> NEVER_SUPPRESS = new HashSet<>(Arrays.asList(
            "com.android.systemui",
            "com.chenan.flymebobo"
    ));

    /** v1191 A2: 系统 Activity 浮层名单——这类界面压顶
     * 时冻结场景判定 (detectKind 回 KIND_KEEP 维持哨
     * 兵)。只列系统自家界面: 权限授予 (两个包名变体)、
     * 来电界面; 类名特征兜 ROM 变体 (GrantPermissions /
     * InCall 系活动名跨 ROM 相对稳定)。名单漏列只是退
     * 回现状 (停留超 1.6s 防抖判退), 不会更坏。
     * SystemUI 不在此列: 它继续走 NEVER_SUPPRESS 老
     * 路 (现状语义不动)。 */
    private static final Set<String> SCENE_HOLD_PACKAGES = new HashSet<>(Arrays.asList(
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.incallui"
    ));
    private static final String[] SCENE_HOLD_CLASS_HINTS = {
            "GrantPermissions", "InCall"
    };

    /** v1191 A1: 窗口模式常量 (WindowConfiguration 标准
     * 值, Flyme 认同值——本模块自己拉小窗就写死 5, 见
     * BubbleWindow.makeFreeformOptions)。取顶只认
     * FULLSCREEN, 其余 (PINNED=2 画中画 / FREEFORM=5
     * 小窗 / 多窗口等) 一律跳过看透。 */
    private static final int WINDOWING_MODE_FULLSCREEN = 1;

    // v1059: 场景种类——detect 分辨游戏/影视，动画文案与
    // 双开关过滤都按它走。
    public static final int KIND_NONE = 0;
    public static final int KIND_GAME = 1;
    public static final int KIND_VIDEO = 2;
    /** v1191: 「维持」哨兵——不是一种场景, 是 detectKind
     * 对 refresh 的指令: 本轮不进不出 (A1 扫不到全屏任
     * 务 / A2 系统浮层压顶)。绝不落进 immersiveKind、
     * 不过 kindEnabled 过滤。 */
    private static final int KIND_KEEP = 3;

    private final Context app;
    private final Handler handler;
    private Listener listener;
    private boolean running;
    private boolean immersive;
    /** v1059: 当前（或最近一次）沉浸场景的种类。进场时
     * 置位、出场不清空——出场动画在 transition 之后读它
     * 决定写「游戏模式已退出」还是「影视模式已退出」，
     * 下次进场再覆写。 */
    private int immersiveKind = KIND_NONE;
    private String lastTopPkg;
    // v510 diagnostics (see detect() / refresh()).
    private String lastTopCls;
    private int lastCat = -999;
    private String peekedPkg;
    // v1191 A1 取顶扫描记账: 选中全屏任务的窗口模式
    // (回执对账用); 最近一次扫描是否真跑完——跑完但
    // 无全屏任务 = 维持 (KIND_KEEP), 读失败 = 照旧
    // fail-open 回 NONE, 两者必须分开; 扫见的模式串
    // 在无全屏任务时打进 hold 回执 (Flyme 模式值若异
    // 常, 真机日志里一眼可见)。
    private int lastFsMode = -1;
    private boolean lastFsScanOk;
    private String lastTaskModes = "";
    // v1192: 取顶扫描的命中包名、本轮是否有任务走
    // 了 bounds 后备判据、扫描中继的上次签名 (去重
    // 用)——供 SceneRelay scan 行逐形态对账小窗识别。
    private String lastPickedPkg = "";
    private boolean lastFsViaBounds;
    private String lastRelayedScanSig = "";
    // v1191 A1/A2「维持」记账: 原因 (overlay = 系统
    // 浮层压顶 / nofullscreen = 扫不到全屏任务)、命
    // 中的浮层包名、当前是否正处维持 (只在进/出维持
    // 的翻转点打回执, 不逐轮刷)。
    private String lastHoldVia = "";
    private String lastHoldPkg = "";
    private boolean sceneHold;
    // v1100: overview（最近任务）场景状态——无条件
    // （不跟 sceneGame/sceneVideo/sceneHideDot 任何
    // 开关），进出成对、幂等：只在翻转时回调监听者。
    // v1101: 退出防抖改 overview 专属 OVERVIEW_EXIT_
    // HOLD_MS（见下），不再借游戏场景的 EXIT_HOLD_MS
    // ——wei 真机验 v1100 反馈灯回来了但「有点延迟」，
    // 1.6s 的共用防抖是大头之一；游戏/影视的共用值
    // 一字不动。
    private boolean overviewIn;
    private long overviewExitCandidateSince = 0L;
    // v1101: 退出证据的连续性记账——候选由「不在
    // overview」的证据喂养（普通应用顶层 / 探针状态
    // 直读两路），两次喂养间隔太久说明证据不连续，
    // 候选作废重记（防暂停后单帧证据直接判退）。
    private long overviewExitLastFeedAt = 0L;
    // v1101: 本次退出走的腿（edge/app/probe/
    // screenoff），exitOverviewLocked 在回调前置好，
    // 消费方经 overviewExitVia() 读走打锚。
    private String overviewExitVia = "";
    // v1102: 本次进场走的腿（edge/top/sm），enter-
    // OverviewLocked 在回调前置好，消费方经 over-
    // viewEnterVia() 读走（中继锚对账用）。
    private String overviewEnterVia = "";
    // v1102: 最近一次状态机边带来的原始状态名
    // （启动器状态机常量名，如 OVERVIEW / NORMAL；
    // RecentsView 回调面命中时是回调方法名）——只
    // 由 noteOverviewSmEdge 更新，中继锚在 via=sm
    // 时带上它，方便 wei 对账状态机到底切到了哪。
    private String overviewSmState = "";
    // v1216: 状态机确知在 OVERVIEW（最近一条 sm 边
    // 为 true 且其后无 false 边）。_15 日志实证探针
    // 在 overview 内持续答不可见，进场约 3 秒后
    // exit via=probe 误退、小签重挂抢手势，且状态
    // 机已在 OVERVIEW 不再发新边、无人纠正。探针
    // 是弱证据，不得推翻状态机确知状态；sm false
    // 边到后本标记落下，探针腿恢复判退（Home 路）。
    private boolean overviewSmKnownIn;
    private boolean overviewProbeIgnoredRelayed;
    // v1217: sm 确知退出快速确认代际——false 边排
    // 150ms 确认任务，期间 true 边回来即自增作废
    // （盖 v1183 实证的 1ms 瞬时抖动，留百倍余
    // 量）；无 true 边则到点即退，不再等弱证据
    // 喂满防抖。确知信号即时、弱信号防抖（wei
    // 定即时，取舍见 OVERVIEW_SM_EXIT_CONFIRM_MS
    // 注）。
    private int overviewSmExitToken;
    // v1101: 候选起记时约一发「到点复查」的单发
    // refresh（非轮询加密：只在候选起记时排一次，
    // 到点把防抖成熟判定提前到 hold 到期那一刻，
    // 不再等下一轮 800ms 轮询相位）。
    private boolean overviewConfirmScheduled;
    // v1101: 探针状态查询的节流戳（查询是广播往返，
    // 轮询相位 + 复查 refresh 都可能触发，400ms 内
    // 只发一发）。
    private long overviewLastQueryAt = 0L;

    // v1183: sm 边出场滞留的硬上限（改法与实证
    // 见 noteOverviewSmEdge 注）：首个 sm false
    // 边起算，候选防抖（700ms）本应由后续证据
    // 喂养判退；若证据腿全哑、候选迟迟不成熟，
    // 到本上限强制退（via=smforce），防标记粘
    // 死让呼出带/呼吸灯触摸永久让行。2 秒远大
    // 于抖动量级、远小于用户能察觉的恢复延迟。
    private static final long SM_EXIT_FORCE_MS =
            2000L;
    // v1183: sm 滞留代际——overview 进/出任一
    // 翻转自增；强退任务只认出生时的代际＋候
    // 选起记时刻，两者都对上才动手，防旧任务
    // 误杀新会话/新候选。
    private int smExitGen = 0;

    /** v1101: overview 专属退出防抖。取值 700ms：
     * 下限要盖过最近任务关闭动画期间 RecentsView
     * 可见性的瞬时抖动（动画约 250–350ms + 聚合回
     * 调结算，压到 500ms 以下就有误退风险）；上限
     * 对齐场景模式的体感——游戏场景退出是「配置变
     * 化事件即刻起算 1.6s 防抖」，overview 这条
     * Home 路径改后总时延 ≈ 轮询相位（≤800ms，
     * 均值约 400ms）+ 本防抖 700ms，典型约 1.1s、
     * 最坏约 1.5s，与场景退出同量级。 */
    // v1217: 弱信号（探针直读/普通应用顶层）防抖
    // 700 -> 350ms（wei 定即时、尽量压防抖）：下
    // 限仍盖最近任务关闭动画 250-350ms 的可见性
    // 抖动上沿；探针在场内持续误答不可见的病靠
    // overviewSmKnownIn 挡（v1216），不靠防抖长
    // 度。确知信号不走本防抖：sm true 边进场即
    // 时、sm false 边 150ms 确认即退、hidden 边/
    // 息屏即退。
    private static final long OVERVIEW_EXIT_HOLD_MS = 350L;
    // v1217: sm false 边确认窗 150ms——v1183 实证
    // 会话内瞬时抖出 NORMAL 只持续 1ms，150ms 盖
    // 住抖动且真退出恢复近即时；若启动器抖动超
    // 过 150ms，会出现一次退-进闪烁（边缘呈现短
    // 暂恢复又停），这是即时与防误退的取舍点，
    // 日志 exit via=sm 后紧跟 enter via=sm 可对账
    // 是否发生、再据实调窗。
    private static final long OVERVIEW_SM_EXIT_CONFIRM_MS =
            150L;

    /** v1101: 候选到点复查——只做一次 refresh()：
     * 普通应用腿在 refresh 的对账里重新喂证据并判
     * 成熟；启动器腿在 refresh 的对账里补发一发状态
     * 查询，回执喂进来判成熟。候选已被清掉时这次
     * refresh 与平常轮询无异，无副作用。 */
    private final Runnable overviewConfirmTask = new Runnable() {
        @Override
        public void run() {
            synchronized (ImmersiveSceneGuard.this) {
                overviewConfirmScheduled = false;
            }
            refresh();
        }
    };
    // v557: 壳界面（桌面/概览）监测的上次顶层（pkg/cls 拼串）。
    private String lastShellTop;

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            refresh();
            handler.postDelayed(this, POLL_MS);
        }
    };

    private final BroadcastReceiver configReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            // 旋转是最快的场景变化信号, 不等下一轮轮询
            refresh();
        }
    };

    public ImmersiveSceneGuard(Context appContext, Handler handler) {
        this.app = appContext.getApplicationContext() != null
                ? appContext.getApplicationContext() : appContext;
        this.handler = handler;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        try {
            app.registerReceiver(configReceiver,
                    new IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED));
        } catch (Throwable ignored) {
        }
        refresh();
        handler.postDelayed(pollTask, POLL_MS);
    }

    public synchronized void stop() {
        running = false;
        handler.removeCallbacks(pollTask);
        handler.removeCallbacks(overviewConfirmTask);
        overviewConfirmScheduled = false;
        try {
            app.unregisterReceiver(configReceiver);
        } catch (Throwable ignored) {
        }
    }

    /** 气泡显示入口调用: true = 当前在游戏/视频场景, 这条先别弹。 */
    public boolean isSuppressed() {
        return immersive;
    }

    /** v1100: 当前是否处在 overview（最近任务）场景。 */
    public boolean isOverviewIn() {
        return overviewIn;
    }

    /** v1100: 概览显隐边（启动器探针广播 /
     * OverviewProxy 直钩转交）——shown 进场、
     * hidden 出场，只在翻转时回调。Flyme 的 hidden
     * 边不可靠（v718 实测只报 shown），丢边由轮询对
     * 账与息屏兜底，不在这里等。 */
    public synchronized void noteOverviewEdge(boolean shown) {
        if (shown) {
            clearOverviewExitCandidate();
            enterOverviewLocked("edge");
        } else {
            exitOverviewLocked("edge");
        }
    }

    /** v1102: 启动器状态机边（XposedEntry 在启动器
     * 进程钩住状态机切换面后广播转交）——wei 验
     * v1101 判「还是不行」后换的信号源：桌面/最近
     * 任务是 Quickstep 启动器状态机的两个状态
     * （NORMAL ↔ OVERVIEW），状态切换是启动器自
     * 己的核心事件、即时且确切，不再靠 RecentsView
     * 可见性猜。toOverview=true 进场；false 是
     * 「已切回非 OVERVIEW 状态」的确切事件。rawState
     * 是状态机边的原始状态名，只记账供中继锚对
     * 账，不参与判定。钩子全落空时本方法永不被
     * 调用，v1101 的腿（探针边/状态直读/应用对账/
     * 息屏）原样兜底。与既有边沿入口幂等合流：
     * 进出只在 overviewIn 翻转时回调，重复边无
     * 副作用。
     * v1183 改定（supersede v1102 的「零防抖即
     * 退」）：_81 日志实证状态机在 Recents 会话
     * 内会瞬时抖出 NORMAL（21:24:32.420 进、
     * .421 出，间隔 1ms），零防抖即退让标记在
     * 会话内脱落、呼出带立即重武装抢走横滑卡
     * 片的手势。改：false 不再即退，改喂退出候
     * 选（feedOverviewExitEvidence，与探针/应
     * 用腿同路：连续证据满 700ms 才判退，via
     * 记最后喂养的腿）；滞留期内来 true 边即
     * 清候选取消退出（抖动就此无声消解）。另
     * 设硬上限：首个 false 边起 SM_EXIT_FORCE_
     * MS（2 秒）仍未判退（证据腿全哑/候选被反
     * 复重记）→ 强制退（via=smforce），防标记
     * 粘死。真退出恢复延迟由约即时变为典型约
     * 0.7–1.5 秒（候选成熟路），硬上限封顶 2
     * 秒。 */
    public synchronized void noteOverviewSmEdge(
            boolean toOverview, String rawState) {
        if (rawState != null && rawState.length() > 0) {
            overviewSmState = rawState;
        }
        if (toOverview) {
            overviewSmKnownIn = true;
            overviewSmExitToken++;
            overviewProbeIgnoredRelayed = false;
            clearOverviewExitCandidate();
            enterOverviewLocked("sm");
            return;
        }
        overviewSmKnownIn = false;
        if (!overviewIn) {
            return;
        }
        feedOverviewExitEvidence("sm");
        if (!overviewIn) {
            // 喂养当场判退（候选此前已在记）：
            // 已退场，无需再排强退。
            return;
        }
        // v1217: 确知信号即时——150ms 内无 true 边
        // 回来即判退（via=sm），不等弱证据防抖/
        // 轮询相位；true 边回来 token 自增作废本
        // 任务（抖动无声消解）。
        final int smToken = ++overviewSmExitToken;
        try {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    synchronized (ImmersiveSceneGuard
                            .this) {
                        if (smToken
                                        == overviewSmExitToken
                                && overviewIn
                                && !overviewSmKnownIn) {
                            exitOverviewLocked("sm");
                        }
                    }
                }
            }, OVERVIEW_SM_EXIT_CONFIRM_MS);
        } catch (Throwable ignored) {
        }
        final int gen = smExitGen;
        final long since =
                overviewExitCandidateSince;
        if (since == 0L) {
            return;
        }
        try {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    synchronized (ImmersiveSceneGuard
                            .this) {
                        if (gen == smExitGen
                                && overviewIn
                                && overviewExitCandidateSince
                                        == since
                                && since != 0L) {
                            exitOverviewLocked(
                                    "smforce");
                        }
                    }
                }
            }, SM_EXIT_FORCE_MS);
        } catch (Throwable ignored) {
        }
    }

    /** v1100: 息屏——最近任务不可能熬过一次息屏
     * （醒来不是桌面就是某个应用），在场就出场。 */
    public synchronized void noteScreenOff() {
        exitOverviewLocked("screenoff");
    }

    /** v1101: 本次 overview 退出的来源腿（edge /
     * app / probe / screenoff）——exitOverviewLocked
     * 在触发回调前置好，消费方在回调里读走打锚
     * （Scene overview exit via=…）。 */
    public String overviewExitVia() {
        return overviewExitVia;
    }

    /** v1102: 本次 overview 进场的来源腿（edge /
     * top / sm）——enterOverviewLocked 在触发回调
     * 前置好，消费方在回调里读走（中继锚对账）。 */
    public String overviewEnterVia() {
        return overviewEnterVia;
    }

    /** v1102: 最近一次状态机边的原始状态名（见
     * overviewSmState 字段注）——中继锚在 via=sm
     * 时带上。 */
    public String overviewSmState() {
        return overviewSmState;
    }

    /** v1101: 进场统一口（只在翻转时回调）。
     * v1102: 带 via 记账（edge=探针/Proxy 边、
     * top=轮询对账到独立最近任务顶层、sm=状态机
     * 边）。 */
    private void enterOverviewLocked(String via) {
        if (!overviewIn) {
            overviewIn = true;
            smExitGen++;
            overviewEnterVia = via;
            if (listener != null) {
                listener.onOverviewSceneChanged(true);
            }
        }
    }

    /** v1101: 出场统一口——清候选、记 via、翻转
     * 回调；不在场时无副作用（via 不覆盖，保住上
     * 一次退出的对账信息）。 */
    private void exitOverviewLocked(String via) {
        clearOverviewExitCandidate();
        overviewSmKnownIn = false;
        if (overviewIn) {
            overviewIn = false;
            smExitGen++;
            overviewExitVia = via;
            if (listener != null) {
                listener.onOverviewSceneChanged(false);
            }
        }
    }

    private void clearOverviewExitCandidate() {
        overviewExitCandidateSince = 0L;
        overviewExitLastFeedAt = 0L;
    }

    /** v1101: 探针状态直读的回执（启动器探针答
     * 「RecentsView 现在可见/不可见」）——这是给
     * Home 回桌面这条路补的腿：Flyme 桌面与最近任
     * 务同顶层 Activity，轮询对账在启动器顶层下不
     * 结论；hidden 边又历史上只报 shown（v718），
     * 边丢了就没人判退。状态直读不靠边沿：顶层是
     * 启动器且在场时由对账发查询（noteOverview-
     * State 的调用方链见 reconcileOverview），探针
     * 拿 RecentsView 实例的实时可见性回话。
     * visible=true 是「还在场」的硬证据，清候选；
     * visible=false 是退出证据，喂候选走专属防抖。
     * 本腿只判退不判进（进场口径不变，仍走边沿/
     * 顶层对账）；探针答不准时根本不回话，本方法
     * 不会被调用——读不到就不下结论（fail-open）。 */
    public synchronized void noteOverviewState(boolean visible) {
        if (visible) {
            clearOverviewExitCandidate();
            return;
        }
        if (!overviewIn) {
            return;
        }
        if (overviewSmKnownIn) {
            // v1216: 状态机确知在 OVERVIEW，探针
            // 「不可见」是误报（_15 实证），不喂
            // 退出候选并清掉已有候选；每会话中继
            // 一行对账，不逐轮刷。
            clearOverviewExitCandidate();
            if (!overviewProbeIgnoredRelayed) {
                overviewProbeIgnoredRelayed = true;
                relayScene("SceneRelay overview"
                        + " probe-exit ignored"
                        + " sm=OVERVIEW (v1216)");
            }
            return;
        }
        feedOverviewExitEvidence("probe");
    }

    /** v1101: 退出证据喂养（普通应用顶层腿与探针
     * 状态腿共用）——证据要连续：首帧起记候选并约
     * 一发到点复查；与上帧间隔超过防抖 + 500ms 视
     * 为证据断链，候选作废重记；连续满 OVERVIEW_
     * EXIT_HOLD_MS 才判退，via 记最后喂养的腿。 */
    private void feedOverviewExitEvidence(String via) {
        if (!overviewIn) {
            return;
        }
        long t = android.os.SystemClock.uptimeMillis();
        if (overviewExitCandidateSince == 0L
                || t - overviewExitLastFeedAt
                        > OVERVIEW_EXIT_HOLD_MS + 500L) {
            overviewExitCandidateSince = t;
            overviewExitLastFeedAt = t;
            if (!overviewConfirmScheduled) {
                overviewConfirmScheduled = true;
                try {
                    handler.postDelayed(overviewConfirmTask,
                            OVERVIEW_EXIT_HOLD_MS + 40L);
                } catch (Throwable ignored) {
                }
            }
            return;
        }
        overviewExitLastFeedAt = t;
        if (t - overviewExitCandidateSince
                >= OVERVIEW_EXIT_HOLD_MS) {
            exitOverviewLocked(via);
        }
    }

    /** v1101: 向启动器探针问 RecentsView 当前状态
     * （广播一发，节流 400ms）——只在场且顶层是启
     * 动器时由对账调用；探针在启动器进程里读实例
     * 实时可见性回话（见 XposedEntry 的查询接收
     * 器），答不准就不回。查询本身不改任何状态。 */
    private void maybeQueryOverviewState() {
        long t = android.os.SystemClock.uptimeMillis();
        // v1217: 查询节流 400 -> 200ms，压弱信号
        // 路的恢复时延（广播往返本身不变）。
        if (t - overviewLastQueryAt < 200L) {
            return;
        }
        overviewLastQueryAt = t;
        try {
            app.sendBroadcast(new Intent(
                    NotificationService.ACTION_OVERVIEW_QUERY));
        } catch (Throwable ignored) {
        }
    }

    /** v1100: 轮询对账（随 peekShellTop 每轮跑）——
     * 顶层是独立最近任务 Activity（类名带 recents/
     * overview 的壳）→ 确定在场，进场；顶层是普通
     * 应用（非启动器、非 SystemUI、非本模块）→ 确
     * 定不在场，喂退出证据（点任务卡进应用、按返
     * 回回应用都走这条）。
     * v1101: 顶层是启动器这一格补上判读——桌面与
     * 最近任务同为一个 Activity（快捷桌面系，
     * Flyme 同理），顶层信息本身分不开，但探针手
     * 里有 RecentsView 的实时可见性：对账在此发一
     * 发状态查询，探针回话走 noteOverviewState 判
     * 退（Home 回桌面这条路从此有腿，不再只等
     * hidden 边/息屏）。探针答不准就不回，本格仍
     * 不下结论（fail-open 不变）。顶层是 SystemUI/
     * 本模块时（最近任务上拉通知栏等）候选暂停——
     * 不喂也不清，等顶层回到可判读的一格再续。 */
    private void reconcileOverview(String pkg, String clsLow) {
        boolean recentsTop = clsLow.contains("recents")
                || clsLow.contains("overview");
        if (recentsTop) {
            clearOverviewExitCandidate();
            enterOverviewLocked("top");
            return;
        }
        if (!overviewIn) {
            clearOverviewExitCandidate();
            return;
        }
        boolean plainApp = !isLauncher(pkg)
                && !"com.android.systemui".equals(pkg)
                && !"com.chenan.flymebobo".equals(pkg);
        if (plainApp) {
            // v1218: 状态机确知在 OVERVIEW 时，普通
            // 应用顶层证据同探针误答一并挡（v1216 只
            // 挡了探针腿，app 腿漏网）——最近任务左
            // 右滑卡时顶层任务可瞬时翻到卡片应用，
            // 800ms 轮询两轮喂满 350ms 防抖即误退、
            // 边缘呈现重挂抢滑。确知状态只认 sm 边
            // 退出（150ms 确认）/hidden/息屏，弱证据
            // 一律推翻不了。
            if (overviewSmKnownIn) {
                clearOverviewExitCandidate();
                return;
            }
            feedOverviewExitEvidence("app");
            return;
        }
        if (isLauncher(pkg) && !overviewSmKnownIn) {
            // v1218: sm 确知在 OVERVIEW 时探针回答本
            // 就被忽略（v1216），每轮 poll 还发查询
            // 广播打启动器主线程纯属浪费——最近任务
            // 滑动在启动器进程渲染，查询+回广播+
            // FileLog 正压滑动帧。确知会话零查询；
            // sm 未武装时照旧查询兜底。
            maybeQueryOverviewState();
        }
    }

    /** v1059: 当前/最近一次沉浸场景的种类（KIND_GAME /
     * KIND_VIDEO / KIND_NONE）——场景进/出动画按它选文案。 */
    public int immersiveKind() {
        return immersiveKind;
    }

    /** v1059: 该种类的子开关是否放行（FeatureFlags
     * .sceneGame / sceneVideo，wei 定两开关默认都开）。 */
    private static boolean kindEnabled(int kind) {
        if (kind == KIND_GAME) {
            return FeatureFlags.sceneGame;
        }
        if (kind == KIND_VIDEO) {
            return FeatureFlags.sceneVideo;
        }
        return false;
    }

    /** v1192: 场景回执中继发送——本进程（SystemUI）
     * 的 FileLog 在导出日志里结构性缺席（SELinux 挡
     * 共享文件路），翻转 / hold / unhold 回执在打锚
     * 的同一处整行广播给 App 进程落盘（锚头
     * 「SceneRelay 」，与 overview / FontShade 中继
     * 同制，见 NotificationService.ACTION_SCENE_
     * RELAY 常量注释）。只带事件与包名/模式数字，
     * 不带通知内容；发送失败无副作用（中继只是眼
     * 睛，丢一行不丢功能）。 */
    private void relayScene(String line) {
        try {
            Intent ri = new Intent(
                    NotificationService.ACTION_SCENE_RELAY);
            ri.setPackage("com.chenan.flymebobo");
            ri.putExtra("line", line);
            app.sendBroadcast(ri);
        } catch (Throwable ignored) {
        }
    }

    /** v1192: 取顶扫描中继——每轮 refresh 的扫描结
     * 果 (自顶向下的「包名:形态」链 + 命中任务 +
     * 判据来源 + 本轮种类) 按签名去重后中继到 App
     * 侧: 栈形态不变不重复发 (800ms 一轮, 逐轮全
     * 发是广播刷屏), 任一轮形态变化 (小窗压顶/关
     * 窗/换前台/浮层冻结) 必达, wei 在真机上可逐
     * 个形态对账小窗识别得准不准——如游戏中小窗
     * 回微信应见链首 com.tencent.mm:5 被跳过、底
     * 下游戏 :1 命中、kind 不变。形态标记: 数字 =
     * 反射读到的窗口模式 (1 全屏 / 2 画中画 / 5
     * 小窗), 1b = bounds 后备判出的全屏, nb =
     * bounds 判出的非全屏, ? = 判不明 (本轮扫描
     * 不成立)。 */
    private void relayScanIfChanged(int kind) {
        try {
            if (lastTaskModes == null
                    || lastTaskModes.isEmpty()) {
                return;
            }
            String sig = lastTaskModes + "|"
                    + lastPickedPkg + "|" + kind;
            if (sig.equals(lastRelayedScanSig)) {
                return;
            }
            lastRelayedScanSig = sig;
            relayScene("SceneRelay scan stack="
                    + lastTaskModes
                    + " picked=" + (lastPickedPkg.isEmpty()
                            ? "none" : lastPickedPkg)
                    + " via=" + (lastFsViaBounds
                            ? "bounds" : "mode")
                    + " kind=" + (kind == KIND_GAME
                            ? "game"
                            : kind == KIND_VIDEO ? "video"
                            : kind == KIND_KEEP ? "keep"
                            : "none"));
        } catch (Throwable ignored) {
        }
    }

    // v507: exit debounce — leaving a scene must be stable for
    // this long before it counts. Games flicker out of
    // "immersive" for portrait ads / menus / cutscenes; without
    // the hold, every flicker restored the windows and flushed
    // the queue, and frequently-reposting music notifications
    // visibly re-popped each time (user 2026-11-24). Entering
    // a scene stays instant — hiding fast is the point.
    private static final long EXIT_HOLD_MS = 1600L;
    private long exitCandidateSince = 0L;

    // v1193: 命中任务首见跟踪——取顶命中的包名每次
    // 变化时记下当轮时刻，供 flip 回执的 lag= 对账：
    // 进场 lag = 该任务被取顶首见到翻转的间隔（进场
    // 无确认防抖、同轮翻转时应为 0）；出场 lag 在翻
    // 转点按 exitCandidateSince 现算（防抖实测跨
    // 度）。与 ts=（翻转墙钟时刻）一起让真机日志能
    // 逐次量出进/退场延迟（wei 15:36 定：进出识别
    // 精准要回执坐实）。
    private String pickedTrackPkg = "";
    private long pickedSinceUptime = 0L;

    /** 立即重算一次场景, 变化时回调 Listener。可在主线程安全调用。 */
    public synchronized void refresh() {
        peekShellTop();
        // v1059: detect 先分辨种类，再按该种类的子开关
        // 过滤——游戏开关关 → 游戏场景不算沉浸；影视同
        // 理；两个都关 → 整体不生效。出场防抖作用在过滤
        // 后的有效值上，既有行为不变。
        int kind = detectKind();
        // v1193: 命中任务首见跟踪（见 pickedTrackPkg
        // 字段注）——放在维持哨兵处理之前，冻结轮次
        // 同样更新。
        if (!lastPickedPkg.equals(pickedTrackPkg)) {
            pickedTrackPkg = lastPickedPkg;
            pickedSinceUptime =
                    android.os.SystemClock.uptimeMillis();
            // v1331: 前台包变化 → 打开时探（SceneRelay
            // 触发）。TaskStackListener 在 Flyme 的
            // SystemUI 上注册不上（缺 MANAGE_ACTIVITY_
            // STACKS，v1324 起一次没活过）；这路借
            // refresh 每 800ms 的取顶扫描，包名变化才
            // 发一次，10 秒同包去重在 fireProbe 里，
            // 与钩共用同一入口、同一份去重。探针重活
            // 在 App 进程后台线程跑，这里只发广播。
            OpenProbeHook.fireProbe(app, lastPickedPkg);
        }
        // v1192: 本轮取顶扫描结果按签名去重中继 (形
        // 态变化必达, 见 relayScanIfChanged)——放在
        // 维持哨兵处理之前, 冻结轮次的栈形态同样要
        // 能对账。
        relayScanIfChanged(kind);
        // v1191: 维持哨兵 (A1 扫不到全屏任务 / A2 系统
        // 浮层压顶)——不进不出: 翻转判定整段跳过; 已在
        // 记的出场候选起记时刻顺延 (冻结期间不计时, 解
        // 冻后重新走满 1600ms 才判退)。进/出维持各打一
        // 条回执供真机对账, 维持中不逐轮刷。
        if (kind == KIND_KEEP) {
            long t = android.os.SystemClock.uptimeMillis();
            if (exitCandidateSince != 0L) {
                exitCandidateSince = t;
            }
            if (!sceneHold) {
                sceneHold = true;
                try {
                    if ("overlay".equals(lastHoldVia)) {
                        FileLog.i("Scene hold via=overlay"
                                + " pkg=" + lastHoldPkg
                                + " cls=" + lastTopCls
                                + " mode=" + lastFsMode);
                        relayScene("SceneRelay hold"
                                + " via=overlay"
                                + " pkg=" + lastHoldPkg
                                + " cls=" + lastTopCls
                                + " mode=" + lastFsMode);
                    } else {
                        FileLog.i("Scene hold via=" + lastHoldVia
                                + " modes=" + lastTaskModes);
                        relayScene("SceneRelay hold via="
                                + lastHoldVia
                                + " modes=" + lastTaskModes);
                    }
                } catch (Throwable ignored) {
                }
            }
            return;
        }
        if (sceneHold) {
            sceneHold = false;
            try {
                FileLog.i("Scene unhold via=" + lastHoldVia
                        + " pkg=" + lastHoldPkg);
                relayScene("SceneRelay unhold via="
                        + lastHoldVia
                        + " pkg=" + lastHoldPkg);
            } catch (Throwable ignored) {
            }
        }
        boolean now = kind != KIND_NONE && kindEnabled(kind);
        if (now) {
            // 沉浸中途种类变了（游戏切到视频前台）跟上，
            // 出场动画按最后的种类写。
            immersiveKind = kind;
        }
        // v510 diagnostics: one line per foreground-app change,
        // so the next detection miss is self-explaining.
        if (lastTopPkg != null && !lastTopPkg.equals(peekedPkg)) {
            peekedPkg = lastTopPkg;
            try {
                FileLog.i("ScenePeek pkg=" + lastTopPkg
                        + " cls=" + lastTopCls
                        + " cat=" + lastCat
                        + " fsMode=" + lastFsMode
                        + " land=" + (app.getResources()
                                .getConfiguration().orientation
                                == Configuration.ORIENTATION_LANDSCAPE));
            } catch (Throwable ignored) {
            }
        }
        if (now == immersive) {
            exitCandidateSince = 0L;
            return;
        }
        // v1193: flip 回执的 lag 先算好（出场按防抖
        // 起记现算、进场按命中首见现算），再清候选。
        long flipLagMs = -1L;
        if (immersive && !now) {
            long t = android.os.SystemClock.uptimeMillis();
            if (exitCandidateSince == 0L) {
                exitCandidateSince = t;
                return;
            }
            if (t - exitCandidateSince < EXIT_HOLD_MS) {
                return;
            }
            flipLagMs = t - exitCandidateSince;
            exitCandidateSince = 0L;
        } else {
            flipLagMs = pickedSinceUptime == 0L ? -1L
                    : android.os.SystemClock.uptimeMillis()
                            - pickedSinceUptime;
            exitCandidateSince = 0L;
        }
        immersive = now;
        if (DEBUG_LOG) {
            try {
                // v1193: ts= 翻转墙钟时刻、lag= 见
                // flipLagMs 计算处——进/退场延迟逐次
                // 可量（wei 15:36 定）。
                FileLog.i("ImmersiveSceneGuard scene -> " + (now ? "immersive("
                        + (immersiveKind == KIND_GAME ? "game" : "video") + ")" : "normal")
                        + " topPkg=" + lastTopPkg
                        + " fsMode=" + lastFsMode
                        + " ts=" + System.currentTimeMillis()
                        + " lag=" + flipLagMs);
                relayScene("SceneRelay flip -> "
                        + (now ? "immersive("
                                + (immersiveKind == KIND_GAME
                                        ? "game" : "video")
                                + ")" : "normal")
                        + " topPkg=" + lastTopPkg
                        + " fsMode=" + lastFsMode
                        + " ts=" + System.currentTimeMillis()
                        + " lag=" + flipLagMs);
            } catch (Throwable ignored) {
            }
        }
        if (listener != null) listener.onSceneChanged(now);
    }

    /** v557: 壳界面监测——借 refresh 的 800ms 轮询这条现成
     * 的链，不另起监测。detect() 只在横屏跑、还会被场景判定
     * 短路，最近任务多为竖屏，所以这里单独 peek 一次顶层：
     * 顶层（pkg/cls）变化且新顶层是桌面或最近任务/概览时，
     * 回调监听者收起全屏浮层。拿不准的宁可多收——收浮层
     * 没有副作用。 */
    private void peekShellTop() {
        try {
            ComponentName top = topActivity();
            if (top == null) {
                return;
            }
            String pkg = top.getPackageName();
            String cls = top.getClassName();
            if (pkg == null) {
                return;
            }
            String clsLow = cls == null ? ""
                    : cls.toLowerCase(java.util.Locale.US);
            // v1100: overview 场景对账每轮都跑（不吃下
            // 面的顶层变化去重——退出防抖要靠连续多轮
            // 轮询累积）。
            reconcileOverview(pkg, clsLow);
            String flat = pkg + "/" + cls;
            if (flat.equals(lastShellTop)) {
                return;
            }
            lastShellTop = flat;
            boolean shell = clsLow.contains("recents")
                    || clsLow.contains("overview")
                    || isLauncher(pkg);
            if (shell && listener != null) {
                FileLog.i("ShellTop pkg=" + pkg + " cls=" + cls);
                listener.onShellTopShown(pkg, cls);
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------
    // 识别本体
    // ------------------------------------------------------------------

    /** v1059: 原 detect() 改分辨种类版——游戏命中回
     * KIND_GAME、视频命中回 KIND_VIDEO、都不是回
     * KIND_NONE；判定顺序与口径一字未动（游戏在前、
     * 视频在后）。是否算沉浸由 refresh() 按子开关过滤。
     * v1191: 三刀落在本方法——取顶改 A1 最顶层全屏任
     * 务；浮层命中 A2 名单回 KIND_KEEP 维持哨兵；横屏
     * 门从方法头拆到视频支之前（B1: 游戏支不看方向）。
     * 游戏/视频各自的识别链（顺序、名单、特征）一字未
     * 动；异常仍一律回 KIND_NONE（fail-open 不变）。 */
    private int detectKind() {
        try {
            Configuration cfg = app.getResources().getConfiguration();
            boolean landscape = cfg != null
                    && cfg.orientation == Configuration.ORIENTATION_LANDSCAPE;

            // 2) 拿前台包名 / Activity（v1191 A1: 最顶层
            // 全屏任务——小窗/画中画看透，见
            // topFullscreenActivity）。
            ComponentName top = topFullscreenActivity();
            if (top == null) {
                if (lastFsScanOk) {
                    // 扫描真跑完了、栈里就是没有全屏任务
                    // （满屏浮窗）: 维持上一结论, 不进不出。
                    lastHoldVia = "nofullscreen";
                    lastHoldPkg = "";
                    return KIND_KEEP;
                }
                // 读任务失败（接口异常/拿不到列表）: 照旧
                // fail-open, 回 NONE 不下结论。
                return KIND_NONE;
            }
            String pkg = top.getPackageName();
            lastTopPkg = pkg;
            if (pkg == null || NEVER_SUPPRESS.contains(pkg)) return KIND_NONE;
            if (isLauncher(pkg)) return KIND_NONE;

            // v510 diagnostics: stash what the guard sees, so a
            // detection miss explains itself in the log (see the
            // ScenePeek line in refresh()).
            String cls = top.getClassName();
            lastTopCls = cls;
            int cat = -999;
            try {
                ApplicationInfo ai = app.getPackageManager()
                        .getApplicationInfo(pkg, 0);
                if (ai != null) cat = ai.category;
            } catch (Throwable ignored) {
            }
            lastCat = cat;

            // v1191 A2) 系统 Activity 浮层压顶（权限授予/
            // 来电界面）: 回维持哨兵冻结判定——这类界面办
            // 完事自己会走, 场景不许因它散场（现状是停留
            // 超 1.6s 防抖就判退、排队倒出）。浮层在顶时
            // 无论当前在不在场都维持: 在场不散、不在场也
            // 不会被浮层误带进场。
            if (SCENE_HOLD_PACKAGES.contains(pkg)
                    || classHit(cls, SCENE_HOLD_CLASS_HINTS)) {
                lastHoldVia = "overlay";
                lastHoldPkg = pkg;
                return KIND_KEEP;
            }

            // 3a) 游戏: 系统分类, 最可靠（v1191 B1: 游戏
            // 支不看方向——竖屏游戏同样进场）
            if (cat == ApplicationInfo.CATEGORY_GAME) return KIND_GAME;

            // 3a1) v510: 游戏包名兜底 (没声明分类的游戏)
            if (GAME_PACKAGES.contains(pkg)) return KIND_GAME;

            // 3a1b) v511: 线上游戏名单 (games.txt, 见 GamePackages)
            if (GamePackages.contains(pkg)) return KIND_GAME;

            // 3a2) 游戏: 引擎 Activity 特征兜底 (没声明分类的游戏靠这行:
            // Unity/Unreal/Cocos/Godot 的主 Activity 类名都带这些特征)
            if (cls != null && (cls.contains("UnityPlayer") || cls.contains("GameActivity") || cls.contains("Cocos2dx") || cls.contains("Unreal") || cls.contains("Godot"))) return KIND_GAME;

            // 视频支: 横屏硬门原样保留（v1191 B1 只拆游
            // 戏支）——竖屏刷短视频/信息流永不进场, 这是
            // 既有口径。
            if (!landscape) return KIND_NONE;

            // 3b) 视频: 名单命中
            if (VIDEO_PACKAGES.contains(pkg)) return KIND_VIDEO;

            // 3c) 视频: Activity 特征兜底 (名单外的播放器 / 浏览器全屏播放等)
            if (cls != null) {
                for (String hint : VIDEO_ACTIVITY_HINTS) {
                    if (cls.contains(hint)) return KIND_VIDEO;
                }
            }
            return KIND_NONE;
        } catch (Throwable th) {
            return KIND_NONE;
        }
    }

    /** 类名片段命中（v1191 A2 浮层名单的类名兜底用）。 */
    private static boolean classHit(String cls, String[] hints) {
        if (cls == null) return false;
        for (String hint : hints) {
            if (cls.contains(hint)) return true;
        }
        return false;
    }

    private ComponentName topActivity() {
        try {
            ActivityManager am = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return null;
            // 模块运行在 SystemUI 进程, 有权限拿到真实前台任务;
            // 普通应用进程里 getRunningTasks 只能拿到自己, 这也是本类必须放在
            // SystemUI 侧 (BubbleWindow 所在进程) 的原因。
            List<ActivityManager.RunningTaskInfo> tasks = am.getRunningTasks(1);
            if (tasks == null || tasks.isEmpty()) return null;
            return tasks.get(0).topActivity;
        } catch (Throwable th) {
            return null;
        }
    }

    /** v1191 A1: 场景专用取顶——「最顶层全屏任务」。
     * 自顶向下扫前 8 个任务, 只认 WINDOWING_MODE_
     * FULLSCREEN(1), 其余模式 (PINNED=2 画中画 /
     * FREEFORM=5 小窗 / 多窗口等) 一律跳过看透, 取
     * 第一个全屏任务的 topActivity。小窗压在游戏上
     * 时, 透过小窗看到的仍是底下的游戏全屏任务, 场
     * 景不散; 关窗更无变化; 真退游戏后底下换成桌面/
     * 普通应用, 照常判退补发。
     * 扫不到全屏任务回 null, 调用方 (detectKind) 按
     * lastFsScanOk 区分: 扫描跑完但真没有 = 维持哨
     * 兵; 读失败 (异常/无列表) = fail-open 回 NONE。
     * 扫见的每个任务记进 lastTaskModes——v1192 起
     * 是「包名:形态」链 (自顶向下, '>' 分隔, 记到命
     * 中为止; 形态标记见 judgeTask), 随 hold 回执
     * 与 SceneRelay scan 中继打出, 真机逐轮对账小
     * 窗识别得准不准。
     * 注意: 本函数只供场景判定。壳监测 (peekShell-
     * Top) / overview 对账必须看真顶层, 继续走原
     * topActivity(), 两者语义不许混。 */
    // v1192 小窗精准识别: 单个任务形态的三值判定。
    private static final int SCAN_FULLSCREEN = 1;
    private static final int SCAN_SKIP = 0;
    private static final int SCAN_UNKNOWN = -1;

    private ComponentName topFullscreenActivity() {
        lastFsMode = -1;
        lastFsScanOk = false;
        lastTaskModes = "";
        lastPickedPkg = "";
        lastFsViaBounds = false;
        try {
            ActivityManager am = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return null;
            List<ActivityManager.RunningTaskInfo> tasks = am.getRunningTasks(8);
            if (tasks == null) return null;
            StringBuilder chain = new StringBuilder();
            boolean anyJudged = false;
            boolean blockedByUnknown = false;
            for (ActivityManager.RunningTaskInfo task : tasks) {
                if (task == null) continue;
                String pkg = task.topActivity != null
                        ? task.topActivity.getPackageName()
                        : (task.baseActivity != null
                                ? task.baseActivity
                                        .getPackageName()
                                : "?");
                String[] tag = new String[1];
                boolean[] viaBounds = new boolean[1];
                int verdict = judgeTask(task, tag, viaBounds);
                if (chain.length() > 0) chain.append('>');
                chain.append(pkg).append(':').append(tag[0]);
                if (verdict == SCAN_UNKNOWN) {
                    // 顶上压着一个形态判不明的任务: 它
                    // 底下是什么都不可信 (可能是全屏游
                    // 戏, 也可能什么都不是), 本轮扫描就
                    // 此停住、不成立——绝不拿更靠下的任
                    // 务冒充顶层 (精准识别第一原则: 判
                    // 不明就明说判不明, 不猜)。
                    blockedByUnknown = true;
                    break;
                }
                anyJudged = true;
                if (viaBounds[0]) lastFsViaBounds = true;
                if (verdict != SCAN_FULLSCREEN) continue;
                if (task.topActivity == null) continue;
                lastFsMode = WINDOWING_MODE_FULLSCREEN;
                lastFsScanOk = true;
                lastPickedPkg = pkg;
                lastTaskModes = chain.toString();
                return task.topActivity;
            }
            // 扫描成立的口径 (v1192 收紧, 取代 v1191 的
            // 「至少读出一个模式」): 至少一个任务被正面
            // 判定 (模式或 bounds 任一腿), 且没有判不明
            // 的任务挡在更靠前的位置。整表全判不明 =
            // 读失败 (lastFsScanOk 保持 false →
            // detectKind 回 NONE fail-open), 与 v1191
            // 安全阀同义, 绝不粘死在维持态。
            lastFsScanOk = anyJudged && !blockedByUnknown;
            lastTaskModes = chain.toString();
            return null;
        } catch (Throwable th) {
            lastFsScanOk = false;
            return null;
        }
    }

    /** v1192: 单个任务的窗口形态判定——wei 令「小
     * 窗必须要精准识别」。判据两腿, 顺序固定:
     * 一腿 (主判据): 反射读窗口模式 (两条反射路互
     * 为备份, 见 windowingModeOf)——读到即定:
     * ==1 (FULLSCREEN) 全屏; 其余一律非全屏跳过
     * (2=PINNED 画中画 / 5=FREEFORM 小窗 / 3、4 分
     * 屏 / 0=UNDEFINED / 6 多窗口)。
     * 二腿 (后备判据, 启用条件写死: 一腿对本任务
     * 两条反射路全落空时才启用, 读到模式的任务永
     * 远轮不到它): 任务 bounds 与当前显示全屏尺寸
     * 比对 (bounds 数据源见 taskBoundsOf)——宽高
     * 双双 ≥98% 显示尺寸 = 全屏等值 (扫描串记
     * 1b); 任一维 ≤92% = 明确非全屏 (记 nb); 落
     * 在 92%~98% 灰区、或 bounds 也读不到、或
     * bounds 为空 = 判不明 (记 ?)。灰区不猜的理
     * 由: 全屏任务的 bounds 在 AOSP 上与显示尺寸
     * 精确相等, 小窗/画中画/分屏都远小于全屏, 两
     * 线之间没有合法形态常驻, 落进去只可能是过
     * 渡帧, 按判不明停扫最诚实。
     * tag[0] 回填扫描串标记, viaBounds[0] 回填本
     * 任务是否走了二腿。 */
    private int judgeTask(
            ActivityManager.RunningTaskInfo task,
            String[] tag, boolean[] viaBounds) {
        Integer mode = windowingModeOf(task);
        if (mode != null) {
            tag[0] = String.valueOf(mode.intValue());
            viaBounds[0] = false;
            return mode.intValue()
                            == WINDOWING_MODE_FULLSCREEN
                    ? SCAN_FULLSCREEN : SCAN_SKIP;
        }
        android.graphics.Rect b = taskBoundsOf(task);
        if (b != null && b.width() > 0 && b.height() > 0) {
            android.util.DisplayMetrics dm =
                    app.getResources().getDisplayMetrics();
            int dw = dm.widthPixels;
            int dh = dm.heightPixels;
            if (dw > 0 && dh > 0) {
                double wr = (double) b.width()
                        / (double) dw;
                double hr = (double) b.height()
                        / (double) dh;
                viaBounds[0] = true;
                if (wr >= 0.98 && hr >= 0.98) {
                    tag[0] = "1b";
                    return SCAN_FULLSCREEN;
                }
                if (wr <= 0.92 || hr <= 0.92) {
                    tag[0] = "nb";
                    return SCAN_SKIP;
                }
            }
        }
        tag[0] = "?";
        viaBounds[0] = false;
        return SCAN_UNKNOWN;
    }

    private static volatile java.lang.reflect.Method
            sWindowingModeMethod;
    private static volatile boolean
            sWindowingModeMethodMissing;
    private static volatile java.lang.reflect.Field
            sTaskConfigurationField;
    private static volatile java.lang.reflect.Field
            sConfigWindowConfigurationField;
    private static volatile java.lang.reflect.Method
            sWinCfgModeMethod;
    private static volatile java.lang.reflect.Method
            sWinCfgBoundsMethod;

    /** 读任务的窗口模式 (v1192 两条反射路互为备
     * 份): TaskInfo.getWindowingMode 是运行时真方
     * 法, 但不在公开 SDK 的编译面里 (javac 看不
     * 见), 故反射读。
     * 路一: 直接对任务对象调 getWindowingMode——
     * 方法查找先 getMethod (公开继承面), 找不到再
     * 沿继承链 getDeclaredMethod + setAccessible
     * (防个别 ROM 把它收成非公开); 解析结果 (含
     * 「确实没有」) 缓存, 不逐轮重查。
     * 路二 (路一对本任务落空时): TaskInfo.config-
     * uration → Configuration.windowConfiguration
     * → WindowConfiguration.getWindowingMode()——
     * 同一份数据的另一条路, 路一被 ROM 改名/摘除
     * 时兜底。
     * 两路全落空回 null, 与合法模式值 (含 0) 分
     * 开, 调用方据此走 bounds 后备判据。 */
    private static Integer windowingModeOf(
            ActivityManager.RunningTaskInfo task) {
        try {
            java.lang.reflect.Method m = sWindowingModeMethod;
            if (m == null && !sWindowingModeMethodMissing) {
                m = findMethod(task.getClass(),
                        "getWindowingMode");
                if (m == null) {
                    sWindowingModeMethodMissing = true;
                } else {
                    sWindowingModeMethod = m;
                }
            }
            if (m != null) {
                Object v = m.invoke(task);
                if (v instanceof Integer) return (Integer) v;
            }
        } catch (Throwable ignored) {
        }
        try {
            Object wc = windowConfigurationOf(task);
            if (wc != null) {
                java.lang.reflect.Method m = sWinCfgModeMethod;
                if (m == null) {
                    m = findMethod(wc.getClass(),
                            "getWindowingMode");
                    if (m != null) sWinCfgModeMethod = m;
                }
                if (m != null) {
                    Object v = m.invoke(wc);
                    if (v instanceof Integer) return (Integer) v;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 沿继承链找无参方法: 先 getMethod (含继承的
     * 公开方法), 再逐层 getDeclaredMethod 并
     * setAccessible。 */
    private static java.lang.reflect.Method findMethod(
            Class<?> cls, String name) {
        try {
            return cls.getMethod(name);
        } catch (Throwable ignored) {
        }
        Class<?> c = cls;
        while (c != null) {
            try {
                java.lang.reflect.Method m =
                        c.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            } catch (Throwable ignored) {
            }
            c = c.getSuperclass();
        }
        return null;
    }

    /** 沿继承链找字段并 setAccessible。 */
    private static java.lang.reflect.Field findField(
            Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null) {
            try {
                java.lang.reflect.Field f =
                        c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (Throwable ignored) {
            }
            c = c.getSuperclass();
        }
        return null;
    }

    /** TaskInfo.configuration → Configuration
     * .windowConfiguration, 任一环落空回 null。 */
    private static Object windowConfigurationOf(
            ActivityManager.RunningTaskInfo task) {
        try {
            java.lang.reflect.Field cf =
                    sTaskConfigurationField;
            if (cf == null) {
                cf = findField(task.getClass(),
                        "configuration");
                if (cf == null) return null;
                sTaskConfigurationField = cf;
            }
            Object cfg = cf.get(task);
            if (cfg == null) return null;
            java.lang.reflect.Field wf =
                    sConfigWindowConfigurationField;
            if (wf == null) {
                wf = findField(cfg.getClass(),
                        "windowConfiguration");
                if (wf == null) return null;
                sConfigWindowConfigurationField = wf;
            }
            return wf.get(cfg);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 任务 bounds (v1192 后备判据的数据源):
     * WindowConfiguration.getBounds() 反射读; 读
     * 不到回 null。只在一腿模式两路全落空时才被
     * judgeTask 调用。 */
    private static android.graphics.Rect taskBoundsOf(
            ActivityManager.RunningTaskInfo task) {
        try {
            Object wc = windowConfigurationOf(task);
            if (wc == null) return null;
            java.lang.reflect.Method m = sWinCfgBoundsMethod;
            if (m == null) {
                m = findMethod(wc.getClass(), "getBounds");
                if (m == null) return null;
                sWinCfgBoundsMethod = m;
            }
            Object v = m.invoke(wc);
            return v instanceof android.graphics.Rect
                    ? (android.graphics.Rect) v : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private boolean isLauncher(String pkg) {
        try {
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            ComponentName resolved = home.resolveActivity(app.getPackageManager());
            return resolved != null && pkg.equals(resolved.getPackageName());
        } catch (Throwable th) {
            return false;
        }
    }

    private boolean isGameApp(String pkg) {
        try {
            if (Build.VERSION.SDK_INT < 26) return false;
            ApplicationInfo info = app.getPackageManager().getApplicationInfo(pkg, 0);
            return info != null && info.category == ApplicationInfo.CATEGORY_GAME;
        } catch (Throwable th) {
            return false;
        }
    }
}
