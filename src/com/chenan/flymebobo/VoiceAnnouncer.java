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
import android.media.AudioManager;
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
 * 置组的上游），判定用当刻粗定位（last-known，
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
    // v994: 设置页试听专用伪节点（不走范围开关）。
    public static final int NODE_TEST = 99;

    /** v994: 设置页「试听」广播（MainActivity 发、
     * XposedEntry 在 SystemUI 侧收下转 speakTest）。 */
    public static final String ACTION_VOICE_TEST =
            "com.chenan.flymebobo.VOICE_TEST";
    public static final String TEST_TEXT =
            "语音播报测试，一切正常";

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
        // v1058: 源通知（到达/消息节点在入队时递
        // 进来）——临时静默门的入队判定与交付前
        // 复查都按它问画面侧同一本账（见 temp-
        // SilenceGatePass）；无源条目（摘要/心语/
        // 主动提醒/早报/下载/试听）为 null，走全
        // 局压制结论。
        NotifData src;

        Item(int node, String text) {
            this.node = node;
            this.text = text;
        }
    }

    private static final LinkedBlockingQueue<Item> QUEUE =
            new LinkedBlockingQueue<>(4);
    private static volatile boolean workerStarted;
    private static volatile Context appCtx;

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

    private static boolean scopeOn(int node) {
        switch (node) {
            case NODE_ARRIVAL:
                return FeatureFlags.voiceScopeArrival;
            case NODE_MSG:
                return FeatureFlags.voiceScopeMsg;
            case NODE_SUMMARY:
                return FeatureFlags.voiceScopeSummary;
            case NODE_TODAY:
                return FeatureFlags.voiceScopeToday;
            case NODE_NUDGE:
                return FeatureFlags.voiceScopeNudge;
            case NODE_MORNING:
                return FeatureFlags.voiceScopeMorning;
            case NODE_DOWNLOAD:
                return FeatureFlags.voiceScopeDownload;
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
        boolean word = s.contains("验证码")
                || s.contains("校验码")
                || s.contains("动态码")
                || s.contains("验证代码");
        if (!word) {
            String low = s.toLowerCase(Locale.ROOT);
            word = low.contains("verification code")
                    || low.contains("security code")
                    || low.contains("confirmation code")
                    || low.contains("authentication code")
                    || low.contains("one-time code")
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
     * familiarPlaceName）——在熟地方直接放行，
     * 本函数三个调用点（speak / speakArrival-
     * Merged 入队门 + workerLoop 交付前复查）同
     * 口径，排队期间走出家门、交付复查时不在熟
     * 地方又没耳机，照旧弃播。
     */
    private static boolean headphoneGatePass(
            Context ac, int node) {
        if (node == NODE_TEST
                || !FeatureFlags.voiceHeadphoneOnly) {
            return true;
        }
        // v1030: 到家/常用位置自动破例——在熟地
        // 方就不查耳机、照常外放。
        String place = familiarPlaceName(ac);
        if (place != null) {
            log("Voice gate place bypass (" + place
                    + ") node=" + nodeName(node));
            return true;
        }
        String want = FeatureFlags.voiceHeadphoneAddr;
        boolean designated = want != null
                && !want.trim().isEmpty();
        try {
            AudioManager am = (AudioManager) ac
                    .getSystemService(
                            Context.AUDIO_SERVICE);
            if (am == null) {
                log("Voice gate headphone skip (none)"
                        + " node=" + nodeName(node)
                        + " (no audio manager)");
                return false;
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
                        log("Voice gate headphone ok "
                                + d.getProductName()
                                + " node=" + nodeName(node));
                        return true;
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
                            log("Voice gate headphone"
                                    + " ok "
                                    + d.getProductName()
                                    + " node="
                                    + nodeName(node));
                            return true;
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
                            log("Voice gate headphone"
                                    + " ok "
                                    + d.getProductName()
                                    + " (by name) node="
                                    + nodeName(node));
                            return true;
                        }
                    }
                }
            }
            if (designated && anyHeadphone) {
                log("Voice gate headphone skip"
                        + " (not designated) node="
                        + nodeName(node) + " want="
                        + FeatureFlags.voiceHeadphoneName);
                return false;
            }
            log("Voice gate headphone skip (none)"
                    + " node=" + nodeName(node));
            return false;
        } catch (Throwable t) {
            log("Voice gate headphone skip (none)"
                    + " node=" + nodeName(node)
                    + " (query fail " + t + ")");
            return false;
        }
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
     * currentCoarseFix；样本点只有网格坐标、没
     * 有半径字段，按定版默认 300 米，定位精度
     * 自报值叠加进半径（粗定位本身就糊，诚实计
     * 算）。任何一环拿不到都返回 null = 不在，
     * 落回耳机门原判。
     */
    private static String familiarPlaceName(
            Context ac) {
        try {
            if (ac == null) {
                return null;
            }
            double[][] places = learnedPlaces(ac);
            if (places.length == 0) {
                return null;
            }
            android.location.Location fix =
                    currentCoarseFix(ac);
            if (fix == null) {
                return null;
            }
            float acc = fix.hasAccuracy()
                    ? fix.getAccuracy() : 0f;
            float[] dist = new float[1];
            for (int i = 0; i < places.length; i++) {
                android.location.Location
                        .distanceBetween(
                                fix.getLatitude(),
                                fix.getLongitude(),
                                places[i][0],
                                places[i][1], dist);
                if (dist[0] <= 300f + acc) {
                    return placesNames[i];
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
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
     * v1030: 当刻粗定位——last-known 三个
     * provider 取最新（与 samplePlace /
     * MorningReceiver.freshLocation 第一阶段同
     * 通道），但新鲜度门槛收紧到 3 小时：播报门
     * 判的是「现在在不在」，天气肯用的 24 小时
     * 旧点不够格。精度自报 >1km 的点当没取到。
     * 没权限 / 没点 / 太旧一律 null。
     */
    private static android.location.Location
            currentCoarseFix(Context ac) {
        try {
            if (ac.checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_COARSE_LOCATION)
                    != android.content.pm.PackageManager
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
            String[] providers = {
                    android.location.LocationManager
                            .NETWORK_PROVIDER,
                    android.location.LocationManager
                            .GPS_PROVIDER,
                    android.location.LocationManager
                            .PASSIVE_PROVIDER};
            android.location.Location best = null;
            for (String pr : providers) {
                try {
                    android.location.Location l =
                            lm.getLastKnownLocation(pr);
                    if (l != null && (best == null
                            || l.getTime()
                                    > best.getTime())) {
                        best = l;
                    }
                } catch (Throwable ignored) {
                }
            }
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

    /** 唯一入口：BubbleWindow 各节点事件处调用。 */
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
                return;
            }
            if (!scopeOn(node)) {
                gateLogOnce("scope:" + node,
                        "Voice gate scope-off node="
                                + nodeName(node));
                return;
            }
            String clean = text.replace('\n', ' ')
                    .replace('\r', ' ').trim();
            if (clean.isEmpty()) {
                return;
            }
            if (clean.length() > MAX_SPEAK_CHARS) {
                clean = clean.substring(0, MAX_SPEAK_CHARS);
            }
            // 红线：验证码永不播报（整条丢弃，不截断
            // 偷念前半句）。
            if (containsVcode(clean)) {
                log("Voice drop vcode node="
                        + nodeName(node));
                return;
            }
            Context ac = appCtx;
            // 锁屏门：关着且锁屏中——不念、不排队补。
            if (!FeatureFlags.voiceLockScreen
                    && PrivacyMask.isLocked(ac)) {
                log("Voice drop locked node="
                        + nodeName(node));
                return;
            }
            // v1029: 耳机门（与锁屏门同层、去重之
            // 前——被耳机门丢的条目不占去重名额，
            // 戴上耳机后同文再来仍可念）。
            if (!headphoneGatePass(ac, node)) {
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
                return;
            }
            // 同文去重：30 秒内同一句只念一次（摘要
            // 重采用、下载完成帧重投这类重复投递在此
            // 收口）。
            long now = System.currentTimeMillis();
            Long last = RECENT.get(clean);
            if (last != null
                    && now - last.longValue()
                            < DEDUPE_WINDOW_MS) {
                log("Voice drop dup node="
                        + nodeName(node));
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
            if (!QUEUE.offer(ni)) {
                log("Voice drop queue-full node="
                        + nodeName(node));
            }
        } catch (Throwable t) {
            log("Voice speak gate fail " + t);
        }
    }

    /** v1011: 普通通知 app 档（只报来源）的合并入
     *  口（wei 定）：同一应用短时间连来多条，只念
     *  一句计数句、不逐条念。机制（在既有串行队
     *  列内合并）：队列里若已有同包待播的 arrival
     *  条目（还没被工作线程取走），就地计数 +1 并
     *  把文案改写成「{应用名}有 N 条新通知」，不
     *  再新增条目；没有待播同包条目才新入队一条
     *  「{应用名}有一条新通知」。正在念的那条不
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
                return;
            }
            if (!scopeOn(NODE_ARRIVAL)) {
                gateLogOnce("scope:" + NODE_ARRIVAL,
                        "Voice gate scope-off node="
                                + nodeName(NODE_ARRIVAL));
                return;
            }
            if (!FeatureFlags.voiceLockScreen
                    && PrivacyMask.isLocked(appCtx)) {
                log("Voice drop locked node="
                        + nodeName(NODE_ARRIVAL));
                return;
            }
            // v1029: 耳机门（与 speak() 同层同口径）。
            if (!headphoneGatePass(appCtx, NODE_ARRIVAL)) {
                return;
            }
            // v1058: 临时静默门（与 speak() 同层同
            // 口径，按源通知在画面侧的结论判）。
            if (!tempSilenceGatePass(appCtx,
                    NODE_ARRIVAL, src)) {
                log("Voice gate temp-silence drop node="
                        + nodeName(NODE_ARRIVAL));
                return;
            }
            String key = pkgKey == null ? "" : pkgKey;
            synchronized (QUEUE) {
                for (Item it : QUEUE) {
                    if (it.node == NODE_ARRIVAL
                            && key.equals(it.mergeKey)) {
                        it.mergeCount++;
                        String merged = label + "有"
                                + it.mergeCount
                                + "条新通知";
                        if (merged.length()
                                > MAX_SPEAK_CHARS) {
                            merged = merged.substring(
                                    0, MAX_SPEAK_CHARS);
                        }
                        it.text = merged;
                        log("Voice arrival merged pkg="
                                + key + " count="
                                + it.mergeCount);
                        return;
                    }
                }
                String text = label + "有一条新通知";
                // 红线同口径兜底（应用名本身不会含
                // 码，形式上仍过一遍）。
                if (containsVcode(text)) {
                    log("Voice drop vcode node="
                            + nodeName(NODE_ARRIVAL));
                    return;
                }
                long now = System.currentTimeMillis();
                Long last = RECENT.get(text);
                if (last != null
                        && now - last.longValue()
                                < DEDUPE_WINDOW_MS) {
                    log("Voice drop dup node="
                            + nodeName(NODE_ARRIVAL));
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
                if (!QUEUE.offer(ni)) {
                    log("Voice drop queue-full node="
                            + nodeName(NODE_ARRIVAL));
                }
            }
        } catch (Throwable t) {
            log("Voice speak gate fail " + t);
        }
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
                continue;
            }
            try {
                lastPlayedMs = 0L;
                String via = deliver(it);
                if (it.node == NODE_TEST) {
                    log("Voice test done via=" + via);
                } else if (via != null
                        && !"none".equals(via)) {
                    // v1019: 功耗统计——真出声才记：
                    // 次数 +1、毫秒按两腿回填的实际
                    // 播放时长（试听不记）。
                    PowerStats.noteVoice(lastPlayedMs);
                }
            } catch (Throwable t) {
                log("Voice deliver fail node="
                        + nodeName(it.node) + " " + t);
                if (it.node == NODE_TEST) {
                    log("Voice test done via=fail");
                }
            }
        }
    }

    /** @return 实际走的腿："borrow"（v995 起指混
     * 合直连）/ "borrow-dispatched"（直连已播出部
     * 分音频后失败，不回退防双声）/ "system" /
     * "none"。 */
    private static String deliver(Item it) {
        if (FeatureFlags.voiceBorrow
                && TOKEN.directAllowed(
                        System.currentTimeMillis())) {
            int r = deliverDirect(it);
            if (r == 1) {
                return "borrow"; // 直连已念。
            }
            if (r == 2) {
                // 已播出部分音频——不回退防双声。
                return "borrow-dispatched";
            }
            // r == 0：明确失败 → 回退系统 TTS。
        }
        return deliverSystem(it) ? "system" : "none";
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
            if (!QUEUE.offer(new Item(NODE_TEST,
                    TEST_TEXT))) {
                log("Voice test done via=queue-full"
                        + " (dropped; broadcasts"
                        + " pending)");
            }
        } catch (Throwable t) {
            log("Voice test fail " + t);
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

    /**
     * @return 1 = 直连已念；2 = 已播出部分音频后失
     *         败（不回退防双声）；0 = 失败，回退。
     */
    private static int deliverDirect(Item it) {
        Context ac = appCtx;
        if (ac == null) {
            return 0;
        }
        ensureTokenReceiver(ac);
        // v1005: 先读自有加密存货（余量足直接种
        // 进 TOKEN，下面的新鲜判定自然放行）。
        ensureStoreLoaded(ac);
        if (!tokenFresh()) {
            // v1004: 本进程还没持有过证（装后/重启
            // 后首播）时现要放宽到冷等——Aicy 侧主
            // 动换证要走完整交换，2.5 秒不够；仍无
            // 果再无脸唤醒一次（进程不在的情况）+
            // 等证。都没赶上才按 v996 口径回退本
            // 条（不拉黑）。
            long waitMs = TOKEN.hasToken()
                    ? TOKEN_WAIT_MS
                    : TOKEN_COLD_WAIT_MS;
            if (!requestTokenAndWait(ac, waitMs)
                    && !wakeAndWait(ac)
                    && !tryStoreFallback(ac)) {
                // v996: 没证只是这一次没赶上（证是
                // Aicy 侧异步抄送的，SystemUI 重启
                // 后更要现要现等）——不许拉黑，本条
                // 回退系统 TTS，下一条照常先试直连。
                // （v995 在此拉黑 10 分钟、且新证到
                // 也不解黑，真机实锤葬送整段直连。）
                log("Voice direct no-token node="
                        + nodeName(it.node)
                        + " speaker=" + FeatureFlags
                                .parseVoiceSpeaker(
                                        FeatureFlags
                                                .voiceSpeaker)
                        + " -> system tts (no down;"
                        + " retry next speak)");
                return 0;
            }
        }
        AicyDirectTts.Result r =
                AicyDirectTts.synthesizeAndPlay(ac,
                        TOKEN.token(), it.text);
        if (r.status == AicyDirectTts.ST_HTTP_ERROR
                && r.httpCode == 401) {
            // 第一记 401：证可能过期/被吊销——丢
            // 证、现要新证、只重试一次。
            log("Voice direct 401 node="
                    + nodeName(it.node)
                    + " speaker=" + r.speaker
                    + " -> refresh token, retry once");
            TOKEN.clearToken();
            // v1005: 存货里是同一枚坏证，一并作废。
            invalidateStore(ac, "401");
            boolean retried = false;
            if (requestTokenAndWait(ac)) {
                retried = true;
                r = AicyDirectTts.synthesizeAndPlay(ac,
                        TOKEN.token(), it.text);
            }
            if (!retried) {
                // 没要到新证：无法区分证错/头错，
                // 不拉黑，本条回退。
                log("Voice direct 401 and no fresh"
                        + " token node="
                        + nodeName(it.node)
                        + " speaker=" + r.speaker
                        + " -> system tts (no down)");
                return 0;
            }
            if (r.status
                    == AicyDirectTts.ST_HTTP_ERROR
                    && r.httpCode == 401) {
                // 拿着新鲜证仍 401：问题不在证的鲜
                // 度。鉴权头已 v997 字节码实锤排除
                // （Authorization: Bearer 与插件逐
                // 字一致），剩下的嫌疑只有证种（总
                // 线）——日志在此与「没证/证过期」
                // 明确分开；按真请求失败拉黑。
                TOKEN.noteRealFailure(
                        System.currentTimeMillis());
                // v1005: 新证（多半刚落存货）仍被
                // 拒——存货一并作废，别让每日一查/
                // 重启再拿它试。
                invalidateStore(ac, "401-fresh");
                log("Voice direct 401 again with"
                        + " fresh token node="
                        + nodeName(it.node)
                        + " speaker=" + r.speaker
                        + " -> token-kind suspect"
                        + " (header proven), direct"
                        + " down 10m");
                return 0;
            }
        }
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
            return 1;
        }
        if (r.status
                == AicyDirectTts.ST_PLAYED_PARTIAL) {
            lastPlayedMs = r.audioBytes * 1000L
                    / (AicyDirectTts.SAMPLE_RATE * 2L);
            log("Voice direct partial node="
                    + nodeName(it.node) + " (" + r
                    + ") (no fallback, avoid double)");
            return 2;
        }
        if (r.status == AicyDirectTts.ST_NO_AUDIO) {
            // 请求已达网关并被受理（HTTP 200 但无
            // 音频）：证与头都已过关，不拉黑。
            // v999: 附响应流开头原文（raw=），网关
            // 到底回了什么一眼见分晓。
            log("Voice direct no-audio node="
                    + nodeName(it.node) + " (" + r
                    + ") -> system tts (no down)"
                    + (r.rawHead == null
                            || r.rawHead.isEmpty()
                            ? "" : " raw=" + r.rawHead));
            return 0;
        }
        // 真请求失败（网络错 / 其他 HTTP 错）：拉
        // 黑 10 分钟，期间直走系统 TTS；新证到达
        // 会立即解黑（见接收器）。
        TOKEN.noteRealFailure(
                System.currentTimeMillis());
        log("Voice direct fail node="
                + nodeName(it.node) + " (" + r
                + ") -> system tts (direct down"
                + " 10m: real failure)"
                + (r.rawHead == null
                        || r.rawHead.isEmpty()
                        ? "" : " raw=" + r.rawHead));
        return 0;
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

    /** @return true = 系统 TTS 已接下这句（speak
     * rc=SUCCESS，念完/超时由 utterance 闩收尾）。 */
    private static boolean deliverSystem(Item it) {
        Context ac = appCtx;
        if (ac == null) {
            return false;
        }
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
            latch.await(capMs, TimeUnit.MILLISECONDS);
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
