package com.chenan.flymebobo;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * flymebobo v1014 — 功耗统计（wei 定版，预览已点头）。
 *
 * 口径（wei 定死，不许改）：系统按宿主进程记账，
 * 模块没有自己的电量户头——本类记的是模块自记的
 * **活动量真数**（在各功能干活的单一漏斗处逐件
 * 记账），毫安时只是按下表经验系数换算的**估算**，
 * 页面必须带「估算」标。
 *
 * v1016 落盘重做（修 v1014「数字不跳」）：v1014 用
 * 「文件锁 + 读-改-写」落盘——FileLock 是全仓唯一
 * 一处用法，/sdcard 的 FUSE 不支持文件锁，tryLock
 * 每次抛错被 catch 静默吞掉，每次落盘必败、增量永
 * 远加回内存，页面恒读 0（wei 真机日志 v1015 段实
 * 锤：22:42–22:56 通知/播报/打标事件齐全、零
 * PowerStats 落盘痕迹）。改走本仓已验通的跨进程
 * 文件路（FileLog 同款）：**只追加事件流水**——每
 * 次节流落盘往当日 journal 文件尾追加一行增量，
 * 不加锁、不读改写；页面侧读时聚合（当日 = 当日
 * journal 求和；累计 = base + 未折叠 journal 求
 * 和）。journal 满 8 天由页面打开时折进 base
 * （base 带 folded 标记防重复计），折叠失败留
 * journal 下次再试、绝不丢数。
 *
 * v1019（2.5.8 测试版恢复）：v1016 的落盘重做在
 * 入库前被整套摘除，本版连同全部埋点一并恢复，
 * 并补两处：① 静默进程尾巴——节流判定只在下一次
 * 记账时顺带触发，某进程记完几件就静默时增量会
 * 一直压在内存里；本版在首个未落盘增量出现时武
 * 装一发**一次性延迟落盘**（到间隔边界自触发，
 * 非轮询、非定时器），保证任何增量最迟一个间隔
 * 内必落盘，页面打开必能读到真数。② 页面读取
 * 打 page read 日志（目录+今日/累计八项），与
 * armed/flush 三锚点凑齐全链可观测。
 *
 * v1022 剩余漏记修复（wei 日志 BubbleNotify_24
 * + 16:59 截图实锤：App 进程四漏斗全活、页面今
 * 日 notif=235/aiB=181/wake=1，而 panel/vCnt/
 * vMs 恒 0、累计 total 全 0）：
 * ① **SystemUI 的账落不了盘**：notePanel 与
 * noteVoice 都只在 SystemUI 进程跑（VoiceAn-
 * nouncer 类头注 v994 已写明），而 wei 机器上
 * SystemUI 对全部共享文件路径都被 SELinux 挡
 * （FileLog 四路对 SystemUI 恒零行、同源病）——
 * 三候选目录逐处试写全败、增量永远加回 SystemUI
 * 内存，页面聚合读文件自然恒 0；失败 err 又走
 * FileLog、同样落不进导出文件，所以日志里连错
 * 都看不见。本版改：**非 App 进程不写文件，增
 * 量改走广播中继**（ACTION_STATS，与 VoiceAn-
 * nouncer 的 ACTION_AICY_LOG 中继同路、同已被
 * 真机证明能达）——flush 时把整行增量广播给
 * NS，NS 侧接收器并进 App 进程计数再走原文件
 * 路落盘，合并行在 NS 侧打日志留证。App 进程
 * 本体仍走 v1020 文件路不变。每份增量只走一条
 * 路（本进程文件 or 中继），不双计；中继失败
 * （拿不到宿主 Context/广播异常）才加回内存下
 * 次再试。
 * ② **累计恒 0**：journalDayOf 把文件名长度写
 * 死 30，真实名 "power-journal-yyyy-MM-dd.txt"
 * 是 28——校验永假、函数恒返回 null，readTotal
 * 遍历目录时认不出任何 journal（累计只剩 base
 * +旧 total，两者皆空），foldOldJournals 也同
 * 因从未折过。改按前缀/后缀长度切分、不再写死
 * 总长。
 * ③ **下载恒 0**：埋点本身没错，坏在 NS 调用顺
 * 序——同一帖先 trackSpeed（内部 getOrCreate
 * 已把 Frame 建好）后 onFrame，onFrame 的
 * 「frames 里没有 = 新 key」恒假、noteDownload
 * 永不触发。改 DownloadTracker.Frame 加 framed
 * 标记：首个真帧（不管条目是谁建的）才记一次。
 * ④ armed/首记日志提到每个 note* 入口第一行
 * （try 之前），入口异常另留一条每进程每入口
 * 只打一次的 note err（不吃 1 分钟节流），首败
 * 必见。
 *
 * v1024 最吵应用排行榜并入本账（预览 power-
 * stats-preview 新增「应用通知量」一节、wei 点
 * 头）：NS 在与 noteNotif 同一 Posted 点位顺手
 * 按包名记一笔（noteAppNotif，口径与「处理通
 * 知」总数严丝合缝、含被收纳的）。落盘仍走同
 * 一套 journal 体系：App 进程落盘时把按应用增
 * 量以独立行（app=<包名>;n=<增量>）追加进同
 * 一当日 journal 文件，聚合行解析时自然跳过这
 * 两键、互不干扰；页面侧读 journal 时顺带把
 * app 行并进 Snapshot.apps。累计靠 fold 保真：
 * base 文件新增 apps=<包名>:<数>,… 一段（包名
 * 不含 ;,:= 故编码安全），fold 时 journal 的
 * app 行一并折进 base 的 apps，8 天滚动口径与
 * 六项活动量完全一致。SystemUI 不参与此账（通
 * 知到达只在 NS），不走中继。清零删的还是同
 * 些文件，排行榜数据随之并清（另清内存增量）。
 *
 * v1025 收纳建议态度账：在按应用账上加两列——
 * 点开（noteAppOpened：面板行/药丸点开去打开）
 * 与划掉（noteAppDismissed：面板行左滑、全部清
 * 除里该应用的份）。落盘同路：journal 的 app 行
 * 扩为 app=<包名>;n=<到达>;o=<点开>;d=<划掉>
 * （o/d 可缺省，旧行照读），base 的 apps 段扩为
 * <包名>:<n>:<o>:<d>（o/d 全 0 时仍写两段旧
 * 式，向后兼容）。点开/划掉发生在 SystemUI，随
 * 本类既有中继回 NS 并账（中继行加 appN/appO/
 * appD 段）。判定在 StoreSuggest（近 7 天到达
 * ≥10 且点开率 <10% 才提），本类只记账。
 *
 * v1020 落盘 EACCES 修复（wei 真机日志
 * BubbleNotify_21 v1019 段实锤）：记账漏斗已通
 * （23:28:26 测试通知 Posted 后 5ms 就触发落
 * 盘），但落盘当场 EACCES——失败行进程名
 * com.chenan.flymebobo，即跑 NS 与设置页的 App
 * 进程本体：它在 /sdcard/flymebobo 里**新建**
 * journal 文件被 FUSE 拒（该目录由别的 uid 建、
 * 跨 uid 新建文件不放行），而同进程写早已存在
 * 的 flymebobo_settings.txt 却一直 save ok——
 * 「能续写旧文件、不能建新文件」正是 FileLog 当
 * 年趟过的坑（它的解法是多路冗余 + 文件长存只
 * 追加）。本版照抄 FileLog 打法：候选目录三处
 * （DIR_PUBLIC → App 专属外部目录 → /data/
 * local/tmp），每进程落盘时逐处 mkdirs+追加试
 * 写、**第一处成功即用并缓存**（与 FileLog 的
 * 差别仅在此：日志写多份无妨，账写多份会重复
 * 计，所以一行只落一处）；读侧跨三处聚合，各
 * 进程选路互不连累。另 App 进程在启动/监听连
 * 上/打开统计页时**预建**当日 journal 与 base
 * 空文件（ensureTodayFiles），能建的目录里其
 * 他进程从此只追加不新建。armed 零命中一并
 * 查：本进程首件 armed 行与首次（延迟）落盘的
 * err 行双双不在导出日志里、第二次 err 却在
 * ——与「装后监听重连回放burst 在日志轮转
 * （2MB 删档重建）前就把 armed 打掉、err 又被
 * 60 秒节流压住」的时序吻合；一发性 armed 行
 * 本就脆，本版起 flush 成功/失败行恒带 pid+
 * proc、且每进程首次落盘另补一行 armed（via=
 * flush，走已证能落地的落盘线程），证据不再
 * 是一发性的。
 *
 * 存储：候选目录三处（见上）：power-journal-
 * yyyy-MM-dd.txt 按日流水 + power-base.txt 折
 * 叠底账；v1014 的 power-day-*.txt / power-
 * total.txt 若在，读时一并计入（兼容）。
 *
 * 省电自律：记账只有内存原子累加 + 节流落盘——
 * 增量攒够 30 件或距上次落盘满 15 秒，才在专用
 * 单线程上追加一行。无定时器、无轮询、无 wakelock。
 *
 * 可观测性（v1016）：每进程首次记账打 armed 行
 * （pid+进程名）；每次落盘成功打 flush 行（日+
 * 件数+路径）、失败打 flush err 行（1 分钟节流）；
 * 页面读取打 page read 行（目录+今日/累计八项）。
 * 记账入口自身 fail-open：内部任何异常只留日志、
 * 绝不冒泡进宿主漏斗。
 */
