package com.chenan.flymebobo;

import android.animation.Animator;
import android.animation.AnimatorSet;
import android.animation.Keyframe;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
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
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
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
            new Feature("notif", "轻气泡", null,
                    null,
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
                    null,
                    null,
                    Color.rgb(59, 130, 246), "留", false, "notif"),
            // v546: 长按菜单——长按普通胶囊约 0.4 秒出菜单，
            // 核心是快捷回复（通知自带 RemoteInput 才有）；
            // 菜单项按通知实际能力出现，绝不放死按钮。默认开。
            // v549 注：v546 当时只加了字段/联动/搜索索引，漏了
            // 这三条 Feature 条目，设置里根本没这两行（dex 里
            // 只有搜索字符串）——v549 一并补上，行才真的出来。
            new Feature("longPressMenu", "长按菜单", null,
                    null,
                    Color.rgb(59, 130, 246), "按", true, "notif"),
            new Feature("dl", "下载与安装", null,
                    null,
                    Color.rgb(245, 158, 11), "下"),
            // v989(P4): 韧性三开关挂本卡（与下载链重设计
            // 同批落地）。默认全开，关掉各自回到无此兜底
            // 的老行为，不影响其他功能。
            new Feature("wdRescue", "看门狗自救", null,
                    "开着（默认）：通知服务主线程卡死约 18 秒，看门狗先请求系统重绑监听；约 45 秒仍不恢复，就重启本进程、让系统在新进程里重新绑定。\n关掉：只记录卡死报告，不自救（2026-12-03 晚那种一卡整晚、横幅照弹就是没自救的样子）。",
                    Color.rgb(245, 158, 11), "救", true, "dl"),
            new Feature("nsFallbackCancel", "拦截兜底撤除", null,
                    "开着（默认）：通知服务卡死被看门狗证实（持续约 20 秒以上）期间，本应被撤掉的原通知由通知栏钩子侧直接代撤，横幅不漏出来；服务一恢复就自动停用。\n关掉：卡死期间原通知可能弹横幅，直到服务恢复。",
                    Color.rgb(245, 158, 11), "兜", true, "dl"),
            new Feature("pillLoopGuard", "药丸续闪守卫", null,
                    "开着（默认）：气泡显示设为「一直显示」时，续闪的药丸若超过 10 分钟没有新通知刷新、或它的源通知已不在收纳里，自动停闪。\n关掉：续闪只靠打开面板、处理通知来停。",
                    Color.rgb(245, 158, 11), "守", true, "dl"),
            // v527: 验证取件码卡改名「验证码与隐私」（wei 定）：
            // 码本身（自动复制/取件钉住）+ 敏感打码同卡分区。
            new Feature("code", "验证码与隐私", null,
                    null,
                    Color.rgb(34, 197, 94), "码"),
            // v540: 自动复制验证码开关（wei 要求）——v244 起
            // 验证码一直是无条件自动复制，这次给个开关。默认
            // 开（= 现状）；关掉后验证码只显示、不写剪贴板。
            // 排在「敏感打码」分区标题之前（码本身那一区）。
            // 「验证码与隐私」总开关（code）关时此行置灰
            // （refreshCodeLinkage）。
            new Feature("autoCopyCode", "自动复制验证码", null,
                    "开着（默认）：识别出验证码的同时把码复制到剪贴板，切过去直接粘贴。\n关掉：验证码只显示、不复制，剪贴板保持原样。\n取件码本来就不自动复制，不受这个开关管。",
                    Color.rgb(34, 197, 94), "复", true, "code"),
            // v524: 敏感打码——嵌进“验证取件码”卡片里。总开关 +
            // 锁屏、录屏/投屏两个分开关（用户 2026-11-26 “1得加
            // 开关”）。开着时锁屏/录屏/投屏状态下验证码、取件码
            // 只显示应用名 +「验证码 ••••••」，不露码；状态解除
            // 自动恢复全文。自动复制不受影响（剪贴板还是真码）。
            new Feature("mask", "敏感打码", null,
                    null,
                    Color.rgb(244, 63, 94), "隐", true, "code"),
            new Feature("maskLock", "锁屏时", null,
                    null,
                    Color.rgb(244, 63, 94), "锁", true, "code"),
            new Feature("maskRecord", "录屏、投屏时", null,
                    null,
                    Color.rgb(244, 63, 94), "录", true, "code"),
            // v526: 普通应用也打码——同样嵌进“验证取件码”卡片，
            // 排在三个打码开关之后。默认关（用户 2026-11-26
            // 定）：开着时敏感场景下普通应用通知也隐藏内容，
            // 只显示应用名 +「内容已隐藏」；验证码/取件码不受
            // 它管，音乐/下载/实况/导航/来电也不受影响。
            new Feature("maskApps", "普通应用也打码", null,
                    "开着时，锁屏/录屏/投屏状态下普通应用的通知也隐藏内容，只显示应用名 +「内容已隐藏」。\n默认开（v845 按 wei 导出配置）；关着只打码验证码/取件码。\n音乐、下载、实况、导航、来电不受影响。",
                    Color.rgb(244, 63, 94), "普", true, "code"),
            // v530: 场景模式总开关（wei 定）——场景识别一直常开，
            // 这次给它一个总开关，默认开不改变现有行为。排在
            // 安静规则卡里、应用名单上方（buildQuietRulesCard
            // 手工挂），parent 记 "quiet" 只为不占顶层行、也不被
            // 任何顶层卡按 parent 自动收编。备份走功能开关的
            // f. 前缀（f.sceneMode），SettingsStore 通用落盘。
            new Feature("sceneMode", "场景模式", null,
                    "开着（默认）：进游戏、看视频全屏时，普通通知先排队，\n退出场景再统一收进面板；名单里设了「突破」的应用立即收纳。\n关掉：全屏里通知也照常收纳，场景例外同时失效。",
                    Color.rgb(99, 102, 241), "景", true, "quiet"),
            // v998: 场景中隐藏呼吸灯（wei 定）——独立开关，
            // 默认关，与场景模式（只管消息）脱钩。挂场景卡
            // 里、紧贴场景模式行下方（buildQuietRulesCard
            // 手工挂），parent 同记 "quiet"，颜色同卡
            // QUIET_INDIGO，备份走 f. 前缀通用落盘。
            new Feature("sceneHideDot", "场景中隐藏呼吸灯", null,
                    null,
                    Color.rgb(99, 102, 241), "藏", false, "quiet"),
            // v555: 安静规则两件套（wei 定：整合进安静规则卡、
            // 应用名单下方，不另开卡片）——连发突破 / @我突破。
            // parent 同 sceneMode 记 "quiet"，手工
            // 挂进 buildQuietRulesCard；颜色同卡的 QUIET_INDIGO。
            new Feature("burstBreak", "连发突破", "同一人连发 3 条，第 3 条突破排队",
                    "开着（默认）：同一个人（同一会话）5 分钟内连发消息，\n到第 3 条时如果正赶上场景/静默排队，就立即收纳并闪一下，\n前面排队的也一并收进面板。连发多半是真有急事。\n关掉：连发也照常排队。",
                    Color.rgb(99, 102, 241), "连", true, "quiet"),
            new Feature("mentionBreak", "@我突破", null,
                    null,
                    Color.rgb(99, 102, 241), "@", true, "quiet"),
            // v527: miniwindow 是「点卡片打开 App」的单选
            // （小窗/全屏），轻气泡卡里用示意图卡呈现，
            // parent "openway" 只为不占顶层行，标志位不变。
            new Feature("miniwindow", "点卡片打开 App", null,
                    null,
                    Color.rgb(14, 165, 233), "窗", true, "openway"),
            // v532: 视频App开关——轻气泡卡的音乐卡片一节里。视频
            // App 的播放器通知带着和音乐一样的信号（媒体会话），
            // 一直也会被收成音乐胶囊；这个开关管收不收。默认开
            // （与现状一致）。关掉后视频 App 播放按普通通知走，
            // 正经音乐 App 不受影响。
            new Feature("musicVideo", "视频App", null,
                    "开着：B站、抖音、腾讯视频这些\n视频 App 播放时，播放器通知也收进音乐卡片。\n关掉后（默认，v845 按 wei 导出配置）：视频 App 的播放不再进音乐卡片，\n按普通通知走；正经音乐 App 不受影响。",
                    Color.rgb(219, 39, 119), "视", false, "music"),
            // v478: 反方向的钟——轻气泡卡的音乐卡片一节里。音乐跑马灯：
            // 开着时放音乐，屏幕边缘一圈 LED 灯珠亮起来，像 00 年代
            // 金立/中天/天语老按键机机身上的跑马灯：灯珠密密嵌满一圈，
            // 追逐、齐闪、交替、随机闪几个花样轮着来；音乐停了就灭。
            // 默认关（用户 2026-11-23 “默认关闭”）。副标题（介绍）
            // 用户 2026-11-23 “把这个介绍去了”——只留名字，不写介绍。
            new Feature("musicLed", "反方向的钟", null,
                    null,
                    Color.rgb(219, 39, 119), "钟", false, "music"),
            // v865: 音乐卡光幕（wei 定，预览定版）——音乐
            // 卡换成悬浮光幕的样子：没有底座、没有背景板，
            // 封面、歌名、歌词、进度都以光的形态浮在面板
            // 上，按钮是无外框的光字形。默认开；关掉回现
            // 行音乐卡。挂在音乐卡片一节里、随总开关置灰。
            new Feature("lightMusicScreen", "音乐卡光幕", null,
                    "开着（默认）：面板里的音乐卡是一块悬浮的光幕——\n封面带着光环缓缓转，歌名歌词是光字，\n进度是一条光轨，按钮没有外框。\n右上角电源键和左滑都能关机（暂停音乐 +\n黑白电视关机动画）。\n关掉：音乐卡回现在的样子。",
                    Color.rgb(219, 39, 119), "幕", true, "music"),
            // v886: 「隐藏通知栏音乐卡」已按 wei 令整项
            // 删除（判没效果、「不做了」），勿再加回。
            // v879: 飘音符（wei 定，两开关各默认关）——
            // 面板打开且音乐在播时，面板里挂一层飘层，
            // 垫在所有卡片之后、只在卡间空当露面：
            // 「飘音符 · 音乐卡」音符只在音乐卡周围飘；
            // 「飘音符 · 全卡」音符在整个面板飘（两开
            // 以全卡范围为准）。不绑音乐卡形态，普通卡
            // /光幕卡一样。挂音乐卡片一节、随总开关置灰。
            // v891: 第三个开关「飘歌词」已按 wei 令整项
            // 删除，勿再加回。
            new Feature("musicFloatCard", "飘音符 · 音乐卡", null,
                    null,
                    Color.rgb(219, 39, 119), "飘", false, "music"),
            new Feature("musicFloatAll", "飘音符 · 全卡", null,
                    null,
                    Color.rgb(219, 39, 119), "飘", true, "music"),
            // v886: 飘音符 · 歌词（wei 定，默认关）——
            // 词跟随开着、歌词在屏幕边缘亮着时，小音符
            // 在旁边轻轻飘（与面板飘层同一套视觉语
            // 言）。生命周期：播放时飘、暂停时冻在原地
            // 保持可见、音乐结束才淡出消散。挂音乐卡片
            // 一节（歌词邻座）、随音乐总开关置灰。
            // v891: 名称按 wei 令与上面两行统一成「飘音
            // 符 · 歌词」，本行文案不写「药丸」二字。
            new Feature("lyricPillFloat", "飘音符 · 歌词", null,
                    null,
                    Color.rgb(219, 39, 119), "符", false, "music"),
            // v969: 歌词渐变流转（wei 点名，默认关）——
            // 词跟随歌词药丸的文字改吃六色渐变流转着
            // 色（与呼吸灯「流转」同款），明暗还跟呼吸
            // 灯同周期起伏。只染歌词药丸文字，面板/光
            // 幕卡的歌词行不动。挂音乐卡片一节（歌词
            // 邻座）、随音乐总开关置灰。
            new Feature("lyricFlow", "歌词渐变流转", null,
                    null,
                    Color.rgb(219, 39, 119), "彩", false, "music"),
            // v970: 歌词胶囊流光边框（wei 点名，默认关）
            // ——词跟随歌词药丸的边框改吃六色渐变流光
            // （与歌词渐变流转同款调色板/相位），明暗
            // 还跟呼吸灯同周期起伏。与染文字的
            // lyricFlow 互相独立、可单独开也可同开。
            // 挂音乐卡片一节（歌词渐变流转邻座）、随
            // 音乐总开关置灰。
            new Feature("lyricBorderFlow", "歌词胶囊流光边框", null,
                    "开着：开着词跟随、歌词在边缘亮着时，\n歌词药丸的边框是六色渐变、缓缓流动，\n明暗跟呼吸灯同一个节奏起伏。\n关掉（默认）：边框照旧。\n跟「歌词渐变流转」各管各的，可以只开一个。",
                    Color.rgb(219, 39, 119), "框", false, "music"),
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
    // v916: 标题行状态检测丸（状态值：0 运行中 /
    // 1 缺通知权限 / 2 未激活）、主设置页入场动画
    // 守卫（v913 同款，只播一次）、冷启动统一权限
    // 申请的进程内会话守卫（本次会话不重复弹）。
    private TextView statusPillView;
    private int statusPillState;
    private boolean enterPlayed;
    private static boolean sStartupPermsAsked;
    // v916: 启动动画（方案 A）遮罩与进程级守卫
    // （热启动不重播，只冷启动进程内播一次）。
    private android.widget.FrameLayout splashOverlay;
    private SplashAnimView splashView;
    private boolean splashFinished;
    private static boolean sSplashPlayedThisProcess;

    // v1205: App 首页整页撤销（wei 定「这个页面
    // 不要了」）——入口直接进设置页，顶部 A 案状
    // 态总览卡（预览 she-zhi-shou-ye-zai-she-ji-
    // yu-lan）+ 七组手风琴。settingsRoot 即入口页
    // 本体。
    private LinearLayout settingsRoot;
    // v1205: 总览卡控件登记（状态行/三计数/三快
    // 捷开关，refreshOverviewCard 同步真实值）。
    private View overviewDot;
    private TextView overviewStatus;
    // v1234: 总览通道状态检测（只展示）+ 重启反馈行。
    private LinearLayout overviewChannelRows;
    private TextView overviewRestartFeedback;
    private TextView overviewCollected;
    private TextView overviewSummary;
    private TextView overviewXinyu;
    private KaiSwitch overviewDndSwitch;
    private TextView overviewDndState;
    private KaiSwitch overviewVoiceSwitch;
    private TextView overviewVoiceState;
    private KaiSwitch overviewXinyuSwitch;
    private TextView overviewXinyuState;
    // v1073: 节日皮肤提示行（皮肤在场才建；随首
    // 页撤销迁到设置总览卡下方，点按进皮肤页）。
    private View festHintRow;
    /** v1314：合并页第二组「配置共享」的动态行引用（主设备
     * 右端值、同步口令右端值、通知镜像开关本体，见
     * refreshShareRows / refreshSyncLinkage）。 */
    private View lanMirrorSwitch;
    private TextView sharePrimaryValue;
    private TextView sharePassValue;
    /** v1307：多端同步两页的动态行引用（总开关
     * 副文案、内容计数、上次同步、设备行、另一
     * 边同步行，见 refreshSyncLinkage）。 */
    private TextView lanMasterSub;
    private TextView lanContentCount;
    private TextView lanSyncStatus;
    private TextView lanSyncNowBtn;
    private TextView lanTabletSub;
    private TextView lanTabletPill;
    private TextView lanSelfPill;
    private TextView lanSelfSub;
    private View lanTabletRow;
    private View[] lanContentSwitches = new View[4];
    private View lanContentRows;
    /** v1167: 「数据与关于 › 到家判定测试」里
     * 的手动登记只读行（家/工作各一，页面打开
     * 与回前台时刷新，见 refreshManRegLines）。 */
    private android.widget.TextView manRegHomeLine;
    private android.widget.TextView manRegWorkLine;
    /** v1167: 「最近判定」读数行（挂在四组证
     * 据开关行下 + 区块末尾小结行，页面打开/
     * 回前台时现读快照文件刷新）。 */
    private android.widget.TextView snapGpsLine;
    private android.widget.TextView snapWifiLine;
    private android.widget.TextView snapCellLine;
    private android.widget.TextView snapBtLine;
    private android.widget.TextView snapSummaryLine;
    /** v1178: 发声测试折叠组与反馈行（每通道
     * 一行、只记最近一次；结果广播回来落
     * flymebobo_testfb 账本并刷行）+ 判定现算
     * 去抖句柄（展开/拨开关连发只算一次）。 */
    private LinearLayout voiceTestFoldBlock;
    private TextView voiceTestFoldChev;
    private boolean voiceTestFoldOpen;
    private final java.util.HashMap<String,
            TextView> voiceTestFbLines =
            new java.util.HashMap<>();
    private android.content.BroadcastReceiver
            voiceTestResultReceiver;
    private final android.os.Handler
            liveVerdictHandler = new android.os.Handler(
                    android.os.Looper.getMainLooper());
    private final Runnable liveVerdictRunnable =
            new Runnable() {
                @Override
                public void run() {
                    computeLiveVerdict();
                }
            };
    /** v1168: 「到家判定测试」折叠组（数据与关于
     * 卡内，wei 定改折叠）——沿本页折叠组口径：
     * 默认收起、展开态只在本次页面内存活、不落
     * 盘（同 dotFold/pillFold 等组）；组头点按与
     * 搜索跳转 expandCard "testfold" 共用
     * setTestFoldExpanded，展开瞬间现刷登记行/
     * 读数行保证新值。 */
    private LinearLayout testFoldBlock;
    private TextView testFoldChev;
    private final boolean[] testFoldOpen =
            new boolean[]{false};
    /** v1260: 「触发检测（测试）」折叠组（我的 ›
     * 诊断页，测试版才有，正式版整组不渲染）——
     * 与 testFoldBlock 同处同风格：组头＋折叠块，
     * 10 条每条一行（学到的触发值＋上次检测结果
     * ＋「立即检测」钮），旁边两个测试开关（解除
     * 拦截/关闭去重，值存独立测试键文件
     * flymebobo_diagtest）。展开态只在本次页面内
     * 存活、不落盘；展开即后台重算一次学到的值。 */
    private LinearLayout trigTestFoldBlock;
    private TextView trigTestChev;
    private final boolean[] trigTestFoldOpen =
            new boolean[]{false};
    private final java.util.HashMap<String,
            TextView> trigLearnedViews =
            new java.util.HashMap<>();
    private final java.util.HashMap<String,
            TextView> trigResultViews =
            new java.util.HashMap<>();
    private boolean trigTestLoaded = false;
    /** v1271: 「问答卡打开 App（测试）」折叠组
     * （我的 › 诊断页，测试版才有，正式版整组不
     * 渲染）——与触发检测组同处同风格：组头＋折
     * 叠块，四行（推荐歌·放/推荐店·打开看看/
     * 推荐东西·打开看看/链接记忆与第二次直达），
     * 每行「立即测试」钮点一下走真路跑一遍
     * （心语生成→药丸→面板上卡→点卡上按钮验
     * 动作），成败由 NS 回 testfb 刷反馈行
     * （v1282 真路测试，v1273 直插已撤）；
     * 手动点按不计节流，安静时段不拦手动测试，
     * 总开关与题材静默照常拦。 */
    private LinearLayout recoTestFoldBlock;
    private TextView recoTestChev;
    private final boolean[] recoTestFoldOpen =
            new boolean[]{false};
    private TextView recoLinkSubView;
    /** v1124: 通用皮肤入口行右端的当前款名小字
     * （从通用皮肤页回来时在 onResume 刷新）。 */
    private android.widget.TextView commonSkinState;
    private View remindCardView;
    // v1205: 语音播报组头登记（总览卡快捷开关拨
    // 动后同步组内总开关视图）。
    private View voiceFoldHeadView;

    // v527 设置页重构：搜索定位用的登记表。
    // cardBodies/cardExpanded：功能卡的展开区（搜索跳转要能程序展开）。
    private final Map<String, View[]> cardBodies = new HashMap<>();
    private final Map<String, boolean[]> cardExpanded = new HashMap<>();
    // v1205: 常用卡展开段箭头登记（手风琴收起
    // 同级段时同步箭头朝向）。
    private final Map<String, TextView> cardChevrons =
            new HashMap<>();
    // subRowViews：卡内子开关行（按 feature key）。
    private final Map<String, View> subRowViews = new HashMap<>();
    // searchTargets：非子开关的可定位视图（滑条行、页脚链接等，按 id）。
    private final Map<String, View> searchTargets = new HashMap<>();
    // topCardViews：顶层功能卡视图（与 TOP_FEATURES 同序，搜索定位用；
    // 原功能引导已于 v924 摘除）。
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
    // v1253: 早报线摘除——「早报时间与城市」导航行
    // 与行内编辑区已删；以下四字段退役保留（不再建行）。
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
    // v916: 状态检测丸的页内轻量轮询（3 秒一算，
    // 只在页面可见时跑，借 quietTicker 的 Handler）。
    private boolean statusTicking;
    private final Runnable statusTick = new Runnable() {
        @Override
        public void run() {
            refreshStatusPill();
            // v1205: 总览卡快捷开关与组内双向同步
            // （组内拨动/免打扰到期都对一遍）。
            refreshOverviewSwitches();
            // v1023: 页内轮询顺手重画体检（今日计数/
            // 唤醒/供血见证都是落盘口径，3 秒对一遍
            // 最新值；只读不发请求）。
            refreshHealthViews();
            if (statusTicking) {
                quietTicker.postDelayed(this, 3000);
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
    // v1151: 安全区关态横幅引用（refreshSecZone
    // State 随安全开关显隐）。v1153: 逐项撤掉
    // 后，逐项开关/行登记表（secItemSwitches /
    // secItemRowsMap）一并退役；新增承接注记行
    // 引用（v1151 逐项全开承接为开放时显形）。
    private View secOffBanner;
    private TextView secZoneLabel; // v1203 安全区状态标
    private View secInheritNote;
    // v991: 语音播报子开关的开关视图——总开关
    // （voiceAnnounce）关时置灰联动
    // （refreshVoiceLinkage；buildSwitch 按键登记）。
    private final Map<String, View> voiceChildSwitches = new HashMap<>();
    // v1000: 语速/音调滑杆行——随语音总开关联动置
    // 灰（refreshVoiceLinkage；行直建处登记）。
    private final java.util.List<View> voiceChildRows =
            new java.util.ArrayList<>();
    // v1003: 音色行当前值视图——从音色选择页改选
    // 回来时在 onResume 刷新（行直建处登记）。
    private TextView voiceSpeakerVal;
    // v1154: 自带 Key 通道音色行当前值视图——从通
    // 道音色名单页改选/克隆回来时在 onResume 刷新
    // （行在自带 Key 卡内直建处登记）。
    private TextView aiTtsVoiceVal;
    // v1011: 普通通知播报详细程度 chips（选档时
    // 重绘）与「播报普通通知」行副文案视图（副文
    // 案随档位变；buildSubSwitch 处按 key 登记）。
    // v1256: chips 盒改在念什么页「普通通知」组
    // 里、点「播报普通通知」行展开（默认收起）——
    // 盒与行本体见下两字段（搜索索引落点用行）。
    private final java.util.Map<String, TextView>
            voiceDetailChips =
            new java.util.HashMap<>();
    private TextView voiceArrivalSub;
    private View voiceDetailChipsBox1256;
    private View voiceArrivalRow1256;
    // v1142: 回家路况 Key 行（凭证录入、非开关，
    // 保留）——置灰从属主动提醒，见 refresh-
    // AmapLinkage。（原 v1141 下班提前提醒开关行
    // 已按 wei 令撤除：这些不加开关。）
    // v1029: 指定耳机行与当前值视图——从选择页改
    // 选回来时在 onResume 刷新（行直建处登记）；
    // 行的置灰走 refreshVoiceHeadphoneLinkage
    // （语音总开关 AND 耳机开关两层，不进
    // voiceChildRows 以免被 refreshVoiceLinkage
    // 的单层口径覆盖）。
    private View voiceHpDeviceRow;
    private TextView voiceHpDeviceVal;
    // v1085: 到家破例行——置灰走 refreshVoice-
    // HeadphoneLinkage 的两层口径（语音总开关
    // AND 耳机开关，同指定耳机行；不登记
    // voiceChildSwitches 以免被 refreshVoice-
    // Linkage 的单层口径覆盖）。
    private View voiceHomeBypassRow;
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
    // v882: 音乐卡片组改折叠展开（wei 令）——子项区
    // 容器/主行箭头/展开态，主行点按与搜索跳转
    // （expandCard "music"）共用；默认收起。
    private LinearLayout musicSubBlock;
    private TextView musicSubChev;
    private final boolean[] musicSubOpen = new boolean[]{false};
    // v896: 「卡片透明度调整」折叠区——外观滑杆组内
    // 的子组（四类卡各自的透明度滑杆），主行点按
    // 与搜索跳转（expandCard "cardalpha"）共用展开
    // 态；默认收起。四滑杆行引用给搜索定位。
    private LinearLayout cardAlphaBlock;
    private TextView cardAlphaChev;
    private final boolean[] cardAlphaOpen = new boolean[]{false};
    // v907: 外观卡按对象分三组折叠（wei 定）——「呼
    // 吸灯」组 /「气泡」组 /「面板」组，全卡 14 项正
    // 好分完、无平铺剩余；三组默认收起，展开态与主
    // 行点按、搜索跳转（expandCard "dotfold" /
    // "pillfold" / "panelfold"）共用。卡片透明度调
    // 整子组原样套在「面板」组内（expandCard
    // "cardalpha" 连带展开面板组）。
    private LinearLayout dotFoldBlock;
    private TextView dotFoldChev;
    private final boolean[] dotFoldOpen = new boolean[]{false};
    private LinearLayout pillFoldBlock;
    private TextView pillFoldChev;
    private final boolean[] pillFoldOpen = new boolean[]{false};
    private LinearLayout panelFoldBlock;
    private TextView panelFoldChev;
    private final boolean[] panelFoldOpen = new boolean[]{false};
    // v907: 面板卡片卡按卡片分四组折叠（wei 定）——
    // 「信息卡」组（信息卡片节全套）/「音乐卡」组
    // （音乐卡片节全套，展开结构换同款组头、沿用
    // musicSubBlock/musicSubOpen/musicSubChev）/
    // 「通知卡」组（大卡模式 + 打开方式）/「其他」
    // 组（长按菜单 + 时光机保留时长）。四组默认收
    // 起，搜索跳转 expandCard "infofold" / "music" /
    // "notiffold" / "otherfold"。
    private LinearLayout infoFoldBlock;
    private TextView infoFoldChev;
    private final boolean[] infoFoldOpen = new boolean[]{false};
    // v980: 「实时天气背景」开关行引用（搜索跳转落
    // 点用）。
    private View infoWxBgRow;
    private LinearLayout notifFoldBlock;
    private TextView notifFoldChev;
    private final boolean[] notifFoldOpen = new boolean[]{false};
    private LinearLayout otherFoldBlock;
    private TextView otherFoldChev;
    private final boolean[] otherFoldOpen = new boolean[]{false};
    // v907: 提醒卡整卡改折叠卡（wei 定）——卡头名
    // 「早报与消息提醒」（分组标签仍叫「提醒」），
    // body/箭头引用给搜索跳转展开（expandCard
    // "remind"）。
    private View remindBody;
    private TextView remindChev;
    // v1062: 「信息卡自动入日历」行下的日历权限
    // 提示行（缺权限才显示，onResume 重算）。
    private TextView infoCalPermHint;
    // v1012: 「语音播报」小节改折叠组（wei 定：十四
    // 行摊开太长）——组头（标题+总开关+箭头）/内容
    // 块/展开态，口径同页内其余折叠组：默认收起，
    // 展开态与组头点按、搜索跳转（expandCard
    // "voicefold"）共用；块不登记置灰（块内各行照
    // 旧各自登记 refreshVoiceLinkage，防双重压暗）。
    private LinearLayout voiceFoldBlock;
    private TextView voiceFoldChev;
    private final boolean[] voiceFoldOpen = new boolean[]{false};
    private View infoAlphaRow;
    private View musicAlphaRow;
    private View noteAlphaRow;
    private View notifAlphaRow;
    // v886: 音乐主行（无开关、只展开）与展开区第一行
    // 的「音乐总开关」行引用（搜索跳转落点用）。
    private View musicMasterRowView;
    private View musicMasterSwitchView;
    // v603: AI 助手独立成卡（wei 定）——卡/body/箭头
    // 引用给搜索跳转展开（expandCard "ai"）。
    private View aiCardView;
    private View aiBody;
    private TextView aiChev;
    // v908: Ai 卡折叠分组（wei 逐项点定）——「摘要与打标」/
    // 「AI 管家」/「记忆与提示词」/「手动识别」/「AI 通道」
    // 五组，默认收起，展开态与组头点按、搜索跳转
    // （expandCard "aisumfold" / "aibutlerfold" / "aimemfold" /
    // "aimanualfold" / "aichannelfold"）共用。组头登记整卡
    // 置灰（refreshAiLinkage），块容器不登记防双重压暗。
    private LinearLayout aiSumFoldBlock;
    // v1250: 打标独立成大类（wei 2026-12-14 定做法
    // 二）——打标五处行自 aiSumFoldBlock 拆出，另
    // 起一块 aiTagFoldBlock，落管家 › 打标页；摘
    // 要行留 aiSumFoldBlock，落管家 › 摘要页。
    // 两块只分行、不分链路：打标链路/通道行
    // FN_TAG/提示词 KEY_TAGS/本地词表回路都不动。
    private LinearLayout aiTagFoldBlock;
    // v1250: 摘要页 AI 行（buildSummaryClsRows1250
    // 建）与声音 › 念什么的摘要发声行（v1253-voice，
    // buildVoiceClsGroups1256 建）——搜索索引落点用
    // （buildSearchIndex 在组装之后跑，行已建好）。
    // voiceSummary 行不进 lightAiSubViews
    // （v1249 口径：出声闸不归 AI 总开关管，AI 总
    // 开关关时不置灰）。
    private View summaryAiClsRow;
    private View summaryVoiceClsRow;
    // v1256: 念什么页整页一张卡——「心语发声」行
    // （搜索索引落点用；旧整卡 voiceClsCard1253
    // 随五张卡撤掉，行在 buildVoiceClsGroups1256 建）。
    private View xinyuVoiceRow1256;
    // v1257: 充电提醒独立成组（心语页语音小类之后、
    // 开口时机之前）——组本体（搜索落点＋AI 总开关
    // 置灰登记用）与总开关关时才现的提示行；到时提
    // 醒页票务两行搜索落点。
    private View chargeRemindGroup1257;
    private TextView chargeRemindNote1257;
    private View timedTicketRow1257;
    private View timedTicketCountdownRow1257;
    // v1257: 首页回顾信息卡（通道组卡片上面）——两
    // 条的正文与「看全文 ›」行，refreshSixHome 回
    // 首页时重读每周回顾文本。
    private View reviewCard1257;
    private TextView reviewWeeklyBody1257;
    private TextView reviewWeeklyMore1257;
    private TextView reviewDailyBody1257;
    private TextView reviewDailyMore1257;
    private TextView reviewDailyNote1257;
    private final boolean[] reviewWeeklyOpen1257 =
            new boolean[]{false};
    // v1320: 主页心语反馈卡（wei 2026-12-19 00:13 定，照预览
    // xin-yu-fan-kui-qia-yu-lan）——周结卡下面、总览卡上面
    // 一张卡，问最新一条没评过的心语；面板版不要。
    private LinearLayout fbCard1320;
    private TextView fbText1320;
    private TextView fbMeta1320;
    private TextView fbRemain1320;
    private TextView fbProg1320;
    private long fbTs1320;
    private String fbTopic1320;
    private static final int FB_STOP_AFTER_1320 = 3;
    private static final int FB_TEAL_D_1320 =
            Color.rgb(8, 122, 104);
    private final boolean[] reviewDailyOpen1257 =
            new boolean[]{false};
    // v1262: 睡点行视图（副文案/徽标/清除钮随值刷新）。
    private TextView bedtimeRowSub1262;
    private TextView bedtimeRowBadge1262;
    private View bedtimeRowClear1262;
    // v1264: 念什么页心语组「天气预报（本地）」行
    // （行本体/副文案/早上播报时间子行的副文案/
    // 徽标/清除钮随值刷新；搜索落点用行本体）。
    private View wxLocalRow1264;
    private TextView wxLocalSub1264;
    private TextView wxLocalMorningSub1264;
    private TextView wxLocalMorningBadge1264;
    private View wxLocalMorningClear1264;
    // v1266: 关于弹窗版本行连点计数（点 7 下进
    // 隐藏开关——双源对比；3000ms 内连点才计，
    // 隔久了重计）。
    private int aboutVersionTaps1266;
    private long aboutVersionTapAt1266;
    private TextView aiSumFoldChev;
    private final boolean[] aiSumFoldOpen = new boolean[]{false};
    // v1151: 「AI 形象」独立组（原「摘要形象」整
    // 段自摘要与打标组迁出、自成一块）——头像 /
    // 她的名字 / 她对用户的称呼 / 播报音色四件。
    // v1153: 语速 / 音调两行也搬入，共六件。
    private LinearLayout aiPersonaFoldBlock;
    private TextView aiPersonaFoldChev;
    private final boolean[] aiPersonaFoldOpen =
            new boolean[]{false};
    private LinearLayout aiButlerFoldBlock;
    private TextView aiButlerFoldChev;
    private final boolean[] aiButlerFoldOpen = new boolean[]{false};
    private LinearLayout aiMemFoldBlock;
    private TextView aiMemFoldChev;
    private final boolean[] aiMemFoldOpen = new boolean[]{false};
    private LinearLayout aiManualFoldBlock;
    private TextView aiManualFoldChev;
    private final boolean[] aiManualFoldOpen = new boolean[]{false};
    private LinearLayout aiChannelFoldBlock;
    private TextView aiChannelFoldChev;
    private final boolean[] aiChannelFoldOpen = new boolean[]{false};
    // v974: 「超级Aicy」大类头（wei 定结构）——套在
    // 「AI 通道」组内「超级Aicy供血」小节之上的一层
    // 折叠：大类「超级Aicy」› 子类小节「超级Aicy供
    // 血」› 三开关。点头展开/收起，默认收起；展开
    // 态与组头点按、搜索跳转（expandCard
    // "aisuperfold"）共用（存法同其余折叠组：内存
    // boolean[]）。大类头登记整卡置灰
    // （refreshAiLinkage），块容器不登记防双重压暗
    // （块内各行已各自登记）。
    private LinearLayout aiSuperFoldBlock;
    private TextView aiSuperFoldChev;
    private final boolean[] aiSuperFoldOpen = new boolean[]{false};
    // v914: 来源标签开关行（AI 通道组内，搜索落点）。
    private View aiSrcTagRow;
    // v928: Agent 供血开关行 + 模式 chips 盒（AI
    // 通道组内）。
    private View agentSwapRow;
    private View agentSwapModeBox;
    // v955: 「Aicy 任务机器人」开关行（门控第二位；
    // agentSwap 关时按主从口径置灰，见
    // refreshRobotToolLinkage）。
    private View aicyRobotToolRow;
    private final java.util.Map<String, TextView>
            agentSwapModeChips =
            new java.util.HashMap<>();
    // v956: 「任务机器人换供血」开关行 + 模式 chips
    // 盒（免费/自带 Key，版式与供血模式同款；agentSwap
    // 关时按主从口径置灰，见
    // refreshRobotBrainLinkage）。
    private View robotBrainSwapRow;
    private View robotBrainModeBox;
    // v975: 换供血作用域未检测提示行（开关开但
    // taskagent 侧无活信号时才显示，只提示不拦
    // 截，显隐由 updateBrainScopeHint 决定）。
    private TextView robotBrainScopeHint;
    private final java.util.Map<String, TextView>
            robotBrainModeChips =
            new java.util.HashMap<>();
    // v908: AI 通道组头右侧的当前通道摘要（随通道切换
    // 刷新，与卡头通道标 aiHeadChannel 同值）。
    private TextView aiChannelSummary;
    // v1031: 打标自学词表状态行（Ai 卡「摘要与打
    // 标」组）——计数标签，展开组/清完词表时刷新。
    private TextView learnedTagsCount;
    // v1034: 标签类型开关入口行（Ai 卡「摘要与打
    // 标」组，词表行下方）——行视图供搜索定位，状
    // 态文案（全部开启/已关 N 类）展开组时刷新。
    private View tagSwitchRow;
    private TextView tagSwitchState;
    // v1035: 标签位置分段（Ai 卡「摘要与打标」组，
    // 标签类型开关行下方）——chips（正文前 body /
    // 右端 tail）与整盒引用（搜索定位用）。
    private final java.util.Map<String, TextView> tagPosChips =
            new java.util.HashMap<>();
    private View tagPosBox;
    // 标签位置两档 chips（应用名后 after 默认 /
    // 底部一排 bottom）。
    private final java.util.Map<String, TextView>
            tagPosModeChips = new java.util.HashMap<>();
    private View tagPosModeBox;
    // v1039: 标签样式分段（Ai 卡「摘要与打标」组，
    // 标签位置行下方）——chips（浅底 light / 饱和
    // sat / 描边 outline）与整盒引用（搜索定位用）。
    private final java.util.Map<String, TextView> tagStyleChips =
            new java.util.HashMap<>();
    private View tagStyleBox;
    // v612: AI 风险告知书「同意」后回拨开关的一次性
    // 放行标记（防弹窗拦截把自己绕成死循环）。
    private boolean aiRiskAgreed;
    // v1239: AI 总开关关闭确认后回拨开关的一次性放行
    // 标记（同 aiRiskAgreed 口径：关侧确认弹窗里确认
    // 才置位、回拨后立即清空）。
    private boolean aiMasterOffAgreed;
    // v1251: AI 总开关行本体（管家类目页首）——灰行
    // 「去打开」跳转与闪烁定位用。
    private View aiMasterSwitchRow;
    // v1251: 设置页「地址」行直接登记——结果显示区
    // （进页读一次、点完即时刷）、两颗按钮引用、
    // 登记中忙标（防重按）、6351 授权后自动重跑
    // 的待登记地点（"home"/"work"，无待办为 null）。
    private TextView addressResult1251;
    private View addressRow1251;
    private View addressHomeBtn1251;
    private View addressWorkBtn1251;
    private boolean addressBusy1251;
    private String pendingPlace1251;
    // v1251: 气泡显示整盒（buildAiCard 里建、原挂
    // aiSumFoldBlock 首行；组装时挪到管家 › 摘要页
    // 收纳摘要行之后，键/三档/落盘/广播/置灰不动）。
    private View aiSummaryShowBox;
    // v1151: 安全区 10 秒风险告知确认后回拨开关的
    // 一次性放行键名（同 aiRiskAgreed 口径，按键
    // 名放行、回拨后立即清空）。
    private String secRiskPassedKey;
    // v701: 摘要显示三档 chips（id → chip）。
    private final java.util.Map<String, TextView> aiShowChips =
            new java.util.HashMap<>();
    // v877: 到达药丸「气泡显示」三档 chips（id →
    // chip）与整盒引用（搜索定位用）——与 AI 卡那
    // 套同名同款，挂「面板卡片」卡。
    private final java.util.Map<String, TextView> pillShowChips =
            new java.util.HashMap<>();
    private View pillShowBox;
    // v911: 角标样式二选一 chips（数字/红点）与整盒
    // 引用（搜索定位用），挂外观卡「呼吸灯」组。
    private final java.util.Map<String, TextView> badgeStyleChips =
            new java.util.HashMap<>();
    private View badgeStyleBox;
    // v877: 「通知叠加」开关行引用（搜索定位用）。
    private View pillStackRow;
    // v1026: 连发合并行（「常用」卡平铺开关组）。
    private View burstMergeRow;
    // v983: 「常用」卡的锁屏显示通知行（搜索定位用）。
    private View lockShowNotifRow;
    // v900: 「通知卡大卡模式」开关行引用（搜索定位用）。
    private View notifBigCardRow;
    // v725: v724 的「模型档位」节已整套删除（wei 拍
    // 板：借道三档同落点，档位是摆设）。摘要/打标快
    // 速开关两行与档位无关，原样保留（v721 口径）。
    private final java.util.Map<String, TextView> lightPosChips =
            new java.util.HashMap<>();
    // v595: 呼吸灯颜色色点（id → chip），同 lightPosChips。
    // v819: 颜色行尾的「自定义」色点（底色跟当前生效色）。
    private TextView lightCustomChip;
    // v969: 「流转」色点（六色渐变底纹，选中写键值
    // "flow"）与呼吸周期滑杆行（搜索定位用）。
    private TextView lightFlowChip;
    // v970: 「变色」色点（整灯一色随呼吸轮换，选中写
    // 键值 "shift"），与流转点并列。
    private TextView lightShiftChip;
    private View lightBreathRow;
    private final java.util.Map<String, TextView> lightColorChips =
            new java.util.HashMap<>();
    // v567: 面板外观五项的当前值 [宽dp,可见行数,圆角dp,
    // 不透明%,比例%]，buildLightCard 从 prefs 载入，滑条
    // 改这里、松手打包落盘（saveLightPanelStyle）。
    // v845: 初值同步新默认（不透明 79、比例 80，wei
    // 导出配置）。
    // v896: 尾加四项卡片不透明% [信息卡,音乐卡,便签,
    // 通知卡]，初值 100（现行观感），共九项同串落盘。
    // v898: 通知卡初值改 0（wei 定：默认行无背景），
    // 实际初值以 lightPanelStyleValues 解析为准。
    // v902: 本数组与落盘串恒存不透明值不变；设置页
    // 五根透明度滑杆只是显示/写回时翻面（100 − 值），
    // 见 buildLightStyleSliderRow 的 flipAlpha 重载。
    private final int[] lightStyleVals =
            {292, 5, 18, 79, 80, 100, 100, 100, 0};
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
    // v873: 呼吸灯与面板卡里「弹出通知跟随呼吸灯」
    // 开关行与「弹出通知位置」滑杆行引用——搜索定
    // 位 + 滑杆随跟随开关置灰联动
    // （refreshPillPosLinkage）。
    private View pillFollowRow;
    private View pillPosRow;
    // v876: 呼吸灯形态 chips（键 slim/tab）与形态行、
    // 细条长度行引用——搜索定位 + 选小签时细条长
    // 度行置灰联动（refreshLightFormLinkage）。
    private final java.util.Map<String, TextView> lightFormChips =
            new java.util.HashMap<>();
    private LinearLayout lightFormRow;
    private View lightSlimLenRow;
    // v883: 「呼吸灯光效」开关行——只在小签形态下
    // 出现（细边恒无光晕，整行不显示、不是置灰），
    // 显隐由 refreshLightGlowRowVisibility 按形态刷。
    private View lightTabGlowRow;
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
    // v1245: 声音 › 念什么播报选择页联动——四类开关盒
    // （「只念重要的」总开关关时置灰），见
    // refreshReadGradeLinkage。
    private LinearLayout readGradeBox;
    // v1252: 念什么页两行目标（搜索条目用）——build-
    // ReadChoicePage 里的 addSearch 在 assemble 后被
    // buildSearchIndex 清掉，故两行目标记字段、在
    // buildSearchIndex 里重新登记。
    private View readMasterRow1252;
    private View readVcodeRow1252;
    // v1252: 总览页搜索（放大镜图标 + 可展开搜索框）。
    private android.widget.ImageView homeSearchIcon1252;
    private LinearLayout homeSearchWrap1252;
    private boolean homeSearchOpen1252;
    // v1252: 皮肤行目标（搜索条目用，组装时自面板块摘出）。
    private View skinRow1252;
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
    // v1151: AI 形象块内的称呼输入（她怎么称呼用
    // 户，只注入摘要提示词；与她的名字分开存）。
    private EditText personaCallIn;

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
        // v1196: App 一打开就把自带 Key 合成接单口
        // 立起来（幂等）——旧版只靠 NS 监听连接注
        // 册，覆盖安装后监听未重连时合成单无人接。
        OwnKeyTtsBridge.register(this);
        // v1143: 心语合并总闸一次性迁移（与
        // MorningReceiver.onReceive 同一入口、标
        // 记防重；App 先开时由这里落账，SystemUI
        // 侧随后读到已迁移值）。
        MorningReceiver.migrateXinyuGate(this);
        // v1249: 重复开关合并一次性迁移（见
        // FeatureFlags.migrateVoiceSwitches1249）——
        // 老键值 AND 后落新键、老键删除；App 先开时
        // 由这里落账，SystemUI 侧随后读到已迁移值。
        FeatureFlags.migrateVoiceSwitches1249(this);
        // v1254: 发声开关合并一次性迁移（见
        // FeatureFlags.migrateVoiceSwitches1254）——
        // 8＋1 行合成心语发声／摘要发声两键；必须
        // 排在 1249 之后（1249 先把旧值并进 voiceCls_
        // summary/chat，1254 再读它们算 AND）。
        FeatureFlags.migrateVoiceSwitches1254(this);
        // v919: App 进程崩溃哨兵最先装（wei 令）——
        // 此前只装在 SystemUI/Aicy 进程，App 本体
        // 崩溃不留堆栈（v918 真机闪退无证）。与
        // XposedEntry 同款：先落 FileLog 再交回原
        // 处理器，不改变崩溃行为。
        AppCrashGuard.install();
        // v922: 主线程看门狗与哨兵并列装——抓白屏
        // 卡死（卡死不抛异常、哨兵抓不到），主线程
        // 超 5 秒无心跳就把其堆栈落 FileLog。
        // v986: 带 Context 供看门狗自救（见 AppWatchdog）。
        AppWatchdog.install(this);
        // v1020: 功耗统计当日文件预建（App 进程先
        // 把 journal/base 空文件建好，其他进程只
        // 追加不新建，避开跨 uid 新建的 EACCES）。
        PowerStats.ensureTodayFiles();
        // v1065: 桌面图标节日同步（App 打开时对一
        // 次账：窗口翻篇/调试切换后图标跟上；常驻
        // 对账在 NotificationService 侧）。
        FestIconSync.apply(this);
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
        // v798 的通知权限单独申请已撤（v916 起并入
        // 冷启动统一申请 maybeRequestStartupPermissions：
        // POST_NOTIFICATIONS / READ_CALENDAR /
        // 定位双权限（精确+粗）缺哪个打包申请哪个，
        // 在风险告知确认之后、入场动画之前发）。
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
        // v1080: 节日皮肤收藏的解锁纪元日落点——第
        // 一次跑到本版那天钉死（恢复之后钉：重装时
        // 备份文件里带回的旧纪元优先）。只在没钉过
        // 时写一次，之后恒读旧值。
        try {
            FestSkin.collectionEpochDay(this);
        } catch (Throwable ignored) {
        }
        // v1125: 黑/白模式取消的一次性存量迁移落
        // 盘（FeatureFlags.load 已做内存态迁移，这
        // 里在 App 进程把映射结果写回 prefs + 镜
        // 像，存量自此以通用皮肤选中款为准）。
        try {
            migrateSkinBaselineIfNeeded();
        } catch (Throwable ignored) {
        }
        // v1153: 安全开关的一次性存量承接物化
        // （同 FeatureFlags.load 的内存态口径落
        // 盘半边）。
        try {
            migrateSecGateIfNeeded();
        } catch (Throwable ignored) {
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
        // v1243: 来源标签 / 实时天气背景两键不在 FEATURES
        // 表里、从未被补默认值——新装时存档缺键，面板侧
        // 缺键按默认开画过（v1242 实证）。只给缺键补 App
        // 侧默认值（与设置页显示一致：两键默认都开），已
        // 存值一律不动；补完同口径广播一次，存档自此有
        // 值、面板「等读到存档再画」不再无限等。只补缺
        // 键，wei 已存的关值不会被翻回开。
        for (String k : new String[]{"aiSrcTag",
                "infoWxBg"}) {
            if (!prefs.contains(k)) {
                boolean def = defaultFor(k);
                prefs.edit().putBoolean(k, def).commit();
                Intent t = new Intent(
                        "com.chenan.flymebobo.FEATURE_TOGGLE");
                t.putExtra("key", k);
                t.putExtra("enabled", def);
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

        // v1205: 首页撤销后入口即设置页，普通纵滚
        // （原主页⇄设置翻页手势随首页一并撤销）。
        ScrollView scroll = new ScrollView(this);
        scrollView = scroll;
        // 主页底色用浅蓝灰。
        scroll.setBackgroundColor(Color.rgb(251, 252, 253));
        // v1204: 不拉伸内容到一屏高——七组全折叠时
        // 内容短于一屏，fillViewport 拉伸曾把标题
        // 顶到屏中央、整页空白（wei 真机截图）。
        scroll.setFillViewport(false);
        // v1201: 状态栏 inset 挂 ScrollView 本体
        // （clipToPadding 默认真）——原 root 内边距
        // 随滚动上移，组标题（如「记忆与提示词」）
        // 滚到顶会与状态栏时间重叠；现内容在状态
        // 栏下沿裁剪，标题栏避让全页生效。
        scroll.setPadding(0, statusBarHeight(), 0, 0);

        // v1205: 入口直接进设置页——settingsRoot
        // 即页面本体（原主页/设置双页 FrameLayout
        // 切换撤销）。
        settingsRoot = new LinearLayout(this);
        settingsRoot.setOrientation(LinearLayout.VERTICAL);
        settingsRoot.setGravity(Gravity.TOP);
        settingsRoot.setBackgroundColor(
                Color.rgb(251, 252, 253));
        // v1201: 状态栏高度改挂 scroll 本体（见上），
        // 页面只留常规内边距。
        settingsRoot.setPadding(dp(16), dp(16), dp(16),
                dp(24));
        scroll.addView(settingsRoot);

        // v916: 顶部状态行整行删除（wei 定）——原三
        // 颗绿丸（LSPosed / 通知权限 / 重启系统界面）
        // 不再占一行：两项状态收进标题行右侧的状态检
        // 测丸（refreshStatusPill），重启改成与它并列
        // 的小丸（标题行里建，见 Header 段）。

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
        // v916: 顶部状态行已删、标题行成第一行，原
        // 18dp 行间距收掉，只留 root 顶部内边距。
        hlp.topMargin = dp(2);
        header.setLayoutParams(hlp);

        // v925: 设置页返回箭头（回主页；右滑同效，箭头
        // 是辅助入口）。字形与 v913 两页同款「‹」。
        TextView backArrow = new TextView(this);
        backArrow.setText("‹");
        backArrow.setTextSize(28);
        backArrow.setTextColor(L_SUB);
        backArrow.setGravity(Gravity.CENTER);
        backArrow.setPadding(0, 0, dp(10), dp(4));
        backArrow.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        // v1205: 首页撤销、设置即入口
                        // 页，返回箭头退出 App 页面。
                        finish();
                    }
                });
        header.addView(backArrow);

        TextView hName = new TextView(this);
        hName.setText("轻气泡");
        hName.setTextSize(27); // v1206 A案页头27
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

        // v916: 标题行右侧两颗丸并列——状态检测丸 +
        // 重启丸（wei 定）。状态丸把原顶部三丸的状态
        // 收进一颗：全好 = 「运行中」（v834 青绿口径：
        // 青字 PILL_TEAL / 浅青底 PILL_TEAL_BG）；有
        // 缺项 = 琥珀警示（原未开启口径）+ 显示最靠前
        // 的缺项；判定与刷新在 refreshStatusPill，
        // onResume 与页内 3 秒轮询都会重算。
        statusPillView = new TextView(this);
        statusPillView.setTextSize(12);
        statusPillView.setGravity(Gravity.CENTER);
        statusPillView.setPadding(dp(10), dp(5), dp(10), dp(5));
        statusPillView.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        onStatusPillClicked();
                    }
                });
        header.addView(statusPillView);
        refreshStatusPill();
        // v1234: 重启入口收拢到总览卡一处，标题行
        // 不再放重启丸。
        settingsRoot.addView(header);

        // v1205: A 案顶部状态总览卡（wei 选定，照
        // 预览不走样）+ 节日皮肤提示行（原首页独
        // 有，随首页撤销迁来）。
        // v1257: 首页回顾信息卡（周结不取消，改在 APP
        // 首页展示）——通道组卡片上面一张信息卡，展
        // 示昨日回顾与每周回顾两条，点开看全文；只
        // 在 APP 首页、不上面板。
        reviewCard1257 = buildReviewCard1257();
        settingsRoot.addView(reviewCard1257);
        // v1320: 主页心语反馈卡——周结卡下面、总览卡上面。
        fbCard1320 = buildFeedbackCard1320();
        settingsRoot.addView(fbCard1320);
        refreshFeedbackCard1320();
        sixOverviewCard = buildOverviewCard();
        settingsRoot.addView(sixOverviewCard);
        if (FestSkin.current() != null) {
            TextView festHint = new TextView(this);
            festHint.setText("节日皮肤展示中 · 想换或"
                    + "退出，打开「皮肤」点选任意一款"
                    + "即可 ›");
            festHint.setTextSize(12.5f);
            festHint.setTextColor(L_SUB);
            festHint.setBackground(rounded(
                    Color.TRANSPARENT, dp(14))); // v1206 A案纸面行
            festHint.setPadding(dp(14), dp(10), dp(14),
                    dp(10));
            LinearLayout.LayoutParams festHintLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams
                                    .MATCH_PARENT,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            festHintLp.topMargin = dp(12);
            festHint.setLayoutParams(festHintLp);
            festHint.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            startActivity(new Intent(
                                    MainActivity.this,
                                    CommonSkinActivity
                                            .class));
                        }
                    });
            settingsRoot.addView(festHint);
            festHintRow = festHint;
        }

        // ---- v527: 设置搜索（常驻头部下方） ----
        searchBox = new EditText(this);
        searchBox.setHint("搜索设置，如：呼吸灯、备份");
        searchBox.setSingleLine(true);
        searchBox.setTextSize(14);
        searchBox.setTextColor(L_INK);
        searchBox.setHintTextColor(L_SUB);
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setColor(Color.rgb(241, 244, 246)); // v1206 A pchip
        // v834: 按预览截图量算——圆角约 13dp 的圆角矩形
        // （非全药丸），描边口径不变。
        searchBg.setCornerRadius(dp(12));
        searchBg.setStroke(dp(1), L_LINE);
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
        iconPaint.setColor(L_SUB);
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
        settingsRoot.addView(searchBox);
        searchResults = new LinearLayout(this);
        searchResults.setOrientation(LinearLayout.VERTICAL);
        searchResults.setVisibility(View.GONE);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = dp(6);
        searchResults.setLayoutParams(srLp);
        settingsRoot.addView(searchResults);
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
        // 片，折叠卡）/ 提醒（v907 起折叠卡，卡头「早
        // 报与消息提醒」）/ AI（AI
        // 管家折叠卡）/ 数据与关于
        // （一张平铺导航卡）。行一律无图标砖：标题 +
        // 一行副文案 + 右侧控件，卡内发丝线分隔。键、
        // 默认值、联动、落盘仍一条没动。
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        list.setLayoutParams(llp);
        settingsRoot.addView(list);
        // v1203: 七组按预览分区——组题卡外可折叠并
        // 记住状态（默认全展开），组内卡片与位置一字
        // 不动。
        // v1206 A案功能重新归纳六组（wei 选 A）：
        // ①总览与常用 ②通知与静默 ③外观与面板（旧
        // 外观+面板卡片合并）④提醒与播报 ⑤AI 管家
        // ⑥数据·安全·关于。组内卡片与行顺序保留以保
        // 依赖/联动/搜索定位，功能一项不丢；已定归置
        // 维持（心语 AI 管家最外层、摘要打标折叠进
        // 管家、通道组形态、时光机/记忆本常用
        // 入口）。折叠键沿用旧组键（panel 组键退役）。
        LinearLayout grpCommon = buildSettingsGroup(list,
                "common", "总览与常用",
                "", true,
                Color.rgb(13, 159, 138));
        sixCommonCard = buildCommonCard();
        grpCommon.addView(sixCommonCard);
        LinearLayout grpQuiet = buildSettingsGroup(list,
                "quiet", "通知与静默",
                "", false,
                Color.rgb(91, 127, 166));
        sixQuietCard = buildQuietRulesEntryCard();
        grpQuiet.addView(sixQuietCard);
        LinearLayout grpLook = buildSettingsGroup(list,
                "look", "外观与面板",
                "", false,
                Color.rgb(199, 116, 20));
        lightCardView = buildLightCard();
        grpLook.addView(lightCardView);
        panelCardView = buildPanelCard();
        grpLook.addView(panelCardView);
        LinearLayout grpRemind = buildSettingsGroup(list,
                "remind", "提醒与播报",
                "", false,
                Color.rgb(192, 80, 110));
        remindCardView = buildRemindCard();
        grpRemind.addView(remindCardView);
        LinearLayout grpAi = buildSettingsGroup(list,
                "ai", "AI 管家",
                "", false,
                Color.rgb(13, 159, 138));
        aiCardView = buildAiCard();
        grpAi.addView(aiCardView);
        LinearLayout grpData = buildSettingsGroup(list,
                "data", "数据·安全·关于",
                "", false,
                Color.rgb(104, 120, 138));
        sixDataCard = buildDataCard();
        grpData.addView(sixDataCard);
        // v1205: 七组旧版多开存量收拾——只留登记序
        // 第一个开着的（默认全展开时留「常用」），
        // 其余收起落盘；此后展开一组自动收其余。
        groupAccordion.normalize();
        // v1205: 卡内同级折叠组手风琴登记（setter
        // 本体在展开时调 opened 收同级，见各
        // set*FoldExpanded）。
        registerFoldSection(lookAccordion, "dot",
                dotFoldOpen, new Runnable() {
                    @Override
                    public void run() {
                        setDotFoldExpanded(false);
                    }
                });
        registerFoldSection(lookAccordion, "pill",
                pillFoldOpen, new Runnable() {
                    @Override
                    public void run() {
                        setPillFoldExpanded(false);
                    }
                });
        registerFoldSection(lookAccordion, "panel",
                panelFoldOpen, new Runnable() {
                    @Override
                    public void run() {
                        setPanelFoldExpanded(false);
                    }
                });
        registerFoldSection(panelAccordion, "info",
                infoFoldOpen, new Runnable() {
                    @Override
                    public void run() {
                        setInfoFoldExpanded(false);
                    }
                });
        registerFoldSection(panelAccordion, "music",
                musicSubOpen, new Runnable() {
                    @Override
                    public void run() {
                        setMusicSubExpanded(false);
                    }
                });
        registerFoldSection(panelAccordion, "notif",
                notifFoldOpen, new Runnable() {
                    @Override
                    public void run() {
                        setNotifFoldExpanded(false);
                    }
                });
        registerFoldSection(panelAccordion, "other",
                otherFoldOpen, new Runnable() {
                    @Override
                    public void run() {
                        setOtherFoldExpanded(false);
                    }
                });
        registerFoldSection(aiAccordion, "persona",
                aiPersonaFoldOpen, new Runnable() {
                    @Override
                    public void run() {
                        setAiPersonaFoldExpanded(false);
                    }
                });
        registerFoldSection(aiAccordion, "butler",
                aiButlerFoldOpen, new Runnable() {
                    @Override
                    public void run() {
                        setAiButlerFoldExpanded(false);
                    }
                });
        registerFoldSection(aiAccordion, "mem",
                aiMemFoldOpen, new Runnable() {
                    @Override
                    public void run() {
                        setAiMemFoldExpanded(false);
                    }
                });
        registerFoldSection(aiAccordion, "manual",
                aiManualFoldOpen, new Runnable() {
                    @Override
                    public void run() {
                        setAiManualFoldExpanded(false);
                    }
                });
        registerFoldSection(aiAccordion, "channel",
                aiChannelFoldOpen, new Runnable() {
                    @Override
                    public void run() {
                        setAiChannelFoldExpanded(false);
                    }
                });
        // v1203: 卡内折叠组恢复记住的状态（默认收起，
        // 与旧版一致；搜索跳转展开也会被记住——展开
        // 即用户看过，口径统一）。v1205: 恢复期间抑
        // 制手风琴联动，恢复完 normalize 只留一个。
        restoringFolds = true;
        setDotFoldExpanded(SettingsUi.foldGet(this,
                "fold_dot", false));
        setPillFoldExpanded(SettingsUi.foldGet(this,
                "fold_pill", false));
        setPanelFoldExpanded(SettingsUi.foldGet(this,
                "fold_panelfold", false));
        setCardAlphaExpanded(SettingsUi.foldGet(this,
                "fold_cardalpha", false));
        setInfoFoldExpanded(SettingsUi.foldGet(this,
                "fold_info", false));
        setMusicSubExpanded(SettingsUi.foldGet(this,
                "fold_music", false));
        setNotifFoldExpanded(SettingsUi.foldGet(this,
                "fold_notif", false));
        setOtherFoldExpanded(SettingsUi.foldGet(this,
                "fold_other", false));
        setVoiceFoldExpanded(SettingsUi.foldGet(this,
                "fold_voice", false));
        setAiButlerFoldExpanded(SettingsUi.foldGet(this,
                "fold_aibutler", false));
        setAiMemFoldExpanded(SettingsUi.foldGet(this,
                "fold_aimem", false));
        setAiManualFoldExpanded(SettingsUi.foldGet(this,
                "fold_aiman", false));
        setAiChannelFoldExpanded(SettingsUi.foldGet(this,
                "fold_aichan", false));
        setAiSuperFoldExpanded(SettingsUi.foldGet(this,
                "fold_aisuper", false));
        restoringFolds = false;
        lookAccordion.normalize();
        panelAccordion.normalize();
        aiAccordion.normalize();

        // v908: 页脚清理（wei 定）——日志路径行、链接行
        // （开源仓库/酷安主页/请我喝咖啡）、GPL 行、两行
        // 口号、页脚「功能引导」链接、绿色「开启通知权限」
        // 大按钮整段删除；日志路径只保留「关于轻气泡」弹窗
        // 里那份（showAboutDialog 原有，未动）。

        // v572: 轻气泡下曾换三栏外壳（收纳 / 时光机 /
        // 设置）。v594: wei 定——App 里去掉收纳与时光机
        // 两页，只要设置页（三栏外壳与镜像页代码已随
        // 经典模式一并删除，面板里的收纳/时光机不受影响）。
        // v1235: 六类整页组装后上屏（滚动页+底部导航）
        assembleSixCategories();
        setContentView(sixShell);

        // v916: 冷启动链（wei 2026-12-02 定版）——先把
        // 主页藏起来（入场动画播前 alpha=0，防弹窗/
        // 权限框背后闪现主页），顺序：① 风险告知首
        // 弹（仅本版新键 aiRiskLaunchAgreed916 未确
        // 认时，确认后落盘、之后不再弹）→ ② 统一权
        // 限申请（缺的打包申请）→ ③ 入场动画进主
        // 页。已确认过则跳过弹窗直走 ②；任一步异常
        // 都兜底直接播动画，别把主页卡在不可见。
        scrollView.setAlpha(0f);
        try {
            // v1285: 首次打开权限页在风险告知之前弹
            // 一次（通知/位置/应用使用统计/媒体会
            // 话/root 读取一次申请完整，含 root；详
            // 见 FirstPermActivity）。弹过的不再弹。
            if (!FirstPermActivity.isShown(this)) {
                launchFirstPerm();
            } else {
                startColdStartChain();
            }
        } catch (Throwable t) {
            playEnterAnimation();
        }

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
        // v924: 首次功能引导整套摘除（wei 定）——首启不再
        // 自动弹出，showGuide 本体与专属视图/文案一并删除。
        // v430: auto update check on open — prompt only, never a
        // silent install (user 2026-11-23 "不要静默安装" /
        // "提示一下有更新就行").
        checkForUpdate(false);
    }

    /** 显示版本号（wei 2026-12-12 定）：versionName
     * 本体即四段形态 2.6.3.1228（大版本.小号，
     * 小号=versionCode），系统应用信息页与 App 内
     * 页头/检查更新行/关于三处同显此形态，不再
     * 拼接。更新检查比对 versionCode 不受影响。 */
    private String appVersionName() {
        try {
            return getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
            return "2.6.3";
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

    // v916: 原 statusPill 辅助（顶部状态行两颗绿丸的
    // 构建）随状态行整行删除，无其他调用，一并摘除。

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

    /** v916: 状态检测丸重算（wei 定：原顶部三丸的
     * 状态收进标题行这一颗）。检测口径：① 通知使
     * 用权 = isNotifEnabled（读系统
     * enabled_notification_listeners 名单）；② LSPosed
     * 激活 = isModuleActive（现行同款口径——App 进
     * 程无法直接自检 LSPosed，该函数现以通知监听
     * 启用代判，故监听关时两项同缺）；③ 运行状态
     * = 前两项齐备即「运行中」（与原页眉丸口径同）。
     * 显示优先级：缺通知权限最靠前（它是唯一能在
     * App 内直接补的缺项，点丸直达系统设置页，补
     * 回 v908 删掉的入口）；监听已开但激活代判为
     * 假时显示「未激活」（现行代判下与缺权限同源、
     * 不会单独出现，分支留给日后真激活信号接进
     * isModuleActive 时自动生效）；全好显示「运
     * 行中」。警示样式沿用原未开启琥珀（字
     * rgb(202,138,4) / 底 rgb(254,249,195)），全
     * 好沿用 v834 青绿（PILL_TEAL / PILL_TEAL_BG）。 */
    private void refreshStatusPill() {
        if (statusPillView == null) {
            return;
        }
        String text;
        int color;
        int bg;
        if (!isNotifEnabled()) {
            statusPillState = 1;
            text = "缺通知权限";
            color = Color.rgb(202, 138, 4);
            bg = Color.rgb(254, 249, 195);
        } else if (!isModuleActive()) {
            statusPillState = 2;
            text = "未激活";
            color = Color.rgb(202, 138, 4);
            bg = Color.rgb(254, 249, 195);
        } else {
            statusPillState = 0;
            text = "运行中";
            color = PILL_TEAL;
            bg = PILL_TEAL_BG;
        }
        statusPillView.setText(text);
        statusPillView.setTextColor(color);
        statusPillView.setBackground(rounded(bg, dp(999)));
        // v1205: 总览卡状态行与标题行状态丸同源同
        // 判定（异常态文案/圆点色自定：琥珀点）。
        if (overviewStatus != null) {
            overviewStatus.setText(statusPillState == 0
                    ? "运行中 · 一切正常"
                    : statusPillState == 1
                            ? "未运行 · 缺通知权限"
                            : "未运行 · 模块未激活");
        }
        if (overviewDot != null) {
            android.graphics.drawable.GradientDrawable g =
                    new android.graphics.drawable
                            .GradientDrawable();
            g.setShape(android.graphics.drawable
                    .GradientDrawable.OVAL);
            g.setColor(statusPillState == 0
                    ? PILL_TEAL
                    : Color.rgb(245, 158, 11)); // v1206 A状态点
            overviewDot.setBackground(g);
        }
    }

    // ================= v1205 A 案状态总览卡 =================
    // 预览 she-zhi-shou-ye-zai-she-ji-yu-lan A 案照
    // 落地：青绿渐变卡（150deg #0EAE97→#0B8573、
    // 圆角 24、padding 18）→ 状态行（发光点 + 运行
    // 中 · 一切正常 + 右版本号）→ 三格计数（今日收
    // 纳/今日摘要/今日心语，半透明白格）→ AI 通道
    // 体检（wei 定留着放进总览卡：四状态点 + 结论，
    // 点进体检详情）→ 三行快捷开关（免打扰/播报/
    // 心语，卡内反相配色，与组内同开关双向同步）。
    // 计数全真实账本、自然日清零：收纳 = journal
    // 当日流水行数（原首页同口径）、摘要 = NS 生成
    // 成功落账 summaryFireCount（v1205 起记，之前
    // 的不补）、心语 = xinyuFireCount。

    /** v1234: 总览通道状态行刷新（只读展示）。免费
     *  借道：探活灯 + 最近成功/失败账；付费卡逐张：
     *  Key 配置 + 最近付费测试延迟/成败（账本为摘要
     *  行投影的最近一次测试，逐卡无独立账本时如实
     *  显配置状态，不编造延迟）。 */
    private void refreshOverviewChannelStatus() {
        if (overviewChannelRows == null) {
            return;
        }
        overviewChannelRows.removeAllViews();
        try {
            BorrowHealth h = BorrowHealth.read(this);
            String freeVal;
            int freeState;
            if (aiLampSysState == 1) {
                freeVal = "已连接";
                freeState = 1;
            } else if (aiLampSysState == 2) {
                freeVal = "未连接";
                freeState = 3;
            } else if (h.lastOkAt > 0
                    && h.lastOkAt >= h.lastFailAt) {
                freeVal = "最近成功 "
                        + fmtHealthClock(h.lastOkAt);
                freeState = 1;
            } else if (h.lastFailAt > 0) {
                freeVal = "最近失败 "
                        + fmtHealthClock(h.lastFailAt);
                freeState = 3;
            } else {
                // v1239: 总开关关着不探活，无历史时不写
                // 「检测中」（永远等不到探活），如实写关着。
                freeVal = isOn("aiEnabled")
                        ? "检测中" : "AI 总开关关着";
                freeState = 0;
            }
            overviewChannelRows.addView(
                    overviewChannelRow(
                            "系统 AI · 免费", freeVal,
                            freeState));
            android.content.SharedPreferences aiP =
                    getSharedPreferences("flymebobo_ai",
                            MODE_PRIVATE);
            long keyTestAt = aiP.getLong("keyTestAt", 0);
            boolean keyTestOk = aiP.getBoolean(
                    "keyTestOk", false);
            long keyTestMs = aiP.getLong("keyTestMs", 0);
            String keyTestErr = aiP.getString(
                    "keyTestErr", "");
            for (MultiApi.Card c : MultiApi.cards(this)) {
                String val;
                int state;
                if (c.key().isEmpty()
                        || c.effectiveBase().isEmpty()) {
                    val = "未配置";
                    state = 0;
                } else if (keyTestAt > 0
                        && !"empty-config".equals(
                                keyTestErr)) {
                    val = keyTestOk
                            ? "已连通 · " + keyTestMs
                                    + "ms · "
                                    + fmtHealthClock(
                                            keyTestAt)
                            : "未连通 · "
                                    + fmtHealthClock(
                                            keyTestAt);
                    state = keyTestOk ? 1 : 3;
                } else {
                    val = "已配置 · 未测试";
                    state = 0;
                }
                overviewChannelRows.addView(
                        overviewChannelRow(
                                c.name + " · 付费", val,
                                state));
            }
            overviewChannelRows.addView(
                    overviewChannelRow("各功能选路",
                            null,
                            0));
        } catch (Throwable ignored) {
        }
    }

    private View overviewChannelRow(String name,
            String val, int state) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(7), dp(2), dp(7));
        View dot = new View(this);
        LinearLayout.LayoutParams dotLp =
                new LinearLayout.LayoutParams(dp(8),
                        dp(8));
        dotLp.rightMargin = dp(8);
        dot.setLayoutParams(dotLp);
        setHealthDot(dot, state);
        row.addView(dot);
        TextView nm = new TextView(this);
        nm.setText(name);
        nm.setTextSize(13.5f);
        nm.setTextColor(L_INK);
        nm.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT,
                1f));
        row.addView(nm);
        TextView v = new TextView(this);
        v.setText(val);
        v.setTextSize(12.5f);
        v.setTextColor(state == 1 ? HV_OK
                : state == 3 ? HV_BAD : L_SUB);
        row.addView(v);
        // 只展示：不设点击、不跳管理页。
        return row;
    }

    /** v1257: 首页回顾信息卡（wei 2026-12-15 定，照
     * 预览「心语页与首页周结卡片预览」）——周结不
     * 取消，改在 APP 首页展示：通道组卡片上面一张
     * 信息卡，展示昨日回顾与每周回顾两条，点开看
     * 全文（点开展开全文、再点收起）；只在 APP 首
     * 页展示、不上面板（面板四种常驻卡不变）；提
     * 示词页里两条提示词留着。
     * 每周回顾读 PublicLedgerFile 的 weekly_speak.
     * txt（周一昨日线生成，speakText 带「上周小
     * 结：」前缀，展示时去掉；无内容显示空态）。
     * 昨日回顾：生成已在 v1246 取消（digest 整条
     * 摘掉，只留周结），无数据源——行照常展示、
     * 空态写明「暂无昨日回顾」，点开展开一句说明，
     * 不编造内容；恢复每日生成须 wei 定新触发点
     * ＋恢复 digest AI 线，不在本版范围（见交付
     * 说明）。 */
    private LinearLayout buildReviewCard1257() {
        LinearLayout card = sixCard();
        LinearLayout.LayoutParams clp =
                (LinearLayout.LayoutParams) card.getLayoutParams();
        clp.bottomMargin = 0;
        card.setLayoutParams(clp);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(sixText("回顾", 17, L_INK, true));
        TextView s = sixText("只在首页看，不上面板", 12.5f,
                L_SUB, false);
        LinearLayout.LayoutParams slp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(8);
        s.setLayoutParams(slp);
        head.addView(s);
        card.addView(head);
        LinearLayout daily = buildReviewRow1257("昨日回顾",
                "昨天", true);
        card.addView(daily);
        reviewDailyBody1257.setText("暂无昨日回顾");
        card.addView(hairline());
        LinearLayout weekly = buildReviewRow1257("每周回顾",
                "这一周", false);
        card.addView(weekly);
        reviewCard1257 = card;
        refreshReviewCard1257();
        return card;
    }

    /** v1257: 回顾卡里的一条（标题 ＋ 徽标 ＋ 看全文
     * › ＋ 正文两行收起）。点整行展开/收起；昨日
     * 行展开时多现一句空态说明，每周行展开看全文。 */
    private LinearLayout buildReviewRow1257(String title,
            String badge, final boolean isDaily) {
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(sixText(title, 16, L_INK, true));
        TextView b = new TextView(this);
        b.setText(badge);
        b.setTextSize(12);
        b.setTextColor(PILL_TEAL);
        b.setTypeface(android.graphics.Typeface.DEFAULT,
                android.graphics.Typeface.BOLD);
        GradientDrawable bb = new GradientDrawable();
        bb.setColor(Color.rgb(226, 244, 240));
        bb.setCornerRadius(dp(999));
        b.setBackground(bb);
        b.setPadding(dp(9), dp(2), dp(9), dp(2));
        LinearLayout.LayoutParams blp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = dp(8);
        b.setLayoutParams(blp);
        head.addView(b);
        TextView more = new TextView(this);
        more.setText("看全文 ›");
        more.setTextSize(13);
        more.setTextColor(PILL_TEAL);
        more.setTypeface(android.graphics.Typeface.DEFAULT,
                android.graphics.Typeface.BOLD);
        more.setGravity(Gravity.END);
        more.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(more);
        row.addView(head);
        TextView body = new TextView(this);
        body.setTextSize(14);
        body.setTextColor(Color.rgb(67, 83, 106));
        body.setLineSpacing(0, 1.6f);
        body.setPadding(0, dp(6), 0, 0);
        body.setMaxLines(2);
        body.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        row.addView(body);
        final TextView note;
        if (isDaily) {
            note = new TextView(this);
            note.setText(
                    "每天 07:30 由维护线生成，只在首页看，不上面板、不播报。");
            note.setTextSize(12.5f);
            note.setTextColor(L_SUB);
            note.setLineSpacing(0, 1.5f);
            note.setPadding(0, dp(8), 0, 0);
            note.setVisibility(View.GONE);
            row.addView(note);
            reviewDailyBody1257 = body;
            reviewDailyMore1257 = more;
            reviewDailyNote1257 = note;
        } else {
            note = null;
            reviewWeeklyBody1257 = body;
            reviewWeeklyMore1257 = more;
        }
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleReviewRow1257(isDaily);
            }
        });
        return row;
    }

    private void toggleReviewRow1257(boolean isDaily) {
        if (isDaily) {
            if (reviewDailyBody1257 == null) {
                return;
            }
            reviewDailyOpen1257[0] = !reviewDailyOpen1257[0];
            boolean open = reviewDailyOpen1257[0];
            reviewDailyBody1257.setMaxLines(open
                    ? Integer.MAX_VALUE : 2);
            reviewDailyMore1257.setText(open
                    ? "收起 ›" : "看全文 ›");
            if (reviewDailyNote1257 != null) {
                reviewDailyNote1257.setVisibility(open
                        ? View.VISIBLE : View.GONE);
            }
        } else {
            if (reviewWeeklyBody1257 == null) {
                return;
            }
            String text = readWeeklyText1257();
            if (text == null || text.isEmpty()) {
                return;
            }
            reviewWeeklyOpen1257[0] = !reviewWeeklyOpen1257[0];
            boolean open = reviewWeeklyOpen1257[0];
            reviewWeeklyBody1257.setMaxLines(open
                    ? Integer.MAX_VALUE : 2);
            reviewWeeklyMore1257.setText(open
                    ? "收起 ›" : "看全文 ›");
        }
    }

    /** v1262: 读昨日回顾真数据（yesterday_speak.txt；
     * 无内容返回 ""）。speakText 存 AI 写的人话原文，
     * 无前缀（行标题已是「昨日回顾」）。 */
    private String readDailyText1257() {
        try {
            String text = PublicLedgerFile.get(
                    "yesterday_speak.txt", "speakText", "");
            if (text == null) {
                return "";
            }
            return text.trim();
        } catch (Throwable t) {
            return "";
        }
    }

    /** v1257: 读每周回顾真数据（weekly_speak.txt；
     * 无内容返回 ""）。speakText 带「上周小结：」
     * 前缀（BubbleWindow.onDigestReport 落盘时加
     * 的），展示时去掉、行标题已是「每周回顾」。 */
    private String readWeeklyText1257() {
        try {
            String text = PublicLedgerFile.get(
                    "weekly_speak.txt", "speakText", "");
            if (text == null) {
                return "";
            }
            if (text.startsWith("上周小结：")) {
                text = text.substring(5);
            }
            return text.trim();
        } catch (Throwable t) {
            return "";
        }
    }

    /** v1257: 回首页时重读每周回顾（周一生成后回
     * 首页即见新文本；展开态保留）。v1262: 昨日行
     * 也有数据源了（07:30 维护线生成后回首页即见
     * 新文本），同法重读。 */
    private void refreshReviewCard1257() {
        if (reviewDailyBody1257 != null
                && reviewDailyMore1257 != null) {
            String dText = readDailyText1257();
            if (dText == null || dText.isEmpty()) {
                reviewDailyBody1257.setText("暂无昨日回顾");
                reviewDailyMore1257.setText("");
                reviewDailyOpen1257[0] = false;
                reviewDailyBody1257.setMaxLines(2);
            } else {
                reviewDailyBody1257.setText(dText);
                reviewDailyMore1257.setText(
                        reviewDailyOpen1257[0]
                                ? "收起 ›" : "看全文 ›");
                reviewDailyBody1257.setMaxLines(
                        reviewDailyOpen1257[0]
                                ? Integer.MAX_VALUE : 2);
            }
        }
        if (reviewWeeklyBody1257 == null
                || reviewWeeklyMore1257 == null) {
            return;
        }
        String text = readWeeklyText1257();
        if (text == null || text.isEmpty()) {
            reviewWeeklyBody1257.setText("暂无每周回顾（每周一生成）");
            reviewWeeklyMore1257.setText("");
            reviewWeeklyOpen1257[0] = false;
            reviewWeeklyBody1257.setMaxLines(2);
            return;
        }
        reviewWeeklyBody1257.setText(text);
        reviewWeeklyMore1257.setText(reviewWeeklyOpen1257[0]
                ? "收起 ›" : "看全文 ›");
        reviewWeeklyBody1257.setMaxLines(reviewWeeklyOpen1257[0]
                ? Integer.MAX_VALUE : 2);
    }

    /** v1320: 主页心语反馈卡（wei 2026-12-19 00:13 定，照预览
     * xin-yu-fan-kui-qia-yu-lan）——周结卡下面、总览卡上面一
     * 张卡：最新一条没评过的心语原文 + 「这条心语怎么样？」
     * + 有用 / 没用 / 别再提这类三个按钮。点一个按钮记一次
     * 反馈（与反馈学习页同效），换下一条；没的可评卡收起
     * 来；同一题材评满 3 次停问；点「别再提这类」那类不
     * 再出卡。面板版不要（wei 00:12「算了」撤掉）。 */
    private LinearLayout buildFeedbackCard1320() {
        LinearLayout card = sixCard();
        LinearLayout.LayoutParams clp =
                (LinearLayout.LayoutParams) card.getLayoutParams();
        clp.topMargin = dp(12);
        clp.bottomMargin = 0;
        card.setLayoutParams(clp);
        // 头行：左「心语」+ 右「还有 N 条没评」。
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(sixText("心语", 13, PILL_TEAL, true));
        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(spacer);
        fbRemain1320 = new TextView(this);
        fbRemain1320.setTextSize(12);
        fbRemain1320.setTextColor(FB_TEAL_D_1320);
        fbRemain1320.setTypeface(
                android.graphics.Typeface.DEFAULT,
                android.graphics.Typeface.BOLD);
        GradientDrawable rb = new GradientDrawable();
        rb.setColor(PILL_TEAL_BG);
        rb.setCornerRadius(dp(999));
        fbRemain1320.setBackground(rb);
        fbRemain1320.setPadding(dp(10), dp(3), dp(10), dp(3));
        head.addView(fbRemain1320);
        card.addView(head);
        // 原文。
        fbText1320 = new TextView(this);
        fbText1320.setTextSize(17);
        fbText1320.setTextColor(L_INK);
        fbText1320.setTypeface(
                android.graphics.Typeface.DEFAULT,
                android.graphics.Typeface.BOLD);
        fbText1320.setLineSpacing(0, 1.65f);
        LinearLayout.LayoutParams tlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(9);
        fbText1320.setLayoutParams(tlp);
        card.addView(fbText1320);
        // 时间 · 题材 · 话题。
        fbMeta1320 = new TextView(this);
        fbMeta1320.setTextSize(12.5f);
        fbMeta1320.setTextColor(L_SUB);
        LinearLayout.LayoutParams mlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(7);
        fbMeta1320.setLayoutParams(mlp);
        card.addView(fbMeta1320);
        // 分隔线 + 提问。
        View line = hairline();
        LinearLayout.LayoutParams llp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1);
        llp.topMargin = dp(13);
        line.setLayoutParams(llp);
        card.addView(line);
        TextView ask = new TextView(this);
        ask.setText("这条心语怎么样？");
        ask.setTextSize(14.5f);
        ask.setTextColor(L_SUB);
        LinearLayout.LayoutParams alp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(12);
        ask.setLayoutParams(alp);
        card.addView(ask);
        // 三个按钮：有用（青绿描边 pill）/ 没用 /
        // 别再提这类（灰字），照反馈学习页的样子。
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        row.setLayoutParams(rlp);
        TextView bGood = fbBtn1320("有用", "good",
                1.05f, true);
        TextView bBad = fbBtn1320("没用", "bad",
                0.85f, false);
        TextView bNever = fbBtn1320("别再提这类", "silence",
                1.3f, false);
        ((LinearLayout.LayoutParams) bBad.getLayoutParams())
                .leftMargin = dp(6);
        ((LinearLayout.LayoutParams) bNever.getLayoutParams())
                .leftMargin = dp(6);
        row.addView(bGood);
        row.addView(bBad);
        row.addView(bNever);
        card.addView(row);
        // 进度：已评 N / 3 次。
        fbProg1320 = new TextView(this);
        fbProg1320.setTextSize(12.5f);
        fbProg1320.setTextColor(L_SUB);
        LinearLayout.LayoutParams plp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.topMargin = dp(9);
        fbProg1320.setLayoutParams(plp);
        card.addView(fbProg1320);
        return card;
    }

    /** v1320: 反馈卡上的一个按钮——有用是青绿描边 pill，
     * 另外两个是灰字；点按记反馈（onFbRate1320）。 */
    private TextView fbBtn1320(final String label,
            final String kind, float weight,
            boolean primary) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextSize(15.5f);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(8), dp(9), dp(8), dp(9));
        GradientDrawable bg = new GradientDrawable();
        if (primary) {
            bg.setColor(PILL_TEAL_BG);
            bg.setCornerRadius(dp(999));
            bg.setStroke(Math.max(1, dp(1)), PILL_TEAL);
            b.setTextColor(FB_TEAL_D_1320);
            b.setTypeface(android.graphics.Typeface.DEFAULT,
                    android.graphics.Typeface.BOLD);
        } else {
            bg.setColor(Color.TRANSPARENT);
            bg.setCornerRadius(dp(999));
            b.setTextColor(L_SUB);
        }
        b.setBackground(bg);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        weight);
        b.setLayoutParams(lp);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onFbRate1320(kind);
            }
        });
        return b;
    }

    /** v1320: 刷新反馈卡——挑最新一条还没评过的心语
     * （feedback 为空），跳过已静默的题材和已评满 3 次
     * 的题材；没有可问的就把卡收起来（GONE，不占位）。 */
    private void refreshFeedbackCard1320() {
        if (fbCard1320 == null) {
            return;
        }
        try {
            org.json.JSONArray h = XinyuEnh.history(this);
            org.json.JSONObject pick = pickFeedback1320(h);
            if (pick == null) {
                fbCard1320.setVisibility(View.GONE);
                fbTs1320 = 0;
                fbTopic1320 = null;
                FileLog.i("XinyuFbCard1320 hide: no askable");
                return;
            }
            fbTs1320 = pick.optLong("ts");
            fbTopic1320 = pick.optString("topic");
            fbText1320.setText(pick.optString("text"));
            fbMeta1320.setText(fmtTime1320(fbTs1320)
                    + " · 题材 · " + fbTopic1320);
            int remain = remainingAskable1320(h);
            fbRemain1320.setText("还有 " + remain + " 条没评");
            int done = ratedCount1320(fbTopic1320);
            String prog = "「" + fbTopic1320 + "」已评 "
                    + done + " / " + FB_STOP_AFTER_1320
                    + " 次，评满就不再问这类";
            android.text.SpannableString ss =
                    new android.text.SpannableString(prog);
            int s0 = prog.indexOf("已评 ")
                    + "已评 ".length();
            int s1 = s0 + String.valueOf(done).length()
                    + 3 + String.valueOf(
                            FB_STOP_AFTER_1320).length();
            ss.setSpan(new android.text.style
                    .ForegroundColorSpan(FB_TEAL_D_1320),
                    s0, s1,
                    android.text.Spanned
                            .SPAN_EXCLUSIVE_EXCLUSIVE);
            ss.setSpan(new android.text.style.StyleSpan(
                    android.graphics.Typeface.BOLD),
                    s0, s1,
                    android.text.Spanned
                            .SPAN_EXCLUSIVE_EXCLUSIVE);
            fbProg1320.setText(ss);
            fbCard1320.setVisibility(View.VISIBLE);
            FileLog.i("XinyuFbCard1320 show topic="
                    + fbTopic1320 + " ts=" + fbTs1320
                    + " remain=" + remain
                    + " rated=" + done);
        } catch (Throwable t) {
            fbCard1320.setVisibility(View.GONE);
            FileLog.i("XinyuFbCard1320 refresh err: " + t);
        }
    }

    /** v1320: 从新到旧挑第一条可问的心语——没评过、
     * 题材没静默、该题材还没评满 3 次。 */
    private org.json.JSONObject pickFeedback1320(
            org.json.JSONArray h) {
        if (h == null) {
            return null;
        }
        for (int i = h.length() - 1; i >= 0; i--) {
            org.json.JSONObject o = h.optJSONObject(i);
            if (o == null) {
                continue;
            }
            if (!o.optString("feedback").isEmpty()) {
                continue;
            }
            String topic = o.optString("topic");
            if (topic.isEmpty()) {
                continue;
            }
            if (XinyuEnh.isTopicSilent(this, topic)) {
                continue;
            }
            if (ratedCount1320(topic) >= FB_STOP_AFTER_1320) {
                continue;
            }
            return o;
        }
        return null;
    }

    /** v1320: 该题材已评次数（有用 + 没用；反馈学习页
     * 里评的也算——学够了就不再问，不分从哪张卡评的）。 */
    private int ratedCount1320(String topic) {
        if (topic == null || topic.isEmpty()) {
            return 0;
        }
        org.json.JSONObject o =
                XinyuEnh.fbStats(this).optJSONObject(topic);
        if (o == null) {
            return 0;
        }
        return o.optInt("good", 0) + o.optInt("bad", 0);
    }

    /** v1320: 还能问几条——按题材封顶（每题材最多再问
     * 3 - 已评次），与预览口径一致。 */
    private int remainingAskable1320(org.json.JSONArray h) {
        if (h == null) {
            return 0;
        }
        java.util.Map<String, Integer> per =
                new java.util.HashMap<String, Integer>();
        for (int i = 0; i < h.length(); i++) {
            org.json.JSONObject o = h.optJSONObject(i);
            if (o == null) {
                continue;
            }
            if (!o.optString("feedback").isEmpty()) {
                continue;
            }
            String topic = o.optString("topic");
            if (topic.isEmpty()) {
                continue;
            }
            if (XinyuEnh.isTopicSilent(this, topic)) {
                continue;
            }
            if (ratedCount1320(topic) >= FB_STOP_AFTER_1320) {
                continue;
            }
            Integer c = per.get(topic);
            per.put(topic, c == null ? 1 : c + 1);
        }
        int total = 0;
        for (java.util.Map.Entry<String, Integer> e
                : per.entrySet()) {
            total += Math.min(e.getValue(),
                    FB_STOP_AFTER_1320
                            - ratedCount1320(e.getKey()));
        }
        return total;
    }

    /** v1320: 卡上点一个按钮——与反馈学习页同效
     * （有用/没用记 fbStats、别再提这类进静默名单，
     * 历史条目标反馈），然后换下一条。 */
    private void onFbRate1320(String kind) {
        if (fbTs1320 <= 0 || fbTopic1320 == null
                || fbTopic1320.isEmpty()) {
            return;
        }
        try {
            if ("silence".equals(kind)) {
                XinyuEnh.silenceTopic(this, fbTopic1320);
                Toast.makeText(this, "记下了，这类不再问",
                        Toast.LENGTH_SHORT).show();
            } else {
                XinyuEnh.noteFeedback(this, fbTopic1320,
                        "good".equals(kind));
                Toast.makeText(this,
                        "已记下："
                                + ("good".equals(kind)
                                        ? "有用" : "没用"),
                        Toast.LENGTH_SHORT).show();
            }
            XinyuEnh.markHistoryFeedback(this, fbTs1320,
                    kind);
            FileLog.i("XinyuFbCard1320 rated topic="
                    + fbTopic1320 + " kind=" + kind
                    + " ts=" + fbTs1320);
        } catch (Throwable ignored) {
        }
        refreshFeedbackCard1320();
    }

    /** v1320: 心语时间格式（照 XinyuEnhActivity.fmtTime
     * 口径：今天/昨天 HH:mm，其余 M月d日 HH:mm）。 */
    private String fmtTime1320(long ts) {
        if (ts <= 0) {
            return "";
        }
        long now = System.currentTimeMillis();
        java.text.SimpleDateFormat hm =
                new java.text.SimpleDateFormat("HH:mm",
                        java.util.Locale.CHINA);
        String day = new java.text.SimpleDateFormat(
                "yyyy-MM-dd", java.util.Locale.US)
                .format(new java.util.Date(ts));
        String today = new java.text.SimpleDateFormat(
                "yyyy-MM-dd", java.util.Locale.US)
                .format(new java.util.Date(now));
        String yday = new java.text.SimpleDateFormat(
                "yyyy-MM-dd", java.util.Locale.US)
                .format(new java.util.Date(now - 86400000L));
        if (day.equals(today)) {
            return "今天 " + hm.format(new java.util.Date(ts));
        }
        if (day.equals(yday)) {
            return "昨天 " + hm.format(new java.util.Date(ts));
        }
        return new java.text.SimpleDateFormat("M月d日 HH:mm",
                java.util.Locale.CHINA)
                .format(new java.util.Date(ts));
    }

    private LinearLayout buildOverviewCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        // v1206 A案总览排版条：无卡面无圆角无阴影，
        // 仅底发丝线（条末加），颜色只在状态点/开关/数字。
        card.setBackgroundColor(Color.TRANSPARENT);
        card.setPadding(dp(2), dp(16), dp(2), dp(14));
        LinearLayout.LayoutParams cardLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams
                                .WRAP_CONTENT);
        cardLp.topMargin = dp(14);
        card.setLayoutParams(cardLp);

        // 状态行
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        overviewDot = new View(this);
        LinearLayout.LayoutParams dotLp =
                new LinearLayout.LayoutParams(dp(9),
                        dp(9));
        dotLp.rightMargin = dp(8);
        overviewDot.setLayoutParams(dotLp);
        top.addView(overviewDot);
        overviewStatus = new TextView(this);
        overviewStatus.setText("运行中 · 一切正常");
        overviewStatus.setTextSize(14);
        overviewStatus.setTextColor(L_INK);
        overviewStatus.setTypeface(
                overviewStatus.getTypeface(),
                android.graphics.Typeface.BOLD);
        overviewStatus.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams
                                .WRAP_CONTENT, 1f));
        top.addView(overviewStatus);
        TextView ver = new TextView(this);
        ver.setText(appVersionName());
        ver.setTextSize(12);
        ver.setTextColor(L_SUB);
        top.addView(ver);
        // v1238: 重启就一个图标——总览右上角单个
        // 图标，无文字无胶囊；无障碍描述 + 长按提示，
        // 点一次弹确认弹窗（取消/确认），点确认才
        // 执行重启；变红两段确认已撤。
        TextView restartIcon = new TextView(this);
        restartIcon.setText("\u21bb");
        restartIcon.setTextSize(20);
        restartIcon.setTextColor(L_SUB);
        restartIcon.setGravity(Gravity.CENTER);
        restartIcon.setPadding(dp(12), dp(2), dp(2),
                dp(2));
        restartIcon.setContentDescription("重启系统界面");
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            restartIcon.setTooltipText("重启系统界面");
        }
        restartIcon.setOnLongClickListener(
                new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        Toast.makeText(MainActivity.this,
                                "重启系统界面",
                                Toast.LENGTH_SHORT).show();
                        return true;
                    }
                });
        restartIcon.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        // v1238: 点一次弹确认弹窗（标题「重启
                        // 系统界面」，取消/确认两钮），点确认
                        // 才执行重启；变红两段确认已撤。
                        restartSystemUI();
                    }
                });
        top.addView(restartIcon);
        searchTargets.put("restart", restartIcon);
        card.addView(top);

        // 三格计数
        LinearLayout counts = new LinearLayout(this);
        counts.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams countsLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams
                                .WRAP_CONTENT);
        countsLp.topMargin = dp(16);
        counts.setLayoutParams(countsLp);
        overviewCollected = new TextView(this);
        overviewSummary = new TextView(this);
        overviewBroadcast = new TextView(this);
        overviewXinyu = new TextView(this);
        counts.addView(buildOverviewCount(
                overviewCollected, "今日收纳", false));
        counts.addView(buildOverviewCount(
                overviewSummary, "今日摘要", true));
        counts.addView(buildOverviewCount(
                overviewBroadcast, "今日播报", true));
        counts.addView(buildOverviewCount(
                overviewXinyu, "今日心语", true));
        overviewCollected.setTextColor(L_INK); // v1235 预览计数墨色
        card.addView(counts);

        // v1234: 总览通道状态检测（wei 补）——只检
        // 测展示：免费借道与付费卡分开显通不通/延迟/
        // 最近成败，点击不跳管理页；管理只在管家通
        // 道组一处。数据走既有账本 + 既有最小探活
        // （ping，30 秒节流，不发业务内容）。
        LinearLayout chBox = new LinearLayout(this);
        chBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams chLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        chLp.topMargin = dp(16);
        chBox.setLayoutParams(chLp);
        TextView chTitle = new TextView(this);
        chTitle.setText("通道组状态");
        chTitle.setTextSize(14);
        chTitle.setTextColor(L_INK);
        chTitle.setTypeface(chTitle.getTypeface(),
                android.graphics.Typeface.BOLD);
        chBox.addView(chTitle);
        TextView chSub = new TextView(this);
        chSub.setText("只看通不通，管理在管家 › 通道组");
        chSub.setTextSize(12);
        chSub.setTextColor(L_SUB);
        chBox.addView(chSub);
        overviewChannelRows = new LinearLayout(this);
        overviewChannelRows.setOrientation(
                LinearLayout.VERTICAL);
        chBox.addView(overviewChannelRows);
        // 预览同款「检测一下」：当场最小探活（ping，
        // 不发业务内容、Key 不进日志），只刷新展示。
        TextView chBtn = new TextView(this);
        chBtn.setText("检测一下");
        chBtn.setTextSize(13);
        chBtn.setTextColor(PILL_TEAL);
        chBtn.setGravity(Gravity.CENTER);
        chBtn.setTypeface(chBtn.getTypeface(),
                android.graphics.Typeface.BOLD);
        chBtn.setBackground(rounded(PILL_TEAL_BG,
                dp(999)));
        chBtn.setPadding(dp(16), dp(6), dp(16), dp(6));
        LinearLayout.LayoutParams chBtnLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        chBtnLp.gravity = Gravity.RIGHT;
        chBtnLp.topMargin = dp(8);
        chBtn.setLayoutParams(chBtnLp);
        chBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        aiProbeSysAt = 0;
                        aiProbeKeyAt = 0;
                        maybeAutoProbeAi(true);
                        refreshOverviewChannelStatus();
                    }
                });
        // v1239: 「检测一下」是 AI 通道探活钮，登记置灰
        //（关了不探活，点灰钮弹「去打开」提示）。
        lightAiSubViews.put("overviewChannelTest", chBtn);
        chBox.addView(chBtn);
        card.addView(chBox);
        refreshOverviewChannelStatus();
        maybeAutoProbeAi(false);

        // v1234: 重启图标在总览右上角（状态行末），
        // 此处只留反馈行。
        overviewRestartFeedback = new TextView(this);
        overviewRestartFeedback.setTextSize(12);
        overviewRestartFeedback.setTextColor(L_SUB);
        overviewRestartFeedback.setPadding(dp(2), 0,
                dp(2), dp(2));
        card.addView(overviewRestartFeedback);

        // 三行快捷开关
        LinearLayout quick = new LinearLayout(this);
        quick.setOrientation(LinearLayout.VERTICAL);
        quick.setBackground(rounded(
                Color.TRANSPARENT, dp(14)));
        quick.setPadding(dp(14), dp(6), dp(14), dp(6));
        LinearLayout.LayoutParams quickLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams
                                .WRAP_CONTENT);
        quickLp.topMargin = dp(14);
        quick.setLayoutParams(quickLp);
        overviewDndState = new TextView(this);
        overviewDndSwitch = buildOverviewQuickRow(quick,
                "免打扰", overviewDndState, false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        toggleOverviewDnd();
                    }
                });
        overviewVoiceState = new TextView(this);
        overviewVoiceSwitch = buildOverviewQuickRow(
                quick, "播报", overviewVoiceState, true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        toggleOverviewFeature(
                                "voiceAnnounce");
                    }
                });
        overviewXinyuState = new TextView(this);
        overviewXinyuSwitch = buildOverviewQuickRow(
                quick, "心语", overviewXinyuState, true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        toggleOverviewFeature(
                                "aiTodayLine");
                    }
                });
        card.addView(quick);
        refreshOverviewSwitches();
        refreshOverviewCounts();
        refreshSixHome();
        View stripLine = new View(this);
        stripLine.setBackgroundColor(L_LINE);
        LinearLayout.LayoutParams slLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1);
        slLp.topMargin = dp(14);
        stripLine.setLayoutParams(slLp);
        card.addView(stripLine); // v1206 A排版条底发丝线
        return card;
    }

    private View buildOverviewCount(TextView numOut,
            String label, boolean leftGap) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setBackground(rounded(
                Color.TRANSPARENT, dp(14)));
        cell.setPadding(dp(4), dp(10), dp(4), dp(10));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams
                                .WRAP_CONTENT, 1f);
        if (leftGap) {
            lp.leftMargin = dp(10);
        }
        cell.setLayoutParams(lp);
        numOut.setText("–");
        numOut.setTextSize(22); // v1235 预览计数22
        numOut.setTextColor(L_INK);
        numOut.setTypeface(numOut.getTypeface(),
                android.graphics.Typeface.BOLD);
        numOut.setGravity(Gravity.CENTER);
        cell.addView(numOut);
        TextView lab = new TextView(this);
        lab.setText(label);
        lab.setTextSize(12);
        lab.setTextColor(L_SUB);
        lab.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams labLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams
                                .WRAP_CONTENT,
                        ViewGroup.LayoutParams
                                .WRAP_CONTENT);
        labLp.topMargin = dp(2);
        lab.setLayoutParams(labLp);
        cell.addView(lab);
        return cell;
    }

    private KaiSwitch buildOverviewQuickRow(
            LinearLayout quick, String name,
            TextView stateOut, boolean divider,
            View.OnClickListener click) {
        if (divider) {
            View line = new View(this);
            line.setBackgroundColor(L_LINE);
            line.setLayoutParams(
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams
                                    .MATCH_PARENT, 1));
            quick.addView(line);
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(44));
        row.setPadding(0, dp(6), 0, dp(6));
        TextView nm = new TextView(this);
        nm.setText(name);
        nm.setTextSize(13); // v1206 A快捷13
        nm.setTextColor(L_INK);
        nm.setTypeface(nm.getTypeface(),
                android.graphics.Typeface.BOLD);
        row.addView(nm);
        stateOut.setTextSize(12);
        stateOut.setTextColor(L_SUB);
        LinearLayout.LayoutParams stLp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams
                                .WRAP_CONTENT, 1f);
        stLp.leftMargin = dp(8);
        stateOut.setLayoutParams(stLp);
        row.addView(stateOut);
        KaiSwitch sw = new KaiSwitch(this);
        // v1206 A案：快捷开关回默认青绿轨（反相退役）。
        sw.setLayoutParams(new LinearLayout.LayoutParams(
                dp(46), dp(27)));
        sw.setOnClickListener(click);
        row.addView(sw);
        quick.addView(row);
        return sw;
    }

    /** 总览卡快捷开关现态同步（组内拨动/回前台/
     * 页内轮询都走这里，与组内同一开关不另存）。 */
    private void refreshOverviewSwitches() {
        if (overviewDndSwitch == null) {
            return;
        }
        boolean dnd = TempSilence.readState(this)
                .active();
        overviewDndSwitch.setOn(dnd);
        overviewDndState.setText(dnd ? "开" : "关");
        boolean voice = isOn("voiceAnnounce");
        overviewVoiceSwitch.setOn(voice);
        overviewVoiceState.setText(voice ? "开" : "关");
        boolean xinyu = isOn("aiTodayLine");
        overviewXinyuSwitch.setOn(xinyu);
        overviewXinyuState.setText(xinyu ? "开" : "关");
    }

    /** 免打扰快捷开关：开 = 按上次时长（无存量
     * 30 分钟）启动临时静默（与静默规则页同路
     * TempSilence.start，系统勿扰联动照旧）；关 =
     * 提前结束。 */
    private void toggleOverviewDnd() {
        TempSilence.State s = TempSilence.readState(this);
        if (s.active()) {
            TempSilence.end(this, "cancel");
        } else {
            TempSilence.start(this,
                    s.minutes > 0 ? s.minutes
                            : TempSilence
                                    .DEFAULT_MINUTES);
        }
        refreshOverviewSwitches();
        refreshQuietSilence();
    }

    /** 播报/心语快捷开关：与组内开关同一拨动路
     * （commit 落盘 + 备份 + FEATURE_TOGGLE 广播 +
     * 联动置灰），并同步组内开关视图。 */
    private void toggleOverviewFeature(String key) {
        boolean now = !isOn(key);
        prefs.edit().putBoolean(key, now).commit();
        SettingsStore.saveAll(this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", key);
        i.putExtra("enabled", now);
        sendBroadcast(i);
        if ("voiceAnnounce".equals(key)) {
            refreshVoiceLinkage();
        }
        syncSettingSwitch(key, now);
        refreshOverviewSwitches();
    }

    /** 组内原开关视图同步（总览卡拨动后组内行不
     * 留旧态；反向由轮询/onResume 刷总览卡）。 */
    private void syncSettingSwitch(String key,
            boolean on) {
        View row = null;
        if ("aiTodayLine".equals(key)) {
            row = lightAiSubViews.get("aiTodayLine");
        } else if ("voiceAnnounce".equals(key)) {
            row = voiceFoldHeadView;
        }
        KaiSwitch sw = findKaiSwitch(row);
        if (sw != null) {
            sw.setOn(on);
        }
    }

    private KaiSwitch findKaiSwitch(View v) {
        if (v instanceof KaiSwitch) {
            return (KaiSwitch) v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount();
                    i++) {
                KaiSwitch found = findKaiSwitch(
                        vg.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** 三计数真实值（后台读 journal/账本，回主线
     * 程上屏；读不到显 0 不编数）。 */
    private void refreshOverviewCounts() {
        if (overviewCollected == null) {
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                String today = new java.text
                        .SimpleDateFormat("yyyy-MM-dd",
                        java.util.Locale.US)
                        .format(new java.util.Date());
                int collected = 0;
                try {
                    String j = SettingsStore
                            .readTextRobust(
                                    SettingsStore
                                            .DIR_PUBLIC
                                            + "/journal-"
                                            + today
                                            + ".txt");
                    if (j != null) {
                        for (String line
                                : j.split("\n")) {
                            if (!line.trim()
                                    .isEmpty()) {
                                collected++;
                            }
                        }
                    }
                } catch (Throwable ignored) {
                }
                int summary = 0;
                int xinyu = 0;
                try {
                    android.content.SharedPreferences
                            places =
                            getSharedPreferences(
                                    "flymebobo_places",
                                    MODE_PRIVATE);
                    if (today.equals(places.getString(
                            "summaryFireDate", ""))) {
                        summary = places.getInt(
                                "summaryFireCount", 0);
                    }
                    xinyu = MorningReceiver
                            .xinyuFireCount(places);
                } catch (Throwable ignored) {
                }
                int broadcast = 0;
                try {
                    PowerStats.Snapshot ps =
                            PowerStats.readToday();
                    if (ps != null) {
                        broadcast = (int) ps.voiceCount;
                    }
                } catch (Throwable ignored) {
                }
                final int c = collected;
                final int s = summary;
                final int x = xinyu;
                final int b = broadcast;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (overviewCollected != null) {
                            overviewCollected.setText(
                                    String.valueOf(c));
                            overviewSummary.setText(
                                    String.valueOf(s));
                            overviewXinyu.setText(
                                    String.valueOf(x));
                            if (overviewBroadcast != null) {
                                overviewBroadcast.setText(
                                        String.valueOf(b));
                            }
                            if (sixXinyuQuote != null) {
                                sixXinyuQuote.setText(x > 0
                                        ? "今天已开口 " + x
                                        + " 次"
                                        : "今天还没开口");
                            }
                            // v1236: 顶卡心语行与面板同文。
                            if (sixRunXinyu != null) {
                                sixRunXinyu.setText(x > 0
                                        ? "今天已开口 " + x
                                        + " 次"
                                        : "今天还没开口");
                            }
                        }
                    }
                });
            }
        }, "overview-counts").start();
    }

    /** v916: 状态丸点击——缺通知权限跳系统通知使
     * 用权设置页；未激活弹说明（去 LSPosed 启用本
     * 模块并重启）；运行中无动作。 */
    private void onStatusPillClicked() {
        if (statusPillState == 1) {
            try {
                startActivity(new Intent(
                        Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            } catch (Throwable ignored) {
            }
        } else if (statusPillState == 2) {
            SettingsUi.showConfirm(this, "模块未激活",
                    "请打开 LSPosed 管理器，在模块列表里"
                            + "启用「轻气泡」，确认作用域包含系统界面，"
                            + "然后重启手机再打开本 App。",
                    "知道了", false, null);
        }
    }

    private void startStatusTicker() {
        if (!statusTicking) {
            statusTicking = true;
            quietTicker.removeCallbacks(statusTick);
            quietTicker.postDelayed(statusTick, 3000);
        }
    }

    private void stopStatusTicker() {
        statusTicking = false;
        quietTicker.removeCallbacks(statusTick);
    }

    // v464: 离开 App 时再同步写一次本地备份文件（兜底——恢复默认
    // 按钮、扇子方向这类不走滑条/开关提交的改动也落进文件）。
    // v1221: 每次进 App 询问记住家（wei 定：只问家、
    // 工作不管；心语开且家未手动设置才问，设完不再问）。
    private boolean homeAskArmed1221 = true;
    private boolean homeAskShowing1221;

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        homeAskArmed1221 = true;
    }

    private void maybeAskHome1221() {
        if (!homeAskArmed1221 || homeAskShowing1221) return;
        try {
            if (!isOn("aiTodayLine")) return;
            android.content.SharedPreferences places =
                    getSharedPreferences("flymebobo_places", 0);
            String homeKey = places.getString("homeKey", "");
            String manualKey = places.getString("homeManualKey", "");
            if (homeKey != null && !homeKey.isEmpty()
                    && homeKey.equals(manualKey)) return;
            homeAskArmed1221 = false;
            homeAskShowing1221 = true;
            SettingsUi.showConfirm(this, "记住家和环境",
                    "心语开着，但家还没手动记住。到家判定、到家提醒和扬声器切换都靠它——在家时点一下，一次把家和环境指纹（基站/WiFi/蓝牙）一起登记，判定以手动为准。",
                    "去记住", false, new Runnable() {
                        @Override public void run() {
                            homeAskShowing1221 = false;
                            // v1251: 「去记住」改走同样的
                            // 直接登记（PlaceRegister 共用
                            // helper），不要跳记忆本页、不
                            // 带 setPlace；结果用 Toast 回
                            // 一句，地址行在管家 › 记忆本
                            // 页里随后也能看到。
                            PlaceRegister.register(
                                    MainActivity.this, "home",
                                    new PlaceRegister.Callback() {
                                        @Override public void onSetting() {
                                        }

                                        @Override public void onNeedPermission(
                                                String hint) {
                                            android.widget.Toast
                                                    .makeText(
                                                            MainActivity.this,
                                                            hint,
                                                            android.widget.Toast
                                                                    .LENGTH_LONG)
                                                    .show();
                                        }

                                        @Override public void onDone(
                                                int code,
                                                MorningReceiver.HomeHere out,
                                                int[] reg, String hint) {
                                            android.widget.Toast
                                                    .makeText(
                                                            MainActivity.this,
                                                            hint,
                                                            android.widget.Toast
                                                                    .LENGTH_LONG)
                                                    .show();
                                            refreshAddressRow1251();
                                        }
                                    });
                        }
                    });
            // showConfirm 次按钮关闭不回调，延迟复位防卡死；
            // 本次进 App 只问一遍，下次进再问。
            new android.os.Handler(android.os.Looper.getMainLooper())
                    .postDelayed(new Runnable() {
                        @Override public void run() {
                            homeAskShowing1221 = false;
                        }
                    }, 60000);
            FileLog.i("HomeAsk1221 shown xinyu=on manualHome=missing");
        } catch (Throwable ignored) {
            homeAskShowing1221 = false;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopQuietTicker();
        stopStatusTicker();
        // v1178: 测试结果接收器随页面注销（结果
        // 已落账本，回页面再刷行即可）。
        ensureVoiceTestReceiver(false);
        SettingsStore.saveAll(this);
    }

    // v528: 回到主页时把卡内临时静默状态对一遍（可能在外面
    // 到期、或被手动关勿扰提前取消）。
    @Override
    protected void onResume() {
        super.onResume();
        maybeAskHome1221();
        // v1061: 面板借道异常告知条点按直达——启动
        // 意图带 jumpHealth 时落到 Ai 卡体检详情
        // （extra 用后即摘，避免每次回前台重复跳）。
        try {
            if (getIntent() != null
                    && getIntent().getBooleanExtra(
                            "jumpHealth", false)) {
                getIntent().removeExtra("jumpHealth");
                jumpToHealthDetail();
            }
        } catch (Throwable ignored) {
        }
        // v1246: 面板待办行点按直达——启动意图带
        // jumpTodo 时进记忆本待办列表（与 jumpHealth
        // 同款，用后即摘）。
        try {
            if (getIntent() != null
                    && getIntent().getBooleanExtra(
                            "jumpTodo", false)) {
                getIntent().removeExtra("jumpTodo");
                Intent i = new Intent(MainActivity.this,
                        XinyuEnhActivity.class);
                i.putExtra("mode", "todo");
                startActivity(i);
            }
        } catch (Throwable ignored) {
        }
        refreshQuietSilence();
        // v1314：原 v1081 入口行状态刷新随那行一并摘除（行已并进
        // 合并页第二组，状态由 refreshSyncLinkage 统一刷）。
        // v1307：回前台刷新多端同步联动 + 静默同步
        // （开着且距上次超 30 分钟才跑）。
        refreshSyncLinkage();
        try {
            MultiSync.maybeAutoSync(this);
        } catch (Throwable ignored) {
        }
        // v1167: 从记忆本登记回来刷新登记只读行。
        refreshManRegLines();
        // v1167: 回前台刷新「最近判定」读数。
        refreshVerdictSnapLines();
        // v1178: 回前台注册测试结果接收器、回填
        // 发声测试反馈行，并判定现算一次（开页
        // 触发，与展开/拨开关同口径、去抖合并）。
        ensureVoiceTestReceiver(true);
        refreshVoiceTestFbLines();
        // v1264: 回前台刷新念什么页普版行副文案（版
        // 本/源/时间都可能在别的页变了：AI 推荐开关、
        // 选源、睡点/起床学习值）。
        refreshWxLocalSub1264();
        scheduleLiveVerdictRefresh();
        // v1125: 从皮肤页回来刷新入口行款名。
        if (commonSkinState != null) {
            try {
                commonSkinState.setText(
                        skinStateText());
            } catch (Throwable ignored) {
            }
        }
        // v1003: 从音色选择页改选回来，刷新音色行
        // 当前值（行在 buildVoiceSpeakerRow 登记）。
        if (voiceSpeakerVal != null && prefs != null) {
            voiceSpeakerVal.setText(FeatureFlags
                    .voiceSpeakerName(FeatureFlags
                            .parseVoiceSpeaker(prefs.getString(
                                    "voiceSpeaker",
                                    FeatureFlags
                                            .VOICE_SPEAKER_DEFAULT))));
        }
        // v1154: 自带 Key 通道音色行同口径刷新（值
        // 住 flymebobo_ai 的 aiTtsVoice，名单页改选
        // 或克隆增删回来即对齐）。
        if (aiTtsVoiceVal != null) {
            try {
                android.content.SharedPreferences ap =
                        getSharedPreferences(
                                "flymebobo_ai", 0);
                aiTtsVoiceVal.setText(OwnKeyTts
                        .voiceDisplayNameForModel(
                                ap.getString("aiTtsModel",
                                        ""),
                                ap.getString("aiTtsVoice",
                                        ""),
                                ap.getString(
                                        "aiTtsClones",
                                        "")));
            } catch (Throwable ignored) {
            }
        }
        // v1029: 从指定耳机选择页改选回来，刷新该
        // 行当前值（行在 buildVoiceHeadphoneDevice-
        // Row 登记）。
        refreshVoiceHeadphoneVal();
        // v916: 回到前台重算状态检测丸并起页内轮询
        // （在系统设置页改完通知使用权回来即时翻面）。
        refreshStatusPill();
        // v1205: 回到前台刷新总览卡（计数/快捷开关
        // 读真实账本与现态，对一遍最新值）。
        refreshOverviewSwitches();
        refreshOverviewCounts();
        // v1023: 回前台顺手重画体检（总览卡体检区
        // + 详情块，只读现成状态、不发请求）。
        refreshHealthViews();
        // v1062: 日历权限提示行回前台重算（去系统
        // 设置改完权限回来即翻面）。
        refreshInfoCalPermHint();
        startStatusTicker();
        if (quietBody != null
                && quietBody.getVisibility() == View.VISIBLE) {
            startQuietTicker();
        }
        // v594: 收纳/时光机两页已撤，镜像广播不再订阅
        // （v572 的注册块停用）。
        // v1291: 剪切板学习＋识别——回前台读一次剪切
        // 板（前台读才合法，后台读不到；无障碍不要）。
        ClipboardLearn.maybeLearnFromClipboard(this);
    }

    // v916: 启动门风险告知已改整页式呈现（RiskGate-
    // Activity，wei 定：按 App 设计语言做，不用弹窗
    // 大白框）；原 showLaunchRiskDialog 弹窗版删除。

    /** v1285: 拉起首次打开权限页（FirstPerm-
     * Activity）；结果在 onActivityResult 的 9163
     * 分支收：同意/暂不同意都继续走冷启动链（暂不
     * 同意只是不学记忆点，基础功能照常用）。 */
    private void launchFirstPerm() {
        try {
            startActivityForResult(new Intent(this,
                    FirstPermActivity.class), 9163);
        } catch (Throwable t) {
            startColdStartChain();
        }
    }

    /** v916 冷启动链（抽成方法供 9163 分支复用）：
     * 风险告知首弹（仅本版新键未确认时）→ 统一权
     * 限申请 → 入场动画进主页。 */
    private void startColdStartChain() {
        try {
            if (prefs.getBoolean(
                    "aiRiskLaunchAgreed916", false)) {
                maybeRequestStartupPermissions();
            } else {
                launchRiskGate();
            }
        } catch (Throwable t) {
            playEnterAnimation();
        }
    }

    /** v916: 拉起整页式风险告知（RiskGateActivity）；
     * 结果在 onActivityResult 的 9162 分支收：OK
     * （确认 / 不使用 AI，均已在该页落盘门标记）→
     * 继续统一权限申请；CANCELED（取消 / 返回键）
     * → 退出 App。拉起失败兜底直接走权限申请，
     * 别把用户卡在门外。 */
    private void launchRiskGate() {
        try {
            startActivityForResult(new Intent(this,
                    RiskGateActivity.class), 9162);
        } catch (Throwable t) {
            maybeRequestStartupPermissions();
        }
    }

    /** v916: 启动门禁取消 = 直接退出 App（finish +
     * 结束进程，不留后台页面）。 */
    private void exitStartupApp() {
        finish();
        android.os.Process.killProcess(
                android.os.Process.myPid());
    }

    /** v916: 冷启动统一权限申请（wei 定版）——风险
     * 告知确认后（或已确认过时冷启动直接）走：
     * POST_NOTIFICATIONS（API 33+）、READ_CALENDAR、
     * ACCESS_FINE_LOCATION 与 ACCESS_COARSE_LOCATION
     * 缺哪个打包哪个，一次
     * requestPermissions 提交（系统逐个弹属正常）。
     * 防重复口径：进程内静态守卫，本次会话只申请
     * 一次，onResume 不重复轰炸；拒绝过的下次冷启
     * 动（新进程）仍可再申请，不落盘静默。权限全
     * 齐不弹任何框、直接播入场动画。通知使用权是
     * 特殊权限、不走申请 API（缺失时状态丸点击跳
     * 转兜底）；LSPosed 激活与精确闹钟不在本次统
     * 一申请内（精确闹钟保留其原有授予路径）。 */
    private void maybeRequestStartupPermissions() {
        if (sStartupPermsAsked) {
            playEnterAnimation();
            return;
        }
        sStartupPermsAsked = true;
        try {
            java.util.ArrayList<String> missing =
                    new java.util.ArrayList<>();
            if (android.os.Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(
                            android.Manifest.permission
                                    .POST_NOTIFICATIONS)
                            != android.content.pm.PackageManager
                                    .PERMISSION_GRANTED) {
                missing.add(android.Manifest.permission
                        .POST_NOTIFICATIONS);
            }
            if (checkSelfPermission(
                    android.Manifest.permission.READ_CALENDAR)
                    != android.content.pm.PackageManager
                            .PERMISSION_GRANTED) {
                missing.add(android.Manifest.permission
                        .READ_CALENDAR);
            }
            // v1062: 信息卡自动入日历要写日历——
            // WRITE_CALENDAR 与 READ 同批一次申请
            // （同一权限组、同一个系统框），不另弹。
            if (checkSelfPermission(
                    android.Manifest.permission.WRITE_CALENDAR)
                    != android.content.pm.PackageManager
                            .PERMISSION_GRANTED) {
                missing.add(android.Manifest.permission
                        .WRITE_CALENDAR);
            }
            // v1135: 定位上精确——FINE 与 COARSE 同
            // 提（系统给精确/大概二选一）；只给大概
            // 时各采集点走粗值兜底、功能照常。
            if (checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_FINE_LOCATION)
                    != android.content.pm.PackageManager
                            .PERMISSION_GRANTED) {
                missing.add(android.Manifest.permission
                        .ACCESS_FINE_LOCATION);
            }
            if (checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_COARSE_LOCATION)
                    != android.content.pm.PackageManager
                            .PERMISSION_GRANTED) {
                missing.add(android.Manifest.permission
                        .ACCESS_COARSE_LOCATION);
            }
            // v1261: 久坐改走真步数——ACTIVITY_
            // RECOGNITION 是 Android 10 起的标准运
            // 行时权限；缺就同批一次申请（同一口
            // 径），拒绝不弹死循环提示，久坐回落
            // 亮屏代理。
            if (android.os.Build.VERSION.SDK_INT >= 29
                    && checkSelfPermission(
                            android.Manifest.permission
                                    .ACTIVITY_RECOGNITION)
                            != android.content.pm.PackageManager
                                    .PERMISSION_GRANTED) {
                missing.add(android.Manifest.permission
                        .ACTIVITY_RECOGNITION);
            }
            if (missing.isEmpty()) {
                playSplashThenEnter();
                return;
            }
            requestPermissions(
                    missing.toArray(new String[0]), 9161);
        } catch (Throwable t) {
            playEnterAnimation();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode,
                permissions, grantResults);
        if (requestCode == 9161) {
            // v916: 统一申请流程走完（授权或拒绝都算
            // 走完）才进主页：先启动动画、再入场动画；
            // 顺手重算状态丸。
            refreshStatusPill();
            playSplashThenEnter();
        }
        if (requestCode == PlaceRegister.REQ_LOCATION) {
            // v1251: 地址行直接登记的权限流程——授权
            // 后自动重跑一次登记，不要授权后再点一次；
            // 拒绝则留着行上的失败话，不清显示区。
            if (pendingPlace1251 != null
                    && PlaceRegister.hasFinePermission(this)) {
                String p = pendingPlace1251;
                pendingPlace1251 = null;
                runPlaceRegister1251(p);
            } else {
                pendingPlace1251 = null;
            }
        }
    }

    /** v916: 主设置页入场动画——口径与 v913 两页
     * 完全一致（同一套参数，不另起）：根 ScrollView
     * 上滑 12dp + 淡入 280ms；页内元素（标题行、搜
     * 索框、搜索结果区、各板块标签与卡片，按从上到
     * 下顺序）逐个延迟 30ms 起、每张 +45ms，上浮
     * 8dp 淡入 260ms，DecelerateInterpolator。
     * enterPlayed 守卫只播一次（onResume / 重建 /
     * 搜索跳转不重播）；启动链里排在风险告知与权
     * 限流程之后调用。 */
    private void playEnterAnimation() {
        if (enterPlayed || scrollView == null) {
            return;
        }
        enterPlayed = true;
        scrollView.setAlpha(0f);
        scrollView.setTranslationY(dp(12));
        scrollView.animate().alpha(1f).translationY(0f)
                .setDuration(280)
                .setInterpolator(
                        new android.view.animation
                                .DecelerateInterpolator())
                .start();
        java.util.List<View> items =
                new java.util.ArrayList<>();
        // v1205: 入口即设置页，入场 stagger 对设置
        // 页顶层元素（标题行/总览卡/搜索/七组）。
        if (settingsRoot != null) {
            for (int i = 0;
                    i < settingsRoot.getChildCount();
                    i++) {
                items.add(settingsRoot.getChildAt(i));
            }
        }
        for (int i = 0; i < items.size(); i++) {
            View v = items.get(i);
            v.setAlpha(0f);
            v.setTranslationY(dp(8));
            v.animate().alpha(1f).translationY(0f)
                    .setStartDelay(30L + i * 45L)
                    .setDuration(260)
                    .setInterpolator(
                            new android.view.animation
                                    .DecelerateInterpolator())
                    .start();
        }
    }

    /** v916: 启动动画（方案 A「气泡上浮·呼吸汇
     * 聚」，wei 选定）——位于启动链尾段：风险告知
     * 确认 → 权限申请 → 本动画 → 主页入场动画
     * （playEnterAnimation）；老用户日常打开 =
     * 本动画 → 入场动画。实现 = MainActivity 内
     * 全屏遮罩（底色同主页底 rgb(237,242,248)、不
     * 闪白）+ SplashAnimView（约 2.2 秒）。点遮罩
     * 任意处跳过；进程级守卫只在冷启动播一次
     * （热启动从后台切回走 onResume、不经此路；
     * 活动重建也不重播）。系统减弱动态
     * （ANIMATOR_DURATION_SCALE = 0）时降级：静
     * 态图标 + 遮罩简单淡入淡出。异常一律兜底直
     * 接入场，别卡住主页。 */
    private void playSplashThenEnter() {
        if (sSplashPlayedThisProcess) {
            playEnterAnimation();
            return;
        }
        sSplashPlayedThisProcess = true;
        try {
            final android.widget.FrameLayout overlay =
                    new android.widget.FrameLayout(this);
            overlay.setBackgroundColor(
                    Color.rgb(251, 252, 253));
            overlay.setClickable(true);
            final SplashAnimView sv =
                    new SplashAnimView(this);
            overlay.addView(sv,
                    new android.widget.FrameLayout
                            .LayoutParams(
                                    ViewGroup.LayoutParams
                                            .MATCH_PARENT,
                                    ViewGroup.LayoutParams
                                            .MATCH_PARENT));
            ((ViewGroup) getWindow().getDecorView())
                    .addView(overlay,
                            new ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams
                                            .MATCH_PARENT,
                                    ViewGroup.LayoutParams
                                            .MATCH_PARENT));
            splashOverlay = overlay;
            splashView = sv;
            splashFinished = false;
            overlay.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            finishSplash();
                        }
                    });
            if (isReduceMotionEnabled()) {
                sv.setStaticMode();
                overlay.setAlpha(0f);
                overlay.animate().alpha(1f)
                        .setDuration(250).start();
                overlay.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        finishSplash();
                    }
                }, 700);
            } else {
                sv.start(new Runnable() {
                    @Override
                    public void run() {
                        finishSplash();
                    }
                });
            }
        } catch (Throwable t) {
            playEnterAnimation();
        }
    }

    /** v916: 启动动画收尾（播完 / 点击跳过共用，
     * splashFinished 防重入）：遮罩淡出摘除，随即
     * 播主页入场动画衔接。 */
    private void finishSplash() {
        if (splashFinished) {
            return;
        }
        splashFinished = true;
        final android.widget.FrameLayout overlay =
                splashOverlay;
        splashOverlay = null;
        if (splashView != null) {
            splashView.cancel();
            splashView = null;
        }
        if (overlay == null) {
            playEnterAnimation();
            return;
        }
        overlay.animate().alpha(0f).setDuration(200)
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        ViewGroup parent =
                                (ViewGroup) overlay.getParent();
                        if (parent != null) {
                            parent.removeView(overlay);
                        }
                    }
                }).start();
        playEnterAnimation();
    }

    /** v916: 系统「减弱动态」判定——动画时长缩放
     * 为 0 即视为开启。 */
    private boolean isReduceMotionEnabled() {
        try {
            float scale = Settings.Global.getFloat(
                    getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f);
            return scale == 0f;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 主页快捷入口 → SystemUI 开面板（recall 直达
     * 时光机页）；与 ACTION_LIGHT_OPEN 同路广播。 */
    private void sendPanelOpenBroadcast(boolean recall) {
        try {
            Intent i = new Intent(
                    NotificationService.ACTION_LIGHT_PANEL_OPEN);
            i.putExtra("recall", recall);
            sendBroadcast(i);
        } catch (Throwable ignored) {
        }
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

    // v1203: 设置首页七组容器登记（搜索跳转定位
    // 用）；v1205: 七组手风琴互斥（wei 定「展开后
    // 其他展开页自动收起」），keys 与 bodies 同序。
    private final java.util.List<LinearLayout>
            settingsGroupBodies = new java.util.ArrayList<>();
    private final java.util.List<TextView>
            settingsGroupChevs = new java.util.ArrayList<>();
    private final java.util.List<String>
            settingsGroupKeys = new java.util.ArrayList<>();
    private final SettingsUi.Accordion groupAccordion =
            new SettingsUi.Accordion();
    // v1205: 卡内同级折叠组手风琴——外观卡（呼吸
    // 灯/气泡/面板）、面板卡片卡（信息卡/音乐卡/
    // 通知卡/其他）、AI 卡（AI 形象/AI 管家/记忆与
    // 提示词/手动识别/AI 通道）各一组互斥；嵌套子
    // 分区（卡片透明度调整在面板组内、摘要与打标
    // 在 AI 管家内、超级Aicy 与通道组/功能区在 AI
    // 通道内）不与父级互斥。常用卡两段展开行
    // （下载与安装/验证码与隐私）同级互斥。
    private final SettingsUi.Accordion lookAccordion =
            new SettingsUi.Accordion();
    private final SettingsUi.Accordion panelAccordion =
            new SettingsUi.Accordion();
    private final SettingsUi.Accordion aiAccordion =
            new SettingsUi.Accordion();
    private final SettingsUi.Accordion commonAccordion =
            new SettingsUi.Accordion();
    // v1205: onCreate 恢复记住的折叠态期间抑制手
    // 风琴联动，恢复完统一 normalize（旧版多开存
    // 量只留登记序第一个开着的）。
    private boolean restoringFolds;

    /** v1203: 预览分区——组题在卡外（14.5 粗 + 12
     * 说明 + 右侧箭头），点组题整组折叠，状态落
     * uistate 小账记住，默认全展开；返回组内容容器，
     * 调用方把本组卡片加进去。 */
    private LinearLayout buildSettingsGroup(
            LinearLayout list, final String key,
            String title, String note, boolean first,
            int dotColor) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        // v1206 A案组头：padding 17/2、8dp 色点、
        // 组名 16.5 粗、摘要 12.5 次级、底发丝线。
        hlp.topMargin = dp(0);
        hlp.leftMargin = dp(2);
        hlp.bottomMargin = dp(0);
        head.setPadding(0, dp(17), 0, dp(17));
        head.setLayoutParams(hlp);
        View dot = new View(this);
        android.graphics.drawable.GradientDrawable dg =
                new android.graphics.drawable.GradientDrawable();
        dg.setShape(android.graphics.drawable
                .GradientDrawable.OVAL);
        dg.setColor(dotColor);
        dot.setBackground(dg);
        LinearLayout.LayoutParams dotLp =
                new LinearLayout.LayoutParams(dp(8), dp(8));
        dotLp.rightMargin = dp(12);
        dot.setLayoutParams(dotLp);
        head.addView(dot);
        TextView tt = new TextView(this);
        tt.setText(title);
        tt.setTextSize(16.5f);
        tt.setTextColor(L_INK);
        tt.setTypeface(tt.getTypeface(),
                android.graphics.Typeface.BOLD);
        head.addView(tt);
        if (note != null && !note.isEmpty()) {
            TextView nt = new TextView(this);
            nt.setText(note);
            nt.setTextSize(12.5f);
            nt.setTextColor(L_SUB);
            LinearLayout.LayoutParams nlp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            nlp.leftMargin = dp(8);
            nt.setLayoutParams(nlp);
            head.addView(nt);
        }
        View spacer = new View(this);
        head.addView(spacer, new LinearLayout.LayoutParams(
                0, 1, 1f));
        final TextView chev = buildExpandChevron();
        LinearLayout.LayoutParams chlp =
                (LinearLayout.LayoutParams)
                        chev.getLayoutParams();
        chlp.rightMargin = 0;
        chev.setLayoutParams(chlp);
        head.addView(chev);
        list.addView(head);
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(20), dp(2), dp(2), dp(14));
        list.addView(body);
        View grpLine = new View(this);
        grpLine.setBackgroundColor(L_LINE);
        grpLine.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));
        list.addView(grpLine); // v1206 A组底发丝线
        final boolean[] open = new boolean[]{
                SettingsUi.foldGet(this, "grp_" + key, true)};
        body.setVisibility(open[0] ? View.VISIBLE
                : View.GONE);
        chev.setRotation(open[0] ? -90f : 90f);
        settingsGroupBodies.add(body);
        settingsGroupChevs.add(chev);
        settingsGroupKeys.add(key);
        // v1205: 七组手风琴登记——展开本组自动收
        // 起其余六组（落盘随各组 foldPut，记住的
        // 即当前展开的那组）；点开着的组照旧收起，
        // 全收起允许（v1204 全折叠不空白不回归）。
        groupAccordion.register(key,
                new SettingsUi.FoldSection() {
                    @Override
                    public boolean isOpen() {
                        return open[0];
                    }

                    @Override
                    public void setOpen(boolean o) {
                        open[0] = o;
                        body.setVisibility(o
                                ? View.VISIBLE
                                : View.GONE);
                        setChevronExpanded(chev, o);
                        SettingsUi.foldPut(
                                MainActivity.this,
                                "grp_" + key, o);
                    }
                });
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean now = !open[0];
                groupAccordion.section(key).setOpen(now);
                if (now) {
                    groupAccordion.opened(key);
                }
                clampSettingsScroll();
            }
        });
        return body;
    }

    /** v1205: 卡内折叠组手风琴登记——isOpen 读组
     * 的 boolean[] 现态，收起走原 setter(false)
     * （显隐/箭头/落盘全原路）。 */
    private void registerFoldSection(
            SettingsUi.Accordion accordion, String key,
            final boolean[] openFlag,
            final Runnable closeAction) {
        accordion.register(key,
                new SettingsUi.FoldSection() {
                    @Override
                    public boolean isOpen() {
                        return openFlag[0];
                    }

                    @Override
                    public void setOpen(boolean o) {
                        if (!o) {
                            closeAction.run();
                        }
                    }
                });
    }

    /** v1205: 某卡内折叠组展开后收起同级其余组
     * （恢复期抑制，恢复完统一 normalize）；同级
     * 收起使内容变短，顺手钳滚动防空白。 */
    private void accordionOpened(
            SettingsUi.Accordion accordion, String key) {
        if (restoringFolds) {
            return;
        }
        accordion.opened(key);
        clampSettingsScroll();
    }

    /** v1204: 折叠后钳制滚动位置——内容变短时
     * scrollY 可能越过新内容底，整页空白；下一帧
     * 按新高度钳回，组题行/标题恒可见可点。 */
    private void clampSettingsScroll() {
        if (scrollView == null) {
            return;
        }
        scrollView.post(new Runnable() {
            @Override
            public void run() {
                try {
                    View child = scrollView.getChildAt(0);
                    int max = child == null ? 0
                            : Math.max(0, child.getHeight()
                            - scrollView.getHeight()
                            + scrollView.getPaddingTop()
                            + scrollView.getPaddingBottom());
                    if (scrollView.getScrollY() > max) {
                        scrollView.scrollTo(0, max);
                    }
                    FileLog.i("Settings fold clamp"
                            + " scrollY="
                            + scrollView.getScrollY()
                            + " max=" + max);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /** v1205: 搜索跳转只展开目标所在组、其余组
     * 自动收起（手风琴口径，取代 v1203 临时展开
     * 全部组）；展开/收起均落盘记住，与手动点组
     * 题同口径。目标不在任何组内时不动折叠态。 */
    private void openSettingsGroupForTarget(View target) {
        View v = target;
        while (v != null) {
            int i = settingsGroupBodies.indexOf(v);
            if (i >= 0 && i < settingsGroupKeys.size()) {
                String key = settingsGroupKeys.get(i);
                SettingsUi.FoldSection sec =
                        groupAccordion.section(key);
                if (sec != null) {
                    sec.setOpen(true);
                    groupAccordion.opened(key);
                }
                return;
            }
            Object parent = v.getParent();
            v = parent instanceof View ? (View) parent
                    : null;
        }
    }

    /** v1203: 预览滑杆——轨 6dp、填充青绿、未填
     * #DBE5EE、钮 24 白底青绿描边；右侧值徽标由
     * 各行自带（既有）。 */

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
            // v1203: 分段改预览单选芯片——无灰轨，
            // 芯片间 8dp 间隔，选中青绿实心白字、
            // 未选白底细边灰字。
            box.setPadding(0, dp(2), 0, dp(2));
            items = new TextView[labels.length];
            for (int i = 0; i < labels.length; i++) {
                final int idx = i;
                TextView tv = new TextView(MainActivity.this);
                tv.setText(labels[i]);
                tv.setTextSize(13.5f);
                tv.setGravity(Gravity.CENTER);
                tv.setPadding(dp(10), dp(7), dp(10), dp(7));
                LinearLayout.LayoutParams tvLp =
                        new LinearLayout.LayoutParams(0,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT,
                                1f);
                if (i > 0) {
                    tvLp.leftMargin = dp(8);
                }
                tv.setLayoutParams(tvLp);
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
                SettingsUi.paintChip(MainActivity.this,
                        items[i], i == sel);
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
                tv.setTextSize(13.5f);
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
                    // v1206 A案芯片选中反黑
                    items[i].setBackground(rounded(
                            L_INK, dp(999)));
                    items[i].setTextColor(SettingsUi.BG);
                    items[i].setTypeface(items[i].getTypeface(),
                            android.graphics.Typeface.BOLD);
                } else {
                    items[i].setBackground(SettingsUi
                            .roundedStroke(Color.TRANSPARENT,
                                    dp(999), Math.max(1, dp(1)),
                                    L_LINE));
                    items[i].setTextColor(L_SUB);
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

    /** v907: 卡内折叠组头——与「卡片透明度调整」同款
     * （标题 14sp 粗 + buildExpandChevron 中心旋转箭
     * 头），点按回调由调用方给（切本组展开态）。chevOut
     * 回带箭头引用，供 setChevronExpanded 刷状态。 */
    private LinearLayout buildFoldGroupHead(String title,
            TextView[] chevOut, View.OnClickListener onClick) {
        return buildFoldGroupHead(title, null, chevOut,
                onClick);
    }

    /** v1203: 预览分区头——标题 + 右侧状态注 + 箭头。 */
    private LinearLayout buildFoldGroupHead(String title,
            String status, TextView[] chevOut,
            View.OnClickListener onClick) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, dp(10), 0, dp(10));
        LinearLayout.LayoutParams hlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(8);
        head.setLayoutParams(hlp);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(14.5f);
        t.setTextColor(L_INK);
        t.setTypeface(t.getTypeface(),
                android.graphics.Typeface.BOLD);
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(t);
        if (status != null && !status.isEmpty()) {
            TextView st = new TextView(this);
            st.setText(status);
            st.setTextSize(13);
            st.setTextColor(L_SUB);
            head.addView(st);
        }
        TextView chev = buildExpandChevron();
        head.addView(chev);
        if (chevOut != null) {
            chevOut[0] = chev;
        }
        head.setOnClickListener(onClick);
        return head;
    }

    /** v907: 折叠组内容块（默认收起）。 */
    private LinearLayout buildFoldGroupBlock() {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setVisibility(View.GONE);
        return block;
    }

    /** v528: 卡内开关行（临时静默的联动/突破用；半透明白底 +
     * 白字 + 绿开关，与主页子开关同款）。 */
    private final class QuietSwitchRow {
        final LinearLayout row;
        final KaiSwitch track;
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

            track = new KaiSwitch(MainActivity.this);
            track.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(46), dp(27) /*v1206 A案46x27*/));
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
            // v1097: 画法收编 KaiSwitch（v835 的青绿口径
            // 并入组件，全 App 同款）。
            track.setOn(on);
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

    /** v1027: 静默规则入口卡——合并页落地后主页只留
     *  一行导航（与「数据与关于」卡的功耗统计行同款：
     *  flatCard + flatNavRow + flatChevron），点开
     *  QuietRulesActivity 合并页。 */
    private View buildQuietRulesEntryCard() {
        LinearLayout card = flatCard();
        card.setPadding(dp(15), dp(2), dp(15), dp(2));
        LinearLayout row = flatNavRow("月", "静默规则",
                null);
        TextView quietStatus = new TextView(this);
        int ruleCount = 0;
        try {
            ruleCount = AppRules.readAll(this).size();
        } catch (Throwable ignored) {
        }
        quietStatus.setText(ruleCount > 0 ? "已设规则"
                : "默认");
        quietStatus.setTextSize(13);
        quietStatus.setTextColor(L_SUB);
        row.addView(quietStatus);
        row.addView(flatChevron());
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this,
                        QuietRulesActivity.class));
            }
        });
        card.addView(row);
        return card;
    }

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
        // v998: 场景中隐藏呼吸灯——独立开关行，紧贴
        // 场景模式行下方（wei 定：放场景设置里单独一
        // 行）。与场景模式脱钩：它只管进场景时藏不藏
        // 呼吸灯，默认关；落盘/镜像走 Feature 通用通道。
        Feature sceneHideFeature = featureFor("sceneHideDot");
        if (sceneHideFeature != null) {
            View shRow = buildSubSwitch(sceneHideFeature);
            subRowViews.put(sceneHideFeature.key, shRow);
            body.addView(shRow);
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
        LinearLayout silenceBar = flatNavRow("免打扰模式", "");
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
    private static final int LIGHT_BG = Color.rgb(251, 252, 253);
    // v572: 轻气泡设计语言（预览定稿）——浅底、白卡、1px
    // 细线、深字、蓝只做点缀，圆角统一 12，不用色块气泡
    // 式样。以下常量即这套设计语言的色板。
    private static final int L_INK = Color.rgb(20, 28, 36) /*v1206 A pink*/; // v1203 预览墨 #1C2B33
    private static final int L_BODY = Color.rgb(51, 65, 85);
    private static final int L_SUB = Color.rgb(122, 135, 148) /*v1206 A psub*/; // v1203 预览副文 #6B7D88
    private static final int L_LINE = Color.rgb(232, 237, 241) /*v1206 A pline*/; // v1203 预览分隔线 #E6EDF3
    private static final int L_ACCENT = Color.rgb(13, 159, 138); // v1203 蓝点缀退场，统一青绿 #0D9F8A
    private static final int L_ACCENT_BG = Color.rgb(230, 245, 241); // v1203 图标浅底 #E2F4F0
    private static final int L_TRACK = Color.rgb(241, 244, 246) /*v1206 A pchip*/;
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
    private static final int PILL_TEAL_BG = Color.rgb(230, 245, 241); // v1203 与预览图标浅底同色
    // v834: 大药丸未选底（截图实测浅灰 #EEEEEE）。
    private static final int PILL_GREY = Color.rgb(241, 244, 246);

    /** v572: 轻气泡白卡底（白 + 12 圆角 + 1px 细线描边）。 */
    private GradientDrawable lightCardBg() {
        GradientDrawable g = new GradientDrawable();
        // v1206 A案弱卡片：透明底圆角14，纸面清单靠发丝线分行。
        g.setColor(Color.TRANSPARENT);
        g.setCornerRadius(dp(14));
        // v1065 摘除（wei 点「app里面就不变了」）：
        // v1064 在此接的 App 本体皮肤（描边限定色+
        // 底色罩染）整段撤下——App 内部页面不进皮
        // 肤，节日期间保持原样；皮肤面收为八面
        // （面板/药丸/信息卡/音乐卡/光幕音乐卡/便
        // 签/普通通知/呼吸灯）+ 时光机。桌面图标
        // 可随节变，走 FestIconSync 的 alias 通道，
        // 与本页无关。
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

    /** v1242: 通道卡白药丸钮（硅基卡编辑/删除同
     *  款：白底 + 细线描边 + 青绿字）。 */
    private TextView channelCardBtn(String text) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(13);
        b.setTextColor(PILL_TEAL);
        b.setTypeface(b.getTypeface(),
                android.graphics.Typeface.BOLD);
        b.setPadding(dp(8), dp(6), dp(8), dp(6));
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setStroke(dp(1), L_LINE);
        g.setCornerRadius(dp(999));
        b.setBackground(g);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    /** v1242: 免费卡「编辑」——内置通道无可改字段，
     *  只看通道信息（通道/Key/状态 + 风险一句），
     *  单「知道了」钮关闭。 */
    private void showFreeCardInfo(String status) {
        final android.app.Dialog dlg =
                new android.app.Dialog(this);
        dlg.requestWindowFeature(
                android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(18), dp(20), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(20));
        box.setBackground(bg);
        TextView title = new TextView(this);
        title.setText("系统 AI · 免费");
        title.setTextSize(16);
        title.setTextColor(L_INK);
        title.setTypeface(title.getTypeface(),
                android.graphics.Typeface.BOLD);
        box.addView(title);
        TextView body = new TextView(this);
        body.setText("通道：借用 Aicy 免费通道\n"
                + "Key：不用 Key\n"
                + "状态：" + status + "\n\n"
                + "借用通道，分析结果可能不准确，"
                + "仅供参考。");
        body.setTextSize(13.5f);
        body.setTextColor(L_BODY);
        body.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams bodyLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = dp(10);
        body.setLayoutParams(bodyLp);
        box.addView(body);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        LinearLayout.LayoutParams rowLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(14);
        row.setLayoutParams(rowLp);
        TextView ok = buildWhitePillButton("知道了",
                PILL_TEAL);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
            }
        });
        row.addView(ok);
        box.addView(row);
        dlg.setContentView(box);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(
                            Color.TRANSPARENT));
            dlg.getWindow().setLayout(
                    (int) (getResources().getDisplayMetrics()
                            .widthPixels * 0.92),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dlg.show();
    }

    /** v1202: 「记忆与提示词」二级入口行（预览形
     * 态：白卡大圆角、标题+副文、状态标、›）。
     * mode 非空进 XinyuEnhActivity 对应块，空进
     * target 原页（旧功能去向不变）。 */
    private View buildMemEntryRow(String title,
            String sub, String badge,
            final String mode,
            final Class<?> target) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(rounded(Color.WHITE, dp(14)));
        row.setPadding(dp(14), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams rlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        row.setLayoutParams(rlp);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15);
        t.setTextColor(Color.rgb(22, 34, 46));
        t.setTypeface(t.getTypeface(),
                android.graphics.Typeface.BOLD);
        col.addView(t);
        // A-1321: 副文案已删的行不建副文案行。
        if (sub != null && !sub.isEmpty()) {
            TextView s2 = new TextView(this);
            s2.setText(sub);
            s2.setTextSize(12.5f);
            s2.setTextColor(L_SUB);
            s2.setPadding(0, dp(2), dp(10), 0);
            col.addView(s2);
        }
        row.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (badge != null && !badge.isEmpty()) {
            TextView b = new TextView(this);
            b.setText(badge);
            b.setTextSize(11);
            b.setTextColor(Color.rgb(11, 126, 110));
            b.setTypeface(b.getTypeface(),
                    android.graphics.Typeface.BOLD);
            b.setPadding(dp(8), dp(2), dp(8), dp(2));
            b.setBackground(rounded(
                    Color.rgb(224, 243, 239), dp(999)));
            row.addView(b);
        }
        TextView chev = new TextView(this);
        chev.setText(" ›");
        chev.setTextSize(18);
        chev.setTextColor(Color.rgb(138, 153, 169));
        row.addView(chev);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this,
                        target);
                if (mode != null) {
                    i.putExtra("mode", mode);
                }
                startActivity(i);
            }
        });
        return row;
    }

    /** v1262: 「睡点」行（管家 › 心语页，开口时机
     * 组）——照页里现有入口行样式（buildMemEntryRow
     * 同款白底圆角卡：标题 15 粗＋副文案 12.5 灰＋
     * 右端 ›）。点行弹时间选择器（24 小时制，初始
     * 值 = 当前生效睡点），选完记手动值；手动设过
     * 才现「清除」小字，点一下清空调回自动学。副
     * 文案与徽标随值刷新（见 refreshBedtimeRow1262）。 */
    private View buildBedtimeRow1262() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(rounded(Color.WHITE, dp(14)));
        row.setPadding(dp(14), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams rlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        row.setLayoutParams(rlp);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText("睡点");
        t.setTextSize(15);
        t.setTextColor(Color.rgb(22, 34, 46));
        t.setTypeface(t.getTypeface(),
                android.graphics.Typeface.BOLD);
        col.addView(t);
        TextView s2 = new TextView(this);
        s2.setTextSize(12.5f);
        s2.setTextColor(L_SUB);
        s2.setPadding(0, dp(2), dp(10), 0);
        col.addView(s2);
        row.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView clear = new TextView(this);
        clear.setText("清除");
        clear.setTextSize(12);
        clear.setTextColor(Color.rgb(11, 126, 110));
        clear.setTypeface(clear.getTypeface(),
                android.graphics.Typeface.BOLD);
        clear.setPadding(dp(8), dp(2), dp(8), dp(2));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                BedtimeFile.clearManual(MainActivity.this);
                refreshBedtimeRow1262();
            }
        });
        row.addView(clear);
        TextView badge = new TextView(this);
        badge.setTextSize(11);
        badge.setTextColor(Color.rgb(11, 126, 110));
        badge.setTypeface(badge.getTypeface(),
                android.graphics.Typeface.BOLD);
        badge.setPadding(dp(8), dp(2), dp(8), dp(2));
        badge.setBackground(rounded(
                Color.rgb(224, 243, 239), dp(999)));
        row.addView(badge);
        TextView chev = new TextView(this);
        chev.setText(" ›");
        chev.setTextSize(18);
        chev.setTextColor(Color.rgb(138, 153, 169));
        row.addView(chev);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showBedtimePicker1262();
            }
        });
        bedtimeRowSub1262 = s2;
        bedtimeRowBadge1262 = badge;
        bedtimeRowClear1262 = clear;
        refreshBedtimeRow1262();
        return row;
    }

    /** v1262: 刷新睡点行副文案与徽标——当前生效值
     * （手动 xx:xx / 学到的 xx:xx / 暂设 21:30）
     * ＋来源注明；手动设过才显示「清除」。 */
    private void refreshBedtimeRow1262() {
        if (bedtimeRowSub1262 == null) {
            return;
        }
        try {
            android.content.SharedPreferences places =
                    getSharedPreferences("flymebobo_places",
                            MODE_PRIVATE);
            int bed = MorningReceiver.effectiveBedtimeMin(
                    this, places);
            int src = MorningReceiver.bedtimeSource(
                    this, places);
            String hhmm = MorningReceiver.hhmm(bed);
            if (src == 1) {
                bedtimeRowSub1262.setText("当前生效 "
                        + hhmm + " · 手动设定");
                bedtimeRowBadge1262.setText("手动");
            } else if (src == 2) {
                bedtimeRowSub1262.setText("当前生效 "
                        + hhmm + " · 已更新为学到的值");
                bedtimeRowBadge1262.setText("已学到");
            } else {
                bedtimeRowSub1262.setText("当前生效 "
                        + hhmm + " · 手动暂设，未学到");
                bedtimeRowBadge1262.setText("暂设");
            }
            if (bedtimeRowClear1262 != null) {
                bedtimeRowClear1262.setVisibility(
                        src == 1 ? View.VISIBLE
                                : View.GONE);
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1262: 睡点时间选择器（24 小时制）——初始值
     * 为当前生效睡点；选完记手动值、刷新行。 */
    private void showBedtimePicker1262() {
        try {
            android.content.SharedPreferences places =
                    getSharedPreferences("flymebobo_places",
                            MODE_PRIVATE);
            int cur = MorningReceiver.effectiveBedtimeMin(
                    this, places);
            android.app.TimePickerDialog dlg =
                    new android.app.TimePickerDialog(this,
                            new android.app.TimePickerDialog
                                    .OnTimeSetListener() {
                                @Override
                                public void onTimeSet(
                                        android.widget.TimePicker
                                                v,
                                        int h, int m) {
                                    BedtimeFile.setManual(
                                            MainActivity.this,
                                            h * 60 + m);
                                    refreshBedtimeRow1262();
                                }
                            }, cur / 60, cur % 60, true);
            dlg.setTitle("睡点");
            dlg.show();
        } catch (Throwable ignored) {
        }
    }

    /** v1202: 「记忆与提示词」分区卡（浅蓝灰底
     * #EDF2F8 + 分区标题，预览形态）。 */
    private LinearLayout buildMemSectionCard(
            String title, String sub) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(
                Color.rgb(251, 252, 253), dp(18)));
        card.setPadding(dp(12), dp(12), dp(12),
                dp(12));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        card.setLayoutParams(lp);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(14);
        t.setTextColor(Color.rgb(22, 34, 46));
        t.setTypeface(t.getTypeface(),
                android.graphics.Typeface.BOLD);
        card.addView(t);
        // A-1321: 副文案已删的卡不建副文案行。
        if (sub != null && !sub.isEmpty()) {
            TextView s2 = new TextView(this);
            s2.setText(sub);
            s2.setTextSize(12);
            s2.setTextColor(L_SUB);
            s2.setPadding(0, dp(2), 0, dp(2));
            card.addView(s2);
        }
        return card;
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

    // v912: 两通道指示灯与自动探测状态——灯状态 0
    // 未测/测中（暗灰过渡）、1 绿（连接成功）、2 红
    // （失败）；节流戳记进程内上次探测时刻（30 秒
    // 内不重复测同一通道）。v1023: 灯本体自两卡头
    // 迁进借道体检块（字段与探测逻辑不变）。
    private View aiLampSys;
    private View aiLampKey;
    private int aiLampSysState;
    private int aiLampKeyState;
    private long aiProbeSysAt;
    private long aiProbeKeyAt;
    private boolean aiKeyProbeRunning;

    // v960: 两个供血行的自动检测灯（与 v912 通道灯
    // 同款 10dp 圆点、共用 setAiLamp 上色）与检测节
    // 流戳。灯只显示 SupplyWitness 的被动见证结论：
    // 开关关（不适用）或未测=暗灰、对端报活=绿、开
    // 着但没报活=红。状态存字段（页面重建时恢复）。
    private View agentSupplyLamp;
    private View brainSupplyLamp;
    private int agentSupplyLampState;
    private int brainSupplyLampState;
    private long supplyProbeAt;

    // v1023: 借道体检（预览 borrow-health-preview
    // 定稿）——Ai 卡「AI 通道」组内的详情块 + 主页
    // 顶部摘要卡。两通道的灯自本版起从通道卡头搬进
    // 体检块（aiLampSys / aiLampKey 字段不变、绑的
    // 视图换成体检行里的灯）。详情行按序：0 借道 /
    // 1 自带 Key / 2 Agent 供血 / 3 机器人换供血 /
    // 4 证余量 / 5 上次唤醒 / 6 今日借道。
    private View healthBlockView;
    private final View[] healthDots = new View[8];
    private final TextView[] healthVals = new TextView[8];
    private final TextView[] healthSubs = new TextView[8];
    private TextView healthCheckBtn;
    private boolean healthCheckRunning;
    // 主页摘要卡：总点 + 四小点（借道/Key/Agent 供
    // 血/机器人换供血）+ 总评。
    private View healthSumTotalDot;
    private final View[] healthSumDots = new View[4];
    private TextView healthSumVerdict;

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
     * 等 ACTION_AICY_REPLY，上限 30 秒。
     * v912: 改自动探测——结果不弹 Toast，只经回调点
     * 通道卡指示灯（绿/红）+ FileLog 一行；不落盘、
     * 不改设置，aicyTestRunning 防重入。
     * v809: 不再先 PING 定生死——PONG 会被没客户
     * 端的短命进程 ok=false 抢答毒掉（深查实证），
     * 直接发真 ASK 探活，问本身就是探活；REPLY
     * 收到 err=no-client 同样不定案，在 30 秒窗
     * 口内继续等同 id 的真回包。状态行 ping 仅
     * 展示、不作门（见 pingAiAicyStatus）。 */
    private void probeAicyConnection(final Runnable onOk,
            final Runnable onFail) {
        if (aicyTestRunning) {
            return;
        }
        aicyTestRunning = true;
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
                        finishAicyProbe(phase, me, true,
                                "Aicy test ok ms=" + ms,
                                onOk, onFail);
                    } else {
                        String e = err == null ? "未知错误" : err;
                        finishAicyProbe(phase, me, false,
                                "Aicy test fail " + e,
                                onOk, onFail);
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
            finishAicyProbe(phase, receiver, false,
                    "Aicy test fail send-ask " + t,
                    onOk, onFail);
            return;
        }
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (phase[0] == 0) {
                    finishAicyProbe(phase, receiver, false,
                            sawNoClient[0]
                                    ? "Aicy test fail only-no-client"
                                    : "Aicy test fail ask-timeout",
                            onOk, onFail);
                }
            }
        }, 30000);
    }

    /** v912: 系统 AI 探测收尾——注销接收器、打日志、
     * 按结果回调点灯（只执行一次）。 */
    private void finishAicyProbe(int[] phase,
            android.content.BroadcastReceiver receiver,
            boolean ok, String log, Runnable onOk,
            Runnable onFail) {
        if (phase[0] == 2) {
            return;
        }
        phase[0] = 2;
        FileLog.i(log);
        // v1023: 借道探测结果落 flymebobo_ai（体检
        // 块/主页摘要卡的灯与「最近失败」在页面重建
        // 后靠它恢复，不再只活在进程字段里）。
        try {
            String code = "";
            if (!ok && log != null
                    && log.startsWith("Aicy test fail ")) {
                code = BorrowHealth.mapErr(
                        log.substring("Aicy test fail "
                                .length()));
            }
            getSharedPreferences("flymebobo_ai",
                    MODE_PRIVATE).edit()
                    .putLong("borrowProbeAt",
                            System.currentTimeMillis())
                    .putBoolean("borrowProbeOk", ok)
                    .putString("borrowProbeCode", code)
                    .apply();
        } catch (Throwable ignored) {
        }
        try {
            unregisterReceiver(receiver);
        } catch (Throwable ignored) {
        }
        if (aicyTestReceiver == receiver) {
            aicyTestReceiver = null;
        }
        aicyTestRunning = false;
        if (ok) {
            onOk.run();
        } else {
            onFail.run();
        }
    }

    /** v912: 通道指示灯上色——state：0 未测/测中
     * （暗灰过渡，近乎不亮）、1 绿（连接成功）、
     * 2 红（失败）。灯本体 v1023 起在借道体检块的
     * 借道/Key 两行里（buildHealthBlock 绑定）。 */
    private void setAiLamp(View lamp, int state) {
        if (lamp == null) {
            return;
        }
        android.graphics.drawable.GradientDrawable g =
                new android.graphics.drawable
                        .GradientDrawable();
        g.setShape(android.graphics.drawable
                .GradientDrawable.OVAL);
        g.setColor(state == 1 ? Color.rgb(34, 197, 94)
                : state == 2 ? Color.rgb(239, 68, 68)
                        : Color.rgb(100, 116, 139));
        lamp.setBackground(g);
    }

    /** v912: 自动探测编排（wei 定：不要文字钮，展开
     * 即测、结果只点灯）。触发点：Ai 卡展开、AI 通
     * 道组展开、切换通道（均走节流）、保存 Key 后
     * （forceByok 强制重测 BYOK——Key 刚改，旧结果
     * 不作数）。节流口径：同一通道进程内 30 秒不重
     * 复测；测中防重入（系统侧 aicyTestRunning、
     * BYOK 侧 aiKeyProbeRunning）。两通道各测各的、
     * 结果只落各自的灯（一绿一灰/一红互不影响）。
     * BYOK 探测读已存配置（接口地址 + 解密 Key +
     * 摘要模型）。 */
    private void maybeAutoProbeAi(boolean forceByok) {
        // v1239: AI 总开关关着不探活——不发请求、不走
        // 借道、也不消费（总览构建与「检测一下」都走这）。
        if (!isOn("aiEnabled")) {
            return;
        }
        long now = System.currentTimeMillis();
        if (!aicyTestRunning
                && now - aiProbeSysAt >= 30000) {
            aiProbeSysAt = now;
            aiLampSysState = 0;
            setAiLamp(aiLampSys, 0);
            probeAicyConnection(new Runnable() {
                @Override
                public void run() {
                    aiLampSysState = 1;
                    setAiLamp(aiLampSys, 1);
                    refreshHealthViews();
                }
            }, new Runnable() {
                @Override
                public void run() {
                    aiLampSysState = 2;
                    setAiLamp(aiLampSys, 2);
                    refreshHealthViews();
                }
            });
        }
        if (!aiKeyProbeRunning && (forceByok
                || now - aiProbeKeyAt >= 30000)) {
            aiProbeKeyAt = now;
            aiLampKeyState = 0;
            setAiLamp(aiLampKey, 0);
            android.content.SharedPreferences p =
                    getSharedPreferences("flymebobo_ai",
                            MODE_PRIVATE);
            probeAiConnection(
                    p.getString("aiBase", ""),
                    AiKey.decrypt(p.getString("aiKey", "")),
                    p.getString("aiModel", ""),
                    new Runnable() {
                        @Override
                        public void run() {
                            aiLampKeyState = 1;
                            setAiLamp(aiLampKey, 1);
                            refreshHealthViews();
                        }
                    }, new Runnable() {
                        @Override
                        public void run() {
                            aiLampKeyState = 2;
                            setAiLamp(aiLampKey, 2);
                            refreshHealthViews();
                        }
                    });
        }
    }

    // ================= v1023 借道体检 =================

    private static final int HV_OK = Color.rgb(13, 159, 138);
    private static final int HV_WARN = Color.rgb(217, 119, 6);
    private static final int HV_BAD = Color.rgb(220, 38, 38);
    private static final int HV_DIM = Color.rgb(100, 116, 139);

    /** 体检点上色（与 setAiLamp 分工：两通道灯仍走
     *  setAiLamp，本法给供血点/证点/主页摘要点用）：
     *  0 灰 / 1 青绿 / 2 橙 / 3 红。 */
    private void setHealthDot(View v, int state) {
        if (v == null) {
            return;
        }
        android.graphics.drawable.GradientDrawable g =
                new android.graphics.drawable
                        .GradientDrawable();
        g.setShape(android.graphics.drawable
                .GradientDrawable.OVAL);
        g.setColor(state == 1 ? HV_OK
                : state == 2 ? Color.rgb(245, 158, 11)
                        : state == 3 ? HV_BAD
                                : Color.rgb(203, 213, 225));
        v.setBackground(g);
    }

    /** v1205: 总览卡青绿底上的体检状态点（亮色
     * 版：好=亮青绿、警告=亮琥珀、坏=亮红、未
     * 知=半透明白）。 */
    private void setHealthDotOnTeal(View v, int state) {
        if (v == null) {
            return;
        }
        android.graphics.drawable.GradientDrawable g =
                new android.graphics.drawable
                        .GradientDrawable();
        g.setShape(android.graphics.drawable
                .GradientDrawable.OVAL);
        g.setColor(state == 1
                ? Color.rgb(124, 242, 216)
                : state == 2 ? Color.rgb(252, 211, 77)
                        : state == 3
                                ? Color.rgb(252, 165, 165)
                                : Color.argb(115, 255,
                                        255, 255));
        v.setBackground(g);
    }

    private void setHealthVal(int idx, String text,
            int color) {
        if (healthVals[idx] != null) {
            healthVals[idx].setText(text);
            healthVals[idx].setTextColor(color);
        }
    }

    private void setHealthSub(int idx, String text) {
        if (healthSubs[idx] != null) {
            healthSubs[idx].setText(text);
        }
    }

    /** v1153: 时刻是否落在今天（音色借道行「今日
     *  用过」判定用，与 fmtHealthClock 同日历口径）。 */
    private static boolean isTodayMs(long ms) {
        if (ms <= 0) {
            return false;
        }
        java.util.Calendar c = java.util.Calendar
                .getInstance();
        c.setTimeInMillis(ms);
        java.util.Calendar n = java.util.Calendar
                .getInstance();
        return c.get(java.util.Calendar.YEAR)
                == n.get(java.util.Calendar.YEAR)
                && c.get(java.util.Calendar.DAY_OF_YEAR)
                        == n.get(java.util.Calendar
                                .DAY_OF_YEAR);
    }

    /** 时刻显示：今天只给 HH:mm，往日带 M/d。 */
    private static String fmtHealthClock(long ms) {
        java.util.Date d = new java.util.Date(ms);
        String hm = new java.text.SimpleDateFormat(
                "HH:mm", java.util.Locale.ROOT).format(d);
        java.util.Calendar c = java.util.Calendar
                .getInstance();
        c.setTimeInMillis(ms);
        java.util.Calendar n = java.util.Calendar
                .getInstance();
        if (c.get(java.util.Calendar.YEAR)
                == n.get(java.util.Calendar.YEAR)
                && c.get(java.util.Calendar.DAY_OF_YEAR)
                        == n.get(java.util.Calendar
                                .DAY_OF_YEAR)) {
            return hm;
        }
        return new java.text.SimpleDateFormat(
                "M/d HH:mm", java.util.Locale.ROOT)
                .format(d);
    }

    private static String trimHealth(String s, int max) {
        if (s == null) {
            return "";
        }
        String t = s.replaceAll("\\s+", " ").trim();
        return t.length() > max
                ? t.substring(0, max) + "…" : t;
    }

    /** 模型名展示：去掉 models/ 前缀、过长截断。 */
    private static String shortModelName(String m) {
        if (m == null) {
            return "";
        }
        String t = m.trim();
        if (t.startsWith("models/")) {
            t = t.substring("models/".length());
        }
        return trimHealth(t, 30);
    }

    /** 借道失败原因码 -> 人话（预览口径：为什么 +
     *  接下来会怎样）。 */
    private static String humanBorrowFail(String code,
            String detail) {
        if (BorrowHealth.CODE_NOTOKEN.equals(code)) {
            // v1174: 没拿到证 ≠ 证过期——本机证副
            // 本不在位、请求根本没发出去；文案不
            // 许出现「过期」字样（与下方真过期可
            // 辨）。
            return "这次没拿到证（本机证副本不在"
                    + "位），等下次唤醒 Aicy 时同步"
                    + "过来；这期间自动走自带 Key，"
                    + "不耽误用。";
        }
        if (BorrowHealth.CODE_TOKEN.equals(code)) {
            return "证过期，已自动清，等下次唤醒续证。"
                    + "这期间的 AI 功能自动走自带 Key，"
                    + "不耽误用。";
        }
        if (BorrowHealth.CODE_ACCOUNT.equals(code)) {
            return "Flyme 账号还没就绪，打开一次 Aicy "
                    + "再试。";
        }
        if (BorrowHealth.CODE_NOCLIENT.equals(code)) {
            return "Aicy 还没准备好（客户端未就绪），"
                    + "打开一次 Aicy 再试。";
        }
        if (BorrowHealth.CODE_WAKE.equals(code)) {
            return "Aicy 没能唤醒起来，这次先回退了。";
        }
        if (BorrowHealth.CODE_DNS.equals(code)) {
            return "网络解析失败（域名解析不出来），"
                    + "检查网络或分流工具的设置。";
        }
        if (BorrowHealth.CODE_TIMEOUT.equals(code)) {
            return "借道超时，已自动回退。";
        }
        if (BorrowHealth.CODE_QUOTA.equals(code)) {
            return "今日免费额度已用完，明天恢复；"
                    + "这期间自动走自带 Key。";
        }
        if (BorrowHealth.CODE_ANCHOR.equals(code)) {
            return "借道组件对不上（Aicy 可能刚更新），"
                    + "先走自带 Key，等适配跟上。";
        }
        String d = trimHealth(detail, 48);
        if (BorrowHealth.CODE_HTTP.equals(code)) {
            return "借道请求失败" + (d.isEmpty() ? "。"
                    : "：" + d);
        }
        return "借道失败" + (d.isEmpty() ? "。"
                : "：" + d);
    }

    /** v1242: 借道失败码 -> 解决方法（按实际失败
     *  原因给，与 humanBorrowFail 的原因配对写进
     *  体检总卡出事行的副文案）。 */
    private static String borrowFix(String code,
            String detail) {
        if (BorrowHealth.CODE_NOTOKEN.equals(code)) {
            return "等下次唤醒 Aicy 时自动同步过来；"
                    + "这期间自动走自带 Key，不耽误用。";
        }
        if (BorrowHealth.CODE_TOKEN.equals(code)) {
            return "等下次唤醒 Aicy 时自动续证；这期"
                    + "间自动走自带 Key，不耽误用。";
        }
        if (BorrowHealth.CODE_ACCOUNT.equals(code)) {
            return "先打开一次超级 Aicy，等 Flyme "
                    + "账号就绪后再试。";
        }
        if (BorrowHealth.CODE_NOCLIENT.equals(code)) {
            return "先打开一次超级 Aicy，再点"
                    + "「立即体检」。";
        }
        if (BorrowHealth.CODE_WAKE.equals(code)) {
            return "点「立即体检」重试；不行就先打"
                    + "开一次超级 Aicy。";
        }
        if (BorrowHealth.CODE_DNS.equals(code)) {
            return "检查网络连接，或检查分流 / 代理"
                    + "工具的设置。";
        }
        if (BorrowHealth.CODE_TIMEOUT.equals(code)) {
            return "点「立即体检」重试；网络差时等"
                    + "网络恢复。";
        }
        if (BorrowHealth.CODE_QUOTA.equals(code)) {
            return "今日免费额度已用完，明天恢复；"
                    + "这期间自动走自带 Key，或换通道"
                    + "走付费。";
        }
        if (BorrowHealth.CODE_ANCHOR.equals(code)) {
            return "等适配跟上；先走自带 Key。";
        }
        return "点「立即体检」重试；还不行就先打开"
                + "一次超级 Aicy。";
    }

    /** v1242: 副文案失败尾巴——有原因才接「失败原
     *  因 / 解决方法」两行，否则空串。 */
    private static String failSubTail(String reason,
            String fix) {
        if (reason == null || reason.isEmpty()) {
            return "";
        }
        String f = fix == null ? "" : fix;
        return "\n失败原因：" + reason
                + "\n解决方法：" + f;
    }

    /** Key 测试原始 err -> 人话（HTTP 码优先）。 */
    private static String humanKeyErr(String err) {
        if (err == null || err.trim().isEmpty()) {
            return "未知错误";
        }
        String e = err.trim();
        if (e.contains("HTTP 401")
                || e.contains("HTTP 403")) {
            return "密钥不对或无权限";
        }
        if (e.contains("HTTP 429")) {
            return "额度不足或被限流";
        }
        if (e.contains("HTTP 404")) {
            return "模型不存在或接口地址不对";
        }
        if (e.startsWith("HTTP")) {
            return trimHealth(e, 44);
        }
        if (e.contains("UnknownHost")) {
            return "网络不通（域名解析失败）";
        }
        if (e.contains("timeout") || e.contains("Timeout")
                || e.contains("timed out")) {
            return "连接超时";
        }
        return trimHealth(e, 44);
    }

    /** 体检详情一行：左名+副文案、右点+值；引用存
     *  healthDots/Vals/Subs[idx]。 */
    private View buildHealthRow(int idx, String name) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(2), dp(11), dp(2), dp(11));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        TextView nm = new TextView(this);
        nm.setText(name);
        nm.setTextSize(14.5f);
        nm.setTextColor(L_INK);
        nm.setTypeface(nm.getTypeface(),
                android.graphics.Typeface.BOLD);
        texts.addView(nm);
        TextView sb = new TextView(this);
        sb.setTextSize(11.5f);
        sb.setTextColor(L_SUB);
        LinearLayout.LayoutParams sbLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.topMargin = dp(1);
        sb.setLayoutParams(sbLp);
        texts.addView(sb);
        row.addView(texts);
        View dot = new View(this);
        LinearLayout.LayoutParams dotLp =
                new LinearLayout.LayoutParams(dp(9), dp(9));
        dotLp.rightMargin = dp(7);
        dot.setLayoutParams(dotLp);
        setHealthDot(dot, 0);
        row.addView(dot);
        TextView val = new TextView(this);
        val.setTextSize(14);
        val.setTypeface(val.getTypeface(),
                android.graphics.Typeface.BOLD);
        val.setTextColor(L_INK);
        row.addView(val);
        healthDots[idx] = dot;
        healthVals[idx] = val;
        healthSubs[idx] = sb;
        return row;
    }

    /** 体检详情块本体（Ai 卡「AI 通道」组内、两张
     *  通道卡之后）：小节标 + 四行状态 + 证/唤醒/今
     *  日三行 + 失败原因框 + 立即体检钮。两通道的
     *  灯在此绑定（aiLampSys/aiLampKey 自卡头迁
     *  来），页面重建时按 prefs 里上次探测结果恢复
     *  灯态。 */
    private void buildHealthBlock() {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        healthBlockView = block;
        block.addView(hairline());
        TextView label = new TextView(this);
        label.setText("借道体检");
        label.setTextSize(13);
        label.setTextColor(L_SUB);
        label.setPadding(dp(2), dp(10), dp(2), dp(2));
        block.addView(label);
        // v1242: 体检整列合成一张总卡（wei 定，super-
        // sede「一项一张卡」）——白卡 + 细线描边 +
        // 16 圆角（通道卡同款），八行在卡内以发丝
        // 线分隔；失败原因 + 解决方法写进同一张卡
        // 里（出事行的副文案，见 refreshHealth-
        // ViewsInner）。
        LinearLayout healthCard = new LinearLayout(this);
        healthCard.setOrientation(LinearLayout.VERTICAL);
        healthCard.setPadding(dp(12), dp(4),
                dp(12), dp(6));
        android.graphics.drawable.GradientDrawable
                healthCardBg = new android.graphics.drawable
                        .GradientDrawable();
        healthCardBg.setColor(Color.WHITE);
        healthCardBg.setStroke(dp(1), L_LINE);
        healthCardBg.setCornerRadius(dp(16));
        healthCard.setBackground(healthCardBg);
        LinearLayout.LayoutParams healthCardLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        healthCardLp.topMargin = dp(6);
        healthCard.setLayoutParams(healthCardLp);
        String[] names = {"借道连接", "自带 Key",
                "Agent 供血", "机器人换供血", "证余量",
                "上次唤醒 Aicy", "今日借道"};
        for (int i = 0; i < names.length; i++) {
            if (i > 0) {
                healthCard.addView(hairline());
            }
            healthCard.addView(buildHealthRow(i, names[i]));
            if (i == 0) {
                // v1153: 音色借道行（wei 指缺项）——
                // 语音借道腿自己的连接状态行，紧贴借
                // 道连接行下方、同列同式；占第 8 槽
                // （idx 7），状态由 v1152 语音分账驱
                // 动（refreshHealthViewsInner 详情行
                // 7），只加显示、不改判定与落账。
                healthCard.addView(hairline());
                healthCard.addView(buildHealthRow(7,
                        "音色借道"));
            }
        }
        block.addView(healthCard);
        // 两通道灯绑定到体检行（0=借道、1=Key），并
        // 按上次探测记录恢复灯态（进程字段为 0 时）。
        aiLampSys = healthDots[0];
        aiLampKey = healthDots[1];
        try {
            android.content.SharedPreferences aiP =
                    getSharedPreferences("flymebobo_ai",
                            MODE_PRIVATE);
            if (aiLampSysState == 0
                    && aiP.getLong("borrowProbeAt", 0) > 0) {
                aiLampSysState = aiP.getBoolean(
                        "borrowProbeOk", false) ? 1 : 2;
            }
            if (aiLampKeyState == 0
                    && aiP.getLong("keyTestAt", 0) > 0
                    && !"empty-config".equals(aiP.getString(
                            "keyTestErr", ""))) {
                aiLampKeyState = aiP.getBoolean(
                        "keyTestOk", false) ? 1 : 2;
            }
        } catch (Throwable ignored) {
        }
        setAiLamp(aiLampSys, aiLampSysState);
        setAiLamp(aiLampKey, aiLampKeyState);
        // v1242: 独立失败原因框已撤——原因 + 解决方
        // 法改写进总卡里出事行的副文案（见
        // refreshHealthViewsInner）；框的「最近一次
        // 失败：无」常驻文案随之取消，无失败时卡
        // 里只剩各行状态。
        block.addView(hairline());
        healthCheckBtn = new TextView(this);
        healthCheckBtn.setText("立即体检");
        healthCheckBtn.setTextSize(14.5f);
        healthCheckBtn.setTextColor(PILL_TEAL);
        healthCheckBtn.setTypeface(
                healthCheckBtn.getTypeface(),
                android.graphics.Typeface.BOLD);
        healthCheckBtn.setGravity(Gravity.CENTER);
        healthCheckBtn.setPadding(0, dp(15), 0, dp(13));
        healthCheckBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        runHealthCheckNow();
                    }
                });
        block.addView(healthCheckBtn);
        // v1061: 借道异常主动提醒两开关（预览定稿：
        // 与体检同组）——总开关默认开：证临期/过期、
        // 借道断开、连续失败时呼吸灯琥珀双闪 + 面板
        // 顶部告知条；「夜间也闪灯」默认关：关时
        // 23:00–7:00 只留条不闪灯。评估在
        // BorrowAlert（只读体检账），显示在
        // BubbleWindow。
        block.addView(hairline());
        View borrowAlertRow = buildSubSwitch(new Feature(
                "borrowAlert", "借道异常主动提醒",
                null,
                "", Color.rgb(37, 99, 235), "醒", true,
                null));
        block.addView(borrowAlertRow);
        block.addView(hairline());
        View borrowAlertNightRow = buildSubSwitch(
                new Feature(
                "borrowAlertNight", "夜间也闪灯",
                "默认关：夜里 23:00–7:00 只留告知条、"
                        + "不闪灯；开了夜间照常闪",
                "", Color.rgb(37, 99, 235), "夜", false,
                null));
        block.addView(borrowAlertNightRow);
        aiChannelFoldBlock.addView(block);
        lightAiSubViews.put("aiHealthBlock", block);
    }

    /** 供血行（idx 2/3）刷新：关=灰未开启；开=绿，
     *  借道坏时转红并注「受借道影响」。 */
    private void paintSupplyHealthRow(int idx,
            boolean on, boolean borrowBad,
            String modeTxt, long lastAt,
            String timeLabel, String affectTxt) {
        if (healthVals[idx] == null) {
            return;
        }
        if (!on) {
            setHealthDot(healthDots[idx], 0);
            setHealthVal(idx, "未开启", HV_DIM);
            setHealthSub(idx, "未开启");
            return;
        }
        setHealthDot(healthDots[idx],
                borrowBad ? 3 : 1);
        setHealthVal(idx, "已开启",
                borrowBad ? HV_BAD : HV_OK);
        StringBuilder sb = new StringBuilder("已开启");
        if (modeTxt != null) {
            sb.append(" · ").append(modeTxt);
        }
        if (borrowBad) {
            sb.append(" · 受借道影响：")
                    .append(affectTxt);
            // v1242: 供血行的失败根子在借道，解决
            // 方法指回总卡内的「借道连接」行。
            sb.append("\n解决方法：先修好借道连接"
                    + "（见上方「借道连接」行）。");
        } else if (lastAt > 0) {
            sb.append(" · ").append(timeLabel)
                    .append(fmtHealthClock(lastAt));
        } else {
            sb.append(" · 暂无记录");
        }
        setHealthSub(idx, sb.toString());
    }

    /** 体检刷新总口：只读现成状态（体检簿文件 /
     *  BizTokenStore / PowerStats / prefs），重画详
     *  情块与主页摘要卡，绝不发请求。所有调用点
     *  （展开、回前台、探测回调）共用。 */
    private void refreshHealthViews() {
        try {
            refreshHealthViewsInner();
        } catch (Throwable ignored) {
        }
        refreshOverviewChannelStatus();
    }

    private void refreshHealthViewsInner() {
        long now = System.currentTimeMillis();
        BorrowHealth h = BorrowHealth.read(this);
        android.content.SharedPreferences aiP =
                getSharedPreferences("flymebobo_ai",
                        MODE_PRIVATE);
        // ---- 证余量 ----
        // v1024: 优先读体检簿 tokenExp（NS 在语音
        // 证推送/换证成功点记下的 exp）——证本体
        // 存 Aicy 侧，本进程 BizTokenStore 常读不
        // 到（wei 真机：借道连着却显「暂无存
        // 证」）；簿里没有才回落 BizTokenStore。
        String[] tk = BizTokenStore.load(this);
        boolean tokenKnown = false;
        boolean tokenExpired = false;
        long tokenDaysLeft = -1;
        if (h.tokenExp > 0) {
            long margin = h.tokenExp - now / 1000;
            tokenKnown = true;
            if (margin < 0) {
                tokenExpired = true;
            } else {
                tokenDaysLeft = margin / 86400;
            }
        } else if (tk != null) {
            try {
                long exp = Long.parseLong(tk[1].trim());
                long margin = BizTokenStore.marginSec(
                        exp, now / 1000);
                if (margin != Long.MAX_VALUE) {
                    tokenKnown = true;
                    if (margin < 0) {
                        tokenExpired = true;
                    } else {
                        tokenDaysLeft = margin / 86400;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        boolean tokenWarn = tokenKnown && !tokenExpired
                && tokenDaysLeft < 3;
        boolean borrowBad = aiLampSysState == 2
                || tokenExpired;
        // ---- 自带 Key 状态 ----
        String keyPlain = AiKey.decrypt(
                aiP.getString("aiKey", ""));
        String base = aiP.getString("aiBase", "");
        String model = aiP.getString("aiModel", "");
        boolean keyConfigured = keyPlain != null
                && !keyPlain.trim().isEmpty()
                && base != null && !base.trim().isEmpty()
                && model != null && !model.trim().isEmpty();
        long keyTestAt = aiP.getLong("keyTestAt", 0);
        boolean keyTestOk = aiP.getBoolean(
                "keyTestOk", false);
        long keyTestMs = aiP.getLong("keyTestMs", 0);
        String keyTestErr = aiP.getString(
                "keyTestErr", "");
        boolean keyRecorded = keyTestAt > 0
                && !"empty-config".equals(keyTestErr);
        boolean keyOk = keyConfigured && keyRecorded
                && keyTestOk;
        boolean keyBad = keyConfigured && keyRecorded
                && !keyTestOk;
        boolean keyActive = MultiApi.anyPaid(this)
                || (borrowBad && keyConfigured);
        // ---- 详情行 0：借道 ----
        // v1242: 失败时原因 + 解决方法写进本行副文
        // 案（总卡内，不另开框）：原因取最近一次
        // 文本借道失败码（无码但灯红/证过期时按
        // 实际状态给），解决按码给。
        boolean hasTextFail = h.lastFailAt > 0
                && h.lastFailCode != null
                && !h.lastFailCode.isEmpty();
        String borrowReason = null;
        String borrowFixTxt = null;
        if (hasTextFail) {
            borrowReason = humanBorrowFail(
                    h.lastFailCode, h.lastFailDetail);
            borrowFixTxt = borrowFix(h.lastFailCode,
                    h.lastFailDetail);
        } else if (tokenExpired) {
            borrowReason = humanBorrowFail(
                    BorrowHealth.CODE_TOKEN, "");
            borrowFixTxt = borrowFix(
                    BorrowHealth.CODE_TOKEN, "");
        }
        if (healthVals[0] != null) {
            // v1201: 付费优先时借道是回退腿、仍启
            // 用，体检照常报连接状态（原 byok「未
            // 启用」站下口径退役）。
            if (aiLampSysState == 1) {
                setHealthVal(0, "已连接", HV_OK);
                setHealthSub(0, "超级 Aicy 已连接"
                        + failSubTail(borrowReason,
                                borrowFixTxt));
            } else if (aiLampSysState == 2) {
                setHealthVal(0, "未连接", HV_BAD);
                if (borrowReason == null) {
                    borrowReason = "借道未连接，打开一次 "
                            + "Aicy 或点立即体检再试。";
                    borrowFixTxt = "先打开一次超级 Aicy，"
                            + "或点「立即体检」再试。";
                }
                setHealthSub(0, "超级 Aicy 未连接"
                        + failSubTail(borrowReason,
                                borrowFixTxt));
            } else {
                setHealthVal(0, "未检测", HV_DIM);
                setHealthSub(0, "展开通道组时自动检测"
                        + failSubTail(borrowReason,
                                borrowFixTxt));
            }
        }
        // ---- 详情行 7：音色借道（v1153 新增） ----
        // 状态只读 v1152 语音分账推导：今日用过
        // （计数或最近成败落在今天）→ 最近一次结
        // 果定色：成功在后 = 已连接·绿；失败在后
        // = 异常·红、副行标最近失败原因；今日完
        // 全没用过 = 灰字「今日暂无语音借道记
        // 录」。只显示，不改判定与落账口径。
        if (healthVals[7] != null) {
            boolean ttsUsedToday = h.todayTtsOk()
                    + h.todayTtsFail() > 0
                    || isTodayMs(h.lastTtsOkAt)
                    || isTodayMs(h.lastTtsFailAt);
            if (!ttsUsedToday) {
                setHealthDot(healthDots[7], 0);
                setHealthVal(7, "暂无记录", HV_DIM);
                setHealthSub(7, "今日暂无语音借道记录");
            } else if (h.lastTtsFailAt
                    > h.lastTtsOkAt) {
                setHealthDot(healthDots[7], 3);
                setHealthVal(7, "异常", HV_BAD);
                // v1242: 失败原因 + 解决方法写进本
                // 行（总卡内）。
                setHealthSub(7, "最近失败 "
                        + fmtHealthClock(h.lastTtsFailAt)
                        + failSubTail(
                                humanBorrowFail(
                                        h.lastTtsFailCode,
                                        h.lastTtsFailDetail),
                                borrowFix(
                                        h.lastTtsFailCode,
                                        h.lastTtsFailDetail)));
            } else {
                setHealthDot(healthDots[7], 1);
                setHealthVal(7, "已连接", HV_OK);
                setHealthSub(7, "最近成功 "
                        + fmtHealthClock(h.lastTtsOkAt));
            }
        }
        // ---- 详情行 1：自带 Key ----
        if (healthVals[1] != null) {
            if (!keyConfigured) {
                setHealthDot(healthDots[1], 0);
                setHealthVal(1, "未配置", HV_DIM);
                setHealthSub(1,
                        "在上方自带 Key 卡里填好后可用");
            } else {
                if (keyOk) {
                    setHealthVal(1, "已连通", HV_OK);
                } else if (keyBad) {
                    setHealthVal(1, "未连通", HV_BAD);
                } else {
                    setHealthVal(1, "未测试", HV_DIM);
                }
                StringBuilder sb = new StringBuilder();
                if (keyActive) {
                    sb.append("当前走这条 · ");
                }
                sb.append("模型 ")
                        .append(shortModelName(model));
                if (keyBad) {
                    // v1242: Key 错也按失败原因 + 解
                    // 决方法写进本行（总卡内）。
                    sb.append(failSubTail(
                            humanKeyErr(keyTestErr),
                            "检查 Key、接口地址与模型是否"
                                    + "填对，改好后点「立即体检」"
                                    + "重测；也可以换一张通道卡。"));
                } else if (keyRecorded) {
                    sb.append(" · 上次测试 ")
                            .append(keyTestMs)
                            .append("ms");
                }
                setHealthSub(1, sb.toString());
            }
        }
        // ---- 详情行 2/3：供血 ----
        boolean agentOn = isOn("agentSwap");
        boolean brainOn = isOn("robotBrainSwap");
        String modeTxt = "key".equals(
                prefs.getString("agentSwapMode", "free"))
                        ? "自费档" : "免费档";
        String affectTxt = tokenExpired
                ? "证已过期" : "借道未连接";
        paintSupplyHealthRow(2, agentOn, borrowBad,
                modeTxt, h.swapRunAt, "最近供血成功 ",
                affectTxt);
        paintSupplyHealthRow(3, brainOn, borrowBad,
                null, h.brainRunAt, "最近动脑 ",
                affectTxt);
        // ---- 详情行 4：证余量 ----
        if (healthVals[4] != null) {
            setHealthSub(4, "BizToken，到期自动续");
            if (tk == null && h.tokenExp <= 0) {
                setHealthVal(4, "暂无存证", HV_DIM);
                healthDots[4].setVisibility(View.GONE);
            } else if (!tokenKnown) {
                setHealthVal(4, "长期有效", L_INK);
                healthDots[4].setVisibility(View.GONE);
            } else if (tokenExpired) {
                setHealthVal(4, "已过期", HV_BAD);
                healthDots[4].setVisibility(View.GONE);
                // v1242: 证过期原因 + 解决方法写进
                // 本行（总卡内）。
                setHealthSub(4, "BizToken，到期自动续"
                        + failSubTail(
                                humanBorrowFail(
                                        BorrowHealth.CODE_TOKEN,
                                        ""),
                                borrowFix(
                                        BorrowHealth.CODE_TOKEN,
                                        "")));
            } else if (tokenWarn) {
                setHealthVal(4, tokenDaysLeft <= 0
                        ? "还剩不到 1 天"
                        : "还剩 " + tokenDaysLeft + " 天",
                        HV_WARN);
                healthDots[4].setVisibility(
                        View.VISIBLE);
                setHealthDot(healthDots[4], 2);
                // v1242: 临期提醒原在独立失败框里，
                // 框撤后改写进本行（总卡内）。
                setHealthSub(4, "BizToken，到期自动续\n"
                        + "提醒：证还剩 "
                        + (tokenDaysLeft <= 0
                                ? "不到 1" : tokenDaysLeft)
                        + " 天（不足 3 天变橙）。借道侧"
                        + "会在临期时顺手续证，一般不用"
                        + "管；真过期了会自动清证、下次"
                        + "唤醒时重新换。");
            } else {
                setHealthVal(4,
                        "还剩 " + tokenDaysLeft + " 天",
                        L_INK);
                healthDots[4].setVisibility(View.GONE);
            }
        }
        // ---- 详情行 5：上次唤醒 ----
        if (healthVals[5] != null) {
            setHealthSub(5, "借道前无脸唤醒");
            healthDots[5].setVisibility(View.GONE);
            if (h.wakeAt <= 0) {
                // v1024: 体检簿还没正式记录时，回
                // 落读唤醒门的共享落戳（任一侧真敲
                // 过门都留戳）——只显时间，成败未知
                // 不带成败字样；有正式记录后以记录
                // 为准（走下面两支）。
                long stampMs = 0;
                try {
                    stampMs = AicyWakeGate
                            .lastSharedWakeMs();
                } catch (Throwable ignored) {
                }
                if (stampMs > 0) {
                    setHealthVal(5,
                            fmtHealthClock(stampMs),
                            L_INK);
                } else {
                    setHealthVal(5, "暂无记录", HV_DIM);
                }
            } else if (h.wakeOk) {
                setHealthVal(5, fmtHealthClock(h.wakeAt)
                        + " · 成功", L_INK);
            } else {
                setHealthVal(5, fmtHealthClock(h.wakeAt)
                        + " · 失败", HV_BAD);
                // v1242: 唤醒失败的原因 + 解决方法
                // 写进本行（总卡内）。
                setHealthSub(5, "借道前无脸唤醒"
                        + failSubTail("上次唤醒 Aicy 失败",
                                "点「立即体检」重试；不行就"
                                        + "先打开一次超级 Aicy。"));
            }
        }
        // ---- 详情行 6：今日借道 ----
        if (healthVals[6] != null) {
            healthDots[6].setVisibility(View.GONE);
            // v1152: 总数含语音合成（Aicy 音色借道
            // 纳入借道体系），成败在副行按类别拆分
            // 打明（文本 / 语音分类；v1153 改各占
            // 一行，见下）。
            long txtOk = h.todayOk();
            long txtFail = h.todayFail();
            long ttsOk = h.todayTtsOk();
            long ttsFail = h.todayTtsFail();
            // v1153: 分类拆分改两行（文本一行、语
            // 音一行）——旧的一整行在窄屏自动换行
            // 时会从「语音」词中间断开（wei 真机截
            // 图实证）；两行各自短一行、不从词中
            // 间断，文案与行距气质与全页一致。
            setHealthSub(6, "文本 成功 " + txtOk
                    + " · 失败 " + txtFail
                    + "\n语音 成功 " + ttsOk
                    + " · 失败 " + ttsFail);
            long okN = txtOk + ttsOk;
            long failN = txtFail + ttsFail;
            long total = okN + failN;
            try {
                PowerStats.Snapshot s =
                        PowerStats.readToday();
                if (s != null && s.aiBorrow > total) {
                    total = s.aiBorrow;
                }
            } catch (Throwable ignored) {
            }
            // v1024: 总数是全天口径（含装本版前），
            // 成败拆分装后才开始记——拆分还是 0 而
            // 总数 >0 时明说「明细从本版起记」，不
            // 再摆误导的成功 0 · 失败 0；拆分一旦
            // 有数照常显示。
            if (okN + failN == 0 && total > 0) {
                setHealthVal(6, "调用 " + total
                        + " · 成败明细从本版起记",
                        L_INK);
            } else {
                setHealthVal(6, "调用 " + total
                        + " · 成功 " + okN + " · 失败 "
                        + failN, L_INK);
            }
        }
        // v1242: 独立失败原因框已撤——失败原因 +
        // 解决方法改写进总卡里各出事行的副文案
        // （行 0/7/1/2/3/4/5 见上）；无失败时不
        // 再留「最近一次失败：无」常驻行。
    }

    // v1234: 体检刷新顺带刷总览通道状态行（见
    // refreshHealthViewsInner 尾调用）。

    /** 「立即体检」：真跑一遍——借道试问 + Key 测
     *  试连接 + 供血见证重推，逐项回来逐项刷新；两
     *  路都收尾后恢复按钮文案。已有探测在跑的一路
     *  不重复发（它的回调照样刷新本块）。 */
    private void runHealthCheckNow() {
        if (healthCheckRunning) {
            return;
        }
        // v1239: AI 总开关关着不跑两路 AI 探活（借道试
        // 问 + Key 测试连接）；供血见证重推在下方照常。
        boolean aiOff = !isOn("aiEnabled");
        healthCheckRunning = true;
        if (healthCheckBtn != null) {
            healthCheckBtn.setText("体检中…");
        }
        final int[] pending = new int[]{0};
        final Runnable oneDone = new Runnable() {
            @Override
            public void run() {
                pending[0]--;
                if (pending[0] <= 0) {
                    healthCheckRunning = false;
                    if (healthCheckBtn != null) {
                        healthCheckBtn.setText("立即体检");
                    }
                }
                refreshHealthViews();
                // v1061: 预览口径——「立即体检」跑完
                // 顺带刷新借道异常告知条（重评一次，
                // 结论没变不会重发广播）。
                BorrowAlert.evaluate(MainActivity.this);
            }
        };
        long now = System.currentTimeMillis();
        if (!aiOff && !aicyTestRunning) {
            pending[0]++;
            aiProbeSysAt = now;
            aiLampSysState = 0;
            setAiLamp(aiLampSys, 0);
            probeAicyConnection(new Runnable() {
                @Override
                public void run() {
                    aiLampSysState = 1;
                    setAiLamp(aiLampSys, 1);
                    oneDone.run();
                }
            }, new Runnable() {
                @Override
                public void run() {
                    aiLampSysState = 2;
                    setAiLamp(aiLampSys, 2);
                    oneDone.run();
                }
            });
        }
        if (!aiOff && !aiKeyProbeRunning) {
            pending[0]++;
            aiProbeKeyAt = now;
            aiLampKeyState = 0;
            setAiLamp(aiLampKey, 0);
            android.content.SharedPreferences aiP =
                    getSharedPreferences("flymebobo_ai",
                            MODE_PRIVATE);
            probeAiConnection(
                    aiP.getString("aiBase", ""),
                    AiKey.decrypt(aiP.getString(
                            "aiKey", "")),
                    aiP.getString("aiModel", ""),
                    new Runnable() {
                        @Override
                        public void run() {
                            aiLampKeyState = 1;
                            setAiLamp(aiLampKey, 1);
                            oneDone.run();
                        }
                    }, new Runnable() {
                        @Override
                        public void run() {
                            aiLampKeyState = 2;
                            setAiLamp(aiLampKey, 2);
                            oneDone.run();
                        }
                    });
        }
        maybeRefreshSupplyLamps(true);
        if (pending[0] == 0) {
            healthCheckRunning = false;
            if (healthCheckBtn != null) {
                healthCheckBtn.setText("立即体检");
            }
            refreshHealthViews();
        } else if (healthCheckBtn != null) {
            // 兜底看门狗：万一某路探测被防重入静默
            // 吞掉（回调永不来），35 秒后强制收尾，
            // 别把按钮永远卡在「体检中…」。
            healthCheckBtn.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (healthCheckRunning) {
                        healthCheckRunning = false;
                        if (healthCheckBtn != null) {
                            healthCheckBtn.setText(
                                    "立即体检");
                        }
                        refreshHealthViews();
                    }
                }
            }, 35000);
        }
    }

    /** 总览卡体检区点按：展开 AI 组 + Ai 卡「AI
     *  通道」组 + 滚到体检块（延时等布局完成再
     *  滚）。 */
    private void jumpToHealthDetail() {
        // v1061: 走到体检详情 = 借道异常「已看过」，
        // 当前异常降为只留条、不再闪（BorrowAlert
        // 防扰账）。
        BorrowAlert.markSeen(this);
        if (healthBlockView != null) {
            openSettingsGroupForTarget(healthBlockView);
        }
        if (!openSixForTarget(healthBlockView,
                "aichannelfold")) {
            expandCard("aichannelfold");
        }
        if (healthBlockView != null) {
            healthBlockView.postDelayed(new Runnable() {
                @Override
                public void run() {
                    scrollToView(healthBlockView);
                    flashView(healthBlockView);
                }
            }, 300);
        }
    }

    /** v960: 供血灯评估——只读 SupplyWitness 见证
     * 文件现读现判，不发任何请求：开关关 -> 灰
     * （不适用）；开 -> 见证新鲜（VALID_MS 内）且
     * 结论好为绿，否则红。 */
    private void evaluateSupplyLamps() {
        SupplyWitness w = SupplyWitness.read(this);
        long now = System.currentTimeMillis();
        agentSupplyLampState = !isOn("agentSwap") ? 0
                : w.swapGreen(now) ? 1 : 2;
        setAiLamp(agentSupplyLamp, agentSupplyLampState);
        brainSupplyLampState = !isOn("robotBrainSwap")
                ? 0 : w.brainGreen(now) ? 1 : 2;
        setAiLamp(brainSupplyLamp, brainSupplyLampState);
        updateBrainScopeHint(w, now);
        // v1023: 供血见证重估后顺手刷体检块/摘要卡
        // （只读重画，不发请求）。
        refreshHealthViews();
    }

    /** v975: 「任务机器人换供血」的作用域提示显
     *  隐：开关开、本会话已跑过一次供血检测（推
     *  送有机会到达对端）、检测窗口（4 秒，盖住
     *  4.5 秒重估前的即时评估）已过、仍无
     *  taskagent 侧活信号（SupplyWitness.brain-
     *  Alive）时才显示；有活信号立刻收起。只提
     *  示，不改开关状态与任何行为。 */
    private void updateBrainScopeHint(
            SupplyWitness w, long now) {
        if (robotBrainScopeHint == null) {
            return;
        }
        boolean show = isOn("robotBrainSwap")
                && supplyProbeAt > 0
                && now - supplyProbeAt >= 4000
                && !w.brainAlive(now);
        robotBrainScopeHint.setVisibility(
                show ? View.VISIBLE : View.GONE);
    }

    /** v960: 供血灯自动检测编排（与 v912 通道灯同
     * 口径：展开 Ai 卡 / AI 通道组触发、30 秒节流；
     * 拨动两个供血开关时 force 直测）。检测是被动
     * 见证：先按现有见证即时上色，再发一次 SWAPREQ
     * 让 NS 把现行配置整包重推——Aicy 侧每收一次
     * 推送回一声 config ack、taskagent 侧 Predict-
     * Brain 每收 BRAIN_CFG 打一行 cfg applied，都
     * 经现有 ACTION_AICY_LOG 中继被 NS 摘进见证
     * 文件；4.5 秒后重读见证定色。开着但即时评估
     * 不是绿的灯先回暗灰（测中，与 v912 同语义），
     * 等延迟评估定论。任何一步失败灯最多红/灰，
     * 不影响供血功能本体。 */
    private void maybeRefreshSupplyLamps(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - supplyProbeAt < 30000) {
            evaluateSupplyLamps();
            return;
        }
        supplyProbeAt = now;
        evaluateSupplyLamps();
        if (!isOn("agentSwap")
                && !isOn("robotBrainSwap")) {
            return;
        }
        if (isOn("agentSwap")
                && agentSupplyLampState == 2) {
            agentSupplyLampState = 0;
            setAiLamp(agentSupplyLamp, 0);
        }
        if (isOn("robotBrainSwap")
                && brainSupplyLampState == 2) {
            brainSupplyLampState = 0;
            setAiLamp(brainSupplyLamp, 0);
        }
        try {
            Intent req = new Intent(
                    AicyBorrow.ACTION_AICY_SWAPREQ);
            req.setPackage("com.chenan.flymebobo");
            sendBroadcast(req);
        } catch (Throwable ignored) {
        }
        View anchor = agentSupplyLamp != null
                ? agentSupplyLamp : brainSupplyLamp;
        if (anchor != null) {
            anchor.postDelayed(new Runnable() {
                @Override
                public void run() {
                    evaluateSupplyLamps();
                }
            }, 4500);
        }
    }

    /** v916: 风险告知正文的唯一构建出处——开 AI
     * 总开关的告知（showAiRiskDialog）与冷启动门
     * 整页（RiskGateActivity）共用同一份正文；Aicy
     * 变体替换与 v909 追加段都在这里，正文一字不
     * 改。静态化供 RiskGateActivity 跨类调用。 */
    static String buildAiRiskBodyText(
            android.content.Context ctx) {
        boolean aiRiskAicy = MultiApi.anyFree(ctx);
        String aiRiskBody = "一、数据会离开你的手机\n"
                + "开启后，被收纳通知的标题和正文会发送到你填写的 AI 服务商（默认 DeepSeek）处理，用于生成摘要、标签和信息卡核对；开启昨日回顾的 AI 写作后，昨天的通知流水（标题与正文）也会发送给它整理成回顾，范围与剔除规则同上；开启待办提取 / 主动提醒后，通知流水与记忆本内容也会发送给它摘待办、挑提醒。通知可能包含聊天内容、账单金额、行程信息等个人内容；发送后受服务商隐私政策约束，其留存与使用本模块无法控制。另外，通知的标题与正文会在本机留存一份按日流水（仅本机保存，7 天自动清除），用于昨日回顾的本地统计。\n\n"
                + "二、这些内容默认不会发送\n"
                + "验证码、校验码类通知，以及带验证码 / 取件码的条目，默认永不发送给 AI。只有你本人关掉「数据与关于」的安全开关（全功能开放）、又在 Ai 卡打开「验证码 AI 兜底」后，本地没认出的验证码类通知文本才会发送到你所选的 AI 通道提取一次；取件码条目不走这一路。安全开关开着（防护状态）时，验证码类通知一律不发送。\n\n"
                + "三、Key 与费用\n"
                + "API Key 只加密储存在本机（系统密钥库托管），不会上传到模块作者的任何服务器。调用 AI 服务产生的费用由你与服务商结算；Key 请妥善保管、勿泄露，保管责任在你本人。\n\n"
                + "四、结果仅供参考（免责）\n"
                + "AI 生成的摘要、标签（含「疑似诈骗」判断）、信息核对结果、昨日回顾的文案，以及记忆本里记下的内容，都由大模型自动生成，可能出现错误、遗漏、记错或误判，仅供参考，不能作为付款、拦截、出行等决定的唯一依据。因依赖 AI 结果产生的任何损失，本模块与作者不承担责任。\n\n"
                + "五、记忆本与位置（开启对应功能后）\n"
                + "开启「记忆本」后，模块会在本机（App 私有目录）保存一份由 AI 从通知流水里整理的记忆，包括没办完的事、你的习惯、日常安排，以及家和常去的地方；它只存本机，不会上载到模块作者的服务器，你可以在「查看记忆本」里随时查看、删除或清空。但请注意：每次更新记忆、或用记忆写回顾时，记忆本的现有内容会随请求一起发送给上面所说的 AI 服务处理。\n"
                + "开启定位权限后，模块只会偶尔（间隔数小时）读取一次精确位置来学习家和常去的地方，采样记录只存本机，不做实时定位、不记录行动轨迹；学到的地名会进入记忆本，并按上一段所述随请求发送。\n\n"
                + "六、权限自动获取（root 环境）\n"
                + "本应用运行于 root / LSPosed 环境。为省去逐项手动授权，模块会在启动时自动获取运行所需的权限，包括定位（精确与大概位置）、蓝牙（扫描与连接）、电话状态、通讯录、通话记录、日历、录音与通知等类别。这些权限仅用于各自对应的功能本身（例如到家判定、来电识别、日历提醒），不会用于无关目的。你可以随时在系统设置的应用权限里撤销其中任何一项，撤销后对应功能会停用，其余功能不受影响。\n\n"
                + "七、随时可以关闭\n"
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
        // v909: 记忆本全套增强的风险段（wei 2026-12-02
        // 准稿，原文照录，不许改字）。接在正文最末尾，
        // Aicy 变体替换只动前面几节、不影响这一段。
        aiRiskBody = aiRiskBody + "\n\n"
                + "开启记忆本后，它还会结合应用使用情况、日历安排、在听的音乐和位置（只学地名，不传坐标），在本机整理成习惯与日常，整理结果同样会发给你所选的 AI 通道。验证码永不外送。关掉 AI 总开关或记忆本开关，以上全部停止。";
        return aiRiskBody;
    }

    /** v612: AI 风险告知书（wei 定：每次打开 AI 助
     * 手开关都弹、同意才真开）。取消/点外面关掉 =
     * 不开启。同意后置一次性放行标记并回拨开关，
     * 走正常开启流程。v916: v612 的 10 秒强制阅读
     * 倒计时整体作废（wei 定，两处风险告知都取
     * 消），同意钮进页即可点、无残余计时器。 */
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
        bg.setCornerRadius(dp(20));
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
        body.setText(buildAiRiskBodyText(this));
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
        // v916: 10 秒强制阅读倒计时取消（wei 定，两
        // 处风险告知都取消）——同意钮进页即可点，直
        // 接终态样式（白字 + 主题蓝底）。
        agree.setText("我已阅读并同意");
        agree.setTextSize(14);
        agree.setTextColor(Color.WHITE);
        android.graphics.drawable.GradientDrawable aBg =
                new android.graphics.drawable.GradientDrawable();
        aBg.setColor(L_ACCENT);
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
            wlp.width = ViewGroup.LayoutParams
                    .MATCH_PARENT;
            wlp.gravity = Gravity.BOTTOM;
            win.setAttributes(wlp);
            win.setDimAmount(0.45f);
        }
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
                if (overviewRestartFeedback != null) {
                    overviewRestartFeedback.setText(
                            "已取消重启");
                }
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

    /** v1151: 安全区风险门键。v1153: 九逐项撤
     * 掉后只剩安全开关一个键。 */
    private static boolean isSecGateKey(String key) {
        return "safetyMaster".equals(key);
    }

    /** v1151: 安全区逐项的能力名（与安全区行标
     * 题、安全区副文案、风险段三处同名）。 */
    private static String secItemName(String key) {
        // v1184: 清单只撤「AI 素材外送」一名（九
        // 类变八类），其余八名原样。
        if ("secVcodeAi".equals(key)) {
            return "验证码 AI 兜底";
        }
        if ("secVcodeSpeak".equals(key)) {
            return "验证码播报广播";
        }
        if ("secCallerId".equals(key)) {
            return "陌生来电黄页查询";
        }
        if ("secDataVia".equals(key)) {
            return "副设备数据走主设备";
        }
        if ("secContacts".equals(key)) {
            return "通讯录与通话记录读取";
        }
        if ("secLocation".equals(key)) {
            return "位置采样学习";
        }
        if ("secUsage".equals(key)) {
            return "使用情况·日历·音乐采样";
        }
        return "配置共享（含钥匙过局域网）";
    }

    /** v1151: 弹窗标题（预览定稿格式：逐项＝
     * 「<能力名> · 开启前请确认」；总闸＝「关
     * 闭安全开关？」）。 */
    private static String secRiskTitle(String key) {
        if ("safetyMaster".equals(key)) {
            return "关闭安全开关？";
        }
        return secItemName(key) + " · 开启前请确认";
    }

    /** v1151: 弹窗确认钮文案（预览定稿：逐项
     * 「我已了解，开启」；总闸「我已了解，关
     * 闭防护」；倒计时中后缀「（还剩 N 秒）」
     * 由弹窗逻辑拼）。 */
    private static String secConfirmLabel(String key) {
        return "safetyMaster".equals(key)
                ? "我已了解，关闭防护"
                : "我已了解，开启";
    }

    /** v1151: 安全区风险文案——预览定稿原文
     * （space shu-ju-yu-guan-yu-an-quan-kai-
     * guan-yu-you-xiang-jie-ru-yu-lan，九段逐
     * 项 + 总闸一段，逐字沿用、不概括改写）。
     * v1153: 逐项开关撤掉后，弹窗只用总闸一段
     * （沿用定稿）；九段逐项文案按 wei 定保留
     * 在此（风险告知清单陈述不变、只是开关合
     * 并），不再逐项触发。
     * v1184: wei 定版——清单只撤「AI 素材外
     * 送」一段（九段变八段），总闸一段与其余
     * 七段逐字不动。 */
    private static String secRiskBody(String key) {
        if ("safetyMaster".equals(key)) {
            return "安全开关是防护总开关：开着时，敏感能力（验证码、共享、采样等）要先在安全区逐项开启、并看完风险告知才能用。关掉它，等于撤掉这层防护——全部敏感能力不再逐项把关，功能页的对应开关会全部出现、可以直接使用，风险告知也不会再逐项弹。请只在你完全明白每项能力会把什么数据送到哪里时，才关闭它。随时可以重新打开，防护即刻恢复。";
        }
        if ("secVcodeAi".equals(key)) {
            return "开启后，本地没能提出、又像验证码的短信或通知内容，会被送到你所选的 AI 通道做一次提取。验证码属于敏感信息：它将离开你的设备、经过你所选 AI 服务商的服务器。提取出的验证码仍不会写进记忆本与日志。本地能提出的验证码永远先走本地、不会送出。不开启此项，此功能在任何页面都不会出现。";
        }
        if ("secVcodeSpeak".equals(key)) {
            return "开启后，验证码可以经语音播报或广播送出——播报可能被旁人听见，广播可能被其他应用收到，验证码因此不再只留在本机。不开启此项（默认），验证码不走播报与广播通道，功能页也不会出现对应开关。请只在你确认周围环境与接收方都可信时开启。";
        }
        if ("secCallerId".equals(key)) {
            return "开启后，陌生来电响铃时，来电号码本身会被发给第三方黄页源，用来查询机构身份与标记。只发号码，不发通讯录内容；号码将离开你的设备、经过该黄页源的服务器。查不到时不编造结果。不开启此项，不做黄页查询，功能页也不会出现对应开关。";
        }
        if ("secDataVia".equals(key)) {
            return "开启后，副设备的数据服务请求（天气查询、AI 生成素材）会经局域网发给你选定的主设备，由主设备代为执行，成品再回传副设备。数据只在你自己的两台设备之间过局域网，不发往其他服务器。不开启此项，副设备走自己的通道，功能页也不会出现对应开关。";
        }
        if ("secContacts".equals(key)) {
            return "开启后，轻气泡会在本机读取通讯录与通话记录，用于黄页查询时排除联系人、记录未接来电台账、学习常联系人。读取本身不出设备；这些信息是否外送，由外送组的开关另行决定。不开启此项，不读取通讯录与通话记录，相关功能页也不会出现对应开关。";
        }
        if ("secLocation".equals(key)) {
            return "开启后，轻气泡会在本机采样位置，学习『家／工作／常去地点』。记忆本只存地名、不存坐标，采样数据不送 AI。不开启此项，不做位置采样学习，功能页也不会出现对应开关。";
        }
        if ("secUsage".equals(key)) {
            return "开启后，轻气泡会在本机读取应用使用情况、日历与音乐播放信息，喂给记忆本与心语的素材整理。采样本身不出设备；整理出的素材是否送 AI，由外送组的开关另行决定。不开启此项，不做这类采样，功能页也不会出现对应开关。";
        }
        // v1267: 发布味去彩云——风险告知里不提彩
        // 云钥匙（发布味没有）；自用味原样。
        if (FeatureFlags.RELEASE_FLAVOR) {
            return "开启后，你的配置会连同高德钥匙，经局域网交给你选定的主设备，过程过同步口令认证并加密。钥匙只在你自己的设备之间流动，永不进日志。不开启此项，配置与钥匙不离开本机，功能页也不会出现对应开关。";
        } else {
            return "开启后，你的配置会连同彩云、高德钥匙，经局域网交给你选定的主设备，过程过同步口令认证并加密。钥匙只在你自己的设备之间流动，永不进日志。不开启此项，配置与钥匙不离开本机，功能页也不会出现对应开关。";
        }
    }

    /** v1151: 安全区强制 10 秒风险告知（wei 定）。
     * v1153: 只剩关闭安全开关（撤防护、全功能开
     * 放）前弹总闸一段；倒计时内确认钮置灰、到
     * 0 才可点；取消 = 不变更。确认后置一次性放
     * 行键并回拨开关走正常拨动流程。与 v916 取消
     * 倒计时的 AI 告知书互不影响（那是另一道门、
     * 口径各自独立）。 */
    private void showSecRiskDialog(final String key,
            final View switchView) {
        final android.app.Dialog dlg =
                new android.app.Dialog(this);
        android.widget.LinearLayout box =
                new android.widget.LinearLayout(this);
        box.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(18), dp(20), dp(16));
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable
                        .GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(20));
        box.setBackground(bg);
        TextView title = new TextView(this);
        title.setText(secRiskTitle(key));
        title.setTextSize(16);
        title.setTextColor(L_INK);
        title.getPaint().setFakeBoldText(true);
        box.addView(title);
        android.widget.ScrollView scroll =
                new android.widget.ScrollView(this);
        TextView body = new TextView(this);
        body.setText(secRiskBody(key));
        body.setTextSize(13.5f);
        body.setTextColor(L_BODY);
        body.setLineSpacing(dp(3), 1f);
        scroll.addView(body);
        android.widget.LinearLayout.LayoutParams scrollLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dp(220));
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
        agree.setTextSize(14);
        agree.setTextColor(Color.WHITE);
        final android.graphics.drawable.GradientDrawable
                aBg = new android.graphics.drawable
                        .GradientDrawable();
        aBg.setCornerRadius(dp(10));
        aBg.setColor(Color.rgb(203, 213, 225));
        agree.setBackground(aBg);
        agree.setEnabled(false);
        // v1151 预览定稿：确认钮文案逐项「我已了
        // 解，开启」/ 总闸「我已了解，关闭防
        // 护」，倒计时中后缀「（还剩 N 秒）」。
        final String confirmBase = secConfirmLabel(key);
        agree.setText(confirmBase + "（还剩 10 秒）");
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
            wlp.width = ViewGroup.LayoutParams
                    .MATCH_PARENT;
            wlp.gravity = Gravity.BOTTOM;
            win.setAttributes(wlp);
            win.setDimAmount(0.45f);
        }
        final android.os.Handler cdHandler =
                new android.os.Handler(
                        android.os.Looper.getMainLooper());
        final int[] remain = new int[]{10};
        final Runnable[] tick = new Runnable[1];
        tick[0] = new Runnable() {
            @Override
            public void run() {
                remain[0]--;
                if (remain[0] <= 0) {
                    agree.setEnabled(true);
                    agree.setText(confirmBase);
                    aBg.setColor(L_ACCENT);
                    return;
                }
                agree.setText(confirmBase + "（还剩 "
                        + remain[0] + " 秒）");
                cdHandler.postDelayed(tick[0], 1000);
            }
        };
        cdHandler.postDelayed(tick[0], 1000);
        dlg.setOnDismissListener(
                new android.content.DialogInterface
                        .OnDismissListener() {
                    @Override
                    public void onDismiss(
                            android.content.DialogInterface d) {
                        cdHandler.removeCallbacksAndMessages(
                                null);
                    }
                });
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
                if (overviewRestartFeedback != null) {
                    overviewRestartFeedback.setText(
                            "已取消重启");
                }
            }
        });
        agree.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                secRiskPassedKey = key;
                dlg.dismiss();
                switchView.performClick();
                secRiskPassedKey = null;
            }
        });
        dlg.show();
    }

    private View buildAiCard() {
        LinearLayout card = newColorCard(
                Color.rgb(37, 99, 235));
        // v1234: 卡头不再带通道标（通道只在管家
        // 通道组一处展示，预览口径）。
        TextView[] aiChevOut = new TextView[1];
        LinearLayout head = flatCardHead("Ai",
                null,
                null, aiChevOut);
        card.addView(head);
        // v839: 卡头通道标换青绿——flatCardHead 与外观
        // 卡共用（内部仍涂主题蓝），只在本卡建完后覆写
        // 本卡这一颗（同 v837 外观卡摘要标口径）。
        final TextView chev = aiChevOut[0];
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(2), dp(16), dp(12));
        body.setVisibility(View.GONE);
        card.addView(body);
        aiBody = body;
        aiChev = chev;
        // v1203: 卡折叠记住状态（uistate 小账）。
        final boolean[] expanded = new boolean[]{
                SettingsUi.foldGet(this, "card_ai", false)};
        body.setTag(expanded);
        body.setVisibility(expanded[0] ? View.VISIBLE
                : View.GONE);
        chev.setRotation(expanded[0] ? -90f : 90f);
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                expanded[0] = !expanded[0];
                body.setVisibility(expanded[0]
                        ? View.VISIBLE : View.GONE);
                setChevronExpanded(chev, expanded[0]);
                SettingsUi.foldPut(MainActivity.this,
                        "card_ai", expanded[0]);
                // v912: Ai 卡展开顺手自动测两通道（点
                // 灯，走 30 秒节流）。
                if (expanded[0]) {
                    maybeAutoProbeAi(false);
                    // v960: 供血灯同触发（被动见证）。
                    maybeRefreshSupplyLamps(false);
                }
            }
        });
        // v603: 原 v600 节内容原样搬入（开关/输入框/
        // 保存/联动都不动），只改归属与 Key 的落盘形
        // 式（见下 AiKey 加密）。

        // v1239: 总开关默认开（wei 定，supersede v600/v845
        // 「默认关」）；副文案写清关了全部 AI 停用。行本体
        // 记下来——灰行「去打开」跳转与闪烁定位用。
        aiMasterSwitchRow = buildSubSwitch(new Feature(
                "aiEnabled", "AI 总开关",
                "关＝心语、摘要、打标、识别、语音、超级 Aicy、任务机器人等全部 AI 功能停用；本地功能不受影响",
                "", Color.rgb(37, 99, 235), "AI", true,
                null));
        body.addView(aiMasterSwitchRow);
        lightAiSubViews.clear();
        // v908: 折叠组先建头与块、按序入 body（总开
        // 关之下平铺只剩各组头），内容在下方各段构建时
        // 分别装进对应块（构建顺序不等于视觉顺序）。组
        // 头登记整卡置灰（refreshAiLinkage），块不登记
        // （块内各行照旧各自登记，防双重压暗）。
        // v1151: 组数五 → 六（新增「AI 形象」，紧挨
        // 摘要与打标组之后建头入序）。
        TextView[] aiSumChevOut = new TextView[1];
        LinearLayout aiSumHead = buildFoldGroupHead(
                "摘要", aiSumChevOut,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setAiSumFoldExpanded(!aiSumFoldOpen[0]);
                    }
                });
        aiSumFoldChev = aiSumChevOut[0];
        // v1202: 「摘要与打标」折叠到 AI 管家里面
        // （wei 定）——组头+块改挂 aiButlerFoldBlock
        // 内作可折叠分区（下方管家块建好后入位），
        // 原位置不留双入口；折叠状态落盘记住
        // （flymebobo_uistate 独立小账）。
        lightAiSubViews.put("aiSumFoldHead", aiSumHead);
        aiSumFoldBlock = buildFoldGroupBlock();
        aiSumFoldOpen[0] = getSharedPreferences(
                "flymebobo_uistate", MODE_PRIVATE)
                .getBoolean("aiSumFoldOpen", false);
        aiSumFoldBlock.setVisibility(aiSumFoldOpen[0]
                ? View.VISIBLE : View.GONE);
        setChevronExpanded(aiSumFoldChev,
                aiSumFoldOpen[0]);
        // v1250: 打标块与摘要块同源（旧卡内都挂在
        // aiButlerFoldBlock 下作分区），六类组装时
        // 各自搬家：摘要块 → 管家 › 摘要页，打标
        // 块 → 管家 › 打标页。
        aiTagFoldBlock = buildFoldGroupBlock();
        // v1151: 「AI 形象」独立组——紧挨摘要与打
        // 标组之后（离原籍最近处），不隶属任何组：
        // 头像 / 她的名字 / 她对用户的称呼 / 播报
        // 音色四件都装进本组（内容在下方构建段装
        // 入 aiPersonaFoldBlock）。v1153: 语速 /
        // 音调两行也搬入，共六件。
        TextView[] aiPersonaChevOut = new TextView[1];
        LinearLayout aiPersonaHead = buildFoldGroupHead(
                "AI 形象", aiPersonaChevOut,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setAiPersonaFoldExpanded(
                                !aiPersonaFoldOpen[0]);
                    }
                });
        aiPersonaFoldChev = aiPersonaChevOut[0];
        body.addView(aiPersonaHead);
        lightAiSubViews.put("aiPersonaFoldHead",
                aiPersonaHead);
        aiPersonaFoldBlock = buildFoldGroupBlock();
        body.addView(aiPersonaFoldBlock);
        TextView[] aiButlerChevOut = new TextView[1];
        LinearLayout aiButlerHead = buildFoldGroupHead(
                "AI 管家", aiButlerChevOut,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setAiButlerFoldExpanded(
                                !aiButlerFoldOpen[0]);
                    }
                });
        aiButlerFoldChev = aiButlerChevOut[0];
        body.addView(aiButlerHead);
        lightAiSubViews.put("aiButlerFoldHead", aiButlerHead);
        aiButlerFoldBlock = buildFoldGroupBlock();
        body.addView(aiButlerFoldBlock);
        // v1202: 摘要与打标分区入管家（组内第一，
        // 心语分区随后由内容段加入）。
        aiButlerFoldBlock.addView(aiSumHead);
        aiButlerFoldBlock.addView(aiSumFoldBlock);
        TextView[] aiMemChevOut = new TextView[1];
        LinearLayout aiMemHead = buildFoldGroupHead(
                "提示词", aiMemChevOut,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setAiMemFoldExpanded(!aiMemFoldOpen[0]);
                    }
                });
        aiMemFoldChev = aiMemChevOut[0];
        body.addView(aiMemHead);
        lightAiSubViews.put("aiMemFoldHead", aiMemHead);
        aiMemFoldBlock = buildFoldGroupBlock();
        body.addView(aiMemFoldBlock);
        TextView[] aiManualChevOut = new TextView[1];
        LinearLayout aiManualHead = buildFoldGroupHead(
                "手动识别", aiManualChevOut,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setAiManualFoldExpanded(
                                !aiManualFoldOpen[0]);
                    }
                });
        aiManualFoldChev = aiManualChevOut[0];
        body.addView(aiManualHead);
        lightAiSubViews.put("aiManualFoldHead", aiManualHead);
        aiManualFoldBlock = buildFoldGroupBlock();
        body.addView(aiManualFoldBlock);
        // v1234: 通道组组头只留标题+箭头，不再在
        // 组头重复展示通道状态摘要。
        LinearLayout aiChHead = new LinearLayout(this);
        aiChHead.setOrientation(LinearLayout.HORIZONTAL);
        aiChHead.setGravity(Gravity.CENTER_VERTICAL);
        aiChHead.setPadding(0, dp(10), 0, dp(10));
        LinearLayout.LayoutParams aiChHeadLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiChHeadLp.topMargin = dp(8);
        aiChHead.setLayoutParams(aiChHeadLp);
        TextView aiChTitle = new TextView(this);
        aiChTitle.setText("通道组");
        aiChTitle.setTextSize(14);
        aiChTitle.setTextColor(L_INK);
        aiChTitle.setTypeface(aiChTitle.getTypeface(),
                android.graphics.Typeface.BOLD);
        aiChHead.addView(aiChTitle);
        // 标题占满行宽，箭头靠右。
        aiChTitle.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        TextView aiChChev = buildExpandChevron();
        aiChHead.addView(aiChChev);
        aiChannelFoldChev = aiChChev;
        aiChHead.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setAiChannelFoldExpanded(
                        !aiChannelFoldOpen[0]);
            }
        });
        body.addView(aiChHead);
        lightAiSubViews.put("aiChannelFoldHead", aiChHead);
        aiChannelFoldBlock = buildFoldGroupBlock();
        body.addView(aiChannelFoldBlock);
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
        // v1251: 整盒引用记下来，组装时挪到管家 › 摘
        // 要页收纳摘要行之后（键/三档/落盘/广播/置
        // 灰登记一字不动，只挪页内位置）。
        aiSummaryShowBox = aiShowBox;
        aiSumFoldBlock.addView(aiShowBox);
        refreshAiShowChips();
        View aiSumRow = buildSubSwitch(new Feature(
                "aiSummary", "AI 摘要",
                "总闸：关了根本不发摘要请求，面板也不出摘要",
                "", Color.rgb(37, 99, 235), "摘", true, null));
        lightAiSubViews.put("aiSummary", aiSumRow);
        aiSumFoldBlock.addView(aiSumRow);
        aiSumFoldBlock.addView(hairline());
        // v738: 今日一句独立开关（wei 定：放 AI 摘
        // 要卡里、紧挨摘要开关；与摘要分开关——关
        // 掉不生成、不显示、不刷新、不弹通知，摘要
        // 本体照常；展示三档与形象仍跟摘要共用）。
        // v788: 摘要/心语闪「场景中心语不闪」（旧名
        // 「跟随场景模式」，v1251 只改文案，wei 定，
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
        // 关是给这两个的，回顾不需要）。
        // v721: wei 定——摘要/打标快速模式默认开。
        View aiSumFastRow = buildSubSwitch(new Feature(
                "aiSummaryFast", "摘要快速模式",
                null,
                "", Color.rgb(37, 99, 235), "速", true,
                null));
        lightAiSubViews.put("aiSummaryFast", aiSumFastRow);
        aiSumFoldBlock.addView(aiSumFastRow);
        aiSumFoldBlock.addView(hairline());
        // v839: 今日心语 / 跟随场景模式自「提醒」卡迁
        // 回（wei 令：最后两个移动到 AI）——紧跟摘要
        // 相关行之后、成对相邻；定义与登记同 v833 在
        // 提醒卡时一字未动，置灰联动照旧；开关着色随
        // 本版 AI 卡统一一并换青绿（buildSwitch 按键
        // 名圈定）。
        // v1143: 本行即合并后心语引擎的唯一总闸
        // （wei 终定：对用户只以心语一个名头出
        // 现）——行名改「心语」，它管全家：场景提
        // 醒（出门/在司/吃饭/下班/路上/睡前/赶场/
        // 账单/订阅…）、傍晚巡检、闲时闲话、恶劣
        // 天气、到家问候与陌生来电提醒都从属它
        // （原主动提醒 aiNudge 行已删、存量值迁
        // 移为本闸初始态）。位置仍在「摘要与打
        // 标」组（本行原籍），不新起组。
        // v1202: 心语从「摘要与打标」移出（wei 定
        // 「移到ai管家里面去」）——在 AI 管家最外层
        // 单独一项（分区卡排组内第一），原位置不留
        // 双入口。搬迁带齐依赖：总开关 aiTodayLine
        // / 跟随场景 aiFlashSceneFollow 两行原样搬
        // （键/默认开/置灰登记 lightAiSubViews/
        // buildSubSwitch 落盘广播全不变）；增强三块
        // 入口（开口时机/素材与联网/反馈与静默题
        // 材）随心语挂本区。记忆本看得见留「记忆
        // 与提示词」记忆部分（条目归记忆侧、与查看
        // 记忆本相邻）。称谓管全部播报、归 AI 形象
        // 组，未随迁。
        LinearLayout xinyuPart = buildMemSectionCard(
                "心语", "有事时按场景轻提、没事时闲时"
                        + "说一句，都归它");
        View aiTodayRow = buildSubSwitch(new Feature(
                "aiTodayLine", "心语",
                "生活管家总闸：有事时按场景轻提、没事时闲时说一句，都归它",
                "", Color.rgb(37, 99, 235), "语", true,
                null));
        lightAiSubViews.put("aiTodayLine", aiTodayRow);
        xinyuPart.addView(aiTodayRow);
        xinyuPart.addView(hairline());
        // v1251: 只改文案为「场景中心语不闪」——行
        // 名与副文案同改；行为不动，仍同管摘要闪与
        // 心语闪，不另拆摘要侧场景闪开关。
        // v1252: 副文案改「进场景后心语药丸不闪，开着
        // 更安静」；整行随下文搬去通知 › 场景与免打扰。
        View aiSceneFollowRow = buildSubSwitch(new Feature(
                "aiFlashSceneFollow", "场景中心语不闪",
                null,
                "", Color.rgb(37, 99, 235), "景", true,
                null));
        lightAiSubViews.put("aiFlashSceneFollow",
                aiSceneFollowRow);
        xinyuPart.addView(aiSceneFollowRow);
        // v1207 wei 纠正「心语这几个合并一下」：总开关/
        // 跟随场景/记忆本/按人记事/待办跟进/开口时机
        // （含充电提醒阈值）/素材与联网/反馈与静默全
        // 在这一个心语区内分行，不再散列多区。
        View memSwitchRow = buildSubSwitch(new Feature(
                "aiMemory", "记忆本开关",
                "让它记住没了结的事、习惯、家和日常，写回顾时带上",
                "", Color.rgb(37, 99, 235), "忆", true,
                null));
        lightAiSubViews.put("aiMemory", memSwitchRow);
        xinyuPart.addView(memSwitchRow);
        XinyuPeopleTodo.PeopleView pv =
                XinyuPeopleTodo.people(this);
        int todoOpen = XinyuPeopleTodo.openTodoCount(this);
        View enhMemRow = buildMemEntryRow("记忆本",
                pv.people.size() + " 个人 · " + pv.entryCount
                        + " 条 · " + todoOpen + " 件待办"
                        + (pv.tentativeCount > 0
                                ? " · " + pv.tentativeCount + " 暂定" : "")
                        + "（按人 / 全部条目 / 待办）",
                "", "memory", XinyuEnhActivity.class);
        xinyuPart.addView(enhMemRow);
        lightAiSubViews.put("xinyuEnhMemory", enhMemRow);
        lightAiSubViews.put("aiMemoryView", enhMemRow);
        // v1248: 设置页「教它记住」取消，改成一行
        // 「地址」：两个按钮手动记住家、记住公司，
        // 只记家和公司、不记常去的地方；点按钮才
        // 记，不自动学、不自动登记。记忆本里面的
        // 「教它记一件事」保留不动（XinyuEnhActivity
        // 里的 addTodoDialog / FAB 与顶栏底单不动）。
        View addressRow = buildAddressRow1248();
        addressRow1251 = addressRow;
        xinyuPart.addView(addressRow);
        // v1251: 地址行移出 AI 置灰——不再登记进
        // lightAiSubViews，AI 总开关关了手动记家/
        // 记公司照样能点。
        View corrRow = buildMemEntryRow("矫正记录",
                null,
                "", "corrections", XinyuEnhActivity.class);
        xinyuPart.addView(corrRow);
        lightAiSubViews.put("xinyuCorrections", corrRow);
        View todoSwitchRow = buildSubSwitch(new Feature(
                "aiTodo", "待办提取",
                null,
                "", Color.rgb(37, 99, 235), "办", true,
                null));
        lightAiSubViews.put("aiTodo", todoSwitchRow);
        xinyuPart.addView(todoSwitchRow);
        View enhTimingRow = buildMemEntryRow(
                "开口时机",
                "安静时段 / 充电提醒阈值（无单独开关）",
                "", "timing",
                XinyuEnhActivity.class);
        xinyuPart.addView(enhTimingRow);
        lightAiSubViews.put("xinyuEnhTiming",
                enhTimingRow);
        View enhMatRow = buildMemEntryRow(
                "素材与联网",
                null,
                "", "material",
                XinyuEnhActivity.class);
        xinyuPart.addView(enhMatRow);
        lightAiSubViews.put("xinyuEnhMaterial",
                enhMatRow);
        View enhFbRow = buildMemEntryRow(
                "反馈与静默题材",
                null,
                "", "feedback",
                XinyuEnhActivity.class);
        xinyuPart.addView(enhFbRow);
        lightAiSubViews.put("xinyuEnhFeedback",
                enhFbRow);
        aiButlerFoldBlock.addView(xinyuPart);
        // v1010: 锁屏摘要（wei 定，默认关）——息屏/锁
        // 屏时也发 AI 生成请求，结果只存信息卡摘要槽、
        // 不在锁屏上闪；出声归语音播报的「锁屏播报」
        // 开关管。键 lockSummary，门在 BubbleWindow
        // （refreshLightDot 息屏早退分支补调请求 +
        // onAiResult 采用时锁屏压闪）；置灰随
        // lightAiSubViews 登记走 refreshAiLinkage。
        View aiLockSummaryRow = buildSubSwitch(new Feature(
                "lockSummary", "锁屏摘要",
                null,
                "", Color.rgb(37, 99, 235), "锁", false,
                null));
        lightAiSubViews.put("lockSummary",
                aiLockSummaryRow);
        aiSumFoldBlock.addView(aiLockSummaryRow);
        // v1096: 验证码 AI 兜底。v1151 曾作两级显
        // 形行、v1153 改安全开关显形。v1155: wei
        // 改定——开关行整行摘除（连同行下风险小
        // 字），启停直接跟安全开关走：安全关（开
        // 放）= 启用、安全开（防护）= 停用，消费
        // 点在 BubbleWindow.maybeAskAiVcode 与
        // NotificationService.handleVcodeAiAsk
        // 只读 FeatureFlags.safetyMaster（+AI 总
        // 开关）。aiVcodeFallback 键自此退役。
        // v908: 提示词按钮挪去「记忆与提示词」组后，本
        // 行与下方语义打标之间补一条发丝线（原靠按钮
        // 的间距分隔）。
        // v1250: 语义打标行随打标独立成类搬去
        // aiTagFoldBlock，这条发丝线跟过去作打标页
        // 首行分隔。
        aiTagFoldBlock.addView(hairline());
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
        // v908: 提示词按钮归「记忆与提示词」组末位——
        // 此处只构建，下方查看记忆本按钮入组后再 add
        // 进 aiMemFoldBlock（组内顺序：记忆本开关、查
        // 看记忆本、提示词）。
        lightAiSubViews.put("aiPrompts", promptsBtn);
        View aiTagRow = buildSubSwitch(new Feature(
                "aiTags", "语义打标",
                null,
                "", Color.rgb(37, 99, 235), "标", true, null));
        lightAiSubViews.put("aiTags", aiTagRow);
        aiTagFoldBlock.addView(aiTagRow);
        aiTagFoldBlock.addView(hairline());
        View aiTagFastRow = buildSubSwitch(new Feature(
                "aiTagsFast", "打标快速模式",
                null,
                "", Color.rgb(37, 99, 235), "速", true,
                null));
        lightAiSubViews.put("aiTagsFast", aiTagFastRow);
        aiTagFoldBlock.addView(aiTagFastRow);
        // v1031: 打标自学状态行（wei 口径：不加开
        // 关——AI 打标开着就跟着学；这一行只读状态
        // + 清空重学）。不登记 lightAiSubViews：词
        // 表在 AI 全关时照样命中打标，计数与清空也
        // 必须在 AI 关着时可用，不随总开关置灰。
        // v1250: 随打标独立成类搬去 aiTagFoldBlock。
        aiTagFoldBlock.addView(hairline());
        LinearLayout learnedRow = new LinearLayout(this);
        learnedRow.setOrientation(
                LinearLayout.VERTICAL);
        learnedRow.setPadding(0, dp(11), 0, dp(11));
        TextView learnedTitle = new TextView(this);
        learnedTitle.setText("本地打标词表");
        learnedTitle.setTextSize(15);
        learnedTitle.setTextColor(L_INK);
        learnedTitle.setTypeface(
                learnedTitle.getTypeface(),
                android.graphics.Typeface.BOLD);
        learnedRow.addView(learnedTitle);
        TextView learnedSub = new TextView(this);
        // v1258: 副文案只留意思（删末尾那句进词表
        // 的提示——动作由下面的「查看词表」入口本身承担）。
        learnedSub.setText("AI 打过的标签会沉淀到这里，"
                + "准确度到 95% 才完全交本地");
        learnedSub.setTextSize(12);
        learnedSub.setTextColor(L_SUB);
        learnedRow.addView(learnedSub);
        // v1258: 「查看词表」入口——浅青绿整条可点，
        // 计数（已学 / 学习中，refreshLearnedTagsCount
        // 真数）住在入口里，不再和副文案并排挤在同一
        // 行。点开沿用 v1220 的目标
        // TagLexiconActivity，不另建词表页、不改详情页。
        LinearLayout learnedEntry = new LinearLayout(this);
        learnedEntry.setOrientation(
                LinearLayout.HORIZONTAL);
        learnedEntry.setGravity(Gravity.CENTER_VERTICAL);
        learnedEntry.setMinimumHeight(dp(64));
        learnedEntry.setPadding(dp(14), dp(12),
                dp(14), dp(12));
        GradientDrawable learnedEntryBg =
                new GradientDrawable();
        learnedEntryBg.setColor(
                Color.rgb(228, 243, 240));
        learnedEntryBg.setCornerRadius(dp(16));
        learnedEntryBg.setStroke(dp(1),
                Color.rgb(191, 230, 221));
        learnedEntry.setBackground(learnedEntryBg);
        LinearLayout.LayoutParams learnedEntryLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        learnedEntryLp.topMargin = dp(14);
        learnedEntry.setLayoutParams(learnedEntryLp);
        // 入口图标：运行时画一张清单位图（同 v834
        // 搜索框放大镜的做法，不加资源文件）——三
        // 行清单线 + 每行一个圆点，白线画在青绿底上。
        int lexIconPx = dp(38);
        android.graphics.Bitmap lexIconBmp =
                android.graphics.Bitmap.createBitmap(
                        lexIconPx, lexIconPx,
                        android.graphics.Bitmap.Config
                                .ARGB_8888);
        android.graphics.Canvas lexIconCanvas =
                new android.graphics.Canvas(lexIconBmp);
        android.graphics.Paint lexIconPaint =
                new android.graphics.Paint(
                        android.graphics.Paint.ANTI_ALIAS_FLAG);
        lexIconPaint.setColor(Color.WHITE);
        float[] lexLineY = new float[]{dp(11), dp(19),
                dp(27)};
        float lexDotR = dp(3) / 2f;
        lexIconPaint.setStyle(
                android.graphics.Paint.Style.FILL);
        for (float ly : lexLineY) {
            lexIconCanvas.drawCircle(dp(7), ly,
                    lexDotR, lexIconPaint);
        }
        lexIconPaint.setStyle(
                android.graphics.Paint.Style.STROKE);
        lexIconPaint.setStrokeWidth(dp(2));
        lexIconPaint.setStrokeCap(
                android.graphics.Paint.Cap.ROUND);
        for (float ly : lexLineY) {
            lexIconCanvas.drawLine(dp(11), ly, dp(27),
                    ly, lexIconPaint);
        }
        android.widget.ImageView learnedEntryIcon =
                new android.widget.ImageView(this);
        GradientDrawable lexIconBg =
                new GradientDrawable();
        lexIconBg.setColor(PILL_TEAL);
        lexIconBg.setCornerRadius(dp(12));
        learnedEntryIcon.setBackground(lexIconBg);
        learnedEntryIcon.setImageDrawable(
                new android.graphics.drawable.BitmapDrawable(
                        getResources(), lexIconBmp));
        learnedEntryIcon.setLayoutParams(
                new LinearLayout.LayoutParams(
                        dp(38), dp(38)));
        learnedEntry.addView(learnedEntryIcon);
        LinearLayout learnedEntryTexts =
                new LinearLayout(this);
        learnedEntryTexts.setOrientation(
                LinearLayout.VERTICAL);
        LinearLayout.LayoutParams learnedEntryTextsLp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        learnedEntryTextsLp.leftMargin = dp(12);
        learnedEntryTexts.setLayoutParams(
                learnedEntryTextsLp);
        TextView learnedEntryLabel = new TextView(this);
        learnedEntryLabel.setText("查看词表");
        learnedEntryLabel.setTextSize(16);
        learnedEntryLabel.setTextColor(
                Color.rgb(7, 128, 111));
        learnedEntryLabel.setTypeface(
                learnedEntryLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        learnedEntryTexts.addView(learnedEntryLabel);
        learnedTagsCount = new TextView(this);
        learnedTagsCount.setTextSize(14.5f);
        learnedTagsCount.setTextColor(PILL_TEAL);
        learnedEntryTexts.addView(learnedTagsCount);
        learnedEntry.addView(learnedEntryTexts);
        TextView learnedEntryChev = new TextView(this);
        learnedEntryChev.setText("›");
        learnedEntryChev.setTextSize(24);
        learnedEntryChev.setTextColor(PILL_TEAL);
        learnedEntry.addView(learnedEntryChev);
        // v1220 词表能点进去看（详情页）——入口即目标，
        // 行本身不再另挂点击。
        learnedEntry.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new android.content
                                .Intent(MainActivity.this,
                                TagLexiconActivity.class));
                    }
                });
        learnedRow.addView(learnedEntry);
        aiTagFoldBlock.addView(learnedRow);
        TextView learnedClearBtn = buildWhitePillButton(
                "清空词表", PILL_TEAL);
        LinearLayout.LayoutParams learnedClearLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        learnedClearLp.topMargin = dp(2);
        learnedClearBtn.setLayoutParams(learnedClearLp);
        learnedClearBtn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        LearnedTags.clear(MainActivity.this);
                        android.content.Intent clearIntent =
                                new android.content.Intent(
                                        NotificationService
                                                .ACTION_TAG_TABLE_CLEAR);
                        clearIntent.setPackage(
                                "com.android.systemui");
                        sendBroadcast(clearIntent);
                        refreshLearnedTagsCount();
                        Toast.makeText(MainActivity.this,
                                "本地打标词表已清空，将重新学习",
                                Toast.LENGTH_SHORT).show();
                    }
                });
        aiTagFoldBlock.addView(learnedClearBtn);
        refreshLearnedTagsCount();
        // v1034: 标签类型开关入口行（wei 点定：每
        // 个标签类型一个开关）——紧挨词表行下方，
        // 点开整页 TagSwitchActivity 逐类拨开关。
        // 同词表行口径：不登记 lightAiSubViews——
        // 类型开关同时管本地词表命中，AI 全关时也
        // 要能进页拨动，不随总开关置灰。
        // v1250: 随打标独立成类搬去 aiTagFoldBlock。
        aiTagFoldBlock.addView(hairline());
        LinearLayout tagRow = new LinearLayout(this);
        tagRow.setOrientation(LinearLayout.HORIZONTAL);
        tagRow.setGravity(Gravity.CENTER_VERTICAL);
        tagRow.setPadding(0, dp(11), 0, dp(11));
        LinearLayout tagTexts = new LinearLayout(this);
        tagTexts.setOrientation(LinearLayout.VERTICAL);
        tagTexts.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        TextView tagTitle = new TextView(this);
        tagTitle.setText("标签类型开关");
        tagTitle.setTextSize(15);
        tagTitle.setTextColor(L_INK);
        tagTitle.setTypeface(tagTitle.getTypeface(),
                android.graphics.Typeface.BOLD);
        tagTexts.addView(tagTitle);
        TextView tagSub = new TextView(this);
        tagSub.setText("关掉的类型不再打标，"
                + "本该打的归普通");
        tagSub.setTextSize(12);
        tagSub.setTextColor(L_SUB);
        tagTexts.addView(tagSub);
        tagRow.addView(tagTexts);
        tagSwitchState = new TextView(this);
        tagSwitchState.setTextSize(12.5f);
        tagSwitchState.setTextColor(PILL_TEAL);
        tagSwitchState.setGravity(Gravity.RIGHT);
        tagRow.addView(tagSwitchState);
        tagRow.addView(flatChevron());
        tagRow.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(
                                MainActivity.this,
                                TagSwitchActivity.class));
                    }
                });
        tagSwitchRow = tagRow;
        aiTagFoldBlock.addView(tagRow);
        refreshTagSwitchState();
        // v1035: 标签位置分段（wei 点定：C 案和原
        // 尾栈在设置里可换）——紧挨标签类型开关行
        // 下方，与角标样式同款 chips 盒（标题 + 副
        // 文案 + 两 chip）：正文前 body（v1034 C
        // 案）/ 右端 tail（v1032 原尾栈）。默认正
        // 文前 = v1034 现状，老用户升级不跳变。落
        // 盘走 setTagPos（prefs + 镜像 + FEATURE_
        // TOGGLE 的 show extra，SystemUI 即时换
        // 档）。同标签类型开关行口径：不登记
        // lightAiSubViews——本地打标的行也吃这个
        // 位置，不随 AI 总开关置灰。
        // 标签位置两档（wei 定：应用名后默认 / 底
        // 部单独一排）——应用名后档紧跟应用名、尾
        // 部只留时间。落盘走 setTagPos（prefs + 镜像 +
        // FEATURE_TOGGLE 的 show extra，SystemUI
        // 即时换档重建行）。
        aiSumFoldBlock.addView(hairline());
        LinearLayout tagPosModeBox =
                new LinearLayout(this);
        tagPosModeBox.setOrientation(
                LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tpmBoxLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tpmBoxLp.topMargin = dp(11);
        tpmBoxLp.bottomMargin = dp(11);
        tagPosModeBox.setLayoutParams(tpmBoxLp);
        TextView tagPosModeLabel = new TextView(this);
        tagPosModeLabel.setText("标签位置");
        tagPosModeLabel.setTextSize(15);
        tagPosModeLabel.setTextColor(L_INK);
        tagPosModeLabel.setTypeface(
                tagPosModeLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        tagPosModeBox.addView(tagPosModeLabel);
        TextView tagPosModeSub = new TextView(this);
        tagPosModeSub.setText("应用名后：紧跟应用名，"
                + "尾部只留时间；底部一排：卡片底部单独一排");
        tagPosModeSub.setTextSize(12);
        tagPosModeSub.setTextColor(L_SUB);
        LinearLayout.LayoutParams tpmSubLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tpmSubLp.topMargin = dp(2);
        tagPosModeSub.setLayoutParams(tpmSubLp);
        tagPosModeBox.addView(tagPosModeSub);
        LinearLayout tagPosModeRow =
                new LinearLayout(this);
        tagPosModeRow.setOrientation(
                LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tpmRowLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tpmRowLp.topMargin = dp(6);
        tagPosModeRow.setLayoutParams(tpmRowLp);
        tagPosModeChips.clear();
        tagPosModeRow.addView(
                buildTagPosChip("after", "应用名后"));
        tagPosModeRow.addView(
                buildTagPosChip("bottom", "底部一排"));
        tagPosModeBox.addView(tagPosModeRow);
        this.tagPosModeBox = tagPosModeBox;
        aiSumFoldBlock.addView(tagPosModeBox);
        refreshTagPosModeChips();
        aiSumFoldBlock.addView(hairline());
        LinearLayout tagPosBox = new LinearLayout(this);
        tagPosBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tpBoxLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tpBoxLp.topMargin = dp(11);
        tpBoxLp.bottomMargin = dp(11);
        tagPosBox.setLayoutParams(tpBoxLp);
        TextView tagPosLabel = new TextView(this);
        tagPosLabel.setText("重要度小标");
        tagPosLabel.setTextSize(15);
        tagPosLabel.setTextColor(L_INK);
        tagPosLabel.setTypeface(
                tagPosLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        tagPosBox.addView(tagPosLabel);
        TextView tagPosSub = new TextView(this);
        tagPosSub.setText("点按开关每一类小标，"
                + "关只藏标不影响排序");
        tagPosSub.setTextSize(12);
        tagPosSub.setTextColor(L_SUB);
        LinearLayout.LayoutParams tpSubLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tpSubLp.topMargin = dp(2);
        tagPosSub.setLayoutParams(tpSubLp);
        tagPosBox.addView(tagPosSub);
        LinearLayout tagPosRow = new LinearLayout(this);
        tagPosRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tpRowLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tpRowLp.topMargin = dp(6);
        tagPosRow.setLayoutParams(tpRowLp);
        tagPosChips.clear();
        tagPosRow.setOrientation(LinearLayout.VERTICAL);
        String[][] impCls = {
                {"pin", "钉住"}, {"except", "突破名单"},
                {"mention", "@你"}, {"burst", "连发"},
                {"relation", "关系"}, {"tag", "打标"},
                {"keyword", "关键词"}, {"up", "升权"},
                {"down", "降权"}};
        LinearLayout impLine = null;
        for (int i = 0; i < impCls.length; i++) {
            if (i % 3 == 0) {
                impLine = new LinearLayout(this);
                impLine.setOrientation(
                        LinearLayout.HORIZONTAL);
                tagPosRow.addView(impLine);
            }
            impLine.addView(buildImpBadgeChip(
                    impCls[i][0], impCls[i][1]));
        }
        TextView impClear = new TextView(this);
        impClear.setText("清空钉住与纠正记录");
        impClear.setTextSize(13);
        impClear.setTextColor(PILL_TEAL);
        impClear.setPadding(0, dp(10), 0, dp(2));
        impClear.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        getSharedPreferences(
                                "flymebobo_impsort",
                                MODE_PRIVATE).edit()
                                .clear().apply();
                        Intent ci = new Intent(
                                "com.chenan.flymebobo.FEATURE_TOGGLE");
                        ci.putExtra("key", "impClear");
                        ci.putExtra("enabled", true);
                        sendBroadcast(ci);
                    }
                });
        tagPosRow.addView(impClear);
        tagPosBox.addView(tagPosRow);
        this.tagPosBox = tagPosBox;
        aiSumFoldBlock.addView(tagPosBox);
        refreshTagPosChips();
        // v1039: 标签样式分段（wei 点定：chip 样式
        // 设置里可换、默认饱和）——紧挨标签位置行
        // 下方，与标签位置同款 chips 盒（标题 + 副
        // 文案 + 三 chip）：浅底 light（现行款）/
        // 饱和 sat（饱和底 + 白字，默认）/ 描边
        // outline（透明底 + 标签色边与字）。落盘
        // 走 setTagStyle（prefs + 镜像 + FEATURE_
        // TOGGLE 的 show extra，SystemUI 即时换
        // 档）。同标签位置行口径：不登记
        // lightAiSubViews——本地打标的行也吃这个
        // 样式，不随 AI 总开关置灰。
        aiSumFoldBlock.addView(hairline());
        LinearLayout tagStyleBox = new LinearLayout(this);
        tagStyleBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tsBoxLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tsBoxLp.topMargin = dp(11);
        tsBoxLp.bottomMargin = dp(11);
        tagStyleBox.setLayoutParams(tsBoxLp);
        TextView tagStyleLabel = new TextView(this);
        tagStyleLabel.setText("标签样式");
        tagStyleLabel.setTextSize(15);
        tagStyleLabel.setTextColor(L_INK);
        tagStyleLabel.setTypeface(
                tagStyleLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        tagStyleBox.addView(tagStyleLabel);
        TextView tagStyleSub = new TextView(this);
        tagStyleSub.setText("浅底：浅底深字；"
                + "饱和：彩色底白字；"
                + "描边：透明底、彩色边和字；"
                + "简洁版：一字小方块，没标即普通");
        tagStyleSub.setTextSize(12);
        tagStyleSub.setTextColor(L_SUB);
        LinearLayout.LayoutParams tsSubLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tsSubLp.topMargin = dp(2);
        tagStyleSub.setLayoutParams(tsSubLp);
        tagStyleBox.addView(tagStyleSub);
        LinearLayout tagStyleRow = new LinearLayout(this);
        tagStyleRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tsRowLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tsRowLp.topMargin = dp(6);
        tagStyleRow.setLayoutParams(tsRowLp);
        tagStyleChips.clear();
        tagStyleRow.addView(buildTagStyleChip("light", "浅底"));
        tagStyleRow.addView(buildTagStyleChip("sat", "饱和"));
        tagStyleRow.addView(buildTagStyleChip("outline", "描边"));
        tagStyleRow.addView(buildTagStyleChip("simple", "简洁版"));
        tagStyleBox.addView(tagStyleRow);
        this.tagStyleBox = tagStyleBox;
        aiSumFoldBlock.addView(tagStyleBox);
        refreshTagStyleChips();
        // v634: 昨日回顾的 AI 开关（wei 定：放 AI 卡
        // 里；用 AI 时走当前选的通道，不挑免费档；
        // 快速模式开关默认关——让它慢慢想，像 Kai
        // 一样用心写）。v1253：早报线摘除，早报的
        // AI 开关（aiCls_morning）已随心语早报小类
        // 一并摘除。
        // v908: 原「AI 管家」节题已由上方同名折叠组头
        // 取代（组头已登记整卡置灰），节题本体删除。
        View digestAiRow = buildSubSwitch(new Feature(
                "digestAi", "昨日回顾用 AI 写",
                null,
                "", Color.rgb(37, 99, 235), "顾", true,
                null));
        lightAiSubViews.put("digestAi", digestAiRow);
        aiButlerFoldBlock.addView(digestAiRow);
        aiButlerFoldBlock.addView(hairline());
        // v1253：早报线摘除（原 v1231「早报独立成
        // 线」已作废）；AI 卡不再有早报项。
        // v635: 记忆本（wei 预览定版 + 扩围：记习惯、
        // 位置、家、日常）——开关 + 查看入口。
        // v1202: 「记忆与提示词」按心语增强预览重
        // 做（wei 定：分两部分）——①记忆部分（记忆
        // 本开关/查看记忆本原行 + 心语增强四块入口，
        // 开口时机/素材与联网/反馈与静默题材归记忆
        // 侧）；②提示词部分（原提示词编辑行）。
        // 旧功能一项不丢：aiMemory 开关键、查看记
        // 忆本去向、提示词去向全保留，只换形态为预
        // 览卡片/二级入口行。promptsBtn 本体不再
        // 入组（构建处保留，入口改行形态同去向）。
        // v1207 记忆合并：记忆本只在心语区留一个入口
        // （旧查看记忆本与记忆本看得见合一）；本组只剩
        // 提示词三行，旧提示词一项不丢。
        LinearLayout promptPart = buildMemSectionCard(
                "提示词", null);
        View promptSummaryRow = buildMemEntryRow(
                "摘要提示词", null,
                "", "summary",
                PromptSettingsActivity.class);
        promptPart.addView(promptSummaryRow);
        View promptXinyuRow = buildMemEntryRow(
                "心语提示词", null,
                "", "xinyu",
                PromptSettingsActivity.class);
        promptPart.addView(promptXinyuRow);
        View promptWorkRow = buildMemEntryRow(
                "打标 / 核对等干活提示词",
                null,
                "", "work",
                PromptSettingsActivity.class);
        promptPart.addView(promptWorkRow);
        lightAiSubViews.put("aiPromptsView",
                promptSummaryRow);
        aiMemFoldBlock.addView(promptPart);
        // v1143: 「主动提醒」开关行整套退役（wei
        // 终定：合并系统对用户只以心语一个名头出
        // 现，唯一总闸 = AI 卡「摘要与打标」组的心
        // 语开关 aiTodayLine；原 aiNudge 的从属关
        // 系——巡检/下班/到家问候/路况/各场景——统
        // 一改挂心语开关，存量值迁移见 Morning-
        // Receiver.migrateXinyuGate）。回家路况
        // 高德 Key 录入行同版整行删除（wei 定：
        // Key 已预置进包、设置页不要输入）——路
        // 况取 Key 只读构建期预置值，无预置走
        // no-key 回落；原 refreshAmapLinkage 置
        // 灰联动随行删除。
        View weeklyRow = buildSubSwitch(new Feature(
                "aiWeekly", "每周回顾",
                null,
                "", Color.rgb(37, 99, 235), "周", true,
                null));
        lightAiSubViews.put("aiWeekly", weeklyRow);
        aiButlerFoldBlock.addView(weeklyRow);
        aiButlerFoldBlock.addView(hairline());
        // v1143: 恶劣天气预警独立开关行撤下（wei
        // 定：并入心语——治理归心语总闸，判定结果
        // 作大脑素材、台风级走引擎 urgent 类；查
        // 询侧数据源/每小时拉取/粗筛一律未动，
        // SevereWx.enabled 只换门；存量关过的值迁
        // 移为 severeMergedOff 保留意愿）。
        // v609: 网络歌词兜底已按 wei 的话移去音乐
        // 卡片那边（FEATURES 表 parent=music），AI
        // 卡里不再放这一行。
        // v908: AI 通道按已批准预览（ai-tong-dao-zhong-xin-
        // she-ji-yu-lan）重做本节，归「AI 通道」折叠组：
        // 通道二选一改两张可选卡纵排（单选圆点 + 通道名 +
        // 一行小字，选中青绿描边 + 浅青底），配置收进各
        // 自卡内展开。功能与数据一字不动：通道键
        // aiChannel、Key 加密存取（AiKey）、模型存取、两
        // 侧测试连接逻辑、风险文案、借道状态来源全照旧，
        // 只换容器与控件形态（原分段 seg/aiAicyBox/
        // byokViews 显隐机制退役）。
        final android.content.SharedPreferences aiPrefs =
                getSharedPreferences("flymebobo_ai",
                        MODE_PRIVATE);
        // ---- 系统 AI 卡 ----
        // v1242: 免费卡改硅基流动卡样式（wei 定）——
        // 白卡（通道卡同款）+ 一行标题 + 状态行 +
        // 编辑/删除钮；绿底大卡、绿点、两行选项文
        // 案（副标题 + 旧选项说明）撤掉；风险说明
        // 保留。地址/Key 行不显示在卡上（wei 补：
        // 只显示名称 + 状态；链接已在借道体检显示，
        // 卡上不重复）。
        final LinearLayout aiSysCard = new LinearLayout(this);
        aiSysCard.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable
                aiSysCardBg = new android.graphics.drawable
                        .GradientDrawable();
        aiSysCardBg.setColor(Color.WHITE);
        aiSysCardBg.setStroke(dp(1), L_LINE);
        aiSysCardBg.setCornerRadius(dp(16));
        aiSysCard.setBackground(aiSysCardBg);
        aiSysCard.setPadding(dp(12), dp(10),
                dp(12), dp(10));
        LinearLayout.LayoutParams aiSysCardLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiSysCardLp.topMargin = dp(2);
        aiSysCard.setLayoutParams(aiSysCardLp);
        // v1242: 状态行提前声明（编辑弹窗要读当前
        // 状态文案），配置与挂入仍在下方 body 处。
        final TextView aiAicyStatus = new TextView(this);
        LinearLayout aiSysHead = new LinearLayout(this);
        aiSysHead.setOrientation(LinearLayout.HORIZONTAL);
        aiSysHead.setGravity(Gravity.CENTER_VERTICAL);
        aiSysCard.addView(aiSysHead);
        TextView aiSysName = new TextView(this);
        aiSysName.setText("系统 AI · 免费");
        aiSysName.setTextSize(14);
        aiSysName.setTextColor(L_INK);
        aiSysName.setTypeface(aiSysName.getTypeface(),
                android.graphics.Typeface.BOLD);
        aiSysHead.addView(aiSysName);
        // v1242: 「免费」标（通道卡类型标同款：青
        // 绿描边浅底药丸）。
        TextView aiSysBadge = new TextView(this);
        aiSysBadge.setText("免费");
        aiSysBadge.setTextSize(11);
        aiSysBadge.setTextColor(PILL_TEAL);
        aiSysBadge.setTypeface(aiSysBadge.getTypeface(),
                android.graphics.Typeface.BOLD);
        aiSysBadge.setPadding(dp(7), dp(2), dp(7), dp(2));
        android.graphics.drawable.GradientDrawable
                aiSysBadgeBg = new android.graphics.drawable
                        .GradientDrawable();
        aiSysBadgeBg.setColor(PILL_TEAL_BG);
        aiSysBadgeBg.setStroke(dp(1), PILL_TEAL);
        aiSysBadgeBg.setCornerRadius(dp(999));
        aiSysBadge.setBackground(aiSysBadgeBg);
        LinearLayout.LayoutParams aiSysBadgeLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiSysBadgeLp.leftMargin = dp(6);
        aiSysBadge.setLayoutParams(aiSysBadgeLp);
        aiSysHead.addView(aiSysBadge);
        View aiSysSpacer = new View(this);
        aiSysSpacer.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        aiSysHead.addView(aiSysSpacer);
        // v1242: 编辑/删除钮（硅基卡同款白药丸）——
        // 免费是内置通道：编辑只看通道信息（无可
        // 改字段），删除弹提示、删不掉。
        TextView aiSysEdit = channelCardBtn("编辑");
        aiSysEdit.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showFreeCardInfo(
                                aiAicyStatus.getText()
                                        .toString());
                    }
                });
        aiSysHead.addView(aiSysEdit);
        TextView aiSysDel = channelCardBtn("删除");
        aiSysDel.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        android.widget.Toast.makeText(
                                MainActivity.this,
                                "系统 AI · 免费是内置通道，"
                                        + "不能删除",
                                android.widget.Toast.LENGTH_SHORT)
                                .show();
                    }
                });
        aiSysHead.addView(aiSysDel);
        // v912: 通道指示灯原在此（卡头右上角小圆
        // 点）。v1023: wei 定所有连接绿灯整合进借道
        // 体检块——本卡头不再留灯，aiLampSys 字段改
        // 绑体检块「借道连接」行的灯（见
        // buildHealthBlock），探测与上色逻辑不动。
        final LinearLayout aiSysBody = new LinearLayout(this);
        aiSysBody.setOrientation(LinearLayout.VERTICAL);
        aiSysBody.setPadding(0, dp(6), 0, dp(2));
        aiSysCard.addView(aiSysBody);
        // v1242: 状态行（硅基卡地址/Key 行同位）——
        // 只显示状态，不露地址/Key。
        aiAicyStatus.setText("正在检测超级 Aicy…");
        aiAicyStatus.setTextSize(12);
        aiAicyStatus.setTextColor(L_SUB);
        aiSysBody.addView(aiAicyStatus);
        TextView aiRiskLine = new TextView(this);
        aiRiskLine.setText("借用通道，分析结果可能不准确，仅供参考。");
        aiRiskLine.setTextSize(12.5f);
        aiRiskLine.setTextColor(L_SUB);
        LinearLayout.LayoutParams aiRiskLineLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiRiskLineLp.topMargin = dp(4);
        aiRiskLine.setLayoutParams(aiRiskLineLp);
        aiSysBody.addView(aiRiskLine);
        // v908: 系统 AI 卡整卡置灰（卡内子件不单独登记，
        // 防双重压暗；同 v873 整卡口径）。v1239: 本卡被
        // MultiApiUi.build 重挂进通道区根视图，登记改
        // 到根视图一处（见下方 aiChannelMulti），此处
        // 不再单独登记（父子双登记会压两遍透明度）。
        // v908: 五个输入框先构造（保存按钮的监听要引
        // 用全部五个，局部变量须先声明）；摆位在下方
        // 自带 Key 卡内各行处。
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
        final EditText aiBaseIn = new EditText(this);
        aiBaseIn.setHint("接口地址");
        aiBaseIn.setText(aiPrefs.getString("aiBase",
                "https://api.deepseek.com"));
        aiBaseIn.setTextSize(13);
        aiBaseIn.setTextColor(L_INK);
        aiBaseIn.setHintTextColor(L_SUB);
        aiBaseIn.setSingleLine(true);
        final EditText aiModelIn = new EditText(this);
        aiModelIn.setHint("摘要模型（大而稳）");
        aiModelIn.setText(aiPrefs.getString("aiModel",
                "deepseek-chat"));
        aiModelIn.setTextSize(13);
        aiModelIn.setTextColor(L_INK);
        aiModelIn.setHintTextColor(L_SUB);
        aiModelIn.setSingleLine(true);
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
        // v1154: 语音模型（自带 Key 通道侧设置，wei
        // 定落点在文本模型行之下）——默认硅基流动的
        // CosyVoice2，可改文本；自带 Key 语音合成与
        // 借道失败回退都用它（通道侧是合成参数的源）。
        final EditText aiTtsModelIn = new EditText(this);
        aiTtsModelIn.setHint("语音模型（如 "
                + OwnKeyTts.MODEL_DEFAULT + "）");
        aiTtsModelIn.setText(aiPrefs.getString(
                "aiTtsModel", OwnKeyTts.MODEL_DEFAULT));
        aiTtsModelIn.setTextSize(13);
        aiTtsModelIn.setTextColor(L_INK);
        aiTtsModelIn.setHintTextColor(L_SUB);
        aiTtsModelIn.setSingleLine(true);

        // ---- 自带 Key 卡 ----
        final LinearLayout aiKeyCard = new LinearLayout(this);
        aiKeyCard.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams aiKeyCardLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiKeyCardLp.topMargin = dp(10);
        aiKeyCard.setLayoutParams(aiKeyCardLp);
        aiChannelFoldBlock.addView(aiKeyCard);
        LinearLayout aiKeyHead = new LinearLayout(this);
        aiKeyHead.setOrientation(LinearLayout.HORIZONTAL);
        aiKeyHead.setGravity(Gravity.CENTER_VERTICAL);
        aiKeyHead.setPadding(dp(12), dp(10), dp(12), dp(10));
        aiKeyCard.addView(aiKeyHead);
        FrameLayout aiKeyDot = new FrameLayout(this);
        LinearLayout.LayoutParams aiKeyDotLp =
                new LinearLayout.LayoutParams(dp(20), dp(20));
        aiKeyDotLp.rightMargin = dp(10);
        aiKeyDot.setLayoutParams(aiKeyDotLp);
        final View aiKeyDotRing = new View(this);
        aiKeyDotRing.setLayoutParams(
                new FrameLayout.LayoutParams(dp(20), dp(20)));
        aiKeyDot.addView(aiKeyDotRing);
        final View aiKeyDotInner = new View(this);
        FrameLayout.LayoutParams aiKeyDotInLp =
                new FrameLayout.LayoutParams(dp(10), dp(10));
        aiKeyDotInLp.gravity = Gravity.CENTER;
        aiKeyDotInner.setLayoutParams(aiKeyDotInLp);
        android.graphics.drawable.GradientDrawable aiKeyDotInG =
                new android.graphics.drawable.GradientDrawable();
        aiKeyDotInG.setShape(
                android.graphics.drawable.GradientDrawable.OVAL);
        aiKeyDotInG.setColor(PILL_TEAL);
        aiKeyDotInner.setBackground(aiKeyDotInG);
        aiKeyDot.addView(aiKeyDotInner);
        aiKeyHead.addView(aiKeyDot);
        LinearLayout aiKeyTexts = new LinearLayout(this);
        aiKeyTexts.setOrientation(LinearLayout.VERTICAL);
        aiKeyTexts.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        TextView aiKeyName = new TextView(this);
        aiKeyName.setText("自带 Key");
        aiKeyName.setTextSize(14);
        aiKeyName.setTextColor(L_INK);
        aiKeyName.setTypeface(aiKeyName.getTypeface(),
                android.graphics.Typeface.BOLD);
        aiKeyTexts.addView(aiKeyName);
        TextView aiKeySub = new TextView(this);
        aiKeySub.setText("硅基流动等兼容接口，Key 加密存本机");
        aiKeySub.setTextSize(12);
        aiKeySub.setTextColor(L_SUB);
        aiKeyTexts.addView(aiKeySub);
        aiKeyHead.addView(aiKeyTexts);
        // v912: 通道指示灯原在此。v1023: 同系统 AI
        // 卡——灯整合进借道体检块，aiLampKey 改绑体
        // 检块「自带 Key」行的灯，本卡头不再留灯。
        final LinearLayout aiKeyBody = new LinearLayout(this);
        aiKeyBody.setOrientation(LinearLayout.VERTICAL);
        aiKeyBody.setPadding(dp(12), 0, dp(12), dp(12));
        aiKeyCard.addView(aiKeyBody);
        TextView aiKeyLabel = new TextView(this);
        aiKeyLabel.setText("API Key");
        aiKeyLabel.setTextSize(12.5f);
        aiKeyLabel.setTextColor(L_SUB);
        aiKeyBody.addView(aiKeyLabel);
        LinearLayout aiKeyRow = new LinearLayout(this);
        aiKeyRow.setOrientation(LinearLayout.HORIZONTAL);
        aiKeyRow.setGravity(Gravity.CENTER_VERTICAL);
        aiKeyBody.addView(aiKeyRow);
        aiKeyIn.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        aiKeyRow.addView(aiKeyIn);
        // v908: 保存改 Key 行右侧文字钮（原整宽「保存
        // AI 设置」钮）——落盘内容与回拨逻辑一字不动。
        final TextView aiSave = new TextView(this);
        aiSave.setText("保存");
        aiSave.setTextSize(13);
        aiSave.setTextColor(PILL_TEAL);
        aiSave.setTypeface(aiSave.getTypeface(),
                android.graphics.Typeface.BOLD);
        aiSave.setPadding(dp(10), dp(4), dp(4), dp(4));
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
                        .putString("aiTtsModel",
                                aiTtsModelIn.getText()
                                        .toString().trim())
                        .apply();
                // v1154: 保存后把自带 Key 语音的非密
                // 四值同步进镜像（SystemUI 凭它判自
                // 带 Key 语音可用；Key 本体不递）。
                OwnKeyTtsBridge.syncMirror(
                        MainActivity.this, "app");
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
                // v912: 保存后强制重测 BYOK 通道点灯
                // （Key 刚改，绕 30 秒节流）。
                maybeAutoProbeAi(true);
            }
        });
        aiKeyRow.addView(aiSave);
        // v614: wei 的硅基流动邀请链接（他本人提供）：
        // 没 Key 的用户点此注册，双方都有免费额度。
        // v908: 文案随预览改短行（点开目标不变）。
        TextView aiInvite = new TextView(this);
        aiInvite.setText("邀请链接 cloud.siliconflow.cn/i/9B788WmL");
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
        aiKeyBody.addView(aiInvite);
        TextView aiBaseLabel = new TextView(this);
        aiBaseLabel.setText("接口地址");
        aiBaseLabel.setTextSize(12.5f);
        aiBaseLabel.setTextColor(L_SUB);
        aiKeyBody.addView(aiBaseLabel);
        aiKeyBody.addView(aiBaseIn);
        TextView aiModelLabel = new TextView(this);
        aiModelLabel.setText("摘要模型");
        aiModelLabel.setTextSize(12.5f);
        aiModelLabel.setTextColor(L_SUB);
        LinearLayout.LayoutParams aiModelLabelLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiModelLabelLp.topMargin = dp(8);
        aiModelLabel.setLayoutParams(aiModelLabelLp);
        aiKeyBody.addView(aiModelLabel);
        LinearLayout aiModelRow = new LinearLayout(this);
        aiModelRow.setOrientation(LinearLayout.HORIZONTAL);
        aiModelRow.setGravity(Gravity.CENTER_VERTICAL);
        aiKeyBody.addView(aiModelRow);
        aiModelIn.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        aiModelRow.addView(aiModelIn);
        // v908: 选模型改行内小钮（原整宽竖排钮，拉
        // /models 点选的逻辑不变）。
        TextView aiPickSummary = buildWhitePillButton(
                "选模型", PILL_TEAL);
        LinearLayout.LayoutParams aiPickLp1 =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        aiPickLp1.leftMargin = dp(8);
        aiModelRow.addView(aiPickSummary, aiPickLp1);
        TextView aiModelFastLabel = new TextView(this);
        aiModelFastLabel.setText("打标模型");
        aiModelFastLabel.setTextSize(12.5f);
        aiModelFastLabel.setTextColor(L_SUB);
        LinearLayout.LayoutParams aiModelFastLabelLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiModelFastLabelLp.topMargin = dp(8);
        aiModelFastLabel.setLayoutParams(aiModelFastLabelLp);
        aiKeyBody.addView(aiModelFastLabel);
        LinearLayout aiModelFastRow = new LinearLayout(this);
        aiModelFastRow.setOrientation(LinearLayout.HORIZONTAL);
        aiModelFastRow.setGravity(Gravity.CENTER_VERTICAL);
        aiKeyBody.addView(aiModelFastRow);
        aiModelFastIn.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        aiModelFastRow.addView(aiModelFastIn);
        TextView aiPickFast = buildWhitePillButton(
                "选模型", PILL_TEAL);
        LinearLayout.LayoutParams aiPickLp2 =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        aiPickLp2.leftMargin = dp(8);
        aiModelFastRow.addView(aiPickFast, aiPickLp2);
        TextView aiManualModelLabel = new TextView(this);
        aiManualModelLabel.setText("手动识别模型");
        aiManualModelLabel.setTextSize(12.5f);
        aiManualModelLabel.setTextColor(L_SUB);
        LinearLayout.LayoutParams aiManualModelLabelLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiManualModelLabelLp.topMargin = dp(8);
        aiManualModelLabel.setLayoutParams(aiManualModelLabelLp);
        aiKeyBody.addView(aiManualModelLabel);
        LinearLayout aiManualModelRow = new LinearLayout(this);
        aiManualModelRow.setOrientation(LinearLayout.HORIZONTAL);
        aiManualModelRow.setGravity(Gravity.CENTER_VERTICAL);
        aiKeyBody.addView(aiManualModelRow);
        aiManualModelIn.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        aiManualModelRow.addView(aiManualModelIn);
        TextView aiPickManual = buildWhitePillButton(
                "选模型", PILL_TEAL);
        LinearLayout.LayoutParams aiPickLp3 =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        aiPickLp3.leftMargin = dp(8);
        aiManualModelRow.addView(aiPickManual, aiPickLp3);
        // v1154: 通道侧语音两行（wei 定：文本模型行
        // 之下）——「语音模型」可改文本（随保存钮落
        // 盘 aiTtsModel）；「音色」点开通道音色名单
        // 页（预置区＋克隆区，含上传克隆入口）。自
        // 带 Key 语音合成与回退一律用这套通道侧配置。
        TextView aiTtsModelLabel = new TextView(this);
        aiTtsModelLabel.setText("语音模型");
        aiTtsModelLabel.setTextSize(12.5f);
        aiTtsModelLabel.setTextColor(L_SUB);
        LinearLayout.LayoutParams aiTtsModelLabelLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiTtsModelLabelLp.topMargin = dp(8);
        aiTtsModelLabel.setLayoutParams(
                aiTtsModelLabelLp);
        aiKeyBody.addView(aiTtsModelLabel);
        // v1155: 语音模型改可选＋可改（wei 定）——
        // 框照样能手填任意模型名，右侧「选模型」
        // 钮给预置清单（硅基流动官方名三款）点选
        // 填充；随保存钮落盘的路径不变。
        LinearLayout aiTtsModelRow = new LinearLayout(this);
        aiTtsModelRow.setOrientation(
                LinearLayout.HORIZONTAL);
        aiTtsModelRow.setGravity(Gravity.CENTER_VERTICAL);
        aiKeyBody.addView(aiTtsModelRow);
        aiTtsModelIn.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        aiTtsModelRow.addView(aiTtsModelIn);
        TextView aiPickTtsModel = buildWhitePillButton(
                "选模型", PILL_TEAL);
        LinearLayout.LayoutParams aiPickTtsLp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        aiPickTtsLp.leftMargin = dp(8);
        aiTtsModelRow.addView(aiPickTtsModel,
                aiPickTtsLp);
        aiPickTtsModel.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        final String[] items =
                                new String[OwnKeyTts
                                        .MODEL_PRESETS.length];
                        for (int i = 0; i < items.length;
                                i++) {
                            items[i] = OwnKeyTts
                                            .MODEL_PRESET_NAMES[i]
                                    + "\n" + OwnKeyTts
                                            .MODEL_PRESETS[i];
                        }
                        new android.app.AlertDialog
                                .Builder(MainActivity.this)
                                .setTitle("语音模型（点选填"
                                        + "入，也可在框里手"
                                        + "填任意模型名）")
                                .setItems(items,
                                        new android.content
                                                .DialogInterface
                                                .OnClickListener() {
                                            @Override
                                            public void onClick(
                                                    android.content
                                                            .DialogInterface d,
                                                    int w) {
                                                aiTtsModelIn
                                                        .setText(
                                                                OwnKeyTts
                                                                        .MODEL_PRESETS[w]);
                                            }
                                        })
                                .show();
                    }
                });
        TextView aiTtsVoiceLabel = new TextView(this);
        aiTtsVoiceLabel.setText("音色（自带 Key 通道）");
        aiTtsVoiceLabel.setTextSize(12.5f);
        aiTtsVoiceLabel.setTextColor(L_SUB);
        LinearLayout.LayoutParams aiTtsVoiceLabelLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiTtsVoiceLabelLp.topMargin = dp(8);
        aiTtsVoiceLabel.setLayoutParams(
                aiTtsVoiceLabelLp);
        aiKeyBody.addView(aiTtsVoiceLabel);
        LinearLayout aiTtsVoiceRow = new LinearLayout(this);
        aiTtsVoiceRow.setOrientation(
                LinearLayout.HORIZONTAL);
        aiTtsVoiceRow.setGravity(Gravity.CENTER_VERTICAL);
        aiTtsVoiceRow.setPadding(0, dp(6), 0, dp(6));
        aiKeyBody.addView(aiTtsVoiceRow);
        final TextView aiTtsVoiceValTv = new TextView(this);
        aiTtsVoiceValTv.setText(OwnKeyTts
                .voiceDisplayNameForModel(
                        aiPrefs.getString("aiTtsModel", ""),
                        aiPrefs.getString("aiTtsVoice", ""),
                        aiPrefs.getString(
                                "aiTtsClones", "")));
        aiTtsVoiceValTv.setTextSize(13.5f);
        aiTtsVoiceValTv.setTextColor(L_INK);
        aiTtsVoiceValTv.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        aiTtsVoiceRow.addView(aiTtsVoiceValTv);
        aiTtsVoiceVal = aiTtsVoiceValTv;
        TextView aiTtsVoiceGo = new TextView(this);
        aiTtsVoiceGo.setText("选音色 ›");
        aiTtsVoiceGo.setTextSize(13);
        aiTtsVoiceGo.setTextColor(PILL_TEAL);
        aiTtsVoiceRow.addView(aiTtsVoiceGo);
        aiTtsVoiceRow.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        try {
                            startActivity(
                                    new android.content.Intent(
                                            MainActivity.this,
                                            AiTtsVoiceActivity.class));
                        } catch (Throwable ignored) {
                        }
                    }
                });
        aiPickSummary.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        fetchAiModels(
                                aiBaseIn.getText().toString(),
                                aiKeyIn.getText().toString(), 0,
                                aiModelIn);
                    }
                });
        aiPickFast.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        fetchAiModels(
                                aiBaseIn.getText().toString(),
                                aiKeyIn.getText().toString(), 1,
                                aiModelFastIn);
                    }
                });
        aiPickManual.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        fetchAiModels(
                                aiBaseIn.getText().toString(),
                                aiKeyIn.getText().toString(), 2,
                                aiManualModelIn);
                    }
                });
        // v908: 自带 Key 卡整卡登记整卡置灰（同系统 AI
        // 卡口径，卡内子件不单独登记）。
        lightAiSubViews.put("aiKeyCard", aiKeyCard);
        // v1200 多 API 架构＋v1201 免费卡合并：旧自
        // 带 Key 卡退役隐藏（配置已迁移为卡＋功能
        // 指派），通道组卡片区第一张是系统 AI·免费
        // 卡，其后 API 卡只展示管理、功能行逐行选
        // 卡选模型。免费行为不变、不通走功能行设置
        // 好的配置不变。通道行切换回调刷新本卡选中
        // 态（refreshAiChannel 下方定义，经 holder）。
        aiKeyCard.setVisibility(View.GONE);
        // v1242: 免费卡只展示名称/状态/风险说明（排通
        // 道组第一个），不再点选、不设全局优先；选免
        // 费/付费在各功能行选卡里定。地址/Key 行不在
        // 卡上显示（链接已在借道体检显示，不重复）。
        // v1239: 通道区根视图整棵登记置灰（API 卡 + 八
        // 个功能行；免费卡在根里，不再单登）。
        View aiChannelMulti = MultiApiUi.build(
                this, aiSysCard, null);
        aiChannelFoldBlock.addView(aiChannelMulti);
        lightAiSubViews.put("aiChannelMulti",
                aiChannelMulti);
        // v1242: 绿底大卡与绿点已撤（白卡在构造时
        // 定好）；只留状态探测。
        aiSysBody.setVisibility(View.VISIBLE);
        pingAiAicyStatus(aiAicyStatus);
        // v1023: 借道体检详情块（两张通道卡之后、
        // 说明文案之前）——两通道灯自卡头迁入本块，
        // 状态全是现读（见 buildHealthBlock）。
        buildHealthBlock();
        refreshHealthViews();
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
        aiChannelFoldBlock.addView(aiNote);
        lightAiSubViews.put("aiNote", aiNote);
        // v914: 来源标签开关（wei 定：放 AI 通道组
        // 里，默认开）——面板共享槽的摘要/心语与识
        // 别忙碌药丸据此决定挂不挂免费/付费标；判
        // 定在 BubbleWindow（FeatureFlags.aiSrcTag），
        // 本行只管开关本体。
        aiChannelFoldBlock.addView(hairline());
        View aiSrcTagRowV = buildSubSwitch(new Feature(
                "aiSrcTag", "来源标签",
                null,
                "", Color.rgb(37, 99, 235), "标", true, null));
        aiSrcTagRow = aiSrcTagRowV;
        lightAiSubViews.put("aiSrcTag", aiSrcTagRowV);
        aiChannelFoldBlock.addView(aiSrcTagRowV);
        // v928: Agent 供血小节（wei 定双通道）——给
        // 超级 Aicy 的对话 Agent 换数据源：开关 +
        // 模式二选一（免费走 Aicy 自家通道 / 自带
        // Key 走上方自带 Key 卡的接口与模型，不另存
        // 一套）。执行在 Aicy 进程（AgentSwap/
        // SwapCore，探针 v0.35 验通后移植），配置由
        // NS 整包广播推送；本节只落设置。默认免费、
        // 不做自动回退（wei 定）。
        aiChannelFoldBlock.addView(hairline());
        // v974: 大类头「超级Aicy」+ 内容块（wei 定结
        // 构：大类 › 子类小节「超级Aicy供血」› 三开
        // 关及供血模式行）——头沿用折叠组头同款（标
        // 题+旋转箭头），只做展开收起、不带开关不带
        // 副文案；默认收起；小节以下各行改装进本块。
        TextView[] aiSuperChevOut = new TextView[1];
        LinearLayout aiSuperHead = buildFoldGroupHead(
                "超级Aicy", aiSuperChevOut,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setAiSuperFoldExpanded(
                                !aiSuperFoldOpen[0]);
                    }
                });
        aiSuperFoldChev = aiSuperChevOut[0];
        lightAiSubViews.put("aiSuperFoldHead",
                aiSuperHead);
        aiChannelFoldBlock.addView(aiSuperHead);
        aiSuperFoldBlock = buildFoldGroupBlock();
        aiChannelFoldBlock.addView(aiSuperFoldBlock);
        // v1234: 「借道优先」独立开关摘除——语音走
        // 免费还是付费由通道组语音行选卡定（选免费
        // 借道先行回落付费、选付费直走付费）。
        TextView agentSwapLabel = new TextView(this);
        agentSwapLabel.setText("超级Aicy供血");
        agentSwapLabel.setTextSize(13);
        agentSwapLabel.setTextColor(L_SUB);
        agentSwapLabel.setPadding(dp(2), dp(10), dp(2),
                dp(2));
        lightAiSubViews.put("agentSwapLabel",
                agentSwapLabel);
        aiSuperFoldBlock.addView(agentSwapLabel);
        View agentSwapRowV = buildSubSwitch(new Feature(
                "agentSwap", "超级Aicy换供血",
                "开启后 Aicy 对话 Agent 改走下方选的"
                        + "通道；关掉恢复 Aicy 原生",
                "", Color.rgb(13, 159, 138), "供", false,
                null));
        agentSwapRow = agentSwapRowV;
        lightAiSubViews.put("agentSwap", agentSwapRowV);
        aiSuperFoldBlock.addView(agentSwapRowV);
        // v1234: 供血模式 chips 摘除——超级 Aicy 行
        // 选免费/付费即供血模式（镜像同步见
        // MultiApi.syncRowMirrors）。
        // v955: 「Aicy 任务机器人」开关叠加在供血模
        // 式 chips 下面（wei 定名与位置）：开它，Aicy
        // 的 Agent 就多一只任务机器人的手——工具
        // dispatch_task_robot 由模块注册进 Aicy 的
        // 工具表，派发走 sceneengine 的瘦身派发线。
        // 门控 = 供血开 && 本开关开；供血关时本行
        // 按主从口径置灰（refreshRobotToolLinkage）。
        // 键 aicyRobotTool 默认关；配置随供血整包推
        // 送给 Aicy 进程，镜像一行外科同步（v953
        // 同法）。
        View robotToolHair = new View(this);
        robotToolHair.setBackgroundColor(Color.rgb(241, 245, 249));
        LinearLayout.LayoutParams rthp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(1));
        rthp.topMargin = dp(8);
        robotToolHair.setLayoutParams(rthp);
        aiSuperFoldBlock.addView(robotToolHair);
        View robotToolRowV = buildSubSwitch(
                new Feature("aicyRobotTool",
                        "Aicy 任务机器人",
                        "让 Aicy 的 Agent 能把应用内操作"
                                + "交给任务机器人执行。需先"
                                + "开启上面的换供血。",
                        "", Color.rgb(13, 159, 138),
                        "机", false, null));
        aicyRobotToolRow = robotToolRowV;
        lightAiSubViews.put("aicyRobotTool",
                robotToolRowV);
        aiSuperFoldBlock.addView(robotToolRowV);
        refreshRobotToolLinkage();
        // v956: 「任务机器人换供血」开关叠在「Aicy
        // 任务机器人」行下面（wei 定名与位置）：开
        // 它，任务机器人逐步决策的原装 GUI 大脑改
        // 走我们的通道（免费=借识图 / 自带 Key=
        // 视觉模型），替换点在机器人进程的
        // PredictBrain、决策层在 Aicy 进程的
        // RobotBrain。门控 = 本开关开（与机器人工
        // 具开关互不从属）；供血关时整段按主从口径
        // 置灰（refreshRobotBrainLinkage）。键
        // robotBrainSwap 默认关、robotBrainMode 默
        // 认 free；配置随供血整包推送，镜像两行外
        // 科同步（v953 同法）。
        View robotBrainHair = new View(this);
        robotBrainHair.setBackgroundColor(Color.rgb(241, 245, 249));
        LinearLayout.LayoutParams rbhp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(1));
        rbhp.topMargin = dp(8);
        robotBrainHair.setLayoutParams(rbhp);
        aiSuperFoldBlock.addView(robotBrainHair);
        View robotBrainRowV = buildSubSwitch(
                new Feature("robotBrainSwap",
                        "任务机器人换供血",
                        "让任务机器人逐步决策改走下方"
                                + "选的通道。需先开启上面的"
                                + "换供血。",
                        "", Color.rgb(13, 159, 138),
                        "脑", false, null));
        robotBrainSwapRow = robotBrainRowV;
        lightAiSubViews.put("robotBrainSwap",
                robotBrainRowV);
        aiSuperFoldBlock.addView(robotBrainRowV);
        // v975: 作用域未检测提示行（默认藏）：换
        // 供血开了却没等到 taskagent 侧活信号时，
        // 多半是 LSPosed 作用域没勾任务机器人——
        // 代勾不了，给一行红字指路（显隐逻辑在
        // updateBrainScopeHint，跟供血灯同节奏）。
        robotBrainScopeHint = new TextView(this);
        robotBrainScopeHint.setText("未检测到任务"
                + "机器人：请在 LSPosed 作用域里给"
                + "模块勾上『任务机器人』");
        robotBrainScopeHint.setTextColor(
                Color.rgb(217, 45, 32));
        robotBrainScopeHint.setTextSize(11.5f);
        robotBrainScopeHint.setPadding(dp(2), dp(4),
                dp(2), dp(2));
        robotBrainScopeHint.setVisibility(View.GONE);
        lightAiSubViews.put("robotBrainScopeHint",
                robotBrainScopeHint);
        aiSuperFoldBlock.addView(robotBrainScopeHint);
        // v1234: 换供血模式 chips 摘除——任务机器
        // 人行选免费/付费即换供血模式。
        refreshRobotBrainLinkage();
        refreshAgentSwapLinkage();
        // v960: 供血灯按现有见证先上一遍色（展开触
        // 发会再走带 nudging 的检测编排）。
        evaluateSupplyLamps();
        // v805: 手动识别四行（wei 定：从轻气泡卡搬
        // 进 AI 卡——它本来就是 AI 功能；再拆成文
        // 字/图片两个入口、各带一个快速思考开关，
        // 四开关默认全开）。文字入口沿用老 pref
        // manualRecognize（老用户已存值直接继
        // 承），管识屏「识别」/分享/长按图标三入
        // 口；图片入口新 pref manualRecognize
        // Image，只管识图键。快速行从属各自入口
        // 行：入口关 → 快速行置灰（refreshManual
        // Linkage）。四行与通道无关、哪边通道都能拨。
        // v908: 四行归「手动识别」折叠组，原节题由组
        // 头取代（组头已登记整卡置灰）。
        manualTextRow = buildSubSwitch(new Feature(
                "manualRecognize", "文字识别",
                "识屏选字菜单里点「识别」认文字；分享 / 长按图标快捷方式也能送进来认",
                "", Color.rgb(37, 99, 235), "文", true,
                null));
        lightAiSubViews.put("manualRecognize",
                manualTextRow);
        aiManualFoldBlock.addView(manualTextRow);
        aiManualFoldBlock.addView(hairline());
        manualTextFastRow = buildSubSwitch(new Feature(
                "manualTextFast", "文字识别快速思考",
                null,
                "", Color.rgb(37, 99, 235), "速", true,
                null));
        aiManualFoldBlock.addView(manualTextFastRow);
        aiManualFoldBlock.addView(hairline());
        manualImageRow = buildSubSwitch(new Feature(
                "manualRecognizeImage", "图片识别",
                null,
                "", Color.rgb(37, 99, 235), "图", true,
                null));
        lightAiSubViews.put("manualRecognizeImage",
                manualImageRow);
        aiManualFoldBlock.addView(manualImageRow);
        aiManualFoldBlock.addView(hairline());
        manualImageFastRow = buildSubSwitch(new Feature(
                "manualImageFast", "图片识别快速思考",
                null,
                "", Color.rgb(37, 99, 235), "速", true,
                null));
        aiManualFoldBlock.addView(manualImageFastRow);
        refreshManualLinkage();
        // v628: 摘要形象（wei 定：默认什么都没有，想要
        // 的人自己设）——头像 + 名字，存在
        // /sdcard/flymebobo/persona.png / persona.txt，
        // SystemUI 侧摘要卡与摘要药丸读取展示。
        // v1151: 整段自「摘要与打标」组迁出、改名
        // 「AI 形象」独立组（组头即标题，原节题行
        // 摘除）；块内四件：头像 / 她的名字 / 她对
        // 用户的称呼 / 播报音色。功能一字不动。
        // v1153: 语速 / 音调两行也搬入，共六件。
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
        aiPersonaFoldBlock.addView(personaRow);
        lightAiSubViews.put("personaRow", personaRow);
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
        aiPersonaFoldBlock.addView(personaBtns);
        lightAiSubViews.put("personaBtns", personaBtns);
        // v1151: 她对用户的称呼（自定义称谓）——
        // 与「她的名字」分开：这个填的是她怎么叫
        // 你。v1189 起口径扩大：不再注入摘要提示
        // 词，改由播报口（VoiceAnnouncer 交付点）
        // 对全部语音播报的出声文本统一在句首加
        // 「{称谓}，」（显示文字不加）；留空 = 不
        // 带称呼。存 flymebobo_ai 的
        // aiSummaryCallName + 镜像 callname.txt
        // 供 SystemUI 侧读。
        aiPersonaFoldBlock.addView(hairline());
        TextView callLabel = new TextView(this);
        callLabel.setText("她对你的称呼");
        callLabel.setTextSize(13);
        callLabel.setTextColor(L_SUB);
        android.widget.LinearLayout.LayoutParams callLabelLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        callLabelLp.topMargin = dp(10);
        callLabel.setLayoutParams(callLabelLp);
        aiPersonaFoldBlock.addView(callLabel);
        lightAiSubViews.put("personaCallLabel", callLabel);
        android.widget.LinearLayout callRow =
                new android.widget.LinearLayout(this);
        callRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        callRow.setGravity(
                android.view.Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams callRowLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        callRowLp.topMargin = dp(6);
        callRow.setLayoutParams(callRowLp);
        personaCallIn = new EditText(this);
        personaCallIn.setHint("比如：哥哥（可空）");
        personaCallIn.setSingleLine(true);
        personaCallIn.setTextSize(14);
        personaCallIn.setText(aiPrefs.getString(
                "aiSummaryCallName", ""));
        personaCallIn.setBackground(rounded(
                Color.rgb(243, 244, 246), dp(10)));
        personaCallIn.setPadding(dp(10), dp(7), dp(10), dp(7));
        android.widget.LinearLayout.LayoutParams callInLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        personaCallIn.setLayoutParams(callInLp);
        callRow.addView(personaCallIn);
        TextView callSave = buildWhitePillButton(
                "保存称呼", PILL_TEAL);
        android.widget.LinearLayout.LayoutParams callSaveLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        callSaveLp.leftMargin = dp(8);
        callSave.setLayoutParams(callSaveLp);
        callSave.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String call = personaCallIn.getText()
                                .toString().trim();
                        aiPrefs.edit().putString(
                                "aiSummaryCallName", call)
                                .apply();
                        callNameWriteMirror();
                        Toast.makeText(MainActivity.this,
                                "已保存", Toast.LENGTH_SHORT)
                                .show();
                    }
                });
        callRow.addView(callSave);
        aiPersonaFoldBlock.addView(callRow);
        lightAiSubViews.put("personaCallRow", callRow);
        TextView callNote = new TextView(this);
        callNote.setText("用在全部语音播报里：填了，每句播报开头都会带上这个称呼；留空就不带称呼。");
        callNote.setTextSize(11.5f);
        callNote.setTextColor(L_SUB);
        callNote.setPadding(0, dp(4), 0, dp(2));
        aiPersonaFoldBlock.addView(callNote);
        lightAiSubViews.put("personaCallNote", callNote);
        // v1151: 播报音色行自语音播报小节整行搬入
        // 本块（存储键 voiceSpeaker 与试听行为一
        // 字不动、纯 UI 搬家；原位置不留副本）。
        aiPersonaFoldBlock.addView(hairline());
        View voiceSpeakerRow = buildVoiceSpeakerRow();
        aiPersonaFoldBlock.addView(voiceSpeakerRow);
        searchTargets.put("remindVoiceSpeaker",
                voiceSpeakerRow);
        // v1239: 播报音色行是 AI 行（AI 合成音色 id；
        // 语速/音调走系统 TTS 不登记、试听 v994 定
        // 了不登记置灰联动）。
        lightAiSubViews.put("voiceSpeaker",
                voiceSpeakerRow);
        // v1153: 语速/音调两行自语音播报小节整行
        // 搬入本块、排音色行之下（wei 定）——存储
        // 键 voiceRate / voicePitch 与落盘/镜像/
        // 广播/试听行为一字不动、纯 UI 搬家；原
        // 位置不留副本，搜索登记随行迁到本块。
        // AI 形象块自此六件：头像／名字／称呼／
        // 音色／语速／音调。
        aiPersonaFoldBlock.addView(hairline());
        View voiceRateRow = buildVoiceRateRow();
        aiPersonaFoldBlock.addView(voiceRateRow);
        searchTargets.put("remindVoiceRate",
                voiceRateRow);
        aiPersonaFoldBlock.addView(hairline());
        View voicePitchRow = buildVoicePitchRow();
        aiPersonaFoldBlock.addView(voicePitchRow);
        searchTargets.put("remindVoicePitch",
                voicePitchRow);
        TextView personaNote = new TextView(this);
        personaNote.setText("她开口说话的地方会带上这个头像和名字：摘要、心语、消息提醒这些。默认不设置，就维持现在这样、不带形象。");
        personaNote.setTextSize(11.5f);
        personaNote.setTextColor(L_SUB);
        personaNote.setPadding(0, dp(4), 0, dp(2));
        aiPersonaFoldBlock.addView(personaNote);
        lightAiSubViews.put("personaNote", personaNote);
        refreshPersonaPreview();
        refreshAiGreyAll();
        return card;
    }

    /** v726: BYOK 连通测试——用当前填的地址+Key+摘要模
     * 型发一条最小 chat 请求（user 只说 ping、max_tokens
     * 16），App 进程 HTTP 直连（与 fetchAiModels 同一套
     * 线程/回主线程模式）。失败原因（HTTP 状态码/异
     * 常原文）写 FileLog，不吞。
     * v912: 改自动探测——结果不弹 Toast，只经回调点
     * 通道卡指示灯（绿/红）；配置为空直接判失败（红
     * 灯）。探测不落盘、不改任何设置。 */
    private void probeAiConnection(String base, String key,
            String model, final Runnable onOk,
            final Runnable onFail) {
        final String b = base == null ? "" : base.trim()
                .replaceAll("/+$", "");
        final String k = key == null ? "" : key.trim();
        final String m = model == null ? "" : model.trim();
        if (b.isEmpty() || k.isEmpty() || m.isEmpty()) {
            FileLog.i("API probe skip empty-config");
            // v1023: 体检簿（App 侧）记一笔未配置，
            // Key 行据此显灰「未配置」而不是红。
            try {
                getSharedPreferences("flymebobo_ai",
                        MODE_PRIVATE).edit()
                        .putLong("keyTestAt",
                                System.currentTimeMillis())
                        .putBoolean("keyTestOk", false)
                        .putLong("keyTestMs", 0)
                        .putString("keyTestErr",
                                "empty-config")
                        .apply();
            } catch (Throwable ignored) {
            }
            onFail.run();
            return;
        }
        aiKeyProbeRunning = true;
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
                        aiKeyProbeRunning = false;
                        // v1023: 体检簿（App 侧）记一
                        // 笔 Key 测试结果（成败/耗时/
                        // 原始 err，显示侧翻人话）。
                        try {
                            getSharedPreferences(
                                    "flymebobo_ai",
                                    MODE_PRIVATE).edit()
                                    .putLong("keyTestAt",
                                            System
                                                    .currentTimeMillis())
                                    .putBoolean("keyTestOk",
                                            fReply != null)
                                    .putLong("keyTestMs", ms)
                                    .putString("keyTestErr",
                                            fErr == null
                                                    ? ""
                                                    : fErr)
                                    .apply();
                        } catch (Throwable ignored) {
                        }
                        if (fReply != null) {
                            onOk.run();
                        } else {
                            onFail.run();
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
        bg.setCornerRadius(dp(20));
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
     * 呼吸灯常亮已升「常用」、消息提醒/昨日回顾
     * 已归「提醒」（v1253：每日早报已摘除）。v838: 信息卡片 / 今日卡 / 音乐卡片三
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
        final TextView chev = lightChevOut[0];
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(2), dp(16), dp(12));
        body.setVisibility(View.GONE);
        card.addView(body);
        lightBody = body;
        lightChev = chev;
        // v1203: 卡折叠记住状态（uistate 小账）。
        final boolean[] expanded = new boolean[]{
                SettingsUi.foldGet(this, "card_light", false)};
        body.setTag(expanded);
        body.setVisibility(expanded[0] ? View.VISIBLE
                : View.GONE);
        chev.setRotation(expanded[0] ? -90f : 90f);
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                expanded[0] = !expanded[0];
                body.setVisibility(expanded[0]
                        ? View.VISIBLE : View.GONE);
                setChevronExpanded(chev, expanded[0]);
                SettingsUi.foldPut(MainActivity.this,
                        "card_light", expanded[0]);
            }
        });

        // v907: wei 定——本卡按对象分三组折叠：「呼
        // 吸灯」组（位置/形态/光效/细条长度/竖屏位
        // 置/横屏位置/颜色）、「气泡」组（气泡显示/
        // 弹出通知跟随/药丸位置）、「面板」组（面板
        // 颜色/五杆/卡片透明度调整子组）。全卡 14 项
        // 正好分完、无平铺剩余；三组默认收起，组头
        // 与卡片透明度调整同款。以下各项的构建顺序
        // 不变、只是 addView 改投所在组的内容块，键/
        // 联动/条件显隐/数值一字不动。
        TextView[] dotFoldChevOut = new TextView[1];
        body.addView(buildFoldGroupHead("呼吸灯",
                isOn("lightDotSteady") ? "常亮" : "有消息亮",
                dotFoldChevOut, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setDotFoldExpanded(!dotFoldOpen[0]);
                    }
                }));
        dotFoldChev = dotFoldChevOut[0];
        dotFoldBlock = buildFoldGroupBlock();
        body.addView(dotFoldBlock);
        TextView[] pillFoldChevOut = new TextView[1];
        body.addView(buildFoldGroupHead("气泡",
                isOn("notif") ? "已开启" : "已关",
                pillFoldChevOut, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setPillFoldExpanded(!pillFoldOpen[0]);
                    }
                }));
        pillFoldChev = pillFoldChevOut[0];
        pillFoldBlock = buildFoldGroupBlock();
        body.addView(pillFoldBlock);
        TextView[] panelFoldChevOut = new TextView[1];
        body.addView(buildFoldGroupHead("面板",
                null,
                panelFoldChevOut, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setPanelFoldExpanded(!panelFoldOpen[0]);
                    }
                }));
        panelFoldChev = panelFoldChevOut[0];
        panelFoldBlock = buildFoldGroupBlock();
        body.addView(panelFoldBlock);

        // v878: 到达药丸「气泡显示」三档自「面板卡
        // 片」卡迁来本卡（wei 令：放到呼吸灯这边、
        // 且排本卡第一个）——与 AI 卡那套同名、同
        // 文案、同款 chips，只是这边管普通通知的到
        // 达药丸：一直显示 = 一直闪到打开面板；闪
        // 几下 = 现行一轮（默认）；不显示 = 边缘不
        // 闪、只收纳 + 角标。键 pillShow 不变。
        // v907: 按 wei 新令调整——气泡显示不再平铺
        // 卡首，收进「气泡」组排组内第一（v878 的平
        // 铺第一口径就此作废）。
        LinearLayout pillShowBox = new LinearLayout(this);
        pillShowBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams psBoxLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        psBoxLp.topMargin = dp(2);
        pillShowBox.setLayoutParams(psBoxLp);
        TextView pillShowLabel = new TextView(this);
        pillShowLabel.setText("气泡显示");
        pillShowLabel.setTextSize(14);
        pillShowLabel.setTextColor(L_INK);
        pillShowBox.addView(pillShowLabel);
        LinearLayout pillShowRow = new LinearLayout(this);
        pillShowRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams psRowLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        psRowLp.topMargin = dp(6);
        pillShowRow.setLayoutParams(psRowLp);
        pillShowChips.clear();
        pillShowRow.addView(buildPillShowChip(
                "always", "一直显示"));
        pillShowRow.addView(buildPillShowChip(
                "few", "闪几下"));
        pillShowRow.addView(buildPillShowChip(
                "never", "不显示"));
        pillShowBox.addView(pillShowRow);
        this.pillShowBox = pillShowBox;
        // v907: 气泡显示入「气泡」组（组内第一）；原
        // 平铺时的分隔发丝线随平铺取消。
        pillFoldBlock.addView(pillShowBox);
        refreshPillShowChips();

        TextView posLabel = new TextView(this);
        posLabel.setText("呼吸灯位置（也可以直接拖呼吸灯）");
        posLabel.setTextSize(13);
        posLabel.setTextColor(L_INK);
        posLabel.setTypeface(posLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        // v878: 上方多了气泡显示段，补个上边距与
        // 分隔线拉开（原先它是本卡第一行、无边距）。
        LinearLayout.LayoutParams posLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        posLp.topMargin = dp(10);
        posLabel.setLayoutParams(posLp);
        dotFoldBlock.addView(posLabel);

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
        dotFoldBlock.addView(sideRow);
        LinearLayout bandRow = new LinearLayout(this);
        bandRow.setOrientation(LinearLayout.HORIZONTAL);
        bandRow.addView(buildLightPosChip("band0", "靠上"));
        bandRow.addView(buildLightPosChip("band1", "中间"));
        bandRow.addView(buildLightPosChip("band2", "靠下"));
        dotFoldBlock.addView(bandRow);
        refreshLightPosChips();

        // v828: 呼吸灯边缘发光整行删除——wei 令取消
        // 边缘发光（细条只剩本体），开关与发光层一并
        // 撤（原 v591 的 lightDotGlow 行）。

        // v876: 呼吸灯形态选择（wei 令把小签加回来
        // 当选项，v784 的整行删除作废）——细边（默
        // 认）/ 小签二选一，chips 与位置行同款；写
        // 布尔键 lightSlimDot（true=细边）。选小签
        // 时下面的细条长度行置灰（那是细边专属）。
        TextView formLabel = new TextView(this);
        formLabel.setText("呼吸灯形态");
        formLabel.setTextSize(13);
        formLabel.setTextColor(L_INK);
        formLabel.setTypeface(formLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams fllp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        fllp.topMargin = dp(14);
        formLabel.setLayoutParams(fllp);
        dotFoldBlock.addView(formLabel);
        lightFormChips.clear();
        lightFormRow = new LinearLayout(this);
        lightFormRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams frlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        frlp.topMargin = dp(8);
        lightFormRow.setLayoutParams(frlp);
        lightFormRow.addView(buildLightFormChip(true, "细边"));
        lightFormRow.addView(buildLightFormChip(false, "小签"));
        dotFoldBlock.addView(lightFormRow);
        refreshLightFormChips();

        // v883: 呼吸灯光效开关（wei 令给小签光晕加
        // 个开关）——紧挨形态 chips 下方；只在小签
        // 形态下整行出现，细边时不在页面里（细边恒
        // 无光晕，v828）。落盘/镜像/广播走
        // buildSubSwitch 的通用通道（布尔键
        // lightTabGlow，默认开）。
        lightTabGlowRow = buildSubSwitch(new Feature(
                "lightTabGlow", "呼吸灯光效",
                null,
                "", Color.rgb(37, 99, 235), "晕", true,
                null));
        dotFoldBlock.addView(lightTabGlowRow);
        refreshLightGlowRowVisibility();

        // v706: 细条长度自定义（wei 点名）——滑杆
        // 36–160dp，默认 72；光带与窗口绑同一个数一
        // 起动，光效质感不变。
        lightSlimLenRow = buildLightSlimLenRow();
        dotFoldBlock.addView(lightSlimLenRow);
        refreshLightFormLinkage();

        // v784: 细条上下位置滑杆（wei 04:55 追加）
        // ——去掉小签后细边是唯一形态，位置除了长按
        // 拖动也要能在设置里调；写的就是拖动落盘的
        // 同一个 lightDotY，与拖动同源不脑裂。
        dotFoldBlock.addView(buildLightDotPosRow());

        // v815: 横屏上下位置滑杆（wei 定：就放在上面
        // 竖屏滑杆的正下方紧挨着）——横屏细边太细、
        // 长按抓不住，位置改在设置里调，写独立键
        // lightDotYLand，不动竖屏的 lightDotY。
        dotFoldBlock.addView(buildLightDotLandPosRow());

        // v873: 弹出通知跟随呼吸灯（wei 定，默认开）
        // + 弹出通知位置滑杆——紧挨位置滑杆组下方。
        // 跟随开：所有边缘药丸（到达/AI 闪/歌词/消息
        // 提醒/副药丸）的纵向锚点跟呼吸灯走，滑杆置
        // 灰；跟随关：药丸按滑杆的 lightPillY 独立落
        // 位。左右恒跟呼吸灯同边（副文案写明）。
        pillFollowRow = buildSubSwitch(new Feature(
                "pillFollowDot", "弹出通知跟随呼吸灯",
                "关了只是上下各走各的，左右仍跟呼吸灯同边",
                "", Color.rgb(37, 99, 235), "随", true,
                null));
        pillFoldBlock.addView(pillFollowRow);
        pillPosRow = buildLightPillPosRow();
        pillFoldBlock.addView(pillPosRow);
        refreshPillPosLinkage();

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
        dotFoldBlock.addView(colorLabel);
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
        // v969: 「流转」色点（wei 点名）——细边呼吸灯
        // 走六色渐变流动；底纹就是一段横向六色渐变，
        // 选中写键值 "flow"（解析口在 FeatureFlags）。
        // 颜色行两形态常显，细边下也选得到。
        lightFlowChip = buildRecallTtlChip("流转");
        fixLightColorChipLayout(lightFlowChip);
        lightFlowChip.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setLightDotFlow();
                    }
                });
        colorRow.addView(lightFlowChip);
        // v970: 「变色」色点（wei 点名）——整条呼吸灯
        // 同一时刻只有一个颜色、跟着呼吸节奏在六色里
        // 平滑轮换（细边/小签都吃）；选中写键值
        // "shift"（解析口在 FeatureFlags）。
        lightShiftChip = buildRecallTtlChip("变色");
        fixLightColorChipLayout(lightShiftChip);
        lightShiftChip.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setLightDotShift();
                    }
                });
        colorRow.addView(lightShiftChip);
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
        dotFoldBlock.addView(colorRow);
        refreshLightColorChips();

        // v969: 呼吸周期滑杆（wei 点名）——紧挨颜色行
        // 下方，显隐与颜色行一致（呼吸灯组内常显、两
        // 形态都出现）；量程 = 全程周期 1.2–6.0 秒，
        // 默认 3.2 秒 = 现行周期。细边/小签共用同一
        // 台呼吸动画、两形态同吃；流转速度随周期等
        // 比缩放。
        lightBreathRow = buildLightBreathRow();
        dotFoldBlock.addView(lightBreathRow);

        // v911: 角标样式二选一（wei 定：原版数字角标
        // 加回来、默认数字，v869 红点留作另一档）——
        // 与「气泡显示」同款 chips，挂「呼吸灯」组末
        // （颜色行下方）。键 badgeStyle（num/dot），
        // 落盘走 setBadgeStyle（镜像 + FEATURE_TOGGLE
        // 的 show extra，SystemUI 即时换样式）。
        LinearLayout badgeStyleBox = new LinearLayout(this);
        badgeStyleBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bsBoxLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        bsBoxLp.topMargin = dp(14);
        badgeStyleBox.setLayoutParams(bsBoxLp);
        TextView badgeStyleLabel = new TextView(this);
        badgeStyleLabel.setText("角标样式");
        badgeStyleLabel.setTextSize(14);
        badgeStyleLabel.setTextColor(L_INK);
        badgeStyleBox.addView(badgeStyleLabel);
        LinearLayout badgeStyleRow = new LinearLayout(this);
        badgeStyleRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bsRowLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        bsRowLp.topMargin = dp(6);
        badgeStyleRow.setLayoutParams(bsRowLp);
        badgeStyleChips.clear();
        badgeStyleRow.addView(buildBadgeStyleChip(
                "num", "数字"));
        badgeStyleRow.addView(buildBadgeStyleChip(
                "dot", "红点"));
        badgeStyleBox.addView(badgeStyleRow);
        this.badgeStyleBox = badgeStyleBox;
        dotFoldBlock.addView(badgeStyleBox);
        refreshBadgeStyleChips();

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
        // v1253：该整块已随早报线摘除。

        // v639: 昨日回顾搬到轻气泡卡、和早报并列（wei
        // 定）；AI 卡只留两个「用 AI 写」开关。（v638
        // 脚本失手只升了版本号，此版才是真搬。）
        // v832: 随板块重排跟早报一起搬去「提醒」卡
        // （buildRemindCard 同定义构建），此处不再建。


        // v567: 面板外观（wei 定：面板要能调整大小）——
        // 宽/高（行数）/圆角/透明度/比例五条滑杆，松手
        // 落盘 + 广播，下次打开面板生效。（透明度 v902
        // 起由不透明度翻面显示，内部仍存不透明值。）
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
        panelFoldBlock.addView(styleLabel);
        // v1125【皮肤入口】黑/白分段已按 wei 令整
        // 段摘除（原 v572 黑/白双模式）：曜石/月白
        // 本就是通用皮肤里的深/浅两款，底色选择统
        // 一收进「皮肤」页——本行即全 App 唯一的选
        // 皮入口（通用皮肤六款 + 节日皮肤 13 + 节
        // 气皮肤 24 一页装全）；右端小字如实报当前
        // 在场款名（skinStateText），点开皮肤页选
        // 款。节日皮肤的退出法同步翻译到本口径：
        // 在皮肤页点选任意一款即切换/退出窗口自动
        // 皮（皮肤页内落 festSkinDismissed，同
        // v1124「切通用即退出」）。
        final LinearLayout commonSkinRow = flatNavRow(
                "皮肤",
                null);
        commonSkinState = new android.widget.TextView(
                this);
        commonSkinState.setText(skinStateText());
        commonSkinState.setTextSize(13);
        commonSkinState.setTextColor(PILL_TEAL);
        commonSkinState.setTypeface(null,
                android.graphics.Typeface.BOLD);
        commonSkinRow.addView(commonSkinState);
        commonSkinRow.addView(flatChevron());
        commonSkinRow.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(
                                MainActivity.this,
                                CommonSkinActivity.class));
                    }
                });
        panelFoldBlock.addView(commonSkinRow);
        int[] sv = FeatureFlags.lightPanelStyleValues(
                prefs.getString("lightPanelStyle", null));
        System.arraycopy(sv, 0, lightStyleVals, 0,
                lightStyleVals.length);
        panelFoldBlock.addView(buildLightStyleSliderRow(
                "面板宽度", 0, 240, 360, "dp"));
        panelFoldBlock.addView(buildLightStyleSliderRow(
                "面板高度", 1, 3, 8, " 行"));
        panelFoldBlock.addView(buildLightStyleSliderRow(
                "圆角", 2, 0, 36, "dp"));
        panelFoldBlock.addView(buildLightStyleSliderRow(
                "透明度", 3, 0, 70, "%", true));
        panelFoldBlock.addView(buildLightStyleSliderRow(
                "整体比例", 4, 80, 120, "%"));
        // v896: 「卡片透明度调整」子组（wei 定版）——
        // 外观滑杆组内再套一层折叠：主行只有标题 + 中
        // 心旋转箭头（buildExpandChevron 同其他展开
        // 行），默认收起，点开才露四类卡各自的透明度
        // 滑杆。四项尾加进 lightPanelStyle 同串落盘
        // （下标 5–8），下次开面板生效。
        // v902: 四杆显示翻成透明度——信息/音乐/便签
        // 透明 0–70（默认 0）、通知卡透明 0–100（默
        // 认 100），内部仍存不透明值（默认 100/0）。
        LinearLayout cardAlphaHead = new LinearLayout(this);
        cardAlphaHead.setOrientation(LinearLayout.HORIZONTAL);
        cardAlphaHead.setGravity(Gravity.CENTER_VERTICAL);
        cardAlphaHead.setPadding(0, dp(10), 0, dp(10));
        LinearLayout.LayoutParams cahp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        cahp.topMargin = dp(8);
        cardAlphaHead.setLayoutParams(cahp);
        TextView cardAlphaTitle = new TextView(this);
        cardAlphaTitle.setText("卡片透明度调整");
        cardAlphaTitle.setTextSize(14);
        cardAlphaTitle.setTextColor(L_INK);
        cardAlphaTitle.setTypeface(cardAlphaTitle.getTypeface(),
                android.graphics.Typeface.BOLD);
        cardAlphaTitle.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        cardAlphaHead.addView(cardAlphaTitle);
        cardAlphaChev = buildExpandChevron();
        cardAlphaHead.addView(cardAlphaChev);
        cardAlphaHead.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setCardAlphaExpanded(!cardAlphaOpen[0]);
                    }
                });
        panelFoldBlock.addView(cardAlphaHead);
        cardAlphaBlock = new LinearLayout(this);
        cardAlphaBlock.setOrientation(LinearLayout.VERTICAL);
        cardAlphaBlock.setVisibility(View.GONE);
        panelFoldBlock.addView(cardAlphaBlock);
        // v1129: wei 定——信息卡透明度量程放开到
        // 显示 0–100（内部不透明 0–100，钳位同步放
        // 开，见 FeatureFlags.lightPanelStyleValues）。
        infoAlphaRow = buildLightStyleSliderRow(
                "信息卡透明度", 5, 0, 100, "%", true);
        cardAlphaBlock.addView(infoAlphaRow);
        musicAlphaRow = buildLightStyleSliderRow(
                "音乐卡透明度", 6, 0, 70, "%", true);
        cardAlphaBlock.addView(musicAlphaRow);
        noteAlphaRow = buildLightStyleSliderRow(
                "便签透明度", 7, 0, 70, "%", true);
        cardAlphaBlock.addView(noteAlphaRow);
        notifAlphaRow = buildLightStyleSliderRow(
                "通知卡透明度", 8, 0, 100, "%", true);
        cardAlphaBlock.addView(notifAlphaRow);
        // v905: 音乐卡透明度行初始置灰态跟光幕开关对
        // 齐（见 refreshMusicAlphaLinkage）。
        refreshMusicAlphaLinkage();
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
        TextView panelHeadStatus = new TextView(this);
        panelHeadStatus.setText(isOn("infoCards")
                ? "显示" : "已关");
        LinearLayout head = flatCardHead("面板卡片",
                null,
                panelHeadStatus, panelChevOut);
        card.addView(head);
        final TextView chev = panelChevOut[0];
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(2), dp(16), dp(12));
        body.setVisibility(View.GONE);
        card.addView(body);
        panelBody = body;
        panelChev = chev;
        // v1203: 卡折叠记住状态（uistate 小账）。
        final boolean[] expanded = new boolean[]{
                SettingsUi.foldGet(this, "card_panel", false)};
        body.setTag(expanded);
        body.setVisibility(expanded[0] ? View.VISIBLE
                : View.GONE);
        chev.setRotation(expanded[0] ? -90f : 90f);
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                expanded[0] = !expanded[0];
                body.setVisibility(expanded[0]
                        ? View.VISIBLE : View.GONE);
                setChevronExpanded(chev, expanded[0]);
                SettingsUi.foldPut(MainActivity.this,
                        "card_panel", expanded[0]);
            }
        });

        // v907: wei 定——本卡按卡片分四组折叠：「信息
        // 卡」组（信息卡片节全套）/「音乐卡」组（音乐
        // 卡片节全套）/「通知卡」组（大卡模式 + 打开
        // 方式）/「其他」组（长按菜单 + 时光机保留时
        // 长）。四组默认收起、组头同款；原各节小节标
        // 由组头吸收、不再重复建。以下各项构建顺序不
        // 变、只是 addView 改投所在组，键/联动/数值一
        // 字不动。
        TextView[] infoFoldChevOut = new TextView[1];
        body.addView(buildFoldGroupHead("信息卡",
                isOn("infoCards") ? "显示" : "已关",
                infoFoldChevOut, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setInfoFoldExpanded(!infoFoldOpen[0]);
                    }
                }));
        infoFoldChev = infoFoldChevOut[0];
        infoFoldBlock = buildFoldGroupBlock();
        body.addView(infoFoldBlock);
        TextView[] musicFoldChevOut = new TextView[1];
        LinearLayout musicFoldHead = buildFoldGroupHead(
                "音乐卡", musicFoldChevOut,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setMusicSubExpanded(!musicSubOpen[0]);
                    }
                });
        body.addView(musicFoldHead);
        musicSubChev = musicFoldChevOut[0];
        musicMasterRowView = musicFoldHead;
        musicSubBlock = buildFoldGroupBlock();
        body.addView(musicSubBlock);
        TextView[] notifFoldChevOut = new TextView[1];
        body.addView(buildFoldGroupHead("通知卡",
                isOn("notif") ? "显示" : "已关",
                notifFoldChevOut, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setNotifFoldExpanded(!notifFoldOpen[0]);
                    }
                }));
        notifFoldChev = notifFoldChevOut[0];
        notifFoldBlock = buildFoldGroupBlock();
        body.addView(notifFoldBlock);
        TextView[] otherFoldChevOut = new TextView[1];
        body.addView(buildFoldGroupHead("其他",
                otherFoldChevOut, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setOtherFoldExpanded(!otherFoldOpen[0]);
                    }
                }));
        otherFoldChev = otherFoldChevOut[0];
        otherFoldBlock = buildFoldGroupBlock();
        body.addView(otherFoldBlock);

        // v601: 信息卡片（wei 定：内置进模块、只在面
        // 板显示）——收纳到的通知本地识别火车票/机票/
        // 快递/账单，在面板成票面卡。总开关默认开（本
        // 地功能）；自动提醒子开关默认开；提前量默认
        // 60 分钟（NS 排闹钟时读 flymebobo_features 的
        // infoLeadMin，已排的按旧值走）。
        // v907: 小节标「信息卡片（只在面板显示）」由
        // 「信息卡」组头吸收，不再单独建。
        infoFoldBlock.addView(buildSubSwitch(new Feature(
                "infoCards", "信息卡片",
                "火车票 / 机票 / 快递 / 账单在收纳面板里成卡",
                "", Color.rgb(22, 163, 74), "卡", true,
                null)));
        infoFoldBlock.addView(hairline());
        lightInfoSubViews.clear();
        View infoRemindRow = buildSubSwitch(new Feature(
                "infoRemind", "票类自动提醒",
                null,
                "", Color.rgb(22, 163, 74), "醒", true,
                null));
        lightInfoSubViews.put("infoRemind", infoRemindRow);
        infoFoldBlock.addView(infoRemindRow);
        // v1257: 票务两开关（wei 2026-12-15 01:22–
        // 01:23 连定，并进 v1257）——各管各的，不共
        // 用一个开关：① 精确闹钟开关（默认关）：开
        // 着才排闹钟、到点发那条高优先通知；关着不
        // 排闹钟、不发通知，关掉即撤已排的闹钟（条
        // 目留着、开关再开重排，见 InfoRemind-
        // Receiver.rescheduleAll/cancelAllAlarms）。
        // ② 倒数开关（默认开）：开着每 15 分钟倒数
        // 一次（只念不闪、发车点本身不发一轮）；关
        // 着不倒数，到点只发一条通知。两行随信息
        // 卡片组进管家 › 信息核对页（六类表里信息
        // 核对已归通知，见 assembleSixCategories）。
        infoFoldBlock.addView(hairline());
        View infoRemindExactRow = buildSubSwitch(new Feature(
                "infoRemindExact", "票务精确闹钟",
                "开着才排闹钟，到点发提醒通知；关着不排闹钟、不发通知，关掉即撤已排的闹钟",
                "", Color.rgb(22, 163, 74), "闹", false,
                null));
        lightInfoSubViews.put("infoRemindExact",
                infoRemindExactRow);
        infoFoldBlock.addView(infoRemindExactRow);
        infoFoldBlock.addView(hairline());
        View infoRemindCountdownRow = buildSubSwitch(new Feature(
                "infoRemindCountdown", "票务倒数提醒",
                "开着每 15 分钟倒数一次；关着不倒数，到点只发一条通知",
                "", Color.rgb(22, 163, 74), "倒", true,
                null));
        lightInfoSubViews.put("infoRemindCountdown",
                infoRemindCountdownRow);
        infoFoldBlock.addView(infoRemindCountdownRow);
        // v980: 实时天气背景（wei 预览定版）——信息
        // 卡整个框铺按天气 + 昼夜自动切的动态背景，
        // 默认开；渲染在 SystemUI 侧（FeatureFlags.
        // infoWxBg，镜像 + FEATURE_TOGGLE 通道）。
        infoFoldBlock.addView(hairline());
        infoWxBgRow = buildSubSwitch(new Feature(
                "infoWxBg", "实时天气背景",
                null,
                "", Color.rgb(2, 132, 199), "景", true,
                null));
        infoFoldBlock.addView(infoWxBgRow);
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
        infoFoldBlock.addView(leadLabel);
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
        infoFoldBlock.addView(leadRow);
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
        infoFoldBlock.addView(info);

        // v655: 今日卡 + 边缘滑动呼出（wei 预览定版）。
        // v896: 今日卡改名「信息卡」、开关摘除（wei
        // 定版）——整块（含挂在它上面的分页卡）常驻
        // 默认开，设置里不再有它的开关行；FeatureFlags
        // 侧 lightTodayCard 恒真，共享槽/心语生成无开
        // 关可关。它的可调项只剩外观组里的「信息卡不
        // 透明度」滑杆。

        // v578: 音乐卡片（wei 定）——这边就叫「音乐卡片」：总开关
        // lightMusicCard 默认开，开了音乐显示在收纳面板
        // 的卡片里，没开不显示（音乐按普通通知收纳）。
        // 子设置：视频App / 反方向的钟（同键同值）。
        // v907: 小节标「音乐卡片（显示在收纳面板里）」
        // 由「音乐卡」组头吸收，不再单独建。
        // v886: 主行摘掉开关（wei 令：这里去掉开关）——
        // 主行只剩标题/副题/展开箭头，点整行展开/收起；
        // 总开关搬进展开区当第一行、改名「音乐总开关」
        // （还是 lightMusicCard 本键，拨它刷新置灰联动
        // 的 buildSwitch 通道一字未动）。主行版式与
        // buildSubSwitch 的行同口径（15 号粗标题 + 12
        // 号副题、上下 11dp 留白）。
        // v907: wei 定——音乐节换与其他组同款的折叠组
        // 外观：原自建主行（标题/副题/箭头）整套撤下，
        // 组头「音乐卡」+ musicSubBlock 已在本卡开头建
        // 好（组头点按仍走 setMusicSubExpanded、箭头仍
        // 是 musicSubChev、musicMasterRowView 改指组
        // 头）；展开区内容与顺序一字不动，组内第一行
        // 仍是「音乐总开关」。
        musicSubBlock.addView(hairline());
        // v886: 展开区第一行 = 音乐总开关（lightMusic-
        // Card 本键）。不登记进 lightMusicSubViews——
        // 它是置灰联动的源头，自己恒可拨。
        View musicMasterSwitch = buildSubSwitch(new Feature(
                "lightMusicCard", "音乐总开关",
                null,
                "", Color.rgb(219, 39, 119), "音", true, null));
        musicMasterSwitchView = musicMasterSwitch;
        musicSubBlock.addView(musicMasterSwitch);
        lightMusicSubViews.clear();
        boolean firstMusicSub = false;
        // v880 审计（wei 令：音乐卡片展开里的每一项都归
        // 「音乐卡片」总开关管）：本组全部子行在此登记进
        // lightMusicSubViews，refreshLightMusicLinkage 统
        // 一置灰（alpha 0.45 + 整棵禁交互）。反方向的钟
        // 的计数器长在行内（buildSubSwitch 里加进 row），
        // 随行一并置灰，不用单独登记。
        java.util.List<String> musicSubKeys =
                new java.util.ArrayList<>(
                        java.util.Arrays.asList(
                                "lightMusicScreen",
                                "musicFloatCard", "musicFloatAll",
                                "lyricPillFloat",
                                "musicVideo", "musicLed"));
        // v880 兜底：FEATURES 表里 parent="music" 却漏进
        // 上面名单的，自动补到组末并登记——以后新加音乐
        // 选项忘了改名单，也不会漏掉置灰联动。
        for (Feature mf : FEATURES) {
            if ("music".equals(mf.parent)
                    && !musicSubKeys.contains(mf.key)) {
                musicSubKeys.add(mf.key);
            }
        }
        for (String subKey : musicSubKeys) {
            Feature sub = featureFor(subKey);
            if (sub != null) {
                View w = buildSubSwitch(sub);
                lightMusicSubViews.put(subKey, w);
                if (!firstMusicSub) {
                    musicSubBlock.addView(hairline());
                }
                firstMusicSub = false;
                musicSubBlock.addView(w);
            }
        }
        refreshLightMusicLinkage();

        // v900: 通知卡片（wei 预览定版）——本卡此前没
        // 有通知卡分组，按 wei 口径不新造大结构，只补
        // 一节标题 + 一行开关：通知卡大卡模式（默认
        // 关）。开了面板普通通知一条一张大卡：高 =
        // 两条普通通知、图标 50、标题 17.5 粗、正文
        // 15，塞不下滚动播放，同屏最多 3 张。
        // v907: 小节标「通知卡片（面板里的普通通知）」
        // 由「通知卡」组头吸收，不再单独建。
        notifBigCardRow = buildSubSwitch(new Feature(
                "lightNotifBigCard", "通知卡大卡模式",
                "一条通知一张大卡：字更大，塞不下滚动播放，同屏最多 3 张",
                "", Color.rgb(14, 165, 233), "大", false,
                null));
        notifFoldBlock.addView(notifBigCardRow);

        // v839: 长按菜单（wei 令：移动到面板那边）——
        // 自「呼吸灯与面板」卡迁入，排在打开方式之前；
        // 构建、登记（subRowViews）与联动
        // （refreshNotifSubLinkage）一字未动，搜索路
        // 径改记「面板卡片」。
        // v907: 长按菜单随改版入「其他」组；原行后分隔
        // 发丝线是与打开方式之间的隔断，两者已分属不
        // 同组，不再建。
        Feature lpFeature = featureFor("longPressMenu");
        if (lpFeature != null) {
            View lpRow = buildSubSwitch(lpFeature);
            subRowViews.put(lpFeature.key, lpRow);
            otherFoldBlock.addView(lpRow);
        }
        refreshNotifSubLinkage();

        // v572: 打开方式单独设计（预览定稿）——两张示意图
        // 卡：小窗（浮窗图）/ 全局（全屏图），点选即切换，
        // miniwindow 设置（通用元素）。
        // v907: 打开方式按 wei 点头的归法入「通知卡」
        // 组；小节标「打开方式（点面板里的通知时）」
        // 随之不再单独建（组头吸收）。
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
        notifFoldBlock.addView(openRow);
        paintLightOpenTiles();

        // v843: 「时光机保留时长」自「数据与关于」迁入
        // （wei 令），排本卡最后（打开方式之后）；行与
        // 展开选择区的构建、落盘、联动一字未动。
        // v907: 随改版入「其他」组（排长按菜单之后）；
        // 原行前分隔发丝线是与打开方式之间的隔断，两
        // 者已分属不同组，不再建。
        recallTtlRow = buildRecallTtlRow();
        otherFoldBlock.addView(recallTtlRow);
        recallTtlPanel = buildRecallTtlPanel();
        otherFoldBlock.addView(recallTtlPanel);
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

    /** v882: 音乐卡片子项区展开/收起——主行点按与
     * 搜索跳转（expandCard "music"）共用；置灰联动
     * （refreshLightMusicLinkage）作用在子行本体上，
     * 展开/收起两态都照常生效。 */
    private void setMusicSubExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_music", open);
        musicSubOpen[0] = open;
        if (musicSubBlock != null) {
            musicSubBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(musicSubChev, open);
        // v1205: 手风琴——展开本组自动收起同级其余组。
        if (open) {
            accordionOpened(panelAccordion, "music");
        }
    }

    /** v896: 「卡片透明度调整」折叠区展开/收起——主
     * 行点按与搜索跳转（expandCard "cardalpha"）共
     * 用，同音乐折叠区口径；默认收起。 */
    private void setCardAlphaExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_cardalpha", open);
        cardAlphaOpen[0] = open;
        if (cardAlphaBlock != null) {
            cardAlphaBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(cardAlphaChev, open);
    }

    /** v907: 「呼吸灯」折叠组展开/收起——组头点按与
     * 搜索跳转（expandCard "dotfold"）共用，同卡片
     * 透明度调整口径；默认收起。 */
    private void setDotFoldExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_dot", open);
        dotFoldOpen[0] = open;
        if (dotFoldBlock != null) {
            dotFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(dotFoldChev, open);
        // v1205: 手风琴——展开本组自动收起同级其余组。
        if (open) {
            accordionOpened(lookAccordion, "dot");
        }
    }

    /** v907: 「气泡」折叠组展开/收起——组头点按与搜
     * 索跳转（expandCard "pillfold"）共用；默认收起。 */
    private void setPillFoldExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_pill", open);
        pillFoldOpen[0] = open;
        if (pillFoldBlock != null) {
            pillFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(pillFoldChev, open);
        // v1205: 手风琴——展开本组自动收起同级其余组。
        if (open) {
            accordionOpened(lookAccordion, "pill");
        }
    }

    /** v907: 「面板」折叠组展开/收起——组头点按与搜
     * 索跳转（expandCard "panelfold"）共用；默认收起。
     * 卡片透明度调整子组在组内、展开键 "cardalpha"
     * 连带展开本组。 */
    private void setPanelFoldExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_panelfold", open);
        panelFoldOpen[0] = open;
        if (panelFoldBlock != null) {
            panelFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(panelFoldChev, open);
        // v1205: 手风琴——展开本组自动收起同级其余组。
        if (open) {
            accordionOpened(lookAccordion, "panel");
        }
    }

    /** v907: 面板卡片卡「信息卡」折叠组展开/收起——
     * 组头点按与搜索跳转（expandCard "infofold"）共
     * 用；默认收起。 */
    private void setInfoFoldExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_info", open);
        infoFoldOpen[0] = open;
        if (infoFoldBlock != null) {
            infoFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(infoFoldChev, open);
        // v1205: 手风琴——展开本组自动收起同级其余组。
        if (open) {
            accordionOpened(panelAccordion, "info");
        }
    }

    /** v907: 面板卡片卡「通知卡」折叠组展开/收起——
     * 组头点按与搜索跳转（expandCard "notiffold"）
     * 共用；默认收起。 */
    private void setNotifFoldExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_notif", open);
        notifFoldOpen[0] = open;
        if (notifFoldBlock != null) {
            notifFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(notifFoldChev, open);
        // v1205: 手风琴——展开本组自动收起同级其余组。
        if (open) {
            accordionOpened(panelAccordion, "notif");
        }
    }

    /** v907: 面板卡片卡「其他」折叠组展开/收起——组
     * 头点按与搜索跳转（expandCard "otherfold"）共
     * 用；默认收起。 */
    private void setOtherFoldExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_other", open);
        otherFoldOpen[0] = open;
        if (otherFoldBlock != null) {
            otherFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(otherFoldChev, open);
        // v1205: 手风琴——展开本组自动收起同级其余组。
        if (open) {
            accordionOpened(panelAccordion, "other");
        }
    }

    /** v1012: 「早报与消息提醒」卡内「语音播报」折
     * 叠组展开/收起——组头点按与搜索跳转
     * （expandCard "voicefold"）共用；默认收起。 */
    private void setVoiceFoldExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_voice", open);
        voiceFoldOpen[0] = open;
        if (voiceFoldBlock != null) {
            voiceFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(voiceFoldChev, open);
    }

    /** v1168: 「数据与关于 › 到家判定测试」折叠组
     * 展开/收起——组头点按与搜索跳转（expandCard
     * "testfold"）共用，同本页其余折叠组口径；默
     * 认收起。展开时现刷登记行/读数行（收起期间
     * 不刷新无妨，展开须是新值）。 */
    private void setTestFoldExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_testfold", open);
        testFoldOpen[0] = open;
        if (testFoldBlock != null) {
            testFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(testFoldChev, open);
        if (open) {
            refreshManRegLines();
            refreshVerdictSnapLines();
            // v1178: 展开即判定现算一次（去抖，与
            // 拨开关的连发合并）。
            scheduleLiveVerdictRefresh();
        }
    }

    /** v1031: 打标自学词表计数刷新（已转正条数；
     * 词表文件由 LearnedTags 按改时间缓存，读一
     * 次很便宜）。 */
    private void refreshLearnedTagsCount() {
        if (learnedTagsCount != null) {
            int act = LearnedTags.activeCount();
            int tot = LearnedTags.totalCount();
            learnedTagsCount.setText("已学 " + act
                    + " 条 · 学习中 "
                    + Math.max(0, tot - act) + " 条");
        }
    }

    /** v1034: 标签类型开关入口行状态文案——全开
     * 显「全部开启」，有被关的显「已关 N 类」；
     * 展开组时与词表计数一起刷新（从开关页拨完
     * 回来、组还开着就重展对齐）。 */
    private void refreshTagSwitchState() {
        if (tagSwitchState != null) {
            int off = TagSwitches.readDisabled(this)
                    .size();
            tagSwitchState.setText(off == 0
                    ? "全部开启" : "已关 " + off + " 类");
        }
    }

    /** v908: Ai 卡「摘要与打标」折叠组展开/收起——组
     * 头点按与搜索跳转（expandCard "aisumfold"）共
     * 用；默认收起。 */
    private void setAiSumFoldExpanded(boolean open) {
        aiSumFoldOpen[0] = open;
        // v1202: 折叠状态记住（独立 UI 小账）。
        try {
            getSharedPreferences("flymebobo_uistate",
                    MODE_PRIVATE).edit()
                    .putBoolean("aiSumFoldOpen", open)
                    .apply();
        } catch (Throwable ignored) {
        }
        if (open) {
            refreshLearnedTagsCount();
            refreshTagSwitchState();
        }
        if (aiSumFoldBlock != null) {
            aiSumFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(aiSumFoldChev, open);
    }

    /** v1151: 「AI 形象」组展开/收起（组头点按与
     * 搜索跳转 expandCard "aipersonafold" 共用）。 */
    private void setAiPersonaFoldExpanded(boolean open) {
        aiPersonaFoldOpen[0] = open;
        if (aiPersonaFoldBlock != null) {
            aiPersonaFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(aiPersonaFoldChev, open);
        // v1205: 手风琴——展开本组自动收起同级其余组。
        if (open) {
            accordionOpened(aiAccordion, "persona");
        }
    }

    /** v908: Ai 卡「AI 管家」折叠组展开/收起——组头
     * 点按与搜索跳转（expandCard "aibutlerfold"）共
     * 用；默认收起。 */
    private void setAiButlerFoldExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_aibutler", open);
        aiButlerFoldOpen[0] = open;
        if (aiButlerFoldBlock != null) {
            aiButlerFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(aiButlerFoldChev, open);
        // v1205: 手风琴——展开本组自动收起同级其余组。
        if (open) {
            accordionOpened(aiAccordion, "butler");
        }
    }

    /** v908: Ai 卡「记忆与提示词」折叠组展开/收起——
     * 组头点按与搜索跳转（expandCard "aimemfold"）共
     * 用；默认收起。 */
    private void setAiMemFoldExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_aimem", open);
        aiMemFoldOpen[0] = open;
        if (aiMemFoldBlock != null) {
            aiMemFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(aiMemFoldChev, open);
        // v1205: 手风琴——展开本组自动收起同级其余组。
        if (open) {
            accordionOpened(aiAccordion, "mem");
        }
    }

    /** v908: Ai 卡「手动识别」折叠组展开/收起——组
     * 头点按与搜索跳转（expandCard "aimanualfold"）
     * 共用；默认收起。 */
    private void setAiManualFoldExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_aiman", open);
        aiManualFoldOpen[0] = open;
        if (aiManualFoldBlock != null) {
            aiManualFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(aiManualFoldChev, open);
        // v1205: 手风琴——展开本组自动收起同级其余组。
        if (open) {
            accordionOpened(aiAccordion, "manual");
        }
    }

    /** v908: Ai 卡「AI 通道」折叠组展开/收起——组头
     * 点按与搜索跳转（expandCard "aichannelfold"）共
     * 用；默认收起。 */
    private void setAiChannelFoldExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_aichan", open);
        aiChannelFoldOpen[0] = open;
        if (aiChannelFoldBlock != null) {
            aiChannelFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(aiChannelFoldChev, open);
        // v912: 通道组展开顺手自动测两通道（点灯，
        // 走 30 秒节流；搜索跳转展开也走这里）。
        if (open) {
            maybeAutoProbeAi(false);
            // v960: 供血灯同触发（被动见证）。
            maybeRefreshSupplyLamps(false);
        }
        // v1205: 手风琴——展开本组自动收起同级其余组。
        if (open) {
            accordionOpened(aiAccordion, "channel");
        }
    }

    /** v974: 「超级Aicy」大类头展开/收起——点头与搜
     * 索跳转（expandCard "aisuperfold"）共用；默认
     * 收起。展开顺手按现有见证刷一遍供血灯（同
     * v960「展开触发检测编排」口径：被动见证、不
     * 烧额度；供血小节自本版起套在本大类内，展开
     * 落点随之移到这里）。 */
    private void setAiSuperFoldExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_aisuper", open);
        aiSuperFoldOpen[0] = open;
        if (aiSuperFoldBlock != null) {
            aiSuperFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(aiSuperFoldChev, open);
        if (open) {
            maybeRefreshSupplyLamps(false);
        }
    }

    /** v578: 「音乐卡片」总开关联动——关时全部子设置行
     * 置灰且整棵不可点，开时恢复（wei 的总开关管子开关
     * 规矩）。v880 审计：登记面就是 buildPanelCard 音乐
     * 组名单 + parent="music" 兜底补登，组内无漏网行
     * （光幕/飘音符三行/视频App/反方向的钟含行内计
     * 数器，全在 lightMusicSubViews 里）。 */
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

    /** v905: 「音乐卡透明度」滑杆跟光幕开关的联动
     * （wei 定：「光幕不用调整」「光幕不和这个一
     * 起」）——光幕开时这根滑杆置灰禁拨（光幕卡不
     * 归它管，BubbleWindow 光幕卡已豁免、恒满
     * alpha）；关光幕恢复可调（经典音乐卡卡面跟
     * 它走）。只灰这一根，其余三根卡透明度滑杆不
     * 参与。v905 核查：此前全工程没有任何联动碰
     * 这根滑杆（各 refresh*Linkage 登记名单逐一核
     * 过），本函数是唯一落点——开/关光幕的置灰与
     * 恢复从此只走这里，口径明确。 */
    private void refreshMusicAlphaLinkage() {
        if (musicAlphaRow == null) {
            return;
        }
        boolean screen = isOn("lightMusicScreen");
        musicAlphaRow.setAlpha(screen ? 0.45f : 1f);
        setViewTreeEnabled(musicAlphaRow, !screen);
    }

    /** v601: 信息卡片提前量 chips 重绘（v834: 上一稿
     * 的青绿药丸着色已回滚，恢复 v833 口径；v838: 外观
     * 卡统一收尾，选中改青绿 PILL_TEAL 实底白字，未选
     * 浅灰底灰字不变）。 */
    /** v923: infoLeadMin 类型安全读 + 存量毒值自愈（与
     * badgeStylePref 同款）——全盘审计实锤第四例同族毒
     * 值：restoreToPrefs 旧白名单没有 infoLeadMin（int
     * 键），恢复把 f.infoLeadMin=60 写成布尔，此后
     * paintInfoLeadChips 的 getInt 必 ClassCastException、
     * 每次打开 App 必崩。先看 getAll 的实际类型：是
     * Integer 才用；是 Boolean 等异类就 remove 清掉并按
     * 默认 60 走（remove 后 SettingsStore 下次恢复按声
     * 明类型表写回 int 正型），绝不让 getInt 直抛。 */
    private int infoLeadMinPref() {
        try {
            Object v = prefs.getAll().get("infoLeadMin");
            if (v instanceof Integer) {
                return ((Integer) v).intValue();
            }
            if (v != null) {
                prefs.edit().remove("infoLeadMin").commit();
            }
        } catch (Throwable ignored) {
        }
        return 60;
    }

    private void paintInfoLeadChips() {
        int cur = infoLeadMinPref();
        for (java.util.Map.Entry<Integer, TextView> e
                : infoLeadChips.entrySet()) {
            boolean sel = e.getKey() == cur;
            TextView chip = e.getValue();
            SettingsUi.paintChip(this, chip, sel);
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

    /** v1239: AI 总开关关闭确认弹窗（wei 定：双向确认
     * 之关侧）——列清关了哪些 AI 功能、本地功能不受
     * 影响；确认才真关（一次性放行标记回拨开关），取
     * 消即不关。开侧确认沿用既有的 v612 风险告知书
     * （每次开启都弹、同意才真开）。 */
    private void showAiMasterOffDialog(
            final View switchView) {
        SettingsUi.showConfirm(this, "关闭 AI 总开关？",
                "关闭后，以下 AI 功能全部停用：\n"
                        + "· 心语、摘要、打标\n"
                        + "· 手动识别（文字 / 图片）\n"
                        + "· 语音、超级 Aicy、任务机器人\n"
                        + "· 昨日回顾 AI 写作\n"
                        + "· 到家问候现编句（改念固定句）\n"
                        + "· 信息核对、记忆本 AI 整理、验证码 AI 兜底等\n"
                        + "\n本地功能不受影响：通知收纳、面板显示、"
                        + "本地语音播报、到家问候固定句照常。",
                "确认关闭", true, new Runnable() {
                    @Override
                    public void run() {
                        aiMasterOffAgreed = true;
                        switchView.performClick();
                        aiMasterOffAgreed = false;
                    }
                });
    }

    /** v1239: 点灰行提示——总开关关着时，点任何灰掉
     * 的 AI 行都弹本提示；「去打开」跳到管家类目页
     * 首的总开关处并闪烁定位（点开关再过开侧确认）。
     * 取消即留在原页。v1251: 落点随本体搬家改记管
     * 家类目页。 */
    private void showAiMasterOffPrompt() {
        SettingsUi.showConfirm(this, "AI 总开关关着",
                "这个功能需要 AI 总开关打开才能用。",
                "去打开", false, new Runnable() {
                    @Override
                    public void run() {
                        openSixCat("ai");
                        if (aiMasterSwitchRow != null) {
                            aiMasterSwitchRow.post(
                                    new Runnable() {
                                        @Override
                                        public void run() {
                                            scrollToView(
                                                    aiMasterSwitchRow);
                                            flashView(
                                                    aiMasterSwitchRow);
                                        }
                                    });
                        }
                    }
                });
    }

    /** v1239: 灰行点按拦截——总开关关着时，点灰行不
     * 走行原有的点击、改弹「去打开」提示；开着时放行
     * （返回 false，原有点击照常）。用 OnTouchListener
     * 而不用替换 OnClickListener：触摸拦截在点击之前
     * 、且不顶掉行原有的点击逻辑；关着时整段手势都接
     * 住（子控件已禁用、点不到），父 ScrollView 仍可
     * 在移动时拦截翻页，不影响滑动。 */
    private final View.OnTouchListener aiGreyTouchBlock =
            new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v,
                        android.view.MotionEvent ev) {
                    if (isOn("aiEnabled")) {
                        return false;
                    }
                    if (ev.getActionMasked()
                            == android.view.MotionEvent
                                    .ACTION_UP) {
                        showAiMasterOffPrompt();
                    }
                    return true;
                }
            };

    /** v1239: 置灰只禁后代交互、行本体保持可用——本
     * 体要接点按拦截（关着时点灰行弹「去打开」提示，
     * 拦截收不到点按就全哑了）；禁掉本体，拦截收不到
     * 点按。开着时后代照常恢复（子联动随后按各自口
     * 径再压一遍，见各 refresh*Linkage）。 */
    private void setAiGreyTreeEnabled(View v,
            boolean enabled) {
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                setViewTreeEnabled(g.getChildAt(i),
                        enabled);
            }
        }
    }

    /** v600: AI 助手总开关联动——关时子开关（摘要/
     * 打标）置灰不可拨（轻气泡下不做透明置灰，文字正
     * 常显示、只禁交互，同 v578 口径）。
     * v873: wei 补定「ai开关不开其他全部灰色」——置
     * 灰口径改与其它卡一致（音乐卡 v578：alpha 0.45
     * + 整棵禁交互），v600 的不压透明度作废；且登
     * 记面扩到整卡（见 buildAiCard 的 v873 登记：
     * 通道段/BYOK 输入与按钮/记忆本入口/手动识别
     * 节题/形象段都进 lightAiSubViews）。
     * v1239: 置灰面扩到各处 AI 行（不只管家页内：
     * 昨日回顾/到家测试/音色/通道检测等所在页
     * 面的 AI 行同登记）；行本体保持可用、只禁后代
     * （点灰行弹「去打开」提示，见 aiGreyTouchBlock）。 */
    private void refreshAiLinkage() {
        boolean master = isOn("aiEnabled");
        for (View w : lightAiSubViews.values()) {
            if (w == null) {
                continue;
            }
            w.setAlpha(master ? 1f : 0.45f);
            w.setOnTouchListener(aiGreyTouchBlock);
            setAiGreyTreeEnabled(w, master);
        }
    }

    /** v1239: AI 置灰全刷——主开关在前、各从属联动在
     * 后。主开关恢复时全开会把从属行（手动快速行、供
     * 血 chips、机器人行）误放开，从属联动按各自入口
     * 再压一遍才对；拨总开关/建卡收尾/进子页三处都走
     * 本入口，不直接调 refreshAiLinkage。 */
    private void refreshAiGreyAll() {
        refreshAiLinkage();
        // v1257: 充电提示行只在总开关关时现身——拨
        // 总开关与进子页两处都走本入口，一并刷。
        updateChargeNote1257();
        refreshManualLinkage();
        refreshAgentSwapLinkage();
        refreshRobotToolLinkage();
        refreshRobotBrainLinkage();
    }

    /** v805: 手动识别快速行联动——快速行从属各
     * 自入口行：入口关（或 AI 总开关关）时置灰
     * 禁拨（总开关置灰子开关的既有惯例）。 */
    private void refreshManualLinkage() {
        boolean aiMaster = isOn("aiEnabled");
        if (manualTextFastRow != null) {
            boolean on = aiMaster
                    && isOn("manualRecognize");
            // v873: 置灰带透明度（与 refreshAiLinkage
            // 的整卡灰口径一致），不再恒 1f。
            // v1239: 行本体留可用、只禁后代（点灰行
            // 弹「去打开」提示，见 aiGreyTouchBlock）。
            manualTextFastRow.setAlpha(
                    on ? 1f : 0.45f);
            manualTextFastRow.setOnTouchListener(
                    aiGreyTouchBlock);
            setAiGreyTreeEnabled(manualTextFastRow, on);
        }
        if (manualImageFastRow != null) {
            boolean on = aiMaster
                    && isOn("manualRecognizeImage");
            manualImageFastRow.setAlpha(
                    on ? 1f : 0.45f);
            manualImageFastRow.setOnTouchListener(
                    aiGreyTouchBlock);
            setAiGreyTreeEnabled(manualImageFastRow, on);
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
        // v1203: 芯片统一预览形态（选中青绿实心白字、未选白底细边灰字）。
        SettingsUi.paintChip(this, chip, selected);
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
        // v1203: 芯片统一预览形态（选中青绿实心白字、未选白底细边灰字）。
        SettingsUi.paintChip(this, chip, selected);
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

    /** v877: 到达药丸显示三档 chip——与 buildAi
     * ShowChip 同构（同 buildRecallTtlChip 底、同
     * paintAiShowChip 青绿 painter），只换落盘键。 */
    private TextView buildPillShowChip(final String id,
            String label) {
        TextView chip = buildRecallTtlChip(label);
        pillShowChips.put(id, chip);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setPillShow(id);
            }
        });
        return chip;
    }

    private void refreshPillShowChips() {
        String cur = FeatureFlags.parsePillShow(
                prefs.getString("pillShow", "few"));
        for (java.util.Map.Entry<String, TextView> e
                : pillShowChips.entrySet()) {
            paintAiShowChip(e.getValue(),
                    e.getKey().equals(cur));
        }
    }

    /** v877: 到达药丸显示档落盘——与 setAiSummary
     * Show 同路（prefs + 备份 + FEATURE_TOGGLE 的
     * show extra），键换 pillShow。 */
    private void setPillShow(String mode) {
        prefs.edit().putString("pillShow", mode)
                .commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "pillShow");
        i.putExtra("enabled", true);
        i.putExtra("show", mode);
        sendBroadcast(i);
        refreshPillShowChips();
    }

    /** v911: 角标样式 chip——与 buildPillShowChip 同构，
     * 只换落盘键 badgeStyle（num = 数字 / dot = 红点）。 */
    private TextView buildBadgeStyleChip(final String id,
            String label) {
        TextView chip = buildRecallTtlChip(label);
        badgeStyleChips.put(id, chip);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setBadgeStyle(id);
            }
        });
        return chip;
    }

    /** v920: badgeStyle 类型安全读 + 存量毒值自愈——
     * v911 上线后 restoreToPrefs 白名单漏了 badgeStyle，
     * 恢复把 f.badgeStyle=num 写成了布尔，getString 直读
     * 必 ClassCastException、打开 App 必闪退（真机堆栈
     * 实锤）。先看 getAll 的实际类型：是 String 才用；
     * 是 Boolean 等异类就 remove 清掉并按默认 num 走，
     * 绝不让 getString 直抛。 */
    private String badgeStylePref() {
        try {
            Object v = prefs.getAll().get("badgeStyle");
            if (v instanceof String) {
                return (String) v;
            }
            if (v != null) {
                prefs.edit().remove("badgeStyle").commit();
            }
        } catch (Throwable ignored) {
        }
        return "num";
    }

    private void refreshBadgeStyleChips() {
        String cur = FeatureFlags.parseBadgeStyle(
                badgeStylePref());
        for (java.util.Map.Entry<String, TextView> e
                : badgeStyleChips.entrySet()) {
            paintAiShowChip(e.getValue(),
                    e.getKey().equals(cur));
        }
    }

    /** v911: 角标样式落盘——与 setPillShow 同路（prefs
     * + 备份 + FEATURE_TOGGLE 的 show extra），键换
     * badgeStyle，默认 num（数字）。 */
    private void setBadgeStyle(String mode) {
        prefs.edit().putString("badgeStyle", mode)
                .commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "badgeStyle");
        i.putExtra("enabled", true);
        i.putExtra("show", mode);
        sendBroadcast(i);
        refreshBadgeStyleChips();
    }

    /** v1035: 标签位置 chip——与 buildBadgeStyleChip
     * 同构，只换落盘键 aiTagPos（body = 正文前 /
     * tail = 右端）。 */
    private TextView buildImpBadgeChip(final String id,
            String label) {
        TextView chip = buildRecallTtlChip(label);
        tagPosChips.put(id, chip);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleImpBadge(id);
            }
        });
        return chip;
    }

    private String impBadgesDisabledPref() {
        try {
            Object v = prefs.getAll()
                    .get("impBadgesDisabled");
            if (v instanceof String) {
                return (String) v;
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private void toggleImpBadge(String id) {
        java.util.HashSet<String> dis =
                new java.util.HashSet<>();
        for (String s : impBadgesDisabledPref()
                .split(",")) {
            if (!s.trim().isEmpty()) {
                dis.add(s.trim());
            }
        }
        if (dis.contains(id)) {
            dis.remove(id);
        } else {
            dis.add(id);
        }
        StringBuilder sb = new StringBuilder();
        for (String s : dis) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(s);
        }
        prefs.edit().putString("impBadgesDisabled",
                sb.toString()).commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "impBadgesDisabled");
        i.putExtra("enabled", true);
        i.putExtra("show", sb.toString());
        sendBroadcast(i);
        refreshTagPosChips();
    }

    /** aiTagPos 类型安全读 + 存量毒值自愈（同
     * badgeStylePref 口径）——异类值 remove 清掉
     * 按默认 after（应用名后）走，绝不让
     * getString 直抛；旧 body/tail 值由 parse 落
     * 默认 after。 */
    private String tagPosPref() {
        try {
            Object v = prefs.getAll().get("aiTagPos");
            if (v instanceof String) {
                return (String) v;
            }
            if (v != null) {
                prefs.edit().remove("aiTagPos").commit();
            }
        } catch (Throwable ignored) {
        }
        return "after";
    }

    private TextView buildTagPosChip(final String id,
            String label) {
        TextView chip = buildRecallTtlChip(label);
        tagPosModeChips.put(id, chip);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setTagPos(id);
            }
        });
        return chip;
    }

    private void refreshTagPosModeChips() {
        String cur = FeatureFlags.parseAiTagPos(
                tagPosPref());
        for (java.util.Map.Entry<String, TextView> e
                : tagPosModeChips.entrySet()) {
            paintAiShowChip(e.getValue(),
                    e.getKey().equals(cur));
        }
    }

    private void refreshTagPosChips() {
        String dis = impBadgesDisabledPref();
        for (java.util.Map.Entry<String, TextView> e
                : tagPosChips.entrySet()) {
            boolean off = false;
            for (String s : dis.split(",")) {
                if (e.getKey().equals(s.trim())) {
                    off = true;
                }
            }
            paintAiShowChip(e.getValue(), !off);
        }
    }

    /** 标签位置落盘——与 setBadgeStyle 同路
     * （prefs + 备份 + FEATURE_TOGGLE 的 show
     * extra），键 aiTagPos，默认 after（应用名
     * 后）。 */
    private void setTagPos(String mode) {
        prefs.edit().putString("aiTagPos", mode)
                .commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "aiTagPos");
        i.putExtra("enabled", true);
        i.putExtra("show", mode);
        sendBroadcast(i);
        refreshTagPosModeChips();
    }

    /** v1039: 标签样式 chip——与 buildTagPosChip
     * 同构，只换落盘键 aiTagStyle（light = 浅底 /
     * sat = 饱和 / outline = 描边）。 */
    private TextView buildTagStyleChip(final String id,
            String label) {
        TextView chip = buildRecallTtlChip(label);
        tagStyleChips.put(id, chip);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setTagStyle(id);
            }
        });
        return chip;
    }

    /** v1039: aiTagStyle 类型安全读 + 存量毒值自愈
     * （同 tagPosPref 口径）——异类值 remove 清掉
     * 按默认 sat（饱和）走，绝不让 getString 直
     * 抛。 */
    private String tagStylePref() {
        try {
            Object v = prefs.getAll().get("aiTagStyle");
            if (v instanceof String) {
                return (String) v;
            }
            if (v != null) {
                prefs.edit().remove("aiTagStyle").commit();
            }
        } catch (Throwable ignored) {
        }
        return "sat";
    }

    private void refreshTagStyleChips() {
        String cur = FeatureFlags.parseAiTagStyle(
                tagStylePref());
        for (java.util.Map.Entry<String, TextView> e
                : tagStyleChips.entrySet()) {
            paintAiShowChip(e.getValue(),
                    e.getKey().equals(cur));
        }
    }

    /** v1039: 标签样式落盘——与 setTagPos 同路
     * （prefs + 备份 + FEATURE_TOGGLE 的 show
     * extra），键 aiTagStyle，默认 sat（饱和）。 */
    private void setTagStyle(String mode) {
        prefs.edit().putString("aiTagStyle", mode)
                .commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "aiTagStyle");
        i.putExtra("enabled", true);
        i.putExtra("show", mode);
        sendBroadcast(i);
        refreshTagStyleChips();
    }

    // v928: Agent 供血模式读取（类型安全自愈，同
    // badgeStylePref 口径）：毒值清掉回默认 free。
    private String agentSwapModePref() {
        try {
            String s = prefs.getString("agentSwapMode",
                    null);
            if (s != null) {
                return "key".equals(s) ? "key" : "free";
            }
        } catch (ClassCastException poison) {
            prefs.edit().remove("agentSwapMode").commit();
            SettingsStore.saveAll(this);
        }
        return "free";
    }

    private void refreshAgentSwapChips() {
        String cur = agentSwapModePref();
        for (java.util.Map.Entry<String, TextView> e
                : agentSwapModeChips.entrySet()) {
            paintAiShowChip(e.getValue(),
                    e.getKey().equals(cur));
        }
    }

    private TextView buildAgentSwapModeChip(
            final String id, String label) {
        TextView chip = buildRecallTtlChip(label);
        agentSwapModeChips.put(id, chip);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setAgentSwapMode(id);
            }
        });
        return chip;
    }

    /** v928: Agent 供血模式落盘（prefs + 镜像 +
     * FEATURE_TOGGLE 的 show extra），键
     * agentSwapMode，默认 free。NS 的 prefs 监听
     * 会把新配置整包推给 Aicy 进程。 */
    private void setAgentSwapMode(String mode) {
        String value = "key".equals(mode) ? "key" : "free";
        prefs.edit().putString("agentSwapMode", value)
                .commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "agentSwapMode");
        i.putExtra("enabled", true);
        i.putExtra("show", value);
        sendBroadcast(i);
        // v953: 模式拨动同款外科同步镜像（src=app，
        // 理由见开关拨动处）。
        SettingsStore.syncAgentSwapMirror(this,
                isOn("agentSwap"), value, "app");
        refreshAgentSwapChips();
    }

    // v928: 供血模式 chips 依附供血开关与 AI 总开
    // 关：任一关时整盒置灰不可点。
    private void refreshAgentSwapLinkage() {
        if (agentSwapModeBox != null) {
            boolean on = isOn("aiEnabled")
                    && isOn("agentSwap");
            agentSwapModeBox.setAlpha(on ? 1f : 0.45f);
            // v1239: 行本体留可用、只禁后代（点灰行
            // 弹「去打开」提示，见 aiGreyTouchBlock）。
            agentSwapModeBox.setOnTouchListener(
                    aiGreyTouchBlock);
            setAiGreyTreeEnabled(agentSwapModeBox, on);
        }
    }

    // v955: 「Aicy 任务机器人」行同 chips 的从属口
    // 径：AI 总开关关 || 供血关 -> 整行置灰不可点
    // （机器人工具的门 = agentSwap && aicyRobot-
    // Tool，见 Aicy 侧 RobotTool）。
    private void refreshRobotToolLinkage() {
        if (aicyRobotToolRow != null) {
            boolean on = isOn("aiEnabled")
                    && isOn("agentSwap");
            aicyRobotToolRow.setAlpha(on ? 1f : 0.45f);
            // v1239: 行本体留可用、只禁后代（点灰行
            // 弹「去打开」提示，见 aiGreyTouchBlock）。
            aicyRobotToolRow.setOnTouchListener(
                    aiGreyTouchBlock);
            setAiGreyTreeEnabled(aicyRobotToolRow, on);
        }
    }

    // v956: 机器人换供血模式读取（类型安全自愈，
    // 同 agentSwapModePref 口径）：毒值清掉回默认
    // free。
    private String robotBrainModePref() {
        try {
            String s = prefs.getString("robotBrainMode",
                    null);
            if (s != null) {
                return "paid".equals(s) ? "paid" : "free";
            }
        } catch (ClassCastException poison) {
            prefs.edit().remove("robotBrainMode")
                    .commit();
            SettingsStore.saveAll(this);
        }
        return "free";
    }

    private void refreshRobotBrainModeChips() {
        String cur = robotBrainModePref();
        for (java.util.Map.Entry<String, TextView> e
                : robotBrainModeChips.entrySet()) {
            paintAiShowChip(e.getValue(),
                    e.getKey().equals(cur));
        }
    }

    private TextView buildRobotBrainModeChip(
            final String id, String label) {
        TextView chip = buildRecallTtlChip(label);
        robotBrainModeChips.put(id, chip);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setRobotBrainMode(id);
            }
        });
        return chip;
    }

    /** v956: 机器人换供血模式落盘（prefs + 镜像 +
     * FEATURE_TOGGLE 的 show extra），键
     * robotBrainMode，默认 free。NS 的 prefs 监听
     * 会把新配置整包推给 Aicy 与 taskagent。 */
    private void setRobotBrainMode(String mode) {
        String value = "paid".equals(mode)
                ? "paid" : "free";
        prefs.edit().putString("robotBrainMode", value)
                .commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "robotBrainMode");
        i.putExtra("enabled", true);
        i.putExtra("show", value);
        sendBroadcast(i);
        // v956: 模式拨动同款外科同步镜像（src=app，
        // 理由见开关拨动处）。
        SettingsStore.syncRobotBrainMirror(this,
                isOn("robotBrainSwap"), value, "app");
        refreshRobotBrainModeChips();
    }

    // v956: 「任务机器人换供血」行 + 模式 chips 盒
    // 的从属口径：AI 总开关关 || 供血关 -> 整段置
    // 灰不可点（换供血的门 = 本开关开，但配置走供
    // 血整包通道，供血关时 Aicy 侧收不到配置，按
    // wei 定的主从口径整段置灰）。
    private void refreshRobotBrainLinkage() {
        boolean on = isOn("aiEnabled")
                && isOn("agentSwap");
        if (robotBrainSwapRow != null) {
            robotBrainSwapRow.setAlpha(on ? 1f : 0.45f);
            // v1239: 行本体留可用、只禁后代（点灰行
            // 弹「去打开」提示，见 aiGreyTouchBlock）。
            robotBrainSwapRow.setOnTouchListener(
                    aiGreyTouchBlock);
            setAiGreyTreeEnabled(robotBrainSwapRow, on);
        }
        if (robotBrainModeBox != null) {
            robotBrainModeBox.setAlpha(on ? 1f : 0.45f);
            robotBrainModeBox.setOnTouchListener(
                    aiGreyTouchBlock);
            setAiGreyTreeEnabled(robotBrainModeBox, on);
        }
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

    /** v876: 呼吸灯形态 chip——细边 / 小签，与位置
     * chips 同款（buildRecallTtlChip + 青绿 painter）。 */
    private TextView buildLightFormChip(final boolean slim,
            String label) {
        TextView chip = buildRecallTtlChip(label);
        lightFormChips.put(slim ? "slim" : "tab", chip);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setLightDotForm(slim);
            }
        });
        return chip;
    }

    private void refreshLightFormChips() {
        boolean slim = prefs.getBoolean("lightSlimDot", true);
        for (java.util.Map.Entry<String, TextView> e
                : lightFormChips.entrySet()) {
            paintLightPosChip(e.getValue(),
                    "slim".equals(e.getKey()) == slim);
        }
    }

    /** v876: 呼吸灯形态落盘：prefs 布尔 + 镜像文件 +
     * 广播给 SystemUI 当场换形态（布尔键走
     * FEATURE_TOGGLE 的 enabled 通道，同普通开关；
     * SystemUI 侧 FeatureFlags.set 收值、XposedEntry
     * 喊 refreshLightDot 重排，不用重启）。 */
    private void setLightDotForm(boolean slim) {
        prefs.edit().putBoolean("lightSlimDot", slim)
                .commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "lightSlimDot");
        i.putExtra("enabled", slim);
        sendBroadcast(i);
        refreshLightFormChips();
        refreshLightFormLinkage();
        refreshLightGlowRowVisibility();
    }

    /** v883: 光效开关行显隐——只跟形态走：小签才
     * 显示，细边整行 GONE（不是置灰，wei 定：细边
     * 不要这个光效、开关也不出现）。 */
    private void refreshLightGlowRowVisibility() {
        if (lightTabGlowRow == null) {
            return;
        }
        boolean slim = prefs.getBoolean("lightSlimDot", true);
        lightTabGlowRow.setVisibility(
                slim ? View.GONE : View.VISIBLE);
    }

    /** v876: 形态联动——小签形态下细条长度行置灰禁
     * 拨（细条长度只管细边形态；口径同
     * refreshPillPosLinkage）。 */
    private void refreshLightFormLinkage() {
        if (lightSlimLenRow == null) {
            return;
        }
        boolean slim = prefs.getBoolean("lightSlimDot", true);
        lightSlimLenRow.setAlpha(slim ? 1f : 0.45f);
        setViewTreeEnabled(lightSlimLenRow, slim);
    }

    /** v969: 呼吸周期滑杆行——样式照细条长度行（浅
     * 色轨行）：拖动只改数字（x.x 秒），松手落盘广
     * 播。量程存全程周期 1200–6000ms、步进 200ms，
     * 默认 3200 = 现行周期；动画半程 = 周期 / 2。 */
    private View buildLightBreathRow() {
        final int min = 1200;
        final int step = 200;
        final int max = 6000;
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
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
        label.setText("呼吸周期");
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
        final int cur = FeatureFlags
                .parseLightBreathPeriodMs(
                        prefs.getString(
                                "lightBreathPeriodMs",
                                "3200"));
        val.setText(String.format(java.util.Locale.US,
                "%.1f 秒", cur / 1000f));
        labelRow.addView(val);
        box.addView(labelRow);
        box.addView(sliderRow(cur / 1000.0,
                min / 1000.0, max / 1000.0, 0.2,
                new SeekShow() {
                    @Override
                    public void show(double v) {
                        val.setText(String.format(
                                java.util.Locale.US,
                                "%.1f 秒", v));
                    }
                },
                new SeekDone() {
                    @Override
                    public void done(double v) {
                        int ms = (int) Math.round(
                                v * 1000);
                        setLightBreathPeriodMs(ms);
                    }
                }));
        return box;
    }

    /** v969: 呼吸周期落盘：prefs + 备份 + 广播给
     * SystemUI 即时改呼吸节奏（走 FEATURE_TOGGLE 的
     * period extra 通道，同细条长度 len 口径）。 */
    private void setLightBreathPeriodMs(int ms) {
        prefs.edit().putString("lightBreathPeriodMs",
                String.valueOf(ms)).commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "lightBreathPeriodMs");
        i.putExtra("enabled", true);
        i.putExtra("period", String.valueOf(ms));
        sendBroadcast(i);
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
        box.addView(sliderRow(cur, min, max, 1,
                new SeekShow() {
                    @Override
                    public void show(double v) {
                        val.setText(
                                (int) Math.round(v)
                                        + "dp");
                    }
                },
                new SeekDone() {
                    @Override
                    public void done(double v) {
                        setLightSlimLen(
                                (int) Math.round(v));
                    }
                }));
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
        box.addView(sliderRow(Math.round(cur * 100),
                6, 94, 1,
                new SeekShow() {
                    @Override
                    public void show(double v) {
                        val.setText(Math.round(v) + "%");
                    }
                },
                new SeekDone() {
                    @Override
                    public void done(double v) {
                        applyLightDotYFrac(
                                (float) (v / 100.0), true);
                    }
                },
                new SeekShow() {
                    @Override
                    public void show(double v) {
                        applyLightDotYFrac(
                                (float) (v / 100.0), false);
                    }
                }, 120));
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
        box.addView(sliderRow(Math.round(cur * 100),
                6, 94, 1,
                new SeekShow() {
                    @Override
                    public void show(double v) {
                        val.setText(Math.round(v) + "%");
                    }
                },
                new SeekDone() {
                    @Override
                    public void done(double v) {
                        applyLightDotYLandFrac(
                                (float) (v / 100.0), true);
                    }
                },
                new SeekShow() {
                    @Override
                    public void show(double v) {
                        applyLightDotYLandFrac(
                                (float) (v / 100.0), false);
                    }
                }, 120));
        return box;
    }

    /** v873: 当前生效的弹出通知（药丸）顶边比例——
     * 只读 prefs 算，口径与 FeatureFlags.lightPill
     * YFrac 一致：lightPillY 存量优先（6%–94% 有
     * 效），空/越界回默认 0.122（呼吸灯出厂同高）。 */
    private float curLightPillYFrac() {
        String y = prefs.getString("lightPillY", "");
        if (y != null && !y.isEmpty()) {
            try {
                float f = Float.parseFloat(y.trim());
                if (f >= 0.06f && f <= 0.94f) {
                    return f;
                }
            } catch (Throwable ignored) {
            }
        }
        return 0.122f;
    }

    /** v873: 弹出通知位置落盘/推送——独立键
     * lightPillY（药丸顶边占屏高比例文本 %.3f），
     * 与横屏滑杆 applyLightDotYLandFrac 同款保存方
     * 式：persist 时 prefs 落盘 + SettingsStore
     * .saveAll 写镜像，并走 FEATURE_TOGGLE 的
     * yfrac 通道让 SystemUI 当场换位；拖动中
     * persist=false 只广播实时跟随。只在跟随关时
     * 生效（跟随开时滑杆置灰、值留着待关时用）。 */
    private void applyLightPillYFrac(float frac,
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
            prefs.edit().putString("lightPillY", yStr)
                    .commit();
            SettingsStore.saveAll(MainActivity.this);
        }
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "lightPillY");
        i.putExtra("enabled", true);
        i.putExtra("yfrac", yStr);
        sendBroadcast(i);
    }

    /** v873: 弹出通知位置滑杆行——样式照横屏上下
     * 位置行（浅色轨行）；量程 = 药丸顶边占屏高
     * 6%–94%（千分刻度）；拖动中节流广播实时跟
     * 随，松手落盘。跟随开时整行置灰禁拨
     * （refreshPillPosLinkage）。 */
    private View buildLightPillPosRow() {
        final int min = 60;
        final int max = 940;
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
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
        label.setText("弹出通知位置");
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
        final float cur = curLightPillYFrac();
        val.setText(Math.round(cur * 100) + "%");
        labelRow.addView(val);
        box.addView(labelRow);
        box.addView(sliderRow(Math.round(cur * 100),
                6, 94, 1,
                new SeekShow() {
                    @Override
                    public void show(double v) {
                        val.setText(Math.round(v) + "%");
                    }
                },
                new SeekDone() {
                    @Override
                    public void done(double v) {
                        applyLightPillYFrac(
                                (float) (v / 100.0), true);
                    }
                },
                new SeekShow() {
                    @Override
                    public void show(double v) {
                        applyLightPillYFrac(
                                (float) (v / 100.0), false);
                    }
                }, 120));
        return box;
    }

    /** v873: 弹出通知位置滑杆联动——跟随开时滑杆
     * 置灰禁拨（药丸位置由呼吸灯决定、滑杆值留着
     * 不动），跟随关时恢复（总开关管子开关规矩，
     * 口径同 refreshLightMusicLinkage）。 */
    private void refreshPillPosLinkage() {
        if (pillPosRow == null) {
            return;
        }
        boolean follow = isOn("pillFollowDot");
        pillPosRow.setAlpha(follow ? 0.45f : 1f);
        setViewTreeEnabled(pillPosRow, !follow);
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
     * 变形了」）；收口后七点同高同形、文字横排居中。
     * v969: 加「流转」点后共八点，横向内边距/间距再
     * 各收一档（10→8dp、6→5dp），仍同高同形单行。
     * v970: 再加「变色」点共九点，照例再各收一档
     * （8→7dp、5→4dp）。 */
    private void fixLightColorChipLayout(TextView chip) {
        chip.setSingleLine(true);
        chip.setPadding(dp(7), dp(7), dp(7), dp(7));
        LinearLayout.LayoutParams lp =
                (LinearLayout.LayoutParams)
                        chip.getLayoutParams();
        lp.rightMargin = dp(4);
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

    /** v969: 「流转」色点着色——底纹 = 六色横向渐变
     * （与细边上的纵向渐变同调色板），选中加青绿描
     * 边圈，白字。 */
    private void paintLightFlowChip(boolean sel) {
        if (lightFlowChip == null) {
            return;
        }
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable
                                .GradientDrawable.Orientation
                                .LEFT_RIGHT,
                        FeatureFlags.lightDotFlowColors());
        bg.setCornerRadius(dp(999));
        if (sel) {
            bg.setStroke(dp(2), PILL_TEAL);
        }
        lightFlowChip.setBackground(bg);
        lightFlowChip.setTextColor(Color.WHITE);
    }

    /** v970: 「变色」色点着色——底色 = 此刻呼吸相位
     * 采样到的轮换色（打开设置页时定格一帧），选中
     * 加青绿描边圈，白字。 */
    private void paintLightShiftChip(boolean sel) {
        if (lightShiftChip == null) {
            return;
        }
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable();
        bg.setColor(FeatureFlags.lightShiftColorNow());
        bg.setCornerRadius(dp(999));
        if (sel) {
            bg.setStroke(dp(2), PILL_TEAL);
        }
        lightShiftChip.setBackground(bg);
        lightShiftChip.setTextColor(Color.WHITE);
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
        // v969: 流转不是单色，摘要直接写「流转」（其
        // 解析色回落蓝，不能让它冒充蓝色）。
        boolean flowName = raw != null
                && "flow".equals(raw.trim());
        if (flowName) {
            name = "流转";
        }
        // v970: 变色同理——摘要直接写「变色」，不让它
        // 的采样色冒充某个预设色名。
        boolean shiftName = raw != null
                && "shift".equals(raw.trim());
        if (shiftName) {
            name = "变色";
            flowName = true;
        }
        String[][] presets = new String[][]{
                {"blue", "蓝"}, {"green", "绿"},
                {"purple", "紫"}, {"orange", "橙"},
                {"pink", "粉"}, {"cyan", "青"}};
        for (String[] p : presets) {
            if (!flowName && FeatureFlags
                    .lightDotColorValue(p[0]) == cur) {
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
        // v969: 流转选中时预设点与自定义点都不亮（它
        // 的解析色回落蓝，不许把蓝点误亮成选中）。
        boolean flowSel = raw != null
                && "flow".equals(raw.trim());
        // v970: 变色选中时同理，预设/流转/自定义都不
        // 亮，只亮变色点本身。
        boolean shiftSel = raw != null
                && "shift".equals(raw.trim());
        boolean custom = !flowSel && !shiftSel;
        for (java.util.Map.Entry<String, TextView> e
                : lightColorChips.entrySet()) {
            boolean sel = !flowSel && !shiftSel
                    && FeatureFlags.lightDotColorValue(
                            e.getKey()) == cur;
            if (sel) {
                custom = false;
            }
            paintLightColorChip(e.getValue(), e.getKey(),
                    sel);
        }
        paintLightFlowChip(flowSel);
        paintLightShiftChip(shiftSel);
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

    /** v969: 「流转」落盘——与预设同一键、同一
     * FEATURE_TOGGLE color 通道，只是值是字面
     * "flow"（FeatureFlags.parseLightDotColor 认这
     * 个值；SystemUI 细边据此走六色渐变流转）。 */
    private void setLightDotFlow() {
        prefs.edit().putString("lightDotColor", "flow")
                .commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "lightDotColor");
        i.putExtra("enabled", true);
        i.putExtra("color", "flow");
        sendBroadcast(i);
        refreshLightColorChips();
    }

    /** v970: 「变色」落盘——与流转同一键、同一通道，
     * 值是字面 "shift"（FeatureFlags.parseLightDot
     * Color 认这个值；SystemUI 两形态据此走底色随呼
     * 吸相位轮换）。 */
    private void setLightDotShift() {
        prefs.edit().putString("lightDotColor", "shift")
                .commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "lightDotColor");
        i.putExtra("enabled", true);
        i.putExtra("color", "shift");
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

    /** v1234: 取色弹窗数值填写行（不用滑杆）——
     * 标签 + 自定义数值输入，校验范围、非法回退。 */
    /** v1237: 取色弹窗滑竿行（wei 补：6 项数值填写改回
     * 滑竿，与「滑竿加回来吧」一致）——横行：名 + 滑
     * 竿 + 当前值；只在手拖时回调（fromUser），程序
     * 同步改进度只刷新值显不回写，HSV 与 RGB 两组互
     * 相同步不打架。 */
    private SeekBar addPickerSlider(LinearLayout box,
            final String label, final int max, int value,
            final SeekShow onUser) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(4);
        row.setLayoutParams(rlp);
        TextView lab = new TextView(this);
        lab.setText(label);
        lab.setTextSize(13);
        lab.setTextColor(L_INK);
        lab.setLayoutParams(new LinearLayout.LayoutParams(
                dp(36), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(lab);
        final SeekBar seek = new SeekBar(this);
        seek.setMax(max);
        seek.setProgress(value);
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
        seek.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(seek);
        final TextView val = new TextView(this);
        val.setTextSize(13);
        val.setTextColor(PILL_TEAL);
        val.setTypeface(val.getTypeface(),
                android.graphics.Typeface.BOLD);
        val.setText(String.valueOf(value));
        val.setGravity(Gravity.RIGHT);
        LinearLayout.LayoutParams vlp =
                new LinearLayout.LayoutParams(dp(34),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.leftMargin = dp(8);
        val.setLayoutParams(vlp);
        row.addView(val);
        seek.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(
                            SeekBar s, int progress,
                            boolean fromUser) {
                        val.setText(
                                String.valueOf(progress));
                        if (fromUser && onUser != null) {
                            onUser.show(progress);
                        }
                    }

                    @Override
                    public void onStartTrackingTouch(
                            SeekBar s) {
                    }

                    @Override
                    public void onStopTrackingTouch(
                            SeekBar s) {
                    }
                });
        box.addView(row);
        return seek;
    }

    /** v1234: 自定义取色弹窗——预览块 + HSV/RGB
     * 两组互相同步；确定才落盘。
     * v1237: wei 补——6 项数值填写改回滑竿（与「滑竿
     * 加回来吧」一致），弹窗不留数值填写；同步口径
     * 不变（HSV 拖→RGB 跟，RGB 拖→HSV 跟，预览跟）。
     * 只响应手拖（fromUser），程序同步改进度不回写。 */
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
        final SeekBar[] sliders = new SeekBar[6];
        // HSV 拖动：改 hsva → 算 RGB → 同步 RGB 三条滑竿 + 预览。
        final Runnable[] applyHsv = new Runnable[1];
        applyHsv[0] = new Runnable() {
            @Override
            public void run() {
                int c = Color.HSVToColor(new float[]{
                        hsva[0], hsva[1], hsva[2]});
                rgb[0] = Color.red(c);
                rgb[1] = Color.green(c);
                rgb[2] = Color.blue(c);
                for (int k = 0; k < 3; k++) {
                    if (sliders[3 + k] != null) {
                        sliders[3 + k].setProgress(
                                rgb[k]);
                    }
                }
                preview.setBackground(rounded(c, dp(10)));
            }
        };
        // RGB 拖动：改 rgb → 算 HSV → 同步 HSV 三条滑竿 + 预览。
        final Runnable[] applyRgb = new Runnable[1];
        applyRgb[0] = new Runnable() {
            @Override
            public void run() {
                int c = Color.rgb(rgb[0], rgb[1],
                        rgb[2]);
                Color.colorToHSV(c, hsva);
                if (sliders[0] != null) {
                    sliders[0].setProgress(
                            Math.round(hsva[0]));
                    sliders[1].setProgress(Math.round(
                            hsva[1] * 100));
                    sliders[2].setProgress(Math.round(
                            hsva[2] * 100));
                }
                preview.setBackground(rounded(c, dp(10)));
            }
        };
        sliders[0] = addPickerSlider(box, "色相", 360,
                Math.round(hsva[0]), new SeekShow() {
                    @Override
                    public void show(double v) {
                        hsva[0] = (float) v;
                        applyHsv[0].run();
                    }
                });
        sliders[1] = addPickerSlider(box, "饱和", 100,
                Math.round(hsva[1] * 100),
                new SeekShow() {
                    @Override
                    public void show(double v) {
                        hsva[1] = (float) (v / 100.0);
                        applyHsv[0].run();
                    }
                });
        sliders[2] = addPickerSlider(box, "明度", 100,
                Math.round(hsva[2] * 100),
                new SeekShow() {
                    @Override
                    public void show(double v) {
                        hsva[2] = (float) (v / 100.0);
                        applyHsv[0].run();
                    }
                });
        String[] names = new String[]{"红", "绿", "蓝"};
        for (int k = 0; k < 3; k++) {
            final int idx = k;
            sliders[3 + k] = addPickerSlider(box,
                    names[k], 255, rgb[k],
                    new SeekShow() {
                        @Override
                        public void show(double v) {
                            rgb[idx] =
                                    (int) Math.round(v);
                            applyRgb[0].run();
                        }
                    });
        }
        SettingsUi.showForm(this, "自定义呼吸灯颜色",
                null, box, "确定", new Runnable() {
                    @Override
                    public void run() {
                        setLightDotCustomColor(
                                Color.rgb(rgb[0], rgb[1],
                                        rgb[2]));
                    }
                });
    }

    /** v567: 面板外观落盘：打包成 lightPanelStyle
     * 字符串——prefs + 备份 + 广播给 SystemUI 对齐（与
     * setLightDotPos 同通道）。v896 起九项（加四项卡
     * 片透明度）。v902: 打包值恒为不透明值（透明度只
     * 在滑杆显示层翻面），本函数与串格式一字不变。 */
    private void saveLightPanelStyle() {
        // v896: 九项一起打包（前五项面板外观 + 四项
        // 卡片透明度，存的仍是不透明值），同串同通道。
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lightStyleVals.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(lightStyleVals[i]);
        }
        String packed = FeatureFlags.parseLightPanelStyle(
                sb.toString());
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

    // v1237: wei 补——取色弹窗 6 项数值填写改回滑竿后，
    // numericInputRow / NumCommit 已无调用方，整段删除；
    // 全 App 不再留数值填写（取色弹窗也不留）。

    /** v1236: 滑竿行（wei 令滑竿加回来，撤下 v1234 数值填写）——
     * 与 v1234 前的滑竿行为一致：拖动只改本地值与数字，松手
     * 才落盘广播；onLive 拖动中节流广播实时跟随（位置类行
     * 用，persist=false），松手 onRelease 落盘。步进 step
     * 定档位（语速 0.1、音调 0.2、呼吸周期 0.2 秒）。 */
    private interface SeekShow {
        void show(double v);
    }

    private interface SeekDone {
        void done(double v);
    }

    private SeekBar sliderRow(double cur, double min,
            double max, double step,
            final SeekShow onDrag,
            final SeekDone onRelease) {
        return sliderRow(cur, min, max, step, onDrag,
                onRelease, null, 0);
    }

    private SeekBar sliderRow(double cur, double min,
            double max, double step,
            final SeekShow onDrag,
            final SeekDone onRelease,
            final SeekShow onLive,
            final long liveThrottleMs) {
        final SeekBar seek = new SeekBar(this);
        final int steps = Math.max(1,
                (int) Math.round((max - min) / step));
        seek.setMax(steps);
        seek.setProgress(
                (int) Math.round((cur - min) / step));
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
        final double[] curV = new double[]{cur};
        final long[] lastLive = new long[]{0};
        seek.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar s,
                            int progress, boolean fromUser) {
                        double v = min + progress * step;
                        v = Math.round(v * 10) / 10.0;
                        curV[0] = v;
                        if (onDrag != null) {
                            onDrag.show(v);
                        }
                        if (onLive != null) {
                            long now = android.os.SystemClock
                                    .uptimeMillis();
                            if (now - lastLive[0]
                                    >= liveThrottleMs) {
                                lastLive[0] = now;
                                onLive.show(v);
                            }
                        }
                    }

                    @Override
                    public void onStartTrackingTouch(SeekBar s) {
                    }

                    @Override
                    public void onStopTrackingTouch(SeekBar s) {
                        if (onRelease != null) {
                            onRelease.done(curV[0]);
                        }
                    }
                });
        return seek;
    }

    private View buildLightStyleSliderRow(final String labelText,
            final int idx, final int min, final int max,
            final String unit) {
        return buildLightStyleSliderRow(labelText, idx, min,
                max, unit, false);
    }

    /** v902: flipAlpha 重载——透明度滑杆专用（wei 定：
     * 全部「不透明度」统一改「透明度」，名字和数值一起
     * 翻、效果不变）。内部 lightStyleVals 仍存不透明值
     * （打包串/解析/消费点全不动，老配置无损）；本行只
     * 在显示层翻：显示值 = 100 − 内部值，min/max 按翻
     * 转后的透明度范围给（内部 30–100 ↔ 透明 0–70；
     * 内部 0–100 ↔ 透明 0–100），拖动写回 = 100 − 显
     * 示值。滑杆往右 = 越透明。 */
    private View buildLightStyleSliderRow(final String labelText,
            final int idx, final int min, final int max,
            final String unit, final boolean flipAlpha) {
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
        // v902: 翻转行显示透明度（100 − 内部不透明值）。
        final int disp0 = flipAlpha
                ? 100 - lightStyleVals[idx] : lightStyleVals[idx];
        val.setText(disp0 + unit);
        labelRow.addView(val);
        box.addView(labelRow);

        box.addView(sliderRow(disp0, min, max, 1,
                new SeekShow() {
                    @Override
                    public void show(double v) {
                        int disp = (int) Math.round(v);
                        lightStyleVals[idx] = flipAlpha
                                ? 100 - disp : disp;
                        val.setText(disp + unit);
                    }
                },
                new SeekDone() {
                    @Override
                    public void done(double v) {
                        saveLightPanelStyle();
                    }
                }));
        return box;
    }

    // ================= 试听 =================


    // ================= 自定义文件 =================


    @Override
    protected void onActivityResult(int requestCode, int resultCode,
            Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 9162) {
            // v916: 启动门整页风险告知的结果——确认 /
            // 不使用 AI 都回 OK（门标记已在该页落盘），
            // 接着走统一权限申请；取消回 CANCELED，
            // 直接退出 App（不落盘，下次还弹）。
            if (resultCode == RESULT_OK) {
                maybeRequestStartupPermissions();
            } else {
                exitStartupApp();
            }
            return;
        }
        if (requestCode == 9163) {
            // v1285: 首次打开权限页的结果——同意/
            // 暂不同意都继续走冷启动链（暂不同意只
            // 是不学记忆点，基础功能照常用；页本身
            // 已落盘 shown 标记，不再重复弹）。
            startColdStartChain();
            return;
        }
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
            // v923: 补 10 秒超时（全盘审计候选 4：这是主
            // 线程上最后一个无超时等待——su 授权框没人理
            // 时形象图导入能把主线程永久挂住）。超时杀进
            // 程、按失败处理并留日志，与 SettingsStore 的
            // su 路 10 秒口径对齐。
            boolean done = p.waitFor(10,
                    java.util.concurrent.TimeUnit.SECONDS);
            if (!done) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
                FileLog.i("soundCopyViaSu timeout 10s dst="
                        + dst.getAbsolutePath());
                return false;
            }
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

    /** v1151: 称呼写公开目录 callname.txt
     * （SystemUI 侧摘要生成读；与 personaWriteName
     * 同法）。 */
    private void callNameWriteMirror() {
        try {
            String call = getSharedPreferences(
                    "flymebobo_ai", MODE_PRIVATE).getString(
                    "aiSummaryCallName", "");
            java.io.File tmp = new java.io.File(
                    getFilesDir(), "call_name.txt");
            OutputStream out = new FileOutputStream(tmp);
            try {
                out.write(call.getBytes("UTF-8"));
            } finally {
                out.close();
            }
            java.io.File pub = new java.io.File(
                    SettingsStore.DIR_PUBLIC, "callname.txt");
            if (!soundCopyFile(tmp, pub)) {
                soundCopyViaSu(tmp, pub);
            }
        } catch (Throwable ignored) {
        }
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
     * 浅灰底灰字，12dp 圆角）。点时长 = 以该时长开
     * 启/重启并收起，点「关闭」= 提前取消并收起。状
     * 态签名变了才重建（refreshQuietSilence 调用）。
     * v908: 选中态改单选一组（wei 定，截图实证旧口
     * 径自相矛盾：未开启时「关闭」与存量时长同时
     * 亮）——只从 TempSilence 实际状态推导（active()
     * 即 until 未到期、s.minutes 即正在跑的时长），
     * 不再看存量所选：未开启只亮「关闭」；静默中只
     * 亮正在跑的那档、「关闭」熄掉；到期/取消后经
     * refreshQuietSilence 对账回到只亮「关闭」。 */
    private void buildQuietSilenceButtons() {
        if (quietSilenceBtnBox == null) {
            return;
        }
        TempSilence.State s = TempSilence.readState(this);
        boolean active = s.active();
        String key = active + "|" + (active ? s.minutes : 0);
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
            boolean sel = active && min == s.minutes;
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
        if ("music".equals(key)) {
            // v882: 音乐子行在「面板卡片」卡内又套了一
            // 层折叠（音乐卡片展开区）——先展开父卡，
            // 再展开音乐区，两层都开才定位得到子行。
            // v907: 音乐区即「音乐卡」折叠组本体，口径
            // 不变（组头与本键共用 setMusicSubExpanded）。
            expandCard("panel");
            setMusicSubExpanded(true);
            return;
        }
        if ("infofold".equals(key)) {
            // v907: 信息卡组各项在「面板卡片」卡内的
            // 「信息卡」折叠组里——先展开父卡、再展开
            // 本组，落点才定位得到。
            expandCard("panel");
            setInfoFoldExpanded(true);
            return;
        }
        if ("notiffold".equals(key)) {
            // v907: 通知卡组同上（expandCard
            // "notiffold"）。
            expandCard("panel");
            setNotifFoldExpanded(true);
            return;
        }
        if ("otherfold".equals(key)) {
            // v907: 其他组同上（expandCard "otherfold"）。
            expandCard("panel");
            setOtherFoldExpanded(true);
            return;
        }
        if ("dotfold".equals(key)) {
            // v907: 呼吸灯组各项在「呼吸灯与面板」卡内
            // 的「呼吸灯」折叠组里——先展开父卡、再展
            // 开本组，落点才定位得到。
            expandCard("light");
            setDotFoldExpanded(true);
            return;
        }
        if ("pillfold".equals(key)) {
            // v907: 气泡组同上（expandCard "pillfold"）。
            expandCard("light");
            setPillFoldExpanded(true);
            return;
        }
        if ("panelfold".equals(key)) {
            // v907: 面板组同上（expandCard "panelfold"）。
            expandCard("light");
            setPanelFoldExpanded(true);
            return;
        }
        if ("cardalpha".equals(key)) {
            // v896: 四滑杆在「呼吸灯与面板」卡外观组内
            // 又套了一层折叠（卡片透明度调整）——先展
            // 开父卡、再展开折叠区，落点才定位得到。
            // v907: 卡片透明度调整子组随外观卡改版套进
            // 「面板」折叠组——连带展开面板组，共三层。
            expandCard("light");
            setPanelFoldExpanded(true);
            setCardAlphaExpanded(true);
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
        if ("aisumfold".equals(key)) {
            // v1202: 摘要与打标已折叠进 AI 管家——
            // 先展开父卡、再展开管家、再展开本分区，
            // 落点才定位得到（三层口径）。
            expandCard("ai");
            setAiButlerFoldExpanded(true);
            setAiSumFoldExpanded(true);
            return;
        }
        if ("aipersonafold".equals(key)) {
            // v1151: 「AI 形象」组（头像/名字/称呼/
            // 音色）——先展开父卡、再展开本组。
            expandCard("ai");
            setAiPersonaFoldExpanded(true);
            return;
        }
        if ("aibutlerfold".equals(key)) {
            expandCard("ai");
            setAiButlerFoldExpanded(true);
            return;
        }
        if ("aimemfold".equals(key)) {
            expandCard("ai");
            setAiMemFoldExpanded(true);
            return;
        }
        if ("aimanualfold".equals(key)) {
            expandCard("ai");
            setAiManualFoldExpanded(true);
            return;
        }
        if ("aichannelfold".equals(key)) {
            expandCard("ai");
            setAiChannelFoldExpanded(true);
            return;
        }
        if ("aisuperfold".equals(key)) {
            // v974: 供血小节各行在「AI 通道」组内又套
            // 了一层「超级Aicy」大类折叠——先展开父
            // 卡、再展开通道组、再展开大类，落点才定
            // 位得到（同 "cardalpha" 三层口径）。
            expandCard("ai");
            setAiChannelFoldExpanded(true);
            setAiSuperFoldExpanded(true);
            return;
        }
        if ("voicefold".equals(key)) {
            // v1012: 语音播报各行在「早报与消息提醒」
            // 卡内的「语音播报」折叠组里——先展开父
            // 卡、再展开本组，落点才定位得到（同页内
            // 其余折叠组口径）。
            expandCard("remind");
            setVoiceFoldExpanded(true);
            return;
        }
        if ("remind".equals(key)) {
            // v907: 提醒卡整卡改折叠卡（卡头「早报与消
            // 息提醒」）——搜索跳转先展开整卡，同
            // "light"/"ai" 口径。
            if (remindBody != null
                    && remindBody.getVisibility()
                            != View.VISIBLE) {
                remindBody.setVisibility(View.VISIBLE);
                Object tag = remindBody.getTag();
                if (tag instanceof boolean[]) {
                    ((boolean[]) tag)[0] = true;
                }
                if (remindChev != null) {
                    setChevronExpanded(remindChev, true);
                }
            }
            return;
        }
        if ("testfold".equals(key)) {
            // v1168: 「到家判定测试」折叠组（数据与关于
            // 卡内）——搜索跳转先展开本组，落点才定位
            // 得到，同其余折叠组口径。
            setTestFoldExpanded(true);
            return;
        }
        if ("trigtest".equals(key)) {
            // v1260: 「触发检测（测试）」折叠组——搜
            // 索跳转先展开本组，落点才定位得到，同
            // testfold 口径。
            setTrigTestFoldExpanded(true);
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
            setChevronExpanded(cardChevrons.get(key),
                    true);
            // v1205: 搜索展开本段自动收起同级其余段。
            accordionOpened(commonAccordion, key);
        }
    }

    // ================= v527 设置搜索 =================

    private void addSearch(String title, String path, String keywords,
            String targetId, String expandKey) {
        searchIndex.add(new SearchEntry(title, remapSearchPath(path), keywords,
                searchTargets.get(targetId), expandKey));
    }

    private void addSearch(String title, String path, String keywords,
            View target, String expandKey) {
        searchIndex.add(new SearchEntry(title, remapSearchPath(path), keywords,
                target, expandKey));
    }

    /** v1027: 子页面型搜索条目（SearchEntry 的 activity
     *  构造器此前无调用方）——跳转 startActivity 并带
     *  highlight 锚点参数，子页面自理定位。 */
    private void addSearch(String title, String path, String keywords,
            Class<?> activity, String highlight) {
        searchIndex.add(new SearchEntry(title, remapSearchPath(path), keywords,
                activity, highlight));
    }

    /** 索引 = 主页卡片 + 卡内子项 + 子页面项；keywords 含同义词
     * （搜「安静」命中临时静默、搜「验证码」命中打码等）。 */
    private void buildSearchIndex() {
        searchIndex.clear();
        if (lightCardView != null) {
            // v907: 外观卡按对象分三组折叠，路径改记组
            // 路径、展开键改记所在组（跳转自动展开）。
            addSearch("呼吸灯位置", "呼吸灯与面板 › 呼吸灯 › 呼吸灯位置",
                    "呼吸灯 位置 左边 右边 靠上 中间 靠下 拖动",
                    lightCardView, "dotfold");
            addSearch("呼吸灯颜色", "呼吸灯与面板 › 呼吸灯 › 呼吸灯颜色",
                    "呼吸灯 颜色 呼吸灯颜色 发光 边缘发光 光晕 常亮 流转 渐变 彩色 变色 呼吸变色",
                    lightCardView, "dotfold");
            // v969: 呼吸周期滑杆（颜色行正下方）。
            addSearch("呼吸周期", "呼吸灯与面板 › 呼吸灯 › 呼吸周期",
                    "呼吸灯 呼吸 周期 节奏 快慢 呼吸时间",
                    lightBreathRow, "dotfold");
            // v876: 呼吸灯形态（细边 / 小签）。
            addSearch("呼吸灯形态", "呼吸灯与面板 › 呼吸灯 › 呼吸灯形态",
                    "呼吸灯 形态 细边 小签 切换",
                    lightFormRow, "dotfold");
            // v883: 呼吸灯光效（行只在小签形态下显
            // 示，搜索落点就是这一行）。
            addSearch("呼吸灯光效", "呼吸灯与面板 › 呼吸灯 › 呼吸灯光效",
                    "呼吸灯 光效 光晕 小签 发光",
                    lightTabGlowRow, "dotfold");
            // v911: 角标样式（数字 / 红点二选一）。
            addSearch("角标样式", "呼吸灯与面板 › 呼吸灯 › 角标样式",
                    "角标 样式 数字 红点 未读 计数 呼吸灯",
                    badgeStyleBox, "dotfold");
            // v873: 弹出通知跟随/位置两行（同卡）。
            addSearch("弹出通知跟随呼吸灯",
                    "呼吸灯与面板 › 气泡 › 弹出通知跟随呼吸灯",
                    "弹出通知 跟随 呼吸灯 药丸 同步 位置 摘要 歌词",
                    pillFollowRow, "pillfold");
            addSearch("弹出通知位置",
                    "呼吸灯与面板 › 气泡 › 弹出通知位置",
                    "弹出通知 位置 药丸 上下 滑杆 独立",
                    pillPosRow, "pillfold");
        }
        // v603: AI 助手独立成卡后的搜索条目。
        // v908: 卡头改名「Ai」、总开关改名「AI 总开关」、
        // 卡内分五组折叠——路径改记新卡名/新组名，展开
        // 键改记各组（总开关在卡内平铺、仍走 "ai"）。
        if (aiCardView != null) {
            // v1251: 「AI 总开关」落点同步改——本体已
            // 搬到管家类目页首，搜索落到开关行本体。
            addSearch("AI 总开关", "管家 › AI 总开关",
                    "ai 助手 总开关 智能 摘要 打标 deepseek key",
                    aiMasterSwitchRow, "ai");
            addSearch("AI 摘要", "Ai › AI 管家 › 摘要 › AI 摘要",
                    "ai 摘要 收纳摘要 总结 一句话 概括",
                    lightAiSubViews.get("aiSummary"),
                    "aisumfold");
            // v1251: 气泡显示挪到管家 › 摘要页，补搜
            // 索条目（键、三档、落盘、广播、置灰登记
            // 一字不动，只挪页内位置）。
            addSearch("气泡显示", "管家 › 摘要 › 气泡显示",
                    "气泡显示 ai 摘要 一直显示 闪几下 不显示",
                    aiSummaryShowBox, "aisumfold");
            // v1250: 收纳摘要 AI 开关随摘要独立成类
            // 落摘要页（原心语页一行）。
            addSearch("收纳摘要 AI 开关",
                    "Ai › AI 管家 › 摘要 › 收纳摘要",
                    "收纳摘要 ai 规则版 写还是规则版",
                    summaryAiClsRow, "aisumfold");
            // v1254: 「摘要发声」行（旧键 voiceCls_
            // summary 原值照搬进 voiceSummary，见
            // migrateVoiceSwitches1254；行本体只改
            // 标题/副文案，落点仍是声音 › 念什么 ›
            // 摘要，展开键不再是 aisumfold）。
            addSearch("摘要发声",
                    "声音 › 念什么 › 摘要",
                    "摘要 发声 出声 念不念 播报 收纳 锁屏 快速",
                    summaryVoiceClsRow, null);
            // v1254: 「心语发声」行（8 行合一行，旧
            // 8 键 AND 后落 voiceXinyu，见 migrate-
            // VoiceSwitches1254；关键词留各小类词，
            // 方便找组）。v1256: 整卡撤、落点改行。
            addSearch("心语发声",
                    "声音 › 念什么 › 心语",
                    "心语 发声 出声 念不念 播报 场景心语 今日闲话 到家问候 巡检 下班 恶劣天气 待办 主动提醒 新功能",
                    xinyuVoiceRow1256, null);
            // v1264: 「天气预报（本地）」行（念什么页
            // 心语组普版入口；落点为行本体）。
            addSearch("天气预报（本地）",
                    "声音 › 念什么 › 心语",
                    "天气预报 天气 报今天 报明天 预报 本地 规则版 自定义源 早上播报时间",
                    wxLocalRow1264, null);
            // v1257: 票务倒数播报行（到时提醒页新增行）；
            // 票务提醒旧行此前无搜索条目，一并补一条
            // （方案验法：搜「票务提醒」仍落同一页旧行）。
            addSearch("票务倒数播报",
                    "声音 › 到时提醒 › 票务倒数播报",
                    "票务 倒数 播报 还有多久 发车 起飞 倒计时 15分钟",
                    timedTicketCountdownRow1257, null);
            addSearch("票务提醒", "声音 › 到时提醒 › 票务提醒",
                    "票务 提醒 行程 发车 闹钟 通知",
                    timedTicketRow1257, null);
            addSearch("语义打标", "Ai › AI 管家 › 打标 › 语义打标",
                    "ai 打标 标签 诈骗 促销 重要",
                    lightAiSubViews.get("aiTags"),
                    "aitagfold");
            // v1034: 标签类型开关入口行（词表行下方，
            // 点开整页逐类拨开关）。
            addSearch("标签类型开关",
                    "Ai › AI 管家 › 打标 › 标签类型开关",
                    "标签 类型 开关 打标 关闭 停用 分类 普通",
                    tagSwitchRow, "aitagfold");
            // 标签位置分段（应用名后 / 底部一排可
            // 换，默认应用名后）。
            addSearch("标签位置",
                    "Ai › AI 管家 › 摘要与打标 › 标签位置",
                    "标签 位置 布局 应用名后 底部一排 chip 摆放",
                    tagPosModeBox, "aisumfold");
            addSearch("重要度小标",
                    "Ai › AI 管家 › 摘要与打标 › 重要度小标",
                    "重要度 小标 钉住 突破名单 连发 关系 关键词 升权 降权",
                    tagPosBox, "aisumfold");
            // v1039: 标签样式分段（标签位置行下方，
            // 浅底/饱和/描边三档可换，默认饱和）。
            addSearch("标签样式",
                    "Ai › AI 管家 › 摘要与打标 › 标签样式",
                    "标签 样式 饱和 描边 浅底 简洁版 一字 chip 颜色",
                    tagStyleBox, "aisumfold");
            // v839: 今日心语 / 跟随场景模式迁回本卡。
            // v908: 随改版入「摘要与打标」组，路径/展开
            // 键改记本组。
            addSearch("心语", "Ai › AI 管家 › 心语",
                    "心语 今日心语 主动提醒 生活管家 叮咛 新鲜事 边缘闪 场景提醒",
                    lightAiSubViews.get("aiTodayLine"),
                    "aibutlerfold");
            // v1202: 心语增强四块（记忆与提示词 › 记忆）。
            addSearch("记忆本",
                    "Ai › AI 管家 › 心语 › 记忆本",
                    "记忆本 按人记事 全部条目 待办 来源 转正 暂定 矫正 教它一条",
                    lightAiSubViews.get("xinyuEnhMemory"),
                    "aibutlerfold");
            addSearch("待办跟进",
                    "Ai › AI 管家 › 心语 › 记忆本 › 待办",
                    "待办 跟进 提醒 改期 销账 不是待办 取件 开会 回电",
                    lightAiSubViews.get("xinyuEnhMemory"),
                    "aibutlerfold");
            // v1257: 充电提醒独立成组（语音小类之后、
            // 开口时机之前）——搜索路径与落点同步改
            // 记新组，不再落开口时机。
            addSearch("充电提醒",
                    "Ai › AI 管家 › 心语 › 充电提醒",
                    "充电 低电量 充满 拔掉 电量 阈值",
                    lightAiSubViews.get("xinyuCharge1257"),
                    "aibutlerfold");
            addSearch("开口时机",
                    "Ai › AI 管家 › 心语 › 开口时机",
                    "心语 开口 安静时段 充电提醒 免打扰 场景",
                    lightAiSubViews.get("xinyuEnhTiming"),
                    "aibutlerfold");
            // v1261: 休息日（自主选择，通勤按表走）。
            addSearch("休息日",
                    "Ai › AI 管家 › 心语 › 休息日",
                    "休息日 调休 节假日 通勤 放假 上班 不上班",
                    lightAiSubViews.get("xinyuRestDay1261"),
                    "aibutlerfold");
            // v1262: 睡点/自动学习/天气预报 AI 推荐。
            addSearch("睡点",
                    "Ai › AI 管家 › 心语 › 睡点",
                    "睡点 睡眠 提醒 熬夜 睡前",
                    lightAiSubViews.get("xinyuBedtime1262"),
                    "aibutlerfold");
            addSearch("自动学习",
                    "Ai › AI 管家 › 心语 › 自动学习",
                    "自动学习 睡点 起床 学习",
                    lightAiSubViews.get("xinyuAutoLearn1262"),
                    "aibutlerfold");
            addSearch("天气预报 AI 推荐",
                    "Ai › AI 管家 › 心语 › 天气预报 AI 推荐",
                    "天气预报 天气 推荐 带伞 加衣 防晒",
                    lightAiSubViews.get("xinyuWxAdvice1262"),
                    "aibutlerfold");
            addSearch("素材与联网",
                    "Ai › AI 管家 › 心语 › 素材与联网",
                    "心语 素材 联网 新鲜事 面板问答卡 新闻类型",
                    lightAiSubViews.get(
                            "xinyuEnhMaterial"),
                    "aibutlerfold");
            addSearch("反馈与静默题材",
                    "Ai › AI 管家 › 心语 › 反馈与静默题材",
                    "心语 有用 没用 别再提 静默 题材 恢复",
                    lightAiSubViews.get(
                            "xinyuEnhFeedback"),
                    "aibutlerfold");
            // v1251: 文案改「场景中心语不闪」，搜索
            // 关键词去掉「摘要」；行为不动，仍同管
            // 摘要闪与心语闪。
            // v1252: 整行搬去通知 › 场景与免打扰，搜
            // 索路径同步改记新页（目标行本体不动，
            // 跳转按父页 tag 落场景页）。
            addSearch("场景中心语不闪",
                    "通知 › 场景与免打扰",
                    "跟随 场景 场景模式 心语 不闪",
                    lightAiSubViews.get("aiFlashSceneFollow"),
                    null);
            // v1010: 锁屏摘要随组登记搜索。
            addSearch("锁屏摘要",
                    "Ai › AI 管家 › 摘要 › 锁屏摘要",
                    "锁屏 摘要 息屏 生成 面板",
                    lightAiSubViews.get("lockSummary"),
                    "aisumfold");
            // v1151: 「AI 形象」组（原摘要形象整段迁
            // 出独立成组）——新名登记、「摘要形象」
            // 留作同义词照样搜到新块；称呼与音色各
            // 自登记（音色保留原关键词、落点改新组）。
            // v1252: AI 形象独立成管家 › AI 形象类，
            // 路径同步改记新页；音色/语速/音调本来
            // 就在声音页，路径改记声音 › 音色与语速。
            addSearch("AI 形象",
                    "管家 › AI 形象",
                    "ai 形象 头像 名字 摘要形象 称呼 音色 她",
                    lightAiSubViews.get("personaRow"),
                    "aipersonafold");
            addSearch("摘要形象",
                    "管家 › AI 形象",
                    "摘要形象 形象 头像 名字 ai形象",
                    lightAiSubViews.get("personaRow"),
                    "aipersonafold");
            addSearch("她对你的称呼",
                    "管家 › AI 形象 › 她对你的称呼",
                    "称呼 摘要称谓 昵称 叫我 名字 摘要里对我的称呼",
                    lightAiSubViews.get("personaCallRow"),
                    "aipersonafold");
            addSearch("音色",
                    "声音 › 音色与语速 › 音色",
                    "音色 播报音色 声音 嗓音 speaker 微微 试听",
                    searchTargets.get("remindVoiceSpeaker"),
                    "voicepage");
            // v1153: 语速/音调随行搬入本组后新登记
            // （关键词保留原行语义、落点改新组）。
            addSearch("语速",
                    "声音 › 音色与语速 › 语速",
                    "语速 快慢 播报速度 rate 说话快慢",
                    searchTargets.get("remindVoiceRate"),
                    "voicepage");
            addSearch("音调",
                    "声音 › 音色与语速 › 音调",
                    "音调 高低 播报音调 pitch 声音高低",
                    searchTargets.get("remindVoicePitch"),
                    "voicepage");
            // v805: 手动识别搬进 AI 卡并拆文字/图片
            // 两入口 + 各自快速思考——四行都登记，
            // 搜「手动识别」也能命中。
            // v908: 随改版入「手动识别」组，路径/展开
            // 键改记本组。
            addSearch("文字识别", "Ai › 手动识别 › 文字识别",
                    "文字识别 手动识别 识屏 选字 分享 识别 入口",
                    manualTextRow, "aimanualfold");
            addSearch("文字识别快速思考",
                    "Ai › 手动识别 › 文字识别快速思考",
                    "快速 思考 快速思考 关思考 文字识别 手动识别",
                    manualTextFastRow, "aimanualfold");
            addSearch("图片识别", "Ai › 手动识别 › 图片识别",
                    "图片识别 识图 圈选 截图 识屏 手动识别 入口",
                    manualImageRow, "aimanualfold");
            addSearch("图片识别快速思考",
                    "Ai › 手动识别 › 图片识别快速思考",
                    "快速 思考 快速思考 关思考 图片识别 识图 手动识别",
                    manualImageFastRow, "aimanualfold");
            // v914: 来源标签（AI 通道组内）。
            addSearch("来源标签",
                    "Ai › 通道组 › 来源标签",
                    "来源 标签 免费 付费 共享 通道 摘要 心语 识别 标明",
                    aiSrcTagRow, "aichannelfold");
            // v1023: 借道体检（AI 通道组内详情块）。
            addSearch("借道体检",
                    "Ai › 通道组 › 借道体检",
                    "体检 借道 状态 证 余量 唤醒 通道状态 连接 绿灯 健康 biztoken",
                    healthBlockView, "aichannelfold");
            addSearch("通道状态",
                    "Ai › 通道组 › 借道体检",
                    "通道 状态 体检 借道 连接 证 供血 key",
                    healthBlockView, "aichannelfold");
            // v1234: 无借道优先开关，语音免费/付费在
            // 通道组语音行选卡；搜索落通道组。
            addSearch("语音选免费还是付费",
                    "Ai › 通道组 › 功能 › 语音",
                    "借道 语音 免费 付费 播报 音色 系统语音 voiceBorrow",
                    healthBlockView, "aichannelfold");
            // v928: Agent 供血（AI 通道组内小节）。
            addSearch("超级Aicy供血",
                    "Ai › 通道组 › 超级Aicy供血",
                    "agent 供血 aicy 换供血 超级Aicy换供血 免费 自带key 对话 agentSwap",
                    agentSwapRow, "aisuperfold");
            addSearch("供血选免费还是付费",
                    "Ai › 通道组 › 功能 › 超级 Aicy",
                    "供血 模式 免费 自带key 通道 agentSwapMode",
                    healthBlockView, "aichannelfold");
            // v955: Aicy 任务机器人（AI 通道组内，
            // Agent 供血小节）。
            addSearch("Aicy 任务机器人",
                    "Ai › 通道组 › 超级Aicy供血 › Aicy 任务机器人",
                    "任务机器人 机器人 派活 aicy dispatch aicyRobotTool",
                    aicyRobotToolRow, "aisuperfold");
            // v956: 任务机器人换供血（AI 通道组内，
            // Agent 供血小节）。
            addSearch("任务机器人换供血",
                    "Ai › 通道组 › 超级Aicy供血 › 任务机器人换供血",
                    "任务机器人 换供血 换脑 大脑 决策 predict robotBrainSwap",
                    robotBrainSwapRow, "aisuperfold");
            addSearch("换供血选免费还是付费",
                    "Ai › 通道组 › 功能 › 任务机器人",
                    "换供血 模式 免费 自带 Key 视觉 决策 robotBrainMode",
                    healthBlockView, "aichannelfold");
        }
        // v832: 总开关已升「常用」板块平铺行（行名「轻气泡」）。
        addSearch("轻气泡总开关", "常用",
                "通知 气泡 收纳 贴边 总开关 轻气泡",
                notifRowView, null);
        // v543: 时光机保留时长是值行；v843 起迁入
        // 「面板卡片」卡末尾（折叠卡内，跳转先展开）。
        // v907: 时光机保留时长随改版入「其他」组，路
        // 径/展开键改记其他组。
        addSearch("时光机保留时长", "面板卡片 › 其他 › 时光机保留时长",
                "时长 时间 保留 几分钟 时光机 回看",
                recallTtlRow, "otherfold");
        // v839: 长按菜单已迁入「面板卡片」卡，路径/
        // 展开键随之改记面板卡片。
        // v907: 长按菜单随改版入「其他」组，路径/展开
        // 键改记其他组。
        addSearch("长按菜单", "面板卡片 › 其他 › 长按菜单",
                "长按 快捷回复 回复 菜单",
                subRowViews.get("longPressMenu"), "otherfold");
        // v878: 到达药丸「气泡显示」三档已迁入
        // 「呼吸灯与面板」卡首位，路径/展开键随改。
        // v907: 气泡显示随改版收进「气泡」组，路径/
        // 展开键改记气泡组。
        addSearch("气泡显示", "呼吸灯与面板 › 气泡 › 气泡显示",
                "气泡 显示 药丸 到达 一直显示 闪几下 不显示 强提醒 提醒",
                pillShowBox, "pillfold");
        // v896: 卡片透明度调整四滑杆——在外观组内折
        // 叠区里，展开键 "cardalpha"（先展开父卡再展
        // 开折叠区，落点展开着陆）。
        // v907: 子组随改版套进「面板」组，路径加记
        // 面板组（展开键 "cardalpha" 连带展开面板组）。
        addSearch("信息卡透明度",
                "呼吸灯与面板 › 面板 › 卡片透明度调整 › 信息卡透明度",
                "信息卡 透明度 不透明 今日卡 头卡 行程 透明",
                infoAlphaRow, "cardalpha");
        addSearch("音乐卡透明度",
                "呼吸灯与面板 › 面板 › 卡片透明度调整 › 音乐卡透明度",
                "音乐卡 透明度 不透明 光幕 透明",
                musicAlphaRow, "cardalpha");
        addSearch("便签透明度",
                "呼吸灯与面板 › 面板 › 卡片透明度调整 › 便签透明度",
                "便签 透明度 不透明 纸面 透明",
                noteAlphaRow, "cardalpha");
        addSearch("通知卡透明度",
                "呼吸灯与面板 › 面板 › 卡片透明度调整 › 通知卡透明度",
                "通知卡 透明度 不透明 普通通知 透明",
                notifAlphaRow, "cardalpha");
        // v877: 通知叠加（平铺行，无折叠键）；v895
        // 随行迁「常用」卡，路径同步改记。
        addSearch("通知叠加", "常用 › 通知叠加",
                "通知 叠加 药丸 同时 多条 边缘",
                pillStackRow, null);
        // v983: 锁屏显示通知（「常用」卡平铺行，
        // 无折叠键）。
        addSearch("锁屏显示通知", "常用 › 锁屏显示通知",
                "锁屏 显示 通知 原通知 留在锁屏 锁屏上",
                lockShowNotifRow, null);
        // v1026: 连发合并（「常用」卡平铺行，无折
        // 叠键）。v1037: 随开关改名「同应用折叠」，
        // 旧名留作同义词、搜「连发合并」照样命中。
        addSearch("同应用折叠", "常用 › 同应用折叠",
                "同应用 折叠 连发 合并 爆发 刷屏 多条 同一应用 汇总",
                burstMergeRow, null);
        // v907: 提醒卡整卡改折叠卡后补齐整卡索引（此
        // 前整卡缺失）——路径用卡头名「早报与消息提
        // 醒」，展开键 "remind"（跳转自动展开整卡）。
        addSearch("昨日回顾", "早报与消息提醒 › 昨日回顾",
                "昨日 回顾 昨天 统计 通知回顾",
                "remindDigest", "remind");
        addSearch("消息提醒", "早报与消息提醒 › 消息提醒",
                "消息 提醒 谁给你发消息了 药丸 报一句",
                "remindMsg", "remind");
        addSearch("提醒带上内容",
                "早报与消息提醒 › 提醒带上内容",
                "消息 提醒 内容 带上 打码 一起报",
                "remindMsgContent", "remind");
        // v1062: 信息卡自动入日历（提醒卡尾行）。
        addSearch("信息卡自动入日历",
                "早报与消息提醒 › 信息卡自动入日历",
                "日历 信息卡 火车票 机票 自动 写入 事件 提醒 退票",
                "remindInfoCal", "remind");
        // v1029: 耳机门两行（语音播报折叠组内，展开
        // 键 voicefold——跳转先展开提醒卡再展开本组）。
        addSearch("仅耳机播报",
                "早报与消息提醒 › 语音播报 › 仅耳机播报",
                "耳机 戴耳机 播报 只在耳机 蓝牙耳机 出声 只在戴耳机时播报 耳机模式",
                "remindVoiceHeadphone", "voicefold");
        addSearch("指定耳机",
                "早报与消息提醒 › 语音播报 › 指定耳机",
                "耳机 指定耳机 蓝牙 配对 选耳机",
                "remindVoiceHeadphoneDevice", "voicefold");
        // v1143: 家附近扬声器行（解绑独立后的新名；
        // 旧名同义词保留可达）。
        addSearch("我不要社死",
                "早报与消息提醒 › 语音播报 › 我不要社死",
                "扬声器 到家 出口 社死 不要社死 外放 家附近 自动开启 播报 到家时走扬声器播报 家附近自动开启扬声器播报",
                "remindVoiceHomeBypass", "voicefold");
        // v1181: 面板手动开关常驻（语音播报折叠组
        // 内、我不要社死行下方）。
        addSearch("面板手动开关常驻",
                "早报与消息提醒 › 语音播报 › 面板手动开关常驻",
                "面板 手动开关 常驻 出口片 出口 手动 扬声器 耳机 切换 底条",
                "remindVoiceChipAlways", "voicefold");
        // v838: 音乐卡片整区已搬入「面板卡片」卡——
        // 路径/跳转目标/展开键随之改记面板卡片。
        // v907: 音乐节随改版成「音乐卡」折叠组，路径
        // 改记音乐卡组（展开键 "music" 不变）。
        addSearch("音乐卡片", "面板卡片 › 音乐卡",
                "音乐 播放器 歌词 歌手 专辑 面板",
                panelCardView, "panel");
        // v882: 音乐子行已套进音乐卡片折叠区，展开键
        // 改记 "music"（跳转时父卡 + 音乐区两层都展开）。
        addSearch("音乐卡光幕", "面板卡片 › 音乐卡 › 音乐卡光幕",
                "光幕 全息 投影 悬浮 音乐卡 样子",
                lightMusicSubViews.get("lightMusicScreen"), "music");
        // v886: 「音乐卡片」主行已无开关——搜索落点改
        // 展开区第一行的总开关，两层展开键 "music"。
        addSearch("音乐总开关", "面板卡片 › 音乐卡 › 音乐总开关",
                "音乐 总开关 卡片 显示 收纳 面板",
                musicMasterSwitchView, "music");
        // v900: 通知卡大卡模式（面板卡片 › 通知卡片节）。
        // v907: 随改版入「通知卡」组，路径/展开键改记
        // 通知卡组。
        addSearch("通知卡大卡模式",
                "面板卡片 › 通知卡 › 通知卡大卡模式",
                "通知卡 大卡 大字 滚动 一条一张卡 普通通知 放大",
                notifBigCardRow, "notiffold");
        // v980: 实时天气背景（面板卡片 › 信息卡组内，
        // 展开键 "infofold"）。
        addSearch("实时天气背景",
                "面板卡片 › 信息卡 › 实时天气背景",
                "实时 天气 背景 信息卡 天空 晴 雨 雪 夜晚 动画 云",
                infoWxBgRow, "infofold");
        // v879: 飘音符两开关（音乐卡片一节；v891 飘
        // 歌词已删）。
        addSearch("飘音符 · 音乐卡", "面板卡片 › 音乐卡 › 飘音符 · 音乐卡",
                "飘 音符 音乐卡 周围 飘字 面板",
                lightMusicSubViews.get("musicFloatCard"), "music");
        addSearch("飘音符 · 全卡", "面板卡片 › 音乐卡 › 飘音符 · 全卡",
                "飘 音符 全卡 整个面板 飘字",
                lightMusicSubViews.get("musicFloatAll"), "music");
        // v886: 飘音符 · 歌词（歌词邻座，同音乐区；
        // v891 按 wei 令改名，文案不写「药丸」）。
        addSearch("飘音符 · 歌词", "面板卡片 › 音乐卡 › 飘音符 · 歌词",
                "飘 音符 歌词 边缘 跟随 词",
                lightMusicSubViews.get("lyricPillFloat"), "music");
        // v969: 歌词渐变流转（歌词邻座，同音乐区）。
        addSearch("歌词渐变流转", "面板卡片 › 音乐卡 › 歌词渐变流转",
                "歌词 渐变 流转 彩色 呼吸 边缘 跟随 词",
                lightMusicSubViews.get("lyricFlow"), "music");
        // v970: 歌词胶囊流光边框（歌词渐变流转邻座，
        // 同音乐区）。
        addSearch("歌词胶囊流光边框", "面板卡片 › 音乐卡 › 歌词胶囊流光边框",
                "歌词 胶囊 边框 流光 渐变 彩色 呼吸 边缘 跟随 词",
                lightMusicSubViews.get("lyricBorderFlow"), "music");
        addSearch("视频App", "面板卡片 › 音乐卡 › 视频App",
                "视频 B站 哔哩哔哩 播放",
                lightMusicSubViews.get("musicVideo"), "music");
        addSearch("反方向的钟", "面板卡片 › 音乐卡 › 反方向的钟",
                "彩蛋 钟 跑马灯",
                lightMusicSubViews.get("musicLed"), "music");
        // v838: 打开方式亦随迁入「面板卡片」卡（区内
        // 排在音乐卡片之后），登记次序/路径随之。
        // v907: 打开方式随改版入「通知卡」组，路径/
        // 展开键改记通知卡组。
        addSearch("点卡片打开 App", "面板卡片 › 通知卡 › 打开方式",
                "小窗 全屏 打开 应用 app 点卡片",
                panelCardView, "notiffold");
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
        // v1027: 合并页落地——六条改指 QuietRulesActivity
        // 合并页锚点（highlight 参数，页面自理定位：临时
        // 静默自动展开、其余滚到锚点行闪一下）。路径文案
        // 不变，关键词覆盖一字不丢。
        // v1059: 临时静默改名「免打扰模式」并搬进场景主
        // 卡作子卡——条目随之改名改路径；旧名「临时静默」
        // 整词留在关键词里作同义词，搜旧名仍命中（与历次
        // 改名同口径）。
        addSearch("免打扰模式", "静默规则 › 场景 › 免打扰模式",
                "免打扰 静默 勿扰 临时静默 开会 午睡 午休 一段时间",
                QuietRulesActivity.class, "silence");
        addSearch("应用规则", "静默规则 › 应用名单",
                "应用 规则 不弹 收纳 贴边 单个 每个应用 名单",
                QuietRulesActivity.class, "apps");
        // v558: 「全部应用」全局默认行（贴边是老叫法，
        // 留作同义词还能搜到）。
        addSearch("全部应用", "静默规则 › 应用名单",
                "全部 所有 应用 默认 全局 一键 弹出 收纳 贴边 永不弹",
                QuietRulesActivity.class, "apps");
        // v835 定稿：「场景模式」就是这颗开关行（原
        // 「场景例外」导航行已撤销）；原名以整词留在关
        // 键词里作隐藏同义词，搜旧名仍落到这一行（hay
        // 是整串包含匹配，须整词在列）。原场景例外条
        // 目的场景类关键词一并并入，不丢搜索覆盖。
        // v1252: 落点改记六类场景页本体（通知 › 场景
        // 与免打扰），不再跳 QuietRulesActivity。
        addSearch("场景模式", "通知 › 场景与免打扰",
                "游戏 视频 全屏 场景 模式 排队 总开关 突破 横屏 场景例外 例外",
                sixSceneRows.get("sceneMode"), null);
        // v1257: 信息核对归通知（wei 2026-12-15 定）——
        // 入口落通知类目（收纳规则后），落点是信息核
        // 对页里的票类自动提醒行。
        addSearch("信息核对", "通知 › 信息核对",
                "信息 核对 票 日程 自动 安排 时间 地点 提醒",
                lightInfoSubViews.get("infoRemind"), null);
        // v555: 安静规则两件套（应用名单下方的突破区）。
        addSearch("连发突破", "静默规则 › 连发突破",
                "连发 突破 急事 连发三条 刷屏 排队",
                QuietRulesActivity.class, "burst");
        addSearch("@我突破", "静默规则 › @我突破",
                "@ 艾特 被@ 群聊 突破 提醒 排队",
                QuietRulesActivity.class, "mention");
        // 页脚 / 标题行
        // v916: 重启丸已随顶部状态行删除搬进标题行。
        addSearch("重启系统界面", "总览右上角",
                "重启 系统界面 systemui 卡死", "restart", null);
        addSearch("检查更新", "数据与关于", "更新 版本 新版", "update", null);
        // v1019: 功耗统计（数据与关于）。
        addSearch("功耗统计", "数据与关于 › 功耗统计",
                "功耗 电量 耗电 电池 活动量 估算", "powerstats", null);
        // v843: 配置导入导出（数据与关于）。
        addSearch("导出配置", "数据与关于 › 导出配置",
                "导出 备份 配置 文件 保存 迁移", "exportcfg", null);
        addSearch("导入配置", "数据与关于 › 导入配置",
                "导入 恢复 配置 文件 还原 迁移", "importcfg", null);
        // v1318: 关于记忆本 / 清空记忆本（数据与关于）。
        addSearch("关于记忆本", "数据与关于",
                "记忆本 口径 条目 过期 淘汰", "aboutmemory", null);
        addSearch("清空记忆本", "数据与关于",
                "记忆本 清空 删除 全部删掉", "clearmemory", null);
        // v1163: 面板同步的方向限定（子页面行，
        // LanSyncActivity 总开关同卡）。
        addSearch("同步方向", "数据与关于 › 面板同步 › 同步方向",
                "同步 方向 单向 双向 只发送 只接收 局域网 面板同步",
                LanSyncActivity.class, "syncdir");
        // v1167: 到家判定测试开关组（数据与关于
        // 卡末尾的独立区块）。
        // v1172: 功能正名为「到家提醒」，「到家播
        // 报」留作旧名同义词（关键词里保留可搜到）。
        addSearch("到家提醒冷却",
                "数据与关于 › 到家判定测试 › 到家提醒冷却",
                "到家 提醒 播报 冷却 欢迎回家 两小时 间隔 每次都报 测试 到家播报",
                "testhomecool", "testfold");
        addSearch("判定总开关",
                "数据与关于 › 到家判定测试 › 判定总开关",
                "判定 总开关 在家判定 不确定 测试 verdict",
                "testverdict", "testfold");
        addSearch("判定证据 · 坐标",
                "数据与关于 › 到家判定测试 › 判定证据 · 坐标",
                "判定 证据 坐标 定位 GPS 测试",
                "testevgps", "testfold");
        addSearch("判定证据 · WiFi",
                "数据与关于 › 到家判定测试 › 判定证据 · WiFi",
                "判定 证据 WiFi 无线 铁证 测试",
                "testevwifi", "testfold");
        addSearch("判定证据 · 基站",
                "数据与关于 › 到家判定测试 › 判定证据 · 基站",
                "判定 证据 基站 蜂窝 测试",
                "testevcell", "testfold");
        addSearch("判定证据 · 蓝牙",
                "数据与关于 › 到家判定测试 › 判定证据 · 蓝牙",
                "判定 证据 蓝牙 测试",
                "testevbt", "testfold");
        addSearch("4 取 2 判定",
                "数据与关于 › 到家判定测试 › 4 取 2 判定",
                "4取2 仲裁 两组同向 1取1 一取一 测试 quorum",
                "testquorum", "testfold");
        // v1260: 「触发检测」搜索落点——我的 › 诊断
        // （触发检测（测试）组）。
        addSearch("触发检测",
                "我的 › 诊断 › 触发检测（测试）",
                "触发检测 测试 触发 新功能 心语 立即检测",
                "trigtest", "trigtest");
        // v1262: 「天气预报（测试）」搜索落点——我的
        // › 诊断（触发检测（测试）组里的天气预报行）。
        addSearch("天气预报",
                "我的 › 诊断 › 天气预报（测试）",
                "天气预报 天气 报今天 报明天 预报",
                "wxtest", "trigtest");
        // v1271: 「问答卡打开 App（测试）」搜索落
        // 点——我的 › 诊断（问答卡打开 App（测试）
        // 组）。v1267 教训：测试组搜索注册须进
        // RELEASE_FLAVOR 守卫，正式版不注册、不留
        // 指到不存在的组的串。
        if (!FeatureFlags.RELEASE_FLAVOR) {
            addSearch("问答卡打开",
                    "我的 › 诊断 › 问答卡打开 App（测试）",
                    "问答卡 打开 App 测试 推荐歌 放 美团 淘宝 直达 链接",
                    "recotest", "recotest");
        }
        // v1252: 总览搜索常用补齐——「只念重要的」与
        // 「验证码播报」原在 buildReadChoicePage 登记，
        // 但 assemble 之后 buildSearchIndex 会清索引，
        // v1251 起这两条实际搜不到（latent）；「皮肤」
        // 与「到家问候」此前全无条目。四条一并改在此
        // 登记，目标为组装后的真实视图。
        if (readMasterRow1252 != null) {
            addSearch("只念重要的", "声音 › 念什么",
                    "播报 只念重要的 念 重要 普通 突破名单 家人 提及 打标重要",
                    readMasterRow1252, null);
        }
        if (readVcodeRow1252 != null) {
            addSearch("验证码播报", "声音 › 念什么",
                    "验证码 播报 念码 安全",
                    readVcodeRow1252, null);
        }
        // v1256: 「详细程度」组改名「普通通知」（整页
        // 一张卡、五组之首）——v1255 本无此组条目，
        // 改名即补一条，落点为组内「播报普通通知」行。
        if (voiceArrivalRow1256 != null) {
            addSearch("普通通知", "声音 › 念什么 › 普通通知",
                    "普通通知 播报 念多细 只报来源 应用名 标题 内容",
                    voiceArrivalRow1256, null);
        }
        if (skinRow1252 != null) {
            addSearch("皮肤", "外观 › 皮肤",
                    "皮肤 通用 节日 节气",
                    skinRow1252, null);
        }
        View homeHelloBody1252 =
                sixItemBodies.get("homehello");
        if (homeHelloBody1252 != null) {
            addSearch("到家问候", "声音 › 到家问候",
                    "到家 问候 欢迎回家 现编",
                    homeHelloBody1252, null);
        }
        // v908: 页脚「功能引导」链接已删（wei 定），其搜
        // 索条目随之摘除。v924: showGuide 本体与首启自动
        // 引导整套摘除。
    }

    // v1252: 总览搜索常用六项（展开未输字时先展示）。
    private static final String[] HOME_COMMON_1252 = {
            "场景模式", "只念重要的", "AI 总开关",
            "皮肤", "验证码播报", "到家问候"};

    /** v1252: 总览搜索折叠盒开关——点放大镜展开（再
     * 点收起）；展开时聚焦输入框、空字即展示常用；
     * 收起时藏键盘。 */
    private void setHomeSearchOpen1252(boolean open) {
        homeSearchOpen1252 = open;
        if (homeSearchWrap1252 != null) {
            homeSearchWrap1252.setVisibility(
                    open ? View.VISIBLE : View.GONE);
        }
        if (homeSearchIcon1252 != null) {
            homeSearchIcon1252.setBackground(open
                    ? rounded(Color.rgb(227, 242, 239),
                            dp(999))
                    : null);
        }
        try {
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager)
                            getSystemService(
                                    Context.INPUT_METHOD_SERVICE);
            if (open) {
                if (searchBox != null) {
                    searchBox.requestFocus();
                    runSearch(searchBox.getText() == null
                            ? "" : searchBox.getText()
                                    .toString());
                    if (imm != null) {
                        imm.showSoftInput(searchBox,
                                android.view.inputmethod
                                        .InputMethodManager
                                        .SHOW_IMPLICIT);
                    }
                }
            } else if (imm != null && searchBox != null) {
                imm.hideSoftInputFromWindow(
                        searchBox.getWindowToken(), 0);
            }
        } catch (Throwable ignored) {
        }
    }

    private void runSearch(String q) {
        if (searchResults == null) {
            return;
        }
        searchResults.removeAllViews();
        String needle = q == null ? "" : q.trim()
                .toLowerCase(java.util.Locale.ROOT);
        if (needle.isEmpty()) {
            // v1252: 总览搜索展开未输字时先展示常用（不
            // 用输字就能点）；输字后常用收起、改搜全
            // 部设置项。常用六项须在 buildSearchIndex
            // 里有条目（搜不到的不显示、不报错）。
            TextView commonLabel = new TextView(this);
            commonLabel.setText("常用 · 不用输字就能点");
            commonLabel.setTextSize(12.5f);
            commonLabel.setTextColor(
                    Color.rgb(122, 134, 153));
            commonLabel.setPadding(dp(14), dp(10), dp(14),
                    dp(2));
            searchResults.addView(commonLabel);
            for (String t : HOME_COMMON_1252) {
                SearchEntry found = null;
                for (SearchEntry e : searchIndex) {
                    if (t.equals(e.title)) {
                        found = e;
                        break;
                    }
                }
                if (found != null) {
                    searchResults.addView(
                            buildSearchResultRow(found));
                }
            }
            searchResults.setVisibility(View.VISIBLE);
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
        // v1252: 点结果跳对应页后，总览搜索折叠盒一并
        // 收起（回总览时不再摊着旧结果）。
        setHomeSearchOpen1252(false);
        if (e.activity != null) {
            try {
                Intent i = new Intent(MainActivity.this, e.activity);
                if (e.highlight != null) {
                    i.putExtra("highlight", e.highlight);
                    if (e.activity
                            == QuietRulesActivity.class) {
                        i.putExtra("section",
                                "apps".equals(e.highlight)
                                        ? "rules" : "scene");
                    }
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
        if (!openSixForTarget(target, e.expandKey)) {
            openSettingsGroupForTarget(target);
            expandCard(e.expandKey);
        }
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


    // ================= v1235 设置页六类整页重构 =================
    // wei 定（预览 she-zhi-ye-zhong-xin-she-ji-yu-lan，
    // 「完全一样才行哦」「确保分类规整」「先做出来
    // 吧」）：六类 总览/通知/外观/声音/管家/我的，底
    // 部导航切六类，首页只放数据面板，每项点进去单
    // 独一页，每项只归一类。施工口径：旧六组卡片照
    // 常构建（键/默认值/联动/落盘一条不动），构建完
    // 把真实行/块逐项搬进新六类子页，旧组题/卡头丢
    // 弃——搬家不重写，行为不回归。通道管理只在管
    // 家 › 通道组一处（v1234 口径不回退），总览只留
    // 通道组状态检测；重启只在总览右上角单个图标弹
    // 窗确认；数值项 v1236 恢复滑竿（见 sliderRow）。

    private LinearLayout sixShell;
    private LinearLayout sixTabBar;
    private String sixCurCat = "home";
    private String sixCurItem = null;
    // v1241 (wei 定：子页上下取消，统一左右）：
    // 设置页切换动画全部统一左右滑动 340ms——六类
    // 切换按顺序定向，子页进从右进、回向左滑走（与
    // 六类同速同向）。只管设置页六类/子页，别处页
    // 面/面板/药丸不动；动画进行中 sixAnimBusy 挡
    // 重复触发；系统减弱动画时直接切换，不卡死。
    private static final int SIX_ANIM_CAT_MS = 340;
    private boolean sixAnimBusy = false;
    private int sixTabIdx = 0;
    private final java.util.Map<String, LinearLayout>
            sixCatPages = new java.util.HashMap<>();
    private final java.util.Map<String, LinearLayout>
            sixItemPages = new java.util.HashMap<>();
    private final java.util.Map<String, LinearLayout>
            sixItemBodies = new java.util.HashMap<>();
    private final java.util.Map<String, String>
            sixItemCat = new java.util.HashMap<>();
    private final java.util.List<TextView> sixTabLabels =
            new java.util.ArrayList<>();
    private final java.util.List<SixIconView> sixTabIcons =
            new java.util.ArrayList<>();
    private final java.util.List<View> sixTabDots =
            new java.util.ArrayList<>();
    private final java.util.List<String> sixMissing =
            new java.util.ArrayList<>();
    private View sixOverviewCard;
    private View sixCommonCard;
    private View sixQuietCard;
    private View sixDataCard;
    private TextView overviewBroadcast;
    private TextView sixRunHint;
    private TextView sixRunXinyu;
    private TextView sixXinyuQuote;
    private TextView sixMemoryVal;
    private TextView sixAskVal;
    private TextView sixVerdictVal;
    private TextView sixOutletVal;
    private TextView sixSceneVal;
    private TextView sixPowerVal;
    private TextView sixSecVal;
    private TextView sixHomeVerdictVal;
    private SegControl sixRuleSeg;
    private final java.util.Map<String, View> sixSceneRows =
            new java.util.HashMap<>();

    private static final String[][] SIX_CATS = {
            {"home", "总览", ""},
            {"notif", "通知", ""},
            {"look", "外观", ""},
            {"voice", "声音", ""},
            {"ai", "管家", ""},
            {"me", "我的", ""},
    };
    private static final int[] SIX_CAT_COLORS = {
            Color.rgb(13, 159, 138), Color.rgb(59, 130, 246),
            Color.rgb(199, 116, 20), Color.rgb(192, 80, 110),
            Color.rgb(13, 159, 138), Color.rgb(104, 120, 138),
    };

    /** 底部导航/分类入口图标（预览同款线条图标，
     * 自绘不引资源）：0 总览四格 / 1 铃 / 2 眼 /
     * 3 喇叭 / 4 星芒 / 5 人。 */
    private final class SixIconView extends View {
        final int kind;
        int color;

        SixIconView(int kind, int color) {
            super(MainActivity.this);
            this.kind = kind;
            this.color = color;
        }

        @Override
        protected void onDraw(android.graphics.Canvas c) {
            super.onDraw(c);
            float w = getWidth(), h = getHeight();
            float u = Math.min(w, h) / 24f;
            android.graphics.Paint p =
                    new android.graphics.Paint(
                            android.graphics.Paint
                                    .ANTI_ALIAS_FLAG);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(2f * u);
            p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            p.setColor(color);
            android.graphics.RectF r;
            switch (kind) {
                case 0:
                    c.drawRoundRect(3 * u, 3 * u, 11 * u, 11 * u,
                            2 * u, 2 * u, p);
                    c.drawRoundRect(13 * u, 3 * u, 21 * u, 11 * u,
                            2 * u, 2 * u, p);
                    c.drawRoundRect(3 * u, 13 * u, 11 * u, 21 * u,
                            2 * u, 2 * u, p);
                    c.drawRoundRect(13 * u, 13 * u, 21 * u, 21 * u,
                            2 * u, 2 * u, p);
                    break;
                case 1: {
                    android.graphics.Path path =
                            new android.graphics.Path();
                    path.moveTo(18 * u, 8 * u);
                    path.arcTo(new android.graphics.RectF(
                            6 * u, 2 * u, 18 * u, 14 * u),
                            0, -180);
                    path.lineTo(6 * u, 13 * u);
                    path.cubicTo(6 * u, 17 * u, 4 * u, 18 * u,
                            3 * u, 19 * u);
                    path.lineTo(21 * u, 19 * u);
                    path.cubicTo(20 * u, 18 * u, 18 * u, 17 * u,
                            18 * u, 13 * u);
                    path.close();
                    c.drawPath(path, p);
                    r = new android.graphics.RectF(
                            9.5f * u, 18.5f * u, 14.5f * u,
                            23.5f * u);
                    c.drawArc(r, 20, 140, false, p);
                    break;
                }
                case 2: {
                    android.graphics.Path path =
                            new android.graphics.Path();
                    path.moveTo(2 * u, 12 * u);
                    path.cubicTo(5.5f * u, 5 * u, 18.5f * u,
                            5 * u, 22 * u, 12 * u);
                    path.cubicTo(18.5f * u, 19 * u, 5.5f * u,
                            19 * u, 2 * u, 12 * u);
                    path.close();
                    c.drawPath(path, p);
                    c.drawCircle(12 * u, 12 * u, 3 * u, p);
                    break;
                }
                case 3: {
                    android.graphics.Path path =
                            new android.graphics.Path();
                    path.moveTo(11 * u, 5 * u);
                    path.lineTo(6 * u, 9 * u);
                    path.lineTo(3 * u, 9 * u);
                    path.lineTo(3 * u, 15 * u);
                    path.lineTo(6 * u, 15 * u);
                    path.lineTo(11 * u, 19 * u);
                    path.close();
                    c.drawPath(path, p);
                    r = new android.graphics.RectF(
                            12 * u, 7 * u, 20 * u, 17 * u);
                    c.drawArc(r, -55, 110, false, p);
                    r = new android.graphics.RectF(
                            10 * u, 4 * u, 24 * u, 20 * u);
                    c.drawArc(r, -55, 110, false, p);
                    break;
                }
                case 4: {
                    android.graphics.Path path =
                            new android.graphics.Path();
                    path.moveTo(12 * u, 3 * u);
                    path.lineTo(13.9f * u, 8.6f * u);
                    path.lineTo(19.5f * u, 10 * u);
                    path.lineTo(13.9f * u, 11.9f * u);
                    path.lineTo(12 * u, 17.5f * u);
                    path.lineTo(10.1f * u, 11.9f * u);
                    path.lineTo(4.5f * u, 10 * u);
                    path.lineTo(10.1f * u, 8.6f * u);
                    path.close();
                    c.drawPath(path, p);
                    path = new android.graphics.Path();
                    path.moveTo(19 * u, 15 * u);
                    path.lineTo(19.8f * u, 17.2f * u);
                    path.lineTo(22 * u, 18 * u);
                    path.lineTo(19.8f * u, 18.8f * u);
                    path.lineTo(19 * u, 21 * u);
                    path.lineTo(18.2f * u, 18.8f * u);
                    path.lineTo(16 * u, 18 * u);
                    path.lineTo(18.2f * u, 17.2f * u);
                    path.close();
                    c.drawPath(path, p);
                    break;
                }
                default:
                    c.drawCircle(12 * u, 8 * u, 4 * u, p);
                    r = new android.graphics.RectF(
                            3.5f * u, 13 * u, 20.5f * u, 27 * u);
                    c.drawArc(r, 180, 180, false, p);
                    break;
            }
        }
    }

    private GradientDrawable sixCardBg() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setCornerRadius(dp(20));
        g.setStroke(Math.max(1, dp(1)), L_LINE);
        return g;
    }

    private LinearLayout sixCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(sixCardBg());
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView sixText(String s, float size, int color,
            boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) {
            t.setTypeface(t.getTypeface(),
                    android.graphics.Typeface.BOLD);
        }
        return t;
    }

    private LinearLayout sixPageHead(String title, String sub) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        TextView t = sixText(title, 21, L_INK, true);
        LinearLayout.LayoutParams tlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(8);
        tlp.leftMargin = dp(2);
        tlp.bottomMargin = dp(2);
        t.setLayoutParams(tlp);
        head.addView(t);
        // A-1321: 副标题已删的页不建副标题行。
        if (sub != null && !sub.isEmpty()) {
            TextView s = sixText(sub, 13, L_SUB, false);
            LinearLayout.LayoutParams slp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.leftMargin = dp(2);
            // v1236: 子页顶部收窄——副标题下边距 14→8。
            slp.bottomMargin = dp(8);
            s.setLayoutParams(slp);
            head.addView(s);
        }
        return head;
    }

    /** 面板头：标题 + 右侧「去处 ›」（预览 panel-head）。 */
    private LinearLayout sixPanelHead(String title,
            final String goText, final String cat,
            final String item) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = sixText(title, 15, L_INK, true);
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(t);
        if (goText != null) {
            TextView go = sixText(goText + " ›", 12.5f,
                    PILL_TEAL, false);
            head.addView(go);
            head.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            openSixItem(cat, item);
                        }
                    });
        }
        return head;
    }

    /** 面板 kv 行：左灰名右值，发丝线分隔（预览 kv）。 */
    private LinearLayout sixKv(String name, TextView valOut,
            boolean first) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));
        TextView n = sixText(name, 13.5f, L_SUB, false);
        n.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(n);
        valOut.setTextSize(13.5f);
        valOut.setTextColor(L_INK);
        valOut.setGravity(Gravity.RIGHT);
        row.addView(valOut);
        if (first) {
            return row;
        }
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(hairline());
        wrap.addView(row);
        return wrap;
    }

    private void sixDetach(View v) {
        if (v == null) {
            return;
        }
        Object p = v.getParent();
        if (p instanceof ViewGroup) {
            ((ViewGroup) p).removeView(v);
        }
    }

    /** 真实行搬进子页卡：只换父容器，控件/接线原样。 */
    private View sixAdd(String item, View v) {
        return sixAdd(item, v, false);
    }

    private View sixAdd(String item, View v,
            boolean forceVisible) {
        if (v == null) {
            sixMissing.add(item + ":null");
            return null;
        }
        LinearLayout body = sixItemBodies.get(item);
        if (body == null) {
            sixMissing.add(item + ":nobody");
            return null;
        }
        sixDetach(v);
        if (forceVisible) {
            v.setVisibility(View.VISIBLE);
        }
        if (body.getChildCount() > 0) {
            View last = body.getChildAt(
                    body.getChildCount() - 1);
            boolean lastIsLine = last.getClass() == View.class
                    && last.getLayoutParams() != null
                    && last.getLayoutParams().height == 1;
            if (!lastIsLine) {
                body.addView(hairline());
            }
        }
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        v.setLayoutParams(lp);
        body.addView(v);
        return v;
    }

    /** 整块搬家：容器内子行逐个搬（发丝线重插）。 */
    private void sixAddAll(String item, ViewGroup box) {
        if (box == null) {
            sixMissing.add(item + ":nullbox");
            return;
        }
        java.util.List<View> kids =
                new java.util.ArrayList<>();
        for (int i = 0; i < box.getChildCount(); i++) {
            kids.add(box.getChildAt(i));
        }
        for (View k : kids) {
            // 发丝线是无文字的 1px View，搬家时重插新的
            if (k.getClass() == View.class
                    && k.getLayoutParams() != null
                    && k.getLayoutParams().height == 1) {
                continue;
            }
            sixAdd(item, k);
        }
    }

    private boolean sixContainsTitle(View v, String title) {
        if (v instanceof TextView
                && title.equals(String.valueOf(
                        ((TextView) v).getText()))) {
            return true;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (sixContainsTitle(g.getChildAt(i), title)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 按行标题从旧容器里摘出那一行（直系子行）。 */
    private View sixExtract(ViewGroup box, String title) {
        if (box == null) {
            sixMissing.add("extract:" + title);
            return null;
        }
        for (int i = 0; i < box.getChildCount(); i++) {
            View k = box.getChildAt(i);
            if (sixContainsTitle(k, title)) {
                box.removeView(k);
                return k;
            }
        }
        sixMissing.add("extract:" + title);
        return null;
    }

    /** 深摘：找标题完全一致的 TextView 本体。 */
    private View sixFindExact(View v, String title) {
        if (v instanceof TextView
                && title.equals(String.valueOf(
                        ((TextView) v).getText()))) {
            return v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View f = sixFindExact(g.getChildAt(i),
                        title);
                if (f != null) {
                    return f;
                }
            }
        }
        return null;
    }

    private View sixAddByTitle(String item, ViewGroup box,
            String title) {
        View v = sixExtract(box, title);
        if (v != null) {
            return sixAdd(item, v);
        }
        return null;
    }

    /** 子页内跨类指路行（预览「去看看 ›」）：只导航，
     * 不在两处重复管理同一设置。 */
    private void sixAddGoRow(String item, String title,
            String sub, final String cat, final String target) {
        LinearLayout row = flatNavRow(title, sub);
        row.addView(flatChevron());
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSixItem(cat, target);
            }
        });
        sixAdd(item, row);
    }

    private View sixAddNoteRow(String item, String title,
            String sub) {
        return sixAdd(item, flatNavRow(title, sub));
    }

    private LinearLayout sixItemPage(final String cat,
            String item, String title, String sub) {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        TextView back = sixText("‹ " + sixCatName(cat), 15,
                PILL_TEAL, true);
        back.setPadding(dp(2), dp(4), dp(2), dp(4));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSixCat(cat);
            }
        });
        page.addView(back);
        page.addView(sixPageHead(title, sub));
        LinearLayout card = sixCard();
        // v1236: 子页顶部卡收窄——上下内边距 16→12，
        // 首行核心内容贴顶，不留大空白。
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        card.addView(body);
        page.addView(card);
        sixItemPages.put(item, page);
        sixItemBodies.put(item, body);
        sixItemCat.put(item, cat);
        page.setTag(item);
        return page;
    }

    private String sixCatName(String cat) {
        for (String[] c : SIX_CATS) {
            if (c[0].equals(cat)) {
                return c[1];
            }
        }
        return cat;
    }

    private int sixCatIndex(String cat) {
        for (int i = 0; i < SIX_CATS.length; i++) {
            if (SIX_CATS[i][0].equals(cat)) {
                return i;
            }
        }
        return 0;
    }

    /** 分类页一项入口行（预览 row：白卡圆角 16）。 */
    private View sixItemRow(final String cat,
            final String item, String title, String sub) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(16));
        bg.setStroke(Math.max(1, dp(1)), L_LINE);
        row.setBackground(bg);
        row.setPadding(dp(15), dp(13), dp(15), dp(13));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(9);
        row.setLayoutParams(lp);
        row.addView(flatTexts(title, sub));
        TextView chev = sixText("›", 18, L_SUB, false);
        row.addView(chev);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSixItem(cat, item);
            }
        });
        return row;
    }

    /** v1240: 底部导航指示刷新（颜色/粗细/指示点），
     * 新选中图标轻弹一下（340ms，与六类切换同速）。 */
    private void sixShowTabs() {
        int idx = sixCatIndex(sixCurCat);
        for (int i = 0; i < sixTabLabels.size(); i++) {
            boolean on = i == idx;
            sixTabLabels.get(i).setTextColor(
                    on ? PILL_TEAL : L_SUB);
            sixTabLabels.get(i).setTypeface(null, on
                    ? android.graphics.Typeface.BOLD
                    : android.graphics.Typeface.NORMAL);
            sixTabIcons.get(i).color = on ? PILL_TEAL : L_SUB;
            sixTabIcons.get(i).invalidate();
            sixTabDots.get(i).setBackground(rounded(
                    on ? PILL_TEAL : Color.TRANSPARENT,
                    dp(999)));
            if (on && idx != sixTabIdx
                    && sixAnimAllowed()) {
                SixIconView ic = sixTabIcons.get(i);
                ic.setScaleX(1.28f);
                ic.setScaleY(1.28f);
                ic.animate().scaleX(1f).scaleY(1f)
                        .setDuration(SIX_ANIM_CAT_MS)
                        .setInterpolator(
                                new OvershootInterpolator(
                                        2f))
                        .start();
            }
        }
        sixTabIdx = idx;
    }

    private void sixShow(View page) {
        if (settingsRoot == null || page == null) {
            return;
        }
        settingsRoot.removeAllViews();
        sixDetach(page);
        sixAnimReset(page);
        settingsRoot.addView(page);
        if (scrollView != null) {
            scrollView.scrollTo(0, 0);
        }
        sixShowTabs();
    }

    /** v1240: 动画是否允许——系统减弱动画（动画时长
     * 缩放关掉）时直接切换，不卡死。 */
    private boolean sixAnimAllowed() {
        try {
            if (!ValueAnimator.areAnimatorsEnabled()) {
                return false;
            }
            float s = Settings.Global.getFloat(
                    getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f);
            if (s == 0f) {
                return false;
            }
            float t = Settings.Global.getFloat(
                    getContentResolver(),
                    Settings.Global
                            .TRANSITION_ANIMATION_SCALE,
                    1f);
            return t != 0f;
        } catch (Throwable ignored) {
            return true;
        }
    }

    /** v1240: iOS 推入曲线（预览混搭同款）。 */
    private PathInterpolator sixAnimEase() {
        return new PathInterpolator(0.32f, 0.72f, 0f, 1f);
    }

    /** v1240: 清掉一页的动画残留位移/缩放/透明度。 */
    private void sixAnimReset(View v) {
        if (v == null) {
            return;
        }
        v.setTranslationX(0f);
        v.setTranslationY(0f);
        v.setScaleX(1f);
        v.setScaleY(1f);
        v.setAlpha(1f);
        v.setPivotX(0f);
        v.setPivotY(0f);
    }

    /** v1240: 六类切换——整页按顺序左右滑 340ms，
     * 新旧页同速同向（dir>0 往右切：新页从右进、旧页
     * 向左滑出；dir<0 反之）。settingsRoot 是竖向
     * LinearLayout，新页布局位置在旧页下方，故先给
     * 新页 translationY=-旧页高叠到旧页位置上。 */
    private void sixAnimCat(final View page, final int dir) {
        if (settingsRoot == null || page == null) {
            sixShow(page);
            return;
        }
        final View old = settingsRoot.getChildCount() > 0
                ? settingsRoot.getChildAt(0) : null;
        if (old == null || old == page) {
            sixShow(page);
            return;
        }
        int w = settingsRoot.getWidth();
        if (w <= 0) {
            sixShow(page);
            return;
        }
        if (scrollView != null) {
            scrollView.scrollTo(0, 0);
        }
        sixDetach(page);
        sixAnimReset(page);
        page.setTranslationY(-old.getHeight());
        page.setTranslationX(dir * w);
        settingsRoot.addView(page);
        sixAnimBusy = true;
        sixShowTabs();
        old.animate().translationX(-dir * w)
                .setDuration(SIX_ANIM_CAT_MS)
                .setInterpolator(sixAnimEase()).start();
        page.animate().translationX(0)
                .setDuration(SIX_ANIM_CAT_MS)
                .setInterpolator(sixAnimEase())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            settingsRoot.removeView(old);
                            sixAnimReset(old);
                            sixAnimReset(page);
                        } catch (Throwable ignored) {
                        }
                        sixAnimBusy = false;
                    }
                }).start();
    }

    /** v1241: 子页进入——统一左右：新页从右进、
     * 旧页向左滑出，340ms，与六类切换同速同向。 */
    private void sixAnimItemIn(final View page) {
        sixAnimCat(page, 1);
    }

    /** v1241: 子页返回——统一左右：分类页从左进、
     * 子页向右滑出，340ms，与六类切换同速同向。 */
    private void sixAnimItemBack(final View page) {
        sixAnimCat(page, -1);
    }

    private void openSixCat(String cat) {
        if (sixAnimBusy) {
            return;
        }
        boolean wasItem = sixCurItem != null;
        String oldCat = sixCurCat;
        sixCurCat = cat;
        sixCurItem = null;
        if (wasItem && cat.equals(oldCat)) {
            // 子页返回：统一左右 340ms，分类页从左进。
            if (sixAnimAllowed()) {
                sixAnimItemBack(sixCatPages.get(cat));
            } else {
                sixShow(sixCatPages.get(cat));
            }
        } else if (!cat.equals(oldCat) || wasItem) {
            // 六类切换：按顺序定向左右滑 340ms。
            if (sixAnimAllowed()
                    && sixCatPages.get(cat) != null) {
                sixAnimCat(sixCatPages.get(cat),
                        sixCatIndex(cat) > sixCatIndex(oldCat)
                                ? 1 : -1);
            } else {
                sixShow(sixCatPages.get(cat));
            }
        } else {
            sixShow(sixCatPages.get(cat));
        }
        if ("home".equals(cat)) {
            refreshSixHome();
        }
    }

    private void openSixItem(String cat, String item) {
        if (sixAnimBusy) {
            return;
        }
        if (item == null || !sixItemPages.containsKey(item)) {
            openSixCat(cat);
            return;
        }
        sixCurCat = cat;
        sixCurItem = item;
        if (sixAnimAllowed()) {
            sixAnimItemIn(sixItemPages.get(item));
        } else {
            sixShow(sixItemPages.get(item));
        }
        // v1239: 进子页即按总开关刷一遍 AI 行置灰（防
        // 动态重建的行漏灰；主灰在前、从属联动在后）。
        refreshAiGreyAll();
        // v1307：进同步子页即刷多端同步联动（副文案/
        // 计数/置灰/设备行/状态）；开着且距上次超
        // 60 秒，进页先静默拉一次。
        if ("lansync".equals(item)) {
            refreshSyncLinkage();
            if (isOn("lanDataSync")
                    && System.currentTimeMillis()
                            - MultiSync.lastSyncAt()
                            > 60000) {
                MultiSync.syncNow(this, null);
            }
        }
    }

    @Override
    public void onBackPressed() {
        // v1240: 切换动画进行中不重复触发（防页面错乱）。
        if (sixAnimBusy) {
            return;
        }
        if (sixShell != null && sixCurItem != null) {
            openSixCat(sixCurCat);
            return;
        }
        if (sixShell != null && !"home".equals(sixCurCat)) {
            openSixCat("home");
            return;
        }
        super.onBackPressed();
    }

    private LinearLayout sixTabBarBuild() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(Color.WHITE);
        int navH = 0;
        try {
            int id = getResources().getIdentifier(
                    "navigation_bar_height", "dimen",
                    "android");
            if (id > 0) {
                navH = getResources()
                        .getDimensionPixelSize(id);
            }
        } catch (Throwable ignored) {
        }
        bar.setPadding(dp(4), dp(6), dp(4), dp(8) + navH);
        // 顶发丝线
        bar.setBackground(new android.graphics.drawable
                .LayerDrawable(new android.graphics.drawable
                .Drawable[]{
                new android.graphics.drawable.ColorDrawable(
                        L_LINE),
                new android.graphics.drawable.ColorDrawable(
                        Color.WHITE)}) {
            @Override
            public void draw(android.graphics.Canvas c) {
                android.graphics.Rect b = getBounds();
                android.graphics.Paint p =
                        new android.graphics.Paint();
                p.setColor(Color.WHITE);
                c.drawRect(b, p);
                p.setColor(L_LINE);
                c.drawRect(b.left, b.top, b.right,
                        b.top + 1, p);
            }
        });
        for (int i = 0; i < SIX_CATS.length; i++) {
            final String cat = SIX_CATS[i][0];
            LinearLayout tab = new LinearLayout(this);
            tab.setOrientation(LinearLayout.VERTICAL);
            tab.setGravity(Gravity.CENTER_HORIZONTAL);
            tab.setPadding(0, dp(4), 0, dp(2));
            tab.setMinimumHeight(dp(48));
            tab.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f));
            SixIconView icon = new SixIconView(i, L_SUB);
            icon.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(21), dp(21)));
            tab.addView(icon);
            TextView label = sixText(SIX_CATS[i][1], 12,
                    L_SUB, false);
            label.setGravity(Gravity.CENTER);
            tab.addView(label);
            View dot = new View(this);
            LinearLayout.LayoutParams dlp =
                    new LinearLayout.LayoutParams(dp(4), dp(4));
            dlp.topMargin = dp(2);
            dot.setLayoutParams(dlp);
            tab.addView(dot);
            sixTabIcons.add(icon);
            sixTabLabels.add(label);
            sixTabDots.add(dot);
            tab.setContentDescription(SIX_CATS[i][1]);
            tab.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            openSixCat(cat);
                        }
                    });
            bar.addView(tab);
        }
        return bar;
    }

    /** 总览数据面板刷新：真实账本/现态，不编数。 */
    private void refreshSixHome() {
        if (sixShell == null) {
            return;
        }
        refreshOverviewCounts();
        refreshOverviewSwitches();
        refreshOverviewChannelStatus();
        // v1257: 回首页时重读每周回顾（回顾信息卡）。
        refreshReviewCard1257();
        // v1320: 回首页时刷新心语反馈卡（换下一条/收起）。
        refreshFeedbackCard1320();
        refreshVerdictSnapLines();
        if (sixSecVal != null) {
            boolean sec = isOn("safetyMaster");
            sixSecVal.setText(sec ? "防护中" : "已开放");
            sixSecVal.setTextColor(sec ? PILL_TEAL
                    : Color.rgb(199, 116, 20));
        }
        if (sixRunHint != null) {
            StringBuilder sb = new StringBuilder();
            sb.append(isOn("notif") ? "通知气泡开着"
                    : "通知气泡关着");
            if (sixVerdictVal != null
                    && sixVerdictVal.getText() != null
                    && sixVerdictVal.getText().length() > 0) {
                sb.append(" · ").append(
                        sixVerdictVal.getText());
            }
            if (sixOutletVal != null
                    && sixOutletVal.getText() != null
                    && sixOutletVal.getText().length() > 0) {
                sb.append(" · ").append(
                        sixOutletVal.getText());
                sb.append("出声");
            }
            sixRunHint.setText(sb.toString());
        }
        if (sixSceneVal != null) {
            boolean dnd = TempSilence.readState(this)
                    .active();
            boolean scene = false;
            try {
                scene = SceneStateFile.sceneSuppressed();
            } catch (Throwable ignored) {
            }
            sixSceneVal.setText(!scene && !dnd ? "都没开"
                    : (scene ? "场景中" : "")
                    + (scene && dnd ? " · " : "")
                    + (dnd ? "免打扰中" : ""));
        }
        // 记忆条数/问答/耗电走后台读，避免卡 UI
        new Thread(new Runnable() {
            @Override
            public void run() {
                int mem = 0;
                try {
                    org.json.JSONObject m =
                            AiMemory.load(MainActivity.this);
                    for (String k : AiMemory.KEYS) {
                        mem += AiMemory.count(m, k);
                    }
                } catch (Throwable ignored) {
                }
                boolean ask = false;
                try {
                    ask = PanelAsk.candidate(
                            MainActivity.this) != null;
                } catch (Throwable ignored) {
                }
                double mah = 0;
                try {
                    PowerStats.Snapshot s =
                            PowerStats.readToday();
                    if (s != null) {
                        mah = s.estTotalMah();
                    }
                } catch (Throwable ignored) {
                }
                final int memF = mem;
                final boolean askF = ask;
                final double mahF = mah;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (sixMemoryVal != null) {
                            sixMemoryVal.setText(
                                    "记着 " + memF + " 件事");
                        }
                        if (sixAskVal != null) {
                            sixAskVal.setText(askF
                                    ? "1 张问答卡" : "没有");
                            sixAskVal.setTextColor(askF
                                    ? Color.rgb(199, 116, 20)
                                    : L_INK);
                        }
                        if (sixPowerVal != null) {
                            sixPowerVal.setText("约 "
                                    + String.format(
                                    java.util.Locale.US,
                                    "%.1f", mahF)
                                    + " mAh");
                        }
                    }
                });
            }
        }, "six-home-data").start();
        // 场景页开关与静默页同键，回前台对齐现态
        for (java.util.Map.Entry<String, View> e
                : sixSceneRows.entrySet()) {
            KaiSwitch sw = findKaiSwitch(e.getValue());
            if (sw != null) {
                sw.setOn(isOn(e.getKey()));
            }
        }
        if (sixRuleSeg != null) {
            try {
                Integer d = AppRules.readAll(this)
                        .get(AppRules.KEY_DEFAULT);
                int mode = d == null ? AppRules.DEFAULT : d;
                sixRuleSeg.sel = mode == AppRules.NEVER ? 2
                        : mode == AppRules.EDGE ? 1 : 0;
                sixRuleSeg.paint();
            } catch (Throwable ignored) {
            }
        }
    }

    /** 六类组装：旧卡已构建完，把真实行逐项搬家。 */
    private void assembleSixCategories() {
        // ---- 分类页与子页骨架（预览 34 项，一项不丢） ----
        String[][][] items = {
                // 通知 8（v1245: 「播报与震动」整项摘，
                // 播报选择 + 验证码播报挪到声音 › 念什么；
                // v1257: 信息核对归通知，插在收纳规则后）
                {{"notif", "bubble", "通知气泡",
                        null},
                 {"notif", "rules", "收纳规则",
                        null},
                 {"notif", "infocheck", "信息核对",
                        null},
                 {"notif", "scene", "场景与免打扰",
                        null},
                 {"notif", "impsort", "重要度排序",
                        null},
                 {"notif", "code", "验证码与隐私",
                        null},
                 {"notif", "download", "下载与安装",
                        null},
                 {"notif", "recall", "时光机",
                        null}},
                // 外观 8
                {{"look", "skin", "皮肤",
                        null},
                 {"look", "dot", "呼吸灯",
                        null},
                 {"look", "pill", "气泡药丸",
                        null},
                 {"look", "panel", "面板",
                        null},
                 {"look", "infocard", "信息卡",
                        null},
                 {"look", "musiccard", "音乐卡",
                        null},
                 {"look", "notifcard", "通知卡",
                        null},
                 {"look", "taglook", "标签外观",
                        null}},
                // 声音 6
                {{"voice", "outlet", "播报出口",
                        null},
                 {"voice", "speakwhat", "念什么",
                        null},
                 {"voice", "morning", "提醒与回顾",
                        null},
                 {"voice", "homehello", "到家问候",
                        null},
                 {"voice", "voice", "音色与语速",
                        null},
                 {"voice", "voicetest", "发声测试",
                        null},
                 {"voice", "timedremind", "到时提醒",
                        "到点说一句 · 固定句档"}},
                // 管家 8（v1250: 摘要与打标各独立一类，
                // wei 2026-12-14 定做法二——「摘要与打
                // 标」一页拆成「摘要」「打标」两页；
                // v1252: AI 形象自心语页独立成类；
                // v1257: 信息核对归通知，管家这边撤掉）
                {{"ai", "xinyu", "心语",
                        "想到什么就说什么"},
                 {"ai", "memory", "记忆本",
                        null},
                 {"ai", "summary", "摘要",
                        null},
                 {"ai", "tagging", "打标",
                        null},
                 {"ai", "manual", "手动识别",
                        null},
                 {"ai", "channel", "通道组",
                        null},
                 {"ai", "prompts", "提示词",
                        null},
                 {"ai", "persona", "AI 形象",
                        null}},
                // 我的 6
                {{"me", "safety", "安全", "防护总开关"},
                 // v1314：局域网同步与配置共享合成一个入口（wei
                 // 2026-12-18 20:46 定：一个入口、里面两组分开）——
                 // 原「局域网同步」「配置共享」两行撤掉，只留这一行；
                 // 子页 id 沿用 "lansync"，第二组见 buildLanSyncPage。
                 {"me", "lansync", "局域网同步与共享",
                        "同一 WiFi 下同步 · 共用配置"},
                 {"me", "backup", "备份与恢复",
                        null},
                 {"me", "power", "耗电统计",
                        null},
                 {"me", "about", "检查更新与关于",
                        null},
                 {"me", "diag", "诊断",
                        null}},
        };
        for (int ci = 1; ci < SIX_CATS.length; ci++) {
            String cat = SIX_CATS[ci][0];
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.addView(sixPageHead(SIX_CATS[ci][1],
                    SIX_CATS[ci][2]));
            // v1251: AI 总开关本体搬到管家类目页首（9
            // 个入口行之上、页头之下）——只做开关一
            // 行，不挂别的内容、不带入口行、不带说
            // 明页；键/语义/风险提示/置灰联动都不动。
            // 白底圆角卡套住开关行，与下面 9 个入口
            // 行同款式。
            if ("ai".equals(cat)
                    && aiMasterSwitchRow != null) {
                sixDetach(aiMasterSwitchRow);
                LinearLayout masterCard = new LinearLayout(
                        this);
                masterCard.setOrientation(
                        LinearLayout.VERTICAL);
                GradientDrawable masterBg =
                        new GradientDrawable();
                masterBg.setColor(Color.WHITE);
                masterBg.setCornerRadius(dp(16));
                masterBg.setStroke(Math.max(1, dp(1)),
                        L_LINE);
                masterCard.setBackground(masterBg);
                masterCard.setPadding(dp(15), 0, dp(15), 0);
                LinearLayout.LayoutParams masterLp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams
                                        .MATCH_PARENT,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT);
                masterLp.bottomMargin = dp(9);
                masterCard.setLayoutParams(masterLp);
                masterCard.addView(aiMasterSwitchRow);
                page.addView(masterCard);
            }
            for (String[] it : items[ci - 1]) {
                page.addView(sixItemRow(it[0], it[1], it[2],
                        it[3]));
                sixItemPage(it[0], it[1], it[2], it[3]);
            }
            sixCatPages.put(cat, page);
        }

        // ---- 总览页：数据面板（预览 homeHTML） ----
        LinearLayout home = new LinearLayout(this);
        home.setOrientation(LinearLayout.VERTICAL);
        LinearLayout homeHead = new LinearLayout(this);
        homeHead.setOrientation(LinearLayout.HORIZONTAL);
        homeHead.setGravity(Gravity.TOP);
        LinearLayout homeTitles = sixPageHead("总览",
                "");
        homeTitles.setLayoutParams(new LinearLayout
                .LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        homeHead.addView(homeTitles);
        // v1252: 总览搜索放大镜——重启图标旁边，点一
        // 下在总览页上展开搜索框（再点收起）；展开后
        // 先展示常用，输字后搜全部设置项，点结果跳
        // 对应页。搜索框本体沿用既有的 searchBox /
        // searchResults（接线不动），只改常驻位置：
        // 不再贴在总览页底，改装进本折叠盒、默认收起。
        homeSearchIcon1252 = new android.widget.ImageView(
                this);
        int hsPx = dp(22);
        android.graphics.Bitmap hsBmp =
                android.graphics.Bitmap.createBitmap(hsPx,
                        hsPx, android.graphics.Bitmap.Config
                                .ARGB_8888);
        android.graphics.Canvas hsCanvas =
                new android.graphics.Canvas(hsBmp);
        android.graphics.Paint hsPaint =
                new android.graphics.Paint(
                        android.graphics.Paint.ANTI_ALIAS_FLAG);
        hsPaint.setStyle(android.graphics.Paint.Style.STROKE);
        hsPaint.setStrokeWidth(dp(2));
        hsPaint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
        hsPaint.setColor(L_SUB);
        float hsCx = dp(11), hsCy = dp(11), hsCr = dp(8);
        hsCanvas.drawCircle(hsCx, hsCy, hsCr, hsPaint);
        float hsH = hsCr * 0.72f;
        hsCanvas.drawLine(hsCx + hsH, hsCy + hsH, dp(21),
                dp(21), hsPaint);
        homeSearchIcon1252.setImageBitmap(hsBmp);
        homeSearchIcon1252.setPadding(dp(9), dp(9), dp(9),
                dp(9));
        homeSearchIcon1252.setLayoutParams(
                new LinearLayout.LayoutParams(dp(40),
                        dp(40)));
        LinearLayout.LayoutParams hsLp =
                (LinearLayout.LayoutParams)
                        homeSearchIcon1252.getLayoutParams();
        hsLp.topMargin = dp(8);
        homeSearchIcon1252.setContentDescription("搜索设置");
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            homeSearchIcon1252.setTooltipText("搜索设置");
        }
        homeSearchIcon1252.setOnLongClickListener(
                new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        Toast.makeText(MainActivity.this,
                                "搜索设置",
                                Toast.LENGTH_SHORT).show();
                        return true;
                    }
                });
        homeSearchIcon1252.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setHomeSearchOpen1252(
                                !homeSearchOpen1252);
                    }
                });
        homeHead.addView(homeSearchIcon1252);
        // 重启图标：总览右上角单个图标（v1234 原行搬来，
        // 无文字无胶囊、弹窗确认逻辑原样）
        View restartIcon = searchTargets.get("restart");
        if (restartIcon != null) {
            sixDetach(restartIcon);
            restartIcon.setLayoutParams(
                    new LinearLayout.LayoutParams(dp(40),
                            dp(40)));
            LinearLayout.LayoutParams rlp =
                    (LinearLayout.LayoutParams)
                            restartIcon.getLayoutParams();
            rlp.topMargin = dp(8);
            homeHead.addView(restartIcon);
        }
        home.addView(homeHead);
        // v1252: 总览搜索折叠盒——页头之下、数据面板之
        // 上；默认收起（总览页不再常驻一条搜索框），
        // 点放大镜展开，里面是既有的 searchBox /
        // searchResults（空字时 runSearch 展示常用）。
        homeSearchWrap1252 = new LinearLayout(this);
        homeSearchWrap1252.setOrientation(
                LinearLayout.VERTICAL);
        homeSearchWrap1252.setVisibility(View.GONE);
        LinearLayout.LayoutParams hswLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        hswLp.topMargin = dp(8);
        hswLp.bottomMargin = dp(4);
        homeSearchWrap1252.setLayoutParams(hswLp);
        if (searchBox != null) {
            sixDetach(searchBox);
            searchBox.setLayoutParams(
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT));
            homeSearchWrap1252.addView(searchBox);
        }
        if (searchResults != null) {
            sixDetach(searchResults);
            homeSearchWrap1252.addView(searchResults);
        }
        home.addView(homeSearchWrap1252);

        ViewGroup ov = (ViewGroup) sixOverviewCard;
        // 运行面板
        LinearLayout runCard = sixCard();
        // v1236: 顶卡收窄——上下内边距 16→12，中间不再留大空白。
        // v1237: 顶卡再收——状态行上方仍空一截（wei 验 1236
        // 截图），上内边距 12→6，卡高贴紧内容；下内边距
        // 12 不动，其余总览/六类/通道/重启/滑竿口径不动。
        // v1238: 真根因不在边距——overviewStatus 宽 0＋权重 1
        // 的横行参数被带进竖直 runTexts，字隐形、高撑出约
        // 10 行空白（见下文 move 处重设）；边距 6/12 不动。
        runCard.setPadding(dp(16), dp(6), dp(16), dp(12));
        LinearLayout runTop = new LinearLayout(this);
        runTop.setOrientation(LinearLayout.HORIZONTAL);
        runTop.setGravity(Gravity.CENTER_VERTICAL);
        if (overviewDot != null) {
            sixDetach(overviewDot);
            overviewDot.setLayoutParams(
                    new LinearLayout.LayoutParams(dp(10),
                            dp(10)));
            runTop.addView(overviewDot);
        }
        LinearLayout runTexts = new LinearLayout(this);
        runTexts.setOrientation(LinearLayout.VERTICAL);
        runTexts.setLayoutParams(new LinearLayout
                .LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams rtLp =
                (LinearLayout.LayoutParams)
                        runTexts.getLayoutParams();
        rtLp.leftMargin = dp(10);
        if (overviewStatus != null) {
            sixDetach(overviewStatus);
            overviewStatus.setTextSize(15);
            // v1238 根因：overviewStatus 在旧总览卡横行里建
            // 时用的是宽 0＋权重 1（横行撑满），搬进竖直
            // runTexts 后没重设参数——宽被量成 0、字隐形，
            // 高按逐字换行撑成约 10 行空白：状态行只剩绿
            // 点＋右侧「运行中」丸、中间无字，卡上半截空。
            // v1236/v1237 两轮收边距都治不到它（空白不是
            // 边距）。此处重设满宽，字一行显示，runTop
            // 收回两行高（其余搬家视图都有重设，唯独这
            // 处漏了；同类 v1236 收纳规则页已修过）。
            overviewStatus.setLayoutParams(
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT));
            runTexts.addView(overviewStatus);
        }
        sixRunHint = sixText("", 12.5f, L_SUB, false);
        runTexts.addView(sixRunHint);
        runTop.addView(runTexts);
        if (statusPillView != null) {
            sixDetach(statusPillView);
            runTop.addView(statusPillView);
        }
        runCard.addView(runTop);
        // v1236: 顶卡填今日心语一句——与下方今日心语面板同源
        // 同文（见 refreshOverviewCounts），单行超长省略。
        LinearLayout runXy = new LinearLayout(this);
        runXy.setOrientation(LinearLayout.HORIZONTAL);
        runXy.setGravity(Gravity.CENTER_VERTICAL);
        runXy.addView(sixText("心语", 12.5f, L_SUB, false));
        sixRunXinyu = sixText("今天还没开口", 13, L_INK, false);
        sixRunXinyu.setSingleLine(true);
        sixRunXinyu.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams rxyLp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rxyLp.leftMargin = dp(8);
        sixRunXinyu.setLayoutParams(rxyLp);
        runXy.addView(sixRunXinyu);
        LinearLayout.LayoutParams rxyBoxLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rxyBoxLp.topMargin = dp(8);
        runXy.setLayoutParams(rxyBoxLp);
        runCard.addView(runXy);
        View counts = ov == null ? null
                : sixExtract(ov, "今日收纳");
        if (counts != null) {
            LinearLayout.LayoutParams clp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            clp.topMargin = dp(8);
            counts.setLayoutParams(clp);
            runCard.addView(counts);
        }
        home.addView(runCard);
        // 通道组状态面板（只检测展示，管理在管家）
        LinearLayout chCard = sixCard();
        chCard.addView(sixPanelHead("通道组状态", "管家",
                "ai", "channel"));
        View chBox = ov == null ? null
                : sixExtract(ov, "通道组状态");
        if (chBox != null) {
            // 摘掉块内旧标题（面板头已是标题），副文案保留
            if (chBox instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) chBox;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View k = g.getChildAt(i);
                    if (k instanceof TextView
                            && "通道组状态".equals(
                            String.valueOf(
                                    ((TextView) k)
                                            .getText()))) {
                        g.removeView(k);
                        break;
                    }
                }
            }
            chBox.setLayoutParams(new LinearLayout
                    .LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            chCard.addView(chBox);
        }
        if (overviewRestartFeedback != null) {
            sixDetach(overviewRestartFeedback);
            chCard.addView(overviewRestartFeedback);
        }
        home.addView(chCard);
        // 今日心语面板
        LinearLayout xyCard = sixCard();
        xyCard.addView(sixPanelHead("今日心语", "心语",
                "ai", "xinyu"));
        sixXinyuQuote = sixText("今天还没开口", 14.5f,
                L_INK, false);
        LinearLayout.LayoutParams qlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        qlp.topMargin = dp(6);
        qlp.bottomMargin = dp(2);
        sixXinyuQuote.setLayoutParams(qlp);
        xyCard.addView(sixXinyuQuote);
        sixMemoryVal = new TextView(this);
        xyCard.addView(sixKv("记忆本", sixMemoryVal, false));
        sixAskVal = new TextView(this);
        xyCard.addView(sixKv("待你回答", sixAskVal, false));
        home.addView(xyCard);
        // 判定状态面板
        LinearLayout vdCard = sixCard();
        vdCard.addView(sixPanelHead("判定状态", "到家问候",
                "voice", "homehello"));
        sixVerdictVal = new TextView(this);
        sixVerdictVal.setText("暂无");
        vdCard.addView(sixKv("位置", sixVerdictVal, true));
        sixOutletVal = new TextView(this);
        sixOutletVal.setText("—");
        vdCard.addView(sixKv("播报出口", sixOutletVal,
                false));
        sixSceneVal = new TextView(this);
        sixSceneVal.setText("都没开");
        vdCard.addView(sixKv("场景 / 免打扰", sixSceneVal,
                false));
        home.addView(vdCard);
        // 耗电面板
        LinearLayout pwCard = sixCard();
        pwCard.addView(sixPanelHead("耗电", "耗电统计",
                "me", "power"));
        sixPowerVal = new TextView(this);
        sixPowerVal.setText("—");
        pwCard.addView(sixKv("今日估算", sixPowerVal, true));
        sixSecVal = new TextView(this);
        pwCard.addView(sixKv("安全开关", sixSecVal, false));
        home.addView(pwCard);
        // 设置分类入口（两列）
        TextView catTitle = sixText("设置分类", 17, L_INK,
                true);
        LinearLayout.LayoutParams ctlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        ctlp.topMargin = dp(6);
        ctlp.leftMargin = dp(2);
        catTitle.setLayoutParams(ctlp);
        home.addView(catTitle);
        for (int i = 1; i < SIX_CATS.length; i += 2) {
            LinearLayout rowL = new LinearLayout(this);
            rowL.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < Math.min(i + 2,
                    SIX_CATS.length); j++) {
                final String cat = SIX_CATS[j][0];
                LinearLayout entry = new LinearLayout(this);
                entry.setOrientation(
                        LinearLayout.VERTICAL);
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(Color.WHITE);
                bg.setCornerRadius(dp(18));
                bg.setStroke(Math.max(1, dp(1)), L_LINE);
                entry.setBackground(bg);
                entry.setPadding(dp(14), dp(14), dp(14),
                        dp(14));
                LinearLayout.LayoutParams elp =
                        new LinearLayout.LayoutParams(0,
                                ViewGroup.LayoutParams
                                        .WRAP_CONTENT, 1f);
                elp.bottomMargin = dp(10);
                if (j == i) {
                    elp.rightMargin = dp(10);
                }
                entry.setLayoutParams(elp);
                LinearLayout tile = new LinearLayout(this);
                tile.setGravity(Gravity.CENTER);
                GradientDrawable tbg = new GradientDrawable();
                tbg.setColor(SIX_CAT_COLORS[j]);
                tbg.setCornerRadius(dp(11));
                tile.setBackground(tbg);
                LinearLayout.LayoutParams tlp =
                        new LinearLayout.LayoutParams(dp(34),
                                dp(34));
                tlp.bottomMargin = dp(9);
                tile.setLayoutParams(tlp);
                SixIconView icon = new SixIconView(j,
                        Color.WHITE);
                icon.setLayoutParams(
                        new LinearLayout.LayoutParams(dp(19),
                                dp(19)));
                tile.addView(icon);
                entry.addView(tile);
                entry.addView(sixText(SIX_CATS[j][1], 15.5f,
                        L_INK, true));
                entry.addView(sixText(SIX_CATS[j][2] + " · "
                        + items[j - 1].length + " 项", 12,
                        L_SUB, false));
                entry.setOnClickListener(
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                openSixCat(cat);
                            }
                        });
                rowL.addView(entry);
            }
            if (i + 1 >= SIX_CATS.length) {
                View spacer = new View(this);
                spacer.setLayoutParams(
                        new LinearLayout.LayoutParams(0, 1,
                                1f));
                rowL.addView(spacer);
            }
            home.addView(rowL);
        }
        // v1252: 总览搜索框已搬进页头下的折叠盒（见上
        // 文 homeSearchWrap1252），总览页底不再常驻
        // 一条搜索框；既有 searchBox / searchResults
        // 本体与接线不动。
        sixCatPages.put("home", home);

        // ---- 真实行逐项搬家 ----
        ViewGroup common = (ViewGroup) sixCommonCard;
        // 通知气泡：总开关/保留原通知/叠加/同应用折叠/锁屏
        sixAdd("bubble", notifRowView);
        sixAdd("bubble", subRowViews.get("keepOriginal"));
        sixAdd("bubble", pillStackRow);
        sixAdd("bubble", burstMergeRow);
        sixAdd("bubble", lockShowNotifRow);
        // 重要度排序（+清空钉住自标签外观块摘来）
        sixAddByTitle("impsort", common, "重要度排序");
        sixAddNoteRow("impsort", "钉住与纠正",
                "长按通知卡钉住或纠正，长记性");
        if (tagPosBox != null) {
            // 清空行嵌在小标 chips 盒内，深摘它本身，
            // chips 整行留在标签外观页
            View impClear = sixFindExact(tagPosBox,
                    "清空钉住与纠正记录");
            if (impClear != null) {
                sixAdd("impsort", impClear);
            } else {
                sixMissing.add("extract:清空钉住与纠正记录");
            }
        }
        // 下载与安装 / 验证码与隐私（顶层段整段搬）
        if (topCardViews.size() > 0) {
            sixAdd("download", topCardViews.get(0), true);
            if (topCardViews.get(0) instanceof ViewGroup
                    && ((ViewGroup) topCardViews.get(0))
                            .getChildCount() > 0) {
                ((ViewGroup) topCardViews.get(0))
                        .getChildAt(0)
                        .setVisibility(View.GONE);
            }
            View[] dlBody = cardBodies.get("dl");
            if (dlBody != null) {
                for (View b : dlBody) {
                    if (b != null) {
                        b.setVisibility(View.VISIBLE);
                    }
                }
            }
        }
        sixAddGoRow("download", "下载完成播报",
                "在「声音 › 念什么」里开关", "voice",
                "speakwhat");
        if (topCardViews.size() > 1) {
            sixAdd("code", topCardViews.get(1), true);
            if (topCardViews.get(1) instanceof ViewGroup
                    && ((ViewGroup) topCardViews.get(1))
                            .getChildCount() > 0) {
                ((ViewGroup) topCardViews.get(1))
                        .getChildAt(0)
                        .setVisibility(View.GONE);
            }
            View[] codeBody = cardBodies.get("code");
            if (codeBody != null) {
                for (View b : codeBody) {
                    if (b != null) {
                        b.setVisibility(View.VISIBLE);
                    }
                }
            }
        }
        // 时光机入口 + 保留时长（其他组摘来）
        sixAddByTitle("recall", common, "时光机");
        sixAdd("recall", recallTtlRow);
        sixAdd("recall", recallTtlPanel);
        // 常用卡记忆本入口与管家记忆本行同去向，六类
        // 只留一处（记忆本页），此行摘除不重复
        if (common != null) {
            sixExtract(common, "记忆本");
        }
        // 呼吸灯常亮归外观 › 呼吸灯（预览搬家项）
        View dotSteady = common == null ? null
                : sixExtract(common, "呼吸灯常亮");

        // 收纳规则：全部应用档位真控件 + 应用规则/临时静默入口
        LinearLayout ruleRow = new LinearLayout(this);
        ruleRow.setOrientation(LinearLayout.VERTICAL);
        ruleRow.setPadding(0, dp(11), 0, dp(11));
        // v1236: 子页顶部大空白根因——flatTexts 自带宽 0 +
        // 权重 1（横行用），竖直 ruleRow 里宽 0 会把「全部
        // 应用」标题隐形、只剩占高空白；此处改满宽。
        LinearLayout allAppTexts = flatTexts("全部应用",
                null);
        allAppTexts.setLayoutParams(
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
        ruleRow.addView(allAppTexts);
        int defMode = AppRules.DEFAULT;
        try {
            Integer d = AppRules.readAll(this)
                    .get(AppRules.KEY_DEFAULT);
            if (d != null) {
                defMode = d;
            }
        } catch (Throwable ignored) {
        }
        sixRuleSeg = new SegControl(new String[]{
                "弹出", "收纳", "永不弹"},
                defMode == AppRules.NEVER ? 2
                        : defMode == AppRules.EDGE ? 1 : 0,
                PILL_TEAL);
        sixRuleSeg.listener = new SegListener() {
            @Override
            public void onSelect(int idx) {
                int mode = idx == 2 ? AppRules.NEVER
                        : idx == 1 ? AppRules.EDGE
                        : AppRules.DEFAULT;
                AppRules.setRule(MainActivity.this,
                        AppRules.KEY_DEFAULT, mode);
            }
        };
        ruleRow.addView(sixRuleSeg.box);
        sixAdd("rules", ruleRow);
        sixAddQuietRow("rules", "应用规则",
                null, "rules", "apps");
        sixAddQuietRow("rules", "临时静默",
                "先安静一阵，到点自己恢复", "scene",
                "silence");
        // 场景与免打扰：真开关（与静默页同键）+ 入口行
        String[][] sceneKeys = {
                {"sceneMode", "场景模式"},
                {"burstBreak", "连发突破"},
                {"mentionBreak", "@我突破"},
                {"sceneHideDot", "场景中隐藏呼吸灯"},
        };
        for (String[] sk : sceneKeys) {
            Feature f = featureFor(sk[0]);
            if (f != null) {
                View r = buildSubSwitch(f);
                sixSceneRows.put(sk[0], r);
                sixAdd("scene", r);
            }
        }
        // v1252: 「场景中心语不闪」自管家 › 心语页搬
        // 来（键/默认开/置灰登记 lightAiSubViews 不
        // 动，仍同管摘要闪与心语闪；副文案见定义处）。
        sixAdd("scene",
                lightAiSubViews.get("aiFlashSceneFollow"));
        sixAddQuietRow("scene", "免打扰模式",
                "与系统勿扰联动，到点自动恢复", "scene",
                "silence");
        sixAddQuietRow("scene", "突破名单",
                "场景里谁能突破，在应用名单里定", "rules",
                "apps");

        // 外观：呼吸灯/气泡/面板折叠块整块搬
        if (dotSteady != null) {
            sixAdd("dot", dotSteady);
        }
        sixAddAll("dot", dotFoldBlock);
        sixAddAll("pill", pillFoldBlock);
        // 皮肤入口自面板块摘出；节日提示随皮肤页
        // v1252: 皮肤行记下来，搜索条目（总览常用含
        // 「皮肤」）在 buildSearchIndex 里登记它。
        skinRow1252 = sixAddByTitle("skin", panelFoldBlock,
                "皮肤");
        if (festHintRow != null) {
            sixAdd("skin", festHintRow);
        }
        // 卡片透明度四行各归各卡（预览拆分），在各卡
        // 本体行之后入位（见下）
        // 面板块余下（宽度/高度/圆角/透明度/比例数值填写）
        if (panelFoldBlock != null) {
            sixExtract(panelFoldBlock, "卡片透明度调整");
        }
        sixAddAll("panel", panelFoldBlock);
        // 长按菜单归面板（预览面板项内）
        sixAddByTitle("panel", otherFoldBlock, "长按菜单");
        // 信息卡：开关/天气背景进信息卡，余下（票类提醒/
        // 提前量）归管家 › 信息核对（预览拆分）
        sixAddByTitle("infocard", infoFoldBlock, "信息卡片");
        sixAdd("infocard", infoWxBgRow);
        sixAdd("infocard", infoAlphaRow);
        sixAddAll("infocheck", infoFoldBlock);
        sixAddAll("musiccard", musicSubBlock);
        sixAdd("musiccard", musicAlphaRow);
        sixAddAll("notifcard", notifFoldBlock);
        sixAdd("notifcard", notifAlphaRow);
        sixAdd("notifcard", noteAlphaRow);
        // 标签外观：位置/重要度小标/样式自摘要块摘出
        sixAdd("taglook", tagPosModeBox);
        sixAdd("taglook", tagPosBox);
        sixAdd("taglook", tagStyleBox);
        sixAddGoRow("taglook", "打什么标",
                "在「管家 › 打标」里定", "ai",
                "tagging");

        // 声音：提醒卡与语音折叠块拆分
        ViewGroup remind = (ViewGroup) remindBody;
        sixAddByTitle("morning", remind, "昨日回顾");
        sixAddByTitle("morning", remind, "消息提醒");
        sixAddByTitle("morning", remind, "提醒带上内容");
        sixAddByTitle("infocheck", remind, "信息卡自动入日历");
        sixAdd("infocheck", infoCalPermHint);
        // 语音播报总开关行（折叠头，箭头藏起）
        if (voiceFoldHeadView != null) {
            hideChevronText(voiceFoldHeadView);
            sixAdd("outlet", voiceFoldHeadView);
        }
        String[] outletTitles = {"锁屏播报", "仅耳机播报",
                "我不要社死", "面板手动开关常驻", "指定耳机"};
        for (String t : outletTitles) {
            sixAddByTitle("outlet", voiceFoldBlock, t);
        }
        // v1256: 念什么页整页只一张卡（wei 2026-12-15
        // 00:42 定「五张卡是垃圾」，照管家 › 心语页：
        // 一张卡、内分五组，组间细线、小组标题小字
        // 灰色）。普通通知组是五组之首：组标题＋组
        // 说明＋三行（播报普通通知含可展开三档＋播
        // 报消息提醒＋播报下载完成）；其余四组见
        // buildReadChoicePage。组内行直接挂组容器、
        // 不经 sixAdd（组内不要发丝线，只有组与组
        // 之间由 sixAdd 插线）；v1249 的播报 AI 摘
        // 要/今日心语两行已合进管家 › 心语的
        // voiceCls_*（v1253：早报行随早报线摘除）；
        // 播报主动提醒曾挪去管家 › 心语，v1253-voice
        // 随出声开关搬回声音 › 念什么；念什么只留
        // 本地类。
        LinearLayout normalGroup1256 = new LinearLayout(this);
        normalGroup1256.setOrientation(LinearLayout.VERTICAL);
        TextView normalTitle1256 = sixText("普通通知",
                13, L_SUB, true);
        normalGroup1256.addView(normalTitle1256);
        // v1255 口径保留：组标题＋组说明随语音总
        // 开关联动置灰（旧详细程度盒整盒登记的同
        // 路，见 refreshVoiceLinkage）。
        voiceChildRows.add(normalTitle1256);
        View arrivalRow1256 = sixExtract(voiceFoldBlock,
                "播报普通通知");
        voiceArrivalRow1256 = arrivalRow1256;
        if (arrivalRow1256 != null) {
            normalGroup1256.addView(arrivalRow1256);
            // v1256: 点行展开三档——行本体（wrap 的
            // 首个孩子）挂点按，开关本体自带点按、
            // 互不抢：点开关拨开关，点行身展开/收起
            // 三档盒（默认收起）。
            if (arrivalRow1256 instanceof ViewGroup) {
                View arrivalRowBody1256 =
                        ((ViewGroup) arrivalRow1256)
                                .getChildAt(0);
                if (arrivalRowBody1256 != null) {
                    arrivalRowBody1256.setOnClickListener(
                            new View.OnClickListener() {
                                @Override
                                public void onClick(View v) {
                                    if (voiceDetailChipsBox1256
                                            != null) {
                                        voiceDetailChipsBox1256
                                                .setVisibility(
                                                voiceDetailChipsBox1256
                                                        .getVisibility()
                                                        == View.VISIBLE
                                                        ? View.GONE
                                                        : View.VISIBLE);
                                    }
                                }
                            });
                }
            }
        }
        if (voiceDetailChipsBox1256 != null) {
            normalGroup1256.addView(voiceDetailChipsBox1256);
        }
        View msgRow1256 = sixExtract(voiceFoldBlock,
                "播报消息提醒");
        if (msgRow1256 != null) {
            normalGroup1256.addView(hairline());
            normalGroup1256.addView(msgRow1256);
        }
        View downloadRow1256 = sixExtract(voiceFoldBlock,
                "播报下载完成");
        if (downloadRow1256 != null) {
            normalGroup1256.addView(hairline());
            normalGroup1256.addView(downloadRow1256);
        }
        sixAdd("speakwhat", normalGroup1256);
        // v1245: 播报选择 + 验证码播报（从通知类第 8 项
        // 「播报与震动」挪到声音 › 念什么，震动已摘）
        buildReadChoicePage();
        // v1248: 声音出口补齐（新增页）——心语播报页
        // 与到时提醒页，按小类加开关行。
        // v1249: 心语播报页已撤——八个 voiceCls_* 行
        // 与播报主动提醒行挪到管家 › 心语页。
        // v1253-voice: 出声开关行搬回声音 › 念什么
        // （见 buildVoiceClsGroups1256，随 buildRead-
        // ChoicePage 组装）；到时提醒页保留。
        buildTimedRemindPage1248();
        sixAddByTitle("voice", voiceFoldBlock, "试听");
        // 到家问候：说明/当前判定 + 冷却与测试自诊断块摘来
        // v1253-voice: 到家问候管线总开关行搬回本页
        // 页首（原 v1249 挪去管家 › 心语页；本地开
        // 关归声音，MEMORY 口径：页首最顶行，默认开）。
        sixAdd("homehello", sixText("到家问候 · 管线总开关",
                13, L_SUB, true));
        sixAdd("homehello", buildSubSwitch(new Feature(
                "voiceHomeHello", "到家问候",
                "开＝到家时问候一句；关＝不到家问候，判定/预生成/冷却全停",
                "", Color.rgb(59, 130, 246), "家", true, null)));
        // v1239: 到家问候说明行是 AI 行（现编句）；总开关
        // 行本身不登记——关了还念固定句。
        lightAiSubViews.put("homehelloNote",
                sixAddNoteRow("homehello", "到家问候",
                        "心语按情景现编一句，不打扰其他播报；"
                                + "随心语与播报总开关"));
        LinearLayout hvRow = flatNavRow("当前判定", null);
        sixHomeVerdictVal = new TextView(this);
        sixHomeVerdictVal.setTextSize(13);
        sixHomeVerdictVal.setTextColor(L_SUB);
        sixHomeVerdictVal.setText("暂无");
        hvRow.addView(sixHomeVerdictVal);
        sixAdd("homehello", hvRow);
        View homeCool = searchTargets.get("testhomecool");
        if (homeCool != null) {
            sixAdd("homehello", homeCool);
        }
        // 到家测试行不写标题字面量（release 味该行整
        // 摘、标题不得进 dex）：经其反馈行定位前一兄
        // 弟行；release 无反馈行、自然无此行。
        TextView homeFb = voiceTestFbLines.get("home");
        View testRemind = null;
        if (homeFb != null && testFoldBlock != null
                && homeFb.getParent() == testFoldBlock) {
            int idx = testFoldBlock.indexOfChild(homeFb);
            if (idx > 0) {
                testRemind = testFoldBlock
                        .getChildAt(idx - 1);
            }
        }
        if (testRemind != null) {
            sixAdd("homehello", testRemind);
            sixAdd("homehello", homeFb);
        }
        // 发声测试整块归声音（预览搬家项）
        // v1251: 摘要播报测试行先从发声测试块里摘出
        // （不跟去声音 › 发声测试页），下面随摘要整
        // 块落管家 › 摘要页。
        View summaryTestRow1251 = sixExtract(
                voiceTestFoldBlock, "摘要播报测试");
        sixAddAll("voicetest", voiceTestFoldBlock);

        // v1251: AI 总开关本体已搬到管家类目页首（见
        // 上方分类页循环）；心语页、摘要页、打标页
        // 的总开关行都撤掉——摘要页首那行与心语页
        // 首「AI 管家总开关」入口行都不再加。
        // v1252: 「场景中心语不闪」已搬去通知 › 场景
        // 与免打扰（见场景页组装），心语页不再加它。
        sixAdd("xinyu", lightAiSubViews.get("aiTodayLine"));
        // v1248: 八个语音小类 AI 开关（预览：管家 › 心
        // 语大类页）。v1250: 摘要摘出（aiCls_summary 改
        // 归管家 › 摘要页，见 buildSummaryClsRows1250），
        // 心语剩八个。v1252: 管控小类人设/语气两行已撤
        // （入口仍在管家 › 提示词页）。
        buildXinyuClsRows1248();
        // v1257: 充电提醒独立成组——语音小类之后、
        // 开口时机组之前（预览口径）；组登记进
        // lightAiSubViews，关心语总开关才停（关场
        // 景心语不变灰、不停）。
        chargeRemindGroup1257 = buildChargeRemindGroup1257();
        lightAiSubViews.put("xinyuCharge1257",
                chargeRemindGroup1257);
        sixAdd("xinyu", chargeRemindGroup1257);
        updateChargeNote1257();
        // v1253-voice: 出声开关区已搬回声音（七个
        // voiceCls_* 行 + 播报主动提醒行见 build-
        // VoiceClsCards1254，声音 › 念什么；到家问
        // 候管线总开关行见声音 › 到家问候页首）；
        // 心语页只留 AI 开关。v1254: 8 行再合成
        // 一行「心语发声」。
        sixAdd("xinyu",
                lightAiSubViews.get("xinyuEnhTiming"));
        // v1261: 休息日（自主选择）——通勤提醒按这
        // 张表走：休息日不提，调休工作日照提；空表
        // 时只认周一至周五（与 v1260 一致）。入口行
        // 照页里现有入口行样式（buildMemEntryRow），
        // 登记进 lightAiSubViews，随总开关置灰。
        View restDayRow1261 = buildMemEntryRow("休息日",
                RestDayFile.summary(this), "", "restday",
                XinyuEnhActivity.class);
        lightAiSubViews.put("xinyuRestDay1261",
                restDayRow1261);
        sixAdd("xinyu", restDayRow1261);
        // v1262: 睡点行（手动设睡点＋自动学）、自动学
        // 习开关、天气预报 AI 推荐开关——都在开口时
        // 机组、休息日行之后；登记进 lightAiSubViews，
        // 随总开关置灰。
        View bedtimeRow1262 = buildBedtimeRow1262();
        lightAiSubViews.put("xinyuBedtime1262",
                bedtimeRow1262);
        sixAdd("xinyu", bedtimeRow1262);
        View autoLearnRow1262 = buildSubSwitch(new Feature(
                MorningReceiver.KEY_BEDTIME_AUTO_LEARN,
                "自动学习",
                "开着时，学到睡点/起床时间后生效值自动更新为学到的值，安静时段也跟着学到的睡点/起床时间走；关着只用手动暂设值（睡点 21:30、起床 07:30、安静 23:00–07:00），账本记录不停",
                "", Color.rgb(13, 159, 138), "学",
                false, null));
        lightAiSubViews.put("xinyuAutoLearn1262",
                autoLearnRow1262);
        sixAdd("xinyu", autoLearnRow1262);
        View wxAdviceRow1262 = buildSubSwitch(new Feature(
                MorningReceiver.KEY_WX_ADVICE,
                "天气预报 AI 推荐",
                "AI 读天气＋明天日程，给一句带伞/加衣/防晒建议；关了只报本地天气，不送天气/日程给 AI",
                "", Color.rgb(13, 159, 138), "荐",
                true, null));
        lightAiSubViews.put("xinyuWxAdvice1262",
                wxAdviceRow1262);
        sixAdd("xinyu", wxAdviceRow1262);
        sixAdd("xinyu",
                lightAiSubViews.get("xinyuEnhMaterial"));
        sixAdd("xinyu",
                lightAiSubViews.get("xinyuEnhFeedback"));
        sixAdd("memory", lightAiSubViews.get("aiMemory"));
        sixAdd("memory",
                lightAiSubViews.get("xinyuEnhMemory"));
        sixAdd("memory", addressRow1251);
        sixAdd("memory",
                lightAiSubViews.get("xinyuCorrections"));
        sixAdd("memory", lightAiSubViews.get("aiTodo"));
        // 昨日回顾用 AI 写/每周回顾归提醒与回顾
        sixAdd("morning", lightAiSubViews.get("digestAi"));
        sixAdd("morning", lightAiSubViews.get("aiWeekly"));
        // v1251: 气泡显示整盒先从摘要折叠块里摘出
        // （不跟去摘要整块首行），下面挪到收纳摘要
        // 行之后。
        sixDetach(aiSummaryShowBox);
        // 摘要整块（标签外观三盒已摘走；打标五处
        // 行已拆去 aiTagFoldBlock，见下）
        sixAddAll("summary", aiSumFoldBlock);
        // v1250: 收纳摘要的 AI 开关随摘要独立成类落
        // 摘要页（原在管家 › 心语页的 aiCls_summary
        // 行，键与语义不变）。v1253-voice: 出声开关
        // （voiceCls_summary）已搬去声音 › 念什么
        // （见 buildVoiceClsGroups1256）；v1254: 出声
        // 开关改名 voiceSummary（原值照搬），本页
        // 只留 AI 开关行。
        buildSummaryClsRows1250();
        // v1251: 气泡显示挪到管家 › 摘要页收纳摘要
        // / AI 摘要旁边（收纳摘要行之后）；摘要
        // 播报测试行也搬到管家 › 摘要页（页末）。
        sixAdd("summary", aiSummaryShowBox);
        if (summaryTestRow1251 != null) {
            sixAdd("summary", summaryTestRow1251);
        }
        // 打标整块：语义打标/打标快速模式/本地打
        // 标词表行＋清空词表按钮/标签类型开关四处
        // 行 + 下方「标签长什么样」跳转行（第五处）。
        sixAddAll("tagging", aiTagFoldBlock);
        sixAddGoRow("tagging", "标签长什么样",
                "在「外观 › 标签外观」里定", "look",
                "taglook");
        sixAddAll("manual", aiManualFoldBlock);
        sixAddAll("prompts", aiMemFoldBlock);
        // 通道组整块（唯一管理处；超级 Aicy 折叠展开）
        if (aiSuperFoldBlock != null) {
            aiSuperFoldBlock.setVisibility(View.VISIBLE);
        }
        View superHead = lightAiSubViews.get(
                "aiSuperFoldHead");
        if (superHead != null) {
            superHead.setOnClickListener(null);
            hideChevronText(superHead);
        }
        sixAddAll("channel", aiChannelFoldBlock);
        // v1252: AI 形象自心语页独立成管家 › AI 形象
        // 类（9 个入口之一）；音色/语速/音调仍归声
        // 音，余下（头像/名字/称呼）归新页。
        sixAddByTitle("voice", aiPersonaFoldBlock, "音色");
        sixAddByTitle("voice", aiPersonaFoldBlock, "语速");
        sixAddByTitle("voice", aiPersonaFoldBlock, "音调");
        // 试听挪到音色/语速/音调之后（预览序）
        LinearLayout voiceBody = sixItemBodies.get("voice");
        if (voiceBody != null) {
            View tryRow = sixExtract(voiceBody, "试听");
            if (tryRow != null) {
                sixAdd("voice", tryRow);
            }
        }
        if (aiPersonaFoldBlock != null
                && aiPersonaFoldBlock.getChildCount() > 0) {
            sixAddAll("persona", aiPersonaFoldBlock);
        }

        // 我的：数据卡拆分
        ViewGroup data = (ViewGroup) sixDataCard;
        sixAddByTitle("safety", data, "安全开关");
        sixAddByTitle("safety", data,
                "安全已关、全功能开放——八类敏感能力整体开放，"
                        + "功能页对应开关全部出现。");
        sixAddByTitle("safety", data,
                "面板、播报、本地整理照常工作。");
        // v1292: 学习与隐私修回来——v1288 只把它加
        // 进 buildDataCard，没 sixAdd 到任何子页，
        // 安全子页上从来没出现过（根因：分卡时漏了
        // 这一行）。标题与 buildDataCard 里那行完
        // 全一致，sixExtract 按标题原样摘。
        sixAddByTitle("safety", data, "学习与隐私");
        LinearLayout riskRow = flatNavRow("风险告知",
                null);
        riskRow.addView(flatChevron());
        riskRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SettingsUi.showConfirm(MainActivity.this,
                        "风险告知", secRiskBody("safetyMaster"),
                        "知道了", false, null);
            }
        });
        sixAdd("safety", riskRow);
        // v1292: 自动检测应用数据库入口——必须用
        // sixAdd 直接加到安全子页（别只进
        // buildDataCard，否则重蹈学习与隐私的覆
        // 辙、子页上看不见）。点开进功能页。
        LinearLayout appdbRow = flatNavRow("库",
                "自动检测应用数据库",
                null);
        appdbRow.addView(flatChevron());
        appdbRow.setOnClickListener(
                new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                android.content.Intent it =
                        new android.content.Intent(
                                MainActivity.this,
                                XinyuEnhActivity.class);
                it.putExtra("mode", "appdb");
                startActivity(it);
            }
        });
        sixAdd("safety", appdbRow);
        searchTargets.put("appdb", appdbRow);
        // v1314：原「配置共享」子页已并进局域网同步与共享页（见
        // buildLanSyncPage 第二组），此处不再把总览卡的配置共享
        // 行抽走——那行本身也在 v1314 里随 buildDataCard 一并摘掉。
        // v1307：多端同步两页（网络/局域网）——行
        // 直接 sixAdd 到各自子页（v1292 教训）。
        buildSyncPages();
        sixAddByTitle("backup", data, "导出配置");
        sixAddByTitle("backup", data, "导入配置");
        sixAddByTitle("power", data, "耗电统计");
        sixAddByTitle("about", data, "检查更新");
        sixAddByTitle("about", data, "关于轻气泡");
        // 诊断：判定证据余块 + 功能测试指路（预览拆分）
        sixAddAll("diag", testFoldBlock);
        // v1260: 触发检测（测试）组行＋两个测试开关
        // 一并搬进诊断页（release 味不建组，空）。
        if (trigTestFoldBlock != null) {
            sixAddAll("diag", trigTestFoldBlock);
        }
        // v1271: 问答卡打开 App（测试）组行一并搬
        // 进诊断页（release 味不建组，空）。
        if (recoTestFoldBlock != null) {
            sixAddAll("diag", recoTestFoldBlock);
        }
        sixAddGoRow("diag", "功能测试",
                "已跟功能走：声音页测发声、到家问候测判定",
                "voice", "voicetest");

        // 折叠块一律展开呈现（子页即展开态）
        View[] folds = {dotFoldBlock, pillFoldBlock,
                panelFoldBlock, infoFoldBlock, musicSubBlock,
                notifFoldBlock, otherFoldBlock, aiSumFoldBlock,
                aiButlerFoldBlock, aiMemFoldBlock,
                aiManualFoldBlock, aiChannelFoldBlock,
                aiPersonaFoldBlock, aiSuperFoldBlock,
                voiceFoldBlock, testFoldBlock,
                voiceTestFoldBlock, trigTestFoldBlock,
                recoTestFoldBlock,
                cardAlphaBlock};
        for (View f : folds) {
            if (f != null) {
                f.setVisibility(View.VISIBLE);
            }
        }
        if (!sixMissing.isEmpty()) {
            FileLog.i("Six1235 missing=" + sixMissing);
        }
        FileLog.i("Six1235 assembled cats=6 items="
                + sixItemPages.size() + " missing="
                + sixMissing.size());

        // ---- 外壳：滚动页 + 底部导航 ----
        sixShell = new LinearLayout(this);
        sixShell.setOrientation(LinearLayout.VERTICAL);
        sixShell.setBackgroundColor(
                Color.rgb(244, 247, 251));
        sixDetach(scrollView);
        scrollView.setBackgroundColor(
                Color.rgb(244, 247, 251));
        settingsRoot.setBackgroundColor(
                Color.rgb(244, 247, 251));
        settingsRoot.setPadding(dp(16), dp(8), dp(16),
                dp(18));
        sixShell.addView(scrollView,
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        0, 1f));
        sixTabBar = sixTabBarBuild();
        sixShell.addView(sixTabBar);
        openSixCat("home");
        refreshSixHome();
        // v1239: 六类页建完即按总开关刷一遍 AI 行置灰
        //（重启后总开关关着，进设置页直接就是灰的；
        // 主灰在前、从属联动在后）。
        refreshAiGreyAll();
        // v1307：建完即刷多端同步联动（总开关副文案/
        // 计数/置灰/设备行/状态初值）。
        refreshSyncLinkage();
    }

    private void sixAddQuietRow(String item, String title,
            String sub, final String section,
            final String highlight) {
        LinearLayout row = flatNavRow(title, sub);
        row.addView(flatChevron());
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this,
                        QuietRulesActivity.class);
                i.putExtra("section", section);
                i.putExtra("highlight", highlight);
                startActivity(i);
            }
        });
        sixAdd(item, row);
    }

    private void hideChevronText(View v) {
        if (v instanceof TextView
                && "›".equals(String.valueOf(
                        ((TextView) v).getText()))) {
            v.setVisibility(View.GONE);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                hideChevronText(g.getChildAt(i));
            }
        }
    }

    /** 搜索/外部跳转落点：打开目标所在子页。 */
    private boolean openSixForTarget(View target,
            String expandKey) {
        if (sixShell == null || target == null) {
            return false;
        }
        View v = target;
        while (v != null) {
            Object tag = v.getTag();
            if (tag instanceof String
                    && sixItemPages.containsKey(tag)) {
                openSixItem(sixItemCat.get(tag),
                        (String) tag);
                return true;
            }
            Object p = v.getParent();
            v = p instanceof View ? (View) p : null;
        }
        // 目标是旧整卡等未搬容器时按展开键映射子页
        String item = null;
        if ("dotfold".equals(expandKey)) {
            item = "dot";
        } else if ("pillfold".equals(expandKey)) {
            item = "pill";
        } else if ("panelfold".equals(expandKey)
                || "cardalpha".equals(expandKey)) {
            item = "panel";
        } else if ("infofold".equals(expandKey)) {
            item = "infocard";
        } else if ("music".equals(expandKey)) {
            item = "musiccard";
        } else if ("notiffold".equals(expandKey)) {
            item = "notifcard";
        } else if ("otherfold".equals(expandKey)) {
            item = "panel";
        } else if ("aisumfold".equals(expandKey)) {
            item = "summary";
        } else if ("aitagfold".equals(expandKey)) {
            // v1250: 打标独立成类，搜索落点改记打标页。
            item = "tagging";
        } else if ("aipersonafold".equals(expandKey)) {
            // v1252: AI 形象独立成管家 › AI 形象类（原
            // 落声音 › 音色与语速，见下条 voicepage）。
            item = "persona";
        } else if ("voicepage".equals(expandKey)) {
            item = "voice";
        } else if ("aibutlerfold".equals(expandKey)) {
            item = "xinyu";
        } else if ("aimemfold".equals(expandKey)) {
            item = "prompts";
        } else if ("aimanualfold".equals(expandKey)) {
            item = "manual";
        } else if ("aichannelfold".equals(expandKey)
                || "aisuperfold".equals(expandKey)) {
            item = "channel";
        } else if ("voicefold".equals(expandKey)) {
            item = "outlet";
        } else if ("testfold".equals(expandKey)) {
            item = "diag";
        } else if ("trigtest".equals(expandKey)) {
            // v1260: 「触发检测」搜索落点——我的 › 诊断。
            item = "diag";
        } else if ("remind".equals(expandKey)) {
            item = "morning";
        } else if ("ai".equals(expandKey)) {
            // v1251: AI 总开关本体在管家类目页首——
            // 展开键 "ai" 的搜索落点改记管家类目页。
            openSixCat("ai");
            return true;
        } else if ("light".equals(expandKey)) {
            item = "dot";
        } else if ("panel".equals(expandKey)) {
            item = "panel";
        }
        if (item != null) {
            openSixItem(sixItemCat.get(item), item);
            return true;
        }
        return false;
    }

    /** 搜索路径改记新六类（旧组名不再出现）。 */
    private String remapSearchPath(String path) {
        if (path == null) {
            return "";
        }
        String p = path;
        p = p.replace("呼吸灯与面板 › 呼吸灯", "外观 › 呼吸灯");
        p = p.replace("呼吸灯与面板 › 气泡", "外观 › 气泡药丸");
        p = p.replace("呼吸灯与面板 › 面板", "外观 › 面板");
        p = p.replace("呼吸灯与面板", "外观");
        p = p.replace("面板卡片 › 音乐卡", "外观 › 音乐卡");
        p = p.replace("面板卡片 › 通知卡", "外观 › 通知卡");
        p = p.replace("面板卡片 › 信息卡", "外观 › 信息卡");
        p = p.replace("面板卡片 › 其他 › 长按菜单",
                "外观 › 面板 › 长按菜单");
        p = p.replace("面板卡片 › 其他 › 时光机保留时长",
                "通知 › 时光机 › 保留时长");
        p = p.replace("面板卡片", "外观");
        p = p.replace("Ai › AI 管家 › 摘要与打标 › 标签位置",
                "外观 › 标签外观 › 标签位置");
        p = p.replace("Ai › AI 管家 › 摘要与打标 › 重要度小标",
                "外观 › 标签外观 › 重要度小标");
        p = p.replace("Ai › AI 管家 › 摘要与打标 › 标签样式",
                "外观 › 标签外观 › 标签样式");
        p = p.replace("Ai › AI 管家 › 摘要与打标",
                "管家 › 摘要与打标");
        // v1250: 摘要与打标各独立一类后，旧「摘要与
        // 打标」整串已由上一条转走；新串「摘要 ›」
        // 与「打标 ›」各转各的页。顺序必须在上条之
        // 后（否则上条的旧串会被本条先截走）。
        p = p.replace("Ai › AI 管家 › 摘要",
                "管家 › 摘要");
        p = p.replace("Ai › AI 管家 › 打标",
                "管家 › 打标");
        p = p.replace("Ai › AI 管家 › 心语 › 记忆本",
                "管家 › 记忆本");
        p = p.replace("Ai › AI 管家 › 心语", "管家 › 心语");
        p = p.replace("Ai › AI 管家", "管家");
        p = p.replace("Ai › 手动识别", "管家 › 手动识别");
        p = p.replace("Ai › AI 通道", "管家 › 通道组");
        p = p.replace("Ai › 通道组", "管家 › 通道组");
        p = p.replace("Ai", "管家");
        p = p.replace("早报与消息提醒", "声音 › 提醒与回顾");
        p = p.replace("提醒与播报", "声音");
        p = p.replace("数据与关于 › 到家判定测试 › 到家提醒冷却",
                "声音 › 到家问候 › 到家提醒冷却");
        p = p.replace("数据与关于 › 到家判定测试",
                "我的 › 诊断");
        p = p.replace("数据与关于 › 发声测试",
                "声音 › 发声测试");
        p = p.replace("数据与关于", "我的");
        p = p.replace("常用 › 验证码与隐私",
                "通知 › 验证码与隐私");
        p = p.replace("常用 › 下载与安装", "通知 › 下载与安装");
        p = p.replace("常用", "通知");
        p = p.replace("静默规则 › 场景", "通知 › 场景与免打扰");
        p = p.replace("静默规则 › 免打扰模式",
                "通知 › 场景与免打扰 › 免打扰模式");
        p = p.replace("静默规则", "通知 › 收纳规则");
        p = p.replace("总览与常用", "总览");
        p = p.replace("通知与静默", "通知");
        p = p.replace("外观与面板", "外观");
        p = p.replace("AI 管家", "管家");
        p = p.replace("数据·安全·关于", "我的");
        return p;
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
     * topCardViews（搜索定位用）。
     * v895: wei 令——通知叠加（原「提醒」卡末行）迁
     * 入本卡：平铺开关组排第四行（呼吸灯常亮之后、
     * 可展开段之前），键/副文案/默认关不变。
     * v983: wei 定——锁屏显示通知入本卡：平铺开关
     * 组排第五行（通知叠加之后、可展开段之前），
     * 默认关。
     * v1026: 连发合并入本卡：平铺开关组排第六行
     * （锁屏显示通知之后、可展开段之前），默认开。 */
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
                null,
                "", Color.rgb(59, 130, 246), "亮", true,
                null)));
        card.addView(hairline());
        // v895: 通知叠加（wei 令：原在「提醒」卡末
        // 行，迁来本卡）——平铺开关与前三行同组，
        // 排在可展开段之前；键/副文案/默认关/接线
        // 一字未动（v877 定、v893 改并入一颗药丸）。
        pillStackRow = buildSubSwitch(new Feature(
                "pillStack", "通知叠加",
                "几条新通知并进同一颗药丸：图标叠着露边、文字显最新一条（最多 3 条）",
                "", Color.rgb(59, 130, 246), "叠", false,
                null));
        card.addView(pillStackRow);
        card.addView(hairline());
        // v983: 锁屏显示通知（wei 定：常用组，默认
        // 关）——开时锁屏期间到达的通知原通知保留在
        // 锁屏上显示（NS 不撤、钩子不降可见性，收纳
        // 照常）；关 = 现行行为，锁屏干净。排在通知
        // 叠加之后、可展开段之前，同平铺开关组。
        lockShowNotifRow = buildSubSwitch(new Feature(
                "lockShowNotif", "锁屏显示通知",
                null,
                "", Color.rgb(59, 130, 246), "锁", false,
                null));
        card.addView(lockShowNotifRow);
        card.addView(hairline());
        // v1026: 连发合并（wei 预览定版，默认开）——
        // 预览挂「通知气泡」卡，该卡拆分后其平铺开
        // 关组即本「常用」卡，行随通知叠加/锁屏显示
        // 通知同组排在其后。键/默认开/接线走
        // buildSubSwitch 通用路。
        // v1037: 改名「同应用折叠」（wei 点定）——
        // 面板改同应用折叠（同应用 ≥2 条即成簇），
        // 键 "burstMerge" 不变、存量开关值不丢；
        // 药丸侧连发合并（30 秒链 ≥3）随此开关一
        // 起开关，与此前一致。
        burstMergeRow = buildSubSwitch(new Feature(
                "burstMerge", "同应用折叠",
                null,
                "", Color.rgb(59, 130, 246), "合", true,
                null));
        card.addView(burstMergeRow);
        card.addView(hairline());
        // v1211 通知重要度排序（默认开、只管面板）。
        card.addView(buildSubSwitch(new Feature(
                "impSort", "重要度排序",
                "面板里重要的通知排前面：突破名单、@你、家人靠前，普通沉底不消失；长按可钉住或纠正",
                "", Color.rgb(59, 130, 246), "序", true,
                null)));
        card.addView(hairline());
        // v835: 下载与安装 / 验证码与隐私——卡内可展开
        // 段（buildFeatureCard 已改成段落形态：行头 +
        // 卡内展开区），内容与接线原样。
        for (int i = 0; i < TOP_FEATURES.length; i++) {
            card.addView(hairline());
            View sec = buildFeatureCard(TOP_FEATURES[i]);
            topCardViews.add(sec);
            card.addView(sec);
        }
        // v1205: 原首页快捷入口两枚迁入常用卡末尾
        // （首页撤销、功能不丢）：时光机直达面板时
        // 光机页、记忆本进记忆本页。
        card.addView(hairline());
        LinearLayout recallRow = flatNavRow("时",
                "时光机", null);
        recallRow.addView(flatChevron());
        recallRow.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        sendPanelOpenBroadcast(true);
                    }
                });
        card.addView(recallRow);
        card.addView(hairline());
        LinearLayout memoryRow = flatNavRow("记",
                "记忆本", null);
        memoryRow.addView(flatChevron());
        memoryRow.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Intent mi = new Intent(
                                MainActivity.this,
                                XinyuEnhActivity.class);
                        mi.putExtra("mode", "memory");
                        startActivity(mi);
                    }
                });
        card.addView(memoryRow);
        return card;
    }

    /** 「提醒」板块——昨日回顾 / 消息提醒（+带内容）。
     * v1253：早报线摘除——「每日早报」开关行与「早报
     * 时间与城市」导航行及卡内编辑区（时间/天气位置/
     * 城市/天气接口）已删；flymebobo_morning 的城市
     * 等 prefs 键保留（恶劣天气与天气链仍在用）。
     * v833: 按预览定稿——一张平白卡发丝线分隔：昨日
     * 回顾、消息提醒、提醒带上内容。
     * v839: 今日心语 / 跟随场景模式两行迁回 AI 管家
     * 卡（wei 令：最后两个移动到 AI），本卡到「提醒
     * 带上内容」为止。
     * v907: wei 定——整卡改成与外观/AI/面板卡片同款
     * 的折叠卡：卡头点按展开/收起、默认收起，卡内 5
     * 行原样不动、不再分组。卡头名（wei 点头）用
     * 「早报与消息提醒」（分组标签仍叫「提醒」），与
     * 「呼吸灯与面板」「AI 管家」的卡头路数一致。 */
    private View buildRemindCard() {
        LinearLayout card = flatCard();
        TextView[] remindChevOut = new TextView[1];
        TextView remindHeadStatus = new TextView(this);
        remindHeadStatus.setText(isOn("voiceAnnounce")
                || isOn("msgRemind") ? "已开启" : "已关");
        LinearLayout head = flatCardHead("早报与消息提醒",
                null,
                remindHeadStatus, remindChevOut);
        card.addView(head);
        final TextView chev = remindChevOut[0];
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(2), dp(16), dp(12));
        body.setVisibility(View.GONE);
        card.addView(body);
        remindBody = body;
        remindChev = chev;
        // v1203: 卡折叠记住状态（uistate 小账）。
        final boolean[] expanded = new boolean[]{
                SettingsUi.foldGet(this, "card_remind", false)};
        body.setTag(expanded);
        body.setVisibility(expanded[0] ? View.VISIBLE
                : View.GONE);
        chev.setRotation(expanded[0] ? -90f : 90f);
        head.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                expanded[0] = !expanded[0];
                body.setVisibility(expanded[0]
                        ? View.VISIBLE : View.GONE);
                setChevronExpanded(chev, expanded[0]);
                SettingsUi.foldPut(MainActivity.this,
                        "card_remind", expanded[0]);
            }
        });
        // v1253：早报线摘除——「早报用 AI 写」行与
        // 早报新闻行早已摘除（v1231/v1233/v1249），
        // 本版摘除每日早报开关行与时间/城市编辑区；
        // 心语联网新鲜事开关本体在心语侧，不受影响。
        // v1249: 「早报用 AI 写」行已删——与管家 ›
        // 心语的 aiCls_morning 串联两道门，合进
        // aiCls_morning（旧值已迁移）；v1253：
        // aiCls_morning 已随心语早报小类一并摘除。
        // v639: 昨日回顾——原在呼吸灯与面板卡里，
        // 随板块重排搬来（v1253：早报块已摘除）。
        View digestRow = buildSubSwitch(new Feature(
                "digestOn", "昨日回顾",
                "单独生成、卡片展示不播报（不进早报素材）",
                "", Color.rgb(37, 99, 235), "顾", true,
                null));
        // v1239: 昨日回顾是 AI 行（AI 写回顾；关了只
        // 剩空卡）。v1253：早报线摘除，每日早报的规
        // 则版播报一并摘除。
        lightAiSubViews.put("digestOn", digestRow);
        body.addView(digestRow);
        searchTargets.put("remindDigest", digestRow);
        body.addView(hairline());
        // v631: 消息提醒两行（原在呼吸灯与面板卡里）。
        // v833: 第二行标题/副文案按预览定稿（键不变）。
        View msgRemindRow = buildSubSwitch(new Feature(
                "msgRemind", "消息提醒",
                null,
                "", Color.rgb(59, 130, 246), "信", true,
                null));
        body.addView(msgRemindRow);
        searchTargets.put("remindMsg", msgRemindRow);
        body.addView(hairline());
        View msgRemindContentRow = buildSubSwitch(new Feature(
                "msgRemindContent", "提醒带上内容",
                "连消息内容一起报；打码的消息永不带",
                "", Color.rgb(59, 130, 246), "文", true,
                "msgRemind"));
        body.addView(msgRemindContentRow);
        searchTargets.put("remindMsgContent",
                msgRemindContentRow);
        body.addView(hairline());
        // v1007: 语音播报在原卡内整合（wei 定：不搬
        // 出本卡）——语音各行自成一个小节，小节内顺
        // 序＝总开关→借道/锁屏→范围七档→试听→音
        // 色→语速→音调；本体各行原位原序、键名/存
        // 储/联动一字不动。
        // v1012: 小节改点击展开组（wei 定：十四行摊
        // 开太长）——v1007 的小节标题行退役，改同页
        // 折叠组口径：组头一行＝「语音播报」标题 +
        // 总开关 + 展开箭头（收起时也能直接拨总开
        // 关），其余十三行全收进 voiceFoldBlock、默
        // 认收起（组头与块在下方总开关 Feature 处装
        // 配）。
        // v991: 语音播报一组（wei 定版）——总开关默
        // 认关；锁屏/借道两行 + 范围七档随总开关联动
        // 置灰（refreshVoiceLinkage）。范围七档与
        // BubbleWindow 的出声节点一一对应（普通到
        // 达/消息提醒/摘要/心语/主动提醒/下载
        // 完成，v1253：早报节点已随早报线摘除）；验证码永不播报是红线、不设开关。
        Feature voiceFeature = new Feature(
                "voiceAnnounce", "语音播报",
                null,
                "开着：下面勾选的节点会出声播报。语音在通道组语音行选免费时先借 Aicy 的云端音色、失败回落付费配置；选付费直走付费；都失败回退手机自带的系统语音。\\n验证码永远不播；打码状态下的通知不念正文。",
                Color.rgb(59, 130, 246), "声", false,
                null);
        // v1012: 折叠组头——标题（14sp 粗，同
        // buildFoldGroupHead 口径）+ 总开关 + 中心旋
        // 转箭头。总开关本体走 buildSwitch 同一构
        // 建（键 voiceAnnounce 的落盘/广播/拨动后
        // refreshVoiceLinkage 与原开关行一字不差），
        // 挂在组头上、收起状态照样可拨；点组头其余
        // 区域（开关自理自己的点击、不冒泡到组头）
        // 切换展开/收起。
        LinearLayout voiceFoldHead = new LinearLayout(this);
        voiceFoldHead.setOrientation(
                LinearLayout.HORIZONTAL);
        voiceFoldHead.setGravity(Gravity.CENTER_VERTICAL);
        voiceFoldHead.setPadding(0, dp(10), 0, dp(10));
        LinearLayout.LayoutParams voiceHeadLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        voiceHeadLp.topMargin = dp(8);
        voiceFoldHead.setLayoutParams(voiceHeadLp);
        TextView voiceFoldTitle = new TextView(this);
        voiceFoldTitle.setText("语音播报");
        voiceFoldTitle.setTextSize(14);
        voiceFoldTitle.setTextColor(L_INK);
        voiceFoldTitle.setTypeface(
                voiceFoldTitle.getTypeface(),
                android.graphics.Typeface.BOLD);
        voiceFoldTitle.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        voiceFoldHead.addView(voiceFoldTitle);
        voiceFoldHeadView = voiceFoldHead;
        View voiceMasterSw = buildSwitch(voiceFeature,
                voiceFoldHead);
        voiceMasterSw.setLayoutParams(
                new LinearLayout.LayoutParams(dp(46), dp(27) /*v1206 A案46x27*/));
        voiceFoldHead.addView(voiceMasterSw);
        voiceFoldChev = buildExpandChevron();
        voiceFoldHead.addView(voiceFoldChev);
        voiceFoldHead.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setVoiceFoldExpanded(
                                !voiceFoldOpen[0]);
                    }
                });
        body.addView(voiceFoldHead);
        searchTargets.put("remindVoice", voiceFoldHead);
        voiceFoldBlock = buildFoldGroupBlock();
        body.addView(voiceFoldBlock);
        // v1152: 「借道优先」开关整行搬家（wei
        // 定）——移到 Ai 卡「AI 通道 › 超级Aicy」
        // 区（与借道连接状态同区，建行处见
        // aiSuperFoldBlock 头部），本组不再留副本；
        // 存储键 voiceBorrow 与行为（voiceChild-
        // Switches 登记、refreshVoiceLinkage 置灰、
        // 默认开）一字不动，纯 UI 搬家。
        voiceFoldBlock.addView(hairline());
        View voiceLockRow = buildSubSwitch(new Feature(
                "voiceLockScreen", "锁屏播报",
                null,
                "", Color.rgb(59, 130, 246), "锁", true,
                "voiceAnnounce"));
        voiceFoldBlock.addView(voiceLockRow);
        searchTargets.put("remindVoiceLock", voiceLockRow);
        voiceFoldBlock.addView(hairline());
        // v1029: 耳机门两行（wei 定版）——开关「只
        // 在戴耳机时播报」默认关，紧贴锁屏播报下方
        // （同属出口条件行）；开关下方「指定耳机」
        // 导航行，开时可点、关时置灰（refreshVoice-
        // HeadphoneLinkage）。判定在 VoiceAnnouncer
        // 漏斗，试听不受此门限制。
        View voiceHpOnlyRow = buildSubSwitch(new Feature(
                "voiceHeadphoneOnly", "仅耳机播报",
                "开着时没戴耳机就不出声；试听照常出声",
                "", Color.rgb(59, 130, 246), "耳", false,
                "voiceAnnounce"));
        voiceFoldBlock.addView(voiceHpOnlyRow);
        searchTargets.put("remindVoiceHeadphone",
                voiceHpOnlyRow);
        // v1143: 到家扬声器与耳机解绑（wei 定
        // 改）——本行是独立家规 voiceHomeSpeaker
        // （存量从 voiceHomeBypass 一次性迁移取
        // 值）：判定在家 → 播报走扬声器，与耳机门
        // 开没开无关；行名「家附近自动开启扬声器
        // 播报」、副文案不提耳机；不再嵌在耳机门
        // 行下、不随耳机门置灰（refreshVoice-
        // HeadphoneLinkage 里的旧联动已摘除），
        // 只随播报总开关的通用置灰（parent=
        // voiceAnnounce 既有口径）。位置仍在播报
        // 折叠组内、耳机门两行之后。
        View voiceHomeBypassRowV = buildSubSwitch(
                new Feature(
                "voiceHomeSpeaker", "我不要社死",
                "在家走扬声器，出门走耳机；没耳机，就不出声。",
                "", Color.rgb(59, 130, 246), "家", true,
                "voiceAnnounce"));
        voiceHomeBypassRow = voiceHomeBypassRowV;
        voiceFoldBlock.addView(voiceHomeBypassRowV);
        searchTargets.put("remindVoiceHomeBypass",
                voiceHomeBypassRowV);
        // v1142: 到家提醒开关行已撤（wei 定：这些
        // 不加开关）——到家提醒只随主动提醒总闸 +
        // 到家破例 + 播报链既有门控走（判定在
        // VoiceAnnouncer.checkHomeArriveRemind），
        // 搜索登记 remindVoiceHomeRemind 随行摘除。
        // v1181: 面板手动开关常驻（wei 令）——开 =
        // 面板底条出口片常驻显示（不论插没插耳
        // 机）；关 = v1179 现行口径（只在插着耳机
        // 时出现）。只管显形：片的点按行为与出口
        // 优先级（手点 > 仅耳机 > 社死 > 系统）一
        // 字不动，消费在 BubbleWindow 建片判定
        // （FeatureFlags.voiceChipAlways）。
        View voiceChipAlwaysRow = buildSubSwitch(
                new Feature(
                "voiceChipAlways", "面板手动开关常驻",
                "面板底条的手动出口片一直显示；关掉后只在插着耳机时显示",
                "", Color.rgb(59, 130, 246), "切", false,
                "voiceAnnounce"));
        voiceFoldBlock.addView(voiceChipAlwaysRow);
        searchTargets.put("remindVoiceChipAlways",
                voiceChipAlwaysRow);
        View voiceHpDeviceRowV =
                buildVoiceHeadphoneDeviceRow();
        voiceFoldBlock.addView(voiceHpDeviceRowV);
        searchTargets.put("remindVoiceHeadphoneDevice",
                voiceHpDeviceRowV);
        // v1096: 验证码播报。v1155: wei 改定——
        // 开关行整行摘除，启停直接跟安全开关走：
        // 安全关（开放）= 验证码与普通通知同等待
        // 遇播报、安全开（防护）= 整条不念；消费
        // 点在 BubbleWindow.speakArrival 与
        // VoiceAnnouncer 只读 safetyMaster。
        // voiceVcodeSpeak 键自此退役。
        voiceFoldBlock.addView(hairline());
        View voiceArrivalRow = buildSubSwitch(new Feature(
                "voiceScopeArrival", "播报普通通知",
                null,
                "", Color.rgb(59, 130, 246), "通", true,
                "voiceAnnounce"));
        voiceFoldBlock.addView(voiceArrivalRow);
        searchTargets.put("remindVoiceArrival",
                voiceArrivalRow);
        // v1256: 三档 chips 盒改在念什么页「普通通知」
        // 组里、点「播报普通通知」行展开（默认收起，
        // 见 assembleSixCategories 的普通通知组）——
        // 这里只建盒、不挂进 voiceFoldBlock（不占声
        // 音页位置）；行副文案仍随档位变
        // （refreshVoiceArrivalSub）。
        voiceDetailChipsBox1256 =
                buildVoiceDetailChipsBox1256();
        searchTargets.put("remindVoiceDetail",
                voiceDetailChipsBox1256);
        voiceFoldBlock.addView(hairline());
        View voiceMsgRow = buildSubSwitch(new Feature(
                "voiceScopeMsg", "播报消息提醒",
                null,
                "", Color.rgb(59, 130, 246), "信", true,
                "voiceAnnounce"));
        voiceFoldBlock.addView(voiceMsgRow);
        searchTargets.put("remindVoiceMsg", voiceMsgRow);
        voiceFoldBlock.addView(hairline());
        // v1249: 播报 AI 摘要/今日心语/主动提醒三
        // 行已自 voiceFoldBlock 撤掉——前两行与
        // voiceCls_* 同路两道门，合进管家 › 心语的
        // voiceCls_summary/chat；播报主动提醒整行
        // 曾挪去管家 › 心语，v1253-voice 随出声开
        // 关搬回声音 › 念什么（见 buildVoiceCls-
        // Cards1254，键已合进 voiceXinyu）。
        // v1253：早报行随早报线摘除，voiceCls_morning 已删。
        View voiceDownloadRow = buildSubSwitch(new Feature(
                "voiceScopeDownload", "播报下载完成",
                null,
                "", Color.rgb(59, 130, 246), "下", true,
                "voiceAnnounce"));
        voiceFoldBlock.addView(voiceDownloadRow);
        searchTargets.put("remindVoiceDownload",
                voiceDownloadRow);
        voiceFoldBlock.addView(hairline());
        // v994: 试听行——点一下先在本进程落一行 tap
        // 痕（导出日志立即可见），再发广播让 SystemUI
        // 侧 VoiceAnnouncer 用当前通道念固定测试句
        // （借道优先开则借道、否则系统 TTS；总开关关
        // 时只在日志里回 blocked）。漏斗全程经中继落
        // NS 日志，方便与真机对账。不登记置灰联动：
        // 总开关关时点了也有日志回执，不装哑。
        LinearLayout voiceTestRow = new LinearLayout(this);
        voiceTestRow.setOrientation(LinearLayout.HORIZONTAL);
        voiceTestRow.setGravity(Gravity.CENTER_VERTICAL);
        voiceTestRow.setPadding(0, dp(11), 0, dp(11));
        voiceTestRow.setLayoutParams(
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout voiceTestTexts = new LinearLayout(this);
        voiceTestTexts.setOrientation(LinearLayout.VERTICAL);
        voiceTestTexts.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        TextView voiceTestTitle = new TextView(this);
        voiceTestTitle.setText("试听");
        voiceTestTitle.setTextSize(15);
        voiceTestTitle.setTextColor(L_INK);
        voiceTestTitle.setTypeface(voiceTestTitle.getTypeface(),
                android.graphics.Typeface.BOLD);
        voiceTestTexts.addView(voiceTestTitle);
        TextView voiceTestSub = new TextView(this);
        voiceTestSub.setText("用现在的通道念一句测试句，需先打开总开关");
        voiceTestSub.setTextSize(12);
        voiceTestSub.setTextColor(L_SUB);
        voiceTestTexts.addView(voiceTestSub);
        voiceTestRow.addView(voiceTestTexts);
        TextView voiceTestGo = new TextView(this);
        voiceTestGo.setText("▶ 试听");
        voiceTestGo.setTextSize(14);
        voiceTestGo.setTextColor(Color.rgb(59, 130, 246));
        voiceTestRow.addView(voiceTestGo);
        voiceTestRow.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        FileLog.i("Voice test tap (settings)");
                        try {
                            Intent it = new Intent(
                                    VoiceAnnouncer
                                            .ACTION_VOICE_TEST);
                            it.setPackage(
                                    "com.android.systemui");
                            sendBroadcast(it);
                        } catch (Throwable ignored) {
                        }
                    }
                });
        voiceFoldBlock.addView(voiceTestRow);
        searchTargets.put("remindVoiceTest", voiceTestRow);
        voiceFoldBlock.addView(hairline());
        // v1151: 音色行整行搬去 Ai 卡「AI 形象」组
        // （wei 定：形象块四件之一）——此处不再构
        // 建、不留副本；行本体 buildVoiceSpeakerRow
        // 与落盘/试听/搜索登记在新落点原样接线。
        // v1153: 语速/音调两行也整行搬去「AI 形象」
        // 组（wei 定，排音色行之下）——此处不再构
        // 建、不留副本；行本体 buildVoiceRateRow /
        // buildVoicePitchRow（v1000）与落盘/镜像/
        // 广播/联动置灰（voiceChildRows 行内自登
        // 记）/搜索登记在新落点原样接线。
        refreshVoiceLinkage();
        // v1062: 信息卡自动入日历（wei 亲点落点：
        // 本卡）——票类信息卡一落卡就自动写系统日
        // 历、带提前提醒，退票/取消自动删事件；判
        // 定与落笔在 NS + InfoCalendar，本地只放开
        // 关与权限提示行。总开关默认开；关了不再
        // 自动写、已写事件不追溯删（退票联动删除
        // 照常）。缺日历权限时写入侧静默跳过，本
        // 行下方留一行提示，不弹窗。
        body.addView(hairline());
        View infoCalRow = buildSubSwitch(new Feature(
                "infoCalAuto", "信息卡自动入日历",
                "火车票、机票等信息卡一认出来就自动写进系统日历、带提前提醒；退票或取消会自动删掉",
                "", Color.rgb(59, 130, 246), "历", true,
                null));
        body.addView(infoCalRow);
        searchTargets.put("remindInfoCal", infoCalRow);
        infoCalPermHint = new TextView(this);
        infoCalPermHint.setText("还没拿到日历权限：去系统设置里给轻气泡打开「日历」权限，不然信息卡写不进日历");
        infoCalPermHint.setTextSize(12.5f);
        infoCalPermHint.setTextColor(
                Color.rgb(180, 83, 9));
        infoCalPermHint.setPadding(0, dp(2), 0, dp(10));
        infoCalPermHint.setLineSpacing(0, 1.3f);
        body.addView(infoCalPermHint);
        refreshInfoCalPermHint();
        // v839: 今日心语 / 跟随场景模式两行迁回 AI
        // 管家卡（wei 令：最后两个移动到 AI）——在
        // buildAiCard 同定义构建、同样登记
        // lightAiSubViews。
        // v895: 通知叠加迁「常用」卡（wei 令）——本
        // 卡到「提醒带上内容」为止。
        return card;
    }

    /** v1062: 日历权限提示行显隐重算——开关开着
     * 且 WRITE_CALENDAR 没拿到才露行；授权了或
     * 开关关了都不占位。构建时与 onResume 各算
     * 一次（去系统设置改完权限回来即翻面）。 */
    private void refreshInfoCalPermHint() {
        if (infoCalPermHint == null) {
            return;
        }
        boolean granted = false;
        try {
            granted = checkSelfPermission(
                    android.Manifest.permission
                            .WRITE_CALENDAR)
                    == android.content.pm.PackageManager
                            .PERMISSION_GRANTED;
        } catch (Throwable ignored) {
        }
        boolean on = prefs == null
                || prefs.getBoolean("infoCalAuto", true);
        infoCalPermHint.setVisibility(!granted && on
                ? View.VISIBLE : View.GONE);
    }

    /** v1000: 语速滑杆行——样式照呼吸周期行（浅色
     *  轨行）：拖动只改数字，松手落盘广播。倍率
     *  0.5–2.0、步进 0.1、默认 1.0；直连按实锤映射
     *  换算 speech_rate，系统 TTS 走 setSpeechRate，
     *  消费侧每次发声现读。 */
    private View buildVoiceRateRow() {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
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
        label.setText("语速");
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
        final float cur = FeatureFlags.parseVoiceRate(
                prefs.getString("voiceRate", "1.0"));
        val.setText(String.format(java.util.Locale.US,
                "%.1f 倍", cur));
        labelRow.addView(val);
        box.addView(labelRow);
        box.addView(sliderRow(cur, 0.5, 2.0, 0.1,
                new SeekShow() {
                    @Override
                    public void show(double v) {
                        val.setText(String.format(
                                java.util.Locale.US,
                                "%.1f 倍", v));
                    }
                },
                new SeekDone() {
                    @Override
                    public void done(double v) {
                        setVoiceRate((float) v);
                    }
                }));
        voiceChildRows.add(box);
        return box;
    }

    /** v1000: 语速落盘：prefs + 备份 + 广播给
     *  SystemUI 即时换值（走 FEATURE_TOGGLE 的
     *  rate extra 通道，同呼吸周期 period 口径）。 */
    private void setVoiceRate(float rate) {
        String s = String.format(java.util.Locale.US,
                "%.1f", rate);
        prefs.edit().putString("voiceRate", s).commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "voiceRate");
        i.putExtra("enabled", true);
        i.putExtra("rate", s);
        sendBroadcast(i);
    }

    /** v1000: 音调滑杆行——样式同语速行。倍率
     *  0.6–1.4、步进 0.2（五档）、默认 1.0；直连按
     *  实锤映射换算 post_process.pitch，系统 TTS
     *  走 setPitch，消费侧每次发声现读。 */
    private View buildVoicePitchRow() {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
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
        label.setText("音调");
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
        final float cur = FeatureFlags.parseVoicePitch(
                prefs.getString("voicePitch", "1.0"));
        val.setText(String.format(java.util.Locale.US,
                "%.1f", cur));
        labelRow.addView(val);
        box.addView(labelRow);
        box.addView(sliderRow(cur, 0.6, 1.4, 0.2,
                new SeekShow() {
                    @Override
                    public void show(double v) {
                        val.setText(String.format(
                                java.util.Locale.US,
                                "%.1f", v));
                    }
                },
                new SeekDone() {
                    @Override
                    public void done(double v) {
                        setVoicePitch((float) v);
                    }
                }));
        voiceChildRows.add(box);
        return box;
    }

    /** v1000: 音调落盘：prefs + 备份 + 广播给
     *  SystemUI 即时换值（FEATURE_TOGGLE 的 pitch
     *  extra 通道）。 */
    private void setVoicePitch(float pitch) {
        String s = String.format(java.util.Locale.US,
                "%.1f", pitch);
        prefs.edit().putString("voicePitch", s).commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "voicePitch");
        i.putExtra("enabled", true);
        i.putExtra("pitch", s);
        sendBroadcast(i);
    }

    /** v1002: 音色单选行——样式同语速/音调行（粗
     *  标签 + 青绿值），点开单选列表（AlertDialog
     *  单选，App 既有弹窗口径）。候选 22 款：微微
     *  与云舟是 Aicy 自家在用的，其余是字节豆包
     *  2.0 公开名单——网关认不认靠试听验：出声即
     *  认、回退系统嗓即不认。选中即落盘广播，
     *  AicyDirectTts 下一条发声现读新音色。 */
    private View buildVoiceSpeakerRow() {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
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
        label.setText("音色");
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
        final String cur = FeatureFlags.parseVoiceSpeaker(
                prefs.getString("voiceSpeaker",
                        FeatureFlags.VOICE_SPEAKER_DEFAULT));
        val.setText(FeatureFlags.voiceSpeakerName(cur));
        voiceSpeakerVal = val;
        labelRow.addView(val);
        labelRow.addView(flatChevron());
        box.addView(labelRow);
        TextView sub = new TextView(this);
        sub.setText("点开选音色，点中即试听验网关认不认");
        sub.setTextSize(12);
        sub.setTextColor(L_SUB);
        sub.setPadding(0, dp(3), 0, 0);
        box.addView(sub);
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this,
                        VoiceSpeakerActivity.class));
            }
        });
        voiceChildRows.add(box);
        return box;
    }

    /** v1029: 指定耳机行——样式同音色行（粗标签 +
     *  青绿值 + 箭头），点开自家风格选择页
     *  （VoiceHeadphoneActivity，已配对蓝牙音频设
     *  备 + 「任何耳机」一项）。当前值 = 指定耳机
     *  名，未指定时显「任何耳机」。置灰不走
     *  voiceChildRows：本行依附两层（语音总开关
     *  AND 耳机开关），由 refreshVoiceHeadphone-
     *  Linkage 单独管（开关关时置灰禁点）。 */
    private View buildVoiceHeadphoneDeviceRow() {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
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
        label.setText("指定耳机");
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
        val.setText("任何耳机");
        voiceHpDeviceVal = val;
        labelRow.addView(val);
        labelRow.addView(flatChevron());
        box.addView(labelRow);
        TextView sub = new TextView(this);
        sub.setText("指定后只有连上这一副耳机才播报；"
                + "「任何耳机」时有线耳机也算");
        sub.setTextSize(12);
        sub.setTextColor(L_SUB);
        sub.setPadding(0, dp(3), 0, 0);
        box.addView(sub);
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this,
                        VoiceHeadphoneActivity.class));
            }
        });
        voiceHpDeviceRow = box;
        refreshVoiceHeadphoneVal();
        refreshVoiceHeadphoneLinkage();
        return box;
    }

    /** v1029: 指定耳机行当前值——prefs 里 addr 为
     *  空显「任何耳机」，否则显存下的耳机名（名空
     *  退显地址）。 */
    private void refreshVoiceHeadphoneVal() {
        if (voiceHpDeviceVal == null || prefs == null) {
            return;
        }
        String addr = prefs.getString(
                "voiceHeadphoneAddr", "");
        String name = prefs.getString(
                "voiceHeadphoneName", "");
        if (addr == null || addr.isEmpty()) {
            voiceHpDeviceVal.setText("任何耳机");
        } else {
            voiceHpDeviceVal.setText(name == null
                    || name.isEmpty() ? addr : name);
        }
    }

    /** v1091: 清播报出口手动选择（设置页拨耳机
     *  门/到家开关任一时调用）——写 prefs + 镜像
     *  + 广播（pos 通道）收敛各进程回自动；手动
     *  未设时整段跳过、不落盘不打日志。收编
     *  v1089 的 clearVoiceHomeSuppress（压制布
     *  尔退役，手动状态只剩 voiceOutletManual
     *  一套）。 */
    private void clearVoiceOutletManual() {
        if (prefs == null) {
            return;
        }
        String cur = prefs.getString(
                "voiceOutletManual", "");
        if (cur == null || cur.isEmpty()) {
            return;
        }
        prefs.edit().putString(
                "voiceOutletManual", "").commit();
        SettingsStore.saveAll(this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "voiceOutletManual");
        i.putExtra("pos", "");
        sendBroadcast(i);
        FileLog.i("Voice outlet manual -> auto"
                + " (settings change)");
    }

    /** v1029: 指定耳机行联动（wei 的规矩）：语音
     *  总开关关、或耳机开关关 → 整行置灰禁点；
     *  两者都开才可点进选择页。refreshVoice-
     *  Linkage 末尾与耳机开关拨动时各调一次。 */
    private void refreshVoiceHeadphoneLinkage() {
        boolean link = prefs != null
                && isOn("voiceAnnounce")
                && isOn("voiceHeadphoneOnly");
        // v1143: 家附近扬声器行已解绑独立——本联
        // 动不再碰它（旧 v1085 两层置灰摘除）。
        if (voiceHpDeviceRow == null || prefs == null) {
            return;
        }
        voiceHpDeviceRow.setAlpha(link ? 1f : 0.45f);
        setViewTreeEnabled(voiceHpDeviceRow, link);
    }

    /** v1011: 普通通知播报详细程度三档 chips（只
     *  报来源/应用名+标题/应用名和内容），样式与
     *  气泡显示 chips 同构（buildRecallTtlChip +
     *  paintAiShowChip 青绿 painter），落盘走音色
     *  同路（prefs + SettingsStore 备份 +
     *  FEATURE_TOGGLE 的 detail extra）。随语音总
     *  开关联动置灰（登记 voiceChildRows）。
     *  v1256: 只剩 chips 盒——组标题「详细程度」
     *  已撤（整页一张卡、组标题改「普通通知」小
     *  字灰色，见 assembleSixCategories 的普通通
     *  知组；组说明同文案也随组走），盒默认收起
     *  （GONE），点「播报普通通知」行展开。 */
    private View buildVoiceDetailChipsBox1256() {
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setPadding(0, dp(2), 0, dp(10));
        LinearLayout.LayoutParams crlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        crlp.topMargin = dp(0);
        chipRow.setLayoutParams(crlp);
        voiceDetailChips.clear();
        chipRow.addView(buildVoiceDetailChip(
                "app", "只报来源"));
        chipRow.addView(buildVoiceDetailChip(
                "title", "应用名+标题"));
        chipRow.addView(buildVoiceDetailChip(
                "full", "应用名和内容"));
        refreshVoiceDetailChips();
        voiceChildRows.add(chipRow);
        chipRow.setVisibility(View.GONE);
        return chipRow;
    }

    private TextView buildVoiceDetailChip(
            final String id, String label) {
        TextView chip = buildRecallTtlChip(label);
        voiceDetailChips.put(id, chip);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setVoiceNormalDetail(id);
            }
        });
        return chip;
    }

    private void refreshVoiceDetailChips() {
        String cur = FeatureFlags.parseVoiceNormalDetail(
                prefs.getString("voiceNormalDetail",
                        "full"));
        for (java.util.Map.Entry<String, TextView> e
                : voiceDetailChips.entrySet()) {
            paintAiShowChip(e.getValue(),
                    e.getKey().equals(cur));
        }
    }

    /** v1011: 详细程度落盘：prefs + 备份 + 广播给
     *  SystemUI 即时换值（FEATURE_TOGGLE 的
     *  detail extra 通道，同音色 speaker 口径）；
     *  chips 与「播报普通通知」副文案当场刷新。 */
    private void setVoiceNormalDetail(String detail) {
        prefs.edit().putString("voiceNormalDetail",
                detail).commit();
        SettingsStore.saveAll(MainActivity.this);
        Intent i = new Intent(
                "com.chenan.flymebobo.FEATURE_TOGGLE");
        i.putExtra("key", "voiceNormalDetail");
        i.putExtra("enabled", true);
        i.putExtra("detail", detail);
        sendBroadcast(i);
        refreshVoiceDetailChips();
        refreshVoiceArrivalSub();
        FileLog.i("Voice normal detail pick -> "
                + detail);
    }

    /** v1011: 「播报普通通知」副文案随档位——照实
     *  写当前档位念什么（app 只报来源、title 念
     *  应用名和标题、full 念应用名和内容）。 */
    private void refreshVoiceArrivalSub() {
        if (voiceArrivalSub == null || prefs == null) {
            return;
        }
        String cur = FeatureFlags.parseVoiceNormalDetail(
                prefs.getString("voiceNormalDetail",
                        "full"));
        if ("app".equals(cur)) {
            voiceArrivalSub.setText(
                    "");
        } else if ("title".equals(cur)) {
            voiceArrivalSub.setText(
                    "");
        } else {
            voiceArrivalSub.setText(
                    "");
        }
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
    /** v1151: 安全开关关 → 关态横幅显形；开 →
     * 隐藏。v1153: 逐项撤掉后只剩横幅与承接注
     * 记两行的显隐（注记 = 承接开放且未被用户
     * 亲手改动过时才显）。 */
    private void refreshSecZoneState() {
        boolean master = isOn("safetyMaster");
        if (secZoneLabel != null) {
            secZoneLabel.setText(master
                    ? "安全 · 防护中" : "安全 · 已开放");
        }
        if (secOffBanner != null) {
            secOffBanner.setVisibility(master
                    ? View.GONE : View.VISIBLE);
        }
        if (secInheritNote != null) {
            boolean inherited = prefs != null
                    && prefs.getBoolean(
                            "safetyOpenInherited", false);
            secInheritNote.setVisibility(!master
                    && inherited
                    ? View.VISIBLE : View.GONE);
        }
    }

    /** v1314：局域网同步与共享一页（我的 › 局域网同步与共享）。一页
     * 两组分开：第一组数据同步（原局域网页全量），第二组配置共享
     * （原 LanSyncActivity 配置共享段 + 通知镜像行）。行直接 sixAdd 到
     * 子页（v1292 教训：只进 buildDataCard
     * 不搬家，子页上看不见）。v1307 的云端同步页已在
     * v1313 整条拿掉。 */
    private void buildSyncPages() {
        buildLanSyncPage();
    }

    private TextView syncSectionLabel(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(L_SUB);
        t.getPaint().setFakeBoldText(true);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        lp.bottomMargin = dp(2);
        t.setLayoutParams(lp);
        return t;
    }

    /** 同步内容计数行（「同步内容」左 + 「n / 4」
     * 右），返回计数 TextView。 */
    private TextView syncContentCountRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = new TextView(this);
        label.setText("同步内容");
        label.setTextSize(13);
        label.setTextColor(L_SUB);
        label.getPaint().setFakeBoldText(true);
        label.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(label);
        TextView count = new TextView(this);
        count.setText("4 / 4");
        count.setTextSize(13);
        count.setTextColor(L_SUB);
        row.addView(count);
        return count;
    }

    /** 从 buildSubSwitch 的 wrap 里摘开关本体
     * （wrap→行→[文字, 开关]）。 */
    private View syncExtractSwitch(View wrap) {
        try {
            ViewGroup w = (ViewGroup) wrap;
            View row = w.getChildAt(0);
            if (row instanceof ViewGroup) {
                ViewGroup r = (ViewGroup) row;
                if (r.getChildCount() >= 2) {
                    return r.getChildAt(1);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** 小 pill（设备行右侧状态、立即同步按钮共
     * 用；teal 底白字的是按钮，浅底 teal 字的是
     * 状态）。 */
    private TextView syncPill(String text, boolean button) {
        TextView p = new TextView(this);
        p.setText(text);
        p.setTextSize(12);
        if (button) {
            p.setTextColor(Color.WHITE);
            p.setBackground(SettingsUi.rounded(
                    Color.rgb(13, 159, 138), dp(16)));
            p.setPadding(dp(14), dp(7), dp(14), dp(7));
        } else {
            p.setTextColor(Color.rgb(13, 159, 138));
            p.setBackground(SettingsUi.rounded(
                    Color.rgb(232, 245, 242), dp(12)));
            p.setPadding(dp(10), dp(4), dp(10), dp(4));
        }
        return p;
    }

    private void buildLanSyncPage() {
        // v1314：第一组「数据同步」组头（与第二组「配置共享」分开）。
        sixAdd("lansync", syncSectionLabel("数据同步"));
        View master = buildSubSwitch(new Feature(
                "lanDataSync", "局域网同步",
                "关着：不同步，数据只留在本机",
                "", Color.rgb(13, 159, 138), "网", false,
                null));
        sixAdd("lansync", master);
        searchTargets.put("lansync", master);
        View way = buildSubSwitch(new Feature(
                "syncLanWayRow", "同步方式",
                "局域网 · 同一 WiFi",
                "同一 WiFi 下自动互相找到：手机、平板连着"
                        + "同一个 WiFi，就自动发现对方、开始同步。\n"
                        + "不配对、不绑定：不用扫码、不用输配对码，"
                        + "也不用把设备绑在一起。\n"
                        + "不走互联网，不用云：不用注册账号、不用填"
                        + " Key，数据只在你家 WiFi 里走。",
                Color.rgb(13, 159, 138), "网", true, null,
                true));
        sixAdd("lansync", syncSectionLabel("同步方式"));
        sixAdd("lansync", way);
        lanContentCount = syncContentCountRow();
        sixAdd("lansync", lanContentCount);
        String[][] kinds = {
                {"syncMemory", "记忆本", null},
                {"syncTodo", "待办", "手机改一条，平板立刻变"},
                {"syncPeople", "按人记事", null},
                {"syncPrefs", "喜好", null},
        };
        for (int i = 0; i < kinds.length; i++) {
            View r = buildSubSwitch(new Feature(
                    kinds[i][0], kinds[i][1], kinds[i][2],
                    "", Color.rgb(13, 159, 138), "同", true,
                    null));
            lanContentSwitches[i] = syncExtractSwitch(r);
            sixAdd("lansync", r);
        }
        sixAdd("lansync", syncSectionLabel("设备"));
        LinearLayout self = flatNavRow("机", "本机（手机）",
                "本机 · 未开启同步");
        lanSelfSub = (TextView) ((ViewGroup)
                self.getChildAt(1)).getChildAt(1);
        lanSelfPill = syncPill("同一 WiFi", false);
        lanSelfPill.setVisibility(View.GONE);
        self.addView(lanSelfPill);
        sixAdd("lansync", self);
        LinearLayout tablet = flatNavRow("板", "平板",
                null);
        ViewGroup tabletTexts = (ViewGroup)
                tablet.getChildAt(1);
        if (tabletTexts.getChildCount() > 1) {
            lanTabletSub = (TextView)
                    tabletTexts.getChildAt(1);
        } else {
            // A-214: 静态副文案已删, 副标题行空建——
            // 在线时 refreshSyncDeviceRows 仍往这里
            // 写对端名, 行本体不能少。
            lanTabletSub = new TextView(this);
            lanTabletSub.setTextSize(12);
            lanTabletSub.setTextColor(L_SUB);
            tabletTexts.addView(lanTabletSub);
        }
        lanTabletPill = syncPill("● 在线", false);
        lanTabletPill.setTextColor(
                Color.rgb(34, 139, 34));
        lanTabletPill.setBackground(SettingsUi.rounded(
                Color.rgb(232, 245, 232), dp(12)));
        lanTabletPill.setVisibility(View.GONE);
        tablet.addView(lanTabletPill);
        lanTabletRow = tablet;
        sixAdd("lansync", tablet);
        sixAdd("lansync", syncSectionLabel("同步"));
        LinearLayout now = new LinearLayout(this);
        now.setOrientation(LinearLayout.HORIZONTAL);
        now.setGravity(Gravity.CENTER_VERTICAL);
        now.setPadding(0, dp(11), 0, dp(11));
        LinearLayout texts = flatTexts("立即同步",
                MultiSync.syncStatusLine(this));
        lanSyncStatus = (TextView) ((ViewGroup) texts)
                .getChildAt(1);
        now.addView(texts);
        TextView btn = syncPill("立即同步", true);
        lanSyncNowBtn = btn;
        btn.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        syncNowFromPage(true);
                    }
                });
        now.addView(btn);
        sixAdd("lansync", now);
        // v1314：第二组「配置共享」——与第一组分开、各管各的。行复用
        // LanSyncActivity 配置共享段的口径（主设备 picker / 同步口令
        // 底部表单 + 清除 / 从设备只读提示），只把载体从 LanSyncActivity
        // 搬进本页；通知镜像行按 2026-12-18 20:52 纠正放本组末尾（不
        // 在第一组）。拨第一组总开关不许动本组，反之亦然（两组开关
        // 各写各的键，联动入口只刷自家行，见 refreshSyncLinkage）。
        sixAdd("lansync", syncSectionLabel("配置共享"));
        LinearLayout prim = flatNavRow("主", "主设备",
                "点选一台已发现的设备作主设备；共享配置（天气源与钥匙）"
                        + "只存主设备一份");
        sharePrimaryValue = new TextView(this);
        sharePrimaryValue.setTextSize(13);
        sharePrimaryValue.setTextColor(
                Color.rgb(13, 159, 138));
        prim.addView(sharePrimaryValue);
        prim.addView(flatChevron());
        prim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickPrimary1314();
            }
        });
        sixAdd("lansync", prim);
        LinearLayout pass = flatNavRow("口", "同步口令",
                "各台设同一串口令，读共享配置与数据服务都要过口令");
        sharePassValue = new TextView(this);
        sharePassValue.setTextSize(13);
        sharePassValue.setTextColor(
                Color.rgb(13, 159, 138));
        pass.addView(sharePassValue);
        pass.addView(flatChevron());
        pass.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editPassphrase1314();
            }
        });
        sixAdd("lansync", pass);
        sixAdd("lansync", shareSharedRow("共", "开关与选项",
                null));
        sixAdd("lansync", shareSharedRow("智", "AI 通道",
                "平板走手机的 AI 通道，自己不用配 Key"));
        sixAdd("lansync", shareSharedRow("天", "天气源",
                null));
        View mirror = buildSubSwitch(new Feature(
                "lanSync", "通知镜像",
                "手机来通知，平板面板里出一行，不弹系统通知",
                "", Color.rgb(13, 159, 138), "镜", false,
                null));
        lanMirrorSwitch = syncExtractSwitch(mirror);
        sixAdd("lansync", mirror);
        TextView shareNote = new TextView(this);
        shareNote.setText("共享段在从设备上只读（要改在主设备上改）；"
                + "主设备离线时，从设备用上次读到的共享配置继续工作。");
        shareNote.setTextSize(12);
        shareNote.setTextColor(L_SUB);
        LinearLayout.LayoutParams snlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        snlp.topMargin = dp(10);
        snlp.bottomMargin = dp(4);
        shareNote.setLayoutParams(snlp);
        sixAdd("lansync", shareNote);
        TextView foot = new TextView(this);
        foot.setText("离开这个 WiFi 就停，回到家连上自动接着"
                + "同步。局域网内同步快，不经过任何第三方服务器。"
                + "断网期间的动作，重连后自动补齐。");
        foot.setTextSize(12);
        foot.setTextColor(L_SUB);
        LinearLayout.LayoutParams flp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = dp(10);
        flp.bottomMargin = dp(4);
        foot.setLayoutParams(flp);
        sixAdd("lansync", foot);
    }

    /** v1313：局域网同步页的联动刷新——总开关
     * 副文案、内容计数、内容开关显态、设备行、同步状态。进子页 /
     * 拨开关 / 回前台三处都走本入口。 */
    private void refreshSyncLinkage() {
        boolean lan = isOn("lanDataSync");
        if (lanMasterSub != null) {
            lanMasterSub.setText(lan
                    ? "开着：只在同一 WiFi 下同步，不走互联网"
                    : "关着：不同步，数据只留在本机");
        }
        int n = MultiSync.contentOnCount(this);
        String count = n + " / 4";
        if (lanContentCount != null) {
            lanContentCount.setText(count);
        }
        String[] keys = {"syncMemory", "syncTodo",
                "syncPeople", "syncPrefs"};
        for (int i = 0; i < keys.length; i++) {
            boolean on = isOn(keys[i]);
            if (lanContentSwitches[i] != null
                    && lanContentSwitches[i]
                            instanceof KaiSwitch) {
                ((KaiSwitch) lanContentSwitches[i])
                        .setOn(on);
            }
        }
        // 设备行：本机 pill 随总开关；平板那行看
        // LanSync 发现。
        refreshSyncDeviceRows(lan);
        String st = MultiSync.syncStatusLine(this);
        if (lanSyncStatus != null) {
            lanSyncStatus.setText(st);
        }
        // v1314：第二组「配置共享」不归第一组总开关管——通知镜像
        // 开关只跟自家 lanSync 键走，主设备/同步口令两行值另刷。
        if (lanMirrorSwitch != null
                && lanMirrorSwitch instanceof KaiSwitch) {
            ((KaiSwitch) lanMirrorSwitch).setOn(isOn("lanSync"));
        }
        refreshShareRows();
    }

    /** v1314：第二组「配置共享」值行刷新——主设备与同步口令的右端
     * 值随当前状态走（进页 / 选完主设备 / 改完口令三处都调）。 */
    private void refreshShareRows() {
        if (sharePrimaryValue != null) {
            sharePrimaryValue.setText(CfgShare.isReader(this)
                    ? "共享自：" + CfgShare.primaryLabel(this)
                    : "本机（自己作主设备）");
        }
        if (sharePassValue != null) {
            sharePassValue.setText(CfgShare.hasPassphrase(this)
                    ? "已设置" : "未设置");
        }
    }

    /** v1314：第二组「共用」展示行（开关与选项 / AI 通道 / 天气源）——
     * 只展示、不设开关、不点开，右端值「共用」。 */
    private LinearLayout shareSharedRow(String glyph,
            String title, String sub) {
        LinearLayout row = flatNavRow(glyph, title, sub);
        TextView v = new TextView(this);
        v.setText("共用");
        v.setTextSize(13);
        v.setTextColor(Color.rgb(13, 159, 138));
        row.addView(v);
        return row;
    }

    /** v1314：主设备选择——底部弹窗（LanSyncActivity.pickPrimary 同
     * 口径：当前主设备标「当前」badge 置顶 + ✓，其余按发现序跟后；
     * 选 self = 本机作主、存空串）。选完只刷本组值行。 */
    private void pickPrimary1314() {
        final List<String[]> rows =
                LanSync.peersForUi(this);
        String prim = CfgShare.primaryDev(this);
        List<SettingsUi.PickItem> curItems =
                new ArrayList<>();
        List<SettingsUi.PickItem> restItems =
                new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            final String[] r = rows.get(i);
            final String mark = cell1314(r, 0);
            boolean self = "self".equals(mark);
            boolean isCur = self
                    ? (prim == null || prim.isEmpty()
                            || prim.equals(
                                    LanSync.myDevId(
                                            this)))
                    : mark.equals(prim);
            String sub = self ? "本机"
                    : ("1".equals(cell1314(r, 2))
                            ? "" : "离线");
            SettingsUi.PickItem item =
                    new SettingsUi.PickItem(
                            cell1314(r, 1), sub,
                            isCur ? "当前" : "", isCur,
                            new Runnable() {
                                @Override
                                public void run() {
                                    CfgShare.setPrimaryDev(
                                            MainActivity.this,
                                            "self".equals(mark)
                                                    ? "" : mark);
                                    refreshShareRows();
                                }
                            });
            if (isCur) {
                curItems.add(item);
            } else {
                restItems.add(item);
            }
        }
        List<SettingsUi.PickItem> items =
                new ArrayList<>(curItems);
        items.addAll(restItems);
        List<SettingsUi.PickSection> secs =
                new ArrayList<>();
        secs.add(new SettingsUi.PickSection("", items));
        SettingsUi.showPicker(this, "选择主设备", null,
                secs, null, null);
    }

    private static String cell1314(String[] r, int i) {
        return r != null && i < r.length && r[i] != null
                ? r[i] : "";
    }

    /** v1314：同步口令——底部表单（LanSyncActivity.editPassphrase
     * 同口径：密码型输入框；已设口令时表单内一颗「清除口令」次钮，
     * 点后即清并刷新本组值行；清空输入框点保存同样是清除）。 */
    private void editPassphrase1314() {
        final android.widget.EditText et =
                SettingsUi.styledInput(this,
                        "各台设备设同一串口令");
        et.setInputType(android.text.InputType
                .TYPE_CLASS_TEXT
                | android.text.InputType
                        .TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams etlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        etlp.topMargin = dp(8);
        content.addView(et, etlp);
        if (CfgShare.hasPassphrase(this)) {
            final TextView clear = SettingsUi.softBtn(
                    this, "清除口令");
            clear.setTextColor(SettingsUi.ROSE);
            clear.setBackground(SettingsUi.rounded(
                    SettingsUi.ROSE_BG, dp(999)));
            LinearLayout.LayoutParams clp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams
                                    .MATCH_PARENT,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            clp.topMargin = dp(10);
            clear.setLayoutParams(clp);
            clear.setPadding(0, dp(10), 0, dp(10));
            clear.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            CfgShare.setPassphrase(
                                    MainActivity.this,
                                    "");
                            et.setText("");
                            clear.setText("已清除");
                            clear.setEnabled(false);
                            refreshShareRows();
                            android.widget.Toast.makeText(
                                    MainActivity.this,
                                    "口令已清除",
                                    android.widget.Toast
                                            .LENGTH_SHORT)
                                    .show();
                        }
                    });
            content.addView(clear);
        }
        SettingsUi.showForm(this, "同步口令",
                "各台设备设同一串口令，读共享配置"
                        + "与数据服务都要过口令",
                content, "保存",
                new Runnable() {
                    @Override
                    public void run() {
                        CfgShare.setPassphrase(
                                MainActivity.this,
                                et.getText().toString()
                                        .trim());
                        refreshShareRows();
                    }
                });
    }

    private void refreshSyncDeviceRows(boolean lan) {
        if (lanSelfSub != null) {
            lanSelfSub.setText(lan
                    ? "本机 · 已连接" : "本机 · 未开启同步");
        }
        if (lanSelfPill != null) {
            lanSelfPill.setVisibility(lan
                    ? View.VISIBLE : View.GONE);
        }
        if (lanTabletRow != null) {
            lanTabletRow.setAlpha(lan ? 1f : 0.45f);
            lanTabletRow.setEnabled(lan);
        }
        if (lanTabletSub != null) {
            if (!lan) {
                lanTabletSub.setText("");
                if (lanTabletPill != null) {
                    lanTabletPill.setVisibility(View.GONE);
                }
            } else {
                String peerName = null;
                try {
                    for (String[] row : LanSync
                            .peersForUi(this)) {
                        if ("self".equals(row[0])) {
                            continue;
                        }
                        if ("1".equals(row[2])) {
                            peerName = row[1];
                            break;
                        }
                    }
                } catch (Throwable ignored) {
                }
                if (peerName != null) {
                    lanTabletSub.setText(peerName
                            + " · 在线，同一 WiFi 下已发现 / "
                            + "同步来的内容会标它的机型名，本机不标");
                    if (lanTabletPill != null) {
                        lanTabletPill.setVisibility(
                                View.VISIBLE);
                    }
                } else {
                    lanTabletSub.setText(
                            "同一 WiFi 下暂未发现其他设备");
                    if (lanTabletPill != null) {
                        lanTabletPill.setVisibility(
                                View.GONE);
                    }
                }
            }
        }
    }

    /** v1313：局域网同步总开关拨动后的副作用。开：
     * 局域网那路先给 NS 发广播启传输；跑一次同步（结果弹 toast，内容全关
     * 时只弹提示、不跑）。关：只停同步，本地数
     * 据不动（预览定版）。 */
    private void onSyncMasterToggled(String key,
            boolean now) {
        refreshSyncLinkage();
        if ("lanDataSync".equals(key)) {
            try {
                Intent it = new Intent(
                        NotificationService
                                .ACTION_LANSYNC_TOGGLE);
                it.setPackage(getPackageName());
                it.putExtra("on", now);
                sendBroadcast(it);
            } catch (Throwable ignored) {
            }
        }
        if (!now) {
            Toast.makeText(this,
                    "已关闭 · 本地数据不受影响",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (MultiSync.contentOnCount(this) == 0) {
            Toast.makeText(this,
                    "已开启，但四项内容都关着，不会同步东西",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this,
                "已开启 · 同一 WiFi 下自动发现",
                Toast.LENGTH_SHORT).show();
        syncNowFromPage(false);
    }

    /** v1307：立即同步（旧预览行为 + 新预览验
     * 点）。总开关关着点它弹提示；开着跑一次，
     * 按钮变「同步中…」置灰，完事恢复、状态行
     * 刷新、结果弹 toast（主开关刚开那次不弹成
     * 功 toast，免得和「已开启」那句重了）。 */
    private void syncNowFromPage(final boolean toastOnOk) {
        final boolean masterOn = isOn("lanDataSync");
        if (!masterOn) {
            Toast.makeText(this,
                    "先打开上面的局域网同步总开关",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        final TextView btn = lanSyncNowBtn;
        final TextView status = lanSyncStatus;
        if (btn != null) {
            btn.setText("同步中…");
            btn.setEnabled(false);
            btn.setAlpha(0.5f);
        }
        if (status != null) {
            status.setText("正在同步…");
        }
        MultiSync.syncNow(this,
                new MultiSync.SyncCallback() {
                    @Override
                    public void onOk(final String summary) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (btn != null) {
                                    btn.setText("立即同步");
                                    btn.setEnabled(true);
                                    btn.setAlpha(1f);
                                }
                                refreshSyncLinkage();
                                if (toastOnOk) {
                                    Toast.makeText(
                                            MainActivity.this,
                                            summary,
                                            Toast.LENGTH_SHORT)
                                            .show();
                                }
                            }
                        });
                    }

                    @Override
                    public void onError(final String why) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (btn != null) {
                                    btn.setText("立即同步");
                                    btn.setEnabled(true);
                                    btn.setAlpha(1f);
                                }
                                refreshSyncLinkage();
                                Toast.makeText(
                                        MainActivity.this,
                                        why,
                                        Toast.LENGTH_SHORT)
                                        .show();
                            }
                        });
                    }
                });
    }

    private View buildDataCard() {
        LinearLayout card = flatCard();
        card.setPadding(dp(16), dp(6), dp(16), dp(6));
        // v1151: 安全区（wei 定，预览定稿）——本卡
        // 卡首第一块，既有六行在它下面原样保留。
        // v1153: wei 改定，九项逐项全部撤掉、叠成
        // 一个安全开关：一级显形——安全开（默认）
        // = 防护状态，九类敏感能力整体锁定（功能
        // 页不显形、消费点不放行）；安全关 = 先过
        // 10 秒风险告知（总闸定稿文案）、确认后整
        // 体开放、全显形可用；关→开恢复防护不弹
        // 告知。功能页各开关自己的日常口径不变。
        // v1184: wei 定版——安全开关只摘「AI 素
        // 材外送」一类（九类变八类），本区文案除
        // 关态横幅的类数外逐字不动。
        TextView secLabel = new TextView(this);
        secLabel.setText("安全");
        secLabel.setTextSize(14.5f);
        secLabel.setTextColor(L_INK);
        secZoneLabel = secLabel;
        secLabel.getPaint().setFakeBoldText(true);
        LinearLayout.LayoutParams secLabelLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        secLabelLp.topMargin = dp(10);
        secLabelLp.bottomMargin = dp(2);
        secLabel.setLayoutParams(secLabelLp);
        card.addView(secLabel);
        View safetyMasterRow = buildSubSwitch(new Feature(
                "safetyMaster", "安全开关",
                "防护总开关：开着，敏感能力整体锁定；关掉，全功能开放",
                "", Color.rgb(220, 38, 38), "盾", true,
                null));
        card.addView(safetyMasterRow);
        searchTargets.put("safetymaster", safetyMasterRow);
        // 关态横幅（防护开时隐藏）。
        TextView secBanner = new TextView(this);
        secBanner.setText("安全已关、全功能开放——八类敏感能力整体开放，功能页对应开关全部出现。");
        secBanner.setTextSize(12.5f);
        secBanner.setTextColor(Color.rgb(154, 92, 13));
        secBanner.setBackground(SettingsUi.rounded(
                SettingsUi.AMBER_BG, dp(12)));
        secBanner.setPadding(dp(12), dp(10), dp(12),
                dp(10));
        LinearLayout.LayoutParams secBannerLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        secBannerLp.topMargin = dp(4);
        secBannerLp.bottomMargin = dp(2);
        secBanner.setLayoutParams(secBannerLp);
        secOffBanner = secBanner;
        card.addView(secBanner);
        TextView secNote = new TextView(this);
        secNote.setText("面板、播报、本地整理照常工作。");
        secNote.setTextSize(12);
        secNote.setTextColor(L_SUB);
        LinearLayout.LayoutParams secNoteLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        secNoteLp.topMargin = dp(8);
        secNoteLp.bottomMargin = dp(4);
        secNote.setLayoutParams(secNoteLp);
        card.addView(secNote);
        // v1288: 学习与隐私搬进「我的 › 数据·安全·
        // 关于 › 安全」——顶栏三分段全撤后，学习
        // 与隐私只从这里进（直达 XinyuEnhActivity
        // learn 页）。
        card.addView(hairline());
        LinearLayout learnRow = flatNavRow("学", "学习与隐私",
                "它怎么学，你说了算");
        learnRow.addView(flatChevron());
        learnRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                android.content.Intent it =
                        new android.content.Intent(
                                MainActivity.this,
                                XinyuEnhActivity.class);
                it.putExtra("mode", "learn");
                startActivity(it);
            }
        });
        card.addView(learnRow);
        searchTargets.put("learnprivacy", learnRow);
        refreshSecZoneState();
        card.addView(hairline());
        // 导出配置（本地文件，系统文件选择器存出）。
        LinearLayout exportRow = flatNavRow("出", "导出配置",
                "逐项勾选，敏感段默认不勾");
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
        LinearLayout importRow = flatNavRow("入", "导入配置",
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
        LinearLayout row = flatNavRow("更", "检查更新",
                null);
        TextView ver = new TextView(this);
        ver.setText("v" + appVersionName());
        ver.setTextSize(13);
        ver.setTextColor(L_SUB);
        row.addView(ver);
        row.addView(flatChevron());
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkForUpdate(true);
            }
        });
        card.addView(row);
        searchTargets.put("update", row);
        card.addView(hairline());
        // v1019: 功耗统计入口（v1014 定版恢复）——
        // 模块自记活动量 + 估算耗电页。
        LinearLayout powerRow = flatNavRow("电", "耗电统计",
                null);
        powerRow.addView(flatChevron());
        powerRow.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(
                                MainActivity.this,
                                PowerStatsActivity.class));
                    }
                });
        card.addView(powerRow);
        searchTargets.put("powerstats", powerRow);
        card.addView(hairline());
        // 关于轻气泡（点开页脚同款信息：仓库/酷安/咖啡/GPL）。
        LinearLayout aboutRow = flatNavRow("星", "关于轻气泡",
                null);
        aboutRow.addView(flatChevron());
        aboutRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAboutDialog();
            }
        });
        card.addView(aboutRow);
        card.addView(hairline());
        // v1318: 记忆本页重设计——口径说明与清空记忆本
        // 从列表页撤到这里（预览 ji-yi-ben-zheng-ti-
        // zhong-she-ji-yu-lan 改后）。
        LinearLayout aboutMemRow = flatNavRow("记", "关于记忆本",
                "口径：条目永不按时间过期");
        aboutMemRow.addView(flatChevron());
        aboutMemRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new android.app.AlertDialog
                        .Builder(MainActivity.this)
                        .setTitle("关于记忆本")
                        .setMessage("口径不变：条目永不按时间过期、永不按条数淘汰。去向只有三种——你手动删、矫正替换、你手动教/改。删掉的不会再学回来。")
                        .setPositiveButton("知道了", null)
                        .show();
            }
        });
        card.addView(aboutMemRow);
        searchTargets.put("aboutmemory", aboutMemRow);
        card.addView(hairline());
        LinearLayout clearMemRow = flatNavRow("清", "清空记忆本",
                "记下的事全部删掉，删了找不回来");
        clearMemRow.addView(flatChevron());
        clearMemRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new android.app.AlertDialog
                        .Builder(MainActivity.this)
                        .setTitle("清空记忆本")
                        .setMessage("记下的事会全部删掉，删了找不回来。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("清空",
                                new android.content
                                        .DialogInterface
                                        .OnClickListener() {
                                            @Override
                                            public void onClick(
                                                    android.content
                                                            .DialogInterface d,
                                                    int w) {
                                                AiMemory.save(
                                                        MainActivity.this,
                                                        AiMemory.empty());
                                                Toast.makeText(
                                                        MainActivity.this,
                                                        "已清空",
                                                        Toast.LENGTH_SHORT)
                                                        .show();
                                            }
                                        }).show();
            }
        });
        card.addView(clearMemRow);
        searchTargets.put("clearmemory", clearMemRow);
        card.addView(hairline());
        // v1125: 原「节日皮肤收藏」入口行整段摘除——
        // 皮肤选择已统一进设置页「皮肤」一行（皮肤页
        // 内含通用皮肤/节日皮肤/节气皮肤三组），不再有
        // 分散的收藏入口。
        // v1314：原 v1081「面板同步入口」配置共享导航行整段摘除——
        // 配置共享已并进「我的 › 局域网同步与共享」页第二组（见
        // buildLanSyncPage），总览卡里不再留第二个配置共享入口；
        // LanSyncActivity 本体不动（同步方向/设备列表仍在那页）。
        // v1167: 到家判定测试区（wei 定）——本
        // 批测试开关单独成区叠在本卡末尾：到家
        // 播报冷却、判定总开关、四组证据开关、
        // 4 取 2 开关，默认全开 = 现行行为；外
        // 加家/工作手动登记成果只读行（与记忆
        // 本位置组同源同值，纯展示，登记动作
        // 仍在记忆本原处）。
        card.addView(hairline());
        // v1168: wei 定——本区改折叠组（沿本页折
        // 叠组口径：组头＋箭头、默认收起、展开态
        // 不落盘；组头点按与搜索跳转 expandCard
        // "testfold" 共用 setTestFoldExpanded）。
        TextView[] testFoldChevOut = new TextView[1];
        card.addView(buildFoldGroupHead("到家判定测试",
                testFoldChevOut,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setTestFoldExpanded(
                                !testFoldOpen[0]);
                    }
                }));
        testFoldChev = testFoldChevOut[0];
        testFoldBlock = buildFoldGroupBlock();
        card.addView(testFoldBlock);
        // v1193: 本组七个开关行 release 味整组不
        // 渲染（wei 15:43 定：正式版删除测试开
        // 关、判定恒全启用，引擎侧短路在 Test-
        // FlagsFile.refresh）；selfuse 原样。组
        // 内的现算读数行（snap 各行 / 登记行 /
        // 小结行）属显示非开关，release 保留——
        // snap 行原挂在对应开关行下，开关行不在
        // 时改直挂组内（见各 ev 行处）。
        View homeCoolRow = null;
        if (!FeatureFlags.RELEASE_FLAVOR) {
            homeCoolRow = buildSubSwitch(new Feature(
                    "voiceHomeRemindCooldown",
                    "到家提醒冷却",
                    "测试用：开＝两次到家提醒至少隔 2 小时；关＝每次到家都报",
                    "", Color.rgb(59, 130, 246), "冷", true,
                    null));
            testFoldBlock.addView(homeCoolRow);
            searchTargets.put("testhomecool", homeCoolRow);
        }
        View verdictMasterRow = null;
        if (!FeatureFlags.RELEASE_FLAVOR) {
            verdictMasterRow = buildSubSwitch(
                    new Feature(
                    "verdictEnabled", "判定总开关",
                    "测试用：关＝在家判定一律判不确定，出口、播报门、到家提醒都按不确定口径走",
                    "", Color.rgb(59, 130, 246), "判", true,
                    null));
            testFoldBlock.addView(verdictMasterRow);
            searchTargets.put("testverdict",
                    verdictMasterRow);
        }
        View evGpsRow = null;
        if (!FeatureFlags.RELEASE_FLAVOR) {
            evGpsRow = buildSubSwitch(new Feature(
                    "verdictEvGps", "判定证据 · 坐标",
                    "测试用：关＝坐标组不取数、不投票；关后不会再判确信出门",
                    "", Color.rgb(59, 130, 246), "标", true,
                    null));
            testFoldBlock.addView(evGpsRow);
            searchTargets.put("testevgps", evGpsRow);
        }
        // v1167: 本组「最近判定」读数行（挂
        // 在开关行下，随页面打开刷新）。
        // v1193: release 无开关行时读数行直挂
        // 组内（显示保留，见组头注）。
        snapGpsLine = snapReadoutView();
        if (evGpsRow != null) {
            ((ViewGroup) evGpsRow).addView(snapGpsLine);
        } else {
            testFoldBlock.addView(snapGpsLine);
        }
        View evWifiRow = null;
        if (!FeatureFlags.RELEASE_FLAVOR) {
            evWifiRow = buildSubSwitch(new Feature(
                    "verdictEvWifi", "判定证据 · WiFi",
                    "测试用：关＝WiFi 组不取数、不投票，连着家里 WiFi 的铁证也随之关闭",
                    "", Color.rgb(59, 130, 246), "讯", true,
                    null));
            testFoldBlock.addView(evWifiRow);
            searchTargets.put("testevwifi", evWifiRow);
        }
        snapWifiLine = snapReadoutView();
        if (evWifiRow != null) {
            ((ViewGroup) evWifiRow).addView(snapWifiLine);
        } else {
            testFoldBlock.addView(snapWifiLine);
        }
        View evCellRow = null;
        if (!FeatureFlags.RELEASE_FLAVOR) {
            evCellRow = buildSubSwitch(new Feature(
                    "verdictEvCell", "判定证据 · 基站",
                    "测试用：关＝基站组不取数、不投票",
                    "", Color.rgb(59, 130, 246), "塔", true,
                    null));
            testFoldBlock.addView(evCellRow);
            searchTargets.put("testevcell", evCellRow);
        }
        snapCellLine = snapReadoutView();
        if (evCellRow != null) {
            ((ViewGroup) evCellRow).addView(snapCellLine);
        } else {
            testFoldBlock.addView(snapCellLine);
        }
        View evBtRow = null;
        if (!FeatureFlags.RELEASE_FLAVOR) {
            evBtRow = buildSubSwitch(new Feature(
                    "verdictEvBt", "判定证据 · 蓝牙",
                    "测试用：关＝蓝牙组不取数、不投票",
                    "", Color.rgb(59, 130, 246), "牙", true,
                    null));
            testFoldBlock.addView(evBtRow);
            searchTargets.put("testevbt", evBtRow);
        }
        snapBtLine = snapReadoutView();
        if (evBtRow != null) {
            ((ViewGroup) evBtRow).addView(snapBtLine);
        } else {
            testFoldBlock.addView(snapBtLine);
        }
        View quorumRow = null;
        if (!FeatureFlags.RELEASE_FLAVOR) {
            quorumRow = buildSubSwitch(new Feature(
                    "verdictQuorum2of4", "4 取 2 判定",
                    "测试用：开＝四组中两组同向才定在家；关＝任一组赞成即定在家（1 取 1）",
                    "", Color.rgb(59, 130, 246), "取", true,
                    null));
            testFoldBlock.addView(quorumRow);
            searchTargets.put("testquorum", quorumRow);
        }
        // 手动登记成果只读行（家/工作各一，建
        // 卡时现算、回前台在 onResume 刷新）。
        manRegHomeLine = new TextView(this);
        manRegHomeLine.setTextSize(12);
        manRegHomeLine.setTextColor(L_SUB);
        LinearLayout.LayoutParams manRegLp1 =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        manRegLp1.topMargin = dp(8);
        manRegHomeLine.setLayoutParams(manRegLp1);
        testFoldBlock.addView(manRegHomeLine);
        manRegWorkLine = new TextView(this);
        manRegWorkLine.setTextSize(12);
        manRegWorkLine.setTextColor(L_SUB);
        LinearLayout.LayoutParams manRegLp2 =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        manRegLp2.topMargin = dp(2);
        manRegLp2.bottomMargin = dp(4);
        manRegWorkLine.setLayoutParams(manRegLp2);
        testFoldBlock.addView(manRegWorkLine);
        // v1167: 区块末尾小结行——最近一条播
        // 报的判定结论 + 最终出口 + why。
        snapSummaryLine = new TextView(this);
        snapSummaryLine.setTextSize(12);
        snapSummaryLine.setTextColor(L_SUB);
        LinearLayout.LayoutParams snapSumLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        snapSumLp.topMargin = dp(2);
        snapSumLp.bottomMargin = dp(6);
        snapSummaryLine.setLayoutParams(snapSumLp);
        testFoldBlock.addView(snapSummaryLine);
        // v1173: 「立即测试到家提醒」按钮（wei
        // 点准）——小结行下方一行可点行：不经
        // 判定边沿，直接走 VoiceAnnouncer 的
        // 到家提醒交付段（跳过边沿与冷却、其
        // 余闸门真判，出口与文案按当前状态现
        // 算）；结果看播报与日志（回执带
        // via=test-button）。交付含出口判定
        // 的跨进程现算，放后台线程跑、不堵 UI。
        // v1193: release 味不渲染到家提醒测试行
        // （wei 15:40 定：正式版摘入口行，测试通
        // 道本体保留、selfuse 还要用）；selfuse
        // 原样。
        if (!FeatureFlags.RELEASE_FLAVOR) {
        LinearLayout testRemindRow =
                new LinearLayout(this);
        testRemindRow.setOrientation(
                LinearLayout.HORIZONTAL);
        testRemindRow.setGravity(
                Gravity.CENTER_VERTICAL);
        testRemindRow.setPadding(0, dp(10), 0,
                dp(12));
        LinearLayout testRemindTexts =
                new LinearLayout(this);
        testRemindTexts.setOrientation(
                LinearLayout.VERTICAL);
        testRemindTexts.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams
                                .WRAP_CONTENT, 1f));
        TextView testRemindTitle =
                new TextView(this);
        testRemindTitle.setText("立即测试到家提醒");
        testRemindTitle.setTextSize(14.5f);
        testRemindTitle.setTextColor(L_INK);
        testRemindTexts.addView(testRemindTitle);
        TextView testRemindSub =
                new TextView(this);
        testRemindSub.setText("测试用：跳过判定边沿"
                + "与冷却，其余闸门照常真判；出口与"
                + "文案按当前状态现算");
        testRemindSub.setTextSize(12);
        testRemindSub.setTextColor(L_SUB);
        testRemindTexts.addView(testRemindSub);
        testRemindRow.addView(testRemindTexts);
        testRemindRow.addView(flatChevron());
        testRemindRow.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Toast.makeText(
                                MainActivity.this,
                                "已触发测试到家提醒",
                                Toast.LENGTH_SHORT)
                                .show();
                        // v1178: 纳入发声测试反馈规范
                        // ——反馈行先置等待、结果回来
                        // 覆盖。
                        TextView homeFb =
                                voiceTestFbLines.get(
                                        "home");
                        if (homeFb != null) {
                            homeFb.setText(
                                    "已触发，等待结果…");
                        }
                        // v1174: 只发广播、由 SystemUI
                        // 侧交付（播报一个道）——App
                        // 进程本地直调出声拿不到借道
                        // 令牌（推送按包名只投
                        // SystemUI），v1173 直调版真
                        // 机条条 no-token。
                        try {
                            android.content.Intent it =
                                    new android.content
                                            .Intent(
                                            VoiceAnnouncer
                                                    .ACTION_HOME_REMIND_TEST);
                            it.setPackage(
                                    "com.android.systemui");
                            // v1178: 带 tag——交付结果
                            // 回本行下反馈行。
                            it.putExtra("tag", "home");
                            // v1260: 诊断测试开关 extra
                            // （解除拦截/关闭去重）随测
                            // 试广播透传到 SystemUI 侧。
                            putDiagTestExtras(it);
                            sendBroadcast(it);
                        } catch (Throwable ignored) {
                        }
                    }
                });
        testFoldBlock.addView(testRemindRow);
        // v1239: 到家提醒测试行是 AI 行（现编句真生成）。
        lightAiSubViews.put("voicetest_home",
                testRemindRow);
        // v1178: 到家提醒测试的反馈行（与发声测
        // 试组同规范：只记最近一次、覆盖写）。
        testFoldBlock.addView(voiceTestFbView("home"));
        }
        // v1178: 发声测试折叠组（wei 定：全发声
        // 通道都要有测试按钮 + 反馈行）——与判定
        // 测试组同卡紧邻、同折叠口径（组头＋箭头、
        // 默认收起、展开态不落盘）。每钮只跳过本
        // 通道的触发条件（时机/边沿/场景/素材生
        // 成），其余闸门、出口、腿序、文案生成全
        // 走本通道自己的链；不出声在钮下反馈行写
        // 明卡点、出声写明腿与出口（只记最近一
        // 次、覆盖写）。通道清单对审计报告
        // 《发声通道全盘检查》25 条表。
        card.addView(hairline());
        TextView[] voiceTestFoldChevOut =
                new TextView[1];
        card.addView(buildFoldGroupHead("发声测试",
                voiceTestFoldChevOut,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setVoiceTestFoldExpanded(
                                !voiceTestFoldOpen);
                    }
                }));
        voiceTestFoldChev = voiceTestFoldChevOut[0];
        voiceTestFoldBlock = buildFoldGroupBlock();
        card.addView(voiceTestFoldBlock);
        voiceTestFoldBlock.addView(buildVoiceTestRow(
                "arrival", "通知播报测试",
                "造一条普通通知走通知播报全链；验"
                        + "证码播报无独立通道、与本项"
                        + "同链",
                new Runnable() {
                    @Override
                    public void run() {
                        sendChannelTest("arrival");
                    }
                }));
        voiceTestFoldBlock.addView(buildVoiceTestRow(
                "merged", "到达合并播报测试",
                null,
                new Runnable() {
                    @Override
                    public void run() {
                        sendChannelTest("merged");
                    }
                }));
        voiceTestFoldBlock.addView(buildVoiceTestRow(
                "msg", "消息提醒测试",
                null,
                new Runnable() {
                    @Override
                    public void run() {
                        sendChannelTest("msg");
                    }
                }));
        voiceTestFoldBlock.addView(buildVoiceTestRow(
                "summary", "摘要播报测试",
                "样例摘要句直入摘要发声口（跳过 AI"
                        + " 生成与采用判定）",
                new Runnable() {
                    @Override
                    public void run() {
                        sendChannelTest("summary");
                    }
                }));
        voiceTestFoldBlock.addView(buildVoiceTestRow(
                "today", "今日心语测试",
                null,
                new Runnable() {
                    @Override
                    public void run() {
                        sendTodayLineTest();
                    }
                }));
        voiceTestFoldBlock.addView(buildVoiceTestRow(
                "xinyu", "立即测试心语",
                "跳过巡检时机，心语真生成真开口；"
                        + "没话说会如实回",
                new Runnable() {
                    @Override
                    public void run() {
                        sendXinyuTest();
                    }
                }));
        voiceTestFoldBlock.addView(buildVoiceTestRow(
                "scene", "心语场景播报测试",
                "恶劣天气类场景句走场景出声口（跳"
                        + "过场景素材生成）",
                new Runnable() {
                    @Override
                    public void run() {
                        sendChannelTest("scene");
                    }
                }));
        voiceTestFoldBlock.addView(buildVoiceTestRow(
                "digest", "昨日回顾测试",
                "点一下现生成一句，落账不播报；只回成功/失败",
                new Runnable() {
                    @Override
                    public void run() {
                        sendDigestTest();
                    }
                }));
        voiceTestFoldBlock.addView(buildVoiceTestRow(
                "todo", "待办链路测试",
                "模拟一条待办通知走本地识别链路，看面"
                        + "板是不是马上挂上；再模拟 AI 确认"
                        + "通过留着、确认不是撤下来",
                new Runnable() {
                    @Override
                    public void run() {
                        sendChannelTest("todo");
                    }
                }));
        voiceTestFoldBlock.addView(buildVoiceTestRow(
                "download", "下载完成播报测试",
                null,
                new Runnable() {
                    @Override
                    public void run() {
                        sendChannelTest("download");
                    }
                }));
        voiceTestFoldBlock.addView(buildVoiceTestRow(
                "callerid", "陌生来电播报测试",
                "样例黄页句走来电播报口（跳过号码"
                        + "查询本身）",
                new Runnable() {
                    @Override
                    public void run() {
                        sendChannelTest("callerid");
                    }
                }));
        voiceTestFoldBlock.addView(buildVoiceTestRow(
                "borrowtest", "借道试听测试",
                null,
                new Runnable() {
                    @Override
                    public void run() {
                        sendChannelTest("borrowtest");
                    }
                }));
        voiceTestFoldBlock.addView(buildVoiceTestRow(
                "ownkeytest", "自带 Key 试听测试",
                null,
                new Runnable() {
                    @Override
                    public void run() {
                        sendChannelTest("ownkeytest");
                    }
                }));
        // v1193: release 味不渲染主设备委托回放
        // 测试与原通知音效测试两行（wei 15:40
        // 定：摘入口行，sendChannelTest 的
        // primary/origsound 通道本体保留）；
        // selfuse 原样。
        if (!FeatureFlags.RELEASE_FLAVOR) {
            voiceTestFoldBlock.addView(buildVoiceTestRow(
                    "primary", "主设备委托回放测试",
                    "先试主设备委托合成回放，不通回落"
                            + "本机腿序",
                    new Runnable() {
                        @Override
                        public void run() {
                            sendChannelTest("primary");
                        }
                    }));
            voiceTestFoldBlock.addView(buildVoiceTestRow(
                    "origsound", "原通知音效测试",
                    null,
                    new Runnable() {
                        @Override
                        public void run() {
                            sendChannelTest("origsound");
                        }
                    }));
        }
        // v1178: 审计已证不出声的两条不设按钮，
        // 灰字注明（另附同口径的两条事实）。
        TextView voiceTestNote = new TextView(this);
        voiceTestNote.setText("昨日回顾、借道异常提醒"
                + "本身不出声，无测试项；下班提醒只闪"
                + "不语音、主设备抓取合成只合成不出声，"
                + "同样无测试项。");
        voiceTestNote.setTextSize(12);
        voiceTestNote.setTextColor(L_SUB);
        voiceTestNote.setPadding(0, dp(6), 0, dp(8));
        voiceTestFoldBlock.addView(voiceTestNote);
        // v1260: 触发检测（测试）组（wei 2026-12-15
        // 02:29 定、02:30 纠正落点到诊断页）：测试版
        // 才有，正式版整组不渲染（组名带「测试」、
        // 代码走 RELEASE_FLAVOR 守卫，发版整组摘
        // 掉）。10 条每条一行：学到的触发值（没有
        // 就「还没学到」）、上次检测时间与结果、
        // 「立即检测」钮（判断通过就真生成、真开口
        // 说；手动点按不计节流，安静时段不拦）。
        // 旁边两个测试开关作用于诊断页里全部的测
        // 试/检测动作（10 条立即检测＋页里现有的功
        // 能测试），正常后台触发不受影响。
        if (!FeatureFlags.RELEASE_FLAVOR) {
            card.addView(hairline());
            TextView[] trigTestFoldChevOut =
                    new TextView[1];
            LinearLayout trigTestFoldHead =
                    buildFoldGroupHead("触发检测（测试）",
                            trigTestFoldChevOut,
                            new View.OnClickListener() {
                                @Override
                                public void onClick(View v) {
                                    setTrigTestFoldExpanded(
                                            !trigTestFoldOpen[0]);
                                }
                            });
            trigTestChev = trigTestFoldChevOut[0];
            card.addView(trigTestFoldHead);
            searchTargets.put("trigtest",
                    trigTestFoldHead);
            trigTestFoldBlock = buildFoldGroupBlock();
            card.addView(trigTestFoldBlock);
            for (String scene : XinyuCls.NEW_IDS) {
                trigTestFoldBlock.addView(
                        buildTrigTestRow(scene));
            }
            trigTestFoldBlock.addView(buildDiagTestSwitch(
                    "解除拦截（测试）",
                    "开着时，诊断页点的测试不走拦截闸门：安静时段、题材静默、学到的安静分、节流全放行；心语总开关仍是总闸",
                    MorningReceiver.KEY_DIAG_BYPASS));
            trigTestFoldBlock.addView(buildDiagTestSwitch(
                    "关闭去重（测试）",
                    "开着时，诊断页点的测试不走去重账本：同店/同小时/同天推歌等去重规则全放行",
                    MorningReceiver.KEY_DIAG_NODEDUP));
            // v1262: 天气预报（测试）行——手动报今天/
            // 报明天（同属诊断测试动作，两个测试开关
            // 同口径透传）；总开关关时随 lightAiSubViews
            // 置灰（与今日心语/昨日回顾测试行同口径）。
            View wxTestRow1262 = buildWxTestRow1262();
            lightAiSubViews.put("voicetest_wxtest",
                    wxTestRow1262);
            trigTestFoldBlock.addView(wxTestRow1262);
            searchTargets.put("wxtest", wxTestRow1262);
            // v1271: 「问答卡打开 App（测试）」折叠
            // 组（wei 2026-12-16 03:00 补：诊断也要
            // 做）——测试版才有，正式版整组不渲染
            // （组名带「测试」、代码走 RELEASE_FLAVOR
            // 守卫）。四行：推荐歌·放（上推荐歌卡
            // 《退后》）、推荐店·打开看看（上推荐
            // 店卡「老街砂锅米线」）、推荐东西·打
            // 开看看（上推荐东西卡「抽纸」）、链接
            // 记忆（已记链接条数＋第二次直达测试，
            // 有链接走直达档、没有走搜索档）。每行
            // 「立即测试」钮点一下走真路跑一遍
            // （心语生成→药丸→面板上卡→点卡上按
            // 钮验动作），成败由 NS 回 testfb
            // （v1282 真路测试，v1273 直插已撤）；
            // 手动点按不计节流，安静时段不拦手动
            // 测试，总开关与题材静默照常拦（与触
            // 发检测组同口径）。
            card.addView(hairline());
            TextView[] recoTestFoldChevOut =
                    new TextView[1];
            LinearLayout recoTestFoldHead =
                    buildFoldGroupHead("问答卡打开 App（测试）",
                            recoTestFoldChevOut,
                            new View.OnClickListener() {
                                @Override
                                public void onClick(View v) {
                                    setRecoTestFoldExpanded(
                                            !recoTestFoldOpen[0]);
                                }
                            });
            recoTestChev = recoTestFoldChevOut[0];
            card.addView(recoTestFoldHead);
            searchTargets.put("recotest",
                    recoTestFoldHead);
            recoTestFoldBlock = buildFoldGroupBlock();
            card.addView(recoTestFoldBlock);
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "song", "推荐歌 · 放",
                    "拉起音乐 App 播放《退后》（续上次队列）",
                    "recotest_song"));
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "shop", "推荐店 · 打开看看",
                    "打开美团并搜「老街砂锅米线」",
                    "recotest_shop"));
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "item", "推荐东西 · 打开看看",
                    "打开淘宝并搜「抽纸」",
                    "recotest_item"));
            // v1329: 追剧推荐测试（悬疑犯罪·《白夜追
            // 凶》）与附近美食测试（现调高德周边餐
            // 饮 POI，按口味挑一家、卡上导航）。
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "drama", "推荐剧 · 打开看看",
                    "打开视频 App 并搜「白夜追凶」",
                    "recotest_drama"));
            // v1340: 歌曲/视频直放随机测试——每次点让 AI
            // 按他现在的风格＋常听/常看＋常听歌手随机
            // 推荐一首/一部（不从池子里抽；wei 12:26–
            // 12:27 定「本来就随机推荐」），跑完整管线
            // （问 AI 推荐 → 网页搜候选 → 本地挑 ID →
            // AI 核验 → 合成直放链接 → 真发出去播），
            // 结果回行下反馈与日志（MediaPlay 行）。
            // v1343（wei 19:07–19:09 定）：AI 只给歌名
            // 和歌手，不用给 ID；模块拿歌名去网页播放
            // 平台搜候选、本地从候选里挑对的那一首，
            // 再合成直放链接、真的播出来。
            // v1356（wei 2026-12-22 定）：挑好的 ID
            // 再交给 AI 核验一次（只答对不对，不挑），
            // 双认已撤。
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "songplay", "歌曲直放 · 随机测试",
                    "按当前风格＋常听歌手随机推荐一首，AI 只给歌名和歌手，平台网页搜 ID、本地挑、AI 核验，合成直放链接、真的播出来",
                    "recotest_songplay"));
            // v1356: 音乐直放分平台测试（诊断页每家各一
            // 行，照视频分平台那行的样子；点哪家测哪家，
            // 走同一套歌曲直放管线）。
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "songplay_meizu", "歌曲直放 · QQ音乐/魅族音乐",
                    "按当前风格＋常听歌手随机推荐一首，QQ音乐/魅族音乐网页搜 ID、本地挑、AI 核验，合成直放链接、真的播出来",
                    "recotest_songplay_meizu"));
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "songplay_netease", "歌曲直放 · 网易云音乐",
                    "按当前风格＋常听歌手随机推荐一首，网易云音乐网页搜 ID、本地挑、AI 核验，合成直放链接、真的播出来",
                    "recotest_songplay_netease"));
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "songplay_kugou", "歌曲直放 · 酷狗音乐",
                    "按当前风格＋常听歌手随机推荐一首，酷狗音乐网页搜 ID、本地挑、AI 核验，合成直放链接、真的播出来",
                    "recotest_songplay_kugou"));
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "songplay_kuwo", "歌曲直放 · 酷我音乐",
                    "按当前风格＋常听歌手随机推荐一首，酷我音乐网页搜 ID、本地挑、AI 核验，合成直放链接、真的播出来",
                    "recotest_songplay_kuwo"));
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "songplay_migu", "歌曲直放 · 咪咕音乐",
                    "按当前风格＋常听歌手随机推荐一首，咪咕音乐网页搜 ID、本地挑、AI 核验，合成直放链接、真的播出来",
                    "recotest_songplay_migu"));
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "songplay_apple", "歌曲直放 · Apple Music",
                    "按当前风格＋常听歌手随机推荐一首，Apple Music 网页搜 ID、本地挑、AI 核验，合成直放链接、真的播出来",
                    "recotest_songplay_apple"));
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "songplay_qishui", "歌曲直放 · 汽水音乐",
                    "汽水音乐暂不支持网页查 ID，卡上点开进 App 搜这首歌",
                    "recotest_songplay_qishui"));
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "videoplay", "视频直放 · 随机测试",
                    "按当前风格＋常看随机推荐一部，AI 只给剧名，平台网页搜 ID、本地挑、AI 核验，合成直放链接、真的播出来",
                    "recotest_videoplay"));
            // v1348: 视频直放分平台测试——诊断页一个视频
            // 入口只按 videoAppPkg 排第一的 App 测（他手
            // 机上哔哩哔哩排第一，四家新平台永远轮不到），
            // 每家各一行，点哪家测哪家（没装那家报没测成）。
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "videoplay_iqiyi", "视频直放 · 爱奇艺",
                    "按当前风格＋常看随机推荐一部，爱奇艺网页搜 ID、本地挑、AI 核验，合成直放链接、真的播出来",
                    "recotest_videoplay_iqiyi"));
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "videoplay_qqlive", "视频直放 · 腾讯视频",
                    "按当前风格＋常看随机推荐一部，腾讯视频暂不支持网页查 ID，卡上点开进 App 搜这部剧",
                    "recotest_videoplay_qqlive"));
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "videoplay_youku", "视频直放 · 优酷",
                    "按当前风格＋常看随机推荐一部，优酷网页搜 ID、本地挑、AI 核验，合成直放链接、真的播出来",
                    "recotest_videoplay_youku"));
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "videoplay_mango", "视频直放 · 芒果TV",
                    "按当前风格＋常看随机推荐一部，芒果TV暂不支持网页查 ID，卡上点开进 App 搜这部剧",
                    "recotest_videoplay_mango"));
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "food", "附近美食 · 导航",
                    "按口味挑一家附近的店，高德导航",
                    "recotest_food"));
            recoTestFoldBlock.addView(buildRecoTestRow(
                    "direct", "链接记忆 · 第二次直达",
                    recoLinkSub(),
                    "recotest_direct"));
        }
        refreshManRegLines();
        refreshVerdictSnapLines();
        return card;
    }

    /** v1178: 发声测试折叠组展开/收起（同本页
     * 折叠组口径：默认收起、展开态不落盘）。 */
    private void setVoiceTestFoldExpanded(
            boolean open) {
        voiceTestFoldOpen = open;
        if (voiceTestFoldBlock != null) {
            voiceTestFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(voiceTestFoldChev, open);
        if (open) {
            refreshVoiceTestFbLines();
        }
    }

    /** v1178: 发声测试一行——标题/副文案/右箭头
     * 的可点行 + 行下反馈行（登记进 voiceTest-
     * FbLines，结果广播回来刷这一行）。点按先
     * 把反馈行置「已触发，等待结果…」。 */
    private View buildVoiceTestRow(final String tag,
            String title, String sub,
            final Runnable action) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(2));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams
                                .WRAP_CONTENT, 1f));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(14.5f);
        t.setTextColor(L_INK);
        texts.addView(t);
        // A-1321: 副文案已删的行不建副文案行。
        if (sub != null && !sub.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextSize(12);
            s.setTextColor(L_SUB);
            texts.addView(s);
        }
        row.addView(texts);
        row.addView(flatChevron());
        row.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        TextView fb = voiceTestFbLines
                                .get(tag);
                        if (fb != null) {
                            fb.setText(
                                    "已触发，等待结果…");
                        }
                        if (action != null) {
                            action.run();
                        }
                    }
                });
        col.addView(row);
        col.addView(voiceTestFbView(tag));
        // v1239: 真走 AI 生成的测试行登记置灰（今日心语
        // /立即测试心语/昨日回顾）；只走出声口的
        // 测试行（通知/合并/消息/摘要/场景）是本地播报
        // 测试，不登记。
        if ("today".equals(tag) || "xinyu".equals(tag)
                || "digest".equals(tag)) {
            lightAiSubViews.put("voicetest_" + tag, col);
        }
        return col;
    }

    /** v1178: 发声测试反馈行（与判定读数同风格
     * 小字行）——建行时登记并回填账本里的最近
     * 一次结果。 */
    private TextView voiceTestFbView(String tag) {
        TextView fb = new TextView(this);
        fb.setTextSize(12);
        fb.setTextColor(L_SUB);
        fb.setPadding(0, dp(1), 0, dp(7));
        voiceTestFbLines.put(tag, fb);
        fb.setText(testFbText(tag));
        return fb;
    }

    /** v1178: 反馈行文案——读 flymebobo_testfb
     * 账本（测试结果专用册，与判定/登记各分其
     * 册）里该通道最近一次结果；没测过回占位。 */
    private String testFbText(String tag) {
        try {
            android.content.SharedPreferences tf =
                    getSharedPreferences(
                            "flymebobo_testfb",
                            MODE_PRIVATE);
            String detail = tf.getString(tag
                    + "_detail", "");
            long at = tf.getLong(tag + "_at", 0);
            if (detail == null || detail.isEmpty()
                    || at <= 0) {
                return "还没测过";
            }
            String when = new java.text
                    .SimpleDateFormat("HH:mm:ss",
                            java.util.Locale.US)
                    .format(new java.util.Date(at));
            return "上次（" + when + "）："
                    + detail;
        } catch (Throwable t) {
            return "还没测过";
        }
    }

    private void refreshVoiceTestFbLines() {
        for (java.util.Map.Entry<String, TextView> e
                : voiceTestFbLines.entrySet()) {
            e.getValue().setText(testFbText(
                    e.getKey()));
        }
    }

    /** v1260: 触发检测行——标题（功能名）＋学到的触
     * 发值行＋上次检测结果行＋右侧「立即检测」钮。
     * 点钮即后台跑一次该条的触发判断（与正常评估
     * 共用 evalNewTriggerForTest），判断通过就真
     * 生成、真开口说。 */
    private View buildTrigTestRow(final String scene) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(2));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams
                                .WRAP_CONTENT, 1f));
        TextView t = new TextView(this);
        t.setText(XinyuCls.newNameOf(scene));
        t.setTextSize(14.5f);
        t.setTextColor(L_INK);
        texts.addView(t);
        TextView learned = new TextView(this);
        learned.setText("学到的触发值：正在算…");
        learned.setTextSize(12);
        learned.setTextColor(L_SUB);
        texts.addView(learned);
        trigLearnedViews.put(scene, learned);
        row.addView(texts);
        TextView btn = new TextView(this);
        btn.setText("立即检测");
        btn.setTextSize(13);
        btn.setTextColor(Color.rgb(13, 159, 138));
        btn.setPadding(dp(10), dp(6), dp(10), dp(6));
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable
                        .GradientDrawable();
        bg.setColor(Color.TRANSPARENT);
        bg.setStroke(dp(1), Color.rgb(13, 159, 138));
        bg.setCornerRadius(dp(999));
        btn.setBackground(bg);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runTrigTest(scene);
            }
        });
        row.addView(btn);
        col.addView(row);
        TextView res = new TextView(this);
        res.setTextSize(12);
        res.setTextColor(L_SUB);
        res.setPadding(0, dp(1), 0, dp(7));
        trigResultViews.put(scene, res);
        res.setText(trigLastText(scene));
        col.addView(res);
        return col;
    }

    /** v1262: 诊断天气预报行（测试版才有）——标题＋
     * 副文案（当前早上播报时间）＋「报今天」「报明
     * 天」两个青绿描边 pill 钮＋反馈行（登记进
     * voiceTestFbLines，结果广播回来刷这一行）。
     * 点按走正常播报口；手动不写去重账、不计节流，
     * 安静时段不拦、总开关照常拦。 */
    private View buildWxTestRow1262() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(2));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams
                                .WRAP_CONTENT, 1f));
        TextView t = new TextView(this);
        t.setText("天气预报");
        t.setTextSize(14.5f);
        t.setTextColor(L_INK);
        texts.addView(t);
        TextView s = new TextView(this);
        s.setText(wxTestSub1262());
        s.setTextSize(12);
        s.setTextColor(L_SUB);
        texts.addView(s);
        row.addView(texts);
        row.addView(wxTestBtn1262("报今天", "today"));
        row.addView(wxTestBtn1262("报明天", "tomorrow"));
        col.addView(row);
        col.addView(voiceTestFbView("wxtest"));
        return col;
    }

    private TextView wxTestBtn1262(String label,
            final String which) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextSize(13);
        btn.setTextColor(Color.rgb(13, 159, 138));
        btn.setPadding(dp(10), dp(6), dp(10), dp(6));
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable
                        .GradientDrawable();
        bg.setColor(Color.TRANSPARENT);
        bg.setStroke(dp(1), Color.rgb(13, 159, 138));
        bg.setCornerRadius(dp(999));
        btn.setBackground(bg);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(6);
        btn.setLayoutParams(lp);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TextView fb = voiceTestFbLines.get("wxtest");
                if (fb != null) {
                    fb.setText("已触发，等待结果…");
                }
                sendWxForecastTest(which);
            }
        });
        return btn;
    }

    /** v1262: 诊断天气预报行副文案——当前早上播报
     * 时间（生效起床时间：学到的/暂设 07:30）。
     * v1264: 改读生效早上播报时间（手动优先，否
     * 则跟起床时间）——手动改了早上时间，这里显
     * 示的才是真正会播的时间。 */
    private String wxTestSub1262() {
        try {
            android.content.SharedPreferences places =
                    getSharedPreferences("flymebobo_places",
                            MODE_PRIVATE);
            int wake = MorningReceiver
                    .effectiveWxMorningMin(
                            this, places);
            String src = MorningReceiver
                    .wxMorningSourceName(
                            this, places);
            return "早上播报时间 " + MorningReceiver.hhmm(wake)
                    + "（" + src + "）· 点按即播报";
        } catch (Throwable t) {
            return "早上播报时间 07:30（暂设）· 点按即播报";
        }
    }

    /** v1262: 诊断天气预报手动按钮——发
     * ACTION_WX_FORECAST_PREP（NS 组装播报），带
     * manualTest（安静时段不拦、总开关照常拦）与
     * 诊断测试开关 extra；仿 sendXinyuTest 同形。 */
    private void sendWxForecastTest(String which) {
        try {
            android.content.Intent it =
                    new android.content.Intent(
                            MorningReceiver
                                    .ACTION_WX_FORECAST_PREP);
            it.putExtra(MorningReceiver.EXTRA_MANUAL_TEST,
                    true);
            it.putExtra(MorningReceiver.EXTRA_WX_WHICH,
                    which);
            putDiagTestExtras(it);
            sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    /** v1260: 诊断测试开关行（KaiSwitch 同款外观，
     * 值只存独立测试键文件 flymebobo_diagtest，不
     * 进 flymebobo_features、不进设置备份）。 */
    private View buildDiagTestSwitch(String title,
            String sub, final String key) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(11), 0, dp(11));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams
                                .WRAP_CONTENT, 1f));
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
        row.addView(texts);
        final KaiSwitch sw = new KaiSwitch(this);
        sw.setOn(diagTestSwitchOn(key));
        LinearLayout.LayoutParams swlp =
                new LinearLayout.LayoutParams(dp(46),
                        dp(27));
        swlp.leftMargin = dp(8);
        sw.setLayoutParams(swlp);
        sw.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean now = !diagTestSwitchOn(key);
                getSharedPreferences(
                        MorningReceiver.DIAG_TEST_PREFS,
                        MODE_PRIVATE).edit()
                        .putBoolean(key, now).commit();
                sw.setOn(now);
                FileLog.i("DiagTest switch " + key
                        + "=" + now);
            }
        });
        row.addView(sw);
        return row;
    }

    private boolean diagTestSwitchOn(String key) {
        try {
            return getSharedPreferences(
                    MorningReceiver.DIAG_TEST_PREFS,
                    MODE_PRIVATE).getBoolean(key, false);
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1260: 触发检测折叠组展开/收起（与
     * setTestFoldExpanded 同口径；展开即后台重算
     * 一次 10 条学到的值）。 */
    private void setTrigTestFoldExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_trigtest", open);
        trigTestFoldOpen[0] = open;
        if (trigTestFoldBlock != null) {
            trigTestFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(trigTestChev, open);
        if (open) {
            refreshTrigTestRows();
        }
    }

    /** v1260: 后台重算 10 条学到的触发值（只读各
     * 自读数口；展开/点按时刷，不堵 UI）。 */
    private void refreshTrigTestRows() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                for (final String scene
                        : XinyuCls.NEW_IDS) {
                    try {
                        final MorningReceiver.TrigResult r =
                                MorningReceiver
                                        .evalNewTriggerForTest(
                                                MainActivity.this,
                                                scene);
                        final String learned = r == null
                                ? "还没学到" : r.learned;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                TextView v = trigLearnedViews
                                        .get(scene);
                                if (v != null) {
                                    v.setText("学到的触发值："
                                            + learned);
                                }
                            }
                        });
                    } catch (Throwable ignored) {
                    }
                }
                trigTestLoaded = true;
            }
        }, "trigtest-refresh").start();
    }

    /** v1271: 链接记忆行副文案——记忆本里已记下
     * 的 App 链接条数（直达档就靠这些链）。 */
    private String recoLinkSub() {
        try {
            int n = RecoCard.linkCount(this);
            return "记忆本里已记下 " + n + " 条 App 链接"
                    + " · 点测试对已记的店直接打开店面页";
        } catch (Throwable t) {
            return "记忆本里已记下 0 条 App 链接";
        }
    }

    /** v1271: 「问答卡打开 App（测试）」折叠组展
     * 开/收起（与触发检测组同口径；展开即刷一次
     * 链接记忆行的条数）。 */
    private void setRecoTestFoldExpanded(boolean open) {
        SettingsUi.foldPut(this, "fold_recotest", open);
        recoTestFoldOpen[0] = open;
        if (recoTestFoldBlock != null) {
            recoTestFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(recoTestChev, open);
        if (open && recoLinkSubView != null) {
            recoLinkSubView.setText(recoLinkSub());
        }
    }

    /** v1271: 问答卡打开 App 测试行——标题＋副文案
     * ＋右侧「立即测试」钮＋反馈行（登记进
     * voiceTestFbLines，结果广播回来刷这一行，
     * 与天气预报行同口径）。v1282: 点钮即走真路
     * 跑一遍（NS 真生成→药丸→面板上卡，点卡上
     * 的「放」/「打开看看」再验播放与打开搜），
     * 成败由 NS 回 testfb；手动点按不计节流，
     * 安静时段不拦、总开关与题材静默照常拦
     * （MR 侧 recoTest 复核）。 */
    private View buildRecoTestRow(final String kind,
            String title, String sub, final String tag) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(2));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams
                                .WRAP_CONTENT, 1f));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(14.5f);
        t.setTextColor(L_INK);
        texts.addView(t);
        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextSize(12);
        s.setTextColor(L_SUB);
        texts.addView(s);
        if ("direct".equals(kind)) {
            recoLinkSubView = s;
        }
        row.addView(texts);
        TextView btn = new TextView(this);
        btn.setText("立即测试");
        btn.setTextSize(13);
        btn.setTextColor(Color.rgb(13, 159, 138));
        btn.setPadding(dp(10), dp(6), dp(10), dp(6));
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable
                        .GradientDrawable();
        bg.setColor(Color.TRANSPARENT);
        bg.setStroke(dp(1), Color.rgb(13, 159, 138));
        bg.setCornerRadius(dp(999));
        btn.setBackground(bg);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TextView fb = voiceTestFbLines.get(tag);
                if (fb != null) {
                    fb.setText("已触发，等待结果…");
                }
                sendRecoTest(kind, tag);
            }
        });
        row.addView(btn);
        col.addView(row);
        col.addView(voiceTestFbView(tag));
        return col;
    }

    /** v1271: 诊断问答卡打开 App 手动测试——发
     * ACTION_RECO_TEST 给 MR 真执行，带 testTag
     * （结果回 testfb）与诊断测试开关 extra；
     * 仿 sendWxForecastTest 同形。 */
    private void sendRecoTest(String kind, String tag) {
        try {
            android.content.Intent it =
                    new android.content.Intent(
                            MorningReceiver.ACTION_RECO_TEST);
            it.setClassName("com.chenan.flymebobo",
                    "com.chenan.flymebobo"
                            + ".MorningReceiver");
            it.putExtra("kind", kind);
            it.putExtra("testTag", tag);
            putDiagTestExtras(it);
            FileLog.i("RecoTest tap kind=" + kind
                    + " tag=" + tag);
            sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    /** v1260: 上次检测结果行文案——读独立测试键文
     * 件里该条最近一次结果；没测过回占位。 */
    private String trigLastText(String scene) {
        try {
            android.content.SharedPreferences tf =
                    getSharedPreferences(
                            MorningReceiver.DIAG_TEST_PREFS,
                            MODE_PRIVATE);
            String detail = tf.getString("trigLast_"
                    + scene, "");
            long at = tf.getLong("trigLastAt_" + scene,
                    0);
            if (detail == null || detail.isEmpty()
                    || at <= 0) {
                return "还没测过";
            }
            String when = new java.text.SimpleDateFormat(
                    "HH:mm:ss", java.util.Locale.US)
                    .format(new java.util.Date(at));
            return "上次检测（" + when + "）：" + detail;
        } catch (Throwable t) {
            return "还没测过";
        }
    }

    /** v1260: 「立即检测」——后台跑一次该条的触发
     * 判断（与正常评估共用 evalNewTriggerForTest），
     * 判断通过就真生成、真开口说（fireNewTrigger-
     * Manual：不计节流、不写去重账）；判断不通过
     * 当场显示原因、不开口。结果写 FileLog（场景
     * id、学到的值、判了什么、结论）并落独立测试
     * 键文件供行里回显。 */
    private void runTrigTest(final String scene) {
        final TextView res = trigResultViews.get(scene);
        if (res != null) {
            res.setText("正在检测…");
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final MorningReceiver.TrigResult r =
                            MorningReceiver
                                    .evalNewTriggerForTest(
                                            MainActivity.this,
                                            scene);
                    final String learned = r == null
                            ? "还没学到" : r.learned;
                    final boolean fire = r != null
                            && r.fire;
                    final String reason = r == null
                            ? "判断异常" : r.reason;
                    if (fire) {
                        MorningReceiver
                                .fireNewTriggerManual(
                                        MainActivity.this,
                                        scene, r);
                    }
                    final String detail = fire
                            ? "会触发，已发心语生成"
                                    + (r.note != null
                                            ? "（" + r.note
                                                    + "）" : "")
                            : reason;
                    try {
                        getSharedPreferences(
                                MorningReceiver
                                        .DIAG_TEST_PREFS,
                                MODE_PRIVATE).edit()
                                .putString("trigLast_"
                                        + scene, detail)
                                .putLong("trigLastAt_"
                                        + scene,
                                        System
                                        .currentTimeMillis())
                                .apply();
                    } catch (Throwable ignored) {
                    }
                    FileLog.i("TrigTest scene=" + scene
                            + " learned=" + learned
                            + " fire=" + fire
                            + " reason=" + reason);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            TextView lv = trigLearnedViews
                                    .get(scene);
                            if (lv != null) {
                                lv.setText("学到的触发值："
                                        + learned);
                            }
                            TextView rv = trigResultViews
                                    .get(scene);
                            if (rv != null) {
                                rv.setText(trigLastText(
                                        scene));
                            }
                        }
                    });
                } catch (Throwable t) {
                    FileLog.i("TrigTest fail scene="
                            + scene + " " + t);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            TextView rv = trigResultViews
                                    .get(scene);
                            if (rv != null) {
                                rv.setText("检测异常：" + t);
                            }
                        }
                    });
                }
            }
        }, "trigtest-run").start();
    }

    /** v1260: 诊断测试开关 extra 统一挂载点——诊断
     * 页各测试入口（发声测试/到家提醒测试/今日心
     * 语测试/立即测试心语/10 条立即检测）发广播前
     * 都在这里挂一次，不在每个测试行各写一份。
     * 正常后台触发不走这里、不读开关。 */
    private void putDiagTestExtras(
            android.content.Intent it) {
        it.putExtra(MorningReceiver.EXTRA_DIAG_BYPASS,
                MorningReceiver.diagTestBypass(this));
        it.putExtra(MorningReceiver.EXTRA_DIAG_NODEDUP,
                MorningReceiver.diagTestNoDedup(this));
    }

    /** v1178: 通道测试广播——发 SystemUI 侧
     * XposedEntry 转 BubbleWindow 按通道走各自
     * 生产入口（出声只在那侧，播报一个道）。 */
    private void sendChannelTest(String ch) {
        try {
            android.content.Intent it =
                    new android.content.Intent(
                            VoiceAnnouncer
                                    .ACTION_VOICE_CHANNEL_TEST);
            it.setPackage("com.android.systemui");
            it.putExtra("ch", ch);
            // v1260: 诊断测试开关 extra（解除拦截/
            // 关闭去重）随测试广播透传到 SystemUI 侧。
            putDiagTestExtras(it);
            sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    /** v1178: 今日心语测试——与生产 fireToday-
     * LinePrep 同形发 prep 广播（NS 真生成），
     * 多带 testTag：结果回送 SystemUI 时捎回，
     * 静默出口与出声结果都回反馈行。天气/行程
     * 等上下文 extra 生产侧由面板组装、测试侧
     * 从略（生成口径不变、只是这次没带料）。 */
    private void sendTodayLineTest() {
        try {
            int h = java.util.Calendar.getInstance()
                    .get(java.util.Calendar
                            .HOUR_OF_DAY);
            String period = h >= 5 && h < 8 ? "清晨"
                    : h < 12 ? "上午"
                    : h < 14 ? "中午"
                    : h < 18 ? "下午"
                    : h < 23 ? "晚上" : "深夜";
            android.content.Intent it =
                    new android.content.Intent(
                            MorningReceiver
                                    .ACTION_TODAY_LINE_PREP);
            it.putExtra("period", period);
            it.putExtra("testTag", "today");
            // v1260: 诊断测试开关 extra（解除拦截/
            // 关闭去重）随测试广播透传。
            putDiagTestExtras(it);
            sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    /** v1178: 心语测试——发 NS 的心语测试广播
     * （跳过巡检触发条件、真生成）；结果经测
     * 试回执通道回反馈行。 */
    private void sendXinyuTest() {
        try {
            android.content.Intent it =
                    new android.content.Intent(
                            NotificationService
                                    .ACTION_XINYU_TEST);
            // v1260: 诊断测试开关 extra（解除拦截/
            // 关闭去重）随测试广播透传。
            putDiagTestExtras(it);
            sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    /** v1262: 昨日回顾测试——恢复成真生成：发
     * ACTION_DIGEST_TEST_GEN（NS 动态接收器转交
     * testGen，真生成一句、落账不播报；结果经测
     * 试回执通道回反馈行，只报成功/失败、不播回
     * 顾内容本身）。仿 sendXinyuTest 同形。 */
    private void sendDigestTest() {
        try {
            android.content.Intent it =
                    new android.content.Intent(
                            MorningReceiver
                                    .ACTION_DIGEST_TEST_GEN);
            // v1260: 诊断测试开关 extra（解除拦截/
            // 关闭去重）随测试广播透传。
            putDiagTestExtras(it);
            sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    /** v1178: 测试结果接收器（onResume 注册/
     * onPause 注销）——结果落 flymebobo_testfb
     * 账本（每通道 detail/ok/at 三键、覆盖写）
     * 并刷对应反馈行。 */
    private void ensureVoiceTestReceiver(
            boolean register) {
        try {
            if (register) {
                if (voiceTestResultReceiver != null) {
                    return;
                }
                voiceTestResultReceiver =
                        new android.content
                                .BroadcastReceiver() {
                    @Override
                    public void onReceive(
                            android.content.Context c,
                            android.content.Intent it) {
                        String tag = it.getStringExtra(
                                "tag");
                        String detail = it
                                .getStringExtra(
                                        "detail");
                        if (tag == null
                                || detail == null) {
                            return;
                        }
                        boolean ok = it.getBooleanExtra(
                                "ok", false);
                        try {
                            getSharedPreferences(
                                    "flymebobo_testfb",
                                    MODE_PRIVATE).edit()
                                    .putString(tag
                                            + "_detail",
                                            detail)
                                    .putBoolean(tag
                                            + "_ok", ok)
                                    .putLong(tag + "_at",
                                            System
                                                    .currentTimeMillis())
                                    .apply();
                        } catch (Throwable ignored) {
                        }
                        TextView fb = voiceTestFbLines
                                .get(tag);
                        if (fb != null) {
                            fb.setText(testFbText(tag));
                        }
                        // v1264: 普版行（wxlocal）播报回执
                        // 到后，副文案的源跟着最近命中源
                        // 刷新（彩云/和风/高德/自定义）。
                        if ("wxlocal".equals(tag)) {
                            refreshWxLocalSub1264();
                        }
                    }
                };
                android.content.IntentFilter f =
                        new android.content.IntentFilter(
                                VoiceAnnouncer
                                        .ACTION_VOICE_TEST_RESULT);
                try {
                    MainActivity.class
                            .getMethod("registerReceiver",
                                    android.content
                                            .BroadcastReceiver.class,
                                    android.content
                                            .IntentFilter.class,
                                    int.class)
                            .invoke(this,
                                    voiceTestResultReceiver,
                                    f, Integer.valueOf(2));
                } catch (Throwable t) {
                    registerReceiver(
                            voiceTestResultReceiver, f);
                }
            } else {
                if (voiceTestResultReceiver != null) {
                    unregisterReceiver(
                            voiceTestResultReceiver);
                    voiceTestResultReceiver = null;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1167: 证据组开关行下的「最近判定」
     * 读数小字行（建行时挂进开关行的纵向包
     * 里，内容由 refreshVerdictSnapLines 填）。 */
    private TextView snapReadoutView() {
        TextView t = new TextView(this);
        t.setTextSize(12);
        t.setTextColor(L_SUB);
        t.setPadding(0, dp(1), 0, dp(7));
        return t;
    }

    private static String nzSnap(String v) {
        return v == null || v.isEmpty() ? "-" : v;
    }

    /** v1167: 刷新「最近判定」读数——现读
     * VoiceAnnouncer 的快照文件（只存最新一
     * 条播报的那次判定，覆盖写）：四组各填
     * 自己行下（实读 + 票），末尾小结填结论
     * + 出口 + why；尚无记录一律「暂无」。 */
    private void refreshVerdictSnapLines() {
        java.util.Map<String, String> s;
        try {
            s = VoiceAnnouncer.readVerdictSnap(this);
        } catch (Throwable t) {
            s = new java.util.HashMap<String,
                    String>();
        }
        applyVerdictFields(s, false);
    }

    /** v1178: 判定读数组账——播报快照与现算共
     * 用同一份口径（四组实读 + 票 + 小结）；
     * live=true 时行首标「现算判定」并带现算
     * 的新时间戳、小结不带出口/why（现算没有
     * 播报上下文），与快照行可辨。 */
    private void applyVerdictFields(
            java.util.Map<String, String> s,
            boolean live) {
        String label = live ? "现算判定"
                : "最近判定";
        boolean has = s != null
                && s.containsKey("at");
        if (snapGpsLine != null) {
            try {
                if (!has) {
                    snapGpsLine.setText(
                            label + "：暂无");
                } else {
                    String d = s.get("dist");
                    if (d == null || d.isEmpty()
                            || "-1".equals(d)) {
                        snapGpsLine.setText(
                                label + "：没取到定位"
                                        + " · 票 "
                                        + nzSnap(s.get(
                                                "evgps")));
                    } else {
                        snapGpsLine.setText(
                                label + "：距家 " + d
                                        + " 米 · 精度 "
                                        + nzSnap(s.get(
                                                "acc"))
                                        + " 米 · 票 "
                                        + nzSnap(s.get(
                                                "evgps")));
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (snapWifiLine != null) {
            try {
                if (!has) {
                    snapWifiLine.setText(
                            label + "：暂无");
                } else {
                    String tail = s.get("btail");
                    String conn = tail == null
                            || tail.isEmpty()
                            ? "没连 WiFi"
                            : "连着 …" + tail;
                    snapWifiLine.setText(
                            label + "：" + conn
                                    + " · 扫描 "
                                    + nzSnap(s.get(
                                            "scan"))
                                    + " 个 · 票 "
                                    + nzSnap(s.get(
                                            "evwifi")));
                }
            } catch (Throwable ignored) {
            }
        }
        if (snapCellLine != null) {
            try {
                snapCellLine.setText(!has
                        ? label + "：暂无"
                        : label + "：读到 "
                                + nzSnap(s.get(
                                        "cells"))
                                + " 个 · 票 "
                                + nzSnap(s.get(
                                        "evcell")));
            } catch (Throwable ignored) {
            }
        }
        if (snapBtLine != null) {
            try {
                snapBtLine.setText(!has
                        ? label + "：暂无"
                        : label + "：可见 "
                                + nzSnap(s.get(
                                        "bt"))
                                + " 个 · 票 "
                                + nzSnap(s.get(
                                        "evbt")));
            } catch (Throwable ignored) {
            }
        }
        if (snapSummaryLine != null) {
            try {
                if (!has) {
                    snapSummaryLine.setText(
                            label + "：暂无");
                } else {
                    long at = 0;
                    try {
                        at = Long.parseLong(
                                s.get("at"));
                    } catch (Throwable ignored) {
                    }
                    String time =
                            new java.text.SimpleDateFormat(
                                    "HH:mm:ss",
                                    java.util.Locale.US)
                                    .format(
                                            new java.util.Date(
                                                    at));
                    String v = s.get("verdict");
                    String vText = "home".equals(v)
                            ? "在家"
                            : "away".equals(v)
                                    ? "出门"
                                    : "off-by-switch"
                                            .equals(v)
                                            ? "判定已关"
                                            : "不确定";
                    String o = s.get("outlet");
                    String oText = "speaker"
                            .equals(o)
                            ? "扬声器"
                            : "headphone".equals(o)
                                    ? "耳机"
                                    : "silent".equals(o)
                                            ? "静默"
                                            : "";
                    String why = s.get("why");
                    StringBuilder sb =
                            new StringBuilder(
                                    label + "（" + time
                                            + "）："
                                            + vText);
                    if (!live && !oText.isEmpty()) {
                        sb.append(" · 出口 ")
                                .append(oText);
                    }
                    if (!live && why != null
                            && !why.isEmpty()) {
                        sb.append("（why=")
                                .append(why)
                                .append("）");
                    }
                    snapSummaryLine.setText(
                            sb.toString());
                    if (sixVerdictVal != null) {
                        sixVerdictVal.setText(vText);
                    }
                    if (sixHomeVerdictVal != null) {
                        sixHomeVerdictVal.setText(
                                sb.toString());
                    }
                    if (sixOutletVal != null
                            && !oText.isEmpty()) {
                        sixOutletVal.setText(oText);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    /** v1178: 判定现算触发（去抖 350ms）——开
     * 数据页/展开判定测试组/拨动七个测试开关都
     * 会进来，连发只算一次；判定在后台线程经
     * verdictRouted 正口真算（VoiceAnnouncer.
     * liveVerdictFields），结果回主线程刷同一
     * 组读数行（标「现算判定」）。 */
    private void scheduleLiveVerdictRefresh() {
        liveVerdictHandler.removeCallbacks(
                liveVerdictRunnable);
        liveVerdictHandler.postDelayed(
                liveVerdictRunnable, 350);
    }

    private void computeLiveVerdict() {
        if (snapGpsLine == null) {
            return;
        }
        final android.content.Context appCtx =
                getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final java.util.Map<String, String>
                        f;
                try {
                    f = VoiceAnnouncer
                            .liveVerdictFields(appCtx);
                } catch (Throwable t) {
                    return;
                }
                liveVerdictHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        applyVerdictFields(f, true);
                    }
                });
            }
        }, "verdict-live").start();
    }

    /** v1167: 手动登记只读行文案——与记忆本
     * 位置组的「手动登记」行同源同值（登记
     * 账的 Man* 键现算：基站/WiFi/蓝牙个
     * 数 + 登记时刻）；未登记（ManRegAt
     * 缺失）显「未登记」。纯展示，登记动作在
     * 记忆本原处。 */
    private String manRegLineText(String label,
            String prefix) {
        try {
            // v1169: 改走 ManRegFile 文件直读
            // ——v1168 收口到 placesPrefs 共用
            // 入口后真机仍恒显未登记（日志
            // BubbleNotify_49 实证：登记已落
            // 盘、fileLen 随写入 +91，读回执
            // 仍 regAt=0，两侧 dataDir 同为
            // 应用自身目录）：读侧 Shared-
            // Preferences 内存快照不刷新，绕
            // 开它直接解析盘上 XML。直读失败
            // 才回落 prefs 口径（src=prefs-
            // fallback），不劣于现状。
            // v1170: 登记账迁册 flymebobo_
            // manreg——直读目标随迁（ManReg-
            // File 内部，含旧册一次性迁移），
            // 回落链改走新册 prefs，不再读
            // 旧册。
            long regAt;
            int cells;
            int wifis;
            int bts;
            String src;
            ManRegFile.Reg reg =
                    ManRegFile.read(this, prefix);
            if (reg != null) {
                src = "file";
                regAt = reg.regAt;
                cells = countCsvItems(reg.cellFp);
                wifis = countCsvItems(reg.wifiFp);
                bts = countCsvItems(reg.btFp);
            } else {
                src = "prefs-fallback";
                SharedPreferences p =
                        ManRegFile.prefs(this);
                if (p == null) {
                    p = getSharedPreferences(
                            "flymebobo_manreg",
                            MODE_PRIVATE);
                }
                regAt = p.getLong(
                        prefix + "ManRegAt", 0);
                cells = countCsvItems(p.getString(
                        prefix + "ManCellFp", ""));
                wifis = countCsvItems(p.getString(
                        prefix + "ManWifiFp", ""));
                bts = countCsvItems(p.getString(
                        prefix + "ManBtFp", ""));
            }
            // v1168: 现读回执——下次导日志可直接
            // 验本行读到了什么（带两侧 dataDir 与
            // 账本文件长度，续验分区落点）。
            try {
                String pkgDir = "?";
                try {
                    Context pkg = createPackageContext(
                            getPackageName(),
                            Context
                                    .CONTEXT_IGNORE_SECURITY);
                    if (pkg != null) {
                        pkgDir = String.valueOf(
                                pkg.getDataDir());
                    }
                } catch (Throwable ignored) {
                }
                // v1170: 回执 fileLen 改量新册
                // flymebobo_manreg.xml（登记账
                // 已迁册，旧册长度与本行无关）。
                java.io.File pf = new java.io.File(
                        getDataDir(),
                        "shared_prefs/flymebobo_manreg.xml");
                // v1169: 加 src 标注本次读数
                // 来源（file=文件直读 /
                // prefs-fallback=回落快照），
                // 并加 pid/进程名与写侧
                // Place manual-reg 行对账。
                FileLog.i("ManReg display " + prefix
                        + " regAt=" + regAt
                        + " cells=" + cells
                        + " wifi=" + wifis
                        + " bt=" + bts
                        + " src=" + src
                        + " pid="
                        + ManRegFile.myPid()
                        + " proc="
                        + ManRegFile.procName()
                        + " actDir=" + getDataDir()
                        + " pkgDir=" + pkgDir
                        + " fileLen=" + (pf.exists()
                                ? pf.length() : -1));
            } catch (Throwable ignored) {
            }
            if (regAt <= 0) {
                return label + " · 手动登记：未登记";
            }
            return label + " · 手动登记：基站 "
                    + cells
                    + " 个、WiFi "
                    + wifis
                    + " 个、蓝牙 "
                    + bts
                    + " 个（"
                    + new java.text.SimpleDateFormat(
                            "MM-dd HH:mm",
                            java.util.Locale.US)
                            .format(new java.util.Date(
                                    regAt))
                    + " 登记，判定时直接算数）";
        } catch (Throwable t) {
            return label + " · 手动登记：未登记";
        }
    }

    /** v1167: 逗号串条目计数（与 Memory-
     * Activity.countCsv 同口径）。 */
    private static int countCsvItems(String s) {
        if (s == null || s.isEmpty()) {
            return 0;
        }
        int n = 0;
        for (String e : s.split(",")) {
            if (!e.trim().isEmpty()) {
                n++;
            }
        }
        return n;
    }

    /** v1167: 刷新手动登记只读行（建卡与回
     * 前台各一次；v1314：原「口径同 lanSyncState」
     * 一句随那行摘除——lanSyncState 已不在）。 */
    private void refreshManRegLines() {
        if (manRegHomeLine != null) {
            try {
                manRegHomeLine.setText(
                        manRegLineText("家", "home"));
            } catch (Throwable ignored) {
            }
        }
        if (manRegWorkLine != null) {
            try {
                manRegWorkLine.setText(
                        manRegLineText("工作", "work"));
            } catch (Throwable ignored) {
            }
        }
    }

    /** v1153: 安全开关的一次性存量承接物化（覆
     * 盖 v1151 的 migrateSecGateIfNeeded）：①
     * safetyMaster 已落盘 → 恒零动作（用户亲手
     * 拨过或导入恢复过，以落盘为准）；② 未落盘
     * 且 v1151 九项逐项在 prefs 里的有效值全开
     * （两验证码项缺键时以 v1096 解锁标记兜底、
     * 与 FeatureFlags.load 同口径）→ 把
     * safetyMaster=false 与来源标记
     * safetyOpenInherited=true 一起落盘——已开
     * 放的能力不因升级凭空锁死，安全区灰字注
     * 明来源；用户亲手拨过安全开关后标记清除
     * （buildSwitch 拨动分支）。内存态承接在
     * FeatureFlags.load 已先行，本处只补落盘，
     * 让 UI 的 isOn 与各进程静态同口径。 */
    private void migrateSecGateIfNeeded() {
        SharedPreferences sp = getSharedPreferences(
                "flymebobo_features", MODE_PRIVATE);
        if (sp.contains("safetyMaster")) {
            return;
        }
        boolean legacy = sp.getBoolean(
                "vcodeSecretUnlocked", false);
        boolean allOpen = sp.getBoolean(
                "secAiOut", false)
                && sp.getBoolean("secVcodeAi", legacy)
                && sp.getBoolean("secVcodeSpeak", legacy)
                && sp.getBoolean("secCallerId", false)
                && sp.getBoolean("secDataVia", false)
                && sp.getBoolean("secContacts", false)
                && sp.getBoolean("secLocation", false)
                && sp.getBoolean("secUsage", false)
                && sp.getBoolean("secCfgKeys", false);
        if (!allOpen) {
            return;
        }
        sp.edit().putBoolean("safetyOpenInherited",
                true).commit();
        setFeatureFlag("safetyMaster", false);
        FileLog.i("Light safetyMaster migrated"
                + " off (v1151 all nine open)");
    }

    /** v1314：原 v1081 lanSyncOn() 已摘——唯一调用方（总览卡配置
     * 共享入口行）随合并撤掉；通知镜像现值改由 isOn("lanSync")
     * 直读（见 refreshSyncLinkage）。 */

    /** v1125: 设置页「皮肤」入口行右端小字——当
     * 前在场皮肤的款名（如实显：手动选的节日/
     * 节气皮肤优先，其次窗口自动在场的节日皮肤
     * （带「· 自动」），否则通用皮肤选中款）。 */
    private String skinStateText() {
        FestSkin.Skin manual = FestSkin.manualSkin();
        if (manual != null) {
            return manual.name;
        }
        FestSkin.Skin cur = FestSkin.current();
        if (cur != null) {
            return cur.name + " · 自动";
        }
        FestSkin.Skin cs = FestSkin.commonCurrent();
        // v1128: 无选中款时的显示兜底随默认皮改
        // 星夜（与 FeatureFlags 默认解析同口径）。
        return cs != null ? cs.name : "星夜";
    }

    /** v1125: 黑/白模式取消的一次性存量迁移（落
     * 盘半边）：prefs 里还没选过通用皮肤时，写入
     * 默认选中款——prefs 落盘 + 同步镜像 +
     * saveAll + FEATURE_TOGGLE 广播，与皮肤键写
     * 入同口径。已选过款的零动作。内存态迁移在
     * FeatureFlags.load 已先行（两进程同输入同
     * 结果），本方法只负责把结果钉进存储，跑过
     * 一次后恒走零动作路。v1128（wei 定）：默认
     * 款由旧黑白映射（黑→曜石/白→月白）改指星
     * 夜——迁移无值一律落 xingye，已落盘的存量
     * 选择（含 v1125 迁移写过的曜石/月白）属已
     * 存选择、本方法首行已 return、绝不覆盖。 */
    private void migrateSkinBaselineIfNeeded() {
        SharedPreferences sp = getSharedPreferences(
                "flymebobo_features", MODE_PRIVATE);
        String existing = sp.getString("commonSkin",
                "");
        if (existing != null && existing.length() > 0) {
            return;
        }
        // v1128（wei 定）：默认皮改星夜——迁移无
        // 值（commonSkin 键为空）时落盘值改指
        // xingye，不再按旧黑白映射；已存选择在上
        // 方已 return、绝不覆盖。旧黑白值只留日志
        // 对账。
        boolean legacyWhite = sp.getBoolean(
                "lightPanelWhite", false);
        String mapped = "xingye";
        FeatureFlags.applyCommonSkinSelection(mapped);
        sp.edit().putString("commonSkin", mapped)
                .apply();
        SettingsStore.syncFestSkinMirrorNow(this,
                "commonSkin", mapped, "app");
        SettingsStore.saveAll(this);
        Intent it = new Intent(
                NotificationService.ACTION_FEATURE_TOGGLE);
        it.setPackage("com.android.systemui");
        it.putExtra("key", "commonSkin");
        it.putExtra("pos", mapped);
        sendBroadcast(it);
        FileLog.i("CommonSkin baseline migrated -> "
                + mapped);
        FileLog.i("CommonSkin default -> xingye"
                + " (no stored selection, legacyWhite="
                + legacyWhite + ")");
    }

    // ================= v843 配置导入导出 =================

    /** 导出：后台组装载荷（ConfigBackup 带 Key 自检）
     * → 系统文件选择器（CREATE_DOCUMENT）选位置存。 */
    /** v1151: 导出先弹逐项选择（wei 定：永远逐
     * 项由用户自己选——安全开关关、全功能开放也
     * 不预授权导出）。三段：普通设置 / 皮肤与外
     * 观默认勾，敏感段（安全区与验证码开关状态 +
     * 高德 Key 密文）默认不勾、亲手勾了才进文
     * 件；AI Key 与自定义天气接口地址永不进文
     * 件（弹窗里明写）。 */
    private void startExportConfig() {
        final android.app.Dialog dlg =
                new android.app.Dialog(this);
        android.widget.LinearLayout box =
                new android.widget.LinearLayout(this);
        box.setOrientation(
                android.widget.LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(18), dp(20), dp(16));
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable
                        .GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(20));
        box.setBackground(bg);
        TextView title = new TextView(this);
        title.setText("导出哪些内容");
        title.setTextSize(16);
        title.setTextColor(L_INK);
        title.getPaint().setFakeBoldText(true);
        box.addView(title);
        final android.widget.CheckBox cbGeneral =
                new android.widget.CheckBox(this);
        cbGeneral.setText("普通设置");
        cbGeneral.setChecked(true);
        cbGeneral.setButtonTintList(android.content.res.ColorStateList.valueOf(PILL_TEAL));
        cbGeneral.setTextColor(L_INK);
        cbGeneral.setTextSize(14);
        box.addView(cbGeneral);
        final android.widget.CheckBox cbAppearance =
                new android.widget.CheckBox(this);
        cbAppearance.setText("皮肤与外观");
        cbAppearance.setChecked(true);
        cbAppearance.setButtonTintList(android.content.res.ColorStateList.valueOf(PILL_TEAL));
        cbAppearance.setTextColor(L_INK);
        cbAppearance.setTextSize(14);
        box.addView(cbAppearance);
        final android.widget.CheckBox cbSensitive =
                new android.widget.CheckBox(this);
        cbSensitive.setText("敏感段");
        cbSensitive.setChecked(false);
        cbSensitive.setButtonTintList(android.content.res.ColorStateList.valueOf(PILL_TEAL));
        cbSensitive.setTextColor(L_INK);
        cbSensitive.setTextSize(14);
        box.addView(cbSensitive);
        TextView note = new TextView(this);
        note.setText("AI Key 与自定义天气接口地址永不"
                + "进导出文件，勾哪段都不带。");
        note.setTextSize(12);
        note.setTextColor(L_SUB);
        box.addView(note);
        android.widget.LinearLayout row =
                new android.widget.LinearLayout(this);
        row.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        android.widget.Button cancel =
                new android.widget.Button(this);
        cancel.setText("取消");
        cancel.setBackground(null);
        cancel.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        row.addView(cancel);
        android.widget.Button go =
                new android.widget.Button(this);
        go.setText("导出");
        go.setTextColor(Color.WHITE);
        android.graphics.drawable.GradientDrawable gBg =
                new android.graphics.drawable
                        .GradientDrawable();
        gBg.setColor(L_ACCENT);
        gBg.setCornerRadius(dp(10));
        go.setBackground(gBg);
        go.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        2f));
        row.addView(go);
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
            wlp.width = ViewGroup.LayoutParams
                    .MATCH_PARENT;
            wlp.gravity = Gravity.BOTTOM;
            win.setAttributes(wlp);
            win.setDimAmount(0.45f);
        }
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
                if (overviewRestartFeedback != null) {
                    overviewRestartFeedback.setText(
                            "已取消重启");
                }
            }
        });
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean g = cbGeneral.isChecked();
                boolean a = cbAppearance.isChecked();
                boolean s = cbSensitive.isChecked();
                if (!g && !a && !s) {
                    Toast.makeText(MainActivity.this,
                            "至少选一段再导出",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                dlg.dismiss();
                runExportConfig(g, a, s);
            }
        });
        dlg.show();
    }

    /** v1151: 按段组装并走原文件选择器流程（自
     * v843 startExportConfig 原体拆出，行为不变，
     * 只是载荷按段生成）。 */
    private void runExportConfig(final boolean general,
            final boolean appearance,
            final boolean sensitive) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String json =
                        ConfigBackup.buildPayloadString(
                                MainActivity.this, general,
                                appearance, sensitive);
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
        SettingsUi.showConfirm(this, "导入配置", msg,
                "导入", false, new Runnable() {
                    @Override
                    public void run() {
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
                });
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
        linearLayout2.setPadding(0, dp(13), 0, dp(13));
        linearLayout2.setMinimumHeight(dp(56));
        if (feature.icon != null
                && !feature.icon.isEmpty()) {
            TextView tile = SettingsUi.iconTile(this,
                    feature.icon);
            LinearLayout.LayoutParams tlp =
                    (LinearLayout.LayoutParams)
                            tile.getLayoutParams();
            tlp.rightMargin = dp(12);
            tile.setLayoutParams(tlp);
            linearLayout2.addView(tile);
        }
        linearLayout2.addView(flatTexts(feature.title, feature.subtitle));
        if (!feature.noSwitch) {
            TextView fst = new TextView(this);
            fst.setText(isOn(feature.key) ? "已开启"
                    : "已关");
            fst.setTextSize(13);
            fst.setTextColor(L_SUB);
            linearLayout2.addView(fst);
        }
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
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(dp(46), dp(27) /*v1206 A案46x27*/);
        layoutParams2.leftMargin = dp(8);
        buildSwitch.setLayoutParams(layoutParams2);
        linearLayout4.addView(buildSwitch);
        linearLayout3.addView(linearLayout4);
        linearLayout3.addView(hairline());
        // A-1321: 正文已删的卡不建正文段, 不留空展开位。
        if (feature.body != null && !feature.body.isEmpty()) {
            TextView textView = new TextView(this);
            textView.setText(feature.body);
            textView.setTextSize(13.0f);
            textView.setTextColor(L_BODY);
            textView.setLineSpacing(0.0f, 1.7f);
            textView.setPadding(0, dp(10), 0, dp(4));
            linearLayout3.addView(textView);
        }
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
        this.cardChevrons.put(feature.key,
                buildExpandChevron);
        // v1205: 常用卡展开段同级手风琴登记（下载
        // 与安装/验证码与隐私互斥展开）。
        commonAccordion.register(feature.key,
                new SettingsUi.FoldSection() {
                    @Override
                    public boolean isOpen() {
                        return zArr[0];
                    }

                    @Override
                    public void setOpen(boolean o) {
                        zArr[0] = o;
                        linearLayout3.setVisibility(
                                o ? 0 : 8);
                        MainActivity.this
                                .setChevronExpanded(
                                        buildExpandChevron,
                                        o);
                    }
                });
        linearLayout2.setOnClickListener(new View.OnClickListener() { // from class: com.chenan.flymebobo.MainActivity.109
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                zArr[0] = !zArr[0];
                linearLayout3.setVisibility(zArr[0] ? 0 : 8);
                MainActivity.this.setChevronExpanded(buildExpandChevron, zArr[0]);
                // v1205: 展开本段自动收起同级其余段。
                if (zArr[0]) {
                    MainActivity.this.accordionOpened(
                            commonAccordion, feature.key);
                }
            }
        });
        return linearLayout;
    }

    /** 关于弹窗。v916: 换 App 自家样式（wei 定，
     * 与重启确认框同批）——自绘 Dialog 白卡大圆角、
     * 标题/正文字色字号对齐设置页、链接改青绿
     * #0D9F8A、「关闭」青绿主按钮；内容除许可行
     * 按 wei 定版改字外一字不动（版本行、日志路
     * 径、三条链接、许可行都在）。许可行原有的第
     * 三方实现出处后缀删除（经典模式已删、本版完
     * 全自研）；v917（wei 定）：不用正式协议，
     * 定版为一句声明「本模块源码公开，仅供个人
     * 学习与非商业使用，禁止商用」。 */
    public void showAboutDialog() {
        final android.app.Dialog dlg =
                new android.app.Dialog(this);
        dlg.requestWindowFeature(
                android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(18), dp(20), dp(16));
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(20));
        box.setBackground(bg);
        TextView title = new TextView(this);
        title.setText("关于轻气泡");
        title.setTextSize(16);
        title.setTextColor(L_INK);
        title.getPaint().setFakeBoldText(true);
        box.addView(title);
        TextView version = new TextView(this);
        version.setText("轻气泡 v" + appVersionName()
                + " · 只做通知收纳这一件事");
        version.setTextSize(13);
        version.setTextColor(L_SUB);
        LinearLayout.LayoutParams verLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        verLp.topMargin = dp(8);
        version.setLayoutParams(verLp);
        box.addView(version);
        // v1266: 点版本号 7 下进隐藏开关（双源对
        // 比；wei 05:44 定）。v1151 曾定「暗门不
        // 要」取消过点版本号 7 次的隐秘解锁整套，
        // 本开关是 wei 05:44 明确批准的例外，只
        // 管双源对比这一个开关——版本号行其余仍
        // 是纯展示。
        version.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        long now = System
                                .currentTimeMillis();
                        if (now - aboutVersionTapAt1266
                                > 3000L) {
                            aboutVersionTaps1266 = 0;
                        }
                        aboutVersionTapAt1266 = now;
                        aboutVersionTaps1266++;
                        if (aboutVersionTaps1266 >= 7) {
                            aboutVersionTaps1266 = 0;
                            showWxDualHidden1266();
                        }
                    }
                });
        // v1151: 点版本号 7 次的隐秘解锁整套取消
        // （wei 定：暗门不要）——版本号行回归纯展
        // 示、无点击。验证码两项改走「数据与关于」
        // 安全区显形（v1153 合并为安全开关一级显
        // 形，见 buildDataCard 安全区）。
        TextView logPath = new TextView(this);
        logPath.setText("日志：/sdcard/Android/data/com.chenan.flymebobo/files/BubbleNotify.log");
        logPath.setTextSize(12);
        logPath.setTextColor(L_SUB);
        LinearLayout.LayoutParams logLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        logLp.topMargin = dp(6);
        logPath.setLayoutParams(logLp);
        box.addView(logPath);
        String[][] links = new String[][]{
                {"开源仓库", "https://github.com/1enmon/flymebobo-next"},
                {"酷安主页", "https://www.coolapk.com/u/44111882"}};
        for (int i = 0; i < links.length; i++) {
            final String[] link = links[i];
            TextView linkView = new TextView(this);
            linkView.setText(link[0] + " ›");
            linkView.setTextSize(14);
            linkView.setTextColor(Color.rgb(13, 159, 138));
            linkView.setPadding(0, dp(10), 0, dp(2));
            linkView.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            try {
                                startActivity(new Intent(
                                        "android.intent.action.VIEW",
                                        Uri.parse(link[1])));
                            } catch (Throwable th) {
                            }
                        }
                    });
            box.addView(linkView);
        }
        TextView coffee = new TextView(this);
        coffee.setText("请我喝咖啡 ›");
        coffee.setTextSize(14);
        coffee.setTextColor(Color.rgb(13, 159, 138));
        coffee.setPadding(0, dp(10), 0, dp(2));
        coffee.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                try {
                    InputStream open = getAssets()
                            .open("coffee_qr.png");
                    Bitmap decodeStream =
                            BitmapFactory.decodeStream(open);
                    try {
                        open.close();
                    } catch (Throwable th) {
                    }
                    if (decodeStream != null) {
                        ImageView imageView =
                                new ImageView(MainActivity.this);
                        imageView.setImageBitmap(decodeStream);
                        imageView.setPadding(dp(16), dp(8),
                                dp(16), dp(8));
                        // v921: 二维码子弹窗也换 App 自家
                        // 样式（v916 遗留的一处系统
                        // AlertDialog）——与关于弹窗同款
                        // 白卡大圆角、青绿主按钮；文案与
                        // 二维码图一字不动。
                        final android.app.Dialog qrDlg =
                                new android.app.Dialog(
                                        MainActivity.this);
                        qrDlg.requestWindowFeature(
                                android.view.Window
                                        .FEATURE_NO_TITLE);
                        LinearLayout qrBox = new LinearLayout(
                                MainActivity.this);
                        qrBox.setOrientation(
                                LinearLayout.VERTICAL);
                        qrBox.setPadding(dp(20), dp(18),
                                dp(20), dp(16));
                        android.graphics.drawable
                                .GradientDrawable qrBg =
                                new android.graphics.drawable
                                        .GradientDrawable();
                        qrBg.setColor(Color.WHITE);
                        qrBg.setCornerRadius(dp(16));
                        qrBox.setBackground(qrBg);
                        TextView qrTitle = new TextView(
                                MainActivity.this);
                        qrTitle.setText("请我喝咖啡");
                        qrTitle.setTextSize(16);
                        qrTitle.setTextColor(L_INK);
                        qrTitle.getPaint()
                                .setFakeBoldText(true);
                        qrBox.addView(qrTitle);
                        TextView qrBody = new TextView(
                                MainActivity.this);
                        qrBody.setText("微信扫码，感谢支持！");
                        qrBody.setTextSize(13.5f);
                        qrBody.setTextColor(L_BODY);
                        qrBody.setLineSpacing(dp(3), 1f);
                        LinearLayout.LayoutParams qrBodyLp =
                                new LinearLayout.LayoutParams(
                                        ViewGroup.LayoutParams
                                                .MATCH_PARENT,
                                        ViewGroup.LayoutParams
                                                .WRAP_CONTENT);
                        qrBodyLp.topMargin = dp(8);
                        qrBody.setLayoutParams(qrBodyLp);
                        qrBox.addView(qrBody);
                        qrBox.addView(imageView);
                        android.widget.Button qrClose =
                                new android.widget.Button(
                                        MainActivity.this);
                        qrClose.setText("关闭");
                        qrClose.setTextSize(14);
                        qrClose.setTextColor(Color.WHITE);
                        android.graphics.drawable
                                .GradientDrawable qcBg =
                                new android.graphics.drawable
                                        .GradientDrawable();
                        qcBg.setColor(Color.rgb(13, 159, 138));
                        qcBg.setCornerRadius(dp(10));
                        qrClose.setBackground(qcBg);
                        LinearLayout.LayoutParams qrCloseLp =
                                new LinearLayout.LayoutParams(
                                        ViewGroup.LayoutParams
                                                .MATCH_PARENT,
                                        ViewGroup.LayoutParams
                                                .WRAP_CONTENT);
                        qrCloseLp.topMargin = dp(14);
                        qrClose.setLayoutParams(qrCloseLp);
                        qrClose.setOnClickListener(
                                new View.OnClickListener() {
                                    @Override
                                    public void onClick(
                                            View v) {
                                        qrDlg.dismiss();
                                    }
                                });
                        qrBox.addView(qrClose);
                        qrDlg.setContentView(qrBox);
                        android.view.Window qrWin =
                                qrDlg.getWindow();
                        if (qrWin != null) {
                            qrWin.setBackgroundDrawable(
                                    new android.graphics
                                            .drawable
                                            .ColorDrawable(
                                                    Color.TRANSPARENT));
                            android.view.WindowManager
                                    .LayoutParams qrWlp =
                                    qrWin.getAttributes();
                            qrWlp.width = (int) (getResources()
                                    .getDisplayMetrics()
                                    .widthPixels * 0.88);
                            qrWin.setAttributes(qrWlp);
                        }
                        qrDlg.show();
                    }
                } catch (Throwable th2) {
                }
            }
        });
        box.addView(coffee);
        TextView gpl = new TextView(this);
        gpl.setText("本模块源码公开，仅供个人学习与非商业使用，禁止商用");
        gpl.setTextSize(12);
        gpl.setTextColor(L_SUB);
        LinearLayout.LayoutParams gplLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        gplLp.topMargin = dp(10);
        gpl.setLayoutParams(gplLp);
        box.addView(gpl);
        android.widget.Button close =
                new android.widget.Button(this);
        close.setText("关闭");
        close.setTextSize(14);
        close.setTextColor(Color.WHITE);
        android.graphics.drawable.GradientDrawable cBg =
                new android.graphics.drawable.GradientDrawable();
        cBg.setColor(Color.rgb(13, 159, 138));
        cBg.setCornerRadius(dp(10));
        close.setBackground(cBg);
        LinearLayout.LayoutParams closeLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        closeLp.topMargin = dp(14);
        close.setLayoutParams(closeLp);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
            }
        });
        box.addView(close);
        dlg.setContentView(box);
        android.view.Window win = dlg.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(
                    new android.graphics.drawable
                            .ColorDrawable(
                                    Color.TRANSPARENT));
            android.view.WindowManager.LayoutParams wlp =
                    win.getAttributes();
            wlp.width = ViewGroup.LayoutParams
                    .MATCH_PARENT;
            wlp.gravity = Gravity.BOTTOM;
            win.setAttributes(wlp);
            win.setDimAmount(0.45f);
        }
        dlg.show();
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
            s.setTextSize(12.5f);
            s.setTextColor(L_SUB);
            texts.addView(s);
        }
        return texts;
    }

    /** 平铺导航行：只有文字半边（右侧值/箭头由调用方续加）。 */
    private LinearLayout flatNavRow(String title, String sub) {
        return flatNavRow(null, title, sub);
    }

    /** v1203: 预览入口行——浅底小图标砖 + 标题/副文，
     * 行高至少 56，右侧状态与箭头由调用方续加。 */
    private LinearLayout flatNavRow(String glyph,
            String title, String sub) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(13), 0, dp(13));
        row.setMinimumHeight(dp(56));
        if (glyph != null) {
            TextView tile = SettingsUi.iconTile(this, glyph);
            LinearLayout.LayoutParams tlp =
                    (LinearLayout.LayoutParams)
                            tile.getLayoutParams();
            tlp.rightMargin = dp(12);
            tile.setLayoutParams(tlp);
            row.addView(tile);
        }
        row.addView(flatTexts(title, sub));
        return row;
    }

    /** 静态「›」（纯导航行用，不旋转）。 */
    private TextView flatChevron() {
        TextView c = new TextView(this);
        c.setText("›");
        c.setTextSize(20);
        c.setTextColor(L_SUB);
        c.setPadding(dp(8), 0, 0, 0);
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
        head.setPadding(dp(15), dp(13), dp(15), dp(13));
        head.setMinimumHeight(dp(56));
        // v1203: 预览入口行浅底小图标（同语义单字砖）。
        String glyph = "呼吸灯与面板".equals(title) ? "灯"
                : "面板卡片".equals(title) ? "卡"
                : "早报与消息提醒".equals(title) ? "铃"
                : "Ai".equals(title) ? "爱" : null;
        if (glyph != null) {
            TextView tile = SettingsUi.iconTile(this, glyph);
            LinearLayout.LayoutParams tlp =
                    (LinearLayout.LayoutParams)
                            tile.getLayoutParams();
            tlp.rightMargin = dp(12);
            tile.setLayoutParams(tlp);
            head.addView(tile);
        }
        head.addView(flatTexts(title, sub));
        if (rightLabel != null) {
            rightLabel.setTextSize(13);
            rightLabel.setTextColor(L_SUB);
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
    /** v909: 记忆本的日历数据源要 READ_CALENDAR 运
     * 行时权限——记忆本开启且缺权限时申请一次；已授
     * 权不扰，拒绝了也不再弹（prep 读不到自动跳过）。
     * v916: 定位同款补上（wei 定：启动统一申请被拒
     * 的日历/定位，在启用记忆本时各再申请一次就
     * 够，别在其他地方反复要；记忆本页来源卡的手
     * 动申请入口另在 MemoryActivity、不动）。 */
    private void maybeRequestCalendarPermission() {
        try {
            if (checkSelfPermission(
                    android.Manifest.permission
                            .READ_CALENDAR)
                    != android.content.pm.PackageManager
                            .PERMISSION_GRANTED) {
                requestPermissions(
                        new String[]{android.Manifest
                                .permission.READ_CALENDAR},
                        9091);
            }
        } catch (Throwable ignored) {
        }
    }

    /** v916: 记忆本的位置数据源要定位权限（v1135
     * 起精确+粗双权限）——与日历同款：记忆本开启且缺权限时
     * 申请一次（9163）；已授权不扰，拒绝不再弹
     * （采样侧读不到自动跳过）。 */
    private void maybeRequestLocationPermission() {
        try {
            if (checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_FINE_LOCATION)
                    != android.content.pm.PackageManager
                            .PERMISSION_GRANTED
                    || checkSelfPermission(
                            android.Manifest.permission
                                    .ACCESS_COARSE_LOCATION)
                            != android.content.pm
                                    .PackageManager
                                    .PERMISSION_GRANTED) {
                requestPermissions(
                        new String[]{android.Manifest
                                .permission
                                .ACCESS_FINE_LOCATION,
                                android.Manifest
                                        .permission
                                        .ACCESS_COARSE_LOCATION},
                        9163);
            }
        } catch (Throwable ignored) {
        }
    }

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
            // v1011: 「播报普通通知」副文案随播报详
            // 细程度档位变——记下视图，建行时先按当
            // 前档位刷一遍，选档时再刷。
            if ("voiceScopeArrival".equals(sub.key)) {
                voiceArrivalSub = sub2;
                refreshVoiceArrivalSub();
            }
            if ("lanDataSync".equals(sub.key)) {
                lanMasterSub = sub2;
            }
        }
        row.addView(texts);

        if (sub.noSwitch) {
            // v346: 不设开关。点行展开/收起介绍（body）。
            wrap.addView(row);
            // A-1321: 正文已删的行不建介绍段、不挂展开。
            if (sub.body != null && !sub.body.isEmpty()) {
                final TextView intro = new TextView(this);
                intro.setText(sub.body);
                intro.setTextSize(12);
                intro.setTextColor(L_BODY);
                intro.setLineSpacing(0, 1.6f);
                intro.setPadding(0, dp(4), 0, dp(10));
                intro.setVisibility(View.GONE);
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
            }
            return wrap;
        }
        final View sw = buildSwitch(sub, row);
        LinearLayout.LayoutParams swlp =
                new LinearLayout.LayoutParams(dp(46), dp(27) /*v1206 A案46x27*/);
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
        // v960: 两个供血行的自动检测灯挂在开关右侧
        // （标题行右端，与通道卡头灯同款 10dp 圆点、
        // 共用 setAiLamp 上色）；灯体是整行子视图，
        // 行的从属置灰（refreshAgentSwapLinkage /
        // refreshRobotBrainLinkage 按 wrap 设 alpha）
        // 会带着它一起灰。状态由 evaluateSupply-
        // Lamps 按 SupplyWitness 见证裁决。
        if ("agentSwap".equals(sub.key)) {
            agentSupplyLamp = new View(this);
            LinearLayout.LayoutParams llp =
                    new LinearLayout.LayoutParams(
                            dp(10), dp(10));
            llp.leftMargin = dp(8);
            agentSupplyLamp.setLayoutParams(llp);
            row.addView(agentSupplyLamp);
            setAiLamp(agentSupplyLamp,
                    agentSupplyLampState);
        }
        if ("robotBrainSwap".equals(sub.key)) {
            brainSupplyLamp = new View(this);
            LinearLayout.LayoutParams llp =
                    new LinearLayout.LayoutParams(
                            dp(10), dp(10));
            llp.leftMargin = dp(8);
            brainSupplyLamp.setLayoutParams(llp);
            row.addView(brainSupplyLamp);
            setAiLamp(brainSupplyLamp,
                    brainSupplyLampState);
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
        final KaiSwitch sw = new KaiSwitch(this);
        final boolean on = isOn(f.key);
        // v1097: 开关收编 KaiSwitch 单一组件（全 App 同款：
        // 开青绿 #0D9F8A、关浅灰、白钮）。此前 v834 起按
        // 键名白名单逐卡换青绿、名单外维持主题蓝 L_ACCENT
        // 的口径（v834–v1096 一路扩表）自本版废止——wei
        // 2026-12-06 令风格统一，白名单整表删除。
        sw.setOn(on);
        if ("maskLock".equals(f.key)
                || "maskRecord".equals(f.key)
                || "maskApps".equals(f.key)) {
            maskChildSwitches.put(f.key, sw);
        }
        // v991: 语音播报子行（锁屏/借道/范围档）的
        // 开关登记，总开关关时 refreshVoiceLinkage
        // 统一置灰。v1249: 范围档剩四档（普通通知/
        // 消息提醒/主动提醒/下载完成），摘要/今日
        // 心语两行已合进 voiceCls_*（v1253：早报行
        // 随早报线摘除）。v1254: voiceScopeNudge
        // 已合进心语发声（voiceXinyu）——登记改
        // 读新键（总开关关时置灰的仍是这扇门；其余
        // 键同 v1249 口径不动）。
        if ("voiceLockScreen".equals(f.key)
                || "voiceBorrow".equals(f.key)
                || "voiceScopeArrival".equals(f.key)
                || "voiceScopeMsg".equals(f.key)
                || "voiceXinyu".equals(f.key)
                || "voiceHeadphoneOnly".equals(f.key)
                // v1096: 验证码播报隐秘行同归语音子
                // 行登记（总开关关时一并置灰）。
                || "voiceVcodeSpeak".equals(f.key)
                || "voiceScopeDownload".equals(f.key)) {
            voiceChildSwitches.put(f.key, sw);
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
                // （wei 定：每次打开都要弹、同意才真
                // 开；v916 起无 10 秒倒计时）。拦在落
                // 盘之前，开关保持关着；同意后弹窗里
                // 回拨一次。
                if ("aiEnabled".equals(f.key)
                        && !isOn(f.key) && !aiRiskAgreed) {
                    showAiRiskDialog(v);
                    return;
                }
                // v1239: AI 总开关关闭前弹确认（wei 定：
                // 双向确认）——列清停用的 AI 功能，确认
                // 才真关；取消即不关（开关保持开着）。
                if ("aiEnabled".equals(f.key)
                        && isOn(f.key)
                        && !aiMasterOffAgreed) {
                    showAiMasterOffDialog(v);
                    return;
                }
                // v1151: 安全区风险门（wei 定）。
                // v1153: 只剩安全开关由开→关（撤防
                // 护、全功能开放）先过总闸 10 秒风
                // 险告知，确认才真关（取消即不关）；
                // 关→开（恢复防护）不拦、无摩擦。
                if (isSecGateKey(f.key)
                        && !f.key.equals(secRiskPassedKey)
                        && isOn(f.key)) {
                    showSecRiskDialog(f.key, v);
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
                // v953: Agent 供血拨动即外科同步镜像两
                // 行（src=app）——镜像是探针等文件侧读
                // 者的门控事实源，此前拨开关只 commit +
                // 全量 saveAll，镜像值由随后任意进程的
                // 快照决定、能长期与 UI 不一致。
                if ("agentSwap".equals(f.key)) {
                    SettingsStore.syncAgentSwapMirror(
                            MainActivity.this, now,
                            agentSwapModePref(), "app");
                }
                // v955: 机器人开关同 v953 口径——拨动即
                // 外科同步镜像一行（src=app）。
                if ("aicyRobotTool".equals(f.key)) {
                    SettingsStore.syncRobotToolMirror(
                            MainActivity.this, now, "app");
                }
                // v956: 机器人换供血开关同 v953 口径——
                // 拨动即外科同步镜像两行（src=app）。
                if ("robotBrainSwap".equals(f.key)) {
                    SettingsStore.syncRobotBrainMirror(
                            MainActivity.this, now,
                            robotBrainModePref(), "app");
                }
                sw.setOn(now);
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
                // v1151: 安全开关拨动后，关态横幅即
                // 时跟随。v1153: 亲手拨动即清承接标
                // 记（状态自此归用户本人，不再是迁
                // 移来的），注记行随 refresh 收起。
                if ("safetyMaster".equals(f.key)) {
                    if (prefs.getBoolean(
                            "safetyOpenInherited",
                            false)) {
                        prefs.edit().putBoolean(
                                "safetyOpenInherited",
                                false).commit();
                    }
                    refreshSecZoneState();
                }
                // v1307：多端同步总开关——拨动后联动
                // 刷新（另一边置灰/副文案/计数）+ 副
                // 作用（开：启传输、跑一次同步；关：
                // 只停同步，本地数据不动）。
                if ("lanDataSync".equals(f.key)) {
                    onSyncMasterToggled(f.key, now);
                }
                // v1314：通知镜像开关——拨动后给 NS 发广播启停
                // 镜像传输（与 LanSyncActivity 总开关同口径：prefs
                // 落盘与 saveAll 在通用分支已做，这里只补广播；
                // NS 侧按 lanSync / lanDataSync 合并态启停，见
                // onLanSyncToggle——只关镜像不关数据同步，反之
                // 亦然，两组互不影响）。
                if ("lanSync".equals(f.key)) {
                    try {
                        Intent it = new Intent(
                                NotificationService
                                        .ACTION_LANSYNC_TOGGLE);
                        it.setPackage(getPackageName());
                        it.putExtra("on", now);
                        sendBroadcast(it);
                    } catch (Throwable ignored) {
                    }
                }
                // v1307：同步内容开关——拨动后刷新两
                // 页计数；四项全关弹提示（预览定版）。
                if ("syncMemory".equals(f.key)
                        || "syncTodo".equals(f.key)
                        || "syncPeople".equals(f.key)
                        || "syncPrefs".equals(f.key)) {
                    refreshSyncLinkage();
                    if (MultiSync.contentOnCount(
                            MainActivity.this) == 0) {
                        Toast.makeText(MainActivity.this,
                                "四项都关了，开启同步也不会同步内容",
                                Toast.LENGTH_SHORT).show();
                    }
                }
                // v991: 语音播报总开关——拨它时九个子行
                // 开关同步置灰/恢复（联动，同 mask 口径）。
                if ("voiceAnnounce".equals(f.key)) {
                    refreshVoiceLinkage();
                }
                // v1264: 心语发声/语音播报总开关——拨它
                // 时念什么页「天气预报（本地）」行同步
                // 置灰/恢复。
                if ("voiceXinyu".equals(f.key)
                        || "voiceAnnounce".equals(f.key)) {
                    refreshWxLocalLinkage1264();
                }
                // v1264: 天气预报 AI 推荐开关——拨它时
                // 普版行副文案的版本（AI 版/本地版）跟
                // 着变。
                if (MorningReceiver.KEY_WX_ADVICE
                        .equals(f.key)) {
                    refreshWxLocalSub1264();
                }
                // v1245: 「只念重要的」总开关——拨它时
                // 四类开关盒同步置灰/恢复（联动，同
                // voiceAnnounce 口径）。
                if ("readImpOnly".equals(f.key)) {
                    refreshReadGradeLinkage();
                }
                // v1262: 自动学习开关——拨它时生效睡点/
                // 起床时间可能变，重排早上天气预报闹钟、
                // 刷新睡点行。v1264: 生效早上播报时间
                // 也可能变，普版行副文案跟着刷。
                if ("bedtimeAutoLearn".equals(f.key)) {
                    MorningReceiver.scheduleWakeForecast(
                            MainActivity.this);
                    refreshBedtimeRow1262();
                    refreshWxLocalSub1264();
                }
                // v1029: 耳机开关——拨它时「指定耳机」
                // 行同步置灰/恢复（联动，同总开关口径；
                // refreshVoiceLinkage 末尾也会带一次）。
                if ("voiceHeadphoneOnly".equals(f.key)) {
                    refreshVoiceHeadphoneLinkage();
                }
                // v1091: 耳机门/到家开关任一被拨动
                // ——出口手动选择清零回自动重判（手
                // 动只压自动那一路，开关一动不许留；
                // 两开关本体语义一字不动）。
                if ("voiceHeadphoneOnly".equals(f.key)
                        || "voiceHomeSpeaker".equals(f.key)) {
                    clearVoiceOutletManual();
                }
                // v578: 轻气泡「音乐卡片」总开关——拨它时
                // 三个办过来的子设置行跟着置灰/恢复（联动）。
                if ("lightMusicCard".equals(f.key)) {
                    refreshLightMusicLinkage();
                }
                // v905: 光幕开关——拨它时「音乐卡透明
                // 度」滑杆跟着置灰/恢复（光幕豁免联
                // 动，见 refreshMusicAlphaLinkage）。
                if ("lightMusicScreen".equals(f.key)) {
                    refreshMusicAlphaLinkage();
                }
                // v873: 弹出通知跟随开关——拨它时「弹出
                // 通知位置」滑杆跟着置灰/恢复（跟随开 =
                // 滑杆不用、置灰；总开关管子开关规矩）。
                if ("pillFollowDot".equals(f.key)) {
                    refreshPillPosLinkage();
                }
                // v909: 记忆本拨开且还没日历权限时申
                // 请一次——日历是记忆本的数据源之一
                // （固定安排/将到的事）；不给就读不到，
                // prep 侧自动跳过、不反复打扰。
                // v916: 定位同款一次（学地名的数据源）。
                if ("aiMemory".equals(f.key) && now) {
                    maybeRequestCalendarPermission();
                    maybeRequestLocationPermission();
                }
                // v600: AI 助手总开关——拨它时两个子开关
                // 行跟着置灰/恢复（联动）。
                // v603: wei 定——点开启时提示 Key 为本地
                // 加密储存（AiKey 走系统密钥库，真加密）。
                if ("aiEnabled".equals(f.key)) {
                    // v600/v805/v928/v955/v956: 拨总开关
                    // 时主灰 + 各从属联动一并刷新（主
                    // 灰在前、从属在后，见 refreshAiGreyAll）。
                    refreshAiGreyAll();
                    // v1257: 充电提示行只在总开关关时现身。
                    updateChargeNote1257();
                    // v612: 开启前的 Toast 已被风险告知
                    // 书弹窗取代（每次开启必弹；v916 起
                    // 无倒计时），这里不再重复提示。
                    // v916: 启用 AI 总开关时也补申请一
                    // 轮缺的日历/定位（wei 定：与启用记
                    // 忆本时同口径，缺哪个补哪个、该次
                    // 开启流程内只申请这一轮）。
                    if (now) {
                        maybeRequestCalendarPermission();
                        maybeRequestLocationPermission();
                    }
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
                // v1257: 票务精确闹钟开关——关掉即撤已排
                // 的闹钟（条目留着），再开重排未来条目
                // （InfoRemindReceiver.cancelAllAlarms/
                // rescheduleAll；主开关 infoRemind 关着
                // 时不开排，见 rescheduleAll 内部门）。
                if ("infoRemindExact".equals(f.key)) {
                    if (now) {
                        InfoRemindReceiver.rescheduleAll(
                                MainActivity.this);
                    } else {
                        InfoRemindReceiver.cancelAllAlarms(
                                MainActivity.this);
                    }
                }
                // v805: 手动识别入口开关——拨它时对
                // 应快速行跟着置灰/恢复（联动）。
                if ("manualRecognize".equals(f.key)
                        || "manualRecognizeImage"
                                .equals(f.key)) {
                    refreshManualLinkage();
                }
                // v928: Agent 供血开关——拨它时供血
                // 模式 chips 跟着置灰/恢复（联动）。
                if ("agentSwap".equals(f.key)) {
                    refreshAgentSwapLinkage();
                    // v955: 机器人开关行同 chips 的从
                    // 属口径，一并刷新。
                    refreshRobotToolLinkage();
                    // v956: 机器人换供血行 + 模式盒同
                    // 从属口径，一并刷新。
                    refreshRobotBrainLinkage();
                }
                // v960: 拨动任一供血开关后直测它的灯
                // （force 跳节流；拨动本身会让 NS 整
                // 包重推、新见证几秒内落盘，延迟评估
                // 定色）。
                if ("agentSwap".equals(f.key)
                        || "robotBrainSwap".equals(f.key)) {
                    maybeRefreshSupplyLamps(true);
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
                // v1178: 判定测试七键——拨动任一个都
                // 触发一次判定现算刷新四组读数（去抖
                // 合并连发，不会拨一下算两遍）。
                if ("voiceHomeRemindCooldown".equals(f.key)
                        || "verdictEnabled".equals(f.key)
                        || "verdictEvGps".equals(f.key)
                        || "verdictEvWifi".equals(f.key)
                        || "verdictEvCell".equals(f.key)
                        || "verdictEvBt".equals(f.key)
                        || "verdictQuorum2of4".equals(f.key)) {
                    scheduleLiveVerdictRefresh();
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
        // 消息提醒带内容、回顾 AI + 记忆本/
        // 主动提醒/待办提取/每周回顾。它们不在 FEATURES
        // 表里（或初值另走 isOn），仍需在此特判。
        if ("lightDotSteady".equals(key)) return true;
        // v600: AI 助手总开关（不在 FEATURES 表里，特判
        // 保底）。v1239 wei 定默认开，supersede v845「总
        // 开关不按导出值（true）做默认，恒默认关」；子开
        // 关默认开只决定用户打开总开关后的初始配置。
        if ("aiEnabled".equals(key)) return true;
        // v953: Agent 供血默认关（v928 定版；行直建、
        // 不在 FEATURES 表里——不特判会落到函数尾的
        // 默认 true，prefs 缺键时 UI 假开、与镜像的
        // 缺省 false 长期对不上，正是 v953 要修的
        // 「UI 开、镜像关」的一半）。
        if ("agentSwap".equals(key)) return false;
        // v955: Aicy 任务机器人默认关（与 agentSwap
        // 同口径：不在 FEATURES 表里，必须在此钉死，
        // 否则 defaultFor 的 switch 会给 true）。
        if ("aicyRobotTool".equals(key)) return false;
        // v956: 任务机器人换供血默认关（与 agentSwap
        // 同口径：不在 FEATURES 表里，必须在此钉死）。
        if ("robotBrainSwap".equals(key)) return false;
        // v1313：局域网同步总开关默认关（用户亲手开才同
        // 步）；四项内容开关默认开（全同步口径，
        // wei 01:50 定）。
        if ("lanDataSync".equals(key)) return false;
        if ("syncMemory".equals(key)) return true;
        if ("syncTodo".equals(key)) return true;
        if ("syncPeople".equals(key)) return true;
        if ("syncPrefs".equals(key)) return true;
        if ("msgRemindContent".equals(key)) return true;
        if ("digestAi".equals(key)) return true;
        // v840: digestAiFast / morningAiFast 两键已随
        // 开关审计 §5 清理——从未接线的残留（v637 定
        // 版回顾不用快速），默认值特判一并摘除。
        if ("aiMemory".equals(key)) return true;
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
        // v873: 弹出通知跟随呼吸灯默认开（不在
        // FEATURES 表里，特判保底）。
        if ("pillFollowDot".equals(key)) return true;
        // v883: 呼吸灯光效默认开（不在 FEATURES 表
        // 里，特判保底；关掉只是小签不带光晕）。
        if ("lightTabGlow".equals(key)) return true;
        // v914: 来源标签默认开（行直建于 AI 通道组、
        // 不在 FEATURES 表里，特判保底）。
        if ("aiSrcTag".equals(key)) return true;
        // v991: 语音播报总开关默认关（wei 定；行直建
        // 于「早报与消息提醒」卡、不在 FEATURES 表
        // 里——不特判会落到函数尾默认 true，与定版相
        // 反，必须在此钉死）。子行（锁屏/借道/范围
        // 七档）默认开，落函数尾 true 即可、不逐个钉。
        if ("voiceAnnounce".equals(key)) return false;
        // v1029: 只在戴耳机时播报默认关（行直建、
        // 不在 FEATURES 表里，同 voiceAnnounce 必
        // 须在此钉死）。
        if ("voiceHeadphoneOnly".equals(key)) return false;
        // v1085: 到家破例默认开（行直建、不在
        // FEATURES 表里；函数尾默认虽同为 true，
        // 同 v1026 口径在此钉明，免得日后尾默认
        // 翻转时跟着变）。
        if ("voiceHomeBypass".equals(key)) return true;
        // v1143: 家附近自动开启扬声器播报默认开
        // （存量以 voiceHomeBypass 迁移值为准的读
        // 穿在 FeatureFlags.load，本处只钉默认）。
        if ("voiceHomeSpeaker".equals(key)) return true;
        // v1237: 到家问候总开关默认开（行直建于
        // 「声音 › 到家问候」页首、不在 FEATURES
        // 表里，同口径在此钉死，默认开 = 现行行为）。
        if ("voiceHomeHello".equals(key)) return true;
        // v1167: 到家播报冷却 + 判定测试开关组
        // 默认全开（行直建于「数据与关于 › 到家
        // 判定测试」、不在 FEATURES 表里，同口径
        // 在此钉死，默认全开 = 现行行为）。
        if ("voiceHomeRemindCooldown".equals(key)) return true;
        if ("verdictEnabled".equals(key)) return true;
        if ("verdictEvGps".equals(key)) return true;
        if ("verdictEvWifi".equals(key)) return true;
        if ("verdictEvCell".equals(key)) return true;
        if ("verdictEvBt".equals(key)) return true;
        if ("verdictQuorum2of4".equals(key)) return true;
        // v1096: 验证码隐秘两开关默认关（行直建、
        // 不在 FEATURES 表里，同 voiceAnnounce 必
        // 须在此钉死——不特判会落到函数尾默认 true，
        // 隐秘功能会默认开，与 wei 定版相反）。
        if ("aiVcodeFallback".equals(key)) return false;
        if ("voiceVcodeSpeak".equals(key)) return false;
        // v1151: 安全开关（行直建于「数据与关
        // 于」安全区、不在 FEATURES 表里，同口径
        // 钉死）：默认开 = 防护状态。v1153: 九逐
        // 项键退役，本处逐项默认一并摘除。
        if ("safetyMaster".equals(key)) return true;
        // v877: 通知叠加默认关（行直建、不在
        // FEATURES 表里——不特判会落到函数尾的
        // 默认 true，开关会默认开，与 wei 定的
        // 默认关相反，必须在此钉死）。v895: 行
        // 迁「常用」卡构建，默认值不变。
        if ("pillStack".equals(key)) return false;
        // v900: 通知卡大卡模式默认关（行直建、不在
        // FEATURES 表里，同 pillStack 必须特判钉死，
        // 不然落到函数尾默认 true 会默认开）。
        if ("lightNotifBigCard".equals(key)) return false;
        // v980: 实时天气背景默认开（wei 预览定版；
        // 行直建、不在 FEATURES 表里，特判钉明）。
        if ("infoWxBg".equals(key)) return true;
        // v983: 锁屏显示通知默认关（行直建、不在
        // FEATURES 表里，同 pillStack 必须特判钉死，
        // 不然落到函数尾默认 true 会默认开）。
        if ("lockShowNotif".equals(key)) return false;
        // v1026: 连发合并默认开（wei 预览定版；行
        // 直建、不在 FEATURES 表里，特判钉明，免得
        // 日后函数尾默认值翻转时跟着变）。
        if ("burstMerge".equals(key)) return true;
        if ("impSort".equals(key)) return true;
        // v1244/v1245: 播报选择六键（行直建于「声音 ›
        // 念什么」页、不在 FEATURES 表里，同 impSort
        // 口径在此钉明）：v1245 起「只念重要的」默
        // 认关（关 = 全部都念）、四类默认全开、验证
        // 码播报默认开；震动键已摘。
        if ("readImpOnly".equals(key)) return false;
        if ("readGradeExcept".equals(key)) return true;
        if ("readGradeFamily".equals(key)) return true;
        if ("readGradeMention".equals(key)) return true;
        if ("readGradeTag".equals(key)) return true;
        if ("readVcode".equals(key)) return true;
        // v1257: 票务三键（行直建、不在 FEATURES 表
        // 里）：精确闹钟默认关（必须特判钉死，不然
        // 落到函数尾默认 true 会默认开、与 wei 定的
        // 默认关相反）；倒数与倒数播报默认开（同
        // impSort 口径钉明）。
        if ("infoRemindExact".equals(key)) return false;
        if ("infoRemindCountdown".equals(key)) return true;
        if ("voiceTicketCountdown".equals(key)) return true;
        // v1262: 睡点自动学习开关默认关（行直建于心
        // 语页、不在 FEATURES 表里，必须特判钉死，
        // 不然落到函数尾默认 true 会默认开、与 wei
        // 定的默认关相反）；天气预报 AI 推荐开关默
        // 认开（同 impSort 口径钉明）。
        if ("bedtimeAutoLearn".equals(key)) return false;
        if ("aiWxAdvice".equals(key)) return true;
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
    /** v991: 语音播报联动（wei 的规矩，同 refresh-
     * MaskLinkage）：总开关关 → 九个子行开关不可点；
     * 开 → 恢复。总开关本身不登记进 voiceChild-
     * Switches，不会被自己置灰。行为层 VoiceAnnouncer
     * 本来就先过总开关，这里只补 UI 联动。 */
    private void refreshVoiceLinkage() {
        boolean link = isOn("voiceAnnounce");
        for (View sw : voiceChildSwitches.values()) {
            if (sw != null) {
                sw.setEnabled(link);
            }
        }
        // v1000: 语速/音调滑杆行同联动（置灰 + 整行
        // 禁拨，口径同细条长度行的形态联动）。
        for (View row : voiceChildRows) {
            if (row != null) {
                row.setAlpha(link ? 1f : 0.45f);
                setViewTreeEnabled(row, link);
            }
        }
        // v1029: 指定耳机行还叠一层耳机开关，随本
        // 联动一并刷新（两层口径在它自己的刷新里）。
        refreshVoiceHeadphoneLinkage();
    }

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

    /** v1245: 「声音 › 念什么」播报选择 + 验证码播报
     * （从「通知 › 播报与震动」挪来，震动整套已摘）——
     * 只念重要的总开关（默认关；关 = 全部都念）+ 四类
     * 开关 + 普通固定行；验证码播报开关（默认开；开
     * 且安全关时念专档句，关着不念，安全开照旧整条
     * 不念）。开关走 buildSubSwitch（落盘 + 备份 +
     * FEATURE_TOGGLE 广播，改完马上生效）。
     * v1252: 组标题风格统一（只做分组说明、不跟行重
     * 名）：「通知播报」→「重要度分级」，「验证码播
     * 报」→「验证码」（行标题不动）；四类开关 + 普
     * 通固定行随总开关点开展开/收起（默认关着收起）。
     * 搜索条目改在 buildSearchIndex 里登记（本方法
     * 的 addSearch 在 assemble 后会被它清掉）。 */
    private void buildReadChoicePage() {
        // v1256: 念什么页整页只一张卡（wei 2026-12-15
        // 00:42 定）——五张卡全撤，卡内分五组：普通
        // 通知组见 assembleSixCategories，其余四组
        // 在此；每组一个纵向容器（组标题小字灰色＋
        // 组副文案＋行），组与组之间由 sixAdd 插发
        // 丝线。行与开关、键、副文案一字不动。
        // ---- 重要度分级组 ----
        LinearLayout readGroup = new LinearLayout(this);
        readGroup.setOrientation(LinearLayout.VERTICAL);
        readGroup.addView(sixText("重要度分级",
                13, L_SUB, true));
        TextView readSub = sixText(
                "分级跟重要度排序共用一套，不用再维护第二份名单。",
                12.5f, L_SUB, false);
        readSub.setPadding(0, dp(2), 0, dp(6));
        readGroup.addView(readSub);
        final View readMasterRow = buildSubSwitch(new Feature(
                "readImpOnly", "只念重要的",
                "开着：普通通知只显示，不念。关掉就回到全部都念。",
                "", Color.rgb(59, 130, 246), "念", false, null));
        readMasterRow1252 = readMasterRow;
        readGroup.addView(readMasterRow);
        readGroup.addView(hairline());
        readGradeBox = new LinearLayout(this);
        readGradeBox.setOrientation(LinearLayout.VERTICAL);
        readGradeBox.addView(buildSubSwitch(new Feature(
                "readGradeExcept", "突破名单", "念出来",
                "", Color.rgb(59, 130, 246), "突", true, null)));
        readGradeBox.addView(hairline());
        readGradeBox.addView(buildSubSwitch(new Feature(
                "readGradeFamily", "家人", "念出来",
                "", Color.rgb(59, 130, 246), "家", true, null)));
        readGradeBox.addView(hairline());
        readGradeBox.addView(buildSubSwitch(new Feature(
                "readGradeMention", "@提及", "念出来",
                "", Color.rgb(59, 130, 246), "@", true, null)));
        readGradeBox.addView(hairline());
        readGradeBox.addView(buildSubSwitch(new Feature(
                "readGradeTag", "打标重要", "念出来",
                "", Color.rgb(59, 130, 246), "标", true, null)));
        // v1252: 「普通通知 · 只显示，不念（固定）」
        // 行随分级一起收起——它说的是分级开着时普通
        // 通知的待遇，关着时全部都念、这行不适用。
        readGradeBox.addView(hairline());
        LinearLayout normalRow = new LinearLayout(this);
        normalRow.setOrientation(LinearLayout.HORIZONTAL);
        normalRow.setGravity(Gravity.CENTER_VERTICAL);
        normalRow.setPadding(0, dp(11), 0, dp(11));
        normalRow.addView(flatTexts("普通通知",
                "只显示，不念"));
        TextView fixed = new TextView(this);
        fixed.setText("固定");
        fixed.setTextSize(13);
        fixed.setTextColor(L_SUB);
        normalRow.addView(fixed);
        readGradeBox.addView(normalRow);
        readGroup.addView(readGradeBox);
        sixAdd("speakwhat", readGroup);

        // ---- 验证码组 ----
        LinearLayout vcodeGroup = new LinearLayout(this);
        vcodeGroup.setOrientation(LinearLayout.VERTICAL);
        vcodeGroup.addView(sixText("验证码", 13, L_SUB, true));
        TextView vcodeSub = sixText(
                "验证码不走「只念重要的」分级，开关自己说了算。",
                12.5f, L_SUB, false);
        vcodeSub.setPadding(0, dp(2), 0, dp(6));
        vcodeGroup.addView(vcodeSub);
        final View vcodeRow = buildSubSwitch(new Feature(
                "readVcode", "验证码播报",
                "开着：安全关时念「你的验证码是」逐位拆开；关着不念。安全开着时整条不念。",
                "", Color.rgb(59, 130, 246), "码", true, null));
        readVcodeRow1252 = vcodeRow;
        vcodeGroup.addView(vcodeRow);
        sixAdd("speakwhat", vcodeGroup);

        // v1254: 发声开关只留两个（wei 2026-12-14
        // 定「直接就写个心语发声和摘要发声」）——
        // 心语发声与摘要发声同级、各管各的大类，
        // 互不隶属；两组并列，不是谁的子组。
        // 见 buildVoiceClsGroups1256。
        buildVoiceClsGroups1256();

        // v1254: 脚注两段合为一段（标题取「只管念
        // 不念」）——原「只管出不出声」段并进来，
        // 这里只管念不念。
        sixAddNoteRow("speakwhat", "只管念不念",
                "场景模式、免打扰、安静时段照旧拦时机；"
                        + "仅耳机播报和「我不要社死」的出口也不变；"
                        + "AI 开关关了走哪条路，见管家 › 心语各小类的副文案；"
                        + "语音播报总开关关着时这里全停");
        refreshReadGradeLinkage();
    }

    /** v1254: 声音 › 念什么的发声开关卡（wei
     * 2026-12-14 定「发声开关不用这么细致，直接
     * 就写个心语发声和摘要发声」）——v1253-voice
     * 的「心语出声」卡 8 行（七个 voiceCls_*＋播
     * 报主动提醒）合成一行「心语发声」，「摘要出
     * 声」卡一行改名「摘要发声」；组标题只做分组
     * 说明、不跟行重名（v1252 口径：组标题是话
     * 题，行标题是动作）。两组同级并列、各管
     * 各的大类，心语发声管心语 7 小类＋10 条新功
     * 能＋播报主动提醒（NODE_NUDGE 总闸：关了心
     * 语发声，到时提醒也不念，通知照弹），摘要发
     * 声管摘要三类（收纳／锁屏／快速摘要），互不
     * 隶属、不互相拦。出声行不进 lightAiSubViews
     * （v1248 口径：出声闸不归 AI 总开关管，AI 总
     * 开关关时不置灰）；到家问候管线总开关行
     * （voiceHomeHello）不在此组，在声音 › 到家问
     * 候页首。三层别混：voiceHomeHello 关＝问候管
     * 线全停；aiCls_home 关＝只停现编、固定句兜底；
     * voiceXinyu 关＝只拦出声。
     * v1255: 两卡副文案与行副文案各合成一段放卡
     * 上，行只留标题＋开关（副文案传 ""）；重要
     * 度分级卡与验证码卡经核对、卡副文案与行副
     * 文案意思不同，一字不动。
     * v1256: 五张卡全撤、整页只一张卡（wei
     * 2026-12-15 00:42 定），心语/摘要各成一组，
     * 组标题小字灰色，副文案随组走。 */
    private void buildVoiceClsGroups1256() {
        // ---- 心语组 ----
        LinearLayout xinyuVoiceGroup = new LinearLayout(this);
        xinyuVoiceGroup.setOrientation(LinearLayout.VERTICAL);
        xinyuVoiceGroup.addView(sixText("心语",
                13, L_SUB, true));
        TextView xvSub = sixText(
                "场景心语、今日闲话、到家问候、巡检、下班、恶劣天气、待办 AI 生成档与 10 条新功能，出声都走这一个开关，关了只拦出声、不拦生成。",
                12.5f, L_SUB, false);
        xvSub.setPadding(0, dp(2), 0, dp(6));
        xinyuVoiceGroup.addView(xvSub);
        // v1254: 8 行合成一行「心语发声」（wei 定
        // 「发声开关不用这么细致」）——旧 8 键
        // （七个 voiceCls_*＋voiceScopeNudge）
        // 已合进 voiceXinyu（见 migrateVoice-
        // Switches1254），字形「心」青绿。
        // v1255: 卡副文案与行副文案合成一段放卡
        // 上（wei 2026-12-15 定，两段话说同一件
        // 事等于说两遍）——行只留「心语发声」标题
        // ＋开关，副文案传 ""（buildSubSwitch 的
        // v478 口径：空副文案不留空行）。v1256:
        // 卡撤、组留，副文案随组走。
        View xinyuRow = buildSubSwitch(new Feature(
                "voiceXinyu", "心语发声",
                "",
                "", Color.rgb(13, 159, 138), "心", true,
                null));
        xinyuVoiceRow1256 = xinyuRow;
        xinyuVoiceGroup.addView(xinyuRow);
        // v1264: 天气预报（本地）行——声音这边普版
        // 的入口（本地版是底子；AI 开关开着，报今天/
        // 报明天自动切成 AI 版）。见 buildWxLocal-
        // Row1264。
        xinyuVoiceGroup.addView(hairline());
        wxLocalRow1264 = buildWxLocalRow1264();
        xinyuVoiceGroup.addView(wxLocalRow1264);
        sixAdd("speakwhat", xinyuVoiceGroup);

        // ---- 摘要组 ----
        LinearLayout sumVoiceGroup = new LinearLayout(this);
        sumVoiceGroup.setOrientation(LinearLayout.VERTICAL);
        sumVoiceGroup.addView(sixText("摘要",
                13, L_SUB, true));
        TextView svSub = sixText(
                "收纳摘要、锁屏摘要、快速摘要，出声都走这一个开关，关了只拦出声。",
                12.5f, L_SUB, false);
        svSub.setPadding(0, dp(2), 0, dp(6));
        sumVoiceGroup.addView(svSub);
        // v1254: 一行「摘要发声」（旧键 voiceCls_
        // summary 原值照搬进 voiceSummary，见
        // migrateVoiceSwitches1254），字形「摘」青绿。
        // 两组同级并列、心语与摘要互不隶属。
        // v1255: 同心语卡——卡副文案与行副文案合
        // 成一段放卡上，行只留「摘要发声」标题＋
        // 开关，副文案传 ""（不留空行，见上）。
        // v1256: 卡撤、组留，副文案随组走。
        View voiceRow = buildSubSwitch(new Feature(
                "voiceSummary", "摘要发声",
                "",
                "", Color.rgb(13, 159, 138), "摘", true, null));
        summaryVoiceClsRow = voiceRow;
        sumVoiceGroup.addView(voiceRow);
        sixAdd("speakwhat", sumVoiceGroup);
    }

    /** v1264: 声音 › 念什么 › 心语组「天气预报（本地）」
     * 行——普版入口。设计口径（wei 05:01–05:05 连定）：
     * 天气预报只有一个、播报时间只有一个、源只有一
     * 个；AI 版不是另一套设置，就是管家 › 心语页那
     * 个「天气预报 AI 推荐」开关——开着早上那句加一
     * 句推荐、关了只报本地句。行上只显示当前生效版
     * 本（AI 版/本地版，随开关走）、当前生效源、播
     * 报时间；早上播报时间可点开手动设（时间选择器，
     * 照睡点行样式；本地版与 AI 版共用一个时间），晚
     * 上那句仍跟睡前提醒一起、这里只显示不另设。普
     * 版不另加开关（开关只有管家那边 AI 推荐那一个）。
     * 行随心语发声走（关了只拦出声，行置灰、点灰行
     * 弹「心语发声关着，去打开」）。 */
    private View buildWxLocalRow1264() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        // ---- 主行：标题＋副文案＋自定义源入口＋
        // 报今天/报明天 ----
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(11), 0, dp(2));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView t = new TextView(this);
        t.setText("天气预报（本地）");
        t.setTextSize(15);
        t.setTextColor(L_INK);
        t.setTypeface(t.getTypeface(),
                android.graphics.Typeface.BOLD);
        texts.addView(t);
        TextView s = new TextView(this);
        s.setTextSize(12);
        s.setTextColor(L_SUB);
        s.setPadding(0, dp(2), 0, 0);
        texts.addView(s);
        wxLocalSub1264 = s;
        TextView srcLink = new TextView(this);
        srcLink.setText("自定义源 ›");
        srcLink.setTextSize(12);
        srcLink.setTextColor(Color.rgb(13, 159, 138));
        srcLink.setPadding(0, dp(4), 0, dp(2));
        srcLink.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showWxSrcPicker1264();
            }
        });
        texts.addView(srcLink);
        row.addView(texts);
        row.addView(wxLocalBtn1264("报今天", "today"));
        row.addView(wxLocalBtn1264("报明天", "tomorrow"));
        col.addView(row);
        // ---- 早上播报时间子行（照睡点行样式：点行
        // 弹 24 小时制时间选择器；手动设过才现「清
        // 除」；时间通用的，本地版与 AI 版共用） ----
        LinearLayout mrow = new LinearLayout(this);
        mrow.setOrientation(LinearLayout.HORIZONTAL);
        mrow.setGravity(Gravity.CENTER_VERTICAL);
        mrow.setPadding(0, dp(9), 0, dp(9));
        LinearLayout mtexts = new LinearLayout(this);
        mtexts.setOrientation(LinearLayout.VERTICAL);
        mtexts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView mt = new TextView(this);
        mt.setText("早上播报时间");
        mt.setTextSize(14.5f);
        mt.setTextColor(L_INK);
        mtexts.addView(mt);
        TextView ms = new TextView(this);
        ms.setTextSize(12);
        ms.setTextColor(L_SUB);
        mtexts.addView(ms);
        wxLocalMorningSub1264 = ms;
        mrow.addView(mtexts);
        TextView clear = new TextView(this);
        clear.setText("清除");
        clear.setTextSize(12);
        clear.setTextColor(Color.rgb(11, 126, 110));
        clear.setTypeface(clear.getTypeface(),
                android.graphics.Typeface.BOLD);
        clear.setPadding(dp(8), dp(2), dp(8), dp(2));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                WxMorningFile.clearManual(MainActivity.this);
                MorningReceiver.scheduleWakeForecast(
                        MainActivity.this);
                refreshWxLocalSub1264();
            }
        });
        mrow.addView(clear);
        wxLocalMorningClear1264 = clear;
        TextView badge = new TextView(this);
        badge.setTextSize(11);
        badge.setTextColor(Color.rgb(11, 126, 110));
        badge.setTypeface(badge.getTypeface(),
                android.graphics.Typeface.BOLD);
        badge.setPadding(dp(8), dp(2), dp(8), dp(2));
        badge.setBackground(rounded(
                Color.rgb(224, 243, 239), dp(999)));
        mrow.addView(badge);
        wxLocalMorningBadge1264 = badge;
        TextView chev = new TextView(this);
        chev.setText(" ›");
        chev.setTextSize(18);
        chev.setTextColor(Color.rgb(138, 153, 169));
        mrow.addView(chev);
        mrow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showWxMorningPicker1264();
            }
        });
        col.addView(mrow);
        col.addView(voiceTestFbView("wxlocal"));
        refreshWxLocalSub1264();
        refreshWxLocalLinkage1264();
        return col;
    }

    /** v1264: 普版行「报今天」「报明天」青绿描边
     * pill 钮——照诊断天气预报行 wxTestBtn1262 同
     * 款（描边 #0D9F8A、13 号字、圆角 999）。 */
    private TextView wxLocalBtn1264(String label,
            final String which) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextSize(13);
        btn.setTextColor(Color.rgb(13, 159, 138));
        btn.setPadding(dp(10), dp(6), dp(10), dp(6));
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable
                        .GradientDrawable();
        bg.setColor(Color.TRANSPARENT);
        bg.setStroke(dp(1), Color.rgb(13, 159, 138));
        bg.setCornerRadius(dp(999));
        btn.setBackground(bg);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(6);
        btn.setLayoutParams(lp);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                TextView fb = voiceTestFbLines.get("wxlocal");
                if (fb != null) {
                    fb.setText("已触发，等待结果…");
                }
                sendWxLocalForecast1264(which);
            }
        });
        return btn;
    }

    /** v1264: 普版行手动播报——发 ACTION_WX_FORECAST_
     * PREP（NS 组装播报），带 manualTest（安静时段不
     * 拦、总开关照常拦）与 wxFollowAdvice（非本地段
     * 跟 AI 推荐开关走：开着带推荐句＋新闻段，关着
     * 只报本地句）与 wxlocal 反馈 tag。复用诊断行播
     * 报路；不带诊断测试开关 extra（那两个开关只作
     * 用于诊断页的测试动作）。 */
    private void sendWxLocalForecast1264(String which) {
        try {
            android.content.Intent it =
                    new android.content.Intent(
                            MorningReceiver
                                    .ACTION_WX_FORECAST_PREP);
            it.putExtra(MorningReceiver.EXTRA_MANUAL_TEST,
                    true);
            it.putExtra(MorningReceiver.EXTRA_WX_WHICH,
                    which);
            it.putExtra(
                    MorningReceiver.EXTRA_WX_FOLLOW_ADVICE,
                    true);
            it.putExtra(MorningReceiver.EXTRA_WX_TEST_TAG,
                    "wxlocal");
            sendBroadcast(it);
        } catch (Throwable ignored) {
        }
    }

    /** v1264: 普版行副文案——当前生效版本（AI 版/
     * 本地版，随 AI 推荐开关走）· 当前生效源 · 早
     * 上播报时间（生效早上时间）· 晚上睡前提醒时
     * 间（生效睡点，只显示）。 */
    private String wxLocalSubText1264() {
        try {
            android.content.SharedPreferences places =
                    getSharedPreferences("flymebobo_places",
                            MODE_PRIVATE);
            int wake = MorningReceiver
                    .effectiveWxMorningMin(this, places);
            int bed = MorningReceiver.effectiveBedtimeMin(
                    this, places);
            String ver = MorningReceiver.wxAdviceOn(this)
                    ? "AI 版" : "本地版";
            return "当前：" + ver + " · 源："
                    + wxLocalSrcLabel1264()
                    + " · 早上 " + MorningReceiver.hhmm(wake)
                    + " 报当天，晚上 "
                    + MorningReceiver.hhmm(bed)
                    + " 跟睡前提醒报明天";
        } catch (Throwable t) {
            return "当前：本地版 · 源：和风 · 早上 07:30 "
                    + "报当天，晚上 21:30 跟睡前提醒报明天";
        }
    }

    /** v1264: 当前生效源——读 NS 落的最近命中源
     * （wxLastServedBy，取数时写）；没取过按配置
     * 链显示（自定义就绪 → 自定义；自用 → 彩云；
     * 正式 → 和风，v1266 起发布版主源换成和风）。
     * 自定义只显示「已设置自定义源」＋域名，不回显完整地址/Token。
     * v1266: 双源对比合并份（dual）显示「彩云＋和风」。 */
    private String wxLocalSrcLabel1264() {
        try {
            android.content.SharedPreferences places =
                    getSharedPreferences("flymebobo_places",
                            MODE_PRIVATE);
            String s = places.getString("wxLastServedBy",
                    "");
            if ("caiyun".equals(s)) {
                // v1267: 发布味去彩云——该分支发布
                // 味永不命中（链不写 caiyun），字面
                // 量仍需守卫出 dex。
                if (!FeatureFlags.RELEASE_FLAVOR) {
                    return "彩云";
                }
            }
            if ("qweather".equals(s)) {
                return "和风";
            }
            if ("dual".equals(s)) {
                // v1267: 同上，双源合并份只在自用味。
                if (!FeatureFlags.RELEASE_FLAVOR) {
                    return "彩云＋和风";
                }
            }
            if ("amap".equals(s)) {
                return "高德";
            }
            if ("custom".equals(s)) {
                return wxCustomSrcLabel1264();
            }
            if ("primary".equals(s)) {
                return "主设备";
            }
            if (MorningReceiver.wxCustomReady(this)) {
                return wxCustomSrcLabel1264();
            }
            if (MorningReceiver.WX_FLAVOR_SELFUSE.equals(
                    MorningReceiver.wxFlavor(this))) {
                // v1267: 同上（wxFlavor 发布味恒为
                // release，本分支发布味永不命中）。
                if (!FeatureFlags.RELEASE_FLAVOR) {
                    return "彩云";
                }
            }
            return "和风";
        } catch (Throwable t) {
            return "和风";
        }
    }

    private String wxCustomSrcLabel1264() {
        String d = wxCustomDomain1264();
        return d.isEmpty() ? "已设置自定义源"
                : "已设置自定义源 · " + d;
    }

    /** v1264: 自定义接口地址的域名（只取 host，
     * 绝不回显完整地址/Token、不进日志）。 */
    private String wxCustomDomain1264() {
        try {
            String url = MorningReceiver.wxApiUrl(this);
            if (url == null || url.isEmpty()) {
                return "";
            }
            String h = new java.net.URI(url).getHost();
            if (h != null && !h.isEmpty()) {
                return h;
            }
            String s = url.replaceFirst(
                    "^[a-zA-Z][a-zA-Z0-9+.-]*://", "");
            int cut = s.indexOf('/');
            if (cut > 0) {
                s = s.substring(0, cut);
            }
            int q = s.indexOf('?');
            if (q > 0) {
                s = s.substring(0, q);
            }
            return s;
        } catch (Throwable t) {
            return "";
        }
    }

    /** v1264: 刷新普版行副文案与早上播报时间子行
     * （副文案/徽标/清除钮随值刷新）。 */
    private void refreshWxLocalSub1264() {
        if (wxLocalSub1264 == null) {
            return;
        }
        try {
            wxLocalSub1264.setText(wxLocalSubText1264());
            android.content.SharedPreferences places =
                    getSharedPreferences("flymebobo_places",
                            MODE_PRIVATE);
            int m = MorningReceiver.effectiveWxMorningMin(
                    this, places);
            int src = MorningReceiver.wxMorningSource(
                    this, places);
            String hhmm = MorningReceiver.hhmm(m);
            if (src == 1) {
                wxLocalMorningSub1264.setText("当前生效 "
                        + hhmm + " · 手动设定");
                wxLocalMorningBadge1264.setText("手动");
            } else if (src == 2) {
                wxLocalMorningSub1264.setText("当前生效 "
                        + hhmm + " · 跟学到的起床时间");
                wxLocalMorningBadge1264.setText("已学到");
            } else {
                wxLocalMorningSub1264.setText("当前生效 "
                        + hhmm + " · 暂设，未学到");
                wxLocalMorningBadge1264.setText("暂设");
            }
            if (wxLocalMorningClear1264 != null) {
                wxLocalMorningClear1264.setVisibility(
                        src == 1 ? View.VISIBLE
                                : View.GONE);
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1264: 普版行灰行点按拦截——心语发声关着时
     * 点行不走按钮、改弹「心语发声关着，去打开」提
     * 示；开着时放行。照 AI 总开关灰行拦截 aiGrey-
     * TouchBlock 同款写法。 */
    private final View.OnTouchListener wxLocalGreyTouch1264 =
            new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v,
                        android.view.MotionEvent ev) {
                    if (isOn("voiceXinyu")) {
                        return false;
                    }
                    if (ev.getActionMasked()
                            == android.view.MotionEvent
                                    .ACTION_UP) {
                        showVoiceXinyuOffPrompt1264();
                    }
                    return true;
                }
            };

    /** v1264: 点灰行提示——心语发声关着时，点普版
     * 行弹本提示；「去打开」滚到本页心语组的心语发
     * 声行并闪烁定位（开关就在本页，照 AI 总开关灰
     * 行提示的同款写法，落点不同）。 */
    private void showVoiceXinyuOffPrompt1264() {
        SettingsUi.showConfirm(this, "心语发声关着",
                "天气预报（本地）要出声，得先把心语发声打开。",
                "去打开", false, new Runnable() {
                    @Override
                    public void run() {
                        if (xinyuVoiceRow1256 != null) {
                            xinyuVoiceRow1256.post(
                                    new Runnable() {
                                        @Override
                                        public void run() {
                                            scrollToView(
                                                    xinyuVoiceRow1256);
                                            flashView(
                                                    xinyuVoiceRow1256);
                                        }
                                    });
                        }
                    }
                });
    }

    /** v1264: 普版行置灰联动——语音播报总开关关
     * 时整行禁掉（同页里其他行口径，点按无反应）；
     * 总开关开、心语发声关时行置灰、后代禁交互、
     * 行本体接点按拦截（点灰行弹「去打开」提示，
     * 照 refreshAiLinkage 同款写法）。 */
    private void refreshWxLocalLinkage1264() {
        if (wxLocalRow1264 == null) {
            return;
        }
        boolean voiceOn = isOn("voiceAnnounce");
        boolean xinyuOn = isOn("voiceXinyu");
        boolean on = voiceOn && xinyuOn;
        wxLocalRow1264.setAlpha(on ? 1f : 0.45f);
        if (!voiceOn) {
            wxLocalRow1264.setOnTouchListener(null);
            setViewTreeEnabled(wxLocalRow1264, false);
        } else if (!xinyuOn) {
            wxLocalRow1264.setOnTouchListener(
                    wxLocalGreyTouch1264);
            setAiGreyTreeEnabled(wxLocalRow1264, false);
        } else {
            wxLocalRow1264.setOnTouchListener(null);
            setViewTreeEnabled(wxLocalRow1264, true);
        }
    }

    /** v1264: 早上播报时间选择器（24 小时制）——
     * 初始值为当前生效早上时间；选完记手动值、重
     * 排早上预报闹钟（本地版与 AI 版共用一个时间）、
     * 刷新行。 */
    private void showWxMorningPicker1264() {
        try {
            android.content.SharedPreferences places =
                    getSharedPreferences("flymebobo_places",
                            MODE_PRIVATE);
            int cur = MorningReceiver.effectiveWxMorningMin(
                    this, places);
            android.app.TimePickerDialog dlg =
                    new android.app.TimePickerDialog(this,
                            new android.app.TimePickerDialog
                                    .OnTimeSetListener() {
                                @Override
                                public void onTimeSet(
                                        android.widget.TimePicker
                                                v,
                                        int h, int m) {
                                    WxMorningFile.setManual(
                                            MainActivity.this,
                                            h * 60 + m);
                                    MorningReceiver
                                            .scheduleWakeForecast(
                                                    MainActivity.this);
                                    refreshWxLocalSub1264();
                                }
                            }, cur / 60, cur % 60, true);
            dlg.setTitle("早上播报时间");
            dlg.show();
        } catch (Throwable ignored) {
        }
    }

    /** v1266: 隐藏开关弹窗——关于弹窗里点版本号
     * 7 下进（wei 05:44 定）。只有双源对比一个
     * 开关（与底页里那行同一个键文件
     * flymebobo_wxdual）；正式版底页里不显示这
     * 行，只能从这里进。拨动后立即按新链重拉一
     * 次（60 秒节流照常守）。 */
    private void showWxDualHidden1266() {
        // v1267: 发布味去彩云——双源对比开关整
        // 个去掉（发布味无彩云 Key，开关打开也
        // 跑不了对比）；点 7 下版本号在发布味无
        // 事发生。自用味原样。
        if (!FeatureFlags.RELEASE_FLAVOR) {
            try {
                LinearLayout box = new LinearLayout(this);
                box.setOrientation(LinearLayout.VERTICAL);
                final QuietSwitchRow[] dualHolder =
                        new QuietSwitchRow[1];
                dualHolder[0] = new QuietSwitchRow("双源对比",
                        "降雨听彩云、温度听和风；默认关。"
                                + "正式包没有彩云 Key，打开也"
                                + "跑不了对比。",
                        WxDualFile.isDualOn(this),
                        new Runnable() {
                            @Override
                            public void run() {
                                WxDualFile.setDualOn(
                                        MainActivity.this,
                                        dualHolder[0].on);
                                requestTodayWeatherNow1265();
                            }
                        });
                box.addView(dualHolder[0].row);
                SettingsUi.showForm(this, "隐藏开关",
                        "点 7 下版本号进来的开关",
                        box, "关闭", null);
            } catch (Throwable ignored) {
            }
        }
    }

    /** v1264: 自定义源选择弹窗——内置链 / 自定义
     * 二选一。复用 v977 wxSrc/wxApiUrl 机制与存
     * 储，不另起一套键；地址加密存 flymebobo_
     * morning（AiKey 密文，同 wxApiUrl 读口径），
     * 选择本身经 SettingsStore 镜像同步给 SystemUI
     *（地址绝不进镜像、不进备份、不进日志——只打
     * 域名）。选了自定义就优先于内置链（v977 口
     * 径不变）；选回内置则按自用/正式 flavor 走。
     * v1265: 三选一——自定义组里加「自用（彩云）」
     *（与粘贴地址并列，走他的彩云源，自用 Key，
     * 彩云优先、高德兜底，与内置链自用味同一条
     * 链）。保存后立即触发一次今日天气重拉（面
     * 板当场跟新源）。 */
    private void showWxSrcPicker1264() {
        try {
            // 0=内置链，1=自用（彩云），2=自定义（粘贴地址）。
            String cur = MorningReceiver.wxSource(this);
            final int curMode = MorningReceiver
                    .WX_SRC_SELFUSE.equals(cur) ? 1
                    : MorningReceiver.WX_SRC_CUSTOM
                            .equals(cur) ? 2 : 0;
            final int[] selMode = new int[]{curMode};
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            // v1267: 发布味去彩云——内置链副文案
            // 发布味只写正式那半句。
            String builtinSub;
            if (FeatureFlags.RELEASE_FLAVOR) {
                builtinSub = "正式：和风优先 · 高德兜底";
            } else {
                builtinSub = "自用：彩云优先 · 高德兜底；"
                        + "正式：和风优先 · 高德兜底";
            }
            final View builtinRow =
                    wxSrcOptRow1264(box, "内置链",
                            builtinSub,
                            curMode == 0);
            // v1266: 双源对比开关行（内置链组里）——自
            // 用才显示；正式版底页里不显示（wei 05:44
            // 定），正式版从关于弹窗点版本号 7 下进隐
            // 藏开关。开着自用同时拉和风和彩云、降雨
            // 听彩云、温度听和风；关着自用回落彩云优
            // 先、高德兜底。拨动后立即按新链重拉一次
            // （60 秒节流照常守，见 requestToday-
            // WeatherNow1265）。
            // v1267: 发布味去彩云——双源对比整行与
            // 隐藏入口都去掉（发布味无彩云 Key，
            // 开关打开也跑不了对比）；自用味原样。
            if (!FeatureFlags.RELEASE_FLAVOR) {
                if (MorningReceiver.WX_FLAVOR_SELFUSE.equals(
                        MorningReceiver.wxFlavor(this))) {
                    final QuietSwitchRow[] dualHolder =
                            new QuietSwitchRow[1];
                    dualHolder[0] = new QuietSwitchRow("双源对比",
                            "降雨听彩云、温度听和风；默认关",
                            WxDualFile.isDualOn(this),
                            new Runnable() {
                                @Override
                                public void run() {
                                    WxDualFile.setDualOn(
                                            MainActivity.this,
                                            dualHolder[0].on);
                                    requestTodayWeatherNow1265();
                                }
                            });
                    box.addView(dualHolder[0].row);
                }
            }
            // v1267: 发布味去彩云——「自用（彩云）」
            // 行整行去掉（发布包没有彩云 Key，点
            // 了也没用）；自用味原样。release 里
            // selfuseRow 为 null，refreshWxSrcOpt1264
            // 吞 null（见该方法首行守卫），其余行
            // 点选照常。
            final View selfuseRow;
            if (!FeatureFlags.RELEASE_FLAVOR) {
                selfuseRow = wxSrcOptRow1264(box, "自用（彩云）",
                        null,
                        curMode == 1);
            } else {
                selfuseRow = null;
            }
            final android.widget.EditText urlInput =
                    new android.widget.EditText(this);
            urlInput.setHint("粘贴完整接口地址，"
                    + "可带自己的 Token、"
                    + "{lat}/{lon} 占位符");
            urlInput.setTextSize(13);
            urlInput.setSingleLine(true);
            urlInput.setInputType(
                    android.text.InputType.TYPE_CLASS_TEXT
                            | android.text.InputType
                                    .TYPE_TEXT_VARIATION_URI);
            urlInput.setPadding(dp(12), dp(10),
                    dp(12), dp(10));
            urlInput.setEnabled(curMode == 2);
            final TextView curLine = new TextView(this);
            curLine.setTextSize(12);
            curLine.setTextColor(L_SUB);
            curLine.setPadding(0, dp(2), 0, dp(2));
            if (curMode == 2) {
                String d = wxCustomDomain1264();
                curLine.setText(d.isEmpty()
                        ? "当前：已设置自定义源"
                        : "当前自定义源：" + d
                                + "（地址含 Token，不回显）");
            } else if (curMode == 1) {
                // v1267: 发布味无此行（curMode 发布
                // 味永不为 1，字面量仍需守卫出 dex）。
                if (!FeatureFlags.RELEASE_FLAVOR) {
                    curLine.setText("当前：自用（彩云）");
                }
            } else {
                curLine.setText("当前：内置链");
            }
            final View customRow =
                    wxSrcOptRow1264(box, "自定义",
                            "粘贴完整接口地址；选了自定义"
                                    + "就优先于内置链",
                            curMode == 2);
            box.addView(curLine);
            box.addView(urlInput);
            builtinRow.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            selMode[0] = 0;
                            urlInput.setEnabled(false);
                            refreshWxSrcOpt1264(builtinRow,
                                    true);
                            refreshWxSrcOpt1264(selfuseRow,
                                    false);
                            refreshWxSrcOpt1264(customRow,
                                    false);
                        }
                    });
            // v1267: 同上——行不存在时不挂监听（null
            // 行 setOnClickListener 会抛，整段守卫）。
            if (!FeatureFlags.RELEASE_FLAVOR) {
                selfuseRow.setOnClickListener(
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                selMode[0] = 1;
                                urlInput.setEnabled(false);
                                refreshWxSrcOpt1264(builtinRow,
                                        false);
                                refreshWxSrcOpt1264(selfuseRow,
                                        true);
                                refreshWxSrcOpt1264(customRow,
                                        false);
                            }
                        });
            }
            customRow.setOnClickListener(
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            selMode[0] = 2;
                            urlInput.setEnabled(true);
                            refreshWxSrcOpt1264(builtinRow,
                                    false);
                            refreshWxSrcOpt1264(selfuseRow,
                                    false);
                            refreshWxSrcOpt1264(customRow,
                                    true);
                            urlInput.requestFocus();
                        }
                    });
            // v1267: 发布味去彩云——选源弹窗副文案
            // 不再提「自用」（发布味没这个选项）；
            // 自用味原样。
            String pickerSub;
            if (FeatureFlags.RELEASE_FLAVOR) {
                pickerSub = "选源：内置链或自定义接口";
            } else {
                pickerSub = "选源：内置链、自用或自定义接口";
            }
            SettingsUi.showForm(this, "天气预报数据源",
                    pickerSub, box, "保存",
                    new Runnable() {
                        @Override
                        public void run() {
                            saveWxSrc1264(selMode[0],
                                    urlInput.getText()
                                            .toString());
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    /** v1264: 选源弹窗里的选项行——标题＋副文案＋
     * 右端选中态（●/○）。选中态记在行本体的 tag
     * 里（refreshWxSrcOpt1264 读它刷新）。 */
    private View wxSrcOptRow1264(LinearLayout parent,
            String title, String sub, boolean selected) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15);
        t.setTextColor(L_INK);
        t.setTypeface(t.getTypeface(),
                android.graphics.Typeface.BOLD);
        texts.addView(t);
        // A-1321: 副文案已删的行不建副文案行。
        if (sub != null && !sub.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextSize(12);
            s.setTextColor(L_SUB);
            texts.addView(s);
        }
        row.addView(texts);
        TextView mark = new TextView(this);
        mark.setTextSize(16);
        mark.setTextColor(selected
                ? Color.rgb(13, 159, 138) : L_SUB);
        mark.setText(selected ? "●" : "○");
        row.addView(mark);
        row.setTag(mark);
        parent.addView(row);
        return row;
    }

    private void refreshWxSrcOpt1264(View row,
            boolean selected) {
        // v1267: 发布味自用行不存在（null），点选
        // 其余行时直接跳过。
        if (row == null) {
            return;
        }
        try {
            TextView mark = (TextView) row.getTag();
            mark.setTextColor(selected
                    ? Color.rgb(13, 159, 138) : L_SUB);
            mark.setText(selected ? "●" : "○");
        } catch (Throwable ignored) {
        }
    }

    /** v1264: 保存选源——内置：只写 wxSrc（旧自定
     * 义地址留着，下次选回自定义不用重贴）；自定
     * 义：地址须是 http(s) 开头且带 {lat} 与 {lon}
     * 占位符，不合格式不保存、弹提示说明格式。地
     * 址加密存（AiKey 密文），选择经镜像同步；日
     * 志只打域名，绝不打完整地址。
     * v1265: 三档（0=内置链，1=自用（彩云），2=
     * 自定义）；保存后立即发一次今日天气重拉，
     * 面板当场跟新源（NS 侧收到即按新源取数回
     * 送，面板 onTodayWeather 重建）。 */
    private void saveWxSrc1264(int mode, String url) {
        try {
            if (mode == 0) {
                MorningReceiver.prefs(this).edit()
                        .putString(MorningReceiver.PREF_WX_SRC,
                                MorningReceiver
                                        .WX_SRC_OPENMETEO)
                        .commit();
                SettingsStore.syncWxSrcMirror(this,
                        MorningReceiver.WX_SRC_OPENMETEO,
                        "wxlocal1264");
                FileLog.i("Wx src saved builtin");
                refreshWxLocalSub1264();
                requestTodayWeatherNow1265();
                return;
            }
            if (mode == 1) {
                MorningReceiver.prefs(this).edit()
                        .putString(MorningReceiver.PREF_WX_SRC,
                                MorningReceiver
                                        .WX_SRC_SELFUSE)
                        .commit();
                SettingsStore.syncWxSrcMirror(this,
                        MorningReceiver.WX_SRC_SELFUSE,
                        "wxlocal1265");
                FileLog.i("Wx src saved selfuse");
                refreshWxLocalSub1264();
                requestTodayWeatherNow1265();
                return;
            }
            String u = url == null ? "" : url.trim();
            if (!u.startsWith("http://")
                    && !u.startsWith("https://")) {
                SettingsUi.showConfirm(this, "地址不对",
                        "自定义接口地址要以 http:// 或 "
                                + "https:// 开头，记得粘贴"
                                + "完整地址。",
                        "知道了", false, null);
                return;
            }
            if (!u.contains("{lat}")
                    || !u.contains("{lon}")) {
                // v1267: 发布味去彩云——报错提示里
                // 不拿彩云举例（经度在前）；自用味
                // 原样。
                String badUrlMsg;
                if (FeatureFlags.RELEASE_FLAVOR) {
                    badUrlMsg = "自定义接口地址里要带 {lat} 与 "
                            + "{lon} 占位符，取数时按当"
                            + "前坐标替换（经度在前写 "
                            + "{lon},{lat}）。";
                } else {
                    badUrlMsg = "自定义接口地址里要带 {lat} 与 "
                            + "{lon} 占位符，取数时按当"
                            + "前坐标替换（彩云就是经度"
                            + "在前写 {lon},{lat}）。";
                }
                SettingsUi.showConfirm(this, "地址不对",
                        badUrlMsg,
                        "知道了", false, null);
                return;
            }
            MorningReceiver.prefs(this).edit()
                    .putString(MorningReceiver.PREF_WX_SRC,
                            MorningReceiver.WX_SRC_CUSTOM)
                    .putString(MorningReceiver.PREF_WX_URL,
                            AiKey.encrypt(u))
                    .commit();
            SettingsStore.syncWxSrcMirror(this,
                    MorningReceiver.WX_SRC_CUSTOM,
                    "wxlocal1264");
            String d = wxCustomDomain1264();
            FileLog.i("Wx src saved custom domain=" + d);
            refreshWxLocalSub1264();
            requestTodayWeatherNow1265();
        } catch (Throwable ignored) {
        }
    }

    /** v1265: 选源保存后立即重拉今日天气——面板
     * 跟随新源当场刷新（NS 收到即按新源取数回
     * 送；NS 侧这个请求不节流，面板自己的 60 秒
     * 节流只管面板自己发的请求）。 */
    private void requestTodayWeatherNow1265() {
        try {
            sendBroadcast(new android.content.Intent(
                    MorningReceiver.ACTION_TODAY_WEATHER_REQ));
        } catch (Throwable ignored) {
        }
    }

    /** v1245: 播报选择页联动——四类开关盒 + 普通固定
     * 行在「只念重要的」总开关关时收起（总开关关着
     * 时全部都念，四类无意义）；点开总开关自动展开，
     * 关掉自动收起。v1252: 由置灰改收起（预览定版）。
     */
    private void refreshReadGradeLinkage() {
        boolean readOn = isOn("readImpOnly");
        if (readGradeBox != null) {
            readGradeBox.setVisibility(
                    readOn ? View.VISIBLE : View.GONE);
        }
    }

    /** v1248: 心语七小类 AI 开关行（管家 › 心语大类
     * 页，预览样机）——每小类一个 AI 开关
     * （aiCls_<小类>，默认全开），是 AI 总开关
     * aiEnabled 之下的二级开关；关了走哪条路见
     * XinyuCls.OFF_LINES。行登记进
     * lightAiSubViews，AI 总开关关时随
     * refreshAiLinkage 置灰。v1250: 摘要摘出（九
     * 变八），aiCls_summary 改归管家 › 摘要页。
     * v1253：早报小类随早报线摘除（八变七）。v1257：
     * 巡检/下班并入场景心语（wei 2026-12-15 定，
     * 七变五），「按记忆长出来的新功能」整组撤
     * 掉；12 条只在后台由场景心语统一管理，页面
     * 不展示（分流见 handleScenePrep）。 */
    private void buildXinyuClsRows1248() {
        sixAdd("xinyu", sixText("语音小类 · 每小类一个 AI 开关",
                13, L_SUB, true));
        String[][] rows = {
                {"scene", "场景心语", ""},
                {"chat", "今日闲话", "想到什么说什么"},
                {"home", "到家问候", "心语现编一句 · 最低优先"},
                {"weather", "恶劣天气", "台风级才开口"},
                {"todoai", "待办提醒 · AI 生成档", "AI 生成那档归心语"},
        };
        String[] glyphs = {"景", "闲", "家",
                "雨", "办"};
        for (int i = 0; i < rows.length; i++) {
            String id = rows[i][0];
            String off169 = XinyuCls.offLineOf(id);
            View row = buildSubSwitch(new Feature(
                    "aiCls_" + id, rows[i][1],
                    rows[i][2].isEmpty() ? off169
                            : rows[i][2] + " · " + off169,
                    "", Color.rgb(13, 159, 138), glyphs[i],
                    true, null));
            lightAiSubViews.put("aiCls_" + id, row);
            sixAdd("xinyu", row);
        }
        // v1252: 「人设」「语气」两行自心语页撤掉（人
        // 设、语气本身不变，入口仍在管家 › 提示词页）；
        // 只 head 这两行的「管控小类」节题随之一并撤
        // 掉（下面没行了，留着是空头）。
        // v1257: 12 条并入场景心语（wei 2026-12-15
        // 定）——v1254 的新功能区整组撤掉（组题、副
        // 文案、10 行全撤；巡检/下班两行见上，已撤）；
        // 12 条页面不展示、不贴标签，只在后台由场景
        // 心语那一个 AI 开关统一管理；提示词简报键、
        // 取数口、场景分流都留着，走场景心语那条线
        // （分流见 NotificationService.handleScene-
        // Prep）；出声走声音 › 念什么的「心语发声」。
    }

    /** v1257: 充电提醒独立成组（wei 2026-12-15 定，
     * 照预览「心语页与首页周结卡片预览」）——心语
     * 页语音小类之后、开口时机组之前；组标题「充
     * 电提醒」，副文案原文；组内两档选择（低电量
     * 10/15/20/25/30%、充满 80/90/95/100%），档
     * 位可点着换；归心语管、没有单独开关，关心语
     * 总开关才停（组登记进 lightAiSubViews，随
     * refreshAiLinkage 置灰；关场景心语不变灰、不
     * 停）。触发与播报逻辑沿用现有充电提醒实现
     * （档位键 batteryLowPct/batteryFullPct，默认
     * 20/100 不动；开口时机子页里那份也留着，同
     * 键双入口）。提示行只在总开关关时现身
     * （updateChargeNote1257，拨总开关时刷）。 */
    private LinearLayout buildChargeRemindGroup1257() {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams glp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = dp(10);
        g.setLayoutParams(glp);
        g.addView(sixText("充电提醒", 15, L_INK, true));
        TextView sub = sixText(
                "归心语管、没有单独开关：心语总开关开着就提醒。低电量提醒充电，充到设定值提醒拔掉；免打扰、安静时段、游戏影视场景里先憋着。",
                12.5f, L_SUB, false);
        sub.setPadding(0, dp(3), 0, dp(6));
        g.addView(sub);
        g.addView(sixText("低电量提醒", 13, L_SUB, true));
        g.addView(thresholdChips1257(
                new int[]{10, 15, 20, 25, 30},
                XinyuPeopleTodo.batteryLowPct(this), true));
        TextView fullLabel = sixText("充满提醒", 13, L_SUB, true);
        fullLabel.setPadding(0, dp(12), 0, 0);
        g.addView(fullLabel);
        g.addView(thresholdChips1257(
                new int[]{80, 90, 95, 100},
                XinyuPeopleTodo.batteryFullPct(this), false));
        TextView note = new TextView(this);
        note.setText(
                "心语总开关关着：充电提醒也停。场景心语关不关，不影响它。");
        note.setTextSize(12.5f);
        note.setTextColor(Color.rgb(138, 90, 18));
        GradientDrawable noteBg = new GradientDrawable();
        noteBg.setColor(Color.rgb(253, 243, 227));
        noteBg.setCornerRadius(dp(12));
        note.setBackground(noteBg);
        note.setPadding(dp(12), dp(9), dp(12), dp(9));
        LinearLayout.LayoutParams nlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(10);
        note.setLayoutParams(nlp);
        note.setVisibility(View.GONE);
        g.addView(note);
        chargeRemindNote1257 = note;
        return g;
    }

    /** v1257: 充电档位 chips（照 XinyuEnhActivity.
     * thresholdChips 的样式与键：横排、weight 均
     * 分，选中墨底白字粗体、未选透明＋细线描边＋
     * 副色字；点中即落盘并当场重绘本行）。 */
    private LinearLayout thresholdChips1257(
            final int[] values, int selected,
            final boolean low) {
        final LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams chLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        chLp.topMargin = dp(8);
        chips.setLayoutParams(chLp);
        for (int i = 0; i < values.length; i++) {
            final int v = values[i];
            TextView chip = new TextView(this);
            chip.setText(v + "%");
            chip.setTextSize(13);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(4), dp(8), dp(4), dp(8));
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f);
            if (i > 0) {
                lp.leftMargin = dp(8);
            }
            chip.setLayoutParams(lp);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    int lo = low ? v
                            : XinyuPeopleTodo.batteryLowPct(
                                    MainActivity.this);
                    int full = low
                            ? XinyuPeopleTodo.batteryFullPct(
                                    MainActivity.this) : v;
                    XinyuPeopleTodo.setBatteryThresholds(
                            MainActivity.this, lo, full);
                    paintThresholdChips1257(chips, values, v);
                }
            });
            chips.addView(chip);
        }
        paintThresholdChips1257(chips, values, selected);
        return chips;
    }

    private void paintThresholdChips1257(
            LinearLayout chips, int[] values, int selected) {
        for (int i = 0; i < chips.getChildCount()
                && i < values.length; i++) {
            TextView chip = (TextView) chips.getChildAt(i);
            boolean sel = values[i] == selected;
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(sel ? L_INK : Color.TRANSPARENT);
            bg.setCornerRadius(dp(999));
            if (!sel) {
                bg.setStroke(Math.max(1, dp(1) / 2), L_LINE);
            }
            chip.setBackground(bg);
            chip.setTextColor(sel ? Color.WHITE : L_SUB);
            chip.setTypeface(android.graphics.Typeface.DEFAULT,
                    sel ? android.graphics.Typeface.BOLD
                            : android.graphics.Typeface.NORMAL);
        }
    }

    /** v1257: 充电提示行只在心语总开关关时现身
     * （预览口径）；建组与拨总开关两处都刷。 */
    private void updateChargeNote1257() {
        if (chargeRemindNote1257 == null) {
            return;
        }
        chargeRemindNote1257.setVisibility(
                isOn("aiEnabled") ? View.GONE : View.VISIBLE);
    }

    // v1253-voice: buildXinyuVoiceRows1249 已删——
    // 出声开关区全部搬回声音：七个 voiceCls_* 行 +
    // 播报主动提醒行见 buildVoiceClsGroups1256（声
    // 音 › 念什么），到家问候管线总开关行见声音
    // › 到家问候页首；心语页只留 AI 开关。
    // v1254: 8 行再合成一行「心语发声」（见
    // buildVoiceClsGroups1256 与 migrateVoice-
    // Switches1254）。

    /** v1250: 管家 › 摘要页的收纳摘要 AI 开关（原管
     * 家 › 心语页的 aiCls_summary 行，键与语义不
     * 变，只挪页）。v1253-voice: 出声开关
     * （voiceCls_summary）已搬去声音 › 念什么
     * （见 buildVoiceClsGroups1256）。v1254: 出声
     * 开关改名 voiceSummary（原值照搬）。分工（任务
     * 4a）：aiSummary 是总闸（关了 BubbleWindow
     * 根本不发请求，见本页上方 aiSummary 行副文
     * 案）；aiCls_summary 是 AI 写还是规则版选择
     * （关了照发请求、走规则版摘要，NS 的
     * ruleSummaryText 兜底）；voiceSummary 只
     * 拦出声。AI 总开关关了摘要 AI 档停：请求入
     * 口 BubbleWindow.maybeRequestAi 本就以
     * aiEnabled 为闸，aiCls_summary 行另随
     * refreshAiLinkage 置灰；规则版兜底口径按摘要
     * 大类自己的开关走，不走心语总闸 aiTodayLine
     * ——NS 的摘要分支只读 aiCls_summary，不读
     * aiTodayLine。 */
    private void buildSummaryClsRows1250() {
        sixAdd("summary", sixText("收纳摘要 · AI 写还是规则版",
                13, L_SUB, true));
        View aiRow = buildSubSwitch(new Feature(
                "aiCls_summary", "收纳摘要",
                "AI 写一句话总结；关了照发请求、走规则版摘要",
                "", Color.rgb(13, 159, 138), "摘", true, null));
        lightAiSubViews.put("aiCls_summary", aiRow);
        summaryAiClsRow = aiRow;
        sixAdd("summary", aiRow);
    }

    /** v1248: 声音 › 到时提醒页（新增页）——到时提醒
     * 大类六个小类的出声开关（voiceTimed_<小类>，
     * 默认全开），全部本地固定句、不走 AI、不占
     * AI 预算、不受 AI 总开关管。
     * v1249: 下载完成已撤（剩五小类）——与念什么
     * 的 voiceScopeDownload 同路两道门，合进
     * voiceScopeDownload；票务开关不动（等票务线
     * 验证后补）。 */
    private void buildTimedRemindPage1248() {
        LinearLayout card = sixCard();
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        card.addView(sixText("到时提醒", 15, L_INK, true));
        TextView sub = sixText(
                "到点说一句 · 本地固定句档，不走 AI、不占 AI 预算。",
                12.5f, L_SUB, false);
        sub.setPadding(0, dp(2), 0, dp(6));
        card.addView(sub);
        String[][] rows = {
                {"todo", "待办提醒 · 固定句档",
                        "AI 生成档关了回落到这里，到点照样提醒"},
                {"charge", "充电提醒",
                        "低电 20% / 充满 100% · 纯本地"},
                {"storage", "存储提醒",
                        "剩余 <1GB、每日一次、须亮屏"},
                {"screen", "长屏提醒",
                        "连续亮屏≥2 小时且在家/在公司"},
                {"ticket", "票务提醒",
                        "管出行场景开口那句；倒数播报另有开关"},
        };
        String[] glyphs = {"办", "电", "存", "屏", "票", "载"};
        for (int i = 0; i < rows.length; i++) {
            String id = rows[i][0];
            View row = buildSubSwitch(new Feature(
                    "voiceTimed_" + id, rows[i][1],
                    rows[i][2],
                    "", Color.rgb(217, 126, 22), glyphs[i],
                    true, null));
            if ("ticket".equals(id)) {
                timedTicketRow1257 = row;
            }
            card.addView(row);
            card.addView(hairline());
        }
        // v1257: 票务倒数播报（wei 2026-12-14 定每 15
        // 分钟倒数＋播报开关默认开，并进 v1257）——
        // 每 15 分钟念一次还有多久发车；关了只弹通
        // 知不念。只念不闪，不走药丸闪链、不走气泡
        // 显示三档，发车点本身不发一轮（见 Info-
        // RemindReceiver + BubbleWindow.speakTicket-
        // Countdown）。
        timedTicketCountdownRow1257 = buildSubSwitch(new Feature(
                "voiceTicketCountdown", "票务倒数播报",
                "每 15 分钟念一次还有多久发车；关了只弹通知不念",
                "", Color.rgb(217, 126, 22), "倒",
                true, null));
        card.addView(timedTicketCountdownRow1257);
        card.addView(hairline());
        sixAdd("timedremind", card);
        sixAddNoteRow("timedremind", "不受 AI 总开关管",
                "到时提醒全是本地固定句；场景模式、免打扰、安静时段照旧拦时机");
    }

    /** v1248: 设置页「地址」行（记忆本区「教它记住」
     * 取消，改成这行）——只记家和公司，不记常去
     * 的地方；是手动：点按钮才记，不自动学、不自
     * 动登记。v1251: 按钮改直接记、不跳页（当场走
     * PlaceRegister 共用登记）；行里加结果显示区
     * （进页读一次、点完即时刷），只给地名 + WiFi
     * + 指纹个数，不亮原始经纬度。 */
    private View buildAddressRow1248() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackground(rounded(Color.WHITE, dp(14)));
        row.setPadding(dp(14), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams rlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        row.setLayoutParams(rlp);
        TextView t = new TextView(this);
        t.setText("地址");
        t.setTextSize(15);
        t.setTextColor(Color.rgb(22, 34, 46));
        t.setTypeface(t.getTypeface(),
                android.graphics.Typeface.BOLD);
        row.addView(t);
        TextView s2 = new TextView(this);
        s2.setText("只记家和公司 · 点按钮才记，不自动学、不自动登记");
        s2.setTextSize(12.5f);
        s2.setTextColor(L_SUB);
        s2.setPadding(0, dp(2), 0, dp(8));
        row.addView(s2);
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        addressHomeBtn1251 = addressButton1248("记住家", "home");
        addressWorkBtn1251 = addressButton1248("记住公司", "work");
        btns.addView(addressHomeBtn1251);
        btns.addView(addressWorkBtn1251);
        row.addView(btns);
        // v1251: 结果显示区——进设置页就读一次并显示，
        // 点完按钮即时刷新为刚那次的结果。
        addressResult1251 = new TextView(this);
        addressResult1251.setTextSize(12.5f);
        addressResult1251.setTextColor(L_SUB);
        addressResult1251.setLineSpacing(0, 1.4f);
        addressResult1251.setPadding(0, dp(8), 0, 0);
        row.addView(addressResult1251);
        refreshAddressRow1251();
        return row;
    }

    private View addressButton1248(String label,
            final String place) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextSize(14);
        b.setTextColor(Color.WHITE);
        b.setTypeface(b.getTypeface(),
                android.graphics.Typeface.BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(16), dp(9), dp(16), dp(9));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.rgb(13, 159, 138));
        bg.setCornerRadius(dp(999));
        b.setBackground(bg);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(10);
        b.setLayoutParams(lp);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runPlaceRegister1251(place);
            }
        });
        return b;
    }

    /** v1251: 地址行直接登记——当场走 PlaceRegister
     * （精确定位校验 → 后台 setHomeHere/setWorkHere
     * + registerPlaceEnv → 回主线程刷地址行）。登
     * 记跑后台线程时行上显示「正在记住家…」，按
     * 钮暂不可重按；授权后自动重跑靠 6351 回调 +
     * pendingPlace1251（见 onRequestPermissions-
     * Result）。 */
    private void runPlaceRegister1251(final String prefix) {
        if (addressBusy1251) {
            return;
        }
        final boolean home = "home".equals(prefix);
        final String label = home ? "家" : "公司";
        PlaceRegister.register(this, prefix,
                new PlaceRegister.Callback() {
                    @Override public void onSetting() {
                        addressBusy1251 = true;
                        setAddressBusy1251(true);
                        if (addressResult1251 != null) {
                            addressResult1251.setText(
                                    "正在记住" + label + "…");
                        }
                    }

                    @Override public void onNeedPermission(
                            String hint) {
                        pendingPlace1251 = prefix;
                        if (addressResult1251 != null) {
                            addressResult1251.setText(hint);
                        }
                    }

                    @Override public void onDone(int code,
                            MorningReceiver.HomeHere out,
                            int[] reg, String hint) {
                        addressBusy1251 = false;
                        setAddressBusy1251(false);
                        if (code == MorningReceiver.SET_HOME_OK) {
                            // 成功：显示区按刚那次的落盘
                            // 结果重读（地名/WiFi/指纹
                            // 个数/登记时间），不直接贴
                            // hint——显示口径与进页读一
                            // 次同一份。
                            refreshAddressRow1251();
                        } else {
                            // 失败：按码给话（PlaceRegister
                            // 里沿用 onSetPlace1221 的四句）。
                            if (addressResult1251 != null) {
                                addressResult1251.setText(hint);
                            }
                        }
                    }
                });
    }

    private void setAddressBusy1251(boolean busy) {
        if (addressHomeBtn1251 != null) {
            addressHomeBtn1251.setEnabled(!busy);
            addressHomeBtn1251.setAlpha(busy ? 0.5f : 1f);
        }
        if (addressWorkBtn1251 != null) {
            addressWorkBtn1251.setEnabled(!busy);
            addressWorkBtn1251.setAlpha(busy ? 0.5f : 1f);
        }
    }

    /** v1251: 地址行显示区刷新——进设置页读一次、
     * 点完按钮即时刷。数据现成：XinyuEnh.homePlace/
     * workPlace（has/text/manual/wifiSsid）+
     * ManRegFile.read（cellFp/wifiFp/btFp/regAt，
     * 逗号串切分数个数）。只给地名 + WiFi + 指纹
     * 个数，不亮原始经纬度。 */
    private void refreshAddressRow1251() {
        if (addressResult1251 == null) {
            return;
        }
        addressResult1251.setText(
                addressLine1251("home", "家")
                        + "\n"
                        + addressLine1251("work", "公司"));
    }

    private String addressLine1251(String prefix,
            String label) {
        XinyuEnh.PlaceAnchor a =
                "home".equals(prefix)
                        ? XinyuEnh.homePlace(this)
                        : XinyuEnh.workPlace(this);
        if (!a.has) {
            return label + "：还没定，点记住"
                    + label;
        }
        String name = a.text != null && !a.text.isEmpty()
                ? a.text
                : label + "（手动）";
        StringBuilder sb = new StringBuilder();
        sb.append(label).append("：").append(name)
                .append("（")
                .append(a.manual ? "你手动设的" : "位置采样学习")
                .append("）");
        sb.append(" · WiFi ")
                .append(a.wifiSsid != null
                        && !a.wifiSsid.isEmpty()
                        ? a.wifiSsid : "未记");
        ManRegFile.Reg reg = null;
        try {
            reg = ManRegFile.read(this, prefix);
        } catch (Throwable ignored) {
        }
        int cells = reg == null ? 0
                : countCsv1251(reg.cellFp);
        int wifis = reg == null ? 0
                : countCsv1251(reg.wifiFp);
        int bts = reg == null ? 0
                : countCsv1251(reg.btFp);
        sb.append(" · 环境指纹：基站 ").append(cells)
                .append(" 个、WiFi ").append(wifis)
                .append(" 个、蓝牙 ").append(bts)
                .append(" 个");
        if (reg != null && reg.regAt > 0) {
            sb.append(" · 登记于 ")
                    .append(new SimpleDateFormat(
                            "yyyy-MM-dd HH:mm", Locale.US)
                            .format(new java.util.Date(
                                    reg.regAt)));
        }
        return sb.toString();
    }

    private static int countCsv1251(String csv) {
        if (csv == null || csv.trim().isEmpty()) {
            return 0;
        }
        int n = 0;
        for (String s : csv.split(",")) {
            if (s != null && !s.trim().isEmpty()) {
                n++;
            }
        }
        return n;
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
        chip.setTextSize(13.5f);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(16), dp(7), dp(16), dp(7));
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
        // v1203: 芯片统一预览形态（选中青绿实心白字、未选白底细边灰字）。
        SettingsUi.paintChip(this, chip, selected);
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
    // v916: 确认框换 App 自家样式（wei 定：不用系统
    // AlertDialog 的紫色文字钮）——与 showAiRiskDialog
    // 同款自绘 Dialog：白卡大圆角、标题/正文字色字号
    // 对齐设置页、「重启」青绿 #0D9F8A 主按钮、「取
    // 消」灰色文字钮；文案与重启逻辑一字不动。
    /** v1238: 总览右上角重启图标弹窗确认后的执行
     *  （su pkill SystemUI，失败 Toast + 反馈行）。 */
    private void restartSystemUIConfirmed() {
        if (overviewRestartFeedback != null) {
            overviewRestartFeedback.setText(
                    "正在重启系统界面…");
        }
        Toast.makeText(this, "正在重启系统界面…",
                Toast.LENGTH_SHORT).show();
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
                            Toast.makeText(
                                    MainActivity.this,
                                    "重启失败：没有拿到 root 权限",
                                    Toast.LENGTH_SHORT).show();
                            if (overviewRestartFeedback
                                    != null) {
                                overviewRestartFeedback
                                        .setText("重启失败：没有拿到 root 权限");
                            }
                        }
                    });
                }
            }
        }).start();
    }

    private void restartSystemUI() {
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
        bg.setCornerRadius(dp(20));
        box.setBackground(bg);
        TextView title = new TextView(this);
        title.setText("重启系统界面");
        title.setTextSize(16);
        title.setTextColor(L_INK);
        title.getPaint().setFakeBoldText(true);
        box.addView(title);
        TextView body = new TextView(this);
        body.setText("将重启系统界面，状态栏和导航栏会黑几秒后恢复。");
        body.setTextSize(13.5f);
        body.setTextColor(L_BODY);
        body.setLineSpacing(dp(3), 1f);
        android.widget.LinearLayout.LayoutParams bodyLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = dp(8);
        body.setLayoutParams(bodyLp);
        box.addView(body);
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
        cancel.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        row.addView(cancel);
        android.widget.Button confirm =
                new android.widget.Button(this);
        confirm.setText("确认");
        confirm.setTextSize(14);
        confirm.setTextColor(Color.WHITE);
        android.graphics.drawable.GradientDrawable rBg =
                new android.graphics.drawable.GradientDrawable();
        rBg.setColor(Color.rgb(13, 159, 138));
        rBg.setCornerRadius(dp(10));
        confirm.setBackground(rBg);
        confirm.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        2f));
        row.addView(confirm);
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
            wlp.width = ViewGroup.LayoutParams
                    .MATCH_PARENT;
            wlp.gravity = Gravity.BOTTOM;
            win.setAttributes(wlp);
            win.setDimAmount(0.45f);
        }
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
                if (overviewRestartFeedback != null) {
                    overviewRestartFeedback.setText(
                            "已取消重启");
                }
            }
        });
        confirm.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
                // 确认后走同一条执行路（su pkill
                // SystemUI，失败 Toast + 反馈行）。
                restartSystemUIConfirmed();
            }
        });
        dlg.show();
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }
}
