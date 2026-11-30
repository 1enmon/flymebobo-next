package com.chenan.flymebobo;

import android.animation.Animator;
import android.animation.AnimatorSet;
import android.animation.Keyframe;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.app.Activity;
import android.app.NotificationManager;
import android.app.AlertDialog;
import android.database.Cursor;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.IntentFilter;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * flymebobo 2.0 — MainActivity (redesigned 2026-11-21, by Muse's own design).
 *
 * A clean settings page, not a copy of the notification overlay:
 * full screen, white background, scrollable. Top shows the module
 * status (LSPosed + notification access) and a green "轻气泡"
 * header capsule. Below are the five feature bubbles — wide enough
 * that titles and subtitles never truncate — each with its own
 * colour, icon, and an on/off switch. Tapping a bubble expands it
 * in place (smooth height animation) to reveal the full description.
 * The Liu Jian Mao Cao "轻气泡" image sits at the bottom as a
 * brand footer, with the log path and GitHub link under it.
 *
 * Switches are stored in SharedPreferences ("flymebobo_features").
 */
public class MainActivity extends Activity {

    private static final String PREFS = "flymebobo_features";

    private static class Feature {
        final String key;
        final String title;
        final String subtitle;
        final String body;
        final int color;
        final String icon;
        // v336: def = 默认开/关；parent = 嵌进哪个顶层卡片（null = 自己就是顶层卡片）。
        final boolean def;
        final String parent;
        // v346: noSwitch = 只展示、不设开关（一直开着，点一下展开介绍）。
        final boolean noSwitch;

        Feature(String key, String title, String subtitle, String body, int color, String icon) {
            this(key, title, subtitle, body, color, icon, true, null);
        }

        Feature(String key, String title, String subtitle, String body, int color, String icon,
                boolean def, String parent) {
            this(key, title, subtitle, body, color, icon, def, parent, false);
        }

        Feature(String key, String title, String subtitle, String body, int color, String icon,
                boolean def, String parent, boolean noSwitch) {
            this.key = key;
            this.title = title;
            this.subtitle = subtitle;
            this.body = body;
            this.color = color;
            this.icon = icon;
            this.def = def;
            this.parent = parent;
            this.noSwitch = noSwitch;
        }
    }

    private static final Feature[] FEATURES = new Feature[]{
            // v832: 板块重排（方案一）——总开关升为「常用」
            // 板块的平铺行（buildCommonCard 用 buildSubSwitch
            // 直建），不再占顶层卡；parent 记 "common" 只为
            // 不占顶层行、也不被任何顶层卡按 parent 自动收
            // 编（同 v530 sceneMode 记 "quiet" 的口径）。
            // 行标题按预览定版改「轻气泡」。
            new Feature("notif", "轻气泡", "关掉后通知恢复系统原生样子",
                    "开着：普通通知静默收进轻气泡面板，呼吸灯提示，点开面板看全文。\n关掉：通知按系统原样显示。",
                    Color.rgb(59, 130, 246), "泡", true, "common"),
            // v654: 保留原通知——通用开关（wei 定：两边
            // 通用、移到外面），挂在「通知气泡」卡里
            // 默认关。开着时气泡照常弹、
            // 收纳照常进面板，但原通知不再被撤，通知栏
            // 里也留一份，两边都能点开；轻气泡下音乐/
            // 下载的原通知也照留（音乐/下载本来
            // 就不藏）。实现：NS 末尾撤原通知时跳过 +
            // NotifCollectionHook 轻气泡吞音乐/下载时跳过。
            new Feature("keepOriginal", "保留原通知",
                    "收纳的同时，原通知也留在通知栏",
                    "默认关：通知被气泡/收纳接管后，原通知从通知栏撤掉，只剩我们这边。\n开着：两边都有——气泡照常弹、面板照常收，原通知也在通知栏留一份，两边都能点开。\n轻气泡下音乐、下载的原通知也照此留（音乐、下载的原通知本来就不藏）。",
                    Color.rgb(59, 130, 246), "留", false, "notif"),
            // v546: 长按菜单——长按普通胶囊约 0.4 秒出菜单，
            // 核心是快捷回复（通知自带 RemoteInput 才有）；
            // 菜单项按通知实际能力出现，绝不放死按钮。默认开。
            // v549 注：v546 当时只加了字段/联动/搜索索引，漏了
            // 这三条 Feature 条目，设置里根本没这两行（dex 里
            // 只有搜索字符串）——v549 一并补上，行才真的出来。
            new Feature("longPressMenu", "长按菜单", "长按通知出菜单，能直接回复",
                    "开着（默认）：长按面板里的通知约 0.4 秒弹出菜单。\n通知自带回复动作的（短信、Telegram 等）能直接在菜单里回复；微信/QQ 不支持的，第一项换成「打开应用回复」，不放死按钮。\n固定有：稍后提醒（10 分钟后重新提醒）、放入时光机（时光机开着才有）、这个应用不再弹。\n关掉后长按无反应。",
                    Color.rgb(59, 130, 246), "按", true, "notif"),
            new Feature("dl", "下载与安装", "下载进度实时显示",
                    "下载进度在收纳面板的下载卡里实时显示：已下/总量、速度和剩余时间。\n下载完成显示“下载完成”。",
                    Color.rgb(245, 158, 11), "下"),
            // v527: 验证取件码卡改名「验证码与隐私」（wei 定）：
            // 码本身（自动复制/取件钉住）+ 敏感打码同卡分区。
            new Feature("code", "验证码与隐私", "验证码、取件码和隐私打码",
                    "识别出验证码自动复制到剪贴板，取件码收进面板并置顶。\n只显示大字码、不带标题；智能柜的柜号一起显示，中英文都认。",
                    Color.rgb(34, 197, 94), "码"),
            // v540: 自动复制验证码开关（wei 要求）——v244 起
            // 验证码一直是无条件自动复制，这次给个开关。默认
            // 开（= 现状）；关掉后验证码只显示、不写剪贴板。
            // 排在「敏感打码」分区标题之前（码本身那一区）。
            // 「验证码与隐私」总开关（code）关时此行置灰
            // （refreshCodeLinkage）。
            new Feature("autoCopyCode", "自动复制验证码", "验证码一到就复制到剪贴板",
                    "开着（默认）：识别出验证码的同时把码复制到剪贴板，切过去直接粘贴。\n关掉：验证码只显示、不复制，剪贴板保持原样。\n取件码本来就不自动复制，不受这个开关管。",
                    Color.rgb(34, 197, 94), "复", true, "code"),
            // v524: 敏感打码——嵌进“验证取件码”卡片里。总开关 +
            // 锁屏、录屏/投屏两个分开关（用户 2026-11-26 “1得加
            // 开关”）。开着时锁屏/录屏/投屏状态下验证码、取件码
            // 只显示应用名 +「验证码 ••••••」，不露码；状态解除
            // 自动恢复全文。自动复制不受影响（剪贴板还是真码）。
            new Feature("mask", "敏感打码", "敏感场景下藏起内容",
                    "打码时验证码、取件码只显示应用名和「验证码 ••••••」，\n状态解除自动恢复全文。\n自动复制不受影响，剪贴板里还是真码。",
                    Color.rgb(244, 63, 94), "隐", true, "code"),
            new Feature("maskLock", "锁屏时", "手机锁屏时打码",
                    "锁屏时验证码/取件码打码，\n解锁后自动恢复全文。\n关掉后锁屏也显示真码。",
                    Color.rgb(244, 63, 94), "锁", true, "code"),
            new Feature("maskRecord", "录屏、投屏时", "录屏或投屏时打码",
                    "录屏或投屏时验证码/取件码打码，\n停录/停投后自动恢复全文。\n关掉后录屏投屏也显示真码。",
                    Color.rgb(244, 63, 94), "录", true, "code"),
            // v526: 普通应用也打码——同样嵌进“验证取件码”卡片，
            // 排在三个打码开关之后。默认关（用户 2026-11-26
            // 定）：开着时敏感场景下普通应用通知也隐藏内容，
            // 只显示应用名 +「内容已隐藏」；验证码/取件码不受
            // 它管，音乐/下载/实况/导航/来电也不受影响。
            new Feature("maskApps", "普通应用也打码", "普通通知也只显示应用名和「内容已隐藏」",
                    "开着时，锁屏/录屏/投屏状态下普通应用的通知也隐藏内容，只显示应用名 +「内容已隐藏」。\n默认开（v845 按 wei 导出配置）；关着只打码验证码/取件码。\n音乐、下载、实况、导航、来电不受影响。",
                    Color.rgb(244, 63, 94), "普", true, "code"),
            // v530: 场景模式总开关（wei 定）——场景识别一直常开，
            // 这次给它一个总开关，默认开不改变现有行为。排在
            // 安静规则卡里、应用名单上方（buildQuietRulesCard
            // 手工挂），parent 记 "quiet" 只为不占顶层行、也不被
            // 任何顶层卡按 parent 自动收编。备份走功能开关的
            // f. 前缀（f.sceneMode），SettingsStore 通用落盘。
            new Feature("sceneMode", "场景模式", "游戏、视频全屏时，通知先排队",
                    "开着（默认）：进游戏、看视频全屏时，普通通知先排队，\n退出场景再统一收进面板；名单里设了「突破」的应用立即收纳。\n关掉：全屏里通知也照常收纳，场景例外同时失效。",
                    Color.rgb(99, 102, 241), "景", true, "quiet"),
            // v555: 安静规则两件套（wei 定：整合进安静规则卡、
            // 应用名单下方，不另开卡片）——连发突破 / @我突破。
            // parent 同 sceneMode 记 "quiet"，手工
            // 挂进 buildQuietRulesCard；颜色同卡的 QUIET_INDIGO。
            new Feature("burstBreak", "连发突破", "同一人连发 3 条，第 3 条突破排队",
                    "开着（默认）：同一个人（同一会话）5 分钟内连发消息，\n到第 3 条时如果正赶上场景/静默排队，就立即收纳并闪一下，\n前面排队的也一并收进面板。连发多半是真有急事。\n关掉：连发也照常排队。",
                    Color.rgb(99, 102, 241), "连", true, "quiet"),
            new Feature("mentionBreak", "@我突破", "群聊里被 @ 时突破排队",
                    "开着（默认）：群聊消息里带「@我」「有人@我」这类字样，\n赶上场景/静默排队时立即收纳并闪一下；普通群消息照旧排队。\n关掉：被 @ 也照常排队。",
                    Color.rgb(99, 102, 241), "@", true, "quiet"),
            // v527: miniwindow 是「点卡片打开 App」的单选
            // （小窗/全屏），轻气泡卡里用示意图卡呈现，
            // parent "openway" 只为不占顶层行，标志位不变。
            new Feature("miniwindow", "点卡片打开 App", "点展开的卡片时，用哪种方式打开",
                    "点展开的卡片打开对应 App：小窗不离开当前界面，全屏直接跳过去。",
                    Color.rgb(14, 165, 233), "窗", true, "openway"),
            // v532: 视频App开关——轻气泡卡的音乐卡片一节里。视频
            // App 的播放器通知带着和音乐一样的信号（媒体会话），
            // 一直也会被收成音乐胶囊；这个开关管收不收。默认开
            // （与现状一致）。关掉后视频 App 播放按普通通知走，
            // 正经音乐 App 不受影响。
            new Feature("musicVideo", "视频App", "B站等视频App播放时，也进音乐卡片",
                    "开着：B站、抖音、腾讯视频这些\n视频 App 播放时，播放器通知也收进音乐卡片。\n关掉后（默认，v845 按 wei 导出配置）：视频 App 的播放不再进音乐卡片，\n按普通通知走；正经音乐 App 不受影响。",
                    Color.rgb(219, 39, 119), "视", false, "music"),
            // v478: 反方向的钟——轻气泡卡的音乐卡片一节里。音乐跑马灯：
            // 开着时放音乐，屏幕边缘一圈 LED 灯珠亮起来，像 00 年代
            // 金立/中天/天语老按键机机身上的跑马灯：灯珠密密嵌满一圈，
            // 追逐、齐闪、交替、随机闪几个花样轮着来；音乐停了就灭。
            // 默认关（用户 2026-11-23 “默认关闭”）。副标题（介绍）
            // 用户 2026-11-23 “把这个介绍去了”——只留名字，不写介绍。
            new Feature("musicLed", "反方向的钟", null,
                    "开着时放音乐，屏幕边缘一圈 LED 灯珠亮起来，\n像 00 年代老按键机机身上的跑马灯：\n灯珠密密嵌满一圈，追逐、齐闪、交替、\n随机闪几个花样轮着来。\n音乐停了灯就灭。默认关。",
                    Color.rgb(219, 39, 119), "钟", false, "music"),
            // v633: 网络歌词兜底的开关已按 wei 定隐藏
            // （功能恒开：NS 侧现读 prefs、缺省 true；
            // onCreate 里会清掉历史上关过的值）。
    };

    // v336: 顶层卡片（parent == null 的开关）。嵌套开关不单独占行，
    // 渲染和功能引导都只走这个列表；开关记忆和 isOn 仍走全部 FEATURES。
    private static final Feature[] TOP_FEATURES;
    static {
        java.util.ArrayList<Feature> tops = new java.util.ArrayList<>();
        for (Feature f : FEATURES) {
            if (f.parent == null) tops.add(f);
        }
        TOP_FEATURES = tops.toArray(new Feature[0]);
    }

    private SharedPreferences prefs;
    // v478: 反方向的钟——点满 N 次才开启（用户 2026-11-23 定）。
    // 点一下记一次数，计数器就显示在开关旁边（x/N）；点满 N 次
    // 开关自动打开，之后正常拨动。点数存 prefs（musicLed_taps），
    // 关掉 App 也不丢。N 本来是 100，用户 2026-11-23 “这个版本
    // 先设置10次”——先改成 10 方便测；用户 2026-11-23 09:43
    // “反方向的钟开关加到100次”——改回 100。
    private static final int MUSIC_LED_TAPS_TO_UNLOCK = 100;
    private TextView musicLedCounter;
    // v480: 反方向的钟——开关打开之后，标题变成用户那句话
    // “如果听一万次《反方向的钟》能否回到过去”（用户 2026-11-23
    // “反方向的钟开启之后，标题变成…”）。开关关着还是“反方向的钟”。
    private TextView musicLedTitle;
    private LinearLayout list;
    private ScrollView scrollView;

    // v527 设置页重构：搜索定位用的登记表。
    // cardBodies/cardExpanded：功能卡的展开区（搜索跳转要能程序展开）。
    private final Map<String, View[]> cardBodies = new HashMap<>();
    private final Map<String, boolean[]> cardExpanded = new HashMap<>();
    // subRowViews：卡内子开关行（按 feature key）。
    private final Map<String, View> subRowViews = new HashMap<>();
    // searchTargets：非子开关的可定位视图（滑条行、页脚链接等，按 id）。
    private final Map<String, View> searchTargets = new HashMap<>();
    // topCardViews：顶层功能卡视图（与 TOP_FEATURES 同序，功能引导用）。
    private final List<View> topCardViews = new ArrayList<>();
    // v832: 「常用」板块里的总开关行（搜索定位用）。
    private View notifRowView;
    // v833: 预览定稿版式——外观卡头右侧的摘要标
    // （当前颜色 · 面板行数，随颜色/外观滑杆刷新）。
    private TextView lightHeadSummary;
    // v833: AI 卡头右侧的通道标（随通道切换刷新）。
    private TextView aiHeadChannel;
    // v833: 静默规则卡里「应用规则」行的名单展开区与
    // 展开状态、旋转箭头、「已设 N 个」计数标。
    // v835 定稿：「场景模式」只是一颗开关行（排在应用
    // 规则之下，无展开）；场景相关内容全收进应用规则
    // 的展开区（顶部全部应用·场景里默认段 + 名单）。
    private LinearLayout quietAppsBlock;
    private final boolean[] quietAppsOpen = new boolean[]{false};
    private TextView quietRulesChev;
    private TextView quietRulesNavCount;
    // v833: 提醒卡「早报时间与城市」导航行的右侧值
    // 与行内展开的编辑区。
    private TextView morningNavValue;
    private LinearLayout morningEditor;
    private TextView morningNavChev;
    private boolean morningEditorOpen;
    private EditText searchBox;
    private LinearLayout searchResults;

    // v528: 安静规则展开卡（整块收回主页，替代 QuietRulesActivity）。
    private View quietBody;
    private TextView quietChev;
    private View quietSilenceAnchor;
    private View quietAppsAnchor;
    // v836: 临时静默改菜单栏——栏右状态值（未开启 /
    // 剩 X 分钟）+ 中心旋转箭头，点开在卡内展开按
    // 钮行（关闭 + 时长四档）与勿扰联动行；原大状
    // 态字、30sp 倒计时、状态副文案、整宽动作按
    // 钮、时长药丸/滑杆全撤。
    private TextView quietSilenceStateVal;
    private TextView quietSilenceChev;
    private LinearLayout quietSilenceBlock;
    private LinearLayout quietSilenceBtnBox;
    private String quietSilenceBtnKey = "";
    private final boolean[] quietSilenceOpen = new boolean[]{false};

    private LinearLayout quietDndHint;
    private QuietSwitchRow quietLinkRow;
    private int quietSelectedMinutes = TempSilence.DEFAULT_MINUTES;
    private final Handler quietTicker = new Handler(Looper.getMainLooper());

    /** v533: set by the quiet card's cancel tap just before
     * TempSilence.end() runs. The end flush happens in
     * SystemUI, which broadcasts the real flushed count back
     * (ACTION_TEMP_SILENCE_FLUSHED); the receiver below
     * consumes the flag and plays the in-app exit animation
     * with that count. A 1.5 s fallback plays with 0 if the
     * receipt never arrives (SystemUI not running — in which
     * case nothing could have been queued anyway). */
    private boolean silenceExitAnimPending;
    private long silenceExitAnimPendingAt;
    private final Runnable silenceExitAnimFallback =
            new Runnable() {
                @Override
                public void run() {
                    if (!silenceExitAnimPending) {
                        return;
                    }
                    silenceExitAnimPending = false;
                    showSilenceExitAnim(0);
                }
            };
    private final BroadcastReceiver silenceFlushedReceiver =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    if (!silenceExitAnimPending) {
                        return;
                    }
                    if (System.currentTimeMillis()
                            - silenceExitAnimPendingAt > 3000) {
                        silenceExitAnimPending = false;
                        return;
                    }
                    silenceExitAnimPending = false;
                    quietTicker.removeCallbacks(
                            silenceExitAnimFallback);
                    int n = intent.getIntExtra(
                            TempSilence.EXTRA_FLUSHED, 0);
                    showSilenceExitAnim(n);
                }
            };
    private boolean quietTicking;
    private final Runnable quietTick = new Runnable() {
        @Override
        public void run() {
            refreshQuietSilence();
            if (quietTicking) {
                quietTicker.postDelayed(this, 1000);
            }
        }
    };
    private final Map<String, Integer> quietRules = new HashMap<>();
    private final Map<String, Integer> quietScene = new HashMap<>();
    private final List<QuietAppEntry> quietAllApps = new ArrayList<>();
    private final Map<String, View> quietRowViews = new HashMap<>();
    private final Set<String> quietPinned = new HashSet<>();
    private final Set<String> quietShownExtra = new HashSet<>();
    // v530: 场景模式行（搜索定位锚点）+ 名单「场景里」一列的
    // 分段引用（总开关关时整列置灰联动用）。
    private View quietSceneModeAnchor;
    private final Map<String, View> quietSceneSegRows = new HashMap<>();
    private final Map<String, SegControl> quietSceneSegs = new HashMap<>();
    /** v559: 每行的「平时」分段登记——「全部应用」默认
     * 翻面时，所有行的中间档文字/选中态要跟着刷新。 */
    private final Map<String, SegControl> quietRuleSegs = new HashMap<>();
    private SegControl lastQuietSeg;
    /** v836: 「全部应用」平时档的两处控件——卡首大药丸
     * 与名单展开区首段的「平时」分段，写的是同一个
     * KEY_DEFAULT 设定，refreshQuietRuleSegs 里互刷。 */
    private TierPills quietDefaultPills;
    private SegControl quietDefaultRuleSeg;
    private EditText quietAppSearch;
    private LinearLayout quietListBox;
    private TextView quietCountText;
    private boolean quietAppsLoaded;
    private boolean quietAppsLoading;
    // v528: 敏感打码联动（总开关 mask 依附关系）用的子行/子开关引用。
    private final Map<String, View> maskChildRows = new HashMap<>();
    private final Map<String, View> maskChildSwitches = new HashMap<>();
    // v540: 「自动复制验证码」行与开关——「验证码与隐私」
    // 总开关（code）关时置灰联动（refreshCodeLinkage）。
    private View autoCopyCodeRow;
    private View autoCopyCodeSwitch;
    // v546: 「通知气泡」子行引用（长按菜单）——
    // 随通知气泡总开关联动置灰（refreshNotifSubLinkage）。
    private View longPressMenuRow;
    private View longPressMenuSwitch;
    private View lightCardView;
    // v595: 轻气泡卡改点击展开（wei 定：和安静规则一样）；
    // body/箭头留引用给搜索跳转展开（expandCard "light"）。
    private View lightBody;
    private TextView lightChev;
    // v838: 「面板卡片」卡（信息卡片/今日卡/音乐卡片
    // 自呼吸灯卡分出、单独一栏）——卡/body/箭头引用
    // 给搜索跳转展开（expandCard "panel"）。
    private View panelCardView;
    private View panelBody;
    private TextView panelChev;
    // v603: AI 助手独立成卡（wei 定）——卡/body/箭头
    // 引用给搜索跳转展开（expandCard "ai"）。
    private View aiCardView;
    private View aiBody;
    private TextView aiChev;
    // v612: AI 风险告知书「同意」后回拨开关的一次性
    // 放行标记（防弹窗拦截把自己绕成死循环）。
    private boolean aiRiskAgreed;
    // v701: 摘要显示三档 chips（id → chip）。
    private final java.util.Map<String, TextView> aiShowChips =
            new java.util.HashMap<>();
    // v725: v724 的「模型档位」节已整套删除（wei 拍
    // 板：借道三档同落点，档位是摆设）。摘要/打标快
    // 速开关两行与档位无关，原样保留（v721 口径）。
    private final java.util.Map<String, TextView> lightPosChips =
            new java.util.HashMap<>();
    // v595: 呼吸灯颜色色点（id → chip），同 lightPosChips。
    // v819: 颜色行尾的「自定义」色点（底色跟当前生效色）。
    private TextView lightCustomChip;
    private final java.util.Map<String, TextView> lightColorChips =
            new java.util.HashMap<>();
    // v567: 面板外观五项的当前值 [宽dp,可见行数,圆角dp,
    // 不透明%,比例%]，buildLightCard 从 prefs 载入，滑条
    // 改这里、松手打包落盘（saveLightPanelStyle）。
    // v845: 初值同步新默认（不透明 79、比例 80，wei
    // 导出配置）。
    private final int[] lightStyleVals = {292, 5, 18, 79, 80};
    // 打开方式示意图卡两张（[0]=小窗 [1]=全局）。
    private LinearLayout[] lightOpenTiles;
    // v578: 轻气泡「音乐卡片」一节里的两个子设置
    // 行（musicVideo/musicLed），供搜索定位与总
    // 开关联动置灰。
    private final java.util.HashMap<String, View>
            lightMusicSubViews = new java.util.HashMap<>();
    // v600: 轻气泡「AI 助手」子设置行（收纳摘要/语义
    // 打标），供总开关联动置灰。
    private final java.util.HashMap<String, View>
            lightAiSubViews = new java.util.HashMap<>();
    // v601: 轻气泡「信息卡片」子设置行（自动提醒），
    // 供总开关联动置灰；提前量 chips 单独存引用重绘。
    private final java.util.HashMap<String, View>
            lightInfoSubViews = new java.util.HashMap<>();
    private final java.util.HashMap<Integer, TextView>
            infoLeadChips = new java.util.HashMap<>();
    /** v715: 开机自愈每个 App 进程只跑一次（onCreate 可重入，
     * 不能每次建页面都重写镜像+重广播）。 */
    private static boolean sBootHealDone;
    // v555: 安静规则两件套（连发突破 / @我突破）的行与
    // 开关——随通知气泡总开关联动置灰
    // （refreshQuietGateLinkage，同 refreshNotifSubLinkage
    // 的路子）。
    private View burstBreakRow;
    private View burstBreakSwitch;
    private View mentionBreakRow;
    private View mentionBreakSwitch;
    private View quietBurstAnchor;
    private View quietMentionAnchor;
    // v805: AI 卡手动识别四行引用——搜索定位 +
    // 快速行随入口开关置灰联动
    // （refreshManualLinkage）。
    private View manualTextRow;
    private View manualTextFastRow;
    private View manualImageRow;
    private View manualImageFastRow;
    // v543: 「时光机保留时长」行与右侧值——随通知气泡
    // 总开关联动置灰（refreshRecallLinkage）。
    private View recallTtlRow;
    private TextView recallTtlValue;
    // v544: 时长行尾的统一「›」箭头、卡内展开选择区（药丸
    // chips + 自定义输入行）与展开状态。
    private TextView recallTtlChev;
    private LinearLayout recallTtlPanel;
    private LinearLayout recallTtlCustomRow;
    private EditText recallTtlCustomInput;
    private TextView recallTtlCustomChip;
    private final Map<Integer, TextView> recallTtlChips =
            new HashMap<>();
    private boolean recallTtlExpanded;
    // v843: 配置导入导出（数据与关于）。
    private static final int REQ_EXPORT_CONFIG = 8431;
    private static final int REQ_IMPORT_CONFIG = 8432;
    private String pendingExportJson;
    // v628: 摘要形象（默认无，用户自设）。
    private static final int REQ_PICK_PERSONA = 5352;
    private static final String PERSONA_INTERNAL =
            "persona_avatar.png";
    private android.widget.ImageView personaPreview;
    private EditText personaNameIn;

    private static final class SearchEntry {
        final String title;
        final String path;
        final String keywords;
        final View target;        // 主页内目标（与 activity 二选一）
        final String expandKey;   // 跳转前要展开的卡（feature key / "quiet" / "light" / "ai" / null）
        final Class<?> activity;  // 子页面目标
        final String highlight;   // 子页面 highlight 参数

        SearchEntry(String title, String path, String keywords,
                View target, String expandKey) {
            this.title = title;
            this.path = path;
            this.keywords = keywords;
            this.target = target;
            this.expandKey = expandKey;
            this.activity = null;
            this.highlight = null;
        }

        SearchEntry(String title, String path, String keywords,
                Class<?> activity, String highlight) {
            this.title = title;
            this.path = path;
            this.keywords = keywords;
            this.target = null;
            this.expandKey = null;
            this.activity = activity;
            this.highlight = highlight;
        }
    }

    private final List<SearchEntry> searchIndex = new ArrayList<>();

    @Override
    protected void onDestroy() {
        try {
            unregisterReceiver(silenceFlushedReceiver);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // v533: the flushed-count receipt comes from SystemUI
        // (another process), so the receiver must be exported
        // — same reflective 3-arg registerReceiver (flag 2)
        // as the listener service's call-control receiver.
        try {
            java.lang.reflect.Method m = Context.class.getMethod(
                    "registerReceiver", BroadcastReceiver.class,
                    IntentFilter.class, int.class);
            m.invoke(this, silenceFlushedReceiver,
                    new IntentFilter(NotificationService
                            .ACTION_TEMP_SILENCE_FLUSHED), 2);
        } catch (Throwable t) {
            try {
                registerReceiver(silenceFlushedReceiver,
                        new IntentFilter(NotificationService
                                .ACTION_TEMP_SILENCE_FLUSHED));
            } catch (Throwable ignored) {
            }
        }
        // v798: 通知权限（Android 13+ 运行时）——本
        // App 的自发通知（识屏落卡告知/票类提醒/早
        // 报/更新提示）全靠它；targetSdk 34 而此前
        // 从未申请过，没授权时系统静默丢弃通知、
        // notify() 也不报错（识屏落卡通知发不出来
        // 的主嫌疑）。只在未授权时申请，已授权不扰。
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(
                            android.Manifest.permission
                                    .POST_NOTIFICATIONS)
                            != android.content.pm
                                    .PackageManager
                                            .PERMISSION_GRANTED) {
                requestPermissions(
                        new String[]{android.Manifest
                                .permission
                                .POST_NOTIFICATIONS},
                        7981);
            }
        } catch (Throwable ignored) {
        }
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        // v527: 状态栏沉浸（wei 追加）——状态栏透明、内容延伸到
        // 状态栏下方、图标深色（页面浅底）；顶部内边距在 root 上
        // 补状态栏高度，不遮内容。只改 App 自己的页面。
        applyEdgeToEdge();
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        // v633: 网络歌词兜底恒开——清掉旧开关存过的值。
        if (prefs.contains("lyricNet")) {
            prefs.edit().remove("lyricNet").apply();
        }
        // v464: 先从本地备份文件把设置恢复进 prefs（卸载重装后
        // prefs 被清了，文件还在）——必须在下面“缺省开关写默认
        // 值”之前，不然恢复的值会被默认值盖掉。
        // v471: 恢复了值就给 SystemUI 推一次全量重载（用户
        // 2026-11-23 “改成打开自动加载一次”）：文件写了但重启
        // 后不生效，就是因为 SystemUI 在 App 打开之前已经按旧
        // prefs 载完了；打开 App 时推一次，SystemUI 重新读一遍，
        // 开关和功能就对上了。没恢复到值不发（省一次重排）。
        boolean restored = SettingsStore.restoreToPrefs(this);
        if (restored) {
            try {
                android.content.Intent reload =
                        new android.content.Intent(
                                NotificationService.ACTION_RELOAD_SETTINGS);
                sendBroadcast(reload);
            } catch (Throwable ignored) {
            }
        }
        // v345: QQ 免费听开关已去掉，永远打开，不再写它的默认值/同步状态。
        // v335 开关记忆：只给还没有保存过的开关写各自的默认值，
        // 已保存的开关一律不动——更新 App 不会改动当前开关状态。
        java.util.ArrayList<Feature> missing = new java.util.ArrayList<>();
        for (int i = 0; i < FEATURES.length; i++) {
            if (!prefs.contains(FEATURES[i].key)) {
                missing.add(FEATURES[i]);
            }
        }
        if (!missing.isEmpty()) {
            SharedPreferences.Editor e = prefs.edit();
            for (Feature f : missing) {
                e.putBoolean(f.key, f.def);
            }
            e.commit();
            // 只把新补默认值的开关同步给 SystemUI。
            for (Feature f : missing) {
                Intent t = new Intent(
                        "com.chenan.flymebobo.FEATURE_TOGGLE");
                t.putExtra("key", f.key);
                t.putExtra("enabled", f.def);
                sendBroadcast(t);
            }
        }
        // v715: 开机自愈（每个 App 进程只跑一次）：用户反馈
        // “重启后设置与开关显示对不上”——
        // SystemUI 开机时可能先于镜像文件就绪就载完了设置。
        // restore 没改动时上面也不会发重载广播，所以这里无条件
        // 用当前 prefs 真值重写镜像 + 重广播一次设置，
        // 让 SystemUI 收敛到开关状态。
        if (!sBootHealDone) {
            sBootHealDone = true;
            SettingsStore.bootHeal(this);
        }

        ScrollView scroll = new ScrollView(this);
        scrollView = scroll;
        // 主页底色用浅蓝灰。
        scroll.setBackgroundColor(Color.rgb(237, 242, 248));
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(237, 242, 248));
        // v527: 顶部多留状态栏高度（沉浸后内容从状态栏下方开始）。
        root.setPadding(dp(16), dp(16) + statusBarHeight(),
                dp(16), dp(24));
        scroll.addView(root);

        // ---- Status row ----
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(statusRow);
        statusRow.addView(statusPill("LSPosed", isModuleActive()));
        TextView gap1 = new TextView(this);
        gap1.setWidth(dp(8));
        statusRow.addView(gap1);
        statusRow.addView(statusPill("通知权限", isNotifEnabled()));
        // v354: 右上角“重启系统界面”按钮（用户 2026-11-22）。
        // 占位把按钮推到最右；点一下弹确认，确认后 root 杀掉
        // SystemUI 进程，系统会自动把它拉起来（等于重启系统界面，
        // 不用整机重启就能让模块新版生效）。
        View spacer = new View(this);
        LinearLayout.LayoutParams splp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        spacer.setLayoutParams(splp);
        statusRow.addView(spacer);
        TextView restartBtn = new TextView(this);
        restartBtn.setText("↻ 重启系统界面");
        restartBtn.setTextSize(12);
        restartBtn.setTextColor(Color.rgb(22, 163, 74));
        restartBtn.setGravity(Gravity.CENTER);
        restartBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        restartBtn.setBackground(rounded(Color.rgb(220, 252, 231), dp(999)));
        restartBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                restartSystemUI();
            }
        });
        statusRow.addView(restartBtn);
        searchTargets.put("restart", restartBtn);

        // ---- Header ----
        // v833: 按预览定稿换成平铺标题行——大字
        // 「轻气泡」+ 灰字「设置」+ 右侧运行状态标；
        // 原绿色胶囊横幅下线（只是呈现，接线无涉：
        // 状态行/搜索/权限按钮都在别处）。
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(18);
        header.setLayoutParams(hlp);

        TextView hName = new TextView(this);
        hName.setText("轻气泡");
        hName.setTextSize(26);
        hName.setTextColor(L_INK);
        hName.setTypeface(hName.getTypeface(),
                android.graphics.Typeface.BOLD);
        header.addView(hName);

        TextView hSet = new TextView(this);
        hSet.setText("设置");
        hSet.setTextSize(15);
        hSet.setTextColor(L_SUB);
        LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        hslp.leftMargin = dp(8);
        hSet.setLayoutParams(hslp);
        header.addView(hSet);

        View hSpacer = new View(this);
        hSpacer.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(hSpacer);

        boolean running = isNotifEnabled();
        TextView hState = new TextView(this);
        hState.setText(running ? "运行中" : "未开启");
        hState.setTextSize(12);
        // v834: 运行中标按预览截图取色（青字 #0D9F8A /
        // 浅青底 #E6F5F2）；未开启的琥珀口径不变。
        hState.setTextColor(running
                ? PILL_TEAL
                : Color.rgb(202, 138, 4));
        hState.setBackground(rounded(running
                ? PILL_TEAL_BG
                : Color.rgb(254, 249, 195), dp(999)));
        hState.setPadding(dp(10), dp(5), dp(10), dp(5));
        header.addView(hState);
        root.addView(header);

        // ---- v527: 设置搜索（常驻头部下方） ----
        searchBox = new EditText(this);
        searchBox.setHint("搜索设置，如：呼吸灯、早报、备份");
        searchBox.setSingleLine(true);
        searchBox.setTextSize(14);
        searchBox.setTextColor(Color.rgb(17, 24, 39));
        searchBox.setHintTextColor(Color.rgb(156, 163, 175));
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setColor(Color.WHITE);
        // v834: 按预览截图量算——圆角约 13dp 的圆角矩形
        // （非全药丸），描边口径不变。
        searchBg.setCornerRadius(dp(13));
        searchBg.setStroke(dp(1), Color.rgb(216, 221, 227));
        searchBox.setBackground(searchBg);
        searchBox.setPadding(dp(16), dp(11), dp(16), dp(11));
        // v834: 预览截图里搜索框左侧的放大镜——运行时画
        // 一张位图当 compound drawable（不加资源文件），
        // 颜色同提示字灰；搜索接线一字不动。
        int iconPx = dp(18);
        android.graphics.Bitmap iconBmp =
                android.graphics.Bitmap.createBitmap(iconPx,
                        iconPx, android.graphics.Bitmap.Config
                                .ARGB_8888);
        android.graphics.Canvas iconCanvas =
                new android.graphics.Canvas(iconBmp);
        android.graphics.Paint iconPaint =
                new android.graphics.Paint(
                        android.graphics.Paint.ANTI_ALIAS_FLAG);
        iconPaint.setStyle(android.graphics.Paint.Style.STROKE);
        iconPaint.setStrokeWidth(dp(2));
        iconPaint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        iconPaint.setColor(Color.rgb(156, 163, 175));
        float icx = dp(8), icy = dp(8), icr = dp(6);
        iconCanvas.drawCircle(icx, icy, icr, iconPaint);
        float ih = icr * 0.72f;
        iconCanvas.drawLine(icx + ih, icy + ih, dp(17), dp(17),
                iconPaint);
        searchBox.setCompoundDrawablesWithIntrinsicBounds(
                new android.graphics.drawable.BitmapDrawable(
                        getResources(), iconBmp),
                null, null, null);
        searchBox.setCompoundDrawablePadding(dp(8));
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = dp(14);
        searchBox.setLayoutParams(sbLp);
        root.addView(searchBox);
        searchResults = new LinearLayout(this);
        searchResults.setOrientation(LinearLayout.VERTICAL);
        searchResults.setVisibility(View.GONE);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = dp(6);
        searchResults.setLayoutParams(srLp);
        root.addView(searchResults);
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a,
                    int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a,
                    int b, int c) {
                runSearch(s == null ? "" : s.toString());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        // ---- v833: 按预览定稿的版式落地（wei 对照预
        // 览判 v832「不一样」——v832 只换了分组、没换
        // 版式语言）。板块：常用（置顶直达、不折叠，
        // 三行平铺；v835 按 wei 定：下载与安装、验证
        // 码与隐私并入同一张卡，作三行之后的卡内可展
        // 开行）/ 静默规则（一张平铺卡、常展开）
        // / 外观（呼吸灯与面板折叠卡）/ 面板卡片
        // （v838 自外观分出：信息卡片/今日卡/音乐卡
        // 片，折叠卡）/ 提醒（一张平铺卡）/ AI（AI
        // 管家折叠卡）/ 数据与关于
        // （一张平铺导航卡）。行一律无图标砖：标题 +
        // 一行副文案 + 右侧控件，卡内发丝线分隔。键、
        // 默认值、联动、落盘仍一条没动。
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        list.setLayoutParams(llp);
        root.addView(list);
        list.addView(buildGroupLabel("常用", true, "置顶直达 · 不折叠"));
        // v835: 下载与安装 / 验证码与隐私已并入「常用」
        // 卡内（buildCommonCard 里拼装并登记 topCardViews），
        // 不再有卡外独立卡。
        list.addView(buildCommonCard());
        list.addView(buildGroupLabel("静默规则", false));
        list.addView(buildQuietRulesCard());
        list.addView(buildGroupLabel("外观", false));
        lightCardView = buildLightCard();
        list.addView(lightCardView);
        // v838: 「面板卡片」单独一栏（wei 令）——信息
        // 卡片/今日卡/音乐卡片自呼吸灯卡搬出成卡，紧
        // 随外观之后、提醒之前。
        list.addView(buildGroupLabel("面板卡片", false));
        panelCardView = buildPanelCard();
        list.addView(panelCardView);
        list.addView(buildGroupLabel("提醒", false));
        list.addView(buildRemindCard());
        list.addView(buildGroupLabel("AI", false));
        aiCardView = buildAiCard();
        list.addView(aiCardView);
        list.addView(buildGroupLabel("数据与关于", false));
        list.addView(buildDataCard());

        // ---- Footer links ----
        TextView log = new TextView(this);
        log.setText("日志：/sdcard/Android/data/com.chenan.flymebobo/files/BubbleNotify.log");
        log.setTextSize(11);
        log.setTextColor(Color.rgb(153, 153, 153));
        log.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams loglp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        loglp.topMargin = dp(12);
        log.setLayoutParams(loglp);
        root.addView(log);

        // ---- Footer links (v310): 开源仓库 · 酷安主页 · 请我喝咖啡 ----
        // Same row as 1.x (fixed122). Repo is the 2.0 source
        // (flymebobo-next); coffee shows the user's WeChat Pay QR
        // (assets/coffee_qr.png, decoded from 1.x's embedded copy).
        LinearLayout linkRow = new LinearLayout(this);
        linkRow.setOrientation(LinearLayout.HORIZONTAL);
        linkRow.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams linkRowLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        linkRowLp.topMargin = dp(10);
        linkRow.setLayoutParams(linkRowLp);
        root.addView(linkRow);

        TextView repoLink = new TextView(this);
        repoLink.setText("开源仓库");
        repoLink.setTextSize(12);
        repoLink.setTextColor(Color.rgb(14, 165, 233));
        repoLink.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/1enmon/flymebobo-next")));
                } catch (Throwable ignored) {
                }
            }
        });
        linkRow.addView(repoLink);

        TextView sep1 = new TextView(this);
        sep1.setText("  ·  ");
        sep1.setTextSize(12);
        sep1.setTextColor(Color.rgb(153, 153, 153));
        linkRow.addView(sep1);

        TextView coolapkLink = new TextView(this);
        coolapkLink.setText("酷安主页");
        coolapkLink.setTextSize(12);
        coolapkLink.setTextColor(Color.rgb(14, 165, 233));
        coolapkLink.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://www.coolapk.com/u/44111882")));
                } catch (Throwable ignored) {
                }
            }
        });
        linkRow.addView(coolapkLink);

        TextView sep2 = new TextView(this);
        sep2.setText("  ·  ");
        sep2.setTextSize(12);
        sep2.setTextColor(Color.rgb(153, 153, 153));
        linkRow.addView(sep2);

        TextView coffeeLink = new TextView(this);
        coffeeLink.setText("请我喝咖啡");
        coffeeLink.setTextSize(12);
        coffeeLink.setTextColor(Color.rgb(14, 165, 233));
        coffeeLink.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    InputStream in = getAssets().open("coffee_qr.png");
                    Bitmap qr = BitmapFactory.decodeStream(in);
                    try {
                        in.close();
                    } catch (Throwable ignored) {
                    }
                    if (qr != null) {
                        ImageView iv = new ImageView(MainActivity.this);
                        iv.setImageBitmap(qr);
                        iv.setPadding(dp(16), dp(8), dp(16), dp(8));
                        new AlertDialog.Builder(MainActivity.this)
                                .setTitle("请我喝咖啡")
                                .setMessage("微信扫码，感谢支持！")
                                .setView(iv)
                                .setPositiveButton("关闭", null)
                                .show();
                    }
                } catch (Throwable ignored) {
                }
            }
        });
        linkRow.addView(coffeeLink);

        // v832: 「检查更新」随板块重排搬进「数据与关于」
        // 板块做成行（buildDataCard，searchTargets 的
        // "update" 登记随之搬到那边），页脚链接行不再放。

        TextView gh = new TextView(this);
        gh.setText("GPL-3.0-only · 部分实现参考了 Flyme灵动岛");
        gh.setTextSize(11);
        gh.setTextColor(Color.rgb(153, 153, 153));
        gh.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams ghlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ghlp.topMargin = dp(4);
        gh.setLayoutParams(ghlp);
        root.addView(gh);

        // v833: 预览定稿的页脚签名行（纯文案）。
        TextView tagline = new TextView(this);
        tagline.setText("轻气泡 · 只做通知收纳这一件事\n"
                + "来电、实况、音乐原样走系统，不拦不接管");
        tagline.setTextSize(11);
        tagline.setTextColor(Color.rgb(153, 153, 153));
        tagline.setGravity(Gravity.CENTER_HORIZONTAL);
        tagline.setLineSpacing(0, 1.5f);
        LinearLayout.LayoutParams tglp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tglp.topMargin = dp(12);
        tagline.setLayoutParams(tglp);
        root.addView(tagline);

        // Notification permission button.
        TextView perm = new TextView(this);
        perm.setText("开启通知权限");
        perm.setTextSize(14);
        perm.setTextColor(Color.WHITE);
        perm.setTypeface(perm.getTypeface(), android.graphics.Typeface.BOLD);
        perm.setGravity(Gravity.CENTER);
        perm.setBackground(rounded(Color.rgb(34, 197, 94), dp(999)));
        perm.setPadding(0, dp(12), 0, dp(12));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(20);
        perm.setLayoutParams(plp);
        perm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            }
        });
        root.addView(perm);

        // Replay the feature guide.
        TextView guideBtn = new TextView(this);
        guideBtn.setText("功能引导");
        guideBtn.setTextSize(13);
        guideBtn.setTextColor(Color.rgb(14, 165, 233));
        guideBtn.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams gblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gblp.topMargin = dp(16);
        guideBtn.setLayoutParams(gblp);
        guideBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showGuide(0);
            }
        });
        root.addView(guideBtn);
        searchTargets.put("guide", guideBtn);

        // v572: 轻气泡下曾换三栏外壳（收纳 / 时光机 /
        // 设置）。v594: wei 定——App 里去掉收纳与时光机
        // 两页，只要设置页（三栏外壳与镜像页代码已随
        // 经典模式一并删除，面板里的收纳/时光机不受影响）。
        setContentView(scroll);

        // v647: 桌面快捷方式「输入文字识别」——点开
        // 弹悬浮输入小窗（SystemUI 侧），不进 App
        // 界面。每次开设置页按开关状态刷新一次。
        try {
            android.content.pm.ShortcutManager sm =
                    (android.content.pm.ShortcutManager)
                            getSystemService(
                                    android.content.pm
                                            .ShortcutManager
                                            .class);
            if (sm != null) {
                java.util.List<android.content.pm
                        .ShortcutInfo> dyn =
                        new java.util.ArrayList<>();
                if (isOn("manualRecognize")) {
                    Intent scIntent = new Intent(this,
                            RecognizeActivity.class);
                    scIntent.setAction(
                            RecognizeActivity.ACTION_INPUT);
                    android.content.pm.ShortcutInfo si =
                            new android.content.pm
                                    .ShortcutInfo.Builder(
                                            this,
                                            "recognize_input")
                                    .setShortLabel(
                                            "输入文字识别")
                                    .setLongLabel(
                                            "粘贴文字识别票和码")
                                    .setIcon(android.graphics
                                            .drawable.Icon
                                            .createWithResource(
                                                    this,
                                                    android.R
                                                            .drawable
                                                            .ic_menu_search))
                                    .setIntent(scIntent)
                                    .build();
                    dyn.add(si);
                }
                sm.setDynamicShortcuts(dyn);
            }
        } catch (Throwable ignored) {
        }
        // v527: 全部视图建完后建搜索索引（索引引用真实视图）。
        buildSearchIndex();
        // v273: first-run feature guide (once). Post it so the
        // feature cards are laid out before we measure them.
        if (!prefs.getBoolean("guide_shown_v273", false)) {
            scroll.post(new Runnable() {
                @Override
                public void run() {
                    showGuide(0);
                }
            });
        }
        // v430: auto update check on open — prompt only, never a
        // silent install (user 2026-11-23 "不要静默安装" /
        // "提示一下有更新就行").
        checkForUpdate(false);
    }

    /** The installed versionName (e.g. "2.4"), for the header. */
    private String appVersionName() {
        try {
            return getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
            return "2.4";
        }
    }

    /** v430: check GitHub for a newer release. When one is found,
     * prompt (dialog + notification) — never a silent install.
     * manual=true (the "检查更新" link) also toasts the result. */
    private void checkForUpdate(final boolean manual) {
        // v511: opening the app also refreshes the online game
        // list when stale (throttled inside fetchIfStale).
        GamePackages.fetchIfStale(this);
        if (manual) {
            Toast.makeText(this, "正在检查更新…",
                    Toast.LENGTH_SHORT).show();
        }
        UpdateChecker.checkAsync(this, new UpdateChecker.Callback() {
            @Override
            public void onResult(UpdateChecker.UpdateInfo info) {
                if (info == null) {
                    if (manual) {
                        Toast.makeText(MainActivity.this,
                                "检查失败，请稍后再试",
                                Toast.LENGTH_SHORT).show();
                    }
                    return;
                }
                if (info.available) {
                    UpdateChecker.notifyUpdate(MainActivity.this, info);
                    UpdateChecker.showUpdateDialog(MainActivity.this,
                            info);
                } else if (manual) {
                    if (info.error != null) {
                        Toast.makeText(MainActivity.this,
                                "检查失败，请稍后再试",
                                Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(MainActivity.this, "已是最新版本",
                                Toast.LENGTH_SHORT).show();
                    }
                }
            }
        });
    }

    // ---- Feature guide (v273) ----
    // A dim overlay that spotlights one feature card at a time,
    // with a tooltip and 下一步 / 跳过. Shown once on first run;
    // replayable from the "功能引导" link at the bottom.
    private FrameLayout guideOverlay;
    private View guideHl;
    private TextView guideTip;
    private TextView guideStep;
    private int guideIdx;

    private void showGuide(int start) {
        guideIdx = start;
        if (guideOverlay != null) {
            ViewGroup parent = (ViewGroup) guideOverlay.getParent();
            if (parent != null) parent.removeView(guideOverlay);
        }
        final FrameLayout root = (FrameLayout) getWindow().getDecorView();
        guideOverlay = new FrameLayout(this);
        guideOverlay.setBackgroundColor(Color.argb(150, 0, 0, 0));
        guideOverlay.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        guideOverlay.setClickable(true);

        guideHl = new View(this);
        guideHl.setBackground(roundedStroke(Color.WHITE, dp(22), dp(3)));
        guideOverlay.addView(guideHl);

        LinearLayout tipBox = new LinearLayout(this);
        tipBox.setOrientation(LinearLayout.VERTICAL);
        tipBox.setBackground(rounded(Color.WHITE, dp(16)));
        tipBox.setPadding(dp(16), dp(14), dp(16), dp(14));
        FrameLayout.LayoutParams tbp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tbp.leftMargin = dp(20);
        tbp.rightMargin = dp(20);
        tbp.bottomMargin = dp(32);
        tbp.gravity = Gravity.BOTTOM;
        tipBox.setLayoutParams(tbp);

        guideStep = new TextView(this);
        guideStep.setTextSize(11);
        guideStep.setTextColor(Color.rgb(153, 153, 153));
        tipBox.addView(guideStep);

        guideTip = new TextView(this);
        guideTip.setTextSize(15);
        guideTip.setTextColor(Color.rgb(31, 41, 55));
        guideTip.setLineSpacing(0, 1.3f);
        LinearLayout.LayoutParams tipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tipLp.topMargin = dp(4);
        guideTip.setLayoutParams(tipLp);
        tipBox.addView(guideTip);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.END);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = dp(12);
        btnRow.setLayoutParams(brLp);

        TextView skip = new TextView(this);
        skip.setText("跳过");
        skip.setTextSize(14);
        skip.setTextColor(Color.rgb(107, 114, 128));
        skip.setPadding(dp(12), dp(8), dp(12), dp(8));
        skip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dismissGuide();
            }
        });
        btnRow.addView(skip);

        TextView next = new TextView(this);
        next.setText("下一步");
        next.setTextSize(14);
        next.setTextColor(Color.WHITE);
        next.setTypeface(next.getTypeface(), android.graphics.Typeface.BOLD);
        next.setGravity(Gravity.CENTER);
        next.setBackground(rounded(Color.rgb(34, 197, 94), dp(999)));
        next.setPadding(dp(20), dp(8), dp(20), dp(8));
        LinearLayout.LayoutParams nxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nxLp.leftMargin = dp(12);
        next.setLayoutParams(nxLp);
        next.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showGuideStep(guideIdx + 1);
            }
        });
        btnRow.addView(next);
        tipBox.addView(btnRow);

        guideOverlay.addView(tipBox);
        root.addView(guideOverlay);
        showGuideStep(guideIdx);
    }

    private void showGuideStep(int idx) {
        if (idx >= TOP_FEATURES.length) {
            dismissGuide();
            return;
        }
        guideIdx = idx;
        final Feature f = TOP_FEATURES[idx];
        // v527: list 里混了组标题和合并卡，卡片视图单独登记。
        final View card = idx < topCardViews.size()
                ? topCardViews.get(idx) : null;
        if (card == null) {
            dismissGuide();
            return;
        }
        // Scroll the card near the top, then place the highlight
        // once the scroll has settled.
        // v835: 顶层功能段已并入「常用」卡（视图嵌套变
        // 深一层），滚动目标改按父链累加（同 scrollToView
        // 口径），不再只取相对直接父的 getTop()。
        int topY = 0;
        View walk = card;
        while (walk != null && walk != scrollView) {
            topY += walk.getTop();
            Object wp = walk.getParent();
            walk = wp instanceof View ? (View) wp : null;
        }
        int targetY = Math.max(0, topY - dp(120));
        if (scrollView != null) {
            scrollView.smoothScrollTo(0, targetY);
        }
        card.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (guideOverlay == null) return;
                int[] loc = new int[2];
                card.getLocationOnScreen(loc);
                int[] rootLoc = new int[2];
                guideOverlay.getLocationOnScreen(rootLoc);
                int x = loc[0] - rootLoc[0];
                int y = loc[1] - rootLoc[1];
                FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(
                        card.getWidth(), card.getHeight());
                hp.leftMargin = x;
                hp.topMargin = y;
                guideHl.setLayoutParams(hp);
                // Pop-in animation on the highlight.
                guideHl.setScaleX(0.96f);
                guideHl.setScaleY(0.96f);
                guideHl.animate().scaleX(1f).scaleY(1f)
                        .setDuration(180).start();
                guideStep.setText((guideIdx + 1) + " / " + TOP_FEATURES.length);
                guideTip.setText(f.title + " — " + f.subtitle);
            }
        }, 320);
    }

    private void dismissGuide() {
        prefs.edit().putBoolean("guide_shown_v273", true).apply();
        if (guideOverlay != null) {
            ViewGroup parent = (ViewGroup) guideOverlay.getParent();
            if (parent != null) parent.removeView(guideOverlay);
            guideOverlay = null;
        }
    }

    private android.graphics.drawable.Drawable roundedStroke(
            int color, int radius, int width) {
        android.graphics.drawable.GradientDrawable d =
                new android.graphics.drawable.GradientDrawable();
        d.setCornerRadius(radius);
        d.setStroke(width, color);
        return d;
    }

    private View statusPill(String label, boolean on) {
        TextView pill = new TextView(this);
        pill.setText((on ? "● " : "○ ") + label + (on ? " 已开启" : " 未开启"));
        pill.setTextSize(12);
        pill.setTextColor(on ? Color.rgb(22, 163, 74) : Color.rgb(202, 138, 4));
        pill.setBackground(rounded(on ? Color.rgb(220, 252, 231) : Color.rgb(254, 249, 195), dp(999)));
        pill.setPadding(dp(10), dp(6), dp(10), dp(6));
        return pill;
    }

    private boolean isModuleActive() {
        // LSPosed modules can't easily self-detect from the app process;
        // treat "notification listener enabled" as the working signal.
        return isNotifEnabled();
    }

    private boolean isNotifEnabled() {
        String flat = Settings.Secure.getString(getContentResolver(),
                "enabled_notification_listeners");
        return flat != null && flat.contains(getPackageName());
    }

    // v464: 离开 App 时再同步写一次本地备份文件（兜底——恢复默认
    // 按钮、扇子方向这类不走滑条/开关提交的改动也落进文件）。
    @Override
    protected void onPause() {
        super.onPause();
        stopQuietTicker();
        SettingsStore.saveAll(this);
    }

    // v528: 回到主页时把卡内临时静默状态对一遍（可能在外面
    // 到期、或被手动关勿扰提前取消）。
    @Override
    protected void onResume() {
        super.onResume();
        refreshQuietSilence();
        if (quietBody != null
                && quietBody.getVisibility() == View.VISIBLE) {
            startQuietTicker();
        }
        // v594: 收纳/时光机两页已撤，镜像广播不再订阅
        // （v572 的注册块停用）。
    }


    // One feature card: coloured bubble header + expandable body.
    // ================= v527 设置页重构 =================

    /** v527: 状态栏沉浸——透明状态栏 + 内容延伸到状态栏下方 +
     * 深色状态栏图标（页面浅底）。各子页面同款。 */
    void applyEdgeToEdge() {
        try {
            Window w = getWindow();
            w.setStatusBarColor(Color.TRANSPARENT);
            // v531: 底部同病同治——导航栏也透明、内容延伸到
            // 手势条下方，不然全屏动画（v2 渐变幕布）在 App
            // 内播时底部会露一条没盖住的边（SystemUI 侧同理
            // 已在 BubbleWindow.fullscreenAnimParams 修）。
            w.setNavigationBarColor(Color.TRANSPARENT);
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        } catch (Throwable ignored) {
        }
    }

    int statusBarHeight() {
        int id = getResources().getIdentifier(
                "status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id)
                : dp(24);
    }

    /** v527: 分组标题（灰色小字）。 */
    private View buildGroupLabel(String text, boolean first) {
        return buildGroupLabel(text, first, null);
    }

    /** v833: 分组标题可带一枚小标（预览「常用」旁的
     * 「置顶直达 · 不折叠」青色药丸）。 */
    private View buildGroupLabel(String text, boolean first,
            String tag) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(Color.rgb(138, 143, 152));
        t.setTypeface(t.getTypeface(),
                android.graphics.Typeface.BOLD);
        if (tag == null) {
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(first ? 16 : 20);
            lp.leftMargin = dp(4);
            lp.bottomMargin = dp(2);
            t.setLayoutParams(lp);
            return t;
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(first ? 16 : 20);
        rlp.leftMargin = dp(4);
        rlp.bottomMargin = dp(2);
        row.setLayoutParams(rlp);
        row.addView(t);
        TextView pill = new TextView(this);
        pill.setText(tag);
        pill.setTextSize(11);
        // v834: 小标按预览截图取色（青字 #0D9F8A / 浅青
        // 底 #E6F5F2，与页眉运行中标同批）。
        pill.setTextColor(PILL_TEAL);
        pill.setBackground(rounded(
                PILL_TEAL_BG, dp(999)));
        pill.setPadding(dp(8), dp(3), dp(8), dp(3));
        LinearLayout.LayoutParams plp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.leftMargin = dp(8);
        pill.setLayoutParams(plp);
        row.addView(pill);
        return row;
    }

    private Feature featureFor(String key) {
        for (Feature f : FEATURES) {
            if (f.key.equals(key)) {
                return f;
            }
        }
        return null;
    }

    /** v527: 程序化拨一个功能开关（呈现形式/打开 App 单选用）：
     * 落盘 + 备份 + 广播，与 buildSwitch 的拨动同路。 */
    private void setFeatureFlag(String key, boolean on) {
        prefs.edit().putBoolean(key, on).commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", key);
        i.putExtra("enabled", on);
        sendBroadcast(i);
    }

    /** v527: 分段单选控件（共用轨道 + 白丸选中）。
     * v834 注：上一稿曾把本体改成独立药丸渲染，按 wei
     * 「先做这些，其他不做」已回滚为 v833 原样——只有
     * 静默规则「全部应用」一行用 TierPills 大药丸。 */
    private final class SegControl {
        final LinearLayout box;
        final TextView[] items;
        final int accent;
        int sel;
        SegListener listener;

        SegControl(String[] labels, int selected, int accentColor) {
            this.accent = accentColor;
            this.sel = selected;
            box = new LinearLayout(MainActivity.this);
            box.setOrientation(LinearLayout.HORIZONTAL);
            box.setBackground(rounded(
                    Color.rgb(226, 232, 240), dp(999)));
            box.setPadding(dp(3), dp(3), dp(3), dp(3));
            items = new TextView[labels.length];
            for (int i = 0; i < labels.length; i++) {
                final int idx = i;
                TextView tv = new TextView(MainActivity.this);
                tv.setText(labels[i]);
                tv.setTextSize(13);
                tv.setGravity(Gravity.CENTER);
                tv.setPadding(0, dp(7), 0, dp(7));
                tv.setLayoutParams(
                        new LinearLayout.LayoutParams(0,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT,
                                1f));
                tv.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (sel != idx) {
                            sel = idx;
                            paint();
                            if (listener != null) {
                                listener.onSelect(idx);
                            }
                        }
                    }
                });
                items[i] = tv;
                box.addView(tv);
            }
            paint();
        }

        void paint() {
            for (int i = 0; i < items.length; i++) {
                if (i == sel) {
                    items[i].setBackground(rounded(Color.WHITE,
                            dp(999)));
                    items[i].setTextColor(accent);
                    items[i].setTypeface(items[i].getTypeface(),
                            android.graphics.Typeface.BOLD);
                } else {
                    items[i].setBackground(null);
                    items[i].setTextColor(L_SUB);
                    items[i].setTypeface(items[i].getTypeface(),
                            android.graphics.Typeface.NORMAL);
                }
            }
        }
    }

    /** v834: 「全部应用」档位专用大药丸（wei 对着预览截图
     * 定的样子，截图实测取色/量算：未选 = 浅灰 #EEEEEE
     * 底深字、选中 = 青绿 #0D9F8A 实底白字加粗；药丸按
     * 文字定宽（左右内边距 15dp）、高 40dp、间隔 8dp、
     * 左对齐成行——与截图里三颗药丸不等宽、不铺满一
     * 致）。只此一行用，不动共用的 SegControl（面板颜
     * 色段、逐应用分段仍是老样子）；接口与 SegControl
     * 同形（box/items/sel/listener/paint），接线一字
     * 未动。 */
    private final class TierPills {
        final LinearLayout box;
        final TextView[] items;
        int sel;
        SegListener listener;

        TierPills(String[] labels, int selected) {
            this.sel = selected;
            box = new LinearLayout(MainActivity.this);
            box.setOrientation(LinearLayout.HORIZONTAL);
            items = new TextView[labels.length];
            for (int i = 0; i < labels.length; i++) {
                final int idx = i;
                TextView tv = new TextView(MainActivity.this);
                tv.setText(labels[i]);
                tv.setTextSize(15);
                tv.setGravity(Gravity.CENTER);
                tv.setPadding(dp(15), 0, dp(15), 0);
                LinearLayout.LayoutParams lp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                dp(40));
                if (i > 0) {
                    lp.leftMargin = dp(8);
                }
                tv.setLayoutParams(lp);
                tv.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (sel != idx) {
                            sel = idx;
                            paint();
                            if (listener != null) {
                                listener.onSelect(idx);
                            }
                        }
                    }
                });
                items[i] = tv;
                box.addView(tv);
            }
            paint();
        }

        void paint() {
            for (int i = 0; i < items.length; i++) {
                if (i == sel) {
                    items[i].setBackground(rounded(
                            PILL_TEAL, dp(999)));
                    items[i].setTextColor(Color.WHITE);
                    items[i].setTypeface(items[i].getTypeface(),
                            android.graphics.Typeface.BOLD);
                } else {
                    items[i].setBackground(rounded(PILL_GREY, dp(999)));
                    items[i].setTextColor(L_INK);
                    items[i].setTypeface(items[i].getTypeface(),
                            android.graphics.Typeface.NORMAL);
                }
            }
        }
    }

    private interface SegListener {
        void onSelect(int idx);
    }

    /** v528: 展开箭头统一（wei 拍板用安静规则那个「›」字形）：
     * 同字形、同大小、同位置；未展开朝下、展开后朝上，同一个
     * 箭头转方向，不再用像字母 V 的 ∨。
     * v529: wei 实测截图里箭头挤在卡片右上角——右边距加大，
     * 让它离开圆角、往左挪一格（卡头本身有 12dp 内边距，
     * 再加 10dp 右边距，与左侧图标盘的呼吸感对齐）。三张可
     * 展开卡（打开方式/外观设置/安静规则）共用这个构建器，
     * 一处改、三处齐。 */
    private TextView buildExpandChevron() {
        TextView chev = new TextView(this);
        chev.setText("›");
        chev.setTextSize(24);
        chev.setTextColor(Color.rgb(148, 163, 184));
        // v835: wei 指正——箭头要绕自身中心转，不是绕
        // 边转。病根：WRAP_CONTENT 的 TextView 布局盒
        // 是字体整行行盒（升部+降部+行距），「›」的墨
        // 迹偏在行盒上半、横向也不居中；旋转默认绕布
        // 局盒中心，墨迹便绕盒心公转，90°↔-90° 翻转
        // 时横向甩动，看着像绕着边转。改法：固定正方
        // 形盒 + 字形居中（gravity CENTER + 去字体内
        // 边距）+ 显式把 pivot 钉在盒心（盒边长一半），
        // 箭头原地翻转。所有可展开卡头共用此构建器，
        // 一处修、处处齐。
        chev.setGravity(Gravity.CENTER);
        chev.setIncludeFontPadding(false);
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(
                dp(28), dp(28));
        chlp.leftMargin = dp(8);
        chlp.rightMargin = dp(10);
        chev.setLayoutParams(chlp);
        chev.setPivotX(dp(14));
        chev.setPivotY(dp(14));
        chev.setRotation(90f);
        return chev;
    }

    private void setChevronExpanded(TextView chev, boolean expanded) {
        if (chev == null) {
            return;
        }
        chev.animate().rotation(expanded ? -90f : 90f)
                .setDuration(180).start();
    }

    /** v528: 卡内开关行（临时静默的联动/突破用；半透明白底 +
     * 白字 + 绿开关，与主页子开关同款）。 */
    private final class QuietSwitchRow {
        final LinearLayout row;
        final FrameLayout track;
        final View dot;
        final TextView subView;
        boolean on;
        final Runnable onFlip;

        QuietSwitchRow(String title, String sub, boolean initial,
                Runnable onFlip) {
            this.on = initial;
            this.onFlip = onFlip;
            row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            // v833: 平铺行——去灰底盒（卡身 16 内边距供
            // 齐），字号与全页平铺行对齐（15/12）。
            row.setPadding(0, dp(11), 0, dp(11));
            LinearLayout texts = new LinearLayout(MainActivity.this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView t = new TextView(MainActivity.this);
            t.setText(title);
            t.setTextSize(15);
            t.setTextColor(L_INK);
            t.setTypeface(t.getTypeface(),
                    android.graphics.Typeface.BOLD);
            texts.addView(t);
            subView = new TextView(MainActivity.this);
            subView.setText(sub);
            subView.setTextSize(12);
            subView.setTextColor(L_SUB);
            texts.addView(subView);
            row.addView(texts);

            track = new FrameLayout(MainActivity.this);
            track.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(48), dp(28)));
            dot = new View(MainActivity.this);
            dot.setBackground(rounded(Color.WHITE, dp(999)));
            track.addView(dot, new FrameLayout.LayoutParams(
                    dp(22), dp(22)));
            row.addView(track);
            paint();
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    on = !on;
                    paint();
                    if (onFlip != null) {
                        onFlip.run();
                    }
                }
            });
        }

        void setOn(boolean v) {
            on = v;
            paint();
        }

        private void paint() {
            // v835: 本行只在静默规则卡里用（勿扰联动），
            // 开态随卡统一换青绿（原主题蓝 L_ACCENT）。
            track.setBackground(rounded(on
                    ? (PILL_TEAL)
                    : (Color.rgb(203, 213, 225)),
                    dp(999)));
            FrameLayout.LayoutParams p =
                    (FrameLayout.LayoutParams) dot.getLayoutParams();
            p.gravity = Gravity.CENTER_VERTICAL
                    | (on ? Gravity.END : Gravity.START);
            p.leftMargin = on ? 0 : dp(3);
            p.rightMargin = on ? dp(3) : 0;
            dot.setLayoutParams(p);
        }
    }

    private static final class QuietAppEntry {
        String pkg;
        String label;
        Drawable icon;
        boolean system;
    }

    /** 平时待遇三段的显示顺序 → AppRules 模式值。 */
    private static final int[] QUIET_RULE_MODES = {
            AppRules.DEFAULT, AppRules.EDGE, AppRules.NEVER};
    private static final String[] QUIET_RULE_LABELS = {
            "跟随", "收纳", "永不弹"};
    /** v560: 「全部应用」行专用标签——它是顶层默认，
     * 没有谁可跟随，第一档是「弹出」（存储值仍是
     * AppRules.DEFAULT，语义不变）。 */
    private static final String[] QUIET_RULE_LABELS_DEFAULT = {
            "弹出", "收纳", "永不弹"};
    /** 场景里两段的显示顺序 → SceneExceptions 模式值。 */
    private static final int[] QUIET_SCENE_MODES = {
            SceneExceptions.FOLLOW, SceneExceptions.BREAK};
    private static final String[] QUIET_SCENE_LABELS = {
            "排队", "突破"};
    private static final int QUIET_INDIGO = Color.rgb(99, 102, 241);

    /**
     * v528: 安静规则展开卡（wei 实测 v527 后定：不开单独页，
     * 整块收回主页）。上半 = 临时静默全套（状态/开启取消/时长
     * 三档/勿扰联动/来电突破，全部走 TempSilence 的静态逻辑与
     * prefs，语义一行不改）；下半 = 应用名单——默认只展示已设
     * 过非默认规则的应用 + 微信/QQ 常驻，卡内搜索可搜全部已
     * 安装应用，点中/设了就留在名单里。（卡底原有判定顺序
     * 说明已于 v836 按 wei 令删除。）
     * 原 QuietRulesActivity 已从 Manifest 和入口撤下。
     */
    private View buildQuietRulesCard() {
        // v835: 卡内强调色统一青绿（原 QUIET_INDIGO）。
        final int color = PILL_TEAL;
        quietRules.putAll(AppRules.readAll(this));
        quietScene.putAll(SceneExceptions.readAll(this));
        TempSilence.State st = TempSilence.readState(this);
        quietSelectedMinutes = st.minutes;

        // v833: 按预览定稿——静默规则是一张常展开的平铺
        // 卡（板块标题已在卡外）：首行「全部应用」档位、
        // 「应用规则」导航行（点开名单展开区：顶部全部
        // 应用场景档、逐应用的平时档与场景档都在行里）、
        // 场景模式开关行（v835 定稿：纯开关、无展开），
        // 其余存量行（临时静默/勿扰联动/突破）
        // 平铺在同一张卡里继续。quietBody 即卡身（恒
        // 可见），quietChev 恒空（setChevronExpanded 判
        // 空安全）。
        final LinearLayout card = flatCard();
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(6), dp(16), dp(12));
        card.addView(body);
        quietBody = body;
        quietChev = null;
        body.setTag(new boolean[]{true});

        // ---- 全部应用（全局默认档） ----
        TextView defLabel = new TextView(this);
        defLabel.setText("全部应用 · 没单独设过的都跟这一档");
        defLabel.setTextSize(13);
        defLabel.setTextColor(L_SUB);
        LinearLayout.LayoutParams defLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        defLp.topMargin = dp(8);
        defLp.bottomMargin = dp(8);
        defLabel.setLayoutParams(defLp);
        body.addView(defLabel);
        int defMode = quietDefaultRuleMode();
        int defSel = 0;
        for (int i = 0; i < QUIET_RULE_MODES.length; i++) {
            if (QUIET_RULE_MODES[i] == defMode) {
                defSel = i;
            }
        }
        // v834: 换预览同款大药丸（TierPills 专用构建，
        // 不走共用 SegControl）；接线不变。
        TierPills defSeg = new TierPills(
                QUIET_RULE_LABELS_DEFAULT, defSel);
        defSeg.listener = new SegListener() {
            @Override
            public void onSelect(int idx) {
                setQuietRuleMode(AppRules.KEY_DEFAULT,
                        QUIET_RULE_MODES[idx]);
            }
        };
        LinearLayout.LayoutParams defSegLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        defSegLp.bottomMargin = dp(8);
        defSeg.box.setLayoutParams(defSegLp);
        body.addView(defSeg.box);
        // v836: 登记卡首大药丸——展开区「平时」分段改档
        // 时经 refreshQuietRuleSegs 同步刷到这里。
        quietDefaultPills = defSeg;
        // v834: 按预览截图——药丸行与「应用规则」之间不
        // 隔发丝线（截图里两段直接相邻），发丝线只在
        // 「应用规则」与场景模式开关行之间。

        // ---- 应用规则 导航行（点开名单展开区） ----
        LinearLayout rulesNav = flatNavRow("应用规则",
                "给单个应用单独定弹出 / 收纳 / 永不弹");
        quietRulesNavCount = new TextView(this);
        quietRulesNavCount.setTextSize(13);
        quietRulesNavCount.setTextColor(L_SUB);
        rulesNav.addView(quietRulesNavCount);
        TextView rulesChev = buildExpandChevron();
        LinearLayout.LayoutParams rcLp =
                (LinearLayout.LayoutParams)
                        rulesChev.getLayoutParams();
        rcLp.rightMargin = 0;
        rulesChev.setLayoutParams(rcLp);
        quietRulesChev = rulesChev;
        rulesNav.addView(rulesChev);
        quietAppsAnchor = rulesNav;
        rulesNav.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setQuietAppsExpanded(!quietAppsOpen[0]);
            }
        });
        body.addView(rulesNav);

        // ---- 名单展开区（默认收起，「应用规则」开） ----
        // v835 定稿：展开区顶部就是「全部应用」的场景
        // 档（场景里 排队/突破 默认段），其下续加说明、
        // 搜索与逐应用名单（每行平时 + 场景里两排）——
        // 续加在下方「应用名单区」段。场景相关的一切都
        // 收进这一个展开区，不在别处重复。
        quietAppsBlock = new LinearLayout(this);
        quietAppsBlock.setOrientation(LinearLayout.VERTICAL);
        quietAppsBlock.setVisibility(View.GONE);
        body.addView(quietAppsBlock);
        // 「全部应用」的场景档（原默认行下半段，登记联动不变）。
        quietAppsBlock.addView(buildQuietDefaultSceneRow());
        refreshQuietRulesNavCount();

        body.addView(hairline());
        // ---- 场景模式：只是一颗开关行 ----
        // v835 定稿（wei：「场景模式只是开关」）：原
        // 「场景例外」导航行撤销；场景模式总开关行自
        // 名单上方（v530 位置）迁来，直接排在「应用规
        // 则」之下——无箭头、无展开。开关本体、副文案
        // （Feature 定义）、落盘与置灰联动
        // （refreshSceneLinkage）一字未动，只迁位置。
        Feature sceneFeature = featureFor("sceneMode");
        if (sceneFeature != null) {
            View smRow = buildSubSwitch(sceneFeature);
            subRowViews.put(sceneFeature.key, smRow);
            quietSceneModeAnchor = smRow;
            body.addView(smRow);
        }
        // v836: wei 令——场景模式行下方的整段说明
        // （「关掉后，游戏、视频全屏里通知也照常弹…」）
        // 删除，开关行只留标题 + 一行副文案。

        // ================= 临时静默区 =================
        // v834: wei 定——临时静默紧贴场景模式开关行之
        // 下（次序：全部应用 → 应用规则 → 场景模式 →
        // 临时静默 → 联动与突破），以发丝线分隔。
        // v836: wei 定改菜单栏——与本卡其他菜单行同款
        // 的整宽栏：左标题「临时静默」，右 = 状态值
        // （未开启 / 剩 X 分钟）+ 中心旋转箭头（共用
        // buildExpandChevron）。点栏在卡内展开（与
        // 「应用规则」同款：visibility + 箭头翻转，
        // 默认收起）：展开区 = 时长按钮行（[关闭]
        // [30 分钟][1 小时][2 小时][4 小时]，点时长
        // 开启/重启、点关闭提前取消，选完收起）+ 发
        // 丝线 + 勿扰联动开关行与授权提示（自联动与
        // 突破区迁入，见下）。长说明段、原大状态字/
        // 30sp 倒计时/状态副文案、整宽按钮全撤。
        body.addView(hairline());
        LinearLayout silenceBar = flatNavRow("临时静默", "");
        quietSilenceStateVal = new TextView(this);
        quietSilenceStateVal.setTextSize(13);
        quietSilenceStateVal.setTextColor(L_SUB);
        quietSilenceStateVal.setText("未开启");
        silenceBar.addView(quietSilenceStateVal);
        quietSilenceChev = buildExpandChevron();
        LinearLayout.LayoutParams scLp =
                (LinearLayout.LayoutParams)
                        quietSilenceChev.getLayoutParams();
        scLp.rightMargin = 0;
        quietSilenceChev.setLayoutParams(scLp);
        silenceBar.addView(quietSilenceChev);
        silenceBar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setQuietSilenceExpanded(!quietSilenceOpen[0]);
            }
        });
        quietSilenceAnchor = silenceBar;
        body.addView(silenceBar);
        quietSilenceBlock = new LinearLayout(this);
        quietSilenceBlock.setOrientation(LinearLayout.VERTICAL);
        quietSilenceBlock.setVisibility(View.GONE);
        body.addView(quietSilenceBlock);
        quietSilenceBtnBox = new LinearLayout(this);
        quietSilenceBtnBox.setOrientation(LinearLayout.HORIZONTAL);
        quietSilenceBtnBox.setLayoutParams(quietRowLp());
        quietSilenceBlock.addView(quietSilenceBtnBox);
        buildQuietSilenceButtons();
        quietSilenceBlock.addView(hairline());


        // v836: 「联动与突破」分区标题随联动行迁走一
        // 并撤销（其行已全数迁出，见下）。
        quietLinkRow = new QuietSwitchRow("与系统勿扰联动",
                "开静默 → 勿扰同步开；勿扰被打开 → 气泡自动排队",
                st.linkDnd, new Runnable() {
                    @Override
                    public void run() {
                        persistQuietSettings();
                        refreshQuietSilence();
                    }
                });
        quietLinkRow.row.setLayoutParams(quietRowLp());
        // v836: wei 定——勿扰联动行迁进「临时静默」展
        // 开区（按钮行之下、发丝线已在展开区骨架里备
        // 好）；副文案、接线与置灰联动一字未动，只换
        // 住处。
        quietSilenceBlock.addView(quietLinkRow.row);
        // 勿扰授权提示
        quietDndHint = new LinearLayout(this);
        quietDndHint.setOrientation(LinearLayout.VERTICAL);
        quietDndHint.setBackground(rounded(
                Color.rgb(254, 242, 242), dp(14)));
        quietDndHint.setPadding(dp(12), dp(10), dp(12), dp(12));
        LinearLayout.LayoutParams hintLp = quietRowLp();
        hintLp.topMargin = dp(12);
        quietDndHint.setLayoutParams(hintLp);
        TextView hintText = new TextView(this);
        hintText.setText("还没有「勿扰访问」权限：开静默时没法同步"
                + "打开系统勿扰（气泡静默本身不受影响，勿扰那一半"
                + "不生效）。授权一次即可。");
        hintText.setTextSize(12);
        hintText.setLineSpacing(0, 1.5f);
        hintText.setTextColor(Color.rgb(153, 27, 27));
        quietDndHint.addView(hintText);
        TextView grantBtn = new TextView(this);
        grantBtn.setText("去授权");
        grantBtn.setGravity(Gravity.CENTER);
        grantBtn.setTextSize(13);
        grantBtn.setTextColor(Color.WHITE);
        grantBtn.setTypeface(grantBtn.getTypeface(),
                android.graphics.Typeface.BOLD);
        grantBtn.setBackground(rounded(
                Color.rgb(220, 38, 38), dp(10)));
        grantBtn.setPadding(0, dp(9), 0, dp(9));
        LinearLayout.LayoutParams gbLp = new LinearLayout
                .LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        gbLp.topMargin = dp(8);
        grantBtn.setLayoutParams(gbLp);
        grantBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings
                            .ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
                } catch (Throwable ignored) {
                }
            }
        });
        quietDndHint.addView(grantBtn);
        // v836: 授权提示随联动开关一起住进展开区（它
        // 只为这颗开关服务），位置在开关行正下方。
        quietSilenceBlock.addView(quietDndHint);

        // ================= 应用名单区 =================
        // （场景模式总开关行已按 v835 定稿迁到「应用规
        // 则」行正下方，见卡首导航区；此处不再重复建。）
        // v833: 名单内容改加进导航行下方的展开区
        // （quietAppsBlock），不再是卡内独立分区；搜索
        // 定位锚点已改挂「应用规则」导航行。
        quietAppsBlock.addView(cardDesc("默认只列设过的应用和微信、QQ；"
                + "要设别的，用下面搜索找出来点开就能设。"
                + "「场景里」指游戏、视频全屏时：突破＝照常弹，"
                + "排队＝先收着、退出场景再补弹。"
                + "「全部应用」设成收纳，单个应用的中间档变"
                + "「弹出」；设成永不弹，第三档变「弹出」"
                + "——点它可让这个应用照常弹。"));

        quietAppSearch = new EditText(this);
        quietAppSearch.setHint("搜索应用（没设过的默认跟随、场景里排队）");
        quietAppSearch.setSingleLine(true);
        quietAppSearch.setTextSize(13.5f);
        quietAppSearch.setTextColor(Color.rgb(17, 24, 39));
        quietAppSearch.setHintTextColor(Color.rgb(156, 163, 175));
        GradientDrawable sb = new GradientDrawable();
        // v582: 轻气泡白卡上白药丸没边没底、只剩提示字
        // （wei 指着截图说「这个搜索框」）——轻气泡下换
        // 浅灰底 + 细线描边。
        sb.setColor(L_TRACK);
        sb.setStroke(dp(1), L_LINE);
        sb.setCornerRadius(dp(999));
        quietAppSearch.setBackground(sb);
        quietAppSearch.setPadding(dp(14), dp(9), dp(14), dp(9));
        LinearLayout.LayoutParams seLp = quietRowLp();
        seLp.topMargin = dp(10);
        quietAppSearch.setLayoutParams(seLp);
        quietAppSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a,
                    int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a,
                    int b, int c) {
                ensureQuietAppsLoaded();
                applyQuietFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        quietAppsBlock.addView(quietAppSearch);

        quietListBox = new LinearLayout(this);
        quietListBox.setOrientation(LinearLayout.VERTICAL);
        quietAppsBlock.addView(quietListBox);
        // v833: 「全部应用」行已按预览拆开——平时档在卡
        // 首、场景档在展开区首行，名单里只剩真应用行。

        quietCountText = new TextView(this);
        quietCountText.setTextSize(12);
        quietCountText.setTextColor(L_SUB);
        LinearLayout.LayoutParams ctLp = quietRowLp();
        ctLp.topMargin = dp(10);
        quietCountText.setLayoutParams(ctLp);
        quietAppsBlock.addView(quietCountText);

        // ================= 突破两行（v555） =================
        // v836: wei 定——连发突破 / @我突破迁进「应用规
        // 则」展开区底部（名单与计数行之下），副文案、
        // 接线与置灰联动（refreshQuietGateLinkage）一
        // 字未动，只换住处。原「突破」分区随之撤销：
        // 分区标题与卡底「判定顺序」整段说明按 wei 令
        // 删除，本卡到临时静默展开区为止。行构建仍走
        // buildSubSwitch（与场景模式行同款）。
        Feature burstFeature = featureFor("burstBreak");
        if (burstFeature != null) {
            View bRow = buildSubSwitch(burstFeature);
            subRowViews.put(burstFeature.key, bRow);
            quietBurstAnchor = bRow;
            quietAppsBlock.addView(bRow);
        }
        quietAppsBlock.addView(hairline());
        Feature mentionFeature = featureFor("mentionBreak");
        if (mentionFeature != null) {
            View mRow = buildSubSwitch(mentionFeature);
            subRowViews.put(mentionFeature.key, mRow);
            quietMentionAnchor = mRow;
            quietAppsBlock.addView(mRow);
        }
        refreshQuietGateLinkage();

        refreshQuietSilence();
        return card;
    }

    // ================= v555 关键词词表面板 =================


    /** v555: 安静规则两件套的置灰联动（wei 的规矩，同
     * refreshNotifSubLinkage）：通知气泡总开关关 → 两行
     * 置灰、开关点不动；开 → 按各自开关状态恢复明暗。 */
    private void refreshQuietGateLinkage() {
        boolean master = isOn("notif");
        if (burstBreakSwitch != null) {
            burstBreakSwitch.setEnabled(master);
        }
        if (burstBreakRow != null) {
            burstBreakRow.setAlpha(master
                    ? (isOn("burstBreak") ? 1f : 1f) : 1f);
        }
        if (mentionBreakSwitch != null) {
            mentionBreakSwitch.setEnabled(master);
        }
        if (mentionBreakRow != null) {
            mentionBreakRow.setAlpha(master
                    ? (isOn("mentionBreak") ? 1f : 1f) : 1f);
        }
    }

    // ================= 轻气泡设计语言 =================

    private static final int LIGHT_CARD_COLOR = Color.rgb(59, 130, 246);
    private static final int LIGHT_BG = Color.rgb(237, 242, 248);
    // v572: 轻气泡设计语言（预览定稿）——浅底、白卡、1px
    // 细线、深字、蓝只做点缀，圆角统一 12，不用色块气泡
    // 式样。以下常量即这套设计语言的色板。
    private static final int L_INK = Color.rgb(15, 23, 42);
    private static final int L_BODY = Color.rgb(51, 65, 85);
    private static final int L_SUB = Color.rgb(100, 116, 139);
    private static final int L_LINE = Color.rgb(226, 232, 240);
    private static final int L_ACCENT = Color.rgb(59, 130, 246);
    private static final int L_ACCENT_BG = Color.rgb(239, 246, 255);
    private static final int L_TRACK = Color.rgb(241, 245, 249);
    // v834: 预览定稿青绿（wei 截图实测取色 #0D9F8A）——
    // 只用于本轮对齐处：常用三开关的开态、静默规则
    // 「全部应用」大药丸（TierPills）选中态、页眉状态
    // 标与分组小标的青字；浅青底 #E6F5F2 同批取色。
    // 其余 chips/分段维持 v833 原样，不跟随。
    // v835: 圈定扩到常用/静默规则两卡的全部开关（见
    // buildSwitch 处注）。v837: 再扩「呼吸灯与面板」
    // 卡——卡内开关（buildSwitch 圈定）、面板颜色分
    // 段 themeSeg 的 accent、本卡八条滑杆（面板五杆 +
    // 细条长度/上下位置/横屏位置）的值标与进度/拇指
    // 着色、呼吸灯色点选中描边（paintLightColorChip
    // 与自定义点，原 L_INK 环）、卡头摘要标（建后覆
    // 写）。本卡之外（提醒/AI/数据与关于）仍维持蓝，
    // 等后续逐卡统一。
    private static final int PILL_TEAL = Color.rgb(13, 159, 138);
    private static final int PILL_TEAL_BG = Color.rgb(230, 245, 242);
    // v834: 大药丸未选底（截图实测浅灰 #EEEEEE）。
    private static final int PILL_GREY = Color.rgb(238, 238, 238);

    /** v572: 轻气泡白卡底（白 + 12 圆角 + 1px 细线描边）。 */
    private GradientDrawable lightCardBg() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setCornerRadius(dp(12));
        g.setStroke(dp(1), L_LINE);
        return g;
    }

    /** 卡头（与安静规则卡同款）：白圆盘单字 + 标题 + 副标题。 */
    private LinearLayout buildColorCardHead(int color, String glyph,
            String title, String sub) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(12), dp(12), dp(12), dp(12));
        TextView icon = new TextView(this);
        icon.setText(glyph);
        icon.setTextSize(15);
        icon.setTextColor(L_ACCENT);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(rounded(L_ACCENT_BG, dp(8)));
        icon.setLayoutParams(new LinearLayout.LayoutParams(
                dp(36), dp(36)));
        head.addView(icon);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(10);
        texts.setLayoutParams(tlp);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15);
        t.setTextColor(L_INK);
        t.setTypeface(t.getTypeface(),
                android.graphics.Typeface.BOLD);
        texts.addView(t);
        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextSize(12);
        s.setTextColor(L_SUB);
        texts.addView(s);
        head.addView(texts);
        return head;
    }

    private LinearLayout newColorCard(int color) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        // v572: 轻气泡下所有卡统一白卡细线（不用色块）。
        card.setBackground(lightCardBg());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(10);
        card.setLayoutParams(clp);
        return card;
    }

    /** 白药丸按钮（卡内同款）：彩字加粗。v572: 轻气泡下
     * 换浅蓝底蓝字（白卡上白药丸看不见）。 */
    private TextView buildWhitePillButton(String text, int color) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(13);
        b.setGravity(Gravity.CENTER);
        // v839: 入参传 PILL_TEAL 时字/底一起换青绿（颜
        // 色统一各卡逐个点名调用）；其余入参维持原蓝
        // 口径一字不变（含清除钮的红入参——历史渲染即
        // 蓝，本版不顺手改）。
        boolean teal = color == PILL_TEAL;
        b.setTextColor(teal ? PILL_TEAL : L_ACCENT);
        b.setTypeface(b.getTypeface(),
                android.graphics.Typeface.BOLD);
        b.setBackground(rounded(teal ? PILL_TEAL_BG
                : L_ACCENT_BG, dp(999)));
        b.setPadding(dp(16), dp(7), dp(16), dp(7));
        return b;
    }


    /** v603: AI 助手独立成卡（wei 定：「ai功能单独
     * 出来」）——不再寄居轻气泡卡，轻气泡组里单独一
     * 张可展开卡；标题去掉「自带 Key」字样（wei
     * 定），Key 仍由用户自己填，落盘走 AiKey 加密
     * （系统密钥库），开启时 Toast 提示本地加密储
     * 存。仅轻气泡模式出现（AI 只分析收纳栈）。 */
    private android.content.BroadcastReceiver aicyPongReceiver;

    private android.content.BroadcastReceiver aicyTestReceiver;
    private boolean aicyTestRunning;

    /** v626: AI 卡「系统 AI」状态检测：向 Aicy 进程发
     * PING，3.5 秒内收到 PONG(ok) 显示已连接，否则提示
     * 连不上与回退行为。 */
    private void pingAiAicyStatus(final TextView status) {
        status.setText("正在检测超级 Aicy…");
        final String pingId = "ui-" + System.currentTimeMillis();
        final boolean[] answered = new boolean[1];
        // v809: Aicy 每个进程各回一份 PONG，短命空进
        // 程的 ok=false 会抢答——窗口内收集，任一
        // ok=true 才算活；ok=false 只记下继续等。
        final boolean[] gotFalse = new boolean[1];
        if (aicyPongReceiver != null) {
            try {
                unregisterReceiver(aicyPongReceiver);
            } catch (Throwable ignored) {
            }
            aicyPongReceiver = null;
        }
        final android.content.BroadcastReceiver receiver =
                new android.content.BroadcastReceiver() {
            @Override
            public void onReceive(android.content.Context context,
                    android.content.Intent intent) {
                if (intent == null || !pingId.equals(
                        intent.getStringExtra("id"))) {
                    return;
                }
                if (!intent.getBooleanExtra("ok", false)) {
                    gotFalse[0] = true;
                    return;
                }
                answered[0] = true;
                status.setText("● 超级 Aicy 已连接");
                try {
                    unregisterReceiver(this);
                } catch (Throwable ignored) {
                }
                if (aicyPongReceiver == this) {
                    aicyPongReceiver = null;
                }
            }
        };
        aicyPongReceiver = receiver;
        try {
            java.lang.reflect.Method m =
                    android.content.Context.class.getMethod(
                            "registerReceiver",
                            android.content.BroadcastReceiver.class,
                            android.content.IntentFilter.class,
                            int.class);
            m.invoke(this, receiver,
                    new android.content.IntentFilter(
                            AicyBorrow.ACTION_AICY_PONG),
                    Integer.valueOf(2));
        } catch (Throwable t) {
            try {
                registerReceiver(receiver,
                        new android.content.IntentFilter(
                                AicyBorrow.ACTION_AICY_PONG));
            } catch (Throwable ignored) {
            }
        }
        try {
            android.content.Intent it =
                    new android.content.Intent(
                            AicyBorrow.ACTION_AICY_PING);
            it.putExtra("id", pingId);
            sendBroadcast(it);
        } catch (Throwable ignored) {
        }
        new android.os.Handler(
                android.os.Looper.getMainLooper()).postDelayed(
                new Runnable() {
                    @Override
                    public void run() {
                        if (!answered[0]) {
                            // v809: 有实例回了 ok=false
                            // = Aicy 在、只是还没截获到
                            // 客户端，与完全没回音分开
                            // 说（此行仅展示、不作任何
                            // 功能的门）。
                            status.setText(gotFalse[0]
                                    ? "○ Aicy 还没准备好（打开一次 Aicy 再试）"
                                    : "○ 暂时连不上 Aicy——请先打开一次超级 Aicy 再回来；分析时会自动回退自带 Key 通道（填过的话）");
                            if (aicyPongReceiver == receiver) {
                                try {
                                    unregisterReceiver(receiver);
                                } catch (Throwable ignored) {
                                }
                                aicyPongReceiver = null;
                            }
                        }
                    }
                }, 3500);
    }

    /** v727: 系统 AI 连通测试（wei 定，与自带 Key 侧
     * 「测试连接」对称）：经现有 ACTION_AICY_ASK
     * 协议发一条最小真实请求（user=ping、快速模式），
     * 等 ACTION_AICY_REPLY，上限 30 秒。结果 Toast
     * 明示 + FileLog 一行；不落盘、不改设置，等待
     * 期间按钮置灰防连点。
     * v809: 不再先 PING 定生死——PONG 会被没客户
     * 端的短命进程 ok=false 抢答毒掉（深查实证），
     * 直接发真 ASK 探活，问本身就是探活；REPLY
     * 收到 err=no-client 同样不定案，在 30 秒窗
     * 口内继续等同 id 的真回包。状态行 ping 仅
     * 展示、不作门（见 pingAiAicyStatus）。 */
    private void testAicyConnection(final TextView btn) {
        if (aicyTestRunning) {
            return;
        }
        aicyTestRunning = true;
        btn.setEnabled(false);
        final CharSequence btnText = btn.getText();
        btn.setText("测试中…");
        android.widget.Toast.makeText(this, "正在测试连接…",
                android.widget.Toast.LENGTH_SHORT).show();
        final String askId = "uitest-ask-"
                + System.currentTimeMillis();
        // 0 等 REPLY，2 已收尾
        final int[] phase = new int[1];
        final long askT0 = System.currentTimeMillis();
        // v809: 窗口内见过 no-client 抢答（超时文案
        // 据此区分「没客户端」与「纯超时」）。
        final boolean[] sawNoClient = new boolean[1];
        final android.os.Handler handler = new android.os.Handler(
                android.os.Looper.getMainLooper());
        final android.content.BroadcastReceiver receiver =
                new android.content.BroadcastReceiver() {
            @Override
            public void onReceive(android.content.Context context,
                    android.content.Intent intent) {
                if (intent == null) {
                    return;
                }
                final android.content.BroadcastReceiver me =
                        this;
                String action = intent.getAction();
                if (AicyBorrow.ACTION_AICY_REPLY
                        .equals(action)) {
                    if (phase[0] != 0 || !askId.equals(
                            intent.getStringExtra("id"))) {
                        return;
                    }
                    String text = intent.getStringExtra("text");
                    String err = intent.getStringExtra("err");
                    if (text == null
                            && "no-client".equals(err)) {
                        // v809: 空实例抢答不定案，
                        // 继续等真回包（借道侧 v809
                        // 起已闭嘴，此为兜底）。
                        sawNoClient[0] = true;
                        return;
                    }
                    long ms = System.currentTimeMillis()
                            - askT0;
                    if (text != null) {
                        String snip = text
                                .replaceAll("\\s+", " ").trim();
                        snip = snip.isEmpty() ? "（回复为空）"
                                : (snip.length() > 30
                                        ? snip.substring(0, 30)
                                                + "…"
                                        : snip);
                        finishAicyTest(btn, btnText, phase,
                                me,
                                "连接成功（" + ms
                                        + " ms）：模型回复「"
                                        + snip + "」",
                                "Aicy test ok ms=" + ms);
                    } else {
                        String e = err == null ? "未知错误" : err;
                        String eShort = e.length() > 60
                                ? e.substring(0, 60) + "…" : e;
                        finishAicyTest(btn, btnText, phase,
                                me,
                                "连接失败：" + eShort,
                                "Aicy test fail " + e);
                    }
                }
            }
        };
        aicyTestReceiver = receiver;
        android.content.IntentFilter testFilter =
                new android.content.IntentFilter(
                        AicyBorrow.ACTION_AICY_REPLY);
        try {
            java.lang.reflect.Method m =
                    android.content.Context.class.getMethod(
                            "registerReceiver",
                            android.content.BroadcastReceiver.class,
                            android.content.IntentFilter.class,
                            int.class);
            m.invoke(this, receiver, testFilter,
                    Integer.valueOf(2));
        } catch (Throwable t) {
            try {
                registerReceiver(receiver, testFilter);
            } catch (Throwable ignored) {
            }
        }
        // v809: 直接发真 ASK 探活（user=ping、快速
        // 模式），不再先过 PING。
        try {
            android.content.Intent it =
                    new android.content.Intent(
                            AicyBorrow.ACTION_AICY_ASK);
            it.putExtra("id", askId);
            it.putExtra("system", "你是一个有帮助的 AI 助手。");
            it.putExtra("user", "ping");
            it.putExtra("fast", true);
            sendBroadcast(it);
        } catch (Throwable t) {
            finishAicyTest(btn, btnText, phase, receiver,
                    "连接失败：" + t.getClass().getSimpleName()
                            + "：" + t.getMessage(),
                    "Aicy test fail send-ask " + t);
            return;
        }
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (phase[0] == 0) {
                    finishAicyTest(btn, btnText, phase, receiver,
                            sawNoClient[0]
                                    ? "连接失败：no-client"
                                            + "（Aicy 还没截获到模型"
                                            + "客户端，打开一次超级"
                                            + " Aicy 再试）"
                                    : "连接失败：模型请求超时"
                                            + "（确认超级 Aicy 在跑、"
                                            + "模块作用域勾了它）",
                            sawNoClient[0]
                                    ? "Aicy test fail only-no-client"
                                    : "Aicy test fail ask-timeout");
                }
            }
        }, 30000);
    }

    /** v727: 系统 AI 连通测试收尾——注销接收器、恢复
     * 按钮、打日志、弹结果（只执行一次）。 */
    private void finishAicyTest(TextView btn,
            CharSequence btnText, int[] phase,
            android.content.BroadcastReceiver receiver,
            String toast, String log) {
        if (phase[0] == 2) {
            return;
        }
        phase[0] = 2;
        FileLog.i(log);
        try {
            unregisterReceiver(receiver);
        } catch (Throwable ignored) {
        }
        if (aicyTestReceiver == receiver) {
            aicyTestReceiver = null;
        }
        aicyTestRunning = false;
        btn.setEnabled(true);
        btn.setText(btnText);
        android.widget.Toast.makeText(this, toast,
                android.widget.Toast.LENGTH_LONG).show();
    }

    /** v612: AI 风险告知书（wei 定：每次打开 AI 助
     * 手开关都弹、强制阅读 10 秒、同意才真开）。同
     * 意按钮带倒计时，10 秒内点不动；取消/点外面关
     * 掉 = 不开启。同意后置一次性放行标记并回拨开
     * 关，走正常开启流程。 */
    private void showAiRiskDialog(final View switchView) {
        final android.app.Dialog dlg =
                new android.app.Dialog(this);
        dlg.requestWindowFeature(
                android.view.Window.FEATURE_NO_TITLE);
        android.widget.LinearLayout box =
                new android.widget.LinearLayout(this);
        box.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(18), dp(20), dp(16));
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(16));
        box.setBackground(bg);
        TextView title = new TextView(this);
        title.setText("开启 AI 助手前请先阅读");
        title.setTextSize(16);
        title.setTextColor(L_INK);
        title.getPaint().setFakeBoldText(true);
        box.addView(title);
        TextView sub = new TextView(this);
        sub.setText("风险告知与免责声明 · 每次开启都会展示");
        sub.setTextSize(12);
        sub.setTextColor(L_SUB);
        android.widget.LinearLayout.LayoutParams subLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(3);
        sub.setLayoutParams(subLp);
        box.addView(sub);
        android.widget.ScrollView scroll =
                new android.widget.ScrollView(this);
        TextView body = new TextView(this);
        boolean aiRiskAicy = "aicy".equals(
                getSharedPreferences("flymebobo_ai",
                        MODE_PRIVATE).getString(
                        "aiChannel", "aicy"));
        String aiRiskBody = "一、数据会离开你的手机\n"
                + "开启后，被收纳通知的标题和正文会发送到你填写的 AI 服务商（默认 DeepSeek）处理，用于生成摘要、标签和信息卡核对；开启早报 / 昨日回顾的 AI 写作后，昨天的通知流水（标题与正文）也会发送给它整理成回顾，范围与剔除规则同上；开启待办提取 / 主动提醒后，通知流水与记忆本内容也会发送给它摘待办、挑提醒。通知可能包含聊天内容、账单金额、行程信息等个人内容；发送后受服务商隐私政策约束，其留存与使用本模块无法控制。另外，通知的标题与正文会在本机留存一份按日流水（仅本机保存，7 天自动清除），用于昨日回顾的本地统计。\n\n"
                + "二、这些内容永远不会发送\n"
                + "验证码、校验码类通知，以及带验证码 / 取件码的条目，永不发送给 AI。\n\n"
                + "三、Key 与费用\n"
                + "API Key 只加密储存在本机（系统密钥库托管），不会上传到模块作者的任何服务器。调用 AI 服务产生的费用由你与服务商结算；Key 请妥善保管、勿泄露，保管责任在你本人。\n\n"
                + "四、结果仅供参考（免责）\n"
                + "AI 生成的摘要、标签（含「疑似诈骗」判断）、信息核对结果、早报与昨日回顾的文案，以及记忆本里记下的内容，都由大模型自动生成，可能出现错误、遗漏、记错或误判，仅供参考，不能作为付款、拦截、出行等决定的唯一依据。因依赖 AI 结果产生的任何损失，本模块与作者不承担责任。\n\n"
                + "五、记忆本与位置（开启对应功能后）\n"
                + "开启「记忆本」后，模块会在本机（App 私有目录）保存一份由 AI 从通知流水里整理的记忆，包括没办完的事、你的习惯、日常安排，以及家和常去的地方；它只存本机，不会上载到模块作者的服务器，你可以在「查看记忆本」里随时查看、删除或清空。但请注意：每次更新记忆、或用记忆写早报和回顾时，记忆本的现有内容会随请求一起发送给上面所说的 AI 服务处理。\n"
                + "开启定位权限后，模块只会偶尔（间隔数小时）读取一次大概位置（粗定位、约百米级）来学习家和常去的地方，采样记录只存本机，不做实时定位、不记录行动轨迹；学到的地名（区县级）会进入记忆本，并按上一段所述随请求发送。\n\n"
                + "六、随时可以关闭\n"
                + "关闭 AI 助手总开关后立即停止一切发送；关掉「记忆本」开关后不再更新记忆，撤销定位权限后不再采样位置。点「我已阅读并同意」即视为你已理解并接受以上内容。";
        if (aiRiskAicy) {
            aiRiskBody = aiRiskBody.replace(
                    "发送到你填写的 AI 服务商（默认 DeepSeek）处理",
                    "经魅族超级 Aicy 的服务处理");
            int s3 = aiRiskBody.indexOf("三、Key 与费用");
            int s4 = aiRiskBody.indexOf("四、结果仅供参考");
            if (s3 >= 0 && s4 > s3) {
                aiRiskBody = aiRiskBody.substring(0, s3)
                        + "三、通道与费用\n系统 AI 通道借用 Aicy 的免费档，不需要 API Key、不产生接口费用；若切换到自带 Key 通道，Key 只加密储存在本机（系统密钥库托管），调用费用由你与服务商结算，保管责任在你本人。\n\n"
                        + aiRiskBody.substring(s4);
            }
        }
        body.setText(aiRiskBody);
        body.setTextSize(13.5f);
        body.setTextColor(L_BODY);
        body.setLineSpacing(dp(3), 1f);
        scroll.addView(body);
        android.widget.LinearLayout.LayoutParams scrollLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(280));
        scrollLp.topMargin = dp(10);
        scroll.setLayoutParams(scrollLp);
        box.addView(scroll);
        android.widget.LinearLayout row =
                new android.widget.LinearLayout(this);
        row.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        android.widget.LinearLayout.LayoutParams rowLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(14);
        row.setLayoutParams(rowLp);
        android.widget.Button cancel =
                new android.widget.Button(this);
        cancel.setText("取消");
        cancel.setTextSize(14);
        cancel.setTextColor(L_SUB);
        cancel.setBackground(null);
        android.widget.LinearLayout.LayoutParams cLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        cancel.setLayoutParams(cLp);
        row.addView(cancel);
        final android.widget.Button agree =
                new android.widget.Button(this);
        agree.setText("我已阅读并同意（10）");
        agree.setTextSize(14);
        agree.setEnabled(false);
        agree.setTextColor(Color.rgb(148, 163, 184));
        android.graphics.drawable.GradientDrawable aBg =
                new android.graphics.drawable.GradientDrawable();
        aBg.setColor(Color.rgb(226, 232, 240));
        aBg.setCornerRadius(dp(10));
        agree.setBackground(aBg);
        android.widget.LinearLayout.LayoutParams aLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        2f);
        agree.setLayoutParams(aLp);
        row.addView(agree);
        box.addView(row);
        dlg.setContentView(box);
        android.view.Window win = dlg.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(
                    new android.graphics.drawable
                            .ColorDrawable(
                                    Color.TRANSPARENT));
            android.view.WindowManager.LayoutParams wlp =
                    win.getAttributes();
            wlp.width = (int) (getResources()
                    .getDisplayMetrics().widthPixels * 0.88);
            win.setAttributes(wlp);
        }
        final android.os.Handler h = new android.os.Handler(
                android.os.Looper.getMainLooper());
        final int[] left = new int[]{10};
        final Runnable[] tick = new Runnable[1];
        tick[0] = new Runnable() {
            @Override
            public void run() {
                left[0]--;
                if (left[0] <= 0) {
                    agree.setEnabled(true);
                    agree.setText("我已阅读并同意");
                    agree.setTextColor(Color.WHITE);
                    android.graphics.drawable.GradientDrawable on =
                            new android.graphics.drawable
                                    .GradientDrawable();
                    on.setColor(L_ACCENT);
                    on.setCornerRadius(dp(10));
                    agree.setBackground(on);
                } else {
                    agree.setText(
                            "我已阅读并同意（" + left[0] + "）");
                    h.postDelayed(tick[0], 1000);
                }
            }
        };
        h.postDelayed(tick[0], 1000);
        dlg.setOnDismissListener(
                new android.content.DialogInterface
                        .OnDismissListener() {
                    @Override
                    public void onDismiss(
                            android.content.DialogInterface d) {
                        h.removeCallbacks(tick[0]);
                    }
                });
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
            }
        });
        agree.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                aiRiskAgreed = true;
                dlg.dismiss();
                switchView.performClick();
                aiRiskAgreed = false;
            }
        });
        dlg.show();
    }

    private View buildAiCard() {
        LinearLayout card = newColorCard(
                Color.rgb(37, 99, 235));
        // v833: 卡头按预览定稿——无图标砖，副文案换预
        // 览句，右侧带通道标（随通道切换刷新，见
        // refreshAiChannel）。
        aiHeadChannel = new TextView(this);
        TextView[] aiChevOut = new TextView[1];
        LinearLayout head = flatCardHead("AI 管家",
                "摘要、打标、早报回顾、记忆本，都归这一张卡",
                aiHeadChannel, aiChevOut);
        card.addView(head);
        // v839: 卡头通道标换青绿——flatCardHead 与外观
        // 卡共用（内部仍涂主题蓝），只在本卡建完后覆写
        // 本卡这一颗（同 v837 外观卡摘要标口径）。
        aiHeadChannel.setTextColor(PILL_TEAL);
        final TextView chev = aiChevOut[0];
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(2), dp(16), dp(12));
        body.setVisibility(View.GONE);
        card.addView(body);
        aiBody = body;
        aiChev = chev;
        final boolean[] expanded = new boolean[]{false};
        body.setTag(expanded);
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                expanded[0] = !expanded[0];
                body.setVisibility(expanded[0]
                        ? View.VISIBLE : View.GONE);
                setChevronExpanded(chev, expanded[0]);
            }
        });
        // v603: 原 v600 节内容原样搬入（开关/输入框/
        // 保存/联动都不动），只改归属与 Key 的落盘形
        // 式（见下 AiKey 加密）。

        body.addView(buildSubSwitch(new Feature(
                "aiEnabled", "AI 助手",
                "收纳摘要与语义打标，默认关；开启后通知标题与正文会发送给 AI 服务",
                "", Color.rgb(37, 99, 235), "AI", false,
                null)));
        lightAiSubViews.clear();
        // v704: 气泡显示三档移到 AI 助手开关正下方
        // （wei 定）；改两行排——标签一行、药丸一行：
        // v701 挤一行时标签加三药丸超宽、显示不全。
        LinearLayout aiShowBox = new LinearLayout(this);
        aiShowBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams aiShowBoxLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiShowBoxLp.topMargin = dp(10);
        aiShowBox.setLayoutParams(aiShowBoxLp);
        TextView aiShowLabel = new TextView(this);
        aiShowLabel.setText("气泡显示");
        aiShowLabel.setTextSize(14);
        aiShowLabel.setTextColor(L_INK);
        aiShowBox.addView(aiShowLabel);
        LinearLayout aiShowRow = new LinearLayout(this);
        aiShowRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams aiShowRowLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiShowRowLp.topMargin = dp(6);
        aiShowRow.setLayoutParams(aiShowRowLp);
        aiShowChips.clear();
        aiShowRow.addView(buildAiShowChip(
                "always", "一直显示"));
        aiShowRow.addView(buildAiShowChip("few", "闪几下"));
        aiShowRow.addView(buildAiShowChip(
                "never", "不显示"));
        aiShowBox.addView(aiShowRow);
        lightAiSubViews.put("aiSummaryShow", aiShowBox);
        body.addView(aiShowBox);
        refreshAiShowChips();
        View aiSumRow = buildSubSwitch(new Feature(
                "aiSummary", "AI 摘要",
                "面板顶部一句话总结收纳里的通知",
                "", Color.rgb(37, 99, 235), "摘", true, null));
        lightAiSubViews.put("aiSummary", aiSumRow);
        body.addView(aiSumRow);
        body.addView(hairline());
        // v738: 今日一句独立开关（wei 定：放 AI 摘
        // 要卡里、紧挨摘要开关；与摘要分开关——关
        // 掉不生成、不显示、不刷新、不弹通知，摘要
        // 本体照常；展示三档与形象仍跟摘要共用）。
        // v788: 摘要/心语闪「跟随场景模式」（wei 定，
        // 默认开）——一颗开关同管摘要闪与心语闪（心
        // 语闪 v787 已并入摘要通道）：开 = 场景里不
        // 在边缘闪，关 = 照常闪。键 aiFlashSceneFollow，
        // 门在 BubbleWindow 的摘要闪入口。
        // v832: 今日心语 / 跟随场景模式两行曾随板块
        // 重排搬去「提醒」卡；v839 又按 wei 令迁回本
        // 卡——构建点在下方摘要快速模式之后（成对相
        // 邻），登记 lightAiSubViews 与 refreshAi
        // Linkage 置灰照旧。
        // v787: v770 的刷新间隔 chips 整行已删（wei
        // 定：今日心语刷新纯粹随机）。v798: 间隔读
        // 取的整条死链（字段/解析/镜像键/广播对齐）
        // 一并摘除，排期只剩随机 1–200 分钟。
        // v637: 快速模式归摘要/打标（wei 纠正：快速开
        // 关是给这两个的，早报/回顾不需要）。
        // v721: wei 定——摘要/打标快速模式默认开。
        View aiSumFastRow = buildSubSwitch(new Feature(
                "aiSummaryFast", "摘要快速模式",
                "关掉思考过程，摘要出得更快",
                "", Color.rgb(37, 99, 235), "速", true,
                null));
        lightAiSubViews.put("aiSummaryFast", aiSumFastRow);
        body.addView(aiSumFastRow);
        body.addView(hairline());
        // v839: 今日心语 / 跟随场景模式自「提醒」卡迁
        // 回（wei 令：最后两个移动到 AI）——紧跟摘要
        // 相关行之后、成对相邻；定义与登记同 v833 在
        // 提醒卡时一字未动，置灰联动照旧；开关着色随
        // 本版 AI 卡统一一并换青绿（buildSwitch 按键
        // 名圈定）。
        View aiTodayRow = buildSubSwitch(new Feature(
                "aiTodayLine", "今日心语",
                "没事时在边缘闪一句叮咛或新鲜事",
                "", Color.rgb(37, 99, 235), "语", true,
                null));
        lightAiSubViews.put("aiTodayLine", aiTodayRow);
        body.addView(aiTodayRow);
        body.addView(hairline());
        View aiSceneFollowRow = buildSubSwitch(new Feature(
                "aiFlashSceneFollow", "跟随场景模式",
                "场景中摘要和心语不闪，开着更安静",
                "", Color.rgb(37, 99, 235), "景", true,
                null));
        lightAiSubViews.put("aiFlashSceneFollow",
                aiSceneFollowRow);
        body.addView(aiSceneFollowRow);
        // v662: 「提示词」入口（wei 预览定版）——点开
        // 提示词页，所有 AI 项目的提示词在一页里改；
        // v660 的内嵌摘要框收进该页，不再单放。
        TextView promptsBtn = buildWhitePillButton(
                "提示词 ›", PILL_TEAL);
        LinearLayout.LayoutParams promptsBtnLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        promptsBtnLp.topMargin = dp(8);
        promptsBtn.setLayoutParams(promptsBtnLp);
        promptsBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new android.content
                                .Intent(MainActivity.this,
                                PromptSettingsActivity.class));
                    }
                });
        body.addView(promptsBtn);
        lightAiSubViews.put("aiPrompts", promptsBtn);
        View aiTagRow = buildSubSwitch(new Feature(
                "aiTags", "语义打标",
                "给收纳通知打疑似诈骗 / 促销 / 重要标签",
                "", Color.rgb(37, 99, 235), "标", true, null));
        lightAiSubViews.put("aiTags", aiTagRow);
        body.addView(aiTagRow);
        body.addView(hairline());
        View aiTagFastRow = buildSubSwitch(new Feature(
                "aiTagsFast", "打标快速模式",
                "关掉思考过程，打标出得更快",
                "", Color.rgb(37, 99, 235), "速", true,
                null));
        lightAiSubViews.put("aiTagsFast", aiTagFastRow);
        body.addView(aiTagFastRow);
        // v634: 昨日回顾 + 早报的 AI 开关（wei 定：
        // 都放 AI 卡里；用 AI 时走当前选的通道，不挑
        // 免费档；两个各有自己的快速模式开关，默认
        // 关——让它慢慢想，像 Kai 一样用心写）。
        TextView digestLabel = new TextView(this);
        digestLabel.setText("AI 管家");
        digestLabel.setTextSize(13);
        digestLabel.setTextColor(L_INK);
        digestLabel.setTypeface(digestLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams dglp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        dglp.topMargin = dp(14);
        digestLabel.setLayoutParams(dglp);
        body.addView(digestLabel);
        View digestAiRow = buildSubSwitch(new Feature(
                "digestAi", "昨日回顾用 AI 写",
                "让 AI 读昨天的通知，像朋友一样写成一段回顾",
                "", Color.rgb(37, 99, 235), "顾", true,
                null));
        lightAiSubViews.put("digestAi", digestAiRow);
        body.addView(digestAiRow);
        body.addView(hairline());
        View morningAiRow = buildSubSwitch(new Feature(
                "morningAi", "早报用 AI 写",
                "天气数据不变，AI 把早报正文写成人话",
                "", Color.rgb(37, 99, 235), "报", true,
                null));
        lightAiSubViews.put("morningAi", morningAiRow);
        body.addView(morningAiRow);
        body.addView(hairline());
        // v635: 记忆本（wei 预览定版 + 扩围：记习惯、
        // 位置、家、日常）——开关 + 查看入口。
        View memRow = buildSubSwitch(new Feature(
                "aiMemory", "记忆本",
                "让它记住没了结的事、习惯、家和日常，写早报和回顾时带上",
                "", Color.rgb(37, 99, 235), "忆", true,
                null));
        lightAiSubViews.put("aiMemory", memRow);
        body.addView(memRow);
        TextView memBtn = buildWhitePillButton(
                "查看记忆本", PILL_TEAL);
        LinearLayout.LayoutParams memBtnLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        memBtnLp.topMargin = dp(8);
        memBtn.setLayoutParams(memBtnLp);
        memBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(
                                MainActivity.this,
                                MemoryActivity.class));
                    }
                });
        body.addView(memBtn);
        View nudgeRow = buildSubSwitch(new Feature(
                "aiNudge", "主动提醒",
                "傍晚时从没了结的事里挑一件，主动闪你一下",
                "", Color.rgb(37, 99, 235), "提", true,
                null));
        lightAiSubViews.put("aiNudge", nudgeRow);
        body.addView(nudgeRow);
        body.addView(hairline());
        View todoRow = buildSubSwitch(new Feature(
                "aiTodo", "待办提取",
                "从昨天的通知里摘出要办的事，记进记忆本盯着",
                "", Color.rgb(37, 99, 235), "办", true,
                null));
        lightAiSubViews.put("aiTodo", todoRow);
        body.addView(todoRow);
        body.addView(hairline());
        View weeklyRow = buildSubSwitch(new Feature(
                "aiWeekly", "每周回顾",
                "周一早报里附一段上周小结，AI 像朋友一样写",
                "", Color.rgb(37, 99, 235), "周", true,
                null));
        lightAiSubViews.put("aiWeekly", weeklyRow);
        body.addView(weeklyRow);
        // v609: 网络歌词兜底已按 wei 的话移去音乐
        // 卡片那边（FEATURES 表 parent=music），AI
        // 卡里不再放这一行。
        // v626: AI 通道切换（预览已过 wei 点头）：自带 Key /
        // 系统 AI（Aicy 借道·免费）。选中即落盘；系统 AI 时
        // 隐藏 Key 相关控件（byokViews 收集），显示状态框。
        final android.content.SharedPreferences aiPrefsCh =
                getSharedPreferences("flymebobo_ai",
                        MODE_PRIVATE);
        final java.util.List<View> byokViews =
                new java.util.ArrayList<>();
        TextView aiChannelLabel = new TextView(this);
        aiChannelLabel.setText("AI 通道");
        aiChannelLabel.setTextSize(13);
        aiChannelLabel.setTextColor(L_SUB);
        android.widget.LinearLayout.LayoutParams aiChLabelLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiChLabelLp.topMargin = dp(12);
        aiChannelLabel.setLayoutParams(aiChLabelLp);
        body.addView(aiChannelLabel);
        android.widget.LinearLayout aiSeg =
                new android.widget.LinearLayout(this);
        aiSeg.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        // v834: 上一稿的独立药丸渲染已回滚——恢复 v833
        // 的共用轨道 + 白丸选中（着色见 refreshAiChannel）。
        aiSeg.setBackground(rounded(
                Color.rgb(238, 240, 243), dp(999)));
        aiSeg.setPadding(dp(3), dp(3), dp(3), dp(3));
        android.widget.LinearLayout.LayoutParams aiSegLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiSegLp.topMargin = dp(6);
        aiSeg.setLayoutParams(aiSegLp);
        final TextView aiSegByok = new TextView(this);
        aiSegByok.setText("自带 Key");
        aiSegByok.setGravity(android.view.Gravity.CENTER);
        aiSegByok.setTextSize(13.5f);
        aiSegByok.setPadding(0, dp(7), 0, dp(7));
        aiSeg.addView(aiSegByok,
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        final TextView aiSegAicy = new TextView(this);
        aiSegAicy.setText("系统 AI · 免费");
        aiSegAicy.setGravity(android.view.Gravity.CENTER);
        aiSegAicy.setTextSize(13.5f);
        aiSegAicy.setPadding(0, dp(7), 0, dp(7));
        aiSeg.addView(aiSegAicy,
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        body.addView(aiSeg);
        final android.widget.LinearLayout aiAicyBox =
                new android.widget.LinearLayout(this);
        aiAicyBox.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        aiAicyBox.setBackground(rounded(
                PILL_TEAL_BG, dp(12)));
        aiAicyBox.setPadding(dp(12), dp(10), dp(12), dp(10));
        android.widget.LinearLayout.LayoutParams aiBoxLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiBoxLp.topMargin = dp(10);
        aiAicyBox.setLayoutParams(aiBoxLp);
        final TextView aiAicyStatus = new TextView(this);
        aiAicyStatus.setText("正在检测超级 Aicy…");
        aiAicyStatus.setTextSize(14);
        aiAicyStatus.setTextColor(L_INK);
        aiAicyBox.addView(aiAicyStatus);
        TextView aiAicyNote = new TextView(this);
        // v727: 文案定稿（wei 亲定）：借道走的是老
        // Aicy 遗留的免费 DeepSeek 线、不分档，说明
        // 行只留这一句，赘述删掉。
        aiAicyNote.setText("借用 Aicy 遗留免费通道，不涉及收费项目。");
        aiAicyNote.setTextSize(12.5f);
        aiAicyNote.setTextColor(L_SUB);
        aiAicyBox.addView(aiAicyNote);
        // v727: 风险提示小字（wei 要求加在说明行下方，
        // 样式同说明行次级灰字；wei 后续给原词再替换）。
        TextView aiAicyRisk = new TextView(this);
        aiAicyRisk.setText("本通道为借用通道，分析结果可能不准确，仅供参考。");
        aiAicyRisk.setTextSize(12.5f);
        aiAicyRisk.setTextColor(L_SUB);
        aiAicyBox.addView(aiAicyRisk);
        body.addView(aiAicyBox);
        // v727: 系统 AI 侧「测试连接」（wei 定，与自带
        // Key 侧对称）：先 ping 借道、再发最小真实请求
        // 验模型回话。不进 byokViews、不随通道显隐——
        // 通道选哪边都能测系统 AI 这套；不落盘不改设置。
        final TextView aiAicyTest = buildWhitePillButton(
                "测试连接", PILL_TEAL);
        LinearLayout.LayoutParams aiAicyTestLp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        aiAicyTestLp.setMargins(0, dp(10), 0, 0);
        body.addView(aiAicyTest, aiAicyTestLp);
        aiAicyTest.setOnClickListener(
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                testAicyConnection(aiAicyTest);
            }
        });
        // v725: 模型档位节已删除（见类头字段处注）。
        final Runnable refreshAiChannel = new Runnable() {
            @Override
            public void run() {
                boolean aicy = "aicy".equals(aiPrefsCh.getString(
                        "aiChannel", "aicy"));
                // v834: 药丸着色已回滚——恢复 v833 白丸
                // 选中（选中白底深字加粗、未选无底灰字）。
                aiSegByok.setBackground(aicy ? null
                        : rounded(Color.WHITE, dp(999)));
                // v839: 选中字色换青绿（与 SegControl 青
                // 绿 accent 口径同：白丸 + 青绿加粗字）。
                aiSegByok.setTextColor(aicy ? L_SUB
                        : PILL_TEAL);
                aiSegByok.getPaint().setFakeBoldText(!aicy);
                aiSegAicy.setBackground(aicy
                        ? rounded(Color.WHITE, dp(999)) : null);
                aiSegAicy.setTextColor(aicy ? PILL_TEAL
                        : L_SUB);
                aiSegAicy.getPaint().setFakeBoldText(aicy);
                for (View v : byokViews) {
                    v.setVisibility(aicy ? View.GONE
                            : View.VISIBLE);
                }
                aiAicyBox.setVisibility(aicy ? View.VISIBLE
                        : View.GONE);
                // v833: 卡头通道标同步。
                if (aiHeadChannel != null) {
                    aiHeadChannel.setText(aicy
                            ? "系统 AI · 免费" : "自带 Key");
                }
            }
        };
        View.OnClickListener aiSegClick =
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                aiPrefsCh.edit().putString("aiChannel",
                        v == aiSegAicy ? "aicy" : "byok")
                        .apply();
                refreshAiChannel.run();
                if (v == aiSegAicy) {
                    pingAiAicyStatus(aiAicyStatus);
                }
            }
        };
        aiSegByok.setOnClickListener(aiSegClick);
        aiSegAicy.setOnClickListener(aiSegClick);
        final android.content.SharedPreferences aiPrefs =
                getSharedPreferences("flymebobo_ai",
                        MODE_PRIVATE);
        final EditText aiKeyIn = new EditText(this);
        aiKeyIn.setHint("DeepSeek API Key（必填）");
        aiKeyIn.setText(AiKey.decrypt(
                aiPrefs.getString("aiKey", "")));
        aiKeyIn.setTextSize(13);
        aiKeyIn.setTextColor(L_INK);
        aiKeyIn.setHintTextColor(L_SUB);
        aiKeyIn.setSingleLine(true);
        aiKeyIn.setInputType(android.text.InputType
                .TYPE_CLASS_TEXT
                | android.text.InputType
                        .TYPE_TEXT_VARIATION_PASSWORD);
        body.addView(aiKeyIn);
        byokViews.add(aiKeyIn);
        // v614: wei 的硅基流动邀请链接（他本人提供）：
        // 没 Key 的用户点此注册，双方都有免费额度。
        TextView aiInvite = new TextView(this);
        aiInvite.setText("没有 Key？用邀请链接注册硅基流动，双方都有免费额度 ›");
        aiInvite.setTextSize(12.5f);
        aiInvite.setTextColor(PILL_TEAL);
        aiInvite.getPaint().setUnderlineText(true);
        aiInvite.setPadding(0, dp(2), 0, dp(6));
        aiInvite.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(
                                    "https://cloud.siliconflow.cn/i/9B788WmL")));
                } catch (Throwable ignored) {
                }
            }
        });
        body.addView(aiInvite);
        byokViews.add(aiInvite);
        final EditText aiBaseIn = new EditText(this);
        aiBaseIn.setHint("接口地址");
        aiBaseIn.setText(aiPrefs.getString("aiBase",
                "https://api.deepseek.com"));
        aiBaseIn.setTextSize(13);
        aiBaseIn.setTextColor(L_INK);
        aiBaseIn.setHintTextColor(L_SUB);
        aiBaseIn.setSingleLine(true);
        body.addView(aiBaseIn);
        byokViews.add(aiBaseIn);
        final EditText aiModelIn = new EditText(this);
        aiModelIn.setHint("摘要模型（大而稳）");
        aiModelIn.setText(aiPrefs.getString("aiModel",
                "deepseek-chat"));
        aiModelIn.setTextSize(13);
        aiModelIn.setTextColor(L_INK);
        aiModelIn.setHintTextColor(L_SUB);
        aiModelIn.setSingleLine(true);
        body.addView(aiModelIn);
        byokViews.add(aiModelIn);
        // v614: 打标单独一个小模型（wei 定：打标求快、
        // 摘要求稳）；留空 = 跟随摘要模型。
        final EditText aiModelFastIn = new EditText(this);
        aiModelFastIn.setHint("打标模型（小而快，可留空）");
        aiModelFastIn.setText(aiPrefs.getString("aiModelFast",
                ""));
        aiModelFastIn.setTextSize(13);
        aiModelFastIn.setTextColor(L_INK);
        aiModelFastIn.setHintTextColor(L_SUB);
        aiModelFastIn.setSingleLine(true);
        body.addView(aiModelFastIn);
        byokViews.add(aiModelFastIn);
        // v795: 手动识别单独一个模型（wei 定）：能
        // 选能识图的视觉/多模态模型；留空 = 跟随摘
        // 要模型。只管自带 Key 通道。
        // v806: 文字链改走借道优先 + 摘要路线回退
        // （wei 09:10/09:11 定），不再读这个字
        // 段——它自此只服务图片识别（识图），文
        // 案改图片专用口径（字段名 aiManualModel
        // 是内部键，不动）。
        final EditText aiManualModelIn = new EditText(this);
        aiManualModelIn.setHint("图片识别模型（能识图，可留空）");
        aiManualModelIn.setText(aiPrefs.getString(
                "aiManualModel", ""));
        aiManualModelIn.setTextSize(13);
        aiManualModelIn.setTextColor(L_INK);
        aiManualModelIn.setHintTextColor(L_SUB);
        aiManualModelIn.setSingleLine(true);
        body.addView(aiManualModelIn);
        byokViews.add(aiManualModelIn);
        // v614: 模型自动识别（wei 提）——拿地址+Key 拉
        // /models 列表点选，免手打模型名。
        // v623: 三个按钮改全宽竖排（wei 两次截图报「选摘要/
        // 选打标/保存」三钮视觉重叠——横排两钮与保存钮在
        // 滚动截图里贴成一片；竖排 + 明确间距后任何情况下
        // 都不可能再叠）。功能与点击逻辑不变。
        TextView aiPickSummary = buildWhitePillButton(
                "选摘要模型", PILL_TEAL);
        LinearLayout.LayoutParams aiPickLp1 =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        aiPickLp1.setMargins(0, dp(10), 0, 0);
        body.addView(aiPickSummary, aiPickLp1);
        byokViews.add(aiPickSummary);
        TextView aiPickFast = buildWhitePillButton(
                "选打标模型", PILL_TEAL);
        LinearLayout.LayoutParams aiPickLp2 =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        aiPickLp2.setMargins(0, dp(10), 0, 0);
        body.addView(aiPickFast, aiPickLp2);
        byokViews.add(aiPickFast);
        // v795: 选手动识别模型（与上面两个选模型同款
        // 交互：拉 /models 列表点选、也可手填）。
        // v806: 此模型只服务图片识别，按钮文案同步。
        TextView aiPickManual = buildWhitePillButton(
                "选图片识别模型", PILL_TEAL);
        LinearLayout.LayoutParams aiPickLp3 =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        aiPickLp3.setMargins(0, dp(10), 0, 0);
        body.addView(aiPickManual, aiPickLp3);
        byokViews.add(aiPickManual);
        // v805: 手动识别四行（wei 定：从轻气泡卡搬
        // 进 AI 卡——它本来就是 AI 功能；再拆成文
        // 字/图片两个入口、各带一个快速思考开关，
        // 四开关默认全开）。文字入口沿用老 pref
        // manualRecognize（老用户已存值直接继
        // 承），管识屏「识别」/分享/长按图标三入
        // 口；图片入口新 pref manualRecognize
        // Image，只管识图键。快速行从属各自入口
        // 行：入口关 → 快速行置灰（refreshManual
        // Linkage）。四行不进 byokViews（借道通
        // 道下也要能拨）。
        TextView manualLabel = new TextView(this);
        manualLabel.setText("手动识别");
        manualLabel.setTextSize(13);
        manualLabel.setTextColor(L_INK);
        manualLabel.setTypeface(manualLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams mllp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        mllp.topMargin = dp(14);
        manualLabel.setLayoutParams(mllp);
        body.addView(manualLabel);
        manualTextRow = buildSubSwitch(new Feature(
                "manualRecognize", "文字识别",
                "识屏选字菜单里点「识别」认文字；分享 / 长按图标快捷方式也能送进来认",
                "", Color.rgb(37, 99, 235), "文", true,
                null));
        lightAiSubViews.put("manualRecognize",
                manualTextRow);
        body.addView(manualTextRow);
        body.addView(hairline());
        manualTextFastRow = buildSubSwitch(new Feature(
                "manualTextFast", "文字识别快速思考",
                "开着关掉思考过程，文字识别出得更快",
                "", Color.rgb(37, 99, 235), "速", true,
                null));
        body.addView(manualTextFastRow);
        body.addView(hairline());
        manualImageRow = buildSubSwitch(new Feature(
                "manualRecognizeImage", "图片识别",
                "识屏圈选图片后，点菜单里的识图键认图中的票和码",
                "", Color.rgb(37, 99, 235), "图", true,
                null));
        lightAiSubViews.put("manualRecognizeImage",
                manualImageRow);
        body.addView(manualImageRow);
        body.addView(hairline());
        manualImageFastRow = buildSubSwitch(new Feature(
                "manualImageFast", "图片识别快速思考",
                "开着关掉思考过程，图片识别出得更快",
                "", Color.rgb(37, 99, 235), "速", true,
                null));
        body.addView(manualImageFastRow);
        refreshManualLinkage();
        // v726: API 连通测试（wei 加）——拿当前填的地址+
        // Key+摘要模型发一条最小 chat 请求验连通；不管通
        // 道选哪个，测的永远是 BYOK 这套，不落盘不改设置。
        TextView aiTest = buildWhitePillButton(
                "测试连接", PILL_TEAL);
        LinearLayout.LayoutParams aiTestLp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        aiTestLp.setMargins(0, dp(10), 0, 0);
        body.addView(aiTest, aiTestLp);
        byokViews.add(aiTest);
        aiTest.setOnClickListener(
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                testAiConnection(aiBaseIn.getText().toString(),
                        aiKeyIn.getText().toString(),
                        aiModelIn.getText().toString());
            }
        });
        aiPickSummary.setOnClickListener(
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                fetchAiModels(aiBaseIn.getText().toString(),
                        aiKeyIn.getText().toString(), 0,
                        aiModelIn);
            }
        });
        aiPickFast.setOnClickListener(
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                fetchAiModels(aiBaseIn.getText().toString(),
                        aiKeyIn.getText().toString(), 1,
                        aiModelFastIn);
            }
        });
        aiPickManual.setOnClickListener(
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                fetchAiModels(aiBaseIn.getText().toString(),
                        aiKeyIn.getText().toString(), 2,
                        aiManualModelIn);
            }
        });
        TextView aiSave = buildWhitePillButton("保存 AI 设置",
                PILL_TEAL);
        aiSave.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                aiPrefs.edit()
                        .putString("aiKey", AiKey.encrypt(
                                aiKeyIn.getText().toString()
                                        .trim()))
                        .putString("aiBase", aiBaseIn.getText()
                                .toString().trim())
                        .putString("aiModel", aiModelIn.getText()
                                .toString().trim())
                        .putString("aiModelFast",
                                aiModelFastIn.getText()
                                        .toString().trim())
                        .putString("aiManualModel",
                                aiManualModelIn.getText()
                                        .toString().trim())
                        .apply();
                android.widget.Toast.makeText(
                        MainActivity.this, "AI 设置已保存",
                        android.widget.Toast.LENGTH_SHORT)
                        .show();
                // Key 刚填好时若总开关已开，让 SystemUI
                // 立刻按当前收纳栈请求一次（借总开关广播
                // 重发一遍当前值）。
                if (isOn("aiEnabled")) {
                    setFeatureFlag("aiEnabled", true);
                }
            }
        });
        LinearLayout.LayoutParams aiSaveLp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        aiSaveLp.setMargins(0, dp(10), 0, 0);
        body.addView(aiSave, aiSaveLp);
        byokViews.add(aiSave);
        refreshAiChannel.run();
        if ("aicy".equals(aiPrefsCh.getString(
                "aiChannel", "aicy"))) {
            pingAiAicyStatus(aiAicyStatus);
        }
        TextView aiNote = new TextView(this);
        aiNote.setText("只在收纳内容变化时异步调用，"
                + "只发标题与正文；验证码类永不发送。自带 "
                + "Key 通道：Key 加密储存在本机（系统密钥库"
                + "托管），不会上传到任何服务器，没填 Key "
                + "时该通道不工作。系统 AI 通道：内容经魅"
                + "族超级 Aicy 服务处理，不用 Key。");
        aiNote.setTextSize(11.5f);
        aiNote.setTextColor(L_SUB);
        aiNote.setPadding(0, dp(4), 0, dp(2));
        body.addView(aiNote);
        // v628: 摘要形象（wei 定：默认什么都没有，想要
        // 的人自己设）——头像 + 名字，存在
        // /sdcard/flymebobo/persona.png / persona.txt，
        // SystemUI 侧摘要卡与摘要药丸读取展示。
        TextView personaLabel = new TextView(this);
        personaLabel.setText("摘要形象");
        personaLabel.setTextSize(13);
        personaLabel.setTextColor(L_SUB);
        android.widget.LinearLayout.LayoutParams personaLabelLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        personaLabelLp.topMargin = dp(14);
        personaLabel.setLayoutParams(personaLabelLp);
        body.addView(personaLabel);
        android.widget.LinearLayout personaRow =
                new android.widget.LinearLayout(this);
        personaRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        personaRow.setGravity(
                android.view.Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams personaRowLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        personaRowLp.topMargin = dp(6);
        personaRow.setLayoutParams(personaRowLp);
        personaPreview = new android.widget.ImageView(this);
        personaRow.addView(personaPreview,
                new android.widget.LinearLayout.LayoutParams(
                        dp(40), dp(40)));
        personaNameIn = new EditText(this);
        personaNameIn.setHint("名字（可空），比如 Kai");
        personaNameIn.setSingleLine(true);
        personaNameIn.setTextSize(14);
        personaNameIn.setText(aiPrefs.getString(
                "aiPersonaName", ""));
        personaNameIn.setBackground(rounded(
                Color.rgb(243, 244, 246), dp(10)));
        personaNameIn.setPadding(dp(10), dp(7), dp(10), dp(7));
        android.widget.LinearLayout.LayoutParams personaNameLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        personaNameLp.leftMargin = dp(10);
        personaNameIn.setLayoutParams(personaNameLp);
        personaRow.addView(personaNameIn);
        body.addView(personaRow);
        android.widget.LinearLayout personaBtns =
                new android.widget.LinearLayout(this);
        personaBtns.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        android.widget.LinearLayout.LayoutParams personaBtnsLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        personaBtnsLp.topMargin = dp(8);
        personaBtns.setLayoutParams(personaBtnsLp);
        TextView personaPick = buildWhitePillButton(
                "选择图片", PILL_TEAL);
        personaPick.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openPersonaPicker();
                    }
                });
        personaBtns.addView(personaPick);
        TextView personaSave = buildWhitePillButton(
                "保存名字", PILL_TEAL);
        android.widget.LinearLayout.LayoutParams personaSaveLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        personaSaveLp.leftMargin = dp(8);
        personaSave.setLayoutParams(personaSaveLp);
        personaSave.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String name = personaNameIn.getText()
                                .toString().trim();
                        aiPrefs.edit().putString(
                                "aiPersonaName", name).apply();
                        personaWriteName();
                        Toast.makeText(MainActivity.this,
                                "已保存", Toast.LENGTH_SHORT)
                                .show();
                    }
                });
        personaBtns.addView(personaSave);
        TextView personaClear = buildWhitePillButton(
                "清除", Color.rgb(220, 38, 38));
        android.widget.LinearLayout.LayoutParams personaClearLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        personaClearLp.leftMargin = dp(8);
        personaClear.setLayoutParams(personaClearLp);
        personaClear.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        clearPersona();
                    }
                });
        personaBtns.addView(personaClear);
        body.addView(personaBtns);
        TextView personaNote = new TextView(this);
        personaNote.setText("默认不设置就是现在这样：摘要卡和摘要药丸不带任何形象。设置后，新摘要会带上这个头像和名字出面。");
        personaNote.setTextSize(11.5f);
        personaNote.setTextColor(L_SUB);
        personaNote.setPadding(0, dp(4), 0, dp(2));
        body.addView(personaNote);
        refreshPersonaPreview();
        refreshAiLinkage();
        return card;
    }

    /** v726: BYOK 连通测试——用当前填的地址+Key+摘要模
     * 型发一条最小 chat 请求（user 只说 ping、max_tokens
     * 16），App 进程 HTTP 直连（与 fetchAiModels 同一套
     * 线程/回主线程模式）。成功 Toast 显示耗时与回复首
     * 段，失败显示 HTTP 状态码/异常原文，不吞。测试不
     * 落盘、不改任何设置。 */
    private void testAiConnection(String base, String key,
            String model) {
        final String b = base == null ? "" : base.trim()
                .replaceAll("/+$", "");
        final String k = key == null ? "" : key.trim();
        final String m = model == null ? "" : model.trim();
        if (b.isEmpty() || k.isEmpty() || m.isEmpty()) {
            android.widget.Toast.makeText(this,
                    "先填接口地址、Key 和摘要模型",
                    android.widget.Toast.LENGTH_SHORT)
                    .show();
            return;
        }
        android.widget.Toast.makeText(this,
                "正在测试连接…",
                android.widget.Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final long t0 = System.currentTimeMillis();
                String reply = null;
                String err = null;
                try {
                    org.json.JSONObject req =
                            new org.json.JSONObject();
                    req.put("model", m);
                    org.json.JSONArray msgs =
                            new org.json.JSONArray();
                    org.json.JSONObject usr =
                            new org.json.JSONObject();
                    usr.put("role", "user");
                    usr.put("content", "ping");
                    msgs.put(usr);
                    req.put("messages", msgs);
                    req.put("max_tokens", 16);
                    req.put("temperature", 0);
                    java.net.HttpURLConnection conn =
                            (java.net.HttpURLConnection)
                                    new java.net.URL(b
                                            + "/chat/completions")
                                            .openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(20000);
                    conn.setRequestProperty("Content-Type",
                            "application/json");
                    conn.setRequestProperty("Authorization",
                            "Bearer " + k);
                    conn.setDoOutput(true);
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
                    if (code < 200 || code >= 300) {
                        String body = sb.toString()
                                .replaceAll("\\s+", " ")
                                .trim();
                        err = "HTTP " + code + (body.isEmpty()
                                ? ""
                                : "：" + (body.length() > 120
                                        ? body.substring(0, 120)
                                        : body));
                    } else {
                        reply = new org.json.JSONObject(
                                sb.toString())
                                .getJSONArray("choices")
                                .getJSONObject(0)
                                .getJSONObject("message")
                                .optString("content", "")
                                .replaceAll("\\s+", " ")
                                .trim();
                    }
                } catch (Throwable t) {
                    err = t.getClass().getSimpleName()
                            + "：" + t.getMessage();
                }
                final long ms = System.currentTimeMillis() - t0;
                final String fReply = reply;
                final String fErr = err;
                if (fReply != null) {
                    FileLog.i("API test ok ms=" + ms);
                } else {
                    FileLog.i("API test fail " + fErr);
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (fReply != null) {
                            String snip = fReply.isEmpty()
                                    ? "（回复为空）"
                                    : (fReply.length() > 30
                                            ? fReply.substring(
                                                    0, 30) + "…"
                                            : fReply);
                            android.widget.Toast.makeText(
                                    MainActivity.this,
                                    "连接成功（" + ms
                                            + " ms）：模型回复「"
                                            + snip + "」",
                                    android.widget.Toast
                                            .LENGTH_LONG)
                                    .show();
                        } else {
                            android.widget.Toast.makeText(
                                    MainActivity.this,
                                    "连接失败：" + fErr,
                                    android.widget.Toast
                                            .LENGTH_LONG)
                                    .show();
                        }
                    }
                });
            }
        }).start();
    }

    /** v614: 拉厂商 /models 列表（OpenAI 兼容，wei 提
     * 的模型自动识别），回主线程弹自绘列表点选填入目
     * 标框；适合的模型标推荐并排前面。失败只 Toast，
     * 不影响手填。 */
    // v795: 选模型按用途分三种（kind：0 摘要 / 1 打
    // 标 / 2 手动识别），拉列表与点选交互三者同款。
    private void fetchAiModels(String base, final String key,
            final int forFast, final EditText target) {
        final String b = base == null ? "" : base.trim()
                .replaceAll("/+$", "");
        if (b.isEmpty() || key == null
                || key.trim().isEmpty()) {
            android.widget.Toast.makeText(this,
                    "先填接口地址和 Key",
                    android.widget.Toast.LENGTH_SHORT)
                    .show();
            return;
        }
        android.widget.Toast.makeText(this,
                "正在获取模型列表…",
                android.widget.Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final java.util.List<String> ids =
                        new java.util.ArrayList<>();
                String err = null;
                try {
                    java.net.HttpURLConnection conn =
                            (java.net.HttpURLConnection)
                                    new java.net.URL(b
                                            + "/models")
                                            .openConnection();
                    conn.setRequestMethod("GET");
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(15000);
                    conn.setRequestProperty("Authorization",
                            "Bearer " + key.trim());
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
                    if (code < 200 || code >= 300) {
                        err = "HTTP " + code;
                    } else {
                        org.json.JSONArray data =
                                new org.json.JSONObject(
                                        sb.toString())
                                        .getJSONArray("data");
                        for (int i = 0; i < data.length();
                                i++) {
                            String id = data.getJSONObject(i)
                                    .optString("id", "");
                            if (!id.isEmpty()) {
                                ids.add(id);
                            }
                        }
                    }
                } catch (Throwable t) {
                    err = t.getMessage();
                }
                final String fErr = err;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (ids.isEmpty()) {
                            android.widget.Toast.makeText(
                                    MainActivity.this,
                                    "没拿到模型列表"
                                            + (fErr == null ? ""
                                                    : "：" + fErr)
                                            + "，可以手填",
                                    android.widget.Toast
                                            .LENGTH_LONG)
                                    .show();
                            return;
                        }
                        showAiModelPicker(ids, forFast,
                                target);
                    }
                });
            }
        }).start();
    }

    /** v614: 按名字给模型排推荐（只按命名规律猜个八
     * 九不离十，最终以点选为准）：打标挑小而快，摘
     * 要挑大而稳。 */
    private boolean aiModelRecommended(String id,
            int forFast) {
        String s = id.toLowerCase(java.util.Locale.ROOT);
        if (forFast == 2) {
            // v795: 手动识别挑能识图的（视觉/多模态）。
            return s.contains("vl") || s.contains("vision")
                    || s.contains("omni")
                    || s.contains("qvq")
                    || s.contains("internvl")
                    || s.contains("llava")
                    || s.contains("pixtral")
                    || s.contains("glm-4v")
                    || s.contains("gpt-4o")
                    || s.contains("gemini")
                    || s.contains("claude");
        }
        if (forFast == 1) {
            return s.contains("8b") || s.contains("7b")
                    || s.contains("9b")
                    || s.contains("flash")
                    || s.contains("mini")
                    || s.contains("lite");
        }
        return s.contains("32b") || s.contains("72b")
                || s.contains("235b") || s.contains("v3")
                || s.contains("plus") || s.contains("max")
                || s.contains("pro");
    }

    private void showAiModelPicker(
            java.util.List<String> ids,
            final int forFast, final EditText target) {
        java.util.List<String> sorted =
                new java.util.ArrayList<>(ids);
        java.util.Collections.sort(sorted,
                new java.util.Comparator<String>() {
            @Override
            public int compare(String a, String b2) {
                boolean ra = aiModelRecommended(a, forFast);
                boolean rb = aiModelRecommended(b2, forFast);
                if (ra != rb) {
                    return ra ? -1 : 1;
                }
                return a.compareTo(b2);
            }
        });
        final android.app.Dialog dlg =
                new android.app.Dialog(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(14), dp(16), dp(12));
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable
                        .GradientDrawable();
        bg.setColor(android.graphics.Color.WHITE);
        bg.setCornerRadius(dp(16));
        box.setBackground(bg);
        TextView title = new TextView(this);
        title.setText(forFast == 2
                ? "选图片识别模型（能识图）"
                : forFast == 1 ? "选打标模型（小而快）"
                : "选摘要模型（大而稳）");
        title.setTextSize(15);
        title.setTextColor(L_INK);
        title.setTypeface(null,
                android.graphics.Typeface.BOLD);
        box.addView(title);
        android.widget.ScrollView sc =
                new android.widget.ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sc.addView(list);
        LinearLayout.LayoutParams scLp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(320));
        scLp.setMargins(0, dp(8), 0, dp(4));
        box.addView(sc, scLp);
        for (final String id : sorted) {
            TextView row = new TextView(this);
            boolean rec = aiModelRecommended(id, forFast);
            row.setText(id + (rec ? "  · 推荐" : ""));
            row.setTextSize(13.5f);
            row.setTextColor(rec ? L_ACCENT : L_INK);
            row.setPadding(dp(6), dp(10), dp(6), dp(10));
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    target.setText(id);
                    dlg.dismiss();
                    android.widget.Toast.makeText(
                            MainActivity.this,
                            "已填入：" + id + "（记得点保存）",
                            android.widget.Toast.LENGTH_SHORT)
                            .show();
                }
            });
            list.addView(row);
        }
        dlg.setContentView(box);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable
                            .ColorDrawable(
                                    android.graphics.Color
                                            .TRANSPARENT));
            dlg.getWindow().setLayout(
                    (int) (getResources().getDisplayMetrics()
                            .widthPixels * 0.88),
                    android.view.WindowManager.LayoutParams
                            .WRAP_CONTENT);
        }
        dlg.show();
    }

    /** v832: 「外观」板块的卡（方案一定名「呼吸灯与面板」）：
     * 呼吸灯（位置/颜色）/ 面板外观。（长按菜单 v839
     * 迁去「面板卡片」卡。）
     * 呼吸灯常亮已升「常用」、消息提醒/每日早报/昨日回顾
     * 已归「提醒」。v838: 信息卡片 / 今日卡 / 音乐卡片三
     * 区搬出、另立「面板卡片」卡（buildPanelCard）。 */
    private View buildLightCard() {
        LinearLayout card = newColorCard(LIGHT_CARD_COLOR);
        // v595: wei 定——这张卡是点击展开的：卡头带箭
        // 头、正文默认收起，点头展开/收起。
        // v833: 卡头按预览定稿——无图标砖，副文案换预
        // 览句，右侧带摘要标（当前颜色 · 面板行数，随
        // 颜色/外观滑杆刷新，见 refreshLightHeadSummary）。
        lightHeadSummary = new TextView(this);
        TextView[] lightChevOut = new TextView[1];
        LinearLayout head = flatCardHead("呼吸灯与面板",
                "细边颜色、发光、面板大小都在这一张卡里",
                lightHeadSummary, lightChevOut);
        card.addView(head);
        // v837: 卡头摘要标换青绿——flatCardHead 与 AI
        // 卡共用（内部仍涂主题蓝），只在本卡建完后覆写
        // 本卡这一颗的颜色，不动共用件、AI 卡头维持蓝。
        lightHeadSummary.setTextColor(PILL_TEAL);
        final TextView chev = lightChevOut[0];
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(2), dp(16), dp(12));
        body.setVisibility(View.GONE);
        card.addView(body);
        lightBody = body;
        lightChev = chev;
        final boolean[] expanded = new boolean[]{false};
        body.setTag(expanded);
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                expanded[0] = !expanded[0];
                body.setVisibility(expanded[0]
                        ? View.VISIBLE : View.GONE);
                setChevronExpanded(chev, expanded[0]);
            }
        });

        TextView posLabel = new TextView(this);
        posLabel.setText("呼吸灯位置（也可以直接拖呼吸灯）");
        posLabel.setTextSize(13);
        posLabel.setTextColor(L_INK);
        posLabel.setTypeface(posLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        body.addView(posLabel);

        lightPosChips.clear();
        LinearLayout sideRow = new LinearLayout(this);
        sideRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        srlp.topMargin = dp(8);
        sideRow.setLayoutParams(srlp);
        sideRow.addView(buildLightPosChip("sideL", "左边"));
        sideRow.addView(buildLightPosChip("sideR", "右边"));
        body.addView(sideRow);
        LinearLayout bandRow = new LinearLayout(this);
        bandRow.setOrientation(LinearLayout.HORIZONTAL);
        bandRow.addView(buildLightPosChip("band0", "靠上"));
        bandRow.addView(buildLightPosChip("band1", "中间"));
        bandRow.addView(buildLightPosChip("band2", "靠下"));
        body.addView(bandRow);
        refreshLightPosChips();

        // v828: 呼吸灯边缘发光整行删除——wei 令取消
        // 边缘发光（细条只剩本体），开关与发光层一并
        // 撤（原 v591 的 lightDotGlow 行）。

        // v784: 形态开关整行删除——wei 拍板去掉小签，
        // 呼吸灯只剩细贴边一种（FeatureFlags
        // .lightSlimDot 恒真），不再给用户选。

        // v706: 细条长度自定义（wei 点名）——滑杆
        // 36–160dp，默认 72；光带与窗口绑同一个数一
        // 起动，光效质感不变。
        body.addView(buildLightSlimLenRow());

        // v784: 细条上下位置滑杆（wei 04:55 追加）
        // ——去掉小签后细边是唯一形态，位置除了长按
        // 拖动也要能在设置里调；写的就是拖动落盘的
        // 同一个 lightDotY，与拖动同源不脑裂。
        body.addView(buildLightDotPosRow());

        // v815: 横屏上下位置滑杆（wei 定：就放在上面
        // 竖屏滑杆的正下方紧挨着）——横屏细边太细、
        // 长按抓不住，位置改在设置里调，写独立键
        // lightDotYLand，不动竖屏的 lightDotY。
        body.addView(buildLightDotLandPosRow());

        // v595: 呼吸灯颜色（wei 点名）——六色点选，点完
        // 立即生效；呼吸照旧（wei 定：不是常亮），放歌
        // 时仍按色相流转。v819: 行尾加「自定义」色点，
        // 点开自绘取色弹窗（HSV + RGB 滑杆）。
        TextView colorLabel = new TextView(this);
        colorLabel.setText("呼吸灯颜色");
        colorLabel.setTextSize(13);
        colorLabel.setTextColor(L_INK);
        colorLabel.setTypeface(colorLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams cllp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        cllp.topMargin = dp(14);
        colorLabel.setLayoutParams(cllp);
        body.addView(colorLabel);
        lightColorChips.clear();
        LinearLayout colorRow = new LinearLayout(this);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams crlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        crlp.topMargin = dp(8);
        colorRow.setLayoutParams(crlp);
        colorRow.addView(buildLightColorChip("blue", "蓝"));
        colorRow.addView(buildLightColorChip("green", "绿"));
        colorRow.addView(buildLightColorChip("purple", "紫"));
        colorRow.addView(buildLightColorChip("orange", "橙"));
        colorRow.addView(buildLightColorChip("pink", "粉"));
        colorRow.addView(buildLightColorChip("cyan", "青"));
        // v819: 自定义色点——底色 = 当前生效色，点开
        // 取色弹窗；选中态（当前色不是六预设之一）由
        // refreshLightColorChips 一并描边。
        lightCustomChip = buildRecallTtlChip("自定义");
        fixLightColorChipLayout(lightCustomChip);
        lightCustomChip.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showLightColorPicker();
                    }
                });
        colorRow.addView(lightCustomChip);
        body.addView(colorRow);
        refreshLightColorChips();

        // v596: 呼吸灯常亮开关（wei 点名）——v597 定正：
        // 常亮 = 一直显示，栈空了也不隐藏，呼吸照旧。
        // v832: 随板块重排升到「常用」板块平铺（buildCommon
        // Card 同定义构建），此处不再建。

        // v832: 长按菜单行曾随板块重排搬来这里。
        // v839: wei 令再迁出——移到「面板卡片」卡
        // （buildPanelCard 构建，排在打开方式之前），
        // 构建与联动（refreshNotifSubLinkage）随行在
        // 新卡刷新，本卡不再建。
        // v772: 「中段分页卡片」开关下线——分页是唯一
        // 布局（wei：「不做分离式了，就保留这一种」）。
        // v786: 「边缘滑动呼出」开关下线（wei 定）——
        // 今日卡在面板里常驻，没通知时也有理由开面
        // 板，呼出能力不该被开关挡着：开关行删除，呼
        // 出带改常开（FeatureFlags.lightSummonSwipe
        // 恒真），功能本体在 BubbleWindow 不动。

        // v631: 消息提醒（wei 定版）——消息类应用到达
        // 时形象药丸报「X 给你发消息了」，取代到达闪；
        // 子开关管带不带内容（默认不带）。
        // v832: 两行随板块重排搬去「提醒」卡（buildRemind
        // Card 同定义构建），此处不再建。


        // v832: 每日早报整块（开关/时间/城市）随板块
        // 重排搬去「提醒」卡（buildRemindCard），此处不再建。

        // v639: 昨日回顾搬到轻气泡卡、和早报并列（wei
        // 定）；AI 卡只留两个「用 AI 写」开关。（v638
        // 脚本失手只升了版本号，此版才是真搬。）
        // v832: 随板块重排跟早报一起搬去「提醒」卡
        // （buildRemindCard 同定义构建），此处不再建。


        // v567: 面板外观（wei 定：面板要能调整大小）——
        // 宽/高（行数）/圆角/不透明度/比例五条滑杆，松手
        // 落盘 + 广播，下次打开面板生效。
        TextView styleLabel = new TextView(this);
        styleLabel.setText("面板外观（下次打开面板生效）");
        styleLabel.setTextSize(13);
        styleLabel.setTextColor(L_INK);
        styleLabel.setTypeface(styleLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams sllp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        sllp.topMargin = dp(14);
        styleLabel.setLayoutParams(sllp);
        body.addView(styleLabel);
        // v572: 黑 / 白双模式（wei 定）——黑色 = 深色面板，
        // 白色 = 白底 + 黑色描边；小签、面板、音乐卡、
        // 内嵌菜单整套一起换，立即生效。
        TextView themeLabel = new TextView(this);
        themeLabel.setText("面板颜色（立即生效）");
        themeLabel.setTextSize(13);
        themeLabel.setTextColor(L_INK);
        LinearLayout.LayoutParams thlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        thlp.topMargin = dp(10);
        thlp.bottomMargin = dp(6);
        themeLabel.setLayoutParams(thlp);
        body.addView(themeLabel);
        final SegControl themeSeg = new SegControl(
                new String[]{"黑色模式", "白色模式"},
                prefs.getBoolean("lightPanelWhite", false)
                        ? 1 : 0, PILL_TEAL);
        themeSeg.listener = new SegListener() {
            @Override
            public void onSelect(int idx) {
                setFeatureFlag("lightPanelWhite", idx == 1);
            }
        };
        body.addView(themeSeg.box);
        int[] sv = FeatureFlags.lightPanelStyleValues(
                prefs.getString("lightPanelStyle", null));
        System.arraycopy(sv, 0, lightStyleVals, 0,
                lightStyleVals.length);
        body.addView(buildLightStyleSliderRow(
                "面板宽度", 0, 240, 360, "dp"));
        body.addView(buildLightStyleSliderRow(
                "面板高度", 1, 3, 8, " 行"));
        body.addView(buildLightStyleSliderRow(
                "圆角", 2, 0, 36, "dp"));
        body.addView(buildLightStyleSliderRow(
                "不透明度", 3, 30, 100, "%"));
        body.addView(buildLightStyleSliderRow(
                "整体比例", 4, 80, 120, "%"));
        return card;
    }

    /** v838: 「面板卡片」独立成卡（wei 令：这些卡片
     * 单独一栏）——信息卡片 / 今日卡 / 音乐卡片 / 打开
     * 方式四区自
     * 「呼吸灯与面板」卡搬出、单独成卡紧随其后，区内
     * 次序承「所有的都移动」定版：信息卡片 / 今日卡 /
     * 音乐卡片 / 打开方式（打开方式经 wei 追加亦迁入、
     * 排最后）。卡
     * 名「面板卡片」为暂用名，等 wei 定名。形态同呼吸
     * 灯卡：点击展开、默认收起，body/箭头留引用给搜
     * 索跳转展开（expandCard "panel"）。三区的构建代
     * 码自 buildLightCard 原样搬入，一字未改。
     * v839: 长按菜单亦自呼吸灯卡迁入，排在打开方式
     * 之前（wei 令：移动到面板那边）。 */
    private View buildPanelCard() {
        LinearLayout card = newColorCard(LIGHT_CARD_COLOR);
        TextView[] panelChevOut = new TextView[1];
        LinearLayout head = flatCardHead("面板卡片",
                "信息卡片、今日卡、音乐卡片都在这一张卡里",
                null, panelChevOut);
        card.addView(head);
        final TextView chev = panelChevOut[0];
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(2), dp(16), dp(12));
        body.setVisibility(View.GONE);
        card.addView(body);
        panelBody = body;
        panelChev = chev;
        final boolean[] expanded = new boolean[]{false};
        body.setTag(expanded);
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                expanded[0] = !expanded[0];
                body.setVisibility(expanded[0]
                        ? View.VISIBLE : View.GONE);
                setChevronExpanded(chev, expanded[0]);
            }
        });

        // v601: 信息卡片（wei 定：内置进模块、只在面
        // 板显示）——收纳到的通知本地识别火车票/机票/
        // 快递/账单，在面板成票面卡。总开关默认开（本
        // 地功能）；自动提醒子开关默认开；提前量默认
        // 60 分钟（NS 排闹钟时读 flymebobo_features 的
        // infoLeadMin，已排的按旧值走）。
        TextView infoLabel = new TextView(this);
        infoLabel.setText("信息卡片（只在面板显示）");
        infoLabel.setTextSize(13);
        infoLabel.setTextColor(L_INK);
        infoLabel.setTypeface(infoLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams illp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        illp.topMargin = dp(14);
        infoLabel.setLayoutParams(illp);
        body.addView(infoLabel);
        body.addView(buildSubSwitch(new Feature(
                "infoCards", "信息卡片",
                "火车票 / 机票 / 快递 / 账单在收纳面板里成卡",
                "", Color.rgb(22, 163, 74), "卡", true,
                null)));
        body.addView(hairline());
        lightInfoSubViews.clear();
        View infoRemindRow = buildSubSwitch(new Feature(
                "infoRemind", "票类自动提醒",
                "认出发车 / 起飞时间后，提前发一条提醒通知",
                "", Color.rgb(22, 163, 74), "醒", true,
                null));
        lightInfoSubViews.put("infoRemind", infoRemindRow);
        body.addView(infoRemindRow);
        // v805: 「手动识别入口」行已搬去 AI 卡并
        // 拆成文字/图片两个入口开关 + 各自快速思
        // 考开关（wei 定：它本来就是 AI 功能）；
        // pref manualRecognize 沿用、语义改称
        // 「文字识别」，此处不再建行。
        TextView leadLabel = new TextView(this);
        leadLabel.setText("提醒提前量");
        leadLabel.setTextSize(12.5f);
        leadLabel.setTextColor(L_SUB);
        LinearLayout.LayoutParams lllp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lllp.topMargin = dp(8);
        lllp.bottomMargin = dp(6);
        leadLabel.setLayoutParams(lllp);
        body.addView(leadLabel);
        LinearLayout leadRow = new LinearLayout(this);
        leadRow.setOrientation(LinearLayout.HORIZONTAL);
        infoLeadChips.clear();
        for (final int lv : new int[]{30, 60, 120}) {
            TextView chip = new TextView(this);
            chip.setText(lv + " 分钟");
            chip.setTextSize(13.5f);
            chip.setGravity(android.view.Gravity.CENTER);
            chip.setPadding(dp(16), dp(10), dp(16), dp(10));
            LinearLayout.LayoutParams clp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = dp(8);
            chip.setLayoutParams(clp);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    prefs.edit().putInt("infoLeadMin", lv)
                            .apply();
                    paintInfoLeadChips();
                }
            });
            infoLeadChips.put(lv, chip);
            leadRow.addView(chip);
        }
        body.addView(leadRow);
        paintInfoLeadChips();
        refreshInfoLinkage();

        TextView info = new TextView(this);
        info.setText("音乐进收纳卡并永远置顶，系统的音乐通知会"
                + "被隐藏，只在面板里控制播放。\n"
                + "收纳里删掉的通知先进「时光机」，保留时长见"
                + "本卡末尾的「时光机保留时长」。");
        info.setTextSize(12);
        info.setTextColor(L_SUB);
        info.setLineSpacing(0, 1.3f);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = dp(4);
        info.setLayoutParams(ilp);
        body.addView(info);

        // v655: 今日卡 + 边缘滑动呼出（wei 预览定版）。
        body.addView(buildSubSwitch(new Feature(
                "lightTodayCard", "今日卡",
                "面板顶部常驻：时间、日期、天气和最近行程倒计时",
                "", Color.rgb(59, 130, 246), "今", true,
                null)));
        body.addView(hairline());

        // v578: 音乐卡片（wei 定）——这边就叫「音乐卡片」：总开关
        // lightMusicCard 默认开，开了音乐显示在收纳面板
        // 的卡片里，没开不显示（音乐按普通通知收纳）。
        // 子设置：视频App / 反方向的钟（同键同值）。
        TextView musicLabel = new TextView(this);
        musicLabel.setText("音乐卡片（显示在收纳面板里）");
        musicLabel.setTextSize(13);
        musicLabel.setTextColor(L_INK);
        musicLabel.setTypeface(musicLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams mllp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        mllp.topMargin = dp(14);
        musicLabel.setLayoutParams(mllp);
        body.addView(musicLabel);
        body.addView(buildSubSwitch(new Feature(
                "lightMusicCard", "音乐卡片",
                "开了就在收纳面板里显示，没开不显示",
                "", Color.rgb(219, 39, 119), "音", true, null)));
        body.addView(hairline());
        lightMusicSubViews.clear();
        boolean firstMusicSub = true;
        for (String subKey : new String[]{
                "musicVideo", "musicLed"}) {
            Feature sub = featureFor(subKey);
            if (sub != null) {
                View w = buildSubSwitch(sub);
                lightMusicSubViews.put(subKey, w);
                if (!firstMusicSub) {
                    body.addView(hairline());
                }
                firstMusicSub = false;
                body.addView(w);
            }
        }
        refreshLightMusicLinkage();

        // v839: 长按菜单（wei 令：移动到面板那边）——
        // 自「呼吸灯与面板」卡迁入，排在打开方式之前；
        // 构建、登记（subRowViews）与联动
        // （refreshNotifSubLinkage）一字未动，搜索路
        // 径改记「面板卡片」。
        Feature lpFeature = featureFor("longPressMenu");
        if (lpFeature != null) {
            View lpRow = buildSubSwitch(lpFeature);
            subRowViews.put(lpFeature.key, lpRow);
            body.addView(lpRow);
            body.addView(hairline());
        }
        refreshNotifSubLinkage();

        // v572: 打开方式单独设计（预览定稿）——两张示意图
        // 卡：小窗（浮窗图）/ 全局（全屏图），点选即切换，
        // miniwindow 设置（通用元素）。
        TextView openLabel = new TextView(this);
        openLabel.setText("打开方式（点面板里的通知时）");
        openLabel.setTextSize(13);
        openLabel.setTextColor(L_INK);
        openLabel.setTypeface(openLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams ollp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        ollp.topMargin = dp(14);
        openLabel.setLayoutParams(ollp);
        body.addView(openLabel);
        LinearLayout openRow = new LinearLayout(this);
        openRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams orlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        orlp.topMargin = dp(8);
        openRow.setLayoutParams(orlp);
        lightOpenTiles = new LinearLayout[2];
        lightOpenTiles[0] = buildLightOpenTile(true);
        lightOpenTiles[1] = buildLightOpenTile(false);
        LinearLayout.LayoutParams t0 =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        t0.rightMargin = dp(6);
        lightOpenTiles[0].setLayoutParams(t0);
        LinearLayout.LayoutParams t1 =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        t1.leftMargin = dp(6);
        lightOpenTiles[1].setLayoutParams(t1);
        openRow.addView(lightOpenTiles[0]);
        openRow.addView(lightOpenTiles[1]);
        body.addView(openRow);
        paintLightOpenTiles();

        // v843: 「时光机保留时长」自「数据与关于」迁入
        // （wei 令），排本卡最后（打开方式之后）；行与
        // 展开选择区的构建、落盘、联动一字未动。
        body.addView(hairline());
        recallTtlRow = buildRecallTtlRow();
        body.addView(recallTtlRow);
        recallTtlPanel = buildRecallTtlPanel();
        body.addView(recallTtlPanel);
        refreshRecallLinkage();

        return card;
    }

    /** v572: 打开方式示意图卡（预览定稿）——手机框示意图：
     * 小窗 = 当前页上浮着一个小窗；全局 = 应用铺满全屏。
     * 点选写 miniwindow 设置。 */
    private LinearLayout buildLightOpenTile(final boolean mini) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(dp(12), dp(12), dp(12), dp(12));
        // 示意图：手机外框。
        FrameLayout frame = new FrameLayout(this);
        GradientDrawable fb = new GradientDrawable();
        fb.setColor(Color.rgb(248, 250, 252));
        fb.setCornerRadius(dp(6));
        fb.setStroke(dp(1), Color.rgb(148, 163, 184));
        frame.setBackground(fb);
        frame.setLayoutParams(new LinearLayout.LayoutParams(
                dp(44), dp(60)));
        if (mini) {
            View win = new View(this);
            GradientDrawable wb = new GradientDrawable();
            // v838: 示意小窗填充改青绿（外观卡统一收尾）。
            wb.setColor(PILL_TEAL);
            wb.setCornerRadius(dp(3));
            win.setBackground(wb);
            FrameLayout.LayoutParams wlp =
                    new FrameLayout.LayoutParams(dp(24), dp(18));
            wlp.gravity = Gravity.BOTTOM | Gravity.END;
            wlp.rightMargin = dp(4);
            wlp.bottomMargin = dp(4);
            win.setLayoutParams(wlp);
            frame.addView(win);
        } else {
            View full = new View(this);
            GradientDrawable ub = new GradientDrawable();
            // v838: 全局示意底/描边改浅青/青绿（同上）。
            ub.setColor(PILL_TEAL_BG);
            ub.setCornerRadius(dp(3));
            ub.setStroke(dp(1), PILL_TEAL);
            full.setBackground(ub);
            FrameLayout.LayoutParams ulp =
                    new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT);
            ulp.setMargins(dp(4), dp(4), dp(4), dp(4));
            full.setLayoutParams(ulp);
            frame.addView(full);
        }
        tile.addView(frame);
        TextView name = new TextView(this);
        name.setText(mini ? "小窗打开" : "全局打开");
        name.setTextSize(14);
        name.setTypeface(name.getTypeface(),
                android.graphics.Typeface.BOLD);
        name.setTag("openTileName");
        LinearLayout.LayoutParams nlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(8);
        name.setLayoutParams(nlp);
        tile.addView(name);
        TextView desc = new TextView(this);
        desc.setText(mini ? "不离开当前界面" : "全屏直接跳过去");
        desc.setTextSize(11.5f);
        desc.setTextColor(L_SUB);
        tile.addView(desc);
        tile.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setFeatureFlag("miniwindow", mini);
                paintLightOpenTiles();
            }
        });
        return tile;
    }

    /** v572: 打开方式两卡按当前 miniwindow 值涂选中态。 */
    private void paintLightOpenTiles() {
        if (lightOpenTiles == null) {
            return;
        }
        boolean mini = isOn("miniwindow");
        for (int i = 0; i < lightOpenTiles.length; i++) {
            LinearLayout tile = lightOpenTiles[i];
            if (tile == null) {
                continue;
            }
            boolean sel = (i == 0) == mini;
            GradientDrawable bg = new GradientDrawable();
            // v838: 选中态底/描边/名色改浅青/青绿（同上）。
            bg.setColor(sel ? PILL_TEAL_BG : Color.WHITE);
            bg.setCornerRadius(dp(12));
            bg.setStroke(dp(sel ? 2 : 1),
                    sel ? PILL_TEAL : L_LINE);
            tile.setBackground(bg);
            View name = tile.findViewWithTag("openTileName");
            if (name instanceof TextView) {
                ((TextView) name).setTextColor(
                        sel ? PILL_TEAL : L_INK);
            }
        }
    }

    /** v578: 「音乐卡片」总开关联动——关时三个子设置行
     * 置灰且整棵不可点，开时恢复（wei 的总开关管子开关
     * 规矩）。 */
    private void refreshLightMusicLinkage() {
        boolean master = isOn("lightMusicCard");
        for (View w : lightMusicSubViews.values()) {
            if (w == null) {
                continue;
            }
            w.setAlpha(master ? 1f : 0.45f);
            setViewTreeEnabled(w, master);
        }
    }

    /** v601: 信息卡片提前量 chips 重绘（v834: 上一稿
     * 的青绿药丸着色已回滚，恢复 v833 口径；v838: 外观
     * 卡统一收尾，选中改青绿 PILL_TEAL 实底白字，未选
     * 浅灰底灰字不变）。 */
    private void paintInfoLeadChips() {
        int cur = prefs.getInt("infoLeadMin", 60);
        for (java.util.Map.Entry<Integer, TextView> e
                : infoLeadChips.entrySet()) {
            boolean sel = e.getKey() == cur;
            TextView chip = e.getValue();
            chip.setTextColor(sel ? Color.WHITE : L_SUB);
            android.graphics.drawable.GradientDrawable g =
                    new android.graphics.drawable
                            .GradientDrawable();
            g.setColor(sel ? PILL_TEAL
                    : Color.rgb(226, 232, 240));
            g.setCornerRadius(dp(999));
            chip.setBackground(g);
        }
    }

    /** v601: 信息卡片总开关联动——关时自动提醒行置
     * 灰不可拨（口径同 refreshAiLinkage）。 */
    private void refreshInfoLinkage() {
        boolean master = isOn("infoCards");
        for (View w : lightInfoSubViews.values()) {
            if (w == null) {
                continue;
            }
            w.setAlpha(1f);
            setViewTreeEnabled(w, master);
        }
    }

    /** v600: AI 助手总开关联动——关时子开关（摘要/
     * 打标）置灰不可拨（轻气泡下不做透明置灰，文字正
     * 常显示、只禁交互，同 v578 口径）。 */
    private void refreshAiLinkage() {
        boolean master = isOn("aiEnabled");
        for (View w : lightAiSubViews.values()) {
            if (w == null) {
                continue;
            }
            w.setAlpha(1f);
            setViewTreeEnabled(w, master);
        }
    }

    /** v805: 手动识别快速行联动——快速行从属各
     * 自入口行：入口关（或 AI 总开关关）时置灰
     * 禁拨（总开关置灰子开关的既有惯例）。 */
    private void refreshManualLinkage() {
        boolean aiMaster = isOn("aiEnabled");
        if (manualTextFastRow != null) {
            boolean on = aiMaster
                    && isOn("manualRecognize");
            manualTextFastRow.setAlpha(
                    1f);
            setViewTreeEnabled(manualTextFastRow, on);
        }
        if (manualImageFastRow != null) {
            boolean on = aiMaster
                    && isOn("manualRecognizeImage");
            manualImageFastRow.setAlpha(
                    1f);
            setViewTreeEnabled(manualImageFastRow, on);
        }
    }

    private void setViewTreeEnabled(View v, boolean enabled) {
        v.setEnabled(enabled);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                setViewTreeEnabled(g.getChildAt(i), enabled);
            }
        }
    }

    private TextView buildLightPosChip(final String id,
            String label) {
        TextView chip = buildRecallTtlChip(label);
        lightPosChips.put(id, chip);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String cur = prefs.getString("lightDotPos", "L0");
                boolean right = cur != null
                        && cur.startsWith("R");
                int band = 1;
                if (cur != null && cur.length() >= 2) {
                    band = cur.charAt(1) - '0';
                    if (band < 0 || band > 2) {
                        band = 1;
                    }
                }
                if ("sideL".equals(id)) {
                    right = false;
                } else if ("sideR".equals(id)) {
                    right = true;
                } else if ("band0".equals(id)) {
                    band = 0;
                } else if ("band1".equals(id)) {
                    band = 1;
                } else if ("band2".equals(id)) {
                    band = 2;
                }
                setLightDotPos((right ? "R" : "L") + band);
            }
        });
        return chip;
    }

    private void refreshLightPosChips() {
        String cur = prefs.getString("lightDotPos", "L0");
        boolean right = cur != null && cur.startsWith("R");
        int band = 1;
        if (cur != null && cur.length() >= 2) {
            band = cur.charAt(1) - '0';
            if (band < 0 || band > 2) {
                band = 1;
            }
        }
        for (java.util.Map.Entry<String, TextView> e
                : lightPosChips.entrySet()) {
            boolean sel;
            if ("sideL".equals(e.getKey())) {
                sel = !right;
            } else if ("sideR".equals(e.getKey())) {
                sel = right;
            } else if ("band0".equals(e.getKey())) {
                sel = band == 0;
            } else if ("band1".equals(e.getKey())) {
                sel = band == 1;
            } else {
                sel = band == 2;
            }
            // v838: 位置 chips 走青绿分叉 painter（外观卡
            // 统一收尾），不再共用蓝版 paintRecallTtlChip。
            paintLightPosChip(e.getValue(), sel);
        }
    }

    /** v838: 呼吸灯位置 chips 专用 painter——自
     * paintRecallTtlChip 分叉：选中改青绿 PILL_TEAL
     * 实底 + 同色描边、白字加粗；未选与蓝版完全一致
     * （浅灰底 + 细线描边、灰字）。共享蓝版 painter 的
     * 其余用户（时光机时长药丸、AI 摘要三档）不动。 */
    private void paintLightPosChip(TextView chip, boolean selected) {
        if (chip == null) {
            return;
        }
        android.graphics.drawable.GradientDrawable d =
                new android.graphics.drawable.GradientDrawable();
        d.setCornerRadius(dp(999));
        if (selected) {
            d.setColor(PILL_TEAL);
            d.setStroke(dp(1), PILL_TEAL);
            chip.setTextColor(Color.WHITE);
            chip.setTypeface(chip.getTypeface(),
                    android.graphics.Typeface.BOLD);
        } else {
            d.setColor(L_TRACK);
            d.setStroke(dp(1), L_LINE);
            chip.setTextColor(L_SUB);
            chip.setTypeface(chip.getTypeface(),
                    android.graphics.Typeface.NORMAL);
        }
        chip.setBackground(d);
    }

    /** v701: 摘要显示三档 chip。 */
    private TextView buildAiShowChip(final String id,
            String label) {
        TextView chip = buildRecallTtlChip(label);
        aiShowChips.put(id, chip);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setAiSummaryShow(id);
            }
        });
        return chip;
    }

    private void refreshAiShowChips() {
        String cur = FeatureFlags.parseAiSummaryShow(
                prefs.getString("aiSummaryShow", "always"));
        for (java.util.Map.Entry<String, TextView> e
                : aiShowChips.entrySet()) {
            paintAiShowChip(e.getValue(),
                    e.getKey().equals(cur));
        }
    }

    /** v839: 气泡显示三档专用 painter——自共用
     * paintRecallTtlChip 分叉（同 v838 位置 chips 的
     * paintLightPosChip 口径）：选中青绿实底白字加
     * 粗，未选与共用版一字不变。共用 painter 的其余
     * 用户（时光机时长药丸）不动。 */
    private void paintAiShowChip(TextView chip,
            boolean selected) {
        if (chip == null) {
            return;
        }
        android.graphics.drawable.GradientDrawable d =
                new android.graphics.drawable.GradientDrawable();
        d.setCornerRadius(dp(999));
        if (selected) {
            d.setColor(PILL_TEAL);
            d.setStroke(dp(1), PILL_TEAL);
            chip.setTextColor(Color.WHITE);
            chip.setTypeface(chip.getTypeface(),
                    android.graphics.Typeface.BOLD);
        } else {
            d.setColor(L_TRACK);
            d.setStroke(dp(1), L_LINE);
            chip.setTextColor(L_SUB);
            chip.setTypeface(chip.getTypeface(),
                    android.graphics.Typeface.NORMAL);
        }
        chip.setBackground(d);
    }

    // v725: 模型档位节的辅助方法（currentAiTier /
    // buildTierRow / buildTierFastRow / setTreeEnabled
    // 等）已随节一并删除。

    // v787: v770 的刷新间隔三件（buildTodayRefreshChip
    // / refreshTodayRefreshChips / setTodayLineRefresh）
    // 已随 chips 整行删除——刷新纯随机，无档可设。

    /** v701: 摘要显示档落盘：prefs + 备份 + 广播给
     * SystemUI 即时换档（字符串键走 FEATURE_TOGGLE 的
     * show extra 通道，同 setLightDotPos 口径）。 */
    private void setAiSummaryShow(String mode) {
        prefs.edit().putString("aiSummaryShow", mode)
                .commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "aiSummaryShow");
        i.putExtra("enabled", true);
        i.putExtra("show", mode);
        sendBroadcast(i);
        refreshAiShowChips();
    }

    /** 小签位置落盘：prefs + 备份 + 广播给 SystemUI 对齐
     * （字符串键走 FEATURE_TOGGLE 的 pos extra 通道）。 */
    private void setLightDotPos(String pos) {
        // v666: 点档位 = 回到档位，清掉拖出来的自定
        // 义高度（自由停放只由拖动产生）。
        prefs.edit().putString("lightDotPos", pos)
                .putString("lightDotY", "").commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "lightDotPos");
        i.putExtra("enabled", true);
        i.putExtra("pos", pos);
        i.putExtra("yfrac", "");
        sendBroadcast(i);
        refreshLightPosChips();
    }

    /** v706: 细条长度滑杆行——样式照面板外观滑条
     * （浅色轨行）：拖动只改数字，松手落盘广播。 */
    private View buildLightSlimLenRow() {
        final int min = 36;
        final int max = 160;
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        // v833: 平铺——去灰底盒（卡身 16 内边距供齐）。
        box.setPadding(0, dp(10), 0, dp(10));
        LinearLayout.LayoutParams blp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(8);
        box.setLayoutParams(blp);
        LinearLayout labelRow = new LinearLayout(this);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = new TextView(this);
        label.setText("细条长度");
        label.setTextSize(14);
        label.setTextColor(L_INK);
        label.setTypeface(label.getTypeface(),
                android.graphics.Typeface.BOLD);
        label.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labelRow.addView(label);
        final TextView val = new TextView(this);
        val.setTextSize(13);
        val.setTextColor(PILL_TEAL);
        val.setTypeface(val.getTypeface(),
                android.graphics.Typeface.BOLD);
        final int cur = FeatureFlags.parseLightSlimLen(
                prefs.getString("lightSlimLen", "61"));
        val.setText(cur + "dp");
        labelRow.addView(val);
        box.addView(labelRow);
        final SeekBar seek = new SeekBar(this);
        seek.setMax(max - min);
        seek.setProgress(cur - min);
        try {
            android.content.res.ColorStateList accent =
                    android.content.res.ColorStateList.valueOf(
                            PILL_TEAL);
            seek.setProgressTintList(accent);
            seek.setThumbTintList(accent);
            seek.setProgressBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(
                            L_LINE));
        } catch (Throwable ignored) {
        }
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        seek.setLayoutParams(slp);
        box.addView(seek);
        seek.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar sb,
                            int progress, boolean fromUser) {
                        val.setText((progress + min) + "dp");
                    }

                    @Override
                    public void onStartTrackingTouch(
                            SeekBar sb) {
                    }

                    @Override
                    public void onStopTrackingTouch(
                            SeekBar sb) {
                        setLightSlimLen(sb.getProgress()
                                + min);
                    }
                });
        return box;
    }

    /** v784: 当前生效的细条顶边比例——只读 prefs
     * 算（不依赖 FeatureFlags 静态加载时机），口径
     * 与 FeatureFlags.lightDotYFrac 一致：lightDotY
     * 存量优先（1%–97% 有效），空/越界回档位。 */
    private float curLightDotYFrac() {
        // v845: 没存过值时按新默认 "0.122"（wei 导出值）。
        String y = prefs.getString("lightDotY", "0.122");
        if (y != null && !y.isEmpty()) {
            try {
                float f = Float.parseFloat(y.trim());
                if (f >= 0.01f && f <= 0.97f) {
                    return f;
                }
            } catch (Throwable ignored) {
            }
        }
        String pos = prefs.getString("lightDotPos", "L0");
        int band = 1;
        if (pos != null && pos.length() >= 2) {
            band = pos.charAt(1) - '0';
            if (band < 0 || band > 2) {
                band = 1;
            }
        }
        return FeatureFlags.posYFrac(band);
    }

    /** v784: 细条上下位置落盘/推送——与长按拖动
     * 完全同源：同一个 prefs 键 lightDotY（签顶占
     * 屏高比例文本 %.3f），档位 lightDotPos 按拖动
     * 落盘同款算法（中心比例定最近一档）同步给设
     * 置页 chips 显示；走 FEATURE_TOGGLE 的
     * pos/yfrac 通道，SystemUI 当场 refreshLightDot
     * 生效。persist=false 时只广播不落盘（滑杆拖动
     * 中的实时跟随），松手 persist=true 落盘。
     * 横屏不吃此值（v749 钉左上），只管竖屏。 */
    private void applyLightDotYFrac(float frac,
            boolean persist) {
        if (frac < 0.06f) {
            frac = 0.06f;
        }
        if (frac > 0.94f) {
            frac = 0.94f;
        }
        String yStr = String.format(java.util.Locale.US,
                "%.3f", frac);
        String cur = prefs.getString("lightDotPos", "L0");
        boolean right = cur != null && cur.startsWith("R");
        int h = getResources().getDisplayMetrics()
                .heightPixels;
        float centerFrac = h > 0
                ? frac + dp(19) / (float) h : frac;
        int band = centerFrac < 0.31f ? 0
                : (centerFrac < 0.59f ? 1 : 2);
        String pos = (right ? "R" : "L") + band;
        if (persist) {
            prefs.edit().putString("lightDotPos", pos)
                    .putString("lightDotY", yStr).commit();
            SettingsStore.saveAll(MainActivity.this);
        }
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "lightDotPos");
        i.putExtra("enabled", true);
        i.putExtra("pos", pos);
        i.putExtra("yfrac", yStr);
        sendBroadcast(i);
        if (persist) {
            refreshLightPosChips();
        }
    }

    /** v784: 细条上下位置滑杆行——样式照细条长度
     * 行（浅色轨行）。量程 = 签顶占屏高 6%–94%
     * （上下各留边，千分刻度保跟随平滑）；拖动中
     * 节流广播让细条实时跟随，松手落盘。 */
    private View buildLightDotPosRow() {
        final int min = 60;
        final int max = 940;
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        // v833: 平铺——去灰底盒（卡身 16 内边距供齐）。
        box.setPadding(0, dp(10), 0, dp(10));
        LinearLayout.LayoutParams blp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(8);
        box.setLayoutParams(blp);
        LinearLayout labelRow = new LinearLayout(this);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = new TextView(this);
        label.setText("上下位置");
        label.setTextSize(14);
        label.setTextColor(L_INK);
        label.setTypeface(label.getTypeface(),
                android.graphics.Typeface.BOLD);
        label.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labelRow.addView(label);
        final TextView val = new TextView(this);
        val.setTextSize(13);
        val.setTextColor(PILL_TEAL);
        val.setTypeface(val.getTypeface(),
                android.graphics.Typeface.BOLD);
        final float cur = curLightDotYFrac();
        val.setText(Math.round(cur * 100) + "%");
        labelRow.addView(val);
        box.addView(labelRow);
        final SeekBar seek = new SeekBar(this);
        seek.setMax(max - min);
        int prog = Math.round(cur * 1000) - min;
        if (prog < 0) {
            prog = 0;
        }
        if (prog > max - min) {
            prog = max - min;
        }
        seek.setProgress(prog);
        try {
            android.content.res.ColorStateList accent =
                    android.content.res.ColorStateList.valueOf(
                            PILL_TEAL);
            seek.setProgressTintList(accent);
            seek.setThumbTintList(accent);
            seek.setProgressBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(
                            L_LINE));
        } catch (Throwable ignored) {
        }
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        seek.setLayoutParams(slp);
        box.addView(seek);
        final float[] lastSent = new float[]{cur};
        seek.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar sb,
                            int progress, boolean fromUser) {
                        float frac = (progress + min)
                                / 1000f;
                        val.setText(Math.round(frac * 100)
                                + "%");
                        // 拖动中实时跟随：变化够量才发
                        // 广播（只推不落盘），免得广播
                        // 风暴把 SystemUI 刷爆。
                        if (fromUser && Math.abs(frac
                                - lastSent[0]) >= 0.003f) {
                            lastSent[0] = frac;
                            applyLightDotYFrac(frac, false);
                        }
                    }

                    @Override
                    public void onStartTrackingTouch(
                            SeekBar sb) {
                    }

                    @Override
                    public void onStopTrackingTouch(
                            SeekBar sb) {
                        float frac = (sb.getProgress()
                                + min) / 1000f;
                        lastSent[0] = frac;
                        applyLightDotYFrac(frac, true);
                    }
                });
        return box;
    }

    /** v706: 细条长度落盘：prefs + 备份 + 广播给
     * SystemUI 即时重排（走 FEATURE_TOGGLE 的 len
     * extra 通道）。 */
    private void setLightSlimLen(int len) {
        prefs.edit().putString("lightSlimLen",
                String.valueOf(len)).commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "lightSlimLen");
        i.putExtra("enabled", true);
        i.putExtra("len", String.valueOf(len));
        sendBroadcast(i);
    }

    /** v815: 当前生效的横屏细条顶边比例——只读
     * prefs 算，口径与 FeatureFlags.lightDotYLandFrac
     * 一致：lightDotYLand 存量优先（6%–94% 有效），
     * 空/越界回默认（≈ v812 写死的离顶 56dp）。 */
    private float curLightDotYLandFrac() {
        String y = prefs.getString("lightDotYLand", "");
        if (y != null && !y.isEmpty()) {
            try {
                float f = Float.parseFloat(y.trim());
                if (f >= 0.06f && f <= 0.94f) {
                    return f;
                }
            } catch (Throwable ignored) {
            }
        }
        return FeatureFlags.LIGHT_DOT_Y_LAND_DEFAULT;
    }

    /** v815: 横屏细条上下位置落盘/推送——独立键
     * lightDotYLand（签顶占屏高比例文本 %.3f），与
     * 竖屏 applyLightDotYFrac 同款保存方式：persist
     * 时 prefs 落盘 + SettingsStore.saveAll 写镜像，
     * 并走 FEATURE_TOGGLE 的 yfrac 通道让 SystemUI
     * 当场 refreshLightDot 生效；拖动中 persist=
     * false 只广播实时跟随。横屏不吃竖屏 lightDotY，
     * 竖屏也不吃此值，两边不脑裂。 */
    private void applyLightDotYLandFrac(float frac,
            boolean persist) {
        if (frac < 0.06f) {
            frac = 0.06f;
        }
        if (frac > 0.94f) {
            frac = 0.94f;
        }
        String yStr = String.format(java.util.Locale.US,
                "%.3f", frac);
        if (persist) {
            prefs.edit().putString("lightDotYLand", yStr)
                    .commit();
            SettingsStore.saveAll(MainActivity.this);
        }
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "lightDotYLand");
        i.putExtra("enabled", true);
        i.putExtra("yfrac", yStr);
        sendBroadcast(i);
    }

    /** v815: 横屏细条上下位置滑杆行——wei 定：就
     * 放在竖屏「上下位置」滑杆的正下方紧挨着。样式
     * 照竖屏行（浅色轨行）；量程 = 签顶占屏高
     * 6%–94%（千分刻度）；拖动中节流广播实时跟随，
     * 松手落盘。 */
    private View buildLightDotLandPosRow() {
        final int min = 60;
        final int max = 940;
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        // v833: 平铺——去灰底盒（卡身 16 内边距供齐）。
        box.setPadding(0, dp(10), 0, dp(10));
        LinearLayout.LayoutParams blp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(8);
        box.setLayoutParams(blp);
        LinearLayout labelRow = new LinearLayout(this);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = new TextView(this);
        label.setText("横屏上下位置");
        label.setTextSize(14);
        label.setTextColor(L_INK);
        label.setTypeface(label.getTypeface(),
                android.graphics.Typeface.BOLD);
        label.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labelRow.addView(label);
        final TextView val = new TextView(this);
        val.setTextSize(13);
        val.setTextColor(PILL_TEAL);
        val.setTypeface(val.getTypeface(),
                android.graphics.Typeface.BOLD);
        final float cur = curLightDotYLandFrac();
        val.setText(Math.round(cur * 100) + "%");
        labelRow.addView(val);
        box.addView(labelRow);
        final SeekBar seek = new SeekBar(this);
        seek.setMax(max - min);
        int prog = Math.round(cur * 1000) - min;
        if (prog < 0) {
            prog = 0;
        }
        if (prog > max - min) {
            prog = max - min;
        }
        seek.setProgress(prog);
        try {
            android.content.res.ColorStateList accent =
                    android.content.res.ColorStateList.valueOf(
                            PILL_TEAL);
            seek.setProgressTintList(accent);
            seek.setThumbTintList(accent);
            seek.setProgressBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(
                            L_LINE));
        } catch (Throwable ignored) {
        }
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        seek.setLayoutParams(slp);
        box.addView(seek);
        final float[] lastSent = new float[]{cur};
        seek.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar sb,
                            int progress, boolean fromUser) {
                        float frac = (progress + min)
                                / 1000f;
                        val.setText(Math.round(frac * 100)
                                + "%");
                        if (fromUser && Math.abs(frac
                                - lastSent[0]) >= 0.003f) {
                            lastSent[0] = frac;
                            applyLightDotYLandFrac(frac,
                                    false);
                        }
                    }

                    @Override
                    public void onStartTrackingTouch(
                            SeekBar sb) {
                    }

                    @Override
                    public void onStopTrackingTouch(
                            SeekBar sb) {
                        float frac = (sb.getProgress()
                                + min) / 1000f;
                        lastSent[0] = frac;
                        applyLightDotYLandFrac(frac, true);
                    }
                });
        return box;
    }

    /** v595: 呼吸灯颜色色点——药丸底就是那一色、白字，
     * 选中加深色描边圈出来。 */
    private TextView buildLightColorChip(final String id,
            String label) {
        TextView chip = buildRecallTtlChip(label);
        fixLightColorChipLayout(chip);
        lightColorChips.put(id, chip);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setLightDotColor(id);
            }
        });
        return chip;
    }

    /** v839: 颜色行七点收口——单行禁换行 + 横向内边
     * 距/间距略收（14→10dp、8→6dp）。原口径下七点
     * 自然宽超过卡内宽，横排 LinearLayout 把行尾的
     * 「自定义」挤窄、三字竖排撑成高药丸（wei：「都
     * 变形了」）；收口后七点同高同形、文字横排居中。 */
    private void fixLightColorChipLayout(TextView chip) {
        chip.setSingleLine(true);
        chip.setPadding(dp(10), dp(7), dp(10), dp(7));
        LinearLayout.LayoutParams lp =
                (LinearLayout.LayoutParams)
                        chip.getLayoutParams();
        lp.rightMargin = dp(6);
        chip.setLayoutParams(lp);
    }

    private void paintLightColorChip(TextView chip, String id,
            boolean sel) {
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable();
        bg.setColor(FeatureFlags.lightDotColorValue(id));
        bg.setCornerRadius(dp(999));
        if (sel) {
            bg.setStroke(dp(2), PILL_TEAL);
        }
        chip.setBackground(bg);
        chip.setTextColor(Color.WHITE);
    }

    /** v833: 外观卡头右侧摘要标——「<颜色>色 · 面板
     * <行数> 行」（预览定稿样式）；自定义色显示「自
     * 定义」。颜色变化（refreshLightColorChips）与面
     * 板外观落盘（saveLightPanelStyle）后各刷一次。 */
    private void refreshLightHeadSummary() {
        if (lightHeadSummary == null) {
            return;
        }
        String raw = prefs.getString("lightDotColor",
                "blue");
        int cur = FeatureFlags.resolveDotColorInt(raw);
        String name = "自定义";
        String[][] presets = new String[][]{
                {"blue", "蓝"}, {"green", "绿"},
                {"purple", "紫"}, {"orange", "橙"},
                {"pink", "粉"}, {"cyan", "青"}};
        for (String[] p : presets) {
            if (FeatureFlags.lightDotColorValue(p[0]) == cur) {
                name = p[1] + "色";
                break;
            }
        }
        int rows = FeatureFlags.lightPanelStyleValues(
                prefs.getString("lightPanelStyle", null))[1];
        lightHeadSummary.setText(name + " · 面板 " + rows + " 行");
    }

    private void refreshLightColorChips() {
        // v819: 选中态按「解析后的生效色」算——预设点
        // 亮 = 它的色值等于生效色；当前色不属于任何
        // 预设（自定义色）时亮「自定义」点。存量预设
        // 名与新写入的 ARGB 十进制串都走同一个解析口
        // FeatureFlags.resolveDotColorInt。
        String raw = prefs.getString("lightDotColor",
                "blue");
        int cur = FeatureFlags.resolveDotColorInt(raw);
        boolean custom = true;
        for (java.util.Map.Entry<String, TextView> e
                : lightColorChips.entrySet()) {
            boolean sel = FeatureFlags.lightDotColorValue(
                    e.getKey()) == cur;
            if (sel) {
                custom = false;
            }
            paintLightColorChip(e.getValue(), e.getKey(),
                    sel);
        }
        if (lightCustomChip != null) {
            // v839: 自定义点着色定版——当前生效色就是
            // 自定义色时：填该色 + 青绿选中环 + 白字；
            // 否则回标准未选样子（浅灰底 + 细线描边 +
            // 灰字，与 paintRecallTtlChip 未选口径同）。
            android.graphics.drawable.GradientDrawable bg =
                    new android.graphics.drawable
                            .GradientDrawable();
            bg.setCornerRadius(dp(999));
            if (custom) {
                bg.setColor(cur);
                bg.setStroke(dp(2), PILL_TEAL);
                lightCustomChip.setBackground(bg);
                lightCustomChip.setTextColor(Color.WHITE);
            } else {
                bg.setColor(L_TRACK);
                bg.setStroke(dp(1), L_LINE);
                lightCustomChip.setBackground(bg);
                lightCustomChip.setTextColor(L_SUB);
            }
        }
        refreshLightHeadSummary();
    }

    /** v595: 呼吸灯颜色落盘：prefs + 备份 + 广播给
     * SystemUI 立即换色（字符串键走 FEATURE_TOGGLE 的
     * color extra 通道，同 setLightDotPos 口径）。
     * v819: 预设点也把色值写成 ARGB 十进制串存进同
     * 一个键 lightDotColor（键从此只存数字或老存量
     * 的预设名，解析口在 FeatureFlags）。 */
    private void setLightDotColor(String id) {
        String val = String.valueOf(
                FeatureFlags.lightDotColorValue(id));
        prefs.edit().putString("lightDotColor", val)
                .commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "lightDotColor");
        i.putExtra("enabled", true);
        i.putExtra("color", val);
        sendBroadcast(i);
        refreshLightColorChips();
    }

    /** v819: 自定义色落盘——与预设同一键、同一通道，
     * 只是值来自取色弹窗定的 ARGB。 */
    private void setLightDotCustomColor(int argb) {
        String val = String.valueOf(argb);
        prefs.edit().putString("lightDotColor", val)
                .commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "lightDotColor");
        i.putExtra("enabled", true);
        i.putExtra("color", val);
        sendBroadcast(i);
        refreshLightColorChips();
    }

    /** v819: 取色弹窗一行滑杆（标签 + 滑杆 + 数值），
     * 值变化回调给弹窗自己同步 HSV/RGB 两组与预览块。 */
    private SeekBar addPickerSlider(LinearLayout box,
            String label, int max, int value,
            final android.widget.SeekBar
                    .OnSeekBarChangeListener l) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView lab = new TextView(this);
        lab.setText(label);
        lab.setTextSize(13);
        lab.setTextColor(L_INK);
        lab.setLayoutParams(new LinearLayout.LayoutParams(
                dp(28), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(lab);
        SeekBar seek = new SeekBar(this);
        seek.setMax(max);
        seek.setProgress(value);
        seek.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        seek.setOnSeekBarChangeListener(l);
        row.addView(seek);
        box.addView(row);
        return seek;
    }

    /** v819: 自定义取色弹窗——原生自绘（无外部库）：
     * 顶部预览块 + HSV 三滑杆 + RGB 三滑杆，两组互
     * 相换算同步；确定才落盘（setLightDotCustomColor），
     * 取消不动现有颜色。初始色 = 当前生效色。 */
    private void showLightColorPicker() {
        final int start = FeatureFlags.resolveDotColorInt(
                prefs.getString("lightDotColor", "blue"));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(4));
        final View preview = new View(this);
        preview.setBackground(rounded(start, dp(10)));
        LinearLayout.LayoutParams plp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(44));
        plp.bottomMargin = dp(10);
        preview.setLayoutParams(plp);
        box.addView(preview);
        float[] hsv = new float[3];
        Color.colorToHSV(start, hsv);
        final int[] rgb = new int[]{
                Color.red(start), Color.green(start),
                Color.blue(start)};
        final float[] hsva = new float[]{
                hsv[0], hsv[1], hsv[2]};
        final boolean[] syncing = new boolean[]{false};
        final SeekBar[] bars = new SeekBar[6];
        final Runnable[] apply = new Runnable[1];
        apply[0] = new Runnable() {
            @Override
            public void run() {
                if (syncing[0]) {
                    return;
                }
                syncing[0] = true;
                int c = Color.HSVToColor(new float[]{
                        hsva[0], hsva[1], hsva[2]});
                rgb[0] = Color.red(c);
                rgb[1] = Color.green(c);
                rgb[2] = Color.blue(c);
                bars[3].setProgress(rgb[0]);
                bars[4].setProgress(rgb[1]);
                bars[5].setProgress(rgb[2]);
                preview.setBackground(rounded(c, dp(10)));
                syncing[0] = false;
            }
        };
        bars[0] = addPickerSlider(box, "色相", 360,
                Math.round(hsva[0]),
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar sb,
                            int p, boolean fromUser) {
                        if (fromUser && !syncing[0]) {
                            hsva[0] = p;
                            apply[0].run();
                        }
                    }

                    @Override
                    public void onStartTrackingTouch(
                            SeekBar sb) {
                    }

                    @Override
                    public void onStopTrackingTouch(
                            SeekBar sb) {
                    }
                });
        bars[1] = addPickerSlider(box, "饱和", 100,
                Math.round(hsva[1] * 100),
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar sb,
                            int p, boolean fromUser) {
                        if (fromUser && !syncing[0]) {
                            hsva[1] = p / 100f;
                            apply[0].run();
                        }
                    }

                    @Override
                    public void onStartTrackingTouch(
                            SeekBar sb) {
                    }

                    @Override
                    public void onStopTrackingTouch(
                            SeekBar sb) {
                    }
                });
        bars[2] = addPickerSlider(box, "明度", 100,
                Math.round(hsva[2] * 100),
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar sb,
                            int p, boolean fromUser) {
                        if (fromUser && !syncing[0]) {
                            hsva[2] = p / 100f;
                            apply[0].run();
                        }
                    }

                    @Override
                    public void onStartTrackingTouch(
                            SeekBar sb) {
                    }

                    @Override
                    public void onStopTrackingTouch(
                            SeekBar sb) {
                    }
                });
        for (int k = 0; k < 3; k++) {
            final int idx = k;
            String[] names = new String[]{"红", "绿", "蓝"};
            bars[3 + k] = addPickerSlider(box, names[k], 255,
                    rgb[k],
                    new SeekBar.OnSeekBarChangeListener() {
                        @Override
                        public void onProgressChanged(
                                SeekBar sb, int p,
                                boolean fromUser) {
                            if (fromUser && !syncing[0]) {
                                rgb[idx] = p;
                                int c = Color.rgb(rgb[0],
                                        rgb[1], rgb[2]);
                                Color.colorToHSV(c, hsva);
                                syncing[0] = true;
                                bars[0].setProgress(
                                        Math.round(hsva[0]));
                                bars[1].setProgress(Math
                                        .round(hsva[1] * 100));
                                bars[2].setProgress(Math
                                        .round(hsva[2] * 100));
                                preview.setBackground(
                                        rounded(c, dp(10)));
                                syncing[0] = false;
                            }
                        }

                        @Override
                        public void onStartTrackingTouch(
                                SeekBar sb) {
                        }

                        @Override
                        public void onStopTrackingTouch(
                                SeekBar sb) {
                        }
                    });
        }
        new AlertDialog.Builder(this)
                .setTitle("自定义呼吸灯颜色")
                .setView(box)
                .setPositiveButton("确定",
                        new android.content.DialogInterface
                                .OnClickListener() {
                            @Override
                            public void onClick(
                                    android.content
                                            .DialogInterface d,
                                    int w) {
                                setLightDotCustomColor(
                                        Color.rgb(rgb[0],
                                                rgb[1],
                                                rgb[2]));
                            }
                        })
                .setNegativeButton("取消", null)
                .show();
    }

    /** v567: 面板外观落盘：五项打包成 lightPanelStyle
     * 字符串——prefs + 备份 + 广播给 SystemUI 对齐（与
     * setLightDotPos 同通道）。 */
    private void saveLightPanelStyle() {
        String packed = FeatureFlags.parseLightPanelStyle(
                lightStyleVals[0] + "," + lightStyleVals[1]
                        + "," + lightStyleVals[2] + ","
                        + lightStyleVals[3] + ","
                        + lightStyleVals[4]);
        prefs.edit().putString("lightPanelStyle", packed)
                .commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "lightPanelStyle");
        i.putExtra("enabled", true);
        i.putExtra("style", packed);
        sendBroadcast(i);
        refreshLightHeadSummary();
    }

    /** v567: 面板外观滑条行——样式照外观滑条（透明白底
     * 圆角 16、白字白滑条，嵌在彩色卡里）。拖动只改本地
     * 值与数字，松手才落盘广播（面板不在眼前，不做直播
     * 预览）。idx 对应 lightStyleVals 的下标。 */
    private View buildLightStyleSliderRow(final String labelText,
            final int idx, final int min, final int max,
            final String unit) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        // v572: 浅色行（本构建器只在轻气泡卡里用）。
        // v833: 平铺——去灰底盒（卡身 16 内边距供齐）。
        box.setPadding(0, dp(10), 0, dp(10));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(8);
        box.setLayoutParams(blp);

        LinearLayout labelRow = new LinearLayout(this);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = new TextView(this);
        label.setText(labelText);
        label.setTextSize(14);
        label.setTextColor(L_INK);
        label.setTypeface(label.getTypeface(),
                android.graphics.Typeface.BOLD);
        label.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        labelRow.addView(label);
        final TextView val = new TextView(this);
        val.setTextSize(13);
        val.setTextColor(PILL_TEAL);
        val.setTypeface(val.getTypeface(),
                android.graphics.Typeface.BOLD);
        val.setText(lightStyleVals[idx] + unit);
        labelRow.addView(val);
        box.addView(labelRow);

        final SeekBar seek = new SeekBar(this);
        seek.setMax(max - min);
        seek.setProgress(lightStyleVals[idx] - min);
        try {
            android.content.res.ColorStateList accent =
                    android.content.res.ColorStateList.valueOf(
                            PILL_TEAL);
            seek.setProgressTintList(accent);
            seek.setThumbTintList(accent);
            seek.setProgressBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(
                            L_LINE));
        } catch (Throwable ignored) {
        }
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(6);
        seek.setLayoutParams(slp);
        box.addView(seek);
        seek.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar s,
                            int progress, boolean fromUser) {
                        lightStyleVals[idx] = progress + min;
                        val.setText(lightStyleVals[idx] + unit);
                    }

                    @Override
                    public void onStartTrackingTouch(SeekBar s) {
                    }

                    @Override
                    public void onStopTrackingTouch(SeekBar s) {
                        saveLightPanelStyle();
                    }
                });
        return box;
    }

    // ================= 试听 =================


    // ================= 自定义文件 =================


    @Override
    protected void onActivityResult(int requestCode, int resultCode,
            Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_PERSONA) {
            if (resultCode == RESULT_OK && data != null
                    && data.getData() != null) {
                final Uri uri = data.getData();
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        final String err =
                                importPersonaImage(uri);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (err == null) {
                                    refreshPersonaPreview();
                                    Toast.makeText(
                                            MainActivity.this,
                                            "形象头像已设置",
                                            Toast.LENGTH_SHORT)
                                            .show();
                                } else {
                                    Toast.makeText(
                                            MainActivity.this,
                                            err,
                                            Toast.LENGTH_LONG)
                                            .show();
                                }
                            }
                        });
                    }
                }).start();
            }
            return;
        }
        // v843: 导出配置——把先前组装好的 JSON 写进
        // 用户在系统文件选择器里选的位置。
        if (requestCode == REQ_EXPORT_CONFIG) {
            if (resultCode == RESULT_OK && data != null
                    && data.getData() != null
                    && pendingExportJson != null) {
                final Uri uri = data.getData();
                final String json = pendingExportJson;
                pendingExportJson = null;
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        boolean ok = false;
                        try {
                            java.io.OutputStream out =
                                    getContentResolver()
                                            .openOutputStream(
                                                    uri, "wt");
                            if (out != null) {
                                out.write(json.getBytes(
                                        "UTF-8"));
                                out.flush();
                                out.close();
                                ok = true;
                            }
                        } catch (Throwable ignored) {
                        }
                        final boolean fOk = ok;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                Toast.makeText(
                                        MainActivity.this,
                                        fOk ? "导出完成"
                                                : "导出失败",
                                        Toast.LENGTH_SHORT)
                                        .show();
                            }
                        });
                    }
                }).start();
            } else {
                pendingExportJson = null;
            }
            return;
        }
        // v843: 导入配置——读文件 → 校验 → 弹确认 →
        // 确认了才覆盖（showImportConfirmDialog）。
        if (requestCode == REQ_IMPORT_CONFIG) {
            if (resultCode == RESULT_OK && data != null
                    && data.getData() != null) {
                final Uri uri = data.getData();
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        String text = null;
                        try {
                            java.io.InputStream in =
                                    getContentResolver()
                                            .openInputStream(
                                                    uri);
                            if (in != null) {
                                java.io.ByteArrayOutputStream
                                        bos =
                                        new java.io
                                                .ByteArrayOutputStream();
                                byte[] buf = new byte[8192];
                                int n;
                                int total = 0;
                                while ((n = in.read(buf)) > 0) {
                                    total += n;
                                    if (total > 8 * 1024
                                            * 1024) {
                                        break;
                                    }
                                    bos.write(buf, 0, n);
                                }
                                in.close();
                                if (total <= 8 * 1024 * 1024) {
                                    text = new String(
                                            bos.toByteArray(),
                                            "UTF-8");
                                }
                            }
                        } catch (Throwable ignored) {
                        }
                        final String fText = text;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                handleImportedText(fText);
                            }
                        });
                    }
                }).start();
            }
            return;
        }
    }

    // ================= v628 摘要形象 =================

    private void openPersonaPicker() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            startActivityForResult(i, REQ_PICK_PERSONA);
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("image/*");
                startActivityForResult(i, REQ_PICK_PERSONA);
            } catch (Throwable t2) {
                Toast.makeText(this, "打不开文件选择器",
                        Toast.LENGTH_SHORT).show();
            }
        }
    }

    /** 圆形裁切（设置页预览 + 落盘前的方图处理共用）。 */
    private static android.graphics.Bitmap personaCircle(
            android.graphics.Bitmap src, int size) {
        int w = src.getWidth(), h = src.getHeight();
        int side = Math.min(w, h);
        android.graphics.Bitmap sq =
                android.graphics.Bitmap.createBitmap(
                        src, (w - side) / 2, (h - side) / 2,
                        side, side);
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

    private void refreshPersonaPreview() {
        if (personaPreview == null) {
            return;
        }
        java.io.File f = new java.io.File(
                getFilesDir(), PERSONA_INTERNAL);
        android.graphics.Bitmap bmp = f.isFile()
                ? android.graphics.BitmapFactory.decodeFile(
                        f.getAbsolutePath()) : null;
        if (bmp != null) {
            personaPreview.setBackground(null);
            personaPreview.setImageBitmap(
                    personaCircle(bmp, 96));
        } else {
            personaPreview.setImageBitmap(null);
            personaPreview.setBackground(rounded(
                    Color.rgb(226, 232, 240), dp(999)));
        }
    }

    // v723: 原提示音的两个文件拷贝 helper——气泡提示音功能
    // 已删，但 v628 摘要形象（importPersonaImage /
    // personaWriteName）一直在借用它们把文件拷进公开目录，
    // 故保留（名字带 sound 是历史遗留，语义是通用拷贝）。

    private boolean soundCopyFile(File src, File dst) {
        try {
            File parent = dst.getParentFile();
            if (parent != null) {
                parent.mkdirs();
            }
            InputStream in = new FileInputStream(src);
            try {
                OutputStream out = new FileOutputStream(dst);
                try {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                    }
                } finally {
                    out.close();
                }
            } finally {
                in.close();
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 普通写不进 /sdcard/flymebobo 时走 su（同 SettingsStore
     * 的兜底：root 机上一定能写，chmod 644 让 SystemUI 能读）。 */
    private boolean soundCopyViaSu(File src, File dst) {
        try {
            String cmd = "mkdir -p " + SettingsStore.DIR_PUBLIC
                    + " && cp " + src.getAbsolutePath() + " "
                    + dst.getAbsolutePath() + " && chmod 644 "
                    + dst.getAbsolutePath();
            Process p = Runtime.getRuntime().exec(
                    new String[]{"su", "-c", cmd});
            p.waitFor();
            return dst.isFile() && dst.length() > 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 选中的图片：裁方缩到 192，内部一份（设置预览）、
     * 公开目录一份（SystemUI 读）。成功返回 null。 */
    private String importPersonaImage(Uri uri) {
        android.graphics.Bitmap raw;
        try {
            InputStream in = getContentResolver()
                    .openInputStream(uri);
            if (in == null) {
                return "读不到这个文件";
            }
            try {
                raw = android.graphics.BitmapFactory
                        .decodeStream(in);
            } finally {
                in.close();
            }
        } catch (Throwable t) {
            return "读取失败：" + t.getMessage();
        }
        if (raw == null) {
            return "这不是一张能读的图片";
        }
        int side = Math.min(raw.getWidth(), raw.getHeight());
        android.graphics.Bitmap sq =
                android.graphics.Bitmap.createScaledBitmap(
                        android.graphics.Bitmap.createBitmap(
                                raw, (raw.getWidth() - side) / 2,
                                (raw.getHeight() - side) / 2,
                                side, side),
                        192, 192, true);
        java.io.File internal = new java.io.File(
                getFilesDir(), PERSONA_INTERNAL);
        try {
            OutputStream out = new FileOutputStream(internal);
            try {
                sq.compress(
                        android.graphics.Bitmap.CompressFormat
                                .PNG, 100, out);
            } finally {
                out.close();
            }
        } catch (Throwable t) {
            return "保存失败：" + t.getMessage();
        }
        java.io.File pub = new java.io.File(
                SettingsStore.DIR_PUBLIC, "persona.png");
        boolean ok = soundCopyFile(internal, pub)
                && pub.isFile() && pub.length() > 0;
        if (!ok) {
            ok = soundCopyViaSu(internal, pub);
        }
        if (!ok) {
            return "保存失败：公开目录写不进去";
        }
        personaWriteName();
        return null;
    }

    /** 名字写公开目录 persona.txt（SystemUI 读）。 */
    private void personaWriteName() {
        try {
            String name = getSharedPreferences(
                    "flymebobo_ai", MODE_PRIVATE).getString(
                    "aiPersonaName", "");
            java.io.File tmp = new java.io.File(
                    getFilesDir(), "persona_name.txt");
            OutputStream out = new FileOutputStream(tmp);
            try {
                out.write(name.getBytes("UTF-8"));
            } finally {
                out.close();
            }
            java.io.File pub = new java.io.File(
                    SettingsStore.DIR_PUBLIC, "persona.txt");
            if (!soundCopyFile(tmp, pub)) {
                soundCopyViaSu(tmp, pub);
            }
        } catch (Throwable ignored) {
        }
    }

    private void clearPersona() {
        try {
            new java.io.File(getFilesDir(), PERSONA_INTERNAL)
                    .delete();
            new java.io.File(SettingsStore.DIR_PUBLIC,
                    "persona.png").delete();
            new java.io.File(SettingsStore.DIR_PUBLIC,
                    "persona.txt").delete();
            try {
                Runtime.getRuntime().exec(new String[]{
                        "su", "-c", "rm -f "
                                + SettingsStore.DIR_PUBLIC
                                + "/persona.png "
                                + SettingsStore.DIR_PUBLIC
                                + "/persona.txt"});
            } catch (Throwable ignored) {
            }
            getSharedPreferences("flymebobo_ai", MODE_PRIVATE)
                    .edit().remove("aiPersonaName").apply();
            if (personaNameIn != null) {
                personaNameIn.setText("");
            }
            refreshPersonaPreview();
            Toast.makeText(this, "已清除形象",
                    Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }


    // ================= 按应用（卡内） =================


    // ================= 提示音状态读 =================


    /** 卡内整行布局参数。v833: 左右边距归零——静默规
     * 则卡身统一 16 内边距供齐。 */
    private LinearLayout.LayoutParams quietRowLp() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    // ================= 临时静默（卡内） =================

    private void startQuietTicker() {
        if (!quietTicking) {
            quietTicking = true;
            quietTicker.removeCallbacks(quietTick);
            quietTicker.postDelayed(quietTick, 1000);
        }
    }

    private void stopQuietTicker() {
        quietTicking = false;
        quietTicker.removeCallbacks(quietTick);
    }

    /** v836: 展开/收起临时静默的展开区（与「应用规
     * 则」同款：visibility + 箭头原地翻转）。 */
    private void setQuietSilenceExpanded(boolean open) {
        quietSilenceOpen[0] = open;
        if (quietSilenceBlock != null) {
            quietSilenceBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(quietSilenceChev, open);
    }

    /** v836: 临时静默展开区的按钮行——[关闭][30 分钟]
     * [1 小时][2 小时][4 小时] 五颗药丸（与原时长药
     * 丸同款着色：选中 = 青绿实底白字加粗，未选 =
     * 浅灰底灰字，12dp 圆角）。未开启时「关闭」选中、
     * 时长档高亮存量所选；静默中改为正在跑的时长选
     * 中、「关闭」可点。点时长 = 以该时长开启/重启
     * 并收起，点「关闭」= 提前取消并收起。状态签名
     * 变了才重建（refreshQuietSilence 调用）。 */
    private void buildQuietSilenceButtons() {
        if (quietSilenceBtnBox == null) {
            return;
        }
        TempSilence.State s = TempSilence.readState(this);
        boolean active = s.active();
        String key = active + "|" + s.minutes + "|"
                + quietSelectedMinutes;
        if (key.equals(quietSilenceBtnKey)
                && quietSilenceBtnBox.getChildCount() > 0) {
            return;
        }
        quietSilenceBtnKey = key;
        quietSilenceBtnBox.removeAllViews();
        TextView off = quietSilenceButton("关闭", !active,
                active ? new Runnable() {
                    @Override
                    public void run() {
                        cancelQuietSilence();
                    }
                } : null);
        quietSilenceBtnBox.addView(off);
        int[] durations = {30, 60, 120, 240};
        for (int i = 0; i < durations.length; i++) {
            final int min = durations[i];
            boolean sel = active ? min == s.minutes
                    : min == quietSelectedMinutes;
            TextView chip = quietSilenceButton(
                    formatQuietDuration(min), sel,
                    new Runnable() {
                        @Override
                        public void run() {
                            startQuietSilence(min);
                        }
                    });
            LinearLayout.LayoutParams p =
                    (LinearLayout.LayoutParams)
                            chip.getLayoutParams();
            p.leftMargin = dp(8);
            chip.setLayoutParams(p);
            quietSilenceBtnBox.addView(chip);
        }
    }

    private TextView quietSilenceButton(String label,
            boolean sel, final Runnable action) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setGravity(Gravity.CENTER);
        chip.setTextSize(14);
        chip.setTextColor(sel ? Color.WHITE : L_SUB);
        if (sel) {
            chip.setTypeface(chip.getTypeface(),
                    android.graphics.Typeface.BOLD);
        }
        chip.setBackground(rounded(sel ? PILL_TEAL : PILL_GREY,
                dp(12)));
        chip.setPadding(0, dp(10), 0, dp(10));
        chip.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (action != null) {
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    action.run();
                }
            });
        }
        return chip;
    }

    /** v836: 以所选时长开启/重启临时静默（展开区时长
     * 按钮）：先把时长记下并落盘（存量键不变，其他
     * 消费方读到的就是最后所选），再走原整宽按钮的
     * 开启支；选完收起展开区。 */
    private void startQuietSilence(int minutes) {
        quietSelectedMinutes = minutes;
        persistQuietSettings();
        silenceExitAnimPending = false;
        quietTicker.removeCallbacks(silenceExitAnimFallback);
        TempSilence.start(this, minutes);
        TempSilence.State now = TempSilence.readState(this);
        if (now.active()) {
            // 开启成功才播全屏动画（定稿版）。
            showSilenceStartAnim(now.until);
        }
        if (now.linkDnd && !policyGranted()) {
            Toast.makeText(this,
                    "已静默；勿扰没同步开（还没授权，"
                            + "见下方提示）",
                    Toast.LENGTH_LONG).show();
        }
        setQuietSilenceExpanded(false);
        refreshQuietSilence();
    }

    /** v836: 提前取消临时静默（展开区「关闭」按钮）：
     * 与原整宽按钮的取消支同序——先 arm 退出回执再
     * end()，SystemUI 在状态广播时 flush 并回传真实
     * 条数，接收器据此播退出动画（兜底 1.5s）。 */
    private void cancelQuietSilence() {
        silenceExitAnimPending = true;
        silenceExitAnimPendingAt = System.currentTimeMillis();
        quietTicker.removeCallbacks(silenceExitAnimFallback);
        quietTicker.postDelayed(silenceExitAnimFallback, 1500);
        TempSilence.end(this, "cancel");
        setQuietSilenceExpanded(false);
        refreshQuietSilence();
    }

    /** v836: 时长格式：30 分钟 / 1 小时 / 1 小时 30 分
     * / 2 小时 …（滑杆值标与开关行副文案共用）。 */
    private static String formatQuietDuration(int minutes) {
        if (minutes < 60) {
            return minutes + " 分钟";
        }
        int h = minutes / 60;
        int m = minutes % 60;
        return m == 0 ? h + " 小时" : h + " 小时 " + m + " 分";
    }

    private void persistQuietSettings() {
        // 来电已全面走系统原生，静默不再管来电：callBreak
        // 恒传 true（TempSilence 侧该参数仅剩存量兼容）。
        TempSilence.updateSettings(this, quietSelectedMinutes,
                quietLinkRow.on, true);
    }

    private boolean policyGranted() {
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(Context.NOTIFICATION_SERVICE);
            return nm != null
                    && nm.isNotificationPolicyAccessGranted();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void refreshQuietSilence() {
        if (quietSilenceStateVal == null) {
            return;
        }
        // 与 TempSilenceActivity.refresh 同语义：先对账（过期/
        // 手动关勿扰都会在这里收尾，两条路径幂等）。
        TempSilence.onInterruptionFilterChanged(this);
        TempSilence.State s = TempSilence.readState(this);
        if (s.until != 0 && !s.active()) {
            TempSilence.end(this, "expired");
            s = TempSilence.readState(this);
        }
        boolean active = s.active();
        // v836: 状态只走菜单栏右值（未开启 / 剩 X 分
        // 钟，与展开区按钮行的选中态互为镜像）。
        if (active) {
            long remainMs = s.until - System.currentTimeMillis();
            long remainMin = Math.max(1,
                    (remainMs + 59999) / 60000);
            quietSilenceStateVal.setText("剩 " + remainMin
                    + " 分钟");
        } else {
            quietSilenceStateVal.setText("未开启");
        }
        quietDndHint.setVisibility(s.linkDnd && !policyGranted()
                ? View.VISIBLE : View.GONE);
        quietLinkRow.setOn(s.linkDnd);
        if (quietSelectedMinutes != s.minutes) {
            quietSelectedMinutes = s.minutes;
        }
        buildQuietSilenceButtons();
    }

    private static String formatQuietRemain(long ms) {
        long sec = Math.max(0, ms / 1000);
        long h = sec / 3600;
        long m = (sec % 3600) / 60;
        long ss = sec % 60;
        if (h > 0) {
            return h + ":" + pad2(m) + ":" + pad2(ss);
        }
        return pad2(m) + ":" + pad2(ss);
    }

    private static String pad2(long v) {
        return v < 10 ? "0" + v : String.valueOf(v);
    }

    /**
     * v528 定稿、v529 抽成共享实现、v531 换 v2 设计：全屏
     * 开启回执动画（渐变幕布 + 圆形插画，构建与时间线在
     * SilenceAnim 里）。App 内走这里（decorView），SystemUI
     * 侧走同一个构建器，两条路一个样。只在开启成功时播。
     */
    private void showSilenceStartAnim(long untilMs) {
        showFullscreenAnim(SilenceAnim.SILENCE,
                SilenceAnim.subtitleTimed(untilMs));
    }

    /** v533: the silence EXIT receipt (wei: 跟场景退出同款)
     * — same builder, moon illustration, exit copy. Played
     * in-app only for this page's own cancel tap, with the
     * flushed count SystemUI broadcast back; expiry and the
     * DND-off road are receipted by SystemUI itself. */
    private void showSilenceExitAnim(int flushed) {
        showFullscreenAnim(SilenceAnim.SILENCE_EXIT,
                flushed > 0
                        ? SilenceAnim.subtitleSilenceExitFlushed(
                                flushed)
                        : SilenceAnim.subtitleSilenceExitEmpty());
    }

    /** v531: 在设置里拨开「场景模式」开关时播的 B 版全屏
     * 动画（wei 拍板：开关动画用全屏版；进游戏时 SystemUI
     * 侧播同款，两个触发点视觉完全一致）。关开关不播。
     * v541: 与 SystemUI 的进/出场景动画共用 30 分钟冷却
     * （SceneAnimCooldown），冷却中只跳动画、开关照常生效；
     * 真播了才记时间并广播给 SystemUI 同步。 */
    private void showSceneStartAnim() {
        long remain = SceneAnimCooldown.remainingMs();
        if (remain > 0) {
            FileLog.i("SceneAnim cooldown skip (settings), "
                    + (remain / 60000) + " min left");
            return;
        }
        boolean played = showFullscreenAnim(SilenceAnim.SCENE,
                SilenceAnim.subtitleScene());
        if (played) {
            long ts = SceneAnimCooldown.markPlayed();
            try {
                Intent i = new Intent(
                        NotificationService.ACTION_SCENE_ANIM);
                i.putExtra("ts", ts);
                sendBroadcast(i);
            } catch (Throwable ignored) {
            }
        }
    }

    /** v541: 返回是否真的把动画播出去了（showSceneStartAnim
     * 靠它决定记不记冷却时间）；老调用方忽略返回值。 */
    private boolean showFullscreenAnim(SilenceAnim.Style style,
            String subtitle) {
        try {
            final ViewGroup decor =
                    (ViewGroup) getWindow().getDecorView();
            View old = decor.findViewWithTag(SilenceAnim.TAG);
            if (old != null) {
                decor.removeView(old);
            }
            final SilenceAnim.Handle[] hh =
                    new SilenceAnim.Handle[1];
            SilenceAnim.Handle h = SilenceAnim.create(this,
                    style, subtitle,
                    new Runnable() {
                        @Override
                        public void run() {
                            if (hh[0] != null
                                    && hh[0].veil.getParent()
                                            != null) {
                                decor.removeView(hh[0].veil);
                            }
                        }
                    });
            hh[0] = h;
            decor.addView(h.veil, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            h.play();
            return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    // ================= 应用名单（卡内） =================

    private void ensureQuietAppsLoaded() {
        if (quietAppsLoaded || quietAppsLoading
                || quietListBox == null) {
            return;
        }
        quietAppsLoading = true;
        final TextView loading = new TextView(this);
        loading.setText("正在读取应用列表…");
        loading.setTextSize(13);
        loading.setTextColor(Color.argb(230, 255, 255, 255));
        loading.setPadding(0, dp(16), 0, dp(8));
        loading.setGravity(Gravity.CENTER);
        quietListBox.addView(loading);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<QuietAppEntry> apps = loadQuietApps();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        quietListBox.removeView(loading);
                        quietAllApps.addAll(apps);
                        for (QuietAppEntry e : apps) {
                            View row = buildQuietAppRow(e);
                            quietRowViews.put(e.pkg, row);
                            quietListBox.addView(row);
                        }
                        quietAppsLoaded = true;
                        quietAppsLoading = false;
                        recomputeQuietPinned();
                        applyQuietFilter();
                        refreshSceneLinkage();
                    }
                });
            }
        }).start();
    }

    /** 全部已安装应用（用户 + 系统，同旧两页）：已设过名单的
     * 排前面，再用户应用、系统应用，组内按名称。 */
    private List<QuietAppEntry> loadQuietApps() {
        PackageManager pm = getPackageManager();
        List<QuietAppEntry> apps = new ArrayList<>();
        try {
            List<ApplicationInfo> ais =
                    pm.getInstalledApplications(0);
            for (ApplicationInfo ai : ais) {
                if (ai == null || ai.packageName == null) {
                    continue;
                }
                QuietAppEntry e = new QuietAppEntry();
                e.pkg = ai.packageName;
                CharSequence label = pm.getApplicationLabel(ai);
                e.label = label == null ? ai.packageName
                        : label.toString();
                e.system = (ai.flags & (ApplicationInfo.FLAG_SYSTEM
                        | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))
                        != 0;
                try {
                    e.icon = pm.getApplicationIcon(ai);
                } catch (Throwable ignored) {
                }
                apps.add(e);
            }
        } catch (Throwable ignored) {
        }
        final Collator collator = Collator.getInstance(Locale.CHINA);
        Collections.sort(apps, new Comparator<QuietAppEntry>() {
            @Override
            public int compare(QuietAppEntry a, QuietAppEntry b) {
                int ra = rank(a);
                int rb = rank(b);
                if (ra != rb) {
                    return ra - rb;
                }
                return collator.compare(a.label, b.label);
            }

            private int rank(QuietAppEntry e) {
                if (quietRules.containsKey(e.pkg)
                        || quietScene.containsKey(e.pkg)
                        || SceneExceptions.effective(quietScene, e.pkg)
                                == SceneExceptions.BREAK) {
                    return 0;
                }
                return e.system ? 2 : 1;
            }
        });
        return apps;
    }

    /** v833: 「全部应用」的默认行——原 v558 默认行拆
     * 开后的下半段，住在名单展开区首行。
     * v836: wei 指正展开区里「你只有场景里」——平时档
     * 在这里补回一排（与逐应用行同构：平时在上、场景
     * 里在下），写的仍是 KEY_DEFAULT，与卡首大药丸是
     * 同一个设定，两处在 refreshQuietRuleSegs 里互刷。
     * 「场景里」登记口径与旧默认行一字未动
     * （quietSceneSegRows/quietSceneSegs +
     * refreshSceneLinkage），场景模式总开关的置灰联动
     * 照旧管到这一行。 */
    private View buildQuietDefaultSceneRow() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView label = new TextView(this);
        label.setText("全部应用");
        label.setTextSize(13);
        label.setTextColor(L_SUB);
        LinearLayout.LayoutParams llp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(10);
        llp.bottomMargin = dp(2);
        label.setLayoutParams(llp);
        box.addView(label);
        // v836: 平时档补回——与卡首大药丸同一设定
        // （KEY_DEFAULT），标签用默认行专用三档
        // （弹出/收纳/永不弹），不走逐应用行的翻面
        // 逻辑，故不登记进 quietRuleSegs，单独登记
        // quietDefaultRuleSeg 在刷新时同步。
        int defMode = quietDefaultRuleMode();
        int defSel = 0;
        for (int i = 0; i < QUIET_RULE_MODES.length; i++) {
            if (QUIET_RULE_MODES[i] == defMode) {
                defSel = i;
            }
        }
        box.addView(quietSegRow("平时",
                QUIET_RULE_LABELS_DEFAULT, defSel,
                new SegListener() {
                    @Override
                    public void onSelect(int idx) {
                        setQuietRuleMode(AppRules.KEY_DEFAULT,
                                QUIET_RULE_MODES[idx]);
                    }
                }));
        quietDefaultRuleSeg = lastQuietSeg;
        Integer curScene = quietScene.get(
                SceneExceptions.KEY_DEFAULT);
        int sceneSel = (curScene != null
                && curScene == SceneExceptions.BREAK) ? 1 : 0;
        View sceneSegRow = quietSegRow("场景里", QUIET_SCENE_LABELS,
                sceneSel, new SegListener() {
                    @Override
                    public void onSelect(int idx) {
                        setQuietSceneMode(
                                SceneExceptions.KEY_DEFAULT,
                                QUIET_SCENE_MODES[idx]);
                    }
                });
        box.addView(sceneSegRow);
        quietSceneSegRows.put(SceneExceptions.KEY_DEFAULT,
                sceneSegRow);
        quietSceneSegs.put(SceneExceptions.KEY_DEFAULT,
                lastQuietSeg);
        refreshSceneLinkage();
        return box;
    }

    private View buildQuietAppRow(final QuietAppEntry e) {
        // v833: 平铺——去灰底盒；应用图标是真实图标，
        // 直接平放（不再套白砖）。
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(10), 0, dp(10));
        box.setLayoutParams(quietRowLp());

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        if (e.icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(e.icon);
            iv.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(34), dp(34)));
            head.addView(iv);
        } else {
            TextView tv = new TextView(this);
            tv.setText(e.label.isEmpty() ? "?"
                    : e.label.substring(0, 1));
            tv.setTextSize(15);
            // v835: 无图标应用的首字色随卡统一换青绿。
            tv.setTextColor(PILL_TEAL);
            tv.setGravity(Gravity.CENTER);
            tv.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(34), dp(34)));
            head.addView(tv);
        }
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(10);
        texts.setLayoutParams(tlp);
        TextView name = new TextView(this);
        name.setText(e.label);
        name.setTextSize(14.5f);
        name.setTextColor(L_INK);
        name.setTypeface(name.getTypeface(),
                android.graphics.Typeface.BOLD);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(name);
        TextView pkg = new TextView(this);
        pkg.setText(e.pkg + (e.system ? " · 系统" : ""));
        pkg.setTextSize(10.5f);
        pkg.setTextColor(L_SUB);
        pkg.setSingleLine(true);
        pkg.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(pkg);
        head.addView(texts);
        box.addView(head);

        Integer curRule = quietRules.get(e.pkg);
        int ruleMode = curRule == null ? AppRules.DEFAULT : curRule;
        // v559/v562: 档位翻面——与默认重复的那档换成
        // 「弹出」，文字与选中态按存量/默认决定（见
        // quietMiddleRuleLabel / quietThirdRuleLabel）。
        int ruleSel = quietRuleSel(ruleMode);
        String[] ruleLabels = QUIET_RULE_LABELS.clone();
        ruleLabels[1] = quietMiddleRuleLabel(ruleMode);
        ruleLabels[2] = quietThirdRuleLabel(ruleMode);
        box.addView(quietSegRow("平时", ruleLabels, ruleSel,
                new SegListener() {
                    @Override
                    public void onSelect(int idx) {
                        if (idx == 1) {
                            // 中间档写「与当前默认相反的
                            // 例外值」：默认收纳→POP（弹出），
                            // 默认非收纳→EDGE（收纳）。
                            setQuietRuleMode(e.pkg,
                                    quietDefaultRuleMode()
                                            == AppRules.EDGE
                                            ? AppRules.POP
                                            : AppRules.EDGE);
                        } else if (idx == 2
                                && quietDefaultRuleMode()
                                        == AppRules.NEVER
                                && quietRuleModeOf(e.pkg)
                                        != AppRules.NEVER) {
                            // v562: 默认永不弹时第三档是
                            // 「弹出」，点它写 POP；这一行
                            // 本身已是永不弹时，第三档仍是
                            // 永不弹，走原三档。
                            setQuietRuleMode(e.pkg,
                                    AppRules.POP);
                        } else {
                            setQuietRuleMode(e.pkg,
                                    QUIET_RULE_MODES[idx]);
                        }
                    }
                }));
        quietRuleSegs.put(e.pkg, lastQuietSeg);
        int sceneMode = SceneExceptions.effective(quietScene, e.pkg);
        int sceneSel = sceneMode == SceneExceptions.BREAK ? 1 : 0;
        View sceneSegRow = quietSegRow("场景里", QUIET_SCENE_LABELS,
                sceneSel, new SegListener() {
                    @Override
                    public void onSelect(int idx) {
                        setQuietSceneMode(e.pkg,
                                QUIET_SCENE_MODES[idx]);
                    }
                });
        box.addView(sceneSegRow);
        // v530: 记下这一列，场景模式总开关关时整列置灰联动。
        quietSceneSegRows.put(e.pkg, sceneSegRow);
        quietSceneSegs.put(e.pkg, lastQuietSeg);
        // 搜索时点中这一行 → 清空搜索后它也留在名单里。
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (quietSearching()) {
                    quietShownExtra.add(e.pkg);
                }
            }
        });
        return box;
    }

    /** 一行分段：左侧小标签 + 胶囊分段控件（复用 SegControl）。 */
    private View quietSegRow(String label, String[] labels,
            int sel, SegListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        row.setLayoutParams(rlp);
        TextView lab = new TextView(this);
        lab.setText(label);
        lab.setTextSize(11.5f);
        lab.setTextColor(L_SUB);
        lab.setLayoutParams(new LinearLayout.LayoutParams(
                dp(44), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(lab);
        // v835: 选中字色随静默规则卡统一换青绿（原
        // QUIET_INDIGO 靛蓝）；SegControl 本体不动（外观
        // 卡的主题分段仍传自己的 accent）。
        SegControl seg = new SegControl(labels, sel, PILL_TEAL);
        seg.box.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        seg.listener = listener;
        lastQuietSeg = seg;
        row.addView(seg.box);
        return row;
    }

    private boolean quietSearching() {
        return quietAppSearch != null
                && quietAppSearch.getText() != null
                && !quietAppSearch.getText().toString().trim()
                        .isEmpty();
    }

    private void setQuietRuleMode(String pkg, int mode) {
        if (mode == AppRules.DEFAULT) {
            quietRules.remove(pkg);
        } else {
            quietRules.put(pkg, mode);
        }
        AppRules.setRule(this, pkg, mode);
        afterQuietRuleChange(pkg);
        // v559: 任何规则变更后都重算各行中间档（默认翻面
        // 时全表翻；单行变更时它自己的文字也要按新存量
        // 重算，比如永不弹行点中间档写例外后）。
        refreshQuietRuleSegs();
    }

    /** v559: 「全部应用」当前的平时值（没设过＝弹出，
     * 即 AppRules.DEFAULT；v560 起第一档文案叫「弹出」）。 */
    private int quietDefaultRuleMode() {
        Integer d = quietRules.get(AppRules.KEY_DEFAULT);
        return d == null ? AppRules.DEFAULT : d;
    }

    /** v562: 某应用当前的存量平时值（没设过＝跟随）。 */
    private int quietRuleModeOf(String pkg) {
        Integer cur = quietRules.get(pkg);
        return cur == null ? AppRules.DEFAULT : cur;
    }

    /** v562: POP 的显示档位：默认是永不弹时 POP 在第三
     * 档（它顶替的是永不弹那档），其余情况在中间档
     * （顶替收纳那档）。 */
    private int quietPopSlot() {
        return quietDefaultRuleMode() == AppRules.NEVER
                ? 2 : 1;
    }

    /** v559/v562: 单个应用中间档的显示文字：存量 EDGE
     * 显示「收纳」；存量 POP 且 POP 在中间档时显示
     * 「弹出」；其余情况（跟随、永不弹、POP 在第三档）
     * 中间档是待选的例外——默认收纳显示「弹出」，
     * 否则「收纳」。 */
    private String quietMiddleRuleLabel(int storedMode) {
        if (storedMode == AppRules.EDGE) {
            return "收纳";
        }
        if (storedMode == AppRules.POP
                && quietPopSlot() == 1) {
            return "弹出";
        }
        return quietDefaultRuleMode() == AppRules.EDGE
                ? "弹出" : "收纳";
    }

    /** v562: 单个应用第三档的显示文字：存量 NEVER 显示
     * 「永不弹」；存量 POP 且 POP 在第三档时显示
     * 「弹出」；其余情况默认是永不弹则第三档是待选的
     * 「弹出」，否则是「永不弹」。 */
    private String quietThirdRuleLabel(int storedMode) {
        if (storedMode == AppRules.NEVER) {
            return "永不弹";
        }
        if (storedMode == AppRules.POP
                && quietPopSlot() == 2) {
            return "弹出";
        }
        return quietDefaultRuleMode() == AppRules.NEVER
                ? "弹出" : "永不弹";
    }

    /** v562: 单个应用「平时」分段的选中档：NEVER 在
     * 第三档、EDGE 在中间档、POP 按 quietPopSlot、
     * 跟随在第一档。 */
    private int quietRuleSel(int storedMode) {
        if (storedMode == AppRules.NEVER) {
            return 2;
        }
        if (storedMode == AppRules.EDGE) {
            return 1;
        }
        if (storedMode == AppRules.POP) {
            return quietPopSlot();
        }
        return 0;
    }

    /** v559/v562: 默认变更后刷新所有已建行的「平时」
     * 分段（中间档/第三档文字 + 选中态按各自存量重算）。 */
    private void refreshQuietRuleSegs() {
        for (Map.Entry<String, SegControl> en
                : quietRuleSegs.entrySet()) {
            SegControl seg = en.getValue();
            if (seg == null) {
                continue;
            }
            Integer cur = quietRules.get(en.getKey());
            int mode = cur == null ? AppRules.DEFAULT : cur;
            seg.items[1].setText(quietMiddleRuleLabel(mode));
            seg.items[2].setText(quietThirdRuleLabel(mode));
            seg.sel = quietRuleSel(mode);
            seg.paint();
        }
        // v836: 「全部应用」平时档的两处控件（卡首大药
        // 丸 + 展开区「平时」分段）同步——任一处改档都
        // 经 setQuietRuleMode 走到这里，两边按当前默认
        // 值重选重绘（paint 只重绘、不触发 listener，
        // 无回环）。
        int dMode = quietDefaultRuleMode();
        int dSel = 0;
        for (int i = 0; i < QUIET_RULE_MODES.length; i++) {
            if (QUIET_RULE_MODES[i] == dMode) {
                dSel = i;
            }
        }
        if (quietDefaultRuleSeg != null) {
            quietDefaultRuleSeg.sel = dSel;
            quietDefaultRuleSeg.paint();
        }
        if (quietDefaultPills != null) {
            quietDefaultPills.sel = dSel;
            quietDefaultPills.paint();
        }
    }

    private void setQuietSceneMode(String pkg, int mode) {
        quietScene.put(pkg, mode);
        SceneExceptions.setMode(this, pkg, mode);
        afterQuietRuleChange(pkg);
    }

    private void afterQuietRuleChange(String pkg) {
        if (quietSearching()) {
            quietShownExtra.add(pkg);
        }
        recomputeQuietPinned();
        applyQuietFilter();
        refreshQuietRulesNavCount();
    }

    /** v833: 「应用规则」导航行右侧的「已设 N 个」——
     * 数的是单独设过平时档的应用数（不含「全部应用」
     * 默认行本身）。 */
    private void refreshQuietRulesNavCount() {
        if (quietRulesNavCount == null) {
            return;
        }
        int n = 0;
        for (String k : quietRules.keySet()) {
            if (!AppRules.KEY_DEFAULT.equals(k)) {
                n++;
            }
        }
        quietRulesNavCount.setText("已设 " + n + " 个");
    }

    /** v833: 展开/收起静默规则的名单区（逐应用的平时
     * 档与场景档都在每行里，顶部是全部应用的场景档）。
     * 展开时按需加载应用列表。v835: 名单区只归「应用
     * 规则」行管（场景模式已改作纯开关行，无展开）。 */
    private void setQuietAppsExpanded(boolean open) {
        quietAppsOpen[0] = open;
        if (quietAppsBlock != null) {
            quietAppsBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(quietRulesChev, open);
        if (open) {
            ensureQuietAppsLoaded();
        }
    }

    /** 默认展示名单：设过非默认规则的 + 场景里突破的 +
     * 微信/QQ 常驻（wei 定）。 */
    private void recomputeQuietPinned() {
        quietPinned.clear();
        quietPinned.addAll(quietRules.keySet());
        quietPinned.addAll(quietScene.keySet());
        for (QuietAppEntry e : quietAllApps) {
            if (SceneExceptions.effective(quietScene, e.pkg)
                    == SceneExceptions.BREAK) {
                quietPinned.add(e.pkg);
            }
        }
        quietPinned.add("com.tencent.mm");
        quietPinned.add("com.tencent.mobileqq");
    }

    private void applyQuietFilter() {
        if (quietListBox == null || !quietAppsLoaded) {
            return;
        }
        String q = quietAppSearch == null
                || quietAppSearch.getText() == null ? ""
                : quietAppSearch.getText().toString().trim()
                        .toLowerCase(Locale.ROOT);
        boolean searching = !q.isEmpty();
        int shown = 0;
        for (QuietAppEntry e : quietAllApps) {
            View row = quietRowViews.get(e.pkg);
            if (row == null) {
                continue;
            }
            boolean show;
            if (searching) {
                show = (e.label + "\n" + e.pkg)
                        .toLowerCase(Locale.ROOT).contains(q);
            } else {
                show = quietPinned.contains(e.pkg)
                        || quietShownExtra.contains(e.pkg);
            }
            row.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) {
                shown++;
            }
        }
        refreshQuietCount(searching, shown);
    }

    private void refreshQuietCount(boolean searching, int shown) {
        if (quietCountText == null) {
            return;
        }
        if (!quietAppsLoaded) {
            quietCountText.setText("");
            return;
        }
        if (searching) {
            quietCountText.setText("找到 " + shown
                    + " 个应用，点中任意一个就能设");
            return;
        }
        int pinnedShown = 0;
        int breaks = 0;
        for (QuietAppEntry e : quietAllApps) {
            if (quietPinned.contains(e.pkg)) {
                pinnedShown++;
            }
            if (SceneExceptions.effective(quietScene, e.pkg)
                    == SceneExceptions.BREAK) {
                breaks++;
            }
        }
        quietCountText.setText("名单里 " + pinnedShown
                + " 个应用 · 场景里突破 " + breaks
                + " 个，其余排队、退出场景补弹");
    }


    /** v527: 合并卡里的行标题（白字粗体 + 副标题）。 */
    private View cardRowLabel(String title, String sub) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(12);
        lp.rightMargin = dp(12);
        lp.topMargin = dp(10);
        box.setLayoutParams(lp);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(14);
        t.setTextColor(Color.WHITE);
        t.setTypeface(t.getTypeface(),
                android.graphics.Typeface.BOLD);
        box.addView(t);
        if (sub != null) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextSize(11.5f);
            s.setTextColor(Color.argb(230, 255, 255, 255));
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(1);
            s.setLayoutParams(slp);
            box.addView(s);
        }
        return box;
    }

    /** v527: 卡内说明小字（与子开关行同宽对齐）。
     * v833: 左右边距归零——卡身统一 16 内边距供齐。 */
    private View cardDesc(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(12);
        t.setTextColor(L_BODY);
        t.setLineSpacing(0, 1.6f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        t.setLayoutParams(lp);
        return t;
    }

    /** v527: 展开某张卡（搜索跳转用）。key 是 feature key 或
     * "quiet" / "light" / "ai"。 */
    private void expandCard(String key) {
        if (key == null) {
            return;
        }
        if ("quiet".equals(key)) {
            // v833: 静默规则卡恒展开；搜索跳转改为展开
            // 名单区（目标行在里面）。
            setQuietAppsExpanded(true);
            refreshQuietSilence();
            ensureQuietAppsLoaded();
            startQuietTicker();
            return;
        }
        if ("light".equals(key)) {
            if (lightBody != null
                    && lightBody.getVisibility() != View.VISIBLE) {
                lightBody.setVisibility(View.VISIBLE);
                Object tag = lightBody.getTag();
                if (tag instanceof boolean[]) {
                    ((boolean[]) tag)[0] = true;
                }
                if (lightChev != null) {
                    setChevronExpanded(lightChev, true);
                }
            }
            return;
        }
        if ("panel".equals(key)) {
            // v838: 「面板卡片」卡（信息卡片/今日卡/音
            // 乐卡片）的搜索跳转展开，同 "light" 口径。
            if (panelBody != null
                    && panelBody.getVisibility() != View.VISIBLE) {
                panelBody.setVisibility(View.VISIBLE);
                Object tag = panelBody.getTag();
                if (tag instanceof boolean[]) {
                    ((boolean[]) tag)[0] = true;
                }
                if (panelChev != null) {
                    setChevronExpanded(panelChev, true);
                }
            }
            return;
        }
        if ("ai".equals(key)) {
            if (aiBody != null
                    && aiBody.getVisibility() != View.VISIBLE) {
                aiBody.setVisibility(View.VISIBLE);
                Object tag = aiBody.getTag();
                if (tag instanceof boolean[]) {
                    ((boolean[]) tag)[0] = true;
                }
                if (aiChev != null) {
                    setChevronExpanded(aiChev, true);
                }
            }
            return;
        }
        View[] b = cardBodies.get(key);
        boolean[] e = cardExpanded.get(key);
        if (b != null && e != null && !e[0]) {
            e[0] = true;
            if (b[0] != null) {
                b[0].setVisibility(View.VISIBLE);
            }
            if (b[1] != null) {
                b[1].setVisibility(View.VISIBLE);
            }
        }
    }

    // ================= v527 设置搜索 =================

    private void addSearch(String title, String path, String keywords,
            String targetId, String expandKey) {
        searchIndex.add(new SearchEntry(title, path, keywords,
                searchTargets.get(targetId), expandKey));
    }

    private void addSearch(String title, String path, String keywords,
            View target, String expandKey) {
        searchIndex.add(new SearchEntry(title, path, keywords,
                target, expandKey));
    }

    /** 索引 = 主页卡片 + 卡内子项 + 子页面项；keywords 含同义词
     * （搜「安静」命中临时静默、搜「验证码」命中打码等）。 */
    private void buildSearchIndex() {
        searchIndex.clear();
        if (lightCardView != null) {
            addSearch("呼吸灯位置", "呼吸灯与面板 › 呼吸灯位置",
                    "呼吸灯 位置 左边 右边 靠上 中间 靠下 拖动",
                    lightCardView, "light");
            addSearch("呼吸灯颜色", "呼吸灯与面板 › 呼吸灯颜色",
                    "呼吸灯 颜色 呼吸灯颜色 发光 边缘发光 光晕 常亮",
                    lightCardView, "light");
        }
        // v603: AI 助手独立成卡后的搜索条目。
        if (aiCardView != null) {
            addSearch("AI 助手", "AI 管家",
                    "ai 助手 智能 摘要 打标 deepseek key",
                    aiCardView, "ai");
            addSearch("收纳摘要", "AI 管家 › 收纳摘要",
                    "ai 摘要 总结 一句话 概括",
                    aiCardView, "ai");
            addSearch("语义打标", "AI 管家 › 语义打标",
                    "ai 打标 标签 诈骗 促销 重要",
                    aiCardView, "ai");
            // v839: 今日心语 / 跟随场景模式迁回本卡，
            // 搜索路径改记 AI 管家、展开键 "ai"。
            addSearch("今日心语", "AI 管家 › 今日心语",
                    "心语 今日一句 叮咛 新鲜事 边缘闪",
                    lightAiSubViews.get("aiTodayLine"),
                    "ai");
            addSearch("跟随场景模式",
                    "AI 管家 › 跟随场景模式",
                    "跟随 场景 场景模式 摘要 心语 不闪",
                    lightAiSubViews.get("aiFlashSceneFollow"),
                    "ai");
            // v805: 手动识别搬进 AI 卡并拆文字/图片
            // 两入口 + 各自快速思考——四行都登记，
            // 搜「手动识别」也能命中。
            addSearch("文字识别", "AI 管家 › 文字识别",
                    "文字识别 手动识别 识屏 选字 分享 识别 入口",
                    manualTextRow, "ai");
            addSearch("文字识别快速思考",
                    "AI 管家 › 文字识别快速思考",
                    "快速 思考 快速思考 关思考 文字识别 手动识别",
                    manualTextFastRow, "ai");
            addSearch("图片识别", "AI 管家 › 图片识别",
                    "图片识别 识图 圈选 截图 识屏 手动识别 入口",
                    manualImageRow, "ai");
            addSearch("图片识别快速思考",
                    "AI 管家 › 图片识别快速思考",
                    "快速 思考 快速思考 关思考 图片识别 识图 手动识别",
                    manualImageFastRow, "ai");
        }
        // v832: 总开关已升「常用」板块平铺行（行名「轻气泡」）。
        addSearch("轻气泡总开关", "常用",
                "通知 气泡 收纳 贴边 总开关 轻气泡",
                notifRowView, null);
        // v543: 时光机保留时长是值行；v843 起迁入
        // 「面板卡片」卡末尾（折叠卡内，跳转先展开）。
        addSearch("时光机保留时长", "面板卡片 › 时光机保留时长",
                "时长 时间 保留 几分钟 时光机 回看",
                recallTtlRow, "panel");
        // v839: 长按菜单已迁入「面板卡片」卡，路径/
        // 展开键随之改记面板卡片。
        addSearch("长按菜单", "面板卡片 › 长按菜单",
                "长按 快捷回复 回复 菜单",
                subRowViews.get("longPressMenu"), "panel");
        // v838: 音乐卡片整区已搬入「面板卡片」卡——
        // 路径/跳转目标/展开键随之改记面板卡片。
        addSearch("音乐卡片", "面板卡片 › 音乐卡片",
                "音乐 播放器 歌词 歌手 专辑 面板",
                panelCardView, "panel");
        addSearch("视频App", "面板卡片 › 音乐卡片 › 视频App",
                "视频 B站 哔哩哔哩 播放",
                lightMusicSubViews.get("musicVideo"), "panel");
        addSearch("反方向的钟", "面板卡片 › 音乐卡片 › 反方向的钟",
                "彩蛋 钟 跑马灯",
                lightMusicSubViews.get("musicLed"), "panel");
        // v838: 打开方式亦随迁入「面板卡片」卡（区内
        // 排在音乐卡片之后），登记次序/路径随之。
        addSearch("点卡片打开 App", "面板卡片 › 打开方式",
                "小窗 全屏 打开 应用 app 点卡片",
                panelCardView, "panel");
        // topCardViews 与 TOP_FEATURES 同序：v832 起
        // 下载与安装=0、验证码与隐私=1（通知气泡卡已拆）。
        // v834: 两卡挪到「常用」卡下方，路径记「常用下方」。
        // v835: 两段已并入「常用」卡内，路径改记「常用」，
        // 验证码子行路径前缀同步加「常用 ›」。
        addSearch("下载与安装", "常用", "下载 安装 进度 速度",
                topCardViews.size() > 0 ? topCardViews.get(0) : null,
                null);
        addSearch("验证码与隐私", "常用",
                "验证码 取件码 复制 钉住 柜号 快递 短信码 隐私",
                topCardViews.size() > 1 ? topCardViews.get(1) : null,
                null);
        addSearch("自动复制验证码", "常用 › 验证码与隐私 › 自动复制验证码",
                "复制 剪贴板 自动复制 验证码 粘贴",
                subRowViews.get("autoCopyCode"), "code");
        addSearch("敏感打码", "常用 › 验证码与隐私 › 敏感打码",
                "打码 验证码 锁屏 录屏 投屏 隐私 隐藏 码 敏感",
                subRowViews.get("mask"), "code");
        addSearch("锁屏时", "常用 › 验证码与隐私 › 锁屏时", "锁屏 打码 验证码",
                subRowViews.get("maskLock"), "code");
        addSearch("录屏、投屏时", "常用 › 验证码与隐私 › 录屏、投屏时",
                "录屏 投屏 打码 验证码 录像",
                subRowViews.get("maskRecord"), "code");
        addSearch("普通应用也打码", "常用 › 验证码与隐私 › 普通应用也打码",
                "普通应用 隐藏 内容 打码 微信 消息",
                subRowViews.get("maskApps"), "code");
        // （打开方式条目 v838 已随音乐条目一并登记在上方。）
        // 安静规则（v528：收回主页展开卡，点结果展开卡定位）
        addSearch("临时静默", "静默规则 › 临时静默",
                "静默 勿扰 开会 午睡 午休 一段时间",
                quietSilenceAnchor, "quiet");
        addSearch("应用规则", "静默规则 › 应用名单",
                "应用 规则 不弹 收纳 贴边 单个 每个应用 名单",
                quietAppsAnchor, "quiet");
        // v558: 「全部应用」全局默认行（贴边是老叫法，
        // 留作同义词还能搜到）。
        addSearch("全部应用", "静默规则 › 应用名单",
                "全部 所有 应用 默认 全局 一键 弹出 收纳 贴边 永不弹",
                quietAppsAnchor, "quiet");
        // v835 定稿：「场景模式」就是这颗开关行（原
        // 「场景例外」导航行已撤销）；原名以整词留在关
        // 键词里作隐藏同义词，搜旧名仍落到这一行（hay
        // 是整串包含匹配，须整词在列）。原场景例外条
        // 目的场景类关键词一并并入，不丢搜索覆盖。
        addSearch("场景模式", "静默规则 › 场景模式",
                "游戏 视频 全屏 场景 模式 排队 总开关 突破 横屏 场景例外 例外",
                quietSceneModeAnchor, "quiet");
        // v555: 安静规则两件套（应用名单下方的突破区）。
        addSearch("连发突破", "静默规则 › 连发突破",
                "连发 突破 急事 连发三条 刷屏 排队",
                quietBurstAnchor, "quiet");
        addSearch("@我突破", "静默规则 › @我突破",
                "@ 艾特 被@ 群聊 突破 提醒 排队",
                quietMentionAnchor, "quiet");
        // 页脚 / 状态行
        addSearch("重启系统界面", "顶部状态行",
                "重启 系统界面 systemui 卡死", "restart", null);
        addSearch("检查更新", "数据与关于", "更新 版本 新版", "update", null);
        // v843: 配置导入导出（数据与关于）。
        addSearch("导出配置", "数据与关于 › 导出配置",
                "导出 备份 配置 文件 保存 迁移", "exportcfg", null);
        addSearch("导入配置", "数据与关于 › 导入配置",
                "导入 恢复 配置 文件 还原 迁移", "importcfg", null);
        addSearch("功能引导", "页脚", "引导 教程 新手 重看",
                "guide", null);
    }

    private void runSearch(String q) {
        if (searchResults == null) {
            return;
        }
        searchResults.removeAllViews();
        String needle = q == null ? "" : q.trim()
                .toLowerCase(java.util.Locale.ROOT);
        if (needle.isEmpty()) {
            searchResults.setVisibility(View.GONE);
            return;
        }
        int shown = 0;
        for (final SearchEntry e : searchIndex) {
            if (shown >= 8) {
                break;
            }
            String hay = (e.title + " " + e.path + " " + e.keywords)
                    .toLowerCase(java.util.Locale.ROOT);
            if (!hay.contains(needle)) {
                continue;
            }
            shown++;
            searchResults.addView(buildSearchResultRow(e));
        }
        if (shown == 0) {
            TextView none = new TextView(this);
            none.setText("没有找到，试试：");
            none.setTextSize(13);
            none.setTextColor(Color.rgb(107, 114, 128));
            none.setPadding(dp(14), dp(10), dp(14), dp(4));
            searchResults.addView(none);
            LinearLayout chips = new LinearLayout(this);
            chips.setOrientation(LinearLayout.HORIZONTAL);
            chips.setPadding(dp(14), dp(2), dp(14), dp(10));
            for (final String word
                    : new String[]{"打码", "静默", "游戏"}) {
                TextView chip = new TextView(this);
                chip.setText(word);
                chip.setTextSize(12);
                chip.setTextColor(Color.rgb(74, 95, 217));
                chip.setBackground(rounded(
                        Color.rgb(238, 242, 255), dp(999)));
                chip.setPadding(dp(10), dp(4), dp(10), dp(4));
                LinearLayout.LayoutParams clp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.rightMargin = dp(6);
                chip.setLayoutParams(clp);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        searchBox.setText(word);
                        searchBox.setSelection(word.length());
                    }
                });
                chips.addView(chip);
            }
            searchResults.addView(chips);
        }
        searchResults.setVisibility(View.VISIBLE);
    }

    private View buildSearchResultRow(final SearchEntry e) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackground(rounded(Color.rgb(245, 247, 250), dp(12)));
        row.setPadding(dp(14), dp(9), dp(14), dp(9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        row.setLayoutParams(lp);
        TextView t = new TextView(this);
        t.setText(e.title);
        t.setTextSize(14);
        t.setTextColor(Color.rgb(17, 24, 39));
        t.setTypeface(t.getTypeface(),
                android.graphics.Typeface.BOLD);
        row.addView(t);
        TextView p = new TextView(this);
        p.setText(e.path);
        p.setTextSize(11);
        p.setTextColor(Color.rgb(138, 143, 152));
        row.addView(p);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                jumpToSearchEntry(e);
            }
        });
        return row;
    }

    private void jumpToSearchEntry(final SearchEntry e) {
        if (e.activity != null) {
            try {
                Intent i = new Intent(MainActivity.this, e.activity);
                if (e.highlight != null) {
                    i.putExtra("highlight", e.highlight);
                }
                startActivity(i);
            } catch (Throwable ignored) {
            }
            return;
        }
        final View target = e.target;
        if (target == null) {
            return;
        }
        // 收起结果、收起键盘，先展开父卡，下一帧再滚（展开会改布局，
        // 位置要等布局完成才准——分析里点明的时序坑）。
        searchResults.setVisibility(View.GONE);
        try {
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager)
                            getSystemService(
                                    Context.INPUT_METHOD_SERVICE);
            if (imm != null && searchBox != null) {
                imm.hideSoftInputFromWindow(
                        searchBox.getWindowToken(), 0);
            }
        } catch (Throwable ignored) {
        }
        expandCard(e.expandKey);
        // v544: 搜到「回看保留时长」时，它的卡内展开区也一并
        // 展开（收起状态下定位到行看不到选项）。
        if (target == recallTtlRow) {
            setRecallTtlExpanded(true);
        }
        target.post(new Runnable() {
            @Override
            public void run() {
                scrollToView(target);
                flashView(target);
            }
        });
    }

    /** 目标视图在 ScrollView 内容里的纵坐标（逐级累加 getTop）。 */
    private void scrollToView(View target) {
        if (scrollView == null || target == null) {
            return;
        }
        int y = 0;
        View v = target;
        while (v != null && v != scrollView) {
            y += v.getTop();
            Object parent = v.getParent();
            v = parent instanceof View ? (View) parent : null;
        }
        scrollView.smoothScrollTo(0, Math.max(0, y - dp(90)));
    }

    /** 高亮闪烁：透明度脉冲两下（不改背景色，彩色卡上也看得见）。 */
    private void flashView(final View v) {
        try {
            v.animate().cancel();
            final float orig = v.getAlpha();
            v.animate().alpha(0.35f).setDuration(200)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            v.animate().alpha(orig).setDuration(200)
                                    .withEndAction(new Runnable() {
                                        @Override
                                        public void run() {
                                            v.animate().alpha(0.35f)
                                                    .setDuration(200)
                                                    .withEndAction(
                                                            new Runnable() {
                                                                @Override
                                                                public void run() {
                                                                    v.animate()
                                                                            .alpha(orig)
                                                                            .setDuration(200)
                                                                            .start();
                                                                }
                                                            })
                                                    .start();
                                        }
                                    }).start();
                        }
                    }).start();
        } catch (Throwable ignored) {
        }
    }


    // ================= v832 板块重排（方案一） =================

    /** 「常用」板块——最常拨的三个开关平铺直达、不折
     * 叠：轻气泡总开关（原「通知气泡」卡头）/ 保留原通
     * 知（原卡内子行）/ 呼吸灯常亮（原呼吸灯与面板卡
     * 内行）。三行都走 buildSubSwitch 原路构建，键与
     * 联动不变。v833: 按预览定稿——一张平白卡、三行
     * 发丝线分隔、无图标砖。
     * v835: wei 定——下载与安装 / 验证码与隐私并入本
     * 卡：三行之后以发丝线相隔，作卡内可展开行（点行
     * 头在卡内展开原内容），五段之间全以发丝线分隔；
     * 两段的段落视图仍按 TOP_FEATURES 同序登记进
     * topCardViews（功能引导/搜索定位用）。 */
    private View buildCommonCard() {
        LinearLayout card = flatCard();
        card.setPadding(dp(16), dp(6), dp(16), dp(6));
        Feature nf = featureFor("notif");
        if (nf != null) {
            notifRowView = buildSubSwitch(nf);
            card.addView(notifRowView);
        }
        card.addView(hairline());
        Feature ko = featureFor("keepOriginal");
        if (ko != null) {
            View koRow = buildSubSwitch(ko);
            subRowViews.put(ko.key, koRow);
            card.addView(koRow);
        }
        card.addView(hairline());
        // 呼吸灯常亮：与原呼吸灯与面板卡里同一颗行（同
        // Feature 定义、同键 lightDotSteady），搬到这里。
        // v833: 副文案按预览定稿。
        card.addView(buildSubSwitch(new Feature(
                "lightDotSteady", "呼吸灯常亮",
                "没有待处理通知时，细边也一直显示",
                "", Color.rgb(59, 130, 246), "亮", true,
                null)));
        // v835: 下载与安装 / 验证码与隐私——卡内可展开
        // 段（buildFeatureCard 已改成段落形态：行头 +
        // 卡内展开区），内容与接线原样。
        for (int i = 0; i < TOP_FEATURES.length; i++) {
            card.addView(hairline());
            View sec = buildFeatureCard(TOP_FEATURES[i]);
            topCardViews.add(sec);
            card.addView(sec);
        }
        return card;
    }

    /** 「提醒」板块——平铺不折叠：每日早报（开关/时间/
     * 城市）/ 昨日回顾 / 消息提醒（+带内容）。前四块原
     * 在呼吸灯与面板卡，整段搬过来：控件、落盘
     * （flymebobo_morning / flymebobo_features）不变。
     * v833: 按预览定稿——一张平白卡发丝线分隔：早报
     * 开关行、「早报时间与城市」导航行（点开在卡内展
     * 开时间/城市编辑，不再常驻占位）、昨日回顾、消息
     * 提醒、提醒带上内容。
     * v839: 今日心语 / 跟随场景模式两行迁回 AI 管家
     * 卡（wei 令：最后两个移动到 AI），本卡到「提醒
     * 带上内容」为止。 */
    private View buildRemindCard() {
        LinearLayout card = flatCard();
        card.setPadding(dp(16), dp(6), dp(16), dp(6));
        // v631: 每日早报（wei 预览定版）——开关/时间/
        // 城市存 flymebobo_morning，改完立即重排闹钟。
        final android.content.SharedPreferences morningPrefs =
                getSharedPreferences(MorningReceiver.PREFS,
                        MODE_PRIVATE);
        // ---- 早报开关行（平铺） ----
        android.widget.LinearLayout morningRow =
                new android.widget.LinearLayout(this);
        morningRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        morningRow.setGravity(
                android.view.Gravity.CENTER_VERTICAL);
        morningRow.setPadding(0, dp(11), 0, dp(11));
        morningRow.addView(flatTexts("每日早报",
                "到点把天气早报放进面板置顶，看过即收"));
        final android.widget.FrameLayout morningTrack =
                new android.widget.FrameLayout(this);
        final TextView morningKnob = new TextView(this);
        morningKnob.setBackground(rounded(Color.WHITE,
                dp(999)));
        android.widget.FrameLayout.LayoutParams mKnobLp =
                new android.widget.FrameLayout.LayoutParams(
                        dp(23), dp(23));
        mKnobLp.topMargin = dp(2);
        mKnobLp.bottomMargin = dp(2);
        morningKnob.setLayoutParams(mKnobLp);
        morningTrack.addView(morningKnob);
        morningRow.addView(morningTrack,
                new android.widget.LinearLayout.LayoutParams(
                        dp(46), dp(27)));
        final Runnable paintMorning = new Runnable() {
            @Override
            public void run() {
                boolean on = morningPrefs.getBoolean(
                        "on", true);
                morningTrack.setBackground(rounded(on
                        ? PILL_TEAL
                        : Color.rgb(199, 203, 209), dp(999)));
                android.widget.FrameLayout.LayoutParams lp =
                        (android.widget.FrameLayout.LayoutParams)
                                morningKnob.getLayoutParams();
                lp.gravity = on
                        ? (android.view.Gravity.RIGHT
                                | android.view.Gravity
                                        .CENTER_VERTICAL)
                        : (android.view.Gravity.LEFT
                                | android.view.Gravity
                                        .CENTER_VERTICAL);
                lp.leftMargin = on ? 0 : dp(2);
                lp.rightMargin = on ? dp(2) : 0;
                morningKnob.setLayoutParams(lp);
            }
        };
        paintMorning.run();
        morningRow.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        boolean on = morningPrefs.getBoolean(
                                "on", true);
                        morningPrefs.edit()
                                .putBoolean("on", !on).apply();
                        paintMorning.run();
                        MorningReceiver.reschedule(
                                MainActivity.this);
                    }
                });
        card.addView(morningRow);
        card.addView(hairline());
        // ---- 「早报时间与城市」导航行 + 卡内展开编辑区 ----
        final Runnable paintMorningNav = new Runnable() {
            @Override
            public void run() {
                if (morningNavValue != null) {
                    morningNavValue.setText(morningPrefs
                            .getString("time", "07:30")
                            + " · " + morningPrefs.getString(
                                    "city", "重庆"));
                }
            }
        };
        LinearLayout morningNav = flatNavRow("早报时间与城市",
                null);
        morningNavValue = new TextView(this);
        morningNavValue.setTextSize(13);
        morningNavValue.setTextColor(L_SUB);
        morningNav.addView(morningNavValue);
        TextView mChev = buildExpandChevron();
        LinearLayout.LayoutParams mChevLp =
                (LinearLayout.LayoutParams)
                        mChev.getLayoutParams();
        mChevLp.rightMargin = 0;
        mChev.setLayoutParams(mChevLp);
        morningNavChev = mChev;
        morningNav.addView(mChev);
        morningNav.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        morningEditorOpen = !morningEditorOpen;
                        if (morningEditor != null) {
                            morningEditor.setVisibility(
                                    morningEditorOpen
                                            ? View.VISIBLE
                                            : View.GONE);
                        }
                        setChevronExpanded(morningNavChev,
                                morningEditorOpen);
                    }
                });
        card.addView(morningNav);
        morningEditor = new LinearLayout(this);
        morningEditor.setOrientation(LinearLayout.VERTICAL);
        morningEditor.setVisibility(View.GONE);
        card.addView(morningEditor);
        // 时间行（点开系统时间选择器，逻辑与旧版一字未动，
        // 只是搬进展开区；选完同步导航行右侧值）。
        android.widget.LinearLayout morningTimeRow =
                new android.widget.LinearLayout(this);
        morningTimeRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        morningTimeRow.setGravity(
                android.view.Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams mtRowLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        mtRowLp.topMargin = dp(8);
        morningTimeRow.setLayoutParams(mtRowLp);
        TextView morningTimeLabel = new TextView(this);
        morningTimeLabel.setText("时间");
        morningTimeLabel.setTextSize(14);
        morningTimeLabel.setTextColor(L_INK);
        morningTimeRow.addView(morningTimeLabel);
        final TextView morningTimeVal = new TextView(this);
        morningTimeVal.setText(morningPrefs.getString(
                "time", "07:30"));
        morningTimeVal.setTextSize(14);
        morningTimeVal.setTextColor(L_SUB);
        android.widget.LinearLayout.LayoutParams mtValLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        mtValLp.leftMargin = dp(10);
        morningTimeVal.setLayoutParams(mtValLp);
        morningTimeVal.setGravity(android.view.Gravity.END);
        morningTimeRow.addView(morningTimeVal);
        morningTimeRow.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String t = morningPrefs.getString(
                                "time", "07:30");
                        int hh = 7, mm = 30;
                        try {
                            String[] parts = t.split(":");
                            hh = Integer.parseInt(parts[0]);
                            mm = Integer.parseInt(parts[1]);
                        } catch (Throwable ignored) {
                        }
                        new android.app.TimePickerDialog(
                                MainActivity.this,
                                new android.app.TimePickerDialog
                                        .OnTimeSetListener() {
                                    @Override
                                    public void onTimeSet(
                                            android.widget
                                                    .TimePicker view,
                                            int hourOfDay,
                                            int minute) {
                                        String nt = String.format(
                                                java.util.Locale.US,
                                                "%02d:%02d",
                                                hourOfDay, minute);
                                        morningPrefs.edit()
                                                .putString(
                                                        "time", nt)
                                                .apply();
                                        morningTimeVal.setText(nt);
                                        paintMorningNav.run();
                                        MorningReceiver.reschedule(
                                                MainActivity.this);
                                    }
                                }, hh, mm, true).show();
                    }
                });
        morningEditor.addView(morningTimeRow);
        // 城市行（输入 + 保存，逻辑与旧版一字未动；保存后
        // 同步导航行右侧值）。
        android.widget.LinearLayout morningCityRow =
                new android.widget.LinearLayout(this);
        morningCityRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        morningCityRow.setGravity(
                android.view.Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams mcRowLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        mcRowLp.topMargin = dp(8);
        mcRowLp.bottomMargin = dp(8);
        morningCityRow.setLayoutParams(mcRowLp);
        final EditText morningCityIn = new EditText(this);
        morningCityIn.setHint("城市，比如 重庆");
        morningCityIn.setSingleLine(true);
        morningCityIn.setTextSize(14);
        morningCityIn.setText(morningPrefs.getString(
                "city", "重庆"));
        morningCityIn.setBackground(rounded(
                Color.rgb(243, 244, 246), dp(10)));
        morningCityIn.setPadding(dp(10), dp(7), dp(10),
                dp(7));
        morningCityRow.addView(morningCityIn,
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        TextView morningCitySave = buildWhitePillButton(
                "保存", PILL_TEAL);
        android.widget.LinearLayout.LayoutParams mcSaveLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        mcSaveLp.leftMargin = dp(8);
        morningCitySave.setLayoutParams(mcSaveLp);
        morningCitySave.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String c = morningCityIn.getText()
                                .toString().trim();
                        if (!c.isEmpty()) {
                            morningPrefs.edit()
                                    .putString("city", c)
                                    .apply();
                            paintMorningNav.run();
                            Toast.makeText(MainActivity.this,
                                    "城市已保存",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                });
        morningCityRow.addView(morningCitySave);
        morningEditor.addView(morningCityRow);
        paintMorningNav.run();
        card.addView(hairline());
        // v639: 昨日回顾——跟早报并列（原在呼吸灯与
        // 面板卡里、紧跟早报块），随早报一起搬来。
        card.addView(buildSubSwitch(new Feature(
                "digestOn", "昨日回顾",
                "早报里附一段昨天的通知回顾（本地统计，不用 AI 也能出）",
                "", Color.rgb(37, 99, 235), "顾", true,
                null)));
        card.addView(hairline());
        // v631: 消息提醒两行（原在呼吸灯与面板卡里）。
        // v833: 第二行标题/副文案按预览定稿（键不变）。
        card.addView(buildSubSwitch(new Feature(
                "msgRemind", "消息提醒",
                "消息类应用到达时，药丸报一句「谁给你发消息了」",
                "", Color.rgb(59, 130, 246), "信", true,
                null)));
        card.addView(hairline());
        card.addView(buildSubSwitch(new Feature(
                "msgRemindContent", "提醒带上内容",
                "连消息内容一起报；打码的消息永不带",
                "", Color.rgb(59, 130, 246), "文", true,
                "msgRemind")));
        // v839: 今日心语 / 跟随场景模式两行迁回 AI
        // 管家卡（wei 令：最后两个移动到 AI）——在
        // buildAiCard 同定义构建、同样登记
        // lightAiSubViews。本卡到「提醒带上内容」为止。
        return card;
    }

    /** 「数据与关于」板块——平铺导航行列：导出配置 /
     * 导入配置 / 检查更新 / 关于轻气泡，发丝线分隔、
     * 无图标砖。
     * v843: 导出/导入两行落地（预览定稿，PREVIEW-
     * GAPS 1–2）；同时 wei 令删「时光机」导航行（时
     * 光机本体从面板底部条进，不受影响）、「时光机
     * 保留时长」行迁去「面板卡片」卡末尾
     * （buildPanelCard 构建）。
     * v844: wei 令删除 GitHub 备份功能——行、展开区
     * 与整套逻辑全删，本地导入导出保留。 */
    private View buildDataCard() {
        LinearLayout card = flatCard();
        card.setPadding(dp(16), dp(6), dp(16), dp(6));
        // 导出配置（本地文件，系统文件选择器存出）。
        LinearLayout exportRow = flatNavRow("导出配置",
                "设置和提示词导出成一个文件");
        exportRow.addView(flatChevron());
        exportRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startExportConfig();
            }
        });
        card.addView(exportRow);
        searchTargets.put("exportcfg", exportRow);
        card.addView(hairline());
        // 导入配置（选文件 → 先弹确认 → 才覆盖）。
        LinearLayout importRow = flatNavRow("导入配置",
                "从导出的文件恢复；AI Key 不进备份");
        importRow.addView(flatChevron());
        importRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startImportConfig();
            }
        });
        card.addView(importRow);
        searchTargets.put("importcfg", importRow);
        card.addView(hairline());
        // 检查更新行（点法不变：v430 口径——只提示、
        // 从不静默安装）。
        LinearLayout row = flatNavRow("检查更新", null);
        TextView ver = new TextView(this);
        ver.setText("v" + appVersionName() + " ›");
        ver.setTextSize(13);
        ver.setTextColor(L_SUB);
        row.addView(ver);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkForUpdate(true);
            }
        });
        card.addView(row);
        searchTargets.put("update", row);
        card.addView(hairline());
        // 关于轻气泡（点开页脚同款信息：仓库/酷安/咖啡/GPL）。
        LinearLayout aboutRow = flatNavRow("关于轻气泡", null);
        aboutRow.addView(flatChevron());
        aboutRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAboutDialog();
            }
        });
        card.addView(aboutRow);
        return card;
    }

    // ================= v843 配置导入导出 =================

    /** 导出：后台组装载荷（ConfigBackup 带 Key 自检）
     * → 系统文件选择器（CREATE_DOCUMENT）选位置存。 */
    private void startExportConfig() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String json =
                        ConfigBackup.buildPayloadString(
                                MainActivity.this);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (json == null) {
                            Toast.makeText(MainActivity.this,
                                    "导出中止：配置自检没通过",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        pendingExportJson = json;
                        try {
                            Intent i = new Intent(Intent
                                    .ACTION_CREATE_DOCUMENT);
                            i.addCategory(
                                    Intent.CATEGORY_OPENABLE);
                            i.setType("application/json");
                            String name = "flymebobo-config-"
                                    + new java.text
                                            .SimpleDateFormat(
                                            "yyyyMMdd-HHmm",
                                            java.util.Locale.US)
                                            .format(new java.util
                                                    .Date())
                                    + ".json";
                            i.putExtra(Intent.EXTRA_TITLE, name);
                            startActivityForResult(i,
                                    REQ_EXPORT_CONFIG);
                        } catch (Throwable t) {
                            pendingExportJson = null;
                            Toast.makeText(MainActivity.this,
                                    "打不开文件选择器",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }).start();
    }

    /** 导入：系统文件选择器选文件（结果在
     * onActivityResult 里读 → handleImportedText）。 */
    private void startImportConfig() {
        try {
            Intent i = new Intent(
                    Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES,
                    new String[]{"application/json",
                            "text/plain"});
            startActivityForResult(i, REQ_IMPORT_CONFIG);
        } catch (Throwable t) {
            try {
                Intent i = new Intent(
                        Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(i, REQ_IMPORT_CONFIG);
            } catch (Throwable t2) {
                Toast.makeText(this, "打不开文件选择器",
                        Toast.LENGTH_SHORT).show();
            }
        }
    }

    /** 本地导入：解析 → 校验 → 先弹确认框，
     * 用户点了导入才真正覆盖。 */
    private void handleImportedText(String text) {
        if (text == null || text.trim().isEmpty()) {
            Toast.makeText(this, "文件读不出来",
                    Toast.LENGTH_LONG).show();
            return;
        }
        org.json.JSONObject root;
        try {
            root = new org.json.JSONObject(text.trim());
        } catch (Throwable t) {
            Toast.makeText(this, "这不是轻气泡导出的配置文件",
                    Toast.LENGTH_LONG).show();
            return;
        }
        String err = ConfigBackup.validateError(root);
        if (err != null) {
            Toast.makeText(this, err, Toast.LENGTH_LONG)
                    .show();
            return;
        }
        showImportConfirmDialog(root);
    }

    private void showImportConfirmDialog(
            final org.json.JSONObject root) {
        String msg = "导入会覆盖同名设置：\n"
                + "· 应用规则、场景设置\n"
                + "· 面板与呼吸灯\n"
                + "· AI 设置（不含 Key）\n"
                + "· 提示词\n\n"
                + "时光机和通知记录不受影响。";
        new AlertDialog.Builder(this)
                .setTitle("导入配置")
                .setMessage(msg)
                .setNegativeButton("取消", null)
                .setPositiveButton("导入",
                        new android.content.DialogInterface
                                .OnClickListener() {
                            @Override
                            public void onClick(
                                    android.content.DialogInterface d,
                                    int w) {
                                new Thread(new Runnable() {
                                    @Override
                                    public void run() {
                                        final boolean ok =
                                                ConfigBackup
                                                        .applyPayload(
                                                                MainActivity
                                                                        .this,
                                                                root);
                                        runOnUiThread(
                                                new Runnable() {
                                                    @Override
                                                    public void run() {
                                                        if (ok) {
                                                            Toast.makeText(
                                                                    MainActivity
                                                                            .this,
                                                                    "导入完成",
                                                                    Toast.LENGTH_SHORT)
                                                                    .show();
                                                            recreate();
                                                        } else {
                                                            Toast.makeText(
                                                                    MainActivity
                                                                            .this,
                                                                    "导入失败",
                                                                    Toast.LENGTH_LONG)
                                                                    .show();
                                                        }
                                                    }
                                                });
                                    }
                                }).start();
                            }
                        })
                .show();
    }

    // v844: 以下三个方法（buildZoneLabel /
    // buildFeatureCard / showAboutDialog）原位于
    // v843 GitHub 段之后、v833 段之前，删云备份时
    // 一并误删——已从 v843 成品包反编译恢复，行为
    // 与 v843 一致（下载/验证码卡与关于弹窗用）。

    private View buildZoneLabel(String str) {
        TextView textView = new TextView(this);
        textView.setText(str);
        textView.setTextSize(12.0f);
        textView.setTextColor(L_SUB);
        textView.setTypeface(textView.getTypeface(), 1);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-2, -2);
        layoutParams.topMargin = dp(12);
        layoutParams.bottomMargin = dp(2);
        textView.setLayoutParams(layoutParams);
        return textView;
    }

    private View buildFeatureCard(Feature feature) {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        LinearLayout linearLayout2 = new LinearLayout(this);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        linearLayout2.setPadding(0, dp(11), 0, dp(11));
        linearLayout2.addView(flatTexts(feature.title, feature.subtitle));
        final TextView buildExpandChevron = buildExpandChevron();
        LinearLayout.LayoutParams layoutParams = (LinearLayout.LayoutParams) buildExpandChevron.getLayoutParams();
        layoutParams.rightMargin = 0;
        buildExpandChevron.setLayoutParams(layoutParams);
        linearLayout2.addView(buildExpandChevron);
        linearLayout.addView(linearLayout2);
        final LinearLayout linearLayout3 = new LinearLayout(this);
        linearLayout3.setOrientation(1);
        linearLayout3.setPadding(0, 0, 0, dp(4));
        linearLayout3.setVisibility(8);
        linearLayout.addView(linearLayout3);
        LinearLayout linearLayout4 = new LinearLayout(this);
        linearLayout4.setOrientation(0);
        linearLayout4.setGravity(16);
        linearLayout4.setPadding(0, dp(11), 0, dp(11));
        linearLayout4.addView(flatTexts(feature.title, feature.subtitle));
        View buildSwitch = buildSwitch(feature, linearLayout4);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(dp(48), dp(28));
        layoutParams2.leftMargin = dp(8);
        buildSwitch.setLayoutParams(layoutParams2);
        linearLayout4.addView(buildSwitch);
        linearLayout3.addView(linearLayout4);
        linearLayout3.addView(hairline());
        TextView textView = new TextView(this);
        textView.setText(feature.body);
        textView.setTextSize(13.0f);
        textView.setTextColor(L_BODY);
        textView.setLineSpacing(0.0f, 1.7f);
        textView.setPadding(0, dp(10), 0, dp(4));
        linearLayout3.addView(textView);
        LinearLayout linearLayout5 = new LinearLayout(this);
        linearLayout5.setOrientation(1);
        boolean z = true;
        for (Feature feature2 : FEATURES) {
            if (feature.key.equals(feature2.parent)) {
                if (!z) {
                    linearLayout5.addView(hairline());
                }
                if ("code".equals(feature.key) && "mask".equals(feature2.key)) {
                    linearLayout5.addView(buildZoneLabel("敏感打码"));
                }
                View buildSubSwitch = buildSubSwitch(feature2);
                this.subRowViews.put(feature2.key, buildSubSwitch);
                linearLayout5.addView(buildSubSwitch);
                z = false;
            }
        }
        if ("code".equals(feature.key)) {
            refreshMaskLinkage();
            refreshCodeLinkage();
        }
        if (linearLayout5.getChildCount() > 0) {
            linearLayout3.addView(hairline());
            linearLayout3.addView(linearLayout5);
        }
        final boolean[] zArr = {false};
        this.cardBodies.put(feature.key, new View[]{linearLayout3, null});
        this.cardExpanded.put(feature.key, zArr);
        linearLayout2.setOnClickListener(new View.OnClickListener() { // from class: com.chenan.flymebobo.MainActivity.109
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                zArr[0] = !zArr[0];
                linearLayout3.setVisibility(zArr[0] ? 0 : 8);
                MainActivity.this.setChevronExpanded(buildExpandChevron, zArr[0]);
            }
        });
        return linearLayout;
    }

    public void showAboutDialog() {
        LinearLayout linearLayout = new LinearLayout(this);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(dp(20), dp(8), dp(20), dp(4));
        TextView textView = new TextView(this);
        textView.setText("轻气泡 v" + appVersionName() + " · 只做通知收纳这一件事");
        textView.setTextSize(13.0f);
        textView.setTextColor(L_SUB);
        linearLayout.addView(textView);
        TextView textView2 = new TextView(this);
        textView2.setText("日志：/sdcard/Android/data/com.chenan.flymebobo/files/BubbleNotify.log");
        textView2.setTextSize(12.0f);
        textView2.setTextColor(L_SUB);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = dp(6);
        textView2.setLayoutParams(layoutParams);
        linearLayout.addView(textView2);
        String[][] strArr = {new String[]{"开源仓库", "https://github.com/1enmon/flymebobo-next"}, new String[]{"酷安主页", "https://www.coolapk.com/u/44111882"}};
        for (int i = 0; i < 2; i++) {
            final String[] strArr2 = strArr[i];
            TextView textView3 = new TextView(this);
            textView3.setText(strArr2[0] + " ›");
            textView3.setTextSize(14.0f);
            textView3.setTextColor(Color.rgb(14, 165, 233));
            textView3.setPadding(0, dp(10), 0, dp(2));
            textView3.setOnClickListener(new View.OnClickListener() { // from class: com.chenan.flymebobo.MainActivity.107
                @Override // android.view.View.OnClickListener
                public void onClick(View view) {
                    try {
                        MainActivity.this.startActivity(new Intent("android.intent.action.VIEW", Uri.parse(strArr2[1])));
                    } catch (Throwable th) {
                    }
                }
            });
            linearLayout.addView(textView3);
        }
        TextView textView4 = new TextView(this);
        textView4.setText("请我喝咖啡 ›");
        textView4.setTextSize(14.0f);
        textView4.setTextColor(Color.rgb(14, 165, 233));
        textView4.setPadding(0, dp(10), 0, dp(2));
        textView4.setOnClickListener(new View.OnClickListener() { // from class: com.chenan.flymebobo.MainActivity.108
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                try {
                    InputStream open = MainActivity.this.getAssets().open("coffee_qr.png");
                    Bitmap decodeStream = BitmapFactory.decodeStream(open);
                    try {
                        open.close();
                    } catch (Throwable th) {
                    }
                    if (decodeStream != null) {
                        ImageView imageView = new ImageView(MainActivity.this);
                        imageView.setImageBitmap(decodeStream);
                        imageView.setPadding(MainActivity.this.dp(16), MainActivity.this.dp(8), MainActivity.this.dp(16), MainActivity.this.dp(8));
                        new AlertDialog.Builder(MainActivity.this).setTitle("请我喝咖啡").setMessage("微信扫码，感谢支持！").setView(imageView).setPositiveButton("关闭", (android.content.DialogInterface.OnClickListener) null).show();
                    }
                } catch (Throwable th2) {
                }
            }
        });
        linearLayout.addView(textView4);
        TextView textView5 = new TextView(this);
        textView5.setText("GPL-3.0-only · 部分实现参考了 Flyme灵动岛");
        textView5.setTextSize(12.0f);
        textView5.setTextColor(L_SUB);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams2.topMargin = dp(10);
        textView5.setLayoutParams(layoutParams2);
        linearLayout.addView(textView5);
        new AlertDialog.Builder(this).setTitle("关于轻气泡").setView(linearLayout).setPositiveButton("关闭", (android.content.DialogInterface.OnClickListener) null).show();
    }

    // ================= v833 平铺行版式（预览定稿） =================
    // 预览的版式语言：小灰字板块名 + 一张平白卡包住
    // 整组行；行无图标砖，就是标题（粗）+ 一行副文
    // 案 + 右侧控件（开关 / 值+箭头 / 分段），行与行
    // 之间发丝线分隔。卡身统一左右 16 内边距，行自
    // 己不再带边距/底色。

    /** 发丝分隔线（1 物理像素，卡内行间用）。 */
    private View hairline() {
        View v = new View(this);
        v.setBackgroundColor(L_LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return v;
    }

    /** 平铺卡壳：白卡细线 + 顶部间距，内边距由调用方按需设。 */
    private LinearLayout flatCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(lightCardBg());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(10);
        card.setLayoutParams(clp);
        return card;
    }

    /** 平铺行的文字半边：标题（粗、墨色）+ 副文案
     * （灰、小字），占满左侧权重。副文案为 null 不加。 */
    private LinearLayout flatTexts(String title, String sub) {
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15);
        t.setTextColor(L_INK);
        t.setTypeface(t.getTypeface(),
                android.graphics.Typeface.BOLD);
        texts.addView(t);
        if (sub != null && !sub.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextSize(12);
            s.setTextColor(L_SUB);
            texts.addView(s);
        }
        return texts;
    }

    /** 平铺导航行：只有文字半边（右侧值/箭头由调用方续加）。 */
    private LinearLayout flatNavRow(String title, String sub) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(11), 0, dp(11));
        row.addView(flatTexts(title, sub));
        return row;
    }

    /** 静态「›」（纯导航行用，不旋转）。 */
    private TextView flatChevron() {
        TextView c = new TextView(this);
        c.setText("›");
        c.setTextSize(20);
        c.setTextColor(Color.rgb(148, 163, 184));
        return c;
    }

    /** 折叠卡头（外观 / AI / 功能卡共用）：标题 + 副
     * 文案 + 右侧摘要标（可为 null）+ 旋转箭头。箭头
     * 通过 chevOut[0] 带出给调用方。 */
    private LinearLayout flatCardHead(String title, String sub,
            TextView rightLabel, TextView[] chevOut) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), dp(14), dp(16), dp(14));
        head.addView(flatTexts(title, sub));
        if (rightLabel != null) {
            rightLabel.setTextSize(13);
            rightLabel.setTextColor(L_ACCENT);
            LinearLayout.LayoutParams rlp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.leftMargin = dp(8);
            rightLabel.setLayoutParams(rlp);
            head.addView(rightLabel);
        }
        TextView chev = buildExpandChevron();
        // flatCardHead 自带 16 右内边距，箭头不再额外留白。
        LinearLayout.LayoutParams chlp =
                (LinearLayout.LayoutParams) chev.getLayoutParams();
        chlp.rightMargin = 0;
        chev.setLayoutParams(chlp);
        head.addView(chev);
        if (chevOut != null) {
            chevOut[0] = chev;
        }
        return head;
    }

    /** 卡片里嵌套的一行子开关。
     * v346: noSwitch 的行不设开关（一直开着），点一下展开/收起介绍。
     * v833: 版式按预览定稿改平铺行——去掉图标砖与灰底盒，
     * 只剩标题 + 副文案 + 右侧开关，左右内边距由卡身统一
     * 供（16），行间分隔由调用方插 hairline()。开关本体、
     * 落盘/广播、联动登记（mask/autoCopyCode/longPressMenu/
     * burst/mention/musicLed）与旧版一字未动。 */
    private View buildSubSwitch(final Feature sub) {
        final LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(11), 0, dp(11));
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        texts.setLayoutParams(tlp);

        TextView title = new TextView(this);
        title.setText(sub.title);
        title.setTextSize(15);
        title.setTextColor(L_INK);
        title.setTypeface(title.getTypeface(),
                android.graphics.Typeface.BOLD);
        texts.addView(title);
        // v480: 反方向的钟——记下标题，开关打开之后标题要变成
        // “如果听一万次《反方向的钟》能否回到过去”。
        if ("musicLed".equals(sub.key)) {
            musicLedTitle = title;
            refreshMusicLedTitle();
        }

        // v478: 副标题为空（用户“把这个介绍去了”）就不加这一行，
        // 只留名字，不留空行占地方。
        if (sub.subtitle != null && !sub.subtitle.isEmpty()) {
            TextView sub2 = new TextView(this);
            sub2.setText(sub.subtitle);
            sub2.setTextSize(12);
            sub2.setTextColor(L_SUB);
            texts.addView(sub2);
        }
        row.addView(texts);

        if (sub.noSwitch) {
            // v346: 不设开关。点行展开/收起介绍（body）。
            final TextView intro = new TextView(this);
            intro.setText(sub.body);
            intro.setTextSize(12);
            intro.setTextColor(L_BODY);
            intro.setLineSpacing(0, 1.6f);
            intro.setPadding(0, dp(4), 0, dp(10));
            intro.setVisibility(View.GONE);
            wrap.addView(row);
            wrap.addView(intro);
            final boolean[] expanded = new boolean[]{false};
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    expanded[0] = !expanded[0];
                    intro.setVisibility(expanded[0]
                            ? View.VISIBLE : View.GONE);
                }
            });
            return wrap;
        }
        final View sw = buildSwitch(sub, row);
        LinearLayout.LayoutParams swlp =
                new LinearLayout.LayoutParams(dp(48), dp(28));
        swlp.leftMargin = dp(8);
        sw.setLayoutParams(swlp);
        row.addView(sw);
        // v478: 反方向的钟——计数器显示在开关旁边（x/100）。
        if ("musicLed".equals(sub.key)) {
            musicLedCounter = new TextView(this);
            musicLedCounter.setTextSize(12);
            musicLedCounter.setTextColor(L_SUB);
            LinearLayout.LayoutParams clp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = dp(8);
            musicLedCounter.setLayoutParams(clp);
            refreshMusicLedCounter();
            row.addView(musicLedCounter);
        }
        // v536: 气泡提示音已升为独立展开卡（buildSoundCard），
        // 不再作为通知气泡卡的子行出现，这里没有它的特殊处理了。
        if ("maskLock".equals(sub.key)
                || "maskRecord".equals(sub.key)
                || "maskApps".equals(sub.key)) {
            maskChildRows.put(sub.key, row);
        }
        if ("autoCopyCode".equals(sub.key)) {
            autoCopyCodeRow = row;
        }
        if ("longPressMenu".equals(sub.key)) {
            longPressMenuRow = row;
        }
        // v555: 安静规则两件套的行引用（总开关联动置灰用）。
        if ("burstBreak".equals(sub.key)) {
            burstBreakRow = row;
        }
        if ("mentionBreak".equals(sub.key)) {
            mentionBreakRow = row;
        }
        wrap.addView(row);
        return wrap;
    }

    /** v480: 刷新反方向的钟的标题。开关开着，标题变成用户那句
     * “如果听一万次《反方向的钟》能否回到过去”；关着还是
     * “反方向的钟”。 */
    private void refreshMusicLedTitle() {
        if (musicLedTitle == null) {
            return;
        }
        if (isOn("musicLed")) {
            musicLedTitle.setText("如果听一万次《反方向的钟》能否回到过去");
        } else {
            musicLedTitle.setText("反方向的钟");
        }
    }

    /** v478: 刷新反方向的钟的计数器（x/N；满 N 显示“已开启”）。
     * v482: getInt 包一层 try——旧备份可能已经把 musicLed_taps
     * 写成了布尔（restoreToPrefs 当布尔恢复的 bug），直接 getInt
     * 会 ClassCastException，App 一打开就闪退。读到坏值就清掉
     * 当 0 处理，不崩。 */
    private void refreshMusicLedCounter() {
        if (musicLedCounter == null) {
            return;
        }
        int taps = 0;
        try {
            taps = prefs.getInt("musicLed_taps", 0);
        } catch (ClassCastException e) {
            prefs.edit().remove("musicLed_taps").commit();
            taps = 0;
        }
        if (taps >= MUSIC_LED_TAPS_TO_UNLOCK) {
            musicLedCounter.setText("已开启");
        } else {
            musicLedCounter.setText(taps + "/" + MUSIC_LED_TAPS_TO_UNLOCK);
        }
    }

    private View buildSwitch(final Feature f, final LinearLayout card) {
        final FrameLayout sw = new FrameLayout(this);
        final boolean on = isOn(f.key);
        // v834: 「常用」三行（总开关/保留原通知/呼吸灯常
        // 亮）的开态按预览截图换青绿 #0D9F8A；这三颗开关
        // 只在常用卡里构建，按键名圈定、其余行维持主题
        // 蓝 L_ACCENT 不变。
        // v835: wei 定颜色风格统一——青绿圈定扩到本版
        // 动过的两张卡里构建的全部开关：常用卡内并入的
        // 下载与安装/验证码与隐私（主开关 dl/code + 验
        // 证码子行 autoCopyCode/mask/maskLock/maskRecord/
        // maskApps），静默规则卡的 sceneMode/burstBreak/
        // mentionBreak。两卡之外构建的行仍维持主题蓝。
        // v837: 圈定再扩「呼吸灯与面板」卡内构建的全部
        // 开关（今日卡/长按菜单/音乐卡片/视频App/反方向
        // 的钟/信息卡片/票类自动提醒——七键都只在本卡
        // 里 buildSubSwitch，别卡不构建，不会误染）。
        // v838: 其中六键（今日卡/音乐卡片/视频App/反
        // 方向的钟/信息卡片/票类自动提醒）随三区搬入
        // 「面板卡片」卡构建——圈定按 key 名走、与在哪
        // 张卡构建无关，青绿口径不变。
        // v839: 圈定再扩「提醒」卡三键（昨日回顾/消息
        // 提醒/提醒带上内容）与 AI 管家卡全部开关
        // （aiEnabled/aiSummary/aiSummaryFast/aiTags/
        // aiTagsFast/digestAi/morningAi/aiMemory/
        // aiNudge/aiTodo/aiWeekly/手动识别四键 + 本版
        // 迁回的今日心语/跟随场景模式，两行随 AI 卡统
        // 一一并换青绿）；长按菜单随迁「面板卡片」卡
        // 构建，key 圈定不变、仍青绿。
        final int swAccent = ("notif".equals(f.key)
                || "keepOriginal".equals(f.key)
                || "lightDotSteady".equals(f.key)
                || "dl".equals(f.key)
                || "code".equals(f.key)
                || "autoCopyCode".equals(f.key)
                || "mask".equals(f.key)
                || "maskLock".equals(f.key)
                || "maskRecord".equals(f.key)
                || "maskApps".equals(f.key)
                || "sceneMode".equals(f.key)
                || "burstBreak".equals(f.key)
                || "mentionBreak".equals(f.key)
                || "lightTodayCard".equals(f.key)
                || "longPressMenu".equals(f.key)
                || "lightMusicCard".equals(f.key)
                || "musicVideo".equals(f.key)
                || "musicLed".equals(f.key)
                || "infoCards".equals(f.key)
                || "infoRemind".equals(f.key)
                || "digestOn".equals(f.key)
                || "msgRemind".equals(f.key)
                || "msgRemindContent".equals(f.key)
                || "aiEnabled".equals(f.key)
                || "aiSummary".equals(f.key)
                || "aiSummaryFast".equals(f.key)
                || "aiTags".equals(f.key)
                || "aiTagsFast".equals(f.key)
                || "digestAi".equals(f.key)
                || "morningAi".equals(f.key)
                || "aiMemory".equals(f.key)
                || "aiNudge".equals(f.key)
                || "aiTodo".equals(f.key)
                || "aiWeekly".equals(f.key)
                || "manualRecognize".equals(f.key)
                || "manualTextFast".equals(f.key)
                || "manualRecognizeImage".equals(f.key)
                || "manualImageFast".equals(f.key)
                || "aiTodayLine".equals(f.key)
                || "aiFlashSceneFollow".equals(f.key))
                ? PILL_TEAL : L_ACCENT;
        sw.setBackground(rounded(on
                ? (swAccent)
                : (Color.rgb(203, 213, 225)), dp(999)));
        final View dot = new View(this);
        dot.setBackground(rounded(Color.WHITE, dp(999)));
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(dp(22), dp(22));
        dlp.gravity = Gravity.CENTER_VERTICAL | (on ? Gravity.END : Gravity.START);
        dlp.leftMargin = on ? 0 : dp(3);
        dlp.rightMargin = on ? dp(3) : 0;
        dot.setLayoutParams(dlp);
        sw.addView(dot);
        if ("maskLock".equals(f.key)
                || "maskRecord".equals(f.key)
                || "maskApps".equals(f.key)) {
            maskChildSwitches.put(f.key, sw);
        }
        if ("autoCopyCode".equals(f.key)) {
            autoCopyCodeSwitch = sw;
        }
        if ("longPressMenu".equals(f.key)) {
            longPressMenuSwitch = sw;
        }
        // v555: 安静规则两件套的开关引用（联动置灰用）。
        if ("burstBreak".equals(f.key)) {
            burstBreakSwitch = sw;
        }
        if ("mentionBreak".equals(f.key)) {
            mentionBreakSwitch = sw;
        }
        sw.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // v478: 反方向的钟——点满 N 次才开启（用户 2026-11-23
                // “点满100次开启”“点一下记一次数”；这个版本先设 10 次
                // 方便测）。没满 N 次时，点一下只记一次数（计数器在
                // 开关旁边显示 x/N），不拨开关；第 N 下记满，开关自动
                // 打开，之后正常拨动。
                if ("musicLed".equals(f.key)) {
                    // v482: getInt 包一层 try——旧备份可能已经把
                    // musicLed_taps 写成了布尔，直接 getInt 会
                    // ClassCastException。读到坏值就清掉当 0 处理。
                    int taps = 0;
                    try {
                        taps = prefs.getInt("musicLed_taps", 0);
                    } catch (ClassCastException e) {
                        prefs.edit().remove("musicLed_taps").commit();
                        taps = 0;
                    }
                    if (taps < MUSIC_LED_TAPS_TO_UNLOCK) {
                        taps++;
                        prefs.edit().putInt("musicLed_taps", taps).commit();
                        refreshMusicLedCounter();
                        if (taps < MUSIC_LED_TAPS_TO_UNLOCK) {
                            return;
                        }
                        // 第 N 下：点完了，先放一遍《反方向的钟》
                        // （用户 2026-11-23 “点完了就播放反方向的钟，
                        // 然后启用跑马灯”），再往下走正常拨动流程把
                        // 开关打开。放歌走系统搜歌意图，交给音乐 App 播。
                        try {
                            Intent play = new Intent(
                                    "android.media.action"
                                            + ".MEDIA_PLAY_FROM_SEARCH");
                            play.putExtra(
                                    android.app.SearchManager.QUERY,
                                    "反方向的钟 周杰伦");
                            play.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            MainActivity.this.startActivity(play);
                        } catch (Throwable ignored) {
                        }
                        // 往下走：now 会算成 true（当前还是关着），开关打开。
                    }
                }
                // v612: AI 助手开启前先弹风险告知书
                // （wei 定：每次打开都要弹、强制阅读
                // 10 秒、同意才真开）。拦在落盘之前，
                // 开关保持关着；同意后弹窗里回拨一次。
                if ("aiEnabled".equals(f.key)
                        && !isOn(f.key) && !aiRiskAgreed) {
                    showAiRiskDialog(v);
                    return;
                }
                boolean now = !isOn(f.key);
                // v343: commit() 同步落盘——apply() 异步，拨完立刻杀进程会丢，
                // 下次打开开关就回到旧值。
                prefs.edit().putBoolean(f.key, now).commit();
                // v464: 开关一变就同步写本地备份文件（重装不删），
                // 更新后不用重新拨开关。
                SettingsStore.saveAll(MainActivity.this);
                // v259: tell SystemUI at once so the switch is
                // real-time (no restart needed).
                Intent i = new Intent(
                        "com.chenan.flymebobo.FEATURE_TOGGLE");
                i.putExtra("key", f.key);
                i.putExtra("enabled", now);
                sendBroadcast(i);
                sw.setBackground(rounded(now
                        ? (swAccent)
                        : (Color.rgb(203, 213, 225)),
                        dp(999)));
                FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) dot.getLayoutParams();
                p.gravity = Gravity.CENTER_VERTICAL | (now ? Gravity.END : Gravity.START);
                p.leftMargin = now ? 0 : dp(3);
                p.rightMargin = now ? dp(3) : 0;
                dot.setLayoutParams(p);
                card.setAlpha(now ? 1f : 1f);
                // v480: 反方向的钟——开关一拨，标题跟着变：开着是
                // “如果听一万次《反方向的钟》能否回到过去”，
                // 关着是“反方向的钟”。
                if ("musicLed".equals(f.key)) {
                    refreshMusicLedTitle();
                }
                // v528: 敏感打码是总开关——拨它时同步刷新三个
                // 子开关行的置灰/可点状态（联动，wei 定；行为层
                // PrivacyMask 本来就是总开关 AND 子开关）。
                if ("mask".equals(f.key)) {
                    refreshMaskLinkage();
                }
                // v578: 轻气泡「音乐卡片」总开关——拨它时
                // 三个办过来的子设置行跟着置灰/恢复（联动）。
                if ("lightMusicCard".equals(f.key)) {
                    refreshLightMusicLinkage();
                }
                // v600: AI 助手总开关——拨它时两个子开关
                // 行跟着置灰/恢复（联动）。
                // v603: wei 定——点开启时提示 Key 为本地
                // 加密储存（AiKey 走系统密钥库，真加密）。
                if ("aiEnabled".equals(f.key)) {
                    refreshAiLinkage();
                    // v805: 手动识别快速行的置灰还
                    // 叠一层 AI 总开关，一并刷新。
                    refreshManualLinkage();
                    // v612: 开启前的 Toast 已被风险告知
                    // 书弹窗取代（每次开启必弹、强制阅
                    // 读 10 秒），这里不再重复提示。
                }
                // v721: wei 定——摘要/打标快速模式拨到
                // 关时提醒一句代价（改走云端思考）；拨
                // 到开不提示。
                if (("aiSummaryFast".equals(f.key)
                        || "aiTagsFast".equals(f.key))
                        && !now) {
                    Toast.makeText(MainActivity.this,
                            "已关闭快速模式：将改走云端思考，"
                                    + "速度变慢、需要联网，"
                                    + "可能会消耗 token。",
                            Toast.LENGTH_LONG).show();
                }
                // v601: 信息卡片总开关——拨它时自动提醒
                // 行跟着置灰/恢复（联动）。
                if ("infoCards".equals(f.key)) {
                    refreshInfoLinkage();
                }
                // v805: 手动识别入口开关——拨它时对
                // 应快速行跟着置灰/恢复（联动）。
                if ("manualRecognize".equals(f.key)
                        || "manualRecognizeImage"
                                .equals(f.key)) {
                    refreshManualLinkage();
                }
                // v540: 「验证码与隐私」是自动复制的总开关——
                // 拨它时同步刷新自动复制行的置灰/可点状态。
                if ("code".equals(f.key)) {
                    refreshCodeLinkage();
                }
                // v543: 回看保留时长行依附在通知气泡卡下，
                // 拨总开关时一并刷新。
                if ("notif".equals(f.key)) {
                    refreshRecallLinkage();
                    refreshNotifSubLinkage();
                    // v555: 安静规则两件套也依附通知气泡
                    // 总开关——拨它时同步刷新两行的置灰。
                    refreshQuietGateLinkage();
                }
                // v530: 场景模式是总开关——拨它时同步刷新名单
                // 里「场景里」一列的置灰/可点状态（联动）。
                if ("sceneMode".equals(f.key)) {
                    refreshSceneLinkage();
                    // v531: 拨到开时播 B 版全屏动画当开启
                    // 回执（wei 拍板）；拨到关不播。
                    if (now) {
                        showSceneStartAnim();
                    }
                }
            }
        });
        return sw;
    }

    private boolean isOn(String key) {
        return prefs.getBoolean(key, defaultFor(key));
    }

    private boolean defaultFor(String key) {
        // v845: wei 令以他导出的配置为新装默认——下列
        // 子开关默认改开（导出值 true）：呼吸灯常亮、
        // 消息提醒带内容、早报/回顾 AI 四件套 + 记忆本/
        // 主动提醒/待办提取/每周回顾。它们不在 FEATURES
        // 表里（或初值另走 isOn），仍需在此特判。
        if ("lightDotSteady".equals(key)) return true;
        // v600: AI 助手总开关默认关（不在 FEATURES 表
        // 里，特判保底）。v845 wei 明确：总开关不按导出
        // 值（true）做默认，恒默认关；子开关默认开只
        // 决定用户打开总开关后的初始配置。
        if ("aiEnabled".equals(key)) return false;
        if ("msgRemindContent".equals(key)) return true;
        if ("digestAi".equals(key)) return true;
        if ("morningAi".equals(key)) return true;
        // v840: digestAiFast / morningAiFast 两键已随
        // 开关审计 §5 清理——从未接线的残留（v637 定
        // 版早报/回顾不用快速），默认值特判一并摘除。
        if ("aiMemory".equals(key)) return true;
        if ("aiNudge".equals(key)) return true;
        if ("aiTodo".equals(key)) return true;
        if ("aiWeekly".equals(key)) return true;
        // v721: wei 定——摘要/打标快速模式默认开，
        // 不再承接旧全局 aiAicyFast（那个开关已下线，
        // 存量值会把快速模式悄悄压成关）。用户在开
        // 关上手动拨过的值仍以 prefs 存值为准。
        if ("aiSummaryFast".equals(key)
                || "aiTagsFast".equals(key)) {
            return true;
        }
        for (Feature f : FEATURES) {
            if (f.key.equals(key)) return f.def;
        }
        return true;
    }


    /** v442: 来电高度滑条跟「来电放右边」开关联动——开着才能滑，
     * 关着置灰禁用（用户 “和开关联动”“不打开就无法滑动”）。 */
    /** v528: 敏感打码是总开关（wei 定，与消散→销毁同理）：
     * 总开关关 → 锁屏时/录屏、投屏时/普通应用也打码三行置灰
     * 且开关不可点；总开关开 → 按各自标志位恢复显示、可点。
     * 行为层 PrivacyMask.shouldMask 本来就先查总开关
     * （关了直接不打码），这里只补 UI 联动。 */
    private void refreshMaskLinkage() {
        boolean link = isOn("mask");
        for (String k : new String[]{
                "maskLock", "maskRecord", "maskApps"}) {
            View sw = maskChildSwitches.get(k);
            if (sw != null) {
                sw.setEnabled(link);
            }
            View row = maskChildRows.get(k);
            if (row != null) {
                row.setAlpha(link
                        ? (isOn(k) ? 1f : 1f) : 1f);
            }
        }
    }

    /** v540: 「验证码与隐私」总开关（code）是「自动复制
     * 验证码」的总开关（wei 的联动规矩，与打码同理）：
     * 总开关关 → 自动复制行置灰且开关不可点；总开关开 →
     * 按自动复制自己的标志位恢复。行为层 BubbleWindow
     * 本来就先过 code 功能门（关了验证码根本不识别），
     * 这里只补 UI 联动。 */
    /** v546: 「长按菜单」行随「通知气泡」总开关联动
     * （同 v540/v544 的规矩）：总开关关 → 行置灰且开关
     * 不可点；总开关开 → 按自身标志位恢复。 */
    private void refreshNotifSubLinkage() {
        boolean master = isOn("notif");
        if (longPressMenuSwitch != null) {
            longPressMenuSwitch.setEnabled(master);
        }
        if (longPressMenuRow != null) {
            longPressMenuRow.setAlpha(master
                    ? (isOn("longPressMenu") ? 1f : 1f) : 1f);
        }
    }

    private void refreshCodeLinkage() {
        boolean link = isOn("code");
        if (autoCopyCodeSwitch != null) {
            autoCopyCodeSwitch.setEnabled(link);
        }
        if (autoCopyCodeRow != null) {
            autoCopyCodeRow.setAlpha(link
                    ? (isOn("autoCopyCode") ? 1f : 1f) : 1f);
        }
    }

    /** v543: 读回看保留时长（分钟）。存字符串 prefs（与
     * bubbleSoundId 同路，备份恢复按字符串回）；读坏了回
     * 默认 3 并清掉坏键，不崩。 */
    private int recallTtlMinValue() {
        try {
            String v = prefs.getString("recallTtlMin", null);
            if (v != null) {
                return FeatureFlags.parseRecallTtlMin(v);
            }
        } catch (Throwable ignored) {
            try {
                prefs.edit().remove("recallTtlMin").commit();
            } catch (Throwable ignored2) {
            }
        }
        return FeatureFlags.RECALL_TTL_MIN_DEFAULT;
    }

    /** v543: 写回看保留时长：落盘（字符串）+ 备份 + 广播给
     * SystemUI 立刻换值并重排栈的到期定时器 + 刷行上显示。 */
    private void setRecallTtlMin(int minutes) {
        int m = FeatureFlags.clampRecallTtlMin(minutes);
        prefs.edit().putString("recallTtlMin",
                String.valueOf(m)).commit();
        SettingsStore.saveAll(this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "recallTtlMin");
        i.putExtra("minutes", m);
        sendBroadcast(i);
        refreshRecallTtlValue();
    }

    private void refreshRecallTtlValue() {
        if (recallTtlValue != null) {
            recallTtlValue.setText(recallTtlMinValue() + " 分钟");
        }
        // v544: 药丸选中态跟值走（面板还没建时内部自动跳过）。
        refreshRecallTtlChips();
    }

        /** v544: 回看保留时长行——跟卡内子开关行同款式（同底色/
     * 图标盘/字号），右边是当前值 + 统一「›」箭头。点行不再
     * 弹系统 AlertDialog（v543 的弹窗 wei 说跟咱们风格不符），
     * 改为在卡内就地展开选择区（buildRecallTtlPanel），照
     * 安静规则/提示音展开卡的路子：visibility 展开收起 +
     * 箭头旋转。回看胶囊关着时这行置灰点不动、展开区收起
     * （refreshRecallLinkage）。 */
    private View buildRecallTtlRow() {
        // v833: 平铺行——去灰底盒与图标砖（卡身 16 内边
        // 距供齐），值与旋转箭头、点开逻辑一字未动。
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(11), 0, dp(11));
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        row.addView(flatTexts("时光机保留时长",
                "划掉的气泡在边缘留多久"));

        recallTtlValue = new TextView(this);
        recallTtlValue.setTextSize(13);
        recallTtlValue.setTextColor(L_ACCENT);
        row.addView(recallTtlValue);

        // v544: 行尾统一「›」箭头（同 buildExpandChevron 的
        // 字形/朝向约定：收起朝下、展开转上），尺寸按行内
        // 比例略小一号。
        recallTtlChev = new TextView(this);
        recallTtlChev.setText("›");
        recallTtlChev.setTextSize(22);
        recallTtlChev.setTextColor(Color.rgb(148, 163, 184));
        recallTtlChev.setGravity(Gravity.CENTER);
        recallTtlChev.setRotation(90f);
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        chlp.leftMargin = dp(6);
        recallTtlChev.setLayoutParams(chlp);
        row.addView(recallTtlChev);
        refreshRecallTtlValue();

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setRecallTtlExpanded(!recallTtlExpanded);
            }
        });
        return row;
    }

    /** v544: 展开/收起回看保留时长的卡内选择区。展开时先按
     * 当前值重绘药丸选中态；联动关着（总开关关）时
     * 不许展开。 */
    private void setRecallTtlExpanded(boolean expanded) {
        if (expanded && !isOn("notif")) {
            expanded = false;
        }
        recallTtlExpanded = expanded;
        if (recallTtlPanel != null) {
            recallTtlPanel.setVisibility(expanded
                    ? View.VISIBLE : View.GONE);
        }
        if (expanded) {
            refreshRecallTtlChips();
        }
        setChevronExpanded(recallTtlChev, expanded);
    }

    /** v544: 回看保留时长选择区（展开在时长行下面，同子行
     * 底色/圆角）：预设胶囊药丸两行（1/3/5/10 分钟 + 自定义），
     * 点预设立即走 v543 的 setRecallTtlMin 落盘+广播；点
     * 「自定义」滑出输入行（数字框 + 分钟 + 确定），确定后
     * 夹紧 1–120 生效并收起输入行，非数字 Toast 不保存。 */
    private LinearLayout buildRecallTtlPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        // v833: 展开区改浅灰底（原半透明白在平白卡上看
        // 不见），左右边距归零贴齐卡身。
        panel.setBackground(rounded(L_TRACK, dp(12)));
        panel.setPadding(dp(12), dp(12), dp(4), dp(4));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(8);
        plp.bottomMargin = dp(6);
        panel.setLayoutParams(plp);
        panel.setVisibility(View.GONE);

        recallTtlChips.clear();
        LinearLayout chipRow1 = new LinearLayout(this);
        chipRow1.setOrientation(LinearLayout.HORIZONTAL);
        panel.addView(chipRow1);
        int[] presets = new int[]{1, 3, 5, 10};
        for (final int mins : presets) {
            TextView chip = buildRecallTtlChip(mins + " 分钟");
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    hideRecallTtlCustomRow();
                    setRecallTtlMin(mins);
                }
            });
            recallTtlChips.put(mins, chip);
            chipRow1.addView(chip);
        }
        LinearLayout chipRow2 = new LinearLayout(this);
        chipRow2.setOrientation(LinearLayout.HORIZONTAL);
        panel.addView(chipRow2);
        recallTtlCustomChip = buildRecallTtlChip("自定义");
        recallTtlCustomChip.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showRecallTtlCustomRow();
                    }
                });
        chipRow2.addView(recallTtlCustomChip);

        // 自定义输入行：默认收起，点「自定义」药丸才滑出。
        recallTtlCustomRow = new LinearLayout(this);
        recallTtlCustomRow.setOrientation(LinearLayout.HORIZONTAL);
        recallTtlCustomRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams crlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        crlp.topMargin = dp(2);
        crlp.bottomMargin = dp(8);
        recallTtlCustomRow.setLayoutParams(crlp);
        recallTtlCustomRow.setVisibility(View.GONE);
        recallTtlCustomInput = new EditText(this);
        recallTtlCustomInput.setInputType(
                android.text.InputType.TYPE_CLASS_NUMBER);
        recallTtlCustomInput.setSingleLine(true);
        recallTtlCustomInput.setTextSize(14);
        // v585: 自定义输入同行换色——轻气泡下墨字浅灰底，
        // 原先白字半透明白底在白卡上看不见。
        recallTtlCustomInput.setTextColor(L_INK);
        recallTtlCustomInput.setHint("1–120");
        recallTtlCustomInput.setHintTextColor(Color.rgb(156, 163, 175));
        recallTtlCustomInput.setBackground(rounded(L_TRACK, dp(10)));
        recallTtlCustomInput.setPadding(dp(10), dp(7), dp(10), dp(7));
        recallTtlCustomInput.setLayoutParams(
                new LinearLayout.LayoutParams(dp(84),
                        ViewGroup.LayoutParams.WRAP_CONTENT));
        recallTtlCustomRow.addView(recallTtlCustomInput);
        TextView unit = new TextView(this);
        unit.setText("分钟");
        unit.setTextSize(13);
        unit.setTextColor(L_SUB);
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ulp.leftMargin = dp(8);
        unit.setLayoutParams(ulp);
        recallTtlCustomRow.addView(unit);
        TextView ok = new TextView(this);
        ok.setText("确定");
        ok.setTextSize(13);
        ok.setGravity(Gravity.CENTER);
        ok.setTextColor(Color.rgb(59, 130, 246));
        ok.setTypeface(ok.getTypeface(),
                android.graphics.Typeface.BOLD);
        ok.setBackground(rounded(L_ACCENT_BG, dp(999)));
        ok.setPadding(dp(16), dp(7), dp(16), dp(7));
        LinearLayout.LayoutParams oklp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        oklp.leftMargin = dp(10);
        ok.setLayoutParams(oklp);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String raw = recallTtlCustomInput.getText() == null
                        ? "" : recallTtlCustomInput.getText()
                                .toString().trim();
                try {
                    setRecallTtlMin(Integer.parseInt(raw));
                    hideRecallTtlCustomRow();
                } catch (NumberFormatException e) {
                    Toast.makeText(MainActivity.this,
                            "请输入数字（1–120 分钟）",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
        recallTtlCustomRow.addView(ok);
        panel.addView(recallTtlCustomRow);

        refreshRecallTtlChips();
        return panel;
    }

    /** v544: 时长药丸——全圆角小胶囊（v834: 上一稿的
     * 内边距/字号加大已回滚，恢复 v833 的 13sp 与
     * 14×7 内边距，着色见 paint）。 */
    private TextView buildRecallTtlChip(String label) {
        TextView chip = new TextView(this);
        chip.setText(label);
        chip.setTextSize(13);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(14), dp(7), dp(14), dp(7));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        lp.bottomMargin = dp(8);
        chip.setLayoutParams(lp);
        return chip;
    }

    /** v544: 按当前值重绘药丸选中态：命中的预设（或非预设
     * 值时的「自定义」）填充卡片主题蓝 + 白字加粗，其余描边
     * 浅底。自定义输入行打开时「自定义」也算选中。 */
    private void refreshRecallTtlChips() {
        int cur = recallTtlMinValue();
        boolean customOpen = recallTtlCustomRow != null
                && recallTtlCustomRow.getVisibility() == View.VISIBLE;
        for (Map.Entry<Integer, TextView> e
                : recallTtlChips.entrySet()) {
            paintRecallTtlChip(e.getValue(),
                    e.getKey().intValue() == cur && !customOpen);
        }
        if (recallTtlCustomChip != null) {
            paintRecallTtlChip(recallTtlCustomChip,
                    customOpen || !recallTtlChips.containsKey(cur));
        }
    }

    private void paintRecallTtlChip(TextView chip, boolean selected) {
        if (chip == null) {
            return;
        }
        android.graphics.drawable.GradientDrawable d =
                new android.graphics.drawable.GradientDrawable();
        d.setCornerRadius(dp(999));
        if (selected) {
            // v834: 上一稿的青绿实底已回滚，恢复 v833
            // 口径（主题蓝填充 + 同色描边、白字加粗）。
            d.setColor(Color.rgb(59, 130, 246));
            d.setStroke(dp(1), L_ACCENT);
            chip.setTextColor(Color.WHITE);
            chip.setTypeface(chip.getTypeface(),
                    android.graphics.Typeface.BOLD);
        } else {
            // v572: 轻气泡下未选 chip 换浅灰底 + 细线
            // 描边、灰字（v833 口径）。
            d.setColor(L_TRACK);
            d.setStroke(dp(1), L_LINE);
            chip.setTextColor(L_SUB);
            chip.setTypeface(chip.getTypeface(),
                    android.graphics.Typeface.NORMAL);
        }
        chip.setBackground(d);
    }

    /** v544: 点「自定义」药丸：滑出输入行（预填当前值），
     * 药丸选中态跟到「自定义」上。 */
    private void showRecallTtlCustomRow() {
        if (recallTtlCustomRow == null) {
            return;
        }
        recallTtlCustomRow.setVisibility(View.VISIBLE);
        if (recallTtlCustomInput != null) {
            recallTtlCustomInput.setText(
                    String.valueOf(recallTtlMinValue()));
            recallTtlCustomInput.selectAll();
            recallTtlCustomInput.requestFocus();
        }
        refreshRecallTtlChips();
    }

    private void hideRecallTtlCustomRow() {
        if (recallTtlCustomRow != null) {
            recallTtlCustomRow.setVisibility(View.GONE);
        }
        refreshRecallTtlChips();
    }

/** v543: 时光机保留时长行的联动（wei 的规矩，同打码）：
     * 通知气泡总开关关→ 时长行置灰且
     * 点不动；开 → 恢复。这里只补 UI。 */
    private void refreshRecallLinkage() {
        if (recallTtlRow == null) {
            return;
        }
        boolean link = isOn("notif");
        recallTtlRow.setEnabled(link);
        recallTtlRow.setAlpha(link ? 1f : 1f);
        // v544: 展开区跟着置灰；联动关时直接收起（收起即点不动）。
        if (recallTtlPanel != null) {
            recallTtlPanel.setAlpha(link ? 1f : 1f);
            if (!link) {
                setRecallTtlExpanded(false);
            }
        }
    }

    /** v530: 场景模式是名单「场景里」一列的总开关（wei 定，
     * 与打码/销毁同理）：关 → 每行的场景分段置灰且不可点；
     * 开 → 恢复可点。「平时」一列不受影响。行为层 BubbleWindow
     * 的场景门直接查 FeatureFlags.sceneMode，关了整体跳过。 */
    private void refreshSceneLinkage() {
        boolean on = isOn("sceneMode");
        for (Map.Entry<String, SegControl> en
                : quietSceneSegs.entrySet()) {
            SegControl seg = en.getValue();
            if (seg != null) {
                for (TextView item : seg.items) {
                    if (item != null) {
                        item.setEnabled(on);
                    }
                }
            }
            View row = quietSceneSegRows.get(en.getKey());
            if (row != null) {
                row.setAlpha(on ? 1f : 1f);
            }
        }
    }


    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }

    // v354: 重启系统界面。弹确认，确认后 root 杀掉 SystemUI 进程，
    // 系统会自动把它拉起来（状态栏/导航栏黑几秒后恢复），不用整机重启。
    private void restartSystemUI() {
        new AlertDialog.Builder(MainActivity.this)
                .setTitle("重启系统界面")
                .setMessage("状态栏和导航栏会黑几秒后恢复。确定重启吗？")
                .setPositiveButton("重启", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        new Thread(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    Process p = Runtime.getRuntime().exec(
                                            new String[]{"su", "-c",
                                                    "pkill -f com.android.systemui"});
                                    p.waitFor();
                                    if (p.exitValue() != 0) {
                                        Runtime.getRuntime().exec(
                                                new String[]{"su", "-c",
                                                        "killall com.android.systemui"});
                                    }
                                } catch (Throwable e) {
                                    runOnUiThread(new Runnable() {
                                        @Override
                                        public void run() {
                                            Toast.makeText(MainActivity.this,
                                                    "重启失败：没有拿到 root 权限",
                                                    Toast.LENGTH_SHORT).show();
                                        }
                                    });
                                }
                            }
                        }).start();
                        Toast.makeText(MainActivity.this, "正在重启系统界面…",
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }
}
