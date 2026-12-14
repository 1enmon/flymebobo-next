package com.chenan.flymebobo;

import android.graphics.Bitmap;

/**
 * flymebobo 2.0 — 通知数据 (NotifData).
 *
 * A plain holder for one notification, read by NotificationService
 * and shown as a capsule. Fresh code for 2.0.
 */
public class NotifData {
    public final String key;
    public final String pkg;
    /** Mutable: live download progress (v98) rewrites line 1 in place
     * ("正在下载 45%"), so a rebuild shows the latest percent. */
    public String title;
    /** Mutable: live download progress (v95) rewrites line 2 in place,
     * so a rebuild shows the latest percent instead of the stale one. */
    public String text;
    /** v602: 通知的完整正文（android.bigText 原样）。
     * 很多应用短正文放 text、全文放 bigText（测试 App
     * 与 12306/快递类都是），而模块历来只读 text——识
     * 别类功能（验证码/取件码、信息卡片、AI）要用
     * fullText() 看全文，显示仍用 text 不变。 */
    public String bigText;

    /** v602: 识别用的全文：bigText 与 text 取更长的。 */
    public String fullText() {
        if (bigText != null && !bigText.isEmpty()
                && (text == null
                        || bigText.length() > text.length())) {
            return bigText;
        }
        return text;
    }
    public final long postTime;
    public final Bitmap icon;
    /** Mutable (v218): late session album art is applied in place
     * (CapsuleView.updateArt) when the art arrives after the pop —
     * the hook only reads art once at post time. */
    public Bitmap largeIcon;
    public final boolean isMusic;
    /** A download in progress (regular notification with progress).
     * Auto-pins on pop (user 2026-11-19 "这个弹出会自动钉住") so it
     * stays out showing live progress instead of docking after 3s. */
    public final boolean isDownload;
    /** v239: live download percent (0-100) for the capsule
     * progress bar. -1 when unknown / not a download. Mutable. */
    public int downloadPct = -1;
    /** An incoming / ongoing call (v103). Green capsule, auto-pinned
     * with NO pin icon, green answer button at the right end. */
    public final boolean isCall;
    /** A Flyme live activity (实况, v222): a notification with
     * is_live / a notification.live.capsule bundle (Meituan takeout,
     * the timer, ...). Its content updates by re-posting the same
     * key, so popCapsule treats a same-key live re-post as an
     * UPDATE (like music), not a duplicate. Set by the hook after
     * construction. */
    public boolean isLive;
    /** v539: true once this snapshot has been re-popped from
     * the recall stack （回看胶囊）. A recalled capsule swiped
     * away again must NOT re-enter the stack (no infinite
     * recall loop). Set by BubbleWindow when the recall handle
     * re-delivers it. */
    public boolean recalled;
    /** v1058: 闸门突破标记——本条在 BubbleWindow
     * .onNotification 的闸门处命中突破（连发/@我）
     * 被放行：触发条目本身在临时静默闸门的 brk 分
     * 支置位，onGateBreakThrough 顺带补弹的同发送
     * 者已排队条目在补弹处置位。语音播报的临时静
     * 默门据此与画面侧同口径放行（画面放行的、播
     * 报也放行，见 VoiceAnnouncer.tempSilenceGate-
     * Pass）。由 BubbleWindow 置位，默认 false。 */
    public boolean gateBrokeThrough;
    /** v311: Amap live navigation capsule (foot/ride) — turn +
     * distance from the Amap hook, not from a notification.
     * Auto-pins on pop like a download. Set by BubbleWindow
     * .onNaviInfo after construction. */
    public boolean isNavi;
    /** v320: Amap bus live navigation capsule (no voice) — mode A
     * (waiting: real-time arrival) or mode B (on the bus: next
     * stop / remaining stations). Auto-pins on pop like a nav
     * capsule. Set by BubbleWindow.onBusInfo after construction. */
    public boolean isBus;
    /** v513: total route length in meters for the navi card's
     * progress bar. Set by BubbleWindow.onNaviInfo from the
     * v322 foot route total (footTotalLen) when one is known;
     * 0 = unknown (ride broadcasts carry no total) and the
     * card hides the bar. */
    public int naviTotalMeters;
    /** The notification's tap action (contentIntent), for the card's
     * 全屏打开 / 小窗打开 buttons (v143). Passed across processes as a
     * Parcelable extra in the ACTION_NOTIFY broadcast, like 1.x
     * (rn.intent = notification.contentIntent). Null when the
     * notification has no tap action — the card then falls back to
     * the app's launch intent. Set by XposedEntry after construction. */
    public android.app.PendingIntent contentIntent;
    /** v244: recognized code from the notification (verification
     * or pickup), e.g. "123456". Null when no code was found.
     * Set by BubbleWindow.popCapsule after recognition. Mutable. */
    public String code;
    /** v244: the keyword that matched ("验证码", "取餐码", ...),
     * used as the display label. Null when no code was found. */
    public String codeLabel;
    /** v245: smart-locker cabinet/box number (e.g. "第17箱",
     * "2-01柜", "1号柜"), extracted alongside a pickup code.
     * Null when the notification carries no cabinet number. */
    public String cabinet;
    /** v244: true for a pickup code (取货码/取件码/取餐码/...),
     * false for a verification code (验证码). Only verification
     * codes auto-copy; both types auto-pin and show enlarged. */
    public boolean isPickupCode;
    /** v851: 手动识别便签标记（预览 shi-bie-jie-guo-
     * bian-qian-qia 定版）：0 = 非便签；1 = AI 概括、
     * 2 = 未识别——这两类没有专属卡片的识别结果，
     * 悬浮结果卡与收进面板后都贴便签呈现。有专属
     * 卡片的种类（票面/信息卡/码卡）不走此标记。 */
    public int manualNote = 0;
    /** v851: 便签正文：概括 = AI 摘要文，未识别 =
     * 原文全文（显示时按便签口径截断）。 */
    public String manualNoteText;
    /** v927: 无原文便签标记（图片链）——未识别
     * 便签的「再试一次」靠原文重跑文字链，图片
     * 链没有原文可重跑（图字节不留存），置此标
     * 记时便签不出再试一次按钮，正文用
     * manualNoteText（未识别文案）兜底。 */
    public boolean manualNoteNoRetry;
    /** Current lyric line for music (null for non-music). Shown
     * enlarged + scrolling when the music capsule is pinned; falls
     * back to the song name when unavailable. Mutable: the live
     * MediaSession lyric listener (v76) updates it in place while
     * the capsule is pinned. */
    public String lyrics;
    /** v564 (2.5.0): 真实来源应用——经系统「推送服务」通道
     * 送达的通知，pkg 是推送服务本身，真正的来源应用在
     * NotifCollectionHook 里尽力还原后填这里（包名 + 应用
     * 名）。还原不到就都是 null，展示侧回退 pkg 本值。只
     * 影响轻气泡小签/面板的图标与应用名展示（及打开兜底
     * 的包名），规则/分组仍按 pkg 走。 */
    public String srcPkg;
    public String srcLabel;
    /** v723: 原通知自带的声音 Uri（字符串形式）——模块自有
     * 气泡提示音取消后，气泡弹出/收纳到达时由 OrigSound
     * 补播这个声音（即系统那个声）。NS 广播侧从
     * notification.sound / Ranking 解析后带过来；hook 路径
     * 在 NotifCollectionHook 里同样解析。null = 原通知无声
     * 或没解析到，不播。 */
    public String soundUri;
    /** v723: 这条通知的原通知是否被模块撤除——true 时系
     * 统提示音跟着消失，到达点由 OrigSound 补播（见
     * soundUri）。
     * v841: 公式统一到 KeepDecision（全仓唯一一份）。
     * NS 路径在裁决点算出并随广播恒带过来（权威值）；
     * hook 路径在 NotifCollectionHook 里用同一公式 +
     * 现读镜像输入算，两路构造上一致。
     * keepOriginal 开着 / 轻气泡「放行」/ 音乐 / 下载 /
     * 未接管时为 false——原通知还在，系统自己会响，不
     * 补播。（v827 曾让保留时也补播，v830 真机双响后回
     * 退，见 NotifCollectionHook 侧注。） */
    public boolean origCancelled;
    /** v1193: 这条通知的提示音（arrival-beep——原
     * 通知的那一声系统音）是否已经响过。场景入队
     * 口补播成功时由 OrigSound 置位；flush 补发重
     * 走 popCapsule 时 OrigSound 据此跳过补播，
     * 保证一条通知整个生命周期只响一声（与普通
     * 到达同口径）。 */
    public boolean sndPlayed;
    /** v1194: 场景扣留标记——场景（游戏/影视）中到达
     * 的普通通知被场景门放行进轻气泡收纳栈：入栈照
     * 常、面板打开正常列出可看，但到达闪与播报被压
     * 住（lightCollect 的闪分支据此跳过；播报另有
     * VoiceAnnouncer 场景总闸双保），并计入本场出场
     * 汇总计数。由 BubbleWindow.onNotification 的场
     * 景门置位（免打扰同场时不置位——去向归免打扰）。
     * 默认 false。 */
    public boolean sceneHeld;
    /** v800: 通知渠道 ID（Notification.getChannelId）——
     * 两条投递路径都填（NotifCollectionHook 直读、NS 广播
     * 带 channelId extra）。BubbleWindow 靠它认模块自家
     * AI 类通知（心语/落卡/行程提醒），防自产自销进轻气
     * 泡收纳栈。null = 没读到，按外部通知待。 */
    public String channelId;
    /** v1081: 局域网同步来源设备 id——非 null 表示这
     * 条是别的设备同步来的镜像行（key 是合成键
     * "lansync:<dev>:<原key>"，原 key 可剥前缀取
     * 回）。镜像行只进面板：不闪药丸、不播报、不走
     * AI/信息卡，点它只标已读、不能跨设备打开。本
     * 机通知恒 null。 */
    public String syncDev;
    /** v1081: 来源设备机型名（镜像行行上徽标文案，
     * 如 "MEIZU 20 Pro"；本机行不标、恒 null）。 */
    public String syncName;
    /** v1081: 同步账上的已读标记——任一台设备点开/
     * 标读后双向置位，面板行压暗呈现。本机行也可被
     * 对端标读（syncDev 仍为 null、只置本旗）。 */
    public boolean syncRead;

