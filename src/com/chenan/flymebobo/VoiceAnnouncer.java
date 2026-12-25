package com.chenan.flymebobo;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * v991: 语音播报中枢（SystemUI 侧，wei 定版）——现有
 * 「出声」节点（普通通知到达 / 消息提醒 / AI 摘要 /
 * 今日心语 / 主动提醒 / 早报 / 下载完成）统一从
 * speak() 一个漏斗进，节点在 BubbleWindow 的事件入
 * 口处接（不在闪函数里——续闪会重复调用闪函数，挂
 * 那里会念第二遍）。
 *
 * 漏斗门（顺序固定）：总开关 → 节点范围开关 → 文本
 * 清洗/截断 → **验证码红线**（最终文本含验证码语义
 * 词 + 4–8 位数字码 = 整条不念，与「验证码永不外
 * 送」同口径，播报也算外送；节点侧另有 NotifData
 * 码类前置门，见 BubbleWindow 到达接入点）→ 锁屏门
 * （voiceLockScreen 关且锁屏中 = 不念、不补）→
 * 同文去重（30 秒内同文只念一次）。
 *
 * 通道双腿：借道优先（voiceBorrow 开）——v995 起
 * 为混合直连：BizToken 由 Aicy 进程钩取后广播递
 * 来（见 AicyTts），本进程带 token 直发网关合成
 * 接口、自有 AudioTrack 播放（AicyDirectTts）；
 * 无 token 时先向 Aicy 侧现要（短等 2.5 秒），
 * 401 换新 token 重试一次；任一步失败回退系统
 * TextToSpeech，已播出部分音频后失败不回退防双
 * 声。拉黑规则（v996 修正，状态机在
 * BizTokenState）：没证只是这一次没赶上（证是异
 * 步抄送的），不许拉黑；只有真请求失败（新鲜证
 * 仍 401 两连 / 网络错）才拉黑 10 分钟，且新证
 * 一到立即解黑。系统 TTS
 * 腿：音频属性 + 播前请求瞬时音频焦点（MAY_DUCK）、
 * 念完释放——锁
 * 屏下照常出声，不依附任何界面生命周期；引擎在本
 * 进程（SystemUI）初始化，不走会被省电冻结的应用
 * 进程路径。
 *
 * 队列：单工作线程串行念，待念上限 4 条，满了丢新
 * 条并记日志（提醒类内容过期即无意义，不堆积）。
 * v1000 坐实「完整播报」：交付只在这台工作线程上
 * 串行发生、播完才取下一条（直连腿等 AudioTrack
 * 播放头追平才收、系统腿 QUEUE_ADD + utterance
 * 完成闩推进）；试听同走本队列排队，不再单开线
 * 程并发交付掐断正文。语速/音调滑杆值每次发声
 * 现读（voiceRate/voicePitch）。v1002: 音色同
 * 样现读（voiceSpeaker，直连专用）——直连各结
 * 果日志都带 speaker，试听一轮后可按款清点网
 * 关认账；系统 TTS 回退不分音色。
 *
 * v1004: 证的「免激活」——Aicy 侧已能主动换证
 * （见 AicyTts v1004 段：钩 BizHttpClientFactory
 * 拿到它自带的账号 token 提供者，按宿主插件同款
 * 调 getValidTokenWithAccountRefresh）。本侧配
 * 合两点：① 本进程还没持有过证时（装后/重启后
 * 首播），现要的等待放宽到 12 秒，给主动换证留
 * 出账号取证+网关交换的时间；② 现要仍无果时，
 * 无脸唤醒一次 Aicy（查它导出的 Settings
 * Provider + 拉起它导出的 VoiceService，都不露
 * 脸；按 13.0.87 manifest 声明），唤醒后边补发
 * 现要边等证（最长 15 秒）；唤醒尝试 ≥10 分钟
 * 才许再来，不反复拉活打扰。全部 FAIL-OPEN：
 * 唤醒/等证失败照旧回退系统 TTS。
 *
 * v1005（SystemUI 侧三件）：① 自有加密存货
 * （BizTokenStore，AES-GCM + AndroidKeyStore
 * 独立别名）——任一 src 的新鲜推送都覆盖存
 * 货；冷启动先读存货，余量 >24 小时直接用
 * （src=store），临期先走现要链、链断了拿存
 * 货兜底，过期/401 即清存货。手动激活从「每
 * 次重启」降到「有史以来一次」。② 唤醒接力
 * 补标：无脸唤醒后的补发现要带 wake 标记，
 * Aicy 侧据此解锁一次主动换证节律。③ 每日一
 * 查：当日首次解锁触发（日期落盘去重），存
 * 货余量 >3 天只记一行；缺失/临期/曾 401 →
 * 现要+唤醒只尝试一次，失败收工等次日，全程
 * 静默 FAIL-OPEN。
 *
 * v1009（wei 定）：出声改走「通知」音频通道——
 * 两腿的音频属性 usage 由 USAGE_ASSISTANCE_
 * ACCESSIBILITY 改 USAGE_NOTIFICATION
 * （CONTENT_TYPE_SPEECH 不变）：直连腿
 * AicyDirectTts 的 AudioTrack 与焦点请求、系统
 * 腿 speechAttrs()（TTS 属性与焦点请求共用）。
 * 音量从此跟系统通知音量走；焦点仍是瞬时
 * MAY_DUCK、念完释放，队列/排空/截断口径不动。
 * 全部 fail-open：任何异常只记一行日志，绝不拖累
 * 通知主链。
 *
 * v1029（wei 定版）：耳机门——「只在戴耳机时播
 * 报」（voiceHeadphoneOnly，默认关）开时，自动播
 * 报在出口漏斗多过一道门（与锁屏门同层、去重之
 * 前）：出声前现查 AudioManager 输出设备，耳机
 * 类（有线耳机/耳麦、USB 音频耳机、蓝牙 A2DP/
 * LE/SCO）在场才放行；指定了某副蓝牙耳机
 * （voiceHeadphoneAddr 非空）时只有连上那一副
 * 才算数，连别的耳机也不播。队列里已排队的条
 * 目在 workerLoop 真正交付前再查一次（排队期间
 * 拔了耳机就别播了）。试听（NODE_TEST）是用户
 * 主动点的，不受耳机门限制——照常出声验音色。
 * 判定异常按「查不到耳机」处理并留日志，绝不因
 * 耳机门把播报链拖崩。
 *
 * v1030（wei 定版）：耳机门自带「到家/常用位置
 * 自动破例」——不加开关、不加设置行：耳机门判
 * 定之前先判人在不在熟地方，在就直接放行走扬
 * 声器（不查耳机）。熟地方 = 位置采样学到的地
 * 点（flymebobo_places：homeKey 是「家」、样本
 * ≥3 次的点是常用位置——这本账正是喂记忆本位
 * 置组的上游），判定用当刻精确定位（last-known，
 * 与采样同通道）。记忆本没学到地点 / 没定位权
 * 限 / 定位取不到或太旧，一律算「不在熟地方」
 * 落回耳机门原判，全程 fail-open 回 v1029。
 *
 * v1058（wei 定版）：临时静默门——临时静默此前
 * 只管画面侧（BubbleWindow 闸门排队），播报漏斗
 * 没接它的账，静默期间照常出声。本版在出口漏斗
 * 与耳机门同层（锁屏门之后、去重之前）补一道，
 * workerLoop 交付前再复查一次（静默中途开启则丢
 * 弃待播），做法与 v1029 耳机门对齐。判定不另立
 * 一套、直接借画面侧同一本账：带源通知的条目
 * （到达/消息节点，调用点把 NotifData 递进来）
 * 问 TempSilence.shouldQueue 对这条通知的结论
 * ——普通通知静默期被排队 → 不播；来电突破与
 * 音乐/下载/实况豁免都在 shouldQueue 内部、照
 * 常播；闸门处命中连发/@我突破被放行的，源通
 * 知带 gateBrokeThrough 标记、照常播。没有源
 * 通知的条目（摘要/心语/主动提醒/早报）问全局
 * 压制结论 TempSilence.suppressionOn。试听
 * （NODE_TEST，用户主动点）与下载完成
 * （NODE_DOWNLOAD，其源恒为 shouldQueue 豁免
 * 的下载类）不走本门。被本门丢的条目不占去重名
 * 额（静默解除后同文再来仍可念），日志锚
 * 「Voice gate temp-silence drop」。静默关着时
 * 两道判定恒放行，行为与 v1057 一致；判定异常
 * 按放行处理，守播报链全程 fail-open 的老规矩。
 */
public class VoiceAnnouncer {

    public static final int NODE_ARRIVAL = 1;
    public static final int NODE_MSG = 2;
    public static final int NODE_SUMMARY = 3;
    public static final int NODE_TODAY = 4;
    public static final int NODE_NUDGE = 5;
    public static final int NODE_MORNING = 6;
    public static final int NODE_DOWNLOAD = 7;
    // v1138: 到家提醒专用节点（到家边沿触发、固定
    // 一句，不走范围开关；v1142 起无独立开关、从
    // 属主动提醒总闸，见 checkHomeArriveRemind）。
    public static final int NODE_HOME_REMIND = 8;
    // v1143: 陌生来电黄页播报节点（触发侧 NS 已
    // 判：非通讯录号码 + 黄页命中 + 心语总闸开；
    // 出口走本漏斗既有口径——戴耳机走耳机、在家
    // 扬声器家规照旧经 effectiveOutlet 钉路由）。
    public static final int NODE_CALLERID = 9;
    // v994: 设置页试听专用伪节点（不走范围开关）。
    public static final int NODE_TEST = 99;

    /** v994: 设置页「试听」广播（MainActivity 发、
     * XposedEntry 在 SystemUI 侧收下转 speakTest）。 */
    public static final String ACTION_VOICE_TEST =
            "com.chenan.flymebobo.VOICE_TEST";
    /** v1154: 自带 Key 通道音色试听广播（音色名单
     * 页发、XposedEntry 在 SystemUI 侧收下转 speak-
     * OwnKeyTest）——直走自带 Key 腿试听，不经借道，
     * 选的是哪套通道音色就听哪套。 */
    public static final String ACTION_OWNKEY_TTS_TEST =
            "com.chenan.flymebobo.OWNKEY_TTS_TEST";
    /** v1155: 音色页试听结果回执（SystemUI → App
     *  进程的 AiTtsVoiceActivity）——试听钮发起时
     *  带 testId，只有带 testId 的试听才回这条
     *  （选音色顺带试听的老路不带、行为不变）。 */
    public static final String
            ACTION_OWNKEY_TTS_TEST_RESULT =
            "com.chenan.flymebobo.OWNKEY_TTS_TEST_RESULT";
    /** v1156: 主设备借道抓取服务（App 进程的
     *  PrimaryTts 在替副设备合成时发来、Xposed-
     *  Entry 在 SystemUI 侧收下转 servePrimary-
     *  Capture）——本机借道腿只合成不播放，PCM
     *  落盘后以 ACTION_PRIMARY_TTS_REPLY 回执
     *  （id/ok/path/bytes/why）。 */
    public static final String
            ACTION_PRIMARY_TTS_ASK =
            "com.chenan.flymebobo.PRIMARY_TTS_ASK";
    public static final String
            ACTION_PRIMARY_TTS_REPLY =
            "com.chenan.flymebobo.PRIMARY_TTS_REPLY";
    public static final String TEST_TEXT =
            "语音播报测试，一切正常";

    /** v1138: 到家提醒边沿检查广播（App 进程的位
     * 置采样节拍发来、XposedEntry 在 SystemUI 侧收
     * 下转 checkHomeArriveRemind；本类只在
     * SystemUI 进程跑，采样侧只发广播不碰本体）。 */
    public static final String
            ACTION_HOME_REMIND_CHECK =
            "com.chenan.flymebobo.HOME_REMIND_CHECK";
    /** v1174: 「立即测试到家提醒」广播（MainActi-
     * vity 测试按钮发、XposedEntry 在 SystemUI 侧
     * 收下转 testHomeRemind）。收口缘由（真机实
     * 证 _57/_60）：v1173 按钮在 App 进程直调
     * testHomeRemind 本地出声，而借道令牌推送被
     * Aicy 侧按包名只投 com.android.systemui
     * （AicyTts.pushToken），App 进程的 TOKEN 永
     * 远等不到证——requestTokenAndWait 唤起的强
     * 推也只落 SystemUI 接收器、存货 BizToken-
     * Store 又写在 SystemUI 的专属目录首候选，
     * 三路全空，条条 no-token 掉系统音。自此播
     * 报交付只许在 SystemUI 进程发生（全 App 一
     * 个交付口、一个 worker 链、一条腿序），App
     * 进程任何入口只许发广播、禁止本地直调出声。 */
    public static final String
            ACTION_HOME_REMIND_TEST =
            "com.chenan.flymebobo.HOME_REMIND_TEST";
    /** v1178: 发声通道全盘测试广播（MainActivity
     * 「数据与关于 › 发声测试」各按钮发、extra
     * "ch" 指通道；XposedEntry 在 SystemUI 侧收下
     * 转 BubbleWindow.runChannelTest）。与到家提
     * 醒测试同制：App 进程只发广播，出声只在
     * SystemUI 进程发生。 */
    public static final String
            ACTION_VOICE_CHANNEL_TEST =
            "com.chenan.flymebobo.VOICE_CHANNEL_TEST";
    /** v1178: 发声测试结果回执（出声侧 → App 进
     * 程 MainActivity 反馈行）——extras: tag（通
     * 道）/ ok / detail（人话：出了声走哪条腿哪
     * 个出口，或没出声卡在哪道闸/哪条腿）/ at。
     * MainActivity 收下写测试反馈账（flymebobo_
     * testfb）并刷对应按钮下反馈行，只记最近
     * 一次、覆盖写。 */
    public static final String
            ACTION_VOICE_TEST_RESULT =
            "com.chenan.flymebobo.VOICE_TEST_RESULT";
    /** v1138: 到家提醒固定句（wei 定原文，不润色）。
     * v1172: 此句只在「最终生效出口是扬声器、且当时
     * 连着耳机」（真发生了耳机→扬声器切换）时用，
     * 切换半句成立；其余情形走 PLAIN。
     * v1189: 两形同退为兜底——心语预生成缓存有
     * 效时优先念缓存句（deliverHomeRemind 现读
     * GreetCacheFile），无缓存/缓存失效/AI 不
     * 可用才回落到这两句，绝不为等 AI 沉默或
     * 延迟。 */
    private static final String HOME_REMIND_TEXT =
            "欢迎回家，播报已切到扬声器。";

    /** v1172: 到家提醒简形（wei 定）——耳机播、或
     * 扬声器但没连耳机（没发生切换）时只说「欢迎
     * 回家」，不带切换半句（不说假话）。 */
    private static final String HOME_REMIND_TEXT_PLAIN =
            "欢迎回家。";

    private static final int MAX_SPEAK_CHARS = 180;
    private static final long DEDUPE_WINDOW_MS = 30000;
    // v995: 直连腿现要 token 的短等时长。拉黑时
    // 长在 BizTokenState.DOWN_MS（v996）。
    private static final long TOKEN_WAIT_MS = 2500;
    // v1004: 本进程还没持有过任何一枚证时（装后/
    // 重启后首播）的现要长等——Aicy 侧主动换证
    // 要走账号取证+网关交换，2.5 秒不够。
    private static final long TOKEN_COLD_WAIT_MS =
            12000;
    // v1004: 无脸唤醒 Aicy 的节律（尝试间隔下限 /
    // 唤醒后等证上限 / 补发现要间隔）。
    private static final long WAKE_MIN_INTERVAL_MS =
            10 * 60 * 1000L;
    private static final long WAKE_WAIT_MS = 15000;
    private static final long WAKE_RESEND_MS = 3000;
    private static volatile long lastWakeAttemptMs;
    private static final long TTS_UTTERANCE_CAP_MS = 45000;

    private static final class Item {
        final int node;
        // v1011: text 不再 final——app 档合并会就地
        // 改写待播条目的计数文案（见 speakArrival-
        // Merged）。
        String text;
        // v1011: app 档合并键（来源包名，取显示口
        // 径的包名）与已合并计数；普通条目 merge-
        // Key=null、mergeCount=0，不参与合并。
        String mergeKey;
        int mergeCount;
        // v1154: 自带 Key 通道试听专用标记——交付时
        // 跳过借道腿、直走自带 Key 腿（选通道音色时
        // 的试听要听的就是这条腿）。
        boolean ownKeyOnly;
        // v1155: 音色页逐行试听——testVoice 非空 =
        // 试听指定音色（覆盖通道已选配置、只听不
        // 改）；testId != 0 = 页面发起，交付后要
        // 回 ACTION_OWNKEY_TTS_TEST_RESULT。
        String testVoice;
        long testId;
        // v1155: 自带 Key 腿失败详情（deliverOwnKey
        // 回填，供试听结果回执如实报错）。
        String ownKeyFailWhy = "";
        String ownKeyFailMsg = "";
        // v1178: 发声通道测试标记——测试入口置位
        // 的条目，交付（或交付前复查被拦）后要经
        // ACTION_VOICE_TEST_RESULT 把结果回给设
        // 置页反馈行；生产条目恒 null、零影响。
        String testTag;
        // v1178: 委托回放测试标记——交付时先直达
        // 主设备委托腿（不问 ttsViaPrimary 总开
        // 关），未成再回落现行腿序，结果回执里
        // 注明委托成败。
        boolean primaryTest;
        // v1058: 源通知（到达/消息节点在入队时递
        // 进来）——临时静默门的入队判定与交付前
        // 复查都按它问画面侧同一本账（见 temp-
        // SilenceGatePass）；无源条目（摘要/心语/
        // 主动提醒/早报/下载/试听）为 null，走全
        // 局压制结论。
        NotifData src;
        // v1226: 长文本分片（早报全文+新闻，wei 定
        // 不设播报长度限制）——一片一条 Item 顺序
        // 交付，不占队列名额；普通条目为 null。
        java.util.List<String> chunks;

        Item(int node, String text) {
            this.node = node;
            this.text = text;
        }
    }

    private static final LinkedBlockingQueue<Item> QUEUE =
            new LinkedBlockingQueue<>(4);
    private static volatile boolean workerStarted;
    private static volatile Context appCtx;

    // v1354（wei 2026-12-20 定，预览「打开面板停止播报预
    // 览」已点头）：面板开着时不播报——打开面板立刻停掉
    // 正在念的，面板开着时新来的不念也不排队补，关面板
    // 后只念关后新来的（断掉的和面板开着时来的都不补
    // 念）。sPanelOpen：面板是否开着（BubbleWindow 在
    // 面板真挂上／真摘窗时置位／清位，与 lightPanel-
    // Added 同点）。sPanelStopSeq：面板打开停播代次——
    // 每开一次面板 +1；各播放腿在等／播途中拿它对账，
    // 代次变了就中途停、不回退（不许落到下一条腿续念）。
    private static volatile boolean sPanelOpen = false;
    private static volatile long sPanelStopSeq = 0;
    // v1354：系统腿文件路在播的 MediaPlayer（在播才
    // 置位，finally 清）——面板打开时由 onPanelOpened
    // 当场停掉（MediaPlayer.stop 不触发 onCompletion，
    // 只停它闩等不满上限）。
    private static volatile android.media.MediaPlayer
            sCurrentSysMp;

    private static final ConcurrentHashMap<String, Long>
            RECENT = new ConcurrentHashMap<>();
    private static final AtomicLong REQ_SEQ = new AtomicLong();

    /** v1019: 功耗统计——本条实际播放毫秒（两腿在
     *  真出声处回填：直连腿按 PCM 字节折算、系统腿
     *  按 speak→utterance 闩的间隔量）。workerLoop
     *  每条交付前清零、交付后按 via 非 none 记账；
     *  串行单线程交付，无并发写。 */
    private static volatile long lastPlayedMs = 0L;

    // ---- v995/v996: BizToken 持有（Aicy 侧钩取
    // 后广播递来；只存内存不落盘，失效/401 时现
    // 要）。v996 起持有/新鲜/拉黑规则收进
    // BizTokenState 纯状态机（没证不拉黑、新证到
    // 即解黑、真失败才拉黑）。本类是唯一持有者：
    // 接收侧写入与直连腿读取走同一个 TOKEN，
    // AicyDirectTts 只按参数收证、不自存（v996
    // 对账：无第二持有者、无第二份缓存）。 ----
    private static final BizTokenState TOKEN =
            new BizTokenState();
    private static volatile boolean tokenReceiverReady;
    // v1005: 自有加密存货（BizTokenStore）——进
    // 程内只读一次盘；临期存货（余量 ≤24 小时）
    // 先走现要链、链断了才拿它兜底（storeFall-
    // back={token,exp}）；任一 src 的新鲜推送都
    // 覆盖存货。lastTokenPushMs 是每日一查判
    // 「这一轮有没有新证到」的戳。
    private static volatile boolean storeLoaded;
    private static volatile String[] storeFallback;
    private static volatile long lastTokenPushMs;

    // ---- 系统 TTS ----
    private static volatile TextToSpeech tts;
    private static volatile boolean ttsReady;
    private static volatile boolean ttsBroken;
    private static final ConcurrentHashMap<String, CountDownLatch>
            UTTER_LATCHES = new ConcurrentHashMap<>();

    private VoiceAnnouncer() {
    }

    /** v1254: 发声开关只留两个（wei 2026-12-14
     * 定「直接就写个心语发声和摘要发声」）——
     * 心语发声（voiceXinyu）管心语大类下面所有
     * 小类＋10 条新功能，摘要发声（voiceSummary）
     * 管摘要大类；两键同级、各管各的大类，互不
     * 隶属、不互相拦。节点映射：摘要→voiceSummary、
     * 今日心语→voiceXinyu、到家问候→voiceXinyu；
     * NUDGE 共用节点返回 true，由触发侧按 kind
     * 拦（见 nudgeSpeakOn）。v1249: 摘要/今日心
     * 语/早报三对重复开关合进这里——scopeOn 那
     * 边不再拦这三个节点，出声只剩这一道门。 */
    private static boolean voiceClsSpeakOn(int node) {
        try {
            if (node == NODE_SUMMARY) {
                return FeatureFlags.voiceSummary;
            }
            if (node == NODE_TODAY) {
                return FeatureFlags.voiceXinyu;
            }
            if (node == NODE_HOME_REMIND) {
                return FeatureFlags.voiceXinyu;
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    private static boolean scopeOn(int node) {
        switch (node) {
            case NODE_ARRIVAL:
                return FeatureFlags.voiceScopeArrival;
            case NODE_MSG:
                return FeatureFlags.voiceScopeMsg;
            case NODE_SUMMARY:
            case NODE_TODAY:
            case NODE_MORNING:
                // v1249: 三对重复开关合进 voiceCls_*
                // （摘要→voiceCls_summary、今日心语→
                // voiceCls_chat、早报→voiceCls_morning），
                // 漏斗这里恒放行，出声只剩
                // voiceClsSpeakOn 一道门。
                // v1254: voiceCls_* 再合进 voiceXinyu／
                // voiceSummary（同口径），这里仍恒放行。
                return true;
            case NODE_NUDGE:
                // v1254: 播报主动提醒（voiceScopeNudge）
                // 已合进心语发声（做法 A）——关了心语
                // 发声，到时提醒六小类也不念（通知照
                // 弹，voiceTimed_* 各档仍在、只是再多
                // 一道总闸）；心语发声与摘要发声同级，
                // 各管各的节点，不互相拦。
                return FeatureFlags.voiceXinyu;
            case NODE_DOWNLOAD:
                return FeatureFlags.voiceScopeDownload;
            case NODE_HOME_REMIND:
                // v1138: 到家提醒不挂范围开关（触发
                // 侧已判，含 v1142 主动提醒总闸从
                // 属），漏斗这里恒放行。
                return true;
            case NODE_CALLERID:
                // v1143: 同上——触发侧已判全套条件，
                // 漏斗恒放行。
                return true;
            default:
                return false;
        }
    }

    private static String nodeName(int node) {
        switch (node) {
            case NODE_ARRIVAL:
                return "arrival";
            case NODE_MSG:
                return "msg";
            case NODE_SUMMARY:
                return "summary";
            case NODE_TODAY:
                return "today";
            case NODE_NUDGE:
                return "nudge";
            case NODE_MORNING:
                return "morning";
            case NODE_DOWNLOAD:
                return "download";
            case NODE_HOME_REMIND:
                return "home-remind";
            case NODE_CALLERID:
                return "caller-id";
            case NODE_TEST:
                return "test";
            default:
                return "node" + node;
        }
    }

    // ---- v994: 双通道日志 ----
    // 本类只在 SystemUI 进程跑，而 wei 机器上
    // SystemUI 的 FileLog 落不进任何导出文件（四路
    // 共享路径对 SystemUI 全被 SELinux 挡，导出日志
    // 里 SystemUI 行恒为零——v991/v992 两份真机日
    // 志实证：Light collect 跨多日 0 条）。故每行除
    // FileLog 外再经 ACTION_AICY_LOG 中继给 NS 落
    // 盘（与 AicyBorrow/SwapLog 同路），导出日志里
    // 才看得见播报漏斗的进出。
    private static void log(String msg) {
        FileLog.i(msg);
        try {
            Context ac = appCtx;
            if (ac != null) {
                Intent it = new Intent(
                        AicyBorrow.ACTION_AICY_LOG);
                it.setPackage("com.chenan.flymebobo");
                it.putExtra("msg", msg);
                ac.sendBroadcast(it);
            }
        } catch (Throwable ignored) {
        }
    }

    // 静默门的一次性日志：总开关/范围关时每个节点
    // 在本进程生命周期内只打一条，避免每条到达都
    // 刷屏，又能证明「speak 被叫到过、是被门丢的」
    // 而非「从未触发」。
    private static final java.util.Set<String> GATE_LOGGED =
            java.util.Collections.synchronizedSet(
                    new java.util.HashSet<String>());

    private static void gateLogOnce(String key, String msg) {
        if (GATE_LOGGED.add(key)) {
            log(msg + " (further same drops silent)");
        }
    }

    /**
     * 验证码红线（与 NS looksLikeOcrVcode 同口径并扩英
     * 文词）：语义关键词 + 4–8 位数字码同时在场才算
     * ——命中整条不念。所有节点共用这一道兜底，节点
     * 侧的结构化码判定（NotifData.code）是第一道。
     */
    public static boolean containsVcode(String s) {
        if (s == null) {
            return false;
        }
        // v1096: 词族与提码关键词族、两处
        // looksLikeOcrVcode 对齐成同一套（补确认
        // 码 / 安全码 / 一次性密码 / one-time
        // password），别再两边打架。
        boolean word = s.contains("验证码")
                || s.contains("校验码")
                || s.contains("动态码")
                || s.contains("验证代码")
                || s.contains("确认码")
                || s.contains("安全码")
                || s.contains("一次性密码");
        if (!word) {
            String low = s.toLowerCase(Locale.ROOT);
            word = low.contains("verification code")
                    || low.contains("security code")
                    || low.contains("confirmation code")
                    || low.contains("authentication code")
                    || low.contains("one-time code")
                    || low.contains("one-time password")
                    || low.contains("passcode")
                    || low.contains("otp");
        }
        if (!word) {
            return false;
        }
        return java.util.regex.Pattern.compile("\\d{4,8}")
                .matcher(s).find();
    }

    /** v1029: 耳机类输出设备判定（有线耳机/耳麦、
     *  USB 音频耳机、蓝牙 A2DP/LE/SCO；蓝牙音箱与
     *  听障设备不算耳机）。 */
    private static boolean isHeadphoneType(int type) {
        return type == AudioDeviceInfo.TYPE_WIRED_HEADSET
                || type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                || type == AudioDeviceInfo.TYPE_USB_HEADSET
                || type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                || type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                || type == AudioDeviceInfo.TYPE_BLE_HEADSET;
    }

    private static boolean isBluetoothType(int type) {
        return type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                || type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                || type == AudioDeviceInfo.TYPE_BLE_HEADSET;
    }

    // v1179: 耳机门最近一次拦下的类别（同线程
    // 内由 headphoneGatePass 写、调用点读了组
    // 测试反馈）："" = 一般耳机门；"speaker-
    // switch" = 社死扬声器开关拦下。生产路径只
    // 写不读、零影响。
    private static final ThreadLocal<String>
            GATE_BLOCK_KIND = new ThreadLocal<>();

    /** v1179: 测试反馈文案映射——扬声器开关拦
     * 下时用新宪法指定文案，其余沿用调用点原
     * 文案。 */
    private static String gateBlockFeedback(
            String fallback) {
        if ("speaker-switch".equals(
                GATE_BLOCK_KIND.get())) {
            return "没出声：被扬声器开关拦下（判"
                    + "定未确信在家）";
        }
        return fallback;
    }

    /** v1179: 社死扬声器开关此刻是否「关」着：
     * 社死开、手动出口未设、仅耳机播报关、统
     * 一判定未确信在家（出门或不确定）。开合
     * 只认统一判定引擎的结论，本函数是全树唯
     * 一问法（播报门与 OrigSound 收编门共
     * 用），不许另立第二套。仅耳机开时恒 false
     * ——它独立、不受社死管。 */
    static boolean speakerSwitchClosed(
            Context ac) {
        if (ac == null
                || !FeatureFlags.voiceHomeSpeaker) {
            return false;
        }
        String m = FeatureFlags.voiceOutletManual;
        if (m != null && !m.isEmpty()) {
            return false;
        }
        if (FeatureFlags.voiceHeadphoneOnly) {
            return false;
        }
        return homeVerdict(ac)
                != HOME_VERDICT_HOME;
    }

    /** v1179: 有没有任何耳机插着/连着（面板出
     * 口片显形与扬声器开关共用问法）：与
     * headphonePresent 同一套扫描——命中指定
     * 耳机、或有耳机在场但不是指定的，都算插
     * 着。 */
    public static boolean anyHeadphoneConnected(
            Context ac) {
        return ac != null && headphonePresent(ac);
    }

    /** v1179: OrigSound 收编问口（审计 §2-2.2）
     * ——原通知音效补播不再自成一口：出声前问
     * 本函数，与播报漏斗同源的三道门：播报总
     * 开关 / 免打扰（TempSilence 全局压制）/
     * 社死扬声器开关（关着 + 没插耳机 → 拦）。
     * true = 可补播；拦下时 whyOut[0] 写原因
     * 码、且已在统一账打一行回执，OrigSound
     * 侧只管静默返回。判定异常按放行（守播报
     * 链 fail-open 老规矩）。 */
    public static boolean origSoundAllowed(
            Context ac, String[] whyOut) {
        String why = null;
        try {
            if (ac == null
                    || !FeatureFlags.voiceAnnounce) {
                why = "master-off";
            } else if (TempSilence
                    .suppressionOn(ac)) {
                why = "dnd";
            } else if (speakerSwitchClosed(ac)
                    && !headphonePresent(ac)) {
                why = "speaker-switch";
            }
        } catch (Throwable t) {
            return true;
        }
        if (why == null) {
            return true;
        }
        if (whyOut != null && whyOut.length > 0) {
            whyOut[0] = why;
        }
        log("Voice gate orig-sound blocked why="
                + why);
        return false;
    }

    /**
     * v1029: 耳机门——返回 true = 放行出声，false =
     * 本次跳过（原因已打日志锚点）。只在
     * voiceHeadphoneOnly 开时才查；试听节点
     * （NODE_TEST）永远放行（用户主动点、不受门
     * 控）。指定耳机（addr 非空）时只认地址命中的
     * 那副蓝牙耳机（地址读不到时退而比对产品名）；
     * 有耳机在场但不是指定的 → not designated，
     * 一副耳机都没有 → none。查询异常按 none 处
     * 理（门开着时宁可不播，也不无耳机乱播）。
     * v1030: 耳机查询之前先过熟地方破例（见
     * familiarPlaceName；v1085 起破例受
     * voiceHomeBypass 开关管，默认开、关了不破
     * 例）——在熟地方直接放行，
     * 本函数三个调用点（speak / speakArrival-
     * Merged 入队门 + workerLoop 交付前复查）同
     * 口径，排队期间走出家门、交付复查时不在熟
     * 地方又没耳机，照旧弃播。
     * v1091: 破例之前再加一层手动出口选择
     * （voiceOutletManual）——手动在场按手动
     * 定出口、破例不走；手动未设才轮到破例。
     * 状态机终版见 effectiveOutlet 处注。
     */
    private static boolean headphoneGatePass(
            Context ac, int node) {
        // v1180 细化（wei 定死）：到家边沿检查
        // 不再寄生本门——判定引擎落判 home 构成
        // 边沿时即时直呼提醒入口（见 verdictEval
        // 边沿段），本门只管出口判定，旧 v1138
        // 「借节拍顺手查边沿」一行已拆。
        GATE_BLOCK_KIND.set("");
        // 出口四行表（v1166 wei 改定版，差异清
        // 单以此为准，supersede v1143 表）：
        // ① 社死关+耳机模式关 → 正常播报（跟
        // 随系统）；② 社死关+耳机模式开 → 仅
        // 耳机播报（在家在外同规，下方耳机门
        // 原判）；③ 社死开+耳机模式关 → 位置
        // 表：在家扬声器（出口判定钉）、出门
        // 戴耳机走耳机、出门没戴耳机不出声
        // （本块 why=away-silent）；④ 社死开+
        // 耳机模式开 → 仅耳机全程优先（v1166
        // 新改：不管在家/出门/不确定都照耳机
        // 走、没戴不出声，位置表不得覆盖——
        // 本门在家格不再破例放行、落下方耳机
        // 扫描；本块 away-silent 只在「确信出
        // 门+没耳机」时先行命中，结论同为不
        // 播）。手动出口凌驾全表（本块先看手
        // 动未设才生效）；判定拿不准
        // （UNKNOWN）不压、照原口径走。
        // v1179 细化（wei 2026-12-08 20:06 改
        // 定出口新宪法，supersede 上表③与末句
        // 的 UNKNOWN 口径）：社死收窄为纯扬声
        // 器开关——仅耳机关时，判定未确信在
        // 家（出门/不确定）+ 没插耳机一律在本
        // 门拦下（why=speaker-switch），不许
        // 交付腿把声音漏到扬声器；插着耳机照
        // 旧放行走耳机（关扬声器≠静音）。④格
        // （仅耳机开）的 away-silent 先行块保
        // 留原样（那是仅耳机自家门的收口）。
        if (node != NODE_TEST
                && speakerSwitchClosed(ac)
                && !headphonePresent(ac)) {
            int v = homeVerdict(ac);
            log("Voice gate speaker-switch node="
                    + nodeName(node)
                    + " verdict="
                    + (v == HOME_VERDICT_AWAY
                            ? "away" : "unknown")
                    + " why=speaker-switch");
            // 「最近判定」快照落账（静默出口的
            // 一条）：为拿 det 再评估一次（紧
            // 接刚判过，二次评估无新增副作
            // 用），出口记 silent。
            StringBuilder sb = new StringBuilder();
            verdictRouted(ac, "home", sb);
            writeSnapFromDet(ac, sb.toString(),
                    "silent", "speaker-switch",
                    nodeName(node));
            GATE_BLOCK_KIND.set("speaker-switch");
            return false;
        }
        if (node != NODE_TEST
                && FeatureFlags.voiceHomeSpeaker
                && FeatureFlags.voiceHeadphoneOnly
                && (FeatureFlags.voiceOutletManual
                        == null
                        || FeatureFlags.voiceOutletManual
                                .isEmpty())
                && homeVerdict(ac)
                        == HOME_VERDICT_AWAY
                && !headphonePresent(ac)) {
            log("Voice gate away-silent node="
                    + nodeName(node)
                    + " why=away-silent");
            // v1167: 「最近判定」快照落账（静
            // 默出口的一条）：为拿 det 再评估
            // 一次（紧接刚判过的 AWAY，二次评
            // 估无新增副作用），出口记 silent。
            StringBuilder sb = new StringBuilder();
            verdictRouted(ac, "home", sb);
            writeSnapFromDet(ac, sb.toString(),
                    "silent", "away-silent",
                    nodeName(node));
            return false;
        }
        // v1182: 早退条件收口——手动钉耳机在场
        // 时不许在此早退：无论仅耳机播报开关如
        // 何，都要落下方耳机扫描（补 v1181 回执
        // 核出的漏音格：旧实现在仅耳机关时手动
        // 耳机在此直接放行、交付不钉路由，无耳
        // 机时声音漏到扬声器）。复用点（wei 定
        // 明）：手动钉耳机 = 手动进入仅耳机播
        // 报的同一套门——下方扫描段就是仅耳机
        // 模式本体（scanHeadphones 指定耳机扫
        // 描 + 同一放行口径），手动值只是换了
        // 触发方，不另造第二套耳机逻辑。手动
        // 耳机只经面板手动片状态钮到达。
        if (node == NODE_TEST
                || (!FeatureFlags.voiceHeadphoneOnly
                        && !"headphone".equals(
                                FeatureFlags
                                        .voiceOutletManual))) {
            return true;
        }
        // v1091: 出口判定（wei 纠正点按语义后的
        // 定版）——耳机模式内先定「有效出口」：
        // 手动选择（voiceOutletManual，面板出口
        // 片点按落下）优先：手动扬声器 → 直接放
        // 行；手动耳机 → 破例整路不走、落下面查
        // 耳机。手动未设才轮到自动（到家破例）：
        // v1030 破例本体（v1085 起受
        // voiceHomeBypass 开关管，默认开）——在
        // 熟地方不查耳机、照常外放；判定顺序
        // v1086 定死：先看 WiFi（家条目记了
        // BSSID 且当前 WiFi 读得到 → 对上放行、
        // 对不上算不在家不再看坐标），没记/读不
        // 到才落回坐标路（familiarPlaceName，
        // 60 米）。有效出口 = 耳机时落到下面的
        // 扫描原判（没戴指定耳机照旧不播）。
        String outletManual =
                FeatureFlags.voiceOutletManual;
        if ("speaker".equals(outletManual)) {
            log("Voice gate outlet manual speaker"
                    + " node=" + nodeName(node));
            return true;
        }
        // v1166 优先级改版（wei 改定）：手动出
        // 口 > 仅耳机播报 > 社死位置表 > 跟随系
        // 统。本门现在处在仅耳机一层（上方已滤
        // 过仅耳机关的情形）：用户明示只走耳机
        // 时，在家格也照耳机走、没戴不出声——
        // v1143 的「社死位置表在家格放行」块
        // （社死开+判定在家 → 不落耳机扫描直
        // 接放行、交付钉扬声器）就此整段退
        // 役：位置表只在仅耳机关时生效，其在
        // 家扬声器由 outletWithDetail 在交付
        // 时钉（仅耳机关时本门在上方已直接放
        // 行、不经此处）。手动耳机在场同理落
        // 下方扫描原判（手动凌驾全表）。
        // v1087: 设备扫描抽成共用判定 scanHeadphones
        // （面板底条出口片问「在耳没」走同一套，见
        // designatedHeadphoneWorn）；本门只负责按结
        // 论打日志锚 + 定放行，结论口径逐值不变。
        // v1182: 手动钉耳机 + 仅耳机关这条新收
        // 口路打一行专属锚，与仅耳机开时的同路
        // 扫描区分（回执对账用）。
        if ("headphone".equals(outletManual)
                && !FeatureFlags.voiceHeadphoneOnly) {
            log("Voice gate outlet manual headphone"
                    + " scan node=" + nodeName(node)
                    + " (manual pin, door off)");
        }
        String[] hpName = new String[1];
        Throwable[] hpFail = new Throwable[1];
        int hp = scanHeadphones(ac, hpName, hpFail);
        if (hp == HP_SCAN_MATCH) {
            log("Voice gate headphone ok "
                    + hpName[0]
                    + " node=" + nodeName(node));
            return true;
        }
        if (hp == HP_SCAN_MATCH_BY_NAME) {
            log("Voice gate headphone ok "
                    + hpName[0]
                    + " (by name) node="
                    + nodeName(node));
            return true;
        }
        if (hp == HP_SCAN_NOT_DESIGNATED) {
            log("Voice gate headphone skip"
                    + " (not designated) node="
                    + nodeName(node) + " want="
                    + FeatureFlags.voiceHeadphoneName);
            return false;
        }
        if (hp == HP_SCAN_NO_AM) {
            log("Voice gate headphone skip (none)"
                    + " node=" + nodeName(node)
                    + " (no audio manager)");
            return false;
        }
        if (hp == HP_SCAN_FAIL) {
            log("Voice gate headphone skip (none)"
                    + " node=" + nodeName(node)
                    + " (query fail " + hpFail[0] + ")");
            return false;
        }
        log("Voice gate headphone skip (none)"
                + " node=" + nodeName(node));
        return false;
    }

    // v1087: 耳机在耳扫描结论（headphoneGatePass
    // 与面板出口片共用一套判定，不许另立）。
    private static final int HP_SCAN_MATCH = 0;
    private static final int HP_SCAN_MATCH_BY_NAME = 1;
    private static final int HP_SCAN_NOT_DESIGNATED = 2;
    private static final int HP_SCAN_NONE = 3;
    private static final int HP_SCAN_NO_AM = 4;
    private static final int HP_SCAN_FAIL = 5;

    /**
     * v1087: 耳机在耳扫描——遍历输出设备找耳机类
     * 设备；未指定耳机时任意一副命中即 MATCH，指
     * 定了只认那副蓝牙耳机（地址命中 MATCH、地址
     * 读不到退产品名 MATCH_BY_NAME）；有耳机在场
     * 但不是指定的回 NOT_DESIGNATED，一副都没有
     * 回 NONE。nameOut 回命中产品名、failOut 回查
     * 询异常（都可为 null）。本函数不打日志、不看
     * 门开关与熟地方破例——纯设备判定。
     */
    private static int scanHeadphones(Context ac,
            String[] nameOut, Throwable[] failOut) {
        String want = FeatureFlags.voiceHeadphoneAddr;
        boolean designated = want != null
                && !want.trim().isEmpty();
        try {
            AudioManager am = (AudioManager) ac
                    .getSystemService(
                            Context.AUDIO_SERVICE);
            if (am == null) {
                return HP_SCAN_NO_AM;
            }
            AudioDeviceInfo[] devs = am.getDevices(
                    AudioManager.GET_DEVICES_OUTPUTS);
            boolean anyHeadphone = false;
            if (devs != null) {
                for (AudioDeviceInfo d : devs) {
                    if (d == null || !d.isSink()) {
                        continue;
                    }
                    int type = d.getType();
                    if (!isHeadphoneType(type)) {
                        continue;
                    }
                    anyHeadphone = true;
                    if (!designated) {
                        if (nameOut != null) {
                            nameOut[0] = String.valueOf(
                                    d.getProductName());
                        }
                        return HP_SCAN_MATCH;
                    }
                    if (isBluetoothType(type)) {
                        String addr = null;
                        try {
                            addr = d.getAddress();
                        } catch (Throwable ignored) {
                        }
                        if (addr != null
                                && addr.equalsIgnoreCase(
                                        want.trim())) {
                            if (nameOut != null) {
                                nameOut[0] = String
                                        .valueOf(d
                                                .getProductName());
                            }
                            return HP_SCAN_MATCH;
                        }
                        // 地址读不到时退而比对产品名
                        // （指定名是选择页从配对名单
                        // 存的真名）。
                        String wantName =
                                FeatureFlags
                                        .voiceHeadphoneName;
                        if ((addr == null
                                || addr.isEmpty())
                                && wantName != null
                                && !wantName.isEmpty()
                                && wantName.equals(
                                        String.valueOf(d
                                                .getProductName()))) {
                            if (nameOut != null) {
                                nameOut[0] = String
                                        .valueOf(d
                                                .getProductName());
                            }
                            return HP_SCAN_MATCH_BY_NAME;
                        }
                    }
                }
            }
            if (designated && anyHeadphone) {
                return HP_SCAN_NOT_DESIGNATED;
            }
            return HP_SCAN_NONE;
        } catch (Throwable t) {
            if (failOut != null) {
                failOut[0] = t;
            }
            return HP_SCAN_FAIL;
        }
    }

    /**
     * v1087: 「要认的那副耳机正戴着没」——面板底
     * 条出口片专用问法，与 headphoneGatePass 的设
     * 备扫描同一套判定（scanHeadphones）：未指定
     * 耳机时任意耳机在耳即 true，指定了只认那
     * 副。查询异常按没戴处理。本问法只管在耳；
     * 片显有效出口 v1091 起走 effectiveOutlet
     * （手动优先、破例自动靠后），两者在建片
     * 处并问。
     */
    public static boolean designatedHeadphoneWorn(
            Context ac) {
        if (ac == null) {
            return false;
        }
        int r = scanHeadphones(ac, null, null);
        return r == HP_SCAN_MATCH
                || r == HP_SCAN_MATCH_BY_NAME;
    }

    /**
     * v1058: 临时静默门——返回 true = 放行出声，
     * false = 本次跳过（丢弃点的日志锚由调用点
     * 打）。判定不另立一套、直接借画面侧同一本
     * 账：带源通知的条目问 TempSilence
     * .shouldQueue 对这条通知的结论（普通通知静
     * 默期被排队 → 不播；来电突破与音乐/下载/实
     * 况豁免都在 shouldQueue 内部 → 照常播；闸
     * 门处命中连发/@我突破被放行的，源通知带
     * gateBrokeThrough 标记 → 照常播）；没有源
     * 通知的条目（摘要/心语/主动提醒/早报）问全
     * 局压制结论 TempSilence.suppressionOn。试
     * 听（NODE_TEST，用户主动点的）与下载完成
     * （NODE_DOWNLOAD，其源恒为 shouldQueue 豁
     * 免的下载类、画面侧照常弹）不走本门。静默
     * 关着时两道判定恒为放行。判定异常按放行处
     * 理并留日志——守播报链全程 fail-open 的老
     * 规矩，绝不因这道门把播报拖崩。本函数三个
     * 调用点（speak / speakArrivalMerged 入队门
     * + workerLoop 交付前复查）同口径。
     */
    private static boolean tempSilenceGatePass(
            Context ac, int node, NotifData src) {
        if (node == NODE_TEST || node == NODE_DOWNLOAD) {
            return true;
        }
        // v1260: 诊断测试开关「解除拦截（测试）」开
        // 着时，诊断页点的测试不走临时静默门。
        if (testBypassOn()) {
            return true;
        }
        try {
            if (src != null) {
                if (src.gateBrokeThrough) {
                    return true;
                }
                return !TempSilence.shouldQueue(ac, src);
            }
            return !TempSilence.suppressionOn(ac);
        } catch (Throwable t) {
            log("Voice gate temp-silence check fail "
                    + t);
            return true;
        }
    }

    /**
     * v1193: 场景门（wei 15:33 总闸）——游戏/影视模
     * 式（场景压制）中，除突破通知外所有播报节点一
     * 律不许出声。返回 true = 放行，false = 本次丢
     * 弃（回执由调用点打 Voice scene-block）。
     *
     * 判定不另立一套：场景状态读守卫翻转时落盘的
     * SceneStateFile（守卫在 SystemUI 进程、本类多
     * 进程加载，静态字段够不着；读不到/异常按不在
     * 场景处理）；突破判定借现行账——源通知带
     * gateBrokeThrough 标记（@提及/连发突破在画面
     * 侧闸门处盖的），或源通知的应用在 SceneExcep-
     * tions 例外名单里。没有源通知的条目（摘要/心
     * 语/早报/到家提醒等）在场景中一律拦下、当场
     * 丢弃不补播——时效内容，出场后由各自机制重新
     * 评估（心语引擎的场景跟随开关管的是画面闪、
     * 与本门无关，语义不动）。通知类播报不在本门
     * 另设延迟队列：普通到达播报在画面侧本就进场
     * 景队列，出场 flush 重走 popCapsule 时已不在
     * 场景、本门自然放行（与现行补发口径一致）。
     * 本门只加「场景中不许」一层，排在静默门之后
     * 同层调用，不改写总开关/锁屏/耳机/静默诸门的
     * 既有结论。场景模式关着时恒放行。判定异常按
     * 放行处理并留日志——守播报链 fail-open 老规
     * 矩。本函数三个调用点（speak / speakArrival-
     * Merged 入队门 + workerLoop 交付前复查）与静
     * 默门同口径。
     */
    private static boolean sceneGatePass(
            Context ac, int node, NotifData src) {
        try {
            if (!FeatureFlags.sceneMode) {
                return true;
            }
            if (!SceneStateFile.sceneSuppressed()) {
                return true;
            }
            if (src != null
                    && (src.gateBrokeThrough
                            || (src.pkg != null
                                    && SceneExceptions
                                            .isExcepted(
                                                    src.pkg)))) {
                return true;
            }
            return false;
        } catch (Throwable t) {
            log("Voice gate scene check fail " + t);
            return true;
        }
    }

    // v1030: 熟地方名单缓存——学到的地点变得慢，
    // prefs+样本账的解析 5 分钟缓存一份；但「在
    // 不在」的距离判定每次现算、不缓存结论（交
    // 付前复查要的是当刻位置）。
    private static final Object PLACES_LOCK =
            new Object();
    private static volatile long placesCacheAt = 0L;
    private static volatile double[][] placesCache =
            new double[0][];
    private static volatile String[] placesNames =
            new String[0];

    /**
     * v1030: 人在熟地方时返回地名，不在返回
     * null。熟地方与半径口径见 learnedPlaces /
     * currentPreciseFix；样本点只有网格坐标、没
     * 有半径字段，半径 v1146 随全项目统一改
     * 100 米（前值 60 米，v1139 wei 改定；再
     * 前 150 米，v1086 定，原 300 米；只本判
     * 定用、学习台账与其他距离口径不跟），
     * 定位精度自报值叠加进半
     * 径（精度自报越准、叠加量越小，诚实计算）。任何一环
     * 拿不到都返回 null = 不在，落回耳机门原判。
     */
    private static String familiarPlaceName(
            Context ac) {
        return familiarPlaceName(ac, null);
    }

    /** v1137: 带判定细节的变体（det 可为 null）：
     * 把「为什么不在」写清——没地点账 / 没取到
     * 点 / 取到的点是哪路、多准、多旧、离最近的
     * 熟地方多远，供出口回执自证。判定口径与无
     * 细节版逐值一致（同一份本体）。 */
    private static String familiarPlaceName(
            Context ac, StringBuilder det) {
        try {
            if (ac == null) {
                if (det != null) {
                    det.append("noctx");
                }
                return null;
            }
            double[][] places = learnedPlaces(ac);
            if (places.length == 0) {
                if (det != null) {
                    det.append("places=0");
                }
                return null;
            }
            android.location.Location fix =
                    currentPreciseFix(ac);
            if (fix == null) {
                if (det != null) {
                    det.append("nofix");
                }
                return null;
            }
            float acc = fix.hasAccuracy()
                    ? fix.getAccuracy() : 0f;
            float bestDist = Float.MAX_VALUE;
            float[] dist = new float[1];
            for (int i = 0; i < places.length; i++) {
                android.location.Location
                        .distanceBetween(
                                fix.getLatitude(),
                                fix.getLongitude(),
                                places[i][0],
                                places[i][1], dist);
                if (dist[0] < bestDist) {
                    bestDist = dist[0];
                }
                if (dist[0] <= 100f + acc) {
                    if (det != null) {
                        det.append("fix=")
                                .append(fix.getProvider())
                                .append(" acc=")
                                .append((int) acc)
                                .append(" ageS=")
                                .append((System
                                        .currentTimeMillis()
                                        - fix.getTime())
                                        / 1000)
                                .append(" dist=")
                                .append((int) dist[0]);
                    }
                    return placesNames[i];
                }
            }
            if (det != null) {
                det.append("fix=")
                        .append(fix.getProvider())
                        .append(" acc=")
                        .append((int) acc)
                        .append(" ageS=")
                        .append((System
                                .currentTimeMillis()
                                - fix.getTime()) / 1000)
                        .append(" bestDist=")
                        .append(bestDist
                                == Float.MAX_VALUE
                                ? -1 : (int) bestDist)
                        .append(" miss");
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * v1086: 到家 WiFi 判定——返回 1 = 到家（当
     * 前 BSSID 与家条目记下的一致）、0 = 不在家
     * （记了 BSSID 且当前 WiFi 读得到、但对不
     * 上——判定已成立，上层不再落坐标路）、
     * -1 = 无从判定（家没记 WiFi / 当前读不到
     * 连接中的 WiFi），上层落回坐标路。WiFi 记
     * 录只属于手动设的家：homeManualKey 与当
     * 前 homeKey 对不上时视为没记（v1140 起学
     * 家永不覆盖手动身份，对不上只剩历史脏状
     * 态等异常情形，本问法保留作安全网）。
     * nameOut 回填显示名（homeText
     * 优先、否则 SSID、再否则「家」）。只读当
     * 前连接状态、不扫描周边；任何一环读不到
     * 一律 -1、静默 fail-open 回坐标路。
     */
    private static int homeWifiVerdict(Context ac,
            String[] nameOut) {
        return homeWifiVerdict(ac, nameOut, null);
    }

    /** v1137: 带判定细节的变体（det 可为 null）：
     * -1 的四种成因（没存 BSSID / 手动标记对不
     * 上 / 当前 WiFi 读不到 / 台账读不到）逐一
     * 写清，供出口回执自证——旧版四种成因全压
     * 成一个静默 -1，到家失效时无从对账。判定
     * 口径与无细节版逐值一致（同一份本体）。 */
    private static int homeWifiVerdict(Context ac,
            String[] nameOut, StringBuilder det) {
        try {
            if (ac == null) {
                if (det != null) {
                    det.append("noctx");
                }
                return -1;
            }
            android.content.SharedPreferences sp =
                    placesPrefs(ac);
            if (sp == null) {
                if (det != null) {
                    det.append("noprefs");
                }
                return -1;
            }
            String bssid = sp.getString(
                    "homeWifiBssid", "");
            String manualKey = sp.getString(
                    "homeManualKey", "");
            String homeKey = sp.getString(
                    "homeKey", "");
            if (bssid == null || bssid.isEmpty()) {
                if (det != null) {
                    det.append("stored=none");
                }
                return -1;
            }
            if (det != null) {
                det.append("stored=..")
                        .append(bssid.length() >= 5
                                ? bssid.substring(
                                        bssid.length() - 5)
                                : bssid);
            }
            if (manualKey == null
                    || manualKey.isEmpty()
                    || !manualKey.equals(homeKey)) {
                if (det != null) {
                    det.append(" manualMismatch");
                }
                return -1;
            }
            String cur = currentWifiBssid(ac);
            if (cur == null) {
                if (det != null) {
                    det.append(" cur=unreadable");
                }
                return -1;
            }
            if (det != null) {
                det.append(" cur=..")
                        .append(cur.length() >= 5
                                ? cur.substring(
                                        cur.length() - 5)
                                : cur)
                        .append(cur.equalsIgnoreCase(
                                bssid.trim())
                                ? " match" : " diff");
            }
            if (nameOut != null) {
                String ht = sp.getString("homeText",
                        "");
                String ssid = sp.getString(
                        "homeWifiSsid", "");
                nameOut[0] = ht != null
                        && !ht.isEmpty() ? ht
                        : (ssid != null
                                && !ssid.isEmpty()
                                ? ssid : "家");
            }
            return cur.equalsIgnoreCase(
                    bssid.trim()) ? 1 : 0;
        } catch (Throwable t) {
            return -1;
        }
    }

    // v1089: 到家三态判定（破例压制解除与面板出
    // 口片显形共用同一口径）。v1146 改证据制
    // （wei 批准并封版）：四组证据投票 + 2/3 仲
    // 裁，旧「WiFi 先行、坐标 60 米兜底」的顺序
    // 判法整套退役。背景：没连 WiFi + 室内 GPS
    // 漂移时旧口径把在家判成出门、被社死位置表
    // 的 away-silent 格误静默。
    // 四组证据（各投 Y=在家 / N=不在家 / U=弃
    // 权，ev 回执逐组列明）：
    //   wifi —— 连接命中家 BSSID 集合（手动记的
    //     + 双频学习补记的 homeWifiBssidSet）=
    //     铁证 Y（ev 记 Y）；没连上时读系统扫描
    //     缓存（getScanResults、不自起扫描）与
    //     「家 WiFi 扫描指纹」（确信在家样本沉
    //     淀、出现 ≥3 次转正）交集达多数派（命
    //     中 ≥3 且 ≥ 典型命中数一半）投 scan；
    //     连着外网或扫描可用但没命中投 N；WiFi
    //     关且系统扫描不可用投 U。
    //   cell —— 当前基站集合与「家基站指纹」
    //     （确信在家采样、≥3 个采样日转正）有
    //     交集投 Y；采样到但无交集投 N；无样本
    //     /无权限投 U。室内可用、不依赖 GPS。
    //   bt —— 当前可见蓝牙（已连接设备 + 节拍
    //     BLE 扫描缓存）与「家蓝牙指纹」（确信
    //     在家样本、出现 ≥3 次转正）交集达阈值
    //     投 Y；可见非空但没达投 N；蓝牙关/无
    //     权限/无样本投 U。不主动高频扫描：扫
    //     描只搭学习节拍（≥10 分钟）顺手做一轮
    //     6 秒，结果落缓存供各进程读。
    //   gps —— 离判定中心（手动点 + 自校准偏
    //     移）dist ≤ 100+acc 投 Y；dist − acc
    //     > 300 为确信远（出门票）；中间带与没
    //     新鲜点（>30 分钟）投 U。
    // 气压不单独成组、只作复核票：投票 1:1 僵
    // 持时，当刻气压落在学到的「家气压带」
    // （确信在家样本的滚动基线 ±max(1.2hPa,
    // 2σ)、样本 ≥5 才启用）内，给在家方向加
    // 一票破局（ev 记 baro:tie-home）；无气压
    // 传感器/无样本时此机制静默不存在。
    // 仲裁：在家 = WiFi 铁证单组直判，或任两
    // 组投 Y（气压破局后达两票同理）；出门
    // （严口径）= 坐标确信远、且没有任何一组
    // 投在家、且持续成立 10 分钟（homeVerdict-
    // AwaySince 起算、沿既有节拍评估、不新起
    // 轮询）。其余一律 UNKNOWN——消费方只有确
    // 信 AWAY 才许静默，UNKNOWN 按正常播报走。
    // 学习侧写（确信在家 + 节流 10 分钟）：双
    // 频 BSSID 候选（连续 2 次入集合）、WiFi
    // 扫描指纹计数、基站指纹采样、蓝牙指纹计
    // 数、气压基线、家中心自校准（WiFi 铁证 +
    // acc ≤30m 新鲜点：向该点小步加权、单步
    // ≤10m、总漂移 ≤50m；手动重设家清零）。
    // 判定每次变化打一行 Place verdict 回执
    // （place=home|work 按地点分开、ev 逐组列
    // 投票）。引擎按地点通用化：家与工作共用
    // 本引擎，各地点的指纹/锚点/校准按
    // prefix（home/work）分键存、互不串扰。
    private static final int HOME_VERDICT_HOME = 1;
    private static final int HOME_VERDICT_AWAY = 0;
    private static final int HOME_VERDICT_UNKNOWN =
            -1;
    private static final float HOME_RADIUS_M = 100f;
    private static final double HOME_AWAY_FAR_M =
            300.0;
    private static final long HOME_LEARN_THROTTLE_MS =
            10L * 60000L;

    // ---- v1180: 判定实时取证 + 读数留存 + 状态
    // 惯性（wei 2026-12-08 21:1x 连定）----
    // 病根实证（v1179 真机 _76/_77）：21:09:17
    // Facebook 通知到达时判定 ev=wifi:U0 cell:U0
    // bt:Y gps:U0 → unknown → 被扬声器开关拦下
    // 未播；21:07 同地点刚判 home。四组证据旧
    // 读法全是系统瞬时缓存（WiFi 扫描缓存过期、
    // 基站名单换区空窗、室内定位无点），三组同
    // 秒断粮。wei 定方向：实时获取证据、记忆
    // 本指纹只是对比基准；触发保鲜由触发层负
    // 责（WiFi 连接态开关 / 基站变化查询会话
    // / 断开 proving / 解锁 / 蓝牙变化 / 到家
    // 节拍，见下方统一触发骨架）。本包早先补
    // 定的「每条通知附带一次实时取证」已被
    // wei 21:40 改定撤下：通知侧直接读引擎维
    // 护中的结论。到家提醒走自家门（verdict-
    // FetchFirst / homeRemindEnabled，不挂社
    // 死门）。取证耗电按组入 PowerStats
    // verdict-fetch 账（noteVerdictFetch）。
    //
    // 取证本体只跑在 App 主进程（通知监听所在
    // 进程，与判定评估同进程）：四组并行主动取
    // ——WiFi startScan 后轮询等新结果落地、基
    // 站 requestCellInfoUpdate 主动刷新（回调
    // 没落地回落直读）、定位 v1186 两段式
    // （见 fetchGpsInto：找家阶段 GPS＋网络
    // 双腿、落判到家后的通知轮只走网络；旧
    // 点直用/快组免采/被动喂点三招两段共
    // 用）、蓝牙只读已连接（不
    // 主动扫）。整场有界：各组截止 = 开始 +2.5
    // 秒，超时用已到手的部分，绝不阻塞播报本
    // 体（评估侧等待同口径封顶）。取证结果存
    // sFetch 快照（20 秒内复用、合并连发），
    // verdictEval 优先吃快照（src=fresh），其
    // 次现读（live），读空再吃读数留存
    // （carry，10 分钟内最后一笔非空读数，存
    // 本引擎自家账 flymebobo_places 的
    // <prefix>Carry* 键，与指纹/状态同册同主），
    // 全空才 empty。src 逐组进 det/回执，不许
    // 静默顶替。
    private static final long FETCH_BUDGET_MS =
            2500L;
    private static final long FETCH_REUSE_MS =
            20000L;
    private static final long CARRY_WINDOW_MS =
            10L * 60000L;

    private static final class FetchSnap {
        long at;
        String key;
        String trigger;
        boolean wifiGot;
        boolean cellGot;
        // v1183: 基站本趟走的路（cb = 回调刷
        // 新落地、direct = 回落直读），回执对账。
        String cellVia = "";
        boolean gpsGot;
        // v1186: 定位腿来源（network = 主动网
        // 络取点 / lastknown = ≤60 秒旧点直用
        // / carry = 本趟无鲜点、评估侧吃现读
        // 与留存 / skip = 快组够票整趟免采）
        // 与跳采标记、旧点年龄，回执对账用。
        String gpsSrc = "";
        boolean gpsSkip;
        // 跳采因：quorum = 快组够票/铁证定
        // 局；fast-all-n = 快组全 N、定位翻
        // 不了盘。
        String gpsSkipWhy = "";
        long gpsAgeMs = -1;
        java.util.Set<String> scan =
                new java.util.HashSet<>();
        String curBssid;
        java.util.Set<String> cells =
                new java.util.HashSet<>();
        java.util.Set<String> btConn =
                new java.util.HashSet<>();
        android.location.Location fix;
        long msWifi;
        long msCell;
        long msGps;
        long msBt;
        long msTotal;
    }

    private static volatile FetchSnap sFetch;
    private static volatile
            java.util.concurrent.CountDownLatch
            sFetchLatch;
    private static volatile long sFetchStartMs;
    private static final Object FETCH_LOCK =
            new Object();
    private static final
            java.util.concurrent.ExecutorService
            FETCH_EXEC =
            java.util.concurrent.Executors
                    .newSingleThreadExecutor(r -> {
                        Thread t = new Thread(r,
                                "verdict-fetch");
                        t.setDaemon(true);
                        return t;
                    });
    private static final
            java.util.concurrent.ExecutorService
            FETCH_CB_EXEC =
            java.util.concurrent.Executors
                    .newCachedThreadPool(r -> {
                        Thread t = new Thread(r,
                                "verdict-fetch-cb");
                        t.setDaemon(true);
                        return t;
                    });

    private static String verdictName(int v) {
        return v == HOME_VERDICT_HOME ? "home"
                : v == HOME_VERDICT_AWAY ? "away"
                        : "unknown";
    }

    /** 快照是否还在复用窗内（评估/合并共用）。 */
    private static FetchSnap snapFreshNow() {
        FetchSnap s = sFetch;
        if (s == null) {
            return null;
        }
        return System.currentTimeMillis() - s.at
                <= FETCH_REUSE_MS ? s : null;
    }

    private static void awaitLatchBounded(
            java.util.concurrent.CountDownLatch l) {
        if (l == null) {
            return;
        }
        long remain = sFetchStartMs + FETCH_BUDGET_MS
                + 500L - System.currentTimeMillis();
        if (remain <= 0) {
            return;
        }
        try {
            l.await(remain,
                    java.util.concurrent.TimeUnit
                            .MILLISECONDS);
        } catch (Throwable ignored) {
        }
    }

    /** 取证一轮（调用线程即取证线程）：认领闩
     *  已被他人占/快照还新鲜时回 null（调用方转
     *  等待/复用）。全程 fail-open：异常只让本
     *  轮无快照，判定回落现读/carry 老路。 */
    private static FetchSnap doFetch(Context ac,
            String key, String trigger) {
        return doFetchInternal(ac, key, trigger,
                false);
    }

    /** force = 到家查询会话的轮次取证：不吃
     *  20 秒复用窗（会话要每轮鲜值），但仍与
     *  在飞取证互斥（调用方先等闩）。 */
    private static FetchSnap doFetchInternal(
            Context ac, String key, String trigger,
            boolean force) {
        java.util.concurrent.CountDownLatch latch;
        synchronized (FETCH_LOCK) {
            if (sFetchLatch != null
                    || (!force
                            && snapFreshNow()
                                    != null)) {
                return null;
            }
            latch = new java.util.concurrent
                    .CountDownLatch(1);
            sFetchLatch = latch;
            sFetchStartMs =
                    System.currentTimeMillis();
        }
        FetchSnap snap = new FetchSnap();
        snap.key = key;
        snap.trigger = trigger;
        long t0 = sFetchStartMs;
        try {
            final Context app =
                    ac.getApplicationContext() != null
                            ? ac.getApplicationContext()
                            : ac;
            // 蓝牙：只读已连接，同步快回。
            long b0 = System.currentTimeMillis();
            snap.btConn = btConnectedSet(app);
            snap.msBt = System.currentTimeMillis()
                    - b0;
            // v1186: 被动定位喂点顺手保挂（只
            // 收系统分发、不主动请求，见
            // ensurePassiveFeed）。
            ensurePassiveFeed(app);
            // v1186 两段编排：先采 WiFi/基站两
            // 组快组（蓝牙已同步在手），按现行
            // 票制预判——两地都已被快组定局
            // （铁证/够票判家，或无任何可比材
            // 料）时定位腿整趟免采（gpsSkip=
            // quorum）；否则才采定位（双腿/
            // 网络单腿按模式分，见下方与
            // fetchGpsInto）。
            Thread tw = new Thread(() -> {
                fetchWifiInto(app, snap, t0);
            }, "verdict-fetch-wifi");
            Thread tc = new Thread(() -> {
                fetchCellInto(app, snap, t0);
            }, "verdict-fetch-cell");
            tw.start();
            tc.start();
            joinBounded(tw, t0);
            joinBounded(tc, t0);
            // 跳采与模式无关：快组已定局就免
            // 采（全排除轮若快组已判家本就无
            // 从排除、快组没定局则照常采定位，
            // 见 fastGroupsSettle 注）。
            // 模式（wei 两段式）：已落判到家
            // 的通知刷新轮（trigger=notif 且
            // 持久态 home）定位腿只走网络；其
            // 余轮（找家阶段）GPS＋网络双腿。
            final boolean notifMode =
                    "notif".equals(trigger)
                            && isLatchedHome(app);
            String settleWhy = fastGroupsSettle(
                    app, snap, trigger);
            if (settleWhy != null) {
                snap.gpsSkip = true;
                snap.gpsSkipWhy = settleWhy;
                snap.gpsSrc = "skip";
                snap.msGps = 0;
            } else {
                Thread tg = new Thread(() -> {
                    fetchGpsInto(app, snap, t0,
                            notifMode);
                }, "verdict-fetch-gps");
                tg.start();
                joinBounded(tg, t0);
            }
            snap.at = System.currentTimeMillis();
            snap.msTotal = snap.at - t0;
            sFetch = snap;
            // 耗电入账：只记实际发生的取证（本
            // 函数被认领成功才走到这里）。
            PowerStats.noteVerdictFetch(
                    snap.msTotal, snap.msWifi,
                    snap.msCell, snap.msGps,
                    snap.msBt);
        } catch (Throwable t) {
            log("Verdict fetch fail trigger="
                    + trigger + " " + t);
        } finally {
            latch.countDown();
            synchronized (FETCH_LOCK) {
                if (sFetchLatch == latch) {
                    sFetchLatch = null;
                }
            }
        }
        // 回执：结论与触发源/通知 key 对账一行
        // （闩已放开后现算，不占取证线程的锁）。
        // 例外：取证若是评估线程内联发起的（连
        // 接期间 wifi-on 前置，调用方正持评估
        // 锁），回执评估会与调用方互等——跳过
        // 本行评估，结论由调用方那拍评估自证
        // （其 det 带 fsrc/fms）。
        try {
            if (Thread.holdsLock(VERDICT_LOCK)) {
                log("Verdict fetch trigger="
                        + trigger
                        + (key != null
                                ? " key=" + key : "")
                        + " ms=" + snap.msTotal
                        + " cellvia="
                        + (snap.cellVia == null
                                || snap.cellVia
                                        .isEmpty()
                                ? "none" : snap.cellVia)
                        + " gpsSrc="
                        + snap.gpsSrc
                        + (snap.gpsSkip
                                ? " gpsSkip="
                                        + snap.gpsSkipWhy
                                : "")
                        + " receipt=in-caller-eval");
            } else {
                StringBuilder det =
                        new StringBuilder();
                verdictRouted(ac, "home", det);
                log("Verdict fetch trigger="
                        + trigger
                        + (key != null
                                ? " key=" + key : "")
                        + " ms=" + snap.msTotal
                        + " wms=" + snap.msWifi
                        + " cms=" + snap.msCell
                        + " gms=" + snap.msGps
                        + " bms=" + snap.msBt
                        + " got=w"
                        + (snap.wifiGot ? 1 : 0)
                        + " c" + (snap.cellGot
                                ? 1 : 0)
                        + " cellvia="
                        + (snap.cellVia == null
                                || snap.cellVia
                                        .isEmpty()
                                ? "none" : snap.cellVia)
                        + " g" + (snap.gpsGot
                                ? 1 : 0)
                        + " b1"
                        + " gpsSrc="
                        + snap.gpsSrc
                        + (snap.gpsSkip
                                ? " gpsSkip="
                                        + snap.gpsSkipWhy
                                : "")
                        + (snap.gpsAgeMs >= 0
                                ? " gpsAge="
                                        + snap.gpsAgeMs
                                : "")
                        + det.toString());
            }
        } catch (Throwable ignored) {
        }
        return snap;
    }

    private static void joinBounded(Thread t,
            long t0) {
        long remain = t0 + FETCH_BUDGET_MS
                - System.currentTimeMillis();
        if (remain <= 0) {
            return;
        }
        try {
            t.join(remain);
        } catch (Throwable ignored) {
        }
    }

    /** WiFi 主动取证：startScan 后轮询等本轮扫
     *  描结果落地（结果时间戳不早于发起时刻才
     *  算本轮的）；系统节流拒扫（startScan 假）
     *  时只取当前缓存、wifiGot 保持假（评估侧
     *  按 live/carry 老路，不冒充 fresh）。 */
    private static void fetchWifiInto(Context app,
            FetchSnap snap, long t0) {
        long s = System.currentTimeMillis();
        try {
            snap.curBssid = currentWifiBssid(app);
            android.net.wifi.WifiManager wm =
                    (android.net.wifi.WifiManager) app
                            .getSystemService(
                                    Context
                                            .WIFI_SERVICE);
            if (wm != null) {
                long startUs = android.os.SystemClock
                        .elapsedRealtime() * 1000L;
                boolean started = false;
                try {
                    started = wm.startScan();
                } catch (Throwable ignored) {
                }
                if (!started) {
                    snap.scan = collectScanSet(
                            wm.getScanResults());
                } else {
                    long deadline = t0
                            + FETCH_BUDGET_MS;
                    while (System
                            .currentTimeMillis()
                            < deadline) {
                        java.util.List<android
                                .net.wifi.ScanResult>
                                rs =
                                wm.getScanResults();
                        long newest = 0;
                        if (rs != null) {
                            for (android.net.wifi
                                    .ScanResult r
                                    : rs) {
                                if (r != null
                                        && r.timestamp
                                                > newest) {
                                    newest =
                                            r.timestamp;
                                }
                            }
                        }
                        if (newest >= startUs
                                - 1000000L) {
                            snap.scan =
                                    collectScanSet(
                                            rs);
                            snap.wifiGot = true;
                            break;
                        }
                        try {
                            Thread.sleep(150L);
                        } catch (Throwable ignored) {
                            break;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        snap.msWifi = System.currentTimeMillis()
                - s;
    }

    /** 基站主动取证（v1183 改：采集本体收口到
     *  collectCellIdsCallbackFirst，与登记共用
     *  一口）——requestCellInfoUpdate 回调落地
     *  且解析出非空 ID 集才算 fresh（cellGot）；
     *  回调返空名单/全 ID 不可解析（_81 实证：
     *  节拍/通知路径的回调 2–10ms 即返空名单，
     *  旧实现照单全收标 fresh、评估吃空集判
     *  U0 且不落 carry）不算命中，回落直读
     *  （cellGot 保持假，评估侧按 live/carry
     *  记账）。本趟走的路记 snap.cellVia，回
     *  执打 cellvia=cb|direct。等待计入整场
     *  2.5 秒预算（deadline = t0 + 预算），不
     *  拉长。 */
    private static void fetchCellInto(Context app,
            FetchSnap snap, long t0) {
        long s = System.currentTimeMillis();
        String[] via = new String[]{"direct"};
        snap.cells = collectCellIdsCallbackFirst(
                app, t0 + FETCH_BUDGET_MS, via);
        snap.cellVia = via[0];
        snap.cellGot = "cb".equals(via[0]);
        snap.msCell = System.currentTimeMillis()
                - s;
    }

    /** v1183: 基站回调刷新采集（fetch 取证与
     *  登记共用一口）：requestCellInfoUpdate
     *  请系统刷新（API 29+），deadlineMs 前落
     *  地且解析出非空 ID 集才算回调命中
     *  （via=cb，名单顺手刷新 60 秒直读缓
     *  存）；回调没落地/返空名单/全 ID 不可
     *  解析 → 回落绕缓存直读（via=direct）。
     *  返回本次采集到的 ID 集（可能为空）。
     *  整体 fail-open：任何异常都回落直读。 */
    private static java.util.Set<String>
            collectCellIdsCallbackFirst(Context app,
                    long deadlineMs, String[] via) {
        if (via != null && via.length > 0) {
            via[0] = "direct";
        }
        try {
            if (android.os.Build.VERSION.SDK_INT
                    >= 29
                    && app.checkSelfPermission(
                            android.Manifest
                                    .permission
                                    .ACCESS_FINE_LOCATION)
                            == android.content.pm
                                    .PackageManager
                                    .PERMISSION_GRANTED) {
                android.telephony.TelephonyManager
                        tm = (android.telephony
                                .TelephonyManager) app
                                .getSystemService(
                                        Context
                                        .TELEPHONY_SERVICE);
                if (tm != null) {
                    final java.util.Set<String>
                            got = new java.util
                                    .HashSet<>();
                    final java.util.concurrent
                            .CountDownLatch cl =
                            new java.util.concurrent
                                    .CountDownLatch(1);
                    tm.requestCellInfoUpdate(
                            FETCH_CB_EXEC,
                            new android.telephony
                                    .TelephonyManager
                                    .CellInfoCallback() {
                                @Override
                                public void onCellInfo(
                                        java.util.List<
                                                android
                                                .telephony
                                                .CellInfo>
                                                infos) {
                                    try {
                                        if (infos
                                                != null) {
                                            for (android
                                                    .telephony
                                                    .CellInfo
                                                    ci
                                                    : infos) {
                                                String id =
                                                        cellIdOf(
                                                                ci);
                                                if (id
                                                        != null) {
                                                    got.add(
                                                            id);
                                                }
                                            }
                                        }
                                    } catch (Throwable
                                            ignored) {
                                    }
                                    cl.countDown();
                                }

                                @Override
                                public void onError(
                                        int code,
                                        Throwable e) {
                                    cl.countDown();
                                }
                            });
                    long remain = deadlineMs
                            - System
                                    .currentTimeMillis();
                    if (remain > 0) {
                        try {
                            cl.await(remain,
                                    java.util.concurrent
                                            .TimeUnit
                                            .MILLISECONDS);
                        } catch (Throwable ignored) {
                        }
                    }
                    if (!got.isEmpty()) {
                        if (via != null
                                && via.length > 0) {
                            via[0] = "cb";
                        }
                        // 回调名单是最新鲜的一
                        // 份：顺手刷新直读缓存，
                        // 评估 live 路同源。
                        cellCache = new java.util
                                .HashSet<>(got);
                        cellCacheAt = System
                                .currentTimeMillis();
                        return got;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return currentCellIdsDirect(app);
    }

    /** v1186: 持久态是否已落判到家（通知
     *  模式的判据，与 onKeptNotification 的门
     *  同口径：homeVerdictInit + homeVerdict-
     *  State == HOME）。 */
    private static boolean isLatchedHome(
            Context app) {
        try {
            android.content.SharedPreferences sp =
                    placesPrefs(app);
            return sp != null
                    && sp.getBoolean(
                            "homeVerdictInit", false)
                    && sp.getInt("homeVerdictState",
                            HOME_VERDICT_UNKNOWN)
                            == HOME_VERDICT_HOME;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---- v1186: 被动定位喂点 ----
    // App 进程挂 passive provider 被动监听：
    // 只收系统向他人请求分发的定位结果，不
    // 主动发起任何定位请求（耗电近零），收
    // 到的点存进程内一份，供定位腿的旧点直
    // 用层与系统 lastKnown 并列取用。注册只
    // 成功一次，失败不刷回执、下趟取证再试。

    private static volatile boolean
            sPassiveFeedOn;
    private static volatile android.location
            .Location sPassiveFix;
    private static final android.location
            .LocationListener PASSIVE_FEED =
            new android.location
                    .LocationListener() {
                @Override
                public void onLocationChanged(
                        android.location.Location l) {
                    if (l != null) {
                        sPassiveFix = l;
                    }
                }
            };

    private static void ensurePassiveFeed(
            Context app) {
        if (sPassiveFeedOn || !inAppProcess()) {
            return;
        }
        if (app.checkSelfPermission(
                android.Manifest.permission
                        .ACCESS_FINE_LOCATION)
                != android.content.pm
                        .PackageManager
                                .PERMISSION_GRANTED
                && app.checkSelfPermission(
                        android.Manifest.permission
                                .ACCESS_COARSE_LOCATION)
                        != android.content.pm
                                .PackageManager
                                        .PERMISSION_GRANTED) {
            return;
        }
        synchronized (PASSIVE_FEED) {
            if (sPassiveFeedOn) {
                return;
            }
            try {
                android.location.LocationManager
                        lm = (android.location
                                .LocationManager) app
                                .getSystemService(
                                        Context
                                        .LOCATION_SERVICE);
                if (lm == null) {
                    return;
                }
                lm.requestLocationUpdates(
                        android.location
                                .LocationManager
                                        .PASSIVE_PROVIDER,
                        0L, 0f, PASSIVE_FEED,
                        android.os.Looper
                                .getMainLooper());
                sPassiveFeedOn = true;
                log("Verdict passive feed on"
                        + " (listen-only; no active"
                        + " location requests)");
            } catch (Throwable ignored) {
            }
        }
    }

    /** v1186: 够新的旧点（≤60 秒）直用层：
     *  gps/network/passive 三源 lastKnown 与
     *  被动喂点并列，年龄 ≤60s 且精度可用
     *  （hasAccuracy 且 ≤1000m，与 current-
     *  PreciseFix 的剔除口径一致）者按精度
     *  择优。读的都是系统缓存/分发，不向任何
     *  provider 发起主动请求，来源 provider
     *  不限。这是「鲜点」层，与评估侧 carry
     *  10 分钟留存是两个层级、不混。 */
    private static android.location.Location
            freshLastKnown(
                    android.location
                            .LocationManager lm) {
        long now = System.currentTimeMillis();
        android.location.Location best = null;
        String[] providers = {
                android.location.LocationManager
                        .GPS_PROVIDER,
                android.location.LocationManager
                        .NETWORK_PROVIDER,
                android.location.LocationManager
                        .PASSIVE_PROVIDER};
        java.util.List<android.location.Location>
                cands = new java.util.ArrayList<>();
        for (String pr : providers) {
            try {
                android.location.Location l =
                        lm.getLastKnownLocation(pr);
                if (l != null) {
                    cands.add(l);
                }
            } catch (Throwable ignored) {
            }
        }
        android.location.Location pf = sPassiveFix;
        if (pf != null) {
            cands.add(pf);
        }
        for (android.location.Location l : cands) {
            long age = now - l.getTime();
            if (age < 0 || age > 60000L) {
                continue;
            }
            if (!l.hasAccuracy()
                    || l.getAccuracy() > 1000f) {
                continue;
            }
            if (best == null
                    || MorningReceiver.accOf(l)
                            < MorningReceiver
                                    .accOf(best)
                    || (MorningReceiver.accOf(l)
                            == MorningReceiver
                                    .accOf(best)
                            && l.getTime()
                                    > best.getTime())) {
                best = l;
            }
        }
        return best;
    }

    /** v1186: 快组预判（doFetch 两段编排的第
     *  一段收尾）：只凭本趟快照里的 WiFi/基
     *  站/蓝牙三组、按 verdictEval 现行票制
     *  复算家/工作两地——两地都已「定局」才
     *  回跳采因（非 null）：quorum = 铁证或
     *  够票判家（定位再投 Y 也只是加固、投
     *  N 不否决在家）；fast-all-n = 三组全
     *  投 N（定位至多 1 票 Y、凑不够 4 取
     *  2，本轮非家已定；仅 2of4 口径下成
     *  立，1of1 测试口径单票可翻盘、不适
     *  用）；无任何可比材料（无中心无指纹，
     *  定位票恒 U2）同 quorum。因快组票面
     *  未定（有 Y 未够票、或有组弃权/读空
     *  使定位可翻盘）回 null、照常采定位。
     *  离家全排除「定案」不在此列：那是已
     *  落判家的通知模式内落判环节，快组全
     *  N 时定位弃权与否由评估侧现读/carry
     *  决定、且每次离家落判另有 GPS 复核
     *  兜底（见 kickAwayConfirm），本预判只
     *  省「主动现采一趟鲜点」，不改评估任
     *  何一票。预判与评估同源同口径：WiFi
     *  吃快照扫描集（wifiGot 时）、基站吃快
     *  照名单（直读已刷新评估同用的 60 秒
     *  缓存）、蓝牙吃快照已连接集∪本地缓存
     *  ——评估侧同拍读到的只会同票或更全，
     *  预判恒保守（拿不准就回 null 照采）。 */
    private static String fastGroupsSettle(
            Context app, FetchSnap snap,
            String trigger) {
        try {
            if (!FeatureFlags.verdictEnabled
                    || !FeatureFlags.verdictEvGps) {
                return "quorum";
            }
            android.content.SharedPreferences sp =
                    placesPrefs(app);
            if (sp == null) {
                return null;
            }
            TestFlagsFile.refresh(app);
            boolean quorum2 = FeatureFlags
                    .verdictQuorum2of4
                    || sForceQuorum
                    || "cell-query".equals(trigger);
            int need = quorum2 ? 2 : 1;
            String[] places = {"home", "work"};
            boolean anyAllN = false;
            for (String prefix : places) {
                int settled = placeFastSettled(
                        app, sp, prefix, snap,
                        need, quorum2);
                if (settled == 0) {
                    return null;
                }
                if (settled == 2) {
                    anyAllN = true;
                }
            }
            return anyAllN ? "fast-all-n"
                    : "quorum";
        } catch (Throwable t) {
            return null;
        }
    }

    /** 单地快组定局复算（与 verdictEval 的
     *  wifi/cell/bt 三组投票逐项同口径，快照
     *  为数据源）：回 0 = 未定局；1 = 铁证/
     *  够票/无可比材料；2 = 三组全 N。 */
    private static int placeFastSettled(
            Context app,
            android.content.SharedPreferences sp,
            String prefix, FetchSnap snap,
            int need, boolean quorum2) {
        // ---- WiFi 组 ----
        boolean wifiN = false;
        int wifiVote = 0; // 1=Y -1=N 0=弃权
        if (FeatureFlags.verdictEvWifi) {
            java.util.Set<String> bssids =
                    placeBssidSet(app, sp, prefix);
            boolean iron = snap.curBssid != null
                    && bssids.contains(
                            snap.curBssid);
            if (iron) {
                return 1;
            }
            if (!snap.wifiGot) {
                // 扫描没落地：评估将现读，预
                // 判拿不准 → 未定局（无可比材
                // 料的空地在下方统一判）。
                if (!bssids.isEmpty()) {
                    return 0;
                }
            } else if (!snap.scan.isEmpty()) {
                int hits = wifiFpHits(app, sp,
                        prefix, snap.scan);
                if (hits >= 0) {
                    wifiVote = 1;
                } else if (hits == -1) {
                    wifiVote = -1;
                    wifiN = true;
                }
                // hits == -2：无指纹可比，弃权。
            } else if (snap.curBssid != null) {
                // 扫到空集但连着外网：评估投
                // 弱 N（同 eval 口径）。
                wifiVote = -1;
                wifiN = true;
            }
            if (bssids.isEmpty()
                    && snap.scan.isEmpty()
                    && placeCenter(sp, prefix)
                            == null
                    && placeCellFingerprint(sp,
                            prefix).isEmpty()
                    && placeManSet(app, sp,
                            prefix, "ManCellFp")
                                    .isEmpty()) {
                // 无 WiFi 基线、无中心、无基
                // 站指纹：蓝牙再比也凑不出可
                // 落判的局（定位票恒 U2、快
                // 组至多蓝牙 1 票且无第二票来
                // 源）——但蓝牙 Y 在 1of1 下
                // 可单票落判，故仅 2of4 下按
                // 无材料定局。
                if (quorum2) {
                    return 1;
                }
            }
        }
        // ---- 基站组 ----
        int cellVote = 0;
        if (FeatureFlags.verdictEvCell
                && !snap.cells.isEmpty()) {
            java.util.Set<String> fp =
                    placeCellFingerprint(sp,
                            prefix);
            fp.addAll(placeManSet(app, sp,
                    prefix, "ManCellFp"));
            if (!fp.isEmpty()) {
                boolean hit = false;
                for (String id : snap.cells) {
                    if (fp.contains(id)) {
                        hit = true;
                        break;
                    }
                }
                cellVote = hit ? 1 : -1;
            }
        }
        // ---- 蓝牙组 ----
        int btVote = 0;
        if (FeatureFlags.verdictEvBt) {
            java.util.Set<String> btVis =
                    new java.util.HashSet<>(
                            snap.btConn);
            btVis.addAll(btCacheSet(sp, prefix));
            if (!btVis.isEmpty()) {
                java.util.Map<String, Integer> fp =
                        parseCountMap(sp.getString(
                                prefix + "BtFp", ""));
                java.util.Set<String> promoted =
                        new java.util.HashSet<>();
                for (java.util.Map.Entry<String,
                        Integer> e
                        : fp.entrySet()) {
                    if (e.getValue() >= 3) {
                        promoted.add(e.getKey());
                    }
                }
                promoted.addAll(placeManSet(app,
                        sp, prefix, "ManBtFp"));
                if (!promoted.isEmpty()) {
                    int hits = 0;
                    for (String a : btVis) {
                        if (promoted.contains(a)) {
                            hits++;
                        }
                    }
                    int bneed = Math.min(2,
                            promoted.size());
                    btVote = (hits >= bneed
                            && hits >= 1) ? 1 : -1;
                }
            }
        }
        int y = (wifiVote == 1 ? 1 : 0)
                + (cellVote == 1 ? 1 : 0)
                + (btVote == 1 ? 1 : 0);
        if (y >= need) {
            return 1;
        }
        if (quorum2 && wifiVote == -1
                && cellVote == -1
                && btVote == -1) {
            return 2;
        }
        return 0;
    }

    /** 定位取证（v1186 两段式，wei 连定）：
     *  第一段够新的旧点直用（freshLastKnown，
     *  ≤60 秒、零主动请求、两段模式共用）；
     *  第二段主动取点按模式分腿——找家阶段
     *  （未落判到家的一切轮次）GPS＋网络双腿
     *  并行、按精度择优（现行口径不变，不设
     *  砍腿）；通知模式（已落判到家、且仅
     *  place=home 的刷新轮，notifMode 由调用
     *  方按 trigger=notif＋持久态 home 定）
     *  只走网络 provider，绝不向 GPS
     *  provider 发起主动请求（lastKnown/
     *  carry 是读缓存、不算主动请求，照
     *  用）。本函数只管判定取证这一条腿：
     *  天气/恶劣天气/记忆本采样/手动设家等
     *  其他精确定位消费方走 MorningReceiver
     *  .currentPreciseFix（v1135 GPS 优先口
     *  径），一概不经此处、不受影响。预算内
     *  无点则 gpsGot 假、gpsSrc=carry（评估
     *  侧回落现读 last-known/carry）。 */
    private static void fetchGpsInto(Context app,
            FetchSnap snap, long t0,
            boolean notifMode) {
        long s = System.currentTimeMillis();
        snap.gpsSrc = "carry"
                + (notifMode ? "(mode=notif)" : "");
        try {
            if (app.checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_FINE_LOCATION)
                    == android.content.pm
                            .PackageManager
                                    .PERMISSION_GRANTED
                    || app.checkSelfPermission(
                            android.Manifest
                                    .permission
                                    .ACCESS_COARSE_LOCATION)
                            == android.content.pm
                                    .PackageManager
                                            .PERMISSION_GRANTED) {
                android.location.LocationManager lm =
                        (android.location
                                .LocationManager) app
                                .getSystemService(
                                        Context
                                        .LOCATION_SERVICE);
                if (lm != null) {
                    android.location.Location lk =
                            freshLastKnown(lm);
                    if (lk != null) {
                        snap.fix = lk;
                        snap.gpsGot = true;
                        snap.gpsAgeMs = System
                                .currentTimeMillis()
                                - lk.getTime();
                        snap.gpsSrc = "lastknown"
                                + (notifMode
                                        ? "(mode=notif)"
                                        : "");
                    } else if (android.os.Build
                            .VERSION.SDK_INT
                            >= 30) {
                        final java.util.List<android
                                .location.Location>
                                got = java.util
                                        .Collections
                                        .synchronizedList(
                                                new java
                                                        .util
                                                        .ArrayList<>());
                        final android.os
                                .CancellationSignal
                                cs = new android.os
                                        .CancellationSignal();
                        String[] providers =
                                notifMode
                                        ? new String[]{
                                                android
                                                .location
                                                .LocationManager
                                                .NETWORK_PROVIDER}
                                        : new String[]{
                                                android
                                                .location
                                                .LocationManager
                                                .GPS_PROVIDER,
                                                android
                                                .location
                                                .LocationManager
                                                .NETWORK_PROVIDER};
                        boolean anyReq = false;
                        for (String pr : providers) {
                            try {
                                if (!lm
                                        .isProviderEnabled(
                                                pr)) {
                                    continue;
                                }
                                lm.getCurrentLocation(
                                        pr, cs,
                                        FETCH_CB_EXEC,
                                        loc -> {
                                            if (loc
                                                    != null) {
                                                got.add(
                                                        loc);
                                            }
                                        });
                                anyReq = true;
                            } catch (Throwable
                                    ignored) {
                            }
                        }
                        if (anyReq) {
                            long deadline = t0
                                    + FETCH_BUDGET_MS;
                            while (System
                                    .currentTimeMillis()
                                    < deadline) {
                                if (!got.isEmpty()
                                        && (providers
                                                .length
                                                == 1
                                                || System
                                                        .currentTimeMillis()
                                                        - s
                                                        >= 800L)) {
                                    break;
                                }
                                try {
                                    Thread.sleep(
                                            120L);
                                } catch (Throwable
                                        ignored) {
                                    break;
                                }
                            }
                        }
                        try {
                            cs.cancel();
                        } catch (Throwable ignored) {
                        }
                        android.location.Location
                                best = null;
                        synchronized (got) {
                            for (android.location
                                    .Location l
                                    : got) {
                                if (best == null
                                        || MorningReceiver
                                                .accOf(l)
                                                < MorningReceiver
                                                        .accOf(best)
                                        || (MorningReceiver
                                                .accOf(l)
                                                == MorningReceiver
                                                        .accOf(best)
                                                && l.getTime()
                                                        > best
                                                                .getTime())) {
                                    best = l;
                                }
                            }
                        }
                        if (best != null) {
                            snap.fix = best;
                            snap.gpsGot = true;
                            snap.gpsSrc = notifMode
                                    ? "network(mode=notif)"
                                    : ("gps".equals(
                                            best.getProvider())
                                            ? "gps"
                                            : "network");
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        snap.msGps = System.currentTimeMillis()
                - s;
    }

    /** v1185: 评估/UI/Provider 路的异步踢取
     *  证——只把一趟取证排进 FETCH_EXEC 供下
     *  一拍，本线程一刻不等。回 true = 本次确
     *  实排了（仅在无新鲜快照且无在飞取证时
     *  排，防重复踢；判定总开关关着不踢）。取
     *  证落地后由 doFetch 自家回执评估落判，
     *  评估侧不必等。 */
    private static boolean kickFetchAsync(
            final Context ac, final String trigger) {
        if (ac == null || !inAppProcess()) {
            return false;
        }
        if (!FeatureFlags.verdictEnabled) {
            return false;
        }
        if (snapFreshNow() != null
                || sFetchLatch != null) {
            return false;
        }
        final Context app =
                ac.getApplicationContext() != null
                        ? ac.getApplicationContext()
                        : ac;
        try {
            FETCH_EXEC.execute(() -> {
                try {
                    doFetch(app, null, trigger);
                } catch (Throwable ignored) {
                }
            });
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 同步取证（仅剩后台线程调用：到家节拍
     *  本进程前置 verdictFetchFirst、断开核对
     *  proving 自有线程）：快照还新鲜直接复
     *  用、在途则有界等、都没有才本线程现取。
     *  回本轮实际取证耗时（复用/等待回 0）。
     *  v1185 起评估/UI/Provider 路一律不走本
     *  函数（改 kickFetchAsync 异步踢），本函
     *  数只服务评估外的后台节拍线程。判定总
     *  开关关着不取（评估侧本就不读数，取了
     *  白花电）。 */
    static long fetchSyncBounded(Context ac,
            String trigger) {
        if (ac == null || !inAppProcess()) {
            return 0;
        }
        try {
            TestFlagsFile.refresh(ac);
        } catch (Throwable ignored) {
        }
        if (!FeatureFlags.verdictEnabled) {
            return 0;
        }
        if (snapFreshNow() != null) {
            return 0;
        }
        java.util.concurrent.CountDownLatch l =
                sFetchLatch;
        if (l != null) {
            awaitLatchBounded(l);
            return 0;
        }
        FetchSnap made = doFetch(ac, null, trigger);
        if (made == null) {
            // 被并发者抢先认领：等它落地复用。
            awaitLatchBounded(sFetchLatch);
            return 0;
        }
        return made.msTotal;
    }

    /** VerdictProvider "verdictfetch" 的落点
     *  （App 主进程 Binder 线程）。v1185 改
     *  形：不再同步取证堵 Binder 线程——只异
     *  步踢一脚取证便立即返回 0；取证落地后
     *  其回执评估自行落判/构成边沿，调用方
     *  （verdictFetchFirst 的 SystemUI 节拍
     *  路）本就不读本返回值，无同步完成依赖。
     *  随后的 "verdict" 现算吃现存快照/
     *  carry/锁存，口径同评估路。 */
    static long fetchForProvider(Context ac,
            String trigger) {
        kickFetchAsync(ac,
                trigger == null || trigger.isEmpty()
                        ? "beat" : trigger);
        return 0;
    }

    // v1180 改定链（wei 21:40→21:41 连定）：
    // 通知侧取证先整条撤下（21:40），随即以
    // 「模式切换」形式定版（21:41）——判定引
    // 擎两种保鲜模式：
    //   · 模式 A（未落判到家）：基站变化触发
    //     ＋15s 到家查询会话找家（见 startOr-
    //     ExtendQuerySession），通知不触发查
    //     询；
    //   · 模式 B（已落判到家）：查询会话收
    //     尾，保鲜改由通知触发——每条保留通
    //     知到达触发引擎一趟实时查询刷新判
    //     定（onKeptNotification，trigger=
    //     notif）。通知本身仍只管播报，查询
    //     是引擎被通知触发的、不是通知自己
    //     判定。
    // 模式切换点 = home 落判时刻（评估边沿段
    // 打 Verdict mode 回执）；离开到家（落判
    // away）切回模式 A。两种模式的取证都走
    // doFetch 同一口、耗电同入 verdict-
    // fetch 账。曾经 21:15 版的无条件通知附
    // 带取证＋社死门已作废、不复活。

    /** 模式 B 的通知触发查询：当前持久判定
     *  态是 home 才跑（模式 A 直接返回、不打
     *  扰）。异步串行、20 秒复用窗＋在飞合并
     *  压频，实际取证才入账；回执把本趟结论
     *  与通知 key 对账。 */
    public static void onKeptNotification(
            Context ctx, final String key) {
        try {
            if (ctx == null || !inAppProcess()) {
                return;
            }
            android.content.SharedPreferences sp =
                    placesPrefs(ctx);
            if (sp == null
                    || !sp.getBoolean(
                            "homeVerdictInit", false)
                    || sp.getInt("homeVerdictState",
                            HOME_VERDICT_UNKNOWN)
                            != HOME_VERDICT_HOME) {
                return;
            }
            final Context app =
                    ctx.getApplicationContext() != null
                            ? ctx.getApplicationContext()
                            : ctx;
            FETCH_EXEC.execute(() -> {
                try {
                    FetchSnap fresh =
                            snapFreshNow();
                    if (fresh != null) {
                        log("Verdict fetch skip"
                                + " trigger=notif key="
                                + key
                                + " why=recent reuse=1"
                                + " src-trigger="
                                + fresh.trigger
                                + " mode=notif-trigger");
                        return;
                    }
                    if (sFetchLatch != null) {
                        awaitLatchBounded(
                                sFetchLatch);
                        log("Verdict fetch skip"
                                + " trigger=notif key="
                                + key
                                + " why=in-flight"
                                + " mode=notif-trigger");
                        return;
                    }
                    FetchSnap made = doFetch(app,
                            key, "notif");
                    if (made == null) {
                        awaitLatchBounded(
                                sFetchLatch);
                    }
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** 到家提醒的启用状态（其自家闸门：心语总
     *  闸 aiTodayLine + 播报总开关，与 deliver-
     *  HomeRemind 的 gate-off/master-off 同口
     *  径）——到家路实时取证只认这道门，不挂
     *  社死门（v1179 社死已不管到家提醒）。 */
    static boolean homeRemindEnabled(Context ac) {
        try {
            if (ac == null) {
                return false;
            }
            boolean xinyu = ac.getSharedPreferences(
                    "flymebobo_features", 0)
                    .getBoolean("aiTodayLine", true);
            return xinyu
                    && FeatureFlags.voiceAnnounce;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 到家提醒检查节拍的取证前置：本进程现
     *  取（App 进程内节拍，后台线程、保留同
     *  步取，随后现算即吃新鲜快照）或经
     *  VerdictProvider 戳 App 进程取
     *  （SystemUI 节拍，v1185 起只异步踢起、
     *  立即返回：本拍现算吃现存结论，取证落
     *  地后其回执评估自行落判构成边沿，不靠
     *  本拍陪等）。门 = homeRemindEnabled
     *  （到家自家闸）。 */
    private static void verdictFetchFirst(
            Context ac, String trigger) {
        try {
            if (ac == null
                    || !homeRemindEnabled(ac)) {
                return;
            }
            if (inAppProcess()) {
                fetchSyncBounded(ac, trigger);
                return;
            }
            android.os.Bundle ex =
                    new android.os.Bundle();
            ex.putString("trigger", trigger);
            ac.getContentResolver().call(
                    android.net.Uri.parse(
                            "content://"
                                    + "com.chenan"
                                    + ".flymebobo"
                                    + ".verdict"),
                    "verdictfetch", "home", ex);
        } catch (Throwable ignored) {
        }
    }

    /** 实时取证的消费者门（任一在场才值得花
     *  这份电）：社死（通知/出口侧）或到家提醒
     *  （自家闸）。WiFi 触发路与连接期间取数共
     *  用此门——两个消费者都关着时不取证。 */
    private static boolean anyFetchConsumerOn(
            Context ac) {
        return FeatureFlags.voiceHomeSpeaker
                || homeRemindEnabled(ac);
    }

    // ---- v1180 细化（wei 21:2x 连定）：WiFi
    // 是实时判定的**状态开关**，不只是事件触
    // 发——连上 WiFi 的期间实时判定开启（连
    // 接事件先跑一趟、连接期间的评估都走实时
    // 取数，见 verdictEval 的 wifi-on 前置）；
    // 连上/切换的这一趟结论刷新引擎锁存状态、
    // 供全部消费者共用（通知侧同窗已有新鲜实
    // 时结论时复用、回执标 reuse，不重复烧
    // 电）。断开侧语义 wei 定死（supersede 早
    // 先「断开回落」口径）：断开不关实时判
    // 定——引擎进入 proving（核对中）状态，
    // 持续实时取证核对，直到正面确认所有在
    // 家条件都不符合（家里 AP 扫不到/连的不是
    // 家里网、基站不对、蓝牙不见、坐标确信
    // 远——凑齐现行确信出门规矩）才落判出
    // 门；核对期间读空/核不全不许落判、不许
    // 掉回不确定了事，锁存与留存只作取数兜
    // 底、不作结论。核对拍数上限 12 拍（约
    // 45 秒一拍，与确信出门的 10 分钟持续口
    // 径同量级），到上限仍核不全 → 如实回执
    // state=proving 停拍（状态保持锁存、不编
    // 结论）。
    private static volatile boolean
            sWifiStateInit;
    private static volatile boolean
            sWifiWasConnected;
    private static volatile boolean sProving;
    private static volatile int sProveBeats;
    private static final int PROVE_MAX_BEATS =
            12;
    private static final long PROVE_BEAT_MS =
            45000L;

    /** WiFi 连接状态事件（NS 的 NETWORK_
     *  STATE_CHANGED 接收器转入，connected =
     *  该事件的 NetworkInfo.isConnected）。这
     *  是实时判定的总触发开关：连接事件跑一
     *  趟取证+判定（并戳到家检查），断开事件
     *  进 proving 核对。事件本身不判，只分发。 */
    public static void onWifiStateEvent(
            Context ctx, boolean connected) {
        try {
            if (ctx == null || !inAppProcess()) {
                return;
            }
            final Context app =
                    ctx.getApplicationContext() != null
                            ? ctx.getApplicationContext()
                            : ctx;
            if (connected) {
                sWifiStateInit = true;
                sWifiWasConnected = true;
                // 重连即停核对（连接路接管）。
                sProving = false;
                // v1180 改定补条：查询会话进行中
                // 连上 WiFi 即停会话、由连接态接
                // 管（连接期间判定走 wifi-on 实时
                // 取数，铁证在场更不必基站轮查）。
                if (sQueryOn) {
                    sQueryOn = false;
                    log("Verdict query stop"
                            + " why=wifi-connected"
                            + " (connection state"
                            + " takes over)");
                }
                if (!anyFetchConsumerOn(app)) {
                    return;
                }
                FETCH_EXEC.execute(() -> {
                    try {
                        if (snapFreshNow() == null
                                && sFetchLatch
                                        == null) {
                            doFetch(app,
                                    "wifi-edge",
                                    "wifi-connect");
                        } else if (sFetchLatch
                                != null) {
                            awaitLatchBounded(
                                    sFetchLatch);
                        }
                        // 到家边沿不在此显式戳：取
                        // 证回执评估落判 home 构成
                        // 边沿时，引擎即时直呼提醒
                        // 入口（verdictEval 边沿
                        // 段，src=wifi-ironclad 或
                        // trigger-check）。
                    } catch (Throwable ignored) {
                    }
                });
                return;
            }
            // 断开侧：首个事件若本就没连过不进
            // 核对；重复断开事件不重启核对。
            if (!sWifiStateInit) {
                sWifiStateInit = true;
                sWifiWasConnected = false;
                return;
            }
            if (!sWifiWasConnected) {
                return;
            }
            sWifiWasConnected = false;
            if (!anyFetchConsumerOn(app)) {
                return;
            }
            startProving(app);
        } catch (Throwable ignored) {
        }
    }

    /** 断开核对（proving）：仅当上一确证态是
     *  在家才有可核对的（不在家无所谓核对）。
     *  每拍先实时取证再现算：落判出门（确信
     *  出门规矩凑齐）或证据重新确证在家 → 收
     *  拍打 done 回执；重连 → 收拍；到拍数上
     *  限仍核不全 → state=proving 如实回执。 */
    private static void startProving(
            final Context app) {
        try {
            android.content.SharedPreferences sp =
                    placesPrefs(app);
            if (sp == null
                    || !sp.getBoolean(
                            "homeVerdictInit",
                            false)
                    || sp.getInt(
                            "homeVerdictState",
                            HOME_VERDICT_UNKNOWN)
                            != HOME_VERDICT_HOME) {
                return;
            }
        } catch (Throwable t) {
            return;
        }
        if (sProving) {
            return;
        }
        sProving = true;
        sProveBeats = 0;
        log("Verdict prove start"
                + " why=wifi-disconnect");
        // v1189: 证明态同属接近到家阶段——托 NS
        // 预生成到家问候缓存（口径同找家会话）。
        kickHomeGreetPrep(app,
                headphonePresent(app), false,
                "prove");
        Thread t = new Thread(() -> {
            while (sProving) {
                if (currentWifiBssid(app)
                        != null) {
                    sProving = false;
                    log("Verdict prove stop"
                            + " why=wifi-reconnected");
                    return;
                }
                sProveBeats++;
                fetchSyncBounded(app, "prove");
                StringBuilder det =
                        new StringBuilder();
                verdictRouted(app, "home", det);
                String d = det.toString();
                boolean latched = d.contains(
                        " latch=");
                if (d.contains(" verdict=away")) {
                    sProving = false;
                    log("Verdict prove done"
                            + " state=away beats="
                            + sProveBeats);
                    return;
                }
                if (d.contains(" verdict=home")
                        && !latched) {
                    sProving = false;
                    log("Verdict prove done"
                            + " state=home beats="
                            + sProveBeats
                            + " why=reconfirmed");
                    return;
                }
                if (sProveBeats
                        >= PROVE_MAX_BEATS) {
                    sProving = false;
                    log("Verdict prove"
                            + " state=proving"
                            + " beats="
                            + sProveBeats
                            + " why=unresolved"
                            + " (cap reached,"
                            + " no positive"
                            + " exclusion)");
                    return;
                }
                try {
                    Thread.sleep(PROVE_BEAT_MS);
                } catch (Throwable ignored) {
                    return;
                }
            }
        }, "verdict-prove");
        t.setDaemon(true);
        t.start();
    }

    // ---- v1180 细化（wei 定）：统一式「触
    // 发 → 全查 → 判定」骨架——任一触发信号
    // 只负责唤醒，唤醒后引擎实时把四组证据全
    // 查一遍再下判定；触发本身不下结论（唯一
    // 例外：连上家里 BSSID 的铁证，它既是触
    // 发也是证据、在评估内成票）。到家提醒与
    // 通知侧扬声器开关共用这套骨架，差别只在
    // 触发源清单：
    //   · 到家提醒（不许延迟、落判即响、触发
    //     不依赖通知慢路）：wifi-connect（铁
    //     证路）/ wifi-disconnect→proving /
    //     cell-change→到家查询会话（15s 一
    //     轮、只以到家为出口）/ bt-change /
    //     unlock / home-beat（既有节拍兜底）/
    //     引擎落判边沿直呼。
    //   · 通知侧（可延迟、服务扬声器开关）：
    //     双模式循环（21:41/21:42 定版）——未
    //     到家 = 基站模式（基站变化＋15s 查
    //     询会话保鲜，通知不触发查询、直读结
    //     论）；到家 = 通知模式（每条保留通
    //     知触发引擎一趟实时查询保鲜，见
    //     onKeptNotification）；离家落判（四
    //     组正面全排除才落）→ 移交回基站模
    //     式。WiFi 铁证在任一模式下都是直达
    //     短路（评估内成票、与模式无关）。
    // 每个系统事件触发都打 src 与全查耗时
    // （触发→落判时延），基站回调被系统限频/
    // 深睡迟到时，其回执时间戳即迟到的实际落
    // 点、如实可见。

    /** 触发全查收口：起一趟取证（或等在飞的
     *  一趟）→ 回执评估落判 → 打触发时延行。
     *  边沿直呼在评估内发生，本 helper 不另
     *  戳提醒。 */
    private static void runTriggerFetch(
            final Context app, final String src) {
        final long t0 = System.currentTimeMillis();
        log("Verdict trigger src=" + src + " t0="
                + t0);
        FETCH_EXEC.execute(() -> {
            try {
                if (snapFreshNow() == null
                        && sFetchLatch == null) {
                    doFetch(app, "home-edge", src);
                } else if (sFetchLatch != null) {
                    awaitLatchBounded(sFetchLatch);
                }
                log("Verdict trigger done src="
                        + src + " ms="
                        + (System.currentTimeMillis()
                                - t0));
            } catch (Throwable ignored) {
            }
        });
    }

    /** 解锁亮屏触发（NS 的 USER_PRESENT 接收
     *  器转入）：并联触发源之一，先到先算。门
     *  = 任一实时消费者在场；20 秒复用窗压频。 */
    public static void onUserPresent(Context ctx) {
        try {
            if (ctx == null || !inAppProcess()) {
                return;
            }
            Context app =
                    ctx.getApplicationContext() != null
                            ? ctx.getApplicationContext()
                            : ctx;
            if (!anyFetchConsumerOn(app)) {
                return;
            }
            runTriggerFetch(app, "unlock");
        } catch (Throwable ignored) {
        }
    }

    /** 蓝牙连接变化触发（NS 的 ACL 接收器转
     *  入）：并联触发源之一。门同时延口径同
     *  unlock。 */
    public static void onBtEvent(Context ctx) {
        try {
            if (ctx == null || !inAppProcess()) {
                return;
            }
            Context app =
                    ctx.getApplicationContext() != null
                            ? ctx.getApplicationContext()
                            : ctx;
            if (!anyFetchConsumerOn(app)) {
                return;
            }
            runTriggerFetch(app, "bt-change");
        } catch (Throwable ignored) {
        }
    }

    // ---- 基站变化回调（没 WiFi 时到家提醒
    // 的主触发，wei 确认）：TelephonyCallback
    // （API 31+）/ PhoneStateListener（旧版）
    // 监听服务基站集合变化；集合真变了才触
    // 发，且仅在没连 WiFi 时跑（有 WiFi 时到
    // 家提醒挂 WiFi 铁证路、不另跑这条）。系
    // 统对回调有自身限频、深睡下可能迟到——
    // 迟到体现在 trigger 回执的时间戳与全查
    // 耗时行上，如实可见，不编造提前量。
    private static volatile boolean
            sCellWatchOn;
    private static volatile Context
            sCellWatchCtx;
    private static volatile java.util.Set<String>
            sLastCellSet;

    public static void registerCellWatch(
            Context ctx) {
        if (ctx == null || sCellWatchOn
                || !inAppProcess()) {
            return;
        }
        sCellWatchOn = true;
        final Context app =
                ctx.getApplicationContext() != null
                        ? ctx.getApplicationContext()
                        : ctx;
        sCellWatchCtx = app;
        try {
            android.telephony.TelephonyManager tm =
                    (android.telephony.TelephonyManager)
                            app.getSystemService(
                                    Context
                                            .TELEPHONY_SERVICE);
            if (tm == null) {
                return;
            }
            sLastCellSet =
                    currentCellIdsDirect(app);
            if (android.os.Build.VERSION
                    .SDK_INT >= 31) {
                tm.registerTelephonyCallback(
                        FETCH_EXEC,
                        new CellWatchCallback());
            } else {
                tm.listen(new CellWatchListener(),
                        android.telephony
                                .PhoneStateListener
                                .LISTEN_CELL_INFO);
            }
            // v1183: 直读种子可能被限频读空/读
            // 旧——异步再用回调刷新校一次基线
            // （落地且非空才换；只校基线、不触
            // 发会话，会话只认真实变化事件）。
            FETCH_EXEC.execute(() -> {
                try {
                    String[] via = new String[]{""};
                    java.util.Set<String> fresh =
                            collectCellIdsCallbackFirst(
                                    app, System
                                            .currentTimeMillis()
                                            + 2000L,
                                    via);
                    if (fresh != null
                            && !fresh.isEmpty()) {
                        sLastCellSet = fresh;
                    }
                } catch (Throwable ignored) {
                }
            });
            log("Verdict cell-watch registered");
        } catch (Throwable t) {
            log("Verdict cell-watch register fail "
                    + t);
        }
    }

    private static class CellWatchCallback
            extends android.telephony
                    .TelephonyCallback
            implements android.telephony
                    .TelephonyCallback
                    .CellInfoListener {
        @Override
        public void onCellInfoChanged(
                java.util.List<android.telephony
                        .CellInfo> cellInfo) {
            onCellInfoEvent(cellInfo);
        }
    }

    @SuppressWarnings("deprecation")
    private static class CellWatchListener
            extends android.telephony
                    .PhoneStateListener {
        @Override
        public void onCellInfoChanged(
                java.util.List<android.telephony
                        .CellInfo> cellInfo) {
            onCellInfoEvent(cellInfo);
        }
    }

    /** v1183: 基站变化事件直接吃系统回调送来
     *  的名单本体（这就是回调刷新的最新鲜一
     *  份），不再回头直读 getAllCellInfo——旧
     *  口径在事件已送达名单时还绕回去读被限
     *  频的直读口，名单可能读空/读旧、变化被
     *  吞。回调名单为空/全 ID 不可解析时才回
     *  落一次直读兜底。 */
    private static void onCellInfoEvent(
            java.util.List<android.telephony
                    .CellInfo> delivered) {
        try {
            Context app = sCellWatchCtx;
            if (app == null) {
                return;
            }
            java.util.Set<String> cur =
                    new java.util.HashSet<>();
            if (delivered != null) {
                for (android.telephony.CellInfo ci
                        : delivered) {
                    String id = cellIdOf(ci);
                    if (id != null) {
                        cur.add(id);
                    }
                }
            }
            if (cur.isEmpty()) {
                cur = currentCellIdsDirect(app);
            }
            if (cur == null || cur.isEmpty()) {
                return;
            }
            java.util.Set<String> last =
                    sLastCellSet;
            sLastCellSet = cur;
            if (last == null || last.isEmpty()
                    || last.equals(cur)) {
                return;
            }
            onCellSetChanged(app, cur);
        } catch (Throwable ignored) {
        }
    }

    // ---- v1180 细化（wei 连定）：到家查询会
    // 话——每次基站变化无条件触发（不挑场
    // 合：不看 WiFi 在否、不看提醒自家闸；
    // 唯一不跑的场合是判定总开关关着、引擎
    // 本身停摆）。会话自触发起每 15 秒一轮
    // 实时取证全查重判，只以落判「到家」为
    // 成功出口（落判即停会，边沿由评估即时
    // 直呼到家提醒）；落判出门不作会话出口、
    // 继续查。防烧电硬上限 QUERY_MAX_ROUNDS
    // = 20 轮（20×15s ≈ 5 分钟），到上限未判
    // 到家 → 停会如实回执 state=undecided，
    // 不许假装判完。全局只许一轮会话在跑：
    // 新基站变化落在已有会话里 → 立即补一轮
    // 重查并续会话（轮数清零），不许并行多
    // 开叠烧电；触发本次的基站变化与合并情
    // 况回执打明。每轮取证走 force 口径（不
    // 吃 20 秒复用窗、要每轮鲜值），耗电逐
    // 趟入 PowerStats verdict-fetch 账。每
    // 轮回执打明取证组结果（got/fms）与本轮
    // 结论（det 全文）。
    private static final long QUERY_BEAT_MS =
            15000L;
    private static final int QUERY_MAX_ROUNDS =
            20;
    private static volatile boolean sQueryOn;
    private static volatile boolean
            sQueryExtraRound;
    private static volatile int sQueryRound;
    /** 基站查询会话轮次的强制 4 取 2（wei 钉
     *  死）：会话轮评估期间置位，仲裁的 quorum2
     *  额外认它——基站组自己命中只算一票，凑满
     *  两组同向才许落判到家；唯一单证据短路仍
     *  只有 WiFi 铁证。置位窗口内其他并发评估
     *  顺带吃到更严口径（方向保守、安全）。 */
    private static volatile boolean sForceQuorum;

    private static String cellDesc(
            java.util.Set<String> cur) {
        if (cur == null || cur.isEmpty()) {
            return "n=0";
        }
        String head = "";
        for (String s : cur) {
            head = s;
            break;
        }
        return "n=" + cur.size() + " head=" + head;
    }

    /** 判定总开关现读（测试开关盘面 → 静态字
     *  段）：查询会话的唯一停摆口径。 */
    private static boolean verdictMasterOn(
            Context ac) {
        try {
            TestFlagsFile.refresh(ac);
        } catch (Throwable ignored) {
        }
        return FeatureFlags.verdictEnabled;
    }

    private static void onCellSetChanged(
            Context app, java.util.Set<String> cur) {
        if (!verdictMasterOn(app)) {
            log("Verdict query skip"
                    + " why=verdict-off cell="
                    + cellDesc(cur));
            return;
        }
        startOrExtendQuerySession(app, cur);
    }

    /** 从评估 det 的 ev 段数 Y 票（Y 与 scan
     *  命中各算一票），供查询会话轮次回执打明
     *  票数、防单票落判对账。 */
    private static int countYVotes(String det) {
        try {
            int i = det.indexOf(" ev=wifi:");
            if (i < 0) {
                return -1;
            }
            int j = det.indexOf(" baro:", i);
            String seg = j > i
                    ? det.substring(i, j) : det;
            int n = 0;
            for (String tok : seg.split(" ")) {
                int c = tok.indexOf(':');
                if (c > 0) {
                    String val = tok.substring(c + 1);
                    if ("Y".equals(val)
                            || "scan".equals(val)) {
                        n++;
                    }
                }
            }
            return n;
        } catch (Throwable t) {
            return -1;
        }
    }

    private static void startOrExtendQuerySession(
            final Context app,
            java.util.Set<String> cur) {
        if (sQueryOn) {
            // 合并：补一轮 + 续会话（轮数清零）。
            sQueryExtraRound = true;
            sQueryRound = 0;
            log("Verdict query merge cell="
                    + cellDesc(cur)
                    + " (session running:"
                    + " extra round queued,"
                    + " cap reset)");
            return;
        }
        sQueryOn = true;
        sQueryRound = 0;
        sQueryExtraRound = false;
        log("Verdict query start cell="
                + cellDesc(cur) + " beat=15s cap="
                + QUERY_MAX_ROUNDS);
        // v1189: 找家会话开启 = 进入接近到家阶
        // 段——托 NS 预生成到家问候缓存（落判
        // 当场念缓存、不等 AI；形按此刻耳机在
        // 场定，见 kickHomeGreetPrep）。
        kickHomeGreetPrep(app,
                headphonePresent(app), false,
                "cell-session");
        Thread t = new Thread(() -> {
            try {
                while (sQueryOn) {
                    if (!verdictMasterOn(app)) {
                        sQueryOn = false;
                        log("Verdict query stop"
                                + " why=verdict-off");
                        return;
                    }
                    sQueryRound++;
                    FetchSnap snap = fetchRoundSync(
                            app, "cell-query");
                    StringBuilder det =
                            new StringBuilder();
                    int v;
                    // 本轮强制 4 取 2（见 sForce-
                    // Quorum 注）：基站触发只是唤
                    // 醒，落判到家必须全查凑满两
                    // 组同向，防单票落判。
                    sForceQuorum = true;
                    try {
                        v = verdictRouted(app,
                                "home", det);
                    } finally {
                        sForceQuorum = false;
                    }
                    log("Verdict query round="
                            + sQueryRound
                            + " state="
                            + verdictName(v)
                            + " yvotes="
                            + countYVotes(
                                    det.toString())
                            + " quorum=2of4(forced)"
                            + (snap != null
                                    ? " fms="
                                            + snap.msTotal
                                            + " got=w"
                                            + (snap.wifiGot
                                                    ? 1 : 0)
                                            + " c"
                                            + (snap.cellGot
                                                    ? 1 : 0)
                                            + " g"
                                            + (snap.gpsGot
                                                    ? 1 : 0)
                                            + " b1"
                                            + (snap.gpsSkip
                                                    ? " gpsSkip="
                                                            + snap.gpsSkipWhy
                                                    : " gpsSrc="
                                                            + snap.gpsSrc)
                                    : " fms=-"
                                            + " (coalesced)")
                            + det.toString());
                    if (v == HOME_VERDICT_HOME) {
                        sQueryOn = false;
                        log("Verdict query done"
                                + " state=home rounds="
                                + sQueryRound
                                + " (edge direct-"
                                + "called by eval)");
                        return;
                    }
                    if (sQueryRound
                            >= QUERY_MAX_ROUNDS) {
                        sQueryOn = false;
                        log("Verdict query"
                                + " state=undecided"
                                + " rounds="
                                + sQueryRound
                                + " why=cap (no home"
                                + " landing)");
                        return;
                    }
                    // 15 秒间隔，1 秒切片看合并
                    // 补轮标记（新变化先到先查）。
                    for (int i = 0;
                            i < QUERY_BEAT_MS / 1000
                                    && sQueryOn;
                            i++) {
                        if (sQueryExtraRound) {
                            sQueryExtraRound =
                                    false;
                            break;
                        }
                        try {
                            Thread.sleep(1000L);
                        } catch (Throwable e) {
                            return;
                        }
                    }
                }
            } catch (Throwable ignored) {
                sQueryOn = false;
            }
        }, "verdict-query");
        t.setDaemon(true);
        t.start();
    }

    // ---- v1186: 离家 GPS 复核 ----
    // 通知模式轮落判离家被评估侧挂起（见
    // verdictEval 落盘前拦截）后由本函数补
    // 跑：force 一趟全组取证（trigger=away-
    // confirm，找家阶段口径——GPS＋网络双
    // 腿主动取点）再现算一拍，按复核结论定
    // 案：落 home（GPS 投 Y 撤销、或快组复
    // 核翻家）→ 离家撤销、home 锁存照旧；
    // 落 away（GPS 投 N 确信远、或全排除仍
    // 成立）→ 复核评估自身已落盘 away＋发
    // 模式切换回执，离家定案；算不出（GPS
    // 弃权且全排除不成立）→ 锁存维持 home、
    // 不定案。busy 标记防并发重复补跑：在
    // 飞期间再有 notif 轮落判离家，评估侧
    // 照样挂起等本轮复核结论（复核评估吃
    // 的是最新全组材料）。

    private static volatile boolean
            sAwayConfirmBusy;

    private static void kickAwayConfirm(
            final Context ctx) {
        if (ctx == null || sAwayConfirmBusy) {
            return;
        }
        sAwayConfirmBusy = true;
        final Context app =
                ctx.getApplicationContext() != null
                        ? ctx.getApplicationContext()
                        : ctx;
        try {
            FETCH_EXEC.execute(() -> {
                try {
                    FetchSnap csnap =
                            fetchRoundSync(app,
                                    "away-confirm");
                    if (csnap == null
                            || !"away-confirm"
                                    .equals(csnap
                                            .trigger)) {
                        // 没抢到本轮取证（被并
                        // 发取证合并）：不凭旧材
                        // 料定案，锁存维持。
                        log("Verdict away-confirm"
                                + "=gps result=held"
                                + " (recheck fetch"
                                + " coalesced)");
                        return;
                    }
                    StringBuilder det =
                            new StringBuilder();
                    int v = verdictRouted(app,
                            "home", det);
                    String d = det.toString();
                    String g = detVal(d, " gps:");
                    boolean latchHeld = d.contains(
                            " latch=");
                    if (v == HOME_VERDICT_AWAY) {
                        log("Verdict away-confirm"
                                + "=gps result"
                                + "=confirmed (away"
                                + " stands)" + d);
                    } else if (v
                            == HOME_VERDICT_HOME
                            && (!latchHeld
                                    || "Y".equals(
                                            g))) {
                        log("Verdict away-confirm"
                                + "=gps result"
                                + "=revoked (away"
                                + " revoked by gps)"
                                + d);
                    } else {
                        log("Verdict away-confirm"
                                + "=gps result=held"
                                + " (latch kept)" + d);
                    }
                } catch (Throwable ignored) {
                } finally {
                    sAwayConfirmBusy = false;
                }
            });
        } catch (Throwable t) {
            sAwayConfirmBusy = false;
        }
    }

    /** 查询会话轮次取证：在飞先等闩，再 force
     *  现取一趟（不吃复用窗）。 */
    private static FetchSnap fetchRoundSync(
            Context ac, String trigger) {
        java.util.concurrent.CountDownLatch l =
                sFetchLatch;
        if (l != null) {
            awaitLatchBounded(l);
        }
        return doFetchInternal(ac, null, trigger,
                true);
    }

    // ---- v1180: 读数留存（carry）----
    // 每组最后一笔非空读数 + 时刻存判定自家账
    // （flymebobo_places 的 <prefix>Carry* 键，
    // 与指纹/状态同册同主，不混他账）。评估时
    // 本组现读为空、且留存未过 10 分钟 → 顶上
    // 投票，src 标 carry 明示，不许静默。留存
    // 只吃已有读数（评估顺手写回），不额外取
    // 证——引擎层口径，与取证门无关。

    private static java.util.Set<String> carrySet(
            android.content.SharedPreferences sp,
            String prefix, String name) {
        java.util.Set<String> out =
                new java.util.HashSet<>();
        try {
            long at = sp.getLong(
                    prefix + "Carry" + name + "At",
                    0);
            if (at == 0 || System
                    .currentTimeMillis() - at
                    > CARRY_WINDOW_MS) {
                return out;
            }
            String raw = sp.getString(
                    prefix + "Carry" + name, "");
            if (raw != null) {
                for (String s : raw.split(",")) {
                    s = s.trim();
                    if (!s.isEmpty()) {
                        out.add(s);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static android.location.Location
            carryFix(
                    android.content.SharedPreferences
                            sp,
                    String prefix) {
        try {
            long at = sp.getLong(
                    prefix + "CarryFixAt", 0);
            if (at == 0 || System
                    .currentTimeMillis() - at
                    > CARRY_WINDOW_MS) {
                return null;
            }
            String raw = sp.getString(
                    prefix + "CarryFix", "");
            if (raw == null) {
                return null;
            }
            String[] p = raw.split(",");
            if (p.length != 3) {
                return null;
            }
            android.location.Location l =
                    new android.location.Location(
                            "carry");
            l.setLatitude(Double.parseDouble(
                    p[0].trim()));
            l.setLongitude(Double.parseDouble(
                    p[1].trim()));
            l.setAccuracy(Float.parseFloat(
                    p[2].trim()));
            l.setTime(at);
            return l;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String joinSet(
            java.util.Set<String> set) {
        StringBuilder sb = new StringBuilder();
        for (String s : set) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(s);
        }
        return sb.toString();
    }

    /** 评估顺手写回留存：只写本拍真读到的非空
     *  组（src=fresh/live），carry 顶上的不回写
     *  （防留存自续命）；内容没变且留存还新
     *  （<60 秒）时不落盘，压 prefs 写频。 */
    private static void writeCarry(
            android.content.SharedPreferences sp,
            String prefix,
            String wSrc,
            java.util.Set<String> scan,
            String cSrc,
            java.util.Set<String> cells,
            String bSrc,
            java.util.Set<String> btVis,
            String gSrc,
            android.location.Location fix) {
        try {
            long now = System.currentTimeMillis();
            android.content.SharedPreferences
                    .Editor ed = null;
            ed = carryOne(sp, ed, prefix, "Wifi",
                    wSrc, scan, now);
            ed = carryOne(sp, ed, prefix, "Cell",
                    cSrc, cells, now);
            ed = carryOne(sp, ed, prefix, "Bt",
                    bSrc, btVis, now);
            if ((("fresh".equals(gSrc)
                    || "live".equals(gSrc))
                    && fix != null)) {
                String val = fix.getLatitude()
                        + "," + fix.getLongitude()
                        + "," + (fix.hasAccuracy()
                                ? fix.getAccuracy()
                                : 0f);
                String old = sp.getString(
                        prefix + "CarryFix", "");
                long oldAt = sp.getLong(
                        prefix + "CarryFixAt", 0);
                if (!val.equals(old)
                        || now - oldAt > 60000L) {
                    if (ed == null) {
                        ed = sp.edit();
                    }
                    ed.putString(
                            prefix + "CarryFix",
                            val);
                    ed.putLong(
                            prefix + "CarryFixAt",
                            fix.getTime() > 0
                                    ? fix.getTime()
                                    : now);
                }
            }
            if (ed != null) {
                ed.commit();
            }
        } catch (Throwable ignored) {
        }
    }

    private static android.content.SharedPreferences
            .Editor carryOne(
                    android.content.SharedPreferences
                            sp,
                    android.content.SharedPreferences
                            .Editor ed,
                    String prefix, String name,
                    String src,
                    java.util.Set<String> set,
                    long now) {
        if (!(("fresh".equals(src)
                || "live".equals(src)))
                || set == null || set.isEmpty()) {
            return ed;
        }
        String val = joinSet(set);
        String old = sp.getString(
                prefix + "Carry" + name, "");
        long oldAt = sp.getLong(
                prefix + "Carry" + name + "At", 0);
        if (val.equals(old)
                && now - oldAt <= 60000L) {
            return ed;
        }
        if (ed == null) {
            ed = sp.edit();
        }
        ed.putString(prefix + "Carry" + name, val);
        ed.putLong(prefix + "Carry" + name + "At",
                now);
        return ed;
    }

    static int homeVerdict(Context ac) {
        // v1166: 走 verdictRouted——评估统一在
        // 通知监听进程现算（见 verdictRouted 注）。
        return verdictRouted(ac, "home", null);
    }

    /** v1146: 地点通用入口——家与工作共用同
     * 一套证据引擎（四组证据 + 气压复核 + 2/3
     * 仲裁 + 三态 + 出门严口径），各自的指纹
     * 库/锚点/校准按 prefix 分键存、互不串
     * 扰。MorningReceiver 的锚点判定（家/工
     * 作）统一委托此处，返回值同三态编码
     * （1 在 / 0 确信不在 / -1 不确定）。
     * v1166: 评估进程锚定同 homeVerdict。 */
    static int placeVerdict(Context ac,
            String prefix) {
        return verdictRouted(ac, prefix, null);
    }

    // ---- v1166: 判定评估锚定通知监听进程 ----
    // wei 定「还是走通知检测靠谱」。查证
    // （2026-12-08，三份日志交叉比对后修正
    // 口径）：播报侧的判定调用点——speak 入
    // 队门 headphoneGatePass、workerLoop 交付
    // outletWithDetail、XposedEntry 的到家提
    // 醒戳——全部跑在 SystemUI 进程（Bubble-
    // Window 宿主）。病因不是单一的「进程读
    // 空」，逐组分清：① v1160 期（Bubble-
    // Notify_42）交付侧回执 wifi:N cell:N，
    // 证明当时交付进程读得到实时环境；②
    // v1165 的 U 有相当部分是 v1164 C-16 守
    // 卫的口径变化——「无可比指纹」旧版报
    // N、新版弃权报 U；③ 交付进程的 places-
    // Prefs 是每进程静态缓存（MODE_PRIVATE
    // 无重载），App 进程后写的登记/学习账对
    // 它不可见，指纹账在其眼里常年是空的 →
    // 守卫恒弃权（13:24 登记 wifi=8/cells=1
    // 之后，13:41–13:55 仍全 U 即此）；④
    // GPS 三份日志全程 dist=-1，是真没取到
    // 新鲜定位。App 主进程（通知监听服务所
    // 在进程）是登记/学习账的属主进程、账永
    // 远新鲜，且登记实证其取数正常，Morning-
    // Receiver 的 placeVerdict 本来就在该进
    // 程现算。故评估统一收进该进程：
    // 本进程是 App 主进程 → 本地现算；外进程
    // → 经 VerdictProvider（宿主同为 App 主进
    // 程）的 ContentResolver.call 同步取新鲜
    // 结论（每次现算、带计算时刻，age 即往返
    // 耗时）；通道失败才回落本地现算并在回执
    // 标 vsrc=local-fb（不假装）。判定规则本
    // 体（四组两组同向 / 三态 / 不确定永不静
    // 默 / v1164 弃权口径 / v1165 手动基线并
    // 集）一字不动，只换执行进程与取数位置。
    // verdictEval 带状态副作用（away 起算 /
    // 学习 / 状态回执），评估全程串行化在
    // VERDICT_LOCK 上，防 NS 的 Binder 线程与
    // MorningReceiver 并发重入。

    private static final Object VERDICT_LOCK =
            new Object();
    private static volatile String sProcName;

    private static String procName() {
        String p = sProcName;
        if (p != null) {
            return p;
        }
        try {
            p = android.app.Application
                    .getProcessName();
        } catch (Throwable ignored) {
        }
        if (p == null || p.isEmpty()) {
            try {
                byte[] buf = new byte[128];
                java.io.FileInputStream in =
                        new java.io.FileInputStream(
                                "/proc/self/cmdline");
                int n = in.read(buf);
                in.close();
                if (n > 0) {
                    int end = 0;
                    while (end < n && buf[end] != 0) {
                        end++;
                    }
                    p = new String(buf, 0, end,
                            "UTF-8");
                }
            } catch (Throwable ignored) {
            }
        }
        sProcName = p == null ? "" : p;
        return sProcName;
    }

    /** 当前进程是否 App 主进程（通知监听服务
     * 所在进程）。 */
    static boolean inAppProcess() {
        return "com.chenan.flymebobo"
                .equals(procName());
    }

    /** v1166: 判定评估统一入口。det 非 null 时
     * 回填证据回执原文 + 「 vsrc=ns age=<ms>」
     * （本地现算 age=0；回落本地标 local-fb）。 */
    static int verdictRouted(Context ac,
            String prefix, StringBuilder det) {
        if (ac == null) {
            return HOME_VERDICT_UNKNOWN;
        }
        if (inAppProcess()) {
            int v;
            synchronized (VERDICT_LOCK) {
                v = verdictEval(ac, prefix, det);
            }
            if (det != null) {
                det.append(" vsrc=ns age=0");
            }
            return v;
        }
        try {
            android.os.Bundle b = ac
                    .getContentResolver()
                    .call(android.net.Uri.parse(
                            "content://"
                                    + "com.chenan"
                                    + ".flymebobo"
                                    + ".verdict"),
                            "verdict", prefix,
                            null);
            if (b != null && b.getBoolean(
                    "ok", false)) {
                int v = b.getInt("state",
                        HOME_VERDICT_UNKNOWN);
                if (det != null) {
                    String d = b.getString(
                            "detail");
                    if (d != null) {
                        det.append(d);
                    }
                    long at = b.getLong("at", 0);
                    long age = at > 0
                            ? Math.max(0,
                                    System
                                            .currentTimeMillis()
                                            - at)
                            : 0;
                    det.append(" vsrc=ns age=")
                            .append(age);
                }
                return v;
            }
        } catch (Throwable ignored) {
        }
        // 通道失败回落：本地现算（结论口径不变，
        // 回执如实标 local-fb）。
        StringBuilder lb = det != null
                ? new StringBuilder() : null;
        int v;
        synchronized (VERDICT_LOCK) {
            v = verdictEval(ac, prefix, lb);
        }
        if (det != null) {
            det.append(lb)
                    .append(" vsrc=local-fb age=0");
        }
        return v;
    }

    /** v1166: VerdictProvider 的评估入口（跑在
     * App 主进程的 Binder 线程上）：与 verdict-
     * Routed 的本地支同口径、同锁。 */
    static int verdictForProvider(Context ac,
            String prefix, StringBuilder det) {
        synchronized (VERDICT_LOCK) {
            return verdictEval(ac, prefix, det);
        }
    }

    // v1167: 「最近判定」快照小账（wei 定，测
    // 试读数用）：只存最新一份、覆盖写，不做
    // 历史。写点只在播报链两处（交付 apply
    // 点 + away-silent 门点）：verdictEval 把
    // 本次实读（BSSID 尾段/扫描/基站/蓝牙个
    // 数）以 snap= 段附在 det 尾随结论跨进程
    // 回来，写点解析 det 组账——保证落账的永
    // 远是最近一条播报的那次判定，背景节拍的
    // 评估不写。落盘失败绝不拖累判定/播报本
    // 体，但 v1174 起不许静默吞（见落盘回执）。
    // v1176: 落盘改由 App 主进程独办——跨进
    // 程写文件三度实证不通（/sdcard 旧址被分
    // 区存储拒；v1174 迁 App 专属外部目录后
    // SystemUI 写他人 Android/data 被 FUSE
    // 拒、v1175 mkdir 亦建不出），此路作废：
    // 写点（SystemUI 侧）只把组好的字段经
    // ACTION_VERDICT_SNAP 广播（setPackage
    // 本包、只带字符串字段）送 App 主进程，
    // NS 中继接收器收到后调 persistVerdict-
    // Snap 落 App 内部 files 目录（与
    // ACTION_AICY_LOG / PowerStats 中继同
    // 制）；写点若恰在 App 进程则直调
    // persist。读侧 MainActivity 同进程同目
    // 录直读。旧址（专属外部目录与 /sdcard
    // 旧址）不再读写。
    /** 「最近判定」快照中继广播（写点所在进程
     *  → App 主进程，NS 接收器落盘）。 */
    public static final String
            ACTION_VERDICT_SNAP =
                    "com.chenan.flymebobo."
                            + "VERDICT_SNAP";

    /** v1176: 快照文件新址——App 内部 files
     *  目录（getFilesDir）/verdict_last.txt。
     *  只有 App 进程碰它：persistVerdictSnap
     *  在 App 进程落盘、readVerdictSnap 由
     *  MainActivity 同进程直读。旧
     *  verdictSnapFile 的专属外部目录拼装退
     *  役（SystemUI 跨进程写他人目录不通），
     *  旧址不再读写。 */
    static java.io.File verdictSnapInternalFile(
            Context ctx) {
        try {
            if (ctx == null) {
                return null;
            }
            java.io.File dir = ctx.getFilesDir();
            if (dir == null) {
                return null;
            }
            return new java.io.File(dir,
                    "verdict_last.txt");
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String btailOf(String bssid) {
        if (bssid == null) {
            return "";
        }
        return bssid.length() > 5
                ? bssid.substring(
                        bssid.length() - 5)
                : bssid;
    }

    private static void writeVerdictSnap(
            Context ctx,
            java.util.Map<String, String> fields) {
        synchronized (VERDICT_LOCK) {
            // v1176: 写点若恰在 App 主进程，直
            // 接落盘；否则只把字段打包广播给
            // App 主进程落——SystemUI 侧不再碰
            // 任何文件（跨进程写三度实证不通，
            // 见快照头注）。
            if (inAppProcess()) {
                persistVerdictSnap(ctx, fields);
                return;
            }
            try {
                Context sc = ctx != null
                        ? ctx : appCtx;
                if (sc == null) {
                    log("VerdictSnap relay fail"
                            + " why=no-context");
                    return;
                }
                android.os.Bundle b =
                        new android.os.Bundle();
                for (java.util.Map.Entry<String,
                        String> en
                        : fields.entrySet()) {
                    b.putString(en.getKey(),
                            en.getValue());
                }
                Intent it = new Intent(
                        ACTION_VERDICT_SNAP);
                it.setPackage(
                        "com.chenan.flymebobo");
                it.putExtra("snap", b);
                sc.sendBroadcast(it);
            } catch (Throwable t) {
                log("VerdictSnap relay fail why="
                        + t);
            }
        }
    }

    /** v1176: 快照落盘本体——只许在 App 主进
     * 程跑（写点同进程直调，或 NS 中继接收器
     * 收到 ACTION_VERDICT_SNAP 后调）。落
     * App 内部 files 目录 verdict_last.txt
     * （App 写自家内部目录永远成立），
     * .tmp+rename 原子换；失败明打回执
     * （v1174 不静默口径，宿主换 App 侧）。 */
    static void persistVerdictSnap(
            Context ctx,
            java.util.Map<String, String> fields) {
        try {
            java.io.File dst =
                    verdictSnapInternalFile(ctx);
            if (dst == null) {
                log("VerdictSnap write fail"
                        + " why=no-filesdir");
                return;
            }
            StringBuilder sb =
                    new StringBuilder();
            for (java.util.Map.Entry<String,
                    String> en
                    : fields.entrySet()) {
                sb.append(en.getKey())
                        .append('=')
                        .append(en.getValue())
                        .append('\n');
            }
            java.io.File tmp = new java.io.File(
                    dst.getAbsolutePath()
                            + ".tmp");
            java.io.FileOutputStream fos =
                    new java.io.FileOutputStream(
                            tmp);
            fos.write(sb.toString()
                    .getBytes("UTF-8"));
            fos.close();
            if (!tmp.renameTo(dst)) {
                throw new java.io.IOException(
                        "rename failed -> "
                                + dst
                                        .getAbsolutePath());
            }
        } catch (Throwable t) {
            log("VerdictSnap write fail why="
                    + t);
        }
    }

    /** v1167: 快照现读（设置页每次打开/回前
     * 台现读文件，无缓存）。v1176: 读 App 内
     * 部 files 目录新址（verdictSnapInternal-
     * File，与 App 侧落盘同址）。 */
    static java.util.Map<String, String>
            readVerdictSnap(Context ctx) {
        java.util.LinkedHashMap<String, String>
                out = new java.util.LinkedHashMap<>();
        try {
            java.io.File f =
                    verdictSnapInternalFile(ctx);
            if (f == null || !f.exists()) {
                return out;
            }
            java.io.BufferedReader br =
                    new java.io.BufferedReader(
                            new java.io.InputStreamReader(
                                    new java.io.FileInputStream(
                                            f),
                                    "UTF-8"));
            String line;
            while ((line = br.readLine())
                    != null) {
                int eq = line.indexOf('=');
                if (eq > 0) {
                    out.put(line.substring(0, eq),
                            line.substring(eq + 1));
                }
            }
            br.close();
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** v1167: 从 det 里按 key 取一个 token 值
     * （值到下一个空格为止；取不到回空串）。 */
    private static String detVal(String det,
            String key) {
        if (det == null) {
            return "";
        }
        int i = det.indexOf(key);
        if (i < 0) {
            return "";
        }
        int from = i + key.length();
        int to = det.indexOf(' ', from);
        return to < 0 ? det.substring(from)
                : det.substring(from, to);
    }

    /** v1178: det → 快照字段表组账（writeSnap-
     * FromDet 与 liveVerdictFields 共用一份，免
     * 两处口径漂移）：不含 at/outlet/why/node。 */
    private static java.util.LinkedHashMap<String,
            String> snapFieldsFromDet(String det) {
        java.util.LinkedHashMap<String, String> f =
                new java.util.LinkedHashMap<>();
        String tail = "", scan = "0",
                cells = "0", bt = "0";
        int si = det.indexOf(" snap=");
        if (si >= 0) {
            String seg = det.substring(si + 6);
            int sp = seg.indexOf(' ');
            if (sp >= 0) {
                seg = seg.substring(0, sp);
            }
            String[] parts = seg.split("\\|", -1);
            if (parts.length == 4) {
                tail = parts[0];
                scan = parts[1];
                cells = parts[2];
                bt = parts[3];
            }
        }
        f.put("btail", tail);
        f.put("scan", scan);
        f.put("cells", cells);
        f.put("bt", bt);
        String dist = detVal(det, " dist=");
        f.put("dist", dist.isEmpty() ? "-1" : dist);
        String acc = detVal(det, " acc=");
        f.put("acc", acc.isEmpty() ? "-1" : acc);
        f.put("evwifi", detVal(det, " wifi:"));
        f.put("evcell", detVal(det, " cell:"));
        f.put("evbt", detVal(det, " bt:"));
        f.put("evgps", detVal(det, " gps:"));
        f.put("verdict", detVal(det,
                " verdict="));
        f.put("quorum", detVal(det, " quorum="));
        return f;
    }

    /** v1178: 判定现算（设置页测试区开页/展开
     * 测试组/拨动七个测试开关时触发）——经
     * verdictRouted 正口当场真算一次 home 判
     * 定，组同快照口径的字段表回页面刷新四组
     * 读数与小结（带新时间戳）；src=live 标明
     * 现算。不写快照文件：快照仍只记最近一条
     * 播报的那次判定，两本账不混。 */
    public static java.util.Map<String, String>
            liveVerdictFields(Context ctx) {
        // v1180: 现算也走实时取证（社死开着才
        // 取，门同通知路），页面标 src=live。
        // v1185 改形：设置页是 UI 路，不许陪
        // 等取证——只异步踢一脚（trigger=
        // live-kick）便立即现算：本拍吃现存快
        // 照/现读/carry，取证落地后的读数由
        // 页面下一次刷新（展开/拨开关/重进）
        // 呈现。
        if (ctx != null
                && FeatureFlags.voiceHomeSpeaker) {
            kickFetchAsync(ctx, "live-kick");
        }
        StringBuilder det = new StringBuilder();
        verdictRouted(ctx, "home", det);
        java.util.LinkedHashMap<String, String> f =
                snapFieldsFromDet(det.toString());
        f.put("at", String.valueOf(
                System.currentTimeMillis()));
        f.put("src", "live");
        return f;
    }

    /** v1167: 播报链写点组账：det 里没判过
     * （verdict 取不到）就不写；outlet/why/
     * node 由写点补。整体覆盖，只留这一条。 */
    private static void writeSnapFromDet(
            Context ctx, String det, String outlet,
            String why, String node) {
        try {
            String verdict = detVal(det,
                    " verdict=");
            if (verdict.isEmpty()) {
                return;
            }
            java.util.LinkedHashMap<String,
                    String> f =
                    snapFieldsFromDet(det);
            f.put("at", String.valueOf(
                    System.currentTimeMillis()));
            if (outlet != null) {
                f.put("outlet", outlet);
            }
            if (why != null) {
                f.put("why", why);
            }
            if (node != null) {
                f.put("node", node);
            }
            writeVerdictSnap(ctx, f);
        } catch (Throwable ignored) {
        }
    }

    /** v1146: 证据制判定本体（det 可为 null，
     * 非 null 时回填 ev/距离/精度/结论供出口回
     * 执自证）。全程 fail-open：任何一环异常只
     * 让该组弃权，整体异常回 UNKNOWN（消费方
     * 不静默）。 */
    private static int verdictEval(Context ac,
            String prefix, StringBuilder det) {
        int state = HOME_VERDICT_UNKNOWN;
        String wEv = "U", cEv = "U", bEv = "U",
                gEv = "U", baroEv = "-";
        double dist = -1;
        float acc = -1f;
        // v1186: 网络点漂移余量（wei 点准
        // acc+20）的记账：accRaw = 点的原始
        // 精度，acc = 投票实际用的有效精度
        // （仅家·通知模式轮的网络点 accRaw
        // +20）；回执 acc 打原始值+20 供对账。
        float accRaw = -1f;
        boolean netFix = false;
        // v1173: 判定测试开关组现读盘面（wei
        // 定：分开、收口、现读）——评估入口先
        // 把七键从 flymebobo_features 盘面刷
        // 进 FeatureFlags 静态字段再判，治
        // 「拨值在评估侧读不到、跑默认值」
        // （v1172 真机 18:46 实证）。tflags/
        // tsrc 随 det 与 Place verdict 行打
        // 明，供真机对账拨值是否被认。刷新
        // 本体见 TestFlagsFile（含 checkHome-
        // ArriveRemind 入口的第二刷新点）。
        TestFlagsFile.Result tfr =
                TestFlagsFile.refresh(ac);
        // v1167: 判定总开关（wei 定，测试用）——
        // 关 = 一律回 UNKNOWN：不取数、不投票、
        // 不落 away 起算/学习等状态副作用，消费
        // 方按不确定口径走（永不静默）；回执打
        // 明 verdict=off-by-switch、四组记 off。
        if (!FeatureFlags.verdictEnabled) {
            if (det != null) {
                det.append(" ev=wifi:off cell:off")
                        .append(" bt:off gps:off")
                        .append(" baro:- dist=-1")
                        .append(" acc=-1")
                        .append(" verdict="
                                + "off-by-switch")
                        .append(" quorum=")
                        .append(FeatureFlags
                                .verdictQuorum2of4
                                ? "2of4" : "1of1")
                        .append(" snap=|0|0|0")
                        .append(" tflags=")
                        .append(tfr.bits)
                        .append(" tsrc=")
                        .append(tfr.src);
            }
            return HOME_VERDICT_UNKNOWN;
        }
        // v1185（wei 00:06 定「取证全后台
        // 化」）：评估永不等取证——v1180 此处曾
        // 有界等在途取证落地再读数，实证点新通
        // 知时正撞通知触发的那趟取证（0.85~
        // 2.5s），点击/开面板被拖住卡顿。本拍
        // 只读现存材料（新鲜快照→现读→carry→
        // 锁存），在途取证落地后自有其回执评估
        // 落判，结论一格不差。本拍是否撞上在
        // 途、是否踢了新取证，det 尾以 wait=0
        // / kicked=1 打明供对账。
        boolean fetchInFlight = inAppProcess()
                && sFetchLatch != null;
        boolean kickedFetch = false;
        try {
            if (ac == null) {
                return state;
            }
            android.content.SharedPreferences sp =
                    placesPrefs(ac);
            if (sp == null) {
                return state;
            }
            long now = System.currentTimeMillis();
            // v1180: 本拍证据来源逐组记账（fresh
            // = 实时取证快照 / live = 现读 /
            // carry = 读数留存顶上 / empty = 全
            // 空 / off = 测试开关关），进 det 与
            // 变化回执，不许静默顶替。
            FetchSnap fsnap = snapFreshNow();
            // v1180 细化（wei 定）：WiFi 是实时
            // 判定的状态开关——连接状态的判定点
            // 就是 currentWifiBssid（连着 = 开、
            // 断开 = 关）。
            // v1185 改形：此处原有「无新鲜快照→
            // 内联同步取证一趟再读数」整段摘除
            // ——评估改只读现存材料，无新鲜快照
            // 时只异步踢一脚取证供下一拍（kick-
            // FetchAsync，trigger=ui-kick），本
            // 拍一刻不等。门 = 任一实时消费者在
            // 场（同旧口径）。
            if (fsnap == null && inAppProcess()
                    && anyFetchConsumerOn(ac)) {
                kickedFetch = kickFetchAsync(ac,
                        "ui-kick");
            }
            String wSrc = "empty", cSrc = "empty",
                    bSrc = "empty", gSrc = "empty";
            // ---- WiFi 组 ----
            // v1167: 证据组开关（wei 定，测试
            // 用）——关 = 本组不取数不投票，
            // bssids/curBssid/scan 全空置（学
            // 习侧写同吃空集、不学本组证据，
            // 铁证随之不成立），ev 记 off。
            boolean wifiOff = !FeatureFlags
                    .verdictEvWifi;
            java.util.Set<String> bssids = wifiOff
                    ? new java.util.HashSet<String>()
                    : placeBssidSet(ac, sp, prefix);
            // v1180: 连接 BSSID 与扫描集优先吃
            // 实时取证快照（快照在手时连接状态
            // 也是取证时刻的现读）；扫描集只在
            // 取证真扫到（wifiGot）时认 fresh，
            // 否则现读、读空再吃 carry 留存。
            String curBssid = wifiOff ? null
                    : fsnap != null
                            ? fsnap.curBssid
                            : currentWifiBssid(ac);
            boolean wifiIron = curBssid != null
                    && bssids.contains(curBssid);
            java.util.Set<String> scan;
            if (wifiOff) {
                scan = new java.util.HashSet<>();
                wSrc = "off";
            } else if (wifiIron) {
                scan = new java.util.HashSet<>();
                wSrc = fsnap != null
                        ? "fresh" : "live";
            } else if (fsnap != null
                    && fsnap.wifiGot) {
                scan = fsnap.scan;
                wSrc = "fresh";
            } else {
                scan = wifiScanBssids(ac);
                if (!scan.isEmpty()) {
                    wSrc = "live";
                } else {
                    java.util.Set<String> carried =
                            carrySet(sp, prefix,
                                    "Wifi");
                    if (!carried.isEmpty()) {
                        scan = carried;
                        wSrc = "carry";
                    }
                }
            }
            boolean wifiY = false, wifiN = false;
            // v1166: ev 三分标注（只改回执措辞、
            // 不改投票）：U0 = 真读空（没连、扫
            // 描也没数据）；U2 = 读到了但无可比
            // 指纹；N = 比对过没命中；Y = 铁证
            // 命中；scan = 扫描指纹命中。
            if (wifiOff) {
                wEv = "off";
            } else if (wifiIron) {
                wifiY = true;
                wEv = "Y";
            } else if (!scan.isEmpty()) {
                int hits = wifiFpHits(ac, sp,
                        prefix, scan);
                if (hits >= 0) {
                    wifiY = true;
                    wEv = "scan";
                } else if (hits == -2) {
                    wEv = "U2";
                } else {
                    wifiN = true;
                    wEv = "N";
                }
            } else if (curBssid != null) {
                // 连着外网、扫描又不可用：WiFi 组
                // 投不在家（弱证据，只记票）。
                wifiN = true;
                wEv = "N";
            } else {
                wEv = "U0";
            }
            // ---- 坐标组 ----
            boolean gpsY = false, gpsFar = false,
                    gpsN = false;
            // v1167: 证据组开关（测试用）——关
            // = 不取中心不取定位（fix 空置，学
            // 习侧写同口径），gpsFar 恒假 →
            // 永不判确信出门，ev 记 off。
            boolean gpsOff = !FeatureFlags
                    .verdictEvGps;
            double[] center = gpsOff ? null
                    : placeCenter(sp, prefix);
            // v1180: 定位优先吃取证的主动取点
            // （gpsGot 的新鲜点），否则现读
            // last-known，再空吃 carry 留存点
            // （10 分钟内最后一笔，时间戳用点
            // 本身的时刻、照过下方 30 分钟新鲜
            // 门）。
            android.location.Location fix;
            if (gpsOff) {
                fix = null;
                gSrc = "off";
            } else if (fsnap != null
                    && fsnap.gpsGot
                    && fsnap.fix != null) {
                fix = fsnap.fix;
                gSrc = "fresh";
            } else {
                fix = currentPreciseFix(ac);
                if (fix != null) {
                    gSrc = "live";
                } else {
                    android.location.Location cf =
                            carryFix(sp, prefix);
                    if (cf != null) {
                        fix = cf;
                        gSrc = "carry";
                    }
                }
            }
            boolean fixFresh = fix != null
                    && now - fix.getTime()
                            <= 30L * 60000L;
            if (gpsOff) {
                gEv = "off";
            } else if (center == null) {
                // v1166: 没存判定中心 = 无可比
                // （ev 三分标注，投票仍弃权）。
                gEv = "U2";
            } else if (!fixFresh) {
                // 没取到新鲜定位 = 真读空。
                gEv = "U0";
            }
            if (center != null && fixFresh) {
                accRaw = fix.hasAccuracy()
                        ? fix.getAccuracy() : 0f;
                // v1186: acc+20 只作用于家·通
                // 知模式轮（本拍吃的是 notif 取
                // 证快照）里的网络来源点；GPS
                // 点、工作判定、找家/proving
                // 轮的网络点一律不加。Y 带
                // （dist ≤ 半径+acc）与离家门
                // （dist−acc>300）同吃有效值。
                netFix = "home".equals(prefix)
                        && "network".equals(
                                fix.getProvider())
                        && fsnap != null
                        && "notif".equals(
                                fsnap.trigger);
                acc = netFix ? accRaw + 20f
                        : accRaw;
                float[] dd = new float[1];
                android.location.Location
                        .distanceBetween(center[0],
                                center[1],
                                fix.getLatitude(),
                                fix.getLongitude(), dd);
                dist = dd[0];
                gpsY = dist <= HOME_RADIUS_M + acc;
                gpsFar = dist - acc > HOME_AWAY_FAR_M;
                gpsN = gpsFar;
                gEv = gpsY ? "Y"
                        : gpsFar ? "N" : "U";
            }
            // v1186: 回执用 acc 显示串——网络
            // 点（已 +20）打「原始+20」，其余
            // 打有效值整数，无点 -1（det 里只
            // 作字符串展示、无数值解析方）。
            String accDisp = acc < 0 ? "-1"
                    : netFix
                            ? ((int) accRaw) + "+20"
                            : String.valueOf(
                                    (int) acc);
            // ---- 基站组 ----
            // v1167: 证据组开关（测试用）——关
            // = 不取基站（cells 空置，学习侧写
            // 同吃空集），ev 记 off。
            boolean cellOff = !FeatureFlags
                    .verdictEvCell;
            // v1180: 基站优先吃取证的主动刷新
            // 结果（cellGot），否则现读、读空
            // 再吃 carry 留存名单。
            // v1183: fresh 只认「回调落地且名单
            // 非空」——快照在手但基站组没采到
            // （cellGot 假）时照旧走现读/carry，
            // 不许空集冒充 fresh 把 carry 挡在
            // 门外（_81 实证的 U0 成因之一）。
            java.util.Set<String> cells;
            if (cellOff) {
                cells = new java.util.HashSet<>();
                cSrc = "off";
            } else if (fsnap != null
                    && fsnap.cellGot
                    && fsnap.cells != null
                    && !fsnap.cells.isEmpty()) {
                cells = fsnap.cells;
                cSrc = "fresh";
            } else {
                cells = currentCellIds(ac);
                if (!cells.isEmpty()) {
                    cSrc = "live";
                } else {
                    java.util.Set<String> carried =
                            carrySet(sp, prefix,
                                    "Cell");
                    if (!carried.isEmpty()) {
                        cells = carried;
                        cSrc = "carry";
                    }
                }
            }
            boolean cellY = false, cellN = false;
            if (cellOff) {
                cEv = "off";
            } else if (cells.isEmpty()) {
                // v1166: 一个基站都没读到 = 真
                // 读空（ev 三分标注）。
                cEv = "U0";
            } else {
                java.util.Set<String> fp =
                        placeCellFingerprint(sp,
                                prefix);
                // v1165: 手动登记基线与学习转正
                // 取并集（手动条目钉死、学习侧删
                // 不掉，见 registerPlaceEnv）。
                // v1169: 手动基线改走文件直读
                // （placeManSet 的 Context
                // 重载）；此前真机基站恒 U2
                // 疑即快照读不到 ManCellFp。
                fp.addAll(placeManSet(ac, sp,
                        prefix, "ManCellFp"));
                if (!fp.isEmpty()) {
                    for (String id : cells) {
                        if (fp.contains(id)) {
                            cellY = true;
                            break;
                        }
                    }
                    cellN = !cellY;
                    cEv = cellY ? "Y" : "N";
                } else {
                    // 读到了基站、但指纹账为空 =
                    // 无可比。
                    cEv = "U2";
                }
            }
            // ---- 蓝牙组 ----
            // v1167: 证据组开关（测试用）——关
            // = 不取蓝牙可见集（btVis 空置，学
            // 习侧写同吃空集），ev 记 off。
            boolean btOff = !FeatureFlags
                    .verdictEvBt;
            // v1180: 蓝牙取证不主动扫——快照在
            // 手时用取证时刻的已连接集 ∪ 本地
            // 点的 BLE 缓存（与 btVisibleNow 同
            // 构成）；否则现读、读空再吃 carry。
            java.util.Set<String> btVis;
            if (btOff) {
                btVis = new java.util.HashSet<>();
                bSrc = "off";
            } else if (fsnap != null) {
                btVis = new java.util.HashSet<>(
                        fsnap.btConn);
                btVis.addAll(btCacheSet(sp,
                        prefix));
                bSrc = "fresh";
            } else {
                btVis = btVisibleNow(ac, sp,
                        prefix);
                if (!btVis.isEmpty()) {
                    bSrc = "live";
                } else {
                    java.util.Set<String> carried =
                            carrySet(sp, prefix,
                                    "Bt");
                    if (!carried.isEmpty()) {
                        btVis = carried;
                        bSrc = "carry";
                    }
                }
            }
            boolean btY = false, btN = false;
            if (btOff) {
                bEv = "off";
            } else if (btVis.isEmpty()) {
                // v1166: 附近无可见蓝牙 = 真读
                // 空（ev 三分标注）。
                bEv = "U0";
            } else {
                java.util.Map<String, Integer> fp =
                        parseCountMap(sp.getString(
                                prefix + "BtFp", ""));
                java.util.Set<String> promoted =
                        new java.util.HashSet<>();
                for (java.util.Map.Entry<String,
                        Integer> e : fp.entrySet()) {
                    if (e.getValue() >= 3) {
                        promoted.add(e.getKey());
                    }
                }
                // v1165: 手动登记的蓝牙基线登记
                // 即转正，与学习转正取并集。
                promoted.addAll(placeManSet(ac,
                        sp, prefix, "ManBtFp"));
                if (!promoted.isEmpty()) {
                    int hits = 0;
                    for (String a : btVis) {
                        if (promoted.contains(a)) {
                            hits++;
                        }
                    }
                    int need = Math.min(2,
                            promoted.size());
                    btY = hits >= need && hits >= 1;
                    btN = !btY;
                    bEv = btY ? "Y" : "N";
                } else {
                    // 看得见设备、但转正∪登记基
                    // 线为空 = 无可比。
                    bEv = "U2";
                }
            }
            // v1180: 本拍真读到的非空组顺手写回
            // 读数留存（carry 的唯一写点之一：
            // 评估本身），供后续读空拍顶上。
            writeCarry(sp, prefix, wSrc, scan,
                    cSrc, cells, bSrc, btVis,
                    gSrc, fix);
            // ---- 仲裁 ----
            int yVotes = (wifiY ? 1 : 0)
                    + (cellY ? 1 : 0)
                    + (btY ? 1 : 0)
                    + (gpsY ? 1 : 0);
            int nVotes = (wifiN ? 1 : 0)
                    + (cellN ? 1 : 0)
                    + (btN ? 1 : 0)
                    + (gpsN ? 1 : 0);
            boolean awayPending = false;
            // v1167: 4 取 2 开关（wei 定，测试
            // 用）——开 = 现行封版口径（两组同
            // 向才定在家，WiFi 铁证单独立案，
            // 气压只破真 1:1 僵持）；关 = 1 取
            // 1（任一組 Y 即定在家，气压破局
            // 不触发）。确信出门分支（gpsFar +
            // 零 Y + 持续 10 分钟）不随此开关
            // 放宽，一字不动。
            boolean quorum2 = FeatureFlags
                    .verdictQuorum2of4
                    || sForceQuorum;
            if (wifiIron || (quorum2
                    ? yVotes >= 2 : yVotes >= 1)) {
                state = HOME_VERDICT_HOME;
            } else if (quorum2
                    && yVotes == nVotes
                    && yVotes >= 1
                    && baroInBand(ac, sp, prefix)) {
                // 1:1 僵持 + 气压在家带内：复核票
                // 给在家方向破局。
                state = HOME_VERDICT_HOME;
                baroEv = "tie-home";
            } else if (gpsFar && yVotes == 0) {
                long since = sp.getLong(
                        prefix + "VerdictAwaySince",
                        0);
                if (since == 0) {
                    sp.edit().putLong(
                            prefix
                                    + "VerdictAwaySince",
                            now).commit();
                    awayPending = true;
                } else if (now - since
                        >= AWAY_SUSTAIN_MS) {
                    // v1180 离家落判口径（wei
                    // 21:42 定，与 WiFi 断开侧同
                    // 口径）：落判的那一轮必须四
                    // 组正面全排除（wifi/cell/bt/
                    // gps 本轮实测全部为 N）才许
                    // 翻 away；任一组落空/弃权
                    // （U）→ 本轮不落判、持续计
                    // 时保留、状态由留存＋锁存兜
                    // 底，单组落空不翻状态。
                    if (wifiN && cellN && btN
                            && gpsN) {
                        state = HOME_VERDICT_AWAY;
                    } else {
                        awayPending = true;
                    }
                } else {
                    awayPending = true;
                }
            }
            if (baroEv.equals("-")) {
                Boolean in = baroBandState(sp,
                        prefix);
                if (in != null) {
                    baroEv = in ? "in" : "out";
                }
            }
            if (state != HOME_VERDICT_AWAY
                    && !awayPending
                    && sp.getLong(
                            prefix
                                    + "VerdictAwaySince",
                            0)
                            != 0) {
                sp.edit().putLong(
                        prefix + "VerdictAwaySince",
                        0)
                        .commit();
            }
            // v1180: 状态惯性（wei 定）——本拍算
            // 不出结论（UNKNOWN）时不许把已确证
            // 的状态打下去：上一确证态（home /
            // away）锁存沿用，det/回执标 latch。
            // 状态只许被正面证据翻动：确信在家
            // 即时生效（上方仲裁）、确信出门仍
            // 走 gpsFar + 零 Y + 持续 10 分钟的
            // 现行规矩（awayPending 期间同样锁
            // 存旧态，满 10 分钟才翻）。UNKNOWN
            // 从此只出现在从未确证过任何状态的
            // 场合。学习侧写仍认本拍现算的
            // rawState（锁存不冒充本拍证据）。
            int rawState = state;
            boolean latched = false;
            if (state == HOME_VERDICT_UNKNOWN) {
                int prevS = sp.getInt(
                        prefix + "VerdictState",
                        HOME_VERDICT_UNKNOWN);
                if (sp.getBoolean(
                        prefix + "VerdictInit",
                        false)
                        && prevS
                                != HOME_VERDICT_UNKNOWN) {
                    state = prevS;
                    latched = true;
                }
            }
            // ---- 学习侧写（确信在 + 节流）----
            boolean confident = wifiIron || gpsY
                    || rawState
                            == HOME_VERDICT_HOME;
            if (confident
                    && now - sp.getLong(
                            prefix + "LearnLastAt", 0)
                            >= HOME_LEARN_THROTTLE_MS) {
                sp.edit().putLong(
                        prefix + "LearnLastAt",
                        now).commit();
                learnPlaceEvidence(ac, sp, prefix,
                        curBssid, bssids, scan, cells,
                        btVis, fix, wifiIron, gpsY);
            }
            // v1186: 离家 GPS 复核（wei 定）——
            // 通知模式轮（本拍吃 notif 取证快
            // 照、网络定位）构成 home→away 落
            // 判时不定案：本拍先按 home 锁存出
            // 结论（不落盘 away、不发模式切换
            // 与 away-landed 回执），后台立即
            // 补一趟含 GPS 主动取点的全组复核
            // 轮（kickAwayConfirm）定案。每次
            // 通知模式落判离家都补，不设周期
            // 上限；复核轮自身（trigger=away-
            // confirm）与找家/proving 轮的落
            // 判不在此列、照常定案。
            if ("home".equals(prefix)
                    && state == HOME_VERDICT_AWAY
                    && inAppProcess()
                    && fsnap != null
                    && "notif".equals(fsnap.trigger)
                    && !sAwayConfirmBusy) {
                int prevPersisted = sp.getInt(
                        prefix + "VerdictState",
                        HOME_VERDICT_UNKNOWN);
                if (sp.getBoolean(
                        prefix + "VerdictInit",
                        false)
                        && prevPersisted
                                == HOME_VERDICT_HOME) {
                    state = HOME_VERDICT_HOME;
                    log("Verdict away pending"
                            + " away-confirm=gps"
                            + " (notif round landed"
                            + " away; gps recheck"
                            + " kicked, latch held)");
                    kickAwayConfirm(ac);
                }
            }
            // ---- 变化回执（按地点分开打）----
            int prev = sp.getInt(
                    prefix + "VerdictState",
                    HOME_VERDICT_UNKNOWN);
            boolean init = sp.getBoolean(
                    prefix + "VerdictInit", false);
            if (!init || prev != state) {
                sp.edit().putInt(
                                prefix + "VerdictState",
                                state)
                        .putBoolean(
                                prefix + "VerdictInit",
                                true)
                        .commit();
                log("Place verdict place=" + prefix
                        + " state="
                        + (state == HOME_VERDICT_HOME
                                ? "home"
                                : state
                                        == HOME_VERDICT_AWAY
                                        ? "away"
                                        : "unknown")
                        + " ev=wifi:" + wEv
                        + " cell:" + cEv
                        + " bt:" + bEv
                        + " gps:" + gEv
                        + " baro:" + baroEv
                        + " dist=" + (dist < 0
                                ? -1 : (int) dist)
                        + " acc=" + accDisp
                        // v1167: 仲裁口径打明（测
                        // 试开关对账用）。
                        + " quorum=" + (quorum2
                                ? "2of4" : "1of1")
                        // v1166: 打明评估进程（ns =
                        // 通知监听所在 App 主进程；
                        // local = 外进程回落现算）。
                        + " vsrc=" + (inAppProcess()
                                ? "ns" : "local")
                        // v1173: 测试开关拨值对账
                        // （顺序：总开关/坐标/
                        // WiFi/基站/蓝牙/4取2/
                        // 冷却；tsrc=file 为盘面
                        // 现读、static 为回落）。
                        + " tflags=" + tfr.bits
                        + " tsrc=" + tfr.src
                        // v1180: 证据来源与惯性对账
                        // （同 det 口径）。
                        + " fsrc=wifi:" + wSrc
                        + " cell:" + cSrc
                        + " bt:" + bSrc
                        + " gps:" + gSrc
                        + (latched
                                ? " latch="
                                        + verdictName(
                                                state)
                                : "")
                        // v1185: 同 det 口径的未等
                        // 对账标。
                        + " wait=0"
                        + (fetchInFlight
                                ? " inflight=1" : "")
                        + (kickedFetch
                                ? " kicked=1" : ""));
            }
            // v1180 细化（wei 定死）：到家提醒必
            // 须即时——判定落到 home 且构成边沿
            // （持久态由非 home 翻 home）的同一
            // 时刻，引擎在此直呼到家提醒入口
            // （经既有 ACTION_HOME_REMIND_CHECK
            // 广播进 SystemUI 侧 checkHome-
            // ArriveRemind 走自家闸门出声），不
            // 再寄生任何播报的门检、不等下一
            // 拍。边沿来源打明：wifi-ironclad =
            // 本拍 WiFi 铁证命中；trigger-check
            // = 触发层全查落判（基站会话 / WiFi
            // 连接 / 解锁 / 蓝牙 / 节拍等）。早
            // 先定义的 notif-verdict 一类随
            // 21:40 改定（通知附带取证撤下）不
            // 再产生——通知侧的门检评估若恰为
            // 落判拍，其结论也来自触发层保鲜的
            // 数据、归 trigger-check。谁先落判
            // 谁触发，只触发一次由提醒侧
            // homeRemindState 边沿账照旧去重；
            // 来源同时落盘供提醒侧回执对账。
            if ("home".equals(prefix)
                    && state == HOME_VERDICT_HOME
                    && prev != HOME_VERDICT_HOME) {
                String edgeSrc = "trigger-check";
                if ("Y".equals(wEv)) {
                    edgeSrc = "wifi-ironclad";
                } else if (fsnap != null
                        && "notif".equals(
                                fsnap.trigger)) {
                    edgeSrc = "notif-verdict";
                }
                try {
                    sp.edit()
                            .putString("homeEdgeSrc",
                                    edgeSrc)
                            .putLong("homeEdgeAt",
                                    now)
                            .commit();
                } catch (Throwable ignored) {
                }
                log("Verdict edge home src="
                        + edgeSrc
                        + " (instant direct-call)");
                // v1180 模式切换点（wei 21:41
                // 定）：home 落判此刻起，保鲜模
                // 式 A（基站＋会话）→ B（通知触
                // 发查询）；基站查询会话以到家
                // 为成功出口、自行收尾。
                log("Verdict mode -> notif-trigger"
                        + " (home landed; freshness"
                        + " by notification-"
                        + "triggered queries)");
                try {
                    android.content.Intent poke =
                            new android.content.Intent(
                                    ACTION_HOME_REMIND_CHECK);
                    poke.setPackage(
                            "com.android.systemui");
                    poke.putExtra("edgeSrc", edgeSrc);
                    ac.sendBroadcast(poke);
                } catch (Throwable ignored) {
                }
            }
            if ("home".equals(prefix)
                    && state == HOME_VERDICT_AWAY
                    && prev == HOME_VERDICT_HOME) {
                // v1180 模式切换回程：离开到家
                // 落判 → 保鲜切回模式 A（基站变
                // 化＋15s 查询会话找家）。
                log("Verdict mode -> cell-session"
                        + " (left home; freshness by"
                        + " cell-change + 15s query"
                        + " session)");
                // v1180 离家落判轮全值回执（wei
                // 定）：落判那轮四组实测值打全
                // ——票面/来源/原始计数/距离精度
                // 一行对账（本轮能落判 ⟹ 四组
                // 皆为正面排除 N）。
                log("Verdict away landed"
                        + " ev=wifi:" + wEv
                        + " cell:" + cEv
                        + " bt:" + bEv
                        + " gps:" + gEv
                        + " fsrc=wifi:" + wSrc
                        + " cell:" + cSrc
                        + " bt:" + bSrc
                        + " gps:" + gSrc
                        + " snap="
                        + btailOf(curBssid) + "|"
                        + scan.size() + "|"
                        + cells.size() + "|"
                        + btVis.size()
                        + " dist=" + (dist < 0
                                ? -1 : (int) dist)
                        + " acc=" + accDisp);
            }
            if (det != null) {
                det.append(" ev=wifi:").append(wEv)
                        .append(" cell:").append(cEv)
                        .append(" bt:").append(bEv)
                        .append(" gps:").append(gEv)
                        .append(" baro:").append(baroEv)
                        .append(" dist=")
                        .append(dist < 0
                                ? -1 : (int) dist)
                        .append(" acc=")
                        .append(accDisp)
                        .append(" verdict=")
                        .append(state
                                == HOME_VERDICT_HOME
                                ? "home"
                                : state
                                        == HOME_VERDICT_AWAY
                                        ? "away"
                                        : "unknown")
                        // v1167: 仲裁口径打明。
                        .append(" quorum=")
                        .append(quorum2
                                ? "2of4" : "1of1")
                        // v1167: 本次实读附 det
                        // 尾（BSSID 尾段|扫描数|
                        // 基站数|蓝牙数），供播
                        // 报链写点落「最近判定」
                        // 快照账（writeSnapFrom-
                        // Det）。
                        .append(" snap=")
                        .append(btailOf(curBssid))
                        .append('|')
                        .append(scan.size())
                        .append('|')
                        .append(cells.size())
                        .append('|')
                        .append(btVis.size())
                        // v1173: 测试开关拨值对
                        // 账（同 Place verdict
                        // 行口径）。
                        .append(" tflags=")
                        .append(tfr.bits)
                        .append(" tsrc=")
                        .append(tfr.src)
                        // v1180: 逐组来源（fresh/
                        // live/carry/empty/off）+
                        // 惯性锁存 + 取证耗时（吃
                        // 了快照才打 fms）。
                        .append(" fsrc=wifi:")
                        .append(wSrc)
                        .append(" cell:")
                        .append(cSrc)
                        .append(" bt:")
                        .append(bSrc)
                        .append(" gps:")
                        .append(gSrc);
                if (latched) {
                    det.append(" latch=")
                            .append(verdictName(
                                    state));
                }
                if (fsnap != null) {
                    det.append(" fms=")
                            .append(fsnap.msTotal);
                }
                // v1185: 本拍未等取证的对账标
                // （inflight=1 = 撞上在途取证但
                // 照常现读出结论；kicked=1 =
                // 本拍踢了一趟异步取证供下拍）。
                det.append(" wait=0");
                if (fetchInFlight) {
                    det.append(" inflight=1");
                }
                if (kickedFetch) {
                    det.append(" kicked=1");
                }
            }
        } catch (Throwable t) {
            // 判定异常按 UNKNOWN：消费方不静默、
            // 照常播报（fail-open）。
            return HOME_VERDICT_UNKNOWN;
        }
        return state;
    }

    /** v1146: 地点 BSSID 集合 = 手动设点时记
     * 的主 BSSID + 双频学习补记的集合。手动
     * 身份对不上（<prefix>ManualKey !=
     * <prefix>Key）时整组不算数——与
     * homeWifiVerdict 同一道安全网，防历史脏
     * 状态冒充铁证。 */
    private static java.util.Set<String>
            placeBssidSet(
                    android.content.SharedPreferences
                            sp,
                    String prefix) {
        return placeBssidSet(null, sp, prefix);
    }

    /** v1169: 带 Context 的铁证集——其中
     * ManWifiBssid 一键改走 ManRegFile
     * 文件直读（同 placeManSet 的病灶）；
     * 其余键（ManualKey/WifiBssid(Set)）
     * 读法不动。 */
    private static java.util.Set<String>
            placeBssidSet(
                    Context ac,
                    android.content.SharedPreferences
                            sp,
                    String prefix) {
        java.util.Set<String> set =
                new java.util.HashSet<>();
        try {
            // v1166 必查补修：手动登记时连着的
            // BSSID（<prefix>ManWifiBssid）也进
            // 铁证集——v1165 登记只把它写进扫
            // 描基线 ManWifiFp，铁证走本集，两
            // 边不通：连着家里 WiFi 也触发不了
            // 铁证（三份日志 90+ 条出口回执
            // WiFi 组从未投 Y 的结构性原因之
            // 一）。它不走下方 ManualKey 身份
            // 门：其生命周期由身份重设时随
            // Man* 一并清除守（MorningReceiver
            // setPlaceManual），与基站/蓝牙基
            // 线同规矩。
            // v1169: ManWifiBssid 改走文件
            // 直读（ManRegFile），直读失败
            // 才回落 sp 快照。
            // v1170: 登记账迁册 flymebobo_
            // manreg——直读目标随迁，回落链
            // 改走新册 prefs，不再读旧册。
            String manBssid = null;
            ManRegFile.Reg manReg = ac == null
                    ? null : ManRegFile.read(ac,
                            prefix);
            if (manReg != null) {
                manBssid = manReg.wifiBssid;
            }
            if (manBssid == null) {
                android.content.SharedPreferences
                        mp = ac == null ? null
                                : ManRegFile.prefs(
                                        ac);
                manBssid = (mp != null ? mp : sp)
                        .getString(prefix
                                + "ManWifiBssid", "");
            }
            if (manBssid != null
                    && !manBssid.trim().isEmpty()) {
                set.add(manBssid.trim()
                        .toLowerCase(Locale.US));
            }
            String manualKey = sp.getString(
                    prefix + "ManualKey", "");
            String homeKey = sp.getString(
                    prefix + "Key", "");
            if (manualKey == null
                    || manualKey.isEmpty()
                    || !manualKey.equals(homeKey)) {
                return set;
            }
            String main = sp.getString(
                    prefix + "WifiBssid", "");
            if (main != null
                    && !main.trim().isEmpty()) {
                set.add(main.trim().toLowerCase(
                        Locale.US));
            }
            String extra = sp.getString(
                    prefix + "WifiBssidSet", "");
            if (extra != null) {
                for (String s : extra.split(",")) {
                    s = s.trim().toLowerCase(
                            Locale.US);
                    if (!s.isEmpty()) {
                        set.add(s);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return set;
    }

    /** v1146: 判定中心 = 地点身份点
     * （<prefix>Key）+ 自校准偏移
     * （<prefix>AnchorOff，"dLat,dLon"）；没
     * 存点返回 null。手动点是身份基准，偏移
     * 只动判定中心、总量 ≤50m。 */
    private static double[] placeCenter(
            android.content.SharedPreferences sp,
            String prefix) {
        double[] base = parsePlaceKey(
                sp.getString(prefix + "Key", ""));
        if (base == null) {
            return null;
        }
        double[] off = parsePlaceKey(
                sp.getString(prefix + "AnchorOff",
                        ""));
        if (off == null) {
            return base;
        }
        return new double[]{base[0] + off[0],
                base[1] + off[1]};
    }

    /** v1146: 读系统 WiFi 扫描缓存里的 BSSID
     * 集合（getScanResults 只读系统最近一次扫
     * 描结果）。结果全过期（最新一条 >30 分
     * 钟）或读不到时回空集 = 该路没数据。
     * v1166 必查补修：原先全链不自起扫描——
     * 设备闲置时系统扫描缓存一过 30 分钟新
     * 鲜门，扫描组恒空（WiFi 组长期投不出
     * scan 的原因之一）。改为：读到空/过期
     * 时节流自起一次扫描（每进程 ≥5 分钟一
     * 次、系统另有全局节流，滥发自动被吞），
     * 本次仍回空、下一次判定吃新缓存；投票
     * 口径不变。 */
    private static volatile long scanKickAt =
            0L;

    private static void kickWifiScan(
            android.net.wifi.WifiManager wm) {
        long now = System.currentTimeMillis();
        if (now - scanKickAt < 5L * 60000L) {
            return;
        }
        scanKickAt = now;
        try {
            wm.startScan();
        } catch (Throwable ignored) {
        }
    }

    private static java.util.Set<String>
            wifiScanBssids(Context ac) {
        java.util.Set<String> out =
                new java.util.HashSet<>();
        try {
            android.net.wifi.WifiManager wm =
                    (android.net.wifi.WifiManager) ac
                            .getApplicationContext()
                            .getSystemService(
                                    Context.WIFI_SERVICE);
            if (wm == null) {
                return out;
            }
            java.util.List<android.net.wifi
                    .ScanResult> rs =
                    wm.getScanResults();
            if (rs == null || rs.isEmpty()) {
                kickWifiScan(wm);
                return out;
            }
            long nowUs = android.os.SystemClock
                    .elapsedRealtime() * 1000L;
            long newest = 0;
            for (android.net.wifi.ScanResult r
                    : rs) {
                if (r != null && r.timestamp
                        > newest) {
                    newest = r.timestamp;
                }
            }
            if (newest == 0 || nowUs - newest
                    > 30L * 60000L * 1000L) {
                kickWifiScan(wm);
                return out;
            }
            return collectScanSet(rs);
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** v1180: 扫描结果集解析（wifiScanBssids 与
     *  实时取证共用一份，口径一字不差：小写、去
     *  空、去打码占位 BSSID）。 */
    private static java.util.Set<String>
            collectScanSet(
                    java.util.List<android.net.wifi
                            .ScanResult> rs) {
        java.util.Set<String> out =
                new java.util.HashSet<>();
        if (rs == null) {
            return out;
        }
        for (android.net.wifi.ScanResult r : rs) {
            if (r == null || r.BSSID == null) {
                continue;
            }
            String b = r.BSSID.trim()
                    .toLowerCase(Locale.US);
            if (!b.isEmpty()
                    && !b.equals(
                            "02:00:00:00:00:00")) {
                out.add(b);
            }
        }
        return out;
    }

    /** v1146: 计数表存取（"k=v,k=v" 串，WiFi
     * 扫描指纹 / 蓝牙指纹共用）。 */
    private static java.util.Map<String, Integer>
            parseCountMap(String s) {
        java.util.Map<String, Integer> map =
                new java.util.HashMap<>();
        if (s == null || s.isEmpty()) {
            return map;
        }
        for (String e : s.split(",")) {
            int eq = e.lastIndexOf('=');
            if (eq <= 0) {
                continue;
            }
            try {
                map.put(e.substring(0, eq).trim(),
                        Integer.parseInt(
                                e.substring(eq + 1)
                                        .trim()));
            } catch (Throwable ignored) {
            }
        }
        return map;
    }

    private static String joinCountMap(
            java.util.Map<String, Integer> map) {
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, Integer> e
                : map.entrySet()) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(e.getKey()).append('=')
                    .append(e.getValue());
        }
        return sb.toString();
    }

    /** v1146: WiFi 扫描指纹命中判定——返回命
     * 中数（≥0）表示指纹可用且达多数派；回
     * -1 表示已有转正指纹但没命中/未达多数
     * 派；回 -2 表示尚无转正指纹可比（调用方
     * 应弃权）。指纹 = 确信在家样本里出现
     * ≥3 次的 AP；多数派 = 命中 ≥3 且 ≥ 典
     * 型命中数的一半（典型值由学习样本滚动
     * 累计）。 */
    private static int wifiFpHits(
            Context ac,
            android.content.SharedPreferences sp,
            String prefix,
            java.util.Set<String> scan) {
        int learned = wifiFpHitsLearned(sp, prefix,
                scan);
        // v1165: 手动登记基线优先——登记过的
        // AP 整套算「有指纹可比」：基线命中达
        // 门槛（min(2, 基线条数)，至少 1）即
        // 按命中数回 Y 口径，压过学习侧的未
        // 命中；基线未命中时，学习侧无可比
        // （-2）改记 -1（已登记 = 可比、没对
        // 上 = 反对），其余沿学习侧结论。
        // v1169: 手动基线改走文件直读
        // （placeManSet 的 Context 重载）。
        java.util.Set<String> man = placeManSet(ac,
                sp, prefix, "ManWifiFp");
        if (man.isEmpty()) {
            return learned;
        }
        int mHits = 0;
        for (String b : scan) {
            if (man.contains(b)) {
                mHits++;
            }
        }
        int mNeed = Math.min(2, man.size());
        if (mHits >= 1 && mHits >= mNeed) {
            return mHits;
        }
        return learned == -2 ? -1 : learned;
    }

    /** v1164 的学习侧原判（v1165 拆出，语义
     * 一字未动）：命中数（≥0）/ 已转正未命中
     * -1 / 无转正可比 -2。 */
    private static int wifiFpHitsLearned(
            android.content.SharedPreferences sp,
            String prefix,
            java.util.Set<String> scan) {
        java.util.Map<String, Integer> fp =
                parseCountMap(sp.getString(
                        prefix + "WifiFp", ""));
        boolean hasPromoted = false;
        for (Integer n : fp.values()) {
            if (n != null && n >= 3) {
                hasPromoted = true;
                break;
            }
        }
        if (!hasPromoted) {
            return -2;
        }
        int hits = 0;
        for (String b : scan) {
            Integer n = fp.get(b);
            if (n != null && n >= 3) {
                hits++;
            }
        }
        if (hits < 3) {
            return -1;
        }
        int samples = sp.getInt(
                prefix + "WifiFpSamples", 0);
        int total = sp.getInt(
                prefix + "WifiFpHits", 0);
        if (samples >= 3 && total > 0) {
            double typical = (double) total
                    / samples;
            if (hits * 2 < typical) {
                return -1;
            }
        }
        return hits;
    }

    /** v1146: 当前基站 ID 集合（服务小区 + 邻
     * 区，getAllCellInfo 读系统当前值）。60 秒
     * 内存缓存防判定高频调用反复读。ID 形如
     * L<ci>:<tac> / N<nci>:<tac> / W/G/C…；
     * 未知 ID 的小区跳过。 */
    private static volatile long cellCacheAt = 0L;
    private static volatile java.util.Set<String>
            cellCache = null;

    private static java.util.Set<String>
            currentCellIds(Context ac) {
        long now = System.currentTimeMillis();
        if (cellCache != null
                && now - cellCacheAt < 60000L) {
            return cellCache;
        }
        java.util.Set<String> out = readCellIds(ac);
        // v1183: 空集不入缓存——直读被系统限
        // 频返 0 时，旧口径把空集也缓存 60
        // 秒，一次限频放大成一分钟的基站缺
        // 席（_81 实证）；空集只回本次、下次
        // 现读再试。
        if (out != null && !out.isEmpty()) {
            cellCache = out;
            cellCacheAt = now;
        }
        return out;
    }

    /** v1180: 绕缓存直读并顺手刷新缓存（实时
     *  取证的基站兜底路：requestCellInfoUpdate
     *  回调没落地时用）。
     *  v1183: 直读返空集时不刷缓存（同
     *  currentCellIds 的空集不入缓存口径）：
     *  限频返 0 不许把缓存里上一份真名单冲
     *  成空集。 */
    private static java.util.Set<String>
            currentCellIdsDirect(Context ac) {
        java.util.Set<String> out = readCellIds(ac);
        if (out != null && !out.isEmpty()) {
            cellCache = out;
            cellCacheAt = System.currentTimeMillis();
        }
        return out;
    }

    private static java.util.Set<String>
            readCellIds(Context ac) {
        java.util.Set<String> out =
                new java.util.HashSet<>();
        try {
            if (ac.checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_FINE_LOCATION)
                    == android.content.pm
                            .PackageManager
                            .PERMISSION_GRANTED) {
                android.telephony.TelephonyManager
                        tm = (android.telephony
                                .TelephonyManager) ac
                                .getSystemService(
                                        Context
                                        .TELEPHONY_SERVICE);
                if (tm != null) {
                    java.util.List<android.telephony
                            .CellInfo> infos =
                            tm.getAllCellInfo();
                    if (infos != null) {
                        for (android.telephony
                                .CellInfo ci : infos) {
                            String id = cellIdOf(ci);
                            if (id != null) {
                                out.add(id);
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static String cellIdOf(
            android.telephony.CellInfo ci) {
        try {
            if (ci instanceof android.telephony
                    .CellInfoLte) {
                android.telephony.CellIdentityLte id =
                        ((android.telephony
                                .CellInfoLte) ci)
                                .getCellIdentity();
                int c = id.getCi();
                if (c <= 0 || c == Integer.MAX_VALUE) {
                    return null;
                }
                return "L" + c + ":" + id.getTac();
            }
            if (ci instanceof android.telephony
                    .CellInfoNr) {
                android.telephony.CellIdentityNr id =
                        (android.telephony
                                .CellIdentityNr)
                        ((android.telephony
                                .CellInfoNr) ci)
                                .getCellIdentity();
                long n = id.getNci();
                if (n <= 0 || n == Long.MAX_VALUE) {
                    return null;
                }
                return "N" + n + ":" + id.getTac();
            }
            if (ci instanceof android.telephony
                    .CellInfoWcdma) {
                android.telephony.CellIdentityWcdma
                        id = ((android.telephony
                                .CellInfoWcdma) ci)
                                .getCellIdentity();
                int c = id.getCid();
                if (c <= 0 || c == Integer.MAX_VALUE) {
                    return null;
                }
                return "W" + c + ":" + id.getLac();
            }
            if (ci instanceof android.telephony
                    .CellInfoGsm) {
                android.telephony.CellIdentityGsm id =
                        ((android.telephony
                                .CellInfoGsm) ci)
                                .getCellIdentity();
                int c = id.getCid();
                if (c <= 0 || c == Integer.MAX_VALUE) {
                    return null;
                }
                return "G" + c + ":" + id.getLac();
            }
            if (ci instanceof android.telephony
                    .CellInfoCdma) {
                android.telephony.CellIdentityCdma id =
                        ((android.telephony
                                .CellInfoCdma) ci)
                                .getCellIdentity();
                int c = id.getBasestationId();
                if (c <= 0 || c == Integer.MAX_VALUE) {
                    return null;
                }
                return "C" + c + ":"
                        + id.getNetworkId();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** v1146: 地点基站指纹采样账解析：
     * <prefix>CellDays = "id=yyyyMMdd,…;…"，
     * 每 ID 记它被确信在样本看到的日期集。 */
    private static java.util.Map<String,
            java.util.Set<String>> placeCellDays(
                    android.content.SharedPreferences
                            sp,
                    String prefix) {
        java.util.Map<String, java.util.Set<String>>
                map = new java.util.HashMap<>();
        String s = sp.getString(
                prefix + "CellDays", "");
        if (s == null || s.isEmpty()) {
            return map;
        }
        for (String e : s.split(";")) {
            int eq = e.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            java.util.Set<String> days =
                    new java.util.TreeSet<>();
            for (String d : e.substring(eq + 1)
                    .split(",")) {
                d = d.trim();
                if (!d.isEmpty()) {
                    days.add(d);
                }
            }
            if (!days.isEmpty()) {
                map.put(e.substring(0, eq).trim(),
                        days);
            }
        }
        return map;
    }

    /** v1146: 转正的地点基站指纹（采样日
     * ≥3）。 */
    private static java.util.Set<String>
            placeCellFingerprint(
                    android.content.SharedPreferences
                            sp,
                    String prefix) {
        java.util.Set<String> out =
                new java.util.HashSet<>();
        for (java.util.Map.Entry<String,
                java.util.Set<String>> e
                : placeCellDays(sp, prefix)
                        .entrySet()) {
            if (e.getValue().size() >= 3) {
                out.add(e.getKey());
            }
        }
        return out;
    }

    /** v1165: 手动登记基线集合（<prefix><key>
     * 键，逗号串）——wei 定：基站/WiFi 扫描/
     * 蓝牙指纹先由用户手动归属一遍，登记即
     * 转正。基线键与全部学习键（CellDays/
     * WifiFp/BtFp/WifiBssidSet）物理隔离：
     * 自动学习与纠正路径只写学习键，永远碰
     * 不到基线；基线只被两件事改写——用户
     * 在登记动作里重登（整体刷新），或用户
     * 手动重设该地点身份点（MorningReceiver
     * 的 identity reset 与学习证据同清）。
     * v1170: 基线键已迁出 flymebobo_places、
     * 独立成册 flymebobo_manreg（旧册整表
     * 回写冲键实证见 ManRegFile 头注）；
     * 本方法的读写都以新册为准。 */
    private static java.util.Set<String>
            placeManSet(
                    android.content.SharedPreferences
                            sp,
                    String prefix, String key) {
        return placeManSet(null, sp, prefix,
                key);
    }

    /** v1169: 带 Context 的基线读——Man*
     * 键改走 ManRegFile 文件直读（读侧
     * prefs 内存快照恒旧，真机实证见
     * ManRegFile 头注）；直读失败（文件
     * 不存在/解析异常）才回落 sp，不劣
     * 于旧行为。
     * v1170: 登记账已迁册 flymebobo_
     * manreg——直读目标随迁（ManRegFile
     * 内部），回落链改走新册 prefs
     * （ManRegFile.prefs），不再回头读
     * 旧册快照；ac 为空时才沿旧 sp 回落。 */
    private static java.util.Set<String>
            placeManSet(
                    Context ac,
                    android.content.SharedPreferences
                            sp,
                    String prefix, String key) {
        java.util.Set<String> out =
                new java.util.HashSet<>();
        try {
            String s = null;
            ManRegFile.Reg reg = ac == null
                    ? null : ManRegFile.read(ac,
                            prefix);
            if (reg != null) {
                if ("ManCellFp".equals(key)) {
                    s = reg.cellFp;
                } else if ("ManWifiFp"
                        .equals(key)) {
                    s = reg.wifiFp;
                } else if ("ManBtFp"
                        .equals(key)) {
                    s = reg.btFp;
                } else if ("ManWifiBssid"
                        .equals(key)) {
                    s = reg.wifiBssid;
                }
            }
            if (s == null) {
                android.content.SharedPreferences
                        mp = ac == null ? null
                                : ManRegFile.prefs(
                                        ac);
                s = (mp != null ? mp : sp)
                        .getString(prefix + key,
                                "");
            }
            if (s != null) {
                for (String e : s.split(",")) {
                    e = e.trim();
                    if (!e.isEmpty()) {
                        out.add(e);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static String joinCsvSet(
            java.util.Set<String> set) {
        StringBuilder sb = new StringBuilder();
        for (String s : set) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(s);
        }
        return sb.toString();
    }

    /** v1165: 「登记当前环境」——采集此刻的
     * 基站 ID 集、WiFi 扫描可见 BSSID 集（并
     * 上当前连接的 BSSID）、蓝牙当前可见/已
     * 连接设备集（与判定同源的 btVisibleNow
     * 口径），整套写入该地点手动基线并记登
     * 记时刻。返回 {基站数, WiFi 数, 蓝牙数,
     * 是否连着 WiFi(0/1)}（采不到的组如实回
     * 0）；整体异常回 null。采集口径与
     * verdictEval 三组取数逐一同源，登记完
     * 判定立刻按基线比对。v1171: 返回加第
     * 4 元 conn 供设家/设工作二合一反馈与
     * 回执用（既有调用方只读前三元、不受
     * 影响）。
     * v1183: 两处改——① 基站采集改回调刷新
     * 优先（collectCellIdsCallbackFirst，
     * 回执打 cellvia）；② 空采不覆写旧基
     * 线：某组本次采到空集而旧基线非空时该
     * 组保留旧值（回执打 keep=、返回计数按
     * 登记后有效基线计）——修 _81 实证的
     * 「设家二合一顺手把蓝牙基线覆写成空、
     * 蓝牙组整晚 U2」。 */
    public static int[] registerPlaceEnv(
            Context ac, String prefix) {
        try {
            if (ac == null) {
                return null;
            }
            android.content.SharedPreferences sp =
                    placesPrefs(ac);
            if (sp == null) {
                return null;
            }
            // v1170: 登记账迁册——写入改落
            // 独立新册 flymebobo_manreg
            // （ManRegFile.prefs）；sp 只余
            // btVisibleNow 读学习侧蓝牙指纹
            // 一用，Man* 键不再写进 places
            // （旧册整表回写冲键实证见
            // ManRegFile 头注）。
            android.content.SharedPreferences msp =
                    ManRegFile.prefs(ac);
            if (msp == null) {
                return null;
            }
            // v1183: 基站采集改回调刷新优先（与
            // 取证共用 collectCellIdsCallback-
            // First，登记在后台线程、有界等
            // 1.8 秒）——旧口径 currentCellIds
            // 直读在限频时返 0，wei 21:54 连登
            // 四次 cells=0 的实证即此。
            String[] cellVia = new String[]{""};
            java.util.Set<String> cells =
                    collectCellIdsCallbackFirst(ac,
                            System.currentTimeMillis()
                                    + 1800L,
                            cellVia);
            java.util.Set<String> wifi =
                    wifiScanBssids(ac);
            String cur = currentWifiBssid(ac);
            if (cur != null
                    && !cur.trim().isEmpty()) {
                wifi.add(cur.trim().toLowerCase(
                        Locale.US));
            }
            java.util.Set<String> bt =
                    btVisibleNow(ac, sp, prefix);
            // v1183: 空采不覆写旧基线（蓝牙 U2
            // 的根治点）——_81 实证：21:55:25
            // 设家二合一登记时蓝牙可见集恰为
            // 空（BLE 缓存刚过期、无已连接设
            // 备），旧口径把 ManBtFp 整表覆写
            // 成空串，此后整晚蓝牙组无基线可
            // 比、恒 U2（基站/WiFi 同理有覆写
            // 风险）。改：某组本次采到空集而旧
            // 基线非空时，该组保留旧基线不写
            // 空；身份重设的清基线在设家内先于
            // 登记完成、到这里旧基线已空，不会
            // 被本条复活。ManWifiBssid 不在此
            // 列（v1166 定：没连着就写空、铁证
            // 必须反映登记当刻的连接态）。
            java.util.Set<String> oldCells =
                    placeManSet(ac, sp, prefix,
                            "ManCellFp");
            java.util.Set<String> oldWifi =
                    placeManSet(ac, sp, prefix,
                            "ManWifiFp");
            java.util.Set<String> oldBt =
                    placeManSet(ac, sp, prefix,
                            "ManBtFp");
            boolean keepCell = cells.isEmpty()
                    && !oldCells.isEmpty();
            boolean keepWifi = wifi.isEmpty()
                    && !oldWifi.isEmpty();
            boolean keepBt = bt.isEmpty()
                    && !oldBt.isEmpty();
            java.util.Set<String> effCells =
                    keepCell ? oldCells : cells;
            java.util.Set<String> effWifi =
                    keepWifi ? oldWifi : wifi;
            java.util.Set<String> effBt =
                    keepBt ? oldBt : bt;
            String keepDesc = (keepCell
                    ? "cell" : "")
                    + (keepWifi ? " wifi" : "")
                    + (keepBt ? " bt" : "");
            // v1166: 登记时连着的 BSSID 单独落
            // ManWifiBssid（重登整体刷新：没连
            // 着就写空、不留旧值）——判定铁证
            // 集 placeBssidSet 会把它收进去，
            // 登记完连着这台 AP 即可触发铁证；
            // ManWifiFp 仍是扫描∪连接的整套环
            // 境基线，两者分工不混。
            long regAtMs =
                    System.currentTimeMillis();
            boolean committed = msp.edit()
                    .putString(prefix + "ManCellFp",
                            joinCsvSet(effCells))
                    .putString(prefix + "ManWifiFp",
                            joinCsvSet(effWifi))
                    .putString(prefix + "ManBtFp",
                            joinCsvSet(effBt))
                    .putString(prefix
                                    + "ManWifiBssid",
                            cur == null ? "" : cur
                                    .trim()
                                    .toLowerCase(
                                            Locale.US))
                    .putLong(prefix + "ManRegAt",
                            regAtMs)
                    // v1170: 同写迁移标记——
                    // 新册已被本写者接管，旧
                    // 册残留永不再被迁移抄回。
                    .putBoolean(
                            ManRegFile.MIGRATED_KEY,
                            true)
                    .commit();
            // v1170: 写后自验——commit 后立
            // 即绕缓存直读新册盘面校验
            // ManRegAt 在册且为本次值，在/
            // 不在都打回执，不许哑写。
            ManRegFile.Reg chk =
                    ManRegFile.readFresh(ac,
                            prefix);
            long chkAt = chk == null ? 0
                    : chk.regAt;
            boolean persistOk = committed
                    && chkAt == regAtMs;
            log("ManReg persist "
                    + (persistOk ? "ok" : "lost")
                    + " place=" + prefix
                    + " regAt=" + chkAt
                    + " pid=" + ManRegFile.myPid()
                    + " proc="
                    + ManRegFile.procName());
            // v1169: 回执加 pid/进程名，与
            // ManReg display 行对账两侧是否
            // 同进程（快照隔离终验）。
            // v1183: 计数打登记后基线的有效值
            // （空采保留组按旧基线计），并打明
            // 基站走的路与保留了哪几组。
            log("Place manual-reg place=" + prefix
                    + " cells=" + effCells.size()
                    + " wifi=" + effWifi.size()
                    + " bt=" + effBt.size()
                    + " conn=" + (cur == null
                            ? 0 : 1)
                    + " cellvia=" + cellVia[0]
                    + " keep=" + (keepDesc.isEmpty()
                            ? "none"
                            : keepDesc.trim())
                    + " pid=" + ManRegFile.myPid()
                    + " proc="
                    + ManRegFile.procName());
            return new int[]{effCells.size(),
                    effWifi.size(), effBt.size(),
                    cur == null ? 0 : 1};
        } catch (Throwable t) {
            return null;
        }
    }

    private static void savePlaceCellDays(
            android.content.SharedPreferences sp,
            String prefix,
            java.util.Map<String,
                    java.util.Set<String>> map,
            String today) {
        // 清理：最新采样日距今 >60 天的 ID 整条
        // 摘掉；总量上限 64（按最新日淘汰旧的）。
        java.text.SimpleDateFormat fmt =
                new java.text.SimpleDateFormat(
                        "yyyyMMdd", Locale.US);
        long todayMs;
        try {
            todayMs = fmt.parse(today).getTime();
        } catch (Throwable t) {
            todayMs = System.currentTimeMillis();
        }
        java.util.List<java.util.Map.Entry<String,
                java.util.Set<String>>> list =
                new java.util.ArrayList<>(
                        map.entrySet());
        java.util.Iterator<java.util.Map.Entry<
                String, java.util.Set<String>>> it =
                list.iterator();
        while (it.hasNext()) {
            java.util.Map.Entry<String,
                    java.util.Set<String>> e =
                    it.next();
            String last = "";
            for (String d : e.getValue()) {
                if (d.compareTo(last) > 0) {
                    last = d;
                }
            }
            try {
                if (todayMs - fmt.parse(last)
                        .getTime()
                        > 60L * 86400000L) {
                    it.remove();
                }
            } catch (Throwable ignored) {
            }
        }
        if (list.size() > 64) {
            list.sort((a, b) -> {
                String la = "", lb = "";
                for (String d : a.getValue()) {
                    if (d.compareTo(la) > 0) {
                        la = d;
                    }
                }
                for (String d : b.getValue()) {
                    if (d.compareTo(lb) > 0) {
                        lb = d;
                    }
                }
                return lb.compareTo(la);
            });
            list = list.subList(0, 64);
        }
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String,
                java.util.Set<String>> e : list) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(e.getKey()).append('=');
            boolean first = true;
            for (String d : e.getValue()) {
                if (!first) {
                    sb.append(',');
                }
                sb.append(d);
                first = false;
            }
        }
        sp.edit().putString(prefix + "CellDays",
                sb.toString()).commit();
    }

    /** v1146: 当前可见蓝牙集合 = 已连接设备
     * （GATT/A2DP/耳机三 profile 现查）+ BLE
     * 扫描缓存（<prefix>BtCache，≤30 分
     * 钟）。蓝牙关/无权限时回空集 = 该组没数
     * 据。 */
    private static java.util.Set<String>
            btVisibleNow(Context ac,
                    android.content.SharedPreferences
                            sp,
                    String prefix) {
        java.util.Set<String> out =
                btConnectedSet(ac);
        out.addAll(btCacheSet(sp, prefix));
        return out;
    }

    /** v1180: 已连接蓝牙设备集（GATT/A2DP/耳机
     *  三 profile 现查；btVisibleNow 与实时取证
     *  共用一份）。蓝牙关/无权限时回空集。 */
    private static java.util.Set<String>
            btConnectedSet(Context ac) {
        java.util.Set<String> out =
                new java.util.HashSet<>();
        try {
            android.bluetooth.BluetoothManager bm =
                    (android.bluetooth
                            .BluetoothManager) ac
                            .getSystemService(
                                    Context
                                    .BLUETOOTH_SERVICE);
            if (bm != null
                    && bm.getAdapter() != null
                    && bm.getAdapter().isEnabled()) {
                int[] profiles = {
                        android.bluetooth
                                .BluetoothProfile.GATT,
                        android.bluetooth
                                .BluetoothProfile.A2DP,
                        android.bluetooth
                                .BluetoothProfile
                                .HEADSET};
                for (int p : profiles) {
                    try {
                        java.util.List<android
                                .bluetooth
                                .BluetoothDevice> devs =
                                bm.getConnectedDevices(
                                        p);
                        if (devs != null) {
                            for (android.bluetooth
                                    .BluetoothDevice d
                                    : devs) {
                                if (d != null
                                        && d.getAddress()
                                                != null) {
                                    out.add(d
                                            .getAddress()
                                            .toUpperCase(
                                                    Locale.US));
                                }
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** v1180: BLE 扫描缓存集（<prefix>BtCache，
     *  ≤30 分钟；btVisibleNow 与实时取证共用）。 */
    private static java.util.Set<String>
            btCacheSet(
                    android.content.SharedPreferences
                            sp,
                    String prefix) {
        java.util.Set<String> out =
                new java.util.HashSet<>();
        try {
            long at = sp.getLong(
                    prefix + "BtCacheAt", 0);
            if (System.currentTimeMillis() - at
                    <= 30L * 60000L) {
                String cache = sp.getString(
                        prefix + "BtCache", "");
                if (cache != null) {
                    for (String s : cache
                            .split(",")) {
                        s = s.trim();
                        if (!s.isEmpty()) {
                            out.add(s);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static volatile boolean btScanRunning;

    /** v1146: 搭学习节拍的一轮 6 秒 BLE 扫
     * 描（不自起高频：调用方已过 10 分钟节流
     * 且缓存过期才调）。结果并入 <prefix>BtCache
     * 供各进程的蓝牙组投票读。无 BLUETOOTH_
     * SCAN 权限/蓝牙关时静默不扫。 */
    private static void kickBleScan(
            final Context ac,
            final String prefix) {
        if (btScanRunning) {
            return;
        }
        try {
            android.bluetooth.BluetoothAdapter ad =
                    android.bluetooth.BluetoothAdapter
                            .getDefaultAdapter();
            if (ad == null || !ad.isEnabled()) {
                return;
            }
            final android.bluetooth.le
                    .BluetoothLeScanner sc =
                    ad.getBluetoothLeScanner();
            if (sc == null) {
                return;
            }
            btScanRunning = true;
            final java.util.Set<String> found =
                    new java.util.HashSet<>();
            final android.bluetooth.le.ScanCallback
                    cb = new android.bluetooth.le
                            .ScanCallback() {
                        @Override
                        public void onScanResult(
                                int callbackType,
                                android.bluetooth.le
                                        .ScanResult r) {
                            try {
                                if (r != null
                                        && r.getDevice()
                                                != null
                                        && r.getDevice()
                                                .getAddress()
                                                != null) {
                                    found.add(r
                                            .getDevice()
                                            .getAddress()
                                            .toUpperCase(
                                                    Locale.US));
                                }
                            } catch (Throwable
                                    ignored) {
                            }
                        }
                    };
            sc.startScan(cb);
            new android.os.Handler(
                    android.os.Looper
                            .getMainLooper())
                    .postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                sc.stopScan(cb);
                            } catch (Throwable
                                    ignored) {
                            }
                            btScanRunning = false;
                            try {
                                android.content
                                        .SharedPreferences
                                        sp = placesPrefs(
                                                ac);
                                if (sp != null
                                        && !found
                                                .isEmpty()) {
                                    java.util.Set<
                                            String>
                                            merged =
                                            new java.util
                                                    .HashSet<>(
                                                            found);
                                    String old = sp
                                            .getString(
                                                    prefix
                                                            + "BtCache",
                                                    "");
                                    if (old != null) {
                                        for (String s
                                                : old.split(
                                                        ",")) {
                                            s = s.trim();
                                            if (!s
                                                    .isEmpty()) {
                                                merged.add(
                                                        s);
                                            }
                                        }
                                    }
                                    StringBuilder sb =
                                            new StringBuilder();
                                    for (String s
                                            : merged) {
                                        if (sb.length()
                                                > 0) {
                                            sb.append(
                                                    ',');
                                        }
                                        sb.append(s);
                                    }
                                    sp.edit()
                                            .putString(
                                                    prefix
                                                            + "BtCache",
                                                    sb.toString())
                                            .putLong(
                                                    prefix
                                                            + "BtCacheAt",
                                                    System
                                                            .currentTimeMillis())
                                            .commit();
                                }
                            } catch (Throwable
                                    ignored) {
                            }
                        }
                    }, 6000L);
        } catch (Throwable t) {
            btScanRunning = false;
        }
    }

    /** v1146: 气压家带状态：true = 当刻气压
     * （≤30 分钟缓存）落在学到的家带内；
     * false = 有读数但在带外；null = 无传感
     * 器/无样本/无新鲜读数（机制不存在）。基
     * 线 <prefix>BaroStats = "mean,m2,count"
     * （Welford 滚动），样本 ≥5 才成带，带宽
     * ±max(1.2hPa, 2σ)，随天气自漂移靠新样
     * 本持续滚动更新。 */
    private static Boolean baroBandState(
            android.content.SharedPreferences sp,
            String prefix) {
        try {
            String s = sp.getString(
                    prefix + "BaroStats", "");
            if (s == null || s.isEmpty()) {
                return null;
            }
            String[] p = s.split(",");
            if (p.length != 3) {
                return null;
            }
            double mean = Double.parseDouble(p[0]);
            double m2 = Double.parseDouble(p[1]);
            int n = Integer.parseInt(p[2]);
            if (n < 5) {
                return null;
            }
            float val = sp.getFloat(
                    prefix + "BaroNow", -1f);
            long at = sp.getLong(
                    prefix + "BaroAt", 0);
            if (val < 0 || System
                    .currentTimeMillis() - at
                    > 30L * 60000L) {
                return null;
            }
            double sd = Math.sqrt(Math.max(m2, 0)
                    / n);
            double half = Math.max(1.2, 2 * sd);
            return Math.abs(val - mean) <= half;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean baroInBand(
            Context ac,
            android.content.SharedPreferences sp,
            String prefix) {
        kickBaroRead(ac, sp, prefix);
        Boolean b = baroBandState(sp, prefix);
        return b != null && b;
    }

    private static volatile boolean baroReading;

    /** v1146: 气压一次性异步读（搭节拍调，
     * 不阻塞判定）：注册监听拿第一读即注销，
     * 结果落 <prefix>BaroNow/<prefix>BaroAt。缓存新
     * 鲜（≤10 分钟）时不重复读；无压力传感
     * 器时静默无-op。 */
    private static void kickBaroRead(Context ac,
            android.content.SharedPreferences sp,
            final String prefix) {
        try {
            if (baroReading) {
                return;
            }
            long at = sp.getLong(
                    prefix + "BaroAt", 0);
            if (System.currentTimeMillis() - at
                    < 10L * 60000L) {
                return;
            }
            final android.hardware.SensorManager sm =
                    (android.hardware.SensorManager)
                            ac.getSystemService(
                                    Context
                                            .SENSOR_SERVICE);
            if (sm == null) {
                return;
            }
            final android.hardware.Sensor sensor =
                    sm.getDefaultSensor(
                            android.hardware.Sensor
                                    .TYPE_PRESSURE);
            if (sensor == null) {
                return;
            }
            baroReading = true;
            final android.content.Context app =
                    ac.getApplicationContext() != null
                            ? ac.getApplicationContext()
                            : ac;
            android.hardware.SensorEventListener l =
                    new android.hardware
                            .SensorEventListener() {
                        @Override
                        public void onSensorChanged(
                                android.hardware
                                        .SensorEvent e) {
                            try {
                                sm.unregisterListener(
                                        this);
                            } catch (Throwable
                                    ignored) {
                            }
                            baroReading = false;
                            try {
                                android.content
                                        .SharedPreferences
                                        p2 = placesPrefs(
                                                app);
                                if (p2 != null
                                        && e.values
                                                != null
                                        && e.values
                                                .length
                                                > 0) {
                                    p2.edit()
                                            .putFloat(
                                                    prefix
                                                            + "BaroNow",
                                                    e.values[0])
                                            .putLong(
                                                    prefix
                                                            + "BaroAt",
                                                    System
                                                            .currentTimeMillis())
                                            .commit();
                                }
                            } catch (Throwable
                                    ignored) {
                            }
                        }

                        @Override
                        public void onAccuracyChanged(
                                android.hardware
                                        .Sensor s,
                                int accuracy) {
                        }
                    };
            sm.registerListener(l, sensor,
                    android.hardware.SensorManager
                            .SENSOR_DELAY_NORMAL,
                    new android.os.Handler(
                            android.os.Looper
                                    .getMainLooper()));
            // 兜底注销：3 秒没读数就撤，别把监听
            // 挂死。
            final android.hardware
                    .SensorEventListener fl = l;
            new android.os.Handler(
                    android.os.Looper
                            .getMainLooper())
                    .postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (baroReading) {
                                try {
                                    sm.unregisterListener(
                                            fl);
                                } catch (Throwable
                                        ignored) {
                                }
                                baroReading = false;
                            }
                        }
                    }, 3000L);
        } catch (Throwable t) {
            baroReading = false;
        }
    }

    /** v1146: 学习侧写（确信在家时调，调用
     * 方已过节流）：双频 BSSID 候选、WiFi 扫
     * 描指纹计数、基站指纹采样、蓝牙指纹计
     * 数、气压基线滚动、家中心自校准。每样
     * 学习动作各打一行回执（转正/入集合/校
     * 准才打，日常计数不打防刷屏）。 */
    private static void learnPlaceEvidence(
            Context ac,
            android.content.SharedPreferences sp,
            String prefix,
            String curBssid,
            java.util.Set<String> bssids,
            java.util.Set<String> scan,
            java.util.Set<String> cells,
            java.util.Set<String> btVis,
            android.location.Location fix,
            boolean wifiIron, boolean gpsY) {
        try {
            long now = System.currentTimeMillis();
            // 双频 BSSID：确信在家时连到的陌生
            // BSSID 连续 2 次出现（学习节拍计
            // 次）后加入家集合。
            if (curBssid != null
                    && !bssids.contains(curBssid)) {
                String cand = sp.getString(
                        prefix + "BssidCand", "");
                int cnt = sp.getInt(
                        prefix + "BssidCandCount", 0);
                if (curBssid.equals(cand)) {
                    cnt++;
                } else {
                    cand = curBssid;
                    cnt = 1;
                }
                if (cnt >= 2) {
                    java.util.Set<String> extra =
                            new java.util.HashSet<>();
                    String old = sp.getString(
                            prefix + "WifiBssidSet", "");
                    if (old != null) {
                        for (String s : old
                                .split(",")) {
                            s = s.trim();
                            if (!s.isEmpty()) {
                                extra.add(s);
                            }
                        }
                    }
                    extra.add(curBssid);
                    StringBuilder sb =
                            new StringBuilder();
                    for (String s : extra) {
                        if (sb.length() > 0) {
                            sb.append(',');
                        }
                        sb.append(s);
                    }
                    sp.edit().putString(
                                    prefix + "WifiBssidSet",
                                    sb.toString())
                            .remove(prefix + "BssidCand")
                            .putInt(
                                    prefix + "BssidCandCount",
                                    0)
                            .commit();
                    log("Place bssid added place=" + prefix + " .."
                            + (curBssid.length() >= 5
                                    ? curBssid.substring(
                                            curBssid
                                                    .length()
                                                    - 5)
                                    : curBssid));
                } else {
                    sp.edit().putString(
                                    prefix + "BssidCand",
                                    cand)
                            .putInt(
                                    prefix + "BssidCandCount",
                                    cnt)
                            .commit();
                }
            }
            // WiFi 扫描指纹计数 + 典型命中数。
            if (!scan.isEmpty()) {
                java.util.Map<String, Integer> fp =
                        parseCountMap(sp.getString(
                                prefix + "WifiFp", ""));
                int hitsBefore = 0;
                for (String b : scan) {
                    Integer n = fp.get(b);
                    if (n != null && n >= 3) {
                        hitsBefore++;
                    }
                }
                for (String b : scan) {
                    Integer n = fp.get(b);
                    fp.put(b, n == null
                            ? 1 : n + 1);
                }
                // 计数表防膨胀：只留 ≥2 次的 +
                // 本轮见到的，上限 128 条。
                java.util.Iterator<java.util
                        .Map.Entry<String, Integer>>
                        it = fp.entrySet()
                                .iterator();
                while (it.hasNext()) {
                    java.util.Map.Entry<String,
                            Integer> e = it.next();
                    if (e.getValue() < 2
                            && !scan.contains(
                                    e.getKey())) {
                        it.remove();
                    }
                }
                if (fp.size() > 128) {
                    java.util.List<java.util
                            .Map.Entry<String,
                                    Integer>> l =
                            new java.util.ArrayList<>(
                                    fp.entrySet());
                    l.sort((a, b) -> b.getValue()
                            - a.getValue());
                    fp.clear();
                    for (int i = 0; i < 128; i++) {
                        fp.put(l.get(i).getKey(),
                                l.get(i).getValue());
                    }
                }
                sp.edit().putString(prefix + "WifiFp",
                                joinCountMap(fp))
                        .putInt(prefix + "WifiFpSamples",
                                sp.getInt(
                                        prefix + "WifiFpSamples",
                                        0) + 1)
                        .putInt(prefix + "WifiFpHits",
                                sp.getInt(
                                        prefix + "WifiFpHits",
                                        0)
                                        + hitsBefore)
                        .commit();
            }
            // 基站指纹采样（按日沉淀）。
            if (!cells.isEmpty()) {
                String today = new java.text
                        .SimpleDateFormat("yyyyMMdd",
                                Locale.US)
                        .format(new java.util.Date(
                                now));
                java.util.Map<String,
                        java.util.Set<String>> map =
                        placeCellDays(sp, prefix);
                boolean firstEver = map.isEmpty();
                java.util.List<String> promoted =
                        new java.util.ArrayList<>();
                for (String id : cells) {
                    java.util.Set<String> days =
                            map.get(id);
                    if (days == null) {
                        days = new java.util
                                .TreeSet<>();
                        map.put(id, days);
                    }
                    if (days.add(today)
                            && days.size() == 3) {
                        promoted.add(id);
                    }
                }
                savePlaceCellDays(sp, prefix, map, today);
                for (String id : promoted) {
                    log("Place cellfp learned place=" + prefix
                            + " promoted " + id
                            + " days=3");
                }
                if (firstEver) {
                    log("Place cellfp learned place=" + prefix
                            + " first-sample cells="
                            + cells.size());
                }
            }
            // 蓝牙指纹计数 + 搭节拍补扫。
            if (!btVis.isEmpty()) {
                java.util.Map<String, Integer> fp =
                        parseCountMap(sp.getString(
                                prefix + "BtFp", ""));
                for (String a : btVis) {
                    Integer n = fp.get(a);
                    fp.put(a, n == null
                            ? 1 : n + 1);
                }
                if (fp.size() > 128) {
                    java.util.List<java.util
                            .Map.Entry<String,
                                    Integer>> l =
                            new java.util.ArrayList<>(
                                    fp.entrySet());
                    l.sort((a, b) -> b.getValue()
                            - a.getValue());
                    fp.clear();
                    for (int i = 0; i < 128; i++) {
                        fp.put(l.get(i).getKey(),
                                l.get(i).getValue());
                    }
                }
                sp.edit().putString(prefix + "BtFp",
                        joinCountMap(fp)).commit();
            }
            if (now - sp.getLong(prefix + "BtCacheAt", 0)
                    > HOME_LEARN_THROTTLE_MS) {
                kickBleScan(ac, prefix);
            }
            // 气压基线滚动（有新鲜读数才滚）。
            kickBaroRead(ac, sp, prefix);
            float bv = sp.getFloat(prefix + "BaroNow",
                    -1f);
            long bAt = sp.getLong(prefix + "BaroAt", 0);
            if (bv > 0 && now - bAt
                    <= 30L * 60000L) {
                String s = sp.getString(
                        prefix + "BaroStats", "");
                double mean = 0, m2 = 0;
                int n = 0;
                if (s != null && !s.isEmpty()) {
                    String[] p = s.split(",");
                    if (p.length == 3) {
                        try {
                            mean = Double
                                    .parseDouble(p[0]);
                            m2 = Double
                                    .parseDouble(p[1]);
                            n = Integer
                                    .parseInt(p[2]);
                        } catch (Throwable ignored) {
                            mean = 0;
                            m2 = 0;
                            n = 0;
                        }
                    }
                }
                n++;
                double delta = bv - mean;
                mean += delta / n;
                m2 += delta * (bv - mean);
                sp.edit().putString(prefix + "BaroStats",
                                mean + "," + m2 + ","
                                        + n)
                        .commit();
            }
            // 家中心自校准：WiFi 铁证 + 新鲜准点。
            if (wifiIron && fix != null
                    && fix.hasAccuracy()
                    && fix.getAccuracy() <= 30f
                    && now - fix.getTime()
                            <= 30L * 60000L) {
                calibrateAnchor(sp, prefix, fix);
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1146: 家中心自校准——把判定中心向高
     * 精度在家点小步加权（步长 = 距离的 20%、
     * 单步 ≤10m），总漂移离手动点 ≤50m；偏
     * 移落 <prefix>AnchorOff，手动点（身份基准）
     * 一字不动。噪声内（<5m）不挪。 */
    private static void calibrateAnchor(
            android.content.SharedPreferences sp,
            String prefix,
            android.location.Location fix) {
        try {
            double[] base = parsePlaceKey(
                    sp.getString(prefix + "Key",
                            ""));
            if (base == null) {
                return;
            }
            double[] off = parsePlaceKey(
                    sp.getString(
                            prefix + "AnchorOff",
                            ""));
            double cLat = base[0]
                    + (off == null ? 0 : off[0]);
            double cLon = base[1]
                    + (off == null ? 0 : off[1]);
            float[] dd = new float[1];
            android.location.Location
                    .distanceBetween(cLat, cLon,
                            fix.getLatitude(),
                            fix.getLongitude(), dd);
            double distM = dd[0];
            if (distM < 5.0) {
                return;
            }
            double step = Math.min(10.0,
                    distM * 0.2);
            double k = step / distM;
            double nLat = cLat
                    + (fix.getLatitude() - cLat) * k;
            double nLon = cLon
                    + (fix.getLongitude() - cLon) * k;
            float[] td = new float[1];
            android.location.Location
                    .distanceBetween(base[0],
                            base[1], nLat, nLon, td);
            if (td[0] > 50f) {
                double k2 = 50.0 / td[0];
                nLat = base[0]
                        + (nLat - base[0]) * k2;
                nLon = base[1]
                        + (nLon - base[1]) * k2;
                td[0] = 50f;
            }
            sp.edit().putString(
                            prefix + "AnchorOff",
                            (nLat - base[0]) + ","
                                    + (nLon - base[1]))
                    .commit();
            log("Place anchor calibrated place="
                    + prefix + " drift="
                    + (int) td[0] + "m");
        } catch (Throwable ignored) {
        }
    }

    /**
     * v1089: 破例此刻是否生效（自动路的判据）：
     * 到家开关开、且当刻判定在家。v1091 起手动
     * 选择不在本问法里——手动优先由
     * effectiveOutlet / headphoneGatePass 在问
     * 本函数之前先判。耳机门开关同样不在本问
     * 法里：片的可见性单点收在门键上（wei 硬约
     * 束），由建片处先判门、再问出口定显哪个图
     * 标；门关时本函数回什么片都不会出现。
     */
    public static boolean homeBypassEffective(
            Context ac) {
        // v1143: 判据换独立家规 voiceHomeSpeaker
        // （与耳机解绑：本问法从来不看耳机门，改
        // 名对齐——到家扬声器的生效 = 家规开 + 判
        // 定在家）。
        if (ac == null
                || !FeatureFlags.voiceHomeSpeaker) {
            return false;
        }
        return homeVerdict(ac)
                == HOME_VERDICT_HOME;
    }

    // ---- v1138: 到家提醒（边沿触发 + 防抖） ----
    // wei 点定：到家时语音播报一句「欢迎回家，播
    // 报已切到扬声器。」，告知出口已切扬声器。判
    // 定与播报到家破例同口径同数据源（homeVerdict：
    // v1146 起证据制三态）。状态落
    // flymebobo_places（homeRemindState：0 = 不在
    // 家/已武装、1 = 在家/边沿已消费），进程重启不
    // 重复报。触发只骑现有节拍：headphoneGatePass
    // 每次求值顺手查（播报漏斗的既有判定调用点）+
    // 位置采样经 ACTION_HOME_REMIND_CHECK 广播戳
    // 过来，不新起任何轮询。
    // 防抖（wei 追加）：重新武装只认「确认离家」
    // 证据——① 连上外地 WiFi（homeWifiVerdict=0）
    // 且新鲜定位离家 >300 米，即时成立；② 只有坐
    // 标路时，离家 >300 米须持续成立 10 分钟（两
    // 次求值跨时确认，homeRemindAwaySince 起算）。
    // WiFi 短暂断开/重连、判定短暂翻出又翻回一律
    // 不重报（翻回时打 skipped why=debounce）。两
    // 次提醒硬下限间隔 2 小时（homeRemindLast-
    // FiredAt），间隔内到家边沿只打 skipped
    // why=cooldown、边沿照常消费不补报。
    // v1172（wei 定）: 正名为到家提醒、按当前状
    // 态走、不搞特殊化——① 拆耳机门：没戴耳机照
    // 常触发；② v1166 的 headphone-mode 整条跳过
    // 撤销：仅耳机下照常入队、与普通播报同命；
    // ③ 出口不再绝对钉扬声器，走同套出口判定
    // （手动片 > 仅耳机 > 社死位置表 > 系统路
    // 由）；④ 文案按最终生效出口定形：扬声器且
    // 连着耳机（真切换）＝原句 form=with-switch，
    // 其余＝只说「欢迎回家」form=plain。其余闸门
    // （心语/社死/手动出口/总开关/免打扰/锁屏/
    // 冷却）一字未动。
    // v1179（wei 20:06 改定）: 上句里的社死闸已
    // 拆——到家提醒报不报不再看社死（见
    // deliverHomeRemind 注），社死只在出声一刻
    // 以扬声器开关身份出现。
    private static volatile boolean
            homeRemindChecking;
    private static final long
            HOME_REMIND_COOLDOWN_MS = 2L * 3600000L;
    // v1189: 到家问候预生成缓存的最长有效期
    // （与跨天作废并行：同日且 ≤6 小时、形对
    // 得上才用，见 deliverHomeRemind）。
    private static final long
            HOME_GREET_CACHE_MAX_AGE_MS =
            6L * 3600000L;
    // v1210: 到家提醒测试现编等待账——测试钮
    // 无有效缓存时托 NS 现编一句再念（此前测试
    // 只读缓存、从不触发生成，人已在家无接近
    // 触发、缓存过期/形不符即恒念固定句）。
    // pending=在等的那一轮 token（0=没在等，
    // NS 回广播/看门狗超时凭 token 对账，迟到
    // 回执不误触发）；note=交付结果反馈行要
    // 附带的人话（念的心语句/编不出走固定句
    // 的原因），reportTestResult 附上后清账。
    private static volatile long
            homeGreetTestPending;
    /** v1260: 诊断测试开关——到家提醒测试那一轮的
     * 解除拦截值（testHomeRemind 置位，NS 现编回执
     * 到 testHomeRemindAfterPrep 时取用；与
     * homeGreetTestPending 同一套单轮测试账）。 */
    private static volatile boolean
            homeGreetTestBypass;
    private static volatile long
            homeGreetTestSeq;
    private static volatile String
            homeGreetTestNoteTag;
    private static volatile String
            homeGreetTestNote;
    // v1223: NS 生成成功把句子随回执广播带回
    // 本进程内存缓存——此前交付侧只读 App 私有
    // prefs 文件 flymebobo_greet，SystemUI 侧
    // 跨 uid 读不到（wei 00:05 实证：NS 编出
    // 来回 ok，交付读缓存恒「无缓存」念固定
    // 句）。内存缓存与文件缓存同有效性口径
    // （同日/≤6h/形对得上），文件读作回落。
    private static volatile String homeGreetMemText;
    private static volatile long homeGreetMemAt;
    private static volatile String homeGreetMemForm;
    private static final long AWAY_SUSTAIN_MS =
            10L * 60000L;

    /** v1138: 耳机是否连着（提醒的前提——没连耳
     * 机时出口本就是扬声器、无需提醒）。与耳机门
     * 同一套扫描：命中指定耳机、或有耳机在场但不
     * 是指定的（NOT_DESIGNATED——耳机确实连着，
     * 在家破例下播报照样走扬声器），都算连着。 */
    private static boolean headphonePresent(
            Context ac) {
        String[] nm = new String[1];
        Throwable[] fail = new Throwable[1];
        int r = scanHeadphones(ac, nm, fail);
        return r == HP_SCAN_MATCH
                || r == HP_SCAN_MATCH_BY_NAME
                || r == HP_SCAN_NOT_DESIGNATED;
    }

    /** v1138: 定位点离「家」（homeKey）的距离
     * （米）；没存家/点非法返回 -1。 */
    private static double homeDistMeters(Context ac,
            android.location.Location fix) {
        try {
            android.content.SharedPreferences sp =
                    placesPrefs(ac);
            if (sp == null || fix == null) {
                return -1;
            }
            // v1146: 距离改量到判定中心（手动点
            // + 自校准偏移），与证据制坐标组同
            // 一把尺。
            double[] home = placeCenter(sp,
                    "home");
            if (home == null) {
                return -1;
            }
            float[] dd = new float[1];
            android.location.Location
                    .distanceBetween(home[0], home[1],
                            fix.getLatitude(),
                            fix.getLongitude(), dd);
            return dd[0];
        } catch (Throwable t) {
            return -1;
        }
    }

    /** v1138: 「确认离家」证据：0 = 无；1 = 外地
     * WiFi + 定位远（即时成立）；2 = 只有坐标路
     * 远（须持续成立才算数，持续计时在调用方）。
     * 定位只认新鲜点（≤30 分钟，与 current-
     * PreciseFix 的 v1137 新鲜层同口径），离家门
     * 槛 >300 米（离家独立门槛，不随到家半径
     * （60 米）联动，网格抖动够不着）。 */
    private static int awayEvidence(Context ac) {
        try {
            android.location.Location fix =
                    currentPreciseFix(ac);
            if (fix == null) {
                return 0;
            }
            if (System.currentTimeMillis()
                    - fix.getTime()
                    > 30L * 60000L) {
                return 0;
            }
            double d = homeDistMeters(ac, fix);
            if (d < 0 || d <= 300.0) {
                return 0;
            }
            return homeWifiVerdict(ac, null) == 0
                    ? 1 : 2;
        } catch (Throwable t) {
            return 0;
        }
    }

    // v1230: 到家边沿/冷却/问候缓存迁分册账
    // home_remind.txt（公开目录）——原账在
    // flymebobo_places 整表账里被多写者回写冲
    // 掉、SystemUI 跨 uid 写 App prefs 不落盘，
    // wei 日志实证每次装包/重启重播欢迎回家、
    // 2 小时冷却从未拦住。读账优先，账空时从
    // places 旧键迁移一次。
    private static java.util.Map<String, String>
            homeLedger(
                    android.content.SharedPreferences sp) {
        java.util.Map<String, String> m =
                PublicLedgerFile.read(
                        "home_remind.txt");
        if (!m.containsKey("state") && sp != null) {
            try {
                int st = sp.getInt(
                        "homeRemindState", 0);
                long lf = sp.getLong(
                        "homeRemindLastFiredAt", 0);
                if (st != 0 || lf != 0) {
                    PublicLedgerFile.write(
                            "home_remind.txt",
                            PublicLedgerFile.kv(
                                    "state", st,
                                    "lastFiredAt", lf));
                    m = PublicLedgerFile.read(
                            "home_remind.txt");
                    log("Voice home remind ledger"
                            + " migrated state=" + st);
                }
            } catch (Throwable ignored) {
            }
        }
        return m;
    }

    private static long ledgerLong(
            java.util.Map<String, String> m,
            String key, long def) {
        try {
            String v = m.get(key);
            return v == null ? def
                    : Long.parseLong(v.trim());
        } catch (Throwable t) {
            return def;
        }
    }

    private static void homeLedgerWrite(
            Object... pairs) {
        PublicLedgerFile.write("home_remind.txt",
                PublicLedgerFile.kv(pairs));
    }

    /** v1138: 到家边沿检查——v1180 改形后由两
     *  路进来：① 判定引擎落判 home 构成边沿时
     *  即时直呼（ACTION_HOME_REMIND_CHECK 广
     *  播，落判即响、不等任何节拍）；② 既有位
     *  置采样节拍戳（兜底）。旧「寄生 headphone-
     *  GatePass 门检顺带查」已拆（wei 定：不许
     *  再寄生其他播报的门检）。边沿（不在家→
     *  在家）先落盘消费、再逐项判能不能出声：
     *  任一条件不合只打一行 skipped 回执、作废
     *  不补。在家期间只等「确认离家」证据重新
     *  武装（见类头注）。全程 fail-open：检查本
     *  身异常绝不拖累播报漏斗。 */
    public static void checkHomeArriveRemind(
            Context ctx) {
        if (ctx == null || homeRemindChecking) {
            return;
        }
        homeRemindChecking = true;
        try {
            Context ac0 = ctx.getApplicationContext();
            Context ac = ac0 != null ? ac0 : ctx;
            appCtx = ac;
            // v1173: 冷却键 voiceHomeRemind-
            // Cooldown 在本方法所在进程消费，而
            // 该进程未必本地跑 verdictEval（判
            // 定经常经 VerdictProvider 在 App
            // 主进程现算）——进门先与评估入口同
            // 批现读盘面刷新七键，罩住冷却消
            // 费点（TestFlagsFile 同一份盘面快
            // 照、缓存廉价）。
            TestFlagsFile.refresh(ac);
            // v1237: wei 补——到家问候总开关关 =
            // 管线全停：不取证（verdictFetchFirst
            // 不跑）、不读判定、不消费冷却、不播
            // 报；边沿不消费、状态不翻转，开了恢
            // 复。共享判定引擎（基站会话/证明态）
            // 不在此停（播报出口等还靠它）。
            if (!FeatureFlags.voiceHomeHello) {
                log("Voice home remind skipped"
                        + " why=hello-off");
                return;
            }
            android.content.SharedPreferences sp =
                    placesPrefs(ac);
            if (sp == null) {
                return;
            }
            long now = System.currentTimeMillis();
            java.util.Map<String, String> hl =
                    homeLedger(sp);
            int state = (int) ledgerLong(
                    hl, "state", 0);
            // v1180: 到家边沿不许吃缓存判定——
            // 每拍先实时取证（门 = 到家提醒自家
            // 闸 homeRemindEnabled，不挂社死
            // 门），再现算判定；取证经
            // verdictFetchFirst 收口（本进程现
            // 取或戳 Provider 在 App 进程取）。
            verdictFetchFirst(ac, "home-beat");
            int v = homeVerdict(ac);
            if (state == 0) {
                if (v != HOME_VERDICT_HOME) {
                    return;
                }
                // 到家边沿：先落盘消费——下面无论报
                // 不报，本次到家都不再触发第二次。
                homeLedgerWrite("state", 1,
                        "awaySince", 0,
                        "flipOut", "0");
                // v1180: 边沿来源对账——引擎落判
                // 时落盘的 homeEdgeSrc（120 秒内
                // 有效）：wifi-ironclad / notif-
                // verdict / trigger-check。
                try {
                    String edgeSrc = sp.getString(
                            "homeEdgeSrc", "");
                    if (edgeSrc != null
                            && !edgeSrc.isEmpty()
                            && now - sp.getLong(
                                    "homeEdgeAt", 0)
                                    < 120000L) {
                        log("Voice home remind edge"
                                + " src=" + edgeSrc);
                    }
                } catch (Throwable ignored) {
                }
                long lastFired = ledgerLong(
                        hl, "lastFiredAt", 0);
                // v1167: 到家播报冷却开关（wei
                // 定，测试先行）——关 = 跳过冷却
                // 闸、每次到家边沿都报，回执打明
                // cooldown=off-by-switch；开 =
                // 现行 2 小时口径与 why=cooldown
                // 回执不变。其余闸门一字不动。
                if (!FeatureFlags
                        .voiceHomeRemindCooldown) {
                    log("Voice home remind"
                            + " cooldown=off-by-switch");
                } else if (now - lastFired
                        < HOME_REMIND_COOLDOWN_MS) {
                    log("Voice home remind skipped"
                            + " why=cooldown");
                    return;
                }
                // v1173: 交付段抽共用——真实边沿
                // 与测试按钮（testHomeRemind）同
                // 走 deliverHomeRemind 一份逻辑，
                // 不许平行复制。边沿这边已先行消
                // 费边沿、过了冷却闸，交付段内其
                // 余闸门全真判、过门落冷却账后出
                // 声（test=false 口径）。
                deliverHomeRemind(ac, sp, now,
                        false);
                return;
            }
            // state == 1：在家、边沿已消费——只等确
            // 认离家证据重新武装。
            if (v == HOME_VERDICT_HOME) {
                java.util.Map<String, String> upd =
                        new java.util.HashMap<
                                String, String>();
                if ("1".equals(hl.get("flipOut"))) {
                    // 曾短暂翻出又翻回：被防抖压下的
                    // 一次触发，打一行回执对账。
                    upd.put("flipOut", "0");
                    log("Voice home remind skipped"
                            + " why=debounce");
                }
                if (ledgerLong(hl, "awaySince", 0)
                        != 0) {
                    upd.put("awaySince", "0");
                }
                if (!upd.isEmpty()) {
                    PublicLedgerFile.write(
                            "home_remind.txt", upd);
                }
                return;
            }
            // v1146: 证据制判定已确信出门（坐标确
            // 信远持续 10 分钟且无任一组投在家）本
            // 身就是确认离家证据，直接重新武装，
            // 不再等 awayEvidence 的第二套口径；
            // 边的翻转只认确信态之间的切换。
            if (v == HOME_VERDICT_AWAY) {
                homeLedgerWrite("state", 0,
                        "awaySince", 0,
                        "flipOut", "0");
                log("Voice home remind re-armed"
                        + " why=away-verdict");
                return;
            }
            int ev = awayEvidence(ac);
            if (ev == 1) {
                homeLedgerWrite("state", 0,
                        "awaySince", 0,
                        "flipOut", "0");
                log("Voice home remind re-armed"
                        + " why=away-wifi");
                return;
            }
            if (ev == 2) {
                long since = ledgerLong(
                        hl, "awaySince", 0);
                if (since == 0) {
                    // 刚开始计时：持续未满就翻回的话
                    // 同样算被防抖压下，先记 flipOut
                    // （真持续满则重新武装时一并清）。
                    homeLedgerWrite(
                            "awaySince", now,
                            "flipOut", "1");
                } else if (now - since
                        >= AWAY_SUSTAIN_MS) {
                    homeLedgerWrite("state", 0,
                            "awaySince", 0,
                            "flipOut", "0");
                    log("Voice home remind re-armed"
                            + " why=away-coord");
                }
                return;
            }
            // 无确认离家证据：离家持续计时作废；判
            // 定明确翻出（AWAY）但证据不足，记一笔
            // flipOut——翻回时按防抖压下打回执。
            java.util.Map<String, String> upd2 =
                    new java.util.HashMap<
                            String, String>();
            if (ledgerLong(hl, "awaySince", 0)
                    != 0) {
                upd2.put("awaySince", "0");
            }
            if (v == HOME_VERDICT_AWAY
                    && !"1".equals(
                            hl.get("flipOut"))) {
                upd2.put("flipOut", "1");
            }
            if (!upd2.isEmpty()) {
                PublicLedgerFile.write(
                        "home_remind.txt", upd2);
            }
        } catch (Throwable t) {
            log("Voice home remind check fail " + t);
        } finally {
            homeRemindChecking = false;
        }
    }

    /** v1189: 托 NS 预生成到家问候（ACTION_
     *  HOME_GREET_PREP，本类只发广播、生成与
     *  写缓存在 NS 的 handleHomeGreetPrep）：
     *  switchForm = 按此刻耳机在场定的形（在
     *  场 → switch 形，生成素材带「播报已切到
     *  扬声器」事实）；consumed = 上一句已被
     *  念掉（NS 先清缓存再补编，编不出留空、
     *  不许旧句重念）；why = 触发来源对账
     *  （cell-session / prove / replenish）。
     *  全程 fail-soft：广播发不出只是这轮没
     *  缓存，出声侧回落固定句，不拖任何人。 */
    private static void kickHomeGreetPrep(
            Context ac, boolean switchForm,
            boolean consumed, String why) {
        kickHomeGreetPrep(ac, switchForm,
                consumed, why, null, 0L);
    }

    /** v1210: 测试现编版——多带 testTag/token，
     * NS 编完（或编不出）凭 token 回广播
     * ACTION_HOME_REMIND_TEST(greetPrepDone)
     * 到 SystemUI 侧再交付出声。 */
    private static void kickHomeGreetPrep(
            Context ac, boolean switchForm,
            boolean consumed, String why,
            String testTag, long testToken) {
        try {
            if (ac == null) {
                return;
            }
            Intent it = new Intent(
                    MorningReceiver
                            .ACTION_HOME_GREET_PREP);
            it.setPackage("com.chenan.flymebobo");
            it.putExtra("form",
                    switchForm ? "switch"
                            : "plain");
            it.putExtra("consumed", consumed);
            it.putExtra("why", why);
            if (testToken != 0L) {
                it.putExtra("testToken", testToken);
                it.putExtra("testTag",
                        testTag == null
                                ? "" : testTag);
            }
            ac.sendBroadcast(it);
            log("Home greet prep kick why=" + why
                    + " form=" + (switchForm
                            ? "switch" : "plain")
                    + (consumed
                            ? " consumed=1" : ""));
        } catch (Throwable ignored) {
        }
    }

    /** v1173: 到家提醒交付段（真实边沿与测试
     * 按钮共用一份，不许平行复制）：闸门全真
     * 判（心语总闸/手动出口/播报总开关/免打
     * 扰/锁屏；v1179 起社死不在本闸组），任一
     * 不过按真实 skip 回执打明 why；过门后按 v1172「按当前状态」
     * 现算出口与文案定形、入队出声。
     * test=true（测试按钮）：调用方已跳过边
     * 沿与冷却两项，本段不落 homeRemindLast-
     * FiredAt 冷却账、不碰边沿状态与再武装；
     * fired/skip 回执尾加 via=test-button 与
     * 真实边沿区分。test=false（真实边沿）：过
     * 门先落冷却账再出声（原口径）。 */
    private static void deliverHomeRemind(
            Context ac,
            android.content.SharedPreferences sp,
            long now, boolean test) {
        deliverHomeRemind(ac, sp, now, test,
                false, null);
    }

    /** v1210: testPrepDone=true = 测试现编已
     * 回（成功/失败/超时都算回），本轮不再等
     * 生成：缓存有效念心语句，无效念固定句并
     * 在反馈行明说原因（prepFailWhy）。 */
    private static void deliverHomeRemind(
            Context ac,
            android.content.SharedPreferences sp,
            long now, boolean test,
            boolean testPrepDone,
            String prepFailWhy) {
        String via = test ? " via=test-button"
                : "";
        String why = null;
        // v1142: 独立开关已撤——到家提醒叠加
        // 从属主动提醒总闸（aiNudge 直读
        // features 偏好，与 MorningReceiver
        // 巡检侧同口径）；关了它欢迎回家也
        // 不响，其余原有条件（破例/耳机门/
        // 手动出口/播报总开关…）全部保留、
        // 是叠加不是替换。
        // v1143: 总闸换心语（aiNudge 并入
        // aiTodayLine）；耳机门条件摘除
        // （解绑：门关时到家照样钉扬声器、
        // 问候照样成立——v1138 的 door-off
        // 是旧耦合口径）。
        // v1179: 社死闸拆除（wei 20:06 改
        // 定）——原 voiceHomeSpeaker 一支
        // （why=home-speaker-off）整条退役：
        // 到家提醒报不报不再看社死，社死只
        // 在出声一刻以扬声器开关身份出现在
        // 统一出声口。
        // v1237: 到家问候总开关是第一闸——关了
        // 缓存句也不念、测试也只回原因不发声；
        // 直读 prefs（与 aiTodayLine 同口径，测
        // 试发起进程刚 commit 的值当场可见）。
        if (!ac.getSharedPreferences(
                "flymebobo_features", 0)
                .getBoolean("voiceHomeHello",
                        true)) {
            why = "hello-off";
        } else if (!ac.getSharedPreferences(
                "flymebobo_features", 0)
                .getBoolean("aiTodayLine",
                        true)) {
            why = "gate-off";
        } else if (FeatureFlags
                .voiceOutletManual != null
                && !FeatureFlags
                        .voiceOutletManual
                        .isEmpty()) {
            // 手动出口在场时自动路不走，「已
            // 切到扬声器」无从谈起。
            why = "manual";
        } else if (!FeatureFlags
                .voiceAnnounce) {
            why = "master-off";
        } else if (!testBypassOn()
                && TempSilence
                .suppressionOn(ac)) {
            why = "silenced";
        } else if (!FeatureFlags
                .voiceLockScreen
                && PrivacyMask.isLocked(ac)) {
            why = "locked";
        }
        // v1172: 两闸退役（wei 定：到家提
        // 醒按当前状态走、不搞特殊化）——
        // ① 耳机门摘除：没戴耳机不再整条跳
        // 过，why=no-headphone 退役；② v1166
        // 的 headphone-mode 跳过撤销：仅耳
        // 机开时照常入队、由播报门按普通播
        // 报同命口径处置（戴耳机走耳机、没
        // 戴不出声），why=headphone-mode 不
        // 再用于到家提醒。耳机在不在只参与
        // 文案定形（见下方 fired 处）。
        if (why != null) {
            log("Voice home remind skipped"
                    + " why=" + why + via);
            // v1178: 测试按钮发起时把卡点翻成人
            // 话回反馈行（真实边沿 test=false 不
            // 回、零影响）。
            if (test) {
                reportTestBlock(homeRemindWhyText(
                        why));
            }
            return;
        }
        if (!test) {
            homeLedgerWrite("lastFiredAt", now);
        }
        // v1172: 按当前状态走、不搞特殊化
        // （wei 定）——出口不预设钉扬声器，
        // 与普通播报同一套出口判定（out-
        // letWithDetail：手动片 > 仅耳机 >
        // 社死位置表 > 系统路由）在触发时
        // 现算，交付时同口径复算落实。文案
        // 按最终生效出口定形：生效出口是
        // 扬声器且当时连着耳机（真发生了
        // 耳机→扬声器切换）→ 原句带切换半
        // 句（form=with-switch）；其余情
        // 形（耳机播、或扬声器但没连耳机）
        // → 只说「欢迎回家」（form=plain）。
        StringBuilder odet =
                new StringBuilder();
        int outlet = outletWithDetail(ac,
                odet);
        boolean withSwitch = outlet
                == OUTLET_SPEAKER
                && headphonePresent(ac);
        // v1189（wei 定）：文案来源——心语预生
        // 成缓存优先，固定句退兜底。缓存有效 =
        // 有句、同日（跨天作废）、≤6 小时、形
        // 与本次实际出口形一致（switch 形只配
        // 真切换，plain 形只配无切换——形对不
        // 上宁走固定句，不许拿不带切换信息的
        // AI 句把「已切到扬声器」吞掉，反之亦
        // 然）。读缓存是盘面直读（GreetCache-
        // File），零等待、零网络：即时性不破。
        String greetText;
        String greetSrc;
        GreetCacheFile.Cache gc =
                GreetCacheFile.read(ac);
        // v1223: 内存缓存（NS 回执带回）与文件
        // 缓存取新的一份；跨 uid 文件读不到时靠
        // 内存这份，真实到家与测试同口径。
        if (homeGreetMemText != null
                && !homeGreetMemText.isEmpty()
                && homeGreetMemAt > 0
                && (gc == null
                        || homeGreetMemAt >= gc.at)) {
            GreetCacheFile.Cache mc =
                    new GreetCacheFile.Cache();
            mc.text = homeGreetMemText;
            mc.at = homeGreetMemAt;
            mc.day = GreetCacheFile.dayOf(
                    homeGreetMemAt);
            mc.form = homeGreetMemForm == null
                    ? "" : homeGreetMemForm;
            gc = mc;
        }
        // v1230: 分册账问候缓存（NS 写、回执写）
        // 与内存/文件缓存取新——进程重启后仍有
        // 现编句可念，不再恒回落固定句。
        try {
            java.util.Map<String, String> hm =
                    PublicLedgerFile.read(
                            "home_remind.txt");
            long lat = ledgerLong(hm, "greetAt", 0);
            String ltext = hm.get("greetText");
            if (ltext != null && !ltext.isEmpty()
                    && lat > 0
                    && (gc == null || lat >= gc.at)) {
                GreetCacheFile.Cache lc =
                        new GreetCacheFile.Cache();
                lc.text = ltext;
                lc.at = lat;
                lc.day = GreetCacheFile.dayOf(lat);
                lc.form = hm.get("greetForm") == null
                        ? "" : hm.get("greetForm");
                gc = lc;
            }
        } catch (Throwable ignored) {
        }
        // v1248: 到家问候 AI 开关关了只停现编——缓存
        // 的现编句也不念、测试也不现编，走固定句兜
        // 底；与 voiceHomeHello 总开关是两层（总开关
        // 关＝管线全停，见上方 why 闸）。
        boolean aiHomeOff = !ac.getSharedPreferences(
                "flymebobo_features", 0)
                .getBoolean("aiCls_home", true);
        if (!aiHomeOff && gc != null && gc.text != null
                && !gc.text.isEmpty()
                && gc.at > 0
                && now - gc.at
                        <= HOME_GREET_CACHE_MAX_AGE_MS
                && GreetCacheFile.dayOf(now)
                        .equals(gc.day)
                && (withSwitch ? "switch"
                        : "plain").equals(gc.form)) {
            greetText = gc.text;
            greetSrc = "ai-cache";
        } else if (test && !testPrepDone && !aiHomeOff) {
            // v1210: 测试无有效缓存——不直念固定
            // 句，托 NS 按本次形现编一句，编完回
            // 广播再走本段交付（闸门/出口届时复
            // 算）；45 秒无回音看门狗兜底念固定
            // 句并明说超时。反馈行先报现编中。
            String tag = TEST_TAG.get();
            long token = ++homeGreetTestSeq;
            homeGreetTestPending = token;
            log("Voice home remind test greet"
                    + " gen-wait form="
                    + (withSwitch ? "switch"
                            : "plain")
                    + " cache="
                    + greetInvalidWhy(gc, now,
                            withSwitch));
            if (tag != null) {
                reportTestResult(ac, tag, true,
                        "心语现编问候中，编好就念…");
            }
            kickHomeGreetPrep(ac, withSwitch,
                    false, "test-button", tag,
                    token);
            final Context fac = ac;
            final android.content
                    .SharedPreferences fsp = sp;
            final String ftag = tag;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Thread.sleep(45000L);
                    } catch (Throwable ignored) {
                    }
                    if (homeGreetTestPending
                            == token) {
                        homeGreetTestPending = 0L;
                        log("Voice home remind"
                                + " test greet"
                                + " gen-timeout");
                        if (ftag != null) {
                            beginTestTag(ftag);
                        }
                        try {
                            deliverHomeRemind(
                                    fac, fsp,
                                    System
                                    .currentTimeMillis(),
                                    true, true,
                                    "现编超时");
                        } finally {
                            if (ftag != null) {
                                endTestTag();
                            }
                        }
                    }
                }
            }, "home-greet-test-wait").start();
            return;
        } else {
            greetText = withSwitch
                    ? HOME_REMIND_TEXT
                    : HOME_REMIND_TEXT_PLAIN;
            greetSrc = "fixed";
        }
        if (test) {
            // v1210: 测试反馈行明说念的是哪种句。
            homeGreetTestNoteTag = TEST_TAG.get();
            homeGreetTestNote = "ai-cache"
                    .equals(greetSrc)
                    ? "念的心语现编句"
                    : (prepFailWhy != null
                            ? "心语没编出来（"
                                    + prepFailWhy
                                    + "），念的固定句"
                            : "心语编出来了但缓存"
                                    + "不可用（"
                                    + greetInvalidWhy(
                                            gc, now,
                                            withSwitch)
                                    + "），念的固定句");
        }
        log("Voice home remind fired form="
                + (withSwitch ? "with-switch"
                        : "plain")
                + " want="
                + (outlet == OUTLET_SPEAKER
                        ? "speaker"
                        : "headphone")
                + " why=" + detVal(
                        odet.toString(),
                        " why=")
                + via
                + " greet=" + greetSrc
                + " text=" + greetText);
        speak(ac, NODE_HOME_REMIND, greetText);
        // v1189: 真实边沿出声后托 NS 补编下一
        // 句供下次用（后台异步、绝不挡本次出
        // 声）；本次念的是缓存句时 consumed=
        // true（NS 先清后编、防旧句重念），念
        // 固定句时只补编不消费。v1210: 测试念
        // 的是缓存句时同样消费补编（下次测试是
        // 新句，不许同一句反复念）；测试念固定
        // 句（现编刚失败）不重试轰炸通道。
        if (!test || "ai-cache".equals(greetSrc)) {
            kickHomeGreetPrep(ac, withSwitch,
                    "ai-cache".equals(greetSrc),
                    "replenish");
        }
    }

    /** v1173: 「立即测试到家提醒」入口（wei
     * 点准，行在数据与关于 › 到家判定测试折
     * 叠区）：不经判定边沿、不伪造判定、不动
     * 边沿状态/再武装/冷却账——只跳过边沿与
     * 冷却两项，其余闸门与出口/文案全走
     * deliverHomeRemind 真实口径。重入闩与真
     * 实检查共用（检查进行中再点按 busy 跳
     * 过）：交付出声时 speak 漏斗内的到家检
     * 查回调同样被闩挡住，与真实路径同命。
     * v1174: 入口收口——只许 XposedEntry 在
     * SystemUI 侧经 ACTION_HOME_REMIND_TEST 广
     * 播转入；App 进程禁止直调（直调版在 App
     * 进程本地出声、借道令牌三路全空恒
     * no-token，真机实证已废）。 */
    /** v1210: 缓存为何不能用（人话，进日志与
     * 测试反馈行）。 */
    private static String greetInvalidWhy(
            GreetCacheFile.Cache gc, long now,
            boolean withSwitch) {
        if (gc == null || gc.text == null
                || gc.text.isEmpty() || gc.at <= 0) {
            return "无缓存";
        }
        if (!GreetCacheFile.dayOf(now)
                .equals(gc.day)
                || now - gc.at
                        > HOME_GREET_CACHE_MAX_AGE_MS) {
            return "缓存已过期";
        }
        if (!(withSwitch ? "switch" : "plain")
                .equals(gc.form)) {
            return "缓存形态与出口不符";
        }
        return "缓存不可用";
    }

    /** v1210: NS 现编回执（XposedEntry 转入）：
     * token 对上才交付——缓存有效念心语句，
     * 编不出念固定句并明说原因。v1223: 回执
     * 带回句子本体先落内存缓存（非测试预生成
     * token=0 也落，供真实到家落判直念；迟到
     * 回执不交付但句子保留，下次测试/到家用）。 */
    public static void testHomeRemindAfterPrep(
            Context ctx, String tag, long token,
            boolean ok, String reason,
            String greetText, String greetForm,
            long greetAt) {
        if (ok && greetText != null
                && !greetText.isEmpty()) {
            homeGreetMemText = greetText;
            homeGreetMemForm = greetForm;
            homeGreetMemAt = greetAt > 0
                    ? greetAt
                    : System.currentTimeMillis();
            homeLedgerWrite("greetText", greetText,
                    "greetAt", homeGreetMemAt,
                    "greetForm",
                    greetForm == null ? ""
                            : greetForm);
            log("Home greet mem-cache form="
                    + greetForm);
        }
        if (ctx == null || token == 0L
                || homeGreetTestPending != token) {
            if (token != 0L) {
                log("Voice home remind test greet"
                        + " stale-reply token="
                        + token);
            }
            // v1260: 迟到回执不消费本轮的解除拦截值。
            homeGreetTestBypass = false;
            return;
        }
        homeGreetTestPending = 0L;
        log("Voice home remind test greet"
                + " gen-done ok=" + ok
                + " reason=" + reason);
        if (tag != null && !tag.isEmpty()) {
            beginTestTag(tag);
        }
        // v1260: 诊断测试开关——本轮测试带解除拦截
        // 时，现编句交付也不走临时静默门。
        boolean bypass = homeGreetTestBypass;
        homeGreetTestBypass = false;
        if (bypass) {
            beginTestBypass();
        }
        try {
            Context ac0 = ctx
                    .getApplicationContext();
            Context ac = ac0 != null ? ac0 : ctx;
            appCtx = ac;
            deliverHomeRemind(ac,
                    placesPrefs(ac),
                    System.currentTimeMillis(),
                    true, true,
                    ok ? null
                            : (reason == null
                                    || reason.isEmpty()
                                    ? "生成失败"
                                    : reason));
        } catch (Throwable t) {
            log("Voice home remind test fail "
                    + t);
            reportTestBlock("没出声：到家提醒测试"
                    + "异常 " + t);
        } finally {
            if (tag != null && !tag.isEmpty()) {
                endTestTag();
            }
            if (bypass) {
                endTestBypass();
            }
        }
    }

    /** v1178: 到家提醒前置闸 skip 原因 → 测试反
     * 馈人话（与 deliverHomeRemind 的 why 同表）。 */
    private static String homeRemindWhyText(
            String why) {
        if ("hello-off".equals(why)) {
            return "没出声：到家问候总开关是关的";
        }
        if ("gate-off".equals(why)) {
            return "没出声：心语总闸是关的";
        }
        if ("manual".equals(why)) {
            return "没出声：面板出口被手动选定，"
                    + "到家提醒自动路不走";
        }
        if ("master-off".equals(why)) {
            return "没出声：播报总开关是关的";
        }
        if ("silenced".equals(why)) {
            return "没出声：临时静默/免打扰压制中";
        }
        if ("locked".equals(why)) {
            return "没出声：锁屏门拦下（锁屏播报关"
                    + "着、当前锁屏中）";
        }
        return "没出声：到家提醒被拦下（why="
                + why + "）";
    }

    public static void testHomeRemind(
            Context ctx) {
        testHomeRemind(ctx, null);
    }

    public static void testHomeRemind(
            Context ctx, String tag) {
        testHomeRemind(ctx, tag, false, false);
    }

    /** v1260: 诊断测试开关版到家提醒测试——bypass
     * （解除拦截）开着时，本轮测试不走临时静默门
     * （交付前置闸的 silenced 项与出声漏斗的临时
     * 静默门）；noDedup（关闭去重）对到家测试无
     * 可见作用（冷却本就跳过），只接参、不另起
     * 行为。心语总开关/到家问候总开关/播报总开关
     * 照常是总闸。 */
    public static void testHomeRemind(
            Context ctx, String tag, boolean bypass,
            boolean noDedup) {
        if (ctx == null) {
            return;
        }
        if (homeRemindChecking) {
            log("Voice home remind skipped"
                    + " why=busy"
                    + " via=test-button");
            if (tag != null) {
                reportTestResult(ctx, tag, false,
                        "没出声：上一次到家检查还在进"
                                + "行中");
            }
            return;
        }
        homeRemindChecking = true;
        homeGreetTestBypass = bypass;
        if (tag != null) {
            beginTestTag(tag);
        }
        if (bypass) {
            beginTestBypass();
        }
        try {
            Context ac0 = ctx
                    .getApplicationContext();
            Context ac = ac0 != null ? ac0 : ctx;
            appCtx = ac;
            android.content.SharedPreferences sp =
                    placesPrefs(ac);
            if (sp == null) {
                log("Voice home remind skipped"
                        + " why=no-prefs"
                        + " via=test-button");
                reportTestBlock("没出声：判定账本不"
                        + "可用");
                return;
            }
            deliverHomeRemind(ac, sp,
                    System.currentTimeMillis(),
                    true);
        } catch (Throwable t) {
            log("Voice home remind test fail "
                    + t);
            reportTestBlock("没出声：到家提醒测试"
                    + "异常 " + t);
        } finally {
            if (tag != null) {
                endTestTag();
            }
            if (bypass) {
                endTestBypass();
            }
            homeRemindChecking = false;
        }
    }

    // v1091: 出口常量（面板出口片与播报门共用
    // 一套口径，不许另立）。
    public static final int OUTLET_HEADPHONE = 0;
    public static final int OUTLET_SPEAKER = 1;

    /**
     * v1091: 当前有效出口——手动选择
     * （voiceOutletManual）优先：speaker → 扬
     * 声器、headphone → 耳机；未设才走自动：
     * 到家破例生效中 → 扬声器，否则耳机。播
     * 报门走哪路问本函数（门内自动路在
     * headphoneGatePass 里按同口径展开打锚，
     * 结论一致；与交付复检的 outletWithDetail
     * 逐值一致）。v1182: 面板手动片状态钮的
     * 脸不读本函数（wei 定：靠状态识别变脸、
     * 不读出口判定结论），另走 chipStateFace。
     */
    public static int effectiveOutlet(Context ac) {
        String m = FeatureFlags.voiceOutletManual;
        if ("speaker".equals(m)) {
            return OUTLET_SPEAKER;
        }
        if ("headphone".equals(m)) {
            return OUTLET_HEADPHONE;
        }
        // v1166 优先级改版（wei 2026-12-08
        // 17:05 亲口改定，supersede v1143 栈）：
        // 手动出口片 > 仅耳机播报 > 我不要社
        // 死位置表 > 跟随系统。仅耳机开 = 不
        // 管在家/出门/不确定全程耳机口径，位
        // 置表不得覆盖它——旧栈「社死开+仅耳
        // 机开+确信在家=扬声器」一格就此改判
        // 耳机。与 outletWithDetail 逐值一致。
        if (FeatureFlags.voiceHeadphoneOnly) {
            return OUTLET_HEADPHONE;
        }
        if (homeBypassEffective(ac)) {
            return OUTLET_SPEAKER;
        }
        return OUTLET_HEADPHONE;
    }

    // v1182: 面板手动片状态钮脸代码（手动未设
    // 时用；手动已设时片是恢复形态、不问本函
    // 数）。
    static final int CHIP_FACE_SPEAKER = 0;
    static final int CHIP_FACE_HEADPHONE = 1;
    static final int CHIP_FACE_SPEAKER_SILENT =
            2;

    /** v1182: 状态钮的脸问法（wei 定死）——只
     * 读当前状态的原始料：耳机插没插（head-
     * phonePresent）/ 仅耳机开关 / 到家扬声器
     * 家规（homeBypassEffective）/ 社死扬声器
     * 开关（speakerSwitchClosed）；**不读
     * effectiveOutlet / outletWithDetail 的出
     * 口判定结论**（靠状态识别变脸，不靠判定
     * 结论，防自指）。三行脸表：
     * 声音在扬声器 → CHIP_FACE_HEADPHONE
     * （脸给耳机，点 = 钉耳机 = 进仅耳机模
     * 式同一套门）；声音在耳机 → CHIP_FACE_
     * SPEAKER（脸给扬声器，点 = 钉扬声器）；
     * 当前无声（离家被社死关着 / 仅耳机开着
     * 没戴耳机）→ CHIP_FACE_SPEAKER_SILENT
     * （脸同扬声器，点 = 钉扬声器；与上一行
     * 的区别只在片上高亮：无声时转灰）。社
     * 死离家不单独立规矩——离家两格（插耳机
     * = 在耳机行、没插 = 无声行）都由原始料
     * 自然落进本表。异常按无声行回（脸给扬
     * 声器，点了能钉出声、最不误事）。 */
    static int chipStateFace(Context ac) {
        try {
            if (ac == null) {
                return CHIP_FACE_SPEAKER_SILENT;
            }
            boolean worn = headphonePresent(ac);
            if (FeatureFlags.voiceHeadphoneOnly) {
                // 仅耳机模式本体：戴着 = 声音在
                // 耳机；没戴 = 无声。脸都给扬声器。
                int f = worn ? CHIP_FACE_SPEAKER
                        : CHIP_FACE_SPEAKER_SILENT;
                logChipFace(f, "hpOnly=1 worn="
                        + (worn ? 1 : 0));
                return f;
            }
            if (worn) {
                // 插着耳机：到家扬声器家规生效
                // （社死在家把声音钉在扬声器）=
                // 声音在扬声器、脸给耳机；否则声
                // 音在耳机、脸给扬声器。
                boolean hb = homeBypassEffective(ac);
                int f = hb ? CHIP_FACE_HEADPHONE
                        : CHIP_FACE_SPEAKER;
                logChipFace(f, "worn=1 homeBypass="
                        + (hb ? 1 : 0));
                return f;
            }
            // 没插耳机：社死扬声器开关关着（未
            // 确信在家）= 当前无声、脸给扬声
            // 器；否则声音落在本机扬声器、脸给
            // 耳机（点 = 钉耳机，没插着即仅耳
            // 机语义不出声）。
            boolean sc = speakerSwitchClosed(ac);
            int f = sc ? CHIP_FACE_SPEAKER_SILENT
                    : CHIP_FACE_HEADPHONE;
            logChipFace(f, "worn=0 switchClosed="
                    + (sc ? 1 : 0));
            return f;
        } catch (Throwable t) {
            return CHIP_FACE_SPEAKER_SILENT;
        }
    }

    /** v1183: 状态钮脸回执（wei 验脸对账用，
     *  只加日志不改行为）：脸与所依据的原始
     *  料摘要一行；同一（脸＋原始料）组合连续
     *  重复只打一次，防建片重算刷屏。 */
    private static volatile String sChipFaceLogKey;

    private static void logChipFace(int face,
            String inputs) {
        try {
            String key = face + "|" + inputs;
            if (key.equals(sChipFaceLogKey)) {
                return;
            }
            sChipFaceLogKey = key;
            log("Chip face=" + (face
                    == CHIP_FACE_HEADPHONE
                    ? "headphone"
                    : face == CHIP_FACE_SPEAKER
                            ? "speaker"
                            : "speaker-dim")
                    + " " + inputs);
        } catch (Throwable ignored) {
        }
    }

    /**
     * v1137: 与 effectiveOutlet 同口径的判定，但
     * 把每一步的实据写进 det（手动值 / WiFi 判
     * 定值与 BSSID 尾段 / 坐标路的点与距离 /
     * 最终 why）——交付前由 workerLoop 调，一
     * 条播报一行回执。结论与 effectiveOutlet
     * 逐值一致（v1166 栈）：手动 > 仅耳机播
     * 报（headphone-mode）> 我不要社死位置表
     * （home-speaker / away-headphone）> 跟
     * 随系统（auto）。
     */
    static int outletWithDetail(Context ac,
            StringBuilder det) {
        String m = FeatureFlags.voiceOutletManual;
        det.append("manual=").append(m == null
                || m.isEmpty() ? "auto" : m);
        if ("speaker".equals(m)) {
            det.append(" why=manual");
            return OUTLET_SPEAKER;
        }
        if ("headphone".equals(m)) {
            det.append(" why=manual");
            return OUTLET_HEADPHONE;
        }
        // v1166 优先级改版（wei 改定，栈同
        // effectiveOutlet）：仅耳机播报先于位
        // 置表——开着就是全程耳机口径，社死
        // 开、判定在家也不改（why=headphone-
        // mode，压过位置表）。
        if (FeatureFlags.voiceHeadphoneOnly) {
            det.append(" why=headphone-mode");
            return OUTLET_HEADPHONE;
        }
        if (!FeatureFlags.voiceHomeSpeaker) {
            // 社死关 + 仅耳机关 → 跟随系统
            // （why=auto，本函数的 HEADPHONE
            // 返回值是 v1137 自动路的耳机优先
            // 口径、交付腿无耳机设备时回落系统
            // 扬声器）。
            det.append(" homeSpeaker=off why=auto");
            return OUTLET_HEADPHONE;
        }
        // v1146: 社死位置表（仅耳机关时才轮
        // 到）问证据制三态判定（与播报门同一
        // 本账；v1166 起判定经 verdictRouted
        // 在通知监听进程现算，vd 带 ev 逐组投
        // 票 + verdict + vsrc/age 自证）：确信
        // 在家 → 扬声器（home-speaker）；确信
        // 出门 → 耳机（away-headphone）；不确
        // 定 → 不钉家、照旧耳机优先口径（交
        // 付腿无耳机时回落系统扬声器）。
        StringBuilder vd = new StringBuilder();
        int v = verdictRouted(ac, "home", vd);
        det.append(vd);
        if (v == HOME_VERDICT_HOME) {
            det.append(" why=home-speaker");
            return OUTLET_SPEAKER;
        }
        det.append(" why=away-headphone");
        return OUTLET_HEADPHONE;
    }

    /** v1137: 内置扬声器设备（出口钉扬声器时
     * 给自有播放轨道设 preferred device 用）；
     * 找不到返回 null（调用方不钉、照旧播并在
     * 回执里留痕）。 */
    static android.media.AudioDeviceInfo
            builtinSpeakerDevice(Context ac) {
        try {
            AudioManager am = (AudioManager) ac
                    .getSystemService(
                            Context.AUDIO_SERVICE);
            if (am == null) {
                return null;
            }
            android.media.AudioDeviceInfo[] devs =
                    am.getDevices(
                            AudioManager
                                    .GET_DEVICES_OUTPUTS);
            if (devs != null) {
                for (android.media.AudioDeviceInfo d
                        : devs) {
                    if (d != null && d.isSink()
                            && d.getType()
                                    == android.media
                                            .AudioDeviceInfo
                                            .TYPE_BUILTIN_SPEAKER) {
                        return d;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * v1091: 出口手动选择落盘 + 收敛（写 prefs
     * 字符串 + SettingsStore 镜像 + FEATURE_
     * TOGGLE 广播带 pos extra，各进程
     * FeatureFlags 跟着翻）。收编 v1089 的
     * setHomeSuppress——压制布尔整套退役，只
     * 剩本键一套状态。why 只进日志锚区分来源
     * （panel chip / settings change）。
     */
    public static void setVoiceOutletManual(
            Context ac, String outlet, String why) {
        String v = FeatureFlags
                .parseVoiceOutletManual(outlet);
        FeatureFlags.voiceOutletManual = v;
        try {
            ac.getSharedPreferences(
                    "flymebobo_features", 0).edit()
                    .putString("voiceOutletManual",
                            v)
                    .commit();
            SettingsStore.saveAll(ac);
            Intent intent = new Intent(
                    NotificationService
                            .ACTION_FEATURE_TOGGLE);
            intent.putExtra("key",
                    "voiceOutletManual");
            intent.putExtra("pos", v);
            ac.sendBroadcast(intent);
        } catch (Throwable ignored) {
        }
        log("Voice outlet manual -> "
                + (v.isEmpty() ? "auto" : v)
                + " (" + why + ")");
    }

    /** v1086: 当前连着的 WiFi 的 BSSID（小
     * 写）；没连/读不到/被系统打码返回 null。
     * 只读连接状态、不扫描周边。 */
    private static String currentWifiBssid(
            Context ac) {
        try {
            android.net.wifi.WifiManager wm =
                    (android.net.wifi.WifiManager) ac
                            .getApplicationContext()
                            .getSystemService(
                                    Context.WIFI_SERVICE);
            if (wm == null) {
                return null;
            }
            android.net.wifi.WifiInfo wi =
                    wm.getConnectionInfo();
            if (wi == null
                    || wi.getNetworkId() == -1) {
                return null;
            }
            String b = wi.getBSSID();
            if (b == null) {
                return null;
            }
            b = b.trim().toLowerCase(
                    java.util.Locale.US);
            if (b.isEmpty()
                    || b.equals("02:00:00:00:00:00")) {
                return null;
            }
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1086: flymebobo_places 台账读取（与
     * learnedPlaces 同款跨进程读法：先
     * createPackageContext 兜底拿 App 的
     * prefs）。
     * v1168: 本方法是这本账的**唯一共用入口**
     * ——当时登记账（Man* 键）读写三方（本
     * 类 / MemoryActivity / MainActivity）
     * 一律走它，禁止再各自 getShared-
     * Preferences 直读。v1169 续：真机实
     * 证统一入口后读侧快照仍旧（数据在盘、
     * 内存视图不刷新），Man* 键的**读**改
     * 走 ManRegFile 文件直读。v1170 终局：
     * Man* 键整组迁册 flymebobo_manreg
     * （旧册被其他写者整表回写冲键），读
     * 写都不再经本入口，本入口只余 places
     * 本册的写侧与非 Man* 键的读。病灶查实（wei 真机 v1167）：写侧
     * registerPlaceEnv 走本入口（包 Context
     * 分区）commit 落盘，记忆本读的是同分区
     * 视图、显示正常；数据页 manRegLineText
     * 用 Activity 自身 Context 直读——另一分
     * 区的内存快照，ManRegAt 恒缺失 → 恒显
     * 「未登记」（文件名/键名两边逐字一致、
     * 清单无 android:process 隔离，唯一不对
     * 称点就是访问入口）。与 v1166 查明的
     * 「placesPrefs 分区缓存后写不可见」同族。 */
    public static android.content.SharedPreferences
            placesPrefs(Context ac) {
        try {
            Context pc = ac;
            try {
                Context pkg = ac.createPackageContext(
                        "com.chenan.flymebobo",
                        Context.CONTEXT_IGNORE_SECURITY);
                if (pkg != null) {
                    pc = pkg;
                }
            } catch (Throwable ignored) {
            }
            return pc.getSharedPreferences(
                    "flymebobo_places",
                    Context.MODE_PRIVATE);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * v1030: 读学到的地点（只读、不动学习逻
     * 辑）。坐标账在 flymebobo_places（位置采样
     * samplePlace 落的：homeKey/homeText + 样本
     * 账 samples + 按点地名缓存 geo:&lt;点&gt;）
     * ——这本账正是喂记忆本 ai_memory.json 位置
     * 组的同一份学习结果（记忆本里只有地名文
     * 字、没有坐标，判距只能读这本）。跨进程走
     * AppRules 同款 createPackageContext 兜底。
     * 家排第一（同时命中家和常用位置时报家）；
     * 常用位置 = 样本里出现 ≥3 次的点（与学家
     * 的 ≥3 次门槛同口径），家除外，最多再收
     * 8 个。
     */
    private static double[][] learnedPlaces(
            Context ac) {
        long now = System.currentTimeMillis();
        if (now - placesCacheAt < 5L * 60000L) {
            return placesCache;
        }
        synchronized (PLACES_LOCK) {
            if (now - placesCacheAt < 5L * 60000L) {
                return placesCache;
            }
            java.util.List<double[]> coords =
                    new java.util.ArrayList<>();
            java.util.List<String> names =
                    new java.util.ArrayList<>();
            try {
                Context pc = ac;
                try {
                    Context pkg = ac
                            .createPackageContext(
                                    "com.chenan.flymebobo",
                                    Context
                                    .CONTEXT_IGNORE_SECURITY);
                    if (pkg != null) {
                        pc = pkg;
                    }
                } catch (Throwable ignored) {
                }
                android.content.SharedPreferences sp =
                        pc.getSharedPreferences(
                                "flymebobo_places",
                                Context.MODE_PRIVATE);
                String homeKey = sp.getString(
                        "homeKey", "");
                double[] home = parsePlaceKey(homeKey);
                if (home != null) {
                    String ht = sp.getString(
                            "homeText", "");
                    coords.add(home);
                    names.add(ht == null
                            || ht.isEmpty()
                            ? "家" : ht);
                }
                org.json.JSONArray arr =
                        new org.json.JSONArray(
                                sp.getString("samples",
                                        "[]"));
                java.util.Map<String, Integer> counts =
                        new java.util.HashMap<>();
                for (int i = 0; i < arr.length();
                        i++) {
                    org.json.JSONObject o =
                            arr.optJSONObject(i);
                    if (o == null) {
                        continue;
                    }
                    String k = o.optString("k", "");
                    if (k.isEmpty()
                            || k.equals(homeKey)) {
                        continue;
                    }
                    Integer n = counts.get(k);
                    counts.put(k, n == null
                            ? 1 : n + 1);
                }
                for (java.util.Map.Entry<String,
                        Integer> e
                        : counts.entrySet()) {
                    if (e.getValue() < 3
                            || coords.size() >= 9) {
                        continue;
                    }
                    double[] ll = parsePlaceKey(
                            e.getKey());
                    if (ll == null) {
                        continue;
                    }
                    String nm = sp.getString(
                            "geo:" + e.getKey(), "");
                    coords.add(ll);
                    names.add(nm == null
                            || nm.isEmpty()
                            ? "常用位置" : nm);
                }
            } catch (Throwable ignored) {
            }
            placesCache = coords.toArray(
                    new double[coords.size()][]);
            placesNames = names.toArray(
                    new String[names.size()]);
            placesCacheAt = now;
            return placesCache;
        }
    }

    /** 样本账的点键 "lat,lon"（3 位小数网格）。 */
    private static double[] parsePlaceKey(
            String key) {
        try {
            if (key == null) {
                return null;
            }
            String[] parts = key.split(",");
            if (parts.length != 2) {
                return null;
            }
            double la = Double.parseDouble(
                    parts[0].trim());
            double lo = Double.parseDouble(
                    parts[1].trim());
            if (Math.abs(la) > 90
                    || Math.abs(lo) > 180
                    || (la == 0 && lo == 0)) {
                return null;
            }
            return new double[]{la, lo};
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * v1030: 当刻定位——last-known 三个
     * provider 按精度择优（v1135 精确口径；与 samplePlace /
     * MorningReceiver.freshLocation 第一阶段同
     * 通道），但新鲜度门槛收紧到 3 小时：播报门
     * 判的是「现在在不在」，天气肯用的 24 小时
     * 旧点不够格。精度自报 >1km 的点当没取到。
     * 没权限 / 没点 / 太旧一律 null。
     */
    private static android.location.Location
            currentPreciseFix(Context ac) {
        try {
            if (ac.checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_FINE_LOCATION)
                    != android.content.pm.PackageManager
                            .PERMISSION_GRANTED
                    && ac.checkSelfPermission(
                            android.Manifest.permission
                                    .ACCESS_COARSE_LOCATION)
                            != android.content.pm
                                    .PackageManager
                                    .PERMISSION_GRANTED) {
                return null;
            }
            android.location.LocationManager lm =
                    (android.location.LocationManager)
                            ac.getSystemService(
                                    Context.LOCATION_SERVICE);
            if (lm == null) {
                return null;
            }
            // v1135: GPS 优先序、按精度择优（相同
            // 取最新）；只给大概权限时网络点照常入
            // 选，下方 3h / >1km 门槛不变。
            // v1137: 纯精度择优有个实锤坑——3 小时
            // 内别处的旧 GPS 点（自报精度小）会压
            // 过刚到手的新鲜网络点（精度差一截），
            // 距离拿旧位置算、人在家也判不在。改两
            // 层选点：≤30 分钟的新鲜层先行（层内仍
            // 精度择优），新鲜层为空才落回 3 小时
            // 内的精度择优（旧口径）；>1km 的点两
            // 层都不入选（原在选后一并判，提前到
            // 选点内、结论不变）。
            String[] providers = {
                    android.location.LocationManager
                            .GPS_PROVIDER,
                    android.location.LocationManager
                            .NETWORK_PROVIDER,
                    android.location.LocationManager
                            .PASSIVE_PROVIDER};
            long nowMs = System.currentTimeMillis();
            android.location.Location bestFresh =
                    null;
            android.location.Location bestAny = null;
            for (String pr : providers) {
                try {
                    android.location.Location l =
                            lm.getLastKnownLocation(pr);
                    if (l == null || (l.hasAccuracy()
                            && l.getAccuracy() > 1000f)) {
                        continue;
                    }
                    if (bestAny == null
                            || MorningReceiver.accOf(l)
                                    < MorningReceiver
                                            .accOf(bestAny)
                            || (MorningReceiver.accOf(l)
                                    == MorningReceiver
                                            .accOf(bestAny)
                                    && l.getTime()
                                            > bestAny
                                                    .getTime())) {
                        bestAny = l;
                    }
                    if (nowMs - l.getTime()
                            <= 30L * 60000L
                            && (bestFresh == null
                                    || MorningReceiver
                                            .accOf(l)
                                            < MorningReceiver
                                                    .accOf(bestFresh)
                                    || (MorningReceiver
                                            .accOf(l)
                                            == MorningReceiver
                                                    .accOf(bestFresh)
                                            && l.getTime()
                                                    > bestFresh
                                                            .getTime()))) {
                        bestFresh = l;
                    }
                } catch (Throwable ignored) {
                }
            }
            android.location.Location best =
                    bestFresh != null ? bestFresh
                            : bestAny;
            if (best == null) {
                return null;
            }
            if (System.currentTimeMillis()
                    - best.getTime()
                    > 3L * 3600000L) {
                return null;
            }
            if (best.hasAccuracy()
                    && best.getAccuracy() > 1000f) {
                return null;
            }
            return best;
        } catch (Throwable t) {
            return null;
        }
    }

    // ---- v1178: 发声通道测试反馈（设置页「发
    // 声测试」）----
    // 测试入口在调 speak()/各试听入口前把通道
    // tag 放进 TEST_TAG（同线程同步穿过入队
    // 门）：被门拦下时由 reportTestBlock 当场
    // 回结果；入队成功则 tag 转存 Item.testTag，
    // workerLoop 交付后回最终结果（走哪条腿、
    // 哪个出口）。生产路径从不置 TEST_TAG，所
    // 有钩子恒为空转，生产行为一字不变。
    private static final ThreadLocal<String>
            TEST_TAG = new ThreadLocal<>();

    static void beginTestTag(String tag) {
        if (tag != null) {
            TEST_TAG.set(tag);
        }
    }

    static void endTestTag() {
        TEST_TAG.remove();
    }

    /** v1260: 诊断测试开关「解除拦截（测试）」的
     * 透传标记（与 TEST_TAG 同形、同线程同步穿过
     * 入队门）：只由诊断页各测试入口置位——发声
     * 测试（runChannelTest）、到家提醒测试
     * （testHomeRemind）、心语/今日心语/场景测试
     * （XposedEntry 收广播 extra 后置位）。置位
     * 时临时静默门放行（出声漏斗里与安静时段同族
     * 的交付侧静默闸）；场景门、锁屏门、耳机门、
     * 出声范围开关、播报总开关一律不动。生产路径
     * 从不置位，行为一字不变。 */
    private static final ThreadLocal<Boolean>
            TEST_BYPASS_GATES = new ThreadLocal<>();

    static void beginTestBypass() {
        TEST_BYPASS_GATES.set(Boolean.TRUE);
    }

    static void endTestBypass() {
        TEST_BYPASS_GATES.remove();
    }

    static boolean testBypassOn() {
        return TEST_BYPASS_GATES.get() != null;
    }

    /** 测试结果回执：落日志一行 + 广播回 App
     * 进程（MainActivity 反馈行收下记账刷新）。 */
    static void reportTestResult(Context ctx,
            String tag, boolean ok, String detail) {
        if (tag == null) {
            return;
        }
        // v1210: 到家测试附带人话（念的心语句/
        // 编不出走固定句原因）拼进最终反馈行。
        if (homeGreetTestNote != null
                && tag.equals(homeGreetTestNoteTag)
                && detail != null
                && !detail.contains("现编问候中")) {
            detail = detail + "；"
                    + homeGreetTestNote;
            homeGreetTestNote = null;
            homeGreetTestNoteTag = null;
        }
        log("Voice test-result tag=" + tag
                + " ok=" + ok + " detail=" + detail);
        // v1272: 结果先落 testfb 账本再发广播——
        // MainActivity 在 onPause 会注销接收器，
        // 结果若在页面不在前台时到，广播没人接
        // 就丢了；落盘后 onResume 的
        // refreshVoiceTestFbLines() 能回填，行
        // 不再停在「等待结果…」。
        try {
            Context c0 = ctx != null ? ctx : appCtx;
            if (c0 != null) {
                c0.getSharedPreferences(
                        "flymebobo_testfb",
                        android.content.Context.MODE_PRIVATE)
                        .edit()
                        .putString(tag + "_detail",
                                detail == null ? "" : detail)
                        .putBoolean(tag + "_ok", ok)
                        .putLong(tag + "_at",
                                System.currentTimeMillis())
                        .apply();
            }
        } catch (Throwable t) {
            log("Voice test-result persist fail " + t);
        }
        try {
            Context c = ctx != null ? ctx : appCtx;
            if (c == null) {
                return;
            }
            Intent it = new Intent(
                    ACTION_VOICE_TEST_RESULT);
            it.setPackage("com.chenan.flymebobo");
            it.putExtra("tag", tag);
            it.putExtra("ok", ok);
            it.putExtra("detail",
                    detail == null ? "" : detail);
            it.putExtra("at",
                    System.currentTimeMillis());
            c.sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    /** 入队门拦下测试条目时回结果（无测试在场
     * 时空转）。 */
    private static void reportTestBlock(
            String detail) {
        String tag = TEST_TAG.get();
        if (tag != null) {
            reportTestResult(appCtx, tag, false,
                    detail);
        }
    }

    private static String testLegName(String via) {
        if (via == null) {
            return "未知";
        }
        if (via.startsWith("borrow")) {
            return "借道";
        }
        if (via.startsWith("ownkey")) {
            return "自带 Key";
        }
        if (via.startsWith("primary")) {
            return "主设备委托";
        }
        if (via.startsWith("system")) {
            return "系统 TTS";
        }
        return via;
    }

    // v1179: 最近一条播报的实测路由（devDesc
    // 串，如 builtin-speaker/…、bt-a2dp/…）——
    // 由各交付腿在播放时回填（logPlayReceipt /
    // playPcmFile / 系统文件路），workerLoop 每
    // 条交付前清零。测试反馈与快照的「出口」一
    // 律以它为准；系统引擎腿在本进程外播放、无
    // 实测可填，反馈如实写「路由未测」。
    private static volatile String lastPlayRouted =
            "";

    /** v1179: 实测路由 → 快照出口词（speaker/
     * headphone）；测不到返回 null（不动快照）。 */
    private static String routedSnapOutlet(
            String routed) {
        if (routed == null || routed.isEmpty()
                || "none".equals(routed)) {
            return null;
        }
        if (routed.startsWith("builtin-speaker")) {
            return "speaker";
        }
        if (routed.startsWith("bt-")
                || routed.startsWith("ble-")
                || routed.startsWith("wired-")
                || routed.startsWith("usb-")
                || routed.startsWith(
                        "builtin-earpiece")) {
            return "headphone";
        }
        return null;
    }

    /** v1179: 实测路由 → 反馈行人话（带「实测」
     * 标注，与决策标签彻底分家）。 */
    private static String routedOutletText(
            String via) {
        String r = lastPlayRouted;
        if (r != null && !r.isEmpty()
                && !"none".equals(r)) {
            if (r.startsWith("builtin-speaker")) {
                return "内置扬声器（实测路由）";
            }
            if (r.startsWith("builtin-earpiece")) {
                return "听筒（实测路由）";
            }
            if (r.startsWith("bt-")
                    || r.startsWith("ble-")) {
                return "蓝牙耳机（实测路由）";
            }
            if (r.startsWith("wired-")
                    || r.startsWith("usb-")) {
                return "有线耳机（实测路由）";
            }
            return r + "（实测路由）";
        }
        if (via != null && via.startsWith(
                "system")) {
            return "系统引擎（路由未测）";
        }
        return "未知（路由未测）";
    }

    /** 交付后组测试反馈文案（v1179: 出口一律
     * 报实测路由，不再报决策标签——v1178 真机
     * 实证决策 headphone 时声音实际出扬声器、
     * 反馈却写「出口 耳机」，回执与现实不符的
     * 病在此收口）。 */
    private static String testViaDetail(Item it,
            String via) {
        if (via == null || "none".equals(via)) {
            return "没出声：委托/借道/自带 Key/系"
                    + "统腿都没走通（详情见日志）";
        }
        String outText = routedOutletText(via);
        StringBuilder sb = new StringBuilder(
                "已出声：走" + testLegName(via)
                        + "腿 · 出口" + outText);
        if (it.ownKeyOnly
                && via.startsWith("system")) {
            sb.append("（自带 Key 腿失败");
            if (!it.ownKeyFailWhy.isEmpty()) {
                sb.append("：").append(
                        it.ownKeyFailWhy);
            }
            sb.append("，回落系统腿）");
        }
        if (it.primaryTest
                && !via.startsWith("primary")) {
            sb.append("（主设备委托未成，回落此腿）");
        }
        return sb.toString();
    }

    /** 唯一入口：BubbleWindow 各节点事件处调用。 */
    /** v1354: 面板打开——立刻停掉正在念的、清掉排队
     *  的（BubbleWindow 在面板真挂上时调，与 light-
     *  PanelAdded 同点；面板没真挂上的早退路不调）。
     *  正在播的各腿按代次中途停（借道腿断 SSE＋停轨、
     *  自带 Key／主设备腿分片等闩见代次变、系统腿停引
     *  擎＋放闩），排队的当场清掉——关面板后不补念。
     *  现有各门（总开关／范围／锁屏／耳机／静默／场
     *  景）一字不动，本门是新增的一道、不替任何门。 */
    public static void onPanelOpened() {
        sPanelOpen = true;
        sPanelStopSeq++;
        int dropped = QUEUE.size();
        QUEUE.clear();
        AicyDirectTts.requestStop();
        TextToSpeech engine = tts;
        if (engine != null) {
            try {
                engine.stop();
            } catch (Throwable ignored) {
            }
        }
        android.media.MediaPlayer mp = sCurrentSysMp;
        if (mp != null) {
            try {
                mp.stop();
            } catch (Throwable ignored) {
            }
        }
        // 系统腿 utterance 闩：engine.stop() 后 onDone
        // 未必回调——在途闩都放掉，deliverSystemSpeak
        // 不卡满上限才回（返回前再按代次判停、不记成
        // 念完）；自带 Key／主设备腿的等闩不放（放了
        // 会让它们接着去播 PCM），那两处改分片等、
        // 见代次变自停。
        for (CountDownLatch l : UTTER_LATCHES.values()) {
            l.countDown();
        }
        log("Voice panel-open stop seq=" + sPanelStopSeq
                + " dropped=" + dropped);
    }

    /** v1354: 面板关了——只放行关后新来的播报（Bubble-
     *  Window 在面板真摘窗时调；断掉的和面板开着时来
     *  的在 onPanelOpened 时已经清掉／停掉，这里不补
     *  任何东西）。 */
    public static void onPanelClosed() {
        sPanelOpen = false;
        log("Voice panel-closed seq=" + sPanelStopSeq);
    }

    /** v1354: 分片等闩——每 200ms 醒一次对面板停播
     *  代次；代次变了即停。@return 0=闩放了，1=超时，
     *  2=被面板停播打断。 */
    private static int awaitPanelAware(
            CountDownLatch latch, long waitMs,
            long seq0) {
        long deadline = System.currentTimeMillis()
                + waitMs;
        try {
            while (true) {
                long left = deadline
                        - System.currentTimeMillis();
                if (left <= 0) {
                    return latch.getCount() == 0
                            ? 0 : 1;
                }
                if (latch.await(Math.min(200L, left),
                        TimeUnit.MILLISECONDS)) {
                    return 0;
                }
                if (sPanelStopSeq != seq0) {
                    return 2;
                }
            }
        } catch (InterruptedException e) {
            return sPanelStopSeq != seq0 ? 2 : 1;
        }
    }

    public static void speak(Context ctx, int node,
            String text) {
        speak(ctx, node, text, null);
    }

    /** v1058: 带源通知的入口——到达/消息节点的调
     *  用点把源 NotifData 一并递进来，临时静默门
     *  按它在画面侧的结论判（见 tempSilenceGate-
     *  Pass）；其余节点走三参版（src=null）。漏斗
     *  本体与三参版共用，就是下面这一份。 */
    public static void speak(Context ctx, int node,
            String text, NotifData src) {
        try {
            if (ctx == null || text == null) {
                return;
            }
            // v994: appCtx 提前赋值——后面的门日志要
            // 靠它走中继，门关着时也得落得出去。
            Context ac0 = ctx.getApplicationContext();
            appCtx = ac0 != null ? ac0 : ctx;
            // v996: token 接收器提前在此注册（v995
            // 只在 deliverDirect 里懒注册——进程起来
            // 后第一条播报之前 Aicy 推来的证全落在
            // 空处，02:13 两推无 updated 实锤）。
            ensureTokenReceiver(appCtx);
            if (!FeatureFlags.voiceAnnounce) {
                gateLogOnce("master:" + node,
                        "Voice gate master-off node="
                                + nodeName(node));
                reportTestBlock("没出声：播报总开"
                        + "关是关的");
                return;
            }
            if (!scopeOn(node)) {
                gateLogOnce("scope:" + node,
                        "Voice gate scope-off node="
                                + nodeName(node));
                reportTestBlock("没出声：本通道的"
                        + "播报范围开关是关的");
                return;
            }
            // v1248: 声音侧心语小类出声开关
            // （voiceCls_<小类>，默认全开）——只管该
            // 小类出不出声，不管生不生成。节点映射：
            // 摘要→summary、今日心语→chat、早报→
            // morning、到家问候→home；NUDGE 是共用
            // 节点（场景/巡检/下班/恶劣天气/待办 AI
            // 档），在触发侧 BubbleWindow.onScene-
            // Nudge 按 kind 拦，这里不拦。
            // v1249: scopeOn 已不再拦 SUMMARY/TODAY/
            // MORNING（合进 voiceCls_*），这里是这
            // 三个节点的唯一出声门。
            // v1254: voiceCls_* 8 键合进 voiceXinyu／
            // voiceSummary（心语发声／摘要发声，两键
            // 同级、各管各的节点），这里仍是这三个
            // 节点的唯一出声门。
            if (!voiceClsSpeakOn(node)) {
                gateLogOnce("voiceCls:" + node,
                        "Voice gate voiceCls-off node="
                                + nodeName(node));
                return;
            }
            String clean = text.replace('\n', ' ')
                    .replace('\r', ' ').trim();
            if (clean.isEmpty()) {
                return;
            }
            // v1226 wei 定：早报播报不设长度限制——
            // NODE_MORNING 长文本按句分片（每片
            // ≤160 字）顺序念完，不截断；其余节点
            // 照旧 180 字截断。
            java.util.List<String> chunks = null;
            if (clean.length() > MAX_SPEAK_CHARS) {
                if (node == NODE_MORNING) {
                    chunks = splitSpeakChunks(clean);
                } else {
                    clean = clean.substring(0,
                            MAX_SPEAK_CHARS);
                }
            }
            // 红线：验证码永不播报（整条丢弃，不截断
            // 偷念前半句）。v1096: 隐秘开关「验证码
            // 播报」开时本红线整条让位。v1155: wei
            // 改定——功能行开关整行摘除，启停直接跟
            // 安全开关。v1358: 安全开关取消，启停只
            // 跟验证码播报开关：开 = 让位、验证码与
            // 普通通知完全同等待遇走全管线；关 = 红
            // 线照旧整条丢弃。
            if (chunks != null
                    && !FeatureFlags.readVcode) {
                // 分片时验证码红线只丢命中的那一片，
                // 不整条早报陪葬。
                java.util.List<String> kept =
                        new java.util.ArrayList<>();
                for (String c : chunks) {
                    if (!containsVcode(c)) {
                        kept.add(c);
                    }
                }
                if (kept.isEmpty()) {
                    log("Voice drop vcode node="
                            + nodeName(node));
                    return;
                }
                chunks = kept;
            }
            if (chunks == null
                    && !FeatureFlags.readVcode
                    && containsVcode(clean)) {
                log("Voice drop vcode node="
                        + nodeName(node));
                reportTestBlock("没出声：文案被验"
                        + "证码红线拦下（验证码播报关）");
                return;
            }
            Context ac = appCtx;
            // 锁屏门：关着且锁屏中——不念、不排队补。
            if (!FeatureFlags.voiceLockScreen
                    && PrivacyMask.isLocked(ac)) {
                log("Voice drop locked node="
                        + nodeName(node));
                reportTestBlock("没出声：锁屏门拦"
                        + "下（锁屏播报关着、当前锁屏"
                        + "中）");
                return;
            }
            // v1354: 面板门——面板开着：不念、不排队
            // 补（与锁屏门同口径；被本门丢的条目不占
            // 去重名额，关面板后同文再来仍可念）。
            if (sPanelOpen) {
                log("Voice drop panel-open node="
                        + nodeName(node));
                reportTestBlock("没出声：面板开着，"
                        + "播报已暂停");
                return;
            }
            // v1029: 耳机门（与锁屏门同层、去重之
            // 前——被耳机门丢的条目不占去重名额，
            // 戴上耳机后同文再来仍可念）。
            if (!headphoneGatePass(ac, node)) {
                reportTestBlock(gateBlockFeedback(
                        "没出声：耳机门拦下（当前出"
                                + "口判定未放行）"));
                return;
            }
            // v1058: 临时静默门（与耳机门同层、去重
            // 之前——被本门丢的条目同样不占去重名
            // 额，静默解除后同文再来仍可念）。判定
            // 借画面侧同一本账，见 tempSilenceGate-
            // Pass。
            if (!tempSilenceGatePass(ac, node, src)) {
                log("Voice gate temp-silence drop node="
                        + nodeName(node));
                reportTestBlock("没出声：被临时静"
                        + "默拦下");
                return;
            }
            // v1193: 场景门（wei 15:33 总闸，与静默门
            // 同层、排其后——静默的既有结论不因本门
            // 改变）：场景中除突破外一律不出声，判定
            // 见 sceneGatePass。
            if (!sceneGatePass(ac, node, src)) {
                log("Voice scene-block node="
                        + nodeName(node));
                reportTestBlock("没出声：场景模式"
                        + "（游戏/影视）中，播报被拦下");
                return;
            }
            // 同文去重：30 秒内同一句只念一次（摘要
            // 重采用、下载完成帧重投这类重复投递在此
            // 收口）。
            long now = System.currentTimeMillis();
            Long last = RECENT.get(clean);
            if (TEST_TAG.get() == null
                    && last != null
                    && now - last.longValue()
                            < DEDUPE_WINDOW_MS) {
                log("Voice drop dup node="
                        + nodeName(node));
                reportTestBlock("没出声：被同文去"
                        + "重拦下（30 秒内念过同一句）");
                return;
            }
            RECENT.put(clean, Long.valueOf(now));
            if (RECENT.size() > 32) {
                RECENT.clear();
                RECENT.put(clean, Long.valueOf(now));
            }
            ensureWorker();
            Item ni = new Item(node, clean);
            ni.src = src;
            ni.chunks = chunks;
            // v1178: 测试条目把 tag 带进队列，交
            // 付后回结果（生产恒 null）。
            ni.testTag = TEST_TAG.get();
            if (!QUEUE.offer(ni)) {
                // v1231: 早报独立优先道——队列满时
                // 早报不陪葬，挤掉一条低优先级排队
                // 条目（到家问候/心语/主动提醒/摘
                // 要）给早报让位；其他节点照旧丢。
                boolean seated = false;
                if (node == NODE_MORNING) {
                    for (Item q : QUEUE) {
                        if (q.node == NODE_HOME_REMIND
                                || q.node == NODE_TODAY
                                || q.node == NODE_NUDGE
                                || q.node
                                        == NODE_SUMMARY) {
                            if (QUEUE.remove(q)) {
                                log("Voice morning lane"
                                        + " evict node="
                                        + nodeName(q.node));
                                seated = QUEUE.offer(ni);
                                break;
                            }
                        }
                    }
                }
                if (!seated) {
                    log("Voice drop queue-full node="
                            + nodeName(node));
                    reportTestBlock("没出声：播报队列"
                            + "已满");
                }
            }
        } catch (Throwable t) {
            log("Voice speak gate fail " + t);
        }
    }

    /** v1226: 长文本按句分片（每片 ≤160 字）——
     * 先按句末标点切句、贪心拼片；单句超长硬切。
     * 早报全文+国内热点新闻走此路，不设总长上限。 */
    private static java.util.List<String>
            splitSpeakChunks(String text) {
        java.util.List<String> out =
                new java.util.ArrayList<>();
        StringBuilder cur = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            int j = i;
            while (j < text.length()
                    && "。！？；".indexOf(
                            text.charAt(j)) < 0) {
                j++;
            }
            if (j < text.length()) {
                j++;
            }
            String sent = text.substring(i, j);
            i = j;
            while (sent.length() > 160) {
                if (cur.length() > 0) {
                    out.add(cur.toString());
                    cur.setLength(0);
                }
                out.add(sent.substring(0, 160));
                sent = sent.substring(160);
            }
            if (cur.length() + sent.length() > 160
                    && cur.length() > 0) {
                out.add(cur.toString());
                cur.setLength(0);
            }
            cur.append(sent);
        }
        if (cur.length() > 0) {
            out.add(cur.toString());
        }
        return out;
    }

    /** v1011: 普通通知 app 档（只报来源）的合并入
     *  口（wei 定）：同一应用短时间连来多条，只念
     *  一句计数句、不逐条念。机制（在既有串行队
     *  列内合并）：队列里若已有同包待播的 arrival
     *  条目（还没被工作线程取走），就地计数 +1 并
     *  把文案改写成计数句（v1189 起转告腔「{应用
     *  名}来了 N 条消息」，原「有 N 条新通知」），
     *  不再新增条目；没有待播同包条目才新入队一条
     *  单条句（v1189 起「{应用名}来消息了」，原
     *  「有一条新通知」）。正在念的那条不
     *  追改——之后再来的从新一条重新计数。门与
     *  speak() 同口径：总开关/范围开关/锁屏门照
     *  过；同文去重只作用于新入队的计数句起点
     *  （已入队的合并改写不走去重，否则计数句永
     *  远改不动）。pkgKey 取显示口径包名（推送服
     *  务还原来源后按真来源合并）。v1058: 调用
     *  点把源 NotifData 递进来过临时静默门（与
     *  speak() 同层同口径）；合并改写的是已入队
     *  条目——它入队时已过门，交付前还要再复查
     *  一次，不在此处重判。 */
    public static void speakArrivalMerged(Context ctx,
            String pkgKey, String label, NotifData src) {
        try {
            if (ctx == null || label == null
                    || label.isEmpty()) {
                return;
            }
            Context ac0 = ctx.getApplicationContext();
            appCtx = ac0 != null ? ac0 : ctx;
            ensureTokenReceiver(appCtx);
            if (!FeatureFlags.voiceAnnounce) {
                gateLogOnce("master:" + NODE_ARRIVAL,
                        "Voice gate master-off node="
                                + nodeName(NODE_ARRIVAL));
                reportTestBlock("没出声：播报总开"
                        + "关是关的");
                return;
            }
            if (!scopeOn(NODE_ARRIVAL)) {
                gateLogOnce("scope:" + NODE_ARRIVAL,
                        "Voice gate scope-off node="
                                + nodeName(NODE_ARRIVAL));
                reportTestBlock("没出声：本通道的"
                        + "播报范围开关是关的");
                return;
            }
            if (!FeatureFlags.voiceLockScreen
                    && PrivacyMask.isLocked(appCtx)) {
                log("Voice drop locked node="
                        + nodeName(NODE_ARRIVAL));
                reportTestBlock("没出声：锁屏门拦"
                        + "下（锁屏播报关着、当前锁屏"
                        + "中）");
                return;
            }
            // v1354: 面板门（与 speak() 同层同口径）——
            // 面板开着：不念、不并进、不排队补。
            if (sPanelOpen) {
                log("Voice drop panel-open node="
                        + nodeName(NODE_ARRIVAL));
                reportTestBlock("没出声：面板开着，"
                        + "播报已暂停");
                return;
            }
            // v1029: 耳机门（与 speak() 同层同口径）。
            if (!headphoneGatePass(appCtx, NODE_ARRIVAL)) {
                reportTestBlock(gateBlockFeedback(
                        "没出声：耳机门拦下（当前出"
                                + "口判定未放行）"));
                return;
            }
            // v1058: 临时静默门（与 speak() 同层同
            // 口径，按源通知在画面侧的结论判）。
            if (!tempSilenceGatePass(appCtx,
                    NODE_ARRIVAL, src)) {
                log("Voice gate temp-silence drop node="
                        + nodeName(NODE_ARRIVAL));
                reportTestBlock("没出声：被临时静"
                        + "默拦下");
                return;
            }
            // v1193: 场景门（与 speak() 同层同口径）。
            if (!sceneGatePass(appCtx,
                    NODE_ARRIVAL, src)) {
                log("Voice scene-block node="
                        + nodeName(NODE_ARRIVAL));
                reportTestBlock("没出声：场景模式"
                        + "（游戏/影视）中，播报被拦下");
                return;
            }
            String key = pkgKey == null ? "" : pkgKey;
            synchronized (QUEUE) {
                for (Item it : QUEUE) {
                    if (it.node == NODE_ARRIVAL
                            && key.equals(it.mergeKey)) {
                        it.mergeCount++;
                        // v1189（wei 定）：聚合形换
                        // 转告腔「{app}来了 N 条消
                        // 息」（原「有 N 条新通
                        // 知」）。
                        String merged = label + "来了"
                                + it.mergeCount
                                + "条消息";
                        if (merged.length()
                                > MAX_SPEAK_CHARS) {
                            merged = merged.substring(
                                    0, MAX_SPEAK_CHARS);
                        }
                        it.text = merged;
                        log("Voice arrival merged pkg="
                                + key + " count="
                                + it.mergeCount);
                        // v1178: 测试条目并进既有条
                        // 目时把 tag 寄到那条上，交
                        // 付结果照样回得到。
                        if (it.testTag == null) {
                            it.testTag =
                                    TEST_TAG.get();
                        }
                        return;
                    }
                }
                // v1189（wei 定）：app 档单条形换
                // 转告腔「{app}来消息了」（原「有
                // 一条新通知」）。
                String text = label + "来消息了";
                // 红线同口径兜底（应用名本身不会含
                // 码，形式上仍过一遍）。v1096: 同
                // speak()，隐秘开关开时让位。v1155:
                // 同 speak() 改读安全开关（见上）。
                // v1358: 同 speak() 改读验证码播报
                // 开关（见上）。
                if (!FeatureFlags.readVcode
                        && containsVcode(text)) {
                    log("Voice drop vcode node="
                            + nodeName(NODE_ARRIVAL));
                    reportTestBlock("没出声：文案被"
                            + "验证码红线拦下（验证码播"
                            + "报关）");
                    return;
                }
                long now = System.currentTimeMillis();
                Long last = RECENT.get(text);
                if (last != null
                        && now - last.longValue()
                                < DEDUPE_WINDOW_MS) {
                    log("Voice drop dup node="
                            + nodeName(NODE_ARRIVAL));
                    reportTestBlock("没出声：被同文"
                            + "去重拦下（30 秒内念过同"
                            + "一句）");
                    return;
                }
                RECENT.put(text, Long.valueOf(now));
                if (RECENT.size() > 32) {
                    RECENT.clear();
                    RECENT.put(text, Long.valueOf(now));
                }
                ensureWorker();
                Item ni = new Item(NODE_ARRIVAL, text);
                ni.mergeKey = key;
                ni.mergeCount = 1;
                ni.src = src;
                ni.testTag = TEST_TAG.get();
                if (!QUEUE.offer(ni)) {
                    log("Voice drop queue-full node="
                            + nodeName(NODE_ARRIVAL));
                    reportTestBlock("没出声：播报队"
                            + "列已满");
                }
            }
        } catch (Throwable t) {
            log("Voice speak gate fail " + t);
        }
    }

    /** v1189: 用户在「AI 形象」里设的称谓
     * （callname.txt 镜像，源头 flymebobo_ai 的
     * aiSummaryCallName，MainActivity 写、此处
     * 读；与旧 NS summaryCallName 同法）。空 =
     * 没设。 */
    private static String callName() {
        try {
            java.io.File f = new java.io.File(
                    SettingsStore.DIR_PUBLIC
                            + "/callname.txt");
            if (!f.exists()) {
                return "";
            }
            java.io.FileInputStream in =
                    new java.io.FileInputStream(f);
            byte[] buf = new byte[256];
            int n = in.read(buf);
            in.close();
            return n > 0 ? new String(buf, 0, n,
                    "UTF-8").trim() : "";
        } catch (Throwable t) {
            return "";
        }
    }

    /** v1189: 出声文本加称谓（wei 定：设了称谓
     * 就全部播报都带）——称谓非空时句首拼
     * 「{称谓}，」；原文已以该称谓开头（其后容
     * 忍 、，：:；;！!？? 与空白）不叠加第二个
     * （AI 文案可能已带：提示词侧 v1189 起不再
     * 要求带称呼，此守卫作双保险保留）。称谓为
     * 空原样返回、行为与旧版逐字一致。只在交付
     * 点对出声文本用：it.text 原文不动——30 秒
     * 同文去重（入队侧按原文）、各回执的原文记
     * 录、药丸/面板显示全不受影响。 */
    private static String spokenWithCallName(
            String text) {
        if (text == null) {
            return null;
        }
        String cn = callName();
        if (cn.isEmpty()) {
            return text;
        }
        if (text.startsWith(cn)) {
            if (text.length() == cn.length()) {
                return text;
            }
            char c = text.charAt(cn.length());
            if (c == '、' || c == '，' || c == ','
                    || c == '：' || c == ':'
                    || c == '；' || c == ';'
                    || c == '！' || c == '!'
                    || c == '？' || c == '?'
                    || c == ' ' || c == '　') {
                return text;
            }
        }
        return cn + "，" + text;
    }

    private static void ensureWorker() {
        if (workerStarted) {
            return;
        }
        synchronized (VoiceAnnouncer.class) {
            if (workerStarted) {
                return;
            }
            workerStarted = true;
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    workerLoop();
                }
            }, "voice-announcer");
            t.setDaemon(true);
            t.start();
        }
    }

    private static void workerLoop() {
        while (true) {
            Item it;
            try {
                it = QUEUE.take();
                // v1231: 早报优先道——队首是低优先
                // 级条目而早报已在队里时，早报先播
                // （不被心语/摘要/问候拖累；到达/
                // 消息/来电不让位）。
                if (it.node == NODE_HOME_REMIND
                        || it.node == NODE_TODAY
                        || it.node == NODE_NUDGE
                        || it.node == NODE_SUMMARY) {
                    for (Item q : QUEUE) {
                        if (q.node == NODE_MORNING
                                && QUEUE.remove(q)) {
                            QUEUE.offer(it);
                            log("Voice morning lane"
                                    + " ahead of node="
                                    + nodeName(it.node));
                            it = q;
                            break;
                        }
                    }
                }
                // v1230 wei 定：到家问候最低优先级、
                // 禁止打扰其他——队列里还有其他播
                // 报时问候让位到队尾，不打断正在播
                // 的（串行 worker 本就不打断）、也
                // 不挡后面排队的早报等播报。
                int yields = 0;
                while (it.node == NODE_HOME_REMIND
                        && yields < 8) {
                    boolean others = false;
                    for (Item q : QUEUE) {
                        if (q.node
                                != NODE_HOME_REMIND) {
                            others = true;
                            break;
                        }
                    }
                    if (!others) {
                        break;
                    }
                    QUEUE.offer(it);
                    log("Voice home remind yield"
                            + " queue=" + QUEUE.size());
                    it = QUEUE.take();
                    yields++;
                }
            } catch (InterruptedException e) {
                continue;
            }
            // v1000: 全进程唯一交付线程——任何一条的
            // deliver 都在这里串行跑完才取下一条，
            // 「播完才推进」的根在这里（试听 v1000
            // 起同走本队列，不再单开线程并发交付）。
            // v1029: 耳机门交付前复查——入队时戴着、
            // 排队期间拔了耳机的，真正出声时再查一
            // 次、别播了（试听不受门控，headphone-
            // GatePass 对 NODE_TEST 恒放行）。
            // v1030: 同一道门里含熟地方破例复判——
            // 排队期间走出家门的，这次复查不在熟地
            // 方又没耳机，照旧弃播。
            if (appCtx != null
                    && !headphoneGatePass(appCtx,
                            it.node)) {
                // v1178: 测试条目被交付前复查拦下
                // 要回结果（生产条目恒无 tag）。
                if (it.testTag != null) {
                    reportTestResult(appCtx,
                            it.testTag, false,
                            gateBlockFeedback(
                                    "没出声：交付前耳"
                                            + "机门复查"
                                            + "拦下"));
                }
                continue;
            }
            // v1058: 临时静默门交付前复查——入队时
            // 静默还没开、排队期间被开启的，真正出
            // 声时再问一次同一本账（判定与入队门同
            // 函数、同源通知），别播了。
            if (appCtx != null
                    && !tempSilenceGatePass(appCtx,
                            it.node, it.src)) {
                log("Voice gate temp-silence drop"
                        + " (at delivery) node="
                        + nodeName(it.node));
                if (it.testTag != null) {
                    reportTestResult(appCtx,
                            it.testTag, false,
                            "没出声：交付前被临时静默"
                                    + "复查拦下");
                }
                continue;
            }
            // v1193: 场景门交付前复查（与入队门同函
            // 数）——入队时不在场景、排队期间进场的，
            // 真正出声时再问一次，别播了。
            if (appCtx != null
                    && !sceneGatePass(appCtx,
                            it.node, it.src)) {
                log("Voice scene-block"
                        + " (at delivery) node="
                        + nodeName(it.node));
                if (it.testTag != null) {
                    reportTestResult(appCtx,
                            it.testTag, false,
                            "没出声：交付前被场景门"
                                    + "复查拦下");
                }
                continue;
            }
            // v1354: 面板门交付前复查——入队时面板关
            // 着、排队期间打开面板的，真正出声时再
            // 问一次，别播了（在手这条不在 onPanel-
            // Opened 清队列的范围内，必须在这里拦
            // 下；试听条目被拦照常回结果）。
            if (sPanelOpen) {
                log("Voice panel-open drop"
                        + " (at delivery) node="
                        + nodeName(it.node));
                if (it.testTag != null) {
                    reportTestResult(appCtx,
                            it.testTag, false,
                            "没出声：面板开着，播报"
                                    + "已暂停");
                }
                continue;
            }
            // v1137: 出口回执 + 路由落实——旧版
            // effectiveOutlet 只供面板出口片显图
            // 标，交付链从来没问过它：门就算按到
            // 家破例放行，播放仍走系统默认路由
            // （戴着耳机就进耳机），「到家走扬声
            // 器」在播放层根本不存在。本版交付前
            // 现算一次有效出口（与片同口径），打
            // 一行回执，并把「钉扬声器」带进两条
            // 播放腿。钉路由只在耳机门开时生效
            // （出口状态机本就活在耳机门里，门关
            // 时片也不显形）；手动耳机/不在家不
            // 钉、照旧默认路由（v1182: 手动三类
            // 值里只有钉扬声器参与本处钉路由）。
            boolean forceSpeaker = false;
            int outlet = -1;
            StringBuilder odet = null;
            if (appCtx != null) {
                odet = new StringBuilder();
                outlet = outletWithDetail(
                        appCtx, odet);
                forceSpeaker = outlet
                        == OUTLET_SPEAKER;
                // v1179: 本行是交付前的决策记录
                // ——字段名改 want（决策想要的出
                // 口），不许再冒充实际出口；实际
                // 路由以交付后 Voice play 回执的
                // routed 为准（测试反馈与快照出
                // 口都按 routed 修正，见下方）。
                log("Voice outlet apply node="
                        + nodeName(it.node)
                        + " want="
                        + (outlet == OUTLET_SPEAKER
                                ? "speaker" : "headphone")
                        + " force=" + forceSpeaker
                        + " door="
                        + (FeatureFlags
                                .voiceHeadphoneOnly
                                ? "on" : "off")
                        + " " + odet);
                // v1167: 「最近判定」快照落账
                // （试听不算播报、不落账）。
                if (it.node != NODE_TEST) {
                    writeSnapFromDet(appCtx,
                            odet.toString(),
                            outlet == OUTLET_SPEAKER
                                    ? "speaker"
                                    : "headphone",
                            detVal(odet.toString(),
                                    " why="),
                            nodeName(it.node));
                }
            }
            // v1189: 称谓在交付点统一加（speak 漏
            // 斗的出口、全通道一处生效：经 speak()
            // 与 speakArrivalMerged 入队的条目都从
            // 这儿交付）。只换出声文本：deliver 期
            // 间临时替换 it.text，交付一完立即还原
            // 原文——去重基准、回执原文、队列合并
            // 全按原文，互不影响。试听条目
            // （NODE_TEST，固定探针句）不加：那是
            // 验通道/音色的测试面、不是播报。
            String origText = it.text;
            boolean cnOn = false;
            if (it.node != NODE_TEST) {
                String st = spokenWithCallName(
                        origText);
                if (st != null
                        && !st.equals(origText)) {
                    it.text = st;
                    cnOn = true;
                }
            }
            // v1354: 本条交付的停播代次快照——分片
            // 循环按它对账，途中打开面板即停后续片。
            final long deliverSeq0 = sPanelStopSeq;
            try {
                lastPlayedMs = 0L;
                lastPlayRouted = "";
                String via;
                if (it.chunks != null
                        && it.chunks.size() > 1) {
                    // v1226: 长文本分片顺序交付，片间
                    // 复查静默/场景门，中途被拦即停
                    // 后续片（时机闸门照常管）。
                    via = "none";
                    for (String chunk : it.chunks) {
                        if (sPanelStopSeq != deliverSeq0) {
                            log("Voice chunk stop"
                                    + " panel-open node="
                                    + nodeName(it.node));
                            break;
                        }
                        if (appCtx != null
                                && (!tempSilenceGatePass(
                                        appCtx, it.node,
                                        it.src)
                                || !sceneGatePass(
                                        appCtx, it.node,
                                        it.src))) {
                            log("Voice chunk stop"
                                    + " gate node="
                                    + nodeName(it.node));
                            break;
                        }
                        it.text = chunk;
                        String v = deliver(it,
                                forceSpeaker);
                        if (v != null
                                && !"none".equals(v)) {
                            via = v;
                        }
                    }
                    it.text = origText;
                } else {
                    via = deliver(it, forceSpeaker);
                }
                if (cnOn) {
                    it.text = origText;
                    log("Voice callname=1 node="
                            + nodeName(it.node));
                }
                // v1179: 快照出口按实测路由修正
                // ——决策标签（want）与物理路由不
                // 符时（无耳机设备时系统把
                // headphone 决策漏到扬声器正是
                // v1178 真机实证的病），以交付腿
                // 回填的 routed 为准重写快照出
                // 口；系统引擎腿无 routed 实测则
                // 不动（保留决策+why 记账）。
                if (it.node != NODE_TEST
                        && odet != null
                        && via != null
                        && !"none".equals(via)) {
                    String mapped =
                            routedSnapOutlet(
                                    lastPlayRouted);
                    if (mapped != null
                            && (outlet
                                    == OUTLET_SPEAKER)
                                    != "speaker"
                                            .equals(mapped)) {
                        writeSnapFromDet(appCtx,
                                odet.toString(),
                                mapped,
                                detVal(odet
                                                .toString(),
                                        " why="),
                                nodeName(it.node));
                    }
                }
                // v1178: 发声通道测试的交付结果回
                // 执（带 tag 的条目才回；与下面
                // NODE_TEST/testId 的既有回执各走
                // 各的账、互不影响）。
                if (it.testTag != null) {
                    reportTestResult(appCtx,
                            it.testTag,
                            via != null
                                    && !"none"
                                            .equals(via),
                            testViaDetail(it, via));
                }
                if (it.node == NODE_TEST) {
                    log("Voice test done via=" + via);
                    // v1155: 音色页逐行试听的结果回
                    // 执（带 testId 才回）。
                    if (it.testId != 0) {
                        sendOwnKeyTestResult(it,
                                "ownkey".equals(via)
                                        || "ownkey-dispatched"
                                                .equals(via),
                                via);
                    }
                } else if (via != null
                        && !"none".equals(via)) {
                    // v1019: 功耗统计——真出声才记：
                    // 次数 +1、毫秒按两腿回填的实际
                    // 播放时长（试听不记）。
                    PowerStats.noteVoice(lastPlayedMs);
                }
            } catch (Throwable t) {
                if (cnOn) {
                    it.text = origText;
                }
                log("Voice deliver fail node="
                        + nodeName(it.node) + " " + t);
                if (it.testTag != null) {
                    reportTestResult(appCtx,
                            it.testTag, false,
                            "没出声：交付异常 " + t);
                }
                if (it.node == NODE_TEST) {
                    log("Voice test done via=fail");
                    if (it.testId != 0) {
                        it.ownKeyFailWhy =
                                "deliver-fail";
                        it.ownKeyFailMsg =
                                String.valueOf(t);
                        sendOwnKeyTestResult(it,
                                false, "fail");
                    }
                }
            }
        }
    }

    /** @return 实际走的腿："borrow"（v995 起指混
     * 合直连）/ "borrow-dispatched"（直连已播出部
     * 分音频后失败，不回退防双声）/ "ownkey" /
     * "ownkey-dispatched"（v1154 自带 Key 腿）/
     * "primary" / "primary-dispatched"（v1156
     * 主设备委托腿）/ "system" / "none"。 */
    private static String deliver(Item it,
            boolean forceSpeaker) {
        // v1178: 委托回放测试——直达主设备委托腿
        // （不问 ttsViaPrimary 总开关，测的就是这
        // 条腿本身）；未成回落下面现行腿序，结果
        // 回执由 testViaDetail 注明委托成败。
        if (it.primaryTest) {
            int rp = deliverPrimary(it,
                    forceSpeaker);
            if (rp == 1) {
                return "primary";
            }
            if (rp == 2) {
                return "primary-dispatched";
            }
        }
        // v1154: 通道音色试听——直走自带 Key 腿，
        // 不经借道（听的就是这条腿的嗓音）。
        // v1179: 旁路保留功能，但回执入统一账并
        // 注明 bypass 字样（审计 §2-4 收口）——
        // 腿序回执与正口同出一本 Tts 账，此行标
        // 明本条为何不走正口腿序。
        if (it.ownKeyOnly) {
            log("Voice deliver bypass=ownkey-only"
                    + " node=" + nodeName(it.node)
                    + " (test-listen leg order:"
                    + " ownkey->system)");
            int r = deliverOwnKey(it, forceSpeaker);
            if (r == 1) {
                return "ownkey";
            }
            if (r == 2) {
                return "ownkey-dispatched";
            }
            return deliverSystem(it, forceSpeaker)
                    ? "system" : "none";
        }
        // v1156: 数据走主设备——播报合成先委托主
        // 设备（它用自己的借道/自带 Key 腿合成、
        // PCM 成品回传，本机只播放，出口/音量/焦
        // 点口径全在本机不变）。委托不成（主设备
        // 离线/合成失败/音频过大/超时）回落现行
        // 链：借道 → 自带 Key → 系统 TTS。
        if (FeatureFlags.ttsViaPrimary
                && !it.primaryTest) {
            int rp = deliverPrimary(it,
                    forceSpeaker);
            if (rp == 1) {
                return "primary";
            }
            if (rp == 2) {
                return "primary-dispatched";
            }
        }
        // v1234: 语音行选卡定腿序（voiceBorrow 是
        // 语音行选免费的内部镜像，无独立开关）：
        // 选免费借道先行、失败回落语音行付费配置；
        // 选付费直走付费、不先借道。两者失败都落
        // 系统 TTS（原失败口径）。
        if (FeatureFlags.voiceBorrow
                && TOKEN.directAllowed(
                        System.currentTimeMillis())) {
            int r = deliverDirect(it, forceSpeaker);
            if (r == 1) {
                return "borrow"; // 直连已念。
            }
            if (r == 2) {
                // 已播出部分音频——不回退防双声。
                return "borrow-dispatched";
            }
            // r == 0：明确失败 → 回落付费腿。
        }
        int r2 = deliverOwnKey(it, forceSpeaker);
        if (r2 == 1) {
            return "ownkey";
        }
        if (r2 == 2) {
            return "ownkey-dispatched";
        }
        return deliverSystem(it, forceSpeaker)
                ? "system" : "none";
    }

    /**
     * v994: 设置页「试听」入口（XposedEntry 收到
     * ACTION_VOICE_TEST 后转调）——用当前通道念固定
     * 测试句。不受范围子开关/锁屏门/同文去重限制，
     * v1029 起也不受耳机门限制（试听是用户主动点
     * 的、为验音色而念，headphoneGatePass 对
     * NODE_TEST 恒放行），只受总开关（关 = 只打
     * 一行 blocked 不念）与借道优先影响。全程「Voice test」打头落日志，收
     * 尾行带最终 via 与结果，方便与真机导出日志对账。
     */
    public static void speakTest(Context ctx) {
        speakTest(ctx, null);
    }

    /** v1178: 发声测试版试听（tag 非空 = 设置页
     * 「发声测试」借道试听钮发起）：堵点与交付结
     * 果经 ACTION_VOICE_TEST_RESULT 回反馈行；
     * tag 为空的老路（设置页试听行/音色页）行为
     * 一字不变。 */
    public static void speakTest(Context ctx,
            String tag) {
        try {
            if (ctx != null) {
                Context ac = ctx.getApplicationContext();
                appCtx = ac != null ? ac : ctx;
                // v996: 同 speak()，接收器提前注册。
                ensureTokenReceiver(appCtx);
            }
            log("Voice test start master="
                    + FeatureFlags.voiceAnnounce
                    + " borrowFirst="
                    + FeatureFlags.voiceBorrow);
            if (!FeatureFlags.voiceAnnounce) {
                log("Voice test blocked: master off"
                        + " (voiceAnnounce=false)");
                if (tag != null) {
                    reportTestResult(appCtx, tag,
                            false,
                            "没出声：播报总开关是关的");
                }
                return;
            }
            // v1000: 试听改走与正文同一条串行队列——
            // 此前单开线程直接 deliver，与正在播的正
            // 文并发：系统腿一记 QUEUE_FLUSH 就能把
            // 正文掐断、直连腿会两台 AudioTrack 叠
            // 声。现在试听只是排队等正文播完才念，
            // done 行由 workerLoop 交付后统一打。队
            // 列满（正文积压 4 条）时丢弃并留痕。
            ensureWorker();
            Item ti = new Item(NODE_TEST,
                    TEST_TEXT);
            ti.testTag = tag;
            if (!QUEUE.offer(ti)) {
                log("Voice test done via=queue-full"
                        + " (dropped; broadcasts"
                        + " pending)");
                if (tag != null) {
                    reportTestResult(appCtx, tag,
                            false,
                            "没出声：播报队列已满");
                }
            }
        } catch (Throwable t) {
            log("Voice test fail " + t);
            if (tag != null) {
                reportTestResult(appCtx, tag, false,
                        "没出声：试听入口异常 " + t);
            }
        }
    }

    /** v1178: 主设备委托回放测试（设置页「发声
     * 测试」钮）——与 speakTest 同口径走串行队
     * 列，条目带 primaryTest 标记：交付直达委托
     * 腿（不问委托总开关），未成回落现行腿序；
     * 结果经 tag 回反馈行并注明委托成败。 */
    public static void testPrimarySpeak(
            Context ctx, String tag) {
        try {
            if (ctx != null) {
                Context ac = ctx
                        .getApplicationContext();
                appCtx = ac != null ? ac : ctx;
                ensureTokenReceiver(appCtx);
            }
            log("Voice primary-test start master="
                    + FeatureFlags.voiceAnnounce);
            if (!FeatureFlags.voiceAnnounce) {
                log("Voice primary-test blocked:"
                        + " master off");
                reportTestResult(appCtx, tag, false,
                        "没出声：播报总开关是关的");
                return;
            }
            ensureWorker();
            Item ti = new Item(NODE_TEST,
                    TEST_TEXT);
            ti.primaryTest = true;
            ti.testTag = tag;
            if (!QUEUE.offer(ti)) {
                log("Voice primary-test done"
                        + " via=queue-full (dropped)");
                reportTestResult(appCtx, tag, false,
                        "没出声：播报队列已满");
            }
        } catch (Throwable t) {
            log("Voice primary-test fail " + t);
            reportTestResult(appCtx, tag, false,
                    "没出声：委托测试入口异常 " + t);
        }
    }

    // ------------------------------------------------------------------
    // v995: 直连腿（混合方案）——token 持有/现要 +
    // AicyDirectTts 合成播放。旧借道播放腿（广播托
    // Aicy 的 TtsPlaybackManager 念）已证死并删除：
    // enqueue 回执只是入队、音频被会话守卫静默吞
    // （调研报告 §5），不要再修它。
    // ------------------------------------------------------------------

    private static void ensureTokenReceiver(
            final Context ac) {
        if (tokenReceiverReady) {
            return;
        }
        synchronized (VoiceAnnouncer.class) {
            if (tokenReceiverReady) {
                return;
            }
            try {
                IntentFilter filter = new IntentFilter(
                        AicyTts.ACTION_TOKEN_PUSH);
                BroadcastReceiver receiver =
                        new BroadcastReceiver() {
                            @Override
                            public void onReceive(Context c,
                                    Intent intent) {
                                if (intent == null) {
                                    return;
                                }
                                String tok = intent
                                        .getStringExtra(
                                                "token");
                                long exp = intent
                                        .getLongExtra(
                                                "exp", 0L);
                                // v996: 写入走状态机
                                // 唯一入口——过期证不
                                // 存、新证到即解黑；
                                // 只记长度与到期，
                                // token 本体永不落
                                // 日志。
                                int r = TOKEN
                                        .onTokenUpdate(
                                                tok, exp,
                                                System
                                                        .currentTimeMillis());
                                if (r == BizTokenState
                                        .UPD_IGNORED_EMPTY) {
                                    return;
                                }
                                if (r == BizTokenState
                                        .UPD_IGNORED_EXPIRED) {
                                    log("Voice token"
                                            + " ignored"
                                            + " (already"
                                            + " expired)"
                                            + " len="
                                            + tok.length()
                                            + " exp="
                                            + exp);
                                    return;
                                }
                                log("Voice token updated"
                                        + " len="
                                        + tok.length()
                                        + " exp="
                                        + TOKEN.expSec()
                                        + (r == BizTokenState
                                                .UPD_STORED_CLEARED_DOWN
                                                ? " (direct"
                                                + " down"
                                                + " cleared)"
                                                : ""));
                                // v1005: 新鲜证覆盖自
                                // 有加密存货（重启后
                                // 先读存货、不等
                                // Aicy 账号层）；存盘
                                // 失败静默。
                                lastTokenPushMs = System
                                        .currentTimeMillis();
                                BizTokenStore.save(c,
                                        tok,
                                        TOKEN.expSec());
                            }
                        };
                try {
                    Method m = Context.class.getMethod(
                            "registerReceiver",
                            BroadcastReceiver.class,
                            IntentFilter.class, int.class);
                    // 2 = RECEIVER_EXPORTED
                    m.invoke(ac, receiver, filter,
                            Integer.valueOf(2));
                } catch (Throwable t) {
                    ac.registerReceiver(receiver, filter);
                }
                tokenReceiverReady = true;
            } catch (Throwable t) {
                log("Voice token receiver fail " + t);
            }
        }
    }

    /** 当前 token 是否可用（口径在 BizTokenState：
     *  epoch 秒、30 秒余量、exp=0 不按过期处理让
     *  网关 401 来判）。 */
    private static boolean tokenFresh() {
        return TOKEN.fresh(
                System.currentTimeMillis());
    }

    /** 向 Aicy 侧发一记现要广播（接收器在 Aicy
     *  进程，按接收方包名投递，v840/v994 口径）。
     *  Aicy 进程不在时这记广播石沉大海，靠
     *  wakeAndWait 的唤醒+补发兜底。 */
    private static boolean sendTokenReq(Context ac) {
        return sendTokenReq(ac, false);
    }

    /** @param wake v1005: 无脸唤醒成功后的补发专
     *  用——带 wake 标记，Aicy 侧据此解锁一次主
     *  动换证的节律（账号层这会儿多半已暖）。 */
    private static boolean sendTokenReq(Context ac,
            boolean wake) {
        try {
            Intent req = new Intent(
                    AicyTts.ACTION_TOKEN_REQ);
            req.setPackage("com.meizu.voiceassistant");
            if (wake) {
                req.putExtra("wake", true);
            }
            ac.sendBroadcast(req);
            return true;
        } catch (Throwable t) {
            log("Voice token request fail " + t);
            return false;
        }
    }

    /** 向 Aicy 侧现要 token 并短等它递回来；等到
     *  返回 true。 */
    private static boolean requestTokenAndWait(
            Context ac) {
        return requestTokenAndWait(ac, TOKEN_WAIT_MS);
    }

    private static boolean requestTokenAndWait(
            Context ac, long waitMs) {
        if (!sendTokenReq(ac)) {
            return false;
        }
        long deadline = System.currentTimeMillis()
                + waitMs;
        while (System.currentTimeMillis() < deadline) {
            if (tokenFresh()) {
                // 读的与接收侧写的是同一个 TOKEN
                // （v996 对账：无第二持有者）。
                String t = TOKEN.token();
                log("Voice token arrived after req"
                        + " len=" + (t == null ? 0
                                : t.length()));
                return true;
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                break;
            }
        }
        return tokenFresh();
    }

    /** v1004: 现要无果后的无脸唤醒——Aicy 进程根
     *  本不在时，现要广播没人接。按 13.0.87
     *  manifest 的导出声明无脸拉它起来（不弹任何
     *  界面）：先查它导出的 Settings Provider
     *  （authority=com.meizu.voiceassistant
     *  .provider.SETTINGS，访问即建进程；它带权
     *  限门、被拒也只记日志），再拉它导出的
     *  VoiceService。两路都只试一次、成败都打
     *  点。进程起来后本模块的 Aicy 侧钩子随之就
     *  位，主动换证由那侧接力。 */
    private static void wakeAicyFaceless(Context ac) {
        try {
            Cursor c = ac.getContentResolver().query(
                    Uri.parse("content://com.meizu"
                            + ".voiceassistant.provider"
                            + ".SETTINGS"),
                    null, null, null, null);
            if (c != null) {
                c.close();
            }
            log("Voice wake aicy via provider -> ok");
        } catch (Throwable t) {
            log("Voice wake aicy via provider -> "
                    + t.getClass().getSimpleName());
        }
        try {
            Intent svc = new Intent();
            svc.setComponent(new ComponentName(
                    "com.meizu.voiceassistant",
                    "com.meizu.voiceassistant.support"
                            + ".VoiceService"));
            Object started = ac.startService(svc);
            log("Voice wake aicy via service -> "
                    + (started != null ? "ok" : "null"));
        } catch (Throwable t) {
            log("Voice wake aicy via service -> "
                    + t.getClass().getSimpleName());
        }
        // v1006: 落一枚跨进程共用戳——借道侧
        // （App 进程）看得见语音侧刚敲过门，节
        // 律窗口内不再重复敲。纯落盘、失败静
        // 默，语音侧原有节律/日志一字不动。
        AicyWakeGate.stampShared();
    }

    /** v1004: 唤醒+等证——唤醒尝试 ≥10 分钟才许
     *  再来（不反复拉活打扰）；唤醒后最长等
     *  WAKE_WAIT_MS，每 WAKE_RESEND_MS 补发一记
     *  现要（等 Aicy 侧接收器注册上、主动换证跑
     *  完）。等到新鲜证回 true。 */
    private static boolean wakeAndWait(Context ac) {
        long now = System.currentTimeMillis();
        if (now - lastWakeAttemptMs
                < WAKE_MIN_INTERVAL_MS) {
            log("Voice wake skip (rate, last="
                    + ((now - lastWakeAttemptMs)
                            / 1000) + "s ago)");
            return false;
        }
        lastWakeAttemptMs = now;
        wakeAicyFaceless(ac);
        long deadline = now + WAKE_WAIT_MS;
        long nextResend = now;
        while (System.currentTimeMillis() < deadline) {
            if (tokenFresh()) {
                String t = TOKEN.token();
                log("Voice token arrived after wake"
                        + " len=" + (t == null ? 0
                                : t.length()));
                return true;
            }
            if (System.currentTimeMillis()
                    >= nextResend) {
                // v1005: 唤醒后的补发带 wake 标
                // 记，Aicy 侧解锁一次主动换证。
                sendTokenReq(ac, true);
                nextResend = System
                        .currentTimeMillis()
                        + WAKE_RESEND_MS;
            }
            try {
                Thread.sleep(150);
            } catch (InterruptedException e) {
                break;
            }
        }
        return tokenFresh();
    }

    // ------------------------------------------------
    // v1005: 自有加密存货（BizTokenStore）装载与
    // 兜底——冷启动/重启后先读存货：余量 >24 小
    // 时直接种进 TOKEN（src=store）；临期（≤24
    // 小时但未过期）先走原有现要+唤醒链、链断了
    // 才拿存货兜底；过期当场清。手动激活从「每
    // 次重启」降到「有史以来一次」。
    // ------------------------------------------------

    private static void ensureStoreLoaded(Context ac) {
        if (storeLoaded) {
            return;
        }
        storeLoaded = true;
        try {
            String[] se = BizTokenStore.load(ac);
            if (se == null) {
                return;
            }
            long exp = 0L;
            try {
                exp = Long.parseLong(se[1]);
            } catch (Throwable ignored) {
            }
            long nowSec = System.currentTimeMillis()
                    / 1000L;
            long margin = BizTokenStore.marginSec(exp,
                    nowSec);
            if (exp != 0L && margin <= 0) {
                BizTokenStore.clear(ac);
                log("Voice token store expired"
                        + " -> cleared (exp=" + exp
                        + ")");
                return;
            }
            if (margin > BizTokenStore.USE_MARGIN_SEC) {
                int r = TOKEN.onTokenUpdate(se[0], exp,
                        System.currentTimeMillis());
                if (r == BizTokenState.UPD_STORED
                        || r == BizTokenState
                                .UPD_STORED_CLEARED_DOWN) {
                    log("Voice token restored"
                            + " src=store len="
                            + se[0].length() + " exp="
                            + TOKEN.expSec()
                            + " margin="
                            + (margin == Long.MAX_VALUE
                                    ? "unknown"
                                    : (margin / 3600)
                                            + "h"));
                }
            } else {
                storeFallback = se;
                log("Voice token store thin margin"
                        + " (" + (margin / 3600)
                        + "h) — chain first, store as"
                        + " fallback");
            }
        } catch (Throwable t) {
            log("Voice token store load fail " + t);
        }
    }

    /** 现要+唤醒链全断后的最后一兜：临期存货还
     *  没过期就种进去试一记直连（网关若拒，401
     *  路径会清存货）。 */
    private static boolean tryStoreFallback(
            Context ac) {
        String[] se = storeFallback;
        if (se == null) {
            return false;
        }
        storeFallback = null;
        try {
            long exp = 0L;
            try {
                exp = Long.parseLong(se[1]);
            } catch (Throwable ignored) {
            }
            long nowSec = System.currentTimeMillis()
                    / 1000L;
            if (exp != 0L && exp <= nowSec) {
                BizTokenStore.clear(ac);
                log("Voice token store expired"
                        + " -> cleared (fallback check)");
                return false;
            }
            int r = TOKEN.onTokenUpdate(se[0], exp,
                    System.currentTimeMillis());
            if ((r == BizTokenState.UPD_STORED
                    || r == BizTokenState
                            .UPD_STORED_CLEARED_DOWN)
                    && TOKEN.fresh(
                            System.currentTimeMillis())) {
                log("Voice token restored src=store"
                        + " (thin margin, chain failed)"
                        + " len=" + se[0].length()
                        + " exp=" + TOKEN.expSec());
                return true;
            }
        } catch (Throwable t) {
            log("Voice token store fallback fail "
                    + t);
        }
        return false;
    }

    /** 存货作废（网关 401 实锤证坏时）：清盘 +
     *  丢兜底，下次走全链重新换。 */
    private static void invalidateStore(Context ac,
            String why) {
        storeFallback = null;
        try {
            BizTokenStore.clear(ac);
        } catch (Throwable ignored) {
        }
        log("Voice token store invalidated (" + why
                + ")");
    }

    // ------------------------------------------------
    // v1005: 每日一查（wei 定）——当日首次解锁触
    // 发（XposedEntry 的 USER_PRESENT 分发），一
    // 天只查一次（日期落盘防 SystemUI 重启重
    // 查）：存货/内存证余量 >3 天只记一行不动；
    // 缺失/临期/曾被 401 拉黑 → 现要 + 无脸唤
    // 醒一条链走一次（总闸：只尝试一次，失败收
    // 工等次日）。新证到由推送接收侧自动覆盖存
    // 货。失败静默，绝不打扰用户。
    // ------------------------------------------------

    public static void onUserPresentDailyCheck(
            Context ctx) {
        try {
            if (ctx == null) {
                return;
            }
            String today = new java.text
                    .SimpleDateFormat("yyyy-MM-dd",
                            Locale.US)
                    .format(new java.util.Date());
            if (today.equals(BizTokenStore
                    .loadCheckDay(ctx))) {
                return;
            }
            BizTokenStore.saveCheckDay(ctx, today);
            if (!FeatureFlags.voiceAnnounce) {
                log("Voice daily-check skip"
                        + " (voice off)");
                return;
            }
            final Context ac = ctx;
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    runDailyCheck(ac);
                }
            }, "voice-daily-check");
            t.setDaemon(true);
            t.start();
        } catch (Throwable ignored) {
        }
    }

    private static void runDailyCheck(Context ac) {
        try {
            ensureTokenReceiver(ac);
            ensureStoreLoaded(ac);
            long nowMs = System.currentTimeMillis();
            long nowSec = nowMs / 1000L;
            boolean down = !TOKEN.directAllowed(nowMs);
            boolean have = TOKEN.hasToken();
            long exp = have ? TOKEN.expSec() : 0L;
            String src = have ? "memory" : null;
            if (!have) {
                String[] se = BizTokenStore.load(ac);
                if (se != null) {
                    have = true;
                    src = "store";
                    try {
                        exp = Long.parseLong(se[1]);
                    } catch (Throwable ignored) {
                        exp = 0L;
                    }
                }
            }
            long margin = have ? BizTokenStore
                    .marginSec(exp, nowSec) : -1L;
            if (have && !down
                    && margin > 3L * 24 * 3600) {
                log("Voice daily-check ok (src=" + src
                        + " margin="
                        + (margin == Long.MAX_VALUE
                                ? "unknown"
                                : (margin / 86400) + "d")
                        + ")");
                return;
            }
            String reason = !have ? "missing"
                    : (down ? "401-down"
                            : (margin <= 0 ? "expired"
                                    : "expiring"));
            log("Voice daily-check renew reason="
                    + reason + " -> req+wake once");
            // 一次尝试：先现要（12 秒冷等）；没新
            // 证到再无脸唤醒一次 + 带 wake 标记补
            // 发（唤醒节律与 wakeAndWait 共用时间
            // 戳，不叠敲）。成败都到此为止。
            long attemptStart =
                    System.currentTimeMillis();
            sendTokenReq(ac);
            boolean renewed = waitForPush(attemptStart,
                    TOKEN_COLD_WAIT_MS);
            if (!renewed) {
                long now2 = System.currentTimeMillis();
                if (now2 - lastWakeAttemptMs
                        >= WAKE_MIN_INTERVAL_MS) {
                    lastWakeAttemptMs = now2;
                    wakeAicyFaceless(ac);
                    long deadline = now2 + WAKE_WAIT_MS;
                    long nextResend = now2;
                    while (System.currentTimeMillis()
                            < deadline) {
                        if (waitForPush(attemptStart,
                                200)) {
                            renewed = true;
                            break;
                        }
                        if (System.currentTimeMillis()
                                >= nextResend) {
                            sendTokenReq(ac, true);
                            nextResend = System
                                    .currentTimeMillis()
                                    + WAKE_RESEND_MS;
                        }
                        try {
                            Thread.sleep(150);
                        } catch (InterruptedException e) {
                            break;
                        }
                    }
                    renewed = renewed || waitForPush(
                            attemptStart, 200);
                } else {
                    log("Voice daily-check wake skip"
                            + " (rate)");
                }
            }
            log("Voice daily-check done renewed="
                    + renewed);
        } catch (Throwable t) {
            log("Voice daily-check fail " + t);
        }
    }

    /** 等一枚「本轮新推到且新鲜」的证：推送戳晚
     *  于 attemptStart 且 TOKEN 新鲜判真。 */
    private static boolean waitForPush(
            long attemptStartMs, long waitMs) {
        long deadline = System.currentTimeMillis()
                + waitMs;
        while (true) {
            if (lastTokenPushMs > attemptStartMs
                    && tokenFresh()) {
                return true;
            }
            if (System.currentTimeMillis()
                    >= deadline) {
                return false;
            }
            try {
                Thread.sleep(150);
            } catch (InterruptedException e) {
                return false;
            }
        }
    }

    // ------------------------------------------------------------------
    // v1152: 语音借道落账与回执（Aicy 音色借道纳入
    // 借道体系）——每次借道合成的结果经 log() 的
    // ACTION_AICY_LOG 中继到 NS，由 BorrowHealth
    // 摘「TTS-LEDGER 」行记进语音分账（体检今日
    // 借道含语音、成败分类拆分，BorrowAlert 判定
    // 面同步覆盖）；回执行「Tts src=…」打明通道归
    // 属。回退口径与文本一致化：借道失败先试自带
    // Key 通道的语音合成，其后才是系统 TTS。
    // v1154: 自带 Key 语音接真（wei 定）——判定点
    // 就是下面这一处：就绪位由 App 进程按「Key 非
    // 空 + 地址非空」算好、经镜像递来（硅基流动预
    // 置识别确定可用，其余 OpenAI 兼容地址按同构
    // /audio/speech 端点尝试，真不支持在合成时如
    // 实失败回落）。合成动作回 App 进程做（OwnKey-
    // TtsBridge：SystemUI 不碰 Key），本腿只负责
    // 发单、等回执、播 PCM。回退链自此三级齐全：
    // 借道 → 自带 Key 语音 → 系统 TTS。
    // ------------------------------------------------------------------

    private static boolean ownKeyTtsAvailable() {
        return FeatureFlags.aiTtsReady;
    }

    private static String ownKeyWhySuffix() {
        return ownKeyTtsAvailable()
                ? " ownkey-voice=yes"
                : " ownkey-voice=none";
    }

    private static void noteTtsOk() {
        log("TTS-LEDGER ok");
        log("Tts src=aicy why=ok");
    }

    /** v1177: 播放实况回执（装表）——借道腿每
     *  次真建轨出声后一行：实际路由设备、通知
     *  流音量、焦点、结束播放状态、钉制结果与
     *  自愈去向、播放头/总帧数。此前回执只报
     *  合成侧（stage=done），「声音到底从哪
     *  出」是盲区——v1176 真机全绿无声就是栽
     *  在这。自带 Key/主设备腿在 playPcmFile
     *  里同格式打。系统 TTS 腿非自有播放器，
     *  不装此表。 */
    private static void logPlayReceipt(Item it,
            AicyDirectTts.Result r) {
        if (r == null || !r.trackPlayed) {
            return;
        }
        lastPlayRouted = r.routed == null
                ? "" : r.routed;
        log("Voice play node=" + nodeName(it.node)
                + " routed="
                + (r.routed == null
                        || r.routed.isEmpty()
                        ? "?" : r.routed)
                + " vol=" + r.streamVol + "/"
                + r.streamMax
                + " focus=" + (r.focusGranted
                        ? "granted" : "denied")
                + " state=" + playStateName(
                        r.playState)
                + " pin=" + (!r.pinAttempted
                        ? "none"
                        : (r.pinOk ? "ok" : "fail"))
                + " pindev="
                + (r.pinDevice == null
                        || r.pinDevice.isEmpty()
                        ? "-" : r.pinDevice)
                + " pinfb="
                + (r.pinFallback == null
                        || r.pinFallback.isEmpty()
                        ? "none" : r.pinFallback)
                + " head=" + r.headFrames + "/"
                + r.totalFrames);
    }

    private static String playStateName(int s) {
        switch (s) {
            case AudioTrack.PLAYSTATE_PLAYING:
                return "PLAYING";
            case AudioTrack.PLAYSTATE_PAUSED:
                return "PAUSED";
            case AudioTrack.PLAYSTATE_STOPPED:
                return "STOPPED";
            default:
                return String.valueOf(s);
        }
    }

    private static void noteTtsFail(String code,
            String detail, String why) {
        log("TTS-LEDGER fail code=" + code
                + " detail=" + detail);
        log("Tts src=none why=" + why
                + ownKeyWhySuffix());
    }

    /** v1179: 借道令牌段共用接口——一次合成尝
     * 试（入参为当刻证）。deliverDirect（播放
     * 版）与 servePrimaryCaptureInner（抓取版）
     * 各传自己的合成动作，其余令牌流程（备
     * 证 / 401 换证重试 / 失败分账）共用
     * runWithToken 一份实现（审计 §2-3 收口，
     * 删平行复制；此前两份靠注释维持同口径）。 */
    private interface TokenSynth {
        AicyDirectTts.Result synth(String token);
    }

    /** v1179: 401 首犯钩子（deliverDirect 要打
     * 一行带 node/speaker 的刷新日志；抓取版传
     * null）。 */
    private interface Token401Hook {
        void onFirst401(AicyDirectTts.Result r);
    }

    /** v1179: runWithToken 的结局：failKind
     * 0 = 有最终结果（result 非空，成败由调用
     * 方按各自口径继续处置）；1 = 没证（备证
     * 四路全空）；2 = 401 且没要到新证；3 =
     * 新证仍 401。2/3 的借道分账已在共用段内
     * 按调用方给的 detail 打完，调用方只补自
     * 己的日志与结局映射。first401 留首犯结
     * 果供调用方日志引用 speaker。 */
    private static final class TokenRun {
        AicyDirectTts.Result result;
        AicyDirectTts.Result first401;
        int failKind;
    }

    /** v1179: 备证——存货 → 现要（没证冷等 /
     * 有证短等）→ 无脸唤醒 → 存货兜底，与旧
     * 两份平行实现逐值同口径。true = 证已就绪
     * （新鲜判定放行或兜底已种）。失败时按
     * noreqDetail 打 noreq 分账一行（两处旧实
     * 现都打、detail 各自不同故参数化）。 */
    private static boolean acquireDirectToken(
            Context ac, String noreqDetail) {
        ensureTokenReceiver(ac);
        // v1005: 先读自有加密存货（余量足直接种
        // 进 TOKEN，下面的新鲜判定自然放行）。
        ensureStoreLoaded(ac);
        if (tokenFresh()) {
            return true;
        }
        // v1004: 本进程还没持有过证（装后/重启
        // 后首播）时现要放宽到冷等——Aicy 侧主
        // 动换证要走完整交换，2.5 秒不够；仍无
        // 果再无脸唤醒一次（进程不在的情况）+
        // 等证。都没赶上才按 v996 口径收口（不
        // 拉黑）。
        long waitMs = TOKEN.hasToken()
                ? TOKEN_WAIT_MS : TOKEN_COLD_WAIT_MS;
        if (requestTokenAndWait(ac, waitMs)
                || wakeAndWait(ac)
                || tryStoreFallback(ac)) {
            return true;
        }
        // v1152: 请求根本没发出去——只记语音分
        // 账的最近失败原因、不计调用（文本
        // noteFailReason 同口径）。
        log("TTS-LEDGER noreq code="
                + BorrowHealth.CODE_NOTOKEN
                + " detail=" + noreqDetail);
        return false;
    }

    /** v1179: 借道令牌全流程共用段：备证 →
     * 记功耗（v1152 口径：合成请求真发出才
     * 记，401 重试是同一次交付只记一笔）→ 合
     * 成 → 401 换证重试一次（清证 + 作废存
     * 货 + 现要新证）→ 再 401 按真失败收口
     * （拉黑 + 作废存货 + 分账）。det401No-
     * Fresh / det401Fresh 是两处旧实现各自的
     * 分账 detail（直连版与 serve- 版用词不
     * 同，逐值保留、参数传入）；why 口径两处
     * 本就一致（http-401 / http-401-fresh，
     * 已写死在 noteTtsFail 第三参）。 */
    private static TokenRun runWithToken(
            Context ac, TokenSynth synth,
            Token401Hook hook401,
            String noreqDetail,
            String det401NoFresh,
            String det401Fresh) {
        TokenRun out = new TokenRun();
        if (!acquireDirectToken(ac, noreqDetail)) {
            out.failKind = 1;
            return out;
        }
        PowerStats.noteAiBorrow();
        AicyDirectTts.Result r =
                synth.synth(TOKEN.token());
        if (r.status == AicyDirectTts.ST_HTTP_ERROR
                && r.httpCode == 401) {
            out.first401 = r;
            if (hook401 != null) {
                hook401.onFirst401(r);
            }
            TOKEN.clearToken();
            // v1005: 存货里是同一枚坏证，一并作废。
            invalidateStore(ac, "401");
            boolean retried = false;
            if (requestTokenAndWait(ac)) {
                retried = true;
                r = synth.synth(TOKEN.token());
            }
            if (!retried) {
                noteTtsFail(BorrowHealth.CODE_TOKEN,
                        det401NoFresh, "http-401");
                out.failKind = 2;
                return out;
            }
            if (r.status
                    == AicyDirectTts.ST_HTTP_ERROR
                    && r.httpCode == 401) {
                TOKEN.noteRealFailure(
                        System.currentTimeMillis());
                // v1005: 新证（多半刚落存货）仍被
                // 拒——存货一并作废，别让每日一
                // 查/重启再拿它试。
                invalidateStore(ac, "401-fresh");
                noteTtsFail(BorrowHealth.CODE_TOKEN,
                        det401Fresh, "http-401-fresh");
                out.failKind = 3;
                return out;
            }
        }
        out.result = r;
        return out;
    }

    /**
     * @return 1 = 直连已念；2 = 已播出部分音频后失
     *         败（不回退防双声）；0 = 失败，回退。
     */
    private static int deliverDirect(Item it,
            boolean forceSpeaker) {
        Context ac = appCtx;
        if (ac == null) {
            return 0;
        }
        // v1179: 令牌段（备证/功耗/401 换证重
        // 试/失败分账）与 servePrimaryCapture-
        // Inner 共用 runWithToken 一份实现（审
        // 计 §2-3 收口）；本处只传播放版合成动
        // 作（合成后即打播放实况回执）与 401
        // 首犯日志钩子，结局按 failKind 补直连
        // 版日志后回退。日志行序一处微调：没
        // 证时 noreq 分账行改由共用段先打、本
        // 处两行随后——纯记账顺序、无行为变
        // 化。
        final Item fit = it;
        final boolean fForce = forceSpeaker;
        TokenRun tr = runWithToken(ac,
                new TokenSynth() {
                    @Override
                    public AicyDirectTts.Result
                            synth(String token) {
                        // v1309: 真开口钩子——闭包
                        // 带 node/len，首块 play()
                        // 时打 Voice start 行（行标
                        // 时间 = 开口时刻，在 Voice
                        // play 回执之前）；调完清掉。
                        AicyDirectTts.sPlayStartHook =
                                new Runnable() {
                                    @Override
                                    public void run() {
                                        log("Voice start"
                                                + " node="
                                                + nodeName(
                                                        fit.node)
                                                + " len="
                                                + fit.text
                                                        .length());
                                    }
                                };
                        AicyDirectTts.Result rr;
                        try {
                            // v1354: 等证期间打开面板
                            // ——证到了也不开口（回
                            // partial，上层不回退防双
                            // 声；代次对账在合成入口
                            // 另做，播途中停由腿内断
                            // 流）。
                            if (sPanelOpen) {
                                AicyDirectTts.Result pr =
                                        new AicyDirectTts
                                                .Result();
                                pr.status = AicyDirectTts
                                        .ST_PLAYED_PARTIAL;
                                pr.detail = "panel-stop";
                                logPlayReceipt(fit, pr);
                                return pr;
                            }
                            rr = AicyDirectTts
                                    .synthesizeAndPlay(
                                            ac, token,
                                            fit.text,
                                            fForce);
                        } finally {
                            AicyDirectTts.sPlayStartHook =
                                    null;
                        }
                        logPlayReceipt(fit, rr);
                        return rr;
                    }
                },
                new Token401Hook() {
                    @Override
                    public void onFirst401(
                            AicyDirectTts.Result r0) {
                        // 第一记 401：证可能过期/被
                        // 吊销——丢证、现要新证、只
                        // 重试一次（动作在共用段）。
                        log("Voice direct 401 node="
                                + nodeName(fit.node)
                                + " speaker="
                                + r0.speaker
                                + " -> refresh token,"
                                + " retry once");
                    }
                },
                "no-token",
                "http-401-no-fresh-token",
                "http-401-fresh-token");
        if (tr.failKind == 1) {
            // v996: 没证只是这一次没赶上（证是
            // Aicy 侧异步抄送的，SystemUI 重启后
            // 更要现要现等）——不许拉黑，本条回
            // 退系统 TTS，下一条照常先试直连。
            // （v995 在此拉黑 10 分钟、且新证到
            // 也不解黑，真机实锤葬送整段直连。）
            log("Voice direct no-token node="
                    + nodeName(it.node)
                    + " speaker=" + FeatureFlags
                            .parseVoiceSpeaker(
                                    FeatureFlags
                                            .voiceSpeaker)
                    + " (no down; next leg ownkey;"
                    + " retry next speak)");
            log("Tts src=none why=no-token"
                    + ownKeyWhySuffix());
            return 0;
        }
        if (tr.failKind == 2) {
            // 没要到新证：无法区分证错/头错，不
            // 拉黑，本条回退（分账已在共用段按
            // http-401-no-fresh-token 打完）。
            log("Voice direct 401 and no fresh"
                    + " token node="
                    + nodeName(it.node)
                    + " speaker="
                    + (tr.first401 == null ? ""
                            : tr.first401.speaker)
                    + " (no down; next leg ownkey)");
            return 0;
        }
        if (tr.failKind == 3) {
            // 拿着新鲜证仍 401：问题不在证的新
            // 鲜度。鉴权头已 v997 字节码实锤排
            // 除（Authorization: Bearer 与插件
            // 逐字一致），剩下的嫌疑只有证种
            // （总线）——日志在此与「没证/证过
            // 期」明确分开；按真请求失败拉黑
            // （拉黑与分账已在共用段做完）。
            log("Voice direct 401 again with"
                    + " fresh token node="
                    + nodeName(it.node)
                    + " speaker="
                    + (tr.first401 == null ? ""
                            : tr.first401.speaker)
                    + " -> token-kind suspect"
                    + " (header proven), direct"
                    + " down 10m");
            return 0;
        }
        AicyDirectTts.Result r = tr.result;
        if (r.status == AicyDirectTts.ST_OK) {
            // v1019: 功耗统计——直连腿实际播放毫秒
            // 按裸 PCM 字节折算（24kHz/16bit 单声道
            // = 48000 字节/秒）。
            lastPlayedMs = r.audioBytes * 1000L
                    / (AicyDirectTts.SAMPLE_RATE * 2L);
            log("Voice via borrow node="
                    + nodeName(it.node) + " len="
                    + it.text.length() + " (direct "
                    + r + ")");
            noteTtsOk();
            return 1;
        }
        if (r.status
                == AicyDirectTts.ST_PLAYED_PARTIAL) {
            lastPlayedMs = r.audioBytes * 1000L
                    / (AicyDirectTts.SAMPLE_RATE * 2L);
            // v1362: 面板停播打断（detail=
            // panel-stop）不是真失败——不记
            // TTS-LEDGER fail、不标 down、不回
            // 落；这条就此结束。
            if ("panel-stop".equals(r.detail)) {
                log("Voice direct panel-stop node="
                        + nodeName(it.node)
                        + " (no down, no fail, no fallback)");
                return 2;
            }
            log("Voice direct partial node="
                    + nodeName(it.node) + " (" + r
                    + ") (no fallback, avoid double)");
            // 已出声一半：通道归属仍是借道（回执
            // src=aicy），但成败账按失败记（没念
            // 完），BorrowAlert 连败面照常看得到。
            log("TTS-LEDGER fail code="
                    + BorrowHealth.CODE_HTTP
                    + " detail=played-partial");
            log("Tts src=aicy why=played-partial");
            return 2;
        }
        if (r.status == AicyDirectTts.ST_NO_AUDIO) {
            // 请求已达网关并被受理（HTTP 200 但无
            // 音频）：证与头都已过关，不拉黑。
            // v999: 附响应流开头原文（raw=），网关
            // 到底回了什么一眼见分晓。
            log("Voice direct no-audio node="
                    + nodeName(it.node) + " (" + r
                    + ") (no down; next leg ownkey)"
                    + (r.rawHead == null
                            || r.rawHead.isEmpty()
                            ? "" : " raw=" + r.rawHead));
            noteTtsFail(BorrowHealth.CODE_HTTP,
                    "no-audio http=" + r.httpCode,
                    "no-audio");
            return 0;
        }
        // 真请求失败（网络错 / 其他 HTTP 错）：拉
        // 黑 10 分钟，期间借道腿不用、播报走自
        // 带 Key（自带 Key 不通才落系统）；新证
        // 到达会立即解黑（见接收器）。
        TOKEN.noteRealFailure(
                System.currentTimeMillis());
        log("Voice direct fail node="
                + nodeName(it.node) + " (" + r
                + ") (direct down 10m: real failure;"
                + " next leg ownkey)"
                + (r.rawHead == null
                        || r.rawHead.isEmpty()
                        ? "" : " raw=" + r.rawHead));
        noteTtsFail(BorrowHealth.mapErr(
                        r.stage + " " + r.detail
                                + " http=" + r.httpCode),
                "stage=" + r.stage + " http="
                        + r.httpCode + " " + r.detail,
                r.stage + "-fail");
        return 0;
    }

    // ------------------------------------------------------------------
    // v1154: 自带 Key 语音腿（回退链中级）——合成在
    // App 进程（OwnKeyTtsBridge，Key 不出 App 进
    // 程），本腿只发单、等回执、播它落盘的 PCM。
    // ------------------------------------------------------------------

    private static final long OWNKEY_WAIT_MS =
            25000;
    // v1196: 试听单等待放宽到 50 秒——合成端读超
    // 时 30 秒 + 连接 8 秒，旧版一律等 25 秒，平台
    // 冷启动慢于 25 秒时终局回执到达即被当迟到
    // 丢弃、只报笼统「没回音」。播报单保持 25 秒
    // （回退系统腿不拖队列），试听是用户盯着等，
    // 给足合成时间。
    private static final long OWNKEY_TEST_WAIT_MS =
            50000;

    private static final class OwnKeyWait {
        final CountDownLatch latch =
                new CountDownLatch(1);
        // v1196: 接单回执到达位——超时时据此区分
        // 「没人接单」与「已接单合成慢」。
        volatile boolean acked;
        volatile boolean ok;
        volatile String path = "";
        volatile String uri = "";
        volatile long bytes;
        volatile String why = "";
        volatile String msg = "";
    }

    private static final ConcurrentHashMap<Long,
            OwnKeyWait> OWNKEY_PENDING =
            new ConcurrentHashMap<>();
    private static volatile boolean
            ownKeyReceiverReady;

    private static void ensureOwnKeyReceiver(
            final Context ac) {
        if (ownKeyReceiverReady) {
            return;
        }
        synchronized (VoiceAnnouncer.class) {
            if (ownKeyReceiverReady) {
                return;
            }
            try {
                IntentFilter filter = new IntentFilter(
                        OwnKeyTtsBridge.ACTION_REPLY);
                BroadcastReceiver receiver =
                        new BroadcastReceiver() {
                            @Override
                            public void onReceive(
                                    Context c,
                                    Intent intent) {
                                if (intent == null) {
                                    return;
                                }
                                long id = intent
                                        .getLongExtra(
                                                "id", 0L);
                                OwnKeyWait w =
                                        OWNKEY_PENDING
                                                .get(id);
                                String stage = intent
                                        .getStringExtra(
                                                "stage");
                                if (w == null) {
                                    // v1196: 迟到回执
                                    // 不再静默丢——日志
                                    // 留痕，判读「合成
                                    // 其实成了只是慢」。
                                    log("Voice ownkey"
                                            + " late-reply"
                                            + " id=" + id
                                            + " stage="
                                            + stage
                                            + " ok="
                                            + intent
                                            .getBooleanExtra(
                                                    "ok",
                                                    false)
                                            + " why="
                                            + intent
                                            .getStringExtra(
                                                    "why"));
                                    return;
                                }
                                if ("ack".equals(stage)) {
                                    w.acked = true;
                                    log("Voice ownkey"
                                            + " ack id="
                                            + id);
                                    return;
                                }
                                w.ok = intent
                                        .getBooleanExtra(
                                                "ok",
                                                false);
                                String p = intent
                                        .getStringExtra(
                                                "path");
                                w.path = p == null
                                        ? "" : p;
                                String u = intent
                                        .getStringExtra(
                                                "uri");
                                w.uri = u == null
                                        ? "" : u;
                                w.bytes = intent
                                        .getLongExtra(
                                                "bytes",
                                                0L);
                                String why = intent
                                        .getStringExtra(
                                                "why");
                                w.why = why == null
                                        ? "" : why;
                                String msg = intent
                                        .getStringExtra(
                                                "msg");
                                w.msg = msg == null
                                        ? "" : msg;
                                w.latch.countDown();
                            }
                        };
                try {
                    Method m = Context.class.getMethod(
                            "registerReceiver",
                            BroadcastReceiver.class,
                            IntentFilter.class,
                            int.class);
                    // 2 = RECEIVER_EXPORTED
                    m.invoke(ac, receiver, filter,
                            Integer.valueOf(2));
                } catch (Throwable t) {
                    ac.registerReceiver(receiver,
                            filter);
                }
                ownKeyReceiverReady = true;
            } catch (Throwable t) {
                log("Voice ownkey receiver fail " + t);
            }
        }
    }

    /**
     * @return 1 = 已念；2 = 已播出部分后失败（不回
     *         退防双声）；0 = 失败/不可用，回退。
     */
    private static int deliverOwnKey(Item it,
            boolean forceSpeaker) {
        Context ac = appCtx;
        if (ac == null || !ownKeyTtsAvailable()) {
            it.ownKeyFailWhy = "not-ready";
            it.ownKeyFailMsg = "自带 Key 语音未就绪";
            return 0;
        }
        ensureOwnKeyReceiver(ac);
        long id = REQ_SEQ.incrementAndGet();
        OwnKeyWait w = new OwnKeyWait();
        OWNKEY_PENDING.put(id, w);
        boolean isTest = it.ownKeyOnly
                || it.testId != 0 || it.testTag != null;
        try {
            Intent ask = new Intent(
                    OwnKeyTtsBridge.ACTION_ASK);
            ask.setPackage("com.chenan.flymebobo");
            ask.putExtra("id", id);
            ask.putExtra("text", it.text);
            ask.putExtra("speed",
                    FeatureFlags.voiceRate);
            // v1198: 试听标记随单——合成侧解码再
            // 失败时试听可 MediaPlayer 直播兜底，
            // 播报单不走（出口/打断规矩在本口）。
            ask.putExtra("test", isTest);
            // v1155: 逐行试听指定音色时随单带上
            // （合成侧按当前模型口径解析、只听不
            // 改配置）。
            if (it.testVoice != null
                    && !it.testVoice.isEmpty()) {
                ask.putExtra("voice", it.testVoice);
            }
            ac.sendBroadcast(ask);
        } catch (Throwable t) {
            OWNKEY_PENDING.remove(id);
            it.ownKeyFailWhy = "send-fail";
            it.ownKeyFailMsg = String.valueOf(t);
            log("Tts src=none why=ownkey-send-fail"
                    + ownKeyWhySuffix());
            return 0;
        }
        long waitMs = isTest ? OWNKEY_TEST_WAIT_MS
                : OWNKEY_WAIT_MS;
        // v1354: 分片等回执——等合成期间打开面板，
        // 代次一变即停，不等满 25 秒、也不播回来的
        // PCM（回 2 = 已处置、不回退防双声）。
        long seq0 = sPanelStopSeq;
        int aw = awaitPanelAware(w.latch, waitMs,
                seq0);
        OWNKEY_PENDING.remove(id);
        if (aw == 2) {
            log("Voice panel-stop ownkey node="
                    + nodeName(it.node));
            return 2;
        }
        boolean done = aw == 0;
        if (!done) {
            // v1196: 超时具名两分——没接单回执 =
            // 接单口不在岗（通知监听未连/接收器未
            // 注册）；有接单回执 = 合成真慢。旧版
            // 一句「合成超时，App 进程没回音」把
            // 两种病混成一团（2026-12-11 02:54
            // 真机截图，App 前台活着照样报）。
            if (!w.acked) {
                it.ownKeyFailWhy = "no-ack";
                it.ownKeyFailMsg = "合成单没人接"
                        + "（接单口没注册：通知监听"
                        + "还没连上时会出现），稍等"
                        + "几秒再点一次试听";
                log("Tts src=none why=ownkey-no-ack"
                        + " waitMs=" + waitMs
                        + ownKeyWhySuffix());
            } else {
                it.ownKeyFailWhy = "synth-timeout";
                it.ownKeyFailMsg = "App 已接单，"
                        + "但合成超过 " + (waitMs / 1000)
                        + " 秒没回——平台或网络慢";
                log("Tts src=none"
                        + " why=ownkey-synth-timeout"
                        + " waitMs=" + waitMs
                        + ownKeyWhySuffix());
            }
            return 0;
        }
        if (!w.ok) {
            it.ownKeyFailWhy = w.why;
            it.ownKeyFailMsg = w.msg;
            log("Tts src=none why=ownkey-" + w.why
                    + (w.msg.isEmpty() ? ""
                            : " msg=" + w.msg)
                    + ownKeyWhySuffix());
            return 0;
        }
        if ("ok-direct".equals(w.why)) {
            // v1198: 试听解码失败后合成侧已
            // MediaPlayer 直播完，本口认账记已
            // 念，不再开 PCM（无文件交付）。
            log("Voice via ownkey-direct node="
                    + nodeName(it.node) + " len="
                    + it.text.length());
            log("Tts src=ownkey why=ok-direct");
            return 1;
        }
        // v1354: 合成期间打开面板——PCM 到了也不播
        // （回 2 = 已处置、不回退防双声）。
        if (sPanelStopSeq != seq0) {
            log("Voice panel-stop ownkey node="
                    + nodeName(it.node)
                    + " (after synth)");
            return 2;
        }
        String[] step = new String[] {""};
        java.io.InputStream pin =
                openPcm(ac, w.uri, w.path, step);
        int played = pin == null ? 0
                : playPcmStream(ac, pin, w.bytes,
                        forceSpeaker,
                        nodeName(it.node), step, seq0);
        deletePcm(ac, w.uri, w.path);
        if (played == 1) {
            lastPlayedMs = w.bytes * 1000L
                    / (OwnKeyTts.SAMPLE_RATE * 2L);
            log("Voice via ownkey node="
                    + nodeName(it.node) + " len="
                    + it.text.length() + " bytes="
                    + w.bytes + " voice="
                    + OwnKeyTts.voiceLogTagForModel(
                            FeatureFlags.aiTtsModel,
                            it.testVoice != null
                                    ? it.testVoice
                                    : FeatureFlags
                                            .aiTtsVoice,
                            null)
                    + " model=" + FeatureFlags
                            .aiTtsModel);
            log("Tts src=ownkey why=ok");
            return 1;
        }
        if (played == 2) {
            lastPlayedMs = w.bytes * 1000L
                    / (OwnKeyTts.SAMPLE_RATE * 2L);
            log("Voice ownkey partial node="
                    + nodeName(it.node)
                    + " (no fallback, avoid double)");
            log("Tts src=ownkey why=played-partial");
            return 2;
        }
        it.ownKeyFailWhy = "play-fail:" + step[0];
        it.ownKeyFailMsg = "合成好了但没播出来"
                + "（断在：" + playStepName(step[0])
                + "）";
        log("Tts src=none why=ownkey-play-fail"
                + " step=" + step[0]
                + ownKeyWhySuffix());
        return 0;
    }

    // ------------------------------------------------------------------
    // v1156: 主设备委托腿（数据走主设备·语音）——
    // 本腿只发单、等回执、播回传的 PCM：合成动作
    // 在 App 进程的 PrimaryTts 里经 CfgShare 委托
    // 主设备（主设备用它的借道/自带 Key 腿合成）。
    // 委托开关状态（从设备 + AI 开；v1358 安全开
    // 关取消）由 App 进程算好、经 SettingsStore
    // 镜像递来（FeatureFlags.ttsViaPrimary），本
    // 腿不猜。回执带回
    // 往返字节数与耗时，如实打 Tts src=primary。
    // ------------------------------------------------------------------

    private static final long PRIMARY_WAIT_MS =
            40000;

    private static final class PrimaryWait {
        final CountDownLatch latch =
                new CountDownLatch(1);
        volatile boolean ok;
        volatile String path = "";
        volatile String uri = "";
        volatile long bytes;
        volatile long ms;
        volatile String why = "";
        volatile String leg = "";
    }

    private static final ConcurrentHashMap<Long,
            PrimaryWait> PRIMARY_PENDING =
            new ConcurrentHashMap<>();
    private static volatile boolean
            primaryReceiverReady;

    private static void ensurePrimaryReceiver(
            final Context ac) {
        if (primaryReceiverReady) {
            return;
        }
        synchronized (VoiceAnnouncer.class) {
            if (primaryReceiverReady) {
                return;
            }
            try {
                IntentFilter filter = new IntentFilter(
                        PrimaryTts.ACTION_REPLY);
                BroadcastReceiver receiver =
                        new BroadcastReceiver() {
                            @Override
                            public void onReceive(
                                    Context c,
                                    Intent intent) {
                                if (intent == null) {
                                    return;
                                }
                                long id = intent
                                        .getLongExtra(
                                                "id", 0L);
                                PrimaryWait w =
                                        PRIMARY_PENDING
                                                .get(id);
                                if (w == null) {
                                    return;
                                }
                                w.ok = intent
                                        .getBooleanExtra(
                                                "ok",
                                                false);
                                String p = intent
                                        .getStringExtra(
                                                "path");
                                w.path = p == null
                                        ? "" : p;
                                String u = intent
                                        .getStringExtra(
                                                "uri");
                                w.uri = u == null
                                        ? "" : u;
                                w.bytes = intent
                                        .getLongExtra(
                                                "bytes",
                                                0L);
                                w.ms = intent
                                        .getLongExtra(
                                                "ms", 0L);
                                String why = intent
                                        .getStringExtra(
                                                "why");
                                w.why = why == null
                                        ? "" : why;
                                String leg = intent
                                        .getStringExtra(
                                                "leg");
                                w.leg = leg == null
                                        ? "" : leg;
                                w.latch.countDown();
                            }
                        };
                try {
                    Method m = Context.class.getMethod(
                            "registerReceiver",
                            BroadcastReceiver.class,
                            IntentFilter.class,
                            int.class);
                    // 2 = RECEIVER_EXPORTED
                    m.invoke(ac, receiver, filter,
                            Integer.valueOf(2));
                } catch (Throwable t) {
                    ac.registerReceiver(receiver,
                            filter);
                }
                primaryReceiverReady = true;
            } catch (Throwable t) {
                log("Voice primary receiver fail "
                        + t);
            }
        }
    }

    /**
     * @return 1 = 已念；2 = 已播出部分后失败（不回
     *         退防双声）；0 = 委托不成，回落现行链。
     */
    private static int deliverPrimary(Item it,
            boolean forceSpeaker) {
        Context ac = appCtx;
        if (ac == null) {
            return 0;
        }
        ensurePrimaryReceiver(ac);
        long id = REQ_SEQ.incrementAndGet();
        PrimaryWait w = new PrimaryWait();
        PRIMARY_PENDING.put(id, w);
        long t0 = System.currentTimeMillis();
        try {
            Intent ask = new Intent(
                    PrimaryTts.ACTION_ASK);
            ask.setPackage("com.chenan.flymebobo");
            ask.putExtra("id", id);
            ask.putExtra("text", it.text);
            ac.sendBroadcast(ask);
        } catch (Throwable t) {
            PRIMARY_PENDING.remove(id);
            log("Tts src=none why=primary-send-fail");
            return 0;
        }
        // v1354: 分片等回执——等委托合成期间打开面
        // 板，代次一变即停，不等满 40 秒、也不播回
        // 来的 PCM（回 2 = 已处置、不回退防双声）。
        long seq0 = sPanelStopSeq;
        int aw = awaitPanelAware(w.latch,
                PRIMARY_WAIT_MS, seq0);
        PRIMARY_PENDING.remove(id);
        if (aw == 2) {
            log("Voice panel-stop primary node="
                    + nodeName(it.node));
            return 2;
        }
        boolean done = aw == 0;
        if (!done) {
            log("Tts src=none why=primary-timeout");
            return 0;
        }
        if (!w.ok) {
            log("Tts src=none why=primary-" + w.why
                    + " ms=" + w.ms);
            return 0;
        }
        // v1354: 合成期间打开面板——PCM 到了也不播
        // （回 2 = 已处置、不回退防双声）。
        if (sPanelStopSeq != seq0) {
            log("Voice panel-stop primary node="
                    + nodeName(it.node)
                    + " (after synth)");
            return 2;
        }
        String[] step = new String[] {""};
        java.io.InputStream pin =
                openPcm(ac, w.uri, w.path, step);
        int played = pin == null ? 0
                : playPcmStream(ac, pin, w.bytes,
                        forceSpeaker,
                        nodeName(it.node), step, seq0);
        deletePcm(ac, w.uri, w.path);
        long wall = System.currentTimeMillis() - t0;
        if (played == 1) {
            lastPlayedMs = w.bytes * 1000L
                    / (OwnKeyTts.SAMPLE_RATE * 2L);
            log("Voice via primary node="
                    + nodeName(it.node) + " len="
                    + it.text.length() + " bytes="
                    + w.bytes + " leg=" + w.leg
                    + " ms=" + w.ms + " wall=" + wall);
            log("Tts src=primary why=ok bytes="
                    + w.bytes + " ms=" + w.ms);
            return 1;
        }
        if (played == 2) {
            lastPlayedMs = w.bytes * 1000L
                    / (OwnKeyTts.SAMPLE_RATE * 2L);
            log("Voice primary partial node="
                    + nodeName(it.node)
                    + " (no fallback, avoid double)");
            log("Tts src=primary why=played-partial"
                    + " bytes=" + w.bytes
                    + " ms=" + w.ms);
            return 2;
        }
        log("Tts src=none why=primary-play-fail"
                + " step=" + step[0]);
        return 0;
    }

    /** v1156: 主设备侧借道抓取服务（XposedEntry
     *  收到 ACTION_PRIMARY_TTS_ASK 转来）：本机是
     *  主设备时，替副设备用本机借道腿合成——只合
     *  成不播放，PCM 落盘后回执 App 进程的
     *  PrimaryTts，由它经 CfgShare 回传。证的取
     *  法与 deliverDirect 同口径（存货 → 现要 →
     *  无脸唤醒 → 存货兜底），401 换证重试一次；
     *  成败照常进借道语音分账（这是主设备真实的
     *  一次借道合成）。抓取上限与 CfgShare 的回
     *  传上限同值，超了如实回 too-big。 */
    public static void servePrimaryCapture(
            Context ctx, Intent intent) {
        if (ctx == null || intent == null) {
            return;
        }
        Context ac0 = ctx.getApplicationContext();
        final Context ac = ac0 != null ? ac0 : ctx;
        appCtx = ac;
        final long id = intent.getLongExtra("id", 0L);
        final String text = intent.getStringExtra(
                "text");
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                servePrimaryCaptureInner(ac, id, text);
            }
        }, "primary-tts-capture");
        t.setDaemon(true);
        t.start();
    }

    private static void servePrimaryCaptureInner(
            Context ac, long id, String text) {
        String why = "fail";
        java.io.File out = null;
        long bytes = 0;
        try {
            if (text == null || text.isEmpty()) {
                why = "empty-text";
                return;
            }
            if (!FeatureFlags.voiceBorrow) {
                why = "borrow-off";
                return;
            }
            if (!TOKEN.directAllowed(
                    System.currentTimeMillis())) {
                why = "borrow-down";
                return;
            }
            // v1179: 令牌段与 deliverDirect 共
            // 用 runWithToken 一份实现（审计
            // §2-3 收口，删平行复制）；本处只
            // 传抓取版合成动作，结局按
            // failKind 映射回 serve 的 why 词
            // 表（分账 detail 由共用段按
            // serve- 前缀逐值打）。
            final String fText = text;
            TokenRun tr = runWithToken(ac,
                    new TokenSynth() {
                        @Override
                        public AicyDirectTts.Result
                                synth(String token) {
                            return AicyDirectTts
                                    .synthesizeToBytes(
                                            ac, token,
                                            fText,
                                            CfgShare
                                                    .MAX_TTS_PCM_BYTES);
                        }
                    },
                    null,
                    "serve-no-token",
                    "serve-http-401-no-fresh",
                    "serve-http-401-fresh");
            if (tr.failKind == 1) {
                why = "no-token";
                return;
            }
            if (tr.failKind == 2) {
                why = "http-401";
                return;
            }
            if (tr.failKind == 3) {
                why = "http-401-fresh";
                return;
            }
            AicyDirectTts.Result r = tr.result;
            if (r.status == AicyDirectTts.ST_OK
                    && r.audio != null) {
                java.io.File dir = new java.io.File(
                        "/sdcard/flymebobo/primary_tts");
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                out = new java.io.File(dir,
                        "cap_" + id + ".pcm");
                java.io.FileOutputStream fos =
                        new java.io.FileOutputStream(
                                out);
                fos.write(r.audio);
                fos.close();
                bytes = r.audio.length;
                noteTtsOk();
                log("Voice serve-capture ok bytes="
                        + bytes + " speaker="
                        + r.speaker);
                why = "ok";
                return;
            }
            if (r.status
                    == AicyDirectTts.ST_NO_AUDIO) {
                noteTtsFail(BorrowHealth.CODE_HTTP,
                        "serve-no-audio http="
                                + r.httpCode,
                        "no-audio");
                why = "no-audio";
                return;
            }
            if (r.detail != null
                    && r.detail.startsWith(
                            "too-big")) {
                why = "too-big";
                return;
            }
            TOKEN.noteRealFailure(
                    System.currentTimeMillis());
            noteTtsFail(BorrowHealth.mapErr(
                            r.stage + " " + r.detail
                                    + " http="
                                    + r.httpCode),
                    "serve stage=" + r.stage
                            + " http=" + r.httpCode
                            + " " + r.detail,
                    r.stage + "-fail");
            why = r.stage + "-fail";
        } catch (Throwable t) {
            log("Voice serve-capture fail " + t);
            why = "exception";
        } finally {
            try {
                Intent rep = new Intent(
                        ACTION_PRIMARY_TTS_REPLY);
                rep.setPackage(
                        "com.chenan.flymebobo");
                rep.putExtra("id", id);
                rep.putExtra("ok", "ok".equals(why)
                        && out != null);
                if (out != null) {
                    rep.putExtra("path",
                            out.getAbsolutePath());
                }
                rep.putExtra("bytes", bytes);
                rep.putExtra("why", why);
                ac.sendBroadcast(rep);
            } catch (Throwable ignored) {
            }
        }
    }

    /** v1195: 经 PcmStoreProvider 开 PCM 流（路径
     *  直读在 SystemUI 侧被分区存储挡，见
     *  PcmStoreProvider 头注——旧版 exists() 守卫
     *  静默 return 0 就是「合成好了但没播出来」的
     *  病根）。uri 开不成再试路径兜底；两路都断
     *  时 step 写明断在哪一路。 */
    private static java.io.InputStream openPcm(
            Context ctx, String uri, String path,
            String[] step) {
        if (uri != null && !uri.isEmpty()) {
            try {
                java.io.InputStream in = ctx
                        .getContentResolver()
                        .openInputStream(
                                android.net.Uri
                                        .parse(uri));
                if (in != null) {
                    return in;
                }
                step[0] = "open-provider-null";
            } catch (Throwable e) {
                step[0] = "open-provider:"
                        + e.getClass()
                                .getSimpleName();
                log("Voice pcm open provider fail "
                        + e);
            }
        }
        if (path != null && !path.isEmpty()) {
            try {
                java.io.File f =
                        new java.io.File(path);
                if (f.exists() && f.length() > 0) {
                    return new java.io
                            .FileInputStream(f);
                }
                if (step[0].isEmpty()) {
                    step[0] = "open-path-missing";
                }
            } catch (Throwable e) {
                if (step[0].isEmpty()) {
                    step[0] = "open-path:"
                            + e.getClass()
                                    .getSimpleName();
                }
                log("Voice pcm open path fail " + e);
            }
        }
        if (step[0].isEmpty()) {
            step[0] = "open-none";
        }
        return null;
    }

    /** 播完回收 PCM（Provider delete 为主、路径删
     *  兜底；残留另有 App 侧 10 分钟清扫）。 */
    private static void deletePcm(Context ctx,
            String uri, String path) {
        try {
            if (uri != null && !uri.isEmpty()) {
                ctx.getContentResolver().delete(
                        android.net.Uri.parse(uri),
                        null, null);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (path != null && !path.isEmpty()) {
                new java.io.File(path).delete();
            }
        } catch (Throwable ignored) {
        }
    }

    /** 播放失败步名 → 弹窗人话（回执 why 带英文
     *  步名、弹窗带中文，下次截图可判读）。 */
    private static String playStepName(String step) {
        if (step == null || step.isEmpty()) {
            return "未知一步";
        }
        if (step.startsWith("open-provider")) {
            return "取合成文件（Provider 通道）";
        }
        if (step.startsWith("open-path")) {
            return "取合成文件（路径兜底）";
        }
        if (step.startsWith("open-none")) {
            return "取合成文件（无地址）";
        }
        if (step.startsWith("empty")) {
            return "合成文件为空";
        }
        if (step.startsWith("track-build")) {
            return "建播放器";
        }
        if (step.startsWith("write")) {
            return "喂播放器";
        }
        return step;
    }

    /** 播一整份 24kHz/16bit/单声道 PCM 流（自带
     *  Key / 主设备委托腿的合成产物）：音频焦点与
     *  借道腿同款（瞬时、可压低他人），
     *  forceSpeaker 时钉内置扬声器（与交付漏斗的
     *  有效出口同口径）。失败时 step 写明断点。
     *  @return 1 = 播完；2 = 播出部分后失败；
     *          0 = 没播出。 */
    private static int playPcmStream(Context ctx,
            java.io.InputStream pin, long total,
            boolean forceSpeaker, String node,
            String[] step, long seq0) {
        if (ctx == null || pin == null) {
            step[0] = "open-none";
            return 0;
        }
        if (total <= 0) {
            step[0] = "empty";
            try {
                pin.close();
            } catch (Throwable ignored) {
            }
            return 0;
        }
        String phase = "track-build";
        AudioTrack track = null;
        AudioManager am = null;
        AudioFocusRequest focusReq = null;
        boolean focusGranted = false;
        long written = 0;
        // v1177: 装表/钉制校验的本地账（finally
        // 里 stop 之前采样打 Voice play 回执）。
        boolean playStarted = false;
        boolean pinAttempted = false;
        boolean pinOk = false;
        String pinDevice = "";
        String pinFallback = "";
        AudioDeviceInfo wantDev = null;
        try {
            try {
                am = (AudioManager) ctx
                        .getSystemService(
                                Context.AUDIO_SERVICE);
                if (am != null) {
                    AudioAttributes attrs =
                            new AudioAttributes
                                    .Builder()
                                    .setUsage(
                                            AudioAttributes
                                                    .USAGE_NOTIFICATION)
                                    .setContentType(
                                            AudioAttributes
                                                    .CONTENT_TYPE_SPEECH)
                                    .build();
                    focusReq = new AudioFocusRequest
                            .Builder(AudioManager
                                    .AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                            .setAudioAttributes(attrs)
                            .setWillPauseWhenDucked(
                                    false)
                            .build();
                    focusGranted = am
                            .requestAudioFocus(focusReq)
                            == AudioManager
                                    .AUDIOFOCUS_REQUEST_GRANTED;
                }
            } catch (Throwable ignored) {
            }
            int rate = OwnKeyTts.SAMPLE_RATE;
            int minBuf = AudioTrack.getMinBufferSize(
                    rate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (minBuf <= 0) {
                minBuf = rate;
            }
            AudioAttributes attrs =
                    new AudioAttributes.Builder()
                            .setUsage(AudioAttributes
                                    .USAGE_NOTIFICATION)
                            .setContentType(
                                    AudioAttributes
                                            .CONTENT_TYPE_SPEECH)
                            .build();
            AudioFormat format =
                    new AudioFormat.Builder()
                            .setSampleRate(rate)
                            .setChannelMask(
                                    AudioFormat
                                            .CHANNEL_OUT_MONO)
                            .setEncoding(AudioFormat
                                    .ENCODING_PCM_16BIT)
                            .build();
            track = new AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(
                            Math.max(minBuf, rate))
                    .setTransferMode(
                            AudioTrack.MODE_STREAM)
                    .build();
            if (forceSpeaker) {
                // v1177: 钉制返回值收下（旧版连
                // 同异常一起吞），play 后还要读
                // 实际路由校验落位（见下方）。
                try {
                    wantDev =
                            builtinSpeakerDevice(ctx);
                    if (wantDev != null) {
                        pinAttempted = true;
                        pinDevice = AicyDirectTts
                                .devDesc(wantDev);
                        pinOk = track
                                .setPreferredDevice(
                                        wantDev);
                    }
                } catch (Throwable ignored) {
                }
            } else {
                pinFallback = "unpinned";
            }
            track.play();
            playStarted = true;
            // v1177: 钉制落位校验 + 自愈（与借
            // 道腿 AicyDirectTts.verifyRoute 同
            // 口径）：实际路由不是内置扬声器就
            // 复钉一次，再不落位撤钉放回默认路
            // 由——默认路由是 v1162 前实证可闻
            // 的老路，宁可回老路不许静默播放。
            if (forceSpeaker && wantDev != null) {
                try {
                    try {
                        Thread.sleep(30);
                    } catch (Throwable ignored) {
                    }
                    AudioDeviceInfo rd =
                            track.getRoutedDevice();
                    if (rd != null
                            && rd.getType()
                                    == AudioDeviceInfo
                                            .TYPE_BUILTIN_SPEAKER) {
                        pinFallback = "none";
                    } else {
                        boolean ok2 = false;
                        try {
                            ok2 = track
                                    .setPreferredDevice(
                                            wantDev);
                        } catch (Throwable ignored) {
                        }
                        try {
                            Thread.sleep(30);
                        } catch (Throwable ignored) {
                        }
                        rd = track.getRoutedDevice();
                        if (rd != null
                                && rd.getType()
                                        == AudioDeviceInfo
                                                .TYPE_BUILTIN_SPEAKER) {
                            pinFallback = "repinned";
                            pinOk = ok2;
                        } else {
                            try {
                                track.setPreferredDevice(
                                        null);
                            } catch (Throwable ignored) {
                            }
                            pinFallback =
                                    "default-route";
                        }
                    }
                } catch (Throwable t) {
                    pinFallback = "verify-fail";
                }
            }
            phase = "write";
            java.io.InputStream fis = pin;
            try {
                byte[] buf = new byte[8192];
                int n;
                while ((n = fis.read(buf)) > 0) {
                    // v1354: 播 PCM 途中打开面板——
                    // 停喂数据（回 2 = 已处置、不回
                    // 退防双声；finally 里停轨收声）。
                    if (sPanelStopSeq != seq0) {
                        step[0] = "panel-stop";
                        log("Voice panel-stop pcm"
                                + " node=" + node);
                        return 2;
                    }
                    int off = 0;
                    while (off < n) {
                        int wn = track.write(buf, off,
                                n - off);
                        if (wn < 0) {
                            throw new IllegalStateException(
                                    "track write " + wn);
                        }
                        off += wn;
                        written += wn;
                    }
                }
            } finally {
                fis.close();
            }
            // 等尾音播完再收（按未播字节折算，上限
            // 45 秒与系统腿 TTS_UTTERANCE_CAP 同量级）。
            long remain = total - track
                    .getPlaybackHeadPosition() * 2L;
            long waitMs = Math.min(45000L,
                    Math.max(0L, remain) * 1000L
                            / (rate * 2L) + 300L);
            if (waitMs > 0) {
                // v1354: 等尾音改分片睡——等的过程
                // 中打开面板即停，不等满 45 秒。
                long sleepEnd = System
                        .currentTimeMillis() + waitMs;
                while (System.currentTimeMillis()
                        < sleepEnd) {
                    if (sPanelStopSeq != seq0) {
                        step[0] = "panel-stop";
                        log("Voice panel-stop pcm"
                                + " node=" + node
                                + " (drain)");
                        return 2;
                    }
                    try {
                        Thread.sleep(Math.min(100L,
                                sleepEnd - System
                                        .currentTimeMillis()));
                    } catch (InterruptedException
                            ignored) {
                        break;
                    }
                }
            }
            if (written == 0) {
                step[0] = "write-empty";
            }
            return written > 0 ? 1 : 0;
        } catch (Throwable t) {
            step[0] = phase + ":"
                    + t.getClass().getSimpleName();
            log("Voice pcm play fail step=" + step[0]
                    + " " + t);
            return written > 0 ? 2 : 0;
        } finally {
            // v1177: 装表——stop 之前采播放实况
            // 打 Voice play 回执（实际路由/音
            // 量/焦点/状态/钉制/播放头），与借
            // 道腿同格式。
            if (track != null && playStarted) {
                try {
                    int st = track.getPlayState();
                    long head = track
                            .getPlaybackHeadPosition()
                            & 0xffffffffL;
                    AudioDeviceInfo rd = null;
                    try {
                        rd = track.getRoutedDevice();
                    } catch (Throwable ignored) {
                    }
                    int vol = -1;
                    int vmax = -1;
                    if (am != null) {
                        try {
                            vol = am.getStreamVolume(
                                    AudioManager
                                            .STREAM_NOTIFICATION);
                            vmax = am
                                    .getStreamMaxVolume(
                                            AudioManager
                                                    .STREAM_NOTIFICATION);
                        } catch (Throwable ignored) {
                        }
                    }
                    lastPlayRouted =
                            AicyDirectTts.devDesc(rd);
                    log("Voice play node=" + node
                            + " routed="
                            + AicyDirectTts.devDesc(rd)
                            + " vol=" + vol + "/" + vmax
                            + " focus=" + (focusGranted
                                    ? "granted"
                                    : "denied")
                            + " state="
                            + playStateName(st)
                            + " pin=" + (!pinAttempted
                                    ? "none"
                                    : (pinOk ? "ok"
                                            : "fail"))
                            + " pindev="
                            + (pinDevice.isEmpty()
                                    ? "-" : pinDevice)
                            + " pinfb="
                            + (pinFallback.isEmpty()
                                    ? "none"
                                    : pinFallback)
                            + " head=" + head + "/"
                            + (written / 2));
                } catch (Throwable ignored) {
                }
            }
            try {
                if (track != null) {
                    track.stop();
                }
            } catch (Throwable ignored) {
            }
            try {
                if (track != null) {
                    track.release();
                }
            } catch (Throwable ignored) {
            }
            try {
                if (am != null && focusGranted
                        && focusReq != null) {
                    am.abandonAudioFocusRequest(
                            focusReq);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /** v1154: 自带 Key 通道音色试听（XposedEntry
     *  收到 ACTION_OWNKEY_TTS_TEST 后转调）——与
     *  speakTest 同口径走串行队列，只把交付标记成
     *  ownKeyOnly（直走自带 Key 腿）；总开关关时只
     *  打一行 blocked 不念。 */
    public static void speakOwnKeyTest(Context ctx) {
        speakOwnKeyTest(ctx, null, 0L);
    }

    /** v1155: 带指定音色的试听（AiTtsVoiceActivity
     *  逐行试听钮）——voice 非空 = 听这个音色（不
     *  动通道已选配置）；testId != 0 = 页面发起，
     *  堵点与交付结果都回 ACTION_OWNKEY_TTS_-
     *  TEST_RESULT 让页面如实提示。 */
    public static void speakOwnKeyTest(Context ctx,
            String voice, long testId) {
        speakOwnKeyTest(ctx, voice, testId, null);
    }

    /** v1178: 发声测试版自带 Key 试听（tag 非空
     * = 设置页「发声测试」钮发起）：堵点与交付结
     * 果经 ACTION_VOICE_TEST_RESULT 回反馈行
     * （与 testId 的音色页回执各走各账）。 */
    public static void speakOwnKeyTest(Context ctx,
            String voice, long testId, String tag) {
        try {
            if (ctx != null) {
                Context ac = ctx
                        .getApplicationContext();
                appCtx = ac != null ? ac : ctx;
                ensureOwnKeyReceiver(appCtx);
            }
            log("Voice ownkey-test start master="
                    + FeatureFlags.voiceAnnounce
                    + " ready=" + ownKeyTtsAvailable()
                    + " voice=" + OwnKeyTts
                            .voiceLogTagForModel(
                                    FeatureFlags
                                            .aiTtsModel,
                                    voice != null
                                            ? voice
                                            : FeatureFlags
                                                    .aiTtsVoice,
                                    null)
                    + " model=" + FeatureFlags
                            .aiTtsModel);
            if (!FeatureFlags.voiceAnnounce) {
                log("Voice ownkey-test blocked:"
                        + " master off");
                if (testId != 0) {
                    sendOwnKeyTestResultRaw(testId,
                            false, "blocked",
                            "master-off",
                            "语音播报总开关是关的，"
                                    + "先打开才能试听");
                }
                if (tag != null) {
                    reportTestResult(appCtx, tag,
                            false,
                            "没出声：播报总开关是关的");
                }
                return;
            }
            if (!ownKeyTtsAvailable()) {
                log("Voice ownkey-test blocked:"
                        + " ownkey tts not ready"
                        + " (mirror aiTtsReady=false)");
                if (testId != 0) {
                    sendOwnKeyTestResultRaw(testId,
                            false, "blocked",
                            "not-ready",
                            "自带 Key 语音未就绪：先在"
                                    + " AI 通道里填好 Key"
                                    + " 与接口地址并保存"
                                    + "一次");
                }
                if (tag != null) {
                    reportTestResult(appCtx, tag,
                            false,
                            "没出声：自带 Key 语音未就"
                                    + "绪（先在 AI 通道填"
                                    + "好 Key 与接口地址并"
                                    + "保存一次）");
                }
                return;
            }
            ensureWorker();
            Item it = new Item(NODE_TEST, TEST_TEXT);
            it.ownKeyOnly = true;
            it.testVoice = voice;
            it.testId = testId;
            it.testTag = tag;
            if (!QUEUE.offer(it)) {
                log("Voice ownkey-test done"
                        + " via=queue-full (dropped)");
                if (testId != 0) {
                    sendOwnKeyTestResultRaw(testId,
                            false, "queue-full",
                            "queue-full",
                            "试听队列满了，稍后再试");
                }
                if (tag != null) {
                    reportTestResult(appCtx, tag,
                            false,
                            "没出声：播报队列已满");
                }
            }
        } catch (Throwable t) {
            log("Voice ownkey-test fail " + t);
            if (testId != 0) {
                sendOwnKeyTestResultRaw(testId, false,
                        "fail", "exception",
                        String.valueOf(t));
            }
            if (tag != null) {
                reportTestResult(appCtx, tag, false,
                        "没出声：试听入口异常 " + t);
            }
        }
    }

    /** v1155: 试听结果回执组装（交付完成的从
     *  Item 取失败详情；堵点用 Raw 版直接发）。 */
    private static void sendOwnKeyTestResult(
            Item it, boolean ok, String via) {
        sendOwnKeyTestResultRaw(it.testId, ok, via,
                ok ? "" : "ownkey-" + it.ownKeyFailWhy,
                it.ownKeyFailMsg);
    }

    private static void sendOwnKeyTestResultRaw(
            long testId, boolean ok, String via,
            String why, String msg) {
        try {
            Context ac = appCtx;
            if (ac == null) {
                return;
            }
            Intent it = new Intent(
                    ACTION_OWNKEY_TTS_TEST_RESULT);
            it.setPackage("com.chenan.flymebobo");
            it.putExtra("testId", testId);
            it.putExtra("ok", ok);
            it.putExtra("via", via == null ? "" : via);
            it.putExtra("why", why == null ? "" : why);
            it.putExtra("msg", msg == null ? "" : msg);
            ac.sendBroadcast(it);
            log("Voice ownkey-test result id="
                    + testId + " ok=" + ok
                    + " via=" + via + " why=" + why);
        } catch (Throwable t) {
            log("Voice ownkey-test result fail "
                    + t);
        }
    }

    // ------------------------------------------------------------------
    // 系统 TTS 腿
    // ------------------------------------------------------------------

    private static AudioAttributes speechAttrs() {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes
                        .USAGE_NOTIFICATION)
                .setContentType(AudioAttributes
                        .CONTENT_TYPE_SPEECH)
                .build();
    }

    private static void ensureTts(final Context ac) {
        if (tts != null || ttsBroken) {
            return;
        }
        synchronized (VoiceAnnouncer.class) {
            if (tts != null || ttsBroken) {
                return;
            }
            try {
                tts = new TextToSpeech(ac,
                        new TextToSpeech.OnInitListener() {
                            @Override
                            public void onInit(int status) {
                                if (status
                                        == TextToSpeech
                                                .SUCCESS) {
                                    try {
                                        int lr = tts
                                                .setLanguage(
                                                        Locale
                                                                .CHINESE);
                                        tts.setAudioAttributes(
                                                speechAttrs());
                                        tts.setOnUtteranceProgressListener(
                                                new UtteranceProgressListener() {
                                                    @Override
                                                    public void onStart(
                                                            String uid) {
                                                    }

                                                    @Override
                                                    public void onDone(
                                                            String uid) {
                                                        countDown(uid);
                                                    }

                                                    @Override
                                                    @Deprecated
                                                    public void onError(
                                                            String uid) {
                                                        countDown(uid);
                                                    }

                                                    @Override
                                                    public void onError(
                                                            String uid,
                                                            int code) {
                                                        countDown(uid);
                                                    }
                                                });
                                        ttsReady = true;
                                        log("Voice"
                                                + " system"
                                                + " tts ready"
                                                + " lang="
                                                + lr);
                                    } catch (Throwable t) {
                                        ttsBroken = true;
                                        log("Voice"
                                                + " system"
                                                + " tts init"
                                                + " cfg fail "
                                                + t);
                                    }
                                } else {
                                    ttsBroken = true;
                                    log("Voice system"
                                            + " tts init fail"
                                            + " status="
                                            + status);
                                }
                            }
                        });
            } catch (Throwable t) {
                ttsBroken = true;
                log("Voice system tts create fail "
                        + t);
            }
        }
    }

    private static void countDown(String uid) {
        if (uid == null) {
            return;
        }
        CountDownLatch l = UTTER_LATCHES.remove(uid);
        if (l != null) {
            l.countDown();
        }
    }

    /** v1137: 系统腿分发——出口钉扬声器时先走
     * 「合成到文件 + 自有播放器钉设备」路（引
     * 擎直念的轨道在引擎进程里、本进程钉不了
     * 设备）；文件路不可用（引擎不支持/合成失
     * 败/找不到内置扬声器）才回落引擎直念并在
     * 日志里写明路由未钉。不钉时直走引擎直念
     * （旧路逐值不变）。 */
    private static boolean deliverSystem(Item it,
            boolean forceSpeaker) {
        long seq0 = sPanelStopSeq;
        if (forceSpeaker
                && deliverSystemSpeakerFile(it, seq0)) {
            return true;
        }
        // v1354: 文件路被面板停播打断——不回落引擎
        // 直念（回 true = 已处置，不是不成功）。
        if (sPanelStopSeq != seq0) {
            log("Voice panel-stop system node="
                    + nodeName(it.node)
                    + " (no engine fallback)");
            return true;
        }
        return deliverSystemSpeak(it);
    }

    /** v1137: 合成到文件再以自有 MediaPlayer
     * 钉内置扬声器播出。true = 这条已由文件路
     * 交付（成败都算交付尝试完毕、回执已打）；
     * false = 文件路不可用、请调用方回落引擎
     * 直念。功耗统计时长按播放器实播间隔量
     * （与直念路 utterance 闩口径对齐）。 */
    private static boolean deliverSystemSpeakerFile(
            Item it, long seq0) {
        Context ac = appCtx;
        if (ac == null) {
            return false;
        }
        ensureTts(ac);
        long deadline = System.currentTimeMillis()
                + 5000;
        while (!ttsReady && !ttsBroken
                && System.currentTimeMillis()
                        < deadline) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                break;
            }
        }
        TextToSpeech engine = tts;
        if (engine == null || !ttsReady) {
            return false;
        }
        android.media.AudioDeviceInfo speaker =
                builtinSpeakerDevice(ac);
        if (speaker == null) {
            log("Voice outlet speaker-file no"
                    + " builtin speaker node="
                    + nodeName(it.node)
                    + " -> engine speak (route"
                    + " unforced)");
            return false;
        }
        String uid = "voicefile"
                + REQ_SEQ.incrementAndGet();
        java.io.File f = new java.io.File(
                ac.getCacheDir(), uid + ".wav");
        CountDownLatch latch = new CountDownLatch(1);
        UTTER_LATCHES.put(uid, latch);
        try {
            try {
                engine.setSpeechRate(
                        FeatureFlags.voiceRate);
                engine.setPitch(
                        FeatureFlags.voicePitch);
            } catch (Throwable ignored) {
            }
            Bundle params = new Bundle();
            int r = engine.synthesizeToFile(it.text,
                    params, f, uid);
            if (r != TextToSpeech.SUCCESS) {
                log("Voice outlet speaker-file synth"
                        + " rc=" + r + " node="
                        + nodeName(it.node)
                        + " -> engine speak (route"
                        + " unforced)");
                return false;
            }
            long capMs = (long) (TTS_UTTERANCE_CAP_MS
                    / Math.max(0.5f,
                            FeatureFlags.voiceRate))
                    + 15000;
            // v1354: 合成闩分片等——等合成期间打开面
            // 板，代次一变即停（回 false，deliver-
            // System 按代次拦住、不回落引擎直念）。
            int saw = awaitPanelAware(latch, capMs,
                    seq0);
            if (saw == 2) {
                log("Voice panel-stop system-file"
                        + " node=" + nodeName(it.node)
                        + " (synth)");
                return false;
            }
            boolean synthDone = saw == 0;
            if (!synthDone || !f.exists()
                    || f.length() == 0) {
                log("Voice outlet speaker-file synth"
                        + " timeout/empty node="
                        + nodeName(it.node)
                        + " -> engine speak (route"
                        + " unforced)");
                return false;
            }
        } catch (Throwable t) {
            log("Voice outlet speaker-file fail"
                    + " node=" + nodeName(it.node)
                    + " " + t
                    + " -> engine speak (route"
                    + " unforced)");
            return false;
        } finally {
            UTTER_LATCHES.remove(uid);
        }
        AudioManager am = (AudioManager) ac
                .getSystemService(
                        Context.AUDIO_SERVICE);
        AudioFocusRequest focusReq = null;
        boolean focusGranted = false;
        android.media.MediaPlayer mp =
                new android.media.MediaPlayer();
        try {
            if (am != null) {
                focusReq = new AudioFocusRequest
                        .Builder(AudioManager
                                .AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(speechAttrs())
                        .setWillPauseWhenDucked(false)
                        .build();
                focusGranted = am.requestAudioFocus(
                        focusReq) == AudioManager
                                .AUDIOFOCUS_REQUEST_GRANTED;
            }
            mp.setAudioAttributes(speechAttrs());
            mp.setDataSource(f.getAbsolutePath());
            // v1179: 钉制返回值收下（旧版不收、
            // 成没成全靠猜），进下方 Voice play
            // 实况回执（审计 §2-2.1 收口）。
            boolean pinOk = mp.setPreferredDevice(
                    speaker);
            final CountDownLatch playLatch =
                    new CountDownLatch(1);
            mp.setOnCompletionListener(
                    new android.media.MediaPlayer
                            .OnCompletionListener() {
                        @Override
                        public void onCompletion(
                                android.media.MediaPlayer
                                        p) {
                            playLatch.countDown();
                        }
                    });
            mp.setOnErrorListener(
                    new android.media.MediaPlayer
                            .OnErrorListener() {
                        @Override
                        public boolean onError(
                                android.media.MediaPlayer
                                        p, int what,
                                int extra) {
                            playLatch.countDown();
                            return true;
                        }
                    });
            mp.prepare();
            // v1354: 合成完、开播前再对一次代次——
            // 合成期间打开面板的，文件到了也不播。
            if (sPanelStopSeq != seq0) {
                log("Voice panel-stop system-file"
                        + " node=" + nodeName(it.node)
                        + " (before play)");
                return false;
            }
            long playT0 = System.currentTimeMillis();
            mp.start();
            // v1354: 在播的播放器记下来，面板打开时
            // onPanelOpened 当场停它。
            sCurrentSysMp = mp;
            long durMs = mp.getDuration();
            long capMs = durMs + 15000L;
            // v1354: 播完闩分片等——播途中打开面板
            // 即停，不等满上限。
            int paw = awaitPanelAware(playLatch,
                    Math.max(capMs, 5000L), seq0);
            if (paw == 2) {
                log("Voice panel-stop system-file"
                        + " node=" + nodeName(it.node)
                        + " (playing)");
                return false;
            }
            lastPlayedMs = System.currentTimeMillis()
                    - playT0;
            log("Voice via system-file node="
                    + nodeName(it.node) + " len="
                    + it.text.length() + " outlet="
                    + "speaker focus=" + focusGranted);
            // v1179: 与 P1/P2 同格式的播放实况
            // 回执（审计 §2-2.1：此前系统腿文件
            // 路是装表盲区）。MediaPlayer 无
            // routed 读取口，routed 报钉制目标
            // 设备、pin 报 setPreferredDevice
            // 的真实返回值；head 以毫秒计（本
            // 路无帧口径，字段名同、量纲注此）。
            lastPlayRouted = AicyDirectTts
                    .devDesc(speaker);
            int svol = -1, smax = -1;
            if (am != null) {
                try {
                    svol = am.getStreamVolume(
                            AudioManager
                                    .STREAM_NOTIFICATION);
                    smax = am.getStreamMaxVolume(
                            AudioManager
                                    .STREAM_NOTIFICATION);
                } catch (Throwable ignored) {
                }
            }
            log("Voice play node="
                    + nodeName(it.node)
                    + " routed=" + lastPlayRouted
                    + " vol=" + svol + "/" + smax
                    + " focus=" + (focusGranted
                            ? "granted" : "denied")
                    + " state=completed"
                    + " pin=" + (pinOk ? "ok"
                            : "fail")
                    + " pindev=" + lastPlayRouted
                    + " pinfb=none"
                    + " head=" + lastPlayedMs
                    + "/" + Math.max(durMs, 0)
                    + " (ms)");
            return true;
        } catch (Throwable t) {
            log("Voice outlet speaker-file play"
                    + " fail node=" + nodeName(it.node)
                    + " " + t
                    + " -> engine speak (route"
                    + " unforced)");
            return false;
        } finally {
            // v1354: 在播记号随播放器一起清（只清自
            // 己那台，串行交付不会撞上别条）。
            if (sCurrentSysMp == mp) {
                sCurrentSysMp = null;
            }
            try {
                mp.release();
            } catch (Throwable ignored) {
            }
            try {
                f.delete();
            } catch (Throwable ignored) {
            }
            if (am != null && focusReq != null
                    && focusGranted) {
                try {
                    am.abandonAudioFocusRequest(
                            focusReq);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** @return true = 系统 TTS 已接下这句（speak
     * rc=SUCCESS，念完/超时由 utterance 闩收尾）。 */
    private static boolean deliverSystemSpeak(
            Item it) {
        Context ac = appCtx;
        if (ac == null) {
            return false;
        }
        // v1354: 本条的停播代次快照——等引擎／等闩
        // 途中打开面板即停。
        long seq0 = sPanelStopSeq;
        ensureTts(ac);
        // 等引擎就绪（首次初始化是异步的），最多 5 秒。
        long deadline = System.currentTimeMillis() + 5000;
        while (!ttsReady && !ttsBroken
                && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                break;
            }
        }
        // v1354: 等引擎期间打开面板——还没开口，
        // 直接不念。
        if (sPanelStopSeq != seq0) {
            log("Voice panel-stop system node="
                    + nodeName(it.node)
                    + " (before speak)");
            return false;
        }
        TextToSpeech engine = tts;
        if (engine == null || !ttsReady) {
            log("Voice system tts unavailable node="
                    + nodeName(it.node));
            return false;
        }
        AudioManager am = (AudioManager) ac
                .getSystemService(Context.AUDIO_SERVICE);
        AudioFocusRequest focusReq = null;
        boolean focusGranted = false;
        String uid = "voice" + REQ_SEQ.incrementAndGet();
        CountDownLatch latch = new CountDownLatch(1);
        UTTER_LATCHES.put(uid, latch);
        try {
            if (am != null) {
                focusReq = new AudioFocusRequest.Builder(
                        AudioManager
                                .AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(speechAttrs())
                        .setWillPauseWhenDucked(false)
                        .build();
                focusGranted = am.requestAudioFocus(
                        focusReq) == AudioManager
                                .AUDIOFOCUS_REQUEST_GRANTED;
            }
            Bundle params = new Bundle();
            // v1000: 语速/音调每次发声现读（滑杆改完
            // 下一条即生效、不用重启）。
            try {
                engine.setSpeechRate(
                        FeatureFlags.voiceRate);
                engine.setPitch(FeatureFlags.voicePitch);
            } catch (Throwable ignored) {
            }
            // v1000: QUEUE_ADD 不冲旧句——队列推进靠
            // 上一条的 utterance 完成回调（下方闩），
            // 此前 QUEUE_FLUSH 在闩超时（慢语速下长
            // 文可能念过上限）接下一条时会把正在念的
            // 这条掐断。ADD 后即便闩超时，本条仍在引
            // 擎里念完、下一条排在它后面。
            // v1019: 功耗统计——系统腿实际播放毫秒
            // 按 speak→utterance 闩释放的间隔量。
            long speakT0 = System.currentTimeMillis();
            int r = engine.speak(it.text,
                    TextToSpeech.QUEUE_ADD, params, uid);
            if (r != TextToSpeech.SUCCESS) {
                log("Voice system tts speak rc=" + r
                        + " node=" + nodeName(it.node));
                return false;
            }
            log("Voice via system node="
                    + nodeName(it.node) + " len="
                    + it.text.length() + " focus="
                    + focusGranted);
            // v1000: 闩上限按语速放大（0.5 倍速时
            // 180 字可能念过 45 秒）+ 15 秒余量；闩
            // 只是防引擎假死的兜底，不是截断手段
            // （见上 QUEUE_ADD 注）。
            long capMs = (long) (TTS_UTTERANCE_CAP_MS
                    / Math.max(0.5f,
                            FeatureFlags.voiceRate))
                    + 15000;
            // v1354: 念完闩分片等——念途中打开面板，
            // onPanelOpened 已停引擎＋放闩，这里见
            // 代次变即停、不记成念完。
            int aw = awaitPanelAware(latch, capMs,
                    seq0);
            if (aw == 2 || sPanelStopSeq != seq0) {
                log("Voice panel-stop system node="
                        + nodeName(it.node));
                return false;
            }
            // v1019: 闩释放 = 本条念完（或兜底超时，
            // 此时长偏大但只在引擎假死时发生）。
            lastPlayedMs = System.currentTimeMillis()
                    - speakT0;
            return true;
        } catch (Throwable t) {
            log("Voice system tts fail node="
                    + nodeName(it.node) + " " + t);
        } finally {
            UTTER_LATCHES.remove(uid);
            if (am != null && focusReq != null
                    && focusGranted) {
                try {
                    am.abandonAudioFocusRequest(focusReq);
                } catch (Throwable ignored) {
                }
            }
        }
        return false;
    }
}