public final class PowerStats {

    // ================= 换算系数（经验值，集中一处） =================

    /** 每处理一条通知的经验耗电（解析+判定+落卡）。 */
    public static final double MAH_PER_NOTIF = 0.009;
    /** 每打开一次面板的经验耗电（建窗+排版+入场动画）。 */
    public static final double MAH_PER_PANEL = 0.030;
    /** 每次 AI 调用的经验耗电（一次网络往返+解析，借道/Key 同价）。 */
    public static final double MAH_PER_AI = 0.100;
    /** 语音播报每实际播放一秒的经验耗电（合成请求+音频播放）。 */
    public static final double MAH_PER_VOICE_SEC = 0.025;
    /** 每无脸唤醒一次 Aicy 的经验耗电（只记敲门本身；
     *  Aicy 醒后自身的耗电记在 Aicy 账上，不算这里）。 */
    public static final double MAH_PER_WAKE = 0.050;
    /** 每受理一条下载的经验耗电（全程进度跟踪摊销）。 */
    public static final double MAH_PER_DOWNLOAD = 0.080;
    /** v1180: 判定实时取证每活跃一秒的经验耗电
     *  （WiFi 扫描 + 基站刷新 + 定位取点 + 蓝牙读
     *  取并行，按整场活跃时长计、与语音每秒同
     *  量级）。取证只在实际发生时记账（见
     *  noteVerdictFetch），不许成为隐形耗电。 */
    public static final double MAH_PER_VFETCH_SEC =
            0.020;

    // ================= 计数快照 =================

    public static final class Snapshot {
        public long notif;
        public long panel;
        public long aiBorrow;
        public long aiKey;
        public long voiceCount;
        public long voiceMs;
        public long wake;
        public long download;
        /** v1180: 判定实时取证账（verdict-fetch）：
         *  次数 + 总耗时 + 四组分耗时（毫秒）。 */
        public long vfCnt;
        public long vfMs;
        public long vfWifiMs;
        public long vfCellMs;
        public long vfGpsMs;
        public long vfBtMs;
        /** 仅 base 文件有意义：已折进 base 的
         *  journal 日期集（防重复计）。 */
        public final Set<String> foldedDays =
                new HashSet<String>();
        /** v1024: 按应用的通知条数（排行榜）。
         *  readDay 只含该日 journal 的 app 行（base
         *  里的 apps 是跨日底账、readDay 本就不并
         *  base，与六项标量同口径）；readTotal =
         *  base.apps + 全部未折 journal 的 app 行。 */
        public final java.util.Map<String, Long> apps =
                new java.util.HashMap<String, Long>();
        /** v1025: 按应用的点开数 / 划掉数（收纳
         *  建议态度账，与 apps 同源同窗聚合）。 */
        public final java.util.Map<String, Long> appOpened =
                new java.util.HashMap<String, Long>();
        public final java.util.Map<String, Long> appDismissed =
                new java.util.HashMap<String, Long>();

        public double estNotifMah() {
            return notif * MAH_PER_NOTIF;
        }

        public double estPanelMah() {
            return panel * MAH_PER_PANEL;
        }

        public double estAiMah() {
            return (aiBorrow + aiKey) * MAH_PER_AI;
        }

        public double estVoiceMah() {
            return voiceMs / 1000.0 * MAH_PER_VOICE_SEC;
        }

        public double estWakeMah() {
            return wake * MAH_PER_WAKE;
        }

        public double estDownloadMah() {
            return download * MAH_PER_DOWNLOAD;
        }

        /** v1180: 取证估算 = 活跃总时长（秒）×
         *  每秒系数。 */
        public double estVerdictFetchMah() {
            return vfMs / 1000.0 * MAH_PER_VFETCH_SEC;
        }

        /** 全算的总估算（含唤醒敲门本身与判定
         *  取证）。 */
        public double estTotalMah() {
            return estNotifMah() + estPanelMah() + estAiMah()
                    + estVoiceMah() + estWakeMah()
                    + estDownloadMah()
                    + estVerdictFetchMah();
        }

        void add(Snapshot o) {
            notif += o.notif;
            panel += o.panel;
            aiBorrow += o.aiBorrow;
            aiKey += o.aiKey;
            voiceCount += o.voiceCount;
            voiceMs += o.voiceMs;
            wake += o.wake;
            download += o.download;
            vfCnt += o.vfCnt;
            vfMs += o.vfMs;
            vfWifiMs += o.vfWifiMs;
            vfCellMs += o.vfCellMs;
            vfGpsMs += o.vfGpsMs;
            vfBtMs += o.vfBtMs;
            for (java.util.Map.Entry<String, Long> e
                    : o.apps.entrySet()) {
                Long old = apps.get(e.getKey());
                apps.put(e.getKey(),
                        (old == null ? 0L : old)
                                + e.getValue());
            }
            mergeAppMap(appOpened, o.appOpened);
            mergeAppMap(appDismissed, o.appDismissed);
        }

        /** v1025: 按应用计数 map 的并账小工具。 */
        static void mergeAppMap(
                java.util.Map<String, Long> dst,
                java.util.Map<String, Long> src) {
            for (java.util.Map.Entry<String, Long> e
                    : src.entrySet()) {
                Long old = dst.get(e.getKey());
                dst.put(e.getKey(),
                        (old == null ? 0L : old)
                                + e.getValue());
            }
        }

        String brief() {
            return "notif=" + notif + ";panel=" + panel
                    + ";aiB=" + aiBorrow + ";aiK=" + aiKey
                    + ";vCnt=" + voiceCount + ";vMs=" + voiceMs
                    + ";wake=" + wake + ";dl=" + download
                    + ";vfCnt=" + vfCnt + ";vfMs=" + vfMs
                    + ";vfW=" + vfWifiMs + ";vfC=" + vfCellMs
                    + ";vfG=" + vfGpsMs + ";vfB=" + vfBtMs;
        }
    }

    // ================= 内存增量（本进程） =================

    private static final AtomicLong D_NOTIF = new AtomicLong();
    private static final AtomicLong D_PANEL = new AtomicLong();
    private static final AtomicLong D_AI_BORROW = new AtomicLong();
    private static final AtomicLong D_AI_KEY = new AtomicLong();
    private static final AtomicLong D_VOICE_CNT = new AtomicLong();
    private static final AtomicLong D_VOICE_MS = new AtomicLong();
    private static final AtomicLong D_WAKE = new AtomicLong();
    private static final AtomicLong D_DOWNLOAD = new AtomicLong();
    /** v1180: 判定取证增量（次数/总耗时/四组分耗时）。 */
    private static final AtomicLong D_VF_CNT = new AtomicLong();
    private static final AtomicLong D_VF_MS = new AtomicLong();
    private static final AtomicLong D_VF_W = new AtomicLong();
    private static final AtomicLong D_VF_C = new AtomicLong();
    private static final AtomicLong D_VF_G = new AtomicLong();
    private static final AtomicLong D_VF_B = new AtomicLong();
    private static final AtomicLong PENDING = new AtomicLong();

    /** v1024: 按应用待落盘增量（排行榜）。只在
     *  NS（App 进程）被 noteAppNotif 喂，随本体
     *  落盘同路抽干进当日 journal 的 app 行。 */
    private static final java.util.concurrent
            .ConcurrentHashMap<String, AtomicLong>
            APP_DELTAS =
            new java.util.concurrent.ConcurrentHashMap
                    <String, AtomicLong>();

    /** v1025: 按应用的点开/划掉待落盘增量（收纳
     *  建议态度账）。点开/划掉发生在 SystemUI，随
     *  flushSync 的中继路回 NS 并账（见 addRemote-
     *  Line 的 appO/appD 段）；NS 本进程发生的
     *  （无，点开/划掉都在 SystemUI）也走同一抽
     *  干路进 journal，三 map 统一处理。 */
    private static final java.util.concurrent
            .ConcurrentHashMap<String, AtomicLong>
            APP_OPEN_DELTAS =
            new java.util.concurrent.ConcurrentHashMap
                    <String, AtomicLong>();
    private static final java.util.concurrent
            .ConcurrentHashMap<String, AtomicLong>
            APP_DISMISS_DELTAS =
            new java.util.concurrent.ConcurrentHashMap
                    <String, AtomicLong>();