    public NotifData(String key, String pkg, String title, String text,
                     long postTime, Bitmap icon, Bitmap largeIcon) {
        this(key, pkg, title, text, postTime, icon, largeIcon, false, null, false);
    }

    public NotifData(String key, String pkg, String title, String text,
                     long postTime, Bitmap icon, Bitmap largeIcon,
                     boolean isMusic, String lyrics) {
        this(key, pkg, title, text, postTime, icon, largeIcon, isMusic, lyrics, false);
    }

    public NotifData(String key, String pkg, String title, String text,
                     long postTime, Bitmap icon, Bitmap largeIcon,
                     boolean isMusic, String lyrics, boolean isDownload) {
        this(key, pkg, title, text, postTime, icon, largeIcon,
                isMusic, lyrics, isDownload, false);
    }

    public NotifData(String key, String pkg, String title, String text,
                     long postTime, Bitmap icon, Bitmap largeIcon,
                     boolean isMusic, String lyrics, boolean isDownload,
                     boolean isCall) {
        this.key = key;
        this.pkg = pkg;
        this.title = title;
        this.text = text;
        this.postTime = postTime;
        this.icon = icon;
        this.largeIcon = largeIcon;
        this.isMusic = isMusic;
        this.lyrics = lyrics;
        this.isDownload = isDownload;
        this.isCall = isCall;
    }
}
