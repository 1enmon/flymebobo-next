package com.chenan.flymebobo;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.icu.text.Transliterator;
import android.media.MediaMetadata;
import android.media.Rating;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import android.service.notification.NotificationListenerService.RankingMap;
import android.service.notification.StatusBarNotification;
import android.widget.RemoteViews;
import com.chenan.flymebobo.UpdateChecker;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: ns613.jar:com/chenan/flymebobo/NotificationService.class */
public class NotificationService extends NotificationListenerService {
    public static final String ACTION_NOTIFY = "com.chenan.flymebobo.NOTIFY";
    public static final String ACTION_CANCEL_DIAG = "com.chenan.flymebobo.CANCEL_DIAG";
    public static final String ACTION_LYRIC = "com.chenan.flymebobo.LYRIC";
    public static final String ACTION_DOWNLOAD = "com.chenan.flymebobo.DOWNLOAD";
    public static final String ACTION_DOWNLOAD_REMOVE = "com.chenan.flymebobo.DOWNLOAD_REMOVE";
    public static final String ACTION_DISMISS = "com.chenan.flymebobo.DISMISS";
    public static final String ACTION_LYRIC_LISTEN = "com.chenan.flymebobo.LYRIC_LISTEN";
    public static final String ACTION_AI_ANALYZE = "com.chenan.flymebobo.AI_ANALYZE";
    public static final String ACTION_AI_RESULT = "com.chenan.flymebobo.AI_RESULT";
    // v1364: 账本核验触发（MorningReceiver 扫描完
    // 有新条目进核验队时发；本进程收到后跑
    // runLedgerVerify）。
    public static final String ACTION_LEDGER_VERIFY = "com.chenan.flymebobo.LEDGER_VERIFY";
    // v1096: 验证码 AI 兜底（隐秘开关 aiVcode-
    // Fallback）——BW 本地提码没提出、红线谓词命
    // 中时经 ASK 托本进程送当前 AI 通道提取一
    // 次，结果经 RESULT 回 BW 落码（onVcodeAi-
    // Result）。日志只记命中 / 未命中与通道，绝
    // 不落码明文。
    public static final String ACTION_VCODE_AI_ASK = "com.chenan.flymebobo.VCODE_AI_ASK";
    public static final String ACTION_VCODE_AI_RESULT = "com.chenan.flymebobo.VCODE_AI_RESULT";
    // v1304: 码/号 AI 校对（BW 发问、本进程执行、
    // 结果经 RESULT 回 BW 落纠正/撤卡）。与验证码
    // 兜底 v1096 同口径：摘要行通道、只查 AI 总开
    // 关（v1358：安全开关取消）、回包字段逐字找
    // 回才作数。日志只记 verdict/种类/改了哪些字
    // 段名，绝不落码/号明文。
    public static final String ACTION_INFO_PROOFREAD_ASK = "com.chenan.flymebobo.INFO_PROOFREAD_ASK";
    public static final String ACTION_INFO_PROOFREAD_RESULT = "com.chenan.flymebobo.INFO_PROOFREAD_RESULT";
    // v1315: 商家标题 AI 判定（MorningReceiver 商家
    // 统计发问、本进程执行、结果直接落商家账与记
    // 忆本标题）。无专属行，走分析通道；AI 总开关
    // 单查（不查安全开关——标题判定不碰码/号原文
    // 以外的敏感内容，通知原文已在本地）；回包
    // 只取 sub/title，不落通知明文。
    public static final String ACTION_SHOP_TITLE_ASK = "com.chenan.flymebobo.SHOP_TITLE_ASK";
    /** v1330: 歌剧风格 AI 补标问询（归纳发现信号词
     * 认不出、缓存里没有的条目时托来，本进程执行）。 */
    public static final String ACTION_STYLE_AITAG_ASK = "com.chenan.flymebobo.STYLE_AITAG_ASK";
    /** v1337: 歌/视频直放问询（推荐卡「换一首/换一部」
     * 与诊断随机测试托来，本进程执行；NS 内推荐卡建
     * 成后直接调 requestMediaPlayId，不走广播）。 */
    public static final String ACTION_MEDIA_ID_ASK = "com.chenan.flymebobo.MEDIA_ID_ASK";
    /** v1340: 诊断随机推荐问询（诊断随机测试托来，
     * 本进程执行；与 ACTION_MEDIA_ID_ASK 不同——这
     * 条是 AI 按风格＋常听/常看＋常听歌手随机推荐
     * 一首/一部，标题与 ID 一次给回来，不从池子抽）。 */
    public static final String ACTION_MEDIA_RECO_ASK = "com.chenan.flymebobo.MEDIA_RECO_ASK";
    // v1061: 借道异常主动提醒——BorrowAlert 评估后
    // 把结论（级别/文案/是否闪一轮）推给 SystemUI
    // 显示（面板告知条 + 呼吸灯异常闪）。
    public static final String ACTION_BORROW_ALERT = "com.chenan.flymebobo.BORROW_ALERT";
    // v1031: 打标自学词表被设置页清空——通知
    // SystemUI 把本地来源的标签当场摘掉（词表文
    // 件本身由设置页删，SystemUI 的文件缓存按改
    // 时间自动失效，这条广播只管已显示的标签）。
    public static final String ACTION_TAG_TABLE_CLEAR = "com.chenan.flymebobo.TAG_TABLE_CLEAR";
    public static final String ACTION_TAG_CORRECT = "com.chenan.flymebobo.TAG_CORRECT";
    // v693: 概览（最近任务）显隐——启动器进程的探针
    // 钩到后广播给 SystemUI 的 BubbleWindow 让位/恢复。
    public static final String ACTION_OVERVIEW = "com.chenan.flymebobo.OVERVIEW";
    // v1101: 概览状态查询——场景引擎在「顶层是启动
    // 器、顶层信息分不开桌面/最近任务」时向启动器探
    // 针问 RecentsView 的当前可见状态（只读状态、不
    // 等边沿）；探针答不准就不回，回执走 ACTION_
    // OVERVIEW 带 state_reply=true 区分边沿。
    public static final String ACTION_OVERVIEW_QUERY = "com.chenan.flymebobo.OVERVIEW_QUERY";
    // v1102: overview 锚点中继——SystemUI/启动器侧的
    // Scene overview 进出锚与状态机钩子发现结果写在
    // 各自进程的 FileLog 里、导出日志结构性缺席
    // （SELinux 挡共享文件路，v1022 同款），当事进
    // 程改广播来此、本进程（App）落 FileLog 中继行
    // （Scene overview relay … / OverviewSM relay
    // …），wei 导出即可对账。只带事件与来源腿，不
    // 带任何敏感数据。
    public static final String ACTION_OVERVIEW_RELAY = "com.chenan.flymebobo.OVERVIEW_RELAY";
    // v1118: 字体判定回执中继——SystemUI 侧 FontShade
    // 每次落色后的逐行判定回执（行数/每行 L25/L75 千
    // 分值/判白 W 判黑 B/采样来源，整行由面板侧适配
    // 器拼好放在 extra "line"）广播来此、本进程落
    // FileLog（锚「FontShade relay …」），与 overview
    // 中继同制：SystemUI 日志导出缺席，借中继对账。
    // 只转记判定数字，不带任何通知内容。
    public static final String ACTION_FONTSHADE_RELAY = "com.chenan.flymebobo.FONTSHADE_RELAY";
    // v1192: 场景回执中继——SystemUI 侧场景守卫的翻
    // 转 / hold / unhold、场景门决策与轻路径场景压制
    // 回执（整行由发送侧拼好、行头「SceneRelay 」，
    // extra "line"）广播来此、本进程落 FileLog，与
    // overview / FontShade 中继同制：SystemUI 日志
    // 导出缺席，借中继对账（v1191 场景弹窗审计根
    // 因 3 的配套）。只转记事件与包名，不带通知内容。
    public static final String ACTION_SCENE_RELAY = "com.chenan.flymebobo.SCENE_RELAY";
    public static final String ACTION_AI_INFO_RESULT = "com.chenan.flymebobo.AI_INFO_RESULT";
    // v647: 手动识别（识屏栏按钮 / 选中文字 / 分享 /
    // 快捷方式）——SystemUI 本地没认出时托 NS 用 AI
    // 兜底，结果回 SystemUI 弹悬浮卡。
    public static final String ACTION_MANUAL_RECOGNIZE = "com.chenan.flymebobo.MANUAL_RECOGNIZE";
    /** v1178: 心语主动测试（设置页「发声测试 ›
     * 立即测试心语」发来）——跳过巡检的时机/每日
     * 一次/预算等触发条件，直跑 handleNudgePrep
     * 真生成；结果经 VoiceAnnouncer 的测试回执
     * 通道回设置页反馈行。 */
    public static final String ACTION_XINYU_TEST = "com.chenan.flymebobo.XINYU_TEST";
    public static final String ACTION_MANUAL_RESULT = "com.chenan.flymebobo.MANUAL_RESULT";
    // v914: 手动识别「当前在跑哪条腿」信号（来源标
    // 签用）——借道腿开始发 leg=free、付费腿开始发
    // leg=paid，SystemUI 侧忙碌药丸据此即时换标。
    public static final String ACTION_MANUAL_LEG = "com.chenan.flymebobo.MANUAL_LEG";
    // v733: 识屏 OCR 专线——SystemUI 拿到 OCR 全文
    // 后直托 NS 组 AI 识别（不做本地规则前置解
    // 析），结果回 SystemUI 自动落卡 / 出悬浮卡；
    // 落卡后 NS 新发一条普通通知告知。
    public static final String ACTION_OCR_AI_RECOGNIZE = "com.chenan.flymebobo.OCR_AI_RECOGNIZE";
    public static final String ACTION_OCR_AI_RESULT = "com.chenan.flymebobo.OCR_AI_RESULT";
    public static final String ACTION_OCR_CARD_NOTICE = "com.chenan.flymebobo.OCR_CARD_NOTICE";
    // v738: 今日一句落定后由 SystemUI 回托发通知
    // （优先级判定在 SystemUI：闲时句给未看过的摘
    // 要句让路时不发）。发法同 OCR 落卡通知。
    public static final String ACTION_TODAY_LINE_NOTICE = "com.chenan.flymebobo.TODAY_LINE_NOTICE";
    public static final String ACTION_MANUAL_TEXT = "com.chenan.flymebobo.MANUAL_TEXT";
    // v1291: 剪切板识别——App 回前台读剪切板后，
    // 有内容就发来 SystemUI；SystemUI 侧本地预检
    // （信息卡＋取码）认出才走 onScreenOcrText 落
    // 卡，没认出静默丢弃（不弹识别药丸、不托 AI）。
    public static final String ACTION_CLIPBOARD_TEXT = "com.chenan.flymebobo.CLIPBOARD_TEXT";
    // v755: 系统文本选择栏「识别」（PROCESS_TEXT）
    // 送来的选中文字——SystemUI 先本地解析收卡，
    // 没认出才托 OCR 专线 AI 兜底（落卡口径与识
    // 屏链一致，不走悬浮卡的手动管线）。
    public static final String ACTION_PICK_TEXT = "com.chenan.flymebobo.PICK_TEXT";
    // v802: 图片识别——Aicy 识屏圈选后图片菜单
    // 「识图」键截获裁图；v804 起裁图压成 JPEG
    // 字节随广播 byte[] extra 直达 NS（原落盘
    // 传路径被分区存储堵死，见 handlePickImage
    // 注）；NS 走 BYOK 识图模型（借道纯文本不
    // 参与），结果经
    // ACTION_PICK_IMAGE_RESULT 回 SystemUI 落
    // 卡/出结果卡（来源 chip「图片识别」）。
    public static final String ACTION_PICK_IMAGE = "com.chenan.flymebobo.PICK_IMAGE";
    public static final String ACTION_PICK_IMAGE_RESULT = "com.chenan.flymebobo.PICK_IMAGE_RESULT";
    public static final String ACTION_MANUAL_SHOW_INPUT = "com.chenan.flymebobo.MANUAL_SHOW_INPUT";
    public static final String ACTION_INFO_REMIND = "com.chenan.flymebobo.INFO_REMIND";
    // v909: 信息卡落卡知会（SystemUI → NS）——记忆
    // 本落地即记（沉淀 + pending 即时记）。
    public static final String ACTION_INFO_LANDED = "com.chenan.flymebobo.INFO_LANDED";
    public static final String ACTION_INFO_REMIND_CANCEL = "com.chenan.flymebobo.INFO_REMIND_CANCEL";
    // v1062: 信息卡自动入日历（SystemUI → NS）——
    // 落卡/并卡广播建/更新事件，退票撤卡广播删事
    // 件；NS 侧 InfoCalendar 落笔，总开关
    // infoCalAuto 只拦新建/更新、不拦删除。
    public static final String ACTION_INFO_CALENDAR = "com.chenan.flymebobo.INFO_CALENDAR";
    public static final String ACTION_INFO_CALENDAR_DELETE = "com.chenan.flymebobo.INFO_CALENDAR_DELETE";
    public static final String ACTION_MUSIC_CONTROL = "com.chenan.flymebobo.MUSIC_CONTROL";
    // v1271: 推荐歌卡「放」——拉起音乐 App 后等
    // MediaSession 出现再按播放（续队列）。MR 发
    // 来，NS 侧武装待播。
    public static final String ACTION_RECO_PLAY = "com.chenan.flymebobo.RECO_PLAY";
    public static final String ACTION_MUSIC_PROGRESS = "com.chenan.flymebobo.MUSIC_PROGRESS";
    public static final String ACTION_FEATURE_TOGGLE = "com.chenan.flymebobo.FEATURE_TOGGLE";
    public static final String ACTION_APP_RULES = "com.chenan.flymebobo.APP_RULES";
    public static final String ACTION_SET_APP_RULE = "com.chenan.flymebobo.SET_APP_RULE";
    public static final String ACTION_SET_LIGHT_DOT_POS = "com.chenan.flymebobo.SET_LIGHT_DOT_POS";
    // v865: 光幕音乐卡「词」键的显隐选择落盘（同
    // SET_LIGHT_DOT_POS 通道：SystemUI 发广播、NS
    // 写 prefs + 镜像）。
    public static final String ACTION_SET_MUSIC_SCREEN_LYRIC = "com.chenan.flymebobo.SET_MUSIC_SCREEN_LYRIC";
    // v1091: 面板底条出口片点按翻出口手动选择（同 SET_LIGHT_DOT_POS 通道：SystemUI 发广播、NS 落盘 + 镜像 + 回广播 FEATURE_TOGGLE 收敛各进程）。收编 v1087 的 SET_VOICE_HEADPHONE_ONLY（拨门）与 v1089 的 SET_VOICE_HOME_SUPPRESS（压制）两条旧广播——点片不再拨耳机门，两条一并退役。
    public static final String ACTION_SET_VOICE_OUTLET_MANUAL = "com.chenan.flymebobo.SET_VOICE_OUTLET_MANUAL";
    public static final String ACTION_LIGHT_OPEN = "com.chenan.flymebobo.LIGHT_OPEN";
    public static final String ACTION_LIGHT_RECALL_OPEN = "com.chenan.flymebobo.LIGHT_RECALL_OPEN";
    // v925: App 主页快捷入口开面板（extra "recall"=true 时直达时光机页）。
    public static final String ACTION_LIGHT_PANEL_OPEN = "com.chenan.flymebobo.LIGHT_PANEL_OPEN";
    public static final String ACTION_MUSIC_GONE = "com.chenan.flymebobo.MUSIC_GONE";
    // v1081: 局域网面板同步三条广播——REMOTE（NS →
    // SystemUI：镜像行投递/状态变更/清行）、ACT
    // （SystemUI → NS：用户在面板上的动作回账）、
    // TOGGLE（设置页 → NS：总开关翻动，引擎启停）。
    public static final String ACTION_LANSYNC_REMOTE = "com.chenan.flymebobo.LANSYNC_REMOTE";
    public static final String ACTION_LANSYNC_ACT = "com.chenan.flymebobo.LANSYNC_ACT";
    public static final String ACTION_LANSYNC_TOGGLE = "com.chenan.flymebobo.LANSYNC_TOGGLE";
    public static final String ACTION_SCENE_EXC = "com.chenan.flymebobo.SCENE_EXC";
    public static final String ACTION_SOUND_RULES = "com.chenan.flymebobo.SOUND_RULES";
    public static final String ACTION_GAME_LIST = "com.chenan.flymebobo.GAME_LIST";
    public static final String ACTION_APPEARANCE = "com.chenan.flymebobo.APPEARANCE";
    public static final String ACTION_RELOAD_SETTINGS = "com.chenan.flymebobo.RELOAD_SETTINGS";
    public static final String ACTION_TEMP_SILENCE = "com.chenan.flymebobo.TEMP_SILENCE";
    public static final String ACTION_TEMP_SILENCE_FLUSHED = "com.chenan.flymebobo.TEMP_SILENCE_FLUSHED";
    public static final String ACTION_SCENE_ANIM = "com.chenan.flymebobo.SCENE_ANIM";
    public static final String ACTION_NAVI_INFO = "com.chenan.flymebobo.NAVI_INFO";
    public static final String ACTION_NAVI_END = "com.chenan.flymebobo.NAVI_END";
    public static final String ACTION_NAVI_HOOK_STATUS = "com.chenan.flymebobo.NAVI_HOOK_STATUS";
    public static final String ACTION_NAVI_REMAIN = "com.chenan.flymebobo.NAVI_REMAIN";
    public static final String ACTION_BUS_INFO = "com.chenan.flymebobo.BUS_INFO";
    public static final String ACTION_BUS_ROUTE = "com.chenan.flymebobo.BUS_ROUTE";
    public static final String ACTION_BUS_HOOK_STATUS = "com.chenan.flymebobo.BUS_HOOK_STATUS";
    public static final String ACTION_FOOT_ROUTE = "com.chenan.flymebobo.FOOT_ROUTE";
    public static final String ACTION_FOOT_DIAG = "com.chenan.flymebobo.FOOT_DIAG";
    public static final String ACTION_FOOT_HOOK_STATUS = "com.chenan.flymebobo.FOOT_HOOK_STATUS";
    public static final String ACTION_ROUTE_DIAG = "com.chenan.flymebobo.ROUTE_DIAG";
    public static final String ACTION_ROUTE_HOOK_STATUS = "com.chenan.flymebobo.ROUTE_HOOK_STATUS";
    private static final long DEDUP_TTL_MS = 3600000;
    private static final int DEDUP_MAX_KEYS = 256;
    private static final long STALE_WINDOW_MS = 5000;
    private static final String PKG_MEITUAN = "com.sankuai.meituan";
    private static final String PKG_ELEME = "me.ele";
    private static final String PKG_AMAP = "com.autonavi.minimap";
    private static final long FINGERPRINT_WINDOW_MS = 15000;
    private static final long SUMMARY_WINDOW_MS = 60000;
    private static final long GROUP_WINDOW_MS = 10000;
    private MediaController musicController;
    private MediaController.Callback musicCallback;
    private MediaSession.Token musicToken;
    private String musicKey;
    private boolean musicListening;
    // v1271: 推荐歌卡「放」的待播——前台拉起音
    // 乐 App（v1284 起，后台播放已撤）后等它
    // 的 MediaSession 出现再按播放；30 秒内没出
    // 现就放弃（只记日志，不重试轰炸）。
    private String recoPlayPkg;
    private String recoPlaySong;
    private long recoPlayUntil;
    private android.os.Handler recoPlayHandler;
    private Runnable recoPlayRunnable;
    // v1277: 待播等 Session 的状态日志只打首轮（+
    // controller 包名变了再打一行），不每秒刷屏。
    private boolean recoPlayWaitLogged;
    private boolean recoPlayAttachLogged;
    private String recoPlayLastMismatch;
    // v1284: 前台拉起补发态——5 秒仍不在前台时
    // 补拉一次（只补一次），并记上次前台判定。
    private boolean recoPlayFgRetrySent;
    private boolean recoPlayFgSeen;
    private String lastLyricSent;
    private String currentMusicTitle;
    private String lastBroadcastTitle;
    private String lastBroadcastArtist;
    private String lastBroadcastRawArtist;
    private String lastBroadcastArtTitle;
    private String currentMusicNotifKey;
    private String currentMusicArtist;
    private boolean lastBroadcastFavorite;
    private Boolean pendingFavorite;
    private long pendingFavoriteAt;
    private Handler lyricPollHandler;
    private Runnable lyricPollRunnable;
    private static final long LYRIC_POLL_MS = 500;
    private Handler updateCheckHandler;
    private Runnable updateCheckRunnable;
    private boolean updateCheckStarted;
    private static final long UPDATE_CHECK_FIRST_MS = 60000;
    private static final long UPDATE_CHECK_INTERVAL_MS = 21600000;
    private String netLyricSong;
    private String netLyricArtist;
    private long[] netLyricTimes;
    private String[] netLyricTexts;
    private boolean netLyricFetching;
    private String netLyricFetchingFor;

    private String netLyricSource = "";
    private long netLyricStartTime;
    // v951 诊断：applySyncedLrc 最近一次拒绝原因，
    // 调用点回读打日志（只写不读业务逻辑）。
    private static String lastLrcReject = "";
    // v987(P2): 下载状态整体迁入 DownloadTracker
    // （按 key 一下载一格，多下载并行不顶槽）；旧单槽
    // 字段（downloadKey/downloadPkg/last* 一组）与
    // 250ms 全量重扫 tick 已删，更新纯投递驱动。
    private DownloadTracker downloadTracker;
    private Handler musicTickHandler;
    private Runnable musicTickRunnable;
    private static final long MUSIC_TICK_MS = 1000;
    private boolean swappedLayout;
    private String swappedSongTitle;
    private String swappedArtist;
    private String lastSubtitle;
    private String lastRawTitle;
    private String lastArtistMeta;
    private String lastNotifTitle;
    private String currentNotifTitle;
    private String currentLyricTicker;
    private String currentLyricText;
    private String currentLyricBigText;
    private static Object s2sTransliterator;
    private static final Set<String> PUSH_SERVICE_PACKAGES = new HashSet(Arrays.asList("com.meizu.cloud", "com.meizu.cloud.pushservice", "com.meizu.push", "com.meizu.flyme.push", "com.meizu.cloud.pushsdk", "com.xiaomi.xmsf", "com.xiaomi.push", "com.xiaomi.mipush", "com.xiaomi.xmpush", "com.huawei.android.pushagent", "com.huawei.hms", "com.huawei.android.push", "com.hihonor.push", "com.honor.push", "com.hihonor.android.pushagent", "com.honor.android.pushagent", "com.coloros.mcs", "com.heytap.mcs", "com.heytap.msp", "com.oppo.push", "com.coloros.push", "com.heytap.push", "com.oneplus.push", "com.oneplus.mcs", "com.realme.push", "com.realme.mcs", "com.vivo.pushservice", "com.vivo.push", "com.vivo.push.sdk", "com.samsung.android.push", "com.samsung.android.mobileservice", "com.sec.android.push", "com.samsung.push", "com.google.android.gms", "com.google.android.gsf", "com.zte.push", "com.nubia.push", "com.lenovo.push", "com.motorola.push", "com.sony.nfx", "com.sonymobile.push", "com.lge.push", "com.htc.push", "com.asus.push", "com.sharp.push", "com.tcl.push", "com.hmdglobal.push", "com.baidu.push", "com.baidu.android.pushservice", "com.qihoo.push", "com.meitu.push", "com.gionee.push", "com.coolpad.push", "com.smartisan.push", "com.android.push"));
    private static final Set<String> VIDEO_APP_PACKAGES = new HashSet(Arrays.asList("tv.danmaku.bili", "com.bilibili.app.in", "tv.danmaku.bilibilihd", "com.ss.android.ugc.aweme", "com.ss.android.ugc.aweme.lite", "com.smile.gifmaker", "com.kuaishou.nebula", "com.tencent.qqlive", "com.qiyi.video", "com.youku.phone", "com.ss.android.article.video", "com.hunantv.imgo.activity", "com.google.android.youtube", "com.netflix.mediaclient", "com.sohu.sohuvideo", "com.letv.android.client", "com.baidu.video", "com.baidu.haokan"));
    private final Map<String, Long> seenKeys = new HashMap();
    private final Map<String, String> seenContent = new HashMap();
    private final Map<String, Long> recentFingerprints = new HashMap();
    private final Map<String, String> recentContentPoster = new HashMap();
    private final Map<String, Long> recentPkgFingerprints = new HashMap();
    private final Map<String, Long> recentNotifGroups = new HashMap();
    private final LinkedHashMap<String, String> lastNotifFingerprintByPkg = new LinkedHashMap<String, String>(32, 0.75f, true) { // from class: com.chenan.flymebobo.NotificationService.1
        @Override // java.util.LinkedHashMap
        protected boolean removeEldestEntry(Map.Entry<String, String> entry) {
            return size() > 32;
        }
    };
    private final Map<String, MsgState> msgStates = new HashMap();
    private final Map<String, String> lastMsgByConversation = new HashMap();
    private final Map<String, Long> lastPostTimeByKey = new HashMap();
    private final Map<String, String> lastTitleByPkg = new HashMap();
    private final Map<String, String> lastTextByPkg = new HashMap();
    private final Map<String, Long> lastShownAtByPkg = new HashMap();
    private final Map<String, Long> lastSummarySenderAt = new HashMap();
    private long lastBroadcastDuration = -1;
    private long currentMusicDurationMs = -1;
    private long lastBroadcastPositionMs = -1;
    private final Set<String> selfCancelledKeys = Collections.synchronizedSet(new HashSet());
    private final BroadcastReceiver callControlReceiver = new BroadcastReceiver() { // from class: com.chenan.flymebobo.NotificationService.19
        @Override // android.content.BroadcastReceiver
        public void onReceive(Context context, Intent intent) {
            if (intent == null) {
                return;
            }
            if (NotificationService.ACTION_SET_APP_RULE.equals(intent.getAction())) {
                String stringExtra = intent.getStringExtra("pkg");
                String stringExtra2 = intent.getStringExtra("mode");
                if (stringExtra != null) {
                    // v1025: 收纳建议闭环——经广播把某
                    // 应用设成收纳时，若它正在候选名单
                    // 里，给它落一笔已提：日后改回跟随
                    // 也不再提（wei 口径「提过即不再提」）。
                    // 候选必须赶在落规则之前查：规则一
                    // 变收纳，候选口径（未收纳才提）就
                    // 会把自己排除，查晚了恒落空。
                    boolean suggestCand = AppRules.parse(stringExtra2) == AppRules.EDGE
                            && isSuggestCandidate(context, stringExtra);
                    AppRules.setRule(context, stringExtra, AppRules.parse(stringExtra2));
                    FileLog.i("SetAppRule pkg=" + stringExtra + " mode=" + stringExtra2);
                    if (suggestCand) {
                        StoreSuggest.markAsked(context, stringExtra);
                    }
                    return;
                }
                return;
            }
            // v1025: 收纳建议面板行回执（SystemUI 只
            // 读不写，落账统一在本进程）：已展示记
            // 已提、点「不用了」记免提。
            if (StoreSuggest.ACTION_ASKED.equals(intent.getAction())) {
                StoreSuggest.markAsked(context, intent.getStringExtra(StoreSuggest.EXTRA_PKG));
                return;
            }
            if (StoreSuggest.ACTION_BAN.equals(intent.getAction())) {
                StoreSuggest.markBan(context, intent.getStringExtra(StoreSuggest.EXTRA_PKG));
                return;
            }
            // v1081: 局域网同步——面板动作回账（SystemUI
            // 在本机面板上点/划/收纳了某行后发来，出身
            // 设备 + 原 key + 动作，引擎记账并传播）。
            if (NotificationService.ACTION_LANSYNC_ACT.equals(intent.getAction())) {
                LanSync.onLocalAction(context,
                        intent.getStringExtra("dev"),
                        intent.getStringExtra("key"),
                        intent.getStringExtra("act"));
                return;
            }
            // v1081: 局域网同步总开关（设置页翻动后来，
            // extra "on" 为目标值；以 prefs 现值为准再
            // 核一次，防广播与落盘竞态）。
            if (NotificationService.ACTION_LANSYNC_TOGGLE.equals(intent.getAction())) {
                NotificationService.this.onLanSyncToggle(
                        LanSync.isEnabled(context));
                return;
            }
            if (NotificationService.ACTION_TAG_CORRECT.equals(intent.getAction())) {
                // v1220 长按改标纠正回流：旧标记 bad、新标沉淀。
                java.util.List<String> nt = new java.util.ArrayList<>();
                String raw = intent.getStringExtra("tags");
                if (raw != null) {
                    for (String s : raw.split(",")) {
                        if (!s.trim().isEmpty()) nt.add(s.trim());
                    }
                }
                LearnedTags.correctByUser(context,
                        intent.getStringExtra("pkg"),
                        intent.getStringExtra("title"),
                        intent.getStringExtra("text"), nt);
                return;
            }
            if (NotificationService.ACTION_SET_LIGHT_DOT_POS.equals(intent.getAction())) {
                String parseLightDotPos = FeatureFlags.parseLightDotPos(intent.getStringExtra("pos"));
                context.getSharedPreferences("flymebobo_features", 0).edit().putString("lightDotPos", parseLightDotPos).commit();
                if (intent.getStringExtra("yfrac") != null) {
                    context.getSharedPreferences("flymebobo_features", 0).edit().putString("lightDotY", intent.getStringExtra("yfrac")).commit();
                }
                SettingsStore.saveAll(context);
                Intent intent2 = new Intent(NotificationService.ACTION_FEATURE_TOGGLE);
                intent2.putExtra("key", "lightDotPos");
                intent2.putExtra("pos", parseLightDotPos);
                if (intent.getStringExtra("yfrac") != null) {
                    intent2.putExtra("yfrac", intent.getStringExtra("yfrac"));
                }
                context.sendBroadcast(intent2);
                FileLog.i("SetLightDotPos pos=" + parseLightDotPos);
                return;
            }
            if (NotificationService.ACTION_SET_MUSIC_SCREEN_LYRIC.equals(intent.getAction())) {
                boolean lyricOn = intent.getBooleanExtra("lyric", true);
                context.getSharedPreferences("flymebobo_features", 0).edit().putBoolean("lightMusicScreenLyric", lyricOn).commit();
                SettingsStore.saveAll(context);
                FileLog.i("SetMusicScreenLyric -> " + lyricOn);
                return;
            }
            // v1091: 面板出口片点按翻出口——只落手动选择键（VoiceAnnouncer.setVoiceOutletManual 一口落盘：写 prefs 字符串 + 镜像 + NS 本端内存 + 回广播 FEATURE_TOGGLE 带 pos 收敛各进程）。耳机门本体只在设置页拨，本通道绝不写 voiceHeadphoneOnly（收编 v1087 拨门与 v1089 压制两条旧处理）。
            if (NotificationService.ACTION_SET_VOICE_OUTLET_MANUAL.equals(intent.getAction())) {
                VoiceAnnouncer.setVoiceOutletManual(context, intent.getStringExtra("outlet"), "panel chip");
                return;
            }
            if (NotificationService.ACTION_MUSIC_CONTROL.equals(intent.getAction())) {
                NotificationService.this.handleMusicControl(intent.getStringExtra("command"), intent.getLongExtra("seek_position", -1L));
            } else if (NotificationService.ACTION_RECO_PLAY.equals(intent.getAction())) {
                // v1271: 推荐歌卡「放」——武装待播
                // （等该 App 的 MediaSession 出现再
                // 按播放）。v1273: 诊断测试不再走这
                // 条后台路（测试的落点是面板上的卡，
                // 不再等后台结果），testTag 随之撤掉。
                // v1277: 接住即记一行——之前这里没
                // 日志，广播丢了还是 Session 没来
                // 分不出来。
                FileLog.i("RecoPlay recv pkg="
                        + intent.getStringExtra("pkg")
                        + " song="
                        + intent.getStringExtra("song"));
                NotificationService.this.armRecoPlay(
                        intent.getStringExtra("pkg"),
                        intent.getStringExtra("song"));
            } else {
                if (NotificationService.ACTION_DISMISS.equals(intent.getAction())) {
                    String stringExtra3 = intent.getStringExtra("key");
                    if (stringExtra3 != null) {
                        NotificationService.this.cancelByKey(stringExtra3, intent.getStringExtra("postPkg"));
                        return;
                    }
                    return;
                }
            }
        }
    };

    /* loaded from: ns613.jar:com/chenan/flymebobo/NotificationService$MsgState.class */
    private static class MsgState {
        long postTime;
        final LinkedHashSet<String> seen = new LinkedHashSet<>();

        MsgState(long j) {
            this.postTime = j;
        }
    }

    private static String contentDigest(String str, String str2) {
        return contentDigest(str, str2, -1, -1);
    }

    private Bitmap bitmapFromLargeIcon(Object obj) {
        Drawable loadDrawable;
        if (obj == null) {
            return null;
        }
        try {
            if (obj instanceof Bitmap) {
                return (Bitmap) obj;
            }
            if (!(obj instanceof Icon) || (loadDrawable = ((Icon) obj).loadDrawable(this)) == null) {
                return null;
            }
            if (loadDrawable instanceof BitmapDrawable) {
                return ((BitmapDrawable) loadDrawable).getBitmap();
            }
            int intrinsicWidth = loadDrawable.getIntrinsicWidth();
            int intrinsicHeight = loadDrawable.getIntrinsicHeight();
            if (intrinsicWidth <= 0 || intrinsicHeight <= 0) {
                intrinsicWidth = 154;
                intrinsicHeight = 154;
            }
            Bitmap createBitmap = Bitmap.createBitmap(intrinsicWidth, intrinsicHeight, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(createBitmap);
            loadDrawable.setBounds(0, 0, intrinsicWidth, intrinsicHeight);
            loadDrawable.draw(canvas);
            return createBitmap;
        } catch (Throwable th) {
            return null;
        }
    }

    private static String contentDigest(String str, String str2, int i, int i2) {
        return (str == null ? "" : str) + "\u0001" + (str2 == null ? "" : str2) + "\u0001" + i + "/" + i2;
    }

    private static String firstNonEmpty(String... strArr) {
        if (strArr == null) {
            return null;
        }
        for (String str : strArr) {
            if (str != null && !str.isEmpty()) {
                return str;
            }
        }
        return null;
    }

    private static String getText(Bundle bundle, String str) {
        if (bundle == null) {
            return null;
        }
        try {
            CharSequence charSequence = bundle.getCharSequence(str);
            if (charSequence != null) {
                return charSequence.toString();
            }
            return null;
        } catch (Throwable th) {
            return null;
        }
    }

    private static String getLastTextLine(Bundle bundle) {
        if (bundle == null) {
            return null;
        }
        try {
            CharSequence[] charSequenceArray = bundle.getCharSequenceArray("android.textLines");
            if (charSequenceArray != null) {
                for (int length = charSequenceArray.length - 1; length >= 0; length--) {
                    if (charSequenceArray[length] != null && !charSequenceArray[length].toString().trim().isEmpty()) {
                        return charSequenceArray[length].toString();
                    }
                }
            }
            return null;
        } catch (Throwable th) {
            return null;
        }
    }

    private static String getLatestMessageText(Bundle bundle) {
        if (bundle == null) {
            return null;
        }
        try {
            Parcelable[] parcelableArray = bundle.getParcelableArray("android.messages");
            if (parcelableArray != null) {
                for (int length = parcelableArray.length - 1; length >= 0; length--) {
                    Parcelable parcelable = parcelableArray[length];
                    if (parcelable != null && "android.app.Notification$MessagingStyle$Message".equals(parcelable.getClass().getName())) {
                        try {
                            Object invoke = parcelable.getClass().getMethod("getText", new Class[0]).invoke(parcelable, new Object[0]);
                            if ((invoke instanceof CharSequence) && !invoke.toString().trim().isEmpty()) {
                                return invoke.toString();
                            }
                        } catch (Throwable th) {
                        }
                    }
                }
            }
            return null;
        } catch (Throwable th2) {
            return null;
        }
    }

    private boolean isRepeatNotif(String str, String str2, String str3) {
        return isRepeatNotif(str, str2, str3, -1, -1);
    }

    private boolean isRepeatNotif(String str, String str2, String str3, int i, int i2) {
        if (str == null) {
            return false;
        }
        try {
            String contentDigest = contentDigest(str2, str3, i, i2);
            long uptimeMillis = SystemClock.uptimeMillis();
            synchronized (this.seenKeys) {
                Long l = this.seenKeys.get(str);
                String str4 = this.seenContent.get(str);
                if (l != null && uptimeMillis - l.longValue() < DEDUP_TTL_MS && contentDigest.equals(str4)) {
                    return true;
                }
                this.seenKeys.put(str, Long.valueOf(uptimeMillis));
                this.seenContent.put(str, contentDigest);
                if (this.seenKeys.size() > 128) {
                    Iterator<Map.Entry<String, Long>> it = this.seenKeys.entrySet().iterator();
                    while (it.hasNext()) {
                        Map.Entry<String, Long> next = it.next();
                        if (uptimeMillis - next.getValue().longValue() > DEDUP_TTL_MS) {
                            it.remove();
                            this.seenContent.remove(next.getKey());
                        }
                    }
                }
                return false;
            }
        } catch (Throwable th) {
            return false;
        }
    }

    private boolean isRepeatNotifFingerprint(String str, StatusBarNotification statusBarNotification, String str2, String str3, int i, int i2) {
        if (str == null || statusBarNotification == null) {
            return false;
        }
        try {
            int id = statusBarNotification.getId();
            String str4 = id + ":" + statusBarNotification.getPostTime() + ":" + id + "/" + (str2 == null ? "" : str2) + ":" + (str3 == null ? "" : str3) + "/" + i;
            synchronized (this.lastNotifFingerprintByPkg) {
                if (str4.equals(this.lastNotifFingerprintByPkg.get(str))) {
                    return true;
                }
                this.lastNotifFingerprintByPkg.put(str, str4);
                return false;
            }
        } catch (Throwable th) {
            return false;
        }
    }

    private boolean isRedundantMessage(StatusBarNotification statusBarNotification, Notification notification, Bundle bundle, String str, String str2, String str3) {
        CharSequence[] charSequenceArray;
        Bundle bundle2;
        CharSequence charSequence;
        if (statusBarNotification == null || statusBarNotification.getKey() == null) {
            return false;
        }
        try {
            ArrayList arrayList = new ArrayList();
            if (bundle != null) {
                Parcelable[] parcelableArray = bundle.getParcelableArray("android.messages");
                if (parcelableArray != null) {
                    for (int max = Math.max(0, parcelableArray.length - 25); max < parcelableArray.length; max++) {
                        if ((parcelableArray[max] instanceof Bundle) && (charSequence = (bundle2 = (Bundle) parcelableArray[max]).getCharSequence("text")) != null && charSequence.length() > 0) {
                            CharSequence charSequence2 = bundle2.getCharSequence("sender");
                            arrayList.add((charSequence2 == null ? "" : charSequence2.toString()) + "\u0001" + charSequence.toString());
                        }
                    }
                }
                if (arrayList.isEmpty() && (charSequenceArray = bundle.getCharSequenceArray("android.textLines")) != null) {
                    for (int max2 = Math.max(0, charSequenceArray.length - 25); max2 < charSequenceArray.length; max2++) {
                        if (charSequenceArray[max2] != null && charSequenceArray[max2].length() > 0) {
                            arrayList.add(charSequenceArray[max2].toString());
                        }
                    }
                }
            }
            if (arrayList.isEmpty()) {
                String str4 = (str2 == null ? "" : str2) + "\u0001" + (str3 == null ? "" : str3);
                if (!str4.trim().isEmpty()) {
                    arrayList.add(str4);
                }
            }
            if (arrayList.isEmpty()) {
                return false;
            }
            String str5 = null;
            if (bundle != null) {
                CharSequence charSequence3 = bundle.getCharSequence("android.conversationTitle");
                String charSequence4 = charSequence3 == null ? "" : charSequence3.toString();
                if (charSequence4.isEmpty() && notification != null && notification.getShortcutId() != null) {
                    charSequence4 = notification.getShortcutId();
                }
                if (charSequence4.isEmpty() && str2 != null && !str2.isEmpty() && !"微信".equals(str2) && !"QQ".equals(str2) && !str2.contains("条新消息") && !str2.contains("新消息")) {
                    charSequence4 = str2;
                }
                if (!charSequence4.isEmpty()) {
                    str5 = str + "\u0001" + charSequence4;
                }
            }
            String str6 = (String) arrayList.get(arrayList.size() - 1);
            String key = statusBarNotification.getKey();
            long postTime = statusBarNotification.getPostTime();
            synchronized (this.msgStates) {
                MsgState msgState = this.msgStates.get(key);
                if (msgState != null && postTime < msgState.postTime) {
                    return true;
                }
                if (msgState == null) {
                    msgState = new MsgState(postTime);
                    this.msgStates.put(key, msgState);
                    if (this.msgStates.size() > DEDUP_MAX_KEYS) {
                        Iterator<String> it = this.msgStates.keySet().iterator();
                        if (it.hasNext()) {
                            it.next();
                            it.remove();
                        }
                    }
                } else {
                    msgState.postTime = postTime;
                }
                boolean z = true;
                Iterator it2 = arrayList.iterator();
                while (true) {
                    if (!it2.hasNext()) {
                        break;
                    }
                    if (!msgState.seen.contains((String) it2.next())) {
                        z = false;
                        break;
                    }
                }
                if (z) {
                    return true;
                }
                if (str5 != null) {
                    synchronized (this.lastMsgByConversation) {
                        String str7 = this.lastMsgByConversation.get(str5);
                        if (str7 != null && str7.equals(str6)) {
                            Iterator it3 = arrayList.iterator();
                            while (it3.hasNext()) {
                                msgState.seen.add((String) it3.next());
                                if (msgState.seen.size() > 64) {
                                    msgState.seen.remove(msgState.seen.iterator().next());
                                }
                            }
                            return true;
                        }
                    }
                }
                Iterator it4 = arrayList.iterator();
                while (it4.hasNext()) {
                    msgState.seen.add((String) it4.next());
                    if (msgState.seen.size() > 64) {
                        msgState.seen.remove(msgState.seen.iterator().next());
                    }
                }
                if (str5 != null) {
                    synchronized (this.lastMsgByConversation) {
                        this.lastMsgByConversation.put(str5, str6);
                        if (this.lastMsgByConversation.size() > DEDUP_MAX_KEYS) {
                            Iterator<String> it5 = this.lastMsgByConversation.keySet().iterator();
                            if (it5.hasNext()) {
                                it5.next();
                                it5.remove();
                            }
                        }
                    }
                }
                return false;
            }
        } catch (Throwable th) {
            return false;
        }
    }

    private boolean isStalePostTime(String str, long j) {
        Long l;
        return (str == null || (l = this.lastPostTimeByKey.get(str)) == null || j >= l.longValue()) ? false : true;
    }

    private boolean isPkgFingerprintRepeat(String str, String str2, String str3) {
        String str4 = (str == null ? "" : str) + "\u0001" + contentDigest(str2, str3);
        long uptimeMillis = SystemClock.uptimeMillis();
        Long l = this.recentPkgFingerprints.get(str4);
        boolean z = l != null && uptimeMillis - l.longValue() < FINGERPRINT_WINDOW_MS;
        this.recentPkgFingerprints.put(str4, Long.valueOf(uptimeMillis));
        if (this.recentPkgFingerprints.size() > 64) {
            Iterator<Map.Entry<String, Long>> it = this.recentPkgFingerprints.entrySet().iterator();
            while (it.hasNext()) {
                if (uptimeMillis - it.next().getValue().longValue() > FINGERPRINT_WINDOW_MS) {
                    it.remove();
                }
            }
        }
        return z;
    }

    private boolean isPushService(String str) {
        if (str == null) {
            return false;
        }
        if (PUSH_SERVICE_PACKAGES.contains(str)) {
            return true;
        }
        try {
            CharSequence applicationLabel = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(str, 0));
            if (applicationLabel != null) {
                return "推送服务".equals(applicationLabel.toString());
            }
            return false;
        } catch (Throwable th) {
            return false;
        }
    }

    private void cancelNotif(StatusBarNotification statusBarNotification) {
        if (statusBarNotification == null) {
            return;
        }
        final String key = statusBarNotification.getKey();
        String keyPackage = keyPackage(key);
        final String packageName = (keyPackage == null || keyPackage.isEmpty()) ? statusBarNotification.getPackageName() : keyPackage;
        final String tag = statusBarNotification.getTag();
        final int id = statusBarNotification.getId();
        FileLog.i("cancelNotif key=" + key + " keyPkg=" + keyPackage + " pkg=" + packageName + " postPkg=" + statusBarNotification.getPackageName() + " tag=" + tag + " id=" + id);
        try {
            cancelNotification(key);
        } catch (Throwable th) {
            FileLog.i("cancelNotif key-cancel threw: " + String.valueOf(th));
        }
        try {
            cancelNotification(packageName, tag, id);
        } catch (Throwable th2) {
            FileLog.i("cancelNotif 3-arg cancel threw: " + String.valueOf(th2));
        }
        String packageName2 = statusBarNotification.getPackageName();
        if (packageName2 != null && !packageName2.equals(packageName)) {
            try {
                cancelNotification(packageName2, tag, id);
            } catch (Throwable th3) {
                FileLog.i("cancelNotif postPkg cancel threw: " + String.valueOf(th3));
            }
        }
        try {
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() { // from class: com.chenan.flymebobo.NotificationService.2
                @Override // java.lang.Runnable
                public void run() {
                    try {
                        boolean z = false;
                        StatusBarNotification[] activeNotifications = NotificationService.this.getActiveNotifications();
                        if (activeNotifications != null) {
                            int length = activeNotifications.length;
                            int i = 0;
                            while (true) {
                                if (i < length) {
                                    StatusBarNotification statusBarNotification2 = activeNotifications[i];
                                    if (statusBarNotification2 != null && key.equals(statusBarNotification2.getKey())) {
                                        z = true;
                                        break;
                                    }
                                    i++;
                                } else {
                                    break;
                                }
                            }
                        }
                        FileLog.i("cancelNotif stillActive=" + z + " key=" + key);
                        try {
                            Intent intent = new Intent(NotificationService.ACTION_CANCEL_DIAG);
                            intent.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
                            intent.putExtra("key", key);
                            intent.putExtra("stillActive", z);
                            intent.putExtra("pkg", packageName);
                            intent.putExtra("tag", tag);
                            intent.putExtra("id", id);
                            NotificationService.this.sendBroadcast(intent);
                        } catch (Throwable th4) {
                        }
                    } catch (Throwable th5) {
                    }
                }
            }, 500L);
        } catch (Throwable th4) {
        }
    }

    /** v840: NS 裁决点现读 prefs（v827 keepOriginal
     * 样板推广）——NS 内存里的 FeatureFlags 静态靠
     * FEATURE_TOGGLE 广播更新，而该接收器在 NS 侧
     * 已实锤不送达，静态会冻结在监听连接时的值。
     * 凡是「用户拨了开关、NS 必须立刻跟上」的裁决
     * 都走这里现读 flymebobo_features 落盘值，内存
     * 静态只作缺省兜底。 */
    private boolean freshFeatureBool(String key,
            boolean def) {
        try {
            return getSharedPreferences(
                    "flymebobo_features", 0)
                    .getBoolean(key, def);
        } catch (Throwable t) {
            return def;
        }
    }

    /** v840: 这个 key 是不是本模块见过的通知——
     * recordNotif 的已见集合里有，或当前还活在
     * 通知栏里。给 cancelByKey 的三参撤除做发落
     * 校验（全盘审计高-4）：伪造广播自造的
     * pkg/tag/id 不在本集合里，三参撤除不执行，
     * 堵住「借我们的手取消任意应用通知」。 */
    private boolean isKnownNotifKey(String key) {
        if (key == null) {
            return false;
        }
        try {
            synchronized (this.seenKeys) {
                if (this.seenKeys.containsKey(key)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            StatusBarNotification[] act =
                    getActiveNotifications();
            if (act != null) {
                for (StatusBarNotification sbn : act) {
                    if (sbn != null
                            && key.equals(sbn.getKey())) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private void cancelByKey(final String str, String str2) {
        if (str == null) {
            return;
        }
        String keyPackage = keyPackage(str);
        String str3 = null;
        int i = 0;
        boolean z = false;
        try {
            String[] split = str.split("\\|");
            if (split.length >= 4) {
                i = Integer.parseInt(split[2]);
                String str4 = split[3];
                str3 = "null".equals(str4) ? null : str4;
                z = true;
            }
        } catch (Throwable th) {
        }
        FileLog.i("cancelByKey key=" + str + " keyPkg=" + keyPackage + " postPkg=" + str2 + " tag=" + str3 + " id=" + i);
        try {
            cancelNotification(str);
        } catch (Throwable th2) {
            FileLog.i("cancelByKey key-cancel threw: " + String.valueOf(th2));
        }
        // v840: 三参撤除（按 pkg/tag/id 发落）必须先
        // 过已见校验——key 本身精确撤除伤不到别人，
        // 但解析出的 pkg/tag/id 可以指向任意应用的
        // 通知；伪造 DISMISS 广播自造 key 时本模块没
        // 见过这条，三参两发一律不执行（高-4）。
        boolean knownKey = !z || isKnownNotifKey(str);
        if (z && !knownKey) {
            FileLog.i("cancelByKey rejected unknown key="
                    + str);
        }
        if (z && knownKey && keyPackage != null && !keyPackage.isEmpty()) {
            try {
                cancelNotification(keyPackage, str3, i);
            } catch (Throwable th3) {
                FileLog.i("cancelByKey keyPkg cancel threw: " + String.valueOf(th3));
            }
        }
        if (z && knownKey && str2 != null && !str2.isEmpty() && !str2.equals(keyPackage)) {
            try {
                cancelNotification(str2, str3, i);
            } catch (Throwable th4) {
                FileLog.i("cancelByKey postPkg cancel threw: " + String.valueOf(th4));
            }
        }
        try {
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() { // from class: com.chenan.flymebobo.NotificationService.3
                @Override // java.lang.Runnable
                public void run() {
                    try {
                        boolean z2 = false;
                        StatusBarNotification[] activeNotifications = NotificationService.this.getActiveNotifications();
                        if (activeNotifications != null) {
                            int length = activeNotifications.length;
                            int i2 = 0;
                            while (true) {
                                if (i2 < length) {
                                    StatusBarNotification statusBarNotification = activeNotifications[i2];
                                    if (statusBarNotification != null && str.equals(statusBarNotification.getKey())) {
                                        z2 = true;
                                        break;
                                    }
                                    i2++;
                                } else {
                                    break;
                                }
                            }
                        }
                        FileLog.i("cancelByKey stillActive=" + z2 + " key=" + str);
                    } catch (Throwable th5) {
                    }
                }
            }, 500L);
        } catch (Throwable th5) {
        }
    }

    private static String keyPackage(String str) {
        if (str == null) {
            return null;
        }
        String[] split = str.split("\\|");
        if (split.length >= 2) {
            return split[1];
        }
        return null;
    }

    private boolean isRedundantPushCopy(String str, String str2, String str3) {
        if (!isPushService(str)) {
            return false;
        }
        String contentDigest = contentDigest(str2, str3);
        Long l = this.recentFingerprints.get(contentDigest);
        String str4 = this.recentContentPoster.get(contentDigest);
        return (l == null || str4 == null || isPushService(str4) || SystemClock.uptimeMillis() - l.longValue() >= FINGERPRINT_WINDOW_MS) ? false : true;
    }

    private boolean isFingerprintRepeat(String str, String str2, String str3) {
        String contentDigest = contentDigest(str2, str3);
        long uptimeMillis = SystemClock.uptimeMillis();
        Long l = this.recentFingerprints.get(contentDigest);
        boolean z = l != null && uptimeMillis - l.longValue() < FINGERPRINT_WINDOW_MS;
        this.recentFingerprints.put(contentDigest, Long.valueOf(uptimeMillis));
        this.recentContentPoster.put(contentDigest, str == null ? "" : str);
        if (this.recentFingerprints.size() > 64) {
            Iterator<Map.Entry<String, Long>> it = this.recentFingerprints.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, Long> next = it.next();
                if (uptimeMillis - next.getValue().longValue() > FINGERPRINT_WINDOW_MS) {
                    it.remove();
                    this.recentContentPoster.remove(next.getKey());
                }
            }
        }
        return z;
    }

    private boolean isRedundantGroupSummary(Notification notification, String str) {
        String group;
        Long l;
        try {
            if ((notification.flags & 512) != 0 && (group = notification.getGroup()) != null && str != null && (l = this.recentNotifGroups.get(str + "\u0001" + group)) != null) {
                if (SystemClock.uptimeMillis() - l.longValue() < GROUP_WINDOW_MS) {
                    return true;
                }
            }
            return false;
        } catch (Throwable th) {
            return false;
        }
    }

    private void noteNotifGroup(Notification notification, String str) {
        String group;
        try {
            if ((notification.flags & 512) != 0 || (group = notification.getGroup()) == null || str == null) {
                return;
            }
            this.recentNotifGroups.put(str + "\u0001" + group, Long.valueOf(SystemClock.uptimeMillis()));
            if (this.recentNotifGroups.size() > 64) {
                this.recentNotifGroups.clear();
            }
        } catch (Throwable th) {
        }
    }

    private boolean isSummaryOf(String str, String str2, String str3) {
        if (str == null || str3 == null || str3.isEmpty()) {
            return false;
        }
        String str4 = this.lastTitleByPkg.get(str);
        String str5 = this.lastTextByPkg.get(str);
        Long l = this.lastShownAtByPkg.get(str);
        if (str5 == null || str5.isEmpty() || l == null || SystemClock.uptimeMillis() - l.longValue() > 60000) {
            return false;
        }
        String str6 = str2 == null ? "" : str2;
        String str7 = str4 == null ? "" : str4;
        return (str3.contains(str5) || str5.contains(str3)) && ((!str6.isEmpty() && (str3.contains(str6) || str5.contains(str6))) || (!str7.isEmpty() && (str3.contains(str7) || str5.contains(str7))));
    }

    private static String parseSummarySender(String str) {
        int indexOf;
        if (str == null) {
            return null;
        }
        int indexOf2 = str.indexOf(91);
        int indexOf3 = indexOf2 >= 0 ? str.indexOf(93, indexOf2) : -1;
        if (indexOf2 < 0 || indexOf3 < 0 || indexOf3 + 1 >= str.length() || !str.substring(indexOf2 + 1, indexOf3).endsWith("条") || (indexOf = str.indexOf(58, indexOf3)) < 0 || indexOf + 1 >= str.length()) {
            return null;
        }
        String trim = str.substring(indexOf3 + 1, indexOf).trim();
        if (trim.isEmpty()) {
            return null;
        }
        return trim;
    }

    private boolean isAggregatedSummary(String str, String str2) {
        String parseSummarySender;
        Long l;
        return (str == null || (parseSummarySender = parseSummarySender(str2)) == null || (l = this.lastSummarySenderAt.get(str + "\u0001" + parseSummarySender)) == null || SystemClock.uptimeMillis() - l.longValue() >= 60000) ? false : true;
    }

    private void recordNotif(String str, String str2, String str3, String str4, long j) {
        recordNotif(str, str2, str3, str4, j, -1, -1);
    }

    private void recordNotif(String str, String str2, String str3, String str4, long j, int i, int i2) {
        if (str == null) {
            return;
        }
        if (this.seenKeys.size() >= DEDUP_MAX_KEYS) {
            long uptimeMillis = SystemClock.uptimeMillis();
            Iterator<Map.Entry<String, Long>> it = this.seenKeys.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, Long> next = it.next();
                if (uptimeMillis - next.getValue().longValue() > DEDUP_TTL_MS) {
                    it.remove();
                    this.seenContent.remove(next.getKey());
                }
            }
        }
        this.seenKeys.put(str, Long.valueOf(SystemClock.uptimeMillis()));
        this.seenContent.put(str, contentDigest(str2, str3, i, i2));
        Long l = this.lastPostTimeByKey.get(str);
        if (l == null || j > l.longValue()) {
            this.lastPostTimeByKey.put(str, Long.valueOf(j));
        }
        if (str4 != null) {
            this.lastTitleByPkg.put(str4, str2 == null ? "" : str2);
            this.lastTextByPkg.put(str4, str3 == null ? "" : str3);
            this.lastShownAtByPkg.put(str4, Long.valueOf(SystemClock.uptimeMillis()));
            String parseSummarySender = parseSummarySender(str3);
            if (parseSummarySender != null) {
                this.lastSummarySenderAt.put(str4 + "\u0001" + parseSummarySender, Long.valueOf(SystemClock.uptimeMillis()));
            }
        }
    }

    private static boolean isSongRecognition(Notification notification) {
        if (notification == null || notification.extras == null) {
            return false;
        }
        CharSequence charSequence = notification.extras.getCharSequence("android.title");
        if (charSequence != null) {
            String charSequence2 = charSequence.toString();
            if (charSequence2.contains("听歌识曲") || charSequence2.contains("可识别")) {
                return true;
            }
        }
        CharSequence charSequence3 = notification.extras.getCharSequence("android.text");
        if (charSequence3 == null) {
            return false;
        }
        String charSequence4 = charSequence3.toString();
        return charSequence4.contains("听歌识曲") || charSequence4.contains("可识别");
    }

    private static boolean isKnownMusicApp(String str, Notification notification) {
        if (str == null || notification == null) {
            return false;
        }
        if (((notification.flags & 2) == 0 && (notification.flags & 64) == 0) ? false : true) {
            return "com.tencent.qqmusic".equals(str) || "com.netease.cloudmusic".equals(str) || "com.kugou.android".equals(str) || "cn.kuwo.player".equals(str) || "cmccwm.mobilemusic".equals(str) || "com.ximalaya.ting.android".equals(str) || "com.luna.music".equals(str) || "com.meizu.media.music".equals(str) || str.contains("qqmusic") || str.contains("kugou") || str.contains("kuwo");
        }
        return false;
    }

    private static boolean isVideoApp(String str) {
        return str != null && VIDEO_APP_PACKAGES.contains(str);
    }

    private void ensureMusicController() {
        if (this.musicToken == null) {
            return;
        }
        try {
            if (this.musicController == null) {
                this.musicController = new MediaController(this, this.musicToken);
                // v1271: session 刚接上——推荐歌卡
                // 「放」的待播若在等这家，顺手按播放。
                tryRecoPlay();
            }
            startMusicTick();
        } catch (Throwable th) {
        }
    }

    /** v888: 歌词跟随的落盘值（默认开）——NS 侧自
     * 愈重武装的判据。v891 起写入口是 SystemUI 两
     * 卡共用的「词」键（onLightLyricToggle 翻
     * lightLyricFollow 时顺带经
     * ACTION_SET_MUSIC_SCREEN_LYRIC 落盘到
     * flymebobo_features；落盘键名沿用旧名，语义已
     * 是「跟随想要」）。SystemUI 侧不读此值、不受
     * 它门控。 */
    private boolean screenLyricWanted() {
        try {
            return getSharedPreferences("flymebobo_features", 0)
                    .getBoolean("lightMusicScreenLyric", true);
        } catch (Throwable th) {
            return true;
        }
    }

    private void setupMusicListener() {
        teardownMusicListener();
        if (this.musicToken == null || this.musicKey == null) {
            // v888: 没武装成要留痕——token/key 缺哪个
            // 一行看清，免得歌词链断了无从对账。
            FileLog.i("Lyric listener setup skip token="
                    + (this.musicToken != null)
                    + " key=" + (this.musicKey != null));
            return;
        }
        try {
            ensureMusicController();
            this.lastLyricSent = null;
            MediaController.Callback callback = new MediaController.Callback() { // from class: com.chenan.flymebobo.NotificationService.4
                @Override // android.media.session.MediaController.Callback
                public void onMetadataChanged(MediaMetadata mediaMetadata) {
                    NotificationService.this.refreshLyricFromActive();
                    NotificationService.this.broadcastMusicProgress();
                }

                @Override // android.media.session.MediaController.Callback
                public void onPlaybackStateChanged(PlaybackState playbackState) {
                    NotificationService.this.refreshLyricFromActive();
                    NotificationService.this.broadcastMusicProgress();
                }

            };
            this.musicCallback = callback;
            this.musicController.registerCallback(callback);
            refreshLyricFromActive();
            startLyricPoll();
        } catch (Throwable th) {
            this.musicController = null;
            this.musicCallback = null;
        }
    }

    private void startLyricPoll() {
        try {
            stopLyricPoll();
            if (this.lyricPollHandler == null) {
                this.lyricPollHandler = new Handler(Looper.getMainLooper());
            }
            this.lyricPollRunnable = new Runnable() { // from class: com.chenan.flymebobo.NotificationService.5
                @Override // java.lang.Runnable
                public void run() {
                    try {
                        if (!NotificationService.this.musicListening) {
                            try {
                                if (NotificationService.this.musicListening && NotificationService.this.lyricPollHandler != null && NotificationService.this.lyricPollRunnable != null) {
                                    NotificationService.this.lyricPollHandler.postDelayed(NotificationService.this.lyricPollRunnable, 500L);
                                }
                                return;
                            } catch (Throwable th) {
                                return;
                            }
                        }
                        NotificationService.this.refreshLyricFromActive();
                        try {
                            if (NotificationService.this.musicListening && NotificationService.this.lyricPollHandler != null && NotificationService.this.lyricPollRunnable != null) {
                                NotificationService.this.lyricPollHandler.postDelayed(NotificationService.this.lyricPollRunnable, 500L);
                            }
                        } catch (Throwable th2) {
                        }
                    } catch (Throwable th3) {
                        try {
                            if (NotificationService.this.musicListening && NotificationService.this.lyricPollHandler != null && NotificationService.this.lyricPollRunnable != null) {
                                NotificationService.this.lyricPollHandler.postDelayed(NotificationService.this.lyricPollRunnable, 500L);
                            }
                        } catch (Throwable th4) {
                        }
                        throw th3;
                    }
                }
            };
            this.lyricPollHandler.postDelayed(this.lyricPollRunnable, 500L);
        } catch (Throwable th) {
        }
    }

    private void stopLyricPoll() {
        try {
            if (this.lyricPollHandler != null && this.lyricPollRunnable != null) {
                this.lyricPollHandler.removeCallbacks(this.lyricPollRunnable);
            }
        } catch (Throwable th) {
        }
        this.lyricPollRunnable = null;
    }

    private void startUpdateCheck() {
        if (this.updateCheckStarted) {
            return;
        }
        this.updateCheckStarted = true;
        try {
            if (this.updateCheckHandler == null) {
                this.updateCheckHandler = new Handler(Looper.getMainLooper());
            }
            this.updateCheckRunnable = new Runnable() { // from class: com.chenan.flymebobo.NotificationService.6
                @Override // java.lang.Runnable
                public void run() {
                    try {
                        GamePackages.fetchIfStale(NotificationService.this);
                        UpdateChecker.checkAsync(NotificationService.this, new UpdateChecker.Callback() { // from class: com.chenan.flymebobo.NotificationService.6.1
                            public void onResult(UpdateChecker.UpdateInfo updateInfo) {
                                if (updateInfo == null || !updateInfo.available) {
                                    return;
                                }
                                UpdateChecker.notifyUpdate(NotificationService.this, updateInfo);
                            }
                        });
                    } catch (Throwable th) {
                    }
                    try {
                        if (NotificationService.this.updateCheckHandler != null && NotificationService.this.updateCheckRunnable != null) {
                            NotificationService.this.updateCheckHandler.postDelayed(NotificationService.this.updateCheckRunnable, NotificationService.UPDATE_CHECK_INTERVAL_MS);
                        }
                    } catch (Throwable th2) {
                    }
                }
            };
            this.updateCheckHandler.postDelayed(this.updateCheckRunnable, 60000L);
        } catch (Throwable th) {
        }
    }

    /* JADX WARN: Code restructure failed: missing block: B:31:0x00a7, code lost:
    
        r0 = r0.getNotification().extras;
     */
    /* JADX WARN: Code restructure failed: missing block: B:32:0x00b3, code lost:
    
        if (r0 == null) goto L33;
     */
    /* JADX WARN: Code restructure failed: missing block: B:33:0x00b6, code lost:
    
        r0 = r0.getCharSequence("android.title");
     */
    /* JADX WARN: Code restructure failed: missing block: B:34:0x00c2, code lost:
    
        if (r0 == null) goto L31;
     */
    /* JADX WARN: Code restructure failed: missing block: B:36:0x00cf, code lost:
    
        if (r0.toString().isEmpty() != false) goto L31;
     */
    /* JADX WARN: Code restructure failed: missing block: B:37:0x00d2, code lost:
    
        r8 = r0.toString();
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    private void refreshLyricFromActive() {
        if (this.musicKey == null) {
            return;
        }
        try {
            String notifTitle = null;
            String artist = null;
            String subtitle = null;
            String albumArtist = null;
            String title = null;
            long duration = -1;
            if (this.musicController != null) {
                try {
                    MediaMetadata metadata =
                            this.musicController.getMetadata();
                    if (metadata != null) {
                        title = metadata.getString(
                                "android.media.metadata.TITLE");
                        duration = metadata.getLong(
                                "android.media.metadata.DURATION");
                        artist = metadata.getString(
                                "android.media.metadata.ARTIST");
                        subtitle = metadata.getString(
                                "android.media.metadata.DISPLAY_SUBTITLE");
                        albumArtist = metadata.getString(
                                "android.media.metadata.ALBUM_ARTIST");
                    }
                } catch (Throwable th) {
                }
            }
            try {
                StatusBarNotification[] activeNotifications =
                        getActiveNotifications();
                if (activeNotifications != null) {
                    for (StatusBarNotification sbn
                            : activeNotifications) {
                        if (sbn != null
                                && sbn.getNotification() != null
                                && this.musicKey.equals(
                                        sbn.getKey())) {
                            try {
                                Bundle extras =
                                        sbn.getNotification()
                                                .extras;
                                if (extras != null) {
                                    CharSequence cs =
                                            extras.getCharSequence(
                                                    "android.title");
                                    if (cs != null
                                            && !cs.toString()
                                                    .isEmpty()) {
                                        notifTitle =
                                                cs.toString();
                                    }
                                }
                            } catch (Throwable th) {
                            }
                            break;
                        }
                    }
                }
            } catch (Throwable th) {
            }
            // v1347: 播放证实——直放链接发出后武装过，
            // 会话正在放同一首才把 ID 写进缓存（wei
            // 2026-12-19 23:53 定：播过的歌 ID 正确的
            // 才缓存本地）。playing 才判：暂停在上一首
            // 时不判，免得错杀一条对的缓存。
            try {
                String sessionPkg = null;
                boolean playing = false;
                if (this.musicController != null) {
                    try {
                        sessionPkg = this.musicController
                                .getPackageName();
                    } catch (Throwable ignored) {
                    }
                    try {
                        PlaybackState st =
                                this.musicController
                                        .getPlaybackState();
                        playing = st != null && st.getState()
                                == PlaybackState.STATE_PLAYING;
                    } catch (Throwable ignored) {
                    }
                }
                if ((sessionPkg == null
                        || sessionPkg.isEmpty())
                        && this.musicKey != null) {
                    String[] kp =
                            this.musicKey.split("\\|");
                    if (kp.length > 1 && kp[1] != null
                            && !kp[1].isEmpty()) {
                        sessionPkg = kp[1];
                    }
                }
                MediaPlay.checkPlayConfirm(this, sessionPkg,
                        title, notifTitle, playing);
            } catch (Throwable ignored) {
            }
            refreshLyricCandidatesFromActive();
            // v909: 记忆本音乐沉淀——当前曲目（歌名·
            // 歌手）记一笔进本机播放记录，prep 时汇
            // 总常听歌手/歌曲。helper 内部同曲守卫 +
            // 按日去重，轮询反复进来不重复落盘。
            MemoryFacts.notePlayed(this,
                    title != null && !title.isEmpty()
                            ? title : notifTitle,
                    artist != null && !artist.isEmpty()
                            ? artist : albumArtist);
            String lyric = resolveMusicLyric(title, subtitle,
                    artist, albumArtist, notifTitle);
            String lyricSrc = "player";
            if (lyric == null || lyric.isEmpty()) {
                lyric = netLyricForCurrentPosition(notifTitle,
                        artist);
                lyricSrc = "net:" + this.netLyricSource;
                if ((lyric == null || lyric.isEmpty())
                        && notifTitle != null
                        && !notifTitle.isEmpty()) {
                    maybeFetchNetworkLyrics(notifTitle, artist,
                            duration);
                }
            }
            if ((lyric == null || lyric.isEmpty())
                    && notifTitle != null
                    && !notifTitle.isEmpty()
                    && !this.netLyricFetching
                    && this.netLyricFetchingFor != null
                    && this.netLyricFetchingFor.equals(
                            notifTitle + "\u0000" + (artist == null
                                    ? "" : artist))) {
                lyric = "找不到当前歌词";
                lyricSrc = "none";
            }
            if (lyric == null || lyric.isEmpty()
                    || lyric.equals(this.lastLyricSent)) {
                return;
            }
            this.lastLyricSent = lyric;
            FileLog.i("Lyric line src=" + lyricSrc + " -> "
                    + lyric);
            Intent intent = new Intent(ACTION_LYRIC);
            intent.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
            intent.putExtra("key", this.musicKey);
            intent.putExtra("lyrics", lyric);
            intent.putExtra("lyricSrc", lyricSrc);
            try {
                sendBroadcast(intent);
            } catch (Throwable th) {
            }
        } catch (Throwable th) {
        }
    }

    private static boolean isLyricCandidate(String str, String str2, String str3, String str4) {
        if (str == null) {
            return false;
        }
        try {
            String trim = str.trim();
            if (trim.isEmpty() || isCreditOrLyricTitle(trim) || isStatusMessage(trim) || isCopyrightNotice(trim)) {
                return false;
            }
            if (str2 != null && !str2.isEmpty() && (trim.equals(str2) || trim.startsWith(str2 + " - ") || trim.endsWith(" - " + str2) || trim.startsWith(str2 + "：") || trim.endsWith("：" + str2) || trim.startsWith(str2 + " – ") || trim.endsWith(" – " + str2))) {
                return false;
            }
            if (str3 != null && !str3.isEmpty() && (trim.equals(str3) || trim.equals(str2 + " - " + str3) || trim.equals(str3 + " - " + str2) || trim.equals(str2 + "：" + str3) || trim.equals(str3 + "：" + str2) || trim.equals(str2 + " – " + str3) || trim.equals(str3 + " – " + str2) || trim.startsWith(str3 + " - ") || trim.startsWith(str3 + " – ") || trim.startsWith(str3 + "："))) {
                return false;
            }
            if (str4 != null && !str4.isEmpty() && trim.equals(str4)) {
                return false;
            }
            if (str2 == null || str2.isEmpty()) {
                return true;
            }
            String replaceAll = trim.replaceAll("\\s+", "");
            String replaceAll2 = str2.replaceAll("\\s+", "");
            if (!replaceAll2.isEmpty() && (replaceAll.equals(replaceAll2) || replaceAll.startsWith(replaceAll2 + "-") || replaceAll.startsWith(replaceAll2 + "："))) {
                return false;
            }
            if (str3 == null || str3.isEmpty()) {
                return true;
            }
            String replaceAll3 = str3.replaceAll("\\s+", "");
            if (replaceAll3.isEmpty() || !replaceAll.contains(replaceAll2)) {
                return true;
            }
            return !replaceAll.contains(replaceAll3);
        } catch (Throwable th) {
            return false;
        }
    }

    private static boolean isCreditOrLyricTitle(String str) {
        if (str == null) {
            return false;
        }
        String trim = str.trim();
        for (String str2 : new String[]{"词：", "曲：", "词:", "曲:", "作词", "作曲", "编曲", "演唱", "原唱", "词曲", "作词：", "作曲：", "编曲：", "演唱：", "原唱：", "制作", "混音", "母带", "监制", "出品", "发行", "制作：", "混音：", "母带：", "监制：", "出品：", "发行："}) {
            if (trim.startsWith(str2)) {
                return true;
            }
        }
        String lowerCase = trim.toLowerCase(Locale.ROOT);
        for (String str3 : new String[]{"lyrics by", "lyric by", "lyrics:", "lyric:", "written by", "composed by", "music by", "words by", "arranged by", "produced by", "mixed by", "mastered by"}) {
            if (lowerCase.startsWith(str3)) {
                return true;
            }
        }
        return false;
    }

    private void updateLyricCandidates(Notification notification, boolean z) {
        String str = null;
        String str2 = null;
        String str3 = null;
        if (notification != null) {
            try {
                if (notification.extras != null) {
                    CharSequence charSequence = notification.extras.getCharSequence("android.text");
                    if (charSequence != null) {
                        str = charSequence.toString().trim();
                    }
                    CharSequence charSequence2 = notification.extras.getCharSequence("android.bigText");
                    if (charSequence2 != null) {
                        str2 = charSequence2.toString().trim();
                    }
                }
            } catch (Throwable th) {
                return;
            }
        }
        if (notification != null && notification.tickerText != null) {
            str3 = notification.tickerText.toString().trim();
        }
        if (z) {
            if (str != null && !str.isEmpty()) {
                this.currentLyricText = str;
            }
            if (str2 != null && !str2.isEmpty()) {
                this.currentLyricBigText = str2;
            }
            if (str3 != null && !str3.isEmpty()) {
                this.currentLyricTicker = str3;
            }
        } else {
            this.currentLyricText = str;
            this.currentLyricBigText = str2;
            this.currentLyricTicker = str3;
        }
    }

    /* JADX WARN: Code restructure failed: missing block: B:22:0x0045, code lost:
    
        updateLyricCandidates(r0.getNotification(), true);
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    private void refreshLyricCandidatesFromActive() {
        try {
            if (this.musicKey == null) {
                return;
            }
            StatusBarNotification[] activeNotifications =
                    getActiveNotifications();
            if (activeNotifications == null) {
                return;
            }
            for (StatusBarNotification sbn
                    : activeNotifications) {
                if (sbn != null && sbn.getNotification() != null
                        && this.musicKey.equals(sbn.getKey())) {
                    updateLyricCandidates(
                            sbn.getNotification(), true);
                    break;
                }
            }
        } catch (Throwable th) {
        }
    }

    private static boolean isCopyrightNotice(String str) {
        if (str == null) {
            return false;
        }
        String trim = str.trim();
        if (trim.isEmpty()) {
            return false;
        }
        return trim.contains("©") || trim.contains("℗") || trim.contains("版权") || trim.toLowerCase(Locale.ROOT).contains("copyright") || trim.startsWith("(P)") || trim.startsWith("(C)") || trim.startsWith("(p)") || trim.startsWith("(c)");
    }

    private static boolean isStatusMessage(String str) {
        if (str == null || str.isEmpty()) {
            return false;
        }
        return str.contains("列表为空") || str.contains("点击选择") || str.contains("点击播放") || str.contains("暂无") || str.contains("未播放") || str.contains("没有正在播放") || str.contains("音乐正在播放");
    }

    private static String[] parseArtistSong(String str) {
        if (str == null || str.isEmpty()) {
            return null;
        }
        int indexOf = str.indexOf(8211);
        if (indexOf < 0) {
            indexOf = str.indexOf(45);
        }
        if (indexOf < 0) {
            indexOf = str.indexOf(183);
        }
        if (indexOf <= 0 || indexOf >= str.length() - 1) {
            return null;
        }
        String trim = str.substring(0, indexOf).trim();
        String trim2 = str.substring(indexOf + 1).trim();
        if (trim.isEmpty() || trim2.isEmpty()) {
            return null;
        }
        return new String[]{trim, trim2};
    }

    private String resolveMusicLyric(String str, String str2, String str3, String str4, String str5) {
        String str6 = this.currentLyricTicker;
        String str7 = this.currentLyricText;
        String str8 = this.currentLyricBigText;
        if (str5 != null && !str5.isEmpty()) {
            this.currentNotifTitle = str5;
        }
        String str9 = null;
        String str10 = null;
        boolean z = false;
        if (str2 != null && !str2.isEmpty() && str2.contains("-")) {
            int indexOf = str2.indexOf(45);
            String trim = str2.substring(0, indexOf).trim();
            String trim2 = str2.substring(indexOf + 1).trim();
            if (!trim.isEmpty() && !trim2.isEmpty()) {
                str9 = trim;
                str10 = trim2;
            }
        }
        if (str9 == null && str3 != null && !str3.isEmpty() && str3.contains("-")) {
            int indexOf2 = str3.indexOf(45);
            String trim3 = str3.substring(0, indexOf2).trim();
            String trim4 = str3.substring(indexOf2 + 1).trim();
            if (!trim3.isEmpty() && !trim4.isEmpty()) {
                str9 = trim3;
                str10 = trim4;
                z = true;
            }
        }
        if (str9 != null && str != null && !str.isEmpty() && !str9.equals(str) && (str3 == null || !str9.equals(str3))) {
            if (str9.equals(this.currentNotifTitle) || (z ? this.lastArtistMeta != null && this.lastArtistMeta.equals(str3) && this.lastRawTitle != null && !this.lastRawTitle.equals(str) : this.lastSubtitle != null && this.lastSubtitle.equals(str2) && this.lastRawTitle != null && !this.lastRawTitle.equals(str)) || (!z && str.length() > str9.length()) || isCreditOrLyricTitle(str) || str.startsWith("女：") || str.startsWith("男：") || str.startsWith("合：") || str.startsWith("女:") || str.startsWith("男:") || (this.lastNotifTitle != null && this.lastNotifTitle.equals(this.currentNotifTitle) && this.lastRawTitle != null && !this.lastRawTitle.equals(str) && !str.equals(this.currentNotifTitle))) {
                this.swappedLayout = true;
                this.swappedSongTitle = str9;
                this.swappedArtist = str10;
            }
        }
        if (this.swappedLayout && str9 != null && this.swappedSongTitle != null && !str9.equals(this.swappedSongTitle) && str != null && str.equals(str9)) {
            this.swappedLayout = false;
            this.swappedSongTitle = null;
            this.swappedArtist = null;
        }
        this.lastSubtitle = str2;
        this.lastRawTitle = str;
        this.lastArtistMeta = str3;
        this.lastNotifTitle = this.currentNotifTitle;
        String str11 = str9 != null ? str9 : (str == null || str.isEmpty()) ? str5 : str;
        String str12 = str10 != null ? str10 : str3;
        String str13 = null;
        if (this.swappedLayout && this.swappedSongTitle != null && str != null && !str.isEmpty()) {
            str13 = str;
            str11 = this.swappedSongTitle;
            str12 = this.swappedArtist;
        }
        if (str13 != null && isLyricCandidate(str13, str11, str12, str4)) {
            return str13.trim();
        }
        if (isLyricCandidate(str6, str11, str12, str4)) {
            return str6.trim();
        }
        if (isLyricCandidate(str7, str11, str12, str4)) {
            return str7.trim();
        }
        if (isLyricCandidate(str8, str11, str12, str4)) {
            return str8.trim();
        }
        if (isLyricCandidate(str2, str11, str12, str4)) {
            return str2.trim();
        }
        if (isLyricCandidate(str, str11, str12, str4)) {
            return str.trim();
        }
        return null;
    }

    /* JADX WARN: Code restructure failed: missing block: B:28:0x005d, code lost:
    
        if (r12.equals(r10.netLyricArtist) != false) goto L24;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    private void maybeFetchNetworkLyrics(final String song,
            final String artist, final long durationMs) {
        try {
            if (!getSharedPreferences("flymebobo_features", 0)
                    .getBoolean("lyricNet", true)) {
                FileLog.i("Lyric net skip: lyricNet off song=" + song);
                return;
            }
            if (this.netLyricFetching) {
                FileLog.i("Lyric net skip: fetch in flight song=" + song);
                return;
            }
            String fetchKey = song + "\u0000" + (artist == null
                    ? "" : artist);
            if (fetchKey.equals(this.netLyricFetchingFor)) {
                FileLog.i("Lyric net skip: same key fetched song=" + song
                        + " artist=" + artist);
                return;
            }
            if (song.equals(this.netLyricSong)) {
                boolean sameArtist = (artist == null)
                        ? (this.netLyricArtist == null)
                        : artist.equals(this.netLyricArtist);
                if (sameArtist && this.netLyricTimes != null
                        && this.netLyricTimes.length > 0) {
                    FileLog.i("Lyric net skip: in-memory cached song="
                            + song);
                    return;
                }
            }
            FileLog.i("Lyric net fetch start song=" + song + " artist="
                    + artist + " dur=" + durationMs);
            this.netLyricFetching = true;
            this.netLyricFetchingFor = fetchKey;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        NotificationService.this
                                .fetchNetworkLyrics(song, artist,
                                        durationMs);
                    } catch (Throwable th) {
                    } finally {
                        NotificationService.this
                                .netLyricFetching = false;
                    }
                }
            }).start();
        } catch (Throwable th) {
        }
    }

    private static String toSimplified(String str) {
        if (str == null || str.isEmpty()) {
            return str;
        }
        for (int i = 0; i < str.length(); i++) {
            char charAt = str.charAt(i);
            if (charAt >= 12352 && charAt <= 12543) {
                return str;
            }
        }
        try {
            if (s2sTransliterator == null) {
                s2sTransliterator = Transliterator.getInstance("Traditional-Simplified");
            }
            return ((Transliterator) s2sTransliterator).transliterate(str);
        } catch (Throwable th) {
            return str;
        }
    }

    private File lyricCacheFile(String str, String str2) {
        try {
            File file = new File(getFilesDir(), "lyrics2");
            if (!file.exists()) {
                file.mkdirs();
            }
            byte[] digest = MessageDigest.getInstance("MD5").digest((str + "��" + (str2 == null ? "" : str2)).getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", Byte.valueOf(b)));
            }
            return new File(file, String.valueOf(sb) + ".lrc");
        } catch (Throwable th) {
            return null;
        }
    }

    private String readLyricCache(String str, String str2) {
        try {
            File lyricCacheFile = lyricCacheFile(str, str2);
            if (lyricCacheFile == null || !lyricCacheFile.exists() || lyricCacheFile.length() == 0) {
                return null;
            }
            lyricCacheFile.setLastModified(System.currentTimeMillis());
            BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(new FileInputStream(lyricCacheFile), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            while (true) {
                String readLine = bufferedReader.readLine();
                if (readLine == null) {
                    bufferedReader.close();
                    return sb.toString();
                }
                sb.append(readLine).append('\n');
            }
        } catch (Throwable th) {
            return null;
        }
    }

    private void writeLyricCache(String str, String str2, String str3) {
        try {
            File lyricCacheFile = lyricCacheFile(str, str2);
            if (lyricCacheFile == null) {
                return;
            }
            FileOutputStream fileOutputStream = new FileOutputStream(lyricCacheFile);
            fileOutputStream.write(str3.getBytes("UTF-8"));
            fileOutputStream.close();
            File[] listFiles = lyricCacheFile.getParentFile().listFiles();
            if (listFiles != null && listFiles.length > 200) {
                Arrays.sort(listFiles, new Comparator<File>() { // from class: com.chenan.flymebobo.NotificationService.8
                    @Override // java.util.Comparator
                    public int compare(File file, File file2) {
                        return Long.compare(file.lastModified(), file2.lastModified());
                    }
                });
                for (int i = 0; i < listFiles.length - 200; i++) {
                    try {
                        listFiles[i].delete();
                    } catch (Throwable th) {
                    }
                }
            }
        } catch (Throwable th2) {
        }
    }

    private void applyCachedLyrics(String str, String str2, String str3) {
        int indexOf;
        try {
            ArrayList arrayList = new ArrayList();
            ArrayList arrayList2 = new ArrayList();
            for (String str4 : str.split("\n")) {
                String trim = str4.trim();
                if (trim.startsWith("[") && (indexOf = trim.indexOf(93)) >= 0) {
                    String trim2 = trim.substring(1, indexOf).trim();
                    String trim3 = trim.substring(indexOf + 1).trim();
                    if (!trim3.isEmpty() && !isCreditOrLyricTitle(trim3) && !isStatusMessage(trim3) && !isCopyrightNotice(trim3)) {
                        try {
                            String[] split = trim2.split(":");
                            if (split.length == 2) {
                                arrayList.add(Long.valueOf((long) ((Long.parseLong(split[0]) * 60000L) + (Double.parseDouble(split[1]) * 1000.0d))));
                                arrayList2.add(toSimplified(trim3));
                            }
                        } catch (Throwable th) {
                        }
                    }
                }
            }
            if (arrayList.isEmpty()) {
                return;
            }
            long[] jArr = new long[arrayList.size()];
            String[] strArr = new String[arrayList2.size()];
            for (int i = 0; i < arrayList.size(); i++) {
                jArr[i] = ((Long) arrayList.get(i)).longValue();
                strArr[i] = (String) arrayList2.get(i);
            }
            this.netLyricSource = "cache";
            this.netLyricSong = str2;
            this.netLyricArtist = str3;
            this.netLyricTimes = jArr;
            this.netLyricTexts = strArr;
            this.netLyricStartTime = System.currentTimeMillis();
            refreshLyricFromActive();
        } catch (Throwable th2) {
        }
    }

    private void fetchNetworkLyrics(String str, String str2, long j) {
        // v618: 缓存覆盖度校验（wei 实测缓存只有半首）：
        // 残缓存（最后一行时间戳不足歌长 60%）不算命中，
        // 先走级联重抓；级联全败才回落残缓存凑合用。
        String cached = readLyricCache(str, str2);
        boolean cacheOk = cached != null && !cached.isEmpty();
        if (cacheOk && j > 0) {
            long lastTs = lastLrcTimestamp(cached);
            if (lastTs > 0 && lastTs < (j * 3) / 5) {
                cacheOk = false;
                FileLog.i("Lyric net cache stale song=" + str
                        + " lastTs=" + lastTs + " dur=" + j
                        + ", refetch");
            }
        }
        if (cacheOk) {
            FileLog.i("Lyric net cache hit song=" + str);
            applyCachedLyrics(cached, str, str2);
            FileLog.i("Lyric net fetch done song=" + str
                    + " result=cache");
            return;
        }
        if (tryLrclib(str, str2, j)
                || tryNeteaseLyrics(str, str2, j)
                || tryQqLyrics(str, str2, j)) {
            FileLog.i("Lyric net fetch done song=" + str + " result="
                    + this.netLyricSource);
            return;
        }
        if (cached != null && !cached.isEmpty()) {
            FileLog.i("Lyric net stale cache fallback song=" + str);
            applyCachedLyrics(cached, str, str2);
            FileLog.i("Lyric net fetch done song=" + str
                    + " result=cache");
            return;
        }
        long[] timesBeforeAi = this.netLyricTimes;
        tryAiLyrics(str, str2, j);
        boolean aiOk = this.netLyricTimes != null
                && this.netLyricTimes != timesBeforeAi
                && "ai".equals(this.netLyricSource);
        FileLog.i("Lyric net fetch done song=" + str + " result="
                + (aiOk ? "ai" : "EMPTY"));
    }

    /** v618: 一份 LRC 里最大的时间戳（毫秒），认不出
     * 回 0。给缓存/新词的覆盖度校验用。 */
    private static long lastLrcTimestamp(String lrc) {
        long max = 0;
        if (lrc == null) {
            return 0;
        }
        for (String line : lrc.split("\n")) {
            String trim = line.trim();
            if (!trim.startsWith("[")) {
                continue;
            }
            int close = trim.indexOf(93);
            if (close < 0) {
                continue;
            }
            String[] parts = trim.substring(1, close)
                    .trim().split(":");
            if (parts.length != 2) {
                continue;
            }
            try {
                long ts = (long) ((Long.parseLong(parts[0])
                        * 60000L)
                        + (Double.parseDouble(parts[1])
                                * 1000.0d));
                if (ts > max) {
                    max = ts;
                }
            } catch (Throwable th) {
            }
        }
        return max;
    }

    private static String httpGetText(String str, String str2) {
        HttpURLConnection httpURLConnection = null;
        try {
            httpURLConnection = (HttpURLConnection) new URL(str).openConnection();
            httpURLConnection.setConnectTimeout(5000);
            httpURLConnection.setReadTimeout(5000);
            httpURLConnection.setRequestMethod("GET");
            httpURLConnection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13)");
            if (str2 != null) {
                httpURLConnection.setRequestProperty("Referer", str2);
            }
            if (httpURLConnection.getResponseCode() != 200) {
                if (httpURLConnection != null) {
                    try {
                        httpURLConnection.disconnect();
                    } catch (Throwable th) {
                    }
                }
                return null;
            }
            BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(httpURLConnection.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            while (true) {
                String readLine = bufferedReader.readLine();
                if (readLine == null) {
                    break;
                }
                sb.append(readLine);
            }
            bufferedReader.close();
            String sb2 = sb.toString();
            if (httpURLConnection != null) {
                try {
                    httpURLConnection.disconnect();
                } catch (Throwable th2) {
                }
            }
            return sb2;
        } catch (Throwable th3) {
            if (httpURLConnection != null) {
                try {
                    httpURLConnection.disconnect();
                } catch (Throwable th4) {
                }
            }
            return null;
        }
    }

    private boolean applySyncedLrc(String str, long j, String str2, String str3, long j2, boolean z) {
        int indexOf;
        lastLrcReject = "";
        if (str == null) {
            lastLrcReject = "null lrc";
            return false;
        }
        try {
            if (str.isEmpty()) {
                lastLrcReject = "empty lrc";
                return false;
            }
            if (j2 > 0 && j > 0 && Math.abs(j - j2) > GROUP_WINDOW_MS) {
                lastLrcReject = "duration mismatch srcDur=" + j
                        + " songDur=" + j2;
                return false;
            }
            ArrayList arrayList = new ArrayList();
            ArrayList arrayList2 = new ArrayList();
            for (String str4 : str.split("\n")) {
                String trim = str4.trim();
                if (trim.startsWith("[") && (indexOf = trim.indexOf(93)) >= 0) {
                    String trim2 = trim.substring(1, indexOf).trim();
                    String trim3 = trim.substring(indexOf + 1).trim();
                    if (!trim3.isEmpty() && !isCreditOrLyricTitle(trim3) && !isStatusMessage(trim3) && !isCopyrightNotice(trim3)) {
                        try {
                            String[] split = trim2.split(":");
                            if (split.length == 2) {
                                arrayList.add(Long.valueOf((long) ((Long.parseLong(split[0]) * 60000L) + (Double.parseDouble(split[1]) * 1000.0d))));
                                arrayList2.add(toSimplified(trim3));
                            }
                        } catch (Throwable th) {
                        }
                    }
                }
            }
            if (arrayList.isEmpty()) {
                lastLrcReject = "no valid lines";
                return false;
            }
            if (z) {
                // v618: 覆盖度不够的词只显示、不落盘，
                //免得半首词被存成永久缓存。
                boolean coverOk = true;
                if (j2 > 0 && !arrayList.isEmpty()) {
                    long lastTs = ((Long) arrayList.get(
                            arrayList.size() - 1)).longValue();
                    if (lastTs < (j2 * 3) / 5) {
                        coverOk = false;
                    }
                }
                if (coverOk) {
                    writeLyricCache(str2, str3, str);
                }
            }
            long[] jArr = new long[arrayList.size()];
            String[] strArr = new String[arrayList2.size()];
            for (int i = 0; i < arrayList.size(); i++) {
                jArr[i] = ((Long) arrayList.get(i)).longValue();
                strArr[i] = (String) arrayList2.get(i);
            }
            this.netLyricSong = str2;
            this.netLyricArtist = str3;
            this.netLyricTimes = jArr;
            this.netLyricTexts = strArr;
            this.netLyricStartTime = System.currentTimeMillis();
            refreshLyricFromActive();
            return true;
        } catch (Throwable th2) {
            lastLrcReject = "exception " + th2.getClass().getSimpleName();
            return false;
        }
    }

    private boolean tryLrclib(String str, String str2, long j) {
        String extractJsonString;
        try {
            String str3 = "https://lrclib.net/api/get?track_name=" + URLEncoder.encode(str, "UTF-8") + "&artist_name=" + URLEncoder.encode(str2 == null ? "" : str2, "UTF-8");
            if (j > 0) {
                str3 = str3 + "&duration=" + (j / MUSIC_TICK_MS);
            }
            String httpGetText = httpGetText(str3, null);
            if (httpGetText == null) {
                FileLog.i("Lyric net lrclib fail: no http response"
                        + " song=" + str);
                return false;
            }
            if ((extractJsonString = extractJsonString(httpGetText, "syncedLyrics")) == null || extractJsonString.isEmpty()) {
                FileLog.i("Lyric net lrclib fail: no syncedLyrics"
                        + " song=" + str);
                return false;
            }
            boolean okLrc = applySyncedLrc(extractJsonString,
                    extractJsonDurationMs(httpGetText), str,
                    str2, j, true);
            if (okLrc) {
                this.netLyricSource = "lrclib";
                FileLog.i("Lyric net lrclib ok song=" + str + " lines="
                        + (this.netLyricTexts == null ? 0
                                : this.netLyricTexts.length));
            } else {
                FileLog.i("Lyric net lrclib fail: apply rejected ("
                        + lastLrcReject + ") song=" + str);
            }
            return okLrc;
        } catch (Throwable th) {
            FileLog.i("Lyric net lrclib fail: exception song=" + str);
            return false;
        }
    }

    private boolean tryNeteaseLyrics(String str, String str2, long j) {
        String httpGetText;
        JSONObject optJSONObject;
        try {
            String httpGetText2 = httpGetText("https://music.163.com/api/search/get/web?type=1&limit=5&s=" + URLEncoder.encode(str + " " + (str2 == null ? "" : str2), "UTF-8"), "https://music.163.com");
            if (httpGetText2 == null) {
                FileLog.i("Lyric net netease fail: search no http"
                        + " response song=" + str);
                return false;
            }
            JSONObject optJSONObject2 = new JSONObject(httpGetText2).optJSONObject("result");
            JSONArray optJSONArray = optJSONObject2 == null ? null : optJSONObject2.optJSONArray("songs");
            if (optJSONArray == null) {
                FileLog.i("Lyric net netease fail: no match in search"
                        + " song=" + str);
                return false;
            }
            long j2 = -1;
            long j3 = Long.MAX_VALUE;
            for (int i = 0; i < optJSONArray.length(); i++) {
                JSONObject jSONObject = optJSONArray.getJSONObject(i);
                String optString = jSONObject.optString("name", "");
                if (optString.isEmpty() || str.contains(optString) || optString.contains(str)) {
                    long optLong = jSONObject.optLong("duration", 0L);
                    long abs = (j <= 0 || optLong <= 0) ? 0L : Math.abs(optLong - j);
                    if ((j <= 0 || optLong <= 0 || abs <= GROUP_WINDOW_MS) && abs < j3) {
                        j3 = abs;
                        j2 = jSONObject.optLong("id", -1L);
                    }
                }
            }
            if (j2 < 0) {
                FileLog.i("Lyric net netease fail: no song within"
                        + " duration window song=" + str);
                return false;
            }
            if ((httpGetText = httpGetText("https://music.163.com/api/song/lyric?id=" + j2 + "&lv=1&tv=1", "https://music.163.com")) == null || (optJSONObject = new JSONObject(httpGetText).optJSONObject("lrc")) == null) {
                FileLog.i("Lyric net netease fail: lyric fetch failed"
                        + " song=" + str);
                return false;
            }
            String optString2 = optJSONObject.optString("lyric", "");
            if (optString2.isEmpty() || optString2.contains("纯音乐，请欣赏")) {
                FileLog.i("Lyric net netease fail: empty lyric or"
                        + " instrumental song=" + str);
                return false;
            }
            boolean okNe = applySyncedLrc(optString2, 0L, str,
                    str2, j, true);
            if (okNe) {
                this.netLyricSource = "netease";
                FileLog.i("Lyric net netease ok song=" + str + " lines="
                        + (this.netLyricTexts == null ? 0
                                : this.netLyricTexts.length));
            } else {
                FileLog.i("Lyric net netease fail: apply rejected ("
                        + lastLrcReject + ") song=" + str);
            }
            return okNe;
        } catch (Throwable th) {
            FileLog.i("Lyric net netease fail: exception song=" + str);
            return false;
        }
    }

    private boolean tryQqLyrics(String str, String str2, long j) {
        String httpGetText;
        try {
            String httpGetText2 = httpGetText("https://c.y.qq.com/soso/fcgi-bin/client_search_cp?format=json&n=5&w=" + URLEncoder.encode(str + " " + (str2 == null ? "" : str2), "UTF-8"), "https://y.qq.com");
            if (httpGetText2 == null) {
                FileLog.i("Lyric net qq fail: search no http response"
                        + " song=" + str);
                return false;
            }
            JSONObject optJSONObject = new JSONObject(httpGetText2).optJSONObject("data");
            JSONObject optJSONObject2 = optJSONObject == null ? null : optJSONObject.optJSONObject("song");
            JSONArray optJSONArray = optJSONObject2 == null ? null : optJSONObject2.optJSONArray("list");
            if (optJSONArray == null) {
                FileLog.i("Lyric net qq fail: no match in search song="
                        + str);
                return false;
            }
            String str3 = null;
            long j2 = Long.MAX_VALUE;
            for (int i = 0; i < optJSONArray.length(); i++) {
                JSONObject jSONObject = optJSONArray.getJSONObject(i);
                String optString = jSONObject.optString("songname", "");
                if (optString.isEmpty() || str.contains(optString) || optString.contains(str)) {
                    long optLong = jSONObject.optLong("interval", 0L) * MUSIC_TICK_MS;
                    long abs = (j <= 0 || optLong <= 0) ? 0L : Math.abs(optLong - j);
                    if ((j <= 0 || optLong <= 0 || abs <= GROUP_WINDOW_MS) && abs < j2) {
                        j2 = abs;
                        str3 = jSONObject.optString("songmid", "");
                    }
                }
            }
            if (str3 == null || str3.isEmpty()) {
                FileLog.i("Lyric net qq fail: no song within duration"
                        + " window song=" + str);
                return false;
            }
            if ((httpGetText = httpGetText("https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?format=json&nobase64=1&songmid=" + str3, "https://y.qq.com")) == null) {
                FileLog.i("Lyric net qq fail: lyric fetch failed song="
                        + str);
                return false;
            }
            String optString2 = new JSONObject(httpGetText).optString("lyric", "");
            if (optString2.isEmpty()) {
                FileLog.i("Lyric net qq fail: empty lyric song=" + str);
                return false;
            }
            boolean okQq = applySyncedLrc(optString2
                    .replace("&apos;", "'")
                    .replace("&quot;", "\"")
                    .replace("&amp;", "&")
                    .replace("&lt;", "<")
                    .replace("&gt;", ">"), 0L, str, str2, j,
                    true);
            if (okQq) {
                this.netLyricSource = "qq";
                FileLog.i("Lyric net qq ok song=" + str + " lines="
                        + (this.netLyricTexts == null ? 0
                                : this.netLyricTexts.length));
            } else {
                FileLog.i("Lyric net qq fail: apply rejected ("
                        + lastLrcReject + ") song=" + str);
            }
            return okQq;
        } catch (Throwable th) {
            FileLog.i("Lyric net qq fail: exception song=" + str);
            return false;
        }
    }

    private void tryAiLyrics(String str, String str2, long j) {
        FileLog.i("Lyric net ai start song=" + str + " artist=" + str2);
        try {
            SharedPreferences sharedPreferences = getSharedPreferences("flymebobo_ai", 0);
            String decrypt = AiKey.decrypt(sharedPreferences.getString("aiKey", ""));
            if (decrypt == null || decrypt.isEmpty()) {
                FileLog.i("Lyric net ai fail: no ai key song=" + str);
                return;
            }
            String string = sharedPreferences.getString("aiBase", "https://api.deepseek.com");
            Object string2 = sharedPreferences.getString("aiModel", "deepseek-chat");
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("model", string2);
            JSONArray jSONArray = new JSONArray();
            JSONObject jSONObject2 = new JSONObject();
            jSONObject2.put("role", "system");
            jSONObject2.put("content", "你是歌词库，只输出歌词原文。");
            jSONArray.put(jSONObject2);
            JSONObject jSONObject3 = new JSONObject();
            jSONObject3.put("role", "user");
            jSONObject3.put("content", "给出歌曲《" + str + "》（歌手：" + (str2 == null ? "" : str2) + "）的完整歌词原文。" + AiPrompts.get(this, AiPrompts.KEY_LYRIC, AiPrompts.LYRIC_DEFAULT));
            jSONArray.put(jSONObject3);
            jSONObject.put("messages", jSONArray);
            jSONObject.put("temperature", 0.2d);
            HttpURLConnection httpURLConnection = (HttpURLConnection) new URL(string + "/chat/completions").openConnection();
            httpURLConnection.setRequestMethod("POST");
            httpURLConnection.setConnectTimeout(15000);
            httpURLConnection.setReadTimeout(30000);
            httpURLConnection.setRequestProperty("Content-Type", "application/json");
            httpURLConnection.setRequestProperty("Authorization", "Bearer " + decrypt);
            httpURLConnection.setDoOutput(true);
            OutputStream outputStream = httpURLConnection.getOutputStream();
            outputStream.write(jSONObject.toString().getBytes(StandardCharsets.UTF_8));
            outputStream.close();
            int aiHttpCode = httpURLConnection.getResponseCode();
            if (aiHttpCode != 200) {
                FileLog.i("Lyric net ai fail: http " + aiHttpCode
                        + " song=" + str);
                return;
            }
            BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(httpURLConnection.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            while (true) {
                String readLine = bufferedReader.readLine();
                if (readLine == null) {
                    break;
                } else {
                    sb.append(readLine);
                }
            }
            bufferedReader.close();
            String string3 = new JSONObject(sb.toString()).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
            if (string3 == null || string3.contains("不知道")) {
                FileLog.i("Lyric net ai fail: model no answer song="
                        + str);
                return;
            }
            ArrayList arrayList = new ArrayList();
            for (String str3 : string3.split("\n")) {
                String trim = str3.trim();
                if (!trim.isEmpty() && !trim.startsWith("[") && !trim.startsWith("#")) {
                    arrayList.add(trim);
                }
            }
            if (arrayList.size() < 4) {
                FileLog.i("Lyric net ai fail: too few lines n="
                        + arrayList.size() + " song=" + str);
                return;
            }
            long j2 = j > 0 ? j : 240000L;
            long j3 = (j2 * 3) / 100;
            long j4 = (j2 * 94) / 100;
            StringBuilder sb2 = new StringBuilder();
            for (int i = 0; i < arrayList.size(); i++) {
                long j5 = j3 + ((j4 * i) / arrayList.size());
                long size = j5 / 60000;
                double d = (j5 % 60000) / 1000.0d;
                sb2.append('[').append(size < 10 ? "0" : "").append(size).append(':').append(d < 10.0d ? "0" : "").append(String.format(Locale.US, "%.2f", Double.valueOf(d))).append(']').append((String) arrayList.get(i)).append('\n');
            }
            if (applySyncedLrc(sb2.toString(), 0L, str, str2, 0L, false)) {
                this.netLyricSource = "ai";
                FileLog.i("Lyric net ai ok song=" + str + " lines="
                        + arrayList.size());
            } else {
                FileLog.i("Lyric net ai fail: apply rejected ("
                        + lastLrcReject + ") song=" + str);
            }
        } catch (Throwable th) {
            FileLog.i("Lyric net ai fail: exception song=" + str);
        }
    }

    private static long extractJsonDurationMs(String str) {
        char charAt;
        try {
            int indexOf = str.indexOf("\"duration\":");
            if (indexOf < 0) {
                return -1L;
            }
            int length = indexOf + "\"duration\":".length();
            int i = length;
            while (i < str.length() && (((charAt = str.charAt(i)) >= '0' && charAt <= '9') || charAt == '.' || charAt == '-')) {
                i++;
            }
            if (i <= length) {
                return -1L;
            }
            double parseDouble = Double.parseDouble(str.substring(length, i));
            if (parseDouble <= 0.0d) {
                return -1L;
            }
            return (long) (parseDouble * 1000.0d);
        } catch (Throwable th) {
            return -1L;
        }
    }

    private static String extractJsonString(String str, String str2) {
        try {
            String str3 = "\"" + str2 + "\":\"";
            int indexOf = str.indexOf(str3);
            if (indexOf < 0) {
                return null;
            }
            int length = indexOf + str3.length();
            StringBuilder sb = new StringBuilder();
            int i = length;
            while (i < str.length()) {
                char charAt = str.charAt(i);
                if (charAt == '\\' && i + 1 < str.length()) {
                    char charAt2 = str.charAt(i + 1);
                    if (charAt2 == 'n') {
                        sb.append('\n');
                    } else if (charAt2 == 't') {
                        sb.append('\t');
                    } else if (charAt2 == 'r') {
                        sb.append('\r');
                    } else if (charAt2 != 'u' || i + 5 >= str.length()) {
                        sb.append(charAt2);
                    } else {
                        sb.append((char) Integer.parseInt(str.substring(i + 2, i + 6), 16));
                        i += 4;
                    }
                    i++;
                } else {
                    if (charAt == '\"') {
                        return sb.toString();
                    }
                    sb.append(charAt);
                }
                i++;
            }
            return null;
        } catch (Throwable th) {
            return null;
        }
    }

    private String netLyricForCurrentPosition(String str, String str2) {
        try {
            if (this.netLyricTimes == null || this.netLyricTexts == null || this.netLyricTimes.length == 0 || str == null || !str.equals(this.netLyricSong)) {
                return null;
            }
            long j = -1;
            if (this.musicController != null) {
                try {
                    PlaybackState playbackState = this.musicController.getPlaybackState();
                    if (playbackState != null) {
                        j = playbackState.getPosition();
                    }
                } catch (Throwable th) {
                }
            }
            if (j < 0) {
                if (this.netLyricStartTime <= 0) {
                    return this.netLyricTexts[0];
                }
                j = System.currentTimeMillis() - this.netLyricStartTime;
            }
            String str3 = null;
            for (int i = 0; i < this.netLyricTimes.length && this.netLyricTimes[i] <= j; i++) {
                str3 = this.netLyricTexts[i];
            }
            return str3 != null ? str3 : this.netLyricTexts[0];
        } catch (Throwable th2) {
            return null;
        }
    }

    private static int[] readProgressFromRemoteViews(Notification notification) {
        try {
            RemoteViews remoteViews = notification.contentView;
            if (remoteViews == null) {
                remoteViews = notification.bigContentView;
            }
            if (remoteViews == null) {
                return null;
            }
            Field declaredField = RemoteViews.class.getDeclaredField("mActions");
            declaredField.setAccessible(true);
            ArrayList arrayList = (ArrayList) declaredField.get(remoteViews);
            if (arrayList == null) {
                return null;
            }
            int i = -1;
            int i2 = -1;
            Iterator it = arrayList.iterator();
            while (it.hasNext()) {
                Object next = it.next();
                if (next != null) {
                    Class<?> cls = next.getClass();
                    if (cls.getSimpleName().equals("ReflectionAction")) {
                        Field declaredField2 = cls.getDeclaredField("methodName");
                        declaredField2.setAccessible(true);
                        String str = (String) declaredField2.get(next);
                        Field declaredField3 = cls.getDeclaredField("value");
                        declaredField3.setAccessible(true);
                        Object obj = declaredField3.get(next);
                        if ("setMax".equals(str) && (obj instanceof Number)) {
                            i = ((Number) obj).intValue();
                        } else if ("setProgress".equals(str) && (obj instanceof Number)) {
                            i2 = ((Number) obj).intValue();
                        }
                    }
                }
            }
            if (i <= 0 || i2 < 0) {
                return null;
            }
            return new int[]{i2, i};
        } catch (Throwable th) {
            return null;
        }
    }

    private static int parseProgressPercent(String str) {
        if (str == null || str.isEmpty()) {
            return -1;
        }
        try {
            Matcher matcher = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*%").matcher(str);
            if (matcher.find()) {
                float parseFloat = Float.parseFloat(matcher.group(1));
                if (parseFloat >= 0.0f && parseFloat <= 100.0f) {
                    return Math.round(parseFloat);
                }
            }
            Matcher matcher2 = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(?:MB|KB|GB|B)?\\s*/\\s*(\\d+(?:\\.\\d+)?)\\s*(?:MB|KB|GB|B)?").matcher(str);
            if (!matcher2.find()) {
                return -1;
            }
            float parseFloat2 = Float.parseFloat(matcher2.group(1));
            float parseFloat3 = Float.parseFloat(matcher2.group(2));
            if (parseFloat3 <= 0.0f || parseFloat2 < 0.0f || parseFloat2 > parseFloat3) {
                return -1;
            }
            return Math.round((parseFloat2 * 100.0f) / parseFloat3);
        } catch (Throwable th) {
            return -1;
        }
    }

    private void sendDownloadRemove(String str) {
        if (str == null) {
            return;
        }
        try {
            Intent intent = new Intent(ACTION_DOWNLOAD_REMOVE);
            intent.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
            intent.putExtra("key", str);
            sendBroadcast(intent);
        } catch (Throwable th) {
        }
    }

    /** v987(P2): 下载状态层（懒建：主线程 Handler +
     * 广播出口）。成品帧广播与旧 tick 完全同协议
     * （ACTION_DOWNLOAD + key/title/text/pct，完成帧
     * 才带 completed），SystemUI 侧零改动；撤卡沿用
     * 上面的 sendDownloadRemove。 */
    private DownloadTracker downloadTracker() {
        if (this.downloadTracker == null) {
            this.downloadTracker = new DownloadTracker(
                    new Handler(Looper.getMainLooper()),
                    new DownloadTracker.Out() {
                        @Override
                        public void sendFrame(String key,
                                String title, String text,
                                int pct, boolean completed) {
                            NotificationService.this
                                    .sendDownloadFrame(key,
                                            title, text, pct,
                                            completed);
                        }

                        @Override
                        public void sendRemove(String key) {
                            NotificationService.this
                                    .sendDownloadRemove(key);
                        }

                        @Override
                        public java.util.Set<String> activeKeys() {
                            try {
                                StatusBarNotification[] arr =
                                        NotificationService.this
                                                .getActiveNotifications();
                                if (arr == null) {
                                    return null;
                                }
                                java.util.Set<String> keys =
                                        new java.util.HashSet<String>();
                                for (StatusBarNotification sbn : arr) {
                                    if (sbn != null) {
                                        keys.add(sbn.getKey());
                                    }
                                }
                                return keys;
                            } catch (Throwable th) {
                                return null;
                            }
                        }
                    });
        }
        return this.downloadTracker;
    }

    // v990(P5): 下载判定规则线上层——规则源是本项目
    // 仓库里的 download-rules.json（raw 直读），纯
    // GET、不带任何用户数据。节奏克制：监听连上后
    // 延迟 60 秒首拉、每日至多尝试一次（尝试时刻落
    // prefs，成败都算，防失败重试风暴）；拉取在独
    // 立线程，主线程零等待。应用门槛在
    // DownloadSignal.applyRulesJson（解析成功 + 关
    // 键词组非空 + 版本不低于现行），过了门才落盘
    // 到外部专属目录供 SystemUI 侧同步（两边同一
    // 份规则）。回退路径：拉取失败/被拒 → 现行规则
    // 不动；冷启时 DownloadSignal 首读自动应用上次
    // 落盘的缓存；缓存也没有 → 内置默认规则。
    private static final String DL_RULES_URL =
            "https://raw.githubusercontent.com/1enmon/flymebobo-next/main/download-rules.json";
    private static final long DL_RULES_DAY_MS = 24L * 60 * 60 * 1000;
    private boolean dlRulesFetchStarted;

    private void maybeFetchDownloadRules() {
        synchronized (this) {
            if (this.dlRulesFetchStarted) {
                return;
            }
            this.dlRulesFetchStarted = true;
        }
        try {
            long lastTry = getSharedPreferences(
                    "dl_rules_meta", 0).getLong("last_try", 0L);
            if (System.currentTimeMillis() - lastTry
                    < DL_RULES_DAY_MS) {
                return;
            }
        } catch (Throwable ignored) {
        }
        new Handler(Looper.getMainLooper()).postDelayed(
                new Runnable() {
                    @Override
                    public void run() {
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                fetchDownloadRules();
                            }
                        }, "DlRulesFetch").start();
                    }
                }, 60000L);
    }

    private void fetchDownloadRules() {
        try {
            getSharedPreferences("dl_rules_meta", 0).edit()
                    .putLong("last_try",
                            System.currentTimeMillis())
                    .apply();
        } catch (Throwable ignored) {
        }
        String body = null;
        try {
            java.net.HttpURLConnection conn =
                    (java.net.HttpURLConnection) new java.net.URL(
                            DL_RULES_URL).openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestMethod("GET");
            if (conn.getResponseCode() == 200) {
                java.io.InputStream in = conn.getInputStream();
                java.io.ByteArrayOutputStream bos =
                        new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bos.write(buf, 0, n);
                    if (bos.size() > 64 * 1024) {
                        break;
                    }
                }
                in.close();
                body = new String(bos.toByteArray(), "UTF-8");
            }
            conn.disconnect();
        } catch (Throwable ignored) {
        }
        if (body == null) {
            FileLog.i("DlRules fetch failed, keep current v"
                    + DownloadSignal.rulesVersion());
            return;
        }
        if (!DownloadSignal.applyRulesJson(body)) {
            FileLog.i("DlRules fetched but rejected"
                    + " (bad or not newer), keep v"
                    + DownloadSignal.rulesVersion());
            return;
        }
        try {
            java.io.File f = new java.io.File(
                    DownloadSignal.RULES_CACHE_PATH);
            java.io.File parent = f.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            java.io.File tmp = new java.io.File(parent,
                    f.getName() + ".tmp");
            java.io.FileOutputStream out =
                    new java.io.FileOutputStream(tmp);
            out.write(body.getBytes("UTF-8"));
            out.flush();
            out.close();
            if (!tmp.renameTo(f)) {
                java.io.FileOutputStream out2 =
                        new java.io.FileOutputStream(f);
                out2.write(body.getBytes("UTF-8"));
                out2.flush();
                out2.close();
            }
            FileLog.i("DlRules updated -> v"
                    + DownloadSignal.rulesVersion());
        } catch (Throwable th) {
            FileLog.i("DlRules applied v"
                    + DownloadSignal.rulesVersion()
                    + " but cache write failed");
        }
    }

    private void sendDownloadFrame(String key, String title,
            String text, int pct, boolean completed) {
        try {
            Intent intent = new Intent(ACTION_DOWNLOAD);
            intent.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
            intent.putExtra("key", key);
            intent.putExtra("title", title);
            intent.putExtra("text", text);
            intent.putExtra("pct", pct);
            if (completed) {
                intent.putExtra("completed", true);
            }
            sendBroadcast(intent);
        } catch (Throwable th) {
        }
    }

    private void teardownMusicListener() {
        stopLyricPoll();
        if (this.musicController != null && this.musicCallback != null) {
            try {
                this.musicController.unregisterCallback(this.musicCallback);
            } catch (Throwable th) {
            }
        }
        this.musicCallback = null;
        this.lastLyricSent = null;
    }

    private void teardownMusicSession() {
        teardownMusicListener();
        stopMusicTick();
        this.musicController = null;
        this.currentMusicTitle = null;
        this.currentMusicArtist = null;
        this.currentMusicNotifKey = null;
        this.currentMusicDurationMs = -1L;
        this.lastBroadcastPositionMs = -1L;
        this.lastBroadcastTitle = null;
        this.lastBroadcastArtist = null;
        this.lastBroadcastRawArtist = null;
        this.lastBroadcastArtTitle = null;
        this.lastBroadcastDuration = -1L;
    }

    private void handleMusicControl(String str, long j) {
        // v1280: "play" 且无控制器时——面板直按已先拉
        // 起 App，这里再主动查一次它的 session（冷启
        // 动无通知、无 token 时的兜底；目标包取最近放
        // 歌的 App）。其余命令不动。
        // v1284: 仍无控制器时改回前台拉起（wei
        // 2026-12-16 07:44 定「改成前台唤醒播放吧」；
        // v1281/v1283 的后台播放键已撤——dispatch 会
        // 发给最后播过音的 App，可能唤醒视频 App）。
        // 目标包是卡上的 / 最近放歌的那家（pickMusicPkg
        // 定的那家），不是写死的某一家。
        if ("play".equals(str)
                && this.musicController == null) {
            String lastPkg = "";
            try {
                recoPlayAttachLogged = false;
                // v1351: 只认音乐 App——账里是非音乐
                // 包名（毒值）时当空处理，不拉它起来。
                lastPkg = RecoCard.readLastMusicPkg(this);
                attachMusicSessionFor(lastPkg);
            } catch (Throwable ignored) {
            }
            if (this.musicController == null
                    && lastPkg != null
                    && !lastPkg.isEmpty()) {
                launchRecoAppFg(lastPkg, "musicControl");
            }
        }
        if (str == null || this.musicController == null) {
            return;
        }
        try {
            MediaController.TransportControls transportControls = this.musicController.getTransportControls();
            if (transportControls == null) {
                return;
            }
            if ("toggle".equals(str)) {
                PlaybackState playbackState = this.musicController.getPlaybackState();
                if (playbackState != null && playbackState.getState() == 3) {
                    transportControls.pause();
                } else {
                    transportControls.play();
                }
            } else if ("play".equals(str)) {
                // v1278: 推荐歌卡面板侧直接放——Session
                // 已在且是目标 App 时直接按播放；已在放
                // 再按一次无害（transportControls.play
                // 对播放中是空操作），不做 toggle（会误
                // 暂停）。
                transportControls.play();
            } else if ("pause".equals(str)) {
                // v865: 音乐卡关机专用——只暂停、不切
                // 换（toggle 在状态漂移时会误成播放）。
                transportControls.pause();
            } else if ("next".equals(str)) {
                transportControls.skipToNext();
            } else if ("prev".equals(str)) {
                transportControls.skipToPrevious();
            } else if ("favorite".equals(str)) {
                try {
                    boolean readHeartRating = readHeartRating();
                    transportControls.setRating(Rating.newHeartRating(!readHeartRating));
                    this.pendingFavorite = Boolean.valueOf(!readHeartRating);
                    this.pendingFavoriteAt = System.currentTimeMillis();
                } catch (Throwable th) {
                }
            } else if ("seek".equals(str) && j >= 0) {
                transportControls.seekTo(j);
            }
            broadcastMusicProgress();
        } catch (Throwable th2) {
        }
    }

    /** v1271: 推荐歌卡「放」的待播——拉起音乐 App
     * 后等它的 MediaSession 出现再按播放（续上次
     * 队列；指定一首歌要看它在不在该 App 的队列/
     * 最近播放里，找不到也只续队列，不谎称指定
     * 歌一定能放）。已有同包 session 且没在放就
     * 直接按；否则 1 秒一轮等 30 秒，超时放弃。
     * testTag 有值时是诊断测试：成败都回 testfb。 */
    /** v1280: 冷启动「放」无 Session 兜底（wei 2026-12-16
     * 真机确认：点「放」只打开音乐 App、不播放）——
     * musicToken 只从音乐通知里取，冷启动的 App 不发
     * 音乐通知就没有 token，tryRecoPlay 会空转 30 秒
     * 超时。主动向 MediaSessionManager 查当前活跃会
     * 话（NS 本身就是 NotificationListenerService，
     * 用自己的 ComponentName 调）：找到目标包的
     * session 就取 token 再走 ensureMusicController；
     * 查不到就是查不到，日志如实记、超时照旧报失败，
     * 绝不谎报成功。只在 musicController 为空时调，
     * 不碰已有控制器；查不到不改 token。 */
    private void attachMusicSessionFor(String pkg) {
        try {
            if (pkg == null || pkg.isEmpty()) {
                return;
            }
            android.media.session.MediaSessionManager msm =
                    (android.media.session.MediaSessionManager)
                            getSystemService(
                                    android.content.Context
                                            .MEDIA_SESSION_SERVICE);
            if (msm == null) {
                return;
            }
            java.util.List<android.media.session
                    .MediaController> sessions = null;
            try {
                sessions = msm.getActiveSessions(
                        new ComponentName(this,
                                NotificationService.class));
            } catch (Throwable t) {
                FileLog.i("RecoPlay activeSessions fail " + t);
                return;
            }
            int n = sessions == null ? 0 : sessions.size();
            boolean first = !recoPlayAttachLogged;
            if (first) {
                recoPlayAttachLogged = true;
                FileLog.i("RecoPlay activeSessions n=" + n
                        + " want=" + pkg);
            }
            if (sessions == null) {
                if (first) {
                    FileLog.i("RecoPlay session none want="
                            + pkg);
                }
                return;
            }
            for (android.media.session.MediaController c
                    : sessions) {
                if (c == null) {
                    continue;
                }
                String curPkg = null;
                try {
                    curPkg = c.getPackageName();
                } catch (Throwable ignored) {
                }
                if (!pkg.equals(curPkg)) {
                    continue;
                }
                android.media.session.MediaSession.Token
                        token = null;
                try {
                    token = c.getSessionToken();
                } catch (Throwable ignored) {
                }
                if (token == null) {
                    continue;
                }
                FileLog.i("RecoPlay session found pkg="
                        + pkg);
                this.musicToken = token;
                // 通知键未知（不是从通知来的）：置空，
                // 歌词跟随等要 key 的口径各自守空，下一
                // 条媒体通知来了再配对。
                this.musicKey = null;
                // 只建控制器、不调 ensureMusicController：
                // 后者会反调 tryRecoPlay，调用方正
                // 在 tryRecoPlay 里（内外两层会重复按
                // 播放、甚至把 recoPlayPkg 置空后又读
                // 它）；外层 tryRecoPlay 建好后会接着
                // 走包名校验、按播放。
                try {
                    if (this.musicController == null) {
                        this.musicController =
                                new MediaController(this,
                                        this.musicToken);
                    }
                    startMusicTick();
                } catch (Throwable ignored) {
                }
                return;
            }
            if (first) {
                FileLog.i("RecoPlay session none want="
                        + pkg);
            }
        } catch (Throwable t) {
            FileLog.i("RecoPlay attach fail " + t);
        }
    }

    /** v1284: 后台播放已撤（wei 2026-12-16
     * 07:44 定「算了改成前台唤醒播放吧」）。
     * v1281 的显式媒体按钮广播被 AMS
     * 静默丢掉；v1283 的系统派发走共享路由，
     * 只发给「最后播过音的 App」、不指名包；音乐
     * 和视频都建 MediaSession，上次播的是
     * 视频的话 PLAY 键会先到视频 App 那边去
     * ——这就是 wei 担心的「会不会唤醒视频
     * 的」，所以 dispatch 这条路整段删掉、不
     * 留作兜底。本版唯一的起播路是前台
     * 拉起：按卡上的包名（pickMusicPkg 定的那家，
     * 五家认识的音乐 App 都走同一条路）直接
     * 拉起，只能唤醒指定的音乐 App，唤不醒
     * 视频。拉起后等 Session 出现再按播放（见
     * armRecoPlay / tryRecoPlay）。「强行停止」过的 App
     * 收不到任何唤醒，那档只能他手动打开
     * 一次；从最近任务划掉不算强停。 */
    private boolean launchRecoAppFg(String pkg, String via) {
        if (pkg == null || pkg.isEmpty()) {
            return false;
        }
        boolean ok = false;
        try {
            android.content.Intent it = getPackageManager()
                    .getLaunchIntentForPackage(pkg);
            if (it != null) {
                it.addFlags(android.content.Intent
                        .FLAG_ACTIVITY_NEW_TASK);
                // v1345: NS 侧兜底补拉也跟 miniwindow 设
                // 置走（wei 2026-12-19 20:20 定「全部统
                // 一」；MiniWindow.startActivity 是静态
                // 工具、任一进程都能调，内部失败回落裸
                // 拉起；FLAG_ACTIVITY_NEW_TASK 仍保留，
                // 与 v1284 断言一致）。
                ok = MiniWindow.startActivity(this, it, pkg,
                        FeatureFlags.miniwindow);
            }
        } catch (Throwable t) {
            FileLog.i("RecoPlay fgLaunch fail pkg="
                    + pkg + " via=" + via + " " + t);
        }
        FileLog.i("RecoPlay fgLaunch pkg=" + pkg
                + " ok=" + ok + " via=" + via
                + " mini=" + FeatureFlags.miniwindow);
        return ok;
    }

    /** v1284: 目标包是否在前台（它的
     * Activity 是否在屏幕上）。拉起发出
     * 去不代表 App 真到了前台，用这个校
     * 验，日志如实记。 */
    private boolean isPkgForeground(String pkg) {
        if (pkg == null || pkg.isEmpty()) {
            return false;
        }
        try {
            android.app.ActivityManager am =
                    (android.app.ActivityManager)
                            getSystemService(
                                    android.content.Context
                                            .ACTIVITY_SERVICE);
            if (am == null) return false;
            java.util.List<android.app.ActivityManager
                    .RunningAppProcessInfo> ps =
                    am.getRunningAppProcesses();
            if (ps == null) return false;
            for (android.app.ActivityManager
                    .RunningAppProcessInfo p : ps) {
                if (pkg.equals(p.processName)
                        && p.importance
                        == android.app.ActivityManager
                        .RunningAppProcessInfo
                        .IMPORTANCE_FOREGROUND) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private void armRecoPlay(String pkg, String song) {
        try {
            if (pkg == null || pkg.isEmpty()) {
                FileLog.i("RecoPlay skip: no pkg");
                return;
            }
            this.recoPlayPkg = pkg;
            this.recoPlaySong = song == null ? "" : song;
            this.recoPlayUntil = System.currentTimeMillis()
                    + 30000L;
            this.recoPlayWaitLogged = false;
            this.recoPlayAttachLogged = false;
            this.recoPlayLastMismatch = null;
            this.recoPlayFgRetrySent = false;
            this.recoPlayFgSeen = false;
            FileLog.i("RecoPlay armed pkg=" + pkg
                    + " song=" + this.recoPlaySong);
            if (tryRecoPlay()) {
                return;
            }
            // v1284: 首轮无可用 Session——前台拉起
            // 目标 App（面板/App 侧正常已拉过，这里
            // 是 NS 侧的兜底补拉；后台播放已撤，不再
            // 发任何播放键），再进 30 秒轮询等它的
            // Session 出现；5 秒仍不在前台补拉一次
            // 见轮询。目标包是卡上的那家，不写死。
            launchRecoAppFg(pkg, "ns-arm");
            boolean fg = isPkgForeground(pkg);
            if (fg) {
                this.recoPlayFgSeen = true;
            }
            FileLog.i("RecoPlay fgCheck pkg=" + pkg
                    + " fg=" + fg + " afterMs=0");
            ensureRecoPlayPoll();
        } catch (Throwable t) {
            FileLog.i("RecoPlay arm fail " + t);
        }
    }

    /** v1272: 待播轮询排期：1 秒一轮，直到
     * tryRecoPlay 成或到截止时间。v1284: 30 秒；
     * 5 秒仍不在前台补拉一次（只补一次），超时
     * 如实报（App 已打开但没出播放状态 / App
     * 没能打开到前台），不静默失败。 */
    private void ensureRecoPlayPoll() {
        if (this.recoPlayHandler == null) {
            this.recoPlayHandler = new android.os
                    .Handler(android.os.Looper
                            .getMainLooper());
        }
        if (this.recoPlayRunnable == null) {
            this.recoPlayRunnable = new Runnable() {
                @Override
                public void run() {
                    try {
                        if (!tryRecoPlay()
                                && System
                                        .currentTimeMillis()
                                        < recoPlayUntil) {
                            // v1284: 5 秒仍无 Session——
                            // 先验前台：App 到前台了只
                            // 是 Session 还没来，就继续
                            // 等；App 还不在前台，补拉
                            // 一次（只补一次；冷启动建
                            // 进程慢、或首轮拉起被系统
                            // 拦住时兜底）。
                            if (!recoPlayFgRetrySent
                                    && System.currentTimeMillis()
                                            - (recoPlayUntil
                                            - 30000L)
                                            >= 5000L) {
                                recoPlayFgRetrySent = true;
                                boolean fg =
                                        isPkgForeground(
                                                recoPlayPkg);
                                if (fg) {
                                    recoPlayFgSeen = true;
                                }
                                FileLog.i("RecoPlay fgCheck"
                                        + " pkg="
                                        + recoPlayPkg
                                        + " fg=" + fg
                                        + " afterMs=5000");
                                if (!fg) {
                                    launchRecoAppFg(
                                            recoPlayPkg,
                                            "ns-retry");
                                }
                            }
                            if (recoPlayHandler != null) {
                                recoPlayHandler
                                        .postDelayed(
                                                recoPlayRunnable,
                                                1000L);
                            }
                        } else if (recoPlayPkg != null) {
                            boolean fg =
                                    isPkgForeground(
                                            recoPlayPkg);
                            if (fg) {
                                recoPlayFgSeen = true;
                            }
                            FileLog.i("RecoPlay timeout"
                                    + " pkg="
                                    + recoPlayPkg
                                    + " fg=" + fg);
                            reportRecoPlayResult(false,
                                    fg
                                    ? "没放成：App 已打开"
                                    + "但 30 秒内没出播放状态"
                                    + "（可手动按播放）"
                                    : "没放成：App 没能打开"
                                    + "到前台，30 秒内没等到"
                                    + RecoCard
                                            .appDisplayName(
                                                    recoPlayPkg)
                                    + "的播放状态");
                            recoPlayPkg = null;
                            recoPlaySong = "";
                        }
                    } catch (Throwable t) {
                        FileLog.i("RecoPlay poll fail "
                                + t);
                    }
                }
            };
        }
        this.recoPlayHandler.postDelayed(
                this.recoPlayRunnable, 1000L);
    }

    /** v1271: 待播轮询——同包 session 在且没在放
     * 就按播放；已在放也算成（不用再按）。返回
     * true = 已成或已在放，待播结束。 */
    private boolean tryRecoPlay() {
        try {
            if (recoPlayPkg == null) return true;
            if (musicController == null) {
                // v1280: 冷启动无 Session——主动查一次活
                // 跃会话再判（查不到就照旧等 30 秒超时）。
                attachMusicSessionFor(recoPlayPkg);
            }
            if (musicController == null) {
                // v1277: 等 Session 首轮记一行（之
                // 后不再刷屏）——冷启动拉起的音乐 App
                // 没发媒体通知就没有 Session，30 秒
                // 轮询会在这里空转到超时。
                if (!recoPlayWaitLogged) {
                    recoPlayWaitLogged = true;
                    FileLog.i("RecoPlay wait controller="
                            + "null want=" + recoPlayPkg
                            + " song=" + recoPlaySong);
                }
                return false;
            }
            String cur = null;
            try {
                cur = musicController.getPackageName();
            } catch (Throwable ignored) {
            }
            if (!recoPlayPkg.equals(cur)) {
                // v1277: 包名不匹配也记一行（同一
                // 个错包只记一次，换了包再记）。
                String curKey =
                        cur == null ? "null" : cur;
                if (!curKey.equals(
                        recoPlayLastMismatch)) {
                    recoPlayLastMismatch = curKey;
                    FileLog.i("RecoPlay wait controller="
                            + curKey + " want="
                            + recoPlayPkg
                            + " song=" + recoPlaySong);
                }
                return false;
            }
            android.media.session.PlaybackState st =
                    musicController.getPlaybackState();
            if (st != null && st.getState()
                    == android.media.session
                            .PlaybackState.STATE_PLAYING) {
                FileLog.i("RecoPlay already playing pkg="
                        + recoPlayPkg);
                reportRecoPlayResult(true,
                        "已在放："
                        + (recoPlaySong.isEmpty()
                                ? "音乐 App 已在播放"
                                : "正在放「" + recoPlaySong
                                        + "」（续队列）"));
                recoPlayPkg = null;
                recoPlaySong = "";
                return true;
            }
            android.media.session.MediaController
                    .TransportControls tc = musicController
                            .getTransportControls();
            if (tc == null) return false;
            tc.play();
            FileLog.i("RecoPlay pressed play pkg="
                    + recoPlayPkg + " song=" + recoPlaySong);
            reportRecoPlayResult(true,
                    "已拉起"
                    + RecoCard.appDisplayName(recoPlayPkg)
                    + "并按播放"
                    + (recoPlaySong.isEmpty() ? ""
                            : "「" + recoPlaySong + "」")
                    + "（续上次队列）");
            recoPlayPkg = null;
            recoPlaySong = "";
            return true;
        } catch (Throwable t) {
            FileLog.i("RecoPlay try fail " + t);
            return false;
        }
    }

    /** v1273: 待播结果只记日志——诊断测试不再
     * 走后台路（落点是面板上的卡），没人再等
     * 这个结果回 testfb。 */
    private void reportRecoPlayResult(boolean ok,
            String detail) {
        try {
            FileLog.i("RecoPlay result ok=" + ok
                    + " " + detail);
        } catch (Throwable t) {
            FileLog.i("RecoPlay report fail " + t);
        }
    }

    private void startMusicTick() {
        try {
            stopMusicTick();
            if (this.musicTickHandler == null) {
                this.musicTickHandler = new Handler(Looper.getMainLooper());
            }
            this.musicTickRunnable = new Runnable() { // from class: com.chenan.flymebobo.NotificationService.10
                @Override // java.lang.Runnable
                public void run() {
                    try {
                        NotificationService.this.broadcastMusicProgress();
                    } catch (Throwable th) {
                    }
                    try {
                        if (NotificationService.this.musicController != null && NotificationService.this.musicTickHandler != null && NotificationService.this.musicTickRunnable != null) {
                            NotificationService.this.musicTickHandler.postDelayed(NotificationService.this.musicTickRunnable, NotificationService.MUSIC_TICK_MS);
                        }
                    } catch (Throwable th2) {
                    }
                }
            };
            this.musicTickHandler.postDelayed(this.musicTickRunnable, MUSIC_TICK_MS);
        } catch (Throwable th) {
        }
    }

    private void stopMusicTick() {
        try {
            if (this.musicTickHandler != null && this.musicTickRunnable != null) {
                this.musicTickHandler.removeCallbacks(this.musicTickRunnable);
            }
        } catch (Throwable th) {
        }
        this.musicTickRunnable = null;
    }

    private boolean readHeartRating() {
        MediaMetadata metadata;
        Rating rating;
        if (this.pendingFavorite != null && System.currentTimeMillis() - this.pendingFavoriteAt < 3000) {
            return this.pendingFavorite.booleanValue();
        }
        try {
            if (this.musicController != null && (metadata = this.musicController.getMetadata()) != null && (rating = metadata.getRating("android.media.metadata.RATING")) != null && rating.isRated()) {
                if (rating.hasHeart()) {
                    return true;
                }
            }
            return false;
        } catch (Throwable th) {
            return false;
        }
    }

    private static boolean isFlymeMusicKey(String str) {
        if (str == null) {
            return false;
        }
        try {
            String[] split = str.split("\\|");
            if (split.length > 1) {
                if ("com.meizu.media.music".equals(split[1])) {
                    return true;
                }
            }
            return false;
        } catch (Throwable th) {
            return false;
        }
    }

    private static String[] resolveFlymeSessionSongArtist(String str, String str2, String str3) {
        String[] parseArtistSong;
        String str4 = null;
        String str5 = null;
        if (str != null && !str.isEmpty() && !isStatusMessage(str) && !isCreditOrLyricTitle(str)) {
            String[] parseArtistSong2 = parseArtistSong(str);
            if (parseArtistSong2 != null) {
                str4 = parseArtistSong2[0];
                str5 = parseArtistSong2[1];
            } else {
                str5 = str;
            }
        }
        if (str4 == null && str2 != null && !str2.isEmpty() && !isStatusMessage(str2) && (parseArtistSong = parseArtistSong(str2)) != null) {
            str4 = parseArtistSong[0];
            if (str5 == null) {
                String str6 = parseArtistSong[1];
                int indexOf = str6.indexOf(" - ");
                str5 = indexOf > 0 ? str6.substring(0, indexOf).trim() : str6.trim();
            }
        }
        if (str4 == null && str5 == null) {
            return null;
        }
        return new String[]{str4, str5};
    }

    private void broadcastMusicProgress() {
        String[] resolveFlymeSessionSongArtist;
        int indexOf;
        try {
            if (this.musicController == null) {
                return;
            }
            PlaybackState playbackState = this.musicController.getPlaybackState();
            MediaMetadata metadata = this.musicController.getMetadata();
            long position = playbackState != null ? playbackState.getPosition() : 0L;
            long j = -1;
            if (metadata != null) {
                j = metadata.getLong("android.media.metadata.DURATION");
            }
            boolean z = playbackState != null && playbackState.getState() == 3;
            boolean z2 = false;
            boolean z3 = false;
            if (this.pendingFavorite == null || System.currentTimeMillis() - this.pendingFavoriteAt >= 3000) {
                this.pendingFavorite = null;
                if (metadata != null) {
                    try {
                        Rating rating = metadata.getRating("android.media.metadata.RATING");
                        if (rating != null && rating.isRated()) {
                            z3 = true;
                            z2 = rating.hasHeart();
                        }
                    } catch (Throwable th) {
                    }
                }
            } else {
                z3 = true;
                z2 = this.pendingFavorite.booleanValue();
            }
            String str = null;
            String str2 = null;
            String str3 = null;
            String str4 = null;
            if (metadata != null) {
                str = metadata.getString("android.media.metadata.TITLE");
                str2 = metadata.getString("android.media.metadata.ARTIST");
                str3 = metadata.getString("android.media.metadata.DISPLAY_SUBTITLE");
                str4 = metadata.getString("android.media.metadata.ALBUM");
            }
            String str5 = null;
            String str6 = null;
            if (str3 != null && !str3.isEmpty() && (indexOf = str3.indexOf(8211)) > 0 && indexOf < str3.length() - 1) {
                String trim = str3.substring(0, indexOf).trim();
                String trim2 = str3.substring(indexOf + 1).trim();
                if (!trim.isEmpty() && !trim2.isEmpty()) {
                    str5 = trim;
                    str6 = trim2;
                }
            }
            String str7 = null;
            String str8 = null;
            if (isFlymeMusicKey(this.musicKey) && (resolveFlymeSessionSongArtist = resolveFlymeSessionSongArtist(str3, str2, str4)) != null) {
                str7 = resolveFlymeSessionSongArtist[0];
                str8 = resolveFlymeSessionSongArtist[1];
            }
            String str9 = null;
            if (str7 != null) {
                str9 = str7;
            } else if (str5 != null) {
                str9 = str5;
            } else if (isFlymeMusicKey(this.musicKey)) {
                str9 = this.lastBroadcastTitle;
            } else if (this.currentNotifTitle != null && !this.currentNotifTitle.isEmpty() && !isCreditOrLyricTitle(this.currentNotifTitle)) {
                str9 = this.currentNotifTitle;
            } else if (str != null && !str.isEmpty() && !isCreditOrLyricTitle(str)) {
                str9 = str;
            }
            if (str9 != null && this.lastBroadcastTitle != null && !str9.equals(this.lastBroadcastTitle)) {
                boolean z4 = false;
                if (str2 != null && this.lastBroadcastRawArtist != null && !str2.equals(this.lastBroadcastRawArtist)) {
                    z4 = true;
                } else if (j > 0 && this.lastBroadcastDuration > 0 && j != this.lastBroadcastDuration) {
                    z4 = true;
                } else if (position >= 0 && this.lastBroadcastPositionMs > 0 && position + 2000 < this.lastBroadcastPositionMs) {
                    z4 = true;
                }
                if (!z4 && !isFlymeMusicKey(this.musicKey) && this.currentNotifTitle != null && str9 != null && str9.equals(this.currentNotifTitle)) {
                    z4 = true;
                }
                if (!z4) {
                    str9 = this.lastBroadcastTitle;
                }
            }
            String str10 = str8 != null ? str8 : str6 != null ? str6 : (str2 == null || str2.isEmpty()) ? null : str2;
            Bitmap bitmap = null;
            boolean z5 = false;
            if (metadata != null) {
                try {
                    Bitmap bitmap2 = metadata.getBitmap("android.media.metadata.ALBUM_ART");
                    if (bitmap2 != null && (bitmap2.getWidth() > 128 || bitmap2.getHeight() > 128)) {
                        bitmap2 = Bitmap.createScaledBitmap(bitmap2, 128, 128, true);
                    }
                    bitmap = bitmap2;
                } catch (Throwable th2) {
                    bitmap = null;
                }
            }
            if (bitmap != null) {
                if (!(str9 != null ? str9 : "").equals(this.lastBroadcastArtTitle)) {
                    z5 = true;
                }
            }
            boolean z6 = (str9 == null || str9.equals(this.lastBroadcastTitle)) ? false : true;
            boolean z7 = (str10 == null || str10.equals(this.lastBroadcastArtist)) ? false : true;
            if (position != this.lastBroadcastPositionMs || z || ((z3 && z2 != this.lastBroadcastFavorite) || z6 || z7 || z5)) {
                if (z6 || position >= this.lastBroadcastPositionMs) {
                    this.lastBroadcastPositionMs = position;
                }
                if (z3) {
                    this.lastBroadcastFavorite = z2;
                }
                if (str9 != null) {
                    this.lastBroadcastTitle = str9;
                }
                if (str10 != null) {
                    this.lastBroadcastArtist = str10;
                }
                if (str2 != null) {
                    this.lastBroadcastRawArtist = str2;
                }
                if (z5) {
                    this.lastBroadcastArtTitle = str9 != null ? str9 : "";
                }
                if (j > 0) {
                    this.lastBroadcastDuration = j;
                }
                Intent intent = new Intent(ACTION_MUSIC_PROGRESS);
                intent.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
                intent.putExtra("position", position);
                intent.putExtra("duration", j);
                intent.putExtra("playing", z);
                if (str9 != null) {
                    intent.putExtra("title", str9);
                }
                if (str10 != null) {
                    intent.putExtra("artist", str10);
                }
                if (z3) {
                    intent.putExtra("favorite", z2);
                }
                if (z5 && bitmap != null) {
                    intent.putExtra("album_art", bitmap);
                }
                if (this.musicKey != null) {
                    intent.putExtra("key", this.musicKey);
                }
                sendBroadcast(intent);
            }
        } catch (Throwable th3) {
        }
    }

    /** v1025: 某应用此刻是否在收纳建议的候选名单
     *  里。规则查询按 App 进程口径现读 readAll +
     *  默认条目回退，与 AppRules.modeFor 同义。
     *  fail-open 返回 false。 */
    private boolean isSuggestCandidate(Context ctx, final String pkg) {
        try {
            if (pkg == null) {
                return false;
            }
            final java.util.Map<String, Integer> all = AppRules.readAll(ctx);
            return StoreSuggest.candidates(new StoreSuggest.ModeLookup() {
                @Override
                public int modeFor(String p) {
                    Integer v = all.get(p);
                    if (v != null) {
                        return v;
                    }
                    Integer d = all.get(AppRules.KEY_DEFAULT);
                    return d == null ? AppRules.DEFAULT : d.intValue();
                }
            }).contains(pkg);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private String appVersion() {
        try {
            PackageInfo packageInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
            return packageInfo.versionName;
        } catch (Throwable th) {
            return "unknown";
        }
    }

    // v1098: prep 发送计数（进程内静态）——只给
    // handleAiAnalyze 的发送锚当实例计数用（纯日
    // 志，不参与任何裁决）：同进程每送一套 prep
    // +1，锚里带上它与 pid，真再犯双送时能一眼分
    // 清是同进程双投递还是双进程各送一趟。
    private static final java.util.concurrent.atomic
            .AtomicInteger AI_PREP_SEND_SEQ =
            new java.util.concurrent.atomic
                    .AtomicInteger(0);

    @Override // android.service.notification.NotificationListenerService
    public void onListenerConnected() {
        FileLog.i("Listener connected, FileLog ready");
        // v922: 进程被监听拉起时看门狗也要在岗
        // （与 AppCrashGuard 并列；进程级只启一
        // 次，静态守卫防重复）。
        // v986: 带上 Context——看门狗自救（请求重绑
        // 监听 / 安排进程重启）要用。
        AppWatchdog.install(this);
        // v1020: 功耗统计当日文件预建（监听一连上
        // 就把 journal/base 空文件建好，跨日重连
        // 也能补上新一天的）。
        PowerStats.ensureTodayFiles();
        ensureMorningReceiver();
        ensureManualReceiver();
        ensureOcrAiReceiver();
        // v1313：局域网传输由下面 LanSync.start
        // 随开关启停。
        // v928: Agent 换供血配置推送器 + 借识图
        // 回包接收（与借道同路，NS 侧）。
        ensureAgentSwapPusher();
        // v1154: 自带 Key 语音桥——接 SystemUI 的合
        // 成单（Key 只在本进程解密使用）、并把非密
        // 四值同步进镜像供 SystemUI 判可用。
        OwnKeyTtsBridge.register(this);
        OwnKeyTtsBridge.syncMirror(this, "ns");
        // v1156: 语音播报委托桥——接 SystemUI 的
        // 委托单（经 CfgShare 向主设备要合成成
        // 品）、并承接主设备侧借道抓取的回执。
        PrimaryTts.register(this);
        // v975: 更新后自动收尾（版本变化才跑序
        // 列：推配置 + 重启宿主 + 重启 SystemUI；
        // 同版本只补推一次）。推送器已就位，
        // AutoSetup 的 SWAPREQ nudging 有人接。
        AutoSetup.check(this);
        // v1008: 说话组提示词旧默认比对清除（一次
        // 性，标记位在 AiPrompts 内把关），让改过
        // 的新默认在存量设备上真正生效。
        int promptCleared =
                AiPrompts.migrateSpeakingDefaults(this);
        if (promptCleared > 0) {
            FileLog.i("Prompt defaults migrated: cleared "
                    + promptCleared + " stale defaults");
        }
        // v1032: 标签体系换代的两件一次性迁移（都
        // 必须排在 migrateSpeakingDefaults 之后：
        // 共用 aiPromptDefaultsRev 标记，顺序反了说
        // 话组迁移会被版本号挡掉）——① 打标词存量
        // 与旧默认一字不差才清、自定义不动；② 本
        // 地打标词表 learned_tags 按新表一次性改写
        // （先备份再改，细节在 LearnedTags 内）。
        int tagsPromptCleared =
                AiPrompts.migrateTagsDefault(this);
        if (tagsPromptCleared > 0) {
            FileLog.i("Tags prompt default migrated:"
                    + " cleared stale default");
        }
        LearnedTags.migrateIfNeeded(this);
        // v1157: 记忆本不自动删除（wei 定）——记
        // 忆更新词存量与旧默认一字不差才清、让新
        // 默认生效；必须排在 migrateTagsDefault
        // 之后（共用 aiPromptDefaultsRev 标记）。
        int memPromptCleared =
                AiPrompts.migrateMemoryDefault(this);
        if (memPromptCleared > 0) {
            FileLog.i("Memory prompt default migrated:"
                    + " cleared stale default");
        }
        // v1248: 心语重做 + 记忆小类——七份提示词存
        // 量旧默认清键、让新默认生效；必须排在
        // migrateMemoryDefault 之后。
        int xinyuPromptCleared =
                AiPrompts.migrateXinyu1248Defaults(this);
        if (xinyuPromptCleared > 0) {
            FileLog.i("Xinyu1248 prompt defaults migrated:"
                    + " cleared " + xinyuPromptCleared);
        }
        // v1254: 10 条新功能提示词——四份提示词存
        // 量旧默认清键、让新默认生效（KEY_XINYU /
        // KEY_WORKOFF / KEY_TODO / KEY_MEMORY）；
        // 必须排在 migrateXinyu1248Defaults 之后。
        int xinyu1254PromptCleared =
                AiPrompts.migrateXinyu1254Defaults(this);
        if (xinyu1254PromptCleared > 0) {
            FileLog.i("Xinyu1254 prompt defaults migrated:"
                    + " cleared " + xinyu1254PromptCleared);
        }
        // v1280: 读全素材 + 推荐写明具体名字——12 份提示词
        // 存量旧默认清键、让新默认生效；必须排在
        // migrateXinyu1254Defaults 之后。
        int xinyu1280PromptCleared =
                AiPrompts.migrateXinyu1280Defaults(this);
        if (xinyu1280PromptCleared > 0) {
            FileLog.i("Xinyu1280 prompt defaults migrated:"
                    + " cleared " + xinyu1280PromptCleared);
        }
        // v1285: 喜好学习 + 常看 + 五大类固定——三份
        // 提示词存量旧默认清键、让新默认生效；必须
        // 排在 migrateXinyu1280Defaults 之后。
        int xinyu1285PromptCleared =
                AiPrompts.migrateXinyu1285Defaults(this);
        if (xinyu1285PromptCleared > 0) {
            FileLog.i("Xinyu1285 prompt defaults migrated:"
                    + " cleared " + xinyu1285PromptCleared);
        }
        // v1286: 记忆本与心语统一口径——三份提示词
        // 存量旧默认清键、让新默认生效；必须排在
        // migrateXinyu1285Defaults 之后。
        int xinyu1286PromptCleared =
                AiPrompts.migrateXinyu1286Defaults(this);
        if (xinyu1286PromptCleared > 0) {
            FileLog.i("Xinyu1286 prompt defaults migrated:"
                    + " cleared " + xinyu1286PromptCleared);
        }
        // v1319: 提示词同步记忆本八组 + 自我补充停了——
        // 九份提示词存量旧默认清键、让新默认生效；必须
        // 排在 migrateXinyu1286Defaults 之后。
        int xinyu1319PromptCleared =
                AiPrompts.migrateXinyu1319Defaults(this);
        if (xinyu1319PromptCleared > 0) {
            FileLog.i("Xinyu1319 prompt defaults migrated:"
                    + " cleared " + xinyu1319PromptCleared);
        }
        // v1285: 自我补充每天一次（读 usage_facts
        // 学常用 App + 30 天退场；日期标记防重复
        // 跑；开关关着不跑）。
        try {
            SelfSupplement.maybeDailyScan(this);
        } catch (Throwable ignored) {
        }
        // v1315: 自学习 AI 判定（候选队送分析通道）
        // 与习惯全量送检（一次性）——init 时各触发
        // 一次（里面有空队/已检 guard，不重复跑）。
        try {
            runSelfLearnJudge();
        } catch (Throwable ignored) {
        }
        // v1364: 账本核验——服务启动时把上轮剩下
        // 的核验队排空（里面有空队/在跑 guard）。
        try {
            runLedgerVerify();
        } catch (Throwable ignored) {
        }
        // v1330: 歌剧风格 AI 补标（信号词认不出、缓
        // 存里没有的歌/剧送分析通道补标）——init 时
        // 触发一次（里面有空队 guard，不重复跑）。
        try {
            runStyleAiTag();
        } catch (Throwable ignored) {
        }
        try {
            runHabitsAudit1315();
        } catch (Throwable ignored) {
        }
        // v1316: 记忆统一——自学习点并进记忆本＋
        // 旧记忆按八组重分（一次性，里面有已迁/
        // 已分 guard，不重复跑；审计没跑完时等
        // 审计线程收尾再接上）。
        try {
            runUnifyMigrate1316();
        } catch (Throwable ignored) {
        }
        // v1361: 同类合并一次性扫一遍（美团/美团外卖、同一首歌两条，里面有已跑 guard）＋转正间隔扫尾（到期该转的直接转正）。
        try {
            XinyuEnh.dedupeExistingOnce(this);
        } catch (Throwable ignored) {
        }
        try {
            XinyuEnh.confirmDue(this);
        } catch (Throwable ignored) {
        }
        // v990(P5): 下载判定规则线上层（延迟 + 每日
        // 至多一次的纯 GET 拉取，失败静默用现行规则）。
        maybeFetchDownloadRules();
        // v1065: 桌面图标节日同步（监听连上对一
        // 次账：跨日窗口翻篇后图标自动跟上/收回；
        // 调试切换与 App 打开时的对账在
        // MainActivity 侧）。
        FestIconSync.apply(this);
        FileLog.i("Version: " + appVersion());
        startUpdateCheck();
        try {
            Method method = Context.class.getMethod("registerReceiver", BroadcastReceiver.class, IntentFilter.class, Integer.TYPE);
            IntentFilter intentFilter = new IntentFilter();
            intentFilter.addAction(ACTION_DISMISS);
            intentFilter.addAction(ACTION_MUSIC_CONTROL);
            intentFilter.addAction(ACTION_RECO_PLAY);
            intentFilter.addAction(ACTION_SET_APP_RULE);
            intentFilter.addAction(ACTION_TAG_CORRECT);
            intentFilter.addAction(ACTION_SET_LIGHT_DOT_POS);
            intentFilter.addAction(ACTION_SET_MUSIC_SCREEN_LYRIC);
            intentFilter.addAction(ACTION_SET_VOICE_OUTLET_MANUAL);
            intentFilter.addAction(StoreSuggest.ACTION_ASKED);
            intentFilter.addAction(StoreSuggest.ACTION_BAN);
            intentFilter.addAction(ACTION_LANSYNC_ACT);
            intentFilter.addAction(ACTION_LANSYNC_TOGGLE);
            method.invoke(this, this.callControlReceiver, intentFilter, 2);
        } catch (Throwable th) {
            try {
                IntentFilter intentFilter2 = new IntentFilter();
                intentFilter2.addAction(ACTION_DISMISS);
                intentFilter2.addAction(ACTION_MUSIC_CONTROL);
                intentFilter2.addAction(ACTION_RECO_PLAY);
                intentFilter2.addAction(ACTION_SET_APP_RULE);
                intentFilter2.addAction(ACTION_TAG_CORRECT);
                intentFilter2.addAction(ACTION_SET_LIGHT_DOT_POS);
                intentFilter2.addAction(ACTION_SET_MUSIC_SCREEN_LYRIC);
                intentFilter2.addAction(ACTION_SET_VOICE_OUTLET_MANUAL);
                intentFilter2.addAction(StoreSuggest.ACTION_ASKED);
                intentFilter2.addAction(StoreSuggest.ACTION_BAN);
                intentFilter2.addAction(ACTION_LANSYNC_ACT);
                intentFilter2.addAction(ACTION_LANSYNC_TOGGLE);
                registerReceiver(this.callControlReceiver, intentFilter2);
            } catch (Throwable th2) {
            }
        }
        // v1180: 实时判定触发源接收器组（统一
        // 「触发→全查→判定」骨架的系统事件
        // 入口）：WiFi 连接状态（总开关）+ 解
        // 锁亮屏 + 蓝牙连接变化（并联触发）；
        // 基站变化走 TelephonyCallback 监听
        // （registerCellWatch）。系统广播、免
        // 导出标记；防重复注册闩罩住重连重入。
        if (!netEvtRegistered) {
            netEvtRegistered = true;
            try {
                IntentFilter netFilter =
                        new IntentFilter();
                netFilter.addAction(
                        android.net.wifi.WifiManager
                                .NETWORK_STATE_CHANGED_ACTION);
                netFilter.addAction(
                        android.content.Intent
                                .ACTION_USER_PRESENT);
                registerReceiver(netEventReceiver,
                        netFilter);
                IntentFilter btFilter =
                        new IntentFilter();
                btFilter.addAction(
                        android.bluetooth
                                .BluetoothDevice
                                .ACTION_ACL_CONNECTED);
                btFilter.addAction(
                        android.bluetooth
                                .BluetoothDevice
                                .ACTION_ACL_DISCONNECTED);
                registerReceiver(btEventReceiver,
                        btFilter);
                VoiceAnnouncer.registerCellWatch(
                        this);
                FileLog.i("Verdict fetch wifi-event"
                        + " receiver registered");
            } catch (Throwable th3) {
                FileLog.i("Verdict fetch wifi-event"
                        + " register fail " + th3);
            }
        }
        FeatureFlags.load(this);
        // v932: load 已给 NS 内存灌入 fileOrPrefs 初值，
        // 此后供血推送以内存活值为准（见 pushAgentSwapConfig）。
        agentSwapFlagsLoaded = true;
        // v1150: 配置共享的数据服务执行口——本机作
        // 主设备被从设备委托时，用本机通道与钥匙生
        // 成（执行线程由 CfgShare 置 serving 标记，
        // 本口内的 aiChatOnce/aicyAsk 不再二次委
        // 托）；通道三元组按本机 aiPrefs 现行口径解
        // 析，与常规调用方一致。
        CfgShare.aiServer = new CfgShare.AiServer() {
            @Override
            public CfgShare.AiResult serveChat(
                    String userText) {
                try {
                    android.content.SharedPreferences
                            aiPrefs =
                            NotificationService.this
                                    .getSharedPreferences(
                                            "flymebobo_ai",
                                            android.content
                                                    .Context
                                                    .MODE_PRIVATE);
                    String base = aiPrefs.getString(
                            "aiBase",
                            "https://api.deepseek.com");
                    String key = AiKey.decrypt(
                            aiPrefs.getString("aiKey",
                                    ""));
                    String model = aiPrefs.getString(
                            "aiModel", "deepseek-chat");
                    String r = NotificationService.this
                            .aiChatOnce(base, key, model,
                                    userText);
                    if (r == null) {
                        return null;
                    }
                    String prov = NotificationService
                            .this.aiProvTl.get();
                    return new CfgShare.AiResult(r,
                            prov == null ? "" : prov);
                } catch (Throwable t) {
                    return null;
                }
            }

            @Override
            public CfgShare.AiResult serveAicy(
                    String system, String user) {
                try {
                    String r = NotificationService.this
                            .aicyAsk(system, user);
                    if (r == null) {
                        return null;
                    }
                    return new CfgShare.AiResult(r,
                            "free");
                } catch (Throwable t) {
                    return null;
                }
            }
        };
        // v1081: 局域网面板同步——开关开着才启引擎
        // （关着不扫描不监听，wei 定版）。监听每次连
        // 上都核一次，start 内部防重入。
        // v1307：传输为通知同步与数据同步共用，
        // 两边任一开着就启（数据同步开关在
        // MultiSync.lanDataSync，通知同步在
        // LanSync.lanSync）。
        try {
            if (LanSync.isEnabled(this)
                    || MultiSync.isLanDataOn(this)) {
                LanSync.start(this, lanSyncSink);
            }
        } catch (Throwable ignored) {
        }
        try {
            Context.class.getMethod("registerReceiver", BroadcastReceiver.class, IntentFilter.class, Integer.TYPE).invoke(this, new BroadcastReceiver() { // from class: com.chenan.flymebobo.NotificationService.11
                @Override // android.content.BroadcastReceiver
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    FeatureFlags.set(intent.getStringExtra("key"), intent.getBooleanExtra("enabled", true));
                    // v723: NS 应用 keepOriginal 新值的验收行。
                    // v827 注：撤除决策已不读这个内存值（裁决点
                    // 现读 prefs，见 onNotificationPosted），这行
                    // 只作广播送达的见证——它若始终不出现，本身
                    // 就证明广播没进 NS 进程（SystemUI 侧是
                    // 「Light keepOriginal ->」，两边对照看）。
                    if ("keepOriginal".equals(intent.getStringExtra("key"))) {
                        FileLog.i("NS keepOriginal -> " + (intent.getBooleanExtra("enabled", true) ? "on" : "off"));
                    }
                    // v983: 锁屏显示通知的见证行（同
                    // keepOriginal 口径：裁决点现读 prefs，
                    // 这行只作广播送达见证）。
                    if ("lockShowNotif".equals(intent.getStringExtra("key"))) {
                        FileLog.i("NS lockShowNotif -> " + (intent.getBooleanExtra("enabled", true) ? "on" : "off"));
                    }
                    // v932: Agent 供血两键拨动即推——见证行
                    // 仿 keepOriginal（广播没进 NS 时这两行
                    // 恒不出现，本身即证据）；agentSwapMode
                    // 是字符串、FeatureFlags.set 只吃布尔管
                    // 不到它，NS 内存靠 show extra 更新
                    // （SystemUI 侧 XposedEntry 同口径），
                    // 紧接着的推送才读得到活值。
                    if ("agentSwap".equals(intent.getStringExtra("key"))) {
                        FileLog.i("NS agentSwap -> " + (intent.getBooleanExtra("enabled", true) ? "on" : "off"));
                        pushAgentSwapConfig();
                        // v953: 广播活值外科同步镜像两行
                        // （src=ns-toggle）——镜像是文件侧
                        // 读者的门控事实源，此前拨动只更
                        // 内存+推送，镜像靠别的进程的快照
                        // 全量重写、能长期停在旧值。
                        SettingsStore.syncAgentSwapMirror(
                                context,
                                intent.getBooleanExtra(
                                        "enabled", true),
                                FeatureFlags.agentSwapMode,
                                "ns-toggle");
                    } else if ("agentSwapMode".equals(intent.getStringExtra("key"))) {
                        String show = intent.getStringExtra("show");
                        if (show != null) {
                            FeatureFlags.agentSwapMode =
                                    FeatureFlags.parseAgentSwapMode(show);
                        }
                        FileLog.i("NS agentSwapMode -> " + FeatureFlags.agentSwapMode);
                        pushAgentSwapConfig();
                        // v953: 同上（模式已按 show 更新
                        // 内存活值，两行一起同步）。
                        SettingsStore.syncAgentSwapMirror(
                                context, FeatureFlags.agentSwap,
                                FeatureFlags.agentSwapMode,
                                "ns-toggle");
                    } else if ("aicyRobotTool".equals(intent.getStringExtra("key"))) {
                        // v955: 机器人开关拨动即推（内存
                        // 活值已由 FeatureFlags.set 先行
                        // 更新）+ 外科同步镜像一行
                        // （src=ns-toggle，v953 同法）。
                        FileLog.i("NS aicyRobotTool -> " + (intent.getBooleanExtra("enabled", true) ? "on" : "off"));
                        pushAgentSwapConfig();
                        SettingsStore.syncRobotToolMirror(
                                context,
                                intent.getBooleanExtra(
                                        "enabled", true),
                                "ns-toggle");
                    } else if ("robotBrainSwap".equals(intent.getStringExtra("key"))) {
                        // v956: 机器人换供血开关拨动即推
                        // （内存活值已由 FeatureFlags.set
                        // 先行更新）+ 外科同步镜像两行
                        // （src=ns-toggle，v953 同法）。
                        FileLog.i("NS robotBrainSwap -> " + (intent.getBooleanExtra("enabled", true) ? "on" : "off"));
                        pushAgentSwapConfig();
                        SettingsStore.syncRobotBrainMirror(
                                context,
                                intent.getBooleanExtra(
                                        "enabled", true),
                                FeatureFlags.robotBrainMode,
                                "ns-toggle");
                    } else if ("robotBrainMode".equals(intent.getStringExtra("key"))) {
                        String show = intent.getStringExtra("show");
                        if (show != null) {
                            FeatureFlags.robotBrainMode =
                                    FeatureFlags.parseRobotBrainMode(show);
                        }
                        FileLog.i("NS robotBrainMode -> " + FeatureFlags.robotBrainMode);
                        pushAgentSwapConfig();
                        // v956: 同上（模式已按 show 更新
                        // 内存活值，两行一起同步）。
                        SettingsStore.syncRobotBrainMirror(
                                context, FeatureFlags.robotBrainSwap,
                                FeatureFlags.robotBrainMode,
                                "ns-toggle");
                    } else if ("aiTagsDisabled".equals(intent.getStringExtra("key"))) {
                        // v1034: 标签类型开关被关集（逗
                        // 号串，show extra 带整串）——更
                        // 新内存活值，下一轮打标组装/解
                        // 析即按新集走（SystemUI 侧
                        // XposedEntry 同口径）。
                        String show = intent.getStringExtra("show");
                        if (show != null) {
                            FeatureFlags.aiTagsDisabled =
                                    TagSwitches.normalize(show);
                        }
                        FileLog.i("NS aiTagsDisabled -> " + (FeatureFlags.aiTagsDisabled.isEmpty() ? "(none)" : FeatureFlags.aiTagsDisabled));
                    } else if ("aiTagPos".equals(intent.getStringExtra("key"))) {
                        // 标签位置两档（show extra 带
                        // after/bottom）——更新
                        // 内存活值（NS 本端不见行、只
                        // 记活值；SystemUI 侧
                        // XposedEntry 同口径换档建行）。
                        String show = intent.getStringExtra("show");
                        if (show != null) {
                            FeatureFlags.aiTagPos =
                                    FeatureFlags.parseAiTagPos(show);
                        }
                        FileLog.i("NS aiTagPos -> " + FeatureFlags.aiTagPos);
                    } else if ("aiTagStyle".equals(intent.getStringExtra("key"))) {
                        // v1039: 标签样式三档（show
                        // extra 带 sat/light/
                        // outline）——更新内存活值
                        // （NS 本端不见行、只记活值；
                        // SystemUI 侧 XposedEntry 同
                        // 口径换档建行）。
                        String show = intent.getStringExtra("show");
                        if (show != null) {
                            FeatureFlags.aiTagStyle =
                                    FeatureFlags.parseAiTagStyle(show);
                        }
                        FileLog.i("NS aiTagStyle -> " + FeatureFlags.aiTagStyle);
                    } else if ("voiceOutletManual".equals(intent.getStringExtra("key"))) {
                        // v1091: 出口手动选择（字符
                        // 串，pos extra 带 speaker/
                        // headphone/""=回自动）——更新
                        // 内存活值，播报门下一笔判定
                        // 即按新出口走（SystemUI 侧
                        // XposedEntry 同口径重建底
                        // 条；FeatureFlags.set 只吃
                        // 布尔、管不到本键，同
                        // aiTagPos 先例）。
                        String pos = intent.getStringExtra("pos");
                        if (pos != null) {
                            FeatureFlags.voiceOutletManual =
                                    FeatureFlags.parseVoiceOutletManual(pos);
                        }
                        FileLog.i("NS voiceOutletManual -> " + (FeatureFlags.voiceOutletManual.isEmpty() ? "auto" : FeatureFlags.voiceOutletManual));
                    }
                }
            }, new IntentFilter(ACTION_FEATURE_TOGGLE), 2);
        } catch (Throwable th3) {
            try {
                registerReceiver(new BroadcastReceiver() { // from class: com.chenan.flymebobo.NotificationService.12
                    @Override // android.content.BroadcastReceiver
                    public void onReceive(Context context, Intent intent) {
                        if (intent == null) {
                            return;
                        }
                        FeatureFlags.set(intent.getStringExtra("key"), intent.getBooleanExtra("enabled", true));
                    // v723: NS 应用 keepOriginal 新值的验收行。
                    // v827 注：撤除决策已不读这个内存值（裁决点
                    // 现读 prefs，见 onNotificationPosted），这行
                    // 只作广播送达的见证——它若始终不出现，本身
                    // 就证明广播没进 NS 进程（SystemUI 侧是
                    // 「Light keepOriginal ->」，两边对照看）。
                    if ("keepOriginal".equals(intent.getStringExtra("key"))) {
                        FileLog.i("NS keepOriginal -> " + (intent.getBooleanExtra("enabled", true) ? "on" : "off"));
                    }
                    // v983: 锁屏显示通知见证行（与反射
                    // 注册的那份接收器同口径，注释见彼处）。
                    if ("lockShowNotif".equals(intent.getStringExtra("key"))) {
                        FileLog.i("NS lockShowNotif -> " + (intent.getBooleanExtra("enabled", true) ? "on" : "off"));
                    }
                    // v932: Agent 供血两键拨动即推（与反射
                    // 注册的那份接收器同口径，注释见彼处）。
                    if ("agentSwap".equals(intent.getStringExtra("key"))) {
                        FileLog.i("NS agentSwap -> " + (intent.getBooleanExtra("enabled", true) ? "on" : "off"));
                        pushAgentSwapConfig();
                        // v953: 广播活值外科同步镜像（与
                        // 反射注册的那份接收器同口径，注释
                        // 见彼处）。
                        SettingsStore.syncAgentSwapMirror(
                                context,
                                intent.getBooleanExtra(
                                        "enabled", true),
                                FeatureFlags.agentSwapMode,
                                "ns-toggle");
                    } else if ("agentSwapMode".equals(intent.getStringExtra("key"))) {
                        String show = intent.getStringExtra("show");
                        if (show != null) {
                            FeatureFlags.agentSwapMode =
                                    FeatureFlags.parseAgentSwapMode(show);
                        }
                        FileLog.i("NS agentSwapMode -> " + FeatureFlags.agentSwapMode);
                        pushAgentSwapConfig();
                        // v953: 同上（两行一起同步）。
                        SettingsStore.syncAgentSwapMirror(
                                context, FeatureFlags.agentSwap,
                                FeatureFlags.agentSwapMode,
                                "ns-toggle");
                    } else if ("aicyRobotTool".equals(intent.getStringExtra("key"))) {
                        // v955: 机器人开关拨动即推 + 镜像
                        // 一行外科同步（与反射注册的那份
                        // 接收器同口径，注释见彼处）。
                        FileLog.i("NS aicyRobotTool -> " + (intent.getBooleanExtra("enabled", true) ? "on" : "off"));
                        pushAgentSwapConfig();
                        SettingsStore.syncRobotToolMirror(
                                context,
                                intent.getBooleanExtra(
                                        "enabled", true),
                                "ns-toggle");
                    } else if ("robotBrainSwap".equals(intent.getStringExtra("key"))) {
                        // v956: 机器人换供血开关拨动即推
                        // + 镜像两行外科同步（与反射注册
                        // 的那份接收器同口径，注释见彼
                        // 处）。
                        FileLog.i("NS robotBrainSwap -> " + (intent.getBooleanExtra("enabled", true) ? "on" : "off"));
                        pushAgentSwapConfig();
                        SettingsStore.syncRobotBrainMirror(
                                context,
                                intent.getBooleanExtra(
                                        "enabled", true),
                                FeatureFlags.robotBrainMode,
                                "ns-toggle");
                    } else if ("robotBrainMode".equals(intent.getStringExtra("key"))) {
                        String show = intent.getStringExtra("show");
                        if (show != null) {
                            FeatureFlags.robotBrainMode =
                                    FeatureFlags.parseRobotBrainMode(show);
                        }
                        FileLog.i("NS robotBrainMode -> " + FeatureFlags.robotBrainMode);
                        pushAgentSwapConfig();
                        SettingsStore.syncRobotBrainMirror(
                                context, FeatureFlags.robotBrainSwap,
                                FeatureFlags.robotBrainMode,
                                "ns-toggle");
                    } else if ("aiTagsDisabled".equals(intent.getStringExtra("key"))) {
                        // v1034: 标签类型开关被关集（与
                        // 反射注册的那份接收器同口径，注
                        // 释见彼处）。
                        String show = intent.getStringExtra("show");
                        if (show != null) {
                            FeatureFlags.aiTagsDisabled =
                                    TagSwitches.normalize(show);
                        }
                        FileLog.i("NS aiTagsDisabled -> " + (FeatureFlags.aiTagsDisabled.isEmpty() ? "(none)" : FeatureFlags.aiTagsDisabled));
                    } else if ("aiTagPos".equals(intent.getStringExtra("key"))) {
                        // v1035: 标签位置两档（与反射
                        // 注册的那份接收器同口径，注
                        // 释见彼处）。
                        String show = intent.getStringExtra("show");
                        if (show != null) {
                            FeatureFlags.aiTagPos =
                                    FeatureFlags.parseAiTagPos(show);
                        }
                        FileLog.i("NS aiTagPos -> " + FeatureFlags.aiTagPos);
                    } else if ("aiTagStyle".equals(intent.getStringExtra("key"))) {
                        // v1039: 标签样式三档（与反射
                        // 注册的那份接收器同口径，注
                        // 释见彼处）。
                        String show = intent.getStringExtra("show");
                        if (show != null) {
                            FeatureFlags.aiTagStyle =
                                    FeatureFlags.parseAiTagStyle(show);
                        }
                        FileLog.i("NS aiTagStyle -> " + FeatureFlags.aiTagStyle);
                    }
                    }
                }, new IntentFilter(ACTION_FEATURE_TOGGLE));
            } catch (Throwable th4) {
            }
        }
        try {
            registerReceiver(new BroadcastReceiver() { // from class: com.chenan.flymebobo.NotificationService.13
                @Override // android.content.BroadcastReceiver
                public void onReceive(Context context, Intent intent) {
                    TempSilence.onFilterBroadcast(NotificationService.this);
                }
            }, new IntentFilter("android.app.action.INTERRUPTION_FILTER_CHANGED"));
        } catch (Throwable th5) {
        }
        try {
            StatusBarNotification[] activeNotifications = getActiveNotifications();
            if (activeNotifications != null) {
                for (StatusBarNotification statusBarNotification : activeNotifications) {
                    if (statusBarNotification != null && statusBarNotification.getKey() != null && statusBarNotification.getNotification() != null) {
                        Bundle bundle = statusBarNotification.getNotification().extras;
                        String string = bundle != null ? bundle.getString("android.title") : null;
                        CharSequence charSequence = bundle != null ? bundle.getCharSequence("android.text") : null;
                        recordNotif(statusBarNotification.getKey(), string, charSequence != null ? charSequence.toString() : null, statusBarNotification.getPackageName(), statusBarNotification.getPostTime(), bundle != null ? bundle.getInt("android.progress", 0) : 0, bundle != null ? bundle.getInt("android.progressMax", 0) : 0);
                    }
                }
            }
        } catch (Throwable th6) {
        }
        try {
            IntentFilter intentFilter3 = new IntentFilter(ACTION_LYRIC_LISTEN);
            BroadcastReceiver broadcastReceiver = new BroadcastReceiver() { // from class: com.chenan.flymebobo.NotificationService.14
                @Override // android.content.BroadcastReceiver
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    boolean booleanExtra = intent.getBooleanExtra("listen", false);
                    String stringExtra = intent.getStringExtra("key");
                    if (!booleanExtra) {
                        NotificationService.this.musicListening = false;
                        NotificationService.this.teardownMusicListener();
                        // v888: 武装/撤武装都落一行——光幕
                        // 歌词链断没断，日志里要对得上账。
                        FileLog.i("Lyric listen -> off");
                    } else {
                        NotificationService.this.musicListening = true;
                        if (stringExtra != null) {
                            NotificationService.this.musicKey = stringExtra;
                        }
                        NotificationService.this.setupMusicListener();
                        FileLog.i("Lyric listen -> on key="
                                + (stringExtra != null));
                    }
                }
            };
            try {
                Context.class.getMethod("registerReceiver", BroadcastReceiver.class, IntentFilter.class, Integer.TYPE).invoke(this, broadcastReceiver, intentFilter3, 2);
            } catch (Throwable th7) {
                try {
                    registerReceiver(broadcastReceiver, intentFilter3);
                } catch (Throwable th8) {
                }
            }
        } catch (Throwable th9) {
        }
        try {
            IntentFilter intentFilter4 = new IntentFilter(ACTION_AI_ANALYZE);
            BroadcastReceiver broadcastReceiver2 = new BroadcastReceiver() { // from class: com.chenan.flymebobo.NotificationService.15
                @Override // android.content.BroadcastReceiver
                public void onReceive(Context context, Intent intent) {
                    if (intent != null) {
                        if (intent.hasExtra("infoBlob")) {
                            NotificationService.this.handleAiInfoCheck(intent);
                        } else {
                            NotificationService.this.handleAiAnalyze(intent);
                        }
                    }
                }
            };
            try {
                Context.class.getMethod("registerReceiver", BroadcastReceiver.class, IntentFilter.class, Integer.TYPE).invoke(this, broadcastReceiver2, intentFilter4, 2);
            } catch (Throwable th10) {
                try {
                    registerReceiver(broadcastReceiver2, intentFilter4);
                } catch (Throwable th11) {
                }
            }
        } catch (Throwable th12) {
        }
        // v1364: 账本核验触发接收（MorningReceiver
        // 扫描完发；同 v1096 的注册姿势）。
        try {
            IntentFilter ledgerFilter =
                    new IntentFilter(ACTION_LEDGER_VERIFY);
            BroadcastReceiver ledgerReceiver =
                    new BroadcastReceiver() {
                @Override
                public void onReceive(Context context,
                        Intent intent) {
                    if (intent != null) {
                        NotificationService.this
                                .runLedgerVerify();
                    }
                }
            };
            try {
                Context.class.getMethod("registerReceiver",
                        BroadcastReceiver.class,
                        IntentFilter.class, Integer.TYPE)
                        .invoke(this, ledgerReceiver,
                                ledgerFilter, 2);
            } catch (Throwable thl1) {
                try {
                    registerReceiver(ledgerReceiver,
                            ledgerFilter);
                } catch (Throwable thl2) {
                }
            }
        } catch (Throwable thl3) {
        }
        // v1096: 验证码 AI 兜底问询接收（BW 发问、
        // 本进程执行；同 AI_ANALYZE 的注册姿势）。
        try {
            IntentFilter vcodeFilter =
                    new IntentFilter(ACTION_VCODE_AI_ASK);
            BroadcastReceiver vcodeReceiver =
                    new BroadcastReceiver() {
                @Override
                public void onReceive(Context context,
                        Intent intent) {
                    if (intent != null) {
                        NotificationService.this
                                .handleVcodeAiAsk(intent);
                    }
                }
            };
            try {
                Context.class.getMethod("registerReceiver",
                        BroadcastReceiver.class,
                        IntentFilter.class, Integer.TYPE)
                        .invoke(this, vcodeReceiver,
                                vcodeFilter, 2);
            } catch (Throwable thv1) {
                try {
                    registerReceiver(vcodeReceiver,
                            vcodeFilter);
                } catch (Throwable thv2) {
                }
            }
        } catch (Throwable thv3) {
        }
        // v1304: 码/号 AI 校对问询接收（BW 发问、本
        // 进程执行；同 v1096 的注册姿势）。
        try {
            IntentFilter proofreadFilter =
                    new IntentFilter(ACTION_INFO_PROOFREAD_ASK);
            BroadcastReceiver proofreadReceiver =
                    new BroadcastReceiver() {
                @Override
                public void onReceive(Context context,
                        Intent intent) {
                    if (intent != null) {
                        NotificationService.this
                                .handleInfoProofreadAsk(intent);
                    }
                }
            };
            try {
                Context.class.getMethod("registerReceiver",
                        BroadcastReceiver.class,
                        IntentFilter.class, Integer.TYPE)
                        .invoke(this, proofreadReceiver,
                                proofreadFilter, 2);
            } catch (Throwable thp1) {
                try {
                    registerReceiver(proofreadReceiver,
                            proofreadFilter);
                } catch (Throwable thp2) {
                }
            }
        } catch (Throwable thp3) {
        }
        // v1315: 商家标题 AI 判定问询接收（Morning
        // Receiver 商家统计发问、本进程执行；同
        // v1096/v1304 的注册姿势）。
        try {
            IntentFilter shopTitleFilter =
                    new IntentFilter(ACTION_SHOP_TITLE_ASK);
            BroadcastReceiver shopTitleReceiver =
                    new BroadcastReceiver() {
                @Override
                public void onReceive(Context context,
                        Intent intent) {
                    if (intent != null) {
                        NotificationService.this
                                .handleShopTitleAsk(intent);
                    }
                }
            };
            try {
                Context.class.getMethod("registerReceiver",
                        BroadcastReceiver.class,
                        IntentFilter.class, Integer.TYPE)
                        .invoke(this, shopTitleReceiver,
                                shopTitleFilter, 2);
            } catch (Throwable ths1) {
                try {
                    registerReceiver(shopTitleReceiver,
                            shopTitleFilter);
                } catch (Throwable ths2) {
                }
            }
        } catch (Throwable ths3) {
        }
        // v1330: 歌剧风格 AI 补标问询接收（归纳发现
        // 未补条目时托来、本进程执行；同 v1315 商家
        // 标题问询的注册姿势）。
        try {
            IntentFilter styleAiTagFilter =
                    new IntentFilter(ACTION_STYLE_AITAG_ASK);
            BroadcastReceiver styleAiTagReceiver =
                    new BroadcastReceiver() {
                @Override
                public void onReceive(Context context,
                        Intent intent) {
                    if (intent != null) {
                        NotificationService.this
                                .handleStyleAiTagAsk(intent);
                    }
                }
            };
            try {
                Context.class.getMethod("registerReceiver",
                        BroadcastReceiver.class,
                        IntentFilter.class, Integer.TYPE)
                        .invoke(this, styleAiTagReceiver,
                                styleAiTagFilter, 2);
            } catch (Throwable ths1) {
                try {
                    registerReceiver(styleAiTagReceiver,
                            styleAiTagFilter);
                } catch (Throwable ths2) {
                }
            }
        } catch (Throwable ths3) {
        }
        // v1337: 歌/视频直放问询接收（MR「换一首/换一
        // 部」与诊断随机测试托来、本进程执行；同 v1330
        // 风格补标问询的注册姿势）。
        try {
            IntentFilter mediaIdFilter =
                    new IntentFilter(ACTION_MEDIA_ID_ASK);
            BroadcastReceiver mediaIdReceiver =
                    new BroadcastReceiver() {
                @Override
                public void onReceive(Context context,
                        Intent intent) {
                    if (intent != null) {
                        NotificationService.this
                                .handleMediaIdAsk(intent);
                    }
                }
            };
            try {
                Context.class.getMethod("registerReceiver",
                        BroadcastReceiver.class,
                        IntentFilter.class, Integer.TYPE)
                        .invoke(this, mediaIdReceiver,
                                mediaIdFilter, 2);
            } catch (Throwable ths1) {
                try {
                    registerReceiver(mediaIdReceiver,
                            mediaIdFilter);
                } catch (Throwable ths2) {
                }
            }
        } catch (Throwable ths3) {
        }
        // v1340: 诊断随机推荐问询接收（诊断随机测试托
        // 来、本进程执行；与上面 MEDIA_ID_ASK 同一
        // 注册姿势）。
        try {
            IntentFilter mediaRecoFilter =
                    new IntentFilter(ACTION_MEDIA_RECO_ASK);
            BroadcastReceiver mediaRecoReceiver =
                    new BroadcastReceiver() {
                @Override
                public void onReceive(Context context,
                        Intent intent) {
                    if (intent != null) {
                        NotificationService.this
                                .handleMediaRecoAsk(intent);
                    }
                }
            };
            try {
                Context.class.getMethod("registerReceiver",
                        BroadcastReceiver.class,
                        IntentFilter.class, Integer.TYPE)
                        .invoke(this, mediaRecoReceiver,
                                mediaRecoFilter, 2);
            } catch (Throwable ths1) {
                try {
                    registerReceiver(mediaRecoReceiver,
                            mediaRecoFilter);
                } catch (Throwable ths2) {
                }
            }
        } catch (Throwable ths3) {
        }
        try {
            IntentFilter intentFilter5 = new IntentFilter();
            intentFilter5.addAction(ACTION_INFO_REMIND);
            intentFilter5.addAction(ACTION_INFO_REMIND_CANCEL);
            BroadcastReceiver broadcastReceiver3 = new BroadcastReceiver() { // from class: com.chenan.flymebobo.NotificationService.16
                @Override // android.content.BroadcastReceiver
                public void onReceive(Context context, Intent intent) {
                    String stringExtra;
                    if (intent == null || (stringExtra = intent.getStringExtra("id")) == null) {
                        return;
                    }
                    if (NotificationService.ACTION_INFO_REMIND_CANCEL.equals(intent.getAction())) {
                        InfoRemindReceiver.cancel(NotificationService.this, stringExtra);
                    } else {
                        InfoRemindReceiver.schedule(NotificationService.this, stringExtra, intent.getStringExtra("title"), intent.getStringExtra("sub"), intent.getStringExtra("kind"), intent.getLongExtra("event", 0L));
                    }
                }
            };
            try {
                Context.class.getMethod("registerReceiver", BroadcastReceiver.class, IntentFilter.class, Integer.TYPE).invoke(this, broadcastReceiver3, intentFilter5, 2);
            } catch (Throwable th13) {
                try {
                    registerReceiver(broadcastReceiver3, intentFilter5);
                } catch (Throwable th14) {
                }
            }
        } catch (Throwable th15) {
        }
        // v909: 信息卡落卡接收——记忆本落地即记。
        try {
            IntentFilter intentFilter6 = new IntentFilter();
            intentFilter6.addAction(ACTION_INFO_LANDED);
            BroadcastReceiver broadcastReceiver4 = new BroadcastReceiver() { // from class: com.chenan.flymebobo.NotificationService.17
                @Override // android.content.BroadcastReceiver
                public void onReceive(Context context, Intent intent) {
                    if (intent != null) {
                        NotificationService.this.handleInfoLanded(intent);
                    }
                }
            };
            try {
                Context.class.getMethod("registerReceiver", BroadcastReceiver.class, IntentFilter.class, Integer.TYPE).invoke(this, broadcastReceiver4, intentFilter6, 2);
            } catch (Throwable th16) {
                try {
                    registerReceiver(broadcastReceiver4, intentFilter6);
                } catch (Throwable th17) {
                }
            }
        } catch (Throwable th18) {
        }
        // v1062: 信息卡自动入日历——落卡/并卡建或
        // 更新事件、退票撤卡删事件。总开关
        // infoCalAuto（默认开）只拦写：关了不再自
        // 动写，已写的事件不追溯删除，但退票/取消
        // 的联动删除照常（那是清残留、不是新写）。
        try {
            IntentFilter intentFilter7 = new IntentFilter();
            intentFilter7.addAction(ACTION_INFO_CALENDAR);
            intentFilter7.addAction(ACTION_INFO_CALENDAR_DELETE);
            BroadcastReceiver broadcastReceiver5 = new BroadcastReceiver() { // from class: com.chenan.flymebobo.NotificationService.18
                @Override // android.content.BroadcastReceiver
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    String ckey = intent.getStringExtra("ckey");
                    if (ckey == null) {
                        return;
                    }
                    if (NotificationService.ACTION_INFO_CALENDAR_DELETE.equals(intent.getAction())) {
                        InfoCalendar.delete(NotificationService.this, ckey);
                        return;
                    }
                    boolean on = true;
                    try {
                        on = NotificationService.this.getSharedPreferences(
                                "flymebobo_features",
                                android.content.Context.MODE_PRIVATE)
                                .getBoolean("infoCalAuto", true);
                    } catch (Throwable ignored) {
                    }
                    if (!on) {
                        FileLog.i("InfoCal skip (switch off) key=" + ckey);
                        return;
                    }
                    InfoCalendar.upsert(NotificationService.this, ckey,
                            intent.getStringExtra("kind"),
                            intent.getStringExtra("title"),
                            intent.getStringExtra("sub"),
                            intent.getStringExtra("extra"),
                            intent.getLongExtra("event", 0L),
                            intent.getLongExtra("end", 0L));
                }
            };
            try {
                Context.class.getMethod("registerReceiver", BroadcastReceiver.class, IntentFilter.class, Integer.TYPE).invoke(this, broadcastReceiver5, intentFilter7, 2);
            } catch (Throwable th19) {
                try {
                    registerReceiver(broadcastReceiver5, intentFilter7);
                } catch (Throwable th20) {
                }
            }
        } catch (Throwable th21) {
        }
    }

    /** v909: 信息卡落地即记——记忆本开着（且 AI 总
     * 开关开着）才记：① 地点类事实原文沉淀进 info_
     * facts（prep 时给 AI 归纳进 places/habits）；
     * ② 新落的待取快递、将到的行程当下并进记忆本
     * pending（复用 mergeTodos 的归一去重，与次日
     * prep 的 AI 整理不会重复记两份——v1157 起
     * prep 落盘与旧账本对账保全、即时记的条目在流
     * 水里也有原卡信息，AI 按同一件事归一）。 */
    private void handleInfoLanded(Intent intent) {
        try {
            android.content.SharedPreferences feats =
                    getSharedPreferences(
                            "flymebobo_features",
                            android.content.Context
                                    .MODE_PRIVATE);
            if (!feats.getBoolean("aiEnabled", true)
                    || !feats.getBoolean("aiMemory",
                            true)) {
                return;
            }
            String kind = intent.getStringExtra("kind");
            String title = intent.getStringExtra(
                    "title");
            String sub = intent.getStringExtra("sub");
            String extra = intent.getStringExtra(
                    "extra");
            String cabinet = intent.getStringExtra(
                    "cabinet");
            long event = intent.getLongExtra("event",
                    0L);
            boolean isNew = intent.getBooleanExtra(
                    "isNew", false);
            if (kind == null || title == null
                    || title.isEmpty()) {
                return;
            }
            // ① 沉淀：种类 + 标题 + 副行/柜号原文。
            StringBuilder fact = new StringBuilder();
            fact.append(kindLabel(kind)).append("：")
                    .append(title);
            if (cabinet != null && !cabinet.isEmpty()) {
                fact.append(" · ").append(cabinet);
            } else if (sub != null && !sub.isEmpty()) {
                fact.append(" · ").append(sub);
            }
            if (extra != null && !extra.isEmpty()) {
                fact.append(" · ").append(extra);
            }
            MemoryFacts.depositInfoFact(this,
                    fact.toString());
            // ② 即时记 pending（只记新卡）。
            if (!isNew) {
                return;
            }
            String pendingText = null;
            if ("courier".equals(kind)) {
                String t = title;
                if (cabinet != null
                        && !cabinet.isEmpty()) {
                    t = t + " " + cabinet;
                }
                pendingText = "快递待取 · " + t;
            } else if ("meeting".equals(kind)
                    && event > System.currentTimeMillis()) {
                String when = new java.text.SimpleDateFormat(
                        "M月d日 HH:mm", java.util.Locale.CHINA)
                        .format(new java.util.Date(event));
                pendingText = "会议 · " + title + " " + when;
            } else if (("train".equals(kind)
                    || "flight".equals(kind)
                    || "bus".equals(kind)
                    || "movie".equals(kind)
                    || "show".equals(kind)
                    || "ticket".equals(kind))
                    && event > System
                            .currentTimeMillis()) {
                String when = new java.text
                        .SimpleDateFormat("M月d日 HH:mm",
                                java.util.Locale.CHINA)
                                        .format(new java
                                                .util.Date(
                                                        event));
                pendingText = "行程 · " + title + " "
                        + when;
            }
            if (pendingText != null) {
                if (pendingText.length() > 40) {
                    pendingText = pendingText
                            .substring(0, 40);
                }
                org.json.JSONArray one =
                        new org.json.JSONArray();
                org.json.JSONObject o =
                        new org.json.JSONObject();
                o.put("text", pendingText);
                one.put(o);
                String todayStr = new java.text
                        .SimpleDateFormat("yyyy-MM-dd",
                                java.util.Locale.US)
                                        .format(new java
                                                .util.Date());
                mergeTodos(one, todayStr, false);
                // v1207: 信息卡待办结构化（取件/会议才催；
                // 票证行程只记 pending，不拿票号催）。
                // v1246: 本地识别只到暂定——快递/会议结
                // 构化数据也不直接进账（confirmed=false，
                // 等 AI 确认或你点确认）；本地识别到即挂
                // 面板展示（暂定态标“待确认”），AI 确认
                // 后转正留着、确认不是再撤下来。
                try {
                    if ("courier".equals(kind)) {
                        long due = event > System
                                .currentTimeMillis()
                                ? event : 0;
                        if (due <= 0) {
                            java.util.Calendar c =
                                    java.util.Calendar
                                            .getInstance();
                            c.set(java.util.Calendar
                                    .HOUR_OF_DAY, 20);
                            c.set(java.util.Calendar.MINUTE, 0);
                            c.set(java.util.Calendar.SECOND, 0);
                            if (c.getTimeInMillis() <= System
                                    .currentTimeMillis()) {
                                c.add(java.util.Calendar
                                        .DAY_OF_YEAR, 1);
                                c.set(java.util.Calendar
                                        .HOUR_OF_DAY, 9);
                            }
                            due = c.getTimeInMillis();
                        }
                        XinyuPeopleTodo.addTodo(this,
                                pendingText, due,
                                "通知提取 · 快递信息卡",
                                pendingText, "", false);
                    } else if ("meeting".equals(kind)
                            && event > System
                                    .currentTimeMillis()) {
                        XinyuPeopleTodo.addTodo(this,
                                pendingText, event,
                                "通知提取 · 会议信息卡",
                                pendingText, "", false);
                    }
                    MorningReceiver.notifyTodoChanged(this);
                } catch (Throwable ignored) {
                }
                FileLog.i("Memory instant note kind="
                        + kind + " text=" + pendingText);
            }
        } catch (Throwable t) {
            FileLog.i("Info landed note fail " + t);
        }
    }

    private static String kindLabel(String kind) {
        if ("train".equals(kind)) return "火车票";
        if ("flight".equals(kind)) return "机票";
        if ("bus".equals(kind)) return "汽车票";
        if ("movie".equals(kind)) return "电影票";
        if ("show".equals(kind)) return "演出票";
        if ("ticket".equals(kind)) return "门票";
        if ("meeting".equals(kind)) return "会议";
        if ("courier".equals(kind)) return "快递";
        if ("bill".equals(kind)) return "账单";
        return "信息卡";
    }

    /** v600: 轻气泡 AI 分析（App 进程执行）——读自带
     * Key（flymebobo_ai 私有 prefs），结果广播回
     * SystemUI。只发标题+正文（SystemUI 侧已剔除验证
     * 码条目），异步线程执行，不挡通知主流程。失败只
     * 记日志。v614: 打标与摘要分家——打标走小模型
     * （aiModelFast，留空跟随摘要模型）求快，摘要走
     * aiModel 求稳，两路并行、各自回广播（onAiResult
     * 按 summary/tags 分开收，缺哪路不动哪路）。 */
    // v626: Aicy 借道客户端（与 AicyBorrow 广播协议对接）。
    private final java.util.Map<String, Object[]> aicyPending =
            new java.util.concurrent.ConcurrentHashMap<>();
    private volatile boolean aicyReceiverReady = false;
    // v1006: 借道通用唤醒——最近一次确认 Aicy 活
    // 着（PONG ok=true / 真回包）的时刻，直问腿靠
    // 它判要不要顺手敲门；唤醒就绪等待的单飞闸与
    // 失败抑制戳（刚唤醒+等满窗口仍不就绪时，3 分
    // 钟内不再整段等，免得 Aicy 缺席时每条借道都
    // 先白等 10 秒才回退）。
    private volatile long lastAicyAliveMs = 0L;
    private volatile long lastBorrowWakeFailMs = 0L;
    private final java.util.concurrent.atomic
            .AtomicBoolean borrowWakeInFlight =
            new java.util.concurrent.atomic
                    .AtomicBoolean(false);
    private static final long BORROW_WAKE_READY_MS =
            10000L;
    private static final long BORROW_WAKE_FAIL_MS =
            3 * 60 * 1000L;
    private static final long BORROW_ALIVE_FRESH_MS =
            90 * 1000L;
    // v634: 早报 AI 富化（MorningReceiver 托 NS 问 AI）
    private volatile boolean morningReceiverReady = false;
    // v634: 本次调用的快速模式覆盖（早报/回顾各有自
    // 己的快速开关，不跟全局 aiAicyFast）。
    private final ThreadLocal<Boolean> aiFastOverride =
            new ThreadLocal<>();
    // v846: aicyAskInternal 本次等待是否以超时
    // 收场（调用线程内对账）——手动识别文字链
    // 靠它把 15 秒超时与其它空回分开归因。
    private final ThreadLocal<Boolean> aicyAwaitTimedOut =
            new ThreadLocal<>();
    // v854: aiChatOnceTimed 本次等待是否以超时
    // 收场（调用线程内对账）——手动识别文字链
    // 靠它把付费腿 15 秒超时单独归因记账。
    private final ThreadLocal<Boolean> manualPaidTimedOut =
            new ThreadLocal<>();
    // v927: aiChatOnceVisionTimed 本次等待是否
    // 以超时收场（调用线程内对账）——图片链靠
    // 它把 25 秒超时与普通失败分开：超时按未
    // 识别结算，普通失败仍走 aiFail 提示。
    private final ThreadLocal<Boolean> manualVisionTimedOut =
            new ThreadLocal<>();
    // v914: 来源标签的 provenance——aiChatOnce 在
    // 本线程内记下本次实际生成者（"free"=借道出、
    // "paid"=自带 Key 出，含借道失败回退 Key 的记
    // paid），调用方在同线程紧接着读取、随回程广
    // 播带给 SystemUI。不许拿「当前设置选的通道」
    // 冒充（回退情形会对不上）。
    private final ThreadLocal<String> aiProvTl =
            new ThreadLocal<>();
    // v805: 手动识别链关思考标记：aiChatOnce
    // 的 BYOK 段见此标记在请求体带 enable_
    // thinking=false（硅基流动 Qwen3 系口
    // 径），接口因该参数回 4xx 时摘参数重试
    // 一次。v806 起文字链改走借道优先 + 摘要
    // 路线回退、已不再置位（摘要路线思考口径
    // 随摘要侧现状）；机制保留，当前无置位方。
    private final ThreadLocal<Boolean> aiNoThinking =
            new ThreadLocal<>();
    // v863: 手动识别请求级结算账——一个 reqId 只准
    // 第一个终局结果过 send*Result；任一腿超时被弃、
    // 请求已完成或已被 SystemUI 看门狗收尾后，迟到
    // 回包只能落日志，永不再广播出结果。
    private final java.util.Set<String>
            manualSettledRequests =
            java.util.Collections.newSetFromMap(
                    new java.util.concurrent
                            .ConcurrentHashMap<String, Boolean>());
    private final java.util.Map<String, String[]>
            aicyManualDiscarded =
            new java.util.concurrent.ConcurrentHashMap<>();
    private final ThreadLocal<String[]> aicyManualOwner =
            new ThreadLocal<>();

    private String manualRequestId(Intent intent) {
        String id = intent == null
                ? null : intent.getStringExtra("reqId");
        return id == null || id.trim().isEmpty()
                ? java.util.UUID.randomUUID().toString()
                : id;
    }

    private boolean manualRequestSettled(String reqId) {
        return reqId != null
                && manualSettledRequests.contains(reqId);
    }

    private boolean claimManualSend(String reqId,
            String chain) {
        if (reqId == null || reqId.isEmpty()) {
            return true;
        }
        if (!manualSettledRequests.add(reqId)) {
            FileLog.i("Manual late reply dropped chain="
                    + chain);
            return false;
        }
        return true;
    }

    // v1015: 手动识别全链总闸（用户反馈「识别中
    // 一直卡着」——真机日志实锤单子 10–20 秒：选
    // 字链直连借道腿干等满 15 秒才回落、圈图两腿
    // 25+25 串行叠满）。三条手动链（manual/ocr/
    // image）共用 25 秒总截止：每条腿的等待按剩
    // 余额度现算（见 manualRemainSec），另有看门
    // 狗兜底——到点请求仍未结算，就由看门狗按该
    // 链既有失败形状发终局结果（claim 账保证全
    // 程只出一份结果，真链迟到回包自动被丢），忙
    // 碌药丸必消、最迟 25 秒必出失败便签。
    private static final long MANUAL_TOTAL_BUDGET_MS =
            25_000L;
    // v1015: 选字/识屏文字链直连借道腿上限——
    // v846 的 15 秒砍到 7 秒（摘要路线实测 2–3
    // 秒能回，借道健康时 2 秒量级；干等满 15 秒
    // 是 19.1 秒那单的主凶）。
    private static final long MANUAL_TEXT_BORROW_SEC =
            7L;
    // v1015: 文字链付费腿维持 v854 的 15 秒上
    // 限，但实际等待取与剩余额度的较小者。
    private static final long MANUAL_TEXT_PAID_SEC =
            15L;
    // v1015: 圈图借道腿 ask 上限——借道识图健
    // 康时实测 10–14 秒回包，25 秒原样会把付费
    // 腿饿死，砍到 15 秒；其内部 ping/唤醒前导
    // 不受此限，由总闸看门狗兜底。
    private static final long MANUAL_IMAGE_BORROW_SEC =
            15L;
    // v1015: 圈图付费腿维持 v927 的 25 秒硬超
    // 时，但实际等待取与剩余额度的较小者。
    private static final long MANUAL_IMAGE_PAID_SEC =
            25L;

    /** v1015: 距总截止还剩几秒（向上取整，最小
     * 1；已过点回 0，调用方据此跳腿）。 */
    private static long manualRemainSec(
            long deadlineMs) {
        long left = deadlineMs
                - System.currentTimeMillis();
        if (left <= 0L) {
            return 0L;
        }
        long sec = (left + 999L) / 1000L;
        return sec < 1L ? 1L : sec;
    }

    /** v1015: 手动链总闸看门狗——睡到截止点，
     * 请求还没结算就跑 failSend 按该链失败口径
     * 收尾（send*Result 内部 claim 保证只出一
     * 份）；已结算则一声不吭退出。 */
    private void armManualDeadline(final String reqId,
            final String chain, final long deadlineMs,
            final Runnable failSend) {
        if (reqId == null || reqId.isEmpty()
                || failSend == null) {
            return;
        }
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    long left = deadlineMs
                            - System.currentTimeMillis();
                    if (left > 0L) {
                        Thread.sleep(left);
                    }
                } catch (InterruptedException e) {
                    return;
                }
                if (manualRequestSettled(reqId)) {
                    return;
                }
                FileLog.i("Manual deadline 25s hit"
                        + " chain=" + chain
                        + " -> fail settle");
                try {
                    failSend.run();
                } catch (Throwable ignored) {
                }
            }
        }, "manual-deadline");
        t.setDaemon(true);
        t.start();
    }

    private boolean aicyManualOwnerMatches(String reqId,
            String chain) {
        String[] owner = aicyManualOwner.get();
        return owner != null && owner.length >= 2
                && reqId.equals(owner[0])
                && chain.equals(owner[1]);
    }

    /** v1234: 无全局免费/付费优先——本行选了系统
     *  AI·免费才借道先行（失败回落该行付费配置），
     *  选付费卡直走付费。旧 aiChannel 已迁移摘除。 */
    private boolean aiFreeFirst(String fn) {
        try {
            return MultiApi.isFree(this, fn);
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1234: 按行选卡的统一问口（心语/早报/恶劣
     *  天气等带人设系统词的链）：选免费借道先行、
     *  失败回落该行付费配置；选付费直走付费漏斗
     *  （含主设备委托），失败不回借道。来源账落
     *  aiProvTl（free/paid/shared）。 */
    private String rowAsk(String fn, boolean freeFirst,
            String system, String apiBase, String apiKey,
            String apiModel, String prompt) {
        if (freeFirst) {
            String r = aicyAsk(system, prompt);
            if (r != null) {
                if (!"shared".equals(aiProvTl.get())) {
                    aiProvTl.set("free");
                }
                return r;
            }
            if (apiKey == null || apiKey.isEmpty()) {
                FileLog.i("RowMode fn=" + fn
                        + " free borrow-fail"
                        + " no-paid-config -> null");
                return null;
            }
            FileLog.i("RowMode fn=" + fn
                    + " free borrow-fail"
                    + " -> paid fallback");
            return aiChatByok(apiBase, apiKey,
                    apiModel, prompt);
        }
        return aiChatOnce(fn, apiBase, apiKey,
                apiModel, prompt);
    }

    private void ensureAicyReceiver() {
        if (aicyReceiverReady) {
            return;
        }
        synchronized (this) {
            if (aicyReceiverReady) {
                return;
            }
            try {
                android.content.BroadcastReceiver receiver =
                        new android.content.BroadcastReceiver() {
                    @Override
                    public void onReceive(
                            android.content.Context context,
                            android.content.Intent intent) {
                        if (intent == null) {
                            return;
                        }
                        String id = intent.getStringExtra("id");
                        if (id == null) {
                            return;
                        }
                        Object[] slot = aicyPending.get(id);
                        if (slot == null) {
                            // v863: 手动腿超时摘槽时留下
                            // askId→请求身份，迟到真回包
                            // 到这里必须留可对账的丢弃行。
                            if (AicyBorrow.ACTION_AICY_REPLY
                                    .equals(intent
                                            .getAction())) {
                                String[] owner =
                                        aicyManualDiscarded
                                                .remove(id);
                                if (owner != null
                                        && owner.length >= 2) {
                                    FileLog.i("Manual late reply"
                                            + " dropped chain="
                                            + owner[1]);
                                }
                            }
                            return;
                        }
                        // v809: 借道在 Aicy 每个进程各装
                        // 一份、隐式广播全员作答，不能让
                        // 第一个回包定案：PONG 只认
                        // ok=true 落锤，ok=false 只记下
                        // 继续在窗口内等别的实例；REPLY
                        // 收到 err=no-client（空实例抢
                        // 答，v809 起借道侧已闭嘴，此为
                        // 兜底）同样不定案，继续等同 id
                        // 的真回包，真回包后来居上记
                        // late-win 一行对账。
                        if (AicyBorrow.ACTION_AICY_PONG.equals(
                                intent.getAction())) {
                            if (intent.getBooleanExtra(
                                    "ok", false)) {
                                slot[3] = Boolean.TRUE;
                                // v1006: 存活戳——直问
                                // 腿靠它判要不要顺手敲
                                // 门唤醒（见
                                // borrowWarmUpIfStale）。
                                lastAicyAliveMs = System
                                        .currentTimeMillis();
                                ((java.util.concurrent
                                        .CountDownLatch)
                                        slot[0]).countDown();
                            } else if (slot[3] == null) {
                                slot[3] = Boolean.FALSE;
                            }
                        } else {
                            String text = intent
                                    .getStringExtra("text");
                            String err = intent
                                    .getStringExtra("err");
                            if (text == null
                                    && "no-client".equals(
                                            err)) {
                                if (slot[1] == null
                                        && slot[2] == null) {
                                    slot[2] = err;
                                    slot[4] = Boolean.TRUE;
                                }
                            } else {
                                // v1006: 真回包同样算存
                                // 活证据（no-client 抢答
                                // 在上一支已分流、不进这
                                // 里）。
                                lastAicyAliveMs = System
                                        .currentTimeMillis();
                                if (Boolean.TRUE.equals(
                                        slot[4])) {
                                    FileLog.i("Aicy reply"
                                            + " late-win id="
                                            + id);
                                    slot[4] = Boolean.FALSE;
                                }
                                slot[1] = text;
                                slot[2] = err;
                                ((java.util.concurrent
                                        .CountDownLatch)
                                        slot[0]).countDown();
                            }
                        }
                    }
                };
                android.content.IntentFilter filter =
                        new android.content.IntentFilter(
                                AicyBorrow.ACTION_AICY_REPLY);
                filter.addAction(AicyBorrow.ACTION_AICY_PONG);
                try {
                    java.lang.reflect.Method m =
                            android.content.Context.class.getMethod(
                                    "registerReceiver",
                                    android.content.BroadcastReceiver
                                            .class,
                                    android.content.IntentFilter
                                            .class, int.class);
                    m.invoke(this, receiver, filter,
                            Integer.valueOf(2));
                } catch (Throwable t) {
                    registerReceiver(receiver, filter);
                }
                aicyReceiverReady = true;
            } catch (Throwable t) {
                FileLog.i("Light ai aicy receiver fail " + t);
            }
        }
    }

    /** v634: 早报 prep 接收——MorningReceiver 把规
     * 则版早报 + 天气数据 + 昨日流水托过来，NS 用当
     * 前 AI 通道（哪个开着用哪个）富化后广播正式
     * REPORT；无论成败都回一份，发送方有超时兜底。 */
    /** v1180: 网络变化 → 到家边沿实时取证触发
     *  （wei 补定：连上 WiFi/网络变化即刻触发一
     *  次实时取证+判定，专供到家边沿，不再等下
     *  一拍）。v1180 细化后本体只分发三路系统
     *  事件进 VoiceAnnouncer 的统一触发骨架：
     *  WiFi 连接状态 → onWifiStateEvent（状态
     *  开关/断开 proving）、解锁 → onUser-
     *  Present、蓝牙 ACL → btEventReceiver →
     *  onBtEvent；基站变化由 registerCellWatch
     *  的 TelephonyCallback 监听。注册点在
     *  onListenerConnected 的既有注册区、带防
     *  重复注册闩（本服务会重连，不许叠注册）。 */
    private boolean netEvtRegistered;
    private final android.content.BroadcastReceiver
            netEventReceiver =
            new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(
                        android.content.Context c,
                        android.content.Intent intent) {
                    try {
                        String a = intent != null
                                ? intent.getAction()
                                : null;
                        if (android.content.Intent
                                .ACTION_USER_PRESENT
                                .equals(a)) {
                            VoiceAnnouncer
                                    .onUserPresent(
                                            NotificationService
                                                    .this);
                            return;
                        }
                        boolean connected = false;
                        try {
                            android.net.NetworkInfo
                                    ni =
                                    intent.getParcelableExtra(
                                            android.net
                                                    .wifi
                                                    .WifiManager
                                                    .EXTRA_NETWORK_INFO);
                            connected = ni != null
                                    && ni.isConnected();
                        } catch (Throwable ignored) {
                        }
                        VoiceAnnouncer
                                .onWifiStateEvent(
                                        NotificationService
                                                .this,
                                        connected);
                    } catch (Throwable ignored) {
                    }
                }
            };

    private final android.content.BroadcastReceiver
            btEventReceiver =
            new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(
                        android.content.Context c,
                        android.content.Intent intent) {
                    VoiceAnnouncer.onBtEvent(
                            NotificationService.this);
                }
            };

    private final android.content.BroadcastReceiver
            morningPrepReceiver =
            new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(
                        android.content.Context c,
                        final android.content.Intent intent) {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            if (MorningReceiver
                                    .ACTION_NUDGE_PREP
                                    .equals(intent
                                            .getAction())) {
                                handleNudgePrep();
                            } else if (ACTION_XINYU_TEST
                                    .equals(intent
                                            .getAction())) {
                                handleXinyuTest(intent);
                            } else if (MorningReceiver
                                    .ACTION_WORKOFF_PREP
                                    .equals(intent
                                            .getAction())) {
                                handleWorkOffPrep(
                                        intent);
                            } else if (MorningReceiver
                                    .ACTION_SCENE_PREP
                                    .equals(intent
                                            .getAction())) {
                                handleScenePrep(
                                        intent);
                            } else if (MorningReceiver
                                    .ACTION_POLISH_PREP
                                    .equals(intent
                                            .getAction())) {
                                // v1268: 播报润色（票务倒数/
                                // 充电/存储/久屏/通知播报）——
                                // 本接收器已在线程里跑，与
                                // handleScenePrep 同路。
                                handlePolishPrep(
                                        intent);
                            } else if (MorningReceiver
                                    .ACTION_HOME_GREET_PREP
                                    .equals(intent
                                            .getAction())) {
                                handleHomeGreetPrep(
                                        intent);
                            } else if (MorningReceiver
                                    .ACTION_SEVERE_PREP
                                    .equals(intent
                                            .getAction())) {
                                handleSeverePrep();
                            } else if (MorningReceiver
                                    .ACTION_TODAY_LINE_PREP
                                    .equals(intent
                                            .getAction())) {
                                handleTodayLinePrep(
                                        intent);
                            } else if (MorningReceiver
                                    .ACTION_TODAY_WEATHER_REQ
                                    .equals(intent
                                            .getAction())) {
                                handleTodayWeatherReq();
                            } else if (MorningReceiver
                                    .ACTION_DIGEST_TEST_GEN
                                    .equals(intent
                                            .getAction())) {
                                FileLog.i("Morning test"
                                        + " gen recv action="
                                        + intent.getAction());
                                MorningReceiver.testGen(
                                        NotificationService.this,
                                        true);
                            } else if (MorningReceiver
                                    .ACTION_DIGEST_PREP
                                    .equals(intent
                                            .getAction())) {
                                handleDigestPrep(intent);
                            } else if (MorningReceiver
                                    .ACTION_WX_FORECAST_PREP
                                    .equals(intent
                                            .getAction())) {
                                handleWxForecastPrep(
                                        intent);
                            } else {
                                // v1253: 早报线已摘除，未知
                                // action 直接忽略。
                                return;
                            }
                        }
                    }, "morning-prep").start();
                }
            };

    private volatile boolean manualReceiverReady = false;

    private final android.content.BroadcastReceiver
            manualReceiver =
            new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(
                        android.content.Context c,
                        final android.content.Intent intent) {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            handleManualRecognize(intent);
                        }
                    }, "manual-recognize").start();
                }
            };

    private volatile boolean ocrAiReceiverReady = false;

    private final android.content.BroadcastReceiver
            ocrAiReceiver =
            new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(
                        android.content.Context c,
                        final android.content.Intent intent) {
                    if (intent == null) {
                        return;
                    }
                    if (ACTION_OCR_CARD_NOTICE.equals(
                            intent.getAction())) {
                        // v798: 接收方入口对账日志（与
                        // 发送方 OCR card notice sent 配
                        // 对，定位广播到底有没有到）。
                        FileLog.i("OCR card notice recv");
                        handleOcrCardNotice(intent);
                        return;
                    }
                    if (ACTION_TODAY_LINE_NOTICE.equals(
                            intent.getAction())) {
                        handleTodayLineNotice(intent);
                        return;
                    }
                    if (ACTION_PICK_IMAGE.equals(
                            intent.getAction())) {
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                handlePickImage(intent);
                            }
                        }, "pick-image").start();
                        return;
                    }
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            handleOcrAiRecognize(intent);
                        }
                    }, "ocr-ai-recognize").start();
                }
            };

    private void ensureOcrAiReceiver() {
        if (ocrAiReceiverReady) {
            return;
        }
        ocrAiReceiverReady = true;
        try {
            android.content.IntentFilter filter =
                    new android.content.IntentFilter(
                            ACTION_OCR_AI_RECOGNIZE);
            filter.addAction(ACTION_OCR_CARD_NOTICE);
            filter.addAction(ACTION_TODAY_LINE_NOTICE);
            filter.addAction(ACTION_PICK_IMAGE);
            try {
                java.lang.reflect.Method m = android.content
                        .Context.class.getMethod(
                                "registerReceiver",
                                android.content.BroadcastReceiver
                                        .class,
                                android.content.IntentFilter
                                        .class,
                                Integer.TYPE);
                m.invoke(this, ocrAiReceiver, filter, 2);
            } catch (Throwable t) {
                registerReceiver(ocrAiReceiver, filter);
            }
        } catch (Throwable t) {
            FileLog.i("OcrAi receiver fail " + t);
        }
    }

    private void ensureManualReceiver() {
        if (manualReceiverReady) {
            return;
        }
        manualReceiverReady = true;
        try {
            android.content.IntentFilter filter =
                    new android.content.IntentFilter(
                            ACTION_MANUAL_RECOGNIZE);
            try {
                java.lang.reflect.Method m = android.content
                        .Context.class.getMethod(
                                "registerReceiver",
                                android.content.BroadcastReceiver
                                        .class,
                                android.content.IntentFilter
                                        .class,
                                Integer.TYPE);
                m.invoke(this, manualReceiver, filter, 2);
            } catch (Throwable t) {
                registerReceiver(manualReceiver, filter);
            }
        } catch (Throwable t) {
            FileLog.i("Manual receiver fail " + t);
        }
    }

    private void ensureMorningReceiver() {
        if (morningReceiverReady) {
            return;
        }
        morningReceiverReady = true;
        // v735: 今日一句随机刷新链自恢复——NS 每次
        // 起来都顺手把下一次排期续上（另有开机/早
        // 报/到点自续三重保险）。
        MorningReceiver.scheduleTodayLine(this);
        // v1099: 恶劣天气每小时 tick 同样自恢复补排。
        MorningReceiver.scheduleSevereTick(this);
        // v1262: 07:30 维护闹钟与起床时间天气预报闹
        // 钟同样自恢复补排（NS 启动时顺手续上）。
        MorningReceiver.scheduleDigestTick(this);
        MorningReceiver.scheduleWakeForecast(this);
        try {
            android.content.IntentFilter filter =
                    new android.content.IntentFilter(
                            MorningReceiver.ACTION_DIGEST_PREP);
            // v1232: 测试现生成广播由 SystemUI 跨
            // uid 发来，MorningReceiver 清单
            // exported=false 收不到（v1231 实测
            // 生成中后无下文）——改走本动态
            // exported 接收器转交。
            filter.addAction(
                    MorningReceiver
                            .ACTION_DIGEST_TEST_GEN);
            filter.addAction(
                    MorningReceiver.ACTION_NUDGE_PREP);
            filter.addAction(
                    MorningReceiver.ACTION_WORKOFF_PREP);
            filter.addAction(
                    MorningReceiver.ACTION_SCENE_PREP);
            // v1268: 播报润色 PREP（票务倒数/充电/存
            // 储/久屏/通知播报，先交心语写一句再念）。
            filter.addAction(
                    MorningReceiver.ACTION_POLISH_PREP);
            filter.addAction(
                    MorningReceiver.ACTION_SEVERE_PREP);
            filter.addAction(
                    MorningReceiver.ACTION_TODAY_LINE_PREP);
            filter.addAction(
                    MorningReceiver
                            .ACTION_TODAY_WEATHER_REQ);
            // v1262: 天气预报播报组装（起床时间闹钟
            // /诊断「报今天」「报明天」手动按钮）。
            filter.addAction(
                    MorningReceiver
                            .ACTION_WX_FORECAST_PREP);
            // v1189: 到家问候预生成（判定引擎/提
            // 醒侧托来，与 prep 同一个接收器收、
            // 同一条线程跑）。
            filter.addAction(
                    MorningReceiver
                            .ACTION_HOME_GREET_PREP);
            // v1178: 心语主动测试（设置页发来，与
            // prep 同一个接收器收、同一条线程跑）。
            filter.addAction(ACTION_XINYU_TEST);
            try {
                java.lang.reflect.Method m = android.content
                        .Context.class.getMethod(
                                "registerReceiver",
                                android.content.BroadcastReceiver
                                        .class,
                                android.content.IntentFilter
                                        .class,
                                Integer.TYPE);
                m.invoke(this, morningPrepReceiver, filter,
                        2);
            } catch (Throwable t) {
                registerReceiver(morningPrepReceiver,
                        filter);
            }
        } catch (Throwable t) {
            FileLog.i("Morning prep receiver fail " + t);
        }
        // v1207 充电提醒：电池变化即判边沿（低电/
        // 充满），不只等巡检步点。无单独开关，随
        // 心语总开关（MorningReceiver.batteryTick 内判）。
        try {
            android.content.IntentFilter bf =
                    new android.content.IntentFilter(
                            android.content.Intent
                                    .ACTION_BATTERY_CHANGED);
            bf.addAction(android.content.Intent
                    .ACTION_POWER_CONNECTED);
            bf.addAction(android.content.Intent
                    .ACTION_POWER_DISCONNECTED);
            registerReceiver(
                    new android.content.BroadcastReceiver() {
                        @Override
                        public void onReceive(
                                android.content.Context c,
                                android.content.Intent i) {
                            MorningReceiver.batteryTick(
                                    NotificationService.this);
                        }
                    }, bf);
        } catch (Throwable t) {
            FileLog.i("Battery receiver fail " + t);
        }
    }

    private String morningPersonaName() {
        try {
            java.io.File f = new java.io.File(
                    SettingsStore.DIR_PUBLIC
                            + "/persona.txt");
            if (!f.exists()) {
                return "";
            }
            java.io.FileInputStream in =
                    new java.io.FileInputStream(f);
            byte[] buf = new byte[256];
            int n = in.read(buf);
            in.close();
            return n > 0 ? new String(buf, 0, n, "UTF-8")
                    .trim() : "";
        } catch (Throwable t) {
            return "";
        }
    }

    /** v1008: 「对你说话的」组（摘要/早报/回顾/
     * 周总结/心语/主动提醒）生成取词时的人设名
     * 注入：用户给摘要形象填了名字，就在指令段
     * 前拼一句「你的名字是 X。」作人设上下文；
     * 没填名原样返回、保持无名。名字与
     * morningPersonaName 同源读（persona.txt 镜
     * 像，源头是 flymebobo_ai 的 aiPersonaName）。
     * 干活组（打标/记忆/信息核对/手动识别/歌
     * 词/待办）不走这里；这句只给它自称来源，
     * 不给用户称呼加任何要求。 */
    private String withPersonaName(String prompt) {
        String name = morningPersonaName();
        return name.isEmpty() ? prompt
                : "你的名字是" + name + "。" + prompt;
    }

    // v1189: 摘要称谓注入（v1151 的 summaryCall-
    // Name / withSummaryCallName）整套退役——称
    // 谓改由播报口 VoiceAnnouncer 在交付点对出
    // 声文本统一加（callname.txt 改由它读），生
    // 成侧不再要求文案带称呼。见 AiPrompts 与
    // VoiceAnnouncer.spokenWithCallName。

    /** v640: 傍晚巡检——记忆 + 今天的流水喂给 AI，
     * 挑一件最该提醒的事，一句话广播给 SystemUI 闪。 */

// ------------------------------------------------------------
// v1143 / 2.6.0: 心语引擎场景生成（ACTION_SCENE_PREP）
// ------------------------------------------------------------

/** 每日预算落账（引擎全家共用一本账：MR 评估
* 侧读 xinyuFireCount、本处在真正生成成功时
* +1；到家固定句与本地设备句不经此处、不占
* 预算）。 */
static void xinyuCountFire(
android.content.SharedPreferences places) {
try {
String today = new java.text.SimpleDateFormat(
"yyyy-MM-dd", java.util.Locale.US)
.format(new java.util.Date());
android.content.SharedPreferences.Editor ed =
places.edit();
if (!today.equals(places.getString(
"xinyuFireDate", ""))) {
ed.putString("xinyuFireDate", today);
ed.putInt("xinyuFireCount", 1);
} else {
ed.putInt("xinyuFireCount",
places.getInt("xinyuFireCount", 0)
+ 1);
}
ed.putLong("xinyuLastFireAt",
System.currentTimeMillis());
ed.apply();
} catch (Throwable ignored) {
}
}

private static String sceneBriefKey(String scene) {
if ("depart".equals(scene)) {
return AiPrompts.KEY_DEPART;
}
if ("care".equals(scene)) {
return AiPrompts.KEY_CARE;
}
if ("meal".equals(scene)) {
return AiPrompts.KEY_MEAL;
}
if ("commute".equals(scene)) {
return AiPrompts.KEY_COMMUTE;
}
if ("bedtime".equals(scene)) {
return AiPrompts.KEY_BEDTIME;
}
if ("leisure".equals(scene)) {
return AiPrompts.KEY_LEISURE;
}
if ("todo".equals(scene)) {
return AiPrompts.KEY_TODOAI;
}
// v1254: 10 条新功能场景简报键（wei 2026-12-14
// 定「全部都加」；场景 id 见 XinyuCls.NEW_IDS）。
if ("listen".equals(scene)) {
return AiPrompts.KEY_LISTEN;
}
// v1329: 追剧推荐场景简报键。
if ("drama".equals(scene)) {
return AiPrompts.KEY_DRAMA;
}
if ("restock".equals(scene)) {
return AiPrompts.KEY_RESTOCK;
}
if ("go-work".equals(scene)) {
return AiPrompts.KEY_GOWORK;
}
if ("meds".equals(scene)) {
return AiPrompts.KEY_MEDS;
}
if ("weekend".equals(scene)) {
return AiPrompts.KEY_WEEKEND;
}
if ("payday".equals(scene)) {
return AiPrompts.KEY_PAYDAY;
}
if ("shop-arrive".equals(scene)) {
return AiPrompts.KEY_SHOP_ARRIVE;
}
if ("sit-long".equals(scene)) {
return AiPrompts.KEY_SIT_LONG;
}
if ("shop-visit".equals(scene)) {
return AiPrompts.KEY_SHOP_VISIT;
}
if ("relay".equals(scene)) {
return AiPrompts.KEY_RELAY;
}
return null;
}

private static String sceneBriefDef(String scene) {
if ("depart".equals(scene)) {
return AiPrompts.DEPART_DEFAULT;
}
if ("care".equals(scene)) {
return AiPrompts.CARE_DEFAULT;
}
if ("meal".equals(scene)) {
return AiPrompts.MEAL_DEFAULT;
}
if ("commute".equals(scene)) {
return AiPrompts.COMMUTE_DEFAULT;
}
if ("bedtime".equals(scene)) {
return AiPrompts.BEDTIME_DEFAULT;
}
if ("leisure".equals(scene)) {
return AiPrompts.LEISURE_DEFAULT;
}
if ("todo".equals(scene)) {
return AiPrompts.TODOAI_DEFAULT;
}
// v1254: 10 条新功能场景简报默认词（见
// XinyuCls.NEW_IDS）。
if ("listen".equals(scene)) {
return AiPrompts.LISTEN_DEFAULT;
}
// v1329: 追剧推荐场景简报默认词。
if ("drama".equals(scene)) {
return AiPrompts.SHOW_DEFAULT;
}
if ("restock".equals(scene)) {
return AiPrompts.RESTOCK_DEFAULT;
}
if ("go-work".equals(scene)) {
return AiPrompts.GOWORK_DEFAULT;
}
if ("meds".equals(scene)) {
return AiPrompts.MEDS_DEFAULT;
}
if ("weekend".equals(scene)) {
return AiPrompts.WEEKEND_DEFAULT;
}
if ("payday".equals(scene)) {
return AiPrompts.PAYDAY_DEFAULT;
}
if ("shop-arrive".equals(scene)) {
return AiPrompts.SHOP_ARRIVE_DEFAULT;
}
if ("sit-long".equals(scene)) {
return AiPrompts.SIT_LONG_DEFAULT;
}
if ("shop-visit".equals(scene)) {
return AiPrompts.SHOP_VISIT_DEFAULT;
}
if ("relay".equals(scene)) {
return AiPrompts.RELAY_DEFAULT;
}
return null;
}

/** 场景素材 → 心语主词生成 → ACTION_SCENE 闪
* 送。纪律：预算在此复核（评估到生成之间可能
* 已被别的开口占满）；AI 回空/失败一律沉默
* （记 declined + skip 分因），绝不回落模板
* 句；生成成功才落预算账。 */
    /** v1280: 场景心语读全素材（wei 2026-12-16 定）——
     * 场景自己的素材之外，另拼一份全貌素材：天气
     * （weather_live.txt，回家问候同款解析）＋记
     * 忆本全文（今日闲话同款
     * promptTextForXinyu(CHAT)，只认已转正条目）
     * ＋联网新鲜事（今日闲话同款 webOn 门＋
     * fetchTodayFreshNews）。日程与通知摘要在 NS
     * 侧没有现成取数口（行程卡在 SystemUI 内存
     * 里、通知摘要是面板的 lightAiSummary），不
     * 新造一套——各场景 material 自带的日程片段
     * （出门/通勤/睡前等）照常在；关系素材已在
     * handleScenePrep 里另拼 relMat，不重复。
     * 全空就回空串，不改场景素材。 */
    private String sceneFullMaterial() {
        try {
            StringBuilder full = new StringBuilder();
            try {
                java.io.File wf = new java.io.File(
                        SettingsStore.DIR_PUBLIC
                                + "/weather_live.txt");
                if (wf.exists()) {
                    String raw = new String(
                            java.nio.file.Files.readAllBytes(
                                    wf.toPath()), "UTF-8");
                    String[] f = raw.split("\u0001");
                    long now = System.currentTimeMillis();
                    long wxAt = 0;
                    try {
                        wxAt = Long.parseLong(f[6].trim());
                    } catch (Throwable ignored) {
                    }
                    if (f.length > 6 && wxAt > 0
                            && now - wxAt < 3L * 3600000L
                            && !f[1].trim().isEmpty()) {
                        StringBuilder wx = new StringBuilder();
                        wx.append("今天天气")
                                .append(f[1].trim());
                        if (!f[5].trim().isEmpty()) {
                            wx.append("，现在")
                                    .append(f[5].trim())
                                    .append("度");
                        }
                        appendTodayPart(full, "天气",
                                wx.toString());
                    }
                }
            } catch (Throwable ignored) {
            }
            try {
                android.content.SharedPreferences feats =
                        getSharedPreferences(
                                "flymebobo_features",
                                android.content.Context
                                        .MODE_PRIVATE);
                if (feats.getBoolean("aiMemory", true)) {
                    appendTodayPart(full, "你的记忆本",
                            XinyuEnh.promptTextForXinyu(this,
                                    AiMemory.load(this),
                                    XinyuCls.CHAT));
                }
            } catch (Throwable ignored) {
            }
            try {
                if (XinyuEnh.webOn(this)) {
                    appendTodayPart(full, "最近的新鲜事",
                            fetchTodayFreshNews());
                }
            } catch (Throwable ignored) {
            }
            if (full.length() == 0) {
                return "";
            }
            return "\n【全貌素材：读一遍、有全貌就好，"
                    + "不是每样都得写进话里】\n"
                    + full.toString();
        } catch (Throwable t) {
            return "";
        }
    }

private void handleScenePrep(
android.content.Intent intent) {
String scene = intent.getStringExtra("scene");
if (scene == null) {
scene = "";
}
String material = intent.getStringExtra(
"material");
String matKind = intent.getStringExtra(
"matKind");
try {
android.content.SharedPreferences places =
getSharedPreferences(
"flymebobo_places",
android.content.Context
.MODE_PRIVATE);
// v1207: 次数/冷却取消；安静时段 + 题材静默
// 生成侧复核（待办跟进不被题材静默拦，靠
// 「不是待办」逐件学习）。
// v1260: 手动测试（manualTest=true，诊断「立即检
// 测」发来）：安静时段不拦（用户现在要听）；题
// 材静默只在解除拦截（测试）开着时放行；去重账
// 只在关闭去重（测试）开着时放行；生成成功也不
// 写去重账（测试不污染正常触发）。
boolean manualTest = intent.getBooleanExtra(
MorningReceiver.EXTRA_MANUAL_TEST, false);
boolean diagBypass = intent.getBooleanExtra(
MorningReceiver.EXTRA_DIAG_BYPASS, false);
boolean diagNoDedup = intent.getBooleanExtra(
MorningReceiver.EXTRA_DIAG_NODEDUP, false);
// v1282: 诊断真路测试（recoTest 发来的 prep）——
// 生成侧放行挂卡（manualTest 照常不写去重账），
// 成败回 testfb。
boolean recoRealTest = intent.getBooleanExtra(
MorningReceiver.EXTRA_RECO_REAL_TEST, false);
String recoTestTag = intent.getStringExtra(
MorningReceiver.EXTRA_TEST_TAG);
String shopKey = intent.getStringExtra(
MorningReceiver.EXTRA_SHOP_KEY);
String dedupKey = intent.getStringExtra(
MorningReceiver.EXTRA_DEDUP_KEY);
// v1329: 风格推荐（这次按哪个风格/类型推；
// 空＝不是风格推荐）。
String style = intent.getStringExtra(
MorningReceiver.EXTRA_STYLE);
if (!manualTest && XinyuEnh.inQuietHours(this)) {
FileLog.i("Xinyu skip trigger=scene scene="
+ scene + " why=quiet-hours");
return;
}
if (!"todo".equals(scene)
&& !(manualTest && diagBypass)
&& XinyuEnh.isTopicSilent(this,
XinyuEnh.topicOf(scene))) {
FileLog.i("Xinyu skip trigger=scene scene="
+ scene + " why=topic-silent");
if (recoRealTest) {
reportRecoRealTest(recoTestTag, false,
"没测成：题材静默（"
+ XinyuEnh.topicOf(scene) + "）");
}
return;
}
// v1248: 心语九小类 AI 开关——场景心语关了不生成
// 不念；待办跟进场景（todo）走 aiCls_todoai。
// v1257: 12 条并入场景心语（wei 2026-12-15 定）——
// 巡检/下班＋10 条新功能不再各走自己的 aiCls_<场景
// id>，全部走 aiCls_scene（关场景心语 12 条都不生
// 成、不念，开着照常）；todo 仍走 aiCls_todoai。
// 12 条的 aiCls_<id> 旧键留作迁移兼容、无人再读
// （默认全开，老用户升级后 12 条跟场景心语走）。
String sceneCls = "todo".equals(scene)
        ? XinyuCls.TODOAI : XinyuCls.SCENE;
if (!XinyuCls.aiOn(this, sceneCls)) {
FileLog.i("Xinyu skip trigger=scene scene="
+ scene + " why=aiCls-off");
if (recoRealTest) {
reportRecoRealTest(recoTestTag, false,
"没测成：场景心语 AI 开关关着");
}
return;
}
// v1254: 同素材去重（触发侧记「已说」账，生成
// 前检查——生成成功才落账，见下 sendBroadcast
// 后）：⑧ 久坐与 CARE 在司关心同一小时只说
// 一个（任一在另一方 60 分钟内已发则跳过）；
// ⑨ 常去的店与 ⑦ 商家到达同店只提一条、商家
// 那条优先（触发入口目前不带店标识，先按天级
// 实现：shop-arrive 当天已发则 shop-visit 跳
// 过；待触发入口带店标识后收窄到同店，见交付
// 说明）。
long nowMs = System.currentTimeMillis();
// v1260: ⑦⑨ 按店去重（触发入口带店标识后收窄到
// 同店；没带店标识时退回天级）；关闭去重（测试）
// 开着的手动测试跳过去重账。
if (!(manualTest && diagNoDedup)) {
if ("sit-long".equals(scene)) {
long careAt = places.getLong(
"sceneFiredAt_care", 0);
if (nowMs - careAt < 60L * 60000L) {
FileLog.i("Xinyu skip trigger=scene scene="
+ scene + " why=dedup-care-hour");
return;
}
}
if ("care".equals(scene)) {
long sitAt = places.getLong(
"sceneFiredAt_sit-long", 0);
if (nowMs - sitAt < 60L * 60000L) {
FileLog.i("Xinyu skip trigger=scene scene="
+ scene + " why=dedup-sit-long-hour");
return;
}
}
if ("shop-arrive".equals(scene) && shopKey != null) {
String todayDay = new java.text.SimpleDateFormat(
"yyyy-MM-dd", java.util.Locale.US)
.format(new java.util.Date(nowMs));
if (todayDay.equals(places.getString(
"sceneFiredKey_shop-arrive_" + shopKey, ""))) {
FileLog.i("Xinyu skip trigger=scene scene="
+ scene + " why=dedup-shop-arrive-shop");
return;
}
}
if ("shop-visit".equals(scene)) {
String todayDay = new java.text.SimpleDateFormat(
"yyyy-MM-dd", java.util.Locale.US)
.format(new java.util.Date(nowMs));
if (shopKey != null && todayDay.equals(
places.getString("sceneFiredKey_shop-arrive_"
+ shopKey, ""))) {
FileLog.i("Xinyu skip trigger=scene scene="
+ scene + " why=dedup-shop-arrive-shop");
if (recoRealTest) {
reportRecoRealTest(recoTestTag, false,
"没测成：去重拦下（今天已推过这家店；"
+ "开「关闭去重（测试）」再测）");
}
return;
}
if (shopKey != null && todayDay.equals(
places.getString("sceneFiredKey_shop-visit_"
+ shopKey, ""))) {
FileLog.i("Xinyu skip trigger=scene scene="
+ scene + " why=dedup-shop-visit-shop");
if (recoRealTest) {
reportRecoRealTest(recoTestTag, false,
"没测成：去重拦下（今天已推过这家店；"
+ "开「关闭去重（测试）」再测）");
}
return;
}
if (shopKey == null && todayDay.equals(
places.getString(
"sceneFiredDay_shop-arrive", ""))) {
FileLog.i("Xinyu skip trigger=scene scene="
+ scene + " why=dedup-shop-arrive-day");
return;
}
}
}
android.content.SharedPreferences aiPrefs =
getSharedPreferences("flymebobo_ai",
android.content.Context
.MODE_PRIVATE);
String apiKey = multiKey("xinyu", AiKey.decrypt(
aiPrefs.getString("aiKey", "")));
boolean useAicy = aiFreeFirst(
                    MultiApi.FN_XINYU);
if (!useAicy && (apiKey == null
|| apiKey.isEmpty())) {
places.edit().putLong(
"sceneDeclinedAt_" + scene,
System.currentTimeMillis()).apply();
FileLog.i("Xinyu skip trigger=scene scene="
+ scene + " why=no-channel");
if (recoRealTest) {
reportRecoRealTest(recoTestTag, false,
"没测成：没有可用通道（心语 Key 未配且"
+ "免费档不可用）");
}
return;
}
String name = morningPersonaName();
String who = name.isEmpty()
? "贴身助理": "「" + name + "」";
String briefKey = sceneBriefKey(scene);
extractTodosFromMaterial(material);
String[] relMat = new String[]{"", ""};
try {
android.content.SharedPreferences feats =
getSharedPreferences("flymebobo_features",
android.content.Context.MODE_PRIVATE);
if (feats.getBoolean("aiMemory", true)) {
relMat = XinyuPeopleTodo.relationMaterial(this,
(material == null ? "" : material) + " "
+ intent.getStringExtra("todoTitle"), false);
}
} catch (Throwable ignored) {
}
aiFastOverride.set(Boolean.FALSE);
// v1329: 全素材只取一次（里面有联网新鲜事的
// Bing 抓取，取两次就抓两次）；风格推荐时从
// 新鲜事里挑最新那首/那部（同风格、没听过/没
// 看过），挑不到就不写「最新可推」行、不编。
String fullMat = sceneFullMaterial();
String latestLine = "";
String latestPick = "";
if (style != null && !style.isEmpty()) {
boolean drama = "drama".equals(scene);
java.util.List<String> cands = drama
? StyleReco.freshDramaTitles(fullMat)
: StyleReco.freshSongTitles(fullMat);
java.util.Set<String> known = drama
? StyleReco.watchedDramas(this)
: StyleReco.heardSongs(this);
latestPick = StyleReco.pickLatest(
drama ? StyleReco.KIND_DRAMA
: StyleReco.KIND_SONG,
style, cands, known, null);
if (!latestPick.isEmpty()) {
StyleReco.recordLatestList(this,
drama ? StyleReco.KIND_DRAMA
: StyleReco.KIND_SONG, cands);
latestLine = "\n最新可推（优先从这里挑，不要编"
+ (drama ? "剧名" : "歌名") + "）：《"
+ latestPick + "》";
FileLog.i("StyleReco latest kind="
+ (drama ? "drama" : "song")
+ " style=" + style + " pick=" + latestPick);
} else {
FileLog.i("StyleReco latest none kind="
+ (drama ? "drama" : "song")
+ " style=" + style);
}
}
String prompt = "\n"
+ withPersonaName(AiPrompts.get(this,
AiPrompts.KEY_XINYU,
AiPrompts.XINYU_DEFAULT))
+ (briefKey!= null
? "\n\n"
+ withPersonaName(
AiPrompts.get(this,
briefKey,
sceneBriefDef(
scene)))
: "")
// v1262: 睡前提醒那句的天气预报 AI 推荐——开
// 关开着时把推荐指令追加进睡前提示词（AI 在
// 晚安句里顺带给一句天气建议）；关着不追加、
// 不送天气/日程给 AI，晚安句只报本地天气。
+ (("bedtime".equals(scene)
&& MorningReceiver.wxAdviceOn(this))
? "\n\n"
+ withPersonaName(
AiPrompts.get(this,
AiPrompts.KEY_WX_ADVICE,
AiPrompts.WX_ADVICE_DEFAULT))
: "")
+ "\n\n"
+ (material == null? "": material)
+ latestLine
+ fullMat
+ ("todo".equals(scene)
? "\n这是待办跟进提醒：自然说清办什么、为什么这时候提、截止什么时候；不要编完成状态。"
: "")
+ relMat[0]
+ "\n" + XinyuTime.timeBlock()
+ XinyuEnh.feedbackPrompt(this)
+ "\n（以" + who + "的身份说。）";
String r = rowAsk(MultiApi.FN_XINYU, useAicy,
"你是" + who + "，只输出正文。",
multiBase("xinyu", aiPrefs.getString("aiBase", "https://api.deepseek.com")),
apiKey,
multiModel("xinyu", aiPrefs.getString("aiModel", "deepseek-chat")), prompt);
String t = cleanNudgeReply(r);
// v1365: 本地兜底校验——说错钟点重生成一次，再错不上。
int saidHour = XinyuTime.wrongHour(t);
if (t != null && saidHour >= 0) {
FileLog.i("Xinyu time-guard retry"
+ " trigger=scene scene=" + scene
+ " said=" + saidHour);
r = rowAsk(MultiApi.FN_XINYU, useAicy,
"你是" + who + "，只输出正文。",
multiBase("xinyu", aiPrefs.getString("aiBase", "https://api.deepseek.com")),
apiKey,
multiModel("xinyu", aiPrefs.getString("aiModel", "deepseek-chat")), prompt);
t = cleanNudgeReply(r);
saidHour = XinyuTime.wrongHour(t);
if (t != null && saidHour >= 0) {
FileLog.i("Xinyu time-guard drop"
+ " trigger=scene scene=" + scene
+ " said=" + saidHour);
t = null;
r = null;
}
}
if (t == null) {
places.edit().putLong(
"sceneDeclinedAt_" + scene,
System.currentTimeMillis()).apply();
FileLog.i("Xinyu skip trigger=scene scene="
+ scene + " why="
+ (r == null? "ai-fail"
: "ai-silent"));
if (recoRealTest) {
reportRecoRealTest(recoTestTag, false,
"没测成：AI 生成失败（"
+ (r == null? "ai-fail" : "ai-silent") + "）");
}
return;
}
android.content.Intent out =
new android.content.Intent(
MorningReceiver.ACTION_SCENE);
out.setPackage("com.android.systemui");
out.putExtra("text", t);
out.putExtra("kind", scene);
out.putExtra("aiGen", true);
out.putExtra("xid", "scene-" + scene + "-"
+ System.currentTimeMillis());
if (intent.getStringExtra("todoId") != null) {
out.putExtra("todoId",
intent.getStringExtra("todoId"));
out.putExtra("todoWhy",
intent.getStringExtra("todoWhy"));
}
// v1282: 诊断真路测试——testTag 与解除拦截随
// ACTION_SCENE 透传到 SystemUI（XposedEntry
// 收下置位：30 秒同文去重跳过、语音漏斗临时
// 静默门放行；生产路不带这两 extra，行为不
// 变）。
if (recoRealTest) {
if (recoTestTag != null) {
out.putExtra("testTag", recoTestTag);
}
out.putExtra(MorningReceiver.EXTRA_DIAG_BYPASS,
diagBypass);
}
sendBroadcast(out);
// v1271: 推荐动作卡——心语开口问推荐（歌/店/
// 东西）时面板上留一张带动作的问答卡（点「放」
// 拉起音乐 App 接着放，点「打开看看」打开 App
// 并自动搜出那个东西）。手动测试不留卡（诊断
// 行直接测动作本身）。
// v1282: 诊断真路测试例外——recoRealTest 时经
// 正常 offer() 挂卡（队尾、不插队首），生成完
// 回 testfb（见 reportRecoRealTestResult）。
RecoCard.Card offeredReco = maybeOfferRecoCard(scene, material, shopKey,
        dedupKey, t, manualTest,
        intent.getStringExtra(
                MorningReceiver.EXTRA_RECO_NAME),
        intent.getStringExtra(
                MorningReceiver.EXTRA_RECO_APP),
        recoRealTest, style, latestPick);
// v1286: 提到就上面板——这句没拿到推荐卡、
// 但提到了某个具体的名字（歌/店/东西/
// 游戏/App），也上一张卡（能点开/放），
// 不用等正式推荐。
if (offeredReco == null) {
    maybeOfferMentionCard(scene, t, manualTest,
            recoRealTest);
}
if (recoRealTest) {
reportRecoRealTestResult(recoTestTag,
offeredReco, scene, t);
}
xinyuCountFire(places);
// v1254: 同素材去重落账（只在生成成功后记）：
// sceneFiredAt_<scene> 毫秒时间戳（⑧ 久坐与
// CARE 同一小时只说一个用）、sceneFiredDay_<
// scene> 当天 yyyy-MM-dd（⑦⑨ 同店只提一条
// 天级用、① 常听当天已推用）。账落
// flymebobo_places，与 xinyuCountFire 同本。
// v1260: 手动测试不写账（测试不污染正常触发）；
// 按条/按店账 sceneFiredKey_<scene>_<key>（补货
// 按件、吃药按时间点、周末按周、⑦⑨ 按店）只在
// 正常触发成功后记。
if (!manualTest) {
try {
String todayDay = new java.text.SimpleDateFormat(
"yyyy-MM-dd", java.util.Locale.US)
.format(new java.util.Date(
System.currentTimeMillis()));
android.content.SharedPreferences.Editor ed =
places.edit()
.putLong("sceneFiredAt_" + scene,
System.currentTimeMillis())
.putString("sceneFiredDay_" + scene, todayDay);
if (dedupKey != null) {
ed.putString("sceneFiredKey_" + scene + "_"
+ dedupKey, todayDay);
}
if (shopKey != null
&& ("shop-arrive".equals(scene)
|| "shop-visit".equals(scene))) {
ed.putString("sceneFiredKey_" + scene + "_"
+ shopKey, todayDay);
}
ed.apply();
} catch (Throwable ignored) {
}
}
// v1202: 历史 + 真素材落盘（素材与联网页展开）。
try {
org.json.JSONObject mats = XinyuEnh.materialsOf(
null, null, null, null, null, relMat[1]);
if (material != null && !material.trim().isEmpty()) {
String mm = material.trim();
mats.put("scene", mm.length() > 300
? mm.substring(0, 300) + "…" : mm);
}
String sSrc = aiProvTl.get();
                        if (sSrc == null) {
                            sSrc = useAicy
                                    ? "free" : "paid";
                        }
XinyuEnh.recordHistory(this, scene, t,
sSrc == null ? "" : sSrc, mats);
} catch (Throwable ignored) {
}
FileLog.i("Xinyu fired trigger=scene scene="
+ scene + " picked="
+ (matKind == null? "": matKind)
+ " text=" + t);
} catch (Throwable t) {
FileLog.i("Xinyu scene prep fail scene="
+ scene + " " + t);
} finally {
aiFastOverride.remove();
}
}

/** v1189: 到家问候预生成（ACTION_HOME_GREET_
* PREP）——wei 定：到家提醒问候语改心语现编、
* 固定句退兜底；即时性不破靠预生成：判定引擎
* 进入接近到家阶段（找家会话/证明态）或提醒出
* 声后托到这里，现编一句写进独立缓存账
* flymebobo_greet（GreetCacheFile），落判当场
* 由 SystemUI 侧 deliverHomeRemind 直读念缓存。
* 口径：不查、也不计心语每日预算（与固定问候
* 原豁免一致，仿 severeUrgentCheck 的预算外写
* 法）；生成失败只打回执、静默回落固定句，绝
* 不重试轰炸通道。extras：form=switch|plain
* （生成时按耳机在场定的形——switch 时把「播
* 报已切到扬声器」的事实喂进素材让它自然带
* 出）、consumed=true 表示上一句已被念掉：
* 先清缓存再编，编不出就留空（下次到家走固
* 定句，不许旧句被重念）。 */
private void replyHomeGreetTest(long token,
String tag, boolean ok, String reason) {
replyHomeGreetTest(token, tag, ok, reason,
null, null, 0L);
}

// v1223: 回执带回句子本体——交付侧 SystemUI
// 跨 uid 读不到 App 私有 prefs 缓存文件（wei
// 00:05 实证 ok 回来仍「无缓存」），句子随广
// 播进 SystemUI 内存缓存，文件缓存只作回落。
// 非测试预生成（token=0）同样回，真实到家落
// 判念内存缓存，不再单靠文件回读。
private void replyHomeGreetTest(long token,
String tag, boolean ok, String reason,
String greetText, String greetForm,
long greetAt) {
try {
android.content.Intent it =
new android.content.Intent(
VoiceAnnouncer.ACTION_HOME_REMIND_TEST);
it.setPackage("com.android.systemui");
it.putExtra("greetPrepDone", true);
it.putExtra("greetOk", ok);
it.putExtra("greetReason",
reason == null ? "" : reason);
it.putExtra("testToken", token);
it.putExtra("tag", tag == null ? "" : tag);
if (greetText != null) {
it.putExtra("greetText", greetText);
it.putExtra("greetForm",
greetForm == null ? "" : greetForm);
it.putExtra("greetAt", greetAt);
}
sendBroadcast(it);
} catch (Throwable ignored) {
}
}

    /** v1282: 诊断真路测试回执（只在 recoRealTest
     * 时发；生产路与触发检测路 tag 为空，不发）。 */
    private void reportRecoRealTest(String tag,
            boolean ok, String detail) {
        if (tag == null || tag.isEmpty()) return;
        try {
            VoiceAnnouncer.reportTestResult(this, tag,
                    ok, detail);
        } catch (Throwable ignored) {
        }
    }

    /** v1282: 诊断真路测试最终回执——生成完核验
     * 卡进队没有，再回 testfb（药丸已闪送在先，
     * 回执只报卡这一步的实情，不谎报药丸）。 */
    private void reportRecoRealTestResult(String tag,
            RecoCard.Card offered, String scene,
            String text) {
        if (tag == null || tag.isEmpty()) return;
        try {
            if (offered == null) {
                reportRecoRealTest(tag, false,
                        "没挂卡：心语已生成并闪送，但"
                        + "推荐卡没挂上（歌名/店名没取"
                        + "到，见日志 RecoCard skip）");
                return;
            }
            if (!RecoCard.containsId(this, offered.id)) {
                reportRecoRealTest(tag, false,
                        "没进队：心语已生成并闪送，但"
                        + "卡没进推荐队（见日志 "
                        + "RecoCard offer）");
                return;
            }
            String label;
            if ("song".equals(offered.kind)) {
                label = "推荐歌《" + offered.name + "》";
            } else if ("item".equals(offered.kind)) {
                label = "推荐东西「" + offered.name + "」";
            } else {
                label = "推荐店「" + offered.name + "」";
                org.json.JSONObject link =
                        RecoCard.findLink(this, "shop",
                                offered.name, offered.pkg);
                label = label + (link == null
                        ? "（搜索档，记忆里还没链接）"
                        : "（直达档，记忆里有这家链接）");
            }
            String say = text == null ? "" : text;
            if (say.length() > 30) {
                say = say.substring(0, 30) + "…";
            }
            reportRecoRealTest(tag, true,
                    "真路已跑：" + label
                    + "｜心语已生成并闪送（药丸走正常"
                    + "通道）｜卡已进队（正常路径，非"
                    + "直插）｜心语说：「" + say
                    + "」｜请开面板看卡，点「放」/"
                    + "「打开看看」验动作");
            FileLog.i("RecoTest real-flow done kind="
                    + offered.kind + " name="
                    + offered.name + " id=" + offered.id);
        } catch (Throwable t) {
            FileLog.i("RecoTest real-flow report fail " + t);
        }
    }

/** v1271: 推荐动作卡进队（只在 listen/restock/
 * shop-arrive/shop-visit 四条推荐场景上挂卡，
 * 其余提醒只出声不挂卡）。歌名从心语说的那句
 * 里取《》、取不到取素材里第一个《》、再没有
 * 就不挂卡（不编造歌名）；店名用 shopKey；补
 * 货品名与渠道由触发侧随 prep 一起发来。
 * v1282: 返回挂上的卡（没挂上回 null，供诊断
 * 真路测试核验进队）；recoRealTest=true 时手
 * 动测试也挂卡（经正常 offer() 进队尾；卡 id
 * 带 reco-test- 前缀，只为面板侧认手动测试卡、
 * 安静时段不拦显示），其余手动测试仍不挂卡；
 * listen 分支歌名取不到时用触发侧随 prep 发来
 * 的 recoName 兜底（诊断测试带「退后」，生产
 * 路不带、不影响）。 */
private RecoCard.Card maybeOfferRecoCard(String scene,
String material, String shopKey,
String dedupKey, String text,
boolean manualTest, String recoName,
String recoApp, boolean recoRealTest,
String style, String latestPick) {
try {
if ((manualTest && !recoRealTest) || text == null
|| text.isEmpty()) {
return null;
}
RecoCard.Card c = new RecoCard.Card();
c.scene = scene == null ? "" : scene;
c.text = text;
c.style = style == null ? "" : style;
c.createdAt = System.currentTimeMillis();
// v1282: 诊断真路测试卡 id 带 reco-test- 前缀
// （面板侧凭此前缀认手动测试卡，安静时段不拦
// 显示；进队仍走正常 offer()，不插队首）。
c.id = recoRealTest
? RecoCard.TEST_ID_PREFIX + c.scene + "-"
+ c.createdAt
: "reco-" + c.scene + "-"
+ c.createdAt;
if ("listen".equals(scene)) {
c.kind = "song";
String name = RecoCard.parseSongName(text);
if (name.isEmpty()) {
name = RecoCard.parseSongName(material);
}
// v1282: 仍取不到时用 recoName 兜底（诊断测
// 试带「退后」；生产路不带这 extra，不影响）。
if (name.isEmpty() && recoName != null
&& !recoName.isEmpty()) {
name = recoName;
FileLog.i("RecoCard listen fallback recoName="
+ name);
}
// v1329: 风格推荐时再用最新可推兜底（新鲜事
// 里挑出来的那首，AI 没写进话里时用它挂卡）。
if (name.isEmpty() && latestPick != null
&& !latestPick.isEmpty()) {
name = latestPick;
FileLog.i("RecoCard listen fallback latestPick="
+ name);
}
if (name.isEmpty()) {
FileLog.i("RecoCard skip listen:"
+ " no song parsed");
return null;
}
// v1329: 风格推荐必须是没听过的（「再听一遍」
// 的老常听推荐不走这道：style 为空时不拦）。
if (!c.style.isEmpty()
&& StyleReco.heardSongs(this)
.contains(StyleReco.norm(name))) {
FileLog.i("RecoCard skip listen: already heard"
+ " style=" + c.style + " song=" + name);
return null;
}
c.name = name;
c.keyword = name;
String pkg = "";
try {
if (musicController != null) {
pkg = musicController
.getPackageName();
}
} catch (Throwable ignored) {
}
// v1351: 歌卡的目标包只认音乐 App——当前会话
// 也可能是非音乐 App（Facebook 视频也有媒体会
// 话）；非音乐的会话包/账面值都不要，空着让
// 下游按表挑。
if (pkg == null || pkg.isEmpty()
|| !RecoCard.isKnownMusicPkg(pkg)) {
pkg = RecoCard.readLastMusicPkg(this);
}
c.pkg = pkg == null ? "" : pkg;
} else if ("drama".equals(scene)) {
// v1329: 追剧推荐卡——剧名从话里/素材里/最
// 新可推里取，必须是没看过的；点「打开」进
// 视频 App 搜这部剧（搜剧深链见 resolveOpen）。
c.kind = "video";
String name = parseShowName(text);
if (name == null || name.isEmpty()) {
name = parseShowName(material);
}
if ((name == null || name.isEmpty())
&& latestPick != null && !latestPick.isEmpty()) {
name = latestPick;
FileLog.i("RecoCard drama fallback latestPick="
+ name);
}
if (name == null || name.isEmpty()) {
FileLog.i("RecoCard skip drama:"
+ " no show parsed");
return null;
}
if (StyleReco.watchedDramas(this)
.contains(StyleReco.norm(name))) {
FileLog.i("RecoCard skip drama: already watched"
+ " show=" + name);
return null;
}
c.name = name;
c.keyword = name;
c.pkg = RecoCard.videoAppPkg(this);
} else if ("follow".equals(scene)) {
// v1344: 追剧更新卡——scene=follow 本身就是剧（wei
// 2026-12-19 19:51 定：用来源场景本身带的类型定，
// 不凭标题猜）。剧名只从《》里取（取名字，不定
// kind）；取不到不上卡，不猜。追的是已在追的剧，
// 不走 drama 分支那道「已看过跳过」（follow 就是
// 更新提醒，跳了就没卡了）。点「打开」进视频 App。
c.kind = "video";
String name = MediaPlay.bracketName(text);
if (name == null || name.isEmpty()) {
name = MediaPlay.bracketName(material);
}
if (name == null || name.isEmpty()) {
FileLog.i("RecoCard skip follow:"
+ " no show parsed");
return null;
}
c.name = name;
c.keyword = name;
c.pkg = RecoCard.videoAppPkg(this);
} else if ("meal".equals(scene)) {
// v1329: 附近美食推荐卡——只有附近推荐才走
// 地图（wei 2026-12-19 04:59 定）；没挑到
// 店（recoName 为空）不挂卡。
// v1372: 点单时间推来的店（recoApp=美团）走
// 店卡（kind=shop，美团内搜这家），不走导航。
if (recoName == null || recoName.isEmpty()) {
FileLog.i("RecoCard skip meal:"
+ " no food pick");
return null;
}
if (PKG_MEITUAN.equals(recoApp)) {
c.kind = "shop";
c.name = recoName;
c.keyword = recoName;
c.pkg = PKG_MEITUAN;
} else {
c.kind = "navi";
c.name = recoName;
c.keyword = recoName;
c.pkg = recoApp != null && !recoApp.isEmpty()
? recoApp : RecoCard.PKG_AMAP;
}
} else if ("restock".equals(scene)) {
c.kind = "item";
String name = recoName != null
&& !recoName.isEmpty() ? recoName
: (dedupKey == null ? ""
: dedupKey);
if (name.isEmpty()) {
FileLog.i("RecoCard skip restock:"
+ " no item name");
return null;
}
c.name = name;
c.keyword = name;
// 渠道不明默认走淘宝搜（自定口径，
// 见交付说明，等 wei 纠）。
c.pkg = recoApp != null
&& !recoApp.isEmpty() ? recoApp
: RecoCard.PKG_TAOBAO;
} else if ("shop-arrive".equals(scene)
|| "shop-visit".equals(scene)) {
// v1328: 店卡看推荐来源——只有附近推荐才走地图。
// v1288 旧口径（shop-visit 一律导航）已被取代：
// 来源 App 非空且不是高德时，走来源 App（kind=shop，
// 打开来源 App 搜这家店）；来源是高德或没有来源时
// 才按场景走（shop-visit→导航/高德，shop-arrive→
// 美团搜）。生产侧 shop-visit 只在店在附近（60 米
// 内）时才触发，本就是附近推荐；诊断测试不校验距
// 离，靠 recoApp 传来源。
if (recoApp != null && !recoApp.isEmpty()
&& !RecoCard.PKG_AMAP.equals(recoApp)) {
FileLog.i("RecoCard shop src pkg=" + recoApp
+ " name=" + shopKey);
}
String[] shopKp = RecoCard.shopKindPkgFor(scene, recoApp);
c.kind = shopKp[0];
if (shopKey == null || shopKey.isEmpty()) {
FileLog.i("RecoCard skip shop:"
+ " no shopKey");
return null;
}
c.name = shopKey;
c.keyword = shopKey;
c.pkg = shopKp[1];
} else {
return null;
}
// v1346: 记忆里有这家直达链接就直接写卡上（第二次直
// 达：点卡发卡上的链接，不再经过链接账查找；歌/剧卡
// 管线跑完后 setDirectUri 还会再写一次新的）。
try {
    org.json.JSONObject remembered =
            RecoCard.findLink(this, c.kind, c.name, c.pkg);
    if (remembered != null) {
        String rememberedUri =
                remembered.optString("url", "");
        if (!rememberedUri.isEmpty()) {
            c.directUri = rememberedUri;
        }
    }
} catch (Throwable ignored) {
}
RecoCard.offer(this, c);
// v1372: 推过的美食店排队尾（轮换队；只记美团店卡）。
if ("meal".equals(scene) && "shop".equals(c.kind)
        && PKG_MEITUAN.equals(c.pkg)) {
    MorningReceiver.foodRotatePush(this, c.name);
}
// v1337: 推荐歌/剧卡建成即触发直放管线（后台问 AI
// 要 ID、合成直放链接、记进链接账；点「放」之前
// 没跑完就走现有搜索/续队列，不等它）。只歌/视频
// 卡走这里，店/东西/导航卡不触发。
if ("song".equals(c.kind) || "video".equals(c.kind)) {
    requestMediaPlayId(c.kind, c.name, "", c.pkg, null);
}
// v1359: 带风格的歌/视频推荐卡后台再补一批备选——
// 心语直接上的听歌卡以前没有备选（2026-12-23
// 真机：春が灯り卡 15 下换一首全走补批，每下各
// 发一批）。备选核验通过后写回队里这张卡，换
// 一首先走备选。没风格的 mention 卡不走这里
// （本方法只造带风格的推荐卡）；诊断测试卡
// （recoRealTest）备选由管线给，也不走这里。
if (!recoRealTest
        && ("song".equals(c.kind)
                || "video".equals(c.kind))
        && c.style != null && !c.style.isEmpty()) {
    requestMediaPlaySpares(c.kind, c.pkg, c.style,
            c.id, c.name);
}
return c;
} catch (Throwable t) {
FileLog.i("RecoCard offer fail " + t);
return null;
}
}

// v1288: 看什么——「看/观看/追/看个《…》」里的
// 《…》是剧/视频（parseSongName 会把任何《》都当
// 歌，先认剧）。返回剧名，没有返回空。
// v1344: 正则与抽取走 MediaPlay.showNameFromText
// （同一份逻辑，离线可测；这里补了「追的」——
// 「你追的《X》第 N 话更新了」旧正则在「追的」
// 中间卡住，认不出剧才掉进歌名那路）。
private String parseShowName(String text) {
return MediaPlay.showNameFromText(text);
}

// v1286: 提到就上面板（wei 2026-12-16 07:21 定：
// 心语/闲话里提到某个具体的 App/游戏/店/东西，
// 就上面板出一张卡，能点开/放，不用等正式推
// 荐）。只在场景心语与今日闲话两条生成路后跑；
// 已拿到推荐卡的那句不再重复上卡。名字只认记
// 忆本里已转正的习惯条目（常听/常点/常玩/常买
// /常用 App；常看没有可靠的打开目标、不上卡），
// 条目必须以对应「常…」开头才拆名字，不猜；同
// 一个名字一天只上一张；停推的条目跳过；打不开
// 的 App（没装/认不出包名）不上卡。
// v1288（wei 2026-12-16 17:44–17:45 定）：场景心
// 语提到去听什么/玩什么/看什么都算询问、必须上
// 面板；附近推荐算导航、上面板打开直接导航。
// v1299: 纯日期/纯时间/纯数字不成 mention 卡
// （wei 2026-12-17 16:06 真机撞到：心语说「上次
// 是12月12日」，12月12日只是个日期，却被抽成
// kind=item 的 mention 上了面板卡，点开默认淘宝
// 去搜它）。整名全匹配才拦（日期可以出现在心语
// 话里，但不许单独成一张能点的卡）；正常东西名
// （店名/歌名/商品名）不受影响。
private static final java.util.regex.Pattern
DATE_NUM_NAME = java.util.regex.Pattern.compile(
"^(\\d+|\\d{4}[-/]\\d{1,2}[-/]\\d{1,2}"
+ "|\\d+年\\d+月(\\d+[日号])?"
+ "|\\d+月(\\d+[日号])?"
+ "|\\d+[日号]"
+ "|\\d{1,2}:\\d{2}(:\\d{2})?"
+ "|\\d+点(\\d+分)?)$");
private static boolean isDateOrNumberName(String n) {
if (n == null) return true;
String s = n.trim();
if (s.isEmpty()) return true;
return DATE_NUM_NAME.matcher(s).matches();
}
private RecoCard.Card maybeOfferMentionCard(String scene,
String text, boolean manualTest, boolean recoRealTest) {
try {
if ((manualTest && !recoRealTest) || text == null
|| text.isEmpty()) {
return null;
}
// v1344: 场景信号先行（wei 2026-12-19 19:51 定）：
// scene=follow（追剧更新）本身就知道是剧，直接上
// video 卡——kind 由来源定，不看标题动词；剧名只
// 从《》里取，取不到不上卡。歌、剧、其他各自独立：
// follow 只出 video，绝不出歌卡。取不到剧名时直接
// 回 null，不掉进下面的歌名那路（凡人修仙传就是
// 从这里掉进歌卡的）。
if ("follow".equals(scene)) {
String followShow = MediaPlay.bracketName(text);
if (followShow != null && !followShow.isEmpty()
&& !isDateOrNumberName(followShow)
&& !mentionStopped(followShow)) {
String vpkg = RecoCard.videoAppPkg(this);
if (vpkg != null && !vpkg.isEmpty()) {
RecoCard.Card c = new RecoCard.Card();
c.scene = "mention";
c.kind = "video";
c.text = text;
c.createdAt = System.currentTimeMillis();
c.id = "reco-mention-"
+ mentionNorm(followShow) + "-"
+ c.createdAt;
c.name = followShow;
c.keyword = followShow;
c.pkg = vpkg;
RecoCard.offer(this, c);
FileLog.i("RecoCard mention follow video="
+ followShow);
// v1337: 提到就上面板的剧卡也触发直放管线。
requestMediaPlayId("video", followShow, "", vpkg,
null);
return c;
}
FileLog.i("RecoCard mention skip follow"
+ " no video app show=" + followShow);
} else {
FileLog.i("RecoCard mention skip follow"
+ " show=" + followShow);
}
return null;
}
// v1288: 看什么——「看/观看/追/追的/看个《…》」是剧/
// 视频，不是歌。先认剧（parseShowName 只认看字
// 打头的《》），找到就上 video 卡（只打开视频
// App，搜剧深链没核实过不编）。
String show = parseShowName(text);
if (show != null && isDateOrNumberName(show)) {
FileLog.i("RecoCard mention skip date show=" + show);
show = null;
}
if (show != null && !show.isEmpty()) {
if (mentionStopped(show)) {
FileLog.i("RecoCard mention skip stopped"
+ " show=" + show);
return null;
}
String vpkg = RecoCard.videoAppPkg(this);
if (vpkg == null || vpkg.isEmpty()) {
FileLog.i("RecoCard mention skip no video app"
+ " show=" + show);
} else {
RecoCard.Card c = new RecoCard.Card();
c.scene = "mention";
c.kind = "video";
c.text = text;
c.createdAt = System.currentTimeMillis();
c.id = "reco-mention-"
+ mentionNorm(show) + "-"
+ c.createdAt;
c.name = show;
c.keyword = show;
c.pkg = vpkg;
RecoCard.offer(this, c);
FileLog.i("RecoCard mention video=" + show);
// v1337: 提到就上面板的剧卡也触发直放管线。
requestMediaPlayId("video", show, "", vpkg, null);
return c;
}
}
// 歌名：《…》优先（parseSongName 已核实过）。
String song = RecoCard.parseSongName(text);
if (song != null && isDateOrNumberName(song)) {
FileLog.i("RecoCard mention skip date song=" + song);
song = null;
}
if (song != null && !song.isEmpty()) {
if (mentionStopped(song)) {
FileLog.i("RecoCard mention skip stopped"
+ " song=" + song);
return null;
}
RecoCard.Card c = new RecoCard.Card();
c.scene = "mention";
c.kind = "song";
c.text = text;
c.createdAt = System.currentTimeMillis();
c.id = "reco-mention-"
+ mentionNorm(song) + "-"
+ c.createdAt;
c.name = song;
c.keyword = song;
c.pkg = mentionMusicPkg();
RecoCard.offer(this, c);
FileLog.i("RecoCard mention song=" + song);
// v1337: 提到就上面板的歌卡也触发直放管线。
requestMediaPlayId("song", song, "", c.pkg, null);
return c;
}
// 记忆本习惯条目里拆名字。
org.json.JSONObject mem = AiMemory.load(this);
org.json.JSONArray habits = mem == null ? null
: mem.optJSONArray("habits");
if (habits == null) return null;
for (int i = 0; i < habits.length(); i++) {
org.json.JSONObject e = habits.optJSONObject(i);
if (e == null) continue;
String entry = e.optString("text", "");
if (entry == null || entry.isEmpty()) continue;
if (XinyuEnh.isTentative(this, "habits",
entry)) {
continue;
}
if (SelfSupplement.isStopped(this, entry)) {
continue;
}
String sub = MemorySub.subOfText("habits",
entry);
String prefix = null;
String kind = null;
if (MemorySub.H_LISTEN.equals(sub)) {
prefix = "常听";
kind = "song";
} else if (MemorySub.H_ORDER.equals(sub)) {
prefix = "常点";
kind = "shop";
} else if (MemorySub.H_PLAY.equals(sub)) {
prefix = "常玩";
kind = "app";
} else if (MemorySub.H_BUY.equals(sub)) {
prefix = "常买";
kind = "item";
} else if (MemorySub.H_APP.equals(sub)) {
prefix = "常用";
kind = "app";
} else {
continue;
}
if (!entry.startsWith(prefix)) continue;
String rest = entry.substring(
prefix.length()).trim();
// v1288: 五域替老分类——「常用APP/常用
// App」写法残留的 APP 别进名字（否则
// 「APP金铲铲之战」对不上心语里的
// 「金铲铲之战」）。
if (MemorySub.H_APP.equals(sub)) {
String rl = rest.toLowerCase(
java.util.Locale.US);
if (rl.startsWith("app")) {
rest = rest.substring(3).trim();
}
// v1316: 「常用APP：X」写法里冒号别进名字。
rest = rest.replaceAll("^[：:·\\s]+", "");
}
String[] names = rest.split(
"[、，,和与及/；;\\s]+");
for (String name : names) {
name = name.trim();
if (name.length() < 2) continue;
if (isDateOrNumberName(name)) {
FileLog.i("RecoCard mention skip date"
+ " name=" + name);
continue;
}
if (!text.contains(name)) continue;
if (mentionStopped(name)) continue;
RecoCard.Card c = new RecoCard.Card();
c.scene = "mention";
c.kind = kind;
c.text = text;
c.createdAt = System.currentTimeMillis();
c.id = "reco-mention-"
+ mentionNorm(name) + "-"
+ c.createdAt;
c.name = name;
c.keyword = name;
if ("song".equals(kind)) {
c.pkg = mentionMusicPkg();
} else if ("shop".equals(kind)) {
// v1300: 店的来源 App 从习惯的 shopKey / 台账
// key 里取（key 是 pkg|…），取不到不上卡，
// 不再写死美团。
String spkg = shopPkgFor(e, name);
if (spkg == null || spkg.isEmpty()) {
FileLog.i("RecoCard mention skip"
+ " no pkg shop=" + name);
continue;
}
c.pkg = spkg;
} else if ("item".equals(kind)) {
// v1300: 东西的来源 App 从习惯的 shopKey / 台
// 账 key 里取；分不清哪家时看哪个购物 App 用
// 得多；还是分不清不上卡，不默认淘宝、不猜一家。
String ipkg = itemPkgFor(e, name);
if (ipkg == null || ipkg.isEmpty()) {
FileLog.i("RecoCard mention skip"
+ " no pkg item=" + name);
continue;
}
c.pkg = ipkg;
} else {
String pkg = RecoCard.pkgForAppLabel(
this, name);
if (pkg == null || pkg.isEmpty()) {
FileLog.i("RecoCard mention skip"
+ " no pkg app=" + name);
continue;
}
c.pkg = pkg;
}
RecoCard.offer(this, c);
FileLog.i("RecoCard mention kind=" + kind
+ " name=" + name);
// v1337: 记忆本习惯拆出的歌卡也触发直放管线
// （店/东西/App 卡不触发）。
if ("song".equals(kind) || "video".equals(kind)) {
    requestMediaPlayId(kind, name, "", c.pkg, null);
}
return c;
}
}
// v1288: 玩什么——没记进记忆本的游戏/App 也认：
// 按已装 App 的启动器显示名逐个对心语文本，
// 对上（最长的那个）就上卡（只打开，不搜）。
RecoCard.Card appCard = mentionAppFallback(text);
if (appCard != null) return appCard;
// v1301: 下单/买东西兜底——心语提到要下单/去商城买东西，
// 文本里带运营商/购物关键词，就上那家 App 的卡（只打开，
// 不搜）。喝水/看远处没有下单意图，不进这路。
RecoCard.Card orderCard = mentionOrderFallback(text);
if (orderCard != null) return orderCard;
// v1288: 附近推荐算导航——心语里提到记忆本里
// 常去的地方/店，就上 navi 卡（高德 keywordNavi
// 直接导航，不走美团搜）。
RecoCard.Card naviCard = mentionNaviFallback(text);
if (naviCard != null) return naviCard;
} catch (Throwable t) {
FileLog.i("RecoCard mention fail " + t);
}
return null;
}

// v1288: 玩什么兜底——心语文本里找已装 App 的启动
// 器显示名（最长的那个），对上就上 app 卡（只打
// 开，不搜）。系统工具类不进；本 App 自己不进。
// v1301: 玩什么兜底——心语文本里找已装 App 的启动
// 器显示名（最长的那个），对上就上 app 卡（只打
// 开，不搜）。系统工具类不进；本 App 自己不进。
// 根因（2026-12-17 16:53 金铲铲之战没上卡）：
// mention 是调了的（skip date 行在），习惯循环里
// 没有已转正的金铲铲之战条目，唯一的另一路就是这
// 个 queryIntentActivities 枚举——整份日志 0 次
// appFallback，枚举/去重/异常三处静默失败分不清。
// 改法：枚举改走 getInstalledApplications（扫库那
// 路已证实能回全部 App）＋ queryIntentActivities
// 两路并集，并把「枚举了几个、有没有对上、被什
// 么拦了」都打进日志，下份日志凭这几行定死。
private RecoCard.Card mentionAppFallback(String text) {
if (text == null || text.isEmpty()) return null;
String[] deny = {"设置", "时钟", "日历", "相机", "图库",
"文件", "计算器", "天气", "电话", "短信", "联系人",
"浏览器", "应用商店", "文件管理", "录音", "指南针"};
String bestLabel = null;
String bestPkg = null;
try {
String selfPkg = getPackageName();
String hay = text.replace(" ", "")
.replace("　", "");
java.util.Map<String, String> apps =
installedAppLabelMap();
FileLog.i("RecoCard mention appFallback scan apps="
+ apps.size());
for (java.util.Map.Entry<String, String> e
: apps.entrySet()) {
String label = e.getKey();
String pkg = e.getValue();
if (pkg == null || pkg.isEmpty()) continue;
if (selfPkg != null && selfPkg.equals(pkg)) continue;
boolean denied = false;
for (String d : deny) {
if (d.equals(label)) { denied = true; break; }
}
if (denied) continue;
if (!hay.contains(label)) continue;
if (mentionStopped(label)) {
FileLog.i("RecoCard mention appFallback skip"
+ " stopped label=" + label);
continue;
}
if (bestLabel == null
|| label.length() > bestLabel.length()) {
bestLabel = label;
bestPkg = pkg;
}
}
} catch (Throwable ignored) {
}
if (bestLabel == null || bestPkg == null
|| bestPkg.isEmpty()) {
FileLog.i("RecoCard mention appFallback none");
return null;
}
RecoCard.Card c = new RecoCard.Card();
c.scene = "mention";
c.kind = "app";
c.text = text;
c.createdAt = System.currentTimeMillis();
c.id = "reco-mention-"
+ mentionNorm(bestLabel) + "-"
+ c.createdAt;
c.name = bestLabel;
c.keyword = bestLabel;
c.pkg = bestPkg;
RecoCard.offer(this, c);
FileLog.i("RecoCard mention appFallback=" + bestLabel);
return c;
}

// v1301: 已装 App 的显示名→包名表（mention 用）。
// 两路并集去重：getInstalledApplications（扫库那
// 路已证实回全部 383 个）＋ queryIntentActivities
// （启动器入口，补漏）。label 取去空格后的显示名。
private java.util.Map<String, String> installedAppLabelMap() {
java.util.Map<String, String> out =
new java.util.HashMap<>();
try {
android.content.pm.PackageManager pm =
getPackageManager();
try {
java.util.List<android.content.pm.ApplicationInfo> apps =
pm.getInstalledApplications(0);
if (apps != null) {
for (android.content.pm.ApplicationInfo ai : apps) {
if (ai == null || ai.packageName == null) continue;
String label = "";
try {
CharSequence cs = ai.loadLabel(pm);
label = cs == null ? "" : cs.toString();
} catch (Throwable ignored) {
}
label = label.replace(" ", "")
.replace("　", "").trim();
if (label.length() < 2) continue;
if (!out.containsKey(label)) {
out.put(label, ai.packageName);
}
}
}
} catch (Throwable ignored) {
}
try {
android.content.Intent li =
new android.content.Intent(
android.content.Intent.ACTION_MAIN);
li.addCategory(android.content.Intent.CATEGORY_LAUNCHER);
java.util.List<android.content.pm.ResolveInfo> rs =
pm.queryIntentActivities(li, 0);
if (rs != null) {
for (android.content.pm.ResolveInfo r : rs) {
if (r == null || r.activityInfo == null) continue;
String label = "";
try {
CharSequence cs = r.loadLabel(pm);
label = cs == null ? "" : cs.toString();
} catch (Throwable ignored) {
}
label = label.replace(" ", "")
.replace("　", "").trim();
if (label.length() < 2) continue;
if (!out.containsKey(label)) {
out.put(label, r.activityInfo.packageName);
}
}
}
} catch (Throwable ignored) {
}
} catch (Throwable ignored) {
}
return out;
}

// v1301: 下单/买东西兜底——心语提到要下单/去商城
// 买东西，文本里带运营商/购物关键词，就上那家
// App 的卡（只打开，不搜）。只认「有明确去向」
// 的下单：关键词是运营商/购物 App 的名字（联通/
// 移动/电信/淘宝/京东/拼多多/美团/饿了么/唯品会/
// 苏宁/天猫/闲鱼/得物），包名从已装 App 的显示名
// 里反查（显示名含关键词的那家），不写死包名。
// 喝水/看远处/起来走动没有下单意图，不进这路；
// 有意图但对不上哪家 App 的，不上卡、不猜一家。
private RecoCard.Card mentionOrderFallback(String text) {
if (text == null || text.isEmpty()) return null;
String[] intent = {"下单", "商城", "购买", "订购",
"抢购", "买"};
boolean hasIntent = false;
for (String w : intent) {
if (text.contains(w)) { hasIntent = true; break; }
}
if (!hasIntent) return null;
String[] keys = {"联通", "移动", "电信", "淘宝",
"京东", "拼多多", "美团", "饿了么", "唯品会",
"苏宁", "天猫", "闲鱼", "得物"};
String[] deny = {"设置", "时钟", "日历", "相机", "图库",
"文件", "计算器", "天气", "电话", "短信", "联系人",
"浏览器", "应用商店", "文件管理", "录音", "指南针"};
try {
String selfPkg = getPackageName();
java.util.Map<String, String> apps =
installedAppLabelMap();
String bestLabel = null;
String bestPkg = null;
String bestKey = null;
for (String key : keys) {
if (!text.contains(key)) continue;
for (java.util.Map.Entry<String, String> e
: apps.entrySet()) {
String label = e.getKey();
String pkg = e.getValue();
if (pkg == null || pkg.isEmpty()) continue;
if (selfPkg != null && selfPkg.equals(pkg)) continue;
if (!label.contains(key)) continue;
boolean denied = false;
for (String d : deny) {
if (d.equals(label)) { denied = true; break; }
}
if (denied) continue;
if (mentionStopped(label)) continue;
if (bestLabel == null
|| label.length() > bestLabel.length()) {
bestLabel = label;
bestPkg = pkg;
bestKey = key;
}
}
}
if (bestLabel == null || bestPkg == null
|| bestPkg.isEmpty()) {
FileLog.i("RecoCard mention order none");
return null;
}
RecoCard.Card c = new RecoCard.Card();
c.scene = "mention";
c.kind = "app";
c.text = text;
c.createdAt = System.currentTimeMillis();
c.id = "reco-mention-"
+ mentionNorm(bestLabel) + "-"
+ c.createdAt;
c.name = bestLabel;
c.keyword = bestLabel;
c.pkg = bestPkg;
RecoCard.offer(this, c);
FileLog.i("RecoCard mention order=" + bestKey
+ " pkg=" + bestPkg);
return c;
} catch (Throwable t) {
FileLog.i("RecoCard mention order fail " + t);
}
return null;
}

// v1288: 附近推荐兜底——心语文本里找记忆本位置
// （常去的地方/店）里的店名，对上就上 navi 卡
// （高德 keywordNavi 直接导航）。停推的跳过；
// 暂定的也认（导航去真地方，宁可多认）。
private RecoCard.Card mentionNaviFallback(String text) {
if (text == null || text.isEmpty()) return null;
try {
org.json.JSONObject mem = AiMemory.load(this);
org.json.JSONArray places = mem == null ? null
: mem.optJSONArray("places");
if (places == null) return null;
String bestName = null;
for (int i = 0; i < places.length(); i++) {
org.json.JSONObject e = places.optJSONObject(i);
if (e == null) continue;
String entry = e.optString("text", "");
if (entry == null || entry.isEmpty()) continue;
if (SelfSupplement.isStopped(this, entry)) continue;
String name = entry;
int dot = entry.indexOf("·");
if (dot >= 0 && dot + 1 < entry.length()) {
name = entry.substring(dot + 1).trim();
}
String[] names = name.split(
"[、，,和与及/；;\\s]+");
for (String n : names) {
n = n.trim();
if (n.length() < 2) continue;
if (!text.contains(n)) continue;
if (mentionStopped(n)) continue;
if (bestName == null
|| n.length() > bestName.length()) {
bestName = n;
}
}
}
if (bestName == null) return null;
RecoCard.Card c = new RecoCard.Card();
c.scene = "mention";
c.kind = "navi";
c.text = text;
c.createdAt = System.currentTimeMillis();
c.id = "reco-mention-"
+ mentionNorm(bestName) + "-"
+ c.createdAt;
c.name = bestName;
c.keyword = bestName;
c.pkg = RecoCard.PKG_AMAP;
RecoCard.offer(this, c);
FileLog.i("RecoCard mention navi=" + bestName);
return c;
} catch (Throwable t) {
FileLog.i("RecoCard mention navi fail " + t);
}
return null;
}

private String mentionMusicPkg() {
String pkg = "";
try {
if (musicController != null) {
pkg = musicController.getPackageName();
}
} catch (Throwable ignored) {
}
// v1351: 只认音乐 App——会话包/账面值是非音乐
// App（Facebook 视频也有媒体会话）时不要。
if (pkg == null || pkg.isEmpty()
|| !RecoCard.isKnownMusicPkg(pkg)) {
try {
pkg = RecoCard.readLastMusicPkg(this);
} catch (Throwable ignored) {
}
}
return pkg == null ? "" : pkg;
}


// v1300: mention 卡来源 App——shop/item 从台账 key
// 取包名（shopLedger 的 key 是 pkg|…）；东西分不
// 清哪家时看哪个购物 App 用得多；还是分不清不上卡。
private static final String[] SHOP_PKGS = {
"com.taobao.taobao", "com.xunmeng.pinduoduo",
"com.jingdong.app.mall", "com.achievo.vipshop",
"com.suning.mobile.ebuy", "com.tmall.wireless",
"com.taobao.idle", "com.shizhuang.duapp"};

private static String pkgFromShopKey(String key) {
if (key == null) return "";
int bar = key.indexOf('|');
if (bar <= 0) return "";
return key.substring(0, bar).trim();
}

private String shopLedgerPkgFor(String name) {
if (name == null || name.isEmpty()) return "";
try {
android.content.SharedPreferences places =
getSharedPreferences("flymebobo_places",
MODE_PRIVATE);
org.json.JSONArray shops = new org.json.JSONArray(
places.getString("shopLedger", "[]"));
for (int i = 0; i < shops.length(); i++) {
org.json.JSONObject s = shops.optJSONObject(i);
if (s == null) continue;
String key = s.optString("key", "");
String label = s.optString("label", "");
String stem = "";
int bar = key.indexOf('|');
if (bar >= 0 && bar + 1 < key.length()) {
stem = key.substring(bar + 1);
int bar2 = stem.indexOf('|');
if (bar2 >= 0) stem = stem.substring(bar2 + 1);
}
if ((!stem.isEmpty() && (stem.contains(name)
|| name.contains(stem)))
|| (!label.isEmpty() && label.contains(name))) {
String pkg = pkgFromShopKey(key);
if (!pkg.isEmpty()) return pkg;
}
}
} catch (Throwable ignored) {
}
return "";
}

private String shopPkgFor(org.json.JSONObject habit,
String name) {
String key = habit == null ? ""
: habit.optString("shopKey", "");
String pkg = pkgFromShopKey(key);
if (!pkg.isEmpty()) return pkg;
return shopLedgerPkgFor(name);
}

private String itemPkgFor(org.json.JSONObject habit,
String name) {
String pkg = shopPkgFor(habit, name);
if (!pkg.isEmpty()) return pkg;
return mostUsedShoppingPkg();
}

// v1300: 分不清东西是哪家来的，就看哪个购物 App
// 用得多（近 7 天前台时长，UsageStatsManager 直
// 查，SystemUI 侧有权限；只算已装的购物 App）。
private String mostUsedShoppingPkg() {
try {
android.app.usage.UsageStatsManager usm =
(android.app.usage.UsageStatsManager)
getSystemService(
android.content.Context.USAGE_STATS_SERVICE);
if (usm == null) return "";
java.util.Calendar day =
java.util.Calendar.getInstance();
day.set(java.util.Calendar.HOUR_OF_DAY, 0);
day.set(java.util.Calendar.MINUTE, 0);
day.set(java.util.Calendar.SECOND, 0);
day.set(java.util.Calendar.MILLISECOND, 0);
long dayEnd = day.getTimeInMillis();
long dayBegin = dayEnd - 7L * 86400000L;
java.util.List<android.app.usage.UsageStats> stats =
usm.queryUsageStats(
android.app.usage.UsageStatsManager.INTERVAL_DAILY,
dayBegin, dayEnd);
if (stats == null) return "";
java.util.Map<String, Long> totals =
new java.util.HashMap<>();
for (android.app.usage.UsageStats s : stats) {
if (s == null) continue;
String p = s.getPackageName();
if (p == null
|| "com.android.systemui".equals(p)) continue;
long t = s.getTotalTimeInForeground();
if (t <= 0) continue;
Long old = totals.get(p);
totals.put(p, (old == null ? 0L : old) + t);
}
String best = "";
long bestMs = 0;
android.content.pm.PackageManager pm =
getPackageManager();
for (String sp : SHOP_PKGS) {
Long t = totals.get(sp);
if (t == null || t.longValue() <= bestMs) continue;
try {
if (pm.getLaunchIntentForPackage(sp) == null) {
continue;
}
} catch (Throwable ignored) {
continue;
}
best = sp;
bestMs = t.longValue();
}
if (!best.isEmpty()) {
FileLog.i("RecoCard mention most used shop pkg="
+ best + " ms=" + bestMs);
}
return best;
} catch (Throwable ignored) {
}
return "";
}

private static String mentionNorm(String s) {
if (s == null) return "";
return s.replace("《", "").replace("》", "")
.replace("「", "").replace("」", "")
.replace(" ", "").replace("　", "")
.toLowerCase(java.util.Locale.US).trim();
}

/** 该名字是不是在一条已停推的习惯条目里。 */
private boolean mentionStopped(String name) {
try {
org.json.JSONObject mem = AiMemory.load(this);
org.json.JSONArray habits = mem == null ? null
: mem.optJSONArray("habits");
if (habits == null) return false;
for (int i = 0; i < habits.length(); i++) {
org.json.JSONObject e =
habits.optJSONObject(i);
if (e == null) continue;
String entry = e.optString("text", "");
if (entry == null || entry.isEmpty()) {
continue;
}
if (entry.contains(name)
&& SelfSupplement.isStopped(this,
entry)) {
return true;
}
}
} catch (Throwable ignored) {
}
return false;
}

private void handleHomeGreetPrep(
android.content.Intent intent) {
// v1210: 测试现编回执账——token 非 0 时编完/
// 编不出都回广播 SystemUI 侧交付（见
// VoiceAnnouncer.testHomeRemindAfterPrep）。
final long testToken = intent.getLongExtra(
"testToken", 0L);
final String testTag = intent.getStringExtra(
"testTag");
String form = intent.getStringExtra("form");
if (!"switch".equals(form)) {
form = "plain";
}
boolean consumed = intent.getBooleanExtra(
"consumed", false);
String why = intent.getStringExtra("why");
// v1230 wei 定：到家问候禁止打扰其他、最低优
// 先级——有其他 AI 生成在跑（早报 prep 等）
// 时预生成/replenish 让路排队重试，不抢借道
// 通道；重试 4 次（约 2 分钟）仍忙就放弃本
// 轮，落判念缓存/固定句。测试现编是用户主
// 动点，不让路。
if (testToken == 0L && AI_GEN_BUSY.get() > 0) {
int retry = intent.getIntExtra("greetRetry", 0);
FileLog.i("Home greet yield busy="
+ AI_GEN_BUSY.get() + " retry=" + retry
+ " trigger=" + why);
if (retry < 4) {
final android.content.Intent again =
new android.content.Intent(intent);
again.putExtra("greetRetry", retry + 1);
new Thread(new Runnable() {
@Override public void run() {
try { Thread.sleep(30000L); }
catch (Throwable ignored) {}
handleHomeGreetPrep(again);
}
}, "home-greet-yield").start();
}
return;
}
try {
android.content.SharedPreferences gp =
GreetCacheFile.prefs(this);
if (consumed) {
PublicLedgerFile.write("home_remind.txt",
PublicLedgerFile.kv("greetText", null,
"greetAt", null, "greetForm", null));
}
if (consumed && gp != null) {
gp.edit().remove(GreetCacheFile.KEY_TEXT)
.remove(GreetCacheFile.KEY_AT)
.remove(GreetCacheFile.KEY_DAY)
.remove(GreetCacheFile.KEY_FORM)
.commit();
}
android.content.SharedPreferences features =
getSharedPreferences("flymebobo_features",
android.content.Context.MODE_PRIVATE);
// v1237: wei 补——到家问候总开关关 = 预生成全停：
// 找家/证明/测试/补编四路触发都到此拦下，不生成；
// 测试现编凭 token 回原因「到家问候总开关关着」。
if (!features.getBoolean("voiceHomeHello",
true)) {
FileLog.i("Home greet skip why=hello-off"
+ " trigger=" + why);
replyHomeGreetTest(testToken, testTag,
false, "到家问候总开关关着");
return;
}
if (!features.getBoolean("aiEnabled", true)
|| !features.getBoolean("aiTodayLine",
true)) {
FileLog.i("Home greet skip why=gate-off"
+ " trigger=" + why);
replyHomeGreetTest(testToken, testTag,
false, "AI/心语总闸关着");
return;
}
// v1248: 到家问候 AI 开关关了只停现编——不预生成，
// 落判时 deliverHomeRemind 走固定句「欢迎回家」
// 兜底；与 voiceHomeHello（总开关，关＝管线全停）
// 是两层，不要混成一个。
if (!features.getBoolean("aiCls_home", true)) {
FileLog.i("Home greet skip why=aiCls-home-off"
+ " trigger=" + why);
replyHomeGreetTest(testToken, testTag,
false, "到家问候 AI 开关关着，现编停、固定句兜底");
return;
}
android.content.SharedPreferences aiPrefs =
getSharedPreferences("flymebobo_ai",
android.content.Context.MODE_PRIVATE);
String apiKey = multiKey("xinyu", AiKey.decrypt(
aiPrefs.getString("aiKey", "")));
boolean useAicy = aiFreeFirst(
                    MultiApi.FN_XINYU);
if (!useAicy && (apiKey == null
|| apiKey.isEmpty())) {
FileLog.i("Home greet skip why=no-channel"
+ " trigger=" + why);
replyHomeGreetTest(testToken, testTag,
false, "无可用 AI 通道");
return;
}
// 素材只用现成事实、不许编造：时段（本机
// 时钟）、天气（weather_live.txt 现成缓
// 存，3 小时内才用）、切换事实（form=
// switch 时喂入）。
long now = System.currentTimeMillis();
java.util.Calendar cal =
java.util.Calendar.getInstance();
int hh = cal.get(
java.util.Calendar.HOUR_OF_DAY);
int mm = cal.get(
java.util.Calendar.MINUTE);
String daypart;
if (hh < 5) {
daypart = "深夜";
} else if (hh < 8) {
daypart = "早上";
} else if (hh < 11) {
daypart = "上午";
} else if (hh < 13) {
daypart = "中午";
} else if (hh < 18) {
daypart = "下午";
} else if (hh < 23) {
daypart = "晚上";
} else {
daypart = "深夜";
}
StringBuilder mat = new StringBuilder();
mat.append("现在是").append(daypart)
.append(" ").append(hh).append(":")
.append(mm < 10 ? "0" : "").append(mm)
.append("。");
try {
java.io.File wf = new java.io.File(
SettingsStore.DIR_PUBLIC
+ "/weather_live.txt");
if (wf.exists()) {
String raw = new String(
java.nio.file.Files.readAllBytes(
wf.toPath()), "UTF-8");
String[] f = raw.split("\u0001");
if (f.length > 6) {
long wxAt = 0;
try {
wxAt = Long.parseLong(
f[6].trim());
} catch (Throwable ignored) {
}
if (wxAt > 0 && now - wxAt
< 3L * 3600000L
&& !f[1].trim().isEmpty()) {
mat.append("今天天气")
.append(f[1].trim());
if (!f[5].trim().isEmpty()) {
mat.append("，现在")
.append(f[5].trim())
.append("度");
}
mat.append("。");
}
}
}
} catch (Throwable ignored) {
}
if ("switch".equals(form)) {
mat.append("他现在戴着耳机，回到家后播报"
+ "出口会切到扬声器，请在问候里自然"
+ "地带一句播报已切到扬声器。");
}
String name = morningPersonaName();
String who = name.isEmpty()
? "贴身助理" : "「" + name + "」";
aiFastOverride.set(Boolean.FALSE);
String r;
// v1365: prompt 提到 try 外——兜底校验重生成时还要用它。
String prompt = null;
try {
prompt = "\n"
+ withPersonaName(AiPrompts.get(this,
AiPrompts.KEY_XINYU,
AiPrompts.XINYU_DEFAULT))
+ "\n\n"
+ withPersonaName(AiPrompts.get(this,
AiPrompts.KEY_HOME_GREET,
AiPrompts.HOME_GREET_DEFAULT))
+ "\n素材（都是事实，只许用这些，不许编造）："
+ mat
+ "\n" + XinyuTime.timeBlock()
+ "\n（以" + who + "的身份说。）";
r = rowAsk(MultiApi.FN_XINYU, useAicy,
"你是" + who + "，只输出正文。",
multiBase("xinyu", aiPrefs.getString("aiBase", "https://api.deepseek.com")),
apiKey,
multiModel("xinyu", aiPrefs.getString("aiModel", "deepseek-chat")), prompt);
// v1234: 借道失败回落付费配置在 rowAsk 内。
} finally {
aiFastOverride.remove();
}
String t = cleanNudgeReply(r);
// v1365: 本地兜底校验——说错钟点重生成一次，再错不上。
int saidHour = XinyuTime.wrongHour(t);
if (t != null && saidHour >= 0) {
FileLog.i("Xinyu time-guard retry"
+ " trigger=home form=" + form
+ " said=" + saidHour);
aiFastOverride.set(Boolean.FALSE);
try {
r = rowAsk(MultiApi.FN_XINYU, useAicy,
"你是" + who + "，只输出正文。",
multiBase("xinyu", aiPrefs.getString("aiBase", "https://api.deepseek.com")),
apiKey,
multiModel("xinyu", aiPrefs.getString("aiModel", "deepseek-chat")), prompt);
} finally {
aiFastOverride.remove();
}
t = cleanNudgeReply(r);
saidHour = XinyuTime.wrongHour(t);
if (t != null && saidHour >= 0) {
FileLog.i("Xinyu time-guard drop"
+ " trigger=home form=" + form
+ " said=" + saidHour);
t = null;
r = null;
}
}
if (t == null || t.length() > 80) {
FileLog.i("Home greet gen fail why="
+ (r == null ? "ai-fail"
: "ai-silent")
+ " form=" + form
+ " trigger=" + why);
replyHomeGreetTest(testToken, testTag,
false, r == null ? "AI 生成失败"
: "AI 没给出句子");
return;
}
boolean wrote = false;
if (gp != null) {
wrote = gp.edit()
.putString(GreetCacheFile.KEY_TEXT, t)
.putLong(GreetCacheFile.KEY_AT, now)
.putString(GreetCacheFile.KEY_DAY,
GreetCacheFile.dayOf(now))
.putString(GreetCacheFile.KEY_FORM, form)
.commit();
}
PublicLedgerFile.write("home_remind.txt",
PublicLedgerFile.kv("greetText", t,
"greetAt", now, "greetForm", form));
FileLog.i("Home greet cached form=" + form
+ " trigger=" + why + " wrote=" + wrote
+ " text=" + t);
replyHomeGreetTest(testToken, testTag,
true, "", t, form, now);
} catch (Throwable t) {
FileLog.i("Home greet prep fail " + t);
replyHomeGreetTest(testToken, testTag,
false, "生成异常");
}
}

/** v1143: 恶劣天气 urgent 类别——SevereWx 判定
* 侧（查询/粗筛/判定全照 v1099 原样）新落一条
* 台风级（major）预警时，开口侧在此提级：措辞
* 过心语主词 + 天气简报，即时闪送（kind=
* weather-urgent，SystemUI 侧闪+语音），不受
* 每日预算限；同一条只喊一次（severeUrgentFp
* 落账）。普通恶劣天气不走这里——照旧经
* currentAlert 攒进早报/摘要素材（v1099 既有
* 出口，未动）。 */
private void severeUrgentCheck(String apiKey,
boolean useAicy,
android.content.SharedPreferences aiPrefs) {
try {
String[] mj = SevereWx.latestMajor(this);
if (mj == null) {
return;
}
android.content.SharedPreferences places =
getSharedPreferences(
"flymebobo_places",
android.content.Context
.MODE_PRIVATE);
if (mj[0].equals(places.getString(
"severeUrgentFp", ""))) {
return;
}
// v1248: 恶劣天气 AI 开关关了走判定原句照常播，
// 不调 AI、不静默；aiGen=true 只是让这条走心语
// 恶劣天气的出声闸（v1254：voiceCls_weather 已
// 合进心语发声 voiceXinyu），与 AI 版同一条
// 出声闸。
if (!XinyuCls.aiOn(this, XinyuCls.WEATHER)) {
android.content.Intent out2 =
new android.content.Intent(
MorningReceiver.ACTION_SCENE);
out2.setPackage("com.android.systemui");
out2.putExtra("text", mj[1]);
out2.putExtra("kind", "weather-urgent");
out2.putExtra("aiGen", true);
out2.putExtra("xid", "wxurgent-" + mj[0]);
sendBroadcast(out2);
places.edit().putString("severeUrgentFp",
mj[0]).apply();
FileLog.i("Xinyu fired trigger=urgent"
+ " scene=weather weather=major text="
+ mj[1] + " via=rule-aiCls-off");
return;
}
if (!useAicy && (apiKey == null
|| apiKey.isEmpty())) {
FileLog.i("Xinyu skip trigger=urgent"
+ " scene=weather why=no-channel"
+ " weather=major");
return;
}
String name = morningPersonaName();
String who = name.isEmpty()
? "贴身助理": "「" + name + "」";
aiFastOverride.set(Boolean.FALSE);
String prompt = "\n"
+ withPersonaName(AiPrompts.get(this,
AiPrompts.KEY_XINYU,
AiPrompts.XINYU_DEFAULT))
+ "\n\n"
+ withPersonaName(AiPrompts.get(this,
AiPrompts.KEY_SEVERE_WX,
AiPrompts.SEVERE_WX_DEFAULT))
+ "\n台风级恶劣天气预警（已"
+ "判定成立，原文）："
+ mj[1]
+ "\n" + XinyuTime.timeBlock()
+ "\n（以" + who
+ "的身份说，要让他立刻重视。）";
String r = rowAsk(MultiApi.FN_XINYU, useAicy,
"你是" + who + "，只输出正文。",
multiBase("xinyu", aiPrefs.getString("aiBase", "https://api.deepseek.com")),
apiKey,
multiModel("xinyu", aiPrefs.getString("aiModel", "deepseek-chat")), prompt);
String t = cleanNudgeReply(r);
// v1365: 本地兜底校验——说错钟点重生成一次，再错
// 就用判定原句（喊醒优先于措辞）。
int saidHour = XinyuTime.wrongHour(t);
if (t != null && saidHour >= 0) {
FileLog.i("Xinyu time-guard retry"
+ " trigger=urgent said=" + saidHour);
r = rowAsk(MultiApi.FN_XINYU, useAicy,
"你是" + who + "，只输出正文。",
multiBase("xinyu", aiPrefs.getString("aiBase", "https://api.deepseek.com")),
apiKey,
multiModel("xinyu", aiPrefs.getString("aiModel", "deepseek-chat")), prompt);
t = cleanNudgeReply(r);
saidHour = XinyuTime.wrongHour(t);
if (t != null && saidHour >= 0) {
FileLog.i("Xinyu time-guard drop"
+ " trigger=urgent said=" + saidHour);
t = null;
}
}
if (t == null) {
// urgent 兜底：主词没出句就用判定原
// 句本身（那是 AI 判定过的预警句、
// 不是模板编造），喊醒优先于措辞。
t = mj[1];
}
android.content.Intent out =
new android.content.Intent(
MorningReceiver.ACTION_SCENE);
out.setPackage("com.android.systemui");
out.putExtra("text", t);
out.putExtra("kind", "weather-urgent");
out.putExtra("aiGen", true);
out.putExtra("xid", "wxurgent-" + mj[0]);
sendBroadcast(out);
places.edit().putString("severeUrgentFp",
mj[0]).apply();
FileLog.i("Xinyu fired trigger=urgent"
+ " scene=weather weather=major text="
+ t);
} catch (Throwable t) {
FileLog.i("Xinyu severe urgent fail " + t);
} finally {
aiFastOverride.remove();
}
}

    /** v1178: 心语测试标记（morning-prep 线程内
     * 传递）：handleXinyuTest 置位后调 handle-
     * NudgePrep，生成成功时把 tag 捎进 ACTION_
     * NUDGE 广播，SystemUI 侧出声结果回同一条反
     * 馈行；生产巡检恒空、行为不变。 */
    private final ThreadLocal<String>
            XINYU_TEST_TAG = new ThreadLocal<>();

    /** v1260: 诊断测试开关——立即测试心语带解除拦截
     * extra 时的透传标记（与 XINYU_TEST_TAG 同形）：
     * handleNudgePrep 发 ACTION_NUDGE 时把
     * diagBypass extra 捎过去，SystemUI 侧出声漏
     * 斗的临时静默门跟着放行。 */
    private final ThreadLocal<Boolean>
            XINYU_TEST_BYPASS = new ThreadLocal<>();

    /** v1178: 心语主动测试（设置页「发声测试 ›
     * 立即测试心语」）——跳过巡检触发侧的时机/
     * 每日一次/预算/待办数门（那些是触发条件），
     * AI 总开关与心语总闸照常真判；生成走
     * handleNudgePrep 本体（通道/素材/AI 沉默
     * 全真），结果如实回反馈行：生成没开口在这
     * 里回，开口了由出声侧带 tag 回最终结果。不
     * 许塞固定句冒充——AI 没话说就是没话说。 */
    private void handleXinyuTest(
            android.content.Intent in) {
        final String tag = "xinyu";
        try {
            android.content.SharedPreferences
                    features = getSharedPreferences(
                            "flymebobo_features",
                            android.content.Context
                                    .MODE_PRIVATE);
            if (!features.getBoolean("aiEnabled",
                    true)) {
                VoiceAnnouncer.reportTestResult(this,
                        tag, false,
                        "没开口：AI 总开关是关的");
                return;
            }
            if (!features.getBoolean("aiTodayLine",
                    true)) {
                VoiceAnnouncer.reportTestResult(this,
                        tag, false,
                        "没开口：心语总闸是关的");
                return;
            }
            XINYU_TEST_TAG.set(tag);
            if (in != null && in.getBooleanExtra(
                    MorningReceiver.EXTRA_DIAG_BYPASS,
                    false)) {
                XINYU_TEST_BYPASS.set(Boolean.TRUE);
            }
            String outcome = handleNudgePrep();
            if (!"fired".equals(outcome)) {
                VoiceAnnouncer.reportTestResult(this,
                        tag, false,
                        xinyuTestOutcomeText(outcome));
            }
            FileLog.i("Xinyu test outcome="
                    + outcome);
        } catch (Throwable t) {
            FileLog.i("Xinyu test fail " + t);
            VoiceAnnouncer.reportTestResult(this,
                    tag, false,
                    "没开口：心语测试异常 " + t);
        } finally {
            XINYU_TEST_TAG.remove();
            XINYU_TEST_BYPASS.remove();
        }
    }

    private static String xinyuTestOutcomeText(
            String outcome) {
        if ("no-channel".equals(outcome)) {
            return "没开口：AI 通道不可用（借道未"
                    + "通、又没填自带 Key）";
        }
        if ("no-matter".equals(outcome)) {
            return "没开口：记忆本是空的，心语没有"
                    + "素材可说";
        }
        if ("ai-silent".equals(outcome)) {
            return "没开口：心语这次判断没什么值得"
                    + "说的（AI 选择不开口）";
        }
        if ("ai-fail".equals(outcome)) {
            return "没开口：AI 请求失败或没回内容";
        }
        return "没开口：心语生成异常";
    }

    private String handleNudgePrep() {
        // v1248: 巡检提醒 AI 开关关了不生成、不念。
        if (!XinyuCls.aiOn(this, XinyuCls.PATROL)) {
            FileLog.i("Xinyu skip trigger=scene"
                    + " scene=patrol why=aiCls-off");
            return "aiCls-off";
        }
        String outcome = "fail";
        try {
            android.content.SharedPreferences aiPrefs =
                    getSharedPreferences("flymebobo_ai",
                            android.content.Context
                                    .MODE_PRIVATE);
            String apiKey = multiKey("xinyu", AiKey.decrypt(
                    aiPrefs.getString("aiKey", "")));
            boolean useAicy = aiFreeFirst(
                    MultiApi.FN_XINYU);
            if (!useAicy && (apiKey == null
                    || apiKey.isEmpty())) {
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=patrol why=no-channel");
                return "no-channel";
            }
            org.json.JSONObject mem = AiMemory.load(this);
            // v1202: 暂定观察中不拿来主动开口。
            // v1248: 按巡检小类取数（日常·作息、习惯·
            // 常点/常听、位置·家），只认已转正条目。
            String memText = XinyuEnh
                    .promptTextForXinyu(this, mem,
                            XinyuCls.PATROL);
            if (memText.isEmpty()) {
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=patrol why=no-matter");
                return "no-matter";
            }
            StringBuilder blob = new StringBuilder();
            try {
                String today = new java.text.SimpleDateFormat(
                        "yyyy-MM-dd", java.util.Locale.US)
                        .format(new java.util.Date());
                // v716: 同 buildDigest 的坑——裸 FileInputStream
                // 读 /sdcard/flymebobo 的流水会被分区存储拦、
                // 异常被吞、blob 静默为空。统一走稳健读法。
                String jContent = SettingsStore.readTextRobust(
                        SettingsStore.DIR_PUBLIC
                                + "/journal-" + today
                                + ".txt");
                if (jContent != null) {
                    String[] lines = jContent.split("\n");
                    int from = Math.max(0,
                            lines.length - 40);
                    for (int i = from; i < lines.length;
                            i++) {
                        String[] parts = lines[i]
                                .split("\u0001", -1);
                        if (parts.length >= 6
                                && "1".equals(parts[5])) {
                            continue;
                        }
                        if (parts.length >= 5) {
                            blob.append(parts[2])
                                    .append("｜")
                                    .append(parts[3])
                                    .append("｜")
                                    .append(parts[4])
                                    .append("\n");
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            String name = morningPersonaName();
            String who = name.isEmpty()
                    ? "贴身助理" : "「" + name + "」";
            aiFastOverride.set(Boolean.FALSE);
            // v1143: 生成归心语主词一处——巡检词降
            // 为场景简报（素材说明），身份/判断/说
            // 法走主词的有由头模式。
            String[] relMat = XinyuPeopleTodo
                    .relationMaterial(this,
                            blob.toString() + "\n" + memText,
                            false);
            String prompt = "你的记忆本：\n" + memText
                    + relMat[0]
                    + "\n今天到现在的通知流水：\n"
                    + blob
                    // v1365: 硬编码的「现在是傍晚。」撤掉——
                    // 巡检不是只在傍晚跑，时间写死就是
                    // 另一个编钟点的口子；改成生成时刻现算。
                    + "\n" + XinyuTime.timeBlock()
                    + "\n【心语主词】\n"
                    + withPersonaName(AiPrompts.get(this,
                            AiPrompts.KEY_XINYU,
                            AiPrompts.XINYU_DEFAULT))
                    + "\n【场景简报】\n"
                    + withPersonaName(AiPrompts.get(this,
                            AiPrompts.KEY_NUDGE,
                            AiPrompts.NUDGE_DEFAULT))
                    + XinyuEnh.feedbackPrompt(this);
            String r = rowAsk(MultiApi.FN_XINYU,
                    useAicy,
                    "你是" + who
                            + "，只输出正文。",
                    multiBase("xinyu", aiPrefs.getString("aiBase", "https://api.deepseek.com")),
                    apiKey,
                    multiModel("xinyu", aiPrefs.getString("aiModel", "deepseek-chat")), prompt);
            if (r != null) {
                // v737: 同今日一句的防呆拆包（围栏
                // JSON 回包别整坨上药丸）；拆不开就
                // 当没这回事，不闪、不打扰。
                String t = cleanNudgeReply(r);
                // v1365: 本地兜底校验——说错钟点重生成一次，再错不上。
                int saidHour = XinyuTime.wrongHour(t);
                if (t != null && saidHour >= 0) {
                    FileLog.i("Xinyu time-guard retry"
                            + " trigger=scene scene=patrol"
                            + " said=" + saidHour);
                    r = rowAsk(MultiApi.FN_XINYU,
                            useAicy,
                            "你是" + who
                                    + "，只输出正文。",
                            multiBase("xinyu", aiPrefs.getString("aiBase", "https://api.deepseek.com")),
                            apiKey,
                            multiModel("xinyu", aiPrefs.getString("aiModel", "deepseek-chat")), prompt);
                    t = cleanNudgeReply(r);
                    saidHour = XinyuTime.wrongHour(t);
                    if (t != null && saidHour >= 0) {
                        FileLog.i("Xinyu time-guard drop"
                                + " trigger=scene scene=patrol"
                                + " said=" + saidHour);
                        t = null;
                    }
                }
                if (t != null) {
                    android.content.Intent out =
                            new android.content.Intent(
                                    MorningReceiver
                                            .ACTION_NUDGE);
                    out.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
                    out.putExtra("text", t);
                    out.putExtra("kind", "patrol");
                    // v1178: 心语测试发起时把 tag 捎
                    // 过去，出声结果回同一条反馈行。
                    String xtt = XINYU_TEST_TAG.get();
                    if (xtt != null) {
                        out.putExtra("testTag", xtt);
                    }
                    // v1260: 诊断测试开关——立即测试心
                    // 语带解除拦截 extra 时透传到
                    // SystemUI 侧，出声漏斗的临时静默
                    // 门跟着放行。
                    if (XINYU_TEST_BYPASS.get()
                            != null) {
                        out.putExtra(
                                MorningReceiver
                                        .EXTRA_DIAG_BYPASS,
                                true);
                    }
                    sendBroadcast(out);
                    android.content.SharedPreferences
                            pl = getSharedPreferences(
                                    "flymebobo_places",
                                    android.content.Context
                                            .MODE_PRIVATE);
                    pl.edit().putString("patrolDate",
                            new java.text.SimpleDateFormat(
                                    "yyyy-MM-dd",
                                    java.util.Locale.US)
                                            .format(new java
                                                    .util.Date()))
                            .apply();
                    xinyuCountFire(pl);
                    // v1202: 历史 + 真素材落盘。
                    try {
                        String nSrc = aiProvTl.get();
                        if (nSrc == null) {
                            nSrc = useAicy
                                    ? "free" : "paid";
                        }
                        XinyuEnh.recordHistory(this,
                                "patrol", t,
                                nSrc == null ? ""
                                        : nSrc,
                                XinyuEnh.materialsOf(
                                        null, null,
                                        blob.toString(),
                                        null, memText,
                                        relMat[1]));
                    } catch (Throwable ignored) {
                    }
                    FileLog.i("Xinyu fired trigger=scene"
                            + " scene=patrol picked=pending"
                            + " text=" + t);
                    outcome = "fired";
                } else {
                    FileLog.i("Xinyu skip trigger=scene"
                            + " scene=patrol why=ai-silent");
                    outcome = "ai-silent";
                }
            } else {
                outcome = "ai-fail";
            }
        } catch (Throwable t) {
            FileLog.i("Butler nudge fail " + t);
            outcome = "fail";
        } finally {
            aiFastOverride.remove();
        }
        return outcome;
    }

    /** v1141: 下班提前提醒 prep——治理并入主动
     * 提醒：MorningReceiver 巡检在学习窗口内、
     * 三条件齐备时托过来（素材在 extras 里），
     * 本处用说话组下班词（AiPrompts.KEY_WORK-
     * OFF）让 AI 临场决定说不说、说什么；AI 回
     * 空 = 这次不开口（记 declined，窗口内过会
     * 儿可再问）。v1143: 生成改归心语主词 +
     * 下班简报（KEY_WORKOFF 降为简报）；通道不
     * 可用/请求失败一律沉默（v1141 的到点回落
     * 固定句 workOffFallback 已整套删除——那本
     * 质是定时器式开口，与合并红线冲突）。生成
     * 成功经 ACTION_WORKOFF 闪给 SystemUI（只
     * 闪不语音，BubbleWindow.onWorkOffNudge），
     * 并落引擎每日预算账。 */
    private void handleWorkOffPrep(
            android.content.Intent intent) {
        try {
            android.content.SharedPreferences places =
                    getSharedPreferences(
                            "flymebobo_places",
                            android.content.Context
                                    .MODE_PRIVATE);
            // v1207: 次数取消；安静时段 + 题材静默照常。
            if (XinyuEnh.inQuietHours(this)
                    || XinyuEnh.isTopicSilent(this,
                            XinyuEnh.topicOf(
                                    "workoff"))) {
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=workoff why="
                        + (XinyuEnh.inQuietHours(this)
                                ? "quiet-hours"
                                : XinyuEnh.isTopicSilent(
                                        this, XinyuEnh
                                                .topicOf(
                                                        "workoff"))
                                        ? "topic-silent"
                                        : "quiet-hours"));
                return;
            }
            // v1248: 下班提醒 AI 开关关了不生成、不念。
            if (!XinyuCls.aiOn(this, XinyuCls.OFFWORK)) {
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=workoff why=aiCls-off");
                return;
            }
            String todo = intent.getStringExtra(
                    "todo");
            String schedule = intent.getStringExtra(
                    "schedule");
            int sitMin = intent.getIntExtra(
                    "sitMin", 0);
            int usualMin = intent.getIntExtra(
                    "usualMin", -1);
            int q1Min = intent.getIntExtra("q1Min",
                    -1);
            int arriveMin = intent.getIntExtra(
                    "arriveMin", -1);
            String traffic = intent.getStringExtra(
                    "traffic");
            android.content.SharedPreferences
                    aiPrefs = getSharedPreferences(
                            "flymebobo_ai",
                            android.content.Context
                                    .MODE_PRIVATE);
            String apiKey = multiKey("xinyu", AiKey.decrypt(
                    aiPrefs.getString("aiKey", "")));
            boolean useAicy = aiFreeFirst(
                    MultiApi.FN_XINYU);
            if (!useAicy && (apiKey == null
                    || apiKey.isEmpty())) {
                // v1143: 合并引擎口径——AI 不可用一
                // 律沉默（v1141 的到点回落固定句退
                // 役：那本质是定时器式开口）。
                places.edit().putLong(
                        "workRemindDeclinedAt",
                        System.currentTimeMillis())
                        .apply();
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=workoff why=no-channel");
                return;
            }
            // 素材拼接（代码骨架，词只管判断与说
            // 法；没数据的行不出现，AI 没素材可编）。
            java.text.SimpleDateFormat hmf =
                    new java.text.SimpleDateFormat(
                            "HH:mm",
                            java.util.Locale.US);
            String nowStr = hmf.format(
                    new java.util.Date());
            StringBuilder mat = new StringBuilder();
            mat.append("现在是 ").append(nowStr)
                    .append("。");
            if (usualMin >= 0) {
                mat.append("他通常 ")
                        .append(minToHhmm(usualMin))
                        .append(" 下班");
                if (q1Min >= 0) {
                    mat.append("（近些天最早 ")
                            .append(minToHhmm(q1Min))
                            .append("）");
                }
                mat.append("。");
            }
            if (arriveMin >= 0) {
                mat.append("今天 ")
                        .append(minToHhmm(arriveMin))
                        .append(" 到公司，到现在约 ");
                int h = sitMin / 60;
                int m = sitMin % 60;
                if (h > 0) {
                    mat.append(h).append(" 小时 ");
                }
                mat.append(m).append(" 分钟。");
            }
            if (todo != null && !todo.isEmpty()) {
                mat.append("还没了结的事：")
                        .append(todo).append("。");
            }
            if (schedule != null
                    && !schedule.isEmpty()) {
                mat.append("今天接下来的安排：")
                        .append(schedule).append("。");
            }
            if (traffic != null
                    && !traffic.isEmpty()) {
                mat.append(traffic).append("。");
            }
            String name = morningPersonaName();
            String who = name.isEmpty()
                    ? "贴身助理" : "「" + name + "」";
            aiFastOverride.set(Boolean.FALSE);
            String[] relMat = XinyuPeopleTodo
                    .relationMaterial(this, mat.toString(),
                            false);
            String prompt = "【心语主词】\n"
                    + withPersonaName(AiPrompts.get(
                            this, AiPrompts.KEY_XINYU,
                            AiPrompts.XINYU_DEFAULT))
                    + "\n【场景简报】\n"
                    + withPersonaName(AiPrompts.get(
                            this, AiPrompts.KEY_WORKOFF,
                            AiPrompts.WORKOFF_DEFAULT))
                    + "\n【素材】下班前：\n" + mat
                    + relMat[0]
                    + "\n" + XinyuTime.timeBlock()
                    + XinyuEnh.feedbackPrompt(this)
                    + "\n（以" + who + "的身份说。）";
            String r = rowAsk(MultiApi.FN_XINYU,
                    useAicy,
                    "你是" + who
                            + "，只输出正文。",
                    multiBase("xinyu", aiPrefs.getString("aiBase", "https://api.deepseek.com")),
                    apiKey,
                    multiModel("xinyu", aiPrefs.getString("aiModel", "deepseek-chat")), prompt);
            if (r == null) {
                places.edit().putLong(
                        "workRemindDeclinedAt",
                        System.currentTimeMillis())
                        .apply();
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=workoff why=ai-fail");
                return;
            }
            String t = cleanNudgeReply(r);
            // v1365: 本地兜底校验——说错钟点重生成一次，再错不上。
            int saidHour = XinyuTime.wrongHour(t);
            if (t != null && saidHour >= 0) {
                FileLog.i("Xinyu time-guard retry"
                        + " trigger=scene scene=workoff"
                        + " said=" + saidHour);
                r = rowAsk(MultiApi.FN_XINYU,
                        useAicy,
                        "你是" + who
                                + "，只输出正文。",
                        multiBase("xinyu", aiPrefs.getString("aiBase", "https://api.deepseek.com")),
                        apiKey,
                        multiModel("xinyu", aiPrefs.getString("aiModel", "deepseek-chat")), prompt);
                t = cleanNudgeReply(r);
                saidHour = XinyuTime.wrongHour(t);
                if (t != null && saidHour >= 0) {
                    FileLog.i("Xinyu time-guard drop"
                            + " trigger=scene scene=workoff"
                            + " said=" + saidHour);
                    t = null;
                }
            }
            if (t == null) {
                places.edit().putLong(
                        "workRemindDeclinedAt",
                        System.currentTimeMillis())
                        .apply();
                FileLog.i("Work off prep declined"
                        + " (ai silent)");
                return;
            }
            // v1202: 历史 + 真素材落盘。
            try {
                String wSrc = aiProvTl.get();
                        if (wSrc == null) {
                            wSrc = useAicy
                                    ? "free" : "paid";
                        }
                XinyuEnh.recordHistory(this, "workoff",
                        t, wSrc == null ? "" : wSrc,
                        XinyuEnh.materialsOf(null,
                                mat.toString(), null,
                                null, null, relMat[1]));
            } catch (Throwable ignored) {
            }
            fireWorkOff(places, t, "ai");
        } catch (Throwable t) {
            FileLog.i("Work off prep fail " + t);
        } finally {
            aiFastOverride.remove();
        }
    }

    private static String minToHhmm(int min) {
        if (min < 0) {
            return "--:--";
        }
        return String.format(java.util.Locale.US,
                "%02d:%02d", min / 60, min % 60);
    }

    /** v1141: 下班提醒闪送——广播给 SystemUI
     * 边缘闪（只闪不语音），并把今日已提醒落账
     * （workRemindDate，每日一次的闸在账上）。 */
    private void fireWorkOff(
            android.content.SharedPreferences places,
            String text, String src) {
        try {
            android.content.Intent out =
                    new android.content.Intent(
                            MorningReceiver
                                    .ACTION_WORKOFF);
            out.setPackage("com.android.systemui");
            out.putExtra("text", text);
            sendBroadcast(out);
            String today = new java.text
                    .SimpleDateFormat("yyyy-MM-dd",
                            java.util.Locale.US)
                                    .format(new java
                                            .util.Date());
            places.edit().putString(
                    "workRemindDate", today).apply();
            xinyuCountFire(places);
            FileLog.i("Xinyu fired trigger=scene"
                    + " scene=workoff picked=schedule/"
                    + "todo/traffic src=" + src
                    + " text=" + text);
        } catch (Throwable t) {
            FileLog.i("Work off fire fail " + t);
        }
    }

    /** v640/v1207: AI 摘出的待办并进同一本账：
     * pending 本体 + 结构化待办（due/person/source/
     * confidence）。广告/群聊闲话/无时间无动作不摘；
     * 拿不准先暂定，确认后才催。 */
    /** v1246: 本地暂定待办候选标题（供 AI 逐条裁决
     * 用，最多 10 条；为空时返回“无”。 */
    private String tentativeList(Context ctx) {
        try {
            StringBuilder sb = new StringBuilder();
            int n = 0;
            for (XinyuPeopleTodo.Todo t
                    : XinyuPeopleTodo.todos(ctx)) {
                if (t == null
                        || !"tentative".equals(t.status)) {
                    continue;
                }
                if (n > 0) sb.append("；");
                sb.append(t.title);
                if (++n >= 10) break;
            }
            return n == 0 ? "无" : sb.toString();
        } catch (Throwable ignored) {
            return "无";
        }
    }

    /** v1246: 待办归一落账——fromAi=true 时才是 AI
     * 确认过的（confidence 非 low/暂定且有时间才
     * open，否则暂定）；fromAi=false 是本地识别
     * （信息卡即时记/流水摘取），一律先暂定，不
     * 过 AI 不进账。确认后立即广播 TODO_CHANGED，
     * 面板当场刷，不等下一轮。 */
    private void mergeTodos(org.json.JSONArray todos,
            String yday, boolean fromAi) {
        if (todos == null || todos.length() == 0) return;
        try {
            for (int i = 0; i < todos.length(); i++) {
                org.json.JSONObject t = todos.optJSONObject(i);
                if (t == null) continue;
                String text = t.optString("text", "").trim();
                if (text.isEmpty() || text.length() > 60
                        || XinyuPeopleTodo.sensitive(text)
                        || XinyuEnh.isDeletedMem(this,
                                "pending", text)
                        || XinyuPeopleTodo.todoRejected(this, text)) {
                    continue;
                }
                String dueText = t.optString("due", "");
                long due = XinyuPeopleTodo.parseDue(
                        dueText + " " + text,
                        System.currentTimeMillis());
                String person = t.optString("person", "");
                String source = t.optString("source", "");
                if (source.isEmpty()) {
                    source = "通知提取（通知流水）";
                } else if (!source.contains("提取")) {
                    source = "通知提取 · " + source;
                }
                String confidence = t.optString("confidence", "");
                boolean confirmed = fromAi && due > 0
                        && !"low".equals(confidence)
                        && !"暂定".equals(confidence);
                XinyuPeopleTodo.Todo todo =
                        XinyuPeopleTodo.addTodo(this, text, due,
                                source,
                                t.optString("sourceText", text),
                                person, confirmed);
                if (todo != null && !confirmed) {
                    XinyuEnh.noteLearned(this, "pending", text,
                            "待办提取（通知流水）");
                }
            }
            FileLog.i("Morning todos merged");
            MorningReceiver.notifyTodoChanged(this);
        } catch (Throwable ignored) {
        }
    }

    /** v1246: AI 逐条裁决“不是待办”——只撤暂定条
     * 目（已进账的不动），走正常 reject 路子：记
     * rejected、不再学回、不留脏数据；撤完立即通
     * 知面板重刷。 */
    private void applyNotTodos(org.json.JSONArray arr) {
        if (arr == null || arr.length() == 0) return;
        try {
            for (int i = 0; i < arr.length(); i++) {
                String text = arr.optString(i, "").trim();
                if (text.isEmpty()) continue;
                for (XinyuPeopleTodo.Todo t
                        : XinyuPeopleTodo.todos(this)) {
                    if (t != null
                            && "tentative".equals(t.status)
                            && (text.equals(t.title)
                                    || t.title.contains(text)
                                    || text.contains(t.title))) {
                        XinyuPeopleTodo.reject(this, t.id);
                        FileLog.i("Morning todo not-todo reject");
                        break;
                    }
                }
            }
            MorningReceiver.notifyTodoChanged(this);
        } catch (Throwable ignored) {
        }
    }

    /** v735: 今日卡实时天气——SystemUI 开面板发现
     * 缓存过期时托过来：用早报同款 fetchWeather 拉
     * 一份最新，落盘 weather_live.txt（带时间戳）
     * 再广播回 SystemUI。拉不到就不回，卡上不占位。 */
    private void handleTodayWeatherReq() {
        try {
            String[] w = MorningReceiver.fetchWeatherNow(
                    this);
            if (w == null || w.length < 6) {
                // v971: 失败行带原因后缀（逐腿细节在
                // MorningReceiver 的 Weather … 行里）。
                FileLog.i("Today weather fetch fail: "
                        + MorningReceiver.lastWeatherError);
                return;
            }
            // v935: 标注用最近一次取数实际地名（自动
            // 定位时是区县名），与早报卡同口径。
            String city = MorningReceiver.placeOf(this);
            String cur = w.length > 6 ? w[6] : w[2];
            try {
                java.io.FileWriter wr =
                        new java.io.FileWriter(
                                new java.io.File(
                                        SettingsStore
                                                .DIR_PUBLIC
                                                + "/weather_live.txt"),
                                false);
                // v977: 尾字段（下标 7）加数据源标记
                // ——SystemUI 侧解析只读 0..6、尾巴加
                // 字段不破下标；切换天气接口后旧源缓
                // 存靠它识别、不再被吃。
                // v980: 再尾加三字段（下标 8/9/10）：
                // 内部天气代码 + 日出/日落分钟数——信
                // 息卡实时天气背景映射状态/判昼夜用；
                // SystemUI 侧旧下标 0..7 解析不破。
                // v1156: 再尾加两字段（下标 11/12）：
                // 彩云 realtime skycon 原码 + 冲突核
                // 对结论——顶栏缓存复用时 WxNow 回执
                // 照样对得上原料；旧解析只读 0..10
                // 不破。
                wr.write(city + "\u0001" + w[0]
                        + "\u0001" + w[1] + "\u0001"
                        + w[2] + "\u0001" + w[4]
                        + "\u0001" + cur + "\u0001"
                        + System.currentTimeMillis()
                        + "\u0001"
                        + MorningReceiver.lastWeatherSrc
                        + "\u0001"
                        + (w.length > 5 ? w[5] : "")
                        + "\u0001"
                        + MorningReceiver.lastWxSunriseMin
                        + "\u0001"
                        + MorningReceiver.lastWxSunsetMin
                        + "\u0001"
                        + MorningReceiver.lastWxRtSkycon
                        + "\u0001"
                        + MorningReceiver.lastWxConflict);
                wr.close();
            } catch (Throwable ignored) {
            }
            android.content.Intent out =
                    new android.content.Intent(
                            MorningReceiver
                                    .ACTION_TODAY_WEATHER);
            out.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
            out.putExtra("city", city);
            out.putExtra("cond", w[0]);
            out.putExtra("tmin", w[1]);
            out.putExtra("tmax", w[2]);
            out.putExtra("aqi", w[4]);
            out.putExtra("cur", cur);
            // v980: 天气代码 + 日出日落随行（信息卡
            // 实时天气背景用）。
            out.putExtra("code",
                    w.length > 5 ? w[5] : "");
            out.putExtra("sr",
                    MorningReceiver.lastWxSunriseMin);
            out.putExtra("ss",
                    MorningReceiver.lastWxSunsetMin);
            // v1156: 对账原料随行（顶栏 WxNow 回执
            // 在 SystemUI 侧拼）。
            out.putExtra("skycon",
                    MorningReceiver.lastWxRtSkycon);
            out.putExtra("conflict",
                    MorningReceiver.lastWxConflict);
            sendBroadcast(out);
            FileLog.i("Today weather sent city=" + city
                    + " cond=" + w[0] + " cur=" + cur);
            // v1156: 顶栏天气定版回执（原料对账行）
            // ——刚拉回的新鲜成品 cacheAge=0；缓存
            // 复用的定版行由 SystemUI 侧 today-
            // Weather() 按缓存年龄打。
            FileLog.i("WxNow src="
                    + (MorningReceiver.lastWxServedBy
                            .isEmpty() ? "-"
                            : MorningReceiver
                                    .lastWxServedBy)
                    + " skycon="
                    + (MorningReceiver.lastWxRtSkycon
                            .isEmpty() ? "-"
                            : MorningReceiver
                                    .lastWxRtSkycon)
                    + " mapped=" + w[0]
                    + " cacheAge=0"
                    + (MorningReceiver.lastWxConflict
                            .isEmpty() ? ""
                            : " conflict="
                                    + MorningReceiver
                                            .lastWxConflict));
        } catch (Throwable t) {
            FileLog.i("Today weather fail " + t);
        }
    }

    /** v1262: 天气预报播报组装（起床时间闹钟 / 诊断
     * 「报今天」「报明天」手动按钮）——本地规则句
     * （街道级）＋ AI 推荐句（开关开着才问 AI）＋
     * 新闻段（只在早上报今天那句、联网新鲜事开着
     * 才取），三段拼成一句、一次播报（NODE_MORNING
     * 一个队列条目，整句播完才放行后面的播报）。
     * 闸门：心语总开关（自动/手动都拦）、安静时段
     * （自动拦、手动不拦）、心语发声（只拦出声、
     * 不拦生成）；天气取不到整句不播（新闻跟随天
     * 气，天气不播新闻也不播）；AI 不可用只报本地
     * 句，不报错不卡住。手动不写去重账、不计节流。 */
    private void handleWxForecastPrep(
            android.content.Intent in) {
        boolean manual = in.getBooleanExtra(
                MorningReceiver.EXTRA_MANUAL_TEST, false);
        String which = in.getStringExtra(
                MorningReceiver.EXTRA_WX_WHICH);
        if (which == null
                || (!"today".equals(which)
                        && !"tomorrow".equals(which))) {
            which = "today";
        }
        boolean isToday = "today".equals(which);
        // v1264: 普版行手动按钮（EXTRA_WX_FOLLOW_
        // ADVICE）——非本地段（推荐句＋新闻段）跟
        // AI 推荐开关走：开关开着才带，关着只报本
        // 地句；诊断行/自动播报不带本 extra，口径
        // 一字不动。反馈行 tag（默认 wxtest，普版
        // 行传 wxlocal）。
        boolean followAdvice = in.getBooleanExtra(
                MorningReceiver.EXTRA_WX_FOLLOW_ADVICE,
                false);
        String fbTag = in.getStringExtra(
                MorningReceiver.EXTRA_WX_TEST_TAG);
        if (fbTag == null || fbTag.isEmpty()) {
            fbTag = "wxtest";
        }
        try {
            android.content.SharedPreferences feats =
                    getSharedPreferences(
                            "flymebobo_features",
                            android.content.Context
                                    .MODE_PRIVATE);
            android.content.SharedPreferences places =
                    getSharedPreferences(
                            "flymebobo_places",
                            android.content.Context
                                    .MODE_PRIVATE);
            if (!feats.getBoolean("aiEnabled", true)) {
                FileLog.i("Wx forecast skip why=ai-off"
                        + (manual ? " manual" : ""));
                if (manual) {
                    VoiceAnnouncer.reportTestResult(this,
                            fbTag, false,
                            "没播报：心语总开关关着");
                }
                return;
            }
            if (!manual && XinyuEnh.inQuietHours(this)) {
                FileLog.i("Wx forecast skip why=quiet-hours");
                return;
            }
            String today = new java.text.SimpleDateFormat(
                    "yyyy-MM-dd", java.util.Locale.US)
                    .format(new java.util.Date());
            if (!manual && isToday && today.equals(
                    places.getString("wxForecastDate", ""))) {
                FileLog.i("Wx forecast skip why=dup-day");
                return;
            }
            String todayLine =
                    MorningReceiver.todayForecastLine(
                            this, places);
            String tomorrowLine =
                    MorningReceiver.tomorrowForecastLine(
                            this, places);
            String ruleLine = isToday ? todayLine
                    : tomorrowLine;
            if (ruleLine == null || ruleLine.isEmpty()) {
                FileLog.i("Wx forecast skip why=wx-fail");
                if (manual) {
                    VoiceAnnouncer.reportTestResult(this,
                            fbTag, false,
                            "没播报：天气取数失败");
                }
                return;
            }
            // v1264: 落一份最近命中源（普版行副文案
            // 读它显示当前生效源；与 wxForecastDate
            // 同一本 flymebobo_places、同一次取数
            // 的落盘口径，不另起账本）。
            try {
                places.edit().putString("wxLastServedBy",
                        MorningReceiver.lastWxServedBy
                                == null ? ""
                                : MorningReceiver
                                        .lastWxServedBy)
                        .apply();
            } catch (Throwable ignored) {
            }
            String tmr = "";
            try {
                tmr = MorningReceiver.tomorrowFirstEvent(
                        this);
            } catch (Throwable ignored) {
            }
            String advice = null;
            if (MorningReceiver.wxAdviceOn(this)) {
                advice = askWxAdvice(todayLine,
                        tomorrowLine, tmr, isToday);
            }
            String news = null;
            // v1264: 普版行（followAdvice）才多一道
            // 门——新闻段也跟 AI 推荐开关走（开关关
            // 着只报本地句）；诊断行/自动播报仍只看
            // 联网新鲜事开关，口径一字不动。
            if (isToday && XinyuEnh.webOn(this)
                    && (!followAdvice
                            || MorningReceiver
                                    .wxAdviceOn(this))) {
                news = fetchMorningNews(
                        XinyuEnh.newsTypes(this));
            }
            StringBuilder full = new StringBuilder(
                    ruleLine);
            if (advice != null && !advice.isEmpty()) {
                full.append("。").append(advice);
                char last = advice.charAt(
                        advice.length() - 1);
                if ("。！？".indexOf(last) < 0) {
                    full.append("。");
                }
            }
            if (news != null && !news.isEmpty()) {
                full.append("。").append(news);
            }
            boolean voiceOn = feats.getBoolean(
                    "voiceXinyu", true);
            if (!voiceOn) {
                FileLog.i("Wx forecast composed"
                        + " voice-off, not spoken");
                VoiceAnnouncer.reportTestResult(this,
                        fbTag, true,
                        "已生成，未出声（心语发声关着）");
                return;
            }
            android.content.Intent out =
                    new android.content.Intent(
                            MorningReceiver
                                    .ACTION_WX_FORECAST);
            out.setPackage("com.android.systemui");
            out.putExtra("text", full.toString());
            out.putExtra("manualTest", manual);
            if (manual) {
                out.putExtra("testTag",
                        fbTag + ":" + which);
            }
            sendBroadcast(out);
            if (!manual && isToday) {
                places.edit().putString("wxForecastDate",
                        today).apply();
            }
            FileLog.i("Wx forecast sent which=" + which
                    + (advice != null ? " +advice" : "")
                    + (news != null ? " +news" : "")
                    + " src="
                    + (MorningReceiver.lastWxServedBy
                            == null
                            || MorningReceiver
                                    .lastWxServedBy
                                    .isEmpty()
                            ? "-" : MorningReceiver
                                    .lastWxServedBy)
                    + (manual ? " manual" : ""));
            VoiceAnnouncer.reportTestResult(this,
                    fbTag, true,
                    (manual ? "已播报" : "早上已播报")
                            + (isToday ? "今天" : "明天")
                            + "天气"
                            + (advice != null ? "＋推荐" : "")
                            + (news != null ? "＋新闻" : ""));
        } catch (Throwable t) {
            FileLog.i("Wx forecast fail " + t);
            if (manual) {
                VoiceAnnouncer.reportTestResult(this,
                        fbTag, false,
                        "没播报：组装异常");
            }
        }
    }

    /** v1262: 天气预报 AI 推荐——取数口与分流不变
     * （主词＋天气预报推荐简报键 KEY_WX_ADVICE）；
     * v1315 改走分析通道 FN_ANALYSIS（无专属行）。
     * AI 只给一句推荐、不编造天气数字（数字以给出
     * 的本地取数为准）。AI 不可用/回空返回 null（调
     * 用方只报本地句，不报错不卡住）。开关关着时调
     * 用方根本不调这里（天气/日程不送 AI，数据总
     * 纲）。 */
    private String askWxAdvice(String todayLine,
            String tomorrowLine, String tmr,
            boolean isToday) {
        try {
            if ((todayLine == null || todayLine.isEmpty())
                    && (tomorrowLine == null
                            || tomorrowLine.isEmpty())) {
                return null;
            }
            android.content.SharedPreferences aiPrefs =
                    getSharedPreferences("flymebobo_ai",
                            android.content.Context
                                    .MODE_PRIVATE);
            String apiKey = multiKey("analysis",
                    AiKey.decrypt(aiPrefs.getString(
                            "aiKey", "")));
            // v1315: 天气分析改走分析通道（无专属行；
            // 提示词与行为不动，只换通道）。
            boolean useAicy = aiFreeFirst(
                    MultiApi.FN_ANALYSIS);
            if (!useAicy && (apiKey == null
                    || apiKey.isEmpty())) {
                FileLog.i("Wx advice skip why=no-channel");
                return null;
            }
            String name = morningPersonaName();
            String who = name.isEmpty()
                    ? "贴身助理" : "「" + name + "」";
            StringBuilder mat = new StringBuilder();
            if (todayLine != null && !todayLine.isEmpty()) {
                mat.append("今天天气：").append(todayLine)
                        .append("\n");
            }
            if (tomorrowLine != null
                    && !tomorrowLine.isEmpty()) {
                mat.append("明天天气：").append(tomorrowLine)
                        .append("\n");
            }
            if (tmr != null && !tmr.isEmpty()) {
                mat.append("明天第一件事：").append(tmr)
                        .append("\n");
            }
            mat.append("这次是报")
                    .append(isToday ? "今天" : "明天")
                    .append("，只给这一天的建议。");
            String prompt = "\n"
                    + withPersonaName(AiPrompts.get(this,
                            AiPrompts.KEY_XINYU,
                            AiPrompts.XINYU_DEFAULT))
                    + "\n\n"
                    + withPersonaName(AiPrompts.get(this,
                            AiPrompts.KEY_WX_ADVICE,
                            AiPrompts.WX_ADVICE_DEFAULT))
                    + "\n\n" + mat.toString()
                    + "\n" + XinyuTime.timeBlock()
                    + "\n（以" + who + "的身份说。）";
            String r = rowAsk(MultiApi.FN_ANALYSIS, useAicy,
                    "你是" + who + "，只输出正文。",
                    multiBase("analysis",
                            aiPrefs.getString("aiBase",
                                    "https://api.deepseek.com")),
                    apiKey,
                    multiModel("analysis",
                            aiPrefs.getString("aiModel",
                                    "deepseek-chat")),
                    prompt);
            String t = cleanNudgeReply(r);
            if (t == null || t.isEmpty()) {
                FileLog.i("Wx advice ai empty/fail");
                return null;
            }
            return t;
        } catch (Throwable t) {
            FileLog.i("Wx advice fail " + t);
            return null;
        }
    }

    /** v1268: 播报润色——触发侧（票务倒数/充电/存储/
     * 久屏/通知播报）把固定模板句与事实素材托来，
     * 这里用心语通道现写一句再回 SystemUI 念。门：
     * AI 总开关与场景心语 AI 开关任一关着、或安静
     * 时段/免打扰、或 AI 调用失败/超时/回空/没过校
     * 验，都回本地句（不空轮、不报错）。回程必有一
     * 次（润色句或本地句）；触发侧 8 秒看门狗兜底。
     * 看门狗已补念过本地句（state=watchdog）时不
     * 再回，避免一轮念两遍。 */
    private void handlePolishPrep(
            android.content.Intent intent) {
        String polishKind =
                intent.getStringExtra("polishKind");
        String material =
                intent.getStringExtra("material");
        String localText =
                intent.getStringExtra("localText");
        String replyAction =
                intent.getStringExtra("replyAction");
        String replyKind =
                intent.getStringExtra("replyKind");
        String replyXid =
                intent.getStringExtra("replyXid");
        String roundKey =
                intent.getStringExtra("roundKey");
        String reqId = intent.getStringExtra("reqId");
        String matsJson =
                intent.getStringExtra("matsJson");
        String histKind =
                intent.getStringExtra("histKind");
        if (polishKind == null) polishKind = "";
        if (localText == null) localText = "";
        if (replyAction == null || replyAction.isEmpty()) {
            return;
        }
        String finalText = localText;
        boolean polished = false;
        try {
            // 安静时段/免打扰：不调 AI（省额度），回本地
            // 句——SystemUI 漏斗到点仍会拦下不念。
            if (XinyuCls.polishOn(this)
                    && !XinyuEnh.inQuietHours(this)
                    && !TempSilence.isSystemDndOn(this)) {
                String polishedText = askPolish(polishKind,
                        material, localText, intent);
                if (polishedText != null
                        && !polishedText.isEmpty()) {
                    finalText = polishedText;
                    polished = true;
                }
            }
        } catch (Throwable t) {
            FileLog.i("Polish fail kind=" + polishKind
                    + " " + t);
        }
        try {
            // 看门狗已补念过本地句（state=watchdog）——
            // 不再补一句，免一轮念两遍。
            android.content.SharedPreferences polish =
                    getSharedPreferences(
                            MorningReceiver.POLISH_PREFS,
                            android.content.Context
                                    .MODE_PRIVATE);
            if (roundKey != null && !roundKey.isEmpty()) {
                String st = polish.getString(
                        "st_" + roundKey, "");
                if ("watchdog".equals(st)) {
                    polish.edit().remove("st_" + roundKey)
                            .apply();
                    FileLog.i("Polish skip late kind="
                            + polishKind + " round="
                            + roundKey);
                    return;
                }
                polish.edit().putString("st_" + roundKey,
                        "replied").apply();
            }
            android.content.Intent out =
                    new android.content.Intent(replyAction);
            out.setPackage("com.android.systemui");
            out.putExtra("text", finalText);
            out.putExtra("polished", polished);
            if (replyKind != null) {
                out.putExtra("kind", replyKind);
            }
            if (replyXid != null) {
                out.putExtra("xid", replyXid);
            }
            if (reqId != null) {
                out.putExtra("reqId", reqId);
            }
            sendBroadcast(out);
            // 充电类：AI 路的历史由这里用终稿句记（本
            // 地路触发侧已记过，不重复；AI 失败回本地
            // 句时也记，src 记 free，与旧口径一致）。
            if (histKind != null && !histKind.isEmpty()) {
                try {
                    org.json.JSONObject mats = null;
                    if (matsJson != null
                            && !matsJson.isEmpty()) {
                        mats = new org.json.JSONObject(
                                matsJson);
                    }
                    String sSrc = aiProvTl.get();
                    if (sSrc == null || sSrc.isEmpty()) {
                        sSrc = polished ? "paid" : "free";
                    }
                    XinyuEnh.recordHistory(this, histKind,
                            finalText, sSrc, mats);
                } catch (Throwable ignored) {
                }
            }
            FileLog.i("Polish reply kind=" + polishKind
                    + " polished=" + polished);
        } catch (Throwable t) {
            FileLog.i("Polish reply fail " + t);
        }
    }

    /** v1268: 润色单问——取数口与分流不变（主词＋
     * 润色简报键），总预算 5 秒；v1315 改走摘要通
     * 道 FN_SUMMARY（润色没有自己的行，归摘要行）。
     * AI 只写一句、不编数字（数字以素材为准）；通
     * 知类必须原样含着应用名、标题与正文，否则判
     * 失败回本地。 */
    private String askPolish(String polishKind,
            String material, String localText,
            android.content.Intent intent) {
        try {
            boolean isNotif = "notif".equals(polishKind);
            String briefKey = isNotif
                    ? AiPrompts.KEY_POLISH_NOTIF
                    : AiPrompts.KEY_POLISH_REMIND;
            String briefDef = isNotif
                    ? AiPrompts.POLISH_NOTIF_DEFAULT
                    : AiPrompts.POLISH_REMIND_DEFAULT;
            android.content.SharedPreferences aiPrefs =
                    getSharedPreferences("flymebobo_ai",
                            android.content.Context
                                    .MODE_PRIVATE);
            String apiKey = multiKey("summary",
                    AiKey.decrypt(aiPrefs.getString(
                            "aiKey", "")));
            // v1315: 通知润色改走摘要通道（润色没有自己
            // 的行，归摘要行；提示词、6 秒兜底、AI 关着
            // 念本地句都不动）。
            boolean useAicy = aiFreeFirst(
                    MultiApi.FN_SUMMARY);
            if (!useAicy && (apiKey == null
                    || apiKey.isEmpty())) {
                FileLog.i("Polish skip kind=" + polishKind
                        + " why=no-channel");
                return null;
            }
            String name = morningPersonaName();
            String who = name.isEmpty()
                    ? "贴身助理" : "「" + name + "」";
            StringBuilder mat = new StringBuilder();
            if (material != null && !material.isEmpty()) {
                mat.append(material).append("\n");
            }
            mat.append("本地句（AI 关着/失败时就念这句）：")
                    .append(localText == null ? ""
                            : localText);
            String prompt = "\n"
                    + withPersonaName(AiPrompts.get(this,
                            AiPrompts.KEY_XINYU,
                            AiPrompts.XINYU_DEFAULT))
                    + "\n\n"
                    + withPersonaName(AiPrompts.get(this,
                            briefKey, briefDef))
                    + "\n\n" + mat.toString()
                    // v1365: 润色也带具体时间 + 不许编
                    // （预览 Q2 口径）。只改提示词，不做
                    // 本地兜底校验——润色是改写给定的本
                    // 地句，句里的时间来自素材，polishCheck
                    // 已守数字；素材时间按原文说。
                    + "\n" + XinyuTime.timeBlock()
                    + "\n（以" + who + "的身份说。）";
            String r = rowAskTimed(MultiApi.FN_SUMMARY,
                    useAicy,
                    "你是" + who + "，只输出正文。",
                    multiBase("summary",
                            aiPrefs.getString("aiBase",
                                    "https://api.deepseek.com")),
                    apiKey,
                    multiModel("summary",
                            aiPrefs.getString("aiModel",
                                    "deepseek-chat")),
                    prompt,
                    MorningReceiver.POLISH_BUDGET_SEC);
            String t = isNotif
                    ? cleanLineReply(r, 1, 600)
                    : cleanLineReply(r, 4, 80);
            if (t == null || t.isEmpty()) {
                FileLog.i("Polish ai empty/fail kind="
                        + polishKind);
                return null;
            }
            // 通知类：润色句必须原样含着应用名、标题
            // 与正文（防 AI 概括/改写消息内容）；提醒
            // 类：必须含着素材里的数字（防编数字）。
            if (!polishCheck(polishKind, t, intent)) {
                FileLog.i("Polish check fail kind="
                        + polishKind);
                return null;
            }
            return t;
        } catch (Throwable t) {
            FileLog.i("Polish fail " + t);
            return null;
        }
    }

    /** v1268: 润色校验——通知类：润色句须原样含着应
     * 用名、标题与正文（去空白后比对，防 AI 概括/改
     * 写消息内容）；提醒类：润色句须含着 checkNums
     * 里的每个数字（逗号隔开，如分钟/电量/存储/亮
     * 屏小时，防 AI 编数字）。任一缺了都判失败、回
     * 本地。 */
    private static boolean polishCheck(String polishKind,
            String text, android.content.Intent intent) {
        try {
            String norm = text.replaceAll("\\s+", "");
            if ("notif".equals(polishKind)) {
                String[] keys = {
                        intent.getStringExtra("checkLabel"),
                        intent.getStringExtra("checkTitle"),
                        intent.getStringExtra("checkContent"),
                };
                for (String k : keys) {
                    if (k == null || k.isEmpty()) {
                        continue;
                    }
                    String nk = k.replaceAll("\\s+", "");
                    if (!nk.isEmpty() && !norm.contains(nk)) {
                        return false;
                    }
                }
                return true;
            }
            String nums = intent.getStringExtra("checkNums");
            if (nums == null || nums.isEmpty()) {
                return true;
            }
            for (String n : nums.split(",")) {
                String num = n.trim();
                if (!num.isEmpty() && !norm.contains(num)) {
                    return false;
                }
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1268: 带总预算的 rowAsk（播报润色专用）——借
     * 道腿先问（上限 awaitSec），不通且有 Key 再走
     * 付费腿（用剩下的时间）；总耗时不超 awaitSec
     * 太多。超时/失败都回 null，调用方回本地句。 */
    private String rowAskTimed(String fn,
            boolean freeFirst, String system,
            String apiBase, String apiKey, String apiModel,
            String prompt, long awaitSec) {
        long start = android.os.SystemClock
                .elapsedRealtime();
        if (freeFirst) {
            String r = aicyAskTimed(system, prompt,
                    awaitSec);
            if (r != null) {
                if (!"shared".equals(aiProvTl.get())) {
                    aiProvTl.set("free");
                }
                return r;
            }
            if (apiKey == null || apiKey.isEmpty()) {
                FileLog.i("RowModeTimed fn=" + fn
                        + " free borrow-fail no-key -> null");
                return null;
            }
        }
        long left = awaitSec - (android.os.SystemClock
                .elapsedRealtime() - start) / 1000;
        if (left <= 0) {
            return null;
        }
        return aiChatOnceTimedPaidOnly(apiBase, apiKey,
                apiModel, prompt, left, null, null);
    }

    /** v1268: 带上限的借道直问（aicyAsk 的限时版，
     * 同 ping 门口径；委托主设备那步同款先走）。 */
    private String aicyAskTimed(String system, String user,
            long awaitSec) {
        aiProvTl.remove();
        if (!CfgShare.isServing()) {
            CfgShare.AiResult via = CfgShare
                    .aiViaPrimary(this, "aicy", system, user);
            if (via != null && via.text != null) {
                aiProvTl.set("shared");
                return via.text;
            }
        }
        return aicyAskInternal(system, user, true, awaitSec);
    }

    /** v1265: 中文条目判定——含汉字且汉字数不少
     * 于拉丁字母数（“NBA总决赛”这类中英混排算
     * 中文，纯英文标题算非中文）。早上新闻段只
     * 播中文，不改写、不翻译。 */
    private static boolean isChineseNewsText(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        int cjk = 0;
        int latin = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= '\u4E00' && c <= '\u9FFF')
                    || (c >= '\u3400' && c <= '\u4DBF')) {
                cjk++;
            } else if ((c >= 'A' && c <= 'Z')
                    || (c >= 'a' && c <= 'z')) {
                latin++;
            }
        }
        return cjk > 0 && cjk >= latin;
    }

    /** v1262: 早上播报的新闻段——按选中类型顺序各
     * 查一次 Bing（zh-CN，今日＋类型），只查选中
     * 的、不查没选中的；每条「类型：标题，摘要」
     * （摘要按取到的长度正常说，不限一句话、不展
     * 开全文），按标题去重，总共 10 条封顶。任一
     * 类型失败/零结果只跳过该类型；全空回 null
     * （调用方不拼这一段）。v1265: 只取中文条目
     * （标题与摘要都须是中文，非中文跳过、按类
     * 型顺序往后补够 10 条；某类取不到中文就不
     * 播那条，不编造、不拿英文顶；只过滤，不改
     * 写、不翻译）。短超时 4s（bing-
     * SearchTitles 同款），只跟早上播报同行拉。 */
    private String fetchMorningNews(
            java.util.List<String> types) {
        if (types == null || types.isEmpty()) {
            return null;
        }
        String date = new java.text.SimpleDateFormat(
                "yyyy年M月d日", java.util.Locale.CHINA)
                .format(new java.util.Date());
        StringBuilder sb = new StringBuilder();
        java.util.HashSet<String> seen =
                new java.util.HashSet<>();
        int total = 0;
        // v1265: 非中文条目跳过数（标题或摘要任一
        // 非中文即跳过，不编造、不拿英文顶；往后
        // 补够 10 条靠每类多取的余量）。
        int skippedNonZh = 0;
        for (String type : types) {
            if (total >= 10) {
                break;
            }
            String q = "国内热点".equals(type)
                    ? date + " 今日新闻热点"
                    : date + " 今日" + type + "新闻";
            java.util.List<String[]> rs;
            try {
                rs = bingSearchTitles(this, q, 10);
            } catch (Throwable t) {
                continue;
            }
            for (String[] r : rs) {
                if (total >= 10) {
                    break;
                }
                if (r == null || r[0] == null
                        || r[0].isEmpty()) {
                    continue;
                }
                if (!isChineseNewsText(r[0])) {
                    skippedNonZh++;
                    continue;
                }
                if (r.length > 1 && r[1] != null
                        && !r[1].isEmpty()
                        && !isChineseNewsText(r[1])) {
                    skippedNonZh++;
                    continue;
                }
                if (!seen.add(r[0])) {
                    continue;
                }
                StringBuilder item = new StringBuilder();
                item.append(type).append("：")
                        .append(r[0]);
                if (r.length > 1 && r[1] != null
                        && !r[1].isEmpty()) {
                    item.append("，").append(r[1]);
                }
                char last = item.charAt(
                        item.length() - 1);
                if ("。！？".indexOf(last) < 0) {
                    item.append("。");
                }
                sb.append(item);
                total++;
            }
        }
        if (total == 0) {
            FileLog.i("Wx news fail skippedNonZh="
                    + skippedNonZh);
            return null;
        }
        FileLog.i("Wx news n=" + total
                + " skippedNonZh=" + skippedNonZh);
        return "新闻：" + sb.toString();
    }

    /** v735: 今日一句生成——SystemUI 把今日上下文
     * （摘要为主料 + 天气/行程/待取/收纳概况/时段）
     * 托过来，用当前 AI 通道出一句，回广播。AI 不
     * 可用/失败也回一份 ok=false，SystemUI 那边退
     * 回显示摘要原文或留上一句，不硬凑。 */
    /** v1207: 心语素材里有时间有动作的事也摘成
     * 待办（暂定，确认后才催）；只摘取件/会议/
     * 回电/缴费等明确类，不摘闲话。 */
    private void extractTodosFromMaterial(String material) {
        if (material == null || material.isEmpty()) return;
        try {
            android.content.SharedPreferences feats =
                    getSharedPreferences("flymebobo_features",
                            android.content.Context.MODE_PRIVATE);
            if (!feats.getBoolean("aiTodo", true)
                    || !feats.getBoolean("aiMemory", true)) {
                return;
            }
            String[] lines = material.split("\n");
            for (String line : lines) {
                String t = line.trim();
                if (t.length() < 4 || t.length() > 80
                        || XinyuPeopleTodo.sensitive(t)) continue;
                boolean kind = t.contains("取件")
                        || t.contains("快递") || t.contains("开会")
                        || t.contains("会议") || t.contains("回电")
                        || t.contains("回复") || t.contains("缴费")
                        || t.contains("预约");
                long due = XinyuPeopleTodo.parseDue(t,
                        System.currentTimeMillis());
                if (!kind || due <= 0) continue;
                XinyuPeopleTodo.addTodo(this, t, due,
                        "心语素材提取", t, "", false);
            }
            // v1246: 本地识别到即挂面板——摘完立即
            // 广播，面板当场刷出暂定条目。
            MorningReceiver.notifyTodoChanged(this);
        } catch (Throwable ignored) {
        }
    }

    private void handleTodayLinePrep(
            android.content.Intent in) {
        android.content.Intent out =
                new android.content.Intent(
                        MorningReceiver.ACTION_TODAY_LINE);
        out.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
        // v800: 跟刷下线——prep 只剩心语本体（随机
        // 闹钟/今日卡首建），摘要只是生成素材、不再
        // 是驱动来源，fromSummary 恒 false（协议字段
        // 保留，SystemUI 侧日志对账用）。v738 的按素
        // 材分等随跟刷一并作废。
        out.putExtra("fromSummary", false);
        // v1178: 今日心语测试的 tag 透传——生成结
        // 果回送 SystemUI 时带回，静默出口/出声结
        // 果回设置页反馈行；生产路 in 无此 extra、
        // 恒不带、行为不变。
        String todayTestTag = in.getStringExtra(
                "testTag");
        if (todayTestTag != null) {
            out.putExtra("testTag", todayTestTag);
        }
        // v1260: 诊断测试开关——今日心语测试带解除拦
        // 截 extra 时透传到 SystemUI 侧，出声漏斗的
        // 临时静默门跟着放行；生产路无 testTag、不
        // 带、不变。
        if (todayTestTag != null
                && in.getBooleanExtra(
                        MorningReceiver.EXTRA_DIAG_BYPASS,
                        false)) {
            out.putExtra(
                    MorningReceiver.EXTRA_DIAG_BYPASS,
                    true);
        }
        try {
            // v1202: 安静时段 + 闲话题材静默真管闲话
            // 开口（测试 tag 除外，测试要真生成）。
            if (todayTestTag == null
                    && XinyuEnh.inQuietHours(this)) {
                out.putExtra("ok", false);
                sendBroadcast(out);
                FileLog.i("Xinyu skip trigger=idle"
                        + " why=quiet-hours");
                return;
            }
            if (todayTestTag == null
                    && XinyuEnh.isTopicSilent(this,
                            XinyuEnh.topicOf("idle"))) {
                out.putExtra("ok", false);
                sendBroadcast(out);
                FileLog.i("Xinyu skip trigger=idle"
                        + " why=topic-silent");
                return;
            }
            // v1248: 今日闲话 AI 开关关了不生成、不念。
            if (todayTestTag == null
                    && !XinyuCls.aiOn(this, XinyuCls.CHAT)) {
                out.putExtra("ok", false);
                sendBroadcast(out);
                FileLog.i("Xinyu skip trigger=idle"
                        + " why=aiCls-off");
                return;
            }
            android.content.SharedPreferences aiPrefs =
                    getSharedPreferences("flymebobo_ai",
                            android.content.Context
                                    .MODE_PRIVATE);
            String apiKey = multiKey("xinyu", AiKey.decrypt(
                    aiPrefs.getString("aiKey", "")));
            boolean useAicy = aiFreeFirst(
                    MultiApi.FN_XINYU);
            if (!useAicy && (apiKey == null
                    || apiKey.isEmpty())) {
                out.putExtra("ok", false);
                sendBroadcast(out);
                FileLog.i("Today line skip: no channel");
                return;
            }
            String name = morningPersonaName();
            String who = name.isEmpty()
                    ? "贴身助理" : "「" + name + "」";
            StringBuilder blob = new StringBuilder();
            // v1202: 生成时真素材留底（素材透明页
            // 展开的就是这几份原文）。
            final String matWeather =
                    in.getStringExtra("weather");
            final String matTrip =
                    in.getStringExtra("trip");
            final String matNotif =
                    in.getStringExtra("summary");
            // v1365: 提示词带具体时间（19:07 说成
            // 十点多、22:18 说成九点多：只给时段「晚
            // 上」不给几点，AI 自己编钟点）。生成时
            // 刻现算，时段 extra 不再用。
            appendTodayPart(blob, "现在时间",
                    XinyuTime.nowText());
            appendTodayPart(blob, "天气", matWeather);
            appendTodayPart(blob, "最近的行程", matTrip);
            appendTodayPart(blob, "待取件",
                    in.getStringExtra("pickup"));
            appendTodayPart(blob, "收纳概况",
                    in.getStringExtra("counts"));
            // v788: 心语素材放宽（wei 定）——联网搜三
            // 方向新鲜事（新闻/新歌/影视，Bing zh-CN，
            // AicyChat v0.2 同款 App 侧搜索），按类别
            // 标注、合并去重约 8 条封顶拼成一段；全
            // 空/失败静默跳过（fail-open），只跟心语
            // 生成同行拉，不新增唤醒。
            // v788: 联网搜索两个通道都启用（wei 05:23
            // 拍板：系统 AI 与自带 Key 都搜）。
            // v1202: 联网新鲜事改用户亲手开的开关
            // （默认关、数据默认不送）；关着不搜，
            // 只用本机素材。开着时两通道都搜不变。
            final boolean webOnNow =
                    XinyuEnh.webOn(this);
            final String matWeb = webOnNow
                    ? fetchTodayFreshNews() : null;
            if (!webOnNow) {
                FileLog.i("TodayLine news skip"
                        + " why=web-off");
            }
            appendTodayPart(blob, "最近的新鲜事",
                    matWeb);
            appendTodayPart(blob,
                    "手头通知的摘要（为主）", matNotif);
            // v909: 心语也读记忆本（wei 定）——带上记
            // 忆本全文，让心语能结合他的习惯、还没了
            // 结的事和记住的人说话。记忆本关着或本子
            // 是空的就不带（promptText 空串自动跳过，
            // appendTodayPart 同口径）；心语原有规矩
            // 不动（下面仍强制关快速思考）。
            String matMemory = "";
            try {
                android.content.SharedPreferences
                        lineFeats = getSharedPreferences(
                                "flymebobo_features",
                                android.content.Context
                                        .MODE_PRIVATE);
                if (lineFeats.getBoolean("aiMemory",
                        true)) {
                    // v1202: 暂定观察中的条目不拿来
                    // 主动开口（预览口径）。
                    // v1248: 按闲话小类取数（素材最宽：
                    // 常听/常玩/常用APP 都能聊），只认
                    // 已转正条目。
                    matMemory = XinyuEnh
                            .promptTextForXinyu(this,
                                    AiMemory.load(this),
                                    XinyuCls.CHAT);
                    appendTodayPart(blob, "你的记忆本",
                            matMemory);
                }
            } catch (Throwable ignored) {
            }
            // v788: 心语禁用快速思考（wei 定）——这一
            // 次调用强制 fast=false 走云端思考，不受
            // aiSummaryFast 影响（摘要/打标照旧各走
            // 各的开关）。
            aiFastOverride.set(Boolean.FALSE);
            FileLog.i("TodayLine fast forced off");
            // v1254: 同素材去重——① 常听推荐当天已
            // 推过，闲话当天不再推歌/播客（触发侧
            // 记「已推」账：sceneFiredDay_listen，
            // 落账见 handleScenePrep 生成成功后；
            // 只在 prompt 末尾追加一句指令，不动
            // KEY_TODAY 提示词）。
            String listenDedup = "";
            try {
                android.content.SharedPreferences places =
                        getSharedPreferences(
                                "flymebobo_places",
                                android.content.Context
                                        .MODE_PRIVATE);
                String todayDay =
                        new java.text.SimpleDateFormat(
                                "yyyy-MM-dd",
                                java.util.Locale.US)
                                .format(new java.util.Date());
                if (todayDay.equals(places.getString(
                        "sceneFiredDay_listen", ""))) {
                    listenDedup = "\n（今天常听推荐已经推过一首歌了，"
                            + "这次闲话不要再推荐歌或播客，聊点别的。）";
                } else if (todayDay.equals(places.getString(
                        "sceneFiredDay_drama", ""))
                        || StyleReco.pickedToday(
                                NotificationService.this)) {
                    // v1329: 追剧推过、或今天风格推荐
                    // 名额已占，闲话不再推歌/播客/剧。
                    listenDedup = "\n（今天已经按风格推过歌/剧了，"
                            + "这次闲话不要再推荐歌、播客或剧，"
                            + "聊点别的。）";
                }
            } catch (Throwable ignored) {
            }
            // v1143: 闲话生成归心语主词的「没由头
            // 模式」（主词里写死：不套分析框架——
            // 2026-12-04 定版不许被合并冲掉），原
            // 今日心语词降为闲话简报附在主词后。
            extractTodosFromMaterial(blob.toString());
            String[] relMat = new String[]{"", ""};
            try {
                android.content.SharedPreferences feats =
                        getSharedPreferences(
                                "flymebobo_features",
                                android.content.Context
                                        .MODE_PRIVATE);
                if (feats.getBoolean("aiMemory", true)) {
                    relMat = XinyuPeopleTodo
                            .relationMaterial(this,
                                    blob.toString(), false);
                }
            } catch (Throwable ignored) {
            }
            String prompt = blob.toString()
                    // v1365: 不许编时间的规矩放 prompt 里、
                    // 不放 blob——blob 还喂待办提取和关系
                    // 素材，指令句不该进那两处。
                    + XinyuTime.timeRule() + "\n" + relMat[0]
                    + "\n【心语主词】\n"
                    + withPersonaName(AiPrompts.get(this,
                            AiPrompts.KEY_XINYU,
                            AiPrompts.XINYU_DEFAULT))
                    + "\n【闲话简报】\n"
                    + withPersonaName(AiPrompts.get(this,
                            AiPrompts.KEY_TODAY,
                            AiPrompts.TODAY_DEFAULT))
                    + listenDedup
                    + XinyuEnh.feedbackPrompt(this);
            String r = rowAsk(MultiApi.FN_XINYU,
                    useAicy,
                    "你是" + who
                            + "，只输出正文。",
                    multiBase("xinyu", aiPrefs.getString("aiBase", "https://api.deepseek.com")),
                    apiKey,
                    multiModel("xinyu", aiPrefs.getString("aiModel", "deepseek-chat")), prompt);
            String t = cleanTodayLineReply(r);
            // v1365: 本地兜底校验——说错钟点重生成
            // 一次，再错不上（预览 Q1 口径：重生成
            // 一次，再错就不上）。
            int saidHour = XinyuTime.wrongHour(t);
            if (t != null && saidHour >= 0) {
                FileLog.i("Xinyu time-guard retry"
                        + " trigger=idle said=" + saidHour);
                r = rowAsk(MultiApi.FN_XINYU,
                        useAicy,
                        "你是" + who
                                + "，只输出正文。",
                        multiBase("xinyu", aiPrefs.getString("aiBase", "https://api.deepseek.com")),
                        apiKey,
                        multiModel("xinyu", aiPrefs.getString("aiModel", "deepseek-chat")), prompt);
                t = cleanTodayLineReply(r);
                saidHour = XinyuTime.wrongHour(t);
                if (t != null && saidHour >= 0) {
                    FileLog.i("Xinyu time-guard drop"
                            + " trigger=idle said=" + saidHour);
                    t = null;
                    r = null;
                }
            }
            if (t != null) {
                out.putExtra("ok", true);
                out.putExtra("text", t);
                // v914: 心语的实际生成通道——直走
                // aicyAsk 的成功即借道（free）；走
                // aiChatOnce 的读同线程 provenance。
                // v1151: aicyAsk 内部委托生成时账落
                // shared，心语标跟随记「共享」。
                String lineSrc = aiProvTl.get();
                        if (lineSrc == null) {
                            lineSrc = useAicy
                                    ? "free" : "paid";
                        }
                out.putExtra("src",
                        lineSrc == null ? "" : lineSrc);
                sendBroadcast(out);
                xinyuCountFire(getSharedPreferences(
                        "flymebobo_places",
                        android.content.Context
                                .MODE_PRIVATE));
                // v1286: 提到就上面板（闲话线；测试
                // tag 不上卡）。闲话没有场景信号，传
                // null——mention 里只凭文本动词认剧。
                if (todayTestTag == null) {
                    maybeOfferMentionCard(null, t, false, false);
                }
                // v1202: 历史 + 真素材落盘。
                try {
                    org.json.JSONObject mats =
                            XinyuEnh.materialsOf(
                                    matWeather, matTrip,
                                    matNotif, matWeb,
                                    matMemory, relMat[1]);
                    mats.put("_webOn", webOnNow);
                    XinyuEnh.recordHistory(this,
                            "idle", t,
                            lineSrc == null ? ""
                                    : lineSrc, mats);
                } catch (Throwable ignored) {
                }
                FileLog.i("Xinyu fired trigger=idle"
                        + " picked=idle-materials text=" + t);
                return;
            }
            if (r != null) {
                FileLog.i("Today line parse fallback");
            }
            out.putExtra("ok", false);
            sendBroadcast(out);
            FileLog.i("Today line ai empty/fail");
        } catch (Throwable t) {
            try {
                out.putExtra("ok", false);
                sendBroadcast(out);
            } catch (Throwable ignored) {
            }
            FileLog.i("Today line fail " + t);
        } finally {
            aiFastOverride.remove();
        }
    }

    /** v788: 心语的「最近的新鲜事」素材——Bing
     * （zh-CN）三方向各搜一次（今日新闻热点带当天
     * 日期 / 最近新歌 / 新上映电影·热播剧），每方向
     * 取前 3 条标题+摘要，按类别标注、按标题去重、
     * 总共 8 条封顶。任一方向失败/零结果只跳过该
     * 方向；全空回 null（调用方不拼这一段，心语照
     * 常用其他素材生成）。短超时 4s，只在心语生成
     * 时顺带拉。做法同 AicyChat v0.2 的 App 侧搜索
     * （借道模型没工具，检索增强在 App 侧做）。 */
    private String fetchTodayFreshNews() {
        String date = new java.text.SimpleDateFormat(
                "yyyy年M月d日", java.util.Locale.CHINA)
                .format(new java.util.Date());
        String[][] dirs = {
                {"新闻", date + " 今日新闻热点"},
                {"新歌", "最近新歌发布"},
                {"影视", "新上映电影 热播电视剧"},
        };
        StringBuilder sb = new StringBuilder();
        java.util.HashSet<String> seen =
                new java.util.HashSet<>();
        int total = 0;
        for (String[] d : dirs) {
            if (total >= 8) {
                break;
            }
            java.util.List<String[]> rs;
            try {
                rs = bingSearchTitles(this, d[1], 3);
            } catch (Throwable t) {
                continue;
            }
            for (String[] r : rs) {
                if (total >= 8) {
                    break;
                }
                if (!seen.add(r[0])) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append("\n");
                }
                sb.append("[").append(d[0]).append("] ")
                        .append(r[0]);
                if (!r[1].isEmpty()) {
                    String sn = r[1].length() > 70
                            ? r[1].substring(0, 70)
                            : r[1];
                    sb.append("｜").append(sn);
                }
                total++;
            }
        }
        if (total == 0) {
            FileLog.i("TodayLine news fail");
            return null;
        }
        FileLog.i("TodayLine news n=" + total);
        return sb.toString();
    }

    /** v790（实验，wei 定）：手动识别 AI 检测前
     * 的联网搜索参考——本地没认出、准备送 AI 时，
     * 拿原文（压平空白、过长截前约 60 字）去 Bing
     * （zh-CN，与心语同款 bingSearchTitles）搜一
     * 把，取前 3 条标题+摘要拼成「联网搜索参考」
     * 段。失败/无结果回空串静默跳过（fail-open），
     * 短超时（httpGetShortTimeout 连/读各 4s），
     * 只在本来就要送 AI 的线程里同行调用。 */
    private static String fetchPickSearchRef(
            android.content.Context ctx, String text) {
        try {
            String q = text.replaceAll("\\s+", " ")
                    .trim();
            if (q.length() > 60) {
                q = q.substring(0, 60);
            }
            if (q.isEmpty()) {
                FileLog.i("Pick ai search fail");
                return "";
            }
            java.util.List<String[]> rs =
                    bingSearchTitles(ctx, q, 3);
            if (rs == null || rs.isEmpty()) {
                FileLog.i("Pick ai search fail");
                return "";
            }
            StringBuilder sb = new StringBuilder();
            sb.append("\n联网搜索参考（拿原文去网上搜"
                    + "到的公开结果，仅供判断种类时参"
                    + "考，不要把搜索结果当作原文内"
                    + "容）：\n");
            for (int i = 0; i < rs.size(); i++) {
                String[] r = rs.get(i);
                sb.append(i + 1).append(". ")
                        .append(r[0]);
                if (r[1] != null && !r[1].isEmpty()) {
                    String sn = r[1].length() > 80
                            ? r[1].substring(0, 80)
                            : r[1];
                    sb.append("｜").append(sn);
                }
                sb.append("\n");
            }
            FileLog.i("Pick ai search n=" + rs.size());
            return sb.toString();
        } catch (Throwable t) {
            FileLog.i("Pick ai search fail");
            return "";
        }
    }

    private static final java.util.regex.Pattern
            NEWS_BING_BLOCK =
            java.util.regex.Pattern.compile(
                    "<li class=\"b_algo\".*?</li>",
                    java.util.regex.Pattern.DOTALL);
    private static final java.util.regex.Pattern
            NEWS_BING_LINK =
            java.util.regex.Pattern.compile(
                    "<a[^>]*href=\"([^\"]+)\"[^>]*>"
                            + "\\s*<h2[^>]*>(.*?)</h2>",
                    java.util.regex.Pattern.DOTALL);
    private static final java.util.regex.Pattern
            NEWS_BING_SNIPPET =
            java.util.regex.Pattern.compile(
                    "<p[^>]*>(.*?)</p>",
                    java.util.regex.Pattern.DOTALL);
    private static final java.util.regex.Pattern
            NEWS_NUM_ENTITY =
            java.util.regex.Pattern.compile(
                    "&#(\\d+);");

    /** v788: Bing 网页搜索（zh-CN）取前 max 条的标
     * 题+摘要，解析法同 AicyChat v0.2 WebSearch。
     * v1156: 数据走主设备时先委托主设备搜（同一
     * 份解析、成品回带），委托不成回落本机直搜；
     * 改 package-private 供 CfgShare 主设备侧
     * serve 直调（isServing 守卫防自委托）。 */
    static java.util.List<String[]>
            bingSearchTitles(android.content.Context ctx,
                    String query, int max)
                    throws Exception {
        if (ctx != null) {
            java.util.List<String[]> via = CfgShare
                    .searchViaPrimary(ctx, query, max);
            if (via != null) {
                return via;
            }
        }
        String url = "https://www.bing.com/search?q="
                + java.net.URLEncoder.encode(
                        query, "UTF-8")
                + "&setlang=zh-CN";
        String html = httpGetShortTimeout(url);
        java.util.List<String[]> out =
                new java.util.ArrayList<>();
        java.util.regex.Matcher blocks =
                NEWS_BING_BLOCK.matcher(html);
        while (blocks.find() && out.size() < max) {
            String block = blocks.group();
            java.util.regex.Matcher lm =
                    NEWS_BING_LINK.matcher(block);
            if (!lm.find()) {
                continue;
            }
            String title = cleanNewsText(lm.group(2));
            java.util.regex.Matcher sm =
                    NEWS_BING_SNIPPET.matcher(block);
            String snip = sm.find()
                    ? cleanNewsText(sm.group(1)) : "";
            if (!title.isEmpty()) {
                out.add(new String[]{title, snip});
            }
        }
        return out;
    }

    /** v788: 短超时（连/读各 4s）GET，最多读约
     * 300KB；非 2xx/3xx 抛异常，调用方 fail-open。 */
    private static String httpGetShortTimeout(
            String url) throws Exception {
        java.net.HttpURLConnection c =
                (java.net.HttpURLConnection)
                        new java.net.URL(url)
                                .openConnection();
        c.setRequestMethod("GET");
        c.setRequestProperty("User-Agent",
                "Mozilla/5.0 (Linux; Android 13) "
                        + "AppleWebKit/537.36 (KHTML, "
                        + "like Gecko) Chrome/120.0 "
                        + "Mobile Safari/537.36");
        c.setRequestProperty("Accept-Language",
                "zh-CN,zh;q=0.9");
        c.setConnectTimeout(4000);
        c.setReadTimeout(4000);
        c.setInstanceFollowRedirects(true);
        int code = c.getResponseCode();
        java.io.InputStream in = code >= 400
                ? c.getErrorStream() : c.getInputStream();
        if (in == null) {
            c.disconnect();
            throw new Exception("HTTP " + code);
        }
        java.io.BufferedReader br =
                new java.io.BufferedReader(
                        new java.io.InputStreamReader(
                                in, "UTF-8"));
        StringBuilder sb = new StringBuilder();
        char[] buf = new char[4096];
        int n;
        while ((n = br.read(buf)) > 0
                && sb.length() < 300000) {
            sb.append(buf, 0, n);
        }
        br.close();
        c.disconnect();
        if (code >= 400) {
            throw new Exception("HTTP " + code);
        }
        return sb.toString();
    }

    /** v788: 搜索结果 HTML 碎片清洗（同 AicyChat
     * WebSearch.cleanText/decodeEntities）。 */
    private static String cleanNewsText(String html) {
        if (html == null) {
            return "";
        }
        String s = html.replaceAll("<[^>]+>", " ");
        s = s.replace("&nbsp;", " ")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&amp;", "&");
        java.util.regex.Matcher m =
                NEWS_NUM_ENTITY.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            try {
                int cp = Integer.parseInt(m.group(1));
                m.appendReplacement(sb,
                        java.util.regex.Matcher
                                .quoteReplacement(
                                        String.valueOf(
                                                (char) cp)));
            } catch (Throwable t) {
                m.appendReplacement(sb, " ");
            }
        }
        m.appendTail(sb);
        return sb.toString()
                .replaceAll("\\s+", " ").trim();
    }

    /** v736: 今日一句回包防御性拆包——不信任模型格
     * 式：剥 markdown 围栏 → JSON 对象取 message/
     * summary/text 等字段 → 正则抽最像句子的中文
     * 段 → 终检（长度/含中文/无结构残渣）。全失败
     * 回 null，调用方回 ok=false、SystemUI 保留上
     * 一句，原文/JSON 绝不上卡。
     * v737: 泛化为 cleanLineReply（长度界可传），
     * 主动提醒同病同治；早报正文另走 cleanMorning
     * BodyReply（正文口径，不套单句抽取）。 */
    private static String cleanTodayLineReply(
            String r) {
        return cleanLineReply(r, 4, 100);
    }

    /** v737: 主动提醒同款单句拆包，长度界沿用它
     * 原有的 4–80。拆不开回 null，调用方不闪药丸
     * （保持它「没事不打扰」的原语义）。 */
    private static String cleanNudgeReply(
            String r) {
        return cleanLineReply(r, 4, 80);
    }

    private static String cleanLineReply(
            String r, int minLen, int maxLen) {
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
                            "[\u4e00-\u9fa5]"
                            + "[\u4e00-\u9fa5\uff0c\u3002"
                            + "\uff01\uff1f\u3001\uff1b"
                            + "\uff1a\u00b7\u00b0%~\\-"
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
                        || (t.startsWith("\u300c")
                                && t.endsWith("\u300d")))) {
            t = t.substring(1, t.length() - 1).trim();
        }
        // 5. 终检：长度、含中文、无结构残渣。
        if (t.length() < minLen
                || t.length() > maxLen) {
            return null;
        }
        if (t.indexOf('{') >= 0 || t.indexOf('}') >= 0
                || t.contains("```")) {
            return null;
        }
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= '\u4e00' && c <= '\u9fa5') {
                return t;
            }
        }
        return null;
    }

    /** v735: 今日一句上下文拼装——空段跳过。 */
    private static void appendTodayPart(
            StringBuilder blob, String label,
            String value) {
        if (value == null || value.trim().isEmpty()) {
            return;
        }
        blob.append(label).append("：")
                .append(value.trim()).append("\n");
    }

    /** v1099: 恶劣天气预警每小时判断——Morning-
     * Receiver 的 tick 托过来，SevereWx.runTick
     * 全权处理（门/定位/拉数/粗筛/记账在它那边）；
     * 这里只按当前通道备好 Asker（借道 aicyAsk /
     * 自带 Key aiChatOnce，与早报 prep 同口径）：
     * 两样都没有时 Asker 恒回 null，runTick 走到
     * 候选也只记 ask skip。干活组口径：关快速
     * （aiFastOverride=FALSE，与早报/回顾同规）。 */
    private void handleSeverePrep() {
        try {
            android.content.SharedPreferences aiPrefs =
                    getSharedPreferences("flymebobo_ai",
                            android.content.Context
                                    .MODE_PRIVATE);
            final String apiKey = multiKey("xinyu", AiKey.decrypt(
                    aiPrefs.getString("aiKey", "")));
            final boolean useAicy = aiFreeFirst(
                    MultiApi.FN_XINYU);
            final String apiBase = multiBase("xinyu",
                    aiPrefs.getString("aiBase",
                            "https://api.deepseek.com"));
            final String apiModel = multiModel(
                    "xinyu", aiPrefs.getString(
                            "aiModel", "deepseek-chat"));
            aiFastOverride.set(Boolean.FALSE);
            try {
                SevereWx.runTick(this, new SevereWx.Asker() {
                    @Override
                    public String ask(String prompt) {
                        return rowAsk(
                                MultiApi.FN_XINYU,
                                useAicy,
                                "你是天气预警判断助手，"
                                        + "只输出一句提醒或"
                                        + "「无」，不要解释。",
                                apiBase, apiKey,
                                apiModel, prompt);
                    }
                });
            } finally {
                aiFastOverride.remove();
            }
            // v1143: 判定完顺手查 urgent（台风级新
            // 预警的开口侧提级；查询侧未动）。
            severeUrgentCheck(apiKey, useAicy, aiPrefs);
        } catch (Throwable t) {
            FileLog.i("SevereWx prep fail " + t);
        }
    }

    /** v1230 wei 定：早报生成借道超时或被
     * 拦时，尝试通道组 API（心语行自带 Key）再
     * 生成一次，不只等借道；API 也失败才回 null
     * 走规则版。 */
    private String morningAsk(boolean useAicy,
            String apiBase, String apiKey,
            String apiModel, String who,
            String prompt) {
        return morningAsk(useAicy, apiBase, apiKey,
                apiModel, who, prompt,
                "，只输出正文。");
    }

    private String morningAsk(boolean useAicy,
            String apiBase, String apiKey,
            String apiModel, String who,
            String prompt, String sysTail) {
        // v1234: 心语行选免费借道先行回落付费、
        // 选付费直走付费（rowAsk 统一口径）。
        return rowAsk(MultiApi.FN_XINYU, useAicy,
                "你是" + who + sysTail, apiBase,
                apiKey, apiModel, prompt);
    }

    /** v1315: 待办 AI 确认专用——与 morningAsk 同
     *  形，只换通道：走分析行（无专属行），提示词
     *  与行为不动。 */
    private String morningAskAnalysis(boolean useAicy,
            String apiBase, String apiKey,
            String apiModel, String who,
            String prompt, String sysTail) {
        return rowAsk(MultiApi.FN_ANALYSIS, useAicy,
                "你是" + who + sysTail, apiBase,
                apiKey, apiModel, prompt);
    }

    /** v1315: 待办 AI 确认（分析通道，单独一问）。
     * 提示词与原先合在记忆更新那一问里的待办段一
     * 字相同（KEY_TODO＋暂定候选＋逐条裁决＋待办
     * 铁规矩），只换通道：走分析行选的卡与模型。
     * 确认了留着，不是就撤下来；分析通道不可用
     * 时静默跳过（暂定条目留着，下次再裁）。 */
    private void confirmTodosViaAnalysis(String blob,
            String yday, String who, boolean useAicyA,
            String apiBaseA, String apiKeyA,
            String apiModelA) {
        if (blob == null || blob.isEmpty()) return;
        if (!useAicyA && (apiKeyA == null
                || apiKeyA.isEmpty())) {
            FileLog.i("Morning todo analysis skip"
                    + " why=no-channel");
            return;
        }
        try {
            aiFastOverride.set(Boolean.FALSE);
            String tp = "昨天（" + (yday == null ? "" : yday)
                    + "）的通知流水（应用｜标题｜正文）：\n"
                    + blob
                    + "\n请输出 JSON：{\"todos\":[{\"text\":\"\","
                    + "\"due\":\"\",\"person\":\"\",\"source\":\"\","
                    + "\"sourceText\":\"\",\"confidence\":"
                    + "\"high/low\"}],\"notTodos\":[\"不是待办"
                    + "的候选标题原文\"]}。规矩："
                    + AiPrompts.get(this, AiPrompts.KEY_TODO,
                            AiPrompts.TODO_DEFAULT)
                    + "本地暂定的待办候选："
                    + tentativeList(this)
                    + "。请逐条裁决：确实是待办的放进 "
                    + "todos，不是待办的（广告、促销、群聊"
                    + "闲话、纯状态通知）放进 notTodos，拿"
                    + "不准的两个都不放。铁规矩：验证码、"
                    + "校验码、取件码、取餐码、票号、座位、"
                    + "检票口、身份证、银行卡、密码不进待办"
                    + "原文；待办只摘有时间又有动作的事，"
                    + "广告、促销、群聊闲话不摘，拿不准 "
                    + "confidence 填 low；due 写原文里的时"
                    + "间说法，没有就空字符串，不许编时间。"
                    + "只输出 JSON。";
            String tr = morningAskAnalysis(useAicyA,
                    apiBaseA, apiKeyA, apiModelA, who, tp,
                    "，只输出 JSON。");
            if (tr == null) {
                FileLog.i("Morning todo analysis miss");
                return;
            }
            try {
                int l = tr.indexOf('{');
                int rr = tr.lastIndexOf('}');
                if (l >= 0 && rr > l) {
                    org.json.JSONObject tro =
                            new org.json.JSONObject(
                                    tr.substring(l, rr + 1));
                    mergeTodos(tro.optJSONArray("todos"),
                            yday, true);
                    applyNotTodos(
                            tro.optJSONArray("notTodos"));
                    FileLog.i("Morning todo confirmed"
                            + " via analysis");
                }
            } catch (Throwable ignored) {
            }
        } catch (Throwable t) {
            FileLog.i("Morning todo analysis fail " + t);
        }
    }

    // ------------------------------------------------
    // v1315: 自学习 AI 判定 + 商家标题 AI 判定 +
    // 习惯全量送检（分析通道）。
    // ------------------------------------------------

    private volatile boolean mJudgeRunning = false;

    /** v1315: 自学习 AI 判定执行——候选队批量送
     * 分析通道（每批 ≤10 候选、最多 3 轮），AI 判定
     * 后落账。AI 总开关关着不跑（候选留队）；通道
     * 不可用也不跑（留队下次再判）。运行中 guard
     * 防重入；NS init 与店名候选到达时触发。 */
    private void runSelfLearnJudge() {
        if (!FeatureFlags.aiEnabled) {
            FileLog.i("SelfLearn judge skip ai-off");
            return;
        }
        if (!SelfSupplement.isOn(this)) return;
        if (mJudgeRunning) return;
        mJudgeRunning = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    android.content.SharedPreferences
                            aiPrefs = getSharedPreferences(
                                    "flymebobo_ai",
                                    android.content.Context
                                            .MODE_PRIVATE);
                    final String apiKey = AiKey.decrypt(
                            aiPrefs.getString("aiKey", ""));
                    final String apiBase = aiPrefs
                            .getString("aiBase",
                                    "https://api.deepseek.com");
                    final String apiModel = aiPrefs
                            .getString("aiModel",
                                    "deepseek-chat");
                    for (int round = 0; round < 3; round++) {
                        java.util.List<org.json.JSONObject>
                                batch = SelfSupplement
                                        .peekPending(
                                                NotificationService.this,
                                                10);
                        if (batch.isEmpty()) break;
                        String prompt = buildJudgePrompt(
                                batch);
                        if (prompt.isEmpty()) break;
                        String out = aiChatOnce(
                                MultiApi.FN_ANALYSIS,
                                multiBase("analysis",
                                        apiBase),
                                multiKey("analysis",
                                        apiKey),
                                multiModel("analysis",
                                        apiModel),
                                prompt);
                        if (out == null) {
                            FileLog.i("SelfLearn judge miss"
                                    + " no-reply");
                            break;
                        }
                        org.json.JSONArray decisions =
                                parseDecisions(out);
                        if (decisions == null) {
                            FileLog.i("SelfLearn judge bad"
                                    + " json");
                            break;
                        }
                        SelfSupplement.applyJudgeResult(
                                NotificationService.this,
                                decisions);
                        FileLog.i("SelfLearn judge round="
                                + round + " n="
                                + batch.size());
                    }
                } catch (Throwable t) {
                    FileLog.i("SelfLearn judge fail " + t);
                } finally {
                    mJudgeRunning = false;
                    // 队空了就顺带看一眼全量送检
                    // （只跑一次，里面有落旗 guard）。
                    try {
                        runHabitsAudit1315();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }).start();
    }

    /** v1315: 判定提示词组装（候选 JSON 数组 +
     * KEY_SELFLEARN_JUDGE 默认词）。 */
    private String buildJudgePrompt(
            java.util.List<org.json.JSONObject> batch) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append(AiPrompts.get(this,
                    AiPrompts.KEY_SELFLEARN_JUDGE,
                    AiPrompts.SELFLEARN_JUDGE_DEFAULT));
            sb.append("\n候选如下（JSON 数组，每条有 "
                    + "text 原文、source 来源、kind 类别"
                    + "（habit=一般习惯，shop=店名候选）、"
                    + "count 出现次数）：\n");
            org.json.JSONArray arr =
                    new org.json.JSONArray();
            for (org.json.JSONObject o : batch) {
                org.json.JSONObject c =
                        new org.json.JSONObject();
                c.put("text", o.optString("text", ""));
                c.put("source",
                        o.optString("source", ""));
                c.put("kind",
                        o.optString("kind", "habit"));
                c.put("count", o.optInt("count", 1));
                arr.put(c);
            }
            sb.append(arr.toString());
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    // 账本核验（分析通道）。
    // ------------------------------------------------

    private volatile boolean mLedgerVerifyRunning = false;

    /** v1364: 账本核验执行——核验队里的候选逐批
     * （每批 ≤5 条、最多 3 轮）送分析通道校验：商
     * 家、金额、付款平台、分类逐项核，AI 判重合
     * （金额、商家、付款时间三项全部一样才叫重
     * 合）。AI 总开关关着不跑（队里等着，下次触
     * 发再跑）；AI 没回/回包解析失败，整批进待确
     * 认（不直接记、也不丢）；运行中 guard 防重
     * 入；NS init 与扫描完有新条目时触发。 */
    private void runLedgerVerify() {
        if (!FeatureFlags.aiEnabled) {
            FileLog.i("LedgerNotify verify skip ai-off");
            return;
        }
        if (mLedgerVerifyRunning) return;
        mLedgerVerifyRunning = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    android.content.SharedPreferences
                            aiPrefs = getSharedPreferences(
                                    "flymebobo_ai",
                                    android.content.Context
                                            .MODE_PRIVATE);
                    final String apiKey = AiKey.decrypt(
                            aiPrefs.getString("aiKey", ""));
                    final String apiBase = aiPrefs
                            .getString("aiBase",
                                    "https://api.deepseek.com");
                    final String apiModel = aiPrefs
                            .getString("aiModel",
                                    "deepseek-chat");
                    for (int round = 0; round < 3; round++) {
                        java.util.List<org.json.JSONObject>
                                batch = LedgerVerify.peekQueue(
                                        NotificationService.this,
                                        5);
                        if (batch.isEmpty()) break;
                        // 每条附可能重合的已有账目
                        // （同金额、近 30 天、最多 5 条，
                        // 不附整本账）供 AI 判重合。
                        java.util.List<java.util.List<
                                MoneyLedger.Entry>> cands =
                                new java.util.ArrayList<>();
                        for (org.json.JSONObject o : batch) {
                            boolean exp = o.optInt("kind",
                                    LedgerNotify.KIND_EXPENSE)
                                    == LedgerNotify
                                            .KIND_EXPENSE;
                            cands.add(MoneyLedger
                                    .findSameAmount(
                                            NotificationService
                                                    .this,
                                            o.optDouble(
                                                    "amount",
                                                    0),
                                            exp, 5));
                        }
                        String prompt =
                                buildLedgerVerifyPrompt(
                                        batch, cands);
                        if (prompt.isEmpty()) break;
                        String out = aiChatOnce(
                                MultiApi.FN_ANALYSIS,
                                multiBase("analysis",
                                        apiBase),
                                multiKey("analysis",
                                        apiKey),
                                multiModel("analysis",
                                        apiModel),
                                prompt);
                        if (out == null) {
                            FileLog.i("LedgerNotify verify no-reply n="
                                    + batch.size());
                            for (org.json.JSONObject o
                                    : batch) {
                                LedgerVerify.toPending(
                                        NotificationService
                                                .this, o,
                                        "ai-no-reply");
                                LedgerVerify.removeFromQueue(
                                        NotificationService
                                                .this,
                                        o.optString("id", ""));
                            }
                            break;
                        }
                        org.json.JSONArray decisions =
                                parseLedgerDecisions(out);
                        if (decisions == null) {
                            FileLog.i("LedgerNotify verify bad json");
                            for (org.json.JSONObject o
                                    : batch) {
                                LedgerVerify.toPending(
                                        NotificationService
                                                .this, o,
                                        "ai-bad-json");
                                LedgerVerify.removeFromQueue(
                                        NotificationService
                                                .this,
                                        o.optString("id", ""));
                            }
                            break;
                        }
                        applyLedgerVerdicts(batch, cands,
                                decisions);
                        FileLog.i("LedgerNotify verify round="
                                + round + " n="
                                + batch.size());
                    }
                } catch (Throwable t) {
                    FileLog.i("LedgerNotify verify fail "
                            + t);
                } finally {
                    mLedgerVerifyRunning = false;
                }
            }
        }).start();
    }

    /** v1364: 核验提示词组装（候选 JSON 数组 + 每
     * 条的可能重合已有账目 + KEY_LEDGER_VERIFY
     * 默认词）。 */
    private String buildLedgerVerifyPrompt(
            java.util.List<org.json.JSONObject> batch,
            java.util.List<java.util.List<
                    MoneyLedger.Entry>> cands) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append(AiPrompts.get(this,
                    AiPrompts.KEY_LEDGER_VERIFY,
                    AiPrompts.LEDGER_VERIFY_DEFAULT));
            sb.append("\n候选如下（JSON 数组，每条有 "
                    + "原文 title/text、本地识别结果与可"
                    + "能重合的已有账目 dupCands）：\n");
            org.json.JSONArray arr =
                    new org.json.JSONArray();
            for (int idx = 0; idx < batch.size(); idx++) {
                org.json.JSONObject o = batch.get(idx);
                org.json.JSONObject c =
                        new org.json.JSONObject();
                c.put("i", idx);
                c.put("pkg", o.optString("pkg", ""));
                c.put("label", o.optString("label", ""));
                c.put("title", o.optString("title", ""));
                c.put("text", o.optString("text", ""));
                c.put("amount", o.optDouble("amount", 0));
                c.put("shop", o.optString("shop", ""));
                c.put("shopBad", o.optString("shopBad", ""));
                c.put("shopPlaceholder",
                        o.optBoolean("shopPlaceholder",
                                false));
                c.put("pay", o.optString("pay", ""));
                c.put("payTimeMs",
                        o.optLong("payTimeMs", -1));
                c.put("payTimeMissing",
                        o.optBoolean("payTimeMissing",
                                true));
                c.put("kind", o.optInt("kind",
                        LedgerNotify.KIND_EXPENSE));
                c.put("refund", o.optBoolean("refund",
                        false));
                c.put("category",
                        o.optString("category", "其他"));
                c.put("src", o.optString("src", ""));
                org.json.JSONArray dc =
                        new org.json.JSONArray();
                java.util.List<MoneyLedger.Entry> cl =
                        cands.get(idx);
                for (int j = 0; j < cl.size(); j++) {
                    MoneyLedger.Entry e = cl.get(j);
                    org.json.JSONObject d =
                            new org.json.JSONObject();
                    d.put("j", j);
                    d.put("shop", e.shop);
                    d.put("shopPlaceholder",
                            e.shopPlaceholder);
                    d.put("amount", e.amount);
                    d.put("channel", e.channel);
                    d.put("ts", e.ts);
                    d.put("date", e.date);
                    d.put("src", e.src);
                    dc.put(d);
                }
                c.put("dupCands", dc);
                arr.put(c);
            }
            sb.append(arr.toString());
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** v1364: 核验回包取 JSON 数组（裸数组，容忍
     * 前后杂字）。 */
    private org.json.JSONArray parseLedgerDecisions(
            String out) {
        try {
            if (out == null) return null;
            int l = out.indexOf('[');
            int r = out.lastIndexOf(']');
            if (l < 0 || r <= l) return null;
            return new org.json.JSONArray(
                    out.substring(l, r + 1));
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1364: 核验裁决落账——每条裁决四种去向：
     * 直接记 / 纠正后记 / 待你确认 / 不记（见预
     * 览）。重合时留信息最全的那条：新条目更全
     * 且旧条目不全（店名是垃圾或付款平台未知）
     * 才替换旧条目，否则丢新条目；退款只另记一
     * 笔收入、原支出不动。 */
    private void applyLedgerVerdicts(
            java.util.List<org.json.JSONObject> batch,
            java.util.List<java.util.List<
                    MoneyLedger.Entry>> cands,
            org.json.JSONArray decisions) {
        try {
            for (int d = 0; d < decisions.length(); d++) {
                org.json.JSONObject v =
                        decisions.optJSONObject(d);
                if (v == null) continue;
                int i = v.optInt("i", -1);
                if (i < 0 || i >= batch.size()) continue;
                org.json.JSONObject o = batch.get(i);
                String id = o.optString("id", "");
                double localAmt =
                        o.optDouble("amount", 0);
                String localShop =
                        o.optString("shop", "");
                String localPay = o.optString("pay", "");
                String localCat =
                        o.optString("category", "其他");
                int localKind = o.optInt("kind",
                        LedgerNotify.KIND_EXPENSE);
                boolean localRefund =
                        o.optBoolean("refund", false);
                long payTimeMs =
                        o.optLong("payTimeMs", -1);
                long recTs = payTimeMs > 0
                        ? payTimeMs
                        : o.optLong("notifyTs", 0);
                String reason = v.optString("reason", "");
                java.util.List<MoneyLedger.Entry> cl =
                        cands.get(i);
                // 1) 不是交易：丢。
                if (!v.optBoolean("trade", true)) {
                    FileLog.i("LedgerNotify local="
                            + LedgerNotify.statusName(
                                    o.optInt("status", 0))
                            + " ai=not-trade drop="
                            + reason + " amt=" + localAmt
                            + " shop=" + localShop
                            + " pkg=" + o.optString("pkg",
                                    ""));
                    LedgerVerify.removeFromQueue(this, id);
                    continue;
                }
                // 2) AI 判重合：留信息最全的那条。
                // v1366: 占位店名不算“全”——真店名那
                // 条优先（预览待定第 6 条）；两条都是占
                // 位时留先记的那条（信息一样全）。
                if (v.optBoolean("dup", false)) {
                    int dupWith = v.optInt("dupWith", -1);
                    MoneyLedger.Entry old = null;
                    if (dupWith >= 0
                            && dupWith < cl.size()) {
                        old = cl.get(dupWith);
                    }
                    String aiShop =
                            v.optString("shop", "");
                    String aiPay = v.optString("pay", "");
                    boolean newPlaceholder =
                            LedgerNotify.isPlaceholderShop(
                                    aiShop,
                                    o.optString("pkg", ""),
                                    o.optString("label", ""),
                                    o.optString("text", ""),
                                    LedgerNotify.smsPackage);
                    boolean newFull =
                            !newPlaceholder
                                    && LedgerNotify.isValidShop(
                                            aiShop)
                                    && aiPay != null
                                    && !aiPay.isEmpty();
                    boolean oldFull = old != null
                            && !old.shopPlaceholder
                            && LedgerNotify.isValidShop(
                                    old.shop)
                            && old.channel != null
                            && !old.channel.isEmpty()
                            && !"其他".equals(old.channel);
                    if (old != null && newFull && !oldFull) {
                        // 新条目更全：删旧的不全条目、
                        // 再记新的这条。
                        boolean exp = localKind
                                == LedgerNotify.KIND_EXPENSE;
                        MoneyLedger.removeEntry(this, exp,
                                old.ts, old.amount,
                                old.shop);
                        recordLedgerVerified(o, v, recTs);
                        FileLog.i("LedgerNotify dedup=ai-hit"
                                + " amt=" + localAmt
                                + " shop=" + aiShop
                                + " payTime=same keep=new"
                                + " drop=old-"
                                + old.src);
                    } else {
                        FileLog.i("LedgerNotify dedup=ai-hit"
                                + " amt=" + localAmt
                                + " shop=" + localShop
                                + " payTime=same keep="
                                + (old == null ? "existing"
                                        : "existing-"
                                                + old.src)
                                + " drop=" + o.optString(
                                        "src", ""));
                    }
                    LedgerVerify.removeFromQueue(this, id);
                    continue;
                }
                // 3) 没判重合、但有同金额候选：时间
                // 不一样才没重合，留痕（预览示例 4）。
                if (!cl.isEmpty()) {
                    FileLog.i("LedgerNotify dedup=ai-miss"
                            + " reason=time-diff amt="
                            + localAmt + " shop="
                            + localShop);
                }
                // 4) v1366: 没店名不进待确认——AI 确认
                // 是交易、店名空着时按发通知的平台名
                // 填，付款方式没写也按发通知的平台记；
                // 只在 AI 明确 hold、或退款挂不上原支
                // 出时才待确认（预览例 6、例 8）。
                String aiShop = v.optString("shop", "");
                String aiPay = v.optString("pay", "");
                String effShop = LedgerNotify.effectiveShop(
                        aiShop, localShop,
                        o.optString("pkg", ""),
                        o.optString("label", ""),
                        o.optString("text", ""),
                        LedgerNotify.smsPackage);
                String effPay = (aiPay != null
                        && !aiPay.isEmpty()) ? aiPay
                        : localPay;
                if (effPay == null || effPay.isEmpty()) {
                    effPay = LedgerNotify.PAY_OTHER;
                }
                if (v.optBoolean("hold", false)) {
                    String holdReason = reason.isEmpty()
                            ? "ai-hold" : reason;
                    LedgerVerify.toPending(this, o,
                            holdReason);
                    FileLog.i("LedgerNotify verify hold"
                            + " reason=" + holdReason
                            + " amt=" + localAmt
                            + " shop=" + localShop);
                    LedgerVerify.removeFromQueue(this, id);
                    continue;
                }
                // 退款必须挂回原支出：店名是占位或空
                // 着挂不上，先待确认（预览例 8）。
                if (localRefund
                        && (effShop == null
                                || effShop.isEmpty()
                                || LedgerNotify.isPlaceholderShop(
                                        effShop,
                                        o.optString("pkg",
                                                ""),
                                        o.optString("label",
                                                ""),
                                        o.optString("text",
                                                ""),
                                        LedgerNotify.smsPackage))) {
                    LedgerVerify.toPending(this, o,
                            "refund-shop-unknown");
                    FileLog.i("LedgerNotify verify hold"
                            + " reason=refund-shop-unknown"
                            + " amt=" + localAmt
                            + " shop=" + localShop);
                    LedgerVerify.removeFromQueue(this, id);
                    continue;
                }
                // 5) 直接记 / 纠正后记。
                recordLedgerVerified(o, v, recTs);
                String aiCat = v.optString("category", "");
                if (aiCat == null || aiCat.isEmpty()) {
                    aiCat = localCat;
                }
                // v1366: 日志里写实际记账的店名/平台；
                // 占位店名后标“(平台名兜底)”（预览例 2
                // 的日志写法）。
                String logShop = effShop
                        + (LedgerNotify.isPlaceholderShop(
                                effShop,
                                o.optString("pkg", ""),
                                o.optString("label", ""),
                                o.optString("text", ""),
                                LedgerNotify.smsPackage)
                                ? "(平台名兜底)" : "");
                FileLog.i("LedgerNotify local="
                        + LedgerNotify.statusName(
                                o.optInt("status", 0))
                        + " ai=ok shop=" + logShop
                        + " amt=" + v.optDouble("amount",
                                localAmt)
                        + " pay=" + effPay
                        + " cat=" + aiCat);
                LedgerVerify.removeFromQueue(this, id);
            }
        } catch (Throwable t) {
            FileLog.i("LedgerNotify verify apply fail "
                    + t);
        }
    }

    /** v1364: 按 AI 裁决记一笔账（支出/收入；退款
     * 记收入、purpose「退款」，原支出不动、只在
     * src 里挂一句原支出出处）。金额/商家/平台/
     * 分类以 AI 为准，AI 没给的用本地识别值兜底；
     * 分类只认六类之一，否则用本地分类。 */
    private void recordLedgerVerified(
            org.json.JSONObject o,
            org.json.JSONObject v, long recTs) {
        try {
            double amt = v.optDouble("amount",
                    o.optDouble("amount", 0));
            if (amt <= 0) amt = o.optDouble("amount", 0);
            // v1366: 没店名写平台名——AI 没给、本地
            // 也没有时，按发通知的平台名填，不留空。
            String shop = LedgerNotify.effectiveShop(
                    v.optString("shop", ""),
                    o.optString("shop", ""),
                    o.optString("pkg", ""),
                    o.optString("label", ""),
                    o.optString("text", ""),
                    LedgerNotify.smsPackage);
            boolean shopPlaceholder =
                    LedgerNotify.isPlaceholderShop(shop,
                            o.optString("pkg", ""),
                            o.optString("label", ""),
                            o.optString("text", ""),
                            LedgerNotify.smsPackage);
            String pay = v.optString("pay",
                    o.optString("pay", ""));
            if (pay == null || pay.isEmpty()) {
                pay = o.optString("pay", "");
            }
            // v1366: 付款方式还没写就按发通知的平台
            // 记（other 兜底），不拦账。
            if (pay == null || pay.isEmpty()) {
                pay = LedgerNotify.PAY_OTHER;
            }
            String channel = LedgerNotify.payDisplay(pay);
            String src = o.optString("src", "");
            int kind = v.optInt("kind",
                    o.optInt("kind",
                            LedgerNotify.KIND_EXPENSE));
            boolean refund = v.optBoolean("refund",
                    o.optBoolean("refund", false));
            String amtText = "¥" + amt;
            if (kind == LedgerNotify.KIND_EXPENSE) {
                String cat = v.optString("category",
                        o.optString("category", "其他"));
                if (!LedgerNotify.isLedgerCategory(cat)) {
                    cat = o.optString("category", "其他");
                }
                if (!LedgerNotify.isLedgerCategory(cat)) {
                    cat = "其他";
                }
                MoneyLedger.recordExpenseVerified(this,
                        amt, amtText, shop, recTs, src,
                        channel, cat, shopPlaceholder);
            } else {
                String type = refund ? "退款"
                        : MemorySub.deriveIncomeType(
                                o.optString("text", ""));
                String recSrc = src;
                if (refund) {
                    // 退款挂回原支出：找同金额同店
                    // 的原支出，src 里挂一句出处。
                    java.util.List<MoneyLedger.Entry>
                            olds = MoneyLedger
                            .findSameAmount(this, amt,
                                    true, 5);
                    for (MoneyLedger.Entry e : olds) {
                        if (shop.equals(e.shop)) {
                            recSrc = src + "·原支出："
                                    + e.shop + " "
                                    + e.date;
                            break;
                        }
                    }
                }
                MoneyLedger.recordIncomeVerified(this,
                        amt, amtText, shop, recTs, recSrc,
                        channel, type, shopPlaceholder);
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1315: 回包取 decisions 数组（{"decisions":
     * [...]}，容忍前后杂字）。 */
    private org.json.JSONArray parseDecisions(
            String out) {
        try {
            if (out == null) return null;
            int l = out.indexOf('{');
            int r = out.lastIndexOf('}');
            if (l < 0 || r <= l) return null;
            org.json.JSONObject j =
                    new org.json.JSONObject(
                            out.substring(l, r + 1));
            return j.optJSONArray("decisions");
        } catch (Throwable t) {
            return null;
        }
    }

    // 歌剧风格 AI 补标（分析通道）。
    // ------------------------------------------------

    private volatile boolean mStyleAiTagRunning = false;

    /** v1330: 歌剧风格 AI 补标问询接收（归纳发现未
     * 补条目时托来）——只触发一轮批量补标，执行在
     * runStyleAiTag 里。 */
    private void handleStyleAiTagAsk(Intent intent) {
        try {
            FileLog.i("StyleAiTag ask kind="
                    + intent.getStringExtra("kind"));
        } catch (Throwable ignored) {
        }
        runStyleAiTag();
    }

    /** v1330: 歌剧风格 AI 补标执行——信号词认不出、
     * 缓存里也没有的歌/剧，批量送分析通道补标（每
     * 批 ≤10 条、最多 3 轮；歌、剧各一批，先歌后
     * 剧）。AI 总开关关着不跑；通道不可用也不跑
     * （下次归纳时再问）。认不准的记空（30 天内
     * 不再问）；结果进 StyleReco 补标缓存，下次归
     * 纳直接用。运行中 guard 防重入；NS init 与归
     * 纳发现未补条目时触发。 */
    private void runStyleAiTag() {
        if (!FeatureFlags.aiEnabled) {
            FileLog.i("StyleAiTag skip ai-off");
            return;
        }
        if (mStyleAiTagRunning) return;
        mStyleAiTagRunning = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    android.content.SharedPreferences
                            aiPrefs = getSharedPreferences(
                                    "flymebobo_ai",
                                    android.content.Context
                                            .MODE_PRIVATE);
                    final String apiKey = AiKey.decrypt(
                            aiPrefs.getString("aiKey", ""));
                    final String apiBase = aiPrefs
                            .getString("aiBase",
                                    "https://api.deepseek.com");
                    final String apiModel = aiPrefs
                            .getString("aiModel",
                                    "deepseek-chat");
                    for (int round = 0;
                            round < StyleReco.AITAG_ROUNDS;
                            round++) {
                        boolean did = false;
                        did |= runStyleAiTagKind(
                                StyleReco.KIND_SONG,
                                apiBase, apiKey, apiModel);
                        did |= runStyleAiTagKind(
                                StyleReco.KIND_DRAMA,
                                apiBase, apiKey, apiModel);
                        if (!did) break;
                    }
                } catch (Throwable t) {
                    FileLog.i("StyleAiTag fail " + t);
                } finally {
                    mStyleAiTagRunning = false;
                }
            }
        }).start();
    }

    /** v1330: 一类（歌/剧）补一批（≤10 条）：取信
     * 号词认不出、缓存里没有的条目，送分析通道，
     * 解析回包写进补标缓存。没有可问的、回包解析
     * 不出东西的返回 false（本轮不再追问）。 */
    private boolean runStyleAiTagKind(String kind,
            String apiBase, String apiKey,
            String apiModel) {
        try {
            java.util.List<StyleReco.Evidence> items =
                    StyleReco.KIND_DRAMA.equals(kind)
                            ? StyleReco.dramaEvidence(this)
                            : StyleReco.songEvidence(this);
            java.util.Map<String, StyleReco.AiTag> cache =
                    StyleReco.loadAiTags(this);
            java.util.List<String[]> todo =
                    StyleReco.untaggedForAi(kind, items,
                            cache);
            if (todo.isEmpty()) return false;
            java.util.List<String[]> batch = todo.subList(0,
                    Math.min(StyleReco.AITAG_BATCH,
                            todo.size()));
            String prompt = buildStyleAiTagPrompt(kind,
                    batch);
            if (prompt.isEmpty()) return false;
            String out = aiChatOnce(
                    MultiApi.FN_ANALYSIS,
                    multiBase("analysis", apiBase),
                    multiKey("analysis", apiKey),
                    multiModel("analysis", apiModel),
                    prompt);
            if (out == null) {
                FileLog.i("StyleAiTag miss kind=" + kind
                        + " no-reply");
                return false;
            }
            java.util.Map<String, String> tags =
                    StyleReco.parseAiTags(kind, out);
            if (tags.isEmpty()) {
                FileLog.i("StyleAiTag bad kind=" + kind
                        + " no-tags");
                return false;
            }
            int tagged = 0;
            int unsure = 0;
            long now = System.currentTimeMillis();
            for (java.util.Map.Entry<String, String> e
                    : tags.entrySet()) {
                StyleReco.AiTag t = new StyleReco.AiTag();
                t.style = e.getValue() == null
                        ? "" : e.getValue();
                t.ts = now;
                cache.put(e.getKey(), t);
                if (t.style.isEmpty()) unsure++;
                else tagged++;
            }
            // 回包里没提到的条目不写缓存（下次再问）。
            StyleReco.saveAiTags(this, cache);
            FileLog.i("StyleAiTag kind=" + kind
                    + " asked=" + batch.size()
                    + " tagged=" + tagged
                    + " unsure=" + unsure);
            return true;
        } catch (Throwable t) {
            FileLog.i("StyleAiTag kind fail " + kind
                    + " " + t);
            return false;
        }
    }

    /** v1330: AI 补标提示词组装（KEY_STYLE_AITAG
     * 默认词＋本批条目 JSON：每条有 key 键、title
     * 标题、artist 歌手（剧为空））。 */
    private String buildStyleAiTagPrompt(String kind,
            java.util.List<String[]> batch) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append(AiPrompts.get(this,
                    AiPrompts.KEY_STYLE_AITAG,
                    AiPrompts.STYLE_AITAG_DEFAULT));
            sb.append("\n条目如下（JSON 数组）：\n");
            org.json.JSONArray arr =
                    new org.json.JSONArray();
            for (String[] b : batch) {
                org.json.JSONObject o =
                        new org.json.JSONObject();
                o.put("key", b[0]);
                o.put("title", b[1]);
                o.put("artist", b.length > 2 ? b[2] : "");
                arr.put(o);
            }
            sb.append(arr.toString());
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** v1337: 歌/视频直放问询入口（ACTION_MEDIA_ID_ASK：
     * MorningReceiver「换一首/换一部」托来；NS 内推荐
     * 卡建成后直接调 requestMediaPlayId，不走广播）。
     * v1340：诊断随机测试改走 ACTION_MEDIA_RECO_ASK
     * （handleMediaRecoAsk），不再托这条。 */
    private void handleMediaIdAsk(Intent intent) {
        try {
            String kind = intent.getStringExtra("kind");
            String title = intent.getStringExtra("title");
            String artist =
                    intent.getStringExtra("artist");
            String pkg = intent.getStringExtra("pkg");
            String testTag =
                    intent.getStringExtra("testTag");
            requestMediaPlayId(kind, title, artist, pkg,
                    testTag);
        } catch (Throwable t) {
            FileLog.i("MediaPlay ask fail " + t);
        }
    }

    /** v1337: 歌/视频直放管线触发（推荐时调，后台跑；
     * 点「放」之前没跑完就走现有回落，不等它）。只从
     * 推荐歌/剧的卡上触发——卡上的 pkg 本就是模块已
     * 有的推荐目标解析（音乐 App 走 musicController/
     * lastMusicPkg，视频 App 走 RecoCard.videoAppPkg），
     * 别的 App 永远走不到这里（wei 10:45：不另写 App
     * 名单）。testTag 非空是诊断测试：跑完真的发链接
     * 播一次，结果回 testfb。 */
    private void requestMediaPlayId(final String kind,
            final String title, final String artist,
            final String pkg, final String testTag) {
        if (kind == null || (!MediaPlay.KIND_SONG.equals(
                kind) && !MediaPlay.KIND_VIDEO.equals(
                kind))) {
            return;
        }
        if (title == null || title.trim().isEmpty()
                || pkg == null || pkg.isEmpty()) {
            reportMediaPlayTest(testTag, false,
                    "没测成：没拿到标题或平台");
            return;
        }
        if (!FeatureFlags.aiEnabled) {
            FileLog.i("MediaPlay skip ai-off kind=" + kind
                    + " title=" + title);
            reportMediaPlayTest(testTag, false,
                    "没测成：AI 总开关关着");
            return;
        }
        final Context appCtx = getApplicationContext();
        final String t = title.trim();
        final String a = artist == null ? ""
                : artist.trim();
        new Thread(new Runnable() {
            @Override
            public void run() {
                runMediaPlayPipeline(appCtx, kind, t, a,
                        pkg, testTag);
            }
        }, "mediaplay-1337").start();
    }

    /** v1359: 歌/视频推荐卡后台补备选（心语直接上的听
     * 歌卡以前没有备选：2026-12-23 真机，春が灯り卡
     * 15 下换一首全走补批）。卡先上队、话照常说；备
     * 选在后台跑（AI 按卡的风格推一批 → 本地挑＋AI
     * 核验，v1356 同路），核验通过的写回队里这张卡。
     * 主推核验不过时换成第一首核验过的备选（见
     * runMediaPlaySpares）。只带风格的歌/视频推荐卡
     * 走这里；mention 卡没风格不走；诊断测试卡备选
     * 由管线给，不走。 */
    private void requestMediaPlaySpares(final String kind,
            final String pkg, final String style,
            final String cardId, final String cardTitle) {
        if (kind == null || (!MediaPlay.KIND_SONG.equals(kind)
                && !MediaPlay.KIND_VIDEO.equals(kind))) {
            return;
        }
        if (cardId == null || cardId.isEmpty()
                || cardTitle == null
                || cardTitle.trim().isEmpty()
                || pkg == null || pkg.isEmpty()
                || style == null || style.isEmpty()) {
            return;
        }
        if (!FeatureFlags.aiEnabled) {
            FileLog.i("MediaPlay spares skip ai-off kind="
                    + kind + " title=" + cardTitle);
            return;
        }
        final Context appCtx = getApplicationContext();
        final String t = cardTitle.trim();
        new Thread(new Runnable() {
            @Override
            public void run() {
                runMediaPlaySpares(appCtx, kind, pkg, style,
                        cardId, t);
            }
        }, "mediaplay-spares-1359").start();
    }

    /** v1337: 直放管线本体（后台线程）。三步：① 模板
     * ——存好的直放模板直接用；没有就从声明里挑得准
     * 的直接用；拿不准就把声明列表拿去问 AI 分类，存
     * 下搜索＋直放两种；② ID——缓存里有直接用，没有
     * 就去网页搜候选、本地挑＋AI 核验（v1356，取代
     * v1355 的双认；v1344：老卡「放」也不再直接问 AI
     * 要 ID，AI 给不出真 ID；与诊断推荐管线同一路）；
     * ③ 合成——模板＋ID 拼直放链接，解析通过才记进
     * App 链接账（面板侧 resolveOpen 即走 direct 档），
     * 不通过/拿不到一律不存、回落到现在的搜索/续队列。 */
    /** v1349: 从网页候选里拿 ID（原两条管线共用
     * 的挑歌段，抽出来——v1349 在 failWhy 分支里先
     * 试扣链接，挑歌段改由 else 分支调；行为与日志
     * 不变）。v1356: 不再让 AI 挑，改走本地挑＋AI
     * 核验（见 pickMediaIdFromCandidates）。report=true
     * 时拿不到报 testTag；report=false（扣链接那路
     * 调）只记日志、不报，免得调用方回落搜索卡时报
     * 两遍。拿不到回 PickRes（mid 空、failKind 写明
     * 哪步掉的，调用方直接 return）。 */
    /** v1356: 挑歌结果——mid 为空时 failKind 说明
     * 哪一步掉的："nomatch"（搜到候选、本地没挑
     * 上）、"verify"（本地挑上了、AI 核验没通过）。
     * 搜索本身失败不走这里（调用方先看 lr.failWhy）。 */
    private static final class PickRes {
        MediaPlay.MediaId mid;
        String failKind = "";
    }

    /** v1356: 从候选里拿 ID（诊断推荐管线、老卡
     * 「放」、DDG 扣链接三路共用；v1355 的双认已
     * 撤——wei 2026-12-22 01:42 定「本地挑选然后交
     * 给 ai 核验」「不做双证」）。步骤：① 本地从候
     * 选里挑（pickMediaIdLocally，共用校验：歌要标
     * 题＋歌手都对得上，剧只认标题）；挑不上直接回
     * 空、不问 AI。② 挑上的 ID 交 AI 核验一次（分
     * 析通道，只答 ok 是/否；不挑、不改 ID）。③ 核
     * 验通过回本地合成链接；不过（明确说 no、空回
     * 复、解析不出、超时）回空、调用方换下一条推
     * 荐。v1355 真机：AI 挑歌 20 次里 19 次回 {}，
     * 双认一次都没通过（agree=yes 0 次），所以核
     * 验只问一个 ID、对不对，不再让 AI 从一串候选
     * 里挑。 */
    private PickRes pickMediaIdFromCandidates(
            String kind, String title, String singer,
            WebIdLookup.LookupResult lr, String wantIdKind,
            String apiKey, String apiBase, String apiModel,
            String logHead, String testTag, boolean report) {
        PickRes pr = new PickRes();
        boolean song = MediaPlay.KIND_SONG.equals(kind);
        // ① 本地先挑（通用路：只认候选列表，音乐七
        // 家、视频五家同一套）；挑不出就没法核验，
        // 不再问 AI（省一次调用），直接回空。
        MediaPlay.MediaId local =
                WebIdLookup.pickMediaIdLocally(lr.cands,
                        title, singer);
        if (local == null) {
            pr.failKind = "nomatch";
            FileLog.i("MediaPlay verify local=miss "
                    + "ai=skip " + logHead);
            if (report) {
                reportMediaPlayTest(testTag, false,
                        "没测成：平台搜到的候选里没有这首"
                        + (song ? "歌" : "部剧") + "的 ID");
            }
            return pr;
        }
        // ② AI 核验：只问这一个 ID 对不对。
        String verifyPrompt = WebIdLookup
                .buildVerifyPrompt(
                        AiPrompts.get(this,
                                AiPrompts.KEY_MEDIA_VERIFY,
                                AiPrompts.MEDIA_VERIFY_DEFAULT),
                        kind, title, singer,
                        findVerifyCandidate(lr.cands,
                                local));
        String reply = aiChatOnce(
                MultiApi.FN_ANALYSIS,
                multiBase("analysis", apiBase),
                multiKey("analysis", apiKey),
                multiModel("analysis", apiModel),
                verifyPrompt);
        Boolean ok = WebIdLookup.parseMediaVerify(reply);
        String aiVerdict = ok == null
                ? (reply == null || reply.trim().isEmpty()
                        ? "empty" : "unparseable")
                : (ok ? "yes" : "no");
        FileLog.i("MediaPlay verify local=" + local.id
                + " ai=" + aiVerdict + " " + logHead);
        if (ok == null || !ok) {
            pr.failKind = "verify";
            if (report) {
                reportMediaPlayTest(testTag, false,
                        "没测成：AI 没核验通过这首"
                        + (song ? "歌" : "部剧") + "的 ID");
            }
            return pr;
        }
        pr.mid = local;
        return pr;
    }

    /** v1356: 核验要的候选原文——本地挑出的 ID 在
     * 候选里对应的那条（标题/歌手/ID 都原样给 AI
     * 看）。找不到就按挑出的 ID 自己拼一条（只剩
     * ID 可信，标题/歌手回填推荐值）。 */
    private static WebIdLookup.Candidate
            findVerifyCandidate(
                    java.util.List<WebIdLookup.Candidate> cands,
                    MediaPlay.MediaId local) {
        if (cands != null) {
            for (WebIdLookup.Candidate c : cands) {
                if (c != null && local.id.equals(c.id)) {
                    return c;
                }
            }
        }
        WebIdLookup.Candidate c =
                new WebIdLookup.Candidate("", "",
                        local.id, local.idKind);
        c.id2 = local.id2;
        c.idKind2 = local.idKind2;
        c.id3 = local.id3;
        c.idKind3 = local.idKind3;
        return c;
    }

    /** v1349: 扣链接查 ID（wei 02:28 定）——API/
     * 网页搜不到时再走这条，顺序：① 他打开过的
     * 链接（链接账里按剧名找封面地址，从地址里
     * 抠 ID）；② DDG 搜封面地址（只腾讯视频，
     * curl 已验）→ 候选照旧走本地挑＋AI 核验（v1356，
     * 见 pickMediaIdFromCandidates）；③ AI 回包
     * 里带了封面地址（parseMediaPick 里认，见
     * WebIdLookup）。任一拿到都算 id=link；拿不
     * 到回 null（调用方回落到搜索卡，不编 ID）。
     * 只在后台线程调。 */
    private MediaPlay.MediaId tryMediaPlayLinkRoute(
            Context ctx, String kind, String title,
            String singer, String pkg, String logHead,
            String apiKey, String apiBase,
            String apiModel, String wantIdKind) {
        // ① 打开过的链接。
        try {
            org.json.JSONObject link = RecoCard.findLink(
                    ctx, kind, title, pkg);
            if (link != null) {
                String url = link.optString("url", "");
                MediaPlay.MediaId m =
                        MediaPlay.extractIdFromUrl(url);
                if (m != null) {
                    FileLog.i("MediaPlay id=link "
                            + logHead + " route=remembered"
                            + " id=" + m.id + " idKind="
                            + m.idKind + " url=" + url);
                    return m;
                }
            }
        } catch (Throwable ignored) {
        }
        // ② DDG（只腾讯视频）。
        if (MediaPlay.KIND_VIDEO.equals(kind)
                && WebIdLookup.PKG_QQLIVE.equals(pkg)) {
            try {
                WebIdLookup.LookupResult lr =
                        WebIdLookup.searchLink(title, pkg,
                                kind);
                FileLog.i("MediaPlay id=link " + logHead
                        + " route=ddg http=" + lr.httpCode
                        + " cands=" + lr.cands.size()
                        + (lr.failWhy.isEmpty() ? ""
                                : " why=" + lr.failWhy));
                if (!lr.failWhy.isEmpty()
                        || lr.cands.isEmpty()) {
                    return null;
                }
                PickRes pr =
                        pickMediaIdFromCandidates(kind,
                                title, singer, lr, wantIdKind,
                                apiKey, apiBase, apiModel,
                                logHead, "", false);
                if (pr.mid == null) return null;
                MediaPlay.MediaId m = pr.mid;
                FileLog.i("MediaPlay id=link " + logHead
                        + " route=ddg id=" + m.id
                        + " idKind=" + m.idKind);
                return m;
            } catch (Throwable t) {
                FileLog.i("MediaPlay link-miss ddg fail "
                        + logHead + " " + t);
                return null;
            }
        }
        FileLog.i("MediaPlay id=link-miss " + logHead
                + " route=none");
        return null;
    }

    /** v1349: 扣链接也失败时，搜索卡上那句原因——
     * unsupported 沿用 v1348 的「暂不支持网页查
     * ID」，no-match 是「平台没搜到这首歌/部剧的
     * ID」，别的搜索失败写「平台搜索失败」。 */
    private static String linkFailNote(String failWhy,
            boolean song) {
        if ("unsupported".equals(failWhy)) {
            return "暂不支持网页查 ID";
        }
        if ("no-match".equals(failWhy)
                || (failWhy != null
                        && failWhy.startsWith("no-match"))) {
            return "平台没搜到这首" + (song ? "歌" : "部剧")
                    + "的 ID";
        }
        return "平台搜索失败";
    }

    private void runMediaPlayPipeline(Context ctx,
            String kind, String title, String artist,
            String pkg, String testTag) {
        String logHead = "kind=" + kind + " title=" + title
                + " pkg=" + pkg;
        // v1347: 毒 ID 缓存一次性清账（升版第一次跑；
        // 之后是 no-op，见 MediaPlay.purgeMediaIdsOnce）。
        MediaPlay.purgeMediaIdsOnce(ctx);
        try {
            // ① 模板（v1340：抽成 resolveMediaPlayTemplate，
            // 诊断随机推荐那路也用它；行为与日志不变）。
            TplRes tr = resolveMediaPlayTemplate(ctx, kind,
                    pkg, testTag, logHead);
            if (tr == null) return;
            // ② ID（v1344：老卡「放」也走网页查 ID，不再
            // 直接问 AI 要 ID——AI 给不出真 ID（v1342 真机
            // 实锤：编 songmid；凡人修仙传那次回 {}）。先
            // 查缓存（v1347 起只存播放证实过的 ID，播对
            // 了才写），没有再去网
            // 页搜候选、本地挑＋AI 核验（v1356）；查不到/
            // 核验不过就回落（不发、不编），绝不回落到 AI
            // 给 ID。
            // 与诊断推荐管线（runMediaPlayRecoPipeline
            // step ④）同一路，日志同形。）
            MediaPlay.MediaId mid = MediaPlay.getCachedId(
                    ctx, kind, title, pkg);
            String id;
            String midKind;
            String idSrc;
            if (mid != null) {
                id = mid.id;
                midKind = mid.idKind;
                idSrc = "缓存的";
                FileLog.i("MediaPlay id=cached " + logHead
                        + " idKind=" + midKind);
            } else {
                android.content.SharedPreferences aiPrefs =
                        getSharedPreferences("flymebobo_ai",
                                android.content.Context
                                        .MODE_PRIVATE);
                String apiKey = AiKey.decrypt(aiPrefs
                        .getString("aiKey", ""));
                String apiBase = aiPrefs.getString("aiBase",
                        "https://api.deepseek.com");
                String apiModel = aiPrefs.getString("aiModel",
                        "deepseek-chat");
                WebIdLookup.LookupResult lr =
                        WebIdLookup.search(title, artist,
                                pkg, kind);
                FileLog.i("MediaPlay id=web " + logHead
                        + " route=" + lr.route
                        + " http=" + lr.httpCode
                        + " attempts=" + lr.attempts
                        + " cands=" + lr.cands.size()
                        + (lr.failWhy.isEmpty() ? ""
                                : " why=" + lr.failWhy));
                if (!lr.failWhy.isEmpty()) {
                    // v1349: 网页搜不到先扣链接（wei 02:28
                    // 定）——他打开过的封面地址、DDG 搜到
                    // 的封面地址里抠 ID；抠到就用，抠不到
                    // 再按老路报「没测成」。
                    mid = tryMediaPlayLinkRoute(ctx, kind,
                            title, artist, pkg, logHead,
                            apiKey, apiBase, apiModel,
                            tr.wantIdKind);
                    if (mid == null) {
                        FileLog.i("MediaPlay id=miss "
                                + logHead);
                        if ("unsupported".equals(lr.failWhy)) {
                            reportMediaPlayTest(testTag, false,
                                    "没测成：这个平台暂不支持"
                                    + "网页查 ID");
                        } else if ("no-match"
                                .equals(lr.failWhy)
                                || lr.failWhy.startsWith(
                                        "no-match")) {
                            reportMediaPlayTest(testTag, false,
                                    "没测成：平台没搜到这首"
                                    + (MediaPlay.KIND_SONG.equals(
                                            kind) ? "歌" : "部剧")
                                    + "的 ID");
                        } else {
                            reportMediaPlayTest(testTag, false,
                                    "没测成：平台搜索失败（"
                                    + lr.failWhy + "）");
                        }
                        // v1349: 链接也扣不到——记一笔待办
                        // （他打开封面页时对上号，下次查
                        // 就从链接里扣）。
                        MediaPlay.noteLinkNeed(ctx, kind,
                                pkg, title);
                        return;
                    }
                    id = mid.id;
                    midKind = mid.idKind;
                    idSrc = "链接里扣的";
                    FileLog.i("MediaPlay id=link " + logHead
                            + " id=" + id + " idKind=" + midKind);
                } else {
                    // v1349: 挑歌段抽到 pickMediaIdFromCandidates
                    // （行为与日志不变；挑不出已报 testTag，
                    // 调用方直接 return）。
                    PickRes pr = pickMediaIdFromCandidates(
                            kind, title, artist, lr,
                            tr.wantIdKind, apiKey, apiBase,
                            apiModel, logHead, testTag, true);
                    if (pr.mid == null) return;
                    mid = pr.mid;
                    id = mid.id;
                    midKind = mid.idKind;
                    idSrc = "平台查到的";
                    // v1347: 挑出 ID 先不缓存（wei 2026-12-19
                    // 23:53 定：播过的歌 ID 正确的才缓存本地；
                    // v1342 那条毒 ID 就是挑完就存、播错了也
                    // 留在账里）。缓存等点卡发链接、会话报出
                    // 同一首时才写（armPlayConfirm＋
                    // checkPlayConfirm）。
                    FileLog.i("MediaPlay id=pick " + logHead
                            + " id=" + id + " idKind=" + midKind
                            + " src=" + lr.route);
                }
            }
            // ③ 合成＋验＋存（v1340：抽成
            // finishMediaPlayPipeline；诊断随机推荐那
            // 路 v1344 起走 finishMediaPlayRecoCard
            // （上面板，不直发），不再共用这一步）。
            finishMediaPlayPipeline(ctx, kind, title, pkg,
                    testTag, tr, mid, id, midKind, "抽到",
                    idSrc);
        } catch (Throwable t) {
            FileLog.i("MediaPlay fail " + logHead + " " + t);
            reportMediaPlayTest(testTag, false,
                    "没测成：异常 " + t);
        }
    }

    /** v1359: 补备选本体（后台线程，见
     * requestMediaPlaySpares）。AI 按卡的风格推一批
     * （主推＋备选，v1350 同口径；不到 5 个重问一次
     * 补足，v1352 同口径，仍不够按实际有的上，不编；
     * 纠错重问不做——备选一批没认上，卡就留着没备
     * 选，换一首照旧走补批），再走本地挑＋AI 核验
     * （v1356 同路，collectVerifiedRecos），核验通
     * 过的写回队里这张卡。主推已有直放链接时只写备
     * 选；主推还没链接时自己验一次主推——核验过了
     * 写链接＋备选，核验不过换成第一首核验过的备选
     * （卡 id 不变，面板上还是同一张卡）。单标题那
     * 路与备选线程可能同时验主推（多一次网页搜＋AI
     * 核验，两边写同一条链接，无害；备选线程只在写
     * 回时链接仍空才验主推，通常单标题那路 2–3 秒
     * 先跑完）。 */
    private void runMediaPlaySpares(Context ctx,
            String kind, String pkg, String style,
            String cardId, String cardTitle) {
        String logHead = "kind=" + kind + " title="
                + cardTitle + " pkg=" + pkg;
        MediaPlay.purgeMediaIdsOnce(ctx);
        try {
            TplRes tr = resolveMediaPlayTemplate(ctx, kind,
                    pkg, "", logHead);
            if (tr == null) return;
            boolean song = MediaPlay.KIND_SONG.equals(kind);
            MediaPlay.RecoCtx rc = MediaPlay.recoContext(
                    ctx, song);
            // v1350: 风格以卡那格为准（同风格才叫备选）。
            rc.topStyle = style;
            rc.concluded = true;
            java.util.List<String> exclude =
                    refillExclude(ctx, kind, null);
            if (!exclude.contains(cardTitle)) {
                exclude.add(cardTitle);
            }
            android.content.SharedPreferences aiPrefs =
                    getSharedPreferences("flymebobo_ai",
                            android.content.Context
                                    .MODE_PRIVATE);
            String apiKey = AiKey.decrypt(aiPrefs
                    .getString("aiKey", ""));
            String apiBase = aiPrefs.getString("aiBase",
                    "https://api.deepseek.com");
            String apiModel = aiPrefs.getString("aiModel",
                    "deepseek-chat");
            String prompt = MediaPlay.buildRecoPrompt(
                    AiPrompts.get(this,
                            AiPrompts.KEY_MEDIA_RECOMMEND,
                            AiPrompts.MEDIA_RECOMMEND_DEFAULT),
                    kind, rc, MediaPlay.idPlatformName(pkg),
                    pkg, tr.wantIdKind, exclude);
            String out = aiChatOnce(
                    MultiApi.FN_ANALYSIS,
                    multiBase("analysis", apiBase),
                    multiKey("analysis", apiKey),
                    multiModel("analysis", apiModel),
                    prompt);
            if (out == null) {
                FileLog.i("MediaPlay spares miss no-reply "
                        + logHead);
                return;
            }
            MediaPlay.Reco reco =
                    MediaPlay.parseMediaReco(out);
            if (reco == null) {
                FileLog.i("MediaPlay spares bad " + logHead
                        + " reply=" + out);
                return;
            }
            FileLog.i("MediaPlay spares reco " + logHead
                    + " title=" + reco.title
                    + " spares=" + reco.spares.size());
            // v1352 批次下限：主推＋备选不到 5 个重问
            // 一次补足（与管线同口径；仍不够按实际有
            // 的上，不编）。纠错重问不做——备选一批
            // 没认上，卡就留着没备选，换一首照旧走补批。
            if (MediaPlay.batchShort(reco)) {
                int have = MediaPlay.batchCount(reco);
                java.util.List<String> exFill =
                        refillExclude(ctx, kind, null);
                if (!exFill.contains(cardTitle)) {
                    exFill.add(cardTitle);
                }
                if (reco.title != null
                        && !reco.title.trim().isEmpty()
                        && !exFill.contains(reco.title.trim())) {
                    exFill.add(reco.title.trim());
                }
                for (MediaPlay.Reco sp : reco.spares) {
                    if (sp != null && sp.title != null
                            && !sp.title.trim().isEmpty()
                            && !exFill.contains(
                                    sp.title.trim())) {
                        exFill.add(sp.title.trim());
                    }
                }
                String promptFill = MediaPlay.buildRecoPrompt(
                        AiPrompts.get(this,
                                AiPrompts.KEY_MEDIA_RECOMMEND,
                                AiPrompts.MEDIA_RECOMMEND_DEFAULT),
                        kind, rc, MediaPlay.idPlatformName(pkg),
                        pkg, tr.wantIdKind, exFill)
                        + "\n"
                        + MediaPlay.batchFillLine(song, have);
                String outFill = aiChatOnce(
                        MultiApi.FN_ANALYSIS,
                        multiBase("analysis", apiBase),
                        multiKey("analysis", apiKey),
                        multiModel("analysis", apiModel),
                        promptFill);
                MediaPlay.Reco extra = outFill == null ? null
                        : MediaPlay.parseMediaReco(outFill);
                if (extra != null) {
                    int added = MediaPlay.mergeBatch(reco,
                            extra);
                    FileLog.i("MediaPlay spares batch-fill "
                            + logHead + " have=" + have
                            + " added=" + added
                            + " total="
                            + MediaPlay.batchCount(reco));
                } else {
                    FileLog.i("MediaPlay spares batch-short "
                            + logHead + " have=" + have
                            + " reply=" + (outFill == null
                                    ? "null" : outFill));
                }
            }
            for (MediaPlay.Reco sp : reco.spares) {
                if (sp != null) {
                    MediaPlay.noteRecoTitle(ctx, kind,
                            sp.title);
                }
            }
            MediaPlay.noteRecoTitle(ctx, kind, reco.title);
            VerifiedBatch vb = collectVerifiedRecos(ctx,
                    kind, pkg, reco, tr, style, null, "",
                    apiKey, apiBase, apiModel, logHead);
            if (vb.recos.isEmpty()) {
                FileLog.i("MediaPlay spares none " + logHead
                        + " lastFailKind=" + vb.lastFailKind);
                return;
            }
            // 卡自己的标题不算备选；最多 5 首/5 部。
            java.util.List<MediaPlay.Reco> spares =
                    MediaPlay.filterSparesForCard(vb.recos,
                            kind, cardTitle, 5);
            String batchMedia = reco.media;
            RecoCard.Card card =
                    RecoCard.findById(ctx, cardId);
            if (card == null) {
                FileLog.i("MediaPlay spares skip gone id="
                        + cardId + " " + logHead);
                return;
            }
            if (card.directUri != null
                    && !card.directUri.isEmpty()) {
                // 主推已有直放链接（单标题那路已跑完）：
                // 只写备选。
                RecoCard.setSparesById(ctx, cardId,
                        MediaPlay.encodeSpares(spares,
                                batchMedia));
                FileLog.i("MediaPlay spares attach "
                        + logHead + " count=" + spares.size());
                return;
            }
            // 主推还没链接：单标题那路没跑完或核验没
            // 过——这里自己验一次主推（与单标题那路
            // 同一次查询，重复一次调用换一次确定性）。
            MediaPlay.Reco mainReco =
                    new MediaPlay.Reco(cardTitle, null);
            RecoIdRes mainRes = lookupRecoId(ctx, kind, pkg,
                    mainReco, tr, style, null, "", apiKey,
                    apiBase, apiModel, logHead, false);
            if (!mainRes.pickFail) {
                String uri = composeAndSaveMediaPlay(ctx,
                        kind, cardTitle, pkg, "", tr,
                        mainRes.mid, mainRes.id,
                        mainRes.midKind);
                if (uri != null) {
                    RecoCard.setSparesById(ctx, cardId,
                            MediaPlay.encodeSpares(spares,
                                    batchMedia));
                    FileLog.i("MediaPlay spares attach "
                            + logHead + " main=verified"
                            + " count=" + spares.size());
                } else {
                    FileLog.i("MediaPlay spares attach fail "
                            + logHead + " compose=null");
                }
                return;
            }
            // 主推核验不过（春が灯り 07:35:20 那次就
            // 是 ai=no）：换成第一首核验过的备选，不
            // 留在核验不过的主推上；剩下的备选跟过去。
            if (spares.isEmpty()) {
                FileLog.i("MediaPlay spares swap none "
                        + logHead + " mainFailKind="
                        + mainRes.failKind);
                return;
            }
            MediaPlay.Reco first = spares.get(0);
            RecoIdRes firstRes = null;
            for (int i = 0; i < vb.recos.size(); i++) {
                if (MediaPlay.sameRecoText(kind,
                        vb.recos.get(i).title, kind,
                        first.title)) {
                    firstRes = vb.idrs.get(i);
                    break;
                }
            }
            if (firstRes == null || firstRes.mid == null) {
                FileLog.i("MediaPlay spares swap miss "
                        + logHead + " title=" + first.title);
                return;
            }
            String uri = composeAndSaveMediaPlay(ctx, kind,
                    first.title, pkg, "", tr, firstRes.mid,
                    firstRes.id, firstRes.midKind);
            if (uri == null) {
                FileLog.i("MediaPlay spares swap fail "
                        + logHead + " compose=null");
                return;
            }
            java.util.List<MediaPlay.Reco> rest =
                    new java.util.ArrayList<>();
            for (int i = 1; i < spares.size(); i++) {
                rest.add(spares.get(i));
            }
            String swapText = song
                    ? "换一首「" + style + "」风格的：《"
                            + first.title + "》，还没听过，"
                            + "要不要放来听听？"
                    : "换一部「" + style + "」类型的：《"
                            + first.title + "》，要不要打开"
                            + "看看？";
            RecoCard.swapMainById(ctx, cardId, first.title,
                    swapText, uri, firstRes.id,
                    firstRes.midKind,
                    MediaPlay.encodeSpares(rest, batchMedia));
            FileLog.i("MediaPlay spares swap " + logHead
                    + " new=" + first.title
                    + " rest=" + rest.size());
        } catch (Throwable t) {
            FileLog.i("MediaPlay spares fail " + logHead
                    + " " + t);
        }
    }

    /** v1340: 直放模板解析结果（step ① 的产物，供
     * runMediaPlayPipeline 与 runMediaPlayRecoPipeline
     * 共用）。 */
    private static final class TplRes {
        String template = "";
        String idKind = "";
        String tplSrc = "";
        String wantIdKind = "";
    }

    /** v1340: 直放模板解析（原 runMediaPlayPipeline 的
     * step ①，原样抽出来）：已知模板最先，其次存好
     * 的，再从声明里挑得准的，拿不准才问 AI 分类。
     * 失败时已报 testTag，调用方直接 return。 */
    private TplRes resolveMediaPlayTemplate(Context ctx,
            String kind, String pkg, String testTag,
            String logHead) {
        // ① 模板。v1338：已知模板（反编译已验）最先——
        // 有就直接用，不再走 AI 分类；其次存好的；再从
        // 声明里挑得准的；拿不准才问 AI 分类（没拆过
        // 的新平台）。
        MediaPlay.KnownTpl known =
                MediaPlay.knownTemplate(pkg);
        TplRes tr = new TplRes();
        if (known != null) {
            tr.template = known.template;
            tr.idKind = known.idKind;
            tr.tplSrc = "known";
            tr.wantIdKind = known.id2Kind == null
                    || known.id2Kind.isEmpty()
                    ? known.idKind
                    : known.id2Kind + "+" + known.idKind;
            RootAppDb.savePlayTemplate(ctx, pkg,
                    known.template, known.idKind,
                    "known");
            FileLog.i("MediaPlay tpl=known " + logHead
                    + " tpl=" + tr.template);
        } else {
            String[] tpl = RootAppDb.playTemplate(ctx, pkg);
            tr.template = tpl == null ? null : tpl[0];
            tr.idKind = tpl == null ? "" : tpl[1];
            tr.tplSrc = tpl == null ? "" : tpl[2];
            tr.wantIdKind = tr.idKind;
        }
        if (tr.template != null && known == null) {
            FileLog.i("MediaPlay tpl=cached src="
                    + tr.tplSrc + " " + logHead
                    + " tpl=" + tr.template);
        } else if (known == null) {
            java.util.List<MediaPlay.Declared> declared =
                    RootAppDb.declaredLinks(ctx, pkg);
            if (declared == null
                    || declared.isEmpty()) {
                FileLog.i("MediaPlay tpl=none "
                        + logHead + " no-declared");
                reportMediaPlayTest(testTag, false,
                        "没测成：这个 App 没声明深链");
                return null;
            }
            String direct =
                    MediaPlay.pickDirectPlayTemplate(
                            declared);
            if (direct != null) {
                RootAppDb.savePlayTemplate(ctx, pkg,
                        direct, "", "direct");
                tr.template = direct;
                tr.tplSrc = "direct";
                FileLog.i("MediaPlay tpl=direct "
                        + logHead + " tpl=" + direct);
            } else {
                MediaPlay.Classify c =
                        classifyDeeplinks(ctx, pkg,
                                declared);
                if (c == null
                        || c.playTpl == null
                        || c.playTpl.isEmpty()) {
                    FileLog.i("MediaPlay tpl=none "
                            + logHead
                            + " ai-no-play");
                    reportMediaPlayTest(testTag, false,
                            "没测成：声明里认不出播放"
                            + "链接（AI 也没认出来）");
                    return null;
                }
                tr.template = c.playTpl;
                tr.idKind = c.playIdKind == null ? ""
                        : c.playIdKind;
                tr.wantIdKind = tr.idKind;
                tr.tplSrc = "ai";
            }
        }
        return tr;
    }

    /** v1340: 合成＋验＋存（原 runMediaPlayPipeline 的
     * step ③，原样抽出来）。v1338：已知模板的三类特
     * 殊占位（QQ p JSON、酷狗 {title}、苹果双 ID）
     * 由 composeKnownUri 处理。verb 是报告里的动词：
     * 老管线「抽到」，随机推荐「推荐」。失败时已报
     * testTag，调用方直接 return（不抛）。 */
    /** v1340: 合成＋验＋存（直放最后一步）：已知模板
     * ＋ ID → 直放链接，解析通过就存进 App 链接账、
     * 诊断测试就真的发出去播一次。idSrc 是 ID 来源
     * 的说法（老管线「AI 给的」，诊断推荐管线 v1343
     * 起「平台查到的」）。 */
    /** v1344: 合成＋验＋存（老管线与诊断管线共用；
     * 失败时报 testfb，返回 null；成功返回合成链接）。
     * 链接记进链接账（saveLink），也写到已进队的同名
     * 卡上（v1346 setDirectUri）；面板卡点「放」时先
     * 发卡自带的链接，不再经过链接账查找。 */
    private String composeAndSaveMediaPlay(Context ctx,
            String kind, String title, String pkg,
            String testTag, TplRes tr,
            MediaPlay.MediaId mid, String id,
            String midKind) {
        String logHead = "kind=" + kind + " title=" + title
                + " pkg=" + pkg;
        String uri = MediaPlay.composeKnownUri(
                tr.template, mid, title);
        if (uri == null) {
            FileLog.i("MediaPlay compose=fail "
                    + logHead + " tpl=" + tr.template);
            reportMediaPlayTest(testTag, false,
                    "没测成：拼不出播放链接");
            return null;
        }
        if (!RecoCard.uriResolves(ctx, uri)) {
            FileLog.i("MediaPlay uri=no-handler "
                    + logHead + " uri=" + uri);
            reportMediaPlayTest(testTag, false,
                    "没测成：合成的链接没人接手 "
                    + uri);
            return null;
        }
        RecoCard.saveLink(ctx, title, kind, pkg, uri);
        // v1346: 链接也写到已进队的同名卡上（真实推荐卡
        // 先上队、管线后跑完；诊断卡还没上队，这里找不
        // 到卡不要紧，finishMediaPlayRecoCard 直接写卡上）。
        RecoCard.setDirectUri(ctx, kind, title, pkg, uri);
        // v1347: ID 也写到已进队的同名卡上（点「放」发
        // 链接时武装播放证实，播对了才缓存这条 ID）。
        RecoCard.setDirectId(ctx, kind, title, pkg,
                id, midKind);
        FileLog.i("MediaPlay ok " + logHead + " id="
                + id + " idKind=" + midKind
                + " tplSrc=" + tr.tplSrc + " uri=" + uri);
        return uri;
    }

    private void finishMediaPlayPipeline(Context ctx,
            String kind, String title, String pkg,
            String testTag, TplRes tr,
            MediaPlay.MediaId mid, String id,
            String midKind, String verb, String idSrc) {
        String logHead = "kind=" + kind + " title=" + title
                + " pkg=" + pkg;
        String uri = composeAndSaveMediaPlay(ctx, kind,
                title, pkg, testTag, tr, mid, id, midKind);
        if (uri == null) return;
        if (testTag != null && !testTag.isEmpty()) {
            // v1347: 直发也武装播放证实（播对了才缓存
            // 这条 ID；播错了不留毒账）。v1348：传整
            // 套 mid（爱奇艺三件套、腾讯双 ID——只武
            // 装主键，下次拼链接就缺件）。
            MediaPlay.armPlayConfirm(kind, title, pkg,
                    mid, uri);
            boolean fired = fireMediaPlayUri(ctx, uri,
                    pkg);
            VoiceAnnouncer.reportTestResult(this,
                    testTag, fired,
                    verb + "《" + title + "》｜" + idSrc
                    + " ID：" + id + "（" + midKind + "）｜"
                    + "合成链接：" + uri + "｜解析通过｜"
                    + (fired ? "已发出播放"
                            : "发出失败"));
            FileLog.i("MediaPlay test fire=" + fired
                    + " " + logHead + " uri=" + uri);
        }
    }

    /** v1344: 诊断随机推荐收尾（wei 2026-12-19 20:02
     * 定：诊断那几个全部改成先上面板）——合成＋验＋
     * 存后不直接发播放，改上面板出一张跟真实推荐卡
     * 一样的卡（kind 照管线的 kind：歌是歌卡、剧是
     * 剧卡；scene 照真实推荐：歌 listen、剧 drama；
     * id 带 reco-test- 前缀，面板认手动测试卡）。诊
     * 断页只留结果记录（测了什么、ID、合成链接），
     * 播放等他点面板卡上的「放」/「打开看看」——点
     * 卡直接发卡自带的直放链接（v1346 directUri，
     * 不再经过链接账查找）。老
     * 管线 prefetched 的那套不用再触发：链接已存进
     * 链接账，点卡就能播；ID 不再预先缓存（v1347：
     * 播对了才缓存——点卡发链接时武装，会话报出同
     * 一首才写进缓存）。 */
    /** v1368: 补批作废门——源卡已不在队（点了不感兴
     * 趣 / 不要 / 放了 / 过期），这批就直接作废，不
     * 再推新卡、也不把老卡留回来。源卡还在队才放
     * 行（照旧上新卡撤老卡）。诊断路 refill==null
     * 不受影响。 */
    private static boolean refillVoid(Context ctx,
            Refill refill) {
        if (refill == null || refill.id == null
                || refill.id.isEmpty()) {
            return false;
        }
        if (RecoCard.findById(ctx, refill.id) == null) {
            FileLog.i("MediaPlay refill void id="
                    + refill.id);
            return true;
        }
        return false;
    }

    private void finishMediaPlayRecoCard(Context ctx,
            String kind, String title, String pkg,
            String testTag, TplRes tr,
            MediaPlay.MediaId mid, String id,
            String midKind, String idSrc,
            String sparesEncoded, String style,
            Refill refill) {
        if (refillVoid(ctx, refill)) return;
        String uri = composeAndSaveMediaPlay(ctx, kind,
                title, pkg, testTag, tr, mid, id, midKind);
        if (uri == null) {
            // v1349: 拼不出直放链接也不空手回——按 02:30
            // 回落口径，卡照样上，点卡进 App 搜这部剧。
            // （composeAndSaveMediaPlay 已报一次「没测
            // 成」；这里再报一次搜索卡已上，诊断日志里
            // 两条都看得到。）
            MediaPlay.noteLinkNeed(ctx, kind, pkg, title);
            finishMediaPlayRecoSearchCard(ctx, kind, title,
                    pkg, testTag, "拼不出直放链接",
                    sparesEncoded, style, refill);
            return;
        }
        boolean video = MediaPlay.KIND_VIDEO.equals(kind);
        RecoCard.Card c = new RecoCard.Card();
        c.kind = kind;
        c.name = title;
        c.keyword = title;
        c.pkg = pkg;
        c.createdAt = System.currentTimeMillis();
        // v1350: 补批的新卡是普通推荐卡（不是诊断卡）：
        // 换一首/换一部文案＋老卡的风格，带着新备选；
        // 诊断卡照旧（id 带 reco-test- 前缀）。两种卡
        // 都带 style（面板凭它显示换一首/换一部）与
        // spares（点换先从备选里取）。
        if (refill != null) {
            c.scene = refill.scene == null
                    || refill.scene.isEmpty()
                    ? (video ? "drama" : "listen")
                    : refill.scene;
            c.style = refill.style == null
                    ? "" : refill.style;
            c.text = video
                    ? "换一部「" + c.style + "」类型的：《"
                            + title + "》，要不要打开看看？"
                    : "换一首「" + c.style + "」风格的：《"
                            + title + "》，还没听过，要不要"
                            + "放来听听？";
            c.id = "reco-" + c.scene + "-"
                    + c.createdAt;
        } else {
            c.scene = video ? "drama" : "listen";
            c.text = video
                    ? "诊断随机推荐：《" + title + "》，要不要"
                            + "打开看看？"
                    : "诊断随机推荐：《" + title + "》，要不要"
                            + "放来听听？";
            c.style = style == null ? "" : style;
            c.id = RecoCard.TEST_ID_PREFIX + c.scene + "-"
                    + c.createdAt;
        }
        c.spares = sparesEncoded == null
                ? "" : sparesEncoded;
        // v1356: 补批上卡前的文本去重——新卡与面板上
        // 那张标题完全一样就不上（两次点按各发一次
        // 补批、AI 推回同一首时，第二张一样的卡不上，
        // 老卡留着；wei 2026-12-22 定「除非文本全部
        // 一样」才拦，点按本身不再拦，拦的是结果一
        // 样的卡）。
        if (refill != null) {
            RecoCard.Card peek = RecoCard.peek(ctx);
            if (peek != null && MediaPlay.sameRecoText(
                    kind, title, peek.kind, peek.name)) {
                FileLog.i("MediaPlay refill dup-skip "
                        + "same-text kind=" + kind
                        + " title=" + title + " pkg=" + pkg);
                return;
            }
        }
        // v1346: 直放链接直接写卡上（点「放」先发这条，
        // 不再经过链接账查找——23:06 那次链接账读不到、
        // 回落续队列放了别的歌）。
        c.directUri = uri;
        // v1347: ID 也写卡上（点「放」发链接时武装播放
        // 证实，播对了才缓存这条 ID）。
        c.directId = id;
        c.directIdKind = midKind;
        RecoCard.offer(ctx, c);
        // v1351: 补批新卡已上，老卡撤掉——点换时老卡
        // 没撤（还留在队里），新卡是另一张 id，不撤
        // 老卡会滞留在新卡后面。
        if (refill != null && refill.id != null
                && !refill.id.isEmpty()) {
            RecoCard.remove(ctx, refill.id);
        }
        FileLog.i("MediaPlay test card kind=" + kind
                + " title=" + title + " pkg=" + pkg
                + " uri=" + uri
                + (refill != null ? " refill" : "")
                + " spares=" + MediaPlay.decodeSpares(
                        sparesEncoded).spares.size());
        VoiceAnnouncer.reportTestResult(this, testTag,
                true, "推荐《" + title + "》｜"
                + RecoCard.appDisplayName(pkg) + idSrc
                + " ID：" + id + "（" + midKind + "）｜"
                + "合成链接：" + uri + "｜解析通过｜"
                + "已上面板，点卡上的「放」来播");
    }

    /** v1348: 诊断随机推荐查 ID 不支持的收尾（腾讯
     * 视频、芒果TV——本机验证没有能匿名用的查 ID
     * 路，见 WebIdLookup.supported 注释）——ID 查不
     * 到不等于没法看：卡照样上面板一张跟真实推荐卡
     * 一样的卡，只是不带 directUri/directId；点卡上
     * 的「打开看看」走面板现成的回落（RecoCard.
     * resolveOpen→searchUriFor，腾讯/芒果的带关键
     * 词搜索深链已按反编译报告核实），打开 App 直接
     * 搜这部剧。ID 不编、不缓存。 */
    private void finishMediaPlayRecoSearchCard(Context ctx,
            String kind, String title, String pkg,
            String testTag) {
        finishMediaPlayRecoSearchCard(ctx, kind, title,
                pkg, testTag, "暂不支持网页查 ID",
                "", "", null);
    }

    private void finishMediaPlayRecoSearchCard(Context ctx,
            String kind, String title, String pkg,
            String testTag, String failNote,
            String sparesEncoded, String style,
            Refill refill) {
        if (refillVoid(ctx, refill)) return;
        boolean video = MediaPlay.KIND_VIDEO.equals(kind);
        RecoCard.Card c = new RecoCard.Card();
        c.kind = kind;
        c.name = title;
        c.keyword = title;
        c.pkg = pkg;
        c.createdAt = System.currentTimeMillis();
        // v1350: 补批的搜索卡也是普通推荐卡（同上）；
        // 诊断搜索卡照旧。两种卡都带 style 与 spares，
        // 点换一首/换一部照样能接着换。
        if (refill != null) {
            c.scene = refill.scene == null
                    || refill.scene.isEmpty()
                    ? (video ? "drama" : "listen")
                    : refill.scene;
            c.style = refill.style == null
                    ? "" : refill.style;
            c.text = video
                    ? "换一部「" + c.style + "」类型的：《"
                            + title + "》，要不要打开看看？"
                    : "换一首「" + c.style + "」风格的：《"
                            + title + "》，还没听过，要不要"
                            + "放来听听？";
            c.id = "reco-" + c.scene + "-"
                    + c.createdAt;
        } else {
            c.scene = video ? "drama" : "listen";
            c.text = video
                    ? "诊断随机推荐：《" + title + "》，要不要"
                            + "打开看看？"
                    : "诊断随机推荐：《" + title + "》，要不要"
                            + "放来听听？";
            c.style = style == null ? "" : style;
            c.id = RecoCard.TEST_ID_PREFIX + c.scene + "-"
                    + c.createdAt;
        }
        c.spares = sparesEncoded == null
                ? "" : sparesEncoded;
        // v1356: 补批搜索卡也一样——新卡与面板上那张
        // 标题完全一样就不上（同 finishMediaPlayRecoCard
        // 那条；两次点按各发一次补批、都回落到同一首
        // 时，第二张一样的卡不上，老卡留着）。
        if (refill != null) {
            RecoCard.Card peek = RecoCard.peek(ctx);
            if (peek != null && MediaPlay.sameRecoText(
                    kind, title, peek.kind, peek.name)) {
                FileLog.i("MediaPlay refill dup-skip "
                        + "same-text search-card kind="
                        + kind + " title=" + title
                        + " pkg=" + pkg);
                return;
            }
        }
        RecoCard.offer(ctx, c);
        // v1351: 补批新卡已上，老卡撤掉（同上；搜索卡
        // 也是新一批，老卡不撤会滞留在后面）。
        if (refill != null && refill.id != null
                && !refill.id.isEmpty()) {
            RecoCard.remove(ctx, refill.id);
        }
        FileLog.i("MediaPlay test search-card kind="
                + kind + " title=" + title + " pkg=" + pkg
                + (refill != null ? " refill" : ""));
        VoiceAnnouncer.reportTestResult(this, testTag,
                true, "推荐《" + title + "》｜"
                + RecoCard.appDisplayName(pkg)
                + failNote + "｜已上面板，点卡上的"
                + "「打开看看」进 App 搜这部剧");
    }

    /** v1350: 换一首/换一部备选走完后的补批请求（老卡
     * 全貌＋要排除的标题；MR 的 sendMediaRecoRefill
     * 托来）。新一批到了上新卡（主推＋新备选）；AI
     * 没新的就把老卡带话留回来，卡永远不静默消失。 */
    private static final class Refill {
        String id = "";
        String scene = "";
        String name = "";
        String keyword = "";
        String text = "";
        String style = "";
        String pkg = "";
        String directUri = "";
        String directId = "";
        String directIdKind = "";
        String media = "";
        String exclude = "";
    }

    /** v1340: 诊断随机推荐问询入口（ACTION_MEDIA_RECO_ASK：
     * 诊断随机测试托来；与 handleMediaIdAsk 不同——
     * 这条不带标题，标题由 AI 按风格＋常听/常看＋常
     * 听歌手随机推荐出来）。 */
    private void handleMediaRecoAsk(Intent intent) {
        // v1359: refillId 放 try 外面——catch 里清在途
        // 记录也要用它。
        String refillId = "";
        try {
            String kind = intent.getStringExtra("kind");
            String pkg = intent.getStringExtra("pkg");
            String testTag =
                    intent.getStringExtra("testTag");
            Refill refill = null;
            refillId = intent.getStringExtra("refillId");
            if (refillId != null && !refillId.isEmpty()) {
                refill = new Refill();
                refill.id = refillId;
                refill.scene = refillStr(intent,
                        "refillScene");
                refill.name = refillStr(intent,
                        "refillName");
                refill.keyword = refillStr(intent,
                        "refillKeyword");
                refill.text = refillStr(intent,
                        "refillText");
                refill.style = refillStr(intent,
                        "refillStyle");
                refill.pkg = pkg == null ? "" : pkg;
                refill.directUri = refillStr(intent,
                        "refillDirectUri");
                refill.directId = refillStr(intent,
                        "refillDirectId");
                refill.directIdKind = refillStr(intent,
                        "refillDirectIdKind");
                refill.media = refillStr(intent,
                        "refillMedia");
                refill.exclude = refillStr(intent,
                        "refillExclude");
            }
            // v1351: 诊断兜底风格（视频诊断传悬疑犯罪）。
            // v1352: 再带锚点剧（视频诊断传白夜追凶）。
            String fallbackStyle =
                    intent.getStringExtra("fallbackStyle");
            String fallbackAnchor =
                    intent.getStringExtra("fallbackAnchor");
            requestMediaPlayReco(kind, pkg, testTag,
                    refill, fallbackStyle == null
                            ? "" : fallbackStyle,
                    fallbackAnchor == null
                            ? "" : fallbackAnchor);
        } catch (Throwable t) {
            FileLog.i("MediaPlay ask fail " + t);
            // v1359: 问询没发出去也清在途记录（否则
            // 120 秒内再点都被拦）。
            if (refillId != null && !refillId.isEmpty()) {
                MediaPlay.clearRefillInflight(this,
                        refillId);
            }
        }
    }

    private static String refillStr(Intent intent,
            String key) {
        String v = intent.getStringExtra(key);
        return v == null ? "" : v;
    }

    /** v1340: 诊断随机推荐管线触发（后台跑；testTag
     * 非空是诊断测试：v1344 起跑完上面板一张卡（跟真
     * 实推荐卡一样），不再直接发链接播，结果回 testfb）。 */
    private void requestMediaPlayReco(final String kind,
            final String pkg, final String testTag) {
        requestMediaPlayReco(kind, pkg, testTag, null);
    }

    /** v1350: 同上，带补批（换一首/换一部备选走完了，
     * 找 AI 要新一批；v1351 起老卡没撤，任何一步走
     * 不下去都把老卡留回来，卡永远不静默消失）。 */
    private void requestMediaPlayReco(final String kind,
            final String pkg, final String testTag,
            final Refill refill) {
        requestMediaPlayReco(kind, pkg, testTag, refill, "",
                "");
    }

    /** v1351: 同上，再带诊断兜底风格（视频诊断传悬
     * 疑犯罪；歌诊断传空）。
     * v1352: 再带锚点剧（视频诊断传白夜追凶；歌诊
     * 断传空）。 */
    private void requestMediaPlayReco(final String kind,
            final String pkg, final String testTag,
            final Refill refill, final String fallbackStyle,
            final String fallbackAnchor) {
        if (kind == null || (!MediaPlay.KIND_SONG.equals(
                kind) && !MediaPlay.KIND_VIDEO.equals(
                kind))) {
            if (refill != null) {
                reofferRefillUnchanged(refill, kind);
                // v1359: 补批没发出去，清在途记录（否
                // 则 120 秒内再点都被拦）。
                MediaPlay.clearRefillInflight(this,
                        refill.id);
            }
            reportMediaPlayTest(testTag, false,
                    "没测成：kind 不对");
            return;
        }
        String usePkg = pkg;
        if ((usePkg == null || usePkg.isEmpty())
                && refill != null) {
            // v1350: 补批的卡可能没带包名（真实推荐卡
            // 的 pkg 可空）——按诊断那路现场定平台。
            usePkg = MediaPlay.KIND_SONG.equals(kind)
                    ? RecoCard.pickMusicPkg(this, null)
                    : RecoCard.videoAppPkg(this);
        }
        if (usePkg == null || usePkg.isEmpty()) {
            if (refill != null) {
                reofferRefillUnchanged(refill, kind);
                // v1359: 补批没发出去，清在途记录。
                MediaPlay.clearRefillInflight(this,
                        refill.id);
            }
            reportMediaPlayTest(testTag, false,
                    "没测成：没有推荐目标 App");
            return;
        }
        if (!FeatureFlags.aiEnabled) {
            FileLog.i("MediaPlay skip ai-off kind=" + kind);
            if (refill != null) {
                reofferRefillUnchanged(refill, kind);
                // v1359: 补批没发出去，清在途记录。
                MediaPlay.clearRefillInflight(this,
                        refill.id);
            }
            reportMediaPlayTest(testTag, false,
                    "没测成：AI 总开关关着");
            return;
        }
        final Context appCtx = getApplicationContext();
        final String fpkg = usePkg;
        final String fanchor = fallbackAnchor;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    runMediaPlayRecoPipeline(appCtx, kind,
                            fpkg, testTag, refill,
                            fallbackStyle, fanchor);
                } finally {
                    // v1359: 补批跑完（成/败/异常都算）
                    // 清在途记录，后面再点能再发一批。
                    if (refill != null) {
                        MediaPlay.clearRefillInflight(
                                appCtx, refill.id);
                    }
                }
            }
        }).start();
    }

    /** v1350: 补批走不下去（还没问 AI 就拦住了）——
     * 老卡原样留回面板（文案不动），只记日志。 */
    private void reofferRefillUnchanged(Refill refill,
            String kind) {
        if (refillVoid(this, refill)) return;
        try {
            RecoCard.Card c = new RecoCard.Card();
            c.id = refill.id;
            c.scene = refill.scene;
            c.kind = MediaPlay.KIND_SONG.equals(kind)
                    ? MediaPlay.KIND_SONG
                    : MediaPlay.KIND_VIDEO;
            c.name = refill.name;
            c.keyword = refill.keyword;
            c.text = refill.text;
            c.pkg = refill.pkg;
            c.style = refill.style;
            c.directUri = refill.directUri;
            c.directId = refill.directId;
            c.directIdKind = refill.directIdKind;
            c.spares = "";
            c.createdAt = System.currentTimeMillis();
            RecoCard.offer(this, c);
            FileLog.i("MediaPlay refill keep kind=" + kind
                    + " id=" + refill.id);
        } catch (Throwable t) {
            FileLog.i("MediaPlay refill keep fail " + t);
        }
    }

    /** v1350: 补批问了 AI 但没拿到新的一批——老卡带
     * 话留回面板（今天同风格的新歌/新剧/新电影就
     * 这一首/一部了），点「放」/「打开看看」照旧能
     * 用（老卡的直放链接还在）。 */
    private void reofferRefillNoMore(Context ctx,
            Refill refill, String kind) {
        if (refillVoid(ctx, refill)) return;
        try {
            RecoCard.Card c = new RecoCard.Card();
            c.id = refill.id;
            c.scene = refill.scene;
            c.kind = MediaPlay.KIND_SONG.equals(kind)
                    ? MediaPlay.KIND_SONG
                    : MediaPlay.KIND_VIDEO;
            c.name = refill.name;
            c.keyword = refill.keyword;
            c.text = MediaPlay.noMoreMessage(kind,
                    refill.media);
            c.pkg = refill.pkg;
            c.style = refill.style;
            c.directUri = refill.directUri;
            c.directId = refill.directId;
            c.directIdKind = refill.directIdKind;
            c.spares = "";
            c.createdAt = System.currentTimeMillis();
            RecoCard.offer(ctx, c);
            FileLog.i("MediaPlay refill nomore kind=" + kind
                    + " id=" + refill.id
                    + " msg=" + c.text);
        } catch (Throwable t) {
            FileLog.i("MediaPlay refill nomore fail " + t);
        }
    }

    /** v1350: 补批的排除清单——最近推荐过的＋老卡
     * 跳过的那首/那部＋已备完那批的标题（新一批不再
     * 重复推）。诊断那路（refill 空）只取最近推荐。 */
    private static java.util.List<String> refillExclude(
            Context ctx, String kind, Refill refill) {
        java.util.List<String> out =
                MediaPlay.lastRecoTitles(ctx, kind);
        if (refill == null || refill.exclude == null
                || refill.exclude.isEmpty()) {
            return out;
        }
        for (String t : refill.exclude.split("\n")) {
            t = t.trim();
            if (!t.isEmpty() && !out.contains(t)) {
                out.add(t);
            }
        }
        return out;
    }

    /** v1340: 诊断随机推荐管线——AI 按风格＋常听/常
     * 看＋常听歌手随机推荐一首/一部（标题＋歌手），
     * 再走已知模板合成直放链接播。池子不参与（v1339
     * 的池子脏，抽它就是打地鼠；wei 12:26–12:27 定
     * 「本来就随机推荐」＋「拿常听的去让他推荐也可
     * 以啊」＋「要么就推荐常听歌曲歌手的」）。① 模
     * 板先行；② 锚点；③ 问 AI 推荐（分析通道，只
     * 给标题＋歌手，不给 ID）；④ 拿歌名去网页播放
     * 平台搜候选（见 WebIdLookup），再让 AI 从候选
     * 里挑对的那一首、把 ID 填回来；⑤ 合成＋验＋
     * 存＋上面板（v1344：诊断不再直接发播放，改上
     * 面板一张跟真实推荐卡一样的卡，点卡才播；诊
     * 断页只留结果记录）。
     * v1343（wei 19:03 定「全部接入吧」＋19:07–
     * 19:09 口径）：AI 给不出真 songmid（v1342 真
     * 机实锤：同一首歌两次两个 songmid；Lemon 那
     * 次 App 续了上一首晴天）——ID 改走网页查，不
     * 再问 AI 要 ID（askMediaId/parseMediaId 这条
     * 诊断推荐管线不再调，老卡「放」那路 v1344 起也
     * 不调（两路都走网页查 ID＋本地挑＋AI 核验，
     * askMediaId 已删）。查不到 ID 就报「没测成」、
     * 回落老路，什么都不发（不编）。v1342：AI 推荐
     * 那路不过滤标题（isSongTitleClean 只给歌池用）。
     * v1350（wei 2026-12-20 02:32–02:33 定）：AI
     * 一次多推——主推之外再多备 5 首/5 部（备选
     * 跟卡走，换一首/换一部先从备选里顺延；备选
     * 走完了托这条管线补新一批，refill 非空；AI
     * 没新的就把老卡带话留回来，卡永远不静默消失）。 */
    private void runMediaPlayRecoPipeline(Context ctx,
            String kind, String pkg, String testTag,
            Refill refill, String fallbackStyle,
            String fallbackAnchor) {
        String logHead = "kind=" + kind + " pkg=" + pkg;
        // v1347: 毒 ID 缓存一次性清账（同上）。
        MediaPlay.purgeMediaIdsOnce(ctx);
        try {
            // ① 模板。
            TplRes tr = resolveMediaPlayTemplate(ctx, kind,
                    pkg, testTag, logHead);
            if (tr == null) return;
            // ② 锚点：风格＋常听/常看＋常听歌手（歌才有）。
            boolean song = MediaPlay.KIND_SONG.equals(kind);
            MediaPlay.RecoCtx rc = MediaPlay.recoContext(
                    ctx, song);
            // v1350: 补批——风格以老卡那格为准（同风格
            // 才叫换一首），不取当下归纳的首位。
            if (refill != null && refill.style != null
                    && !refill.style.isEmpty()) {
                rc.topStyle = refill.style;
                rc.concluded = true;
            }
            // v1351: 诊断兜底风格——归纳没结论、也没常
            // 听/常看标题时，用诊断自带的风格（视频诊
            // 断传悬疑犯罪，与剧测试同值）问 AI，不空
            // 手问；补批不走这里（老卡自带风格，见上
            // 面）。兜底也没有时才是真没数据，照旧
            // noground。
            if (refill == null
                    && !rc.concluded && rc.titles.isEmpty()
                    && fallbackStyle != null
                    && !fallbackStyle.isEmpty()) {
                rc.topStyle = fallbackStyle;
                rc.concluded = true;
                FileLog.i("MediaPlay reco fallback style="
                        + fallbackStyle + " " + logHead);
                // v1352: 兜底风格后面再拼一个具体剧名锚
                // 点——光给风格词 AI 三次回 {}（06:24/
                // 06:25/06:50 日志）：风格词后面没有具
                // 体剧名可依。锚点剧是诊断自带的白夜追
                // 凶（他看过的剧，与兜底风格同类）；歌
                // 诊断不传锚点，anchorLine 留空。
                if (fallbackAnchor != null
                        && !fallbackAnchor.isEmpty()) {
                    rc.anchorLine = MediaPlay.anchorLineFor(
                            kind, fallbackAnchor,
                            fallbackStyle, "剧");
                    FileLog.i("MediaPlay reco anchor "
                            + logHead + " anchor="
                            + rc.anchorLine);
                }
            }
            if (!rc.concluded && rc.titles.isEmpty()) {
                FileLog.i("MediaPlay reco=noground "
                        + logHead);
                if (refill != null) {
                    reofferRefillNoMore(ctx, refill, kind);
                    return;
                }
                reportMediaPlayTest(testTag, false,
                        "没测成：还没学出风格、也没有常听的"
                        + (song ? "歌" : "剧") + "，没法推荐");
                return;
            }
            if (song && rc.singers.isEmpty()) {
                FileLog.i("MediaPlay reco=no-singers "
                        + logHead);
            }
            // v1351: 补批锚点——标题空时把老卡自己的标
            // 题拼进提示词（「像《白夜追凶》这样的悬
            // 疑犯罪剧，再推一部」）；老卡标题已在排
            // 除清单里，AI 不会重复推它。风格空时不
            // 拼（拼不出那句）。
            if (refill != null && rc.titles.isEmpty()
                    && refill.name != null
                    && !refill.name.isEmpty()
                    && rc.topStyle != null
                    && !rc.topStyle.isEmpty()) {
                rc.anchorLine = MediaPlay.anchorLineFor(
                        kind, refill.name, rc.topStyle,
                        refill.media);
            }
            // ③ 问 AI 随机推荐一首/一部（v1343：只给
            // 标题＋歌手，不给 ID；提示词里写明了系
            // 统会拿歌名去平台搜 ID）。
            // v1342：AI 推荐那路不过滤标题——
            // isSongTitleClean 是 v1339 给脏歌池准备
            // 的，歌池仍用它过滤（songPool）。
            android.content.SharedPreferences aiPrefs =
                    getSharedPreferences("flymebobo_ai",
                            android.content.Context
                                    .MODE_PRIVATE);
            String apiKey = AiKey.decrypt(aiPrefs
                    .getString("aiKey", ""));
            String apiBase = aiPrefs.getString("aiBase",
                    "https://api.deepseek.com");
            String apiModel = aiPrefs.getString("aiModel",
                    "deepseek-chat");
            String prompt = MediaPlay.buildRecoPrompt(
                    AiPrompts.get(this,
                            AiPrompts.KEY_MEDIA_RECOMMEND,
                            AiPrompts.MEDIA_RECOMMEND_DEFAULT),
                    kind, rc, MediaPlay.idPlatformName(pkg),
                    pkg, tr.wantIdKind,
                    refillExclude(ctx, kind, refill));
            String out = aiChatOnce(
                    MultiApi.FN_ANALYSIS,
                    multiBase("analysis", apiBase),
                    multiKey("analysis", apiKey),
                    multiModel("analysis", apiModel),
                    prompt);
            if (out == null) {
                FileLog.i("MediaPlay reco miss no-reply "
                        + logHead);
                if (refill != null) {
                    reofferRefillNoMore(ctx, refill, kind);
                    return;
                }
                reportMediaPlayTest(testTag, false,
                        "没测成：AI 没推荐出这首"
                        + (song ? "歌" : "部剧"));
                return;
            }
            MediaPlay.Reco reco =
                    MediaPlay.parseMediaReco(out);
            if (reco == null) {
                // v1352: {} 有锚点和没锚点分开记——有锚
                // 点还回 {}，说明锚点没起作用（不是没
                // 给锚点）；没锚点回 {}，说明提示词里
                // 仍没有可依的东西。
                FileLog.i("MediaPlay reco bad " + logHead
                        + " anchor=" + ((rc.anchorLine != null
                                && !rc.anchorLine.isEmpty())
                                ? "yes" : "no")
                        + " reply=" + out);
                if (refill != null) {
                    reofferRefillNoMore(ctx, refill, kind);
                    return;
                }
                reportMediaPlayTest(testTag, false,
                        "没测成：AI 没推荐出这首"
                        + (song ? "歌" : "部剧"));
                return;
            }
            FileLog.i("MediaPlay reco " + logHead
                    + " title=" + reco.title
                    + (reco.singer != null
                            && !reco.singer.isEmpty()
                            ? " singer=" + reco.singer
                            : "")
                    + " spares=" + reco.spares.size());
            // v1352: 批次下限——主推＋备选一共不到 5 个，
            // 重问一次补足（wei 2026-12-20 06:54 定：
            // 歌至少 5 首，剧/电影至少 5 部；备选本来
            // 就是 5 个，这个下限就是主推＋至少 4 个
            // 备选）。补问回来的主推也算备选并进去；
            // 仍不够按实际有的上，不要编。重问预算与
            // 下面的纠错重问各一次（最多 3 次 AI 调用）。
            boolean correctReasked = false;
            if (MediaPlay.batchShort(reco)) {
                int have = MediaPlay.batchCount(reco);
                java.util.List<String> exFill =
                        refillExclude(ctx, kind, refill);
                if (reco.title != null
                        && !exFill.contains(reco.title)) {
                    exFill.add(reco.title);
                }
                for (MediaPlay.Reco sp : reco.spares) {
                    if (sp != null && sp.title != null
                            && !sp.title.trim().isEmpty()
                            && !exFill.contains(
                                    sp.title.trim())) {
                        exFill.add(sp.title.trim());
                    }
                }
                String promptFill = MediaPlay.buildRecoPrompt(
                        AiPrompts.get(this,
                                AiPrompts.KEY_MEDIA_RECOMMEND,
                                AiPrompts.MEDIA_RECOMMEND_DEFAULT),
                        kind, rc, MediaPlay.idPlatformName(pkg),
                        pkg, tr.wantIdKind, exFill)
                        + "\n" + MediaPlay.batchFillLine(
                                song, have);
                String outFill = aiChatOnce(
                        MultiApi.FN_ANALYSIS,
                        multiBase("analysis", apiBase),
                        multiKey("analysis", apiKey),
                        multiModel("analysis", apiModel),
                        promptFill);
                MediaPlay.Reco extra = outFill == null ? null
                        : MediaPlay.parseMediaReco(outFill);
                if (extra != null) {
                    int added = MediaPlay.mergeBatch(reco,
                            extra);
                    FileLog.i("MediaPlay reco batch-fill "
                            + logHead + " have=" + have
                            + " added=" + added
                            + " total="
                            + MediaPlay.batchCount(reco));
                } else {
                    FileLog.i("MediaPlay reco batch-short "
                            + logHead + " have=" + have
                            + " reply="
                            + (outFill == null ? "null"
                                    : outFill));
                }
            }
            // v1350: 备选的标题也记进最近推荐（下一批
            // 不再重复推同一首；先记备选、最后记主推，
            // 主推留在最近推荐的队首）。
            for (MediaPlay.Reco sp : reco.spares) {
                if (sp != null) {
                    MediaPlay.noteRecoTitle(ctx, kind,
                            sp.title);
                }
            }
            MediaPlay.noteRecoTitle(ctx, kind, reco.title);
            // ④ ID（v1355 凑批，v1356 改核验）：主推、
            // 备选依次过第 ④ 步（缓存→网页搜→本地挑＋
            // AI 核验），凑满 5 个核验通过的才算一批；
            // 一个都没认上才走下面的纠错重问。挑歌校验
            // 本身不动（v1346 晴天教训：歌名＋歌手对不
            // 上绝不拼链接）。
            VerifiedBatch vb = collectVerifiedRecos(ctx,
                    kind, pkg, reco, tr, rc.topStyle,
                    refill, testTag, apiKey, apiBase,
                    apiModel, logHead);
            if (vb.recos.isEmpty() && !correctReasked) {
                // v1352: 歌名＋歌手对不上（06:25 小恋曲
                // 是徐良的、AI 说是本兮的，挑歌正确拒
                // 了）——重问一次，带上风格＋歌手锚点
                // 与纠错句，旧标题进排除清单（不重复推
                // 它）。重问回来的新推荐再走一次第 ④
                // 步（同上凑批）；仍一个都认不上才回落。
                String oldTitle = reco.title;
                String oldSinger = reco.singer;
                java.util.List<String> exCorr =
                        refillExclude(ctx, kind, refill);
                if (oldTitle != null
                        && !exCorr.contains(oldTitle)) {
                    exCorr.add(oldTitle);
                }
                for (MediaPlay.Reco sp : reco.spares) {
                    if (sp != null && sp.title != null
                            && !sp.title.trim().isEmpty()
                            && !exCorr.contains(
                                    sp.title.trim())) {
                        exCorr.add(sp.title.trim());
                    }
                }
                String promptCorr = MediaPlay.buildRecoPrompt(
                        AiPrompts.get(this,
                                AiPrompts.KEY_MEDIA_RECOMMEND,
                                AiPrompts.MEDIA_RECOMMEND_DEFAULT),
                        kind, rc, MediaPlay.idPlatformName(pkg),
                        pkg, tr.wantIdKind, exCorr)
                        + "\n" + MediaPlay.correctPairLine(
                                kind, oldTitle, oldSinger);
                FileLog.i("MediaPlay reco repick " + logHead
                        + " title=" + oldTitle
                        + (oldSinger != null
                                && !oldSinger.isEmpty()
                                ? " singer=" + oldSinger
                                : ""));
                String outCorr = aiChatOnce(
                        MultiApi.FN_ANALYSIS,
                        multiBase("analysis", apiBase),
                        multiKey("analysis", apiKey),
                        multiModel("analysis", apiModel),
                        promptCorr);
                correctReasked = true;
                MediaPlay.Reco reco2 = outCorr == null ? null
                        : MediaPlay.parseMediaReco(outCorr);
                if (reco2 == null) {
                    FileLog.i("MediaPlay reco repick bad "
                            + logHead
                            + " anchor=" + ((rc.anchorLine != null
                                    && !rc.anchorLine.isEmpty())
                                    ? "yes" : "no")
                            + " reply=" + outCorr);
                    if (refill != null) {
                        reofferRefillNoMore(ctx, refill, kind);
                        return;
                    }
                    reportMediaPlayTest(testTag, false,
                            "没测成：AI 没推荐出这首"
                            + (song ? "歌" : "部剧"));
                    return;
                }
                reco = reco2;
                FileLog.i("MediaPlay reco repick ok "
                        + logHead + " title=" + reco.title
                        + (reco.singer != null
                                && !reco.singer.isEmpty()
                                ? " singer=" + reco.singer
                                : "")
                        + " spares=" + reco.spares.size());
                for (MediaPlay.Reco sp : reco.spares) {
                    if (sp != null) {
                        MediaPlay.noteRecoTitle(ctx, kind,
                                sp.title);
                    }
                }
                MediaPlay.noteRecoTitle(ctx, kind, reco.title);
                vb = collectVerifiedRecos(ctx, kind, pkg,
                        reco, tr, rc.topStyle, refill,
                        testTag, apiKey, apiBase, apiModel,
                        logHead);
            }
            if (vb.recos.isEmpty()) {
                // v1355: 一个都没认上——按 02:30 回落
                // 口径上搜索卡（卡上写明原因；补批那路
                // 老卡留着带话，不上搜索卡）。
                if (refill != null) {
                    reofferRefillNoMore(ctx, refill, kind);
                    return;
                }
                MediaPlay.noteLinkNeed(ctx, kind, pkg,
                        reco.title);
                // v1356: 回落卡上的原因句分三路——网页
                // 搜不到（failWhy）、搜到候选本地没挑
                // 上（nomatch）、本地挑上 AI 核验没通
                // 过（verify）。v1355 那句「AI 和本地
                // 没认到同一个 ID」是双认的说法，已撤。
                String failNote;
                if (vb.lastFailWhy != null
                        && !vb.lastFailWhy.isEmpty()) {
                    failNote = linkFailNote(vb.lastFailWhy,
                            song);
                } else if ("verify".equals(
                        vb.lastFailKind)) {
                    failNote = "平台搜到的候选 AI 核验没通过这首"
                            + (song ? "歌" : "部剧") + "的 ID";
                } else if ("nomatch".equals(
                        vb.lastFailKind)) {
                    failNote = "平台搜到的候选里没有这首"
                            + (song ? "歌" : "部剧") + "的 ID";
                } else {
                    failNote = "平台搜索失败";
                }
                finishMediaPlayRecoSearchCard(ctx, kind,
                        reco.title, pkg, testTag, failNote,
                        MediaPlay.encodeSpares(reco.spares,
                                reco.media),
                        rc.topStyle, refill);
                return;
            }
            // 主推＝第一个认上的，备选＝后面认上的（凑
            // 满 5 个或已试完；备选点下去再过一次核验，
            // 见 runMediaPlayPipeline）。备选不带 media
            // （剧/电影那格跟主推那批走）。
            MediaPlay.Reco mainReco = vb.recos.get(0);
            RecoIdRes idr = vb.idrs.get(0);
            java.util.List<MediaPlay.Reco> vSpares =
                    new java.util.ArrayList<>();
            for (int i = 1; i < vb.recos.size(); i++) {
                vSpares.add(vb.recos.get(i));
            }
            String batchMedia = mainReco.media != null
                    && !mainReco.media.isEmpty()
                    ? mainReco.media : reco.media;
            MediaPlay.MediaId mid = idr.mid;
            String id = idr.id;
            String midKind = idr.midKind;
            String idSrc = idr.idSrc;
            // ⑤ 合成＋验＋存＋上面板（v1344：诊断不再直
            // 接发播放，改上面板一张卡，点卡才播）。
            finishMediaPlayRecoCard(ctx, kind,
                    mainReco.title,
                    pkg, testTag, tr, mid, id, midKind,
                    idSrc,
                    MediaPlay.encodeSpares(vSpares,
                            batchMedia),
                    rc.topStyle, refill);
        } catch (Throwable t) {
            FileLog.i("MediaPlay fail " + logHead + " " + t);
            reportMediaPlayTest(testTag, false,
                    "没测成：异常 " + t);
        }
    }

    /** v1352: 推荐标题拿 ID 的结果（第 ④ 步抽出来，
     * 供纠错重问复用）：mid/id/midKind/idSrc 是拿
     * 到的 ID；pickFail 是网页有候选但挑不出（歌名＋
     * 歌手对不上），调用方决定重问还是报失败。
     * v1355: cardDone 已撤——搜索卡不再由第 ④ 步
     * 直接上，改由管线末尾统一回落（先换下一个推
     * 荐）；failWhy 是网页搜不到时的原因
     * （unsupported / no-match / http-<码>；空＝搜
     * 到了候选、是本地没挑上（failKind=nomatch）或
     * AI 核验没通过（failKind=verify），调用方据此
     * 定回落卡上的原因句。 */
    private static final class RecoIdRes {
        MediaPlay.MediaId mid;
        String id = "";
        String midKind = "";
        String idSrc = "";
        boolean pickFail = false;
        String failWhy = "";
        String failKind = "";
    }

    /** v1355: 一批里凑出来的核验通过项（主推＋备选，
     * 顺序即推荐顺序；lastFailWhy 是最后一次网页搜
     * 不到的原因，空＝搜到了候选、是本地没挑上或核
     * 验没通过，见 lastFailKind）。v1356: 「双认通
     * 过」改称「核验通过」（双认已撤，见
     * pickMediaIdFromCandidates）。 */
    private static final class VerifiedBatch {
        java.util.List<MediaPlay.Reco> recos =
                new java.util.ArrayList<>();
        java.util.List<RecoIdRes> idrs =
                new java.util.ArrayList<>();
        String lastFailWhy = "";
        String lastFailKind = "";
    }

    /** v1355: 一批推荐里凑核验通过的——主推、备选依次
     * 过第 ④ 步（lookupRecoId：缓存→网页搜→本地挑＋
     * AI 核验，v1356），通过的按顺序收进出表（第一个当主
     * 推，后面当备选），凑满 5 个或试完即停；全不过
     * 两表为空。reportPick 一律 false（不报 testTag：
     * 换推荐时不报，调用方只在末尾定去向）。 */
    private VerifiedBatch collectVerifiedRecos(Context ctx,
            String kind, String pkg, MediaPlay.Reco batch,
            TplRes tr, String topStyle, Refill refill,
            String testTag, String apiKey, String apiBase,
            String apiModel, String logHead) {
        VerifiedBatch vb = new VerifiedBatch();
        if (batch == null) return vb;
        java.util.List<MediaPlay.Reco> tries =
                new java.util.ArrayList<>();
        tries.add(batch);
        for (MediaPlay.Reco sp : batch.spares) {
            if (sp != null) tries.add(sp);
        }
        for (MediaPlay.Reco cand : tries) {
            if (vb.recos.size() >= 5) break;
            if (cand == null || cand.title == null
                    || cand.title.trim().isEmpty()) {
                continue;
            }
            RecoIdRes one = lookupRecoId(ctx, kind, pkg,
                    cand, tr, topStyle, refill, testTag,
                    apiKey, apiBase, apiModel, logHead,
                    false);
            if (one.pickFail) {
                if (one.failWhy != null
                        && !one.failWhy.isEmpty()) {
                    vb.lastFailWhy = one.failWhy;
                }
                if (one.failKind != null
                        && !one.failKind.isEmpty()) {
                    vb.lastFailKind = one.failKind;
                }
                FileLog.i("MediaPlay reco swap " + logHead
                        + " drop=" + cand.title
                        + (cand.singer != null
                                && !cand.singer.isEmpty()
                                ? " singer=" + cand.singer
                                : ""));
                continue;
            }
            vb.recos.add(cand);
            vb.idrs.add(one);
            FileLog.i("MediaPlay reco verified "
                    + logHead + " title=" + cand.title
                    + " id=" + one.id + " src="
                    + one.idSrc + " count="
                    + vb.recos.size());
        }
        return vb;
    }

    /** v1352: 第 ④ 步（抽自 runMediaPlayRecoPipeline）：
     * 先查缓存（v1347 起只存播放证实过的 ID），没有
     * 再去网页搜候选、本地挑＋AI 核验（v1356，取代
     * v1355 的双认）；网页搜不到走扣链接（v1349），
     * 再不到回 pickFail（不直接上搜索卡——02:30 回
     * 落口径挪到管线末尾，调用方先换下一个推荐）。
     * 挑不出时 reportPick 为 true 才报 testTag，为
     * false 只记日志、不报（调用方先换推荐/重问）。 */
    private RecoIdRes lookupRecoId(Context ctx, String kind,
            String pkg, MediaPlay.Reco reco, TplRes tr,
            String topStyle, Refill refill, String testTag,
            String apiKey, String apiBase, String apiModel,
            String logHead, boolean reportPick) {
        RecoIdRes r = new RecoIdRes();
        try {
            MediaPlay.MediaId mid = MediaPlay.getCachedId(
                    ctx, kind, reco.title, pkg);
            if (mid != null) {
                r.mid = mid;
                r.id = mid.id;
                r.midKind = mid.idKind;
                r.idSrc = "缓存的";
                FileLog.i("MediaPlay id=cached kind=" + kind
                        + " title=" + reco.title + " pkg="
                        + pkg + " idKind=" + r.midKind);
                return r;
            }
            WebIdLookup.LookupResult lr =
                    WebIdLookup.search(reco.title,
                            reco.singer, pkg, kind);
            FileLog.i("MediaPlay id=web kind=" + kind
                    + " title=" + reco.title + " pkg="
                    + pkg + " route=" + lr.route
                    + " http=" + lr.httpCode
                    + " attempts=" + lr.attempts
                    + " cands=" + lr.cands.size()
                    + (lr.failWhy.isEmpty() ? ""
                            : " why=" + lr.failWhy));
            if (!lr.failWhy.isEmpty()) {
                // v1349: 网页搜不到先扣链接（wei 02:28
                // 定）——他打开过的封面地址、DDG 搜到
                // 的封面地址里抠 ID；抠到就用。
                mid = tryMediaPlayLinkRoute(ctx, kind,
                        reco.title, reco.singer, pkg,
                        logHead, apiKey, apiBase, apiModel,
                        tr.wantIdKind);
                if (mid == null) {
                    // v1355: 链接也扣不到——不再这里直
                    // 接上搜索卡（02:30 回落口径挪到管
                    // 线末尾：先换下一个推荐，全部认不
                    // 上才回落）。网易那路搜不到候选也
                    // 按对不上走（本地自然挑不出）。原
                    // 因记在 failWhy 里，调用方定回落卡
                    // 上的原因句；待办（linkNeed）也挪
                    // 到末尾只记一次。
                    r.pickFail = true;
                    r.failWhy = lr.failWhy;
                    return r;
                }
                r.mid = mid;
                r.id = mid.id;
                r.midKind = mid.idKind;
                r.idSrc = "链接里扣的";
                FileLog.i("MediaPlay id=link kind=" + kind
                        + " title=" + reco.title + " pkg="
                        + pkg + " id=" + r.id + " idKind="
                        + r.midKind);
                return r;
            }
            // v1349: 挑歌段抽到 pickMediaIdFromCandidates。
            PickRes pr = pickMediaIdFromCandidates(kind,
                    reco.title, reco.singer, lr,
                    tr.wantIdKind, apiKey, apiBase,
                    apiModel, logHead, testTag, reportPick);
            if (pr.mid == null) {
                r.pickFail = true;
                r.failKind = pr.failKind;
                return r;
            }
            mid = pr.mid;
            r.mid = mid;
            r.id = mid.id;
            r.midKind = mid.idKind;
            r.idSrc = "平台查到的";
            // v1347: 挑出 ID 先不缓存（同上：播对了才
            // 缓存；播错了不留毒账）。
            FileLog.i("MediaPlay id=pick kind=" + kind
                    + " title=" + reco.title + " pkg="
                    + pkg + " id=" + r.id + " idKind="
                    + r.midKind + " src=" + lr.route);
            return r;
        } catch (Throwable t) {
            FileLog.i("MediaPlay lookup fail " + logHead
                    + " " + t);
            r.pickFail = true;
            return r;
        }
    }

    /** v1337: 拿不准播放模板时，把声明列表拿去问 AI
     * 分类（分析通道）。只留两种：搜索（探针已存的
     * 为准，AI 的只在没有时补一条验过的）与直放（存
     * 下来以后直接用）。返回分类结果，没有播放模板
     * 回 null。日志记 AI 认出的两条与存成的模板。 */
    private MediaPlay.Classify classifyDeeplinks(
            Context ctx, String pkg,
            java.util.List<MediaPlay.Declared> declared) {
        try {
            android.content.SharedPreferences aiPrefs =
                    getSharedPreferences("flymebobo_ai",
                            android.content.Context
                                    .MODE_PRIVATE);
            String apiKey = AiKey.decrypt(aiPrefs
                    .getString("aiKey", ""));
            String apiBase = aiPrefs.getString("aiBase",
                    "https://api.deepseek.com");
            String apiModel = aiPrefs.getString("aiModel",
                    "deepseek-chat");
            String prompt = AiPrompts.get(this,
                    AiPrompts.KEY_DEEPLINK_CLASSIFY,
                    AiPrompts.DEEPLINK_CLASSIFY_DEFAULT)
                    + "\n平台："
                    + RecoCard.appDisplayName(pkg)
                    + "（" + pkg + "）\n声明的深链如下：\n"
                    + MediaPlay.declaredToText(declared);
            String out = aiChatOnce(
                    MultiApi.FN_ANALYSIS,
                    multiBase("analysis", apiBase),
                    multiKey("analysis", apiKey),
                    multiModel("analysis", apiModel),
                    prompt);
            if (out == null) {
                FileLog.i("MediaPlay classify miss pkg="
                        + pkg + " no-reply");
                return null;
            }
            MediaPlay.Classify c =
                    MediaPlay.parseClassifyReply(out);
            if (c == null) {
                FileLog.i("MediaPlay classify bad pkg="
                        + pkg + " reply=" + out);
                return null;
            }
            if (c.playTpl != null
                    && !c.playTpl.isEmpty()) {
                RootAppDb.savePlayTemplate(ctx, pkg,
                        c.playTpl, c.playIdKind, "ai");
            }
            if (c.searchTpl != null
                    && !c.searchTpl.isEmpty()) {
                JSONObject e = RootAppDb.deepLinkEntry(ctx,
                        pkg);
                String kept = e == null ? ""
                        : e.optString("uri", "");
                if (kept.isEmpty()) {
                    RootAppDb.saveSearchTemplateIfAbsent(
                            ctx, pkg, c.searchTpl);
                }
            }
            FileLog.i("MediaPlay classify ai pkg=" + pkg
                    + " search=" + c.searchTpl + " play="
                    + c.playTpl + " playIdKind="
                    + c.playIdKind);
            if (c.playTpl == null
                    || c.playTpl.isEmpty()) {
                return null;
            }
            return c;
        } catch (Throwable t) {
            FileLog.i("MediaPlay classify fail pkg=" + pkg
                    + " " + t);
            return null;
        }
    }

    /** v1337: 诊断测试真的发直放链接播一次（App 进
     * 程起 intent，NEW_TASK；打不开回 false）。 */
    private boolean fireMediaPlayUri(Context ctx,
            String uri, String pkg) {
        try {
            android.content.Intent it =
                    new android.content.Intent(
                            android.content.Intent
                                    .ACTION_VIEW,
                            android.net.Uri.parse(uri));
            it.addFlags(android.content.Intent
                    .FLAG_ACTIVITY_NEW_TASK);
            if (pkg != null && !pkg.isEmpty()) {
                it.setPackage(pkg);
            }
            ctx.startActivity(it);
            return true;
        } catch (Throwable t) {
            FileLog.i("MediaPlay test fire fail uri=" + uri
                    + " " + t);
            return false;
        }
    }

    /** v1337: 诊断测试回 testfb（生产路 testTag 为空，
     * 不发）。 */
    private void reportMediaPlayTest(String testTag,
            boolean ok, String detail) {
        if (testTag == null || testTag.isEmpty()) return;
        try {
            VoiceAnnouncer.reportTestResult(this, testTag,
                    ok, detail);
        } catch (Throwable ignored) {
        }
    }

    /** v1315: 商家标题 AI 判定执行（MorningReceiver
     * 商家统计经 ACTION_SHOP_TITLE_ASK 托来）——
     * 通知原文经分析通道送 AI，定三件事：是不是
     * 习惯、归哪个小类、干净标题是什么。结果直接
     * 落商家账与记忆本标题（NS 侧读写同名 prefs
     * 与 AiMemory）；AI 关着/通道不可用静默跳过
     * （标题先用本地 label，下次扫描再问）。 */
    private void handleShopTitleAsk(
            final android.content.Intent intent) {
        if (!FeatureFlags.aiEnabled) {
            FileLog.i("ShopTitle skip ai-off");
            return;
        }
        final String shopKey = intent.getStringExtra("key");
        final String pkg = intent.getStringExtra("pkg");
        final String label = intent.getStringExtra("label");
        final String text = intent.getStringExtra("text");
        if (shopKey == null || shopKey.isEmpty()) return;
        final String body = (text == null || text.isEmpty())
                ? label : text;
        if (body == null || body.isEmpty()) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    android.content.SharedPreferences
                            aiPrefs = getSharedPreferences(
                                    "flymebobo_ai",
                                    android.content.Context
                                            .MODE_PRIVATE);
                    String apiKey = AiKey.decrypt(aiPrefs
                            .getString("aiKey", ""));
                    String apiBase = aiPrefs.getString(
                            "aiBase",
                            "https://api.deepseek.com");
                    String apiModel = aiPrefs.getString(
                            "aiModel", "deepseek-chat");
                    String prompt = AiPrompts.get(
                            NotificationService.this,
                            AiPrompts.KEY_SHOP_TITLE,
                            AiPrompts.SHOP_TITLE_DEFAULT)
                            + "\n通知原文如下：\n" + body
                            + "\nApp 包名："
                            + (pkg == null ? "" : pkg)
                            + "\n当前本地标题："
                            + (label == null ? "" : label);
                    String out = aiChatOnce(
                            MultiApi.FN_ANALYSIS,
                            multiBase("analysis", apiBase),
                            multiKey("analysis", apiKey),
                            multiModel("analysis",
                                    apiModel),
                            prompt);
                    if (out == null) {
                        FileLog.i("ShopTitle miss no-reply"
                                + " key=" + shopKey);
                        return;
                    }
                    int l = out.indexOf('{');
                    int r = out.lastIndexOf('}');
                    if (l < 0 || r <= l) {
                        FileLog.i("ShopTitle bad json key="
                                + shopKey);
                        return;
                    }
                    org.json.JSONObject j =
                            new org.json.JSONObject(
                                    out.substring(l, r + 1));
                    applyShopTitleVerdict(shopKey, pkg,
                            label,
                            j.optBoolean("isHabit", false),
                            j.optString("sub", ""),
                            j.optString("title", "").trim());
                } catch (Throwable t) {
                    FileLog.i("ShopTitle fail " + t);
                }
            }
        }).start();
    }

    /** v1315: 商家标题判定落账——写商家账（aiTitle/
     * aiSub/label/aiSkip）＋记忆本习惯标题（前缀按
     * sub、后缀「已出现 N 次」原样保留）。不是习惯：
     * 商家账记 aiSkip（以后不同步成标题），已有习
     * 惯条目撤掉。标题空的按不是习惯处理。 */
    private void applyShopTitleVerdict(String shopKey,
            String pkg, String label, boolean isHabit,
            String sub, String title) {
        try {
            android.content.SharedPreferences places =
                    getSharedPreferences(
                            "flymebobo_places",
                            android.content.Context
                                    .MODE_PRIVATE);
            org.json.JSONArray shops = new org.json
                    .JSONArray(places.getString(
                            "shopLedger", "[]"));
            org.json.JSONObject shop = null;
            for (int i = 0; i < shops.length(); i++) {
                org.json.JSONObject s =
                        shops.optJSONObject(i);
                if (s != null && shopKey.equals(
                        s.optString("key", ""))) {
                    shop = s;
                    break;
                }
            }
            if (!isHabit || title == null
                    || title.isEmpty()) {
                if (shop != null) {
                    shop.put("aiSkip", true);
                    places.edit().putString("shopLedger",
                            shops.toString()).apply();
                }
                removeHabitByShopKey(shopKey, label);
                FileLog.i("ShopTitle not-habit key="
                        + shopKey);
                return;
            }
            if (!"常用APP".equals(sub)
                    && !"常买".equals(sub)
                    && !"常点".equals(sub)) {
                sub = "常买";
            }
            String newLabel = title;
            if (shopKey.contains("|takeout|")
                    && !"美团外卖".equals(title)) {
                newLabel = "美团外卖 · " + title;
            }
            if (shop != null) {
                shop.put("aiTitle", title);
                shop.put("aiSub", sub);
                shop.put("label", newLabel);
                shop.remove("aiSkip");
                places.edit().putString("shopLedger",
                        shops.toString()).apply();
            }
            String prefix = "常用APP".equals(sub)
                    ? "常用APP：" : sub + "：";
            rewriteHabitTitle(shopKey, label, prefix,
                    newLabel);
            FileLog.i("ShopTitle applied key=" + shopKey
                    + " sub=" + sub + " title=" + title);
        } catch (Throwable t) {
            FileLog.i("ShopTitle apply fail " + t);
        }
    }

    /** v1315: 按 shopKey 撤记忆本习惯条目（AI 判
     * 不是习惯时）；shopKey 对不上的按 label 比对
     * 撤。 */
    private void removeHabitByShopKey(String shopKey,
            String label) {
        try {
            org.json.JSONObject mem = AiMemory.load(this);
            org.json.JSONArray habits =
                    mem.optJSONArray("habits");
            if (habits == null) return;
            boolean changed = false;
            for (int i = habits.length() - 1; i >= 0; i--) {
                org.json.JSONObject h =
                        habits.optJSONObject(i);
                if (h == null) continue;
                boolean byKey = shopKey != null
                        && !shopKey.isEmpty()
                        && shopKey.equals(
                                h.optString("shopKey", ""));
                boolean byLabel = !byKey
                        && label != null
                        && !label.isEmpty()
                        && label.equals(habitLabelOf(
                                h.optString("text", "")));
                if (!byKey && !byLabel) continue;
                XinyuEnh.noteCorrection(this,
                        "habits",
                        h.optString("text", ""),
                        "（矫正后不再记这条）",
                        "v1315：AI 判定不是习惯，撤掉");
                habits.remove(i);
                changed = true;
            }
            if (changed) AiMemory.save(this, mem);
        } catch (Throwable t) {
            FileLog.i("ShopTitle remove fail " + t);
        }
    }

    /** v1315: 按 shopKey 改写记忆本习惯标题（前缀
     * 按 sub、label 用 AI 干净标题、后缀「已出现
     * N 次」原样保留）。shopKey 对不上的孤条目（消
     * 息本旧条、没有 shopKey 的）按 label 比对改写。 */
    private void rewriteHabitTitle(String shopKey,
            String oldLabel, String prefix, String label) {
        try {
            org.json.JSONObject mem = AiMemory.load(this);
            org.json.JSONArray habits =
                    mem.optJSONArray("habits");
            if (habits == null) return;
            boolean changed = false;
            for (int i = 0; i < habits.length(); i++) {
                org.json.JSONObject h =
                        habits.optJSONObject(i);
                if (h == null) continue;
                boolean byKey = shopKey != null
                        && !shopKey.isEmpty()
                        && shopKey.equals(
                                h.optString("shopKey", ""));
                boolean byLabel = !byKey
                        && oldLabel != null
                        && !oldLabel.isEmpty()
                        && oldLabel.equals(habitLabelOf(
                                h.optString("text", "")));
                if (!byKey && !byLabel) continue;
                String old = h.optString("text", "");
                String nt = prefix + label;
                if (!nt.equals(old)) {
                    XinyuEnh.noteCorrection(this,
                            "habits", old, nt,
                            "v1315：AI 判定改标题为「"
                                    + label + "」");
                    h.put("text", nt);
                    if (h.has("sub")) {
                        h.put("sub", prefix.startsWith("常用")
                                ? "常用APP"
                                : prefix.replace("：", ""));
                    }
                    changed = true;
                }
            }
            if (changed) AiMemory.save(this, mem);
        } catch (Throwable t) {
            FileLog.i("ShopTitle rewrite fail " + t);
        }
    }

    private volatile boolean mHabitsAuditRunning = false;

    /** v1315: 习惯全量送检（一次性，wei 2026-12-18
     * 22:17 定）——装上后把现有的全部习惯内容（记
     * 忆本习惯条目＋自学习点）经分析通道送 AI 检
     * 一遍：每条判定留不留、归哪个小类、标题改成
     * 什么干净名字；垃圾直接清掉；重复的合成一条
     * （同一家店/同一个东西不同标题的，AI 给同一
     * 个最干净标题，落账时合并、次数相加）；App
     * 本身的归常用APP。并批（每批 ≤15），检完记
     * 标志 habitsAudited1315，不再重复检。AI 关着
     * /通道不可用不跑（不记标志，下次 init 再检）。
     * 注意：这只是清垃圾＋去重＋改标题，不动八组
     * 重分——记忆统一（八组）是下一版，按统一预
     * 览另建。 */
    private void runHabitsAudit1315() {
        if (!FeatureFlags.aiEnabled) {
            FileLog.i("HabitsAudit skip ai-off");
            return;
        }
        android.content.SharedPreferences places =
                getSharedPreferences("flymebobo_places",
                        android.content.Context
                                .MODE_PRIVATE);
        if (places.getBoolean("habitsAudited1315",
                false)) {
            return;
        }
        if (mHabitsAuditRunning) return;
        mHabitsAuditRunning = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    android.content.SharedPreferences
                            aiPrefs = getSharedPreferences(
                                    "flymebobo_ai",
                                    android.content.Context
                                            .MODE_PRIVATE);
                    final String apiKey = AiKey.decrypt(
                            aiPrefs.getString("aiKey", ""));
                    final String apiBase = aiPrefs
                            .getString("aiBase",
                                    "https://api.deepseek.com");
                    final String apiModel = aiPrefs
                            .getString("aiModel",
                                    "deepseek-chat");
                    // 收集：记忆本习惯条目（去后缀的
                    // label＋当前小类＋次数）＋自学习点。
                    org.json.JSONObject mem =
                            AiMemory.load(
                                    NotificationService.this);
                    org.json.JSONArray habits =
                            mem.optJSONArray("habits");
                    java.util.List<org.json.JSONObject>
                            items = new java.util.ArrayList<>();
                    if (habits != null) {
                        for (int i = 0; i < habits.length();
                                i++) {
                            org.json.JSONObject h = habits
                                    .optJSONObject(i);
                            if (h == null) continue;
                            String full = h.optString(
                                    "text", "");
                            if (full.isEmpty()) continue;
                            org.json.JSONObject it =
                                    new org.json.JSONObject();
                            it.put("kind", "mem");
                            it.put("text", habitLabelOf(
                                    full));
                            it.put("full", full);
                            it.put("shopKey", h.optString(
                                    "shopKey", ""));
                            items.add(it);
                        }
                    }
                    java.util.List<org.json.JSONObject>
                            pts = SelfSupplement.allPoints(
                                    NotificationService.this);
                    for (org.json.JSONObject p : pts) {
                        org.json.JSONObject it =
                                new org.json.JSONObject();
                        it.put("kind", "point");
                        it.put("text", p.optString(
                                "text", ""));
                        it.put("id", p.optString("id", ""));
                        items.add(it);
                    }
                    if (items.isEmpty()) {
                        markHabitsAudited();
                        FileLog.i("HabitsAudit empty done");
                        return;
                    }
                    int kept = 0, dropped = 0,
                            rewritten = 0, merged = 0;
                    for (int from = 0; from < items.size();
                            from += 15) {
                        int to = Math.min(items.size(),
                                from + 15);
                        java.util.List<org.json.JSONObject>
                                batch = items.subList(
                                        from, to);
                        String prompt = buildAuditPrompt(
                                batch);
                        if (prompt.isEmpty()) {
                            FileLog.i("HabitsAudit prompt"
                                    + " empty");
                            return;
                        }
                        String out = aiChatOnce(
                                MultiApi.FN_ANALYSIS,
                                multiBase("analysis",
                                        apiBase),
                                multiKey("analysis",
                                        apiKey),
                                multiModel("analysis",
                                        apiModel),
                                prompt);
                        if (out == null) {
                            FileLog.i("HabitsAudit miss"
                                    + " no-reply batch="
                                    + from);
                            return;
                        }
                        org.json.JSONArray decisions =
                                parseDecisions(out);
                        if (decisions == null) {
                            FileLog.i("HabitsAudit bad json"
                                    + " batch=" + from);
                            return;
                        }
                        int[] r = applyAuditDecisions(
                                decisions);
                        kept += r[0];
                        dropped += r[1];
                        rewritten += r[2];
                        merged += r[3];
                    }
                    markHabitsAudited();
                    FileLog.i("HabitsAudit done checked="
                            + items.size() + " kept=" + kept
                            + " dropped=" + dropped
                            + " rewritten=" + rewritten
                            + " merged=" + merged);
                } catch (Throwable t) {
                    FileLog.i("HabitsAudit fail " + t);
                } finally {
                    mHabitsAuditRunning = false;
                    // v1316: 审计线程收尾后接上记忆统
                    // 一（迁移＋重分）；审计没跑成也
                    // 一样接上，不因审计失败卡住迁移。
                    try {
                        runUnifyMigrate1316();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }).start();
    }

    /** v1315: 习惯条目标题去后缀（「常买：X（已出
     * 现 N 次…）」→「X」；无后缀原样）。 */
    private String habitLabelOf(String full) {
        try {
            String t = full == null ? "" : full;
            if (t.startsWith("常买：")) {
                t = t.substring(3);
            } else if (t.startsWith("常点：")) {
                t = t.substring(3);
            } else if (t.startsWith("常用APP：")) {
                t = t.substring(5);
            } else if (t.startsWith("常用APP")) {
                t = t.substring(4);
            } else if (t.startsWith("常用")) {
                t = t.substring(2);
            }
            int cut = t.indexOf("（已出现");
            if (cut >= 0) t = t.substring(0, cut);
            return t.trim();
        } catch (Throwable th) {
            return full == null ? "" : full;
        }
    }

    /** v1315: 习惯条目去后缀（保留「常买：X」前
     * 半，供同标题合并比对）。 */
    private String habitTitleNoSuffix(String full) {
        try {
            String t = full == null ? "" : full;
            int cut = t.indexOf("（已出现");
            if (cut >= 0) t = t.substring(0, cut);
            return t.trim();
        } catch (Throwable th) {
            return full == null ? "" : full;
        }
    }

    /** v1315: 送检提示词组装（条目 JSON 数组 +
     * KEY_HABITS_AUDIT 默认词）。 */
    private String buildAuditPrompt(
            java.util.List<org.json.JSONObject> batch) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append(AiPrompts.get(this,
                    AiPrompts.KEY_HABITS_AUDIT,
                    AiPrompts.HABITS_AUDIT_DEFAULT));
            sb.append("\n条目如下（JSON 数组，每条有 "
                    + "text 原文标题、kind 类别（mem=记忆"
                    + "本习惯条目，point=自学习点））：\n");
            org.json.JSONArray arr =
                    new org.json.JSONArray();
            for (org.json.JSONObject o : batch) {
                org.json.JSONObject c =
                        new org.json.JSONObject();
                c.put("text", o.optString("text", ""));
                c.put("kind", o.optString("kind", ""));
                arr.put(c);
            }
            sb.append(arr.toString());
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** v1315: 送检判定落账——记忆本条目与自学习点
     * 各按回包改。返回 {kept, dropped, rewritten,
     * merged} 四数。同一干净标题撞车的记忆本条目
     * 合并成一条（次数相加、最近日期取最晚）。 */
    private int[] applyAuditDecisions(
            org.json.JSONArray decisions) {
        int kept = 0, dropped = 0, rewritten = 0,
                merged = 0;
        try {
            org.json.JSONObject mem = AiMemory.load(this);
            org.json.JSONArray habits =
                    mem.optJSONArray("habits");
            java.util.List<org.json.JSONObject> pts =
                    SelfSupplement.allPoints(this);
            boolean memChanged = false;
            boolean ptsChanged = false;
            for (int i = 0; i < decisions.length(); i++) {
                org.json.JSONObject d =
                        decisions.optJSONObject(i);
                if (d == null) continue;
                String text = d.optString("text", "");
                if (text.isEmpty()) continue;
                boolean keep = d.optBoolean("keep", false);
                String sub = d.optString("sub", "");
                String title = d.optString("title", "")
                        .trim();
                // 记忆本条目：按 label 匹配。
                if (habits != null) {
                    for (int j = habits.length() - 1;
                            j >= 0; j--) {
                        org.json.JSONObject h = habits
                                .optJSONObject(j);
                        if (h == null) continue;
                        String full = h.optString(
                                "text", "");
                        if (!text.equals(
                                habitLabelOf(full))) {
                            continue;
                        }
                        if (!keep || title.isEmpty()) {
                            XinyuEnh.noteCorrection(this,
                                    "habits", full,
                                    "（矫正后不再记这条）",
                                    "v1315 全量送检：AI 判"
                                            + "定清掉");
                            habits.remove(j);
                            memChanged = true;
                            dropped++;
                        } else {
                            String prefix = "常用APP"
                                    .equals(sub) ? "常用APP："
                                    : ("常买".equals(sub)
                                            || "常点"
                                                    .equals(sub)
                                            ? sub + "："
                                            : "常买：");
                            String nt = prefix + title;
                            if (!nt.equals(full)) {
                                XinyuEnh.noteCorrection(
                                        this, "habits",
                                        full, nt,
                                        "v1315 全量送检：AI "
                                                + "改标题为「"
                                                + title + "」");
                                h.put("text", nt);
                                if (h.has("sub")) {
                                    h.put("sub", "常用APP"
                                            .equals(sub)
                                            ? "常用APP"
                                            : prefix.replace(
                                                    "：", ""));
                                }
                                memChanged = true;
                                rewritten++;
                            } else {
                                kept++;
                            }
                        }
                    }
                }
                // 自学习点：按 text 匹配。
                for (int j = pts.size() - 1; j >= 0; j--) {
                    org.json.JSONObject p = pts.get(j);
                    if (p == null || !text.equals(
                            p.optString("text", ""))) {
                        continue;
                    }
                    if (!keep || title.isEmpty()) {
                        pts.remove(j);
                        ptsChanged = true;
                        dropped++;
                    } else {
                        String domain = d.optString(
                                "domain", "");
                        if (!"衣".equals(domain)
                                && !"食".equals(domain)
                                && !"住".equals(domain)
                                && !"行".equals(domain)
                                && !"娱乐".equals(domain)) {
                            domain = p.optString(
                                    "domain", "");
                        }
                        if (!title.equals(p.optString(
                                "text", ""))
                                || !sub.equals(p.optString(
                                        "sub", ""))) {
                            p.put("text", title);
                            if ("常买".equals(sub)
                                    || "常点".equals(sub)
                                    || "常听".equals(sub)
                                    || "常看".equals(sub)
                                    || "常玩".equals(sub)
                                    || "常用APP".equals(sub)) {
                                p.put("sub", sub);
                            }
                            if (!domain.isEmpty()) {
                                p.put("domain", domain);
                            }
                            ptsChanged = true;
                            rewritten++;
                        } else {
                            kept++;
                        }
                    }
                }
            }
            // 记忆本同标题合并（标题=前缀＋干净名，
            // 后缀次数相加、最近日期取最晚）。
            if (habits != null) {
                for (int i = habits.length() - 1;
                        i >= 0; i--) {
                    org.json.JSONObject a = habits
                            .optJSONObject(i);
                    if (a == null) continue;
                    String ta = habitTitleNoSuffix(
                            a.optString("text", ""));
                    if (ta.isEmpty()) continue;
                    for (int j = i - 1; j >= 0; j--) {
                        org.json.JSONObject b = habits
                                .optJSONObject(j);
                        if (b == null) continue;
                        if (!ta.equals(habitTitleNoSuffix(
                                b.optString("text", "")))) {
                            continue;
                        }
                        b.put("text", mergeHabitSuffix(
                                b.optString("text", ""),
                                a.optString("text", "")));
                        habits.remove(i);
                        memChanged = true;
                        merged++;
                        break;
                    }
                }
            }
            // 自学习点同文合并（证据相加、来源并集）。
            for (int i = pts.size() - 1; i >= 0; i--) {
                org.json.JSONObject a = pts.get(i);
                if (a == null) continue;
                for (int j = i - 1; j >= 0; j--) {
                    org.json.JSONObject b = pts.get(j);
                    if (b == null) continue;
                    if (!a.optString("text", "").equals(
                            b.optString("text", ""))) {
                        continue;
                    }
                    b.put("evidence",
                            b.optInt("evidence", 0)
                                    + a.optInt("evidence",
                                            0));
                    org.json.JSONArray sa =
                            b.optJSONArray("sources");
                    org.json.JSONArray sb =
                            a.optJSONArray("sources");
                    if (sa == null) {
                        sa = new org.json.JSONArray();
                    }
                    if (sb != null) {
                        for (int k = 0; k < sb.length();
                                k++) {
                            String s = sb.optString(k);
                            boolean has = false;
                            for (int m = 0;
                                    m < sa.length(); m++) {
                                if (s.equals(
                                        sa.optString(m))) {
                                    has = true;
                                    break;
                                }
                            }
                            if (!has) sa.put(s);
                        }
                    }
                    b.put("sources", sa);
                    if ("confirmed".equals(a.optString(
                            "status", ""))) {
                        b.put("status", "confirmed");
                    }
                    pts.remove(i);
                    ptsChanged = true;
                    merged++;
                    break;
                }
            }
            if (memChanged) AiMemory.save(this, mem);
            if (ptsChanged) {
                SelfSupplement.replacePoints(this, pts);
            }
        } catch (Throwable t) {
            FileLog.i("HabitsAudit apply fail " + t);
        }
        return new int[]{kept, dropped, rewritten,
                merged};
    }

    /** v1315: 两条同标题习惯后缀合并——「已出现
     * N 次」相加，最近日期取最晚（月/日数字比），
     * 约 N 天一买那段跟第一条走。 */
    private String mergeHabitSuffix(String a, String b) {
        try {
            int na = habitCountOf(a);
            int nb = habitCountOf(b);
            String dateA = habitDateOf(a);
            String dateB = habitDateOf(b);
            String date = laterHabitDate(dateA, dateB);
            String head = a;
            int cut = a.indexOf("（已出现");
            if (cut >= 0) head = a.substring(0, cut);
            StringBuilder sb = new StringBuilder(head);
            sb.append("（已出现 ").append(na + nb)
                    .append(" 次");
            if (!date.isEmpty()) {
                sb.append("，最近 ").append(date);
            }
            sb.append("）");
            return sb.toString();
        } catch (Throwable t) {
            return a;
        }
    }

    private int habitCountOf(String text) {
        try {
            java.util.regex.Matcher m =
                    java.util.regex.Pattern.compile(
                            "已出现\\s*(\\d+)\\s*次")
                            .matcher(text == null ? ""
                                    : text);
            if (m.find()) {
                return Integer.parseInt(m.group(1));
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private String habitDateOf(String text) {
        try {
            java.util.regex.Matcher m =
                    java.util.regex.Pattern.compile(
                            "最近\\s*(\\d+)月(\\d+)日")
                            .matcher(text == null ? ""
                                    : text);
            if (m.find()) return m.group(0)
                    .replace("最近", "").trim();
        } catch (Throwable ignored) {
        }
        return "";
    }

    private String laterHabitDate(String a, String b) {
        try {
            if (a.isEmpty()) return b;
            if (b.isEmpty()) return a;
            int[] pa = parseHabitDate(a);
            int[] pb = parseHabitDate(b);
            if (pa == null) return b;
            if (pb == null) return a;
            if (pb[0] > pa[0] || (pb[0] == pa[0]
                    && pb[1] > pa[1])) {
                return b;
            }
            return a;
        } catch (Throwable t) {
            return a;
        }
    }

    private int[] parseHabitDate(String d) {
        try {
            java.util.regex.Matcher m =
                    java.util.regex.Pattern.compile(
                            "(\\d+)月(\\d+)日")
                            .matcher(d == null ? "" : d);
            if (!m.find()) return null;
            return new int[]{
                    Integer.parseInt(m.group(1)),
                    Integer.parseInt(m.group(2))};
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1315: 全量送检完成落旗（places prefs，
     * habitsAudited1315）。 */
    private void markHabitsAudited() {
        try {
            getSharedPreferences("flymebobo_places",
                    android.content.Context.MODE_PRIVATE)
                    .edit().putBoolean("habitsAudited1315",
                            true).apply();
        } catch (Throwable ignored) {
        }
    }

    private volatile boolean mUnifyMigrateRunning = false;
    private volatile boolean mUnifyResplitRunning = false;

    /** v1316: 记忆统一入口——自学习点并进记忆本，
     * 再把旧记忆按八组重分（一次性）。审计线程正
     * 在跑时等它收尾（它 finally 里会接上这里）；
     * AI 关着时迁移照跑、重分等下次 AI 开着时。
     * 已迁过的直接走重分。 */
    private void runUnifyMigrate1316() {
        if (SelfSupplement.isMigrated1316(this)) {
            runUnifyResplit1316();
            return;
        }
        if (mHabitsAuditRunning || mUnifyMigrateRunning) {
            FileLog.i("Unify1316 migrate wait audit");
            return;
        }
        mUnifyMigrateRunning = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    int[] r = SelfSupplement
                            .migratePointsToMemory1316(
                                    NotificationService.this);
                    FileLog.i("Unify1316 migrate migrated="
                            + r[0] + " merged=" + r[1]
                            + " dropped=" + r[2]);
                    int[] s = XinyuEnh.stripSuffixes1316(
                            NotificationService.this);
                    FileLog.i("Unify1316 strip stripped="
                            + s[0] + " merged=" + s[1]);
                } catch (Throwable t) {
                    FileLog.i("Unify1316 migrate fail " + t);
                } finally {
                    mUnifyMigrateRunning = false;
                    runUnifyResplit1316();
                }
            }
        }).start();
    }

    /** v1316: 旧记忆按八组重分（一次性，wei
     * 2026-12-18 22:20 定：这个版本把旧的也送 AI
     * 那边确认一遍）——habits/places/daily 里还没
     * 有 ugroup 的条目，经分析通道送 AI 判定归属
     * （衣/食/住/行/娱乐/其他）与干净标题；已迁
     * 进来的自学习点带了 v1315 的 AI 判定域，不
     * 再重复送。无回复/坏 JSON 不落旗，下次启动
     * 再试。 */
    private void runUnifyResplit1316() {
        if (!FeatureFlags.aiEnabled) {
            FileLog.i("UnifyResplit skip ai-off");
            return;
        }
        android.content.SharedPreferences places =
                getSharedPreferences("flymebobo_places",
                        android.content.Context
                                .MODE_PRIVATE);
        if (places.getBoolean("unifyResplit1316",
                false)) {
            return;
        }
        if (mUnifyResplitRunning) return;
        mUnifyResplitRunning = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    XinyuEnh.stripSuffixes1316(
                            NotificationService.this);
                    android.content.SharedPreferences
                            aiPrefs = getSharedPreferences(
                                    "flymebobo_ai",
                                    android.content.Context
                                            .MODE_PRIVATE);
                    final String apiKey = AiKey.decrypt(
                            aiPrefs.getString("aiKey", ""));
                    final String apiBase = aiPrefs
                            .getString("aiBase",
                                    "https://api.deepseek.com");
                    final String apiModel = aiPrefs
                            .getString("aiModel",
                                    "deepseek-chat");
                    org.json.JSONObject mem =
                            AiMemory.load(
                                    NotificationService.this);
                    java.util.List<org.json.JSONObject>
                            items = new java.util.ArrayList<>();
                    String[] groups = {"habits", "places",
                            "daily"};
                    for (String g : groups) {
                        org.json.JSONArray arr =
                                mem.optJSONArray(g);
                        if (arr == null) continue;
                        for (int i = 0; i < arr.length();
                                i++) {
                            org.json.JSONObject e = arr
                                    .optJSONObject(i);
                            if (e == null) continue;
                            String text = e.optString(
                                    "text", "");
                            if (text.isEmpty()) continue;
                            org.json.JSONObject meta =
                                    XinyuEnh.metaOf(
                                            NotificationService.this,
                                            g, text);
                            if (meta != null && XinyuEnh
                                    .isValidUgroup(meta
                                            .optString(
                                                    "ugroup",
                                                    ""))) {
                                continue;
                            }
                            org.json.JSONObject it =
                                    new org.json.JSONObject();
                            it.put("group", g);
                            it.put("text", text);
                            it.put("sub", MemorySub
                                    .subOfText(g, text));
                            items.add(it);
                        }
                    }
                    if (items.isEmpty()) {
                        markUnifyResplit();
                        FileLog.i("UnifyResplit empty done");
                        return;
                    }
                    int checked = 0, kept = 0, dropped = 0,
                            rewritten = 0;
                    for (int from = 0; from < items.size();
                            from += 15) {
                        int to = Math.min(items.size(),
                                from + 15);
                        java.util.List<org.json.JSONObject>
                                batch = items.subList(
                                        from, to);
                        String prompt = buildUnifyPrompt(
                                batch);
                        if (prompt.isEmpty()) {
                            FileLog.i("UnifyResplit prompt"
                                    + " empty");
                            return;
                        }
                        String out = aiChatOnce(
                                MultiApi.FN_ANALYSIS,
                                multiBase("analysis",
                                        apiBase),
                                multiKey("analysis",
                                        apiKey),
                                multiModel("analysis",
                                        apiModel),
                                prompt);
                        if (out == null) {
                            FileLog.i("UnifyResplit miss"
                                    + " no-reply batch="
                                    + from);
                            return;
                        }
                        org.json.JSONArray decisions =
                                parseDecisions(out);
                        if (decisions == null) {
                            FileLog.i("UnifyResplit bad json"
                                    + " batch=" + from);
                            return;
                        }
                        int[] r = applyUnifyDecisions(
                                decisions);
                        checked += batch.size();
                        kept += r[0];
                        dropped += r[1];
                        rewritten += r[2];
                    }
                    XinyuEnh.stripSuffixes1316(
                            NotificationService.this);
                    markUnifyResplit();
                    FileLog.i("UnifyResplit done checked="
                            + checked + " kept=" + kept
                            + " dropped=" + dropped
                            + " rewritten=" + rewritten);
                } catch (Throwable t) {
                    FileLog.i("UnifyResplit fail " + t);
                } finally {
                    mUnifyResplitRunning = false;
                }
            }
        }).start();
    }

    /** v1316: 重分完成落旗（places prefs，
     * unifyResplit1316）。 */
    private void markUnifyResplit() {
        try {
            getSharedPreferences("flymebobo_places",
                    android.content.Context.MODE_PRIVATE)
                    .edit().putBoolean("unifyResplit1316",
                            true).apply();
        } catch (Throwable ignored) {
        }
    }

    /** v1316: 重分提示词组装（条目 JSON 数组 +
     * KEY_UNIFY_RESPLIT 默认词）。 */
    private String buildUnifyPrompt(
            java.util.List<org.json.JSONObject> batch) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append(AiPrompts.get(this,
                    AiPrompts.KEY_UNIFY_RESPLIT,
                    AiPrompts.UNIFY_RESPLIT_DEFAULT));
            sb.append("\n条目如下（JSON 数组，每条有 "
                    + "text 原文标题、group 原来所在组、"
                    + "sub 当前小类）：\n");
            org.json.JSONArray arr =
                    new org.json.JSONArray();
            for (org.json.JSONObject o : batch) {
                org.json.JSONObject c =
                        new org.json.JSONObject();
                c.put("text", o.optString("text", ""));
                c.put("group", o.optString("group", ""));
                c.put("sub", o.optString("sub", ""));
                arr.put(c);
            }
            sb.append(arr.toString());
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** v1316: 重分判定执行——按原文标题匹配条目。
     * 习惯条目：留的按 AI 的 sub＋干净标题重写
     * （常用APP 前缀「常用APP：」，其余「小类：」）、
     * 元数据记 ugroup；不留的摘掉（矫正留痕）。
     * 位置/日常条目：只记 ugroup、不改标题（地点
     * 与日常标题本来就是干净名字）；不留的摘掉。
     * 返回 {kept, dropped, rewritten}。 */
    private int[] applyUnifyDecisions(
            org.json.JSONArray decisions) {
        int kept = 0, dropped = 0, rewritten = 0;
        try {
            org.json.JSONObject mem = AiMemory.load(this);
            boolean memChanged = false;
            String[] groups = {"habits", "places", "daily"};
            for (int i = 0; i < decisions.length(); i++) {
                org.json.JSONObject d =
                        decisions.optJSONObject(i);
                if (d == null) continue;
                String text = d.optString("text", "");
                if (text.isEmpty()) continue;
                boolean keep = d.optBoolean("keep", false);
                String group = d.optString("group", "");
                String sub = d.optString("sub", "");
                String title = d.optString("title", "")
                        .trim();
                if (!XinyuEnh.isValidUgroup(group)) {
                    group = "其他";
                }
                for (String g : groups) {
                    org.json.JSONArray arr =
                            mem.optJSONArray(g);
                    if (arr == null) continue;
                    for (int j = arr.length() - 1;
                            j >= 0; j--) {
                        org.json.JSONObject e = arr
                                .optJSONObject(j);
                        if (e == null) continue;
                        String full = e.optString(
                                "text", "");
                        if (!text.equals(full)) continue;
                        if (!keep || ("habits".equals(g)
                                && title.isEmpty())) {
                            XinyuEnh.noteCorrection(this, g,
                                    full,
                                    "（矫正后不再记这条）",
                                    "v1316 记忆统一：AI 判定清掉");
                            XinyuEnh.removeMeta(this, g,
                                    full);
                            arr.remove(j);
                            memChanged = true;
                            dropped++;
                            continue;
                        }
                        String newText = full;
                        if ("habits".equals(g)) {
                            String s = sub;
                            if (s.isEmpty()) {
                                s = MemorySub.subOfText(g,
                                        full);
                            }
                            newText = XinyuEnh
                                    .canonicalHabitTitle(
                                            title, s);
                            if (newText.isEmpty()) {
                                newText = full;
                            }
                            if (!newText.equals(full)) {
                                XinyuEnh.noteCorrection(
                                        this, g, full,
                                        newText,
                                        "v1316 记忆统一：AI "
                                                + "改标题为「"
                                                + title + "」");
                                e.put("text", newText);
                                if (e.has("sub")
                                        && !s.isEmpty()) {
                                    e.put("sub", s);
                                }
                                memChanged = true;
                                rewritten++;
                            } else {
                                kept++;
                            }
                        } else {
                            kept++;
                        }
                        XinyuEnh.applyUnifyMeta(this, g,
                                full, newText, group);
                    }
                }
            }
            if (memChanged) AiMemory.save(this, mem);
        } catch (Throwable t) {
            FileLog.i("UnifyResplit apply fail " + t);
        }
        return new int[]{kept, dropped, rewritten};
    }

    /** v1231: 昨日线独立 prep——昨日流水/记忆更
     * 新/待办/回顾/周回顾只在这条线生成，结果回
     * DIGEST_REPORT 落卡不播报；与早报线各自线
     * 程、各自计数，只共用借道→API 通道口径。 */
    private void handleDigestPrep(
            android.content.Intent in) {
        AI_GEN_BUSY.incrementAndGet();
        DIGEST_GEN_BUSY.incrementAndGet();
        try {
            handleMorningPrepInner(in, true);
        } finally {
            DIGEST_GEN_BUSY.decrementAndGet();
            AI_GEN_BUSY.decrementAndGet();
        }
    }

    private void handleMorningPrepInner(
            android.content.Intent in,
            boolean digestLane) {
        android.content.Intent out =
                new android.content.Intent(
                        MorningReceiver
                                .ACTION_DIGEST_REPORT);
        out.putExtra("morningTest",
                in.getBooleanExtra("morningTest",
                        false));
        out.putExtra("digestTest",
                in.getBooleanExtra("digestTest",
                        false));
        out.putExtra("digestSilent",
                in.getBooleanExtra("digestSilent",
                        false));
        out.putExtra("outlookSpeak",
                in.getStringExtra("outlookSpeak"));
        out.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
        out.putExtra("line", in.getStringExtra("line"));
        out.putExtra("body", in.getStringExtra("body"));
        out.putExtra("dateStr",
                in.getStringExtra("dateStr"));
        out.putExtra("city", in.getStringExtra("city"));
        // v1246: 昨日回顾取消——digestHead/Text/
        // Chips/Stats 透传整段摘掉，只留 weekly。
        out.putExtra("weeklyHead",
                in.getStringExtra("weeklyHead"));
        out.putExtra("weeklyText",
                in.getStringExtra("weeklyText"));
        out.putExtra("weeklyStats",
                in.getStringExtra("weeklyStats"));
        // v1233 wei 定：早报不用新闻了——不取不念，
        // prep 只做 AI 富化（心语联网新鲜事开关与
        // 心语自身素材不受影响）。
        try {
            android.content.SharedPreferences aiPrefs =
                    getSharedPreferences("flymebobo_ai",
                            android.content.Context
                                    .MODE_PRIVATE);
            String apiKey = multiKey("xinyu", AiKey.decrypt(
                    aiPrefs.getString("aiKey", "")));
            boolean useAicy = aiFreeFirst(
                    MultiApi.FN_XINYU);
            if (useAicy || (apiKey != null
                    && !apiKey.isEmpty())) {
                String apiBase = multiBase("xinyu",
                        aiPrefs.getString("aiBase",
                                "https://api.deepseek.com"));
                String apiModel = multiModel("xinyu",
                        aiPrefs.getString("aiModel",
                                "deepseek-chat"));
                // v1315: 待办 AI 确认走分析通道——与
                // 上面心语通道并列解析，提示词与行
                // 为不动，只换通道。
                String apiKeyA = multiKey("analysis",
                        AiKey.decrypt(aiPrefs.getString(
                                "aiKey", "")));
                boolean useAicyA = aiFreeFirst(
                        MultiApi.FN_ANALYSIS);
                String apiBaseA = multiBase("analysis",
                        aiPrefs.getString("aiBase",
                                "https://api.deepseek.com"));
                String apiModelA = multiModel("analysis",
                        aiPrefs.getString("aiModel",
                                "deepseek-chat"));
                android.content.SharedPreferences feats =
                        getSharedPreferences(
                                "flymebobo_features",
                                android.content.Context
                                        .MODE_PRIVATE);
                String name = morningPersonaName();
                String who = name.isEmpty()
                        ? "贴身助理" : "「" + name + "」";
                String blob = in.getStringExtra("aiBlob");
                boolean wantMem = in.getBooleanExtra(
                        "wantMemory", false);
                boolean wantTodo = in.getBooleanExtra(
                        "wantTodo", false);
                // v1246: 昨日回顾取消——wantDigestAi/
                // digestHead/combined 一并摘掉，记忆更
                // 新不再合并回顾，只出记忆 + 待办。
                // v1231: 早报线只读记忆本作往前看素
                // 材（不更新，更新归昨日线）。
                org.json.JSONObject memObj =
                        wantMem
                                ? AiMemory.load(this)
                                : null;
                // v909: 本机事实补充（使用情况/日历/
                // 音乐/信息卡沉淀，全在本机统计成文字）
                // ——记忆更新、早报共用一段，与
                // placeFacts 并列拼进提示词。
                String memExtraFacts = "";
                if (wantMem
                        || in.getBooleanExtra(
                                "wantWeekly", false)) {
                    memExtraFacts = digestLane
                            ? MemoryFacts.extraFacts(
                                    this,
                                    in.getStringExtra(
                                            "yday"))
                            : MemoryFacts
                                    .extraFactsForward(
                                            this);
                }
                // 1) 记忆更新：只出记忆（+ 待办）。
                if (wantMem && blob != null
                        && !blob.isEmpty()) {
                    aiFastOverride.set(Boolean.FALSE);
                    String placeFacts = "";
                    String pn = in.getStringExtra(
                            "placeNow");
                    String hm = in.getStringExtra(
                            "homeText");
                    String wk = in.getStringExtra(
                            "workText");
                    if ((pn != null && !pn.isEmpty())
                            || (hm != null
                                    && !hm.isEmpty())
                            || (wk != null
                                    && !wk.isEmpty())) {
                        placeFacts = "\n补充事实："
                                + (pn != null && !pn.isEmpty()
                                        ? "用户现在大概在 "
                                                + pn + "；"
                                        : "")
                                + (hm != null && !hm.isEmpty()
                                        ? "学到的家在 " + hm
                                                + "（供参考）。"
                                        : "")
                                + (wk != null && !wk.isEmpty()
                                        ? "用户公司在 " + wk
                                                + "（供参考）。"
                                        : "");
                    }
                    String yday = in.getStringExtra("yday");
                    if (yday == null) {
                        yday = "";
                    }
                    String prompt = "你现在的记忆本"
                            + "（JSON）："
                            + memObj.toString()
                            + placeFacts
                            + memExtraFacts
                            + "\n昨天（" + yday
                            + "）的通知流水（应用｜标题｜"
                            + "正文）：\n" + blob
                            + "\n请输出一个新的完整 JSON："
                            + "{\"memory\":{\"pending\":"
                            + "[{\"text\":\"\",\"since\":"
                            + "\"yyyy-MM-dd\"}],"
                            + "\"people\":[],"
                            + "\"habits\":[],\"places\":[],"
                            + "\"daily\":[]}"
                            + ",\"forget\":[\"记错了的旧"
                            + "条目原文text\"]"
                            // v1315: 待办不再合进记忆更新这
                            // 一问——改走分析通道单独裁决
                            // （confirmTodosViaAnalysis），
                            // 记忆这问只出 memory/forget。
                            + ""
                            + "}。规矩："
                            + AiPrompts.get(this,
                                    AiPrompts.KEY_MEMORY,
                                    AiPrompts.MEMORY_DEFAULT)
                            + "新记的 since 填 " + yday
                            + "，老条目保留原 since。"
                            // v1315: 待办裁决词（KEY_TODO＋
                            // 暂定候选＋逐条裁决）搬进分析通
                            // 道那一问（confirmTodosViaAnalysis），
                            // 这里不再问待办。
                            + ""
                            + "铁规矩：验证码、校验码、取件码、取餐码、票号、座位、检票口、身份证、银行卡、密码不进记忆本任何一组，也不进待办原文；待办只摘有时间又有动作的事，广告、促销、群聊闲话不摘，拿不准 confidence 填 low；due 写原文里的时间说法，没有就空字符串，不许编时间。places 铁规矩（v1226 wei 定）：外卖/快递通知里的店名、商家名、收货地址不许进 places 常去地，常点的店记 habits 写成「常点某某家」；常去地只认补充事实里的位置采样与手动登记；places 里已有的店名/商家/收货地址是记错，走 forget 矫正移出、改记 habits。"
                            + "只输出 JSON。";
                    String r = morningAsk(useAicy, apiBase, apiKey, apiModel, who, prompt, "，只输出 JSON。");
                    if (r != null) {
                        try {
                            int l = r.indexOf('{');
                            int rr = r.lastIndexOf('}');
                            if (l >= 0 && rr > l) {
                                org.json.JSONObject o =
                                        new org.json.JSONObject(
                                                r.substring(l,
                                                        rr + 1));
                                org.json.JSONObject nm =
                                        o.optJSONObject(
                                                "memory");
                                if (nm != null) {
                                    // v1157（wei 定：记忆本
                                    // 不自动删除、除非矫
                                    // 正）：落盘前与旧账本
                                    // 对账——旧条目以旧对
                                    // 象原样打头（offWork/
                                    // shopKey 等本机键跟
                                    // 着保住），AI 新写的
                                    // 条目接在后面；旧条目
                                    // 唯一的去向是被 AI 明
                                    // 确列进 forget（记错
                                    // 了要矫正，逐条留
                                    // 痕）。原「每组截 8
                                    // 条」已废，条数无上限。
                                    org.json.JSONArray
                                            forgetArr =
                                            o.optJSONArray(
                                                    "forget");
                                    java.util.HashSet<String>
                                            forgetSet =
                                            new java.util
                                                    .HashSet<>();
                                    if (forgetArr != null) {
                                        for (int fi = 0;
                                                fi < forgetArr
                                                        .length();
                                                fi++) {
                                            String ft =
                                                    forgetArr
                                                    .optString(
                                                            fi,
                                                            "")
                                                    .trim();
                                            if (!ft.isEmpty()) {
                                                forgetSet.add(
                                                        ft);
                                            }
                                        }
                                    }
                                    int keptBack = 0;
                                    for (String k
                                            : AiMemory.KEYS) {
                                        org.json.JSONArray a =
                                                nm.optJSONArray(
                                                        k);
                                        if (a == null) {
                                            a = new org.json
                                                    .JSONArray();
                                        }
                                        java.util.HashSet
                                                <String>
                                                newTexts =
                                                new java.util
                                                        .HashSet<>();
                                        for (int i = 0;
                                                i < a.length();
                                                i++) {
                                            org.json.JSONObject
                                                    e = a
                                                    .optJSONObject(
                                                            i);
                                            if (e != null) {
                                                newTexts.add(
                                                        e.optString(
                                                                "text",
                                                                ""));
                                            }
                                        }
                                        org.json.JSONArray
                                                merged =
                                                new org.json
                                                        .JSONArray();
                                        org.json.JSONArray
                                                old = memObj
                                                == null ? null
                                                : memObj
                                                        .optJSONArray(
                                                                k);
                                        java.util.HashSet
                                                <String>
                                                oldTexts =
                                                new java.util
                                                        .HashSet<>();
                                        if (old != null) {
                                            for (int i = 0;
                                                    i < old
                                                            .length();
                                                    i++) {
                                                org.json.JSONObject
                                                        e = old
                                                        .optJSONObject(
                                                                i);
                                                if (e == null) {
                                                    continue;
                                                }
                                                String t =
                                                        e.optString(
                                                                "text",
                                                                "");
                                                oldTexts.add(
                                                        t);
                                                if (forgetSet
                                                        .contains(
                                                                t)) {
                                                    FileLog.i(
                                                            "Memory corrected forget group="
                                                            + k
                                                            + " text="
                                                            + t);
                                                    // v1202:
                                                    // 矫正留痕
                                                    // （旧→新
                                                    // 展开可见）。
                                                    XinyuEnh.noteCorrection(
                                                            this,
                                                            k, t,
                                                            "（矫正后不再记这条）",
                                                            "记忆整理时新证据推翻旧记");
                                                    continue;
                                                }
                                                // v1202: 暂定
                                                // 条目被再次
                                                // 确认，观察
                                                // +1 攒转正。
                                                if (newTexts
                                                        .contains(t)
                                                        && XinyuEnh.isTentative(
                                                                this,
                                                                k, t)) {
                                                    XinyuEnh.noteLearned(
                                                            this, k,
                                                            t, "AI 整理（通知/日程等素材）");
                                                }
                                                merged.put(
                                                        e);
                                                if (!newTexts
                                                        .contains(
                                                                t)) {
                                                    keptBack++;
                                                }
                                            }
                                        }
                                        for (int i = 0;
                                                i < a.length();
                                                i++) {
                                            org.json.JSONObject
                                                    e = a
                                                    .optJSONObject(
                                                            i);
                                            if (e != null
                                                    && !oldTexts
                                                            .contains(
                                                                    e.optString(
                                                                            "text",
                                                                            ""))) {
                                                String nt = e
                                                        .optString(
                                                                "text",
                                                                "");
                                                // v1202:
                                                // 删过不学
                                                // 回；新学
                                                // 先暂定观
                                                // 察。
                                                if (XinyuPeopleTodo
                                                        .sensitive(nt)) {
                                                    FileLog.i(
                                                            "Memory sensitive blocked group="
                                                            + k);
                                                    continue;
                                                }
                                                if (XinyuEnh.isDeletedMem(
                                                        this, k,
                                                        nt)) {
                                                    FileLog.i(
                                                            "Memory relearn blocked group="
                                                            + k);
                                                    continue;
                                                }
                                                merged.put(
                                                        e);
                                                XinyuEnh.noteLearned(
                                                        this, k,
                                                        nt,
                                                        "AI 整理（通知/日程等素材）");
                                                // v1323: 早报记忆更
                                                // 新接线——AI 回包条目
                                                // 带的 group（八组之
                                                // 一）同时写进元数据
                                                // ugroup，展示分组读
                                                // 的就是它；只接新条
                                                // 目，老条目沿用已有
                                                // ugroup/派生。
                                                String ug1323 = e
                                                        .optString(
                                                                "group",
                                                                "");
                                                if (("habits"
                                                        .equals(k)
                                                        || "places"
                                                        .equals(k)
                                                        || "daily"
                                                        .equals(k))
                                                        && XinyuEnh
                                                        .isValidUgroup(
                                                                ug1323)) {
                                                    XinyuEnh
                                                            .setUgroup(
                                                                    this,
                                                                    k,
                                                                    nt,
                                                                    ug1323);
                                                }
                                            }
                                        }
                                        nm.put(k, merged);
                                    }
                                    AiMemory.save(this, nm);
                                    memObj = nm;
                                    FileLog.i("Morning memory updated"
                                            + " keptBack="
                                            + keptBack
                                            + " forget="
                                            + forgetSet.size());
                                }
                                // v1315: 待办裁决不在这一问
                                // 的回包里取了——改走分析通道
                                // 单独一问（下面 confirmTodos
                                // ViaAnalysis），这里只落记忆。
                            }
                        } catch (Throwable t) {
                            FileLog.i("Morning memory parse fail");
                        }
                    }
                }
                // v1248: 早报按小类取数（日常五档、
                // 待办·今天/取件、位置·公司、按人·家
                // 人、习惯·常点），只认已转正条目；
                // 金额与暂定待办不进早报素材。记忆更
                // 新（wantMem）仍走原全文，不受影响。
                String memText = memObj != null
                        ? AiMemory.promptText(memObj)
                        : "";
                // v1315: 待办 AI 确认（分析通道）——
                // 开了记忆本时也在这里单独裁决（不
                // 再合进记忆更新那一问）。
                if (wantTodo && wantMem && blob != null
                        && !blob.isEmpty()) {
                    confirmTodosViaAnalysis(blob,
                            in.getStringExtra("yday"), who,
                            useAicyA, apiBaseA, apiKeyA,
                            apiModelA);
                }
                // 1.5) 待办单独摘（没开记忆本时）。
                if (wantTodo && !wantMem && blob != null
                        && !blob.isEmpty()) {
                    aiFastOverride.set(Boolean.FALSE);
                    String tp = "下面是昨天的通知流水（应"
                            + "用｜标题｜正文）：\n" + blob
                            + "\n只输出 JSON：{\"todos\":"
                            + "[{\"text\":\"要办的事\",\"due\":\"原文时间说法\",\"person\":\"相关的人\",\"source\":\"哪条通知\",\"sourceText\":\"原话\",\"confidence\":\"high/low\"}],\"notTodos\":[\"不是待办的候选标题原文\"]}"
                            + "。只摘有时间又有动作的事（取件、开会、答应回电、缴费），广告、促销、群聊闲话不摘；拿不准 confidence 填 low；验证码、取件码、票号不进原文。最多 4 条，没有给空数组。"
                            + "本地暂定的待办候选：" + tentativeList(this)
                            + "。请逐条裁决：确实是待办的放进 todos，不是待办的放进 notTodos，拿不准的两个都不放。";
                    // v1315: 待办确认改走分析通道（提示
                    // 词与行为不动，只换通道）。
                    String tr = morningAskAnalysis(useAicyA,
                            apiBaseA, apiKeyA, apiModelA, who,
                            tp, "，只输出 JSON。");
                    if (tr != null) {
                        try {
                            int l = tr.indexOf('{');
                            int rr = tr.lastIndexOf('}');
                            if (l >= 0 && rr > l) {
                                org.json.JSONObject tro =
                                        new org.json.JSONObject(
                                                tr.substring(l,
                                                        rr + 1));
                                org.json.JSONArray tdArr =
                                        tro.optJSONArray(
                                                "todos");
                                mergeTodos(tdArr,
                                        in.getStringExtra(
                                                "yday"), true);
                                applyNotTodos(
                                        tro.optJSONArray(
                                                "notTodos"));
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
                // 2.4) 昨日回顾（v1262 恢复）：AI 写成
                // 人话（原提示词 KEY_DIGEST、昨日流
                // 水取数），落 yesterday_speak.txt 供
                // 首页周结卡读；只生成＋落账，不上面
                // 板、不播报（落盘见 BubbleWindow.
                // onDigestReport）。
                if (in.getBooleanExtra("wantDigest",
                        false)) {
                    if (blob != null && !blob.isEmpty()) {
                        aiFastOverride.set(Boolean.FALSE);
                        String yday = in.getStringExtra(
                                "yday");
                        if (yday == null) {
                            yday = "";
                        }
                        String dp = "昨天（" + yday
                                + "）的通知流水（应用｜标题｜"
                                + "正文）：\n" + blob
                                + (memText.isEmpty() ? ""
                                        : "\n你的记忆本：\n"
                                                + memText
                                                + "\n")
                                + memExtraFacts
                                + "\n请以" + who
                                + "的身份输出 JSON："
                                + "{\"digest\":\"昨日回顾\"}"
                                + "。"
                                + withPersonaName(AiPrompts.get(
                                        this,
                                        AiPrompts.KEY_DIGEST,
                                        AiPrompts.DIGEST_DEFAULT))
                                + "只输出 JSON。";
                        String dr = morningAsk(useAicy,
                                apiBase, apiKey, apiModel,
                                who, dp, "，只输出 JSON。");
                        if (dr != null) {
                            try {
                                int l = dr.indexOf('{');
                                int rr = dr.lastIndexOf('}');
                                if (l >= 0 && rr > l) {
                                    String dv =
                                            new org.json
                                                    .JSONObject(
                                                    dr.substring(
                                                            l,
                                                            rr + 1))
                                                    .optString(
                                                            "digest",
                                                            "");
                                    if (!dv.isEmpty()) {
                                        out.putExtra(
                                                "digestText",
                                                dv);
                                        FileLog.i("Morning ai digest ok");
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }
                // 2.5) 每周回顾（周一）：AI 写成人话。
                if (in.getBooleanExtra("wantWeekly",
                        false)) {
                    String wBlob = in.getStringExtra(
                            "weeklyBlob");
                    if (wBlob != null && !wBlob.isEmpty()) {
                        aiFastOverride.set(Boolean.FALSE);
                        String wp = "上周的通知统计："
                                + in.getStringExtra(
                                        "weeklyText")
                                + "\n上周通知流水采样：\n"
                                + wBlob
                                + (memText.isEmpty() ? ""
                                        : "\n你的记忆本：\n"
                                                + memText
                                                + "\n")
                                + memExtraFacts
                                + "\n请以" + who
                                + "的身份输出 JSON："
                                + "{\"weekly\":\"上周小结\"}"
                                + "。"
                                + withPersonaName(AiPrompts.get(
                                        this,
                                        AiPrompts.KEY_WEEKLY,
                                        AiPrompts.WEEKLY_DEFAULT))
                                + "只输出 JSON。";
                        String wr = morningAsk(useAicy, apiBase, apiKey, apiModel, who, wp, "，只输出 JSON。");
                        if (wr != null) {
                            try {
                                int l = wr.indexOf('{');
                                int rr = wr.lastIndexOf('}');
                                if (l >= 0 && rr > l) {
                                    String wv =
                                            new org.json
                                                    .JSONObject(
                                                    wr.substring(
                                                            l,
                                                            rr + 1))
                                                    .optString(
                                                            "weekly",
                                                            "");
                                    if (!wv.isEmpty()) {
                                        out.putExtra(
                                                "weeklyText",
                                                wv);
                                        FileLog.i("Morning ai weekly ok");
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }
            }
        } catch (Throwable t) {
            FileLog.i("Morning prep fail " + t);
        } finally {
            aiFastOverride.remove();
        }
        // v1099: 恶劣天气预警句并入早报正文——规则
        // 版 body 已由 MorningReceiver 缀过（含了
        // 就不重复）；AI 正文整段替换掉 body 时原
        // 句会丢，这里按同一位置（第一句之后）补
        // 回。账本无有效预警时一字不动。
        try {
            String sevWx = SevereWx.currentAlert(this);
            String bNow = out.getStringExtra("body");
            if (!sevWx.isEmpty() && bNow != null
                    && !bNow.contains(sevWx)) {
                int dot = bNow.indexOf('。');
                out.putExtra("body", dot >= 0
                        ? bNow.substring(0, dot + 1)
                                + sevWx
                                + bNow.substring(dot + 1)
                        : bNow + sevWx);
            }
        } catch (Throwable ignored) {
        }
        sendBroadcast(out);
    }

    // ------------------------------------------------------------
    // v928: Agent 换供血配置推送 + 借识图等待槽。
    // 与借道同路：NS 把当前设置整包广播给 Aicy
    // 进程（SWAPCFG），Aicy 装好后发 SWAPREQ 索
    // 取；两个 prefs 文件任一变更立即重推。Key
    // 只在广播内存里过一手，不落盘、不进日志
    // （日志只记 keyLen）。
    // ------------------------------------------------------------

    private final java.util.concurrent.ConcurrentHashMap<
            String, Object[]> aicyVisionPending =
            new java.util.concurrent.ConcurrentHashMap<>();
    private boolean agentSwapPusherReady = false;
    // v932: FeatureFlags.load 已在本进程跑过——此后
    // pushAgentSwapConfig 以 NS 内存活值为准（内存
    // 还没灌初值时才退回镜像→prefs 链）。
    private boolean agentSwapFlagsLoaded = false;
    private android.content.SharedPreferences
            .OnSharedPreferenceChangeListener
            agentSwapPrefsListener;

    private synchronized void ensureAgentSwapPusher() {
        if (agentSwapPusherReady) {
            return;
        }
        agentSwapPusherReady = true;
        try {
            BroadcastReceiver rcv = new BroadcastReceiver() {
                @Override
                public void onReceive(Context ctx,
                        Intent it) {
                    if (it == null
                            || it.getAction() == null) {
                        return;
                    }
                    if (AicyBorrow.ACTION_AICY_LOG
                            .equals(it.getAction())) {
                        // v931: Aicy 侧 SwapLog 的统一日志
                        // 口——原样落进 NS 侧 FileLog，此前
                        // 两份可导出日志里都收不到 SWAP2
                        // 行、线上无处可查。
                        String msg = it.getStringExtra(
                                "msg");
                        if (msg != null) {
                            FileLog.i(msg);
                            // v960: 供血灯的被动见证摘录
                            // （只摘现成日志行落盘，不发
                            // 任何请求；失败不影响中继）。
                            SupplyWitness.noteLine(
                                    NotificationService.this,
                                    msg);
                            // v1023: 借道体检的供血/换
                            // 脑真跑见证摘录（同一喂入
                            // 口，只摘 fork OK / VERIFY
                            // -OK 两类行）。
                            BorrowHealth.noteLine(
                                    NotificationService.this,
                                    msg);
                        }
                        return;
                    }
                    if (AicyBorrow.ACTION_AICY_SWAPREQ
                            .equals(it.getAction())) {
                        pushAgentSwapConfig();
                        return;
                    }
                    if (PowerStats.ACTION_STATS
                            .equals(it.getAction())) {
                        // v1022: 功耗统计跨进程中继——
                        // SystemUI 等进程对共享文件路
                        // 全被 SELinux 挡，它们的增量整
                        // 行广播来此，并进本进程计数后
                        // 走 App 进程的文件路落盘。
                        PowerStats.addRemoteLine(
                                it.getStringExtra(
                                        "line"));
                        return;
                    }
                    if (ACTION_OVERVIEW_RELAY
                            .equals(it.getAction())) {
                        // v1102: overview 锚点中继——
                        // SystemUI 侧的 Scene overview
                        // 进出锚、启动器侧的状态机钩子
                        // 发现结果，都在本进程落一行
                        // 中继（见 ACTION_OVERVIEW_
                        // RELAY 常量注释）。只转记事
                        // 件/来源/原始状态名，不碰任何
                        // 显隐状态（状态归 SystemUI
                        // 侧场景引擎，本处只是眼睛）。
                        String kind = it.getStringExtra(
                                "kind");
                        if ("sm".equals(kind)) {
                            String armed =
                                    it.getStringExtra(
                                            "armed");
                            FileLog.i("OverviewSM relay"
                                    + " armed="
                                    + (armed != null
                                            ? armed
                                            : "unknown"));
                        } else {
                            String dir = it.getStringExtra(
                                    "dir");
                            String via = it.getStringExtra(
                                    "via");
                            String state =
                                    it.getStringExtra(
                                            "state");
                            FileLog.i("Scene overview"
                                    + " relay "
                                    + (dir != null
                                            ? dir : "?")
                                    + " via="
                                    + (via != null
                                            ? via : "?")
                                    + (state != null
                                            && state.length()
                                                    > 0
                                            ? " state="
                                                    + state
                                            : ""));
                        }
                        return;
                    }
                    if (ACTION_FONTSHADE_RELAY
                            .equals(it.getAction())) {
                        // v1118: 字体判定回执——整行由
                        // 面板侧适配器拼好（锚头
                        // 「FontShade relay」在行内），
                        // 本处只落盘，不解析不改状态。
                        String line =
                                it.getStringExtra("line");
                        if (line != null) {
                            FileLog.i(line);
                        }
                        return;
                    }
                    if (ACTION_SCENE_RELAY
                            .equals(it.getAction())) {
                        // v1192: 场景回执——整行由
                        // SystemUI 侧守卫 / 场景门拼好
                        // （锚头「SceneRelay」在行内），
                        // 本处只落盘，不解析不改状态
                        // （状态归 SystemUI 侧场景引
                        // 擎，本处只是眼睛）。
                        String line =
                                it.getStringExtra("line");
                        if (line != null) {
                            FileLog.i(line);
                        }
                        return;
                    }
                    if (VoiceAnnouncer.ACTION_VERDICT_SNAP
                            .equals(it.getAction())) {
                        // v1176: 「最近判定」快照中继
                        // ——SystemUI 侧写点跨进程写
                        // 文件三度实证不通，改把组好
                        // 的字段广播来此、由 App 进
                        // 程落内部 files 目录（详见
                        // VoiceAnnouncer 快照头注）。
                        // 只带判定数字/尾段字符串，
                        // 不带任何敏感物。
                        android.os.Bundle b =
                                it.getBundleExtra(
                                        "snap");
                        if (b != null) {
                            java.util.LinkedHashMap<
                                    String, String> m =
                                    new java.util
                                            .LinkedHashMap<>();
                            for (String k
                                    : b.keySet()) {
                                Object v = b.get(k);
                                if (v != null) {
                                    m.put(k,
                                            String
                                                    .valueOf(
                                                            v));
                                }
                            }
                            VoiceAnnouncer
                                    .persistVerdictSnap(
                                            NotificationService
                                                    .this,
                                            m);
                        }
                        return;
                    }
                    if (AicyBorrow.ACTION_AICY_VISION_REPLY
                            .equals(it.getAction())) {
                        String id = it.getStringExtra("id");
                        if (id == null) {
                            return;
                        }
                        Object[] slot =
                                aicyVisionPending.get(id);
                        if (slot == null) {
                            return;
                        }
                        if (slot[1] == null
                                && slot[2] == null) {
                            slot[1] = it.getStringExtra(
                                    "text");
                            slot[2] = it.getStringExtra(
                                    "err");
                        }
                        ((java.util.concurrent
                                .CountDownLatch) slot[0])
                                .countDown();
                    }
                }
            };
            IntentFilter f = new IntentFilter();
            f.addAction(AicyBorrow.ACTION_AICY_LOG);
            f.addAction(AicyBorrow.ACTION_AICY_SWAPREQ);
            f.addAction(AicyBorrow.ACTION_AICY_VISION_REPLY);
            f.addAction(PowerStats.ACTION_STATS);
            // v1102: overview 锚点中继（SystemUI/启动
            // 器 → 本进程落 FileLog）。
            f.addAction(ACTION_OVERVIEW_RELAY);
            // v1118: 字体判定回执中继（SystemUI → 本
            // 进程落 FileLog）。
            f.addAction(ACTION_FONTSHADE_RELAY);
            // v1192: 场景回执中继（SystemUI → 本进程
            // 落 FileLog）。
            f.addAction(ACTION_SCENE_RELAY);
            // v1176: 「最近判定」快照中继（SystemUI 写
            // 点 → 本进程落内部目录）。
            f.addAction(
                    VoiceAnnouncer.ACTION_VERDICT_SNAP);
            try {
                Context.class.getMethod("registerReceiver",
                        BroadcastReceiver.class,
                        IntentFilter.class, Integer.TYPE)
                        .invoke(this, rcv, f, 2);
            } catch (Throwable t) {
                registerReceiver(rcv, f);
            }
        } catch (Throwable t) {
            FileLog.i("AgentSwap pusher register fail "
                    + t);
        }
        try {
            android.content.SharedPreferences
                    .OnSharedPreferenceChangeListener l =
                    new android.content.SharedPreferences
                            .OnSharedPreferenceChangeListener() {
                        @Override
                        public void onSharedPreferenceChanged(
                                SharedPreferences sp,
                                String k) {
                            pushAgentSwapConfig();
                        }
                    };
            getSharedPreferences("flymebobo_features", 0)
                    .registerOnSharedPreferenceChangeListener(
                            l);
            getSharedPreferences("flymebobo_ai", 0)
                    .registerOnSharedPreferenceChangeListener(
                            l);
            // 监听器是弱引用持有——挂实例字段保活。
            agentSwapPrefsListener = l;
        } catch (Throwable t) {
            FileLog.i("AgentSwap prefs listener fail "
                    + t);
        }
        pushAgentSwapConfig();
    }


    // v1200: 多 API 功能解析——功能行选的卡＋模型
    // 为源头；未选/卡未就绪回旧投影值并具名日志，
    // 不偷偷指默认卡。免费借道不通时既有漏斗回退
    // 到这里解析出的自选配置。
    private String multiBase(String fn, String fb) {
        MultiApi.Resolved r = MultiApi.resolve(this, fn);
        if (r != null && r.ready()) {
            return r.card.effectiveBase();
        }
        if (r == null) {
            FileLog.i("MultiApi fn=" + fn
                    + " unselected fallback=legacy");
        }
        return fb;
    }

    private String multiKey(String fn, String fb) {
        MultiApi.Resolved r = MultiApi.resolve(this, fn);
        if (r != null && r.ready()) {
            return r.card.key();
        }
        return fb;
    }

    private String multiModel(String fn, String fb) {
        MultiApi.Resolved r = MultiApi.resolve(this, fn);
        if (r != null && r.ready()
                && !r.model.isEmpty()) {
            return r.model;
        }
        return fb;
    }

    /** v928: 整包推送当前供血配置给 Aicy 进程。 */
    private void pushAgentSwapConfig() {
        try {
            SharedPreferences features =
                    getSharedPreferences(
                            "flymebobo_features", 0);
            SharedPreferences ai = getSharedPreferences(
                    "flymebobo_ai", 0);
            // v932: enabled/mode 以 FeatureFlags 的 NS
            // 内存活值为准——load 的 fileOrPrefs 初值打
            // 底、FEATURE_TOGGLE 广播实时更新（agentSwap
            // 走 FeatureFlags.set、agentSwapMode 走接收
            // 器里的 show extra，见 onListenerConnected）。
            // v931 改读镜像仍恒 false 的根源：agentSwap
            // 从没进镜像（写镜像进程的 prefs 快照里缺这
            // 个键、fileFeature 恒 null），退回的还是 NS
            // 旧 prefs 缓存。内存还没 load 过（本进程刚
            // 起、赶在 load 前的首推）才退回 v931 的
            // 镜像→prefs 链。
            boolean enabled;
            String mode;
            // v955: 机器人开关同包推送（门控第二位，
            // 取值口径与 enabled/mode 完全同路）。
            boolean robotTool;
            // v956: 机器人换供血两位同包推送（开关 +
            // 免费/自费档，取值口径与 enabled/mode 完
            // 全同路——内存活值优先、未 load 时镜像→
            // prefs）；与 aicyRobotTool 互不从属。
            boolean brainSwap;
            String brainMode;
            if (agentSwapFlagsLoaded) {
                enabled = FeatureFlags.agentSwap;
                mode = FeatureFlags.agentSwapMode;
                robotTool = FeatureFlags.agentRobotTool;
                brainSwap = FeatureFlags.robotBrainSwap;
                brainMode = FeatureFlags.robotBrainMode;
            } else {
                Boolean swapFile = SettingsStore
                        .fileFeature("agentSwap");
                enabled = swapFile != null
                        ? swapFile.booleanValue()
                        : features.getBoolean(
                                "agentSwap", false);
                mode = SettingsStore
                        .fileFeatureString("agentSwapMode");
                if (mode == null) {
                    mode = features.getString(
                            "agentSwapMode", "free");
                }
                Boolean robotFile = SettingsStore
                        .fileFeature("aicyRobotTool");
                robotTool = robotFile != null
                        ? robotFile.booleanValue()
                        : features.getBoolean(
                                "aicyRobotTool", false);
                Boolean brainFile = SettingsStore
                        .fileFeature("robotBrainSwap");
                brainSwap = brainFile != null
                        ? brainFile.booleanValue()
                        : features.getBoolean(
                                "robotBrainSwap", false);
                brainMode = SettingsStore
                        .fileFeatureString("robotBrainMode");
                if (brainMode == null) {
                    brainMode = features.getString(
                            "robotBrainMode", "free");
                }
            }
            if (!"key".equals(mode)) {
                mode = "free";
            }
            if (!"paid".equals(brainMode)) {
                brainMode = "free";
            }
            // v1200: 超级 Aicy/任务机器人是功能行，
            // 借道也自选 API＋模型——推送取各自指派。
            String key = multiKey(MultiApi.FN_AICY,
                    AiKey.decrypt(
                            ai.getString("aiKey", "")));
            String base = multiBase(MultiApi.FN_AICY,
                    ai.getString("aiBase",
                            "https://api.siliconflow.cn/v1"));
            String model = multiModel(MultiApi.FN_AICY,
                    ai.getString("aiModel",
                            "deepseek-chat"));
            FileLog.i("MultiApi borrow-model fn=aicy"
                    + " model=" + model
                    + " receipt=pushed-pending-verify"
                    + "（模型生效/被忽略回默认待实测）");
            // v956: 自费腿的视觉模型口径（v795 既有
            // 口径：优先 aiManualModel、空回退
            // aiModel）——不新开第二个模型字段。
            String visionModel = multiModel(
                    MultiApi.FN_ROBOT, ai.getString(
                            "aiManualModel", ""));
            FileLog.i("MultiApi borrow-model fn=robot"
                    + " model=" + visionModel
                    + " receipt=pushed-pending-verify"
                    + "（模型生效/被忽略回默认待实测）");
            if (visionModel == null
                    || visionModel.trim().isEmpty()) {
                visionModel = model == null ? ""
                        : model;
            } else {
                visionModel = visionModel.trim();
            }
            Intent it = new Intent(
                    AicyBorrow.ACTION_AICY_SWAPCFG);
            it.setPackage("com.meizu.voiceassistant");
            it.putExtra("enabled", enabled);
            it.putExtra("mode", mode);
            it.putExtra("key", key == null ? "" : key);
            it.putExtra("base", base == null ? "" : base);
            it.putExtra("model",
                    model == null ? "" : model);
            it.putExtra("robotTool", robotTool);
            it.putExtra("brainSwap", brainSwap);
            it.putExtra("brainMode", brainMode);
            it.putExtra("visionModel", visionModel);
            sendBroadcast(it);
            // v956: 同份配置给 taskagent 进程一份
            // （PredictBrain 的 BRAIN_CFG，volatile：
            // 机器人进程重启后靠下一次整包推送补达；
            // 其镜像兜底在 install 时读文件）。
            try {
                Intent bc = new Intent(
                        AicyBorrow.ACTION_BRAIN_CFG);
                bc.setPackage("com.flyme.ai.taskagent");
                bc.putExtra("enabled", brainSwap);
                bc.putExtra("mode", brainMode);
                // 录像开关无设置 UI（v956 默认关）：
                // 只认镜像键 robotBrainRec（手动置真
                // 才开），缺省关。
                Boolean recFile = SettingsStore
                        .fileFeature("robotBrainRec");
                bc.putExtra("rec", recFile != null
                        && recFile.booleanValue());
                sendBroadcast(bc);
            } catch (Throwable ignored) {
            }
            FileLog.i("AgentSwap cfg push enabled="
                    + enabled + " mode=" + mode
                    + " keyLen="
                    + (key == null ? 0 : key.length())
                    + " model=" + model
                    + " robotTool=" + robotTool
                    + " brainSwap=" + brainSwap
                    + " brainMode=" + brainMode
                    + " visionModel=" + visionModel);
        } catch (Throwable t) {
            FileLog.i("AgentSwap cfg push fail " + t);
        }
    }

    /**
     * v928: 借 Aicy 多模态识图。图字节随广播直达
     * Aicy 主进程（data_url 在那边组装、流式收流
     * 拼正文），回包经 VISION_REPLY 落槽。awaitSec
     * 到点没回 -> null，上层回退 BYOK；Aicy 不在
     * 时先 ping 秒判，不白等满程。
     */
    private String aicyVisionBorrowTimed(String system,
            String user, byte[] img, long awaitSec) {
        ensureAgentSwapPusher();
        if (!aicyPing()) {
            // v1006: 同文字腿——先无脸唤醒+等就绪
            // 一次，仍不通才按原口径跳过回退 BYOK。
            if (!borrowWakeAndReady("vision")) {
                FileLog.i("Pick image borrow skip"
                        + " (aicy not alive)");
                // v1023: 没发出去不算调用（与功耗同
                // 口径），只给体检簿留失败原因。
                BorrowHealth.noteFailReason(this,
                        BorrowHealth.CODE_WAKE,
                        "vision not alive");
                return null;
            }
        }
        String id = "vis-" + java.util.UUID.randomUUID();
        Object[] slot = new Object[]{
                new java.util.concurrent.CountDownLatch(1),
                null, null};
        aicyVisionPending.put(id, slot);
        try {
            Intent it = new Intent(
                    AicyBorrow.ACTION_AICY_VISION_ASK);
            it.setPackage("com.meizu.voiceassistant");
            it.putExtra("id", id);
            it.putExtra("system", system);
            it.putExtra("user", user);
            it.putExtra("img", img);
            // v1019: 功耗统计——识图 ASK 真发出去才
            // 记借道一次。
            PowerStats.noteAiBorrow();
            sendBroadcast(it);
            FileLog.i("Pick image borrow ask bytes="
                    + (img == null ? 0 : img.length));
            boolean done = ((java.util.concurrent
                    .CountDownLatch) slot[0]).await(
                    awaitSec,
                    java.util.concurrent.TimeUnit.SECONDS);
            if (!done) {
                FileLog.i("Pick image borrow timeout "
                        + awaitSec + "s -> fallback");
                BorrowHealth.noteAskFail(this,
                        BorrowHealth.CODE_TIMEOUT,
                        "vision timeout " + awaitSec + "s");
                return null;
            }
            String text = (String) slot[1];
            if (text == null || text.trim().isEmpty()) {
                FileLog.i("Pick image borrow fail err="
                        + slot[2]);
                BorrowHealth.noteAskFail(this,
                        BorrowHealth.mapErr(
                                (String) slot[2]),
                        (String) slot[2]);
                return null;
            }
            BorrowHealth.noteAskOk(this);
            return text;
        } catch (Throwable t) {
            FileLog.i("Pick image borrow exc " + t);
            BorrowHealth.noteAskFail(this,
                    BorrowHealth.mapErr(String.valueOf(t)),
                    String.valueOf(t));
            return null;
        } finally {
            aicyVisionPending.remove(id);
        }
    }

    private boolean aicyPing() {
        ensureAicyReceiver();
        String id = "ping-" + java.util.UUID.randomUUID();
        // v809: slot[4] = 见过 no-client 抢答（REPLY
        // 侧用）；PONG 改为窗口内收集——任一实例
        // ok=true 即判活（接收器只在 ok=true 时落
        // 锤），全是 ok=false 时等满 3 秒自然判死。
        Object[] slot = new Object[]{
                new java.util.concurrent.CountDownLatch(1),
                null, null, null, null};
        aicyPending.put(id, slot);
        try {
            android.content.Intent it =
                    new android.content.Intent(
                            AicyBorrow.ACTION_AICY_PING);
            it.setPackage("com.meizu.voiceassistant"); // v840 explicit delivery (audit high-5)
            it.putExtra("id", id);
            sendBroadcast(it);
            ((java.util.concurrent.CountDownLatch) slot[0])
                    .await(3, java.util.concurrent.TimeUnit
                            .SECONDS);
        } catch (Throwable ignored) {
        }
        aicyPending.remove(id);
        return Boolean.TRUE.equals(slot[3]);
    }

    /** v1006: 借道通用唤醒——ping 已判不通后才进
     * 这里（Aicy 进程不在/客户端未就绪的确定失败
     * 分支，活着时零新增开销）：经 AicyWakeGate
     * 无脸唤醒一次（与语音侧共用落盘节律，只试一
     * 次、不连敲），再在 BORROW_WAKE_READY_MS 窗
     * 口内轮询 ping 等就绪；就绪返回 true 照常借
     * 道，窗口耗尽返回 false、调用方按原口径回退
     * （自带 Key/本地规则）。两路唤醒全灭（多半
     * 没装 Aicy）不白等、立即回退。单飞：已有唤
     * 醒在途时只补一记 ping 判定不叠敲；整段失败
     * 后 BORROW_WAKE_FAIL_MS 内只秒判不整段等，
     * 防 Aicy 缺席时每条借道都先耗满窗口。 */
    private boolean borrowWakeAndReady(String why) {
        if (!borrowWakeInFlight.compareAndSet(false,
                true)) {
            FileLog.i("Borrow wake join (in-flight)"
                    + " why=" + why);
            return aicyPing();
        }
        try {
            long now = System.currentTimeMillis();
            if (now - lastBorrowWakeFailMs
                    < BORROW_WAKE_FAIL_MS) {
                FileLog.i("Borrow wake suppress"
                        + " (recent fail) why=" + why);
                return false;
            }
            int fired = AicyWakeGate.wakeOnce(this,
                    "borrow-" + why);
            FileLog.i("Borrow wake why=" + why
                    + " fired=" + fired);
            // v1023: 体检簿记唤醒定论——真敲过门才记
            // （fired>=1）；fired==0 是节律内别人刚敲
            // 过、归不了功过，不记。
            boolean knocked = fired >= 1;
            if (fired == 2) {
                lastBorrowWakeFailMs = System
                        .currentTimeMillis();
                FileLog.i("Borrow wake routes dead"
                        + " why=" + why + " -> fallback");
                BorrowHealth.noteWake(this, false);
                return false;
            }
            long t0 = System.currentTimeMillis();
            long deadline = t0 + BORROW_WAKE_READY_MS;
            while (System.currentTimeMillis()
                    < deadline) {
                if (aicyPing()) {
                    FileLog.i("Borrow wake ready why="
                            + why + " waited="
                            + (System.currentTimeMillis()
                                    - t0) + "ms");
                    if (knocked) {
                        BorrowHealth.noteWake(this, true);
                    }
                    return true;
                }
                try {
                    Thread.sleep(400);
                } catch (InterruptedException e) {
                    break;
                }
            }
            lastBorrowWakeFailMs = System
                    .currentTimeMillis();
            FileLog.i("Borrow wake not-ready why="
                    + why + " -> fallback");
            if (knocked) {
                BorrowHealth.noteWake(this, false);
            }
            return false;
        } catch (Throwable t) {
            FileLog.i("Borrow wake fail why=" + why
                    + " " + t);
            return false;
        } finally {
            borrowWakeInFlight.set(false);
        }
    }

    /** v1006: 直问腿（手动识别文字链，v809 定不
     * 带 ping 门）的顺手唤醒——存活戳过期/从没活
     * 过时，后台经共用闸门敲一次门就走，不阻塞本
     * 问、不改 15 秒摘槽口径：本问照旧等回包/超
     * 时回退，但 Aicy 被敲醒后，回退的摘要路线再
     * 问借道（带 ping 门那条）就能直接借上，后续
     * 请求也不再冷启动。敲门节律由 AicyWakeGate
     * 的 10 分钟共用戳把关，这里高频调用无妨。 */
    private void borrowWarmUpIfStale() {
        long last = lastAicyAliveMs;
        if (last > 0L && System.currentTimeMillis()
                - last < BORROW_ALIVE_FRESH_MS) {
            return;
        }
        final android.content.Context ctx = this;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                int r = AicyWakeGate.wakeOnce(ctx,
                        "borrow-direct");
                // v1023: 体检簿记一笔顺手唤醒的定论
                // （0=节律挡住没敲，不记）。
                if (r == 1) {
                    BorrowHealth.noteWake(ctx, true);
                } else if (r == 2) {
                    BorrowHealth.noteWake(ctx, false);
                }
            }
        }, "borrow-warmup");
        t.setDaemon(true);
        t.start();
    }

    /** v637: 某个功能的快速模式取值——功能自己的开
     * 关（flymebobo_features）优先。
     * v721: wei 定——摘要/打标快速模式默认开，没设
     * 过就直接 true，不再承接原全局 aiAicyFast（开
     * 关已下线，存量值会把快速模式悄悄压成关）。 */
    private boolean aiFastFor(String featureKey) {
        android.content.SharedPreferences feats =
                getSharedPreferences("flymebobo_features",
                        android.content.Context.MODE_PRIVATE);
        if (feats.contains(featureKey)) {
            return feats.getBoolean(featureKey, true);
        }
        return true;
    }

    // v1230 wei 定：到家问候禁止打扰其他——生成
    // 全局在跑计数（借道+自带 Key 两腿），问候
    // 预生成见此计数非零就让路排队，不抢通道。
    private static final java.util.concurrent.atomic
            .AtomicInteger AI_GEN_BUSY =
            new java.util.concurrent.atomic
                    .AtomicInteger(0);
    // v1231: 昨日线生成计数（早报线 v1253 已摘除）；
    // 到家问候让路看该计数（仍最低优先级、禁止
    // 打扰其他）。
    private static final java.util.concurrent.atomic
            .AtomicInteger DIGEST_GEN_BUSY =
            new java.util.concurrent.atomic
                    .AtomicInteger(0);

    private String aicyAsk(String system, String user) {
        // v1151: 来源账先清零——本次若走委托生成，
        // 由下方委托出口落「shared」账（副设备一
        // 律记共享，主设备那边免费/付费不影响这边）。
        aiProvTl.remove();
        // v1150: 数据走主设备（从设备）——借道类生
        // 成同样委托主设备执行；委托不成回落本机借
        // 道。手动识别的带上限直问变体
        // （aicyAskDirect/Timed）守本机时限契约、不
        // 委托。
        if (!CfgShare.isServing()) {
            CfgShare.AiResult via = CfgShare
                    .aiViaPrimary(this, "aicy", system,
                            user);
            if (via != null && via.text != null) {
                aiProvTl.set("shared");
                return via.text;
            }
        }
        // v1151: 安全区「AI 素材外送」门（预览定
        // 稿）。v1153: 逐项撤掉、只读安全开关。
        // v1184: wei 定版——只把素材外送拿出安全
        // 开关，本门整段摘除；借道发送只归 AI 总
        // 开关与通道自身口径。委托腿由 CfgShare
        // 入口的「副设备数据走主设备」门另管（该
        // 门保留不动），不经此门。
        return aicyAskInternal(system, user, true);
    }

    /** v809: 不带 ping 门的直问变体——手动识别文字
     * 链第一腿专用。识屏触发时 picker 短命进程正活
     * 着，先 ping 必被它的 ok=false 抢答毒掉（深查
     * 实证）；问本身就是探活：有干活实例自然回，
     * 没有就等超时由调用方按 borrow-null 回退摘要
     * 线。其余调用方（摘要/打标等）维持 aicyAsk 的
     * ping 门原口径。 */
    private String aicyAskDirect(String system, String user) {
        return aicyAskInternal(system, user, false);
    }

    /** v846: 手动识别文字链专用带上限直问——
     * wei 定「识别时间过长就换通道」：借道在
     * awaitSec 内没定案就摘槽换通道，调用方按
     * 超时回退摘要路线；迟到回包因槽已摘除、被
     * 接收器 slot==null 丢弃，不会二次落卡或覆
     * 盖回退结果。v1015: 上限由调用方按总闸余
     * 额给（文字链借道腿 7 秒），归因标签随之
     * 改 borrow-timeout7s。 */
    private String aicyAskDirectTimed(String system,
            String user, long awaitSec) {
        return aicyAskInternal(system, user, false,
                awaitSec);
    }

    /** v863: 手动链借道腿的请求归属版——超时摘槽
     * 后接收器靠归属把迟到回包记成该请求的 late
     * drop，而不是无主孤儿。 */
    private String aicyAskDirectTimed(String system,
            String user, long awaitSec, String reqId,
            String chain) {
        aicyManualOwner.set(new String[]{reqId, chain});
        try {
            return aicyAskInternal(system, user, false,
                    awaitSec);
        } finally {
            aicyManualOwner.remove();
        }
    }

    /** v854: 手动识别文字链付费腿专用带上限版
     * ——wei 定「转付费之后再 15 秒没识别成功就
     * 直接返回未识别」：aiChatOnce（摘要路线）
     * 挪到工作线程跑，本腿只等 awaitSec 秒；超
     * 时即摘槽返回 null，调用方照常解析成 none
     * （未识别），迟到回包只写已摘除的槽、无人
     * 读取，不二次落卡（与 v846 借道腿摘槽同
     * 理）。摘要/打标等其他调用方的 aiChatOnce
     * 原口径（借道等待 90 秒、HTTP 读超时 30
     * 秒）一律不动。 */
    private String aiChatOnceTimed(final String base,
            final String key, final String model,
            final String prompt, long awaitSec) {
        return aiChatOnceTimed(base, key, model, prompt,
                awaitSec, null, null);
    }

    /** v1234: 手动文字付费腿专用——借道腿已在调用
     *  方试过（选免费）或本行选付费，付费腿只走
     *  付费、不再进漏斗借道（免重复等借道）。 */
    private String aiChatOnceTimedPaidOnly(
            final String base, final String key,
            final String model, final String prompt,
            long awaitSec, final String reqId,
            final String chain) {
        return aiChatOnceTimed(base, key, model, prompt,
                awaitSec, reqId, chain, true);
    }

    /** v863: 付费腿把手动请求归属带进工作线程——
     * aiChatOnce 若内部转借道，迟到回包同样认请求。 */
    private String aiChatOnceTimed(final String base,
            final String key, final String model,
            final String prompt, long awaitSec,
            final String reqId, final String chain) {
        return aiChatOnceTimed(base, key, model, prompt,
                awaitSec, reqId, chain, false);
    }

    private String aiChatOnceTimed(final String base,
            final String key, final String model,
            final String prompt, long awaitSec,
            final String reqId, final String chain,
            final boolean paidOnly) {
        manualPaidTimedOut.set(Boolean.FALSE);
        // v856: fast 覆盖是 ThreadLocal、不跨线
        // 程——在调用线程先摘下、带进工作线程
        // 重置，手动付费腿的 manualTextFast 才
        // 在摘要路线里也算数（借道腿同款口径；
        // v854 时工作线程读到的是空覆盖）。
        final Boolean fastOv = aiFastOverride.get();
        final Object[] slot = new Object[]{
                new java.util.concurrent.CountDownLatch(1),
                null, null};
        final java.util.concurrent.atomic.AtomicBoolean
                detached = new java.util.concurrent
                        .atomic.AtomicBoolean(false);
        new Thread(new Runnable() {
            @Override
            public void run() {
                String r = null;
                try {
                    if (fastOv != null) {
                        aiFastOverride.set(fastOv);
                    }
                    if (reqId != null && chain != null) {
                        aicyManualOwner.set(new String[]{
                                reqId, chain});
                    }
                    r = paidOnly
                            ? aiChatOnce(
                                    MultiApi.FN_MANUAL_TEXT,
                                    base, key, model,
                                    prompt, true)
                            : aiChatOnce(base, key,
                                    model, prompt);
                } catch (Throwable ignored) {
                } finally {
                    aiFastOverride.remove();
                    aicyManualOwner.remove();
                }
                if (!detached.get()) {
                    slot[1] = r;
                    // v1151: 工作线程的来源账带回调
                    // 用线程（委托生成 = shared），
                    // 手动链据此给忙碌药丸补正标签。
                    slot[2] = aiProvTl.get();
                }
                ((java.util.concurrent.CountDownLatch)
                        slot[0]).countDown();
            }
        }, "manual-ai-paid").start();
        try {
            boolean done =
                    ((java.util.concurrent.CountDownLatch)
                            slot[0]).await(awaitSec,
                            java.util.concurrent.TimeUnit
                                    .SECONDS);
            if (!done) {
                detached.set(true);
                manualPaidTimedOut.set(Boolean.TRUE);
                return null;
            }
        } catch (Throwable t) {
            detached.set(true);
            return null;
        }
        if (slot[2] != null) {
            aiProvTl.set((String) slot[2]);
        } else {
            aiProvTl.remove();
        }
        return (String) slot[1];
    }

    /** v927: 图片链视觉调用带上限版（wei 定图
     * 片 25 秒）——与文字链 aiChatOnceTimed 同
     * 款：aiChatOnceVision 挪到工作线程跑，本
     * 腿只等 awaitSec 秒；超时即摘槽返回 null
     * 并置 manualVisionTimedOut，调用方按未识
     * 别结算。迟到回包只写已摘除的槽、无人读
     * 取，且结果回执已被超时结果占位结算
     * （claimManualSend），永不二出。这是图
     * 片链唯一的超时口径——SystemUI 35 秒看
     * 门狗不给图片链设防，两边不并存。 */
    private String aiChatOnceVisionTimed(
            final String base, final String key,
            final String model, final String prompt,
            final String dataUri, final boolean noThink,
            long awaitSec) {
        manualVisionTimedOut.set(Boolean.FALSE);
        final Object[] slot = new Object[]{
                new java.util.concurrent.CountDownLatch(1),
                null};
        final java.util.concurrent.atomic.AtomicBoolean
                detached = new java.util.concurrent
                        .atomic.AtomicBoolean(false);
        new Thread(new Runnable() {
            @Override
            public void run() {
                String r = null;
                try {
                    r = aiChatOnceVision(base, key,
                            model, prompt, dataUri,
                            noThink);
                } catch (Throwable ignored) {
                }
                if (!detached.get()) {
                    slot[1] = r;
                }
                ((java.util.concurrent.CountDownLatch)
                        slot[0]).countDown();
            }
        }, "manual-vision").start();
        try {
            boolean done =
                    ((java.util.concurrent.CountDownLatch)
                            slot[0]).await(awaitSec,
                            java.util.concurrent.TimeUnit
                                    .SECONDS);
            if (!done) {
                detached.set(true);
                manualVisionTimedOut.set(Boolean.TRUE);
                return null;
            }
        } catch (Throwable t) {
            detached.set(true);
            return null;
        }
        return (String) slot[1];
    }

    private String aicyAskInternal(String system, String user,
            boolean withPing) {
        return aicyAskInternal(system, user, withPing,
                90L);
    }

    private String aicyAskInternal(String system, String user,
            boolean withPing, long awaitSec) {
        // v1021: 回包接收器必须自保——此前它只靠
        // aicyPing() 顺手注册（ensureAicyReceiver 的
        // 唯一调用点），而手动链直问腿按 v809 口径
        // 故意不 ping：NS 实例自监听重连后还没 ping
        // 过时，接收器根本不存在，Aicy 那侧流收完
        // 打了 ask ok、回包广播却无人接，等待方干
        // 等满 7 秒判超时再转摘要路线重问一遍
        // （wei 日志 00:30:05 ask ok → 00:30:08
        // ask timeout 实锤；随后摘要路线先 ping
        // 注册了接收器，第二问 3 秒就回——正反两
        // 面都对得上）。识图腿 aicyVisionBorrow-
        // Timed 一直是先 ensure 再发，这里对齐：
        // 每次 ask 先确保接收器在册，再发广播。
        ensureAicyReceiver();
        aicyAwaitTimedOut.set(Boolean.FALSE);
        // v863: 归属只认紧接着的这一次 ask，消费后即
        // 摘，免得串到同线程后续无关调用。
        final String[] manualOwner = aicyManualOwner.get();
        aicyManualOwner.remove();
        if (withPing && !aicyPing()) {
            // v1006: 判不通先走借道通用唤醒（无脸
            // 拉活+有界等就绪，只试一次），仍不通
            // 才按原口径判死、由调用方回退。
            if (!borrowWakeAndReady("ask")) {
                FileLog.i("Light ai aicy: no pong");
                // v1023: ASK 没发出去不算调用（与功
                // 耗同口径），只给体检簿留失败原因。
                BorrowHealth.noteFailReason(this,
                        BorrowHealth.CODE_WAKE,
                        "no pong after wake");
                return null;
            }
        }
        if (!withPing) {
            // v1006: 直问腿不设 ping 门（v809 口径
            // 不动），只顺手敲一次门唤醒，不阻塞。
            borrowWarmUpIfStale();
        }
        String id = java.util.UUID.randomUUID().toString();
        Object[] slot = new Object[]{
                new java.util.concurrent.CountDownLatch(1),
                null, null, null, null,
                manualOwner == null ? null : manualOwner[0],
                manualOwner == null ? null : manualOwner[1]};
        aicyPending.put(id, slot);
        try {
            android.content.Intent it =
                    new android.content.Intent(
                            AicyBorrow.ACTION_AICY_ASK);
            it.setPackage("com.meizu.voiceassistant"); // v840 explicit delivery (audit high-5)
            it.putExtra("id", id);
            it.putExtra("system", system);
            it.putExtra("user", user);
            // v627: Aicy 快速模式开关（AI 卡，默认开）。
            // v634: 早报/回顾的 prep 调用带自己的快速
            // 开关（ThreadLocal 覆盖），不跟全局。
            Boolean fastOv = aiFastOverride.get();
            it.putExtra("fast", fastOv != null
                    ? fastOv.booleanValue()
                    : getSharedPreferences(
                            "flymebobo_ai",
                            android.content.Context
                                    .MODE_PRIVATE)
                            .getBoolean("aiAicyFast", true));
            // v1019: 功耗统计——ASK 真发出去才记借道
            // 一次（ping 不通的早退在上方，不记）。
            PowerStats.noteAiBorrow();
            sendBroadcast(it);
            boolean done =
                    ((java.util.concurrent.CountDownLatch)
                            slot[0]).await(awaitSec,
                            java.util.concurrent.TimeUnit
                                    .SECONDS);
            if (!done) {
                // v846: 超时摘槽并置位标记——迟到
                // 回包此后一律被接收器丢弃；调用方
                // 靠 aicyAwaitTimedOut 区分超时回退
                // （手动文字链记 borrow-timeout15s）。
                aicyAwaitTimedOut.set(Boolean.TRUE);
                // v809: 只收到过 no-client 抢答也算
                // 没等到真回包，日志分开记、结果同
                // 样回 null（文字腿记 borrow-null）。
                FileLog.i(Boolean.TRUE.equals(slot[4])
                        ? "Light ai aicy: only no-client"
                                + " replies"
                        : "Light ai aicy: ask timeout");
                // v1023: 体检簿记一笔失败（只收到
                // no-client 抢答的原因单列）。
                BorrowHealth.noteAskFail(this,
                        Boolean.TRUE.equals(slot[4])
                                ? BorrowHealth.CODE_NOCLIENT
                                : BorrowHealth.CODE_TIMEOUT,
                        Boolean.TRUE.equals(slot[4])
                                ? "only no-client replies"
                                : "ask timeout " + awaitSec
                                        + "s");
                aicyPending.remove(id);
                if (manualOwner != null) {
                    aicyManualDiscarded.put(id, manualOwner);
                }
                return null;
            }
        } catch (Throwable t) {
            BorrowHealth.noteAskFail(this,
                    BorrowHealth.mapErr(String.valueOf(t)),
                    String.valueOf(t));
            aicyPending.remove(id);
            if (manualOwner != null) {
                aicyManualDiscarded.put(id, manualOwner);
            }
            return null;
        }
        aicyPending.remove(id);
        if (slot[2] != null) {
            FileLog.i("Light ai aicy err " + slot[2]);
            BorrowHealth.noteAskFail(this,
                    BorrowHealth.mapErr((String) slot[2]),
                    (String) slot[2]);
            return null;
        }
        String askOut = (String) slot[1];
        if (askOut == null) {
            BorrowHealth.noteAskFail(this,
                    BorrowHealth.CODE_UNKNOWN,
                    "empty reply");
        } else {
            BorrowHealth.noteAskOk(this);
        }
        return askOut;
    }

    /** v670: 打标词表——AI 回的 tag 在表内才收，
     * 防它自创词。v1032: 按重新设计的新表（18 类
     * + 普通，预览定稿）：risk 替 suspect、media
     * 替 video、job 并入 work、important 取消、
     * 新增 ticket/money/shop/system/normal。旧
     * key 不在此表——回递先过 LearnedTags.
     * mapLegacyTag 垫片再验本表，未知归普通。 */
    private static boolean isKnownAiTag(String tag) {
        return "risk".equals(tag)
                || "social".equals(tag)
                || "work".equals(tag)
                || "takeout".equals(tag)
                || "express".equals(tag)
                || "ticket".equals(tag)
                || "travel".equals(tag)
                || "money".equals(tag)
                || "bill".equals(tag)
                || "shop".equals(tag)
                || "promo".equals(tag)
                || "life".equals(tag)
                || "health".equals(tag)
                || "study".equals(tag)
                || "media".equals(tag)
                || "game".equals(tag)
                || "news".equals(tag)
                || "system".equals(tag)
                || "normal".equals(tag);
    }

    /** v1096: 验证码 AI 兜底执行（BW 经
     * ACTION_VCODE_AI_ASK 托来）——隐秘开关与
     * AI 总开关双查（BW 侧已查、本进程再查一遍
     * 防陈旧广播）；v1315 改走分析通道：当前所
     * 选通道借 aiChatOnce（aicy 选档时其内部先
     * 借道、失败且有 Key 才回退 Key；byok 选档
     * 时直走 Key），超时同其既有口径。纯干活提
     * 示词、不套人设。AI 给的码必须能在原文里找
     * 回来（归一化后逐字对上）才作数，防模型编
     * 码。AI 总开关关 / 通道不可用一律静默跳
     * 过，不报错不打扰。日志只记命中 / 未命中
     * 与通道（aiProvTl），绝不落码明文。 */
    // v1315 归属：验证码 AI 兜底改走分析通道（无专
    // 属行——分析行选的卡与模型；v1201「仍跟摘要行
    // 投影」口径作废，提示词与行为不动）。
    private void handleVcodeAiAsk(
            final android.content.Intent intent) {
        final String key = intent.getStringExtra("key");
        final String title = intent.getStringExtra("title");
        final String text = intent.getStringExtra("text");
        // v1358: 本地结果（本地提出的码，没有就是空
        // 串），AI 对照原文核验、不是从头提取。
        final String localCode = intent.getStringExtra("code");
        if (key == null || text == null || text.isEmpty()) {
            return;
        }
        // v1358: 门只剩 AI 总开关（wei 2026-12-23：
        // AI 总开关开了默认全部给予，安全开关取消、
        // 不再拦核验）。
        if (!FeatureFlags.aiEnabled) {
            FileLog.i("VcodeAi skip off");
            return;
        }
        android.content.SharedPreferences aiPrefs =
                getSharedPreferences("flymebobo_ai",
                        android.content.Context.MODE_PRIVATE);
        final String apiKey = AiKey.decrypt(
                aiPrefs.getString("aiKey", ""));
        // v1201: 两档都有借道回退，没 Key 不再整条跳过。
        final String apiBase = aiPrefs.getString("aiBase",
                "https://api.deepseek.com");
        final String apiModel = aiPrefs.getString("aiModel",
                "deepseek-chat");
        final String body = ((title != null ? title : "")
                + "\n" + text);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    // v1358: 核验式提示词（wei 2026-12-23：
                    // 验证码以后和其他一样，本地识别后交
                    // 由 AI 校验）——把本地结果摆出来，AI
                    // 对照完整原文判断：本地的码对不对、
                    // 原文里到底有没有验证码；回的码必须
                    // 是原文里逐字出现过的。
                    String localShown = (localCode != null
                            && !localCode.isEmpty())
                            ? localCode : "无";
                    String userText = "下面是一条通知，"
                            + "本地规则提出来的验证码是「"
                            + localShown + "」。请对照通知原"
                            + "文判断：这条通知里到底有没有"
                            + "验证码？本地的码对不对？只输"
                            + "出一个 JSON 对象：{\"code\":"
                            + "\"验证码\"}；返回的码必须是"
                            + "通知原文里逐字出现过的字符"
                            + "串，不要编造、不要补位；本地"
                            + "的码是对的就原样返回它，本地"
                            + "的码不对但原文里有正确的码就"
                            + "返回正确的码；根本没有验证码"
                            + "、或本地的码不对且原文里没有"
                            + "正确的码，就输出 {\"code\":"
                            + "\"\"}。通知如下：\n" + body;
                    String out = aiChatOnce(
                            MultiApi.FN_ANALYSIS,
                            multiBase("analysis", apiBase),
                            multiKey("analysis", apiKey),
                            multiModel("analysis", apiModel),
                            userText);
                    if (out == null) {
                        FileLog.i("VcodeAi miss no-reply");
                        return;
                    }
                    String via = aiProvTl.get();
                    String code = null;
                    try {
                        int lb = out.indexOf('{');
                        int rb = out.lastIndexOf('}');
                        if (lb >= 0 && rb > lb) {
                            org.json.JSONObject jo =
                                    new org.json.JSONObject(
                                            out.substring(lb,
                                                    rb + 1));
                            code = jo.optString("code",
                                    "");
                        }
                    } catch (Throwable ignored) {
                    }
                    if (code != null) {
                        code = code.trim();
                    }
                    // 形态：4–8 位纯数字，或含数字的
                    // 字母数字混合（与本地提码同一
                    // 套）；且必须在原文里找得回来。
                    boolean shape = code != null
                            && (code.matches("[0-9]{4,8}")
                            || (code.matches(
                                    "[A-Za-z0-9]{4,8}")
                                    && code.matches(
                                            ".*[0-9].*")));
                    if (shape) {
                        String normBody = body.replaceAll(
                                "[^A-Za-z0-9]", "")
                                .toLowerCase(
                                        java.util.Locale
                                                .ROOT);
                        String normCode = code.replaceAll(
                                "[^A-Za-z0-9]", "")
                                .toLowerCase(
                                        java.util.Locale
                                                .ROOT);
                        if (normCode.isEmpty()
                                || !normBody.contains(
                                        normCode)) {
                            shape = false;
                        }
                    }
                    if (code != null && code.isEmpty()) {
                        // v1358: AI 明确回空码 = 拒收（这
                        // 条通知里没有验证码，或本地的码
                        // 不对且原文里没有正确的码）——把
                        // 空码回执发回去，BW 侧清本地码。
                        FileLog.i("VcodeAi reject via=" + via);
                        android.content.Intent ri =
                                new android.content.Intent(
                                        ACTION_VCODE_AI_RESULT);
                        ri.putExtra("key", key);
                        ri.putExtra("code", "");
                        ri.setPackage("com.android.systemui");
                        sendBroadcast(ri);
                        return;
                    }
                    if (!shape) {
                        // v1358: AI 回了码但形态/逐字找回
                        // 不过——没根据的答案，不算拒收，
                        // 不清本地码，静默跳过。
                        FileLog.i("VcodeAi miss via="
                                + via);
                        return;
                    }
                    FileLog.i("VcodeAi hit via=" + via);
                    android.content.Intent ri =
                            new android.content.Intent(
                                    ACTION_VCODE_AI_RESULT);
                    ri.putExtra("key", key);
                    ri.putExtra("code", code);
                    ri.setPackage("com.android.systemui");
                    sendBroadcast(ri);
                } catch (Throwable th) {
                    FileLog.i("VcodeAi miss err");
                }
            }
        }, "vcode-ai").start();
    }

    /** v1304: 码/号 AI 校对执行（BW 经
     * ACTION_INFO_PROOFREAD_ASK 托来）——本地先上
     * （主路），AI 只做校对：对照原文检查本地提
     * 出来的码/号对不对，对了就过，错了按原文纠
     * 正，原文里找不到依据的就不要、不要硬编。
     * 门与通道口径与验证码兜底 v1096 同路：只查 AI
     * 总开关（v1358：安全开关取消）；v1315 改走
     * 分析行配置（aicy 选档时其内部先借道、失败
     * 且有 Key 才回退 Key；byok 选档时直走 Key），
     * 超时同其既有口径。纯干活提示词、不套人设。
     * 回包的每个码/号字段都须在原文里逐字找回来
     * （归一化后逐字对上）才作数，防模型编造；纠
     * 正全被拦掉时 verdict 回落为 ok（本地照旧）。
     * AI 总开关关 / 通道不可用一律静默跳过，不报
     * 错不打扰。日志只记 verdict/种类/改了哪些字
     * 段名与通道，绝不落码/号明文。 */
    private void handleInfoProofreadAsk(
            final android.content.Intent intent) {
        final String key = intent.getStringExtra("key");
        final String kind = intent.getStringExtra("kind");
        final String code = intent.getStringExtra("code");
        final String codeLabel =
                intent.getStringExtra("codeLabel");
        final String copyText =
                intent.getStringExtra("copyText");
        final String extra = intent.getStringExtra("extra");
        final long eventMillis =
                intent.getLongExtra("eventMillis", 0);
        final String title = intent.getStringExtra("title");
        final String text = intent.getStringExtra("text");
        if (key == null || text == null || text.isEmpty()) {
            return;
        }
        if (!FeatureFlags.aiEnabled) {
            FileLog.i("InfoProofread skip off");
            return;
        }
        android.content.SharedPreferences aiPrefs =
                getSharedPreferences("flymebobo_ai",
                        android.content.Context.MODE_PRIVATE);
        final String apiKey = AiKey.decrypt(
                aiPrefs.getString("aiKey", ""));
        final String apiBase = aiPrefs.getString("aiBase",
                "https://api.deepseek.com");
        final String apiModel = aiPrefs.getString("aiModel",
                "deepseek-chat");
        final String body = ((title != null ? title : "")
                + "\n" + text);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String localKind = kind != null
                            ? kind : "";
                    String localCode = code != null
                            ? code : "";
                    String localCopy = copyText != null
                            ? copyText : "";
                    String localExtra = extra != null
                            ? extra : "";
                    String userText = "下面是一条通知原文，"
                            + "本地规则已经从中提取出【"
                            + localKind + "】，提取结果是："
                            + "单号/编号：" + localCopy
                            + "；码：" + localCode
                            + "（" + (codeLabel != null
                                    ? codeLabel : "")
                            + "）；订单号：本地 extra 里是："
                            + localExtra
                            + "（空表示本地没记到，请看原文"
                            + "里有没有「订单号」）；本地记"
                            + "的事件时间（毫秒）：" + eventMillis
                            + "（0 表示本地没记到）。"
                            + "请对照通知原文逐字校对，只"
                            + "输出一个 JSON 对象，不要输出"
                            + "其他文字：{\"verdict\":\"ok\""
                            + "|\"correct\"|\"reject\",\"kind\""
                            + ":\"...\",\"code\":\"...\",\"copyText\""
                            + ":\"...\",\"order\":\"...\",\"number\""
                            + ":\"...\",\"eventMillis\":0}。"
                            + "规则：1. verdict=ok 表示本地"
                            + "提取全对；correct 表示有字段"
                            + "错了、你按原文纠正了；reject "
                            + "表示这根本不是【" + localKind
                            + "】（比如只是一条促销、闲聊、"
                            + "与该类无关）。2. 每个号码/码"
                            + "如果与原文不一致，本地可能少"
                            + "提了一位、提错了数字——请按原"
                            + "文给出正确的；没问题的字段照"
                            + "填本地原值。3. 所有号码/码必"
                            + "须是通知原文里逐字出现过的字"
                            + "符串，不要编造、不要补位、不"
                            + "要猜；原文里找不到依据的字段"
                            + "填空字符串。4. number 只填火"
                            + "车车次（如 G1234）或航班号"
                            + "（如 CA1234），其他种类填空字"
                            + "符串。5. eventMillis 只填本地"
                            + "没记事件时间、而原文里明确写"
                            + "了出发/起飞/开场时间的毫秒时"
                            + "间戳；否则填 0。通知原文如下"
                            + "：\n" + body;
                    String out = aiChatOnce(
                            MultiApi.FN_ANALYSIS,
                            multiBase("analysis", apiBase),
                            multiKey("analysis", apiKey),
                            multiModel("analysis", apiModel),
                            userText);
                    if (out == null) {
                        FileLog.i("InfoProofread miss no-reply");
                        return;
                    }
                    String via = aiProvTl.get();
                    String verdict = "";
                    String rKind = "";
                    String rCode = "";
                    String rCopy = "";
                    String rOrder = "";
                    String rNumber = "";
                    long rEv = 0;
                    try {
                        int lb = out.indexOf('{');
                        int rb = out.lastIndexOf('}');
                        if (lb >= 0 && rb > lb) {
                            org.json.JSONObject jo =
                                    new org.json.JSONObject(
                                            out.substring(lb,
                                                    rb + 1));
                            verdict = jo.optString("verdict",
                                    "");
                            rKind = jo.optString("kind", "");
                            rCode = jo.optString("code", "");
                            rCopy = jo.optString("copyText",
                                    "");
                            rOrder = jo.optString("order", "");
                            rNumber = jo.optString("number",
                                    "");
                            rEv = jo.optLong("eventMillis", 0);
                        }
                    } catch (Throwable ignored) {
                    }
                    if (verdict == null) {
                        verdict = "";
                    }
                    // 逐字找回：每个回包的码/号字段都
                    // 须在原文里找得到，否则按空处理
                    //（不发回 BW、不纠正本地）。
                    StringBuilder fields =
                            new StringBuilder();
                    if (rCode != null && !rCode.isEmpty()) {
                        if (InfoParse.verbatimContains(body,
                                rCode)) {
                            fields.append("code,");
                        } else {
                            rCode = "";
                        }
                    }
                    if (rCopy != null && !rCopy.isEmpty()) {
                        if (InfoParse.verbatimContains(body,
                                rCopy)) {
                            fields.append("copyText,");
                        } else {
                            rCopy = "";
                        }
                    }
                    if (rOrder != null && !rOrder.isEmpty()) {
                        if (InfoParse.verbatimContains(body,
                                rOrder)) {
                            fields.append("order,");
                        } else {
                            rOrder = "";
                        }
                    }
                    if (rNumber != null && !rNumber.isEmpty()) {
                        if (InfoParse.verbatimContains(body,
                                rNumber)) {
                            fields.append("number,");
                        } else {
                            rNumber = "";
                        }
                    }
                    if (!"reject".equals(verdict)
                            && !"correct".equals(verdict)
                            && !"ok".equals(verdict)) {
                        FileLog.i("InfoProofread miss bad-verdict"
                                + " via=" + via);
                        return;
                    }
                    // 纠正全被逐字找回拦掉 → 回落为 ok，
                    // 本地照旧（不发无意义的 correct）。
                    if ("correct".equals(verdict)
                            && fields.length() == 0
                            && !"none".equals(rKind)) {
                        verdict = "ok";
                    }
                    org.json.JSONObject ro =
                            new org.json.JSONObject();
                    try {
                        ro.put("verdict", verdict);
                        ro.put("kind", rKind != null
                                ? rKind : "");
                        ro.put("code", rCode != null
                                ? rCode : "");
                        ro.put("copyText", rCopy != null
                                ? rCopy : "");
                        ro.put("order", rOrder != null
                                ? rOrder : "");
                        ro.put("number", rNumber != null
                                ? rNumber : "");
                        ro.put("eventMillis", rEv);
                    } catch (Throwable ignored) {
                    }
                    FileLog.i("InfoProofread " + verdict
                            + " kind=" + (rKind != null
                                    ? rKind : "")
                            + " fields=" + fields
                            + " via=" + via);
                    android.content.Intent ri =
                            new android.content.Intent(
                                    ACTION_INFO_PROOFREAD_RESULT);
                    ri.putExtra("key", key);
                    ri.putExtra("result", ro.toString());
                    ri.setPackage("com.android.systemui");
                    sendBroadcast(ri);
                } catch (Throwable th) {
                    FileLog.i("InfoProofread miss err");
                }
            }
        }, "info-proofread").start();
    }

    /** v1248: 规则版摘要（摘要 AI 开关关了走这条）——
     * 通知原文拼一句：首条标题 + 正文，40 字以内；
     * 多条顺带一句「另有 N 条」。不调 AI、不编造。 */
    private static String ruleSummaryText(
            java.util.List<String> titles,
            java.util.List<String> texts) {
        try {
            if (titles == null || titles.isEmpty()) {
                return "";
            }
            String t0 = titles.get(0) == null ? ""
                    : titles.get(0);
            String x0 = texts != null && !texts.isEmpty()
                    && texts.get(0) != null ? texts.get(0)
                    : "";
            String s = t0;
            if (!x0.isEmpty()) {
                s = s.isEmpty() ? x0 : s + "：" + x0;
            }
            if (titles.size() > 1) {
                s += "（另有 " + (titles.size() - 1) + " 条）";
            }
            if (s.length() > 40) {
                s = s.substring(0, 40);
            }
            return s;
        } catch (Throwable ignored) {
            return "";
        }
    }

    private void handleAiAnalyze(
            final android.content.Intent intent) {
        // v635: 顺带攒位置样本（自带 3 小时节流），
        // 记忆本学「家」靠它。
        MorningReceiver.samplePlace(this);
        final String sig = intent.getStringExtra("sig");
        // v708: 请求序号原样带回结果（迟到摘要认新旧）。
        final int seq = intent.getIntExtra("seq", 0);
        final String blob = intent.getStringExtra("blob");
        final boolean wantSummary =
                intent.getBooleanExtra("summary", true);
        final boolean wantTags =
                intent.getBooleanExtra("tags", true);
        if (sig == null || blob == null || blob.isEmpty()) {
            return;
        }
        // v1098: 纯日志发送锚（wei 19:06 定：不做
        // 任何行为修改、不掐不拦）——prep 每送出一
        // 套在此记一笔：sig + 请求序号 + 本进程
        // pid + 进程内发送计数（AI_PREP_SEND_SEQ）。
        // 此处是摘要与打标两条线程的共同入口，一
        // 锚覆盖整套送出。真再出现同 sig 双送时：
        // 两条锚 pid 同、计数连号＝同进程双投递；
        // pid 不同＝双进程各送一趟——日志直接坐
        // 实，供日后针对性修复。
        FileLog.i("AiPrep send sig=" + sig
                + " seq=" + seq
                + " pid=" + android.os.Process.myPid()
                + " inst="
                + AI_PREP_SEND_SEQ.incrementAndGet());
        android.content.SharedPreferences aiPrefs =
                getSharedPreferences("flymebobo_ai",
                        android.content.Context.MODE_PRIVATE);
        // v603: Key 落盘是 AiKey 密文（系统密钥库），
        // 读时解密；旧版明文原样兼容。
        final String apiKey = multiKey("summary", AiKey.decrypt(
                aiPrefs.getString("aiKey", "")));
        // v1201: 两档都有借道回退，没 Key 不再整条跳过。
        final String apiBase = multiBase("summary",
                aiPrefs.getString("aiBase",
                        "https://api.deepseek.com"));
        final String apiModel = multiModel("summary",
                aiPrefs.getString("aiModel",
                        "deepseek-chat"));
        String fastPref = multiModel("tag",
                aiPrefs.getString("aiModelFast", ""));
        final String fastModel = (fastPref == null
                || fastPref.trim().isEmpty())
                ? apiModel : fastPref.trim();
        final java.util.List<String> keys =
                new java.util.ArrayList<>();
        final java.util.List<String> titles =
                new java.util.ArrayList<>();
        final java.util.List<String> texts =
                new java.util.ArrayList<>();
        final java.util.List<String> pkgs =
                new java.util.ArrayList<>();
        StringBuilder items = new StringBuilder();
        for (String ln : blob.split("\n")) {
            String[] parts = ln.split("\u0001", -1);
            if (parts.length < 3) {
                continue;
            }
            items.append("[").append(keys.size())
                    .append("] 标题：").append(parts[1])
                    .append(" 正文：").append(parts[2])
                    .append("\n");
            keys.add(parts[0]);
            titles.add(parts[1]);
            texts.add(parts[2]);
            // v1031: 第 4 段是包名（打标自学沉淀
            // 用；下载/音乐伪条目没有这一段，补空）。
            pkgs.add(parts.length >= 4 ? parts[3] : "");
        }
        if (keys.isEmpty()) {
            return;
        }
        final String itemsText = items.toString();
        final int itemCount = keys.size();
        // v1031: 打标线程的食量与摘要分开走——发送
        // 方另附 tagsBlob（v1270 全量：每条都过一遍
        // AI 补充，同为 4 段格式）；附了且为空 = 这轮
        // 没有可打标条目，打标线程整条跳过。没附
        // （旧发送方）才回落用 blob 全量。
        final java.util.List<String> tKeys =
                new java.util.ArrayList<>();
        final java.util.List<String> tTitles =
                new java.util.ArrayList<>();
        final java.util.List<String> tTexts =
                new java.util.ArrayList<>();
        final java.util.List<String> tPkgs =
                new java.util.ArrayList<>();
        final String tItemsText;
        if (intent.hasExtra("tagsBlob")) {
            StringBuilder tItems = new StringBuilder();
            String tb = intent.getStringExtra("tagsBlob");
            if (tb != null) {
                for (String ln : tb.split("\n")) {
                    String[] parts = ln.split("\u0001",
                            -1);
                    if (parts.length < 3) {
                        continue;
                    }
                    tItems.append("[").append(tKeys.size())
                            .append("] 标题：")
                            .append(parts[1])
                            .append(" 正文：")
                            .append(parts[2])
                            .append("\n");
                    tKeys.add(parts[0]);
                    tTitles.add(parts[1]);
                    tTexts.add(parts[2]);
                    tPkgs.add(parts.length >= 4
                            ? parts[3] : "");
                }
            }
            tItemsText = tItems.toString();
        } else {
            tKeys.addAll(keys);
            tTitles.addAll(titles);
            tTexts.addAll(texts);
            tPkgs.addAll(pkgs);
            tItemsText = itemsText;
        }
        if (wantTags && !tKeys.isEmpty()) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    aiFastOverride.set(Boolean.valueOf(
                            aiFastFor("aiTagsFast")));
                    // v1034: 标签类型开关——被关类型从
                    // 代码拼接段的可选集里剔除：输出格
                    // 式的枚举只列还开着的 key、边界句
                    // 只写还开着的类型的分界（组装在
                    // TagSwitches.boundarySpec）；用户
                    // 提示词文本（AiPrompts.get 那段）
                    // 一字不动，被关类型靠枚举剔除 +
                    // 边界段停用清单 + 解析端归普通三
                    // 层拦住。
                    final java.util.Set<String> tagsOff =
                            TagSwitches.parse(
                                    FeatureFlags.aiTagsDisabled);
                    StringBuilder tagEnum =
                            new StringBuilder();
                    for (String k : TagSwitches
                            .enabledKeys(tagsOff)) {
                        if (tagEnum.length() > 0) {
                            tagEnum.append('/');
                        }
                        tagEnum.append(k);
                    }
                    String prompt = "下面是手机通知收纳盒里的"
                            + tKeys.size()
                            + "条通知，逐条打标后只输出一个 JSON 对象，不要解释。\n"
                            + tItemsText
                            + "输出格式：{\"tags\":[{\"i\":序号,\"tags\":[{\"t\":\""
                            + tagEnum
                            + "\",\"rel\":0到100的整数}]}]}。"
                            + "rel 是这枚标签与这条通知内容的相关度"
                            + "（0到100 的整数）；只列出相关度大于 80 的，"
                            + "按相关度降序；枚数不限，有几个列几个；"
                            + "哪类都不沾给 [{\"t\":\"normal\",\"rel\":100}]。"
                            + "多标签铁规（wei 定，交给 AI 辨别）：一条通知"
                            + "可同时涉及多类就同时给多枚、并列显示，"
                            + "如社交+风险给 [\"social\",\"risk\"]、"
                            + "快递+风险+账单给 [\"express\",\"risk\",\"bill\"]、"
                            + "又涉及快递又涉及账单给 express 与 bill 两枚；"
                            + "有几个挂几个、不设枚数上限、按相关度降序，不要单选截断；"
                            + "只沾一类才一枚，哪类都不沾给 [\"normal\"]。"
                            + "下面定义段若写只能选一个，以本段多标签为准。"
                            + AiPrompts.get(
                                    NotificationService.this,
                                    AiPrompts.KEY_TAGS,
                                    AiPrompts.TAGS_DEFAULT)
                            // v1031: 外卖/快递边界（wei
                            // 真机实锤：美团「骑手已成功
                            // 取到商品」被打成快递）——
                            // 写在代码拼接段，用户改提
                            // 示词也改不掉这条。v1032:
                            // 扩成新表的不可改边界组：
                            // 风险优先、票务/出行、财务/
                            // 账单、普通兜底一并钉死（用
                            // 户存量自定义词仍是旧表时，
                            // 这段与解析端垫片共同兜底）。
                            // v1034: 边界段改由 TagSwitches
                            // .boundarySpec 按类型开关组装
                            // （全开时与 v1032 固定段等义）。
                            + TagSwitches.boundarySpec(tagsOff);
                    // v1204: 打标走打标行选的卡（地址/
                    // Key/模型同卡），不再借摘要卡的
                    // 地址配打标模型（通道组指派错位）。
                    String out = aiChatOnce(
                            MultiApi.FN_TAG,
                            multiBase("tag", apiBase),
                            multiKey("tag", apiKey),
                            fastModel, prompt);
                    if (out == null) {
                        return;
                    }
                    try {
                        int l = out.indexOf('{');
                        int r = out.lastIndexOf('}');
                        if (l < 0 || r <= l) {
                            FileLog.i("Light ai tags bad json");
                            return;
                        }
                        org.json.JSONObject j =
                                new org.json.JSONObject(
                                        out.substring(l, r + 1));
                        StringBuilder tagsBlob =
                                new StringBuilder();
                        int hit = 0;
                        if (j.has("tags")) {
                            org.json.JSONArray tags =
                                    j.getJSONArray("tags");
                            for (int i = 0; i < tags.length();
                                    i++) {
                                org.json.JSONObject t =
                                        tags.getJSONObject(i);
                                int idx = t.optInt("i", -1);
                                // v1220 多标签解析：tags 数组优先，
                                // 兼容旧 tag 单值/逗号串（存量自定义
                                // 提示词）；v1270 每枚标签带相关度 rel
                                // （标签与通知内容的贴合程度，0到100），
                                // 缺 rel 按 100 算，不丢标。可信度仍只
                                // 归本地——AI 这边不回 conf、不设可信
                                // 度门；沉淀无条件调 learnMulti，信不
                                // 信由本地机制定（CONFIRM_MIN=2
                                // 转正、matchMulti 准确度门）。
                                java.util.List<String> tagList =
                                        new java.util.ArrayList<>();
                                java.util.List<Integer> relList =
                                        new java.util.ArrayList<>();
                                org.json.JSONArray ta =
                                        t.optJSONArray("tags");
                                if (ta != null) {
                                    for (int q = 0; q < ta.length(); q++) {
                                        Object el = ta.opt(q);
                                        if (el instanceof org.json.JSONObject) {
                                            org.json.JSONObject o =
                                                    (org.json.JSONObject) el;
                                            tagList.add(o.optString("t", ""));
                                            relList.add(o.optInt("rel", 100));
                                        } else {
                                            // 老格式只有 tag 串，缺 rel 按 100。
                                            tagList.add(ta.optString(q, ""));
                                            relList.add(100);
                                        }
                                    }
                                } else {
                                    for (String s : t.optString("tag",
                                            "none").split(",")) {
                                        tagList.add(s.trim());
                                        relList.add(100);
                                    }
                                }
                                java.util.LinkedHashMap<String, Integer> relMap =
                                        new java.util.LinkedHashMap<>();
                                for (int q = 0; q < tagList.size(); q++) {
                                    String one = tagList.get(q);
                                    int rel = relList.get(q);
                                    String m = LearnedTags
                                            .mapLegacyTag(one);
                                    if (!isKnownAiTag(m)) m = "normal";
                                    if (idx >= 0 && idx < tKeys.size()) {
                                        m = LearnedTags.correctTag(
                                                tPkgs.get(idx),
                                                tTitles.get(idx),
                                                tTexts.get(idx), m);
                                    }
                                    if (tagsOff.contains(m)) m = "normal";
                                    // v1270: 相关度大于 80 才要；
                                    // 枚数不设上限（有几个算几个，
                                    // 按相关度降序，三枚上限不要）。
                                    // normal 是兜底，不受 80 门限。
                                    if (rel <= 80 && !"normal".equals(m)) {
                                        continue;
                                    }
                                    Integer cur = relMap.get(m);
                                    if (cur == null || rel > cur) {
                                        relMap.put(m, rel);
                                    }
                                }
                                // v1315: 店名候选——外卖/取件类
                                // 通知的原文进自学习候选队
                                // （kind=shop），由分析通道 AI
                                // 抽店名、判常去的店；本地不直
                                // 接学店名。只接配送/取件通知，
                                // 不接全部通知。
                                if ((relMap.containsKey("takeout")
                                        || relMap.containsKey(
                                                "express"))
                                        && idx >= 0
                                        && idx < tTitles.size()
                                        && idx < tTexts.size()) {
                                    String shopText =
                                            tTitles.get(idx) + "\n"
                                                    + tTexts.get(idx);
                                    SelfSupplement
                                            .enqueueCandidate(
                                                    NotificationService.this,
                                                    shopText, "notif",
                                                    "shop", shopText);
                                    runSelfLearnJudge();
                                }
                                java.util.ArrayList<java.util.Map.Entry<String, Integer>> sorted =
                                        new java.util.ArrayList<>(relMap.entrySet());
                                java.util.Collections.sort(sorted,
                                        new java.util.Comparator<java.util.Map.Entry<String, Integer>>() {
                                            @Override
                                            public int compare(java.util.Map.Entry<String, Integer> a,
                                                    java.util.Map.Entry<String, Integer> b) {
                                                int c = b.getValue().compareTo(a.getValue());
                                                return c != 0 ? c : a.getKey().compareTo(b.getKey());
                                            }
                                        });
                                java.util.LinkedHashSet<String> clean =
                                        new java.util.LinkedHashSet<>();
                                for (java.util.Map.Entry<String, Integer> e : sorted) {
                                    clean.add(e.getKey());
                                }
                                if (clean.size() > 1) {
                                    clean.remove("normal");
                                }
                                StringBuilder tagSb = new StringBuilder();
                                for (java.util.Map.Entry<String, Integer> e : sorted) {
                                    if (!clean.contains(e.getKey())) continue;
                                    if (tagSb.length() > 0) tagSb.append(",");
                                    tagSb.append(e.getKey()).append(":").append(e.getValue());
                                }
                                String tag;
                                if (tagSb.length() == 0) {
                                    // 全被相关度门筛掉 → 兜底 normal。
                                    clean.add("normal");
                                    tag = "normal:100";
                                } else {
                                    tag = tagSb.toString();
                                }
                                // v1270: rel 只记日志（>80 的门
                                // 在上面已过滤；可信度仍只归本地）。
                                FileLog.i("Light ai tags rel=" + tag);
                                if (idx >= 0
                                        && idx < tKeys.size()) {
                                    tagsBlob.append(
                                                    tKeys.get(idx))
                                            .append("\u0001")
                                            .append(tag)
                                            .append("\n");
                                    hit++;
                                    // v1269: 无条件沉淀本地学习
                                    // （转正与否由 CONFIRM_MIN 定）。
                                    LearnedTags.learnMulti(
                                            NotificationService.this,
                                            tPkgs.get(idx),
                                            tTitles.get(idx),
                                            tTexts.get(idx),
                                            new java.util.ArrayList<>(
                                                    clean));
                                }
                            }
                        }
                        android.content.Intent result =
                                new android.content.Intent(
                                        ACTION_AI_RESULT);
                        result.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
                        result.putExtra("sig", sig);
                        result.putExtra("seq", seq);
                        result.putExtra("tagsBlob",
                                tagsBlob.toString());
                        sendBroadcast(result);
                        FileLog.i("Light ai tags sig=" + sig
                                + " model=" + fastModel
                                + " hit=" + hit);
                    } catch (Throwable t) {
                        FileLog.i("Light ai tags fail: "
                                + t.getMessage());
                    }
                }
            }).start();
        }
        if (wantSummary) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    // v1248: 摘要 AI 开关关了走规则版摘要
                    // （通知原文拼一句：首条标题+正文，
                    // 40 字以内；多条顺带条数），不调 AI。
                    if (!XinyuCls.aiOn(
                            NotificationService.this,
                            XinyuCls.SUMMARY)) {
                        String rule = ruleSummaryText(
                                titles, texts);
                        android.content.Intent result =
                                new android.content.Intent(
                                        ACTION_AI_RESULT);
                        result.setPackage(
                                "com.android.systemui");
                        result.putExtra("sig", sig);
                        result.putExtra("seq", seq);
                        result.putExtra("summaryText", rule);
                        result.putExtra("summarySrc", "rule");
                        sendBroadcast(result);
                        XinyuEnh.recordSummaryMaterial(
                                NotificationService.this,
                                rule, "", itemsText);
                        FileLog.i("Light ai summary rule"
                                + " fallback aiCls-summary-off");
                        return;
                    }
                    aiFastOverride.set(Boolean.valueOf(
                            aiFastFor("aiSummaryFast")));
                    // v660: 摘要提示词可自定义（AI 卡
                    // 里改），留空用默认朋友口吻；JSON
                    // 格式段由代码兜底拼接，用户改提示
                    // 词改不坏解析。
                    // v1189: 摘要称谓注入退役——称谓
                    // 改由播报口（VoiceAnnouncer 交
                    // 付点）对出声文本统一加，生成文
                    // 案不再要求带称呼（说话组默认提
                    // 示词自 v1008 起本就不带称呼要
                    // 求；存量自定义词若仍要求带，
                    // 播报口有防叠加守卫兜底）。
                    String instr = withPersonaName(
                            AiPrompts.get(
                                    NotificationService.this,
                                    AiPrompts.KEY_SUMMARY,
                                    SUMMARY_PROMPT_DEFAULT));
                    // v1099: 恶劣天气预警上下文注入
                    // （与记忆本素材同构的一段参考料）：
                    // 账本里有未过期的有效预警才带，
                    // 让摘要碰上出门/行程类通知时能顺
                    // 带一句；没有就一字不加。
                    String sevWx = "";
                    try {
                        sevWx = SevereWx.currentAlert(
                                NotificationService.this);
                    } catch (Throwable ignored) {
                    }
                    // v1143: 出行日模式——行程日摘要
                    // 对证件/检票类通知优先转述（出
                    // 行提级在引擎侧 updateTravelMode
                    // 落 travelDate，本处只顺势偏置）。
                    String travelBias = "";
                    try {
                        android.content.SharedPreferences
                                tpl = getSharedPreferences(
                                        "flymebobo_places",
                                        android.content.Context
                                                .MODE_PRIVATE);
                        String tday = new java.text
                                .SimpleDateFormat(
                                        "yyyy-MM-dd",
                                        java.util.Locale.US)
                                                .format(new java
                                                        .util.Date());
                        if (tday.equals(tpl.getString(
                                "travelDate", ""))) {
                            travelBias = "\n他今天有行程"
                                    + "（赶车/赶飞机），证"
                                    + "件、检票、登机、发车"
                                    + "类通知请优先转述。";
                        }
                    } catch (Throwable ignored) {
                    }
                    String[] relMat = new String[]{"", ""};
                    try {
                        android.content.SharedPreferences feats =
                                getSharedPreferences(
                                        "flymebobo_features",
                                        android.content.Context
                                                .MODE_PRIVATE);
                        if (feats.getBoolean("aiMemory", true)) {
                            relMat = XinyuPeopleTodo
                                    .relationMaterial(
                                            NotificationService.this,
                                            itemsText, true);
                        } else {
                            relMat[1] = "没用上：记忆本开关关着";
                        }
                    } catch (Throwable ignored) {
                    }
                    final String[] relMatFinal = relMat;
                    String prompt = instr + relMat[0]
                            // v1365: 摘要也带具体时间 + 不许编
                            // （预览 Q2 口径：一处改法多处用）。
                            // 只改提示词，不做本地兜底校验——
                            // 摘要里的时间多是引用通知原文，
                            // 错钟点那套「说现在」句式不适用。
                            + "\n" + XinyuTime.timeBlock()
                            + (sevWx.isEmpty() ? ""
                                    : "\n当前有一条恶劣天气"
                                            + "提醒（供参考：如"
                                            + "果下面的通知与出"
                                            + "门、行程有关，可"
                                            + "以在摘要里顺带一"
                                            + "句；无关就不要提）"
                                            + "：「" + sevWx
                                            + "」")
                            + travelBias
                            + "\n下面是手机通知收纳盒里的"
                            + itemCount
                            + "条通知：\n"
                            + itemsText
                            + "只输出一个 JSON 对象，不要解释。"
                            + "输出格式：{\"summary\":\"按上面"
                            + "要求写的摘要，没有值得总结的就"
                            + "空字符串\"}";
                    String out = aiChatOnce(apiBase, apiKey,
                            apiModel, prompt);
                    if (out == null) {
                        return;
                    }
                    try {
                        int l = out.indexOf('{');
                        int r = out.lastIndexOf('}');
                        if (l < 0 || r <= l) {
                            FileLog.i("Light ai summary bad json");
                            return;
                        }
                        org.json.JSONObject j =
                                new org.json.JSONObject(
                                        out.substring(l, r + 1));
                        String summary = j.optString("summary",
                                "");
                        android.content.Intent result =
                                new android.content.Intent(
                                        ACTION_AI_RESULT);
                        result.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
                        result.putExtra("sig", sig);
                        result.putExtra("seq", seq);
                        result.putExtra("summaryText", summary);
                        // v914: 本份摘要的实际生成通道
                        // （aiChatOnce 同线程落账的
                        // provenance），共享槽打标用。
                        String sumSrc = aiProvTl.get();
                        result.putExtra("summarySrc",
                                sumSrc == null ? "" : sumSrc);
                        sendBroadcast(result);
                        XinyuEnh.recordSummaryMaterial(
                                NotificationService.this,
                                summary, relMatFinal[1],
                                itemsText);
                        // v1205: 今日摘要计数落账（总览
                        // 卡三计数之一；与心语
                        // xinyuFireCount 同账同口径，
                        // 摘要真生成非空才 +1，自然日
                        // 清零，本版起记不补旧账）。
                        if (summary != null
                                && !summary.trim()
                                        .isEmpty()) {
                            try {
                                android.content
                                        .SharedPreferences
                                        places =
                                        getSharedPreferences(
                                                "flymebobo_places",
                                                android.content
                                                        .Context
                                                        .MODE_PRIVATE);
                                String today = new java
                                        .text
                                        .SimpleDateFormat(
                                                "yyyy-MM-dd",
                                                java.util
                                                        .Locale
                                                        .US)
                                        .format(new java
                                                .util
                                                .Date());
                                android.content
                                        .SharedPreferences
                                        .Editor ed =
                                        places.edit();
                                if (!today.equals(
                                        places.getString(
                                                "summaryFireDate",
                                                ""))) {
                                    ed.putString(
                                            "summaryFireDate",
                                            today);
                                    ed.putInt(
                                            "summaryFireCount",
                                            1);
                                } else {
                                    ed.putInt(
                                            "summaryFireCount",
                                            places.getInt(
                                                    "summaryFireCount",
                                                    0) + 1);
                                }
                                ed.apply();
                            } catch (Throwable ignored) {
                            }
                        }
                        FileLog.i("Light ai summary sig=" + sig
                                + " model=" + apiModel);
                    } catch (Throwable t) {
                        FileLog.i("Light ai summary fail: "
                                + t.getMessage());
                    }
                }
            }).start();
        }
    }

    /** v614: 一次 OpenAI 兼容 chat 调用（系统词固定
     * 为通知整理助手），返回 message content；任何
     * 失败返回 null 并记日志。 */
    /** v794: 手动识别骨架（wei 06:17/06:18
     * 定）——AI 不只判种类，还要按种类把卡面
     * 字段从原文原样摘回，平铺一个 JSON：每
     * 个种类有自己的字段集（以本地卡面字段为
     * 准），字段只摘原文里有的、不许改写不许
     * 推算，没有填空串。回来后由 InfoParse.
     * assembleAiCard 逐字段验真组卡。 */
    private static String manualPromptSkeleton(
            boolean screen) {
        return (screen
                ? "下面是一段文字（来自屏幕识"
                        + "别），判断它是不是火车票、"
                        + "机票、快递、账单、电影票、"
                        + "演出票、汽车票、门票、会议邀"
                        + "请，或包含取件码/取餐码。只"
                        + "输出一个 JSON 对象，不要解"
                        + "释。\n"
                : "下面是一段文字（可能来自通知"
                        + "或屏幕识别），判断它是不是"
                        + "火车票、机票、快递、账单、"
                        + "电影票、演出票、汽车票、门"
                        + "票、会议邀请，或包含取件码/"
                        + "取餐码。只输出一个 JSON 对"
                        + "象，不要解释。\n")
                + "格式：{\"kind\":"
                + "\"train/flight/courier/bill/movie"
                + "/show/bus/ticket/meeting/code/none\",\"code\":\"码"
                + "或空\",\"label\":\"取件码"
                + "/取餐码或空\",\"reply\":"
                + "\"kind 为 none 时用一句话"
                + "概括这段文字讲了什么，否则"
                + "空\",\"title\":\"\",\"from\":\"\","
                + "\"to\":\"\",\"date\":\"\",\"time\":\"\","
                + "\"seat\":\"\",\"gate\":\"\",\"order\":\"\","
                + "\"amount\":\"\",\"venue\":\"\","
                + "\"hall\":\"\",\"tail\":\"\","
                + "\"ttype\":\"\",\"status\":\"\","
                + "\"source\":\"\"}\n"
                + "除 kind/code/label/reply 外，再按"
                + "种类把卡面字段从原文里摘出来填"
                + "进对应键：train 车次填 title、出"
                + "发站 from、到达站 to、日期 "
                + "date、发车时间 time、座位 seat"
                + "（连车厢一起摘，如 05车无座、"
                + "07车14号下铺、08车08C，不带一"
                + "等座二等座这类席别词）、检票口"
                + "编号 gate、订单号 order；"
                + "flight 航班号 title、出发机场 "
                + "from、到达机场 to、日期 date、"
                + "起飞时间 time、座位 seat、登机"
                + "口编号 gate；courier 快递公司 "
                + "title、运单号 order、当前状态 "
                + "status、所在驿站 venue、关联取"
                + "件码 code；bill 银行 title、金"
                + "额 amount（带 ¥ 原样）、到期或"
                + "账单日期 date、卡尾号 tail；"
                + "movie 片名 title、影院 venue、"
                + "影厅 hall、日期 date、开场时间 "
                + "time、座位 seat、取票码 code；"
                + "show 演出名 title、场馆 venue、"
                + "日期 date、开演时间 time、座位"
                + "或区域 seat、取票码 code；bus "
                + "班次 title、出发站 from、到达"
                + "站 to、日期 date、发车时间 "
                + "time、座位 seat、检票口编号 "
                + "gate、取票码或乘车码 code；"
                + "ticket 名称 title、场馆或地点 "
                + "venue、使用日期 date、时间 "
                + "time、票种 ttype、入园码或取票"
                + "码 code；meeting 会议主题 "
                + "title、地点 venue（线上会议填"
                + "空）、日期 date、开始时间 "
                + "time、发起人 source、会议号 "
                + "code；code 码填 code、label "
                + "填取件码或取餐码、出处（商家或"
                + "驿站）source。所有字段只摘原文"
                + "里有的，原样摘录，不许改写、不"
                + "许推算，没有就填空字符串。\n";
    }

    /** v794: 从 AI 回包 JSON 里摘平铺字段（空
     * 的不放），交给 InfoParse 验真组卡。 */
    private static java.util.Map<String, String>
            pickAiFields(org.json.JSONObject jo) {
        java.util.Map<String, String> m =
                new java.util.HashMap<>();
        String[] keys = {"title", "from", "to",
                "date", "time", "seat", "gate",
                "order", "amount", "venue", "hall",
                "tail", "ttype", "status", "source",
                "code"};
        for (String k : keys) {
            String v = jo.optString(k, "").trim();
            if (!v.isEmpty()) {
                m.put(k, v);
            }
        }
        return m;
    }

    /** v794: code 类字段集计数（码/label/出处，
     * 只记数不做四核心判定——wei 06:21 定，码
     * 类不套 ≥4 门槛）。 */
    private static int[] pickCodeCounts(
            org.json.JSONObject jo, String text,
            String code, String label) {
        String src = jo.optString("source", "")
                .trim();
        boolean srcOk = !src.isEmpty()
                && text.replaceAll("\\s+", "")
                        .contains(src.replaceAll(
                                "\\s+", ""));
        int n = (code != null && !code.isEmpty()
                ? 1 : 0)
                + (label != null && !label.isEmpty()
                        ? 1 : 0)
                + (srcOk ? 1 : 0);
        return new int[]{n, n};
    }

    /** v805: 从 AI 回包里摘第一个完整可解析的
     * JSON 对象——thinking 模型（如 qwen3-vl
     * -thinking）的回包前面常挂长段思考文本，
     * 旧写法 indexOf('{') 到 lastIndexOf('}')
     * 整段截，思考里的花括号或尾部截断都会把
     * 真 JSON 拖坏。逐个 '{' 起点做括号配平
     * 扫描（认字符串与转义），摘出对象就试解
     * 析，带 kind 的优先；全摘不出返回 null
     * （调用方按无 JSON / 失败口径走）。原
     * 只供文字链两个 handler，v1015 起图片链
     * 也改走它（并接 salvageAiJson 抢救）。 */
    private static org.json.JSONObject
            extractAiJson(String out) {
        if (out == null) {
            return null;
        }
        org.json.JSONObject firstParsed = null;
        int n = out.length();
        for (int i = 0; i < n; i++) {
            if (out.charAt(i) != '{') {
                continue;
            }
            int depth = 0;
            boolean inStr = false;
            boolean esc = false;
            int end = -1;
            for (int j = i; j < n; j++) {
                char c = out.charAt(j);
                if (inStr) {
                    if (esc) {
                        esc = false;
                    } else if (c == '\\') {
                        esc = true;
                    } else if (c == '"') {
                        inStr = false;
                    }
                    continue;
                }
                if (c == '"') {
                    inStr = true;
                } else if (c == '{') {
                    depth++;
                } else if (c == '}') {
                    depth--;
                    if (depth == 0) {
                        end = j;
                        break;
                    }
                }
            }
            if (end < 0) {
                continue;
            }
            try {
                org.json.JSONObject jo =
                        new org.json.JSONObject(
                                out.substring(i,
                                        end + 1));
                if (jo.has("kind")) {
                    return jo;
                }
                if (firstParsed == null) {
                    firstParsed = jo;
                }
            } catch (Throwable ignored) {
                // 这个起点不是真 JSON，换下一个。
            }
        }
        return firstParsed;
    }

    /** v1015: 手动识别回包的已知平铺字段集
     * （与 manualPromptSkeleton 的格式一致）——
     * salvageAiJson 逐字段抢救时只认这些键。 */
    private static final String[] AI_JSON_KEYS = {
            "kind", "code", "label", "reply",
            "title", "from", "to", "date", "time",
            "seat", "gate", "order", "amount",
            "venue", "hall", "tail", "ttype",
            "status", "source"};

    /** v1015: 残缺 JSON 抢救——AI 回包被截断或
     * 漏引号时（真机实锤：模型把 "time":"" 写成
     * "time":"seat":""，正文其实完整可用），
     * extractAiJson 严格摘取失败后先在这里修一
     * 轮再落 kind=none。两条保守路线，任一修好
     * 且带 kind 才收，并打 salvage 日志：
     * A 截断补全——字符串未闭合就补引号、括号
     * 按栈补齐，只治尾部截断；
     * B 逐字段抠取——按已知字段集逐个用
     * 「"键":"值"」形状从原文抠字符串值（值里
     * 的坏字段最多抠错自己一项，下游票类走
     * assembleAiCard 逐字段对原文验真、码类要
     * 求原文含码，抠错的进不了卡）。
     * 两路都修不好返回 null，调用方按原路落
     * none/aiFail——抢救只捡原文真有的，绝不
     * 编造字段。 */
    private static org.json.JSONObject
            salvageAiJson(String out) {
        if (out == null) {
            return null;
        }
        int a = out.indexOf('{');
        if (a < 0) {
            return null;
        }
        String s = out.substring(a);
        // 路线 A：截断补全后试解析。
        try {
            String fixed = closeTruncatedJson(s);
            if (fixed != null) {
                org.json.JSONObject jo =
                        new org.json.JSONObject(fixed);
                if (jo.has("kind")) {
                    FileLog.i("Pick ai salvage"
                            + "=close-truncated");
                    return jo;
                }
            }
        } catch (Throwable ignored) {
        }
        // 路线 B：逐字段抠取已知字段。
        try {
            org.json.JSONObject jo =
                    new org.json.JSONObject();
            for (String k : AI_JSON_KEYS) {
                java.util.regex.Matcher m =
                        java.util.regex.Pattern
                                .compile("\""
                                        + java.util.regex
                                                .Pattern
                                                .quote(k)
                                        + "\"\\s*:\\s*\""
                                        + "((?:[^\"\\\\]"
                                        + "|\\\\.)*)\"")
                                .matcher(s);
                if (m.find()) {
                    jo.put(k, unescapeJsonString(
                            m.group(1)));
                }
            }
            if (jo.has("kind")) {
                FileLog.i("Pick ai salvage=fields"
                        + " n=" + jo.length());
                return jo;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** v1015: 把可能被截断的 JSON 文本补齐到可
     * 解析：扫描跟踪字符串/转义状态与括号栈；
     * 末尾悬着转义符先摘掉，字符串未闭合补引
     * 号，末尾停在冒号/逗号后补空串值，最后按
     * 栈逆序补闭合括号。补完仍不可解析由调用
     * 方试解析时自然淘汰，这里不判对错。 */
    private static String closeTruncatedJson(
            String s) {
        java.util.ArrayDeque<Character> stack =
                new java.util.ArrayDeque<>();
        boolean inStr = false;
        boolean esc = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (inStr) {
                if (esc) {
                    esc = false;
                } else if (c == '\\') {
                    esc = true;
                } else if (c == '"') {
                    inStr = false;
                }
                continue;
            }
            if (c == '"') {
                inStr = true;
            } else if (c == '{' || c == '[') {
                stack.push(Character.valueOf(c));
            } else if (c == '}' || c == ']') {
                if (!stack.isEmpty()) {
                    stack.pop();
                }
            }
        }
        StringBuilder sb = new StringBuilder(s);
        if (esc) {
            // 末尾悬着一个转义反斜杠，摘掉再补。
            sb.setLength(sb.length() - 1);
        }
        if (inStr) {
            sb.append('"');
        } else {
            int j = sb.length() - 1;
            while (j >= 0
                    && Character.isWhitespace(
                            sb.charAt(j))) {
                j--;
            }
            if (j >= 0 && (sb.charAt(j) == ':'
                    || sb.charAt(j) == ',')) {
                sb.append("\"\"");
            }
        }
        while (!stack.isEmpty()) {
            char open = stack.pop().charValue();
            sb.append(open == '{' ? '}' : ']');
        }
        return sb.toString();
    }

    /** v1015: salvageAiJson 路线 B 抠到的原始
     * 字符串值做一遍 JSON 转义还原（引号/反斜
     * 杠/斜杠与 b f n r t 及 unicode 四位码点
     * 转义），认不出的转义原样保留反斜杠，不
     * 吞字。 */
    private static String unescapeJsonString(
            String v) {
        if (v == null || v.indexOf('\\') < 0) {
            return v;
        }
        StringBuilder sb = new StringBuilder(
                v.length());
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c != '\\' || i + 1 >= v.length()) {
                sb.append(c);
                continue;
            }
            char e = v.charAt(++i);
            switch (e) {
                case '"': sb.append('"'); break;
                case '\\': sb.append('\\'); break;
                case '/': sb.append('/'); break;
                case 'b': sb.append('\b'); break;
                case 'f': sb.append('\f'); break;
                case 'n': sb.append('\n'); break;
                case 'r': sb.append('\r'); break;
                case 't': sb.append('\t'); break;
                case 'u':
                    if (i + 4 < v.length()) {
                        try {
                            sb.append((char) Integer
                                    .parseInt(v
                                            .substring(
                                                    i + 1,
                                                    i + 5),
                                            16));
                            i += 4;
                        } catch (Throwable bad) {
                            sb.append('u');
                        }
                    } else {
                        sb.append('u');
                    }
                    break;
                default:
                    sb.append('\\').append(e);
                    break;
            }
        }
        return sb.toString();
    }

    /** v806: 手动文字链一腿 AI 回包的解析结果
     * ——借道腿与摘要路线腿共用同一套解析/验
     * 真/组卡（保证两腿口径完全一致，v794/
     * v805 管线不动）。 */
    private static class ManualAiOutcome {
        String kind = "none";
        String reply = "";
        InfoParse.Card card = null;
        String[] codeArr = null;
        boolean aiFail = false;
        String aiKind = "none";
        int aiFields = 0;
        int aiCores = 0;
        String aiFv = "";
    }

    /** v806: 把一腿的 AI 原始回包走完现行解析
     * 管线：extractAiJson 摘 JSON → 票类走
     * InfoParse.assembleAiCard 逐字段验真组卡
     * / code 类原文核对。ocrStyle=true 时带识
     * 屏链的回复口径（out==null 记 aiFail；有
     * 花括号却摘不出 JSON = 解析失败 aiFail；
     * 纯文本整段作 reply 出悬浮卡）——与 v805
     * 两条链各自的原行为逐项对齐。 */
    private ManualAiOutcome parseManualAiReply(
            String out, String text, boolean ocrStyle) {
        ManualAiOutcome r = new ManualAiOutcome();
        if (out == null) {
            if (ocrStyle) {
                r.aiFail = true;
            }
            return r;
        }
        try {
            org.json.JSONObject jo = extractAiJson(out);
            if (jo == null && out.indexOf('{') >= 0) {
                // v1015: 严格摘取失败先抢救一轮
                // （截断补全/逐字段抠取），修好照
                // 常走下面的验真组卡；修不好才落
                // 下面的 aiFail 分支。
                jo = salvageAiJson(out);
            }
            if (jo != null) {
                String k = jo.optString("kind", "none");
                r.aiKind = k;
                r.reply = jo.optString("reply", "");
                if ("train".equals(k)
                        || "flight".equals(k)
                        || "courier".equals(k)
                        || "movie".equals(k)
                        || "show".equals(k)
                        || "bus".equals(k)
                        || "ticket".equals(k)
                        || "meeting".equals(k)
                        || "bill".equals(k)) {
                    // v794: AI 摘字段 → 本地逐字
                    // 段验真组卡（assembleAiCard
                    // 内部含可信度门与四核心门）。
                    InfoParse.AiCardResult ar = InfoParse
                            .assembleAiCard(k, "screen",
                                    text,
                                    System
                                            .currentTimeMillis(),
                                    pickAiFields(jo));
                    r.aiFields = ar.fields;
                    r.aiCores = ar.cores;
                    r.aiFv = ar.fieldReport;
                    if (ar.card != null) {
                        r.kind = k;
                        r.card = ar.card;
                    }
                } else if ("code".equals(k)) {
                    String code = jo.optString("code", "")
                            .trim();
                    String label = jo.optString("label",
                            "取件码").trim();
                    int[] cc = pickCodeCounts(jo, text,
                            code, label);
                    r.aiFields = cc[0];
                    r.aiCores = cc[1];
                    if (!code.isEmpty()
                            && code.length() <= 12
                            && text.contains(code)
                            && code.matches(".*\\d.*")) {
                        // v840: 与图片链同款 label 检查
                        // （高-1 附带项）——AI 报的码若
                        // label 是验证码类，只回 vcode
                        // 展示、不落普通码卡。
                        if (label.contains("验证码")
                                || label.contains("校验码")
                                || label.contains("动态码")) {
                            r.kind = "vcode";
                        } else {
                            r.kind = "code";
                        }
                        r.codeArr = new String[]{code,
                                label.isEmpty()
                                        ? "取件码"
                                        : label,
                                ""};
                    }
                }
            } else if (out.indexOf('{') >= 0) {
                // v805: 有花括号却摘不出完整
                // JSON（thinking 截断/格式坏）
                // ——解析失败（手动链借此区分
                // 回退原因 borrow-parse）。
                r.aiFail = true;
            } else if (ocrStyle
                    && !out.trim().isEmpty()) {
                // 没按 JSON 回——整段当普通回
                // 复出悬浮卡（识屏链口径）。
                r.reply = out.trim();
            }
        } catch (Throwable t) {
            FileLog.i("Pick ai parse err " + t);
            if (ocrStyle && "none".equals(r.kind)
                    && r.reply.isEmpty()) {
                r.aiFail = true;
            }
        }
        return r;
    }

    /** v647: 手动识别的 AI 兜底——SystemUI 本地
     * 规则没认出的文字托过来，用当前 AI 通道判
     * 种类（票四类 / 取件取餐码）；v794 起票类
     * 改走 AI 摘字段 + 本地验真组卡（InfoParse
     * .assembleAiCard），码必须能在原文里找到
     * 才算数，验证码永不算。结果经
     * ACTION_MANUAL_RESULT 回 SystemUI。 */
    private void handleManualRecognize(Intent intent) {
        final String text = intent.getStringExtra("text");
        final String reqId = manualRequestId(intent);
        if (manualRequestSettled(reqId)) {
            FileLog.i("Manual late reply dropped chain=manual");
            return;
        }
        if (text == null || text.trim().isEmpty()) {
            sendManualResult("none", text, null, null,
                    reqId);
            return;
        }
        SharedPreferences features =
                getSharedPreferences("flymebobo_features", 0);
        // v805: NS 侧再判一道文字入口开关（防
        // 入口残留，门控主落点在各入口与
        // SystemUI）。
        if (!features.getBoolean(
                "manualRecognize", true)) {
            FileLog.i("Manual recognize skipped"
                    + " (text entry off)");
            sendManualResult("none", text, null, null,
                    reqId);
            return;
        }
        // v840: 验证码红线补门（全盘审计高-1）——
        // 分享/输入窗这条手动链此前全程无门：本地
        // 没认出时整段先送 Bing 搜索、再送借道/
        // BYOK，与识屏/选字/OCR 链的双层门不对齐。
        // 与 OCR 链同款：命中即整段不外送，只回
        // vcode 让 SystemUI 按规矩提示。
        if (looksLikeOcrVcode(text)) {
            FileLog.i("Manual recognize blocked"
                    + " vcode-like len=" + text.length());
            sendManualResult("vcode", text, null, null,
                    reqId);
            return;
        }
        if (!features.getBoolean("aiEnabled", true)) {
            sendManualResult("none", text, null, null,
                    reqId);
            return;
        }
        SharedPreferences aiPrefs =
                getSharedPreferences("flymebobo_ai", 0);
        final String key = multiKey(MultiApi.FN_MANUAL_TEXT, AiKey.decrypt(
                aiPrefs.getString("aiKey", "")));
        // v806: 文字链借道优先（wei 09:10/09:11
        // 定「文字先走免费」）——入口不再按全局
        // 通道/Key 先拦：先走借道腿，借道没成才
        // 回摘要路线；没 Key 又借道没成，才按旧
        // 口径回 none（在识别线程内收口）。
        // v807 更正（wei 09:21 定版：所有通道正
        // 常跟随选择，不搞文字链例外）：借道腿
        // 只在本行选免费时启用；选付费
        // 直走摘要路线，对账 miss=channel-byok。
        final boolean hasKey = key != null
                && !key.isEmpty();
        final String base = multiBase(MultiApi.FN_MANUAL_TEXT,
                aiPrefs.getString("aiBase",
                        "https://api.deepseek.com"));
        // v1201: 文字链只认文字行指派；未选/未就绪
        // 回旧 aiModel 投影兜底。aiManualModel 只
        // 服务图片链，文字链不读它、不串图片行。
        final String model = multiModel(MultiApi.FN_MANUAL_TEXT,
                aiPrefs.getString("aiModel",
                        "deepseek-chat"));
        final String clip = text.length() > 1500
                ? text.substring(0, 1500) : text;
        // v1015: 全链 25 秒总闸——截止点记在线程
        // 外，各腿等待按剩余额度现算；看门狗到点
        // 未结算就按失败口径（none）收尾。
        final long manualDeadline = System
                .currentTimeMillis()
                + MANUAL_TOTAL_BUDGET_MS;
        armManualDeadline(reqId, "manual",
                manualDeadline, new Runnable() {
                    @Override
                    public void run() {
                        sendManualResult("none", text,
                                null, null, reqId);
                    }
                });
        new Thread(new Runnable() {
            @Override
            public void run() {
                String kind = "none";
                InfoParse.Card card = null;
                String[] codeArr = null;
                String out = null;
                String aiKind = "none";
                int aiFields = 0;
                int aiCores = 0;
                long aiMs = -1;
                boolean aiFast = false;
                String aiFv = "";
                // v806: 最终出结果的路线、借道回
                // 退原因与实际模型（对账用，随回
                // 执透传 SystemUI）。
                String aiVia = "summary";
                String aiMiss = "";
                String usedModel = model;
                try {
                    String prompt =
                            manualPromptSkeleton(false)
                            + AiPrompts.get(
                                    NotificationService.this,
                                    AiPrompts.KEY_MANUAL,
                                    AiPrompts.MANUAL_DEFAULT)
                            + fetchPickSearchRef(
                                    NotificationService.this,
                                    text)
                            + "\n文字：\n"
                            + clip;
                    // v806: 文字链路由（wei 09:10/
                    // 09:11 定版）——第一腿借道免
                    // 费：不看全局通道开关，借道活
                    // 着先走它（AicyChat 对照实
                    // 测：免费模型读文字 3.4s 全
                    // 对，没必要先花钱）；fast 随
                    // manualTextFast（借道 fast 读
                    // aiFastOverride，本腿显式置位
                    // 开/关）。借道回 none、解析失
                    // 败、被本地门拦下、或超时/不
                    // 活 → 第二腿回摘要路线
                    // （aiChatOnce 常规口径：按全
                    // 局通道、BYOK 用摘要模型
                    // aiModel；思考口径随摘要侧现
                    // 状，manualTextFast 不往这条
                    // 腿塞 enable_thinking）。两腿
                    // 回包都走 parseManualAiReply
                    // 同一套解析/验真/组卡。
                    // v807 更正：借道腿跟随全局通
                    // 道（下方 useBorrow 门），通
                    // 道=byok 时整腿不启用，上文
                    // 「不看全局通道开关」作废。
                    boolean textFast =
                            NotificationService.this
                                    .getSharedPreferences(
                                            "flymebobo_features",
                                            0)
                                    .getBoolean(
                                            "manualTextFast",
                                            true);
                    long aiT0 = System
                            .currentTimeMillis();
                    // v1234: 借道第一腿只在文字行
                    // 选免费时启用；选付费整腿跳
                    // 过、直走付费腿。
                    boolean useBorrow =
                            NotificationService.this
                                    .aiFreeFirst(
                                            MultiApi.FN_MANUAL_TEXT);
                    String bOut = null;
                    boolean borrowTimedOut = false;
                    if (useBorrow) {
                        // v914: 借道腿开跑——药丸标=免费。
                        sendManualLeg(reqId, "free");
                        aiFastOverride.set(
                                Boolean.valueOf(textFast));
                        try {
                            // v809: 直问不带 ping 门
                            // （识屏场景 ping 必被短命
                            // 进程抢答毒掉，深查实证）。
                            // v846: 改带上限直问——没
                            // 定案即摘槽、置超时标记，
                            // 下方立即回退摘要路线，
                            // 不再等满 90 秒；迟到回
                            // 包被接收器丢弃，不二次
                            // 落卡。
                            // v1015: 上限 15 秒砍到
                            // 7 秒（MANUAL_TEXT_
                            // BORROW_SEC），且不超
                            // 过总闸剩余额度；额度已
                            // 耗尽整腿跳过（bOut 保
                            // 持 null、按超时归因）。
                            long borrowSec = Math.min(
                                    MANUAL_TEXT_BORROW_SEC,
                                    manualRemainSec(
                                            manualDeadline));
                            if (borrowSec > 0L) {
                                bOut = aicyAskDirectTimed(
                                        "你是通知整理助手，只输出 JSON。",
                                        prompt, borrowSec,
                                        reqId, "manual");
                                borrowTimedOut =
                                        Boolean.TRUE
                                                .equals(
                                                        aicyAwaitTimedOut
                                                                .get());
                            } else {
                                borrowTimedOut = true;
                            }
                            aicyAwaitTimedOut.remove();
                        } finally {
                            aiFastOverride.remove();
                        }
                    }
                    ManualAiOutcome bOc = bOut == null
                            ? null
                            : parseManualAiReply(bOut,
                                    text, false);
                    // v1021: 借道腿自己判 none 且带回
                    // 复文（结构化 JSON 可解析、结论明
                    // 确）就是一份完整答案，直接采纳、
                    // 不再转摘要路线把同一问题重问一
                    // 遍（wei 那单借道与摘要两腿回的
                    // 都是 kind=none+reply，白等一轮）。
                    // 仍回退的只剩：没回包/超时（bOut
                    // 空）、解析失败（aiFail，reply
                    // 必空）、AI 报了种类却被本地验真
                    // 拦下（borrow-rejected，复核设计
                    // 不动）。
                    if (bOc != null
                            && (!"none".equals(bOc.kind)
                                    || ("none".equals(
                                            bOc.aiKind)
                                            && !bOc.reply
                                                    .isEmpty()))) {
                        kind = bOc.kind;
                        card = bOc.card;
                        codeArr = bOc.codeArr;
                        aiKind = bOc.aiKind;
                        aiFields = bOc.aiFields;
                        aiCores = bOc.aiCores;
                        aiFv = bOc.aiFv;
                        out = bOut;
                        aiVia = "borrow";
                        aiFast = textFast;
                        usedModel = "aicy-borrow";
                    } else {
                        if (!useBorrow) {
                            // v1234: 选付费，借道腿不先行，
                            // 直走付费腿、失败不回借道。
                            aiMiss = "paid-selected";
                        } else if (borrowTimedOut) {
                            // v846: 借道没定案、已
                            // 摘槽换通道（回退动作
                            // 与 borrow-null 同路，
                            // 只是归因分开记）。
                            // v1015: 上限已改 7 秒，
                            // 归因随之记 timeout7s。
                            aiMiss = "borrow-timeout7s";
                        } else if (bOut == null) {
                            aiMiss = "borrow-null";
                        } else if (bOc.aiFail) {
                            aiMiss = "borrow-parse";
                        } else if ("none".equals(
                                bOc.aiKind)) {
                            aiMiss = "borrow-none";
                        } else {
                            aiMiss = "borrow-rejected";
                        }
                        FileLog.i((useBorrow
                                ? "Pick text borrow miss"
                                : "Pick text borrow skipped")
                                + " -> summary route ("
                                + aiMiss + ")");
                        if (hasKey) {
                            // v914: 付费腿开跑——药丸标
                            // 即时从免费换成付费。
                            sendManualLeg(reqId, "paid");
                            // v854: 付费腿加 15 秒上
                            // 限（aiChatOnceTimed，
                            // 手动文字链专用）——超
                            // 时摘槽回 null、结果直
                            // 接定 none（未识别），
                            // 不再挂着等满程。
                            // v856: 付费腿同样认
                            // manualTextFast——借道腿
                            // 同款 aiFastOverride 置
                            // 位，Timed 版会把覆盖带
                            // 进工作线程（此前付费腿
                            // 不认这个开关、思考模型
                            // 能拖到 80 秒以上）。
                            aiFastOverride.set(
                                    Boolean.valueOf(
                                            textFast));
                            try {
                                // v1015: 付费腿 15 秒
                                // 上限再与总闸剩余额
                                // 度取小；额度耗尽整
                                // 腿跳过（out 保持
                                // null、结果定 none，
                                // 总闸看门狗也会兜底
                                // 收尾）。
                                long paidSec = Math.min(
                                        MANUAL_TEXT_PAID_SEC,
                                        manualRemainSec(
                                                manualDeadline));
                                if (paidSec > 0L) {
                                    out = aiChatOnceTimedPaidOnly(
                                            base, key,
                                            model, prompt,
                                            paidSec, reqId,
                                            "manual");
                                }
                            } finally {
                                aiFastOverride.remove();
                            }
                            // v1151: 付费腿实际走了委托
                            // 生成 → 忙碌药丸来源标补正
                            // 为「共享」（腿宣告时还不知
                            // 道会不会委托）。
                            if (out != null && "shared"
                                    .equals(aiProvTl.get())) {
                                sendManualLeg(reqId,
                                        "shared");
                            }
                            if (Boolean.TRUE.equals(
                                    manualPaidTimedOut
                                            .get())) {
                                FileLog.i("Manual recog"
                                        + " paid timeout15s"
                                        + " -> none");
                            }
                            manualPaidTimedOut.remove();
                            ManualAiOutcome sOc =
                                    parseManualAiReply(
                                            out, text,
                                            false);
                            kind = sOc.kind;
                            card = sOc.card;
                            codeArr = sOc.codeArr;
                            aiKind = sOc.aiKind;
                            aiFields = sOc.aiFields;
                            aiCores = sOc.aiCores;
                            aiFv = sOc.aiFv;
                        }
                        // 没 Key 又借道没成：维持
                        // 旧口径，结果保持 none 空
                        // 值回去。
                    }
                    aiMs = System.currentTimeMillis()
                            - aiT0;
                } catch (Throwable t) {
                    FileLog.i("Manual recognize ai err " + t);
                }
                // v790: AI 回包记账——kind 是本地核对
                // 后的最终种类，aiKind 是 AI 自己报的
                // 种类：aiKind=none 是 AI 没认出，
                // aiKind 有种类而 kind=none 是回来被
                // 本地核对拦了。kind=none 时带回包前
                // 120 字（压平空白），不打整段。
                String rawFlat = "";
                if ("none".equals(kind) && out != null) {
                    String flat = out.replaceAll(
                            "\\s+", " ").trim();
                    rawFlat = flat.length() > 120
                            ? flat.substring(0, 120)
                            : flat;
                }
                String rawHead = rawFlat.isEmpty()
                        ? "" : " raw=" + rawFlat;
                FileLog.i("Pick ai reply kind=" + kind
                        + " aiKind=" + aiKind
                        + " fields=" + aiFields
                        + " cores=" + aiCores
                        + " model=" + usedModel
                        + " ms=" + aiMs
                        + " fast=" + aiFast
                        + " via=" + aiVia
                        + " fv=" + aiFv + rawHead);
                sendManualResult(kind, text, card,
                        codeArr, aiKind, aiFields,
                        aiCores, usedModel, rawFlat,
                        aiFv, aiMs, aiFast, aiVia,
                        aiMiss, reqId);
            }
        }, "manual-ai").start();
    }

    /** v914: 来源标签——手动识别每条腿开跑前喊一
     * 声当前腿的通道（借道=free / 自带 Key=paid），
     * SystemUI 忙碌药丸据此挂标、转腿时即时换标。
     * 只报腿、不带结果；reqId 对不上在飞请求的在
     * SystemUI 侧丢弃。 */
    private void sendManualLeg(String reqId, String leg) {
        if (reqId == null || reqId.isEmpty()) {
            return;
        }
        try {
            Intent it = new Intent(ACTION_MANUAL_LEG);
            it.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
            it.putExtra("reqId", reqId);
            it.putExtra("leg", leg);
            sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    private void sendManualResult(String kind, String text,
            InfoParse.Card card, String[] codeArr,
            String reqId) {
        sendManualResult(kind, text, card, codeArr,
                "none", 0, 0, "", "", "", -1L,
                false, "", "", reqId);
    }

    /** v805: 带 AI 记账 extras 的全量版——aiKind/
     * fields/cores/model/raw/fv（字段验真去
     * 留），SystemUI 侧落 Pick text reply 对
     * 账行（NS 本地行不进导出）。 */
    private void sendManualResult(String kind, String text,
            InfoParse.Card card, String[] codeArr,
            String aiKind, int aiFields,
            int aiCores, String aiModel,
            String aiRaw, String aiFv,
            long aiMs, boolean aiFast,
            String aiVia, String aiMiss,
            String reqId) {
        if (!claimManualSend(reqId, "manual")) {
            return;
        }
        try {
            Intent it = new Intent(ACTION_MANUAL_RESULT);
            it.putExtra("reqId", reqId);
            it.putExtra("manualChain", "manual");
            it.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
            it.putExtra("kind", kind);
            it.putExtra("text", text == null ? "" : text);
            it.putExtra("aiKind", aiKind);
            it.putExtra("aiFields", aiFields);
            it.putExtra("aiCores", aiCores);
            it.putExtra("aiModel", aiModel);
            it.putExtra("aiRaw", aiRaw);
            it.putExtra("aiMs", aiMs);
            it.putExtra("aiFast", aiFast);
            it.putExtra("aiFv", aiFv);
            // v806: 出结果路线（borrow/summary）
            // 与借道回退原因，SystemUI 对账行用。
            it.putExtra("aiVia", aiVia);
            it.putExtra("aiMiss", aiMiss);
            if (card != null) {
                it.putExtra("cTitle", card.title);
                it.putExtra("cSub", card.sub);
                it.putExtra("cExtra", card.extra);
                it.putExtra("cCopy", card.copyText);
                it.putExtra("cEvent", card.eventTime);
                it.putExtra("cEnd", card.endTime);
                it.putExtra("cFp", card.fp);
                it.putExtra("cId", card.id);
            }
            if (codeArr != null) {
                it.putExtra("code", codeArr[0]);
                it.putExtra("codeLabel", codeArr[1]);
                it.putExtra("cabinet",
                        codeArr.length > 2 ? codeArr[2] : "");
            }
            sendBroadcast(it);
        } catch (Throwable t) {
            FileLog.i("Manual result send fail " + t);
        }
    }

    /** v733: 验证码特征（与 SystemUI 投递口同一
     * 口径）：短文本（≤300 字）+ 验证码语义词 +
     * 4–8 位数字码。命中整段不外送——wei 的老红
     * 线，SystemUI 已拦一道，这里再拦一道。 */
    private static boolean looksLikeOcrVcode(
            String body) {
        if (body == null || body.length() > 300) {
            return false;
        }
        // v1096: 词族与 BW 提码关键词族、BW 同名
        // 谓词、VoiceAnnouncer.containsVcode 对
        // 齐成同一套（补确认码 / 安全码 / 一次性
        // 密码与英文词），别再两边打架。
        boolean word = body.contains("验证码")
                || body.contains("校验码")
                || body.contains("动态码")
                || body.contains("验证代码")
                || body.contains("确认码")
                || body.contains("安全码")
                || body.contains("一次性密码");
        if (!word) {
            String low = body.toLowerCase(
                    java.util.Locale.ROOT);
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
        return java.util.regex.Pattern
                .compile("\\d{4,8}")
                .matcher(body).find();
    }

    /** v733: 识屏 OCR 专线——SystemUI 把 OCR 全
     * 文托过来，不经手动识别入口、不做本地规则
     * 前置解析，整段直喂 AI：通道同现有 AI 通道
     * （aiChatOnce：借道优先、自带 Key 回退），
     * 提示词 = 结构化骨架 + AiPrompts 的手动识
     * 别词（KEY_MANUAL）。v794 起结构化输出除
     * {kind, code, label, reply} 外带各 kind 的
     * 摘录字段：由 InfoParse.assembleAiCard 逐
     * 字段验真组卡（本地认出以本地为准、AI 补
     * 全纠正；纯 AI 组卡过可信度门 + 票类四核
     * 心 ≥4），码必须能在原文里找到才算数；没
     * 认出时 reply 带 AI 的一句话回复，
     * SystemUI 出悬浮卡。结果经
     * ACTION_OCR_AI_RESULT 回 SystemUI。 */
    private void handleOcrAiRecognize(Intent intent) {
        final String text = intent.getStringExtra("text");
        // v790: review=本地已落卡后的 AI 复核，结
        // 果透传回 SystemUI 静默补字段（判断逻辑
        // 与普通识别完全一致，只多这个标记）。
        final boolean review =
                intent.getBooleanExtra("review", false);
        final String reqId = manualRequestId(intent);
        final String reqChain = review
                ? "ocr-review" : "ocr";
        if (manualRequestSettled(reqId)) {
            FileLog.i("Manual late reply dropped chain="
                    + reqChain);
            return;
        }
        if (text == null || text.trim().isEmpty()) {
            sendOcrAiResult("none", text, "", null,
                    null, false, false, review, reqId,
                    reqChain);
            return;
        }
        if (looksLikeOcrVcode(text)) {
            FileLog.i("OCR ai blocked vcode-like len="
                    + text.length());
            sendOcrAiResult("vcode", text, "", null,
                    null, false, false, review, reqId,
                    reqChain);
            return;
        }
        SharedPreferences features =
                getSharedPreferences("flymebobo_features", 0);
        // v805: NS 侧再判一道文字入口开关（防
        // 入口残留；复核路径同属文字链，一并门）。
        if (!features.getBoolean(
                "manualRecognize", true)) {
            FileLog.i("OCR ai recognize skipped"
                    + " (text entry off)");
            sendOcrAiResult("none", text, "", null,
                    null, false, false, review, reqId,
                    reqChain);
            return;
        }
        if (!features.getBoolean("aiEnabled", true)) {
            sendOcrAiResult("none", text, "", null,
                    null, true, false, review, reqId,
                    reqChain);
            return;
        }
        SharedPreferences aiPrefs =
                getSharedPreferences("flymebobo_ai", 0);
        final String key = multiKey(MultiApi.FN_MANUAL_TEXT, AiKey.decrypt(
                aiPrefs.getString("aiKey", "")));
        // v806: 文字链借道优先（wei 09:10/09:11
        // 定）——入口不再按全局通道/Key 先拦：
        // 先走借道腿，借道没成才回摘要路线；没
        // Key 又借道没成，才按旧 noKey 口径回
        // aiOff（在识别线程内收口）。验证码前置
        // 门在本方法入口、两腿之前，不变。
        final boolean hasKey = key != null
                && !key.isEmpty();
        final String base = multiBase(MultiApi.FN_MANUAL_TEXT,
                aiPrefs.getString("aiBase",
                        "https://api.deepseek.com"));
        // v1201: OCR 文字链归文字行（输入是 OCR
        // 全文、入口开关 manualRecognize 与文字链
        // 同门；归属待 wei 定，见交付说明）。未选
        // 回旧 aiModel 投影兜底，不串图片行。
        final String model = multiModel(MultiApi.FN_MANUAL_TEXT,
                aiPrefs.getString("aiModel",
                        "deepseek-chat"));
        final String clip = text.length() > 1500
                ? text.substring(0, 1500) : text;
        // v1015: 全链 25 秒总闸（同分享链口径）——
        // 看门狗到点未结算就按失败口径（none +
        // aiFail）收尾，复核链同闸。
        final long manualDeadline = System
                .currentTimeMillis()
                + MANUAL_TOTAL_BUDGET_MS;
        armManualDeadline(reqId, reqChain,
                manualDeadline, new Runnable() {
                    @Override
                    public void run() {
                        sendOcrAiResult("none", text,
                                "", null, null, false,
                                true, review, reqId,
                                reqChain);
                    }
                });
        new Thread(new Runnable() {
            @Override
            public void run() {
                String kind = "none";
                String reply = "";
                InfoParse.Card card = null;
                String[] codeArr = null;
                boolean aiFail = false;
                String out = null;
                String aiKind = "none";
                int aiFields = 0;
                int aiCores = 0;
                long aiMs = -1;
                boolean aiFast = false;
                String aiFv = "";
                // v806: 最终出结果的路线、借道回
                // 退原因、实际模型与 noKey 收口标
                // 记（对账用，随回执透传 SystemUI）。
                String aiVia = "summary";
                String aiMiss = "";
                String usedModel = model;
                boolean forceAiOff = false;
                try {
                    String prompt =
                            manualPromptSkeleton(true)
                            + AiPrompts.get(
                                    NotificationService.this,
                                    AiPrompts.KEY_MANUAL,
                                    AiPrompts.MANUAL_DEFAULT)
                            + fetchPickSearchRef(
                                    NotificationService.this,
                                    text)
                            + "\n文字：\n"
                            + clip;
                    // v806: 文字链路由（wei 09:10/
                    // 09:11 定版，同 handleManual
                    // Recognize 口径）：第一腿借道
                    // 免费（不看全局通道开关，fast
                    // 随 manualTextFast）；借道回
                    // none、解析失败、被本地门拦
                    // 下、或超时/不活 → 第二腿回
                    // 摘要路线（aiChatOnce 常规口
                    // 径 + 摘要模型 aiModel，思考
                    // 口径随摘要侧现状）。复核腿
                    // （review）共用同一路由。
                    // v856 更正：第二腿自 v856 起
                    // 不再随摘要侧现状——改走
                    // aiChatOnceTimed 15 秒上限、
                    // fast 同样随 manualTextFast
                    // （见下方付费腿注释）。两腿
                    // 回包都走 parseManualAiReply
                    // 同一套解析/验真/组卡。
                    // v807 更正：借道腿跟随全局通
                    // 道（下方 useBorrow 门），通
                    // 道=byok 时整腿不启用，上文
                    // 「不看全局通道开关」作废。
                    boolean textFast =
                            NotificationService.this
                                    .getSharedPreferences(
                                            "flymebobo_features",
                                            0)
                                    .getBoolean(
                                            "manualTextFast",
                                            true);
                    long aiT0 = System
                            .currentTimeMillis();
                    // v1234: 借道第一腿只在文字行
                    // 选免费时启用；选付费整腿跳
                    // 过、直走付费腿。
                    boolean useBorrow =
                            NotificationService.this
                                    .aiFreeFirst(
                                            MultiApi.FN_MANUAL_TEXT);
                    String bOut = null;
                    boolean borrowTimedOut = false;
                    if (useBorrow) {
                        // v914: 借道腿开跑——药丸标=免费。
                        sendManualLeg(reqId, "free");
                        aiFastOverride.set(
                                Boolean.valueOf(textFast));
                        try {
                            // v809: 直问不带 ping 门
                            // （识屏场景 ping 必被短命
                            // 进程抢答毒掉，深查实证）。
                            // v863: 与分享链同口径改
                            // 带上限定时直问；超时摘
                            // 槽并登记请求归属，迟到
                            // 回包按 reqId 丢弃。
                            // v1015: 上限同分享链砍
                            // 到 7 秒且不超总闸剩余
                            // 额度；额度耗尽整腿跳
                            // 过、按超时归因。
                            long borrowSec = Math.min(
                                    MANUAL_TEXT_BORROW_SEC,
                                    manualRemainSec(
                                            manualDeadline));
                            if (borrowSec > 0L) {
                                bOut = aicyAskDirectTimed(
                                        "你是通知整理助手，只输出 JSON。",
                                        prompt, borrowSec,
                                        reqId, reqChain);
                                borrowTimedOut =
                                        Boolean.TRUE
                                                .equals(
                                                        aicyAwaitTimedOut
                                                                .get());
                            } else {
                                borrowTimedOut = true;
                            }
                            aicyAwaitTimedOut.remove();
                        } finally {
                            aiFastOverride.remove();
                        }
                    }
                    ManualAiOutcome bOc = bOut == null
                            ? null
                            : parseManualAiReply(bOut,
                                    text, true);
                    if (bOc != null
                            && (!"none".equals(bOc.kind)
                                    || !bOc.reply
                                            .isEmpty())) {
                        kind = bOc.kind;
                        reply = bOc.reply;
                        card = bOc.card;
                        codeArr = bOc.codeArr;
                        aiKind = bOc.aiKind;
                        aiFields = bOc.aiFields;
                        aiCores = bOc.aiCores;
                        aiFv = bOc.aiFv;
                        out = bOut;
                        aiVia = "borrow";
                        aiFast = textFast;
                        usedModel = "aicy-borrow";
                    } else {
                        if (!useBorrow) {
                            // v1234: 选付费，借道腿不先行，
                            // 直走付费腿、失败不回借道。
                            aiMiss = "paid-selected";
                        } else if (borrowTimedOut) {
                            // v1015: 借道上限已改
                            // 7 秒，归因随之更新。
                            aiMiss = "borrow-timeout7s";
                        } else if (bOut == null) {
                            aiMiss = "borrow-null";
                        } else if (bOc.aiFail) {
                            aiMiss = "borrow-parse";
                        } else if ("none".equals(
                                bOc.aiKind)) {
                            aiMiss = "borrow-none";
                        } else {
                            aiMiss = "borrow-rejected";
                        }
                        FileLog.i((useBorrow
                                ? "Pick text borrow miss"
                                : "Pick text borrow skipped")
                                + " -> summary route ("
                                + aiMiss + ")");
                        if (hasKey) {
                            // v914: 付费腿开跑——药丸标
                            // 即时从免费换成付费。
                            sendManualLeg(reqId, "paid");
                            // v856: 本腿与 handleManual
                            // Recognize 付费腿同口径
                            // ——15 秒上限（aiChatOnce
                            // Timed）+ fast 随 manual
                            // TextFast。此前这里是裸
                            // aiChatOnce：v854 的上限
                            // 没盖住识屏/选字链，真机
                            // 实测一单拖到 96 秒（付
                            // 费腿 fast=false 思考模
                            // 型约 81 秒）。
                            aiFastOverride.set(
                                    Boolean.valueOf(
                                            textFast));
                            try {
                                // v1015: 付费腿 15 秒
                                // 上限再与总闸剩余额
                                // 度取小；额度耗尽整
                                // 腿跳过（out 保持
                                // null，按未识别结算，
                                // 总闸看门狗兜底）。
                                long paidSec = Math.min(
                                        MANUAL_TEXT_PAID_SEC,
                                        manualRemainSec(
                                                manualDeadline));
                                if (paidSec > 0L) {
                                    out = aiChatOnceTimedPaidOnly(
                                            base, key,
                                            model, prompt,
                                            paidSec, reqId,
                                            reqChain);
                                }
                            } finally {
                                aiFastOverride.remove();
                            }
                            // v1151: 同手动文字链——付费
                            // 腿实际走委托则药丸标补正
                            // 「共享」。
                            if (out != null && "shared"
                                    .equals(aiProvTl.get())) {
                                sendManualLeg(reqId,
                                        "shared");
                            }
                            if (Boolean.TRUE.equals(
                                    manualPaidTimedOut
                                            .get())) {
                                FileLog.i("Pick text paid"
                                        + " timeout15s"
                                        + " -> none");
                            }
                            manualPaidTimedOut.remove();
                            ManualAiOutcome sOc =
                                    parseManualAiReply(
                                            out, text,
                                            true);
                            kind = sOc.kind;
                            reply = sOc.reply;
                            card = sOc.card;
                            codeArr = sOc.codeArr;
                            aiFail = sOc.aiFail;
                            aiKind = sOc.aiKind;
                            aiFields = sOc.aiFields;
                            aiCores = sOc.aiCores;
                            aiFv = sOc.aiFv;
                        } else {
                            // 没 Key 又借道没成：维
                            // 持旧 noKey 口径，尾部
                            // 以 aiOff=true 回结果。
                            forceAiOff = true;
                        }
                    }
                    aiMs = System.currentTimeMillis()
                            - aiT0;
                } catch (Throwable t) {
                    FileLog.i("OCR ai recognize err " + t);
                    if ("none".equals(kind)
                            && reply.isEmpty()) {
                        aiFail = true;
                    }
                }
                FileLog.i("OCR ai recognize kind=" + kind
                        + " len=" + text.length());
                // v790: AI 回包记账（同手动管线口
                // 径）——aiKind 是 AI 自己报的种类，
                // 与 kind 对照可分清「AI 没认出」还
                // 是「回来被本地核对拦了」；kind=
                // none 时带回包前 120 字。
                String rawFlat = "";
                if ("none".equals(kind) && out != null) {
                    String flat = out.replaceAll(
                            "\\s+", " ").trim();
                    rawFlat = flat.length() > 120
                            ? flat.substring(0, 120)
                            : flat;
                }
                String rawHead = rawFlat.isEmpty()
                        ? "" : " raw=" + rawFlat;
                FileLog.i("Pick ai reply kind=" + kind
                        + " aiKind=" + aiKind
                        + " fields=" + aiFields
                        + " cores=" + aiCores
                        + " model=" + usedModel
                        + " ms=" + aiMs
                        + " fast=" + aiFast
                        + " via=" + aiVia
                        + " fv=" + aiFv + rawHead);
                sendOcrAiResult(kind, text, reply, card,
                        codeArr, forceAiOff, aiFail,
                        review, aiKind, aiFields,
                        aiCores, usedModel, rawFlat,
                        aiFv, aiMs, aiFast, aiVia,
                        aiMiss, reqId, reqChain);
            }
        }, "ocr-ai").start();
    }

    private void sendOcrAiResult(String kind, String text,
            String reply, InfoParse.Card card,
            String[] codeArr, boolean aiOff,
            boolean aiFail, boolean review,
            String reqId, String reqChain) {
        sendOcrAiResult(kind, text, reply, card,
                codeArr, aiOff, aiFail, review,
                "none", 0, 0, "", "", "", -1L,
                false, "", "", reqId, reqChain);
    }

    /** v805: 带 AI 记账 extras 的全量版（同
     * sendManualResult 口径）。 */
    private void sendOcrAiResult(String kind, String text,
            String reply, InfoParse.Card card,
            String[] codeArr, boolean aiOff,
            boolean aiFail, boolean review,
            String aiKind, int aiFields,
            int aiCores, String aiModel,
            String aiRaw, String aiFv,
            long aiMs, boolean aiFast,
            String aiVia, String aiMiss,
            String reqId, String reqChain) {
        if (!claimManualSend(reqId, reqChain)) {
            return;
        }
        try {
            Intent it = new Intent(ACTION_OCR_AI_RESULT);
            it.putExtra("reqId", reqId);
            it.putExtra("manualChain", reqChain);
            it.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
            it.putExtra("kind", kind);
            it.putExtra("text", text == null ? "" : text);
            it.putExtra("reply", reply == null ? "" : reply);
            it.putExtra("aiKind", aiKind);
            it.putExtra("aiFields", aiFields);
            it.putExtra("aiCores", aiCores);
            it.putExtra("aiModel", aiModel);
            it.putExtra("aiRaw", aiRaw);
            it.putExtra("aiMs", aiMs);
            it.putExtra("aiFast", aiFast);
            it.putExtra("aiFv", aiFv);
            // v806: 出结果路线与借道回退原因（同
            // sendManualResult 口径）。
            it.putExtra("aiVia", aiVia);
            it.putExtra("aiMiss", aiMiss);
            it.putExtra("aiOff", aiOff);
            it.putExtra("aiFail", aiFail);
            it.putExtra("review", review);
            if (card != null) {
                it.putExtra("cTitle", card.title);
                it.putExtra("cSub", card.sub);
                it.putExtra("cExtra", card.extra);
                it.putExtra("cCopy", card.copyText);
                it.putExtra("cEvent", card.eventTime);
                it.putExtra("cEnd", card.endTime);
                it.putExtra("cFp", card.fp);
                it.putExtra("cId", card.id);
            }
            if (codeArr != null) {
                it.putExtra("code", codeArr[0]);
                it.putExtra("codeLabel", codeArr[1]);
                it.putExtra("cabinet",
                        codeArr.length > 2 ? codeArr[2] : "");
            }
            sendBroadcast(it);
        } catch (Throwable t) {
            FileLog.i("OCR ai result send fail " + t);
        }
    }

    /** v802: 图片识别骨架——与 manualPrompt
     * Skeleton 同一份 JSON 规格与字段集，只把
     * 取材口径从「原文」换成「图片」（图片链没
     * 有原文，字段只摘图里有的、看不清填空）。 */
    private static String imagePromptSkeleton() {
        return manualPromptSkeleton(true)
                .replace("下面是一段文字（来自屏幕识"
                                + "别），判断它是不是",
                        "下面是一张图片（来自识屏圈"
                                + "选），判断它是不是")
                .replace("把卡面字段从原文里摘出来填",
                        "把卡面字段从图片里摘出来填")
                .replace("所有字段只摘原文里有的，原"
                                + "样摘录，不许改写、不许"
                                + "推算，没有就填空字符"
                                + "串。",
                        "所有字段只摘图片里有的，原"
                                + "样摘录，不许改写、不许"
                                + "推算，看不清就填空字符"
                                + "串。");
    }

    /** v802: 图片识别——Aicy 识屏只出图（v804
     * 起裁图压成 JPEG 字节随广播 byte[]
     * extra 直达，不再落盘传路径——落盘文
     * 件归 Aicy 应用身份所有，NS 直读被分
     * 区存储拒，v803 真机 err 实锤
     * EACCES），识别走用户自
     * 己的识图大模型：直连 BYOK 图文请求（借道
     * 是纯文本协议、会吞图，不参与本链），模型
     * 优先 aiManualModel、空回退 aiModel（v795
     * 口径）。门控：AI 总开关（flymebobo_
     * features.aiEnabled）；入口开关 v805 起
     * 拆分——图片链看 manualRecognizeImage
     * （hook 换键侧已门、本方法内再判一道），
     * 文字链看 manualRecognize。图片没有原
     * 文：AI 字段不逐字验真，过
     * 字段格式合理性门 + 票类四核心 ≥4 才组卡
     * （InfoParse.assembleAiImageCard）；验证
     * 码类（AI 报 code 且 label 是验证码）只回
     * SystemUI 展示、不落卡。没 Key 直接回
     * noKey 让 SystemUI 给明确提示，不静默。 */
    private void handlePickImage(Intent intent) {
        final String reqId = manualRequestId(intent);
        if (manualRequestSettled(reqId)) {
            FileLog.i("Manual late reply dropped chain=image");
            return;
        }
        final byte[] imgBytes =
                intent.getByteArrayExtra("img");
        FileLog.i("Pick image recv bytes="
                + (imgBytes == null ? -1
                        : imgBytes.length));
        // v803: 收到图先回一程 recv，让
        // SystemUI 落一行 Pick image recv
        // ok——广播到底有没有到 NS，下次
        // 导出日志一眼可判（NS 本地日志不
        // 进导出）。
        sendPickImageRecv(reqId);
        // 先给 SystemUI 一个「开始」信号亮识别
        // 中药丸（本链的点按发生在 Aicy 进程，
        // SystemUI 看不到点按，只能靠这条回执）。
        sendPickImageStart(reqId);
        if (imgBytes == null
                || imgBytes.length == 0) {
            sendPickImageResult("none", "", null,
                    null, false, true, false,
                    "no bytes", -1L, false, reqId);
            return;
        }
        SharedPreferences features =
                getSharedPreferences(
                        "flymebobo_features", 0);
        if (!features.getBoolean("aiEnabled",
                true)) {
            sendPickImageResult("none", "", null,
                    null, true, false, false, "",
                    -1L, false, reqId);
            return;
        }
        // v805: NS 侧再判一道图片入口开关（防
        // 入口残留，门控主落点在识图键 hook 与
        // SystemUI 结果门）。
        if (!features.getBoolean(
                "manualRecognizeImage", true)) {
            FileLog.i("Pick image skipped"
                    + " (image entry off)");
            sendPickImageResult("none", "", null,
                    null, false, false, false,
                    "entry off", -1L, false, reqId);
            return;
        }
        SharedPreferences aiPrefs =
                getSharedPreferences("flymebobo_ai", 0);
        final String key = multiKey(MultiApi.FN_MANUAL_IMAGE, AiKey.decrypt(
                aiPrefs.getString("aiKey", "")));
        // v928: 图片链双通道化——Key 判空挪进工
        // 作线程、排在借道腿之后：先借 Aicy 多模
        // 态识图（探针 v0.35 验通），借道失败且没
        // Key 才回 noKey。v805–v927 的「借道带不
        // 了图、没 Key 不降级」旧口径随之作废。
        final String base = multiBase(MultiApi.FN_MANUAL_IMAGE,
                aiPrefs.getString("aiBase",
                        "https://api.deepseek.com"));
        // v1201: 图片链只认图片行指派；未选/未就绪
        // 才回旧投影（aiManualModel 现由图片行投影，
        // 空回退 aiModel，v795 口径保留作兜底）。
        final String manualModelPref =
                aiPrefs.getString("aiManualModel", "");
        final String model = multiModel(
                MultiApi.FN_MANUAL_IMAGE,
                manualModelPref != null
                        && !manualModelPref.trim()
                                .isEmpty()
                        ? manualModelPref.trim()
                        : aiPrefs.getString("aiModel",
                                "deepseek-chat"));
        // v805: 图片链快速思考开关（默认开）：
        // 开 → 识图请求关思考；关 → 不干预。
        final boolean imageFast = features
                .getBoolean("manualImageFast", true);
        // v804: 图字节随广播直达，直接 base64
        // 组 data URI（v803 前的读文件分支已
        // 删——分区存储下 NS 读 Aicy 落盘的
        // 文件必 EACCES，v803 真机实锤）。
        FileLog.i("Pick image load kb="
                + (imgBytes.length / 1024));
        final String fDataUri =
                "data:image/jpeg;base64,"
                + android.util.Base64.encodeToString(
                        imgBytes,
                        android.util.Base64.NO_WRAP);
        // v1015: 全链 25 秒总闸（同文字链口径）——
        // 圈图旧口径两腿 25+25 串行能叠到 50 秒，
        // 看门狗到点未结算就按超时失败口径收尾。
        final long manualDeadline = System
                .currentTimeMillis()
                + MANUAL_TOTAL_BUDGET_MS;
        armManualDeadline(reqId, "image",
                manualDeadline, new Runnable() {
                    @Override
                    public void run() {
                        sendPickImageResult("none",
                                "", null, null, false,
                                false, false,
                                "deadline25s", 25000L,
                                imageFast, reqId);
                    }
                });
        new Thread(new Runnable() {
            @Override
            public void run() {
                String kind = "none";
                String reply = "";
                InfoParse.Card card = null;
                String[] codeArr = null;
                boolean aiFail = false;
                String errDetail = "";
                String out = null;
                String aiKind = "none";
                int aiFields = 0;
                int aiCores = 0;
                long aiMs = -1;
                try {
                    String prompt =
                            imagePromptSkeleton()
                            + AiPrompts.get(
                                    NotificationService.this,
                                    AiPrompts.KEY_MANUAL,
                                    AiPrompts.MANUAL_DEFAULT)
                            + "\n图片已附在下方。\n";
                    long aiT0 = System
                            .currentTimeMillis();
                    // v1234: 识图按图片行选卡——选免费借道
                    // 识图先行、不通走图片行付费配置；
                    // 选付费直走付费视觉链、不回借道。
                    final boolean imgByok =
                            !aiFreeFirst(
                                    MultiApi.FN_MANUAL_IMAGE);
                    boolean imgPaidOk = false;
                    if (imgByok && key != null
                            && !key.isEmpty()) {
                        sendManualLeg(reqId, "paid");
                        long preSec = Math.min(
                                MANUAL_IMAGE_PAID_SEC,
                                manualRemainSec(
                                        manualDeadline));
                        if (preSec > 0L) {
                            out = aiChatOnceVisionTimed(
                                    base, key, model,
                                    prompt, fDataUri,
                                    imageFast, preSec);
                        }
                        manualVisionTimedOut.remove();
                        if (out != null
                                && !out.trim()
                                        .isEmpty()) {
                            imgPaidOk = true;
                        } else {
                            out = null;
                            FileLog.i("RowMode fn=manual_image"
                                    + " paid selected"
                                    + " paid-fail -> none");
                        }
                    }
                    if (out == null && !imgByok) {
                        // v928: 双通道第一腿——借
                        // Aicy 多模态（图走
                        // data_url 内联；系统词与
                        // BYOK 链同句「只输出
                        // JSON」，user 词同
                        // prompt）。25 秒硬超时与
                        // BYOK 腿同口径；Aicy 不
                        // 在/没捕获到客户端时秒回
                        // null。药丸来源标先按免
                        // 费腿发。
                        sendManualLeg(reqId, "free");
                        // v1015: 借道 ask 上限 25 秒
                        // 砍到 15 秒、且不超总闸剩
                        // 余额度（其内部 ping/唤醒
                        // 前导另计，总闸看门狗兜
                        // 底）；额度耗尽整腿跳过，
                        // out 保持 null 直落付费腿
                        // /noKey 分支。
                        long imgBorrowSec = Math.min(
                                MANUAL_IMAGE_BORROW_SEC,
                                manualRemainSec(
                                        manualDeadline));
                        if (imgBorrowSec > 0L) {
                            out = aicyVisionBorrowTimed(
                                    "你是通知整理助手，只输出 JSON。",
                                    prompt, imgBytes,
                                    imgBorrowSec);
                        }
                    }
                    if (out != null
                            && !out.trim().isEmpty()) {
                        aiProvTl.set(imgPaidOk
                                ? "paid" : "free");
                        FileLog.i("Pick image "
                                + (imgPaidOk ? "paid"
                                        : "borrow")
                                + " ok len="
                                + out.length());
                    } else {
                        out = null;
                        if (key == null
                                || key.isEmpty()) {
                            // 借道没成（v952：byok
                            // 时借道腿已跳过）且没
                            // Key——回 noKey 让
                            // SystemUI 提示去设置
                            // （判空点自 v928 起挪
                            // 到借道之后）。
                            FileLog.i("Pick image "
                                    + (imgByok
                                            ? "channel=byok"
                                            : "borrow failed")
                                    + " + no key -> noKey");
                            sendPickImageResult("none",
                                    "", null, null, false,
                                    false, true, "",
                                    -1L, false, reqId);
                            return;
                        }
                        if (imgByok) {
                            // v1234: 选付费只走付费、
                            // 不回借道——out 保持 null，
                            // 下方按 aiFail 结算（具名
                            // 日志已在回退点打明）。
                            FileLog.i("RowMode fn=manual_image"
                                    + " paid selected"
                                    + " -> none");
                        } else {
                        // v928: 双通道第二腿——回退
                        // 自带 Key 视觉链（v927 行
                        // 为原样：25 秒硬超时、迟到
                        // 回包丢弃）。药丸标翻付费。
                        FileLog.i("Pick image send"
                                + " model=" + model
                                + " fast=" + imageFast);
                        sendManualLeg(reqId, "paid");
                        // v1015: 付费腿 25 秒硬超时
                        // 再与总闸剩余额度取小；额
                        // 度耗尽整腿跳过、按超时同
                        // 形状直接结算（总闸看门狗
                        // 也会兜底，先到者为准）。
                        long imgPaidSec = Math.min(
                                MANUAL_IMAGE_PAID_SEC,
                                manualRemainSec(
                                        manualDeadline));
                        if (imgPaidSec <= 0L) {
                            FileLog.i("Pick image vision"
                                    + " skipped (deadline)"
                                    + " -> none");
                            sendPickImageResult("none",
                                    "", null, null, false,
                                    false, false,
                                    "deadline25s",
                                    25000L, imageFast,
                                    reqId);
                            return;
                        }
                        out = aiChatOnceVisionTimed(
                                base, key, model, prompt,
                                fDataUri, imageFast,
                                imgPaidSec);
                        if (Boolean.TRUE.equals(
                                manualVisionTimedOut
                                        .get())) {
                            manualVisionTimedOut
                                    .remove();
                            FileLog.i("Pick image vision"
                                    + " timeout"
                                    + imgPaidSec
                                    + "s -> none");
                            sendPickImageResult("none",
                                    "", null, null, false,
                                    false, false,
                                    "vision-timeout"
                                            + imgPaidSec
                                            + "s",
                                    imgPaidSec * 1000L,
                                    imageFast, reqId);
                            return;
                        }
                        manualVisionTimedOut.remove();
                        }
                    }
                    aiMs = System.currentTimeMillis()
                            - aiT0;
                    if (out == null) {
                        aiFail = true;
                        errDetail = pickImageCallErr
                                != null
                                ? pickImageCallErr
                                : "call: null";
                    } else {
                        // v1015: 解析改走与文字链同
                        // 一套 extractAiJson（配平摘
                        // 取，不再首尾花括号整段截）
                        // + salvageAiJson 抢救——旧
                        // 写法遇模型漏引号（"time":
                        // "seat":""）整包抛
                        // JSONException、连 reply 一
                        // 起扔（19:19 那单实锤）。
                        org.json.JSONObject jo =
                                extractAiJson(out);
                        if (jo == null) {
                            jo = salvageAiJson(out);
                        }
                        if (jo != null) {
                            String k = jo.optString(
                                    "kind", "none");
                            aiKind = k;
                            reply = jo.optString(
                                    "reply", "");
                            if ("train".equals(k)
                                    || "flight".equals(k)
                                    || "courier".equals(k)
                                    || "movie".equals(k)
                                    || "show".equals(k)
                                    || "bus".equals(k)
                                    || "ticket".equals(k)
                                    || "meeting".equals(k)
                                    || "bill".equals(k)) {
                                InfoParse.AiCardResult
                                        ar = InfoParse
                                                .assembleAiImageCard(
                                                        k,
                                                        "image",
                                                        System.currentTimeMillis(),
                                                        pickAiFields(
                                                                jo));
                                aiFields = ar.fields;
                                aiCores = ar.cores;
                                if (ar.card != null) {
                                    kind = k;
                                    card = ar.card;
                                }
                            } else if ("code".equals(k)) {
                                String code = jo.optString(
                                        "code", "").trim();
                                String label = jo.optString(
                                        "label", "取件码")
                                        .trim();
                                if (label.isEmpty()) {
                                    label = "取件码";
                                }
                                aiFields =
                                        (!code.isEmpty()
                                                ? 1 : 0)
                                        + 1;
                                aiCores = aiFields;
                                if (!code.isEmpty()
                                        && code.length()
                                                <= 12
                                        && code.matches(
                                                ".*\\d.*")) {
                                    if (label.contains(
                                                    "验证码")
                                            || label.contains(
                                                    "校验码")
                                            || label.contains(
                                                    "动态码")) {
                                        // 预览第⑤条：
                                        // 验证码类只
                                        // 展示不落卡。
                                        kind = "vcode";
                                    } else {
                                        kind = "code";
                                    }
                                    codeArr = new String[]{
                                            code, label,
                                            ""};
                                }
                            }
                        } else if (out.indexOf('{')
                                >= 0) {
                            // v1015: 有花括号却严格摘
                            // 取与抢救都修不好——按旧
                            // 口径算解析失败（旧代码
                            // 在这里抛 JSONException
                            // 落 aiFail，只是 err 文案
                            // 换成本行）。
                            aiFail = true;
                            errDetail = "ai: unparseable"
                                    + " json";
                        } else if (!out.trim().isEmpty()) {
                            reply = out.trim();
                        }
                    }
                } catch (Throwable t) {
                    FileLog.i("Pick image ai err " + t);
                    errDetail = "ai: " + t;
                    if ("none".equals(kind)
                            && reply.isEmpty()) {
                        aiFail = true;
                    }
                }
                String rawHead = "";
                if ("none".equals(kind) && out != null) {
                    String flat = out.replaceAll(
                            "\\s+", " ").trim();
                    rawHead = " raw=" + (flat.length() > 120
                            ? flat.substring(0, 120)
                            : flat);
                }
                FileLog.i("Pick image reply kind="
                        + kind + " aiKind=" + aiKind
                        + " fields=" + aiFields
                        + " cores=" + aiCores
                        + " model=" + model
                        + " ms=" + aiMs
                        + " fast=" + imageFast
                        + rawHead);
                sendPickImageResult(kind, reply, card,
                        codeArr, false, aiFail, false,
                        errDetail, aiMs, imageFast, reqId);
            }
        }, "pick-image-ai").start();
    }

    /** v803: 「已收到图」回执——SystemUI
     * 收到只落一行 Pick image recv ok，不
     * 动药丸（识别中药丸仍由 stage=start
     * 亮）。 */
    private void sendPickImageRecv(String reqId) {
        try {
            Intent it = new Intent(
                    ACTION_PICK_IMAGE_RESULT);
            it.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
            it.putExtra("stage", "recv");
            it.putExtra("reqId", reqId);
            it.putExtra("manualChain", "image");
            sendBroadcast(it);
        } catch (Throwable t) {
            FileLog.i("Pick image recv send fail "
                    + t);
        }
    }

    /** v802: 「识别中」回执——SystemUI 收到亮
     * 识别中药丸（stage=start，无结果内容）。 */
    private void sendPickImageStart(String reqId) {
        try {
            Intent it = new Intent(
                    ACTION_PICK_IMAGE_RESULT);
            it.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
            it.putExtra("stage", "start");
            it.putExtra("reqId", reqId);
            it.putExtra("manualChain", "image");
            sendBroadcast(it);
        } catch (Throwable t) {
            FileLog.i("Pick image start send fail "
                    + t);
        }
    }

    private void sendPickImageResult(String kind,
            String reply, InfoParse.Card card,
            String[] codeArr, boolean aiOff,
            boolean aiFail, boolean noKey,
            String err, long aiMs,
            boolean aiFast, String reqId) {
        if (!claimManualSend(reqId, "image")) {
            return;
        }
        try {
            Intent it = new Intent(
                    ACTION_PICK_IMAGE_RESULT);
            it.putExtra("reqId", reqId);
            it.putExtra("manualChain", "image");
            it.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
            it.putExtra("stage", "result");
            it.putExtra("kind", kind);
            it.putExtra("reply", reply == null
                    ? "" : reply);
            it.putExtra("aiOff", aiOff);
            it.putExtra("aiFail", aiFail);
            it.putExtra("noKey", noKey);
            // v803: 失败原因原文（读图/HTTP/
            // 调用异常），SystemUI 落日志对账。
            it.putExtra("err", err == null
                    ? "" : err);
            // v805: 本次识图调用耗时（关思考
            // 前后对照用），SystemUI 对账行带。
            it.putExtra("aiMs", aiMs);
            it.putExtra("aiFast", aiFast);
            if (card != null) {
                it.putExtra("cTitle", card.title);
                it.putExtra("cSub", card.sub);
                it.putExtra("cExtra", card.extra);
                it.putExtra("cCopy", card.copyText);
                it.putExtra("cEvent", card.eventTime);
                it.putExtra("cEnd", card.endTime);
                it.putExtra("cFp", card.fp);
                it.putExtra("cId", card.id);
            }
            if (codeArr != null) {
                it.putExtra("code", codeArr[0]);
                it.putExtra("codeLabel", codeArr[1]);
                it.putExtra("cabinet",
                        codeArr.length > 2
                                ? codeArr[2] : "");
            }
            sendBroadcast(it);
        } catch (Throwable t) {
            FileLog.i("Pick image result send fail "
                    + t);
        }
    }

    /** v803: 识图调用最近一次失败原因
     * （HTTP status + body 头约 200 字 /
     * 调用异常原文），aiChatOnceVision 失
     * 败时写、handlePickImage 读后经回执
     * 带回 SystemUI 落日志。 */
    private volatile String pickImageCallErr;

    /** v802: 图文一次调用（OpenAI 兼容）：user
     * 消息 content 用数组 [{type:text},
     * {type:image_url, image_url:{url:
     * data:image/jpeg;base64,…}}]，system/端点/
     * 鉴权/回包解析与 aiChatOnce 的 BYOK 段同
     * 款；不走借道优先分支（借道纯文本会吞
     * 图），直连 BYOK。识图回包慢，读取超时放
     * 宽到 60s（只放这一处）。失败返回 null。
     * v927: 调用方一律走 aiChatOnceVisionTimed
     * 以 25 秒硬顶结算——这里的 60 秒读超时只
     * 决定超时摘槽后那条线程的最长存活，迟到
     * 回包写进已摘除的槽、无人读取。 */
    private String aiChatOnceVision(String apiBase,
            String apiKey, String model,
            String userText, String imageDataUri,
            boolean noThink) {
        pickImageCallErr = null;
        try {
            org.json.JSONObject req =
                    new org.json.JSONObject();
            req.put("model", model);
            org.json.JSONArray msgs =
                    new org.json.JSONArray();
            org.json.JSONObject sys =
                    new org.json.JSONObject();
            sys.put("role", "system");
            sys.put("content",
                    "你是通知整理助手，只输出 JSON。");
            msgs.put(sys);
            org.json.JSONObject usr =
                    new org.json.JSONObject();
            usr.put("role", "user");
            org.json.JSONArray content =
                    new org.json.JSONArray();
            org.json.JSONObject textPart =
                    new org.json.JSONObject();
            textPart.put("type", "text");
            textPart.put("text", userText);
            content.put(textPart);
            org.json.JSONObject imgPart =
                    new org.json.JSONObject();
            imgPart.put("type", "image_url");
            org.json.JSONObject imgUrl =
                    new org.json.JSONObject();
            imgUrl.put("url", imageDataUri);
            imgPart.put("image_url", imgUrl);
            content.put(imgPart);
            usr.put("content", content);
            msgs.put(usr);
            req.put("messages", msgs);
            req.put("temperature", 0.1);
            // v805: 图片链关思考按开关（调用方
            // 传 manualImageFast，默认开）：开 →
            // 请求体带 enable_thinking=
            // false，接口因该参数回 4xx 时下方
            // 循环摘参数重试一次；关 → 不带参
            // 数、不干预思考（口径同 aiChatOnce
            // 手动段）。
            if (noThink) {
                req.put("enable_thinking", false);
                FileLog.i("manual fast off-thinking"
                        + " (image) model=" + model);
            }
            for (int attempt = 0; ; attempt++) {
            java.net.HttpURLConnection conn =
                    (java.net.HttpURLConnection)
                            new java.net.URL(apiBase
                                    + "/chat/completions")
                                    .openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(60000);
            conn.setRequestProperty("Content-Type",
                    "application/json");
            conn.setRequestProperty("Authorization",
                    "Bearer " + apiKey);
            conn.setDoOutput(true);
            // v1019: 功耗统计——走到 Key 的 HTTP 发送
            // 段才记一次（重试循环内只记首趟）。
            if (attempt == 0) {
                PowerStats.noteAiKey();
            }
            java.io.OutputStream os =
                    conn.getOutputStream();
            os.write(req.toString().getBytes(
                    java.nio.charset.StandardCharsets
                            .UTF_8));
            os.close();
            int code = conn.getResponseCode();
            java.io.BufferedReader br =
                    new java.io.BufferedReader(
                            new java.io.InputStreamReader(
                                    code >= 200 && code < 300
                                            ? conn.getInputStream()
                                            : conn.getErrorStream(),
                                    java.nio.charset
                                            .StandardCharsets
                                            .UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            br.close();
            if (code >= 400 && code < 500
                    && noThink && attempt == 0) {
                FileLog.i("Pick image manual fast"
                        + " retry (enable_thinking"
                        + " rejected http " + code
                        + ")");
                req.remove("enable_thinking");
                continue;
            }
            if (code < 200 || code >= 300) {
                FileLog.i("Pick image http " + code
                        + " model=" + model);
                String bodyFlat = sb.toString()
                        .replaceAll("\\s+", " ")
                        .trim();
                pickImageCallErr = "http " + code
                        + " " + (bodyFlat.length()
                                > 200
                                ? bodyFlat.substring(
                                        0, 200)
                                : bodyFlat);
                return null;
            }
            org.json.JSONObject resp =
                    new org.json.JSONObject(sb.toString());
            String byokOut = resp.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content");
            // v914: BYOK 出口 = 付费通道实际生成。
            aiProvTl.set("paid");
            return byokOut;
            }
        } catch (Throwable t) {
            FileLog.i("Pick image call fail: "
                    + t.getMessage());
            pickImageCallErr = "call: " + t;
            return null;
        }
    }

    /** v733: 识屏落卡反馈——SystemUI 落卡成功后
     * 广播过来，这边新发一条模块自己的普通通
     * 知告知（一句式文案由落卡方按卡种给）。每
     * 次都新发一条：通知 ID 取当前时间、不复用
     * 固定 ID，用户滑掉即完事。 */
    private void handleOcrCardNotice(Intent intent) {
        String text = intent.getStringExtra("text");
        if (text == null || text.isEmpty()) {
            return;
        }
        try {
            android.app.NotificationManager nm =
                    (android.app.NotificationManager)
                            getSystemService(
                                    Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            if (!nm.areNotificationsEnabled()) {
                // v798: 没通知权限时 notify() 静默丢
                // 弃、不抛异常——targetSdk 34 而本
                // App 此前从未申请 POST_NOTIFICATIONS，
                // 这是落卡通知（及全部自发通知）无声
                // 消失的主嫌疑；授权申请在
                // MainActivity.onCreate 已补。
                FileLog.i("OCR card notice blocked"
                        + " (app notifications off)");
                return;
            }
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                // v806: 落卡通知要弹横幅（wei
                // 09:14 实报 + 日志 169 实锤：通
                // 知发出且到达、躺在通知栏里就是
                // 不弹——旧渠道 IMPORTANCE_
                // DEFAULT 不够）。安卓渠道一经创
                // 建重要性即锁死，删后用同 id 重
                // 建还会还原旧设置，只能换新 id：
                // ocr_card_notice2 + IMPORTANCE
                // _HIGH；旧渠道顺手删掉（设置里
                // 不留双份「识别结果」）。Bubble
                // Window 的自家通知认亲名单已同
                // 步新 id（v800 断环口径不变）。
                nm.deleteNotificationChannel(
                        "ocr_card_notice");
                android.app.NotificationChannel ch =
                        new android.app.NotificationChannel(
                                "ocr_card_notice2", "识别结果",
                                android.app.NotificationManager
                                        .IMPORTANCE_HIGH);
                nm.createNotificationChannel(ch);
            }
            Intent open = new Intent();
            open.setClassName(this,
                    "com.chenan.flymebobo.MainActivity");
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int id = (int) (System.currentTimeMillis()
                    % Integer.MAX_VALUE);
            if (id == 0) {
                id = 1;
            }
            PendingIntent pi = PendingIntent.getActivity(
                    this, id, open,
                    PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(
                    this, "ocr_card_notice2")
                    .setSmallIcon(
                            android.R.drawable.ic_dialog_info)
                    .setContentTitle("识屏识别")
                    .setContentText(text)
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build();
            nm.notify(id, n);
            FileLog.i("OCR card notice id=" + id
                    + " text=" + text);
        } catch (Throwable t) {
            FileLog.i("OCR card notice fail " + t);
        }
    }

    /** v738: 今日一句的新句通知——口径与摘要一
     * 致的「外加一条」：每次落定的新句由 SystemUI
     * 回托（优先级判定在它那边），这边新发一条模
     * 块自己的通知：独立新 ID 不复用、正文就是那
     * 句、点开进 App（今日卡在面板里）。低打扰渠
     * 道（IMPORTANCE_LOW，不响铃不震动）。 */
    private void handleTodayLineNotice(Intent intent) {
        String text = intent.getStringExtra("text");
        if (text == null || text.isEmpty()) {
            return;
        }
        try {
            android.app.NotificationManager nm =
                    (android.app.NotificationManager)
                            getSystemService(
                                    Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                android.app.NotificationChannel ch =
                        new android.app.NotificationChannel(
                                "today_line_notice", "今日心语",
                                android.app.NotificationManager
                                        .IMPORTANCE_LOW);
                nm.createNotificationChannel(ch);
            }
            Intent open = new Intent();
            open.setClassName(this,
                    "com.chenan.flymebobo.MainActivity");
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int id = (int) (System.currentTimeMillis()
                    % Integer.MAX_VALUE);
            if (id == 0) {
                id = 1;
            }
            PendingIntent pi = PendingIntent.getActivity(
                    this, id, open,
                    PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(
                    this, "today_line_notice")
                    .setSmallIcon(
                            android.R.drawable.ic_dialog_info)
                    .setContentTitle("今日心语")
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle()
                            .bigText(text))
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build();
            nm.notify(id, n);
            FileLog.i("Today line notice id=" + id);
        } catch (Throwable t) {
            FileLog.i("Today line notice fail " + t);
        }
    }

    /** v660: 摘要默认提示词——朋友口吻（wei：「摘要
     * 不像你」）。AI 卡里可自定义（存 flymebobo_ai 的
     * aiSummaryPrompt），留空用这份。 */
    // v699: 摘要默认词定稿 = wei 23:11 亲改原文
    // （v694 他的初稿去掉「朋友托」三字——「当作
    // 你转告我的话」，托付框架取消、转告关系保
    // 留；大姐姐口吻与骨架全留）——一字不改。
    // v1008: wei 改定四处——摘掉「用亲切的称
    // 呼，」（称呼不加要求）；加禁令：不要用
    // 「最要紧的是」之类强调重要性的开场、有事
    // 直接说事；加分析落点：先逐条分析内容是
    // 什么、目的是想让你做什么，摘要落到目的
    // 上、不要只复述通知文字；摘掉「亲切的」
    // 修饰（「知心大姐姐」称谓保留）。其余仍
    // 是 v699 原文。
    public static final String SUMMARY_PROMPT_DEFAULT =
            "把这些通知当作你转告我的话认真分析过后,"
            + "先逐条分析：内容是什么、目的是想让你做"
            + "什么；摘要要落到目的上，不要只复述通知"
            + "文字。再以知心大姐姐的语气"
            + "写一句摘要:先说最要紧的一件,再顺带提其"
            + "余的;不要用「共X条」「通知包括」这类报"
            + "表说法,也不要用「最要紧的是」之类强调"
            + "重要性的开场,有事直接说事,40字以内。"
            + "记忆取用口径（只认已转正条目）：先认发件人是按人六档里哪一档"
            + "（家人/朋友/同学/同事/商家服务/仅出现过一次的人），称呼与转告语气按档走"
            + "——家人亲昵、朋友随意、商家服务正式不套亲昵；位置只取家/公司作场景，"
            + "待办只取取件（快递类通知摘要后顺带一句取件码，不另起提醒）；习惯、日常、"
            + "支出/收入一律不读，摘要只转告通知本身，不掺习惯与账；位置只读地名、不读坐标。";

    /** 旧口（摘要行投影：摘要/验证码兜底/主设备
     *  委托生成）——按摘要行选卡判免费/付费。 */
    private String aiChatOnce(String apiBase, String apiKey,
            String model, String userText) {
        return aiChatOnce(MultiApi.FN_SUMMARY, apiBase,
                apiKey, model, userText, false);
    }

    private String aiChatOnce(String fn, String apiBase,
            String apiKey, String model,
            String userText) {
        return aiChatOnce(fn, apiBase, apiKey, model,
                userText, false);
    }

    private String aiChatOnce(String fn, String apiBase,
            String apiKey, String model,
            String userText, boolean paidOnly) {
        // v1150: 数据走主设备（从设备）——生成委托
        // 主设备执行（主设备用自己的通道与钥匙），
        // 本机只呈现；委托不成（链路断/被拒/超时）
        // 回落下面本机通道，口径见
        // CfgShare.aiViaPrimary。
        if (!CfgShare.isServing()) {
            CfgShare.AiResult via = CfgShare
                    .aiViaPrimary(this, "chat", null,
                            userText);
            if (via != null && via.text != null) {
                // v1151: 来源标签第三档「共享」——
                // 委托主设备生成的一律记 shared，
                // 不沿用主设备回带的 prov（主设备
                // 那边免费/付费不影响副设备记账）。
                aiProvTl.set("shared");
                return via.text;
            }
        }
        // v1151: 安全区「AI 素材外送」门（预览定
        // 稿）。v1153: 只读安全开关。
        // v1184: wei 定版——只把素材外送拿出安全
        // 开关，本门整段摘除（借道腿同门在 aicyAsk
        // 一并摘）；自带 Key 直连腿只归 AI 总开
        // 关与各功能自身开关。
        // v914: provenance 先清零，本次实际生成者由
        // 下面两条成功出口各自落账（aiProvTl）。
        aiProvTl.remove();
        // v1234: 无全局优先——本行选免费借道先行、
        // 不通回落本行付费配置（传入的 base/key/
        // model）；选付费直走付费、失败不回借道。
        // paidOnly=调用方已试过借道的付费腿。
        boolean freeFirst = !paidOnly
                && aiFreeFirst(fn);
        boolean hasKey = apiKey != null
                && !apiKey.isEmpty();
        if (freeFirst) {
            String aicyOut = aicyAsk(
                    "你是通知整理助手，只输出 JSON。", userText);
            if (aicyOut != null) {
                if (!"shared".equals(aiProvTl.get())) {
                    aiProvTl.set("free");
                }
                return aicyOut;
            }
            if (!hasKey) {
                FileLog.i("RowMode fn=" + fn + " free"
                        + " borrow-fail no-key -> null");
                return null;
            }
            FileLog.i("RowMode fn=" + fn + " free"
                    + " borrow-fail -> paid fallback");
            return aiChatByok(apiBase, apiKey, model,
                    userText);
        }
        if (!hasKey) {
            FileLog.i("RowMode fn=" + fn
                    + " paid selected no-key -> null");
            return null;
        }
        String paidOut = aiChatByok(apiBase, apiKey,
                model, userText);
        if (paidOut == null) {
            FileLog.i("RowMode fn=" + fn
                    + " paid selected paid-fail"
                    + " -> null");
        }
        return paidOut;
    }

    /** 自选 API 直连腿（原 aiChatOnce BYOK 段抽出，
     *  失败回 null 供优先模式回退，具名日志照旧）。 */
    private String aiChatByok(String apiBase,
            String apiKey, String model,
            String userText) {
        try {
            org.json.JSONObject req =
                    new org.json.JSONObject();
            req.put("model", model);
            org.json.JSONArray msgs =
                    new org.json.JSONArray();
            org.json.JSONObject sys =
                    new org.json.JSONObject();
            sys.put("role", "system");
            sys.put("content",
                    "你是通知整理助手，只输出 JSON。");
            msgs.put(sys);
            org.json.JSONObject usr =
                    new org.json.JSONObject();
            usr.put("role", "user");
            usr.put("content", userText);
            msgs.put(usr);
            req.put("messages", msgs);
            req.put("temperature", 0.1);
            // v805: 关思考标记（aiNoThinking）：
            // 请求体带 enable_thinking=false；
            // 接口若因该参数回 4xx，下方循环摘
            // 掉参数重试一次。v806 起文字链不再
            // 置位（走借道/摘要路线），本段对其
            // 他链行为不变。
            boolean noThink = Boolean.TRUE.equals(
                    aiNoThinking.get());
            if (noThink) {
                req.put("enable_thinking", false);
                FileLog.i("manual fast off-thinking"
                        + " model=" + model);
            }
            for (int attempt = 0; ; attempt++) {
            java.net.HttpURLConnection conn =
                    (java.net.HttpURLConnection)
                            new java.net.URL(apiBase
                                    + "/chat/completions")
                                    .openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("Content-Type",
                    "application/json");
            conn.setRequestProperty("Authorization",
                    "Bearer " + apiKey);
            conn.setDoOutput(true);
            // v1019: 功耗统计——走到 Key 的 HTTP 发送
            // 段才记一次（借道成功在上方已返回、不走
            // 这里；重试循环内只记首趟）。
            if (attempt == 0) {
                PowerStats.noteAiKey();
            }
            java.io.OutputStream os =
                    conn.getOutputStream();
            os.write(req.toString().getBytes(
                    java.nio.charset.StandardCharsets
                            .UTF_8));
            os.close();
            int code = conn.getResponseCode();
            java.io.BufferedReader br =
                    new java.io.BufferedReader(
                            new java.io.InputStreamReader(
                                    code >= 200 && code < 300
                                            ? conn.getInputStream()
                                            : conn.getErrorStream(),
                                    java.nio.charset
                                            .StandardCharsets
                                            .UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            br.close();
            if (code >= 400 && code < 500
                    && noThink && attempt == 0) {
                FileLog.i("manual fast retry"
                        + " (enable_thinking rejected"
                        + " http " + code + ")");
                req.remove("enable_thinking");
                continue;
            }
            if (code < 200 || code >= 300) {
                FileLog.i("Light ai http " + code
                        + " model=" + model);
                return null;
            }
            org.json.JSONObject resp =
                    new org.json.JSONObject(sb.toString());
            String byokOut = resp.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content");
            // v914: BYOK 出口 = 付费通道实际生成。
            aiProvTl.set("paid");
            return byokOut;
            }
        } catch (Throwable t) {
            FileLog.i("Light ai call fail: "
                    + t.getMessage());
            return null;
        }
    }

    // v1201 归属：信息核对/票务核对不跟手动识别
    // 两行。v1316：无专属通道的分析活走分析通道
    // （路由规矩 wei 2026-12-18 22:00 定）；提示
    // 词、门槛与行为不动，只换通道。
    private void handleAiInfoCheck(Intent intent) {
        final String stringExtra = intent.getStringExtra("infoBlob");
        if (stringExtra == null || stringExtra.isEmpty()) {
            return;
        }
        SharedPreferences sharedPreferences = getSharedPreferences("flymebobo_ai", 0);
        final String apiKey = multiKey("analysis",
                AiKey.decrypt(sharedPreferences.getString("aiKey", "")));
        // v1201: 两档都有借道回退，没 Key 不再整条跳过。
        final String apiBase = multiBase("analysis",
                sharedPreferences.getString("aiBase", "https://api.deepseek.com"));
        final String apiModel = multiModel("analysis",
                sharedPreferences.getString("aiModel", "deepseek-chat"));
        new Thread(new Runnable() { // from class: com.chenan.flymebobo.NotificationService.18
            @Override // java.lang.Runnable
            public void run() {
                try {
                    String[] split = stringExtra.split("\n");
                    ArrayList arrayList = new ArrayList();
                    ArrayList arrayList2 = new ArrayList();
                    ArrayList arrayList3 = new ArrayList();
                    ArrayList arrayList4 = new ArrayList();
                    ArrayList arrayList5 = new ArrayList();
                    StringBuilder sb = new StringBuilder();
                    sb.append("下面是手机通知收纳盒里的").append(split.length).append("条通知，逐条处理后只输出一个 JSON 数组，不要解释。\n");
                    for (String str : split) {
                        String[] split2 = str.split("\u0001", -1);
                        if (split2.length >= 4) {
                            arrayList.add(split2[0]);
                            arrayList2.add(split2[1]);
                            arrayList3.add(split2[2]);
                            arrayList4.add(split2.length >= 5
                                    ? split2[4] : "");
                            arrayList5.add(split2[3]);
                            sb.append("[").append(arrayList.size() - 1).append("]");
                            if (!split2[1].isEmpty()) {
                                sb.append("(本地已识别为 ").append(split2[1]).append("，请核对)");
                            }
                            // v1358: 本地已提的码也发过去
                            // （第 6 段，没有就是空串），AI
                            // 对照完整原文核验本地结果用。
                            if (split2.length >= 6 && !split2[5].isEmpty()) {
                                sb.append("(本地已提码 ").append(split2[5]).append("，请核对)");
                            }
                            sb.append(" 标题：").append(split2[2]).append(" 正文：").append(split2[3]).append("\n");
                        }
                    }
                    if (arrayList.isEmpty()) {
                        return;
                    }
                    sb.append("每条输出 {\"i\":序号,\"kind\":\"train/flight/courier/bill/movie/show/bus/ticket/meeting/none\",\"title\":\"...\",\"sub\":\"...\",\"event\":\"yyyy-MM-dd HH:mm 或空字符串\",\"copy\":\"快递单号或空字符串\"}。" + AiPrompts.get(NotificationService.this, AiPrompts.KEY_INFO, AiPrompts.INFO_DEFAULT));
                    JSONObject jSONObject = new JSONObject();
                    jSONObject.put("model", apiModel);
                    JSONArray jSONArray = new JSONArray();
                    JSONObject jSONObject2 = new JSONObject();
                    jSONObject2.put("role", "system");
                    jSONObject2.put("content", "你是通知信息提取器，只输出 JSON 数组。");
                    jSONArray.put(jSONObject2);
                    JSONObject jSONObject3 = new JSONObject();
                    jSONObject3.put("role", "user");
                    jSONObject3.put("content", sb.toString());
                    jSONArray.put(jSONObject3);
                    jSONObject.put("messages", jSONArray);
                    jSONObject.put("temperature", 0.1d);
                    String string3 = null;
                    if (aiFreeFirst(
                            MultiApi.FN_ANALYSIS)) {
                        string3 = aicyAsk("你是通知信息提取器，只输出 JSON 数组。", sb.toString());
                        if (string3 == null && (apiKey == null || apiKey.isEmpty())) {
                            FileLog.i("Light info ai aicy fail, no key fallback");
                            return;
                        }
                    }
                    if (string3 == null) {
                    HttpURLConnection httpURLConnection = (HttpURLConnection) new URL(apiBase + "/chat/completions").openConnection();
                    httpURLConnection.setRequestMethod("POST");
                    httpURLConnection.setConnectTimeout(15000);
                    httpURLConnection.setReadTimeout(30000);
                    httpURLConnection.setRequestProperty("Content-Type", "application/json");
                    httpURLConnection.setRequestProperty("Authorization", "Bearer " + apiKey);
                    httpURLConnection.setDoOutput(true);
                    OutputStream outputStream = httpURLConnection.getOutputStream();
                    outputStream.write(jSONObject.toString().getBytes(StandardCharsets.UTF_8));
                    outputStream.close();
                    int responseCode = httpURLConnection.getResponseCode();
                    BufferedReader bufferedReader = new BufferedReader(new InputStreamReader((responseCode < 200 || responseCode >= 300) ? httpURLConnection.getErrorStream() : httpURLConnection.getInputStream(), StandardCharsets.UTF_8));
                    StringBuilder sb2 = new StringBuilder();
                    while (true) {
                        String readLine = bufferedReader.readLine();
                        if (readLine == null) {
                            break;
                        } else {
                            sb2.append(readLine);
                        }
                    }
                    bufferedReader.close();
                    if (responseCode < 200 || responseCode >= 300) {
                        FileLog.i("Light info ai http " + responseCode);
                        // v1234: 选付费只走付费、失败
                        // 不回借道；选免费借道已试过。
                        FileLog.i("RowMode fn=analysis"
                                + " info paid-fail -> null");
                        return;
                    } else {
                    string3 = new JSONObject(sb2.toString()).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
                    }
                    }
                    int indexOf = string3.indexOf(91);
                    int lastIndexOf = string3.lastIndexOf(93);
                    if (indexOf < 0 || lastIndexOf <= indexOf) {
                        FileLog.i("Light info ai bad json");
                        return;
                    }
                    JSONArray jSONArray2 = new JSONArray(string3.substring(indexOf, lastIndexOf + 1));
                    SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA);
                    simpleDateFormat.setLenient(false);
                    StringBuilder sb3 = new StringBuilder();
                    for (int i = 0; i < jSONArray2.length(); i++) {
                        JSONObject jSONObject4 = jSONArray2.getJSONObject(i);
                        int optInt = jSONObject4.optInt("i", -1);
                        if (optInt >= 0 && optInt < arrayList.size()) {
                            String optString = jSONObject4.optString("kind", "none");
                            String optString2 = jSONObject4.optString("event", "");
                            long r33 = 0L;
                            if (!optString2.isEmpty()) {
                                try {
                                    Date parse = simpleDateFormat.parse(optString2);
                                    r33 = parse != null ? parse.getTime() : 0L;
                                } catch (Throwable th) {
                                }
                            }
                            // v643: 本地没认出、AI 认出
                            // 了 → 学成本地规则（只轻气
                            // 泡这条线，经典不碰）。
                            // v714: 学之前先过可信度门
                            // （InfoParse.aiCardPlausible）
                            // ——AI 看错的种类（如把淘宝
                            // 促销文案认成快递）既不学也
                            // 不回递出卡：把 kind 改回
                            // none，BubbleWindow 那边
                            // 自然不出卡。
                            if (((String) arrayList2
                                    .get(optInt)).isEmpty()
                                    && !"none".equals(
                                            optString)) {
                                String gateText =
                                        (String) arrayList3
                                                .get(optInt)
                                        + " "
                                        + (String) arrayList5
                                                .get(optInt);
                                if (InfoParse
                                        .aiCardPlausible(
                                                optString,
                                                gateText)) {
                                    LearnedRules.learn(
                                            NotificationService.this,
                                            (String) arrayList4
                                                    .get(optInt),
                                            (String) arrayList3
                                                    .get(optInt),
                                            optString);
                                } else {
                                    FileLog.i("Light info ai"
                                            + " card rejected"
                                            + " kind="
                                            + optString
                                            + " (gate)");
                                    optString = "none";
                                }
                            }
                            sb3.append((String) arrayList.get(optInt)).append("\u0001").append(optString).append("\u0001").append(jSONObject4.optString("title", "")).append("\u0001").append(jSONObject4.optString("sub", "")).append("\u0001").append(r33).append("\u0001").append(jSONObject4.optString("copy", "")).append("\n");
                        }
                    }
                    Intent intent2 = new Intent(NotificationService.ACTION_AI_INFO_RESULT);
                    intent2.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
                    intent2.putExtra("infoResult", sb3.toString());
                    NotificationService.this.sendBroadcast(intent2);
                    FileLog.i("Light info ai result n=" + jSONArray2.length());
                } catch (Throwable th2) {
                    FileLog.i("Light info ai fail: " + th2.getMessage());
                }
            }
        }).start();
    }


    // ------------------------------------------------------------
    // v1143: 陌生来电查黄页（心语提醒，同一闸同一纪律）
    // ------------------------------------------------------------

    /** 来电通知命中时的号码识别：通讯录里没有的号
     * 码，响铃期快速查黄页（只发号码本身、主源
     * 2.5s 超时上限、同号本地缓存 30 天不重复
     * 查），查到才以心语提醒告知（ACTION_CALLERID
     * → 边缘闪 + 播报出口口径语音）；查不到/超时/
     * 无网就只当普通陌生号、不编造身份。通讯录联
     * 系人不查不播。治理：心语总闸（aiTodayLine）
     * + 通讯录权限（无权限整件静默、每日一行回
     * 执）。数据源（v1145）：主源 tmini PhoneInfo
     * （无 Key，只看 Text 判机构名/标记，IsHave 不
     * 是标记旗禁用），失败/超时/无标记需归属地时
     * 回落 360 归属地库；接线只在 callerIdLookup
     * 一处，回执带 source 与结果类别。 */
    private void callerIdCheck(
            StatusBarNotification sbn,
            Notification notification) {
        try {
            android.content.SharedPreferences feats =
                    getSharedPreferences(
                            "flymebobo_features",
                            android.content.Context
                                    .MODE_PRIVATE);
            if (!feats.getBoolean("aiTodayLine", true)) {
                return;
            }
            // v1151: 安全区「陌生来电黄页查询」门
            // （预览定稿）。v1153: 只读安全开关。
            // v1358（wei 2026-12-23：安全开关取消，
            // AI 总开关开了默认全部给予）：门改读
            // AI 总开关——AI 关时整件不查（号码不
            // 出设备）；AI 开 = 全开。
            if (!FeatureFlags.aiEnabled) {
                return;
            }
            Bundle ex = notification.extras;
            if (ex == null) {
                return;
            }
            String title = ex.getString("android.title");
            CharSequence textCs = ex.getCharSequence(
                    "android.text");
            String both = (title == null ? "" : title)
                    + " " + (textCs == null
                            ? "" : textCs.toString());
            java.util.regex.Matcher m =
                    java.util.regex.Pattern.compile(
                            "1[3-9]\\d{9}|0\\d{2,3}-?\\d{7,8}")
                            .matcher(both.replace(" ", ""));
            if (!m.find()) {
                return;
            }
            final String num = m.group(0).replace("-", "");
            android.content.SharedPreferences places =
                    getSharedPreferences(
                            "flymebobo_places",
                            android.content.Context
                                    .MODE_PRIVATE);
            long now = System.currentTimeMillis();
            if (num.equals(places.getString(
                    "callerIdLastNum", ""))
                    && now - places.getLong(
                            "callerIdLastAt", 0)
                                    < 10L * 60000L) {
                return;
            }
            places.edit().putString("callerIdLastNum", num)
                    .putLong("callerIdLastAt", now).apply();
            if (checkSelfPermission(
                    "android.permission.READ_CONTACTS")
                    != android.content.pm.PackageManager
                            .PERMISSION_GRANTED) {
                String today = new java.text
                        .SimpleDateFormat("yyyy-MM-dd",
                                java.util.Locale.US)
                                        .format(new java
                                                .util.Date());
                if (!today.equals(places.getString(
                        "callerIdPermLogDate", ""))) {
                    places.edit().putString(
                            "callerIdPermLogDate", today)
                            .apply();
                    FileLog.i("Xinyu skip caller-id"
                            + " why=no-contacts-perm");
                }
                return;
            }
            // 通讯录命中 → 照原姓名逻辑，不查不播。
            // v1151: 这次读取归安全区「通讯录与通话
            // 记录读取」管。v1153: 只读安全开关。
            // v1358（wei 2026-12-23：安全开关取消，
            // AI 总开关开了默认全部给予）：门改读
            // AI 总开关（号码照常走黄页：黄页门只
            // 发号码本身、不发通讯录内容，两门同读
            // AI 总开关、各自落点不变）。
            android.database.Cursor cur = null;
            try {
                if (FeatureFlags.aiEnabled) {
                android.net.Uri uri = android.net.Uri
                        .withAppendedPath(
                                android.provider.ContactsContract
                                        .PhoneLookup
                                        .CONTENT_FILTER_URI,
                                android.net.Uri.encode(num));
                cur = getContentResolver().query(uri,
                        new String[]{android.provider
                                .ContactsContract.PhoneLookup
                                .DISPLAY_NAME},
                        null, null, null);
                if (cur != null && cur.moveToFirst()) {
                    FileLog.i("Xinyu caller-id contact"
                            + " (no lookup)");
                    return;
                }
                }
            } catch (Throwable ignored) {
            } finally {
                if (cur != null) {
                    try {
                        cur.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
            // 本地缓存（同号 30 天）。
            try {
                org.json.JSONObject cache =
                        new org.json.JSONObject(
                                places.getString(
                                        "callerIdCache",
                                        "{}"));
                org.json.JSONObject hit =
                        cache.optJSONObject(num);
                if (hit != null && now - hit.optLong(
                        "ts", 0) < 30L * 86400000L) {
                    fireCallerId(hit.optString("text"),
                            hit.optString("tag", ""));
                    String hcat = hit.optString("cat",
                            "");
                    if (hcat.isEmpty()) {
                        hcat = hit.optString("tag", "")
                                .isEmpty() ? "none"
                                        : "tag";
                    }
                    FileLog.i("Xinyu caller-id hit"
                            + " source=cache cat=" + hcat
                            + " text="
                            + hit.optString("text"));
                    return;
                }
            } catch (Throwable ignored) {
            }
            new Thread(new Runnable() {
                @Override
                public void run() {
                    // v1156: 数据走主设备——黄页查
                    // 询先委托主设备跑同一份查询，
                    // 委托不成（离线/超时/被拒）回
                    // 落本机直查，口径与时限不变。
                    String[] r = CfgShare
                            .callerIdViaPrimary(
                                    NotificationService.this,
                                    num);
                    boolean viaPrimary = r != null;
                    if (r == null) {
                        r = callerIdLookup(num);
                    }
                    android.content.SharedPreferences pl =
                            getSharedPreferences(
                                    "flymebobo_places",
                                    android.content.Context
                                            .MODE_PRIVATE);
                    if (r == null) {
                        FileLog.i("Xinyu caller-id miss"
                                + " source=none cat=miss"
                                + " num=***"
                                + num.substring(Math.max(0,
                                        num.length() - 4)));
                        return;
                    }
                    try {
                        org.json.JSONObject cache =
                                new org.json.JSONObject(
                                        pl.getString(
                                                "callerIdCache",
                                                "{}"));
                        org.json.JSONObject e =
                                new org.json.JSONObject();
                        e.put("text", r[0]);
                        e.put("tag", r[1]);
                        e.put("src", r[2]);
                        e.put("cat", r[3]);
                        e.put("ts", System
                                .currentTimeMillis());
                        cache.put(num, e);
                        pl.edit().putString("callerIdCache",
                                cache.toString()).apply();
                    } catch (Throwable ignored) {
                    }
                    fireCallerId(r[0], r[1]);
                    FileLog.i("Xinyu caller-id result"
                            + " source=" + (viaPrimary
                                    ? "primary" : r[2])
                            + (viaPrimary
                                    ? " inner=" + r[2]
                                    : "")
                            + " cat=" + r[3]
                            + (r[1].isEmpty() ? ""
                                    : " tag=" + r[1])
                            + " text=" + r[0]);
                }
            }, "caller-id").start();
        } catch (Throwable t) {
            FileLog.i("CallerId check fail " + t);
        }
    }

    /** Text 是否为标记词（机构名不含这些词）：
     * 命中即按标记处理，主体另用归属地。 */
    private static boolean isCallerTagText(String text) {
        String[] kw = {"诈骗", "推销", "骚扰", "广告",
                "营销", "中介", "催收", "快递", "送餐",
                "外卖", "贷款", "保险", "房产", "装修",
                "猎头", "培训"};
        for (String k : kw) {
            if (text.contains(k)) {
                return true;
            }
        }
        return false;
    }

    /** 归属地拼装（与 360 口径一致）：地域在前、
     * 运营商以「 · 」缀后，任一为空自动省略。 */
    private static String callerPlaceText(String loc,
            String sp) {
        loc = loc == null ? "" : loc.trim();
        sp = sp == null ? "" : sp.trim();
        if (loc.isEmpty()) {
            return sp;
        }
        return sp.isEmpty() ? loc : loc + " · " + sp;
    }

    /** 号码查询接线（v1145，只发号码本身）：
     * 主源 tmini PhoneInfo（无 Key 无签名）——
     * 只看 Text：非空非标记词＝机构名（identity，
     * 原样作展示主体）；非空含标记词＝标记（tag，
     * 主体用归属地）；空＝普通号（none，只用归
     * 属地）。IsHave 不是标记旗，禁止据此判标
     * 记。主源连接 1s + 读取 1.5s（响铃期上限
     * 2.5s），失败/超时/Text 空且无归属地时回
     * 落 360 归属地库。返回 {主体, 标记,
     * source, 类别}，全无结果返回 null（miss）。
     * v1156: 改 package-private——CfgShare 主设
     * 备侧 serve 的 callerid 服务直调同一份查询
     * （isServing 守卫下不会自委托）。 */
    static String[] callerIdLookup(String num) {
        java.net.HttpURLConnection conn = null;
        try {
            java.net.URL url = new java.net.URL(
                    "https://tmini.net/api/PhoneInfo"
                            + "?phone=" + num);
            conn = (java.net.HttpURLConnection)
                    url.openConnection();
            conn.setConnectTimeout(1000);
            conn.setReadTimeout(1500);
            conn.setRequestMethod("GET");
            java.io.BufferedReader br =
                    new java.io.BufferedReader(
                            new java.io.InputStreamReader(
                                    conn.getInputStream(),
                                    "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            br.close();
            org.json.JSONObject j =
                    new org.json.JSONObject(sb.toString());
            org.json.JSONObject d =
                    j.optJSONObject("data");
            if (j.optInt("code", -1) == 0 && d != null) {
                String text = d.optString("Text", "")
                        .trim();
                String place = callerPlaceText(
                        d.optString("Province", "")
                                + d.optString("City", ""),
                        d.optString("CardType", ""));
                if (!text.isEmpty()) {
                    if (isCallerTagText(text)) {
                        String who = place;
                        if (who.isEmpty()) {
                            String p360 =
                                    callerId360Place(num);
                            who = p360 == null
                                    ? "陌生号码" : p360;
                        }
                        return new String[]{who, text,
                                "tmini", "tag"};
                    }
                    return new String[]{text, "",
                            "tmini", "identity"};
                }
                if (!place.isEmpty()) {
                    return new String[]{place, "",
                            "tmini", "none"};
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
        String p = callerId360Place(num);
        if (p != null && !p.isEmpty()) {
            return new String[]{p, "", "360", "none"};
        }
        return null;
    }

    /** 360 归属地库（兜底，只发号码本身，连接/
     * 读取各 1.5s 超时）：返回拼好的「地域 · 运
     * 营商」，查不到/失败返回 null。 */
    private static String callerId360Place(String num) {
        java.net.HttpURLConnection conn = null;
        try {
            java.net.URL url = new java.net.URL(
                    "https://cx.shouji.360.cn/phonearea"
                            + ".php?number=" + num);
            conn = (java.net.HttpURLConnection)
                    url.openConnection();
            conn.setConnectTimeout(1500);
            conn.setReadTimeout(1500);
            conn.setRequestMethod("GET");
            java.io.BufferedReader br =
                    new java.io.BufferedReader(
                            new java.io.InputStreamReader(
                                    conn.getInputStream(),
                                    "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            br.close();
            org.json.JSONObject j =
                    new org.json.JSONObject(sb.toString());
            org.json.JSONObject d = j.optJSONObject("data");
            if (d == null) {
                return null;
            }
            String place = callerPlaceText(
                    d.optString("province", "")
                            + d.optString("city", ""),
                    d.optString("sp", ""));
            return place.isEmpty() ? null : place;
        } catch (Throwable t) {
            return null;
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void fireCallerId(String who, String tag) {
        try {
            String text;
            boolean warn = "推销".equals(tag)
                    || "诈骗".equals(tag)
                    || (tag != null && (tag.contains("推销")
                            || tag.contains("诈骗")));
            if (tag != null && !tag.isEmpty()
                    && !warn) {
                text = who + " 来电（标记：" + tag + "）";
            } else if (warn) {
                text = "小心，" + who + " 来电，标记为"
                        + tag;
            } else {
                text = "陌生来电：" + who;
            }
            android.content.Intent out =
                    new android.content.Intent(
                            MorningReceiver.ACTION_CALLERID);
            out.setPackage("com.android.systemui");
            out.putExtra("text", text);
            sendBroadcast(out);
        } catch (Throwable ignored) {
        }
    }

    private boolean isCallNotification(StatusBarNotification statusBarNotification, Notification notification) {
        if (notification == null) {
            return false;
        }
        if ((statusBarNotification != null && "com.android.incallui".equals(statusBarNotification.getPackageName())) || "call".equals(notification.category)) {
            return true;
        }
        if (notification.fullScreenIntent == null) {
            return false;
        }
        String packageName = statusBarNotification != null ? statusBarNotification.getPackageName() : null;
        if (packageName != null) {
            String lowerCase = packageName.toLowerCase();
            if (lowerCase.contains("dialer") || lowerCase.contains("phone") || lowerCase.contains("telecom") || lowerCase.contains("incallui") || lowerCase.contains("call")) {
                return true;
            }
        }
        try {
            Bundle bundle = notification.extras;
            String string = bundle != null ? bundle.getString("android.title") : null;
            if (string == null) {
                return false;
            }
            if (string.replaceAll("[^0-9]", "").length() >= 7 || string.contains("来电") || string.contains("呼入")) {
                return true;
            }
            return string.contains("正在呼叫");
        } catch (Throwable th) {
            return false;
        }
    }

    private static boolean isMeituanLiveNotif(StatusBarNotification statusBarNotification, Notification notification) {
        if (statusBarNotification == null || notification == null) {
            return false;
        }
        try {
            if (notification.extras == null) {
                return false;
            }
            if (!(notification.extras.getBoolean("is_live", false) || notification.extras.getBundle("notification.live.capsule") != null)) {
                return false;
            }
            if (!PKG_MEITUAN.equals(notification.extras.getString("notification.live.app.pkg.delegated"))) {
                if (!PKG_MEITUAN.equals(statusBarNotification.getPackageName())) {
                    return false;
                }
            }
            return true;
        } catch (Throwable th) {
            return false;
        }
    }

    @Override // android.service.notification.NotificationListenerService
    public void onNotificationPosted(StatusBarNotification statusBarNotification) {
        CharSequence charSequence;
        if (statusBarNotification == null || statusBarNotification.getNotification() == null) {
            return;
        }
        try {
            Notification notification = statusBarNotification.getNotification();
            FileLog.i("Posted pkg=" + statusBarNotification.getPackageName() + " key=" + statusBarNotification.getKey() + " flags=" + notification.flags);
            // v1019: 功耗统计——到达即记（含随后被收纳/
            // 早退丢弃的），在 Posted 行后、任何早退前。
            PowerStats.noteNotif();
            // v1024: 最吵应用排行榜同点记账——按应用
            // 分账，与 noteNotif 同口径（同一 Posted
            // 点位、含被收纳的），总数对得上。
            PowerStats.noteAppNotif(
                    statusBarNotification.getPackageName());
            if (isCallNotification(statusBarNotification, notification)) { callerIdCheck(statusBarNotification, notification); return; }
            MediaSession.Token token = null;
            Bundle bundle2 = notification.extras;
            if (bundle2 != null) {
                try {
                    Parcelable parcelable = bundle2.getParcelable("android.mediaSession");
                    if (parcelable instanceof MediaSession.Token) {
                        token = (MediaSession.Token) parcelable;
                    }
                } catch (Throwable th2) {
                }
            }
            boolean z6 = !isSongRecognition(notification) && ("transport".equals(notification.category) || token != null || isKnownMusicApp(statusBarNotification.getPackageName(), notification));
            if (z6 && !freshFeatureBool("musicVideo", FeatureFlags.musicVideo) && isVideoApp(statusBarNotification.getPackageName())) {
                z6 = false;
            }
            if (isMeituanLiveNotif(statusBarNotification, notification)) {
                FileLog.i("LivePass meituan key=" + statusBarNotification.getKey());
                return;
            }
            boolean z7 = ((notification.flags & 2) == 0 && (notification.flags & 64) == 0) ? false : true;
            Bundle bundle3 = notification.extras;
            int i = bundle3 != null ? bundle3.getInt("android.progress", 0) : 0;
            int i2 = bundle3 != null ? bundle3.getInt("android.progressMax", 0) : 0;
            boolean z8 = bundle3 != null && bundle3.getBoolean("android.progressIndeterminate", false);
            // v986(P1): 下载判定的一/二级信号先于融合
            // 算好，供下面 DownloadSignal.judge 使用
            // （三级信号优先级口径见 DownloadSignal）。
            int dlStructuredLevel = 0;
            if (i2 > 0 || "progress".equals(notification.category)) {
                dlStructuredLevel = 2;
            } else if (z8) {
                dlStructuredLevel = 1;
            }
            int[] readProgressFromRemoteViews = readProgressFromRemoteViews(notification);
            boolean dlRvProgress = readProgressFromRemoteViews != null;
            if (readProgressFromRemoteViews != null && readProgressFromRemoteViews[1] > 0) {
                if ((readProgressFromRemoteViews[0] * 100) / readProgressFromRemoteViews[1] > (i2 > 0 ? (i * 100) / i2 : -1)) {
                    i = readProgressFromRemoteViews[0];
                    i2 = readProgressFromRemoteViews[1];
                }
            }
            boolean z9 = i2 > 0 || z8;
            if (!z7 || z9 || z6) {
                String text = getText(bundle3, "android.title");
                String text2 = getText(bundle3, "android.text");
                String text3 = getText(bundle3, "android.bigText");
                if (text2 == null || text2.isEmpty()) {
                    text2 = getText(bundle3, "android.bigText");
                }
                if (text2 == null || text2.isEmpty()) {
                    text2 = getLastTextLine(bundle3);
                }
                if (text2 == null || text2.isEmpty()) {
                    text2 = getLatestMessageText(bundle3);
                }
                if ((text2 == null || text2.isEmpty()) && (charSequence = notification.tickerText) != null && !charSequence.toString().trim().isEmpty()) {
                    text2 = charSequence.toString();
                }
                if (text2 == null || text2.isEmpty()) {
                    text2 = getText(bundle3, "android.subText");
                }
                int i3 = -1;
                boolean z10 = false;
                if (!z6) {
                    String text4 = bundle3 != null ? getText(bundle3, "android.infoText") : null;
                    String text5 = bundle3 != null ? getText(bundle3, "android.subText") : null;
                    i3 = DownloadParse.readPct(notification, text, text2);
                    // v986(P1): 判定收口到 DownloadSignal
                    // 一份（与 hook 侧同函数同规则，判定
                    // 对账看两边 KeepDecide）。一/二级信
                    // 号已足时不算文案帧（三级只是兜底）；
                    // 文案帧在其余情形与 z10 块内共用。
                    DownloadParse.TextFrame dlFrame = null;
                    int dlTextPct = -1;
                    int dlTextHits = 0;
                    if (dlStructuredLevel < 2 && !dlRvProgress) {
                        dlFrame = DownloadParse.textFrame(statusBarNotification.getKey(), text, text2, text4, text5);
                        dlTextPct = dlFrame.textPct;
                        dlTextHits = dlFrame.textHits;
                    }
                    int dlSig = DownloadSignal.judge(statusBarNotification.getPackageName(), notification.getChannelId(), text, text2, dlStructuredLevel, dlRvProgress, i3, dlTextPct, dlTextHits);
                    // NS 侧沿旧门：融合进度有值才进下载管
                    // 线（Tracker 靠百分比驱动帧）。
                    z10 = dlSig != DownloadSignal.NO && i3 >= 0;
                    if (z10) {
                        if (dlFrame == null) {
                            dlFrame = DownloadParse.textFrame(statusBarNotification.getKey(), text, text2, text4, text5);
                        }
                        // v986: 主线程熔断——解析累计超
                        // 150ms 即跳过归一化、标题/正文原
                        // 样放行。单条通知的文本处理从此
                        // 不可能无限期占用主线程（死循环
                        // 已在 DownloadParse 结构上消除 +
                        // 输入已截断，这里是防同类病灶复
                        // 发的护栏；正常输入全簇 <1ms）。
                        long dlParseStart = SystemClock.uptimeMillis();
                        long[] readDownloadBytes = dlFrame.downloadedTotal != null ? dlFrame.downloadedTotal : DownloadParse.readBytes(notification);
                        long j = readDownloadBytes != null ? readDownloadBytes[0] : -1L;
                        long j2 = readDownloadBytes != null ? readDownloadBytes[1] : -1L;
                        boolean dlFused = SystemClock.uptimeMillis() - dlParseStart > 150;
                        long parseEtaSeconds = dlFused ? -1L : dlFrame.eta;
                        // v987(P2): 状态进 DownloadTracker
                        // （按 key 一下载一格）——速度按
                        // key 在 Tracker 里算（文案速度优
                        // 先、否则字节差速；旧单槽
                        // trackDownloadSpeed 迁入），归一
                        // 化仍在本处算好，成品帧喂 Tracker
                        // 做去重 / 300ms 合并 / 广播。
                        DownloadTracker dlTracker = downloadTracker();
                        long effSpeed = dlFused ? -1L : dlTracker.trackSpeed(statusBarNotification.getKey(), j, dlFrame.speed);
                        String dlTitle = text;
                        String dlText = text2;
                        if (dlFused) {
                            FileLog.i("Download parse fuse pkg=" + statusBarNotification.getPackageName()
                                    + " elapsed=" + (SystemClock.uptimeMillis() - dlParseStart) + "ms (raw text kept)");
                        } else {
                            String[] normalizeDownload = DownloadParse.normalize(text, text2, i3, j, j2, effSpeed, parseEtaSeconds);
                            dlTitle = normalizeDownload[0];
                            dlText = normalizeDownload[1];
                            text = dlTitle;
                            text2 = dlText;
                        }
                        // v957 规则一（搬入 Tracker）：同
                        // 包同下载换了新 key——同包其余格
                        // 先撤旧卡，防旧卡残留等 stale 清扫。
                        dlTracker.retireOtherKeysForPkg(statusBarNotification.getPackageName(), statusBarNotification.getKey());
                        dlTracker.onFrame(statusBarNotification.getKey(), statusBarNotification.getPackageName(), dlTitle, dlText, i3, i3 >= 100);
                    } else if (i3 < 0 && dlSig == DownloadSignal.DONE) {
                        String completeKey = statusBarNotification.getKey();
                        // v957 规则二（搬入 Tracker）：完成
                        // 通知另起新 key、同包旧进度格还在
                        // 跟踪时——以旧 key 原地翻 100% 完
                        // 成（标题/文案与旧 tick 完成口径一
                        // 致），不采用新 key；旧路把
                        // downloadKey 覆盖成新 key 后，旧进
                        // 度通知被撤时 key 对不上不发
                        // REMOVE，旧卡冻在 90 几 % 只能等
                        // stale 清扫。无同包旧格时以新 key
                        // 直发完成帧（旧路采用新 key 后由
                        // tick 读出 100% 广播，净效果一致）。
                        String[] flipTitle = DownloadParse.normalize(text, text2, 100, -1L, -1L, -1L, -1L);
                        String flipText = (text == null || !text.contains("安装")) ? "下载完成" : "安装完成";
                        DownloadTracker dlTracker = downloadTracker();
                        if (!dlTracker.flipComplete(statusBarNotification.getPackageName(), completeKey, flipTitle[0], flipText)) {
                            dlTracker.onFrame(completeKey, statusBarNotification.getPackageName(), flipTitle[0], flipText, 100, true);
                        }
                    }
                }
                String str3 = null;
                if (z6 && bundle3 != null) {
                    String str4 = this.musicKey;
                    String str5 = null;
                    String str6 = null;
                    String str7 = null;
                    String str8 = null;
                    MediaSession.Token token2 = token;
                    if (token2 != null) {
                        try {
                            if (this.musicToken != null && !this.musicToken.equals(token2)) {
                                if (this.musicController != null) {
                                    if (this.musicCallback != null) {
                                        try {
                                            this.musicController.unregisterCallback(this.musicCallback);
                                        } catch (Throwable th3) {
                                        }
                                    }
                                    this.musicController = null;
                                }
                                this.musicCallback = null;
                                this.lastLyricSent = null;
                            }
                            this.musicToken = token2;
                            this.musicKey = statusBarNotification.getKey();
                            // v1271: 记下最近放歌的 App——
                            // 推荐歌卡「放」时没 session 就
                            // 拉这家（与当前音乐卡同口径）。
                            // v1351: 只记认识的音乐 App——
                            // 任意带媒体会话的通知都会走到
                            // 这里（Facebook 播视频也有
                            // session），不 gate 就把非音乐
                            // App 记成最近放歌的 App（2026-
                            // 12-20 05:49 日志：Facebook 被
                            // 记成 lastMusicPkg，诊断拿它当
                            // 音乐平台、tpl=none）。
                            if (RecoCard.isKnownMusicPkg(
                                    statusBarNotification
                                            .getPackageName())) {
                                try {
                                    getSharedPreferences(
                                            "flymebobo_features",
                                            MODE_PRIVATE).edit()
                                            .putString(
                                                    "lastMusicPkg",
                                                    statusBarNotification
                                                            .getPackageName())
                                            .apply();
                                } catch (Throwable ignored) {
                                }
                            }
                            ensureMusicController();
                            if (this.musicListening) {
                                setupMusicListener();
                            } else if (FeatureFlags.lightMusicScreen
                                    && NotificationService.this
                                            .screenLyricWanted()) {
                                // v888: 自愈重武装——NS 进程
                                // 重绑、音乐通知移除都会把
                                // musicListening 打回 false，
                                // 此前只能等 SystemUI 侧再发
                                // 一次武装广播；两次安装/重绑
                                // 之间面板先开就永远等不到
                                // 歌词行。光幕形态且歌词跟
                                // 随想要开着时（v891：判据值
                                // 由两卡共用的「词」键落
                                // 盘），音乐一到 NS 自己把
                                // 监听接回来（判据口径同
                                // SystemUI 的 lightMusicIn
                                // 重武装）。
                                this.musicListening = true;
                                setupMusicListener();
                                FileLog.i("Lyric listen auto-arm (screen lyric on)");
                            }
                            MediaMetadata metadata = new MediaController(this, token2).getMetadata();
                            if (metadata != null) {
                                str5 = metadata.getString("android.media.metadata.TITLE");
                                str7 = metadata.getString("android.media.metadata.ARTIST");
                                str6 = metadata.getString("android.media.metadata.DISPLAY_SUBTITLE");
                                str8 = metadata.getString("android.media.metadata.ALBUM_ARTIST");
                            }
                        } catch (Throwable th4) {
                        }
                    }
                    updateLyricCandidates(notification, str4 != null && str4.equals(statusBarNotification.getKey()));
                    if (text != null && !text.isEmpty()) {
                        String str9 = null;
                        String str10 = null;
                        try {
                            CharSequence applicationLabel = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(statusBarNotification.getPackageName(), 0));
                            if (applicationLabel != null && applicationLabel.toString().equals(text)) {
                                String str11 = this.currentLyricTicker;
                                if (str11 == null || str11.isEmpty()) {
                                    str11 = this.currentLyricBigText;
                                }
                                if (str11 == null || str11.isEmpty()) {
                                    str11 = this.currentLyricText;
                                }
                                String[] parseArtistSong = parseArtistSong(str11);
                                if (parseArtistSong != null) {
                                    str10 = parseArtistSong[0];
                                    str9 = parseArtistSong[1];
                                }
                                if (str9 == null && str5 != null && !str5.isEmpty() && !isCreditOrLyricTitle(str5) && !str5.equals(text)) {
                                    str9 = str5;
                                    if (str7 != null && !str7.isEmpty() && !isCreditOrLyricTitle(str7)) {
                                        str10 = str7;
                                    }
                                }
                                if (str9 == null && str11 != null && !str11.isEmpty() && str11.length() <= 30 && !isCreditOrLyricTitle(str11) && !isStatusMessage(str11)) {
                                    str9 = str11.trim();
                                }
                            }
                        } catch (Throwable th5) {
                        }
                        if (str9 != null) {
                            text = str9;
                            if (str10 != null) {
                                text2 = str10;
                            }
                        }
                    }
                    str3 = resolveMusicLyric(str5, str6, str7, str8, text);
                    if ((text2 == null || text2.isEmpty()) && str7 != null && !str7.isEmpty() && !isCreditOrLyricTitle(str7)) {
                        text2 = str7;
                    }
                }
                // v840: 前置过滤分支与主裁决共用的现读值
                // （开关审计 §3-1/高-6）——NS 的内存静态
                // FeatureFlags.notif 自 v827 起已被证伪
                // （FEATURE_TOGGLE 接收器在 NS 侧不送
                // 达、静态冻结在连接时），13 个前置分支
                // 此前只看冻结值、且不认 keepOriginal 与
                // 轻气泡「放行」档：总开关关了 NS 照撤、
                // 开着保留原通知时被判重复/摘要/stale 的
                // 通知照样被撤。这里在分支链之前统一现读
                // prefs 一次：nsNotifOn = 总开关现值；
                // nsKeepShade = 保留原通知现值 || 该应用
                // 设为放行（mode 3）。任一成立，前置分支
                // 只放行不撤除（与主裁决 origCancelled
                // 同口径）。
                // v841: 保留判定改走 KeepDecision 唯一公式
                // （与 SystemUI 钩子侧同一份代码）；现读
                // 值在这里算一次，主裁决直接复用，不再到
                // 裁决点重读第二遍。
                final boolean nsNotifOn = freshFeatureBool(
                        "notif", FeatureFlags.notif);
                boolean nsRel = false;
                try {
                    AppRules.load(this);
                    nsRel = AppRules.modeFor(
                            statusBarNotification
                                    .getPackageName()) == 3;
                } catch (Throwable ignored) {
                }
                final boolean nsKo = freshFeatureBool(
                        "keepOriginal",
                        FeatureFlags.keepOriginal);
                // v983: 锁屏显示通知（wei 定，常用组，
                // 默认关）——开关现读 + 裁决这一刻的锁屏
                // 状态（PrivacyMask.isLocked，Keyguard
                // 口径与 v829 一致）：两者都成立，本条
                // 按保留走（原通知留在锁屏上，收纳栈照
                // 常进）。撤除是到达即执行的即时动作，
                // 锁屏判定就取裁决这一刻，与「锁屏期间
                // 到达」同义；解锁后不补撤。
                final boolean nsLockKeep = freshFeatureBool(
                        "lockShowNotif",
                        FeatureFlags.lockShowNotif)
                        && PrivacyMask.isLocked(this);
                final boolean nsKeepShade = KeepDecision
                        .keepShade(nsKo, nsRel, nsLockKeep);
                if ((text == null || text.isEmpty()) && (text2 == null || text2.isEmpty())) {
                    if (z6 || z10 || !nsNotifOn || nsKeepShade) {
                        return;
                    }
                    try {
                        cancelNotif(statusBarNotification);
                        return;
                    } catch (Throwable th6) {
                        return;
                    }
                }
                String packageName = statusBarNotification.getPackageName();
                if (i3 >= 0 && i2 <= 0) {
                    i = i3;
                    i2 = 100;
                }
                int parseProgressPercent = parseProgressPercent(text2);
                if (parseProgressPercent < 0) {
                    parseProgressPercent = parseProgressPercent(text);
                }
                if (parseProgressPercent >= 0) {
                    if (parseProgressPercent > (i2 > 0 ? (i * 100) / i2 : -1)) {
                        if (i2 > 0) {
                            i = (parseProgressPercent * i2) / 100;
                        } else {
                            i2 = 100;
                            i = parseProgressPercent;
                        }
                        z9 = true;
                    }
                }
                if (!z9 && !z6 && System.currentTimeMillis() - statusBarNotification.getPostTime() > STALE_WINDOW_MS) {
                    FileLog.i("Stale notification dropped (>5s old): " + packageName);
                    if (z6 || z10 || !nsNotifOn || nsKeepShade) {
                        return;
                    }
                    try {
                        cancelNotif(statusBarNotification);
                        return;
                    } catch (Throwable th7) {
                        return;
                    }
                }
                int i4 = z9 ? 512 : PKG_MEITUAN.equals(packageName) || PKG_ELEME.equals(packageName) || PKG_AMAP.equals(packageName) ? 576 : 578;
                if (!z6 && (notification.flags & i4) != 0) {
                    FileLog.i("Notification dropped by flags mask " + i4 + ": " + packageName);
                    if (z10 || !nsNotifOn || nsKeepShade) {
                        return;
                    }
                    try {
                        cancelNotif(statusBarNotification);
                        return;
                    } catch (Throwable th8) {
                        return;
                    }
                }
                if (isRepeatNotifFingerprint(packageName, statusBarNotification, text, text2, i, i2)) {
                    FileLog.i("Repeat notification fingerprint dropped: " + packageName);
                    if (z6 || z10 || !nsNotifOn || nsKeepShade) {
                        return;
                    }
                    try {
                        cancelNotif(statusBarNotification);
                        return;
                    } catch (Throwable th9) {
                        return;
                    }
                }
                if (isRepeatNotif(statusBarNotification.getKey(), text, text2, i, i2)) {
                    FileLog.i("Repeat notification key dropped: " + statusBarNotification.getKey());
                    if (z6 || z10 || !nsNotifOn || nsKeepShade) {
                        return;
                    }
                    try {
                        cancelNotif(statusBarNotification);
                        return;
                    } catch (Throwable th10) {
                        return;
                    }
                }
                if (isStalePostTime(statusBarNotification.getKey(), statusBarNotification.getPostTime())) {
                    FileLog.i("Stale postTime dropped: " + statusBarNotification.getKey());
                    if (z6 || z10 || !nsNotifOn || nsKeepShade) {
                        return;
                    }
                    try {
                        cancelNotif(statusBarNotification);
                        return;
                    } catch (Throwable th11) {
                        return;
                    }
                }
                if (isRedundantMessage(statusBarNotification, notification, bundle3, packageName, text, text2)) {
                    FileLog.i("Redundant message dropped (already seen): " + packageName);
                    if (z6 || z10 || !nsNotifOn || nsKeepShade) {
                        return;
                    }
                    try {
                        cancelNotif(statusBarNotification);
                        return;
                    } catch (Throwable th12) {
                        return;
                    }
                }
                if (isRedundantPushCopy(packageName, text, text2)) {
                    FileLog.i("Redundant push copy dropped: " + packageName);
                    if (z6 || z10 || !nsNotifOn || nsKeepShade) {
                        return;
                    }
                    try {
                        cancelNotif(statusBarNotification);
                        return;
                    } catch (Throwable th13) {
                        return;
                    }
                }
                if (!z9 && isPkgFingerprintRepeat(packageName, text, text2)) {
                    FileLog.i("Duplicate notification dropped (pkg fp): " + packageName);
                    if (z6 || z10 || !nsNotifOn || nsKeepShade) {
                        return;
                    }
                    try {
                        cancelNotif(statusBarNotification);
                        return;
                    } catch (Throwable th14) {
                        return;
                    }
                }
                if (!z9 && isFingerprintRepeat(packageName, text, text2)) {
                    FileLog.i("Duplicate notification dropped (content fp): " + packageName);
                    if (z6 || z10 || !nsNotifOn || nsKeepShade) {
                        return;
                    }
                    try {
                        cancelNotif(statusBarNotification);
                        return;
                    } catch (Throwable th15) {
                        return;
                    }
                }
                if (isRedundantGroupSummary(notification, packageName)) {
                    FileLog.i("Group summary dropped (child already shown): " + packageName);
                    if (z6 || z10 || !nsNotifOn || nsKeepShade) {
                        return;
                    }
                    try {
                        cancelNotif(statusBarNotification);
                        return;
                    } catch (Throwable th16) {
                        return;
                    }
                }
                if (isSummaryOf(packageName, text, text2)) {
                    FileLog.i("Summary dropped: " + packageName);
                    if (z6 || z10 || !nsNotifOn || nsKeepShade) {
                        return;
                    }
                    try {
                        cancelNotif(statusBarNotification);
                        return;
                    } catch (Throwable th17) {
                        return;
                    }
                }
                if (isAggregatedSummary(packageName, text2)) {
                    FileLog.i("Aggregated summary dropped: " + packageName);
                    if (z6 || z10 || !nsNotifOn || nsKeepShade) {
                        return;
                    }
                    try {
                        cancelNotif(statusBarNotification);
                        return;
                    } catch (Throwable th18) {
                        return;
                    }
                }
                noteNotifGroup(notification, packageName);
                recordNotif(statusBarNotification.getKey(), text, text2, packageName, statusBarNotification.getPostTime(), i, i2);
                if (z6) {
                    boolean z11 = (isCreditOrLyricTitle(text) || (text != null && !text.isEmpty() && text.equals(str3)) || text == null || text.isEmpty() || text.equals(this.currentMusicTitle)) ? false : true;
                    boolean z12 = (text2 == null || text2.isEmpty() || text2.equals(this.currentMusicArtist)) ? false : true;
                    if (this.currentMusicNotifKey != null && this.currentMusicNotifKey.equals(statusBarNotification.getKey()) && !z11 && !z12) {
                        try {
                            Intent intent = new Intent(ACTION_LYRIC);
                            intent.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
                            intent.putExtra("key", statusBarNotification.getKey());
                            intent.putExtra("lyrics", str3);
                            sendBroadcast(intent);
                            return;
                        } catch (Throwable th19) {
                            return;
                        }
                    }
                    long j3 = -1;
                    long j4 = -1;
                    try {
                        if (this.musicController != null) {
                            MediaMetadata metadata2 = this.musicController.getMetadata();
                            if (metadata2 != null) {
                                j3 = metadata2.getLong("android.media.metadata.DURATION");
                            }
                            PlaybackState playbackState = this.musicController.getPlaybackState();
                            if (playbackState != null) {
                                j4 = playbackState.getPosition();
                            }
                        }
                    } catch (Throwable th20) {
                    }
                    if (!((z11 || z12) ? z12 ? true : (this.currentMusicTitle == null || this.currentMusicTitle.isEmpty()) ? true : (j3 <= 0 || this.currentMusicDurationMs <= 0 || j3 == this.currentMusicDurationMs) ? (j4 < 0 || j4 >= STALE_WINDOW_MS) ? j4 < 0 && j3 <= 0 : true : true : false)) {
                        try {
                            Intent intent2 = new Intent(ACTION_LYRIC);
                            intent2.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
                            intent2.putExtra("key", statusBarNotification.getKey());
                            intent2.putExtra("lyrics", str3);
                            sendBroadcast(intent2);
                            return;
                        } catch (Throwable th21) {
                            return;
                        }
                    }
                    this.currentMusicTitle = text;
                    this.currentMusicArtist = text2;
                    this.currentMusicNotifKey = statusBarNotification.getKey();
                    if (j3 > 0) {
                        this.currentMusicDurationMs = j3;
                    }
                }
                // v841: 撤除裁决重写（wei 令，四轮补丁后
                // 整条链换掉）。每条通知的裁决只在这里算
                // 一次：输入是前置分支之前已现读好的
                // nsNotifOn / nsKo / nsRel（裁决点不再重
                // 读第二遍——v827 起这里另读一遍 prefs、
                // 前置分支读的是更早一份，两份输入同一条
                // 通知能读出两个值），公式走 KeepDecision
                // （与 SystemUI 钩子侧同一份代码、同一组
                // 输入）。裁决随 ACTION_NOTIFY 广播显式
                // 带出（origCancelled 恒带，见下），钩子
                // 侧不再自算第二份公式。验收看 KeepDecide
                // 行（src=ns 与 src=hook 同 key 对照）。
                // v654 口径不变：保留原通知是通用开关，
                // 开着时气泡/收纳照常、NS 不撤这条，原
                // 通知留在通知栏，两边都能点开。
                boolean z13 = z10;
                boolean z14 = nsRel;
                boolean keepOrigShade = nsKo;
                if (!z6 && !z13) {
                    if (keepOrigShade) {
                        FileLog.i("KeepOriginal keep shade pkg=" + statusBarNotification.getPackageName());
                    }
                    if (z14) {
                        FileLog.i("Light release keep shade pkg=" + statusBarNotification.getPackageName());
                    }
                    // v983: 本条是靠锁屏保留留下来的
                    // （其余两路都没保留它）时单独留痕。
                    if (nsLockKeep && !keepOrigShade && !z14) {
                        FileLog.i("LockShow keep shade pkg=" + statusBarNotification.getPackageName());
                    }
                }
                final boolean origCancelled = KeepDecision
                        .origCancelled(nsNotifOn, keepOrigShade,
                                z14, z6, z13, nsLockKeep);
                FileLog.i("KeepDecide src=ns key="
                        + statusBarNotification.getKey()
                        + " pkg="
                        + statusBarNotification.getPackageName()
                        + " keep=" + (!origCancelled)
                        + " ko=" + keepOrigShade
                        + " rel=" + z14
                        + " lk=" + nsLockKeep
                        + " master=" + nsNotifOn);
                // v1180 模式切换（wei 21:41
                // 定）：判定已落判到家（模式 B）
                // 时，每条保留通知到达触发引擎
                // 一趟实时查询刷新判定——通知本
                // 身只管播报，查询是引擎被通知触
                // 发的。未落判到家（模式 A）时本
                // 调用直接返回，保鲜归基站变化＋
                // 15s 查询会话。门与模式判读在
                // VoiceAnnouncer.onKeptNotifi-
                // cation 内收口；异步、不阻塞转
                // 发链。
                if (!origCancelled) {
                    try {
                        VoiceAnnouncer
                                .onKeptNotification(this,
                                        statusBarNotification
                                                .getKey());
                    } catch (Throwable ignored) {
                    }
                }
                // v988(P3): v842 的 KeepAlive 诊断探针
                // 整套下线——它要回答的问题（保留的通知
                // 被谁撤走）当期已结案，探针却一直常开：
                // 每条保留通知 +800ms/+2500ms 各一次全
                // 量 getActiveNotifications + 一行日志，
                // 下载豁免通知每帧一投就挂一对，是主线
                // 程上的无效功（2026-12-03 晚日志 194
                // 行）。RemoveReason 行保留（每撤一条一
                // 行，量级正常）。
                // v830: 补播门与撤除决策不分家——补播只在
                // 原通知真被撤时发生（同一个 origCancelled
                // 把关带声与回放）。v827 曾分家（去掉
                // keepOrigShade 单设 origReplay），前提是
                // 「Flyme 上保留的原通知不响」；真机证明那
                // 时它不响只是因为 NS 还在照撤，v827(b) 修
                // 好撤除决策后原通知自己会响，分家只剩双
                // 响，已回退。
                Intent intent3 = new Intent(ACTION_NOTIFY);
                intent3.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
                intent3.putExtra("key", statusBarNotification.getKey());
                intent3.putExtra("pkg", statusBarNotification.getPackageName());
                intent3.putExtra("title", text);
                intent3.putExtra("text", text2);
                if (text3 != null) {
                    intent3.putExtra("bigText", text3);
                }
                intent3.putExtra("lyrics", str3);
                intent3.putExtra("postTime", statusBarNotification.getPostTime());
                // v800: 渠道 ID 随广播带过去——SystemUI 侧靠
                // 它认模块自家 AI 类通知（心语/落卡/行程提
                // 醒），防自产自销进轻气泡收纳栈（见
                // BubbleWindow.isOwnAiNotice）。
                try {
                    Notification chNotif = statusBarNotification
                            .getNotification();
                    if (chNotif != null) {
                        intent3.putExtra("channelId",
                                chNotif.getChannelId());
                    }
                } catch (Throwable ignored) {
                }
                intent3.putExtra("isMusic", z6);
                intent3.putExtra("isDownload", z10);
                if (z10) {
                    intent3.putExtra("download_pct", i3);
                }
                try {
                    Notification notification2 = statusBarNotification.getNotification();
                    if (notification2 != null && notification2.contentIntent != null) {
                        intent3.putExtra("content_intent", notification2.contentIntent);
                    }
                } catch (Throwable th22) {
                }
                if (z6) {
                    try {
                        Notification notification3 = statusBarNotification.getNotification();
                        Bitmap bitmap = null;
                        if (notification3 != null && notification3.extras != null) {
                            bitmap = bitmapFromLargeIcon(notification3.extras.getParcelable("android.largeIcon"));
                        }
                        if (bitmap != null && (bitmap.getWidth() > 128 || bitmap.getHeight() > 128)) {
                            bitmap = Bitmap.createScaledBitmap(bitmap, 128, 128, true);
                        }
                        if (bitmap != null) {
                            intent3.putExtra("album_art", bitmap);
                        }
                    } catch (Throwable th23) {
                    }
                }
                // v723: 原声随广播带给 SystemUI：SystemUI
                // 在气泡弹出/收纳到达时用 OrigSound 补播原
                // 通知自带的声音。只有这条真会被 NS 撤除
                // （origCancelled）时才带——原通知保留时系
                // 统自己会响，不带声、SystemUI 侧也不补播
                // （v830 回退 v827 的分家，见上）。
                // v841: origCancelled 改恒带——true/false
                // 都是 NS 的裁决本身，广播路以这份为准
                // （此前只在 true 时带，false 靠接收侧缺省
                // 猜，"没带"与"裁决为保留"分不清）。
                if (origCancelled) {
                    try {
                        android.net.Uri origSnd = OrigSound
                                .resolveSound(getCurrentRanking(),
                                        statusBarNotification.getKey(),
                                        notification);
                        if (origSnd != null) {
                            intent3.putExtra("origSound",
                                    origSnd.toString());
                        }
                    } catch (Throwable ignored) {
                    }
                }
                intent3.putExtra("origCancelled", origCancelled);
                try {
                    sendBroadcast(intent3);
                } catch (Throwable th24) {
                }
                // v1081: 局域网同步到达记账——与面板投递
                // 同点位（唯一漏斗）：普通通知进账发给
                // 对端，音乐/下载在 LanSync 源头拦下。
                // 同步关着时 LanSync 未启动、零开销。
                try {
                    LanSync.onLocalPost(this,
                            statusBarNotification.getKey(),
                            statusBarNotification
                                    .getPackageName(),
                            text, text2,
                            statusBarNotification
                                    .getPostTime(),
                            z6, z10);
                } catch (Throwable ignored) {
                }
                if (origCancelled) {
                    try {
                        cancelNotif(statusBarNotification);
                    } catch (Throwable th26) {
                    }
                }
            }
        } catch (Throwable th27) {
        }
    }

    // ================= v1081 局域网面板同步桥 =================

    /** 同步引擎的本机出口：远端事件落账后的效果全
     * 在这里转成广播/本机动作——镜像行（出身是对
     * 端）直投面板；本机通知被对端动过（出身是本
     * 机、actor 是对端）按动作落地：read 只通知面
     * 板标读，clear 连原通知一并撤（cancelByKey，
     * 面板行由随后的移除链与状态广播双路收），
     * store 通知面板挪进时光机。 */
    private final LanSync.Sink lanSyncSink =
            new LanSync.Sink() {
                @Override
                public void onRemotePost(LanSync.Entry e) {
                    sendLanSyncRemote("post", e);
                }

                @Override
                public void onRemoteState(LanSync.Entry e) {
                    if (e == null) {
                        return;
                    }
                    boolean mine = LanSync.myDevId(
                            NotificationService.this)
                            .equals(e.dev);
                    if (mine
                            && e.state == LanSync.ST_CLEARED) {
                        try {
                            cancelByKey(e.key, e.pkg);
                        } catch (Throwable ignored) {
                        }
                    }
                    sendLanSyncRemote("state", e);
                }

                @Override
                public void onCatchUp(int n) {
                    FileLog.i("LanSync catchup applied n="
                            + n);
                }
            };

    /** 引擎 → 面板广播。target 由出身决定：本机通
     * 知 = "local"（面板按真 key 找行），对端通知
     * = "mirror"（面板按合成键找行）。 */
    private void sendLanSyncRemote(String kind,
            LanSync.Entry e) {
        if (e == null) {
            return;
        }
        try {
            boolean mine = LanSync.myDevId(this)
                    .equals(e.dev);
            Intent it = new Intent(ACTION_LANSYNC_REMOTE);
            it.setPackage("com.android.systemui");
            it.putExtra("kind", kind);
            it.putExtra("target", mine ? "local"
                    : "mirror");
            it.putExtra("dev", e.dev);
            String name = "";
            try {
                name = LanSync.peerName(e.dev);
            } catch (Throwable ignored) {
            }
            it.putExtra("name", mine
                    ? LanSync.deviceName() : name);
            it.putExtra("key", e.key);
            it.putExtra("pkg", e.pkg == null
                    ? "" : e.pkg);
            it.putExtra("title", e.title == null
                    ? "" : e.title);
            it.putExtra("text", e.text == null
                    ? "" : e.text);
            it.putExtra("postTime", e.postTime);
            it.putExtra("state", e.state);
            sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    /** 关同步时的清行广播：面板把镜像行全摘掉。 */
    private void sendLanSyncPurge() {
        try {
            Intent it = new Intent(ACTION_LANSYNC_REMOTE);
            it.setPackage("com.android.systemui");
            it.putExtra("kind", "purge");
            sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    /** 总开关翻动（设置页广播来）：v1307 传输为
     * 通知同步与数据同步共用，两边任一开着就启
     * 引擎；两边都关才停。面板镜像行只归通知
     * 同步，通知开关关了才清（数据开关翻动不
     * 清镜像）。传入的 on 是通知开关旧值，不
     * 再用，以 prefs 现值为准再核一次。 */
    private void onLanSyncToggle(boolean on) {
        boolean notifOn = LanSync.isEnabled(this);
        boolean dataOn = MultiSync.isLanDataOn(this);
        if (notifOn || dataOn) {
            LanSync.start(this, lanSyncSink);
        } else {
            LanSync.stop();
            sendLanSyncPurge();
        }
    }

    /** v842 诊断：三参版移除回调——系统撤走每条通知时
     * 把 reason 一并落盘（RemoveReason 行），定死保留
     * 下来的原通知是被谁、以什么理由撤走的（配对的
     * KeepAlive 探针已于 v988/P3 下线，本行保留）。
     * super 的默认实现链回下面的一参版，本类原
     * 有移除处理（高德导航结束 / 下载 / 音乐善后）原样
     * 执行一次，不重复、不遗漏。 */
    @Override // android.service.notification.NotificationListenerService
    public void onNotificationRemoved(
            StatusBarNotification statusBarNotification,
            RankingMap rankingMap, int reason) {
        try {
            FileLog.i("RemoveReason key="
                    + (statusBarNotification == null
                            ? "null"
                            : statusBarNotification.getKey())
                    + " pkg="
                    + (statusBarNotification == null
                            ? "null"
                            : statusBarNotification
                                    .getPackageName())
                    + " reason=" + reason);
        } catch (Throwable ignored) {
        }
        super.onNotificationRemoved(statusBarNotification,
                rankingMap, reason);
    }

    @Override // android.service.notification.NotificationListenerService
    public void onNotificationRemoved(StatusBarNotification statusBarNotification) {
        if (statusBarNotification != null) {
            try {
                if (PKG_AMAP.equals(statusBarNotification.getPackageName())) {
                    String str = null;
                    if (statusBarNotification.getId() == 99910002) {
                        str = "footnavi";
                    } else if (statusBarNotification.getId() == 99910003) {
                        str = "ridenavi";
                    }
                    if (str != null) {
                        try {
                            Intent intent = new Intent(ACTION_NAVI_END);
                            intent.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
                            intent.putExtra("bizType", str);
                            sendBroadcast(intent);
                        } catch (Throwable th) {
                        }
                    }
                }
            } catch (Throwable th2) {
            }
        }
        // v987(P2): 下载撤卡按 key 走 Tracker（在册才
        // 发 REMOVE；多下载并行互不顶槽，旧单槽口径已删）。
        if (statusBarNotification != null && this.downloadTracker != null) {
            this.downloadTracker.onRemoved(statusBarNotification.getKey());
        }
        if (statusBarNotification == null || this.musicKey == null || !this.musicKey.equals(statusBarNotification.getKey())) {
            return;
        }
        try {
            Intent intent2 = new Intent(ACTION_MUSIC_GONE);
            intent2.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
            intent2.putExtra("key", statusBarNotification.getKey());
            // v1213: 带上包名——SystemUI 侧 key 漂移
            // 时靠同包认领音乐结束，免得小签不自动
            // 隐藏（用户反馈）。
            intent2.putExtra("pkg",
                    statusBarNotification.getPackageName());
            sendBroadcast(intent2);
        } catch (Throwable th4) {
        }
        this.musicListening = false;
        teardownMusicSession();
        this.musicToken = null;
        this.musicKey = null;
    }
}
