package com.chenan.flymebobo;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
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
    // v1061: 借道异常主动提醒——BorrowAlert 评估后
    // 把结论（级别/文案/是否闪一轮）推给 SystemUI
    // 显示（面板告知条 + 呼吸灯异常闪）。
    public static final String ACTION_BORROW_ALERT = "com.chenan.flymebobo.BORROW_ALERT";
    // v1031: 打标自学词表被设置页清空——通知
    // SystemUI 把本地来源的标签当场摘掉（词表文
    // 件本身由设置页删，SystemUI 的文件缓存按改
    // 时间自动失效，这条广播只管已显示的标签）。
    public static final String ACTION_TAG_TABLE_CLEAR = "com.chenan.flymebobo.TAG_TABLE_CLEAR";
    // v693: 概览（最近任务）显隐——启动器进程的探针
    // 钩到后广播给 SystemUI 的 BubbleWindow 让位/恢复。
    public static final String ACTION_OVERVIEW = "com.chenan.flymebobo.OVERVIEW";
    public static final String ACTION_AI_INFO_RESULT = "com.chenan.flymebobo.AI_INFO_RESULT";
    // v647: 手动识别（识屏栏按钮 / 选中文字 / 分享 /
    // 快捷方式）——SystemUI 本地没认出时托 NS 用 AI
    // 兜底，结果回 SystemUI 弹悬浮卡。
    public static final String ACTION_MANUAL_RECOGNIZE = "com.chenan.flymebobo.MANUAL_RECOGNIZE";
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
    public static final String ACTION_MUSIC_PROGRESS = "com.chenan.flymebobo.MUSIC_PROGRESS";
    public static final String ACTION_FEATURE_TOGGLE = "com.chenan.flymebobo.FEATURE_TOGGLE";
    public static final String ACTION_APP_RULES = "com.chenan.flymebobo.APP_RULES";
    public static final String ACTION_SET_APP_RULE = "com.chenan.flymebobo.SET_APP_RULE";
    public static final String ACTION_SET_LIGHT_DOT_POS = "com.chenan.flymebobo.SET_LIGHT_DOT_POS";
    // v865: 光幕音乐卡「词」键的显隐选择落盘（同
    // SET_LIGHT_DOT_POS 通道：SystemUI 发广播、NS
    // 写 prefs + 镜像）。
    public static final String ACTION_SET_MUSIC_SCREEN_LYRIC = "com.chenan.flymebobo.SET_MUSIC_SCREEN_LYRIC";
    public static final String ACTION_LIGHT_OPEN = "com.chenan.flymebobo.LIGHT_OPEN";
    public static final String ACTION_LIGHT_RECALL_OPEN = "com.chenan.flymebobo.LIGHT_RECALL_OPEN";
    // v925: App 主页快捷入口开面板（extra "recall"=true 时直达时光机页）。
    public static final String ACTION_LIGHT_PANEL_OPEN = "com.chenan.flymebobo.LIGHT_PANEL_OPEN";
    public static final String ACTION_MUSIC_GONE = "com.chenan.flymebobo.MUSIC_GONE";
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
            if (NotificationService.ACTION_MUSIC_CONTROL.equals(intent.getAction())) {
                NotificationService.this.handleMusicControl(intent.getStringExtra("command"), intent.getLongExtra("seek_position", -1L));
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
            return packageInfo.versionName + " (" + packageInfo.versionCode + ")";
        } catch (Throwable th) {
            return "unknown";
        }
    }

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
        // v928: Agent 换供血配置推送器 + 借识图
        // 回包接收（与借道同路，NS 侧）。
        ensureAgentSwapPusher();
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
        LearnedTags.migrateIfNeeded();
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
            intentFilter.addAction(ACTION_SET_APP_RULE);
            intentFilter.addAction(ACTION_SET_LIGHT_DOT_POS);
            intentFilter.addAction(ACTION_SET_MUSIC_SCREEN_LYRIC);
            intentFilter.addAction(StoreSuggest.ACTION_ASKED);
            intentFilter.addAction(StoreSuggest.ACTION_BAN);
            method.invoke(this, this.callControlReceiver, intentFilter, 2);
        } catch (Throwable th) {
            try {
                IntentFilter intentFilter2 = new IntentFilter();
                intentFilter2.addAction(ACTION_DISMISS);
                intentFilter2.addAction(ACTION_MUSIC_CONTROL);
                intentFilter2.addAction(ACTION_SET_APP_RULE);
                intentFilter2.addAction(ACTION_SET_LIGHT_DOT_POS);
                intentFilter2.addAction(ACTION_SET_MUSIC_SCREEN_LYRIC);
                intentFilter2.addAction(StoreSuggest.ACTION_ASKED);
                intentFilter2.addAction(StoreSuggest.ACTION_BAN);
                registerReceiver(this.callControlReceiver, intentFilter2);
            } catch (Throwable th2) {
            }
        }
        FeatureFlags.load(this);
        // v932: load 已给 NS 内存灌入 fileOrPrefs 初值，
        // 此后供血推送以内存活值为准（见 pushAgentSwapConfig）。
        agentSwapFlagsLoaded = true;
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
                        // v1035: 标签位置两档（show
                        // extra 带 body/tail）——更新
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
     * pending（复用 mergeTodos 的归一去重 + 8 条上
     * 限，与次日 prep 的 AI 整理不会重复记两份——
     * prep 是整本重写、即时记的条目在流水里也有原
     * 卡信息，AI 按同一件事归一）。 */
    private void handleInfoLanded(Intent intent) {
        try {
            android.content.SharedPreferences feats =
                    getSharedPreferences(
                            "flymebobo_features",
                            android.content.Context
                                    .MODE_PRIVATE);
            if (!feats.getBoolean("aiEnabled", false)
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
                mergeTodos(one, todayStr);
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

    private boolean aiUseAicy() {
        try {
            // v845: 通道没存过值时默认 aicy（wei 令：以
            // 他导出的配置为新装默认，导出值 "aicy"）。
            return "aicy".equals(getSharedPreferences(
                    "flymebobo_ai",
                    android.content.Context.MODE_PRIVATE)
                    .getString("aiChannel", "aicy"));
        } catch (Throwable t) {
            return false;
        }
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
                            } else {
                                handleMorningPrep(intent);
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
        try {
            android.content.IntentFilter filter =
                    new android.content.IntentFilter(
                            MorningReceiver.ACTION_MORNING_PREP);
            filter.addAction(
                    MorningReceiver.ACTION_NUDGE_PREP);
            filter.addAction(
                    MorningReceiver.ACTION_TODAY_LINE_PREP);
            filter.addAction(
                    MorningReceiver
                            .ACTION_TODAY_WEATHER_REQ);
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

    /** v640: 傍晚巡检——记忆 + 今天的流水喂给 AI，
     * 挑一件最该提醒的事，一句话广播给 SystemUI 闪。 */
    private void handleNudgePrep() {
        try {
            android.content.SharedPreferences aiPrefs =
                    getSharedPreferences("flymebobo_ai",
                            android.content.Context
                                    .MODE_PRIVATE);
            String apiKey = AiKey.decrypt(
                    aiPrefs.getString("aiKey", ""));
            boolean useAicy = aiUseAicy();
            if (!useAicy && (apiKey == null
                    || apiKey.isEmpty())) {
                return;
            }
            org.json.JSONObject mem = AiMemory.load(this);
            String memText = AiMemory.promptText(mem);
            if (memText.isEmpty()) {
                return;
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
            String prompt = "你的记忆本：\n" + memText
                    + "\n今天到现在的通知流水：\n"
                    + blob
                    + "\n现在是傍晚。请以" + who
                    + "的身份，"
                    + withPersonaName(AiPrompts.get(this,
                            AiPrompts.KEY_NUDGE,
                            AiPrompts.NUDGE_DEFAULT));
            String r = useAicy
                    ? aicyAsk("你是" + who
                            + "，只输出正文。", prompt)
                    : aiChatOnce(
                            aiPrefs.getString("aiBase",
                                    "https://api.deepseek.com"),
                            apiKey,
                            aiPrefs.getString("aiModel",
                                    "deepseek-chat"), prompt);
            if (r != null) {
                // v737: 同今日一句的防呆拆包（围栏
                // JSON 回包别整坨上药丸）；拆不开就
                // 当没这回事，不闪、不打扰。
                String t = cleanNudgeReply(r);
                if (t != null) {
                    android.content.Intent out =
                            new android.content.Intent(
                                    MorningReceiver
                                            .ACTION_NUDGE);
                    out.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
                    out.putExtra("text", t);
                    sendBroadcast(out);
                    FileLog.i("Butler nudge sent");
                } else {
                    FileLog.i("Nudge parse fallback");
                }
            }
        } catch (Throwable t) {
            FileLog.i("Butler nudge fail " + t);
        } finally {
            aiFastOverride.remove();
        }
    }

    /** v640: AI 摘出的待办并进记忆本 pending（去重）。 */
    private void mergeTodos(org.json.JSONArray todos,
            String yday) {
        if (todos == null || todos.length() == 0) {
            return;
        }
        try {
            org.json.JSONObject mem = AiMemory.load(this);
            org.json.JSONArray pending =
                    mem.optJSONArray("pending");
            if (pending == null) {
                pending = new org.json.JSONArray();
                mem.put("pending", pending);
            }
            java.util.ArrayList<String> have =
                    new java.util.ArrayList<>();
            for (int i = 0; i < pending.length(); i++) {
                org.json.JSONObject e =
                        pending.optJSONObject(i);
                if (e != null) {
                    have.add(e.optString("text", "")
                            .replace(" ", ""));
                }
            }
            boolean changed = false;
            for (int i = 0; i < todos.length(); i++) {
                org.json.JSONObject t =
                        todos.optJSONObject(i);
                if (t == null) {
                    continue;
                }
                String text = t.optString("text", "")
                        .trim();
                if (text.isEmpty() || text.length() > 40) {
                    continue;
                }
                String norm = text.replace(" ", "");
                boolean dup = false;
                for (String h : have) {
                    if (!h.isEmpty() && (h.contains(norm)
                            || norm.contains(h))) {
                        dup = true;
                        break;
                    }
                }
                if (dup) {
                    continue;
                }
                org.json.JSONObject e =
                        new org.json.JSONObject();
                e.put("text", text);
                e.put("since", yday == null ? "" : yday);
                pending.put(e);
                have.add(norm);
                changed = true;
            }
            while (pending.length() > 8) {
                pending.remove(0);
            }
            if (changed) {
                AiMemory.save(this, mem);
                FileLog.i("Morning todos merged");
            }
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
                        + MorningReceiver.lastWxSunsetMin);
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
            sendBroadcast(out);
            FileLog.i("Today weather sent city=" + city
                    + " cond=" + w[0] + " cur=" + cur);
        } catch (Throwable t) {
            FileLog.i("Today weather fail " + t);
        }
    }

    /** v735: 今日一句生成——SystemUI 把今日上下文
     * （摘要为主料 + 天气/行程/待取/收纳概况/时段）
     * 托过来，用当前 AI 通道出一句，回广播。AI 不
     * 可用/失败也回一份 ok=false，SystemUI 那边退
     * 回显示摘要原文或留上一句，不硬凑。 */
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
        try {
            android.content.SharedPreferences aiPrefs =
                    getSharedPreferences("flymebobo_ai",
                            android.content.Context
                                    .MODE_PRIVATE);
            String apiKey = AiKey.decrypt(
                    aiPrefs.getString("aiKey", ""));
            boolean useAicy = aiUseAicy();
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
            appendTodayPart(blob, "现在时段",
                    in.getStringExtra("period"));
            appendTodayPart(blob, "天气",
                    in.getStringExtra("weather"));
            appendTodayPart(blob, "最近的行程",
                    in.getStringExtra("trip"));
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
            appendTodayPart(blob, "最近的新鲜事",
                    fetchTodayFreshNews());
            appendTodayPart(blob,
                    "手头通知的摘要（为主）",
                    in.getStringExtra("summary"));
            // v909: 心语也读记忆本（wei 定）——带上记
            // 忆本全文，让心语能结合他的习惯、还没了
            // 结的事和记住的人说话。记忆本关着或本子
            // 是空的就不带（promptText 空串自动跳过，
            // appendTodayPart 同口径）；心语原有规矩
            // 不动（下面仍强制关快速思考）。
            try {
                android.content.SharedPreferences
                        lineFeats = getSharedPreferences(
                                "flymebobo_features",
                                android.content.Context
                                        .MODE_PRIVATE);
                if (lineFeats.getBoolean("aiMemory",
                        true)) {
                    appendTodayPart(blob, "你的记忆本",
                            AiMemory.promptText(
                                    AiMemory.load(this)));
                }
            } catch (Throwable ignored) {
            }
            // v788: 心语禁用快速思考（wei 定）——这一
            // 次调用强制 fast=false 走云端思考，不受
            // aiSummaryFast 影响（摘要/打标照旧各走
            // 各的开关）。
            aiFastOverride.set(Boolean.FALSE);
            FileLog.i("TodayLine fast forced off");
            String prompt = blob.toString()
                    + withPersonaName(AiPrompts.get(this,
                            AiPrompts.KEY_TODAY,
                            AiPrompts.TODAY_DEFAULT));
            String r = useAicy
                    ? aicyAsk("你是" + who
                            + "，只输出正文。", prompt)
                    : aiChatOnce(
                            aiPrefs.getString("aiBase",
                                    "https://api.deepseek.com"),
                            apiKey,
                            aiPrefs.getString("aiModel",
                                    "deepseek-chat"), prompt);
            String t = cleanTodayLineReply(r);
            if (t != null) {
                out.putExtra("ok", true);
                out.putExtra("text", t);
                // v914: 心语的实际生成通道——直走
                // aicyAsk 的成功即借道（free）；走
                // aiChatOnce 的读同线程 provenance。
                String lineSrc = useAicy ? "free"
                        : aiProvTl.get();
                out.putExtra("src",
                        lineSrc == null ? "" : lineSrc);
                sendBroadcast(out);
                FileLog.i("Today line ai ok len="
                        + t.length());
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
                rs = bingSearchTitles(d[1], 3);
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
            String text) {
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
                    bingSearchTitles(q, 3);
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
     * 题+摘要，解析法同 AicyChat v0.2 WebSearch。 */
    private static java.util.List<String[]>
            bingSearchTitles(String query, int max)
                    throws Exception {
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

    /** v737: 早报正文拆包——正文不是单句：只剥围
     * 栏与 JSON 外壳（取 body/message/text 等字
     * 段），保留多句与换行，长度界沿用原有的
     * 8–400，不套单句的正则抽取（那会把正文砍成
     * 一句）。拆不开回 null，调用方回退规则版。 */
    private static String cleanMorningBodyReply(
            String r) {
        if (r == null) {
            return null;
        }
        String t = r.trim()
                .replace("```json", " ")
                .replace("```", " ").trim();
        if (t.startsWith("{")) {
            try {
                org.json.JSONObject o =
                        new org.json.JSONObject(t);
                String[] keys = {"body", "message",
                        "text", "content", "digest",
                        "summary"};
                for (String k : keys) {
                    String v = o.optString(k, "");
                    if (v != null
                            && v.trim().length() >= 8) {
                        t = v.trim();
                        break;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        // 壳没拆开（JSON 残体/数组/围栏残留）判失
        // 败，带壳正文绝不上卡。
        if (t.startsWith("{") || t.startsWith("[")
                || t.contains("```")) {
            return null;
        }
        if (t.length() < 8 || t.length() > 400) {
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

    private void handleMorningPrep(
            android.content.Intent in) {
        android.content.Intent out =
                new android.content.Intent(
                        MorningReceiver.ACTION_REPORT);
        out.setPackage("com.android.systemui"); // v840 explicit delivery (audit high-5)
        out.putExtra("line", in.getStringExtra("line"));
        out.putExtra("body", in.getStringExtra("body"));
        out.putExtra("dateStr",
                in.getStringExtra("dateStr"));
        out.putExtra("city", in.getStringExtra("city"));
        out.putExtra("digestHead",
                in.getStringExtra("digestHead"));
        out.putExtra("digestText",
                in.getStringExtra("digestText"));
        out.putExtra("digestChips",
                in.getStringExtra("digestChips"));
        out.putExtra("weeklyHead",
                in.getStringExtra("weeklyHead"));
        out.putExtra("weeklyText",
                in.getStringExtra("weeklyText"));
        // v753: 回顾/周总结页统计段透传（待办数在下
        // 面待办合并处往 digestStats 尾段追加）。
        out.putExtra("digestStats",
                in.getStringExtra("digestStats"));
        out.putExtra("weeklyStats",
                in.getStringExtra("weeklyStats"));
        try {
            android.content.SharedPreferences aiPrefs =
                    getSharedPreferences("flymebobo_ai",
                            android.content.Context
                                    .MODE_PRIVATE);
            String apiKey = AiKey.decrypt(
                    aiPrefs.getString("aiKey", ""));
            boolean useAicy = aiUseAicy();
            if (useAicy || (apiKey != null
                    && !apiKey.isEmpty())) {
                String apiBase = aiPrefs.getString(
                        "aiBase", "https://api.deepseek.com");
                String apiModel = aiPrefs.getString(
                        "aiModel", "deepseek-chat");
                android.content.SharedPreferences feats =
                        getSharedPreferences(
                                "flymebobo_features",
                                android.content.Context
                                        .MODE_PRIVATE);
                String name = morningPersonaName();
                String who = name.isEmpty()
                        ? "贴身助理" : "「" + name + "」";
                String blob = in.getStringExtra("aiBlob");
                boolean wantMAi = in.getBooleanExtra(
                        "wantMorningAi", false);
                boolean wantDAi = in.getBooleanExtra(
                        "wantDigestAi", false);
                boolean wantMem = in.getBooleanExtra(
                        "wantMemory", false);
                boolean wantTodo = in.getBooleanExtra(
                        "wantTodo", false);
                boolean digestEnabled =
                        in.getStringExtra("digestHead")
                                != null;
                boolean digestDone = false;
                org.json.JSONObject memObj = wantMem
                        ? AiMemory.load(this) : null;
                // v909: 本机事实补充（使用情况/日历/
                // 音乐/信息卡沉淀，全在本机统计成文字）
                // ——记忆更新、回顾、早报共用一段，与
                // placeFacts 并列拼进提示词。
                String memExtraFacts = "";
                if (wantMem || wantDAi || wantMAi
                        || in.getBooleanExtra(
                                "wantWeekly", false)) {
                    memExtraFacts = MemoryFacts
                            .extraFacts(this,
                                    in.getStringExtra(
                                            "yday"));
                }
                // 1) 记忆更新：开了回顾 AI 就合并成一次
                // 调用（记忆+回顾一起出），否则单独更。
                if (wantMem && blob != null
                        && !blob.isEmpty()) {
                    boolean combined = wantDAi
                            && digestEnabled;
                    aiFastOverride.set(Boolean.FALSE);
                    String placeFacts = "";
                    String pn = in.getStringExtra(
                            "placeNow");
                    String hm = in.getStringExtra(
                            "homeText");
                    if ((pn != null && !pn.isEmpty())
                            || (hm != null
                                    && !hm.isEmpty())) {
                        placeFacts = "\n补充事实："
                                + (pn != null && !pn.isEmpty()
                                        ? "用户现在大概在 "
                                                + pn + "；"
                                        : "")
                                + (hm != null && !hm.isEmpty()
                                        ? "学到的家在 " + hm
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
                            + (combined
                                    ? ",\"digest\":\"昨日回顾"
                                            + "\",\"highlights"
                                            + "\":[\"重点\"]"
                                    : "")
                            + (wantTodo
                                    ? ",\"todos\":[{\"text\":"
                                            + "\"\",\"due\":\"\"}]"
                                    : "")
                            + "}。规矩："
                            + AiPrompts.get(this,
                                    AiPrompts.KEY_MEMORY,
                                    AiPrompts.MEMORY_DEFAULT)
                            + "新记的 since 填 " + yday
                            + "，老条目保留原 since。"
                            + (combined
                                    ? withPersonaName(
                                            AiPrompts.get(this,
                                                    AiPrompts
                                                            .KEY_DIGEST,
                                                    AiPrompts
                                                            .DIGEST_DEFAULT))
                                    : "")
                            + (wantTodo
                                    ? AiPrompts.get(this,
                                            AiPrompts
                                                    .KEY_TODO,
                                            AiPrompts
                                                    .TODO_DEFAULT)
                                    : "")
                            + "只输出 JSON。";
                    String r = useAicy
                            ? aicyAsk("你是" + who
                                    + "，只输出 JSON。", prompt)
                            : aiChatOnce(apiBase, apiKey,
                                    apiModel, prompt);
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
                                    for (String k
                                            : AiMemory.KEYS) {
                                        org.json.JSONArray a =
                                                nm.optJSONArray(
                                                        k);
                                        if (a == null) {
                                            nm.put(k,
                                                    new org.json
                                                            .JSONArray());
                                        } else if (a.length()
                                                > 8) {
                                            org.json.JSONArray
                                                    cut =
                                                    new org.json
                                                            .JSONArray();
                                            for (int i = 0;
                                                    i < 8; i++) {
                                                cut.put(a
                                                        .get(i));
                                            }
                                            nm.put(k, cut);
                                        }
                                    }
                                    AiMemory.save(this, nm);
                                    memObj = nm;
                                    FileLog.i("Morning memory updated");
                                }
                                if (wantTodo) {
                                    org.json.JSONArray tdArr =
                                            o.optJSONArray(
                                                    "todos");
                                    mergeTodos(tdArr,
                                            in.getStringExtra(
                                                    "yday"));
                                    if (tdArr != null
                                            && tdArr.length()
                                                    > 0) {
                                        String dsNow = out
                                                .getStringExtra(
                                                        "digestStats");
                                        out.putExtra(
                                                "digestStats",
                                                (dsNow == null
                                                        ? ""
                                                        : dsNow)
                                                        + "\u0001"
                                                        + tdArr
                                                                .length());
                                    }
                                }
                                if (combined) {
                                    String dg = o.optString(
                                            "digest", "");
                                    if (!dg.isEmpty()) {
                                        out.putExtra(
                                                "digestText",
                                                dg);
                                        digestDone = true;
                                    }
                                    org.json.JSONArray hl =
                                            o.optJSONArray(
                                                    "highlights");
                                    if (hl != null
                                            && hl.length()
                                                    > 0) {
                                        StringBuilder cb =
                                                new StringBuilder();
                                        for (int i = 0;
                                                i < hl.length()
                                                        && i < 3;
                                                i++) {
                                            if (i > 0) {
                                                cb.append(
                                                        "\u0001");
                                            }
                                            cb.append(hl
                                                    .optString(
                                                            i, ""));
                                        }
                                        out.putExtra(
                                                "digestChips",
                                                cb.toString());
                                    }
                                }
                            }
                        } catch (Throwable t) {
                            FileLog.i("Morning memory parse fail");
                        }
                    }
                }
                String memText = memObj != null
                        ? AiMemory.promptText(memObj) : "";
                // 1.5) 待办单独摘（没开记忆本时）。
                if (wantTodo && !wantMem && blob != null
                        && !blob.isEmpty()) {
                    aiFastOverride.set(Boolean.FALSE);
                    String tp = "下面是昨天的通知流水（应"
                            + "用｜标题｜正文）：\n" + blob
                            + "\n只输出 JSON：{\"todos\":"
                            + "[{\"text\":\"要办的事\"}]}"
                            + "。把明确要去办的事（要回复/"
                            + "要交/要取/要处理）摘出来，"
                            + "text 一句话说清办什么，最多 "
                            + "4 条，没有给空数组。";
                    String tr = useAicy
                            ? aicyAsk("你是" + who
                                    + "，只输出 JSON。", tp)
                            : aiChatOnce(apiBase, apiKey,
                                    apiModel, tp);
                    if (tr != null) {
                        try {
                            int l = tr.indexOf('{');
                            int rr = tr.lastIndexOf('}');
                            if (l >= 0 && rr > l) {
                                org.json.JSONArray tdArr =
                                        new org.json.JSONObject(
                                                tr.substring(l,
                                                        rr + 1))
                                                .optJSONArray(
                                                        "todos");
                                mergeTodos(tdArr,
                                        in.getStringExtra(
                                                "yday"));
                                if (tdArr != null
                                        && tdArr.length() > 0) {
                                    String dsNow = out
                                            .getStringExtra(
                                                    "digestStats");
                                    out.putExtra(
                                            "digestStats",
                                            (dsNow == null
                                                    ? ""
                                                    : dsNow)
                                                    + "\u0001"
                                                    + tdArr
                                                            .length());
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
                // 2) 回顾单独调用（没合并成时）。
                if (wantDAi && digestEnabled && !digestDone
                        && blob != null
                        && !blob.isEmpty()) {
                    aiFastOverride.set(Boolean.FALSE);
                    String prompt = "下面是昨天的通知流水"
                            + "（应用｜标题｜正文）：\n"
                            + blob
                            + (memText.isEmpty() ? ""
                                    : "\n你的记忆本：\n"
                                            + memText + "\n")
                            + memExtraFacts
                            + "\n请以" + who
                            + "的身份输出 JSON："
                            + "{\"digest\":\"昨日回顾\","
                            + "\"highlights\":[\"重点\"]}"
                            + "。"
                            + withPersonaName(AiPrompts.get(
                                    this,
                                    AiPrompts.KEY_DIGEST,
                                    AiPrompts.DIGEST_DEFAULT))
                            + "只输出 JSON。";
                    String r = useAicy
                            ? aicyAsk("你是" + who
                                    + "，只输出 JSON。", prompt)
                            : aiChatOnce(apiBase, apiKey,
                                    apiModel, prompt);
                    if (r != null) {
                        try {
                            int l = r.indexOf('{');
                            int rr = r.lastIndexOf('}');
                            if (l >= 0 && rr > l) {
                                org.json.JSONObject o =
                                        new org.json.JSONObject(
                                                r.substring(l,
                                                        rr + 1));
                                String dg = o.optString(
                                        "digest", "");
                                if (!dg.isEmpty()) {
                                    out.putExtra("digestText",
                                            dg);
                                }
                                org.json.JSONArray hl =
                                        o.optJSONArray(
                                                "highlights");
                                if (hl != null
                                        && hl.length() > 0) {
                                    StringBuilder cb =
                                            new StringBuilder();
                                    for (int i = 0;
                                            i < hl.length()
                                                    && i < 3;
                                            i++) {
                                        if (i > 0) {
                                            cb.append(
                                                    "\u0001");
                                        }
                                        cb.append(hl
                                                .optString(i,
                                                        ""));
                                    }
                                    out.putExtra(
                                            "digestChips",
                                            cb.toString());
                                }
                                FileLog.i("Morning ai digest ok");
                            }
                        } catch (Throwable t) {
                            FileLog.i("Morning ai digest parse fail");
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
                        String wr = useAicy
                                ? aicyAsk("你是" + who
                                        + "，只输出 JSON。", wp)
                                : aiChatOnce(apiBase, apiKey,
                                        apiModel, wp);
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
                // 3) 早报正文（带上记忆，今要紧的顺带提）。
                if (wantMAi) {
                    aiFastOverride.set(Boolean.FALSE);
                    String prompt = "城市："
                            + in.getStringExtra("city")
                            + "；日期："
                            + in.getStringExtra("dateStr")
                            + "；天气："
                            + in.getStringExtra("cond")
                            + "；最低 "
                            + in.getStringExtra("tmin")
                            + "°C，最高 "
                            + in.getStringExtra("tmax")
                            + "°C；降雨概率 "
                            + in.getStringExtra("pp")
                            + "%；空气质量 AQI "
                            + in.getStringExtra("aqi")
                            + "。请以" + who
                            + "的身份"
                            + withPersonaName(AiPrompts.get(
                                    this,
                                    AiPrompts.KEY_MORNING,
                                    AiPrompts.MORNING_DEFAULT))
                            + (memText.isEmpty() ? ""
                                    : "你的记忆本：\n"
                                            + memText
                                            + "\n如果里面有今天要"
                                            + "紧的事，在正文里顺"
                                            + "带一句提醒。")
                            + memExtraFacts
                            + "只输出正文。";
                    String r = useAicy
                            ? aicyAsk("你是" + who
                                    + "，只输出正文。", prompt)
                            : aiChatOnce(apiBase, apiKey,
                                    apiModel, prompt);
                    if (r != null) {
                        // v737: 正文也过防呆拆包（剥围
                        // 栏/JSON 壳、保留多句）；拆不开
                        // 不覆盖，out 里仍是规则版正文。
                        String body =
                                cleanMorningBodyReply(r);
                        if (body != null) {
                            out.putExtra("body", body);
                            FileLog.i("Morning ai body ok");
                        } else {
                            FileLog.i("Morning digest"
                                    + " parse fallback");
                        }
                    }
                }
            }
        } catch (Throwable t) {
            FileLog.i("Morning prep fail " + t);
        } finally {
            aiFastOverride.remove();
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
            String key = AiKey.decrypt(
                    ai.getString("aiKey", ""));
            String base = ai.getString("aiBase",
                    "https://api.siliconflow.cn/v1");
            String model = ai.getString("aiModel",
                    "deepseek-chat");
            // v956: 自费腿的视觉模型口径（v795 既有
            // 口径：优先 aiManualModel、空回退
            // aiModel）——不新开第二个模型字段。
            String visionModel = ai.getString(
                    "aiManualModel", "");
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

    private String aicyAsk(String system, String user) {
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

    /** v863: 付费腿把手动请求归属带进工作线程——
     * aiChatOnce 若内部转借道，迟到回包同样认请求。 */
    private String aiChatOnceTimed(final String base,
            final String key, final String model,
            final String prompt, long awaitSec,
            final String reqId, final String chain) {
        manualPaidTimedOut.set(Boolean.FALSE);
        // v856: fast 覆盖是 ThreadLocal、不跨线
        // 程——在调用线程先摘下、带进工作线程
        // 重置，手动付费腿的 manualTextFast 才
        // 在摘要路线里也算数（借道腿同款口径；
        // v854 时工作线程读到的是空覆盖）。
        final Boolean fastOv = aiFastOverride.get();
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
                    if (fastOv != null) {
                        aiFastOverride.set(fastOv);
                    }
                    if (reqId != null && chain != null) {
                        aicyManualOwner.set(new String[]{
                                reqId, chain});
                    }
                    r = aiChatOnce(base, key, model,
                            prompt);
                } catch (Throwable ignored) {
                } finally {
                    aiFastOverride.remove();
                    aicyManualOwner.remove();
                }
                if (!detached.get()) {
                    slot[1] = r;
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
        android.content.SharedPreferences aiPrefs =
                getSharedPreferences("flymebobo_ai",
                        android.content.Context.MODE_PRIVATE);
        // v603: Key 落盘是 AiKey 密文（系统密钥库），
        // 读时解密；旧版明文原样兼容。
        final String apiKey = AiKey.decrypt(
                aiPrefs.getString("aiKey", ""));
        if (!aiUseAicy()
                && (apiKey == null || apiKey.isEmpty())) {
            FileLog.i("Light ai skip: no key");
            return;
        }
        final String apiBase = aiPrefs.getString("aiBase",
                "https://api.deepseek.com");
        final String apiModel = aiPrefs.getString("aiModel",
                "deepseek-chat");
        String fastPref = aiPrefs.getString("aiModelFast",
                "");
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
        // 方另附 tagsBlob（只含没被本地词表命中的
        // 条目，同为 4 段格式）；附了且为空 = 这轮
        // 全部本地命中，打标线程整条跳过。没附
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
                            + "输出格式：{\"tags\":[{\"i\":序号,\"tag\":\""
                            + tagEnum
                            + "\"}]}。"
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
                    String out = aiChatOnce(apiBase, apiKey,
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
                                String tag = t.optString("tag",
                                        "none");
                                // v1032: 旧 key 映射垫片
                                // ——存量自定义提示词（旧
                                // 表）可能还产 suspect/
                                // important/video/job/
                                // none，先映射到新 key；
                                // 映射后仍不在新表内的未
                                // 知 key 一律归普通（新体
                                // 系下每条都有归属，不再
                                // 静默丢标）。
                                tag = LearnedTags
                                        .mapLegacyTag(tag);
                                if (!isKnownAiTag(tag)) {
                                    tag = "normal";
                                }
                                if (idx >= 0
                                        && idx < tKeys.size()) {
                                    // v1031: 外卖纠偏——
                                    // 美团/饿了么 + 骑手/
                                    // 取餐/送餐特征被 AI
                                    // 打成 express 的，在
                                    // 回递与沉淀之前统一
                                    // 改判 takeout（外卖
                                    // 优先），不让旧误标
                                    // 进面板、更不进词表。
                                    tag = LearnedTags
                                            .correctTag(
                                                    tPkgs.get(idx),
                                                    tTitles.get(idx),
                                                    tTexts.get(idx),
                                                    tag);
                                    // v1034: 类型开关解析兜
                                    // 底——AI 没听枚举/边界
                                    // 段、仍回了被关类型，一
                                    // 律归普通（在回递与沉
                                    // 淀之前拦，关掉的类型
                                    // 既不上面板、也不进词
                                    // 表；learn 侧另有同口
                                    // 径拦截防其他入口）。
                                    if (tagsOff.contains(tag)) {
                                        tag = "normal";
                                    }
                                    tagsBlob.append(
                                                    tKeys.get(idx))
                                            .append("\u0001")
                                            .append(tag)
                                            .append("\n");
                                    hit++;
                                    // v1031: 打标自学沉
                                    // 淀——AI 刚确认的
                                    // （应用+特征词→标
                                    // 签）记进本地词表，
                                    // 同关联确认 ≥2 次
                                    // 转正，之后同类通
                                    // 知本地直接打标。
                                    LearnedTags.learn(
                                            tPkgs.get(idx),
                                            tTitles.get(idx),
                                            tTexts.get(idx),
                                            tag);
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
                    aiFastOverride.set(Boolean.valueOf(
                            aiFastFor("aiSummaryFast")));
                    // v660: 摘要提示词可自定义（AI 卡
                    // 里改），留空用默认朋友口吻；JSON
                    // 格式段由代码兜底拼接，用户改提示
                    // 词改不坏解析。
                    String instr = withPersonaName(
                            AiPrompts.get(
                                    NotificationService.this,
                                    AiPrompts.KEY_SUMMARY,
                                    SUMMARY_PROMPT_DEFAULT));
                    String prompt = instr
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
        if (!features.getBoolean("aiEnabled", false)) {
            sendManualResult("none", text, null, null,
                    reqId);
            return;
        }
        SharedPreferences aiPrefs =
                getSharedPreferences("flymebobo_ai", 0);
        final String key = AiKey.decrypt(
                aiPrefs.getString("aiKey", ""));
        // v806: 文字链借道优先（wei 09:10/09:11
        // 定「文字先走免费」）——入口不再按全局
        // 通道/Key 先拦：先走借道腿，借道没成才
        // 回摘要路线；没 Key 又借道没成，才按旧
        // 口径回 none（在识别线程内收口）。
        // v807 更正（wei 09:21 定版：所有通道正
        // 常跟随选择，不搞文字链例外）：借道腿
        // 只在全局通道=aicy 时启用；通道=byok
        // 直走摘要路线，对账 miss=channel-byok。
        final boolean hasKey = key != null
                && !key.isEmpty();
        final String base = aiPrefs.getString("aiBase",
                "https://api.deepseek.com");
        // v806: 回退腿 = 摘要路线，模型只读摘要
        // 模型 aiModel（aiChatOnce 常规口径）；
        // aiManualModel 自此只服务图片链，文字
        // 链不再读它。
        final String model = aiPrefs.getString(
                "aiModel", "deepseek-chat");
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
                            + fetchPickSearchRef(text)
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
                    // v807: 借道第一腿跟随全局
                    // 通道，只在通道=aicy 时启
                    // 用；通道=byok 整腿跳过、
                    // 直走下面的摘要路线。
                    boolean useBorrow =
                            NotificationService.this
                                    .aiUseAicy();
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
                            // v807: 通道=byok，借道
                            // 腿未启用，直走摘要路线。
                            aiMiss = "channel-byok";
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
                                    out = aiChatOnceTimed(
                                            base, key,
                                            model, prompt,
                                            paidSec, reqId,
                                            "manual");
                                }
                            } finally {
                                aiFastOverride.remove();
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
        if (!features.getBoolean("aiEnabled", false)) {
            sendOcrAiResult("none", text, "", null,
                    null, true, false, review, reqId,
                    reqChain);
            return;
        }
        SharedPreferences aiPrefs =
                getSharedPreferences("flymebobo_ai", 0);
        final String key = AiKey.decrypt(
                aiPrefs.getString("aiKey", ""));
        // v806: 文字链借道优先（wei 09:10/09:11
        // 定）——入口不再按全局通道/Key 先拦：
        // 先走借道腿，借道没成才回摘要路线；没
        // Key 又借道没成，才按旧 noKey 口径回
        // aiOff（在识别线程内收口）。验证码前置
        // 门在本方法入口、两腿之前，不变。
        final boolean hasKey = key != null
                && !key.isEmpty();
        final String base = aiPrefs.getString("aiBase",
                "https://api.deepseek.com");
        // v806: 回退腿 = 摘要路线，模型只读摘要
        // 模型 aiModel；aiManualModel 自此只服
        // 务图片链，文字链不再读它。
        final String model = aiPrefs.getString(
                "aiModel", "deepseek-chat");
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
                            + fetchPickSearchRef(text)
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
                    // v807: 借道第一腿跟随全局
                    // 通道，只在通道=aicy 时启
                    // 用；通道=byok 整腿跳过、
                    // 直走下面的摘要路线。
                    boolean useBorrow =
                            NotificationService.this
                                    .aiUseAicy();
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
                            // v807: 通道=byok，借道
                            // 腿未启用，直走摘要路线。
                            aiMiss = "channel-byok";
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
                                    out = aiChatOnceTimed(
                                            base, key,
                                            model, prompt,
                                            paidSec, reqId,
                                            reqChain);
                                }
                            } finally {
                                aiFastOverride.remove();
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
                false)) {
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
        final String key = AiKey.decrypt(
                aiPrefs.getString("aiKey", ""));
        // v928: 图片链双通道化——Key 判空挪进工
        // 作线程、排在借道腿之后：先借 Aicy 多模
        // 态识图（探针 v0.35 验通），借道失败且没
        // Key 才回 noKey。v805–v927 的「借道带不
        // 了图、没 Key 不降级」旧口径随之作废。
        final String base = aiPrefs.getString(
                "aiBase", "https://api.deepseek.com");
        final String manualModelPref =
                aiPrefs.getString("aiManualModel", "");
        final String model = manualModelPref != null
                && !manualModelPref.trim().isEmpty()
                ? manualModelPref.trim()
                : aiPrefs.getString("aiModel",
                        "deepseek-chat");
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
                    // v952: 识图通道跟随全局通道
                    // 选择（wei 定：同步一下，万一
                    // 有人不要免费）——与文字链同
                    // 口径 aiUseAicy() 读 aiChannel：
                    // 选 aicy 时保持 v928 双通道原
                    // 样（借道第一腿、失败回退
                    // Key、药丸标先免费后付费）；
                    // 选 byok（自带 Key）时跳过借
                    // 道腿、直落下面付费视觉链，
                    // 药丸来源标一开始就发 paid。
                    final boolean imgByok =
                            !aiUseAicy();
                    if (!imgByok) {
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
                    } else {
                        FileLog.i("Pick image"
                                + " channel=byok"
                                + " -> direct paid"
                                + " vision");
                    }
                    if (out != null
                            && !out.trim().isEmpty()) {
                        aiProvTl.set("free");
                        FileLog.i("Pick image borrow"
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
            + "重要性的开场,有事直接说事,40字以内。";

    private String aiChatOnce(String apiBase, String apiKey,
            String model, String userText) {
        // v914: provenance 先清零，本次实际生成者由
        // 下面两条成功出口各自落账（aiProvTl）。
        aiProvTl.remove();
        // v626: 系统 AI 通道优先借道 Aicy；借道失败且填过
        // Key 时静默回退自带 Key（预览定版行为）。
        // v726: wei 拍板恢复——v724 测试期曾摘掉回退（验
        // 档位纯粹性），现按原样加回：没填 Key 才干净失败。
        if (aiUseAicy()) {
            String aicyOut = aicyAsk(
                    "你是通知整理助手，只输出 JSON。", userText);
            if (aicyOut != null) {
                aiProvTl.set("free");
                return aicyOut;
            }
            if (apiKey == null || apiKey.isEmpty()) {
                return null;
            }
            FileLog.i("Light ai aicy fallback to byok");
        }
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

    private void handleAiInfoCheck(Intent intent) {
        final String stringExtra = intent.getStringExtra("infoBlob");
        if (stringExtra == null || stringExtra.isEmpty()) {
            return;
        }
        SharedPreferences sharedPreferences = getSharedPreferences("flymebobo_ai", 0);
        final String decrypt = AiKey.decrypt(sharedPreferences.getString("aiKey", ""));
        if (!aiUseAicy()
                && (decrypt == null || decrypt.isEmpty())) {
            FileLog.i("Light info ai skip: no key");
            return;
        }
        final String string = sharedPreferences.getString("aiBase", "https://api.deepseek.com");
        final String string2 = sharedPreferences.getString("aiModel", "deepseek-chat");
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
                            sb.append(" 标题：").append(split2[2]).append(" 正文：").append(split2[3]).append("\n");
                        }
                    }
                    if (arrayList.isEmpty()) {
                        return;
                    }
                    sb.append("每条输出 {\"i\":序号,\"kind\":\"train/flight/courier/bill/movie/show/bus/ticket/meeting/none\",\"title\":\"...\",\"sub\":\"...\",\"event\":\"yyyy-MM-dd HH:mm 或空字符串\",\"copy\":\"快递单号或空字符串\"}。" + AiPrompts.get(NotificationService.this, AiPrompts.KEY_INFO, AiPrompts.INFO_DEFAULT));
                    JSONObject jSONObject = new JSONObject();
                    jSONObject.put("model", string2);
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
                    if (aiUseAicy()) {
                        string3 = aicyAsk("你是通知信息提取器，只输出 JSON 数组。", sb.toString());
                        if (string3 == null && (decrypt == null || decrypt.isEmpty())) {
                            FileLog.i("Light info ai aicy fail, no key fallback");
                            return;
                        }
                    }
                    if (string3 == null) {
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
                        return;
                    }
                    string3 = new JSONObject(sb2.toString()).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content");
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
            if (isCallNotification(statusBarNotification, notification)) return;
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
            sendBroadcast(intent2);
        } catch (Throwable th4) {
        }
        this.musicListening = false;
        teardownMusicSession();
        this.musicToken = null;
        this.musicKey = null;
    }
}