    private static volatile long lastFlushMs = 0L;
    private static volatile String deltaDay = null;

    private static final long FLUSH_INTERVAL_MS = 15000L;
    private static final long FLUSH_BATCH = 30L;

    private static final AtomicBoolean ARMED =
            new AtomicBoolean(false);
    private static volatile long lastErrLogMs = 0L;

    private static final ExecutorService FLUSH_EXEC =
            Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "power-stats-flush");
                t.setDaemon(true);
                return t;
            });

    /** v1019: 一次性延迟落盘的调度器（只在有未落盘
     *  增量时武装一发，到点自清，不是轮询）。 */
    private static final java.util.concurrent
            .ScheduledExecutorService FLUSH_SCHED =
            Executors.newSingleThreadScheduledExecutor(
                    r -> {
                        Thread t = new Thread(r,
                                "power-stats-flush-delayed");
                        t.setDaemon(true);
                        return t;
                    });
    private static final AtomicBoolean DELAYED_ARMED =
            new AtomicBoolean(false);

    private PowerStats() {
    }

    // ================= 日志（fail-open 的底线） =================

    private static void logI(String msg) {
        try {
            FileLog.i(msg);
        } catch (Throwable ignored) {
        }
    }

    /** 失败日志 1 分钟节流，防落盘必败时刷屏。 */
    private static void logErr(String what, Throwable t) {
        long now = System.currentTimeMillis();
        if (now - lastErrLogMs < 60000L) {
            return;
        }
        lastErrLogMs = now;
        logI("PowerStats " + what + " err " + t);
    }

    private static volatile String cachedProc;

    /** 本进程名（/proc/self/cmdline，读一次缓存；
     *  与 FileLog.processName 同法）。 */
    private static String procName() {
        String p = cachedProc;
        if (p != null) {
            return p;
        }
        p = "?";
        try {
            byte[] buf = new byte[128];
            FileInputStream in = new FileInputStream(
                    "/proc/self/cmdline");
            int n;
            try {
                n = in.read(buf);
            } finally {
                in.close();
            }
            if (n > 0) {
                int end = 0;
                while (end < n && buf[end] != 0) {
                    end++;
                }
                String s = new String(buf, 0, end, "UTF-8");
                if (!s.isEmpty()) {
                    p = s;
                    cachedProc = p;
                }
            }
        } catch (Throwable ignored) {
        }
        return p;
    }

    /** 每进程首次记账打一行 armed（pid+进程名），
     *  证明埋点在本进程真跑起来了。 */
    private static void armOnce() {
        if (!ARMED.compareAndSet(false, true)) {
            return;
        }
        logI("PowerStats armed pid="
                + android.os.Process.myPid()
                + " proc=" + procName());
    }

    /** v1020: 落盘线程侧的 armed 补行标记——记账
     *  侧的一发性 armed 行可能丢在装后 burst/日志
     *  轮转里（v1019 真机实锤），故每进程首次落
     *  盘时在 flush 路上再补一行（这条路已证能落
     *  进日志），且 flush 成功/失败行从此恒带
     *  pid+proc，证据不再一发性。 */
    private static final AtomicBoolean FLUSH_ARMED =
            new AtomicBoolean(false);

    private static void armOnFlush() {
        if (!FLUSH_ARMED.compareAndSet(false, true)) {
            return;
        }
        logI("PowerStats armed pid="
                + android.os.Process.myPid()
                + " proc=" + procName()
                + " via=flush");
    }

    // ================= 存储目录（v1020 多路） =================

    /** 候选存储目录（FileLog 多路冗余同款，顺序
     *  即优先级）：① DIR_PUBLIC 历史老家，特权进
     *  程能建、旧数据在此；② App 专属外部目录，
     *  FileLog v158 实锤「本 App 进程恒可写」；
     *  ③ /data/local/tmp，FileLog 主路、世界可
     *  写（个别进程被 SELinux 挡，试写吸收）。 */
    private static String[] storeDirs() {
        return new String[]{
                SettingsStore.DIR_PUBLIC,
                SettingsStore.EXT_DIR,
                "/data/local/tmp",
        };
    }

    /** 本进程已选中的可写目录（首次落盘逐处试
     *  出来后缓存；缓存处失效时重扫）。 */
    private static volatile String writeDir;

    /** App 进程预建（v1020）：在每个候选目录里
     *  把当日 journal 与 base 空文件先建好（能建
     *  的目录里，其他进程从此只追加不新建——跨
     *  uid 新建正是 EACCES 的根）。全程 best-
     *  effort：建不出就跳过，本进程落盘还有选路
     *  兜底。由 MainActivity.onCreate / NS
     *  onListenerConnected / 统计页 onCreate 调。 */
    public static void ensureTodayFiles() {
        try {
            String today = todayStr();
            for (String d : storeDirs()) {
                try {
                    File dir = new File(d);
                    if (!dir.isDirectory()) {
                        //noinspection ResultOfMethodCallIgnored
                        dir.mkdirs();
                    }
                    File jf = new File(dir,
                            "power-journal-" + today
                                    + ".txt");
                    if (!jf.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        jf.createNewFile();
                    }
                    File bf = new File(dir,
                            "power-base.txt");
                    if (!bf.exists()) {
                        //noinspection ResultOfMethodCallIgnored
                        bf.createNewFile();
                    }
                } catch (Throwable ignored) {
                    // 这一处建不出不连累别处。
                }
            }
        } catch (Throwable ignored) {
        }
    }

    // ================= 记账入口（各漏斗调用） =================
    // 每个入口自身 fail-open：内部异常只留日志，
    // 绝不冒泡进宿主漏斗（通知到达/播报交付等）。
    // v1022: armed 打点提到入口第一行（try 之前、
    // 任何可抛代码之前）；入口异常除走节流 logErr
    // 外，另留一条「每进程每入口只打一次」的
    // note err——首败必见、不被 1 分钟节流吞掉。

    /** 已打过首败日志的入口名（每进程一份）。 */
    private static final java.util.Set<String>
            NOTE_ERR_LOGGED =
            java.util.Collections.synchronizedSet(
                    new java.util.HashSet<String>());

    private static void noteErr(String entry,
            Throwable t) {
        if (NOTE_ERR_LOGGED.add(entry)) {
            logI("PowerStats note err entry=" + entry
                    + " pid="
                    + android.os.Process.myPid()
                    + " proc=" + procName()
                    + " " + t);
        }
        logErr("note", t);
    }

    public static void noteNotif() {
        armOnce();
        try {
            D_NOTIF.incrementAndGet();
            bumped();
        } catch (Throwable t) {
            noteErr("notif", t);
        }
    }

    /** v1024: 按应用记一笔（排行榜）。与 noteNotif
     *  在同一 Posted 点位调用、口径一致（含被收
     *  纳的）。不单独驱动落盘节流——同点的
     *  noteNotif 已经 bumped()，增量随最近一次本
     *  体落盘同路抽干；本入口只在 NS（App 进
     *  程）跑，不走中继。 */
    public static void noteAppNotif(String pkg) {
        armOnce();
        try {
            if (pkg == null || pkg.isEmpty()) {
                return;
            }
            AtomicLong a = APP_DELTAS.get(pkg);
            if (a == null) {
                APP_DELTAS.putIfAbsent(pkg,
                        new AtomicLong());
                a = APP_DELTAS.get(pkg);
            }
            if (a != null) {
                a.incrementAndGet();
            }
        } catch (Throwable t) {
            noteErr("appNotif", t);
        }
    }

    /** 往一张按应用增量表里记 n 笔（取格+累加，
     *  note* 入口与中继并账共用）。 */
    private static void bumpAppMap(
            java.util.concurrent.ConcurrentHashMap
                    <String, AtomicLong> map,
            String pkg, long n) {
        if (pkg == null || pkg.isEmpty() || n <= 0) {
            return;
        }
        AtomicLong a = map.get(pkg);
        if (a == null) {
            map.putIfAbsent(pkg, new AtomicLong());
            a = map.get(pkg);
        }
        if (a != null) {
            a.addAndGet(n);
        }
    }

    /** 某张按应用增量表里有没有未落盘的数。 */
    private static boolean appMapHasAny(
            java.util.concurrent.ConcurrentHashMap
                    <String, AtomicLong> map) {
        for (AtomicLong a : map.values()) {
            if (a.get() > 0) {
                return true;
            }
        }
        return false;
    }

    /** 抽干一张按应用增量表（落盘时调）：返回
     *  包名→本批增量（只含 >0 的）。 */
    private static java.util.Map<String, Long>
            drainAppMap(
                    java.util.concurrent.ConcurrentHashMap
                            <String, AtomicLong> map) {
        java.util.Map<String, Long> out =
                new java.util.HashMap<String, Long>();
        for (java.util.Map.Entry<String, AtomicLong> e
                : map.entrySet()) {
            long v = e.getValue().getAndSet(0);
            if (v > 0) {
                out.put(e.getKey(), v);
            }
        }
        return out;
    }

    /** 落盘/中继全败时把抽干的增量原样加回（与
     *  reAdd 同口径，绝不静默丢）。 */
    private static void restoreAppMap(
            java.util.concurrent.ConcurrentHashMap
                    <String, AtomicLong> map,
            java.util.Map<String, Long> m) {
        if (m == null) {
            return;
        }
        for (java.util.Map.Entry<String, Long> e
                : m.entrySet()) {
            bumpAppMap(map, e.getKey(), e.getValue());
        }
    }

    /** 抽干按应用到达增量（排行榜，落盘时调）。 */
    private static java.util.Map<String, Long>
            drainAppDeltas() {
        return drainAppMap(APP_DELTAS);
    }

    /** 落盘全败时把按应用到达增量原样加回。 */
    private static void restoreAppDeltas(
            java.util.Map<String, Long> m) {
        restoreAppMap(APP_DELTAS, m);
    }

    /** v1025: 按应用记一笔点开（收纳建议态度账）。
     *  调用点在 BubbleWindow 的打开漏斗（面板行/
     *  药丸点开），跑在 SystemUI——随 flushSync
     *  中继回 NS 并账落盘。口径：用户点该应用的
     *  通知/药丸/面板行去打开才记，程序性移除不
     *  经这些漏斗、天然不记。 */
    public static void noteAppOpened(String pkg) {
        armOnce();
        try {
            if (pkg == null || pkg.isEmpty()) {
                return;
            }
            bumpAppMap(APP_OPEN_DELTAS, pkg, 1);
            bumped();
        } catch (Throwable t) {
            noteErr("appOpened", t);
        }
    }

    /** v1025: 按应用记一笔划掉（面板行左滑、全部
     *  清除里该应用的份）。n 版供全部清除批量记。 */
    public static void noteAppDismissed(String pkg) {
        noteAppDismissedN(pkg, 1);
    }

    public static void noteAppDismissedN(String pkg,
            long n) {
        armOnce();
        try {
            if (pkg == null || pkg.isEmpty() || n <= 0) {
                return;
            }
            bumpAppMap(APP_DISMISS_DELTAS, pkg, n);
            bumped();
        } catch (Throwable t) {
            noteErr("appDismissed", t);
        }
    }

    public static void notePanel() {
        armOnce();
        try {
            D_PANEL.incrementAndGet();
            bumped();
        } catch (Throwable t) {
            noteErr("panel", t);
        }
    }

    public static void noteAiBorrow() {
        armOnce();
        try {
            D_AI_BORROW.incrementAndGet();
            bumped();
        } catch (Throwable t) {
            noteErr("aiBorrow", t);
        }
    }

    public static void noteAiKey() {
        armOnce();
        try {
            D_AI_KEY.incrementAndGet();
            bumped();
        } catch (Throwable t) {
            noteErr("aiKey", t);
        }
    }

    /** 一次播报真出声后记：次数 +1、实际播放毫秒累加。 */
    public static void noteVoice(long playedMs) {
        armOnce();
        try {
            D_VOICE_CNT.incrementAndGet();
            if (playedMs > 0) {
                D_VOICE_MS.addAndGet(playedMs);
            }
            bumped();
        } catch (Throwable t) {
            noteErr("voice", t);
        }
    }

    public static void noteWake() {
        armOnce();
        try {
            D_WAKE.incrementAndGet();
            bumped();
        } catch (Throwable t) {
            noteErr("wake", t);
        }
    }

    public static void noteDownload() {
        armOnce();
        try {
            D_DOWNLOAD.incrementAndGet();
            bumped();
        } catch (Throwable t) {
            noteErr("download", t);
        }
    }

    /** v1180: 一次判定实时取证落账（verdict-
     *  fetch）：次数 +1、四组各自耗时累加（总耗
     *  时 = 四组之和的墙钟口径由调用方给 msTotal
     *  单记 vfMs——四组并行跑，vfMs 记整场活跃时
     *  长、不按组相加冒充）。只在取证实际发生时
     *  由 VoiceAnnouncer 取证段调用；合并/跳过不
     *  记。落点：journal 行 vfCnt/vfMs/vfW/vfC/
     *  vfG/vfB 六键，功耗页「判定取证」行可见。 */
    public static void noteVerdictFetch(long msTotal,
            long msWifi, long msCell, long msGps,
            long msBt) {
        armOnce();
        try {
            D_VF_CNT.incrementAndGet();
            if (msTotal > 0) {
                D_VF_MS.addAndGet(msTotal);
            }
            if (msWifi > 0) {
                D_VF_W.addAndGet(msWifi);
            }
            if (msCell > 0) {
                D_VF_C.addAndGet(msCell);
            }
            if (msGps > 0) {
                D_VF_G.addAndGet(msGps);
            }
            if (msBt > 0) {
                D_VF_B.addAndGet(msBt);
            }
            bumped();
        } catch (Throwable t) {
            noteErr("vfetch", t);
        }
    }

    /** 每次记账后的节流判定：跨日先冲旧日增量；
     *  攒够批量或满间隔才排一次落盘（异步，调用
     *  线程不等）。这次不落的，武装一发一次性延迟
     *  落盘兜住静默尾巴（v1019）。 */
    private static void bumped() {
        long pending = PENDING.incrementAndGet();
        String today = todayStr();
        if (deltaDay == null) {
            deltaDay = today;
        }
        boolean dayRolled = !today.equals(deltaDay);
        long now = System.currentTimeMillis();
        if (dayRolled || pending >= FLUSH_BATCH
                || (pending > 0
                        && now - lastFlushMs >= FLUSH_INTERVAL_MS)) {
            scheduleFlush();
        } else if (pending > 0) {
            armDelayedFlush(now);
        }
    }

    /** 武装一发一次性延迟落盘：在上次落盘满一个
     *  间隔的时刻自触发 flushSync（无增量时它自
     *  然空转）。已武装则不重复排。进程若在此之
     *  前被杀，未落盘的少量增量随之丢失——量级
     *  是「最后一个间隔内的几件」，与 v1014 口径
     *  一致（勤落盘压漏记，不追求零丢失）。 */
    private static void armDelayedFlush(long now) {
        if (!DELAYED_ARMED.compareAndSet(false, true)) {
            return;
        }
        long delay = lastFlushMs + FLUSH_INTERVAL_MS - now;
        if (delay < 1000L) {
            delay = 1000L;
        }
        try {
            FLUSH_SCHED.schedule(new Runnable() {
                @Override
                public void run() {
                    DELAYED_ARMED.set(false);
                    flushSync();
                }
            }, delay, java.util.concurrent.TimeUnit
                    .MILLISECONDS);
        } catch (Throwable t) {
            DELAYED_ARMED.set(false);
            logErr("armDelayed", t);
        }
    }

    /** 页面打开时调一次：把本进程手头增量先冲掉。
     *  其他进程（SystemUI 等）的增量按各自节流随
     *  后追加进各自选中的候选目录的 journal，页面
     *  读取时跨目录聚合，重进即见。 */
    public static void flushNow() {
        scheduleFlush();
    }

    private static void scheduleFlush() {
        try {
            FLUSH_EXEC.execute(new Runnable() {
                @Override
                public void run() {
                    flushSync();
                }
            });
        } catch (Throwable t) {
            logErr("schedule", t);
        }
    }

    // ================= 跨进程中继（v1022） =================

    /** 增量中继广播（NS 侧 ensureAgentSwapPusher
     *  的接收器收）：非 App 进程（SystemUI 等）的
     *  增量整行发来，并进 App 进程计数后由它落盘。
     *  与 ACTION_AICY_LOG 同路、同命名法。 */
    public static final String ACTION_STATS =
            "com.chenan.flymebobo.POWER_STATS";

    /** 本进程是不是 App 进程本体（NS/设置页所在）。 */
    private static boolean isAppProcess() {
        return "com.chenan.flymebobo".equals(procName());
    }

    private static volatile android.content.Context
            hostCtx;

    /** 宿主进程的 Application Context（反射
     *  ActivityThread，与 FileLog.versionTag 同
     *  法）——中继广播的发送凭据，本类在 SystemUI
     *  等宿主进程里没有现成 Context 可用。 */
    private static android.content.Context
            hostContext() {
        android.content.Context c = hostCtx;
        if (c != null) {
            return c;
        }
        try {
            Class<?> at = Class.forName(
                    "android.app.ActivityThread");
            Object app = at.getMethod(
                    "currentApplication").invoke(null);
            if (app instanceof android.content.Context) {
                c = (android.content.Context) app;
                hostCtx = c;
            }
        } catch (Throwable ignored) {
        }
        return c;
    }

    /** 把一整行增量广播给 App 进程（定向包名，
     *  VoiceAnnouncer 中继同款）。发送成功返回
     *  true；拿不到 Context 或广播异常返回 false，
     *  调用方把增量加回内存下次再试。 */
    private static boolean relayLine(String line) {
        try {
            android.content.Context ctx = hostContext();
            if (ctx == null) {
                return false;
            }
            android.content.Intent it =
                    new android.content.Intent(
                            ACTION_STATS);
            it.setPackage("com.chenan.flymebobo");
            it.putExtra("line", line);
            ctx.sendBroadcast(it);
            return true;
        } catch (Throwable t) {
            logErr("relay", t);
            return false;
        }
    }

    /** NS 侧接收器调（只应在 App 进程跑）：把别
     *  的进程中继来的整行增量并进本进程计数，并
     *  打一行 merged 日志留证（SystemUI 侧的
     *  armed/flush 在导出日志里不可见，这行就是
     *  它们到达的证据）。解析口径与 readJournal
     *  同（ts/pid/proc 等未知键自然忽略）。 */
    public static void addRemoteLine(String line) {
        if (line == null) {
            return;
        }
        try {
            long nNotif = 0, nPanel = 0, nAiB = 0,
                    nAiK = 0, nVCnt = 0, nVMs = 0,
                    nWake = 0, nDl = 0;
            long nVfCnt = 0, nVfMs = 0, nVfW = 0,
                    nVfC = 0, nVfG = 0, nVfB = 0;
            String pid = "?", proc = "?";
            // v1025: 中继行里的按应用段（appN/appO/
            // appD=<包名>:<数>）——值里带 ':'，赶在
            // parseLong 之前摘出来并进本进程增量表。
            boolean hasAppSeg = false;
            for (String part : line.trim().split(";")) {
                int eq = part.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String k = part.substring(0, eq).trim();
                String raw = part.substring(eq + 1)
                        .trim();
                if ("pid".equals(k)) {
                    pid = raw;
                    continue;
                }
                if ("proc".equals(k)) {
                    proc = raw;
                    continue;
                }
                if ("appN".equals(k) || "appO".equals(k)
                        || "appD".equals(k)) {
                    int colon = raw.lastIndexOf(':');
                    if (colon > 0) {
                        try {
                            long cnt = Long.parseLong(
                                    raw.substring(colon + 1)
                                            .trim());
                            String ap = raw.substring(0,
                                    colon).trim();
                            if (cnt > 0 && !ap.isEmpty()) {
                                if ("appN".equals(k)) {
                                    bumpAppMap(APP_DELTAS,
                                            ap, cnt);
                                } else if ("appO"
                                        .equals(k)) {
                                    bumpAppMap(
                                            APP_OPEN_DELTAS,
                                            ap, cnt);
                                } else {
                                    bumpAppMap(
                                            APP_DISMISS_DELTAS,
                                            ap, cnt);
                                }
                                hasAppSeg = true;
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                    continue;
                }
                long v;
                try {
                    v = Long.parseLong(raw);
                } catch (Throwable e) {
                    continue;
                }
                switch (k) {
                    case "notif": nNotif = v; break;
                    case "panel": nPanel = v; break;
                    case "aiB": nAiB = v; break;
                    case "aiK": nAiK = v; break;
                    case "vCnt": nVCnt = v; break;
                    case "vMs": nVMs = v; break;
                    case "wake": nWake = v; break;
                    case "dl": nDl = v; break;
                    case "vfCnt": nVfCnt = v; break;
                    case "vfMs": nVfMs = v; break;
                    case "vfW": nVfW = v; break;
                    case "vfC": nVfC = v; break;
                    case "vfG": nVfG = v; break;
                    case "vfB": nVfB = v; break;
                    default: break;
                }
            }
            if (nNotif + nPanel + nAiB + nAiK + nVCnt
                    + nWake + nDl + nVfCnt <= 0
                    && nVMs <= 0 && nVfMs <= 0
                    && !hasAppSeg) {
                return;
            }
            D_NOTIF.addAndGet(nNotif);
            D_PANEL.addAndGet(nPanel);
            D_AI_BORROW.addAndGet(nAiB);
            D_AI_KEY.addAndGet(nAiK);
            D_VOICE_CNT.addAndGet(nVCnt);
            D_VOICE_MS.addAndGet(nVMs);
            D_WAKE.addAndGet(nWake);
            D_DOWNLOAD.addAndGet(nDl);
            D_VF_CNT.addAndGet(nVfCnt);
            D_VF_MS.addAndGet(nVfMs);
            D_VF_W.addAndGet(nVfW);
            D_VF_C.addAndGet(nVfC);
            D_VF_G.addAndGet(nVfG);
            D_VF_B.addAndGet(nVfB);
            logI("PowerStats relay merged from pid="
                    + pid + " proc=" + proc
                    + " [notif=" + nNotif
                    + ";panel=" + nPanel
                    + ";aiB=" + nAiB
                    + ";aiK=" + nAiK
                    + ";vCnt=" + nVCnt
                    + ";vMs=" + nVMs
                    + ";wake=" + nWake
                    + ";dl=" + nDl
                    + ";vfCnt=" + nVfCnt
                    + ";vfMs=" + nVfMs + "]");
            bumped();
        } catch (Throwable t) {
            logErr("relayMerge", t);
        }
    }

    /** 落盘/中继全败时把已抽干的增量原样加回。 */
    private static void reAdd(long nNotif, long nPanel,
            long nAiB, long nAiK, long nVCnt,
            long nVMs, long nWake, long nDl) {
        D_NOTIF.addAndGet(nNotif);
        D_PANEL.addAndGet(nPanel);
        D_AI_BORROW.addAndGet(nAiB);
        D_AI_KEY.addAndGet(nAiK);
        D_VOICE_CNT.addAndGet(nVCnt);
        D_VOICE_MS.addAndGet(nVMs);
        D_WAKE.addAndGet(nWake);
        D_DOWNLOAD.addAndGet(nDl);
    }

    /** v1180: 取证增量全败加回（与 reAdd 分开，
     *  免动老签名两处调用点）。 */
    private static void reAddVf(long nVfCnt,
            long nVfMs, long nVfW, long nVfC,
            long nVfG, long nVfB) {
        D_VF_CNT.addAndGet(nVfCnt);
        D_VF_MS.addAndGet(nVfMs);
        D_VF_W.addAndGet(nVfW);
        D_VF_C.addAndGet(nVfC);
        D_VF_G.addAndGet(nVfG);
        D_VF_B.addAndGet(nVfB);
    }

    /** 真落盘（v1016）：把本进程增量按其归属日
     *  （deltaDay）**追加一行**到当日 journal 文件
     *  ——不加锁、不读改写（v1014 的 FileLock 路在
     *  /sdcard FUSE 上必败，是「数字不跳」的根）。
     *  v1020：落盘目录改 FileLog 多路打法——候选
     *  目录逐处 mkdirs+追加试写，第一处成功即用
     *  并缓存（一行只落一处，防重复计）；全败才
     *  把增量原样加回 + err 日志（点名试过的目录
     *  与本进程 pid/proc），下次记账或打开页面再
     *  冲，绝不静默丢。各进程独立选路，一个进程
     *  写不进某目录不连累其他进程。 */
    private static synchronized void flushSync() {
        String day = deltaDay;
        if (day == null) {
            day = todayStr();
            deltaDay = day;
        }
        long nNotif = D_NOTIF.getAndSet(0);
        long nPanel = D_PANEL.getAndSet(0);
        long nAiB = D_AI_BORROW.getAndSet(0);
        long nAiK = D_AI_KEY.getAndSet(0);
        long nVCnt = D_VOICE_CNT.getAndSet(0);
        long nVMs = D_VOICE_MS.getAndSet(0);
        long nWake = D_WAKE.getAndSet(0);
        long nDl = D_DOWNLOAD.getAndSet(0);
        long nVfCnt = D_VF_CNT.getAndSet(0);
        long nVfMs = D_VF_MS.getAndSet(0);
        long nVfW = D_VF_W.getAndSet(0);
        long nVfC = D_VF_C.getAndSet(0);
        long nVfG = D_VF_G.getAndSet(0);
        long nVfB = D_VF_B.getAndSet(0);
        long total = nNotif + nPanel + nAiB + nAiK + nVCnt
                + nWake + nDl + nVfCnt;
        // v1024: 按应用增量可能比同帖的 notif 增量
        // 晚一拍落袋（noteNotif 先行触发的落盘已把
        // 标量抽干）——只要应用账非空就不许空冲
        // 早退，跟着本次一并落盘。
        boolean hasAppDelta = appMapHasAny(APP_DELTAS)
                || appMapHasAny(APP_OPEN_DELTAS)
                || appMapHasAny(APP_DISMISS_DELTAS);
        if (total <= 0 && nVMs <= 0 && nVfMs <= 0
                && !hasAppDelta) {
            PENDING.set(0);
            lastFlushMs = System.currentTimeMillis();
            // 跨日空冲也要把归属日推进到今天。
            deltaDay = todayStr();
            return;
        }
        armOnFlush();
        String line = "ts=" + System.currentTimeMillis()
                + ";pid=" + android.os.Process.myPid()
                + ";notif=" + nNotif
                + ";panel=" + nPanel
                + ";aiB=" + nAiB
                + ";aiK=" + nAiK
                + ";vCnt=" + nVCnt
                + ";vMs=" + nVMs
                + ";wake=" + nWake
                + ";dl=" + nDl
                + ";vfCnt=" + nVfCnt
                + ";vfMs=" + nVfMs
                + ";vfW=" + nVfW
                + ";vfC=" + nVfC
                + ";vfG=" + nVfG
                + ";vfB=" + nVfB + "\n";
        // v1022: 非 App 进程（SystemUI 等）对三候选
        // 目录全被 SELinux 挡（v1020 的多路文件法在
        // 它身上无路可走）——不写文件，整行增量改走
        // 广播中继给 NS 并账落盘。每份增量只走这一
        // 条路，不双计；中继失败才加回内存下次再试。
        if (!isAppProcess()) {
            // v1025: 按应用三账（到达在本进程恒空、
            // 点开/划掉是主力）随同一发中继走，段格
            // 式 appN/appO/appD=<包名>:<数>，NS 侧
            // addRemoteLine 摘段并账。中继失败三账
            // 与标量一并加回，下次再试。
            java.util.Map<String, Long> rAppN =
                    drainAppDeltas();
            java.util.Map<String, Long> rAppO =
                    drainAppMap(APP_OPEN_DELTAS);
            java.util.Map<String, Long> rAppD =
                    drainAppMap(APP_DISMISS_DELTAS);
            StringBuilder relaySb = new StringBuilder(
                    line.trim());
            java.util.Set<String> rPkgs =
                    new java.util.HashSet<String>();
            rPkgs.addAll(rAppN.keySet());
            rPkgs.addAll(rAppO.keySet());
            rPkgs.addAll(rAppD.keySet());
            for (String p : rPkgs) {
                Long av = rAppN.get(p);
                if (av != null && av.longValue() > 0) {
                    relaySb.append(";appN=").append(p)
                            .append(':')
                            .append(av.longValue());
                }
                Long ov = rAppO.get(p);
                if (ov != null && ov.longValue() > 0) {
                    relaySb.append(";appO=").append(p)
                            .append(':')
                            .append(ov.longValue());
                }
                Long dv = rAppD.get(p);
                if (dv != null && dv.longValue() > 0) {
                    relaySb.append(";appD=").append(p)
                            .append(':')
                            .append(dv.longValue());
                }
            }
            relaySb.append(";proc=").append(procName());
            if (relayLine(relaySb.toString())) {
                PENDING.set(0);
                lastFlushMs =
                        System.currentTimeMillis();
                deltaDay = todayStr();
                logI("PowerStats flush day=" + day
                        + " items=" + total
                        + " vMs=" + nVMs
                        + " vfMs=" + nVfMs
                        + " pid="
                        + android.os.Process.myPid()
                        + " proc=" + procName()
                        + " file=relay");
            } else {
                reAdd(nNotif, nPanel, nAiB, nAiK,
                        nVCnt, nVMs, nWake, nDl);
                reAddVf(nVfCnt, nVfMs, nVfW, nVfC,
                        nVfG, nVfB);
                restoreAppDeltas(rAppN);
                restoreAppMap(APP_OPEN_DELTAS, rAppO);
                restoreAppMap(APP_DISMISS_DELTAS,
                        rAppD);
                logErr("flush-relay pid="
                        + android.os.Process.myPid()
                        + " proc=" + procName(),
                        new RuntimeException(
                                "relay failed"
                                        + " (no ctx?)"));
            }
            return;
        }
        String fileName = "power-journal-" + day + ".txt";
        // v1024: 按应用增量随本体同批落盘——抽干
        // 后拼成 app=<包名>;n=<增量> 独立行，跟在
        // 聚合行后面一次写出（同一文件、同一
        // sync）；全败时与标量增量一并加回。
        // v1025: 行内加 o=<点开>;d=<划掉> 两键
        // （三账并集逐包一行，缺的键写 0、读侧按
        // 键摘取，旧行只有 n 照读）。
        java.util.Map<String, Long> appDrained =
                drainAppDeltas();
        java.util.Map<String, Long> appOpenedDrained =
                drainAppMap(APP_OPEN_DELTAS);
        java.util.Map<String, Long> appDismissDrained =
                drainAppMap(APP_DISMISS_DELTAS);
        StringBuilder payload =
                new StringBuilder(line);
        java.util.Set<String> appPkgs =
                new java.util.TreeSet<String>();
        appPkgs.addAll(appDrained.keySet());
        appPkgs.addAll(appOpenedDrained.keySet());
        appPkgs.addAll(appDismissDrained.keySet());
        for (String p : appPkgs) {
            Long av = appDrained.get(p);
            Long ov = appOpenedDrained.get(p);
            Long dv = appDismissDrained.get(p);
            payload.append("app=").append(p)
                    .append(";n=")
                    .append(av == null ? 0L
                            : av.longValue())
                    .append(";o=")
                    .append(ov == null ? 0L
                            : ov.longValue())
                    .append(";d=")
                    .append(dv == null ? 0L
                            : dv.longValue())
                    .append('\n');
        }
        // 试写次序：本进程缓存的可写目录优先，其
        // 余候选按优先级补上（FileLog writeTo 同
        // 款：mkdirs 补齐 + 追加模式 + 逐处吞错）。
        java.util.List<String> tries =
                new java.util.ArrayList<String>();
        String cached = writeDir;
        if (cached != null) {
            tries.add(cached);
        }
        for (String d : storeDirs()) {
            if (!d.equals(cached)) {
                tries.add(d);
            }
        }
        String okDir = null;
        Throwable lastErr = null;
        for (String d : tries) {
            try {
                File dir = new File(d);
                if (!dir.isDirectory()) {
                    //noinspection ResultOfMethodCallIgnored
                    dir.mkdirs();
                }
                File jf = new File(dir, fileName);
                FileOutputStream out =
                        new FileOutputStream(jf, true);
                try {
                    out.write(payload.toString()
                            .getBytes("UTF-8"));
                    out.getFD().sync();
                } finally {
                    out.close();
                }
                okDir = d;
                break;
            } catch (Throwable t) {
                lastErr = t;
                // 这一处写不进换下一处，不连累别处。
            }
        }
        if (okDir != null) {
            writeDir = okDir;
            PENDING.set(0);
            lastFlushMs = System.currentTimeMillis();
            deltaDay = todayStr();
            logI("PowerStats flush day=" + day
                    + " items=" + total
                    + " vMs=" + nVMs
                    + " vfMs=" + nVfMs
                    + " pid=" + android.os.Process.myPid()
                    + " proc=" + procName()
                    + " file=" + okDir + "/" + fileName);
        } else {
            // 全处写不进：增量加回，下次记账/打开
            // 页面再冲；err 点名试过的目录与进程。
            reAdd(nNotif, nPanel, nAiB, nAiK,
                    nVCnt, nVMs, nWake, nDl);
            reAddVf(nVfCnt, nVfMs, nVfW, nVfC,
                    nVfG, nVfB);
            restoreAppDeltas(appDrained);
            restoreAppMap(APP_OPEN_DELTAS,
                    appOpenedDrained);
            restoreAppMap(APP_DISMISS_DELTAS,
                    appDismissDrained);
            logErr("flush pid="
                    + android.os.Process.myPid()
                    + " proc=" + procName()
                    + " dirs=" + tries, lastErr);
        }
    }

    // ================= 读取（页面用，聚合） =================

    /** 某日活动量 = 各候选目录里 v1014 旧日文件
     *  （若在） + 当日 journal 逐行求和（v1020 跨
     *  目录聚合）。某目录里已折进该目录 base 的
     *  日子，其 journal 在该目录被跳过（数在该目
     *  录 base 里，只供累计、不再单日展示——折叠
     *  的都是 8 天前，图表不问）；别的目录里同一
     *  天未折叠的 journal 照常计入。 */
    public static Snapshot readDay(String day) {
        Snapshot s = new Snapshot();
        for (String d : storeDirs()) {
            s.add(readFile(dayFile(d, day)));
            Snapshot base = readFile(baseFile(d));
            if (!base.foldedDays.contains(day)) {
                s.add(readJournal(journalFile(d, day)));
            }
        }
        return s;
    }

    public static Snapshot readToday() {
        return readDay(todayStr());
    }

    /** v1019: 页面每次读取后打一行（目录+今日/
     *  累计八项），与 armed/flush 凑齐全链三锚点
     *  ——再报「数字不跳」，日志能直接分清是没记
     *  上、没落盘、还是没读到。v1020: 目录改为候
     *  选目录全列（多路聚合）。 */
    public static void logPageRead(Snapshot today,
            Snapshot total) {
        try {
            StringBuilder dirs = new StringBuilder();
            for (String d : storeDirs()) {
                if (dirs.length() > 0) {
                    dirs.append('|');
                }
                dirs.append(d);
            }
            logI("PowerStats page read dir="
                    + dirs
                    + " today[" + today.brief() + "]"
                    + " total[" + total.brief() + "]");
        } catch (Throwable ignored) {
        }
    }

    /** 累计 = 各候选目录的 v1014 旧累计（若在） +
     *  base 底账 + 该目录全部未折叠 journal 求和
     *  （v1020 跨目录聚合，折叠标记按目录各自判）。 */
    public static Snapshot readTotal() {
        Snapshot s = new Snapshot();
        for (String d : storeDirs()) {
            s.add(readFile(totalFile(d)));
            Snapshot base = readFile(baseFile(d));
            s.add(base);
            try {
                File[] fs = new File(d).listFiles();
                if (fs != null) {
                    for (File f : fs) {
                        String day = journalDayOf(f.getName());
                        if (day != null
                                && !base.foldedDays
                                        .contains(day)) {
                            s.add(readJournal(f));
                        }
                    }
                }
            } catch (Throwable t) {
                logErr("readTotal", t);
            }
        }
        return s;
    }

    /** 近 7 天（含今日），下标 0 = 6 天前，6 = 今日；
     *  daysOut 同步填每天的 yyyy-MM-dd。 */
    public static Snapshot[] readLast7Days(String[] daysOut) {
        Snapshot[] out = new Snapshot[7];
        java.util.Calendar cal = java.util.Calendar
                .getInstance();
        cal.add(java.util.Calendar.DAY_OF_YEAR, -6);
        SimpleDateFormat f = new SimpleDateFormat(
                "yyyy-MM-dd", Locale.US);
        for (int i = 0; i < 7; i++) {
            String d = f.format(cal.getTime());
            if (daysOut != null && daysOut.length == 7) {
                daysOut[i] = d;
            }
            out[i] = readDay(d);
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1);
        }
        return out;
    }

    /** 页面打开时调（只在 App 进程跑）：把 8 天前
     *  的 journal 折进 base——先写 base（带 folded
     *  标记）再删 journal；标记在，删失败也不会重
     *  复计。失败留 journal 下次再试，不丢数。
     *  v1020：按候选目录各自独立折（某目录的 journal
     *  只折进同目录的 base，读侧按目录判 folded 标
     *  记），某目录写不动不连累别目录。 */
    public static void foldOldJournals() {
        String cutoff;
        try {
            java.util.Calendar cal = java.util.Calendar
                    .getInstance();
            cal.add(java.util.Calendar.DAY_OF_YEAR, -8);
            cutoff = new SimpleDateFormat(
                    "yyyy-MM-dd", Locale.US)
                    .format(cal.getTime());
        } catch (Throwable t) {
            logErr("fold", t);
            return;
        }
        for (String d : storeDirs()) {
            try {
                File[] fs = new File(d).listFiles();
                if (fs == null) {
                    continue;
                }
                for (File f : fs) {
                    String day = journalDayOf(f.getName());
                    if (day == null
                            || day.compareTo(cutoff) > 0) {
                        continue;
                    }
                    Snapshot base = readFile(baseFile(d));
                    if (base.foldedDays.contains(day)) {
                        // 已折过：残留 journal 直接删。
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                        continue;
                    }
                    Snapshot j = readJournal(f);
                    base.add(j);
                    base.foldedDays.add(day);
                    writeFile(baseFile(d), base);
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                    logI("PowerStats fold day=" + day
                            + " dir=" + d
                            + " -> base [" + j.brief() + "]");
                }
            } catch (Throwable t) {
                // 这一处折不动留着下次再试，不丢数、
                // 不连累别处。
                logErr("fold dir=" + d, t);
            }
        }
    }

    /** 清零全部统计（各候选目录的 journal + base +
     *  旧文件 + 本进程增量）。其他进程手头未落盘的
     *  少量增量之后可能再冲回来——量级极小，接受。 */
    public static void clearAll() {
        D_NOTIF.set(0);
        D_PANEL.set(0);
        D_AI_BORROW.set(0);
        D_AI_KEY.set(0);
        D_VOICE_CNT.set(0);
        D_VOICE_MS.set(0);
        D_WAKE.set(0);
        D_DOWNLOAD.set(0);
        // v1024: 排行榜内存增量一并清（落盘部分
        // 在下面删的 journal/base 文件里，随之清）。
        APP_DELTAS.clear();
        // v1025: 态度账两表同清（同文件、同口径）。
        APP_OPEN_DELTAS.clear();
        APP_DISMISS_DELTAS.clear();
        PENDING.set(0);
        deltaDay = todayStr();
        try {
            for (String d : storeDirs()) {
                File[] fs = new File(d).listFiles();
                if (fs == null) {
                    continue;
                }
                for (File f : fs) {
                    String name = f.getName();
                    if (name.startsWith("power-day-")
                            || name.startsWith("power-journal-")
                            || name.equals("power-total.txt")
                            || name.equals("power-base.txt")
                            || name.equals("power-stats.lock")) {
                        //noinspection ResultOfMethodCallIgnored
                        f.delete();
                    }
                }
            }
            logI("PowerStats cleared");
        } catch (Throwable t) {
            logErr("clear", t);
        }
    }

    // ================= 文件格式 =================

    private static String todayStr() {
        return new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(new Date());
    }

    private static File dayFile(String dir, String day) {
        return new File(dir,
                "power-day-" + day + ".txt");
    }

    private static File totalFile(String dir) {
        return new File(dir, "power-total.txt");
    }

    private static File baseFile(String dir) {
        return new File(dir, "power-base.txt");
    }

    private static File journalFile(String dir, String day) {
        return new File(dir,
                "power-journal-" + day + ".txt");
    }

    /** "power-journal-yyyy-MM-dd.txt" -> "yyyy-MM-dd"，
     *  不合式返回 null。v1022: 此前总长写死 30、真
     *  实名长 28，校验永假恒返回 null——readTotal
     *  认不出任何 journal（累计恒 0）、fold 也从
     *  未跑过。改按前缀/后缀长度切分。 */
    private static String journalDayOf(String name) {
        final String pre = "power-journal-";
        final String suf = ".txt";
        if (name == null
                || !name.startsWith(pre)
                || !name.endsWith(suf)) {
            return null;
        }
        String day = name.substring(pre.length(),
                name.length() - suf.length());
        return day.length() == 10 ? day : null;
    }

    /** 读一行 key=value 文件（旧日文件/旧累计/base
     *  共用）；base 的 folded 名单并入 foldedDays。 */
    private static Snapshot readFile(File f) {
        Snapshot s = new Snapshot();
        try {
            if (f == null || !f.isFile()) {
                return s;
            }
            String text = readAllText(f);
            if (text == null) {
                return s;
            }
            for (String part : text.trim().split("[;\\n]")) {
                int eq = part.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String k = part.substring(0, eq).trim();
                String raw = part.substring(eq + 1).trim();
                if ("folded".equals(k)) {
                    for (String d : raw.split(",")) {
                        String dd = d.trim();
                        if (!dd.isEmpty()) {
                            s.foldedDays.add(dd);
                        }
                    }
                    continue;
                }
                if ("apps".equals(k)) {
                    // v1024: base 的按应用底账，格式
                    // <包名>:<数>,<包名>:<数>（包名
                    // 不含 ':'，按 ':' 切段）。
                    // v1025: 段扩为 <包名>:<到达>:
                    // <点开>:<划掉> 四段（点开/划掉
                    // 全 0 的包仍写两段旧式）；解析按
                    // 段数分：2 段 = 旧式只有到达，
                    // 4 段 = 三账齐全。
                    for (String pair : raw.split(",")) {
                        String[] seg = pair.split(":");
                        if (seg.length != 2
                                && seg.length != 4) {
                            continue;
                        }
                        String ap = seg[0].trim();
                        long av, ov = 0, dv = 0;
                        try {
                            av = Long.parseLong(
                                    seg[1].trim());
                            if (seg.length == 4) {
                                ov = Long.parseLong(
                                        seg[2].trim());
                                dv = Long.parseLong(
                                        seg[3].trim());
                            }
                        } catch (Throwable e) {
                            continue;
                        }
                        if (ap.isEmpty()) {
                            continue;
                        }
                        if (av != 0) {
                            Long old = s.apps.get(ap);
                            s.apps.put(ap,
                                    (old == null ? 0L : old)
                                            + av);
                        }
                        if (ov != 0) {
                            Long old = s.appOpened
                                    .get(ap);
                            s.appOpened.put(ap,
                                    (old == null ? 0L : old)
                                            + ov);
                        }
                        if (dv != 0) {
                            Long old = s.appDismissed
                                    .get(ap);
                            s.appDismissed.put(ap,
                                    (old == null ? 0L : old)
                                            + dv);
                        }
                    }
                    continue;
                }
                long v;
                try {
                    v = Long.parseLong(raw);
                } catch (Throwable e) {
                    continue;
                }
                switch (k) {
                    case "notif": s.notif = v; break;
                    case "panel": s.panel = v; break;
                    case "aiB": s.aiBorrow = v; break;
                    case "aiK": s.aiKey = v; break;
                    case "vCnt": s.voiceCount = v; break;
                    case "vMs": s.voiceMs = v; break;
                    case "wake": s.wake = v; break;
                    case "dl": s.download = v; break;
                    case "vfCnt": s.vfCnt = v; break;
                    case "vfMs": s.vfMs = v; break;
                    case "vfW": s.vfWifiMs = v; break;
                    case "vfC": s.vfCellMs = v; break;
                    case "vfG": s.vfGpsMs = v; break;
                    case "vfB": s.vfBtMs = v; break;
                    default: break;
                }
            }
        } catch (Throwable t) {
            logErr("read", t);
        }
        return s;
    }

    /** journal 逐行求和（每行是一批增量的 key=value
     *  串，ts/pid 两键忽略）。 */
    private static Snapshot readJournal(File f) {
        Snapshot s = new Snapshot();
        try {
            if (f == null || !f.isFile()) {
                return s;
            }
            String text = readAllText(f);
            if (text == null) {
                return s;
            }
            for (String line : text.split("\\n")) {
                // v1024: app 行（app=<包名>;n=<增量>）
                // 在本行内先摘出来，标量循环照旧（app
                // 的值不是数字会被它自然跳过，n 无对
                // 应 case 也会被忽略，互不干扰）。
                // v1025: 同行再摘 o=<点开>/d=<划掉>
                // 两键（旧行没有这两键，缺省 0）。
                String lineApp = null;
                long lineAppN = 0;
                long lineAppO = 0;
                long lineAppD = 0;
                boolean lineAppHasN = false;
                boolean lineAppHasO = false;
                boolean lineAppHasD = false;
                for (String part : line.trim().split(";")) {
                    int eq = part.indexOf('=');
                    if (eq <= 0) {
                        continue;
                    }
                    String k = part.substring(0, eq).trim();
                    if ("app".equals(k)) {
                        lineApp = part.substring(eq + 1)
                                .trim();
                        continue;
                    }
                    if ("n".equals(k)) {
                        try {
                            lineAppN = Long.parseLong(
                                    part.substring(eq + 1)
                                            .trim());
                            lineAppHasN = true;
                        } catch (Throwable ignored) {
                        }
                        continue;
                    }
                    if ("o".equals(k)) {
                        try {
                            lineAppO = Long.parseLong(
                                    part.substring(eq + 1)
                                            .trim());
                            lineAppHasO = true;
                        } catch (Throwable ignored) {
                        }
                        continue;
                    }
                    if ("d".equals(k)) {
                        try {
                            lineAppD = Long.parseLong(
                                    part.substring(eq + 1)
                                            .trim());
                            lineAppHasD = true;
                        } catch (Throwable ignored) {
                        }
                        continue;
                    }
                    long v;
                    try {
                        v = Long.parseLong(
                                part.substring(eq + 1).trim());
                    } catch (Throwable e) {
                        continue;
                    }
                    switch (k) {
                        case "notif": s.notif += v; break;
                        case "panel": s.panel += v; break;
                        case "aiB": s.aiBorrow += v; break;
                        case "aiK": s.aiKey += v; break;
                        case "vCnt": s.voiceCount += v; break;
                        case "vMs": s.voiceMs += v; break;
                        case "wake": s.wake += v; break;
                        case "dl": s.download += v; break;
                        case "vfCnt": s.vfCnt += v; break;
                        case "vfMs": s.vfMs += v; break;
                        case "vfW": s.vfWifiMs += v; break;
                        case "vfC": s.vfCellMs += v; break;
                        case "vfG": s.vfGpsMs += v; break;
                        case "vfB": s.vfBtMs += v; break;
                        default: break;
                    }
                }
                if (lineApp != null && lineAppHasN
                        && lineAppN != 0) {
                    Long old = s.apps.get(lineApp);
                    s.apps.put(lineApp,
                            (old == null ? 0L : old)
                                    + lineAppN);
                }
                if (lineApp != null && lineAppHasO
                        && lineAppO != 0) {
                    Long old = s.appOpened.get(lineApp);
                    s.appOpened.put(lineApp,
                            (old == null ? 0L : old)
                                    + lineAppO);
                }
                if (lineApp != null && lineAppHasD
                        && lineAppD != 0) {
                    Long old = s.appDismissed.get(lineApp);
                    s.appDismissed.put(lineApp,
                            (old == null ? 0L : old)
                                    + lineAppD);
                }
            }
        } catch (Throwable t) {
            logErr("readJournal", t);
        }
        return s;
    }

    private static String readAllText(File f)
            throws Exception {
        FileInputStream in = new FileInputStream(f);
        try {
            java.io.ByteArrayOutputStream bos =
                    new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return bos.toString("UTF-8");
        } finally {
            in.close();
        }
    }

    /** base 专用写（tmp+rename+sync）；带 folded 名单。 */
    private static void writeFile(File f, Snapshot s)
            throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("notif=").append(s.notif)
                .append(";panel=").append(s.panel)
                .append(";aiB=").append(s.aiBorrow)
                .append(";aiK=").append(s.aiKey)
                .append(";vCnt=").append(s.voiceCount)
                .append(";vMs=").append(s.voiceMs)
                .append(";wake=").append(s.wake)
                .append(";dl=").append(s.download)
                .append(";vfCnt=").append(s.vfCnt)
                .append(";vfMs=").append(s.vfMs)
                .append(";vfW=").append(s.vfWifiMs)
                .append(";vfC=").append(s.vfCellMs)
                .append(";vfG=").append(s.vfGpsMs)
                .append(";vfB=").append(s.vfBtMs);
        // v1025: 三账并集逐包写（只有到达的包仍
        // 写两段旧式，带点开/划掉的写四段）。
        java.util.Set<String> allAppKeys =
                new java.util.TreeSet<String>();
        allAppKeys.addAll(s.apps.keySet());
        allAppKeys.addAll(s.appOpened.keySet());
        allAppKeys.addAll(s.appDismissed.keySet());
        if (!allAppKeys.isEmpty()) {
            // v1024: 按应用底账随 base 一并写（fold
            // 保真）；按包名排序保证文件稳定可比。
            StringBuilder ab = new StringBuilder();
            for (String p : allAppKeys) {
                Long avL = s.apps.get(p);
                Long ovL = s.appOpened.get(p);
                Long dvL = s.appDismissed.get(p);
                long av = avL == null ? 0L : avL;
                long ov = ovL == null ? 0L : ovL;
                long dv = dvL == null ? 0L : dvL;
                if (av == 0 && ov == 0 && dv == 0) {
                    continue;
                }
                if (ab.length() > 0) {
                    ab.append(',');
                }
                ab.append(p).append(':').append(av);
                if (ov != 0 || dv != 0) {
                    ab.append(':').append(ov)
                            .append(':').append(dv);
                }
            }
            if (ab.length() > 0) {
                sb.append(";apps=").append(ab);
            }
        }
        if (!s.foldedDays.isEmpty()) {
            sb.append(";folded=");
            boolean first = true;
            for (String d : s.foldedDays) {
                if (!first) {
                    sb.append(',');
                }
                sb.append(d);
                first = false;
            }
        }
        sb.append('\n');
        File tmp = new File(f.getParentFile(),
                f.getName() + ".tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        try {
            out.write(sb.toString().getBytes("UTF-8"));
            out.getFD().sync();
        } finally {
            out.close();
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(f);
    }
}
