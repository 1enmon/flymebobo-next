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
            // v989(P4): 韧性三开关挂本卡（与下载链重设计
            // 同批落地）。默认全开，关掉各自回到无此兜底
            // 的老行为，不影响其他功能。
            new Feature("wdRescue", "看门狗自救", "通知服务卡死时自动重绑、重启恢复",
                    "开着（默认）：通知服务主线程卡死约 18 秒，看门狗先请求系统重绑监听；约 45 秒仍不恢复，就重启本进程、让系统在新进程里重新绑定。\n关掉：只记录卡死报告，不自救（2026-12-03 晚那种一卡整晚、横幅照弹就是没自救的样子）。",
                    Color.rgb(245, 158, 11), "救", true, "dl"),
            new Feature("nsFallbackCancel", "拦截兜底撤除", "通知服务卡死期间，钩子侧代撤原通知",
                    "开着（默认）：通知服务卡死被看门狗证实（持续约 20 秒以上）期间，本应被撤掉的原通知由通知栏钩子侧直接代撤，横幅不漏出来；服务一恢复就自动停用。\n关掉：卡死期间原通知可能弹横幅，直到服务恢复。",
                    Color.rgb(245, 158, 11), "兜", true, "dl"),
            new Feature("pillLoopGuard", "药丸续闪守卫", "「一直显示」的药丸挂太久或源通知已消失时自动停",
                    "开着（默认）：气泡显示设为「一直显示」时，续闪的药丸若超过 10 分钟没有新通知刷新、或它的源通知已不在收纳里，自动停闪。\n关掉：续闪只靠打开面板、处理通知来停。",
                    Color.rgb(245, 158, 11), "守", true, "dl"),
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
            // v998: 场景中隐藏呼吸灯（wei 定）——独立开关，
            // 默认关，与场景模式（只管消息）脱钩。挂场景卡
            // 里、紧贴场景模式行下方（buildQuietRulesCard
            // 手工挂），parent 同记 "quiet"，颜色同卡
            // QUIET_INDIGO，备份走 f. 前缀通用落盘。
            new Feature("sceneHideDot", "场景中隐藏呼吸灯", "进游戏、视频全屏时，把呼吸灯也藏起来",
                    "关掉（默认）：进游戏、看视频全屏时，呼吸灯照常显示，场景不碰它。\n开着：进全屏场景时把呼吸灯藏起来（小签、细边都藏，光晕一起收），\n退出场景后按平时的规则该出才出。\n只管呼吸灯：呼出带、音乐灯和消息排队都不归它管。",
                    Color.rgb(99, 102, 241), "藏", false, "quiet"),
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
            // v865: 音乐卡光幕（wei 定，预览定版）——音乐
            // 卡换成悬浮光幕的样子：没有底座、没有背景板，
            // 封面、歌名、歌词、进度都以光的形态浮在面板
            // 上，按钮是无外框的光字形。默认开；关掉回现
            // 行音乐卡。挂在音乐卡片一节里、随总开关置灰。
            new Feature("lightMusicScreen", "音乐卡光幕", "音乐卡换成悬浮光幕的样子",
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
            new Feature("musicFloatCard", "飘音符 · 音乐卡", "音符只在音乐卡周围飘",
                    "开着：面板打开、音乐在播时，音符在音乐卡周围\n轻轻飘，只在卡片空当里露面，不挡字。\n关掉（默认）：不飘。",
                    Color.rgb(219, 39, 119), "飘", false, "music"),
            new Feature("musicFloatAll", "飘音符 · 全卡", "音符在整个面板里飘",
                    "开着（默认）：面板打开、音乐在播时，音符在整个面板里\n轻轻飘，只在卡片空当里露面，不挡字。\n与「飘音符 · 音乐卡」同开时，以全卡范围为准。\n关掉：不飘。",
                    Color.rgb(219, 39, 119), "飘", true, "music"),
            // v886: 飘音符 · 歌词（wei 定，默认关）——
            // 词跟随开着、歌词在屏幕边缘亮着时，小音符
            // 在旁边轻轻飘（与面板飘层同一套视觉语
            // 言）。生命周期：播放时飘、暂停时冻在原地
            // 保持可见、音乐结束才淡出消散。挂音乐卡片
            // 一节（歌词邻座）、随音乐总开关置灰。
            // v891: 名称按 wei 令与上面两行统一成「飘音
            // 符 · 歌词」，本行文案不写「药丸」二字。
            new Feature("lyricPillFloat", "飘音符 · 歌词", "歌词亮着时小音符在旁边飘",
                    "开着：开着词跟随、歌词在边缘亮着时，\n小音符在旁边轻轻飘。\n暂停时音符冻在原地不消失，音乐结束才淡出。\n关掉（默认）：不飘。",
                    Color.rgb(219, 39, 119), "符", false, "music"),
            // v969: 歌词渐变流转（wei 点名，默认关）——
            // 词跟随歌词药丸的文字改吃六色渐变流转着
            // 色（与呼吸灯「流转」同款），明暗还跟呼吸
            // 灯同周期起伏。只染歌词药丸文字，面板/光
            // 幕卡的歌词行不动。挂音乐卡片一节（歌词
            // 邻座）、随音乐总开关置灰。
            new Feature("lyricFlow", "歌词渐变流转", "歌词药丸文字彩色渐变流动，还跟呼吸一起明暗",
                    "开着：开着词跟随、歌词在边缘亮着时，\n歌词文字是六色渐变、缓缓流动，\n明暗跟呼吸灯同一个节奏起伏。\n关掉（默认）：歌词照旧白色单色。",
                    Color.rgb(219, 39, 119), "彩", false, "music"),
            // v970: 歌词胶囊流光边框（wei 点名，默认关）
            // ——词跟随歌词药丸的边框改吃六色渐变流光
            // （与歌词渐变流转同款调色板/相位），明暗
            // 还跟呼吸灯同周期起伏。与染文字的
            // lyricFlow 互相独立、可单独开也可同开。
            // 挂音乐卡片一节（歌词渐变流转邻座）、随
            // 音乐总开关置灰。
            new Feature("lyricBorderFlow", "歌词胶囊流光边框", "歌词药丸边框彩色流光流动，还跟呼吸一起明暗",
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

    // v925 (2.5.6): 轻气泡作主页（预览 qing-qi-pao-
    // zhu-ye-yu-lan 定稿）——打开先见主页，设置退为
    // 齿轮后的二级页。homeRoot / settingsRoot 同装在
    // 主 ScrollView 的 FrameLayout 里整页切换；切换
    // 入口三条：齿轮/返回箭头点按、主页左滑/设置页
    // 右滑（PageScrollView 手势，横向控件区不起手）。
    private LinearLayout homeRoot;
    private LinearLayout settingsRoot;
    private boolean onHomePage = true;
    private boolean pageAnimating;
    private TextView homeStatusPillView;
    // v1073: 首页节日皮肤提示行（皮肤在场才建、撤下
    // 即藏；见 buildHomeRoot 与 dismissFestSkinIfActive）。
    private View festHintRow;
    /** v1076: 调试选择器行的副文案（选完就地刷新，
     * 代 recreate 整页重建——见 setFestSkinOverride
     * 竞态修复注）。 */
    private android.widget.TextView festRowSub;
    private TextView homeSummaryTitle;
    private TextView homeSummaryTag;
    private TextView homeSummaryBody;
    private TextView homeSummarySub;
    private TextView homeMusicName;
    private TextView homeMusicSub;
    private LinearLayout homeNotifList;
    private TextView homePanelFootCount;
    private TextView homeStatCollected;
    private TextView homeStatHandled;
    private TextView homeStatRecall;
    private View remindCardView;

    // v527 设置页重构：搜索定位用的登记表。
    // cardBodies/cardExpanded：功能卡的展开区（搜索跳转要能程序展开）。
    private final Map<String, View[]> cardBodies = new HashMap<>();
    private final Map<String, boolean[]> cardExpanded = new HashMap<>();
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
    // v916: 状态检测丸的页内轻量轮询（3 秒一算，
    // 只在页面可见时跑，借 quietTicker 的 Handler）。
    private boolean statusTicking;
    private final Runnable statusTick = new Runnable() {
        @Override
        public void run() {
            refreshStatusPill();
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
    // v1011: 普通通知播报详细程度 chips（选档时
    // 重绘）与「播报普通通知」行副文案视图（副文
    // 案随档位变；buildSubSwitch 处按 key 登记）。
    private final java.util.Map<String, TextView>
            voiceDetailChips =
            new java.util.HashMap<>();
    private TextView voiceArrivalSub;
    // v1029: 指定耳机行与当前值视图——从选择页改
    // 选回来时在 onResume 刷新（行直建处登记）；
    // 行的置灰走 refreshVoiceHeadphoneLinkage
    // （语音总开关 AND 耳机开关两层，不进
    // voiceChildRows 以免被 refreshVoiceLinkage
    // 的单层口径覆盖）。
    private View voiceHpDeviceRow;
    private TextView voiceHpDeviceVal;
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
    private TextView aiSumFoldChev;
    private final boolean[] aiSumFoldOpen = new boolean[]{false};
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
    // v1039: 标签样式分段（Ai 卡「摘要与打标」组，
    // 标签位置行下方）——chips（浅底 light / 饱和
    // sat / 描边 outline）与整盒引用（搜索定位用）。
    private final java.util.Map<String, TextView> tagStyleChips =
            new java.util.HashMap<>();
    private View tagStyleBox;
    // v612: AI 风险告知书「同意」后回拨开关的一次性
    // 放行标记（防弹窗拦截把自己绕成死循环）。
    private boolean aiRiskAgreed;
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
        // ACCESS_COARSE_LOCATION 缺哪个打包申请哪个，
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

        ScrollView scroll = new PageScrollView(this);
        scrollView = scroll;
        // 主页底色用浅蓝灰。
        scroll.setBackgroundColor(Color.rgb(237, 242, 248));
        scroll.setFillViewport(true);

        // v925: root 改 FrameLayout——主页与设置页两块
        // 整页同装、重叠切换（左右滑翻页要两页同框跟
        // 手位移）；padding/底色口径不变，两页各是一个
        // 纵向 LinearLayout（MATCH_PARENT 宽）。
        android.widget.FrameLayout root =
                new android.widget.FrameLayout(this);
        root.setBackgroundColor(Color.rgb(237, 242, 248));
        // v527: 顶部多留状态栏高度（沉浸后内容从状态栏下方开始）。
        root.setPadding(dp(16), dp(16) + statusBarHeight(),
                dp(16), dp(24));
        scroll.addView(root);

        homeRoot = buildHomeRoot();
        root.addView(homeRoot,
                new android.widget.FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
        settingsRoot = new LinearLayout(this);
        settingsRoot.setOrientation(LinearLayout.VERTICAL);
        settingsRoot.setVisibility(View.GONE);
        root.addView(settingsRoot,
                new android.widget.FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));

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
                        showHomePage(true);
                    }
                });
        header.addView(backArrow);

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
        TextView hGap = new TextView(this);
        hGap.setWidth(dp(8));
        header.addView(hGap);
        // 重启丸：与状态丸同规格小 pill，中性灰蓝；
        // 沿用 v354 的 restartSystemUI 逻辑（原顶部行
        // 的绿按钮搬到这里，功能不删）。
        TextView restartPill = new TextView(this);
        restartPill.setText("↻ 重启系统界面");
        restartPill.setTextSize(12);
        restartPill.setTextColor(Color.rgb(51, 65, 85));
        restartPill.setGravity(Gravity.CENTER);
        restartPill.setPadding(dp(10), dp(5), dp(10), dp(5));
        restartPill.setBackground(rounded(
                Color.rgb(226, 232, 240), dp(999)));
        restartPill.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        restartSystemUI();
                    }
                });
        header.addView(restartPill);
        searchTargets.put("restart", restartPill);
        settingsRoot.addView(header);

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
        list.addView(buildGroupLabel("常用", true, "置顶直达 · 不折叠"));
        // v835: 下载与安装 / 验证码与隐私已并入「常用」
        // 卡内（buildCommonCard 里拼装并登记 topCardViews），
        // 不再有卡外独立卡。
        list.addView(buildCommonCard());
        list.addView(buildGroupLabel("静默规则", false));
        // v1027: 静默规则合并页落地——主页卡收敛为一
        // 个入口行，全部内容（全部应用默认行/场景/临
        // 时静默/应用名单/突破两行）搬进 QuietRules-
        // Activity 合并页（预览定稿）。buildQuiet-
        // RulesCard 本体自此不再挂主页（其字段/刷新
        // 函数都有空守卫，残余调用安全早退）。
        list.addView(buildQuietRulesEntryCard());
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
        // v925: 存一份引用——主页「早报」快捷入口跳设置
        // 页后要滚到这张卡。
        remindCardView = buildRemindCard();
        list.addView(remindCardView);
        list.addView(buildGroupLabel("AI", false));
        aiCardView = buildAiCard();
        list.addView(aiCardView);
        list.addView(buildGroupLabel("数据与关于", false));
        list.addView(buildDataCard());

        // v908: 页脚清理（wei 定）——日志路径行、链接行
        // （开源仓库/酷安主页/请我喝咖啡）、GPL 行、两行
        // 口号、页脚「功能引导」链接、绿色「开启通知权限」
        // 大按钮整段删除；日志路径只保留「关于轻气泡」弹窗
        // 里那份（showAboutDialog 原有，未动）。

        // v572: 轻气泡下曾换三栏外壳（收纳 / 时光机 /
        // 设置）。v594: wei 定——App 里去掉收纳与时光机
        // 两页，只要设置页（三栏外壳与镜像页代码已随
        // 经典模式一并删除，面板里的收纳/时光机不受影响）。
        setContentView(scroll);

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
            if (prefs.getBoolean(
                    "aiRiskLaunchAgreed916", false)) {
                maybeRequestStartupPermissions();
            } else {
                launchRiskGate();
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
        // v925: 主页顶栏的状态丸与设置页同源同显（同一
        // 判定、同一点击处理 onStatusPillClicked）。
        if (homeStatusPillView != null) {
            homeStatusPillView.setText(text);
            homeStatusPillView.setTextColor(color);
            homeStatusPillView.setBackground(
                    rounded(bg, dp(999)));
        }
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
            new AlertDialog.Builder(this)
                    .setTitle("模块未激活")
                    .setMessage("请打开 LSPosed 管理器，在模块列表里"
                            + "启用「轻气泡」，确认作用域包含系统界面，"
                            + "然后重启手机再打开本 App。")
                    .setPositiveButton("知道了", null)
                    .show();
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
    @Override
    protected void onPause() {
        super.onPause();
        stopQuietTicker();
        stopStatusTicker();
        SettingsStore.saveAll(this);
    }

    // v528: 回到主页时把卡内临时静默状态对一遍（可能在外面
    // 到期、或被手动关勿扰提前取消）。
    @Override
    protected void onResume() {
        super.onResume();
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
        refreshQuietSilence();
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
        // v1029: 从指定耳机选择页改选回来，刷新该
        // 行当前值（行在 buildVoiceHeadphoneDevice-
        // Row 登记）。
        refreshVoiceHeadphoneVal();
        // v916: 回到前台重算状态检测丸并起页内轮询
        // （在系统设置页改完通知使用权回来即时翻面）。
        refreshStatusPill();
        // v925: 回到前台刷新主页数据（面板示意/三项
        // 统计读的是落盘口径，回前台对一遍最新值）。
        refreshHomeData();
        // v1023: 回前台顺手重画体检（摘要卡 + 详情
        // 块，只读现成状态、不发请求）。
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
    }

    // v916: 启动门风险告知已改整页式呈现（RiskGate-
    // Activity，wei 定：按 App 设计语言做，不用弹窗
    // 大白框）；原 showLaunchRiskDialog 弹窗版删除。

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
     * ACCESS_COARSE_LOCATION 缺哪个打包哪个，一次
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
            if (checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_COARSE_LOCATION)
                    != android.content.pm.PackageManager
                            .PERMISSION_GRANTED) {
                missing.add(android.Manifest.permission
                        .ACCESS_COARSE_LOCATION);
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
        if (scrollView.getChildCount() > 0
                && scrollView.getChildAt(0)
                        instanceof ViewGroup) {
            ViewGroup rootVg = (ViewGroup)
                    scrollView.getChildAt(0);
            for (int i = 0; i < rootVg.getChildCount();
                    i++) {
                View child = rootVg.getChildAt(i);
                if (child == homeRoot && homeRoot != null) {
                    // v925: 入场动画只对首屏（主页）逐
                    // 元素 stagger；设置页整页藏着、不进。
                    for (int j = 0;
                            j < homeRoot.getChildCount(); j++) {
                        items.add(homeRoot.getChildAt(j));
                    }
                } else if (child != settingsRoot) {
                    items.add(child);
                }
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
                    Color.rgb(237, 242, 248));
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

    // ================= v925: 轻气泡作主页 =================
    // 预览 qing-qi-pao-zhu-ye-yu-lan 定稿：顶栏（图标
    // + 轻气泡 + 版本 / 状态丸 / 齿轮）→ 面板示意卡
    // （细边呼吸灯 + 信息卡摘要行带来源标签位 + 音乐
    // 卡行 + 两条通知行 + 底行）→ 数据三小卡 → 快捷
    // 入口三枚 → 点题句。数据口径：摘要读
    // today_line.txt、面板/音乐/时光机读
    // light_mirror.txt、今日收纳数 journal 当日流水
    // 行数、今日已处理读 today_handled.txt——都是现
    // 有落盘口径，读不到走预览示意文案。

    private LinearLayout buildHomeRoot() {
        LinearLayout home = new LinearLayout(this);
        home.setOrientation(LinearLayout.VERTICAL);

        // ---- 顶栏 ----
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(2), dp(4), dp(2), dp(14));
        ImageView appIcon = new ImageView(this);
        appIcon.setLayoutParams(new LinearLayout.LayoutParams(
                dp(42), dp(42)));
        appIcon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        appIcon.setClipToOutline(true);
        appIcon.setOutlineProvider(
                new android.view.ViewOutlineProvider() {
                    @Override
                    public void getOutline(View v,
                            android.graphics.Outline o) {
                        o.setRoundRect(0, 0, v.getWidth(),
                                v.getHeight(), dp(12));
                    }
                });
        try {
            appIcon.setImageDrawable(getPackageManager()
                    .getApplicationIcon(getPackageName()));
        } catch (Throwable ignored) {
        }
        top.addView(appIcon);
        LinearLayout nameCol = new LinearLayout(this);
        nameCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams nameColLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        nameColLp.leftMargin = dp(10);
        nameCol.setLayoutParams(nameColLp);
        TextView appName = new TextView(this);
        appName.setText("轻气泡");
        appName.setTextSize(21);
        appName.setTextColor(L_INK);
        appName.setTypeface(appName.getTypeface(),
                android.graphics.Typeface.BOLD);
        nameCol.addView(appName);
        TextView appVer = new TextView(this);
        appVer.setText(appVersionName());
        appVer.setTextSize(11);
        appVer.setTextColor(Color.rgb(147, 165, 177));
        nameCol.addView(appVer);
        top.addView(nameCol);
        View topSpacer = new View(this);
        top.addView(topSpacer, new LinearLayout.LayoutParams(
                0, 1, 1f));
        homeStatusPillView = new TextView(this);
        homeStatusPillView.setTextSize(12);
        homeStatusPillView.setGravity(Gravity.CENTER);
        homeStatusPillView.setPadding(dp(10), dp(5),
                dp(10), dp(5));
        homeStatusPillView.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        onStatusPillClicked();
                    }
                });
        top.addView(homeStatusPillView);
        TextView gear = new TextView(this);
        gear.setText("⚙");
        gear.setTextSize(19);
        gear.setTextColor(L_SUB);
        gear.setGravity(Gravity.CENTER);
        gear.setBackground(rounded(Color.WHITE, dp(999)));
        LinearLayout.LayoutParams gearLp =
                new LinearLayout.LayoutParams(dp(40), dp(40));
        gearLp.leftMargin = dp(8);
        gear.setLayoutParams(gearLp);
        gear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSettingsPage(true);
            }
        });
        top.addView(gear);
        home.addView(top);

        // ---- v1073: 节日皮肤在场提示（wei 点「首页
        // 写上提示」）——只在皮肤在场时建这一行、平
        // 时不占位；被切黑白撤下后 FestSkin.current()
        // 返回 null、重建即不再出现，撤下当场由
        // dismissFestSkinIfActive 直接藏行。文案口
        // 径：告知退出法（切一次黑白即变回普通皮肤）。
        festHintRow = null;
        if (FestSkin.current() != null) {
            TextView festHint = new TextView(this);
            festHint.setText("节日皮肤已开启 · 想变回"
                    + "普通皮肤，去切换一次黑白模式即可");
            festHint.setTextSize(12.5f);
            festHint.setTextColor(L_SUB);
            festHint.setBackground(rounded(
                    Color.rgb(237, 242, 248), dp(14)));
            festHint.setPadding(dp(14), dp(10), dp(14),
                    dp(10));
            LinearLayout.LayoutParams festHintLp =
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams
                                    .MATCH_PARENT,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT);
            festHintLp.bottomMargin = dp(12);
            festHint.setLayoutParams(festHintLp);
            home.addView(festHint);
            festHintRow = festHint;
        }

        // ---- v1023: 体检摘要卡（主页顶部，预览定
        // 稿）——总状态点 + 标题 + 箭头，四小点一行
        // （借道/Key/Agent 供血/机器人换供血），卡
        // 底一句总评；点整卡跳设置页 Ai 卡体检详情。
        // 平时只读现成状态（refreshHealthViews），
        // 不发任何请求。 ----
        LinearLayout healthSum = new LinearLayout(this);
        healthSum.setOrientation(LinearLayout.VERTICAL);
        healthSum.setBackground(rounded(Color.WHITE,
                dp(22)));
        healthSum.setPadding(dp(18), dp(14), dp(18),
                dp(13));
        LinearLayout.LayoutParams healthSumLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        healthSumLp.bottomMargin = dp(12);
        healthSum.setLayoutParams(healthSumLp);
        LinearLayout sumHead = new LinearLayout(this);
        sumHead.setOrientation(LinearLayout.HORIZONTAL);
        sumHead.setGravity(Gravity.CENTER_VERTICAL);
        healthSumTotalDot = new View(this);
        LinearLayout.LayoutParams sumDotLp =
                new LinearLayout.LayoutParams(dp(12),
                        dp(12));
        sumDotLp.rightMargin = dp(9);
        healthSumTotalDot.setLayoutParams(sumDotLp);
        setHealthDot(healthSumTotalDot, 0);
        sumHead.addView(healthSumTotalDot);
        TextView sumTitle = new TextView(this);
        sumTitle.setText("AI 通道体检");
        sumTitle.setTextSize(15);
        sumTitle.setTextColor(L_INK);
        sumTitle.setTypeface(sumTitle.getTypeface(),
                android.graphics.Typeface.BOLD);
        sumTitle.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        sumHead.addView(sumTitle);
        TextView sumChev = new TextView(this);
        sumChev.setText("›");
        sumChev.setTextSize(17);
        sumChev.setTextColor(Color.rgb(148, 163, 184));
        sumHead.addView(sumChev);
        healthSum.addView(sumHead);
        LinearLayout sumDots = new LinearLayout(this);
        sumDots.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams sumDotsLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        sumDotsLp.topMargin = dp(11);
        sumDots.setLayoutParams(sumDotsLp);
        String[] sumLabels = {"借道", "Key",
                "Agent 供血", "机器人换供血"};
        for (int i = 0; i < sumLabels.length; i++) {
            LinearLayout mini = new LinearLayout(this);
            mini.setOrientation(LinearLayout.HORIZONTAL);
            mini.setGravity(Gravity.CENTER_VERTICAL);
            mini.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams
                                    .WRAP_CONTENT, 1f));
            View md = new View(this);
            LinearLayout.LayoutParams mdLp =
                    new LinearLayout.LayoutParams(dp(7),
                            dp(7));
            mdLp.rightMargin = dp(5);
            md.setLayoutParams(mdLp);
            setHealthDot(md, 0);
            mini.addView(md);
            TextView ml = new TextView(this);
            ml.setText(sumLabels[i]);
            ml.setTextSize(11.5f);
            ml.setTextColor(Color.rgb(100, 116, 139));
            ml.setSingleLine(true);
            mini.addView(ml);
            sumDots.addView(mini);
            healthSumDots[i] = md;
        }
        healthSum.addView(sumDots);
        healthSumVerdict = new TextView(this);
        healthSumVerdict.setTextSize(12.5f);
        healthSumVerdict.setTextColor(
                Color.rgb(71, 85, 105));
        LinearLayout.LayoutParams sumVerdictLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        sumVerdictLp.topMargin = dp(10);
        healthSumVerdict.setLayoutParams(sumVerdictLp);
        healthSum.addView(healthSumVerdict);
        healthSum.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        jumpToHealthDetail();
                    }
                });
        home.addView(healthSum);

        // ---- 面板示意卡 ----
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.HORIZONTAL);
        panel.setBackground(rounded(Color.WHITE, dp(26)));
        panel.setPadding(dp(8), dp(16), dp(16), dp(14));
        // 左侧细边呼吸灯示意：红点角标 + 青绿细条。
        LinearLayout stripCol = new LinearLayout(this);
        stripCol.setOrientation(LinearLayout.VERTICAL);
        stripCol.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams stripColLp =
                new LinearLayout.LayoutParams(dp(14),
                        ViewGroup.LayoutParams.MATCH_PARENT);
        stripCol.setLayoutParams(stripColLp);
        View badgeDot = new View(this);
        badgeDot.setBackground(rounded(
                Color.rgb(240, 68, 56), dp(999)));
        LinearLayout.LayoutParams dotLp =
                new LinearLayout.LayoutParams(dp(8), dp(8));
        dotLp.topMargin = dp(30);
        badgeDot.setLayoutParams(dotLp);
        stripCol.addView(badgeDot);
        View breathBar = new View(this);
        breathBar.setBackground(rounded(PILL_TEAL, dp(4)));
        LinearLayout.LayoutParams barLp =
                new LinearLayout.LayoutParams(dp(4), dp(96));
        barLp.topMargin = dp(6);
        breathBar.setLayoutParams(barLp);
        stripCol.addView(breathBar);
        panel.addView(stripCol);

        LinearLayout pBody = new LinearLayout(this);
        pBody.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams pBodyLp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        pBodyLp.leftMargin = dp(6);
        pBody.setLayoutParams(pBodyLp);
        LinearLayout labelRow = new LinearLayout(this);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView pLabel = new TextView(this);
        pLabel.setText("面板预览");
        pLabel.setTextSize(12);
        pLabel.setTextColor(Color.rgb(147, 165, 177));
        pLabel.setTypeface(pLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        labelRow.addView(pLabel);
        View labelSpacer = new View(this);
        labelRow.addView(labelSpacer,
                new LinearLayout.LayoutParams(0, 1, 1f));
        TextView pHint = new TextView(this);
        pHint.setText("从屏幕边缘划入呼出");
        pHint.setTextSize(12);
        pHint.setTextColor(PILL_TEAL);
        labelRow.addView(pHint);
        pBody.addView(labelRow);

        // 信息卡（摘要共享槽 + 来源标签位）。
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setBackground(rounded(
                Color.rgb(244, 248, 251), dp(18)));
        info.setPadding(dp(13), dp(12), dp(13), dp(12));
        LinearLayout.LayoutParams infoLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        infoLp.topMargin = dp(12);
        info.setLayoutParams(infoLp);
        LinearLayout infoHead = new LinearLayout(this);
        infoHead.setOrientation(LinearLayout.HORIZONTAL);
        infoHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView avatar = new TextView(this);
        avatar.setText("Ai");
        avatar.setTextSize(11);
        avatar.setTextColor(Color.WHITE);
        avatar.setTypeface(avatar.getTypeface(),
                android.graphics.Typeface.BOLD);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(rounded(PILL_TEAL, dp(999)));
        avatar.setLayoutParams(new LinearLayout.LayoutParams(
                dp(26), dp(26)));
        infoHead.addView(avatar);
        homeSummaryTitle = new TextView(this);
        homeSummaryTitle.setText("今日摘要");
        homeSummaryTitle.setTextSize(13);
        homeSummaryTitle.setTextColor(L_INK);
        homeSummaryTitle.setTypeface(
                homeSummaryTitle.getTypeface(),
                android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams sumTitleLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        sumTitleLp.leftMargin = dp(8);
        homeSummaryTitle.setLayoutParams(sumTitleLp);
        infoHead.addView(homeSummaryTitle);
        View infoSpacer = new View(this);
        infoHead.addView(infoSpacer,
                new LinearLayout.LayoutParams(0, 1, 1f));
        homeSummaryTag = new TextView(this);
        homeSummaryTag.setTextSize(10);
        homeSummaryTag.setTypeface(
                homeSummaryTag.getTypeface(),
                android.graphics.Typeface.BOLD);
        homeSummaryTag.setPadding(dp(7), dp(3), dp(7), dp(3));
        infoHead.addView(homeSummaryTag);
        info.addView(infoHead);
        homeSummaryBody = new TextView(this);
        homeSummaryBody.setTextSize(13.5f);
        homeSummaryBody.setTextColor(L_INK);
        homeSummaryBody.setLineSpacing(0, 1.35f);
        homeSummaryBody.setMaxLines(3);
        homeSummaryBody.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sumBodyLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        sumBodyLp.topMargin = dp(7);
        homeSummaryBody.setLayoutParams(sumBodyLp);
        info.addView(homeSummaryBody);
        homeSummarySub = new TextView(this);
        homeSummarySub.setTextSize(11.5f);
        homeSummarySub.setTextColor(
                Color.rgb(147, 165, 177));
        LinearLayout.LayoutParams sumSubLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        sumSubLp.topMargin = dp(6);
        homeSummarySub.setLayoutParams(sumSubLp);
        info.addView(homeSummarySub);
        pBody.addView(info);

        // 音乐卡行。
        LinearLayout music = new LinearLayout(this);
        music.setOrientation(LinearLayout.HORIZONTAL);
        music.setGravity(Gravity.CENTER_VERTICAL);
        music.setBackground(rounded(
                Color.rgb(244, 248, 251), dp(18)));
        music.setPadding(dp(13), dp(11), dp(13), dp(11));
        LinearLayout.LayoutParams musicLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        musicLp.topMargin = dp(10);
        music.setLayoutParams(musicLp);
        android.widget.FrameLayout cover =
                new android.widget.FrameLayout(this);
        cover.setLayoutParams(new LinearLayout.LayoutParams(
                dp(40), dp(40)));
        View coverDisc = new View(this);
        coverDisc.setBackground(rounded(PILL_TEAL, dp(999)));
        cover.addView(coverDisc,
                new android.widget.FrameLayout.LayoutParams(
                        dp(40), dp(40)));
        View coverHole = new View(this);
        coverHole.setBackground(rounded(
                Color.rgb(244, 248, 251), dp(999)));
        android.widget.FrameLayout.LayoutParams holeLp =
                new android.widget.FrameLayout.LayoutParams(
                        dp(12), dp(12));
        holeLp.gravity = Gravity.CENTER;
        cover.addView(coverHole, holeLp);
        music.addView(cover);
        LinearLayout musicMeta = new LinearLayout(this);
        musicMeta.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams musicMetaLp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        musicMetaLp.leftMargin = dp(11);
        musicMeta.setLayoutParams(musicMetaLp);
        homeMusicName = new TextView(this);
        homeMusicName.setTextSize(13.5f);
        homeMusicName.setTextColor(L_INK);
        homeMusicName.setTypeface(
                homeMusicName.getTypeface(),
                android.graphics.Typeface.BOLD);
        homeMusicName.setSingleLine(true);
        homeMusicName.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        musicMeta.addView(homeMusicName);
        homeMusicSub = new TextView(this);
        homeMusicSub.setTextSize(11.5f);
        homeMusicSub.setTextColor(PILL_TEAL);
        homeMusicSub.setSingleLine(true);
        homeMusicSub.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        musicMeta.addView(homeMusicSub);
        music.addView(musicMeta);
        TextView prevBtn = new TextView(this);
        prevBtn.setText("⏮");
        prevBtn.setTextSize(15);
        prevBtn.setTextColor(L_SUB);
        prevBtn.setPadding(dp(4), dp(4), dp(4), dp(4));
        music.addView(prevBtn);
        TextView playBtn = new TextView(this);
        playBtn.setText("▶");
        playBtn.setTextSize(13);
        playBtn.setTextColor(Color.WHITE);
        playBtn.setGravity(Gravity.CENTER);
        playBtn.setBackground(rounded(PILL_TEAL, dp(999)));
        playBtn.setLayoutParams(new LinearLayout.LayoutParams(
                dp(34), dp(34)));
        music.addView(playBtn);
        TextView nextBtn = new TextView(this);
        nextBtn.setText("⏭");
        nextBtn.setTextSize(15);
        nextBtn.setTextColor(L_SUB);
        nextBtn.setPadding(dp(4), dp(4), dp(4), dp(4));
        music.addView(nextBtn);
        pBody.addView(music);

        // 通知行（refreshHomeData 按镜像重建）。
        homeNotifList = new LinearLayout(this);
        homeNotifList.setOrientation(LinearLayout.VERTICAL);
        pBody.addView(homeNotifList);

        // 面板底行：收纳 N 条 · 全部清除 · 时光机 ›。
        View footDiv = new View(this);
        footDiv.setBackgroundColor(
                Color.rgb(230, 236, 240));
        LinearLayout.LayoutParams footDivLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1);
        footDivLp.topMargin = dp(9);
        footDiv.setLayoutParams(footDivLp);
        pBody.addView(footDiv);
        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(dp(2), dp(9), dp(2), 0);
        homePanelFootCount = new TextView(this);
        homePanelFootCount.setTextSize(12);
        homePanelFootCount.setTextColor(L_SUB);
        foot.addView(homePanelFootCount);
        View footSpacer1 = new View(this);
        foot.addView(footSpacer1,
                new LinearLayout.LayoutParams(0, 1, 1f));
        TextView footClear = new TextView(this);
        footClear.setText("全部清除");
        footClear.setTextSize(12);
        footClear.setTextColor(L_SUB);
        foot.addView(footClear);
        View footSpacer2 = new View(this);
        foot.addView(footSpacer2,
                new LinearLayout.LayoutParams(0, 1, 1f));
        TextView footRecall = new TextView(this);
        footRecall.setText("时光机 ›");
        footRecall.setTextSize(12);
        footRecall.setTextColor(L_SUB);
        footRecall.setPadding(dp(6), dp(4), dp(2), dp(4));
        footRecall.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        sendPanelOpenBroadcast(true);
                    }
                });
        foot.addView(footRecall);
        pBody.addView(foot);
        panel.addView(pBody);
        panel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sendPanelOpenBroadcast(false);
            }
        });
        home.addView(panel);

        // ---- 数据三小卡 ----
        LinearLayout stats = new LinearLayout(this);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams statsLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        statsLp.topMargin = dp(14);
        stats.setLayoutParams(statsLp);
        homeStatCollected = new TextView(this);
        homeStatHandled = new TextView(this);
        homeStatRecall = new TextView(this);
        stats.addView(buildHomeStatCard(homeStatCollected,
                "今日收纳", true, false));
        stats.addView(buildHomeStatCard(homeStatHandled,
                "今日已处理", false, true));
        stats.addView(buildHomeStatCard(homeStatRecall,
                "时光机", false, true));
        home.addView(stats);

        // ---- 快捷入口 ----
        LinearLayout quick = new LinearLayout(this);
        quick.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams quickLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        quickLp.topMargin = dp(14);
        quick.setLayoutParams(quickLp);
        quick.addView(buildHomeQuickEntry("时", "时光机",
                "处理过的都在", false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        sendPanelOpenBroadcast(true);
                    }
                }));
        quick.addView(buildHomeQuickEntry("记", "记忆本",
                "它记住的事", true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(
                                MainActivity.this,
                                MemoryActivity.class));
                    }
                }));
        String morningTime = "07:30";
        try {
            morningTime = prefs.getString("time", "07:30");
        } catch (Throwable ignored) {
        }
        quick.addView(buildHomeQuickEntry("早", "早报",
                "每天 " + morningTime, true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showSettingsPage(true);
                        if (remindCardView != null) {
                            remindCardView.postDelayed(
                                    new Runnable() {
                                        @Override
                                        public void run() {
                                            scrollToView(
                                                    remindCardView);
                                        }
                                    }, 300);
                        }
                    }
                }));
        home.addView(quick);

        // ---- 点题句（预览原句，「不弹窗」青绿加粗）----
        TextView tagline = new TextView(this);
        String tagText = "通知来了不弹窗，安静收好，\n"
                + "你想看时，它都在。";
        android.text.SpannableString tagSpan =
                new android.text.SpannableString(tagText);
        int hlStart = tagText.indexOf("不弹窗");
        if (hlStart >= 0) {
            tagSpan.setSpan(new android.text.style
                            .ForegroundColorSpan(PILL_TEAL),
                    hlStart, hlStart + 3,
                    android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            tagSpan.setSpan(new android.text.style.StyleSpan(
                            android.graphics.Typeface.BOLD),
                    hlStart, hlStart + 3,
                    android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        tagline.setText(tagSpan);
        tagline.setTextSize(14.5f);
        tagline.setTextColor(L_SUB);
        tagline.setGravity(Gravity.CENTER);
        tagline.setLineSpacing(0, 1.35f);
        LinearLayout.LayoutParams tagLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        tagLp.topMargin = dp(26);
        tagline.setLayoutParams(tagLp);
        home.addView(tagline);

        refreshHomeData();
        return home;
    }

    private View buildHomeStatCard(TextView numOut,
            String label, boolean tealNum,
            boolean leftGap) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(rounded(Color.WHITE, dp(20)));
        card.setPadding(dp(8), dp(14), dp(8), dp(12));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        if (leftGap) {
            lp.leftMargin = dp(10);
        }
        card.setLayoutParams(lp);
        numOut.setText("0");
        numOut.setTextSize(24);
        numOut.setTypeface(numOut.getTypeface(),
                android.graphics.Typeface.BOLD);
        numOut.setTextColor(tealNum ? PILL_TEAL : L_INK);
        card.addView(numOut);
        TextView lab = new TextView(this);
        lab.setText(label);
        lab.setTextSize(11.5f);
        lab.setTextColor(L_SUB);
        LinearLayout.LayoutParams labLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        labLp.topMargin = dp(4);
        lab.setLayoutParams(labLp);
        card.addView(lab);
        return card;
    }

    private View buildHomeQuickEntry(String tileChar,
            String name, String sub, boolean leftGap,
            View.OnClickListener click) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(rounded(Color.WHITE, dp(20)));
        card.setPadding(dp(6), dp(16), dp(6), dp(13));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        if (leftGap) {
            lp.leftMargin = dp(10);
        }
        card.setLayoutParams(lp);
        TextView tile = new TextView(this);
        tile.setText(tileChar);
        tile.setTextSize(18);
        tile.setTextColor(PILL_TEAL);
        tile.setTypeface(tile.getTypeface(),
                android.graphics.Typeface.BOLD);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(rounded(PILL_TEAL_BG, dp(14)));
        tile.setLayoutParams(new LinearLayout.LayoutParams(
                dp(42), dp(42)));
        card.addView(tile);
        TextView nm = new TextView(this);
        nm.setText(name);
        nm.setTextSize(13);
        nm.setTextColor(L_INK);
        nm.setTypeface(nm.getTypeface(),
                android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams nmLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        nmLp.topMargin = dp(8);
        nm.setLayoutParams(nmLp);
        card.addView(nm);
        TextView sb = new TextView(this);
        sb.setText(sub);
        sb.setTextSize(10.5f);
        sb.setTextColor(Color.rgb(147, 165, 177));
        LinearLayout.LayoutParams sbLp2 =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp2.topMargin = dp(2);
        sb.setLayoutParams(sbLp2);
        card.addView(sb);
        card.setOnClickListener(click);
        return card;
    }

    /** 主页通知行：应用图标（取不到退首字色片）+ 应
     * 用名/时间 + 正文一行半。 */
    private View buildHomeNotifRow(
            android.graphics.drawable.Drawable icon,
            String tileChar, int tileColor, String appName,
            String body, String timeText,
            boolean withDivider) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setPadding(dp(4), dp(10), dp(4), dp(10));
        if (withDivider) {
            // 行间发丝线用底色描边近似：给行加顶距即可，
            // 真线条由上一行的底部分隔 View 承担——这里
            // 简单处理：上边距 0，分隔线在容器里另加。
        }
        if (icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            iv.setLayoutParams(
                    new LinearLayout.LayoutParams(
                            dp(34), dp(34)));
            row.addView(iv);
        } else {
            TextView tile = new TextView(this);
            tile.setText(tileChar);
            tile.setTextSize(14);
            tile.setTextColor(Color.WHITE);
            tile.setTypeface(tile.getTypeface(),
                    android.graphics.Typeface.BOLD);
            tile.setGravity(Gravity.CENTER);
            tile.setBackground(rounded(tileColor, dp(10)));
            tile.setLayoutParams(
                    new LinearLayout.LayoutParams(
                            dp(34), dp(34)));
            row.addView(tile);
        }
        LinearLayout bodyCol = new LinearLayout(this);
        bodyCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bodyLp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        bodyLp.leftMargin = dp(10);
        bodyCol.setLayoutParams(bodyLp);
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER_VERTICAL);
        TextView appTv = new TextView(this);
        appTv.setText(appName);
        appTv.setTextSize(13);
        appTv.setTextColor(L_INK);
        appTv.setTypeface(appTv.getTypeface(),
                android.graphics.Typeface.BOLD);
        row1.addView(appTv);
        View sp = new View(this);
        row1.addView(sp, new LinearLayout.LayoutParams(
                0, 1, 1f));
        TextView timeTv = new TextView(this);
        timeTv.setText(timeText);
        timeTv.setTextSize(11);
        timeTv.setTextColor(Color.rgb(147, 165, 177));
        row1.addView(timeTv);
        bodyCol.addView(row1);
        TextView bodyTv = new TextView(this);
        bodyTv.setText(body);
        bodyTv.setTextSize(12.5f);
        bodyTv.setTextColor(L_SUB);
        bodyTv.setMaxLines(2);
        bodyTv.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        bodyCol.addView(bodyTv);
        row.addView(bodyCol);
        return row;
    }

    private static String homeUrlDec(String s) {
        if (s == null) {
            return "";
        }
        try {
            return java.net.URLDecoder.decode(s, "UTF-8");
        } catch (Throwable t) {
            return s;
        }
    }

    /** v925: 主页数据刷新——全部读现有落盘口径，任一
     * 读不到就走预览示意，绝不抛。onCreate 建页与
     * onResume 各调一次。 */
    private void refreshHomeData() {
        if (homeSummaryBody == null) {
            return;
        }
        String today = new java.text.SimpleDateFormat(
                "yyyy-MM-dd", java.util.Locale.US)
                        .format(new java.util.Date());
        // ---- 摘要（today_line.txt，格式与 BubbleWindow
        // loadTodayLineFile 同：ms\u0001文\u0001fromSum
        // [\u0001free|paid]，只认当天的）----
        boolean sumFilled = false;
        try {
            String s = SettingsStore.readTextRobust(
                    SettingsStore.DIR_PUBLIC
                            + "/today_line.txt");
            if (s != null) {
                int sep = s.indexOf('\u0001');
                if (sep > 0) {
                    long at = Long.parseLong(
                            s.substring(0, sep).trim());
                    String rest = s.substring(sep + 1);
                    String src = "";
                    int sepSrc = rest.lastIndexOf('\u0001');
                    if (sepSrc > 0) {
                        String tail = rest.substring(
                                sepSrc + 1).trim();
                        if ("free".equals(tail)
                                || "paid".equals(tail)) {
                            src = tail;
                            rest = rest.substring(0, sepSrc);
                        }
                    }
                    int sep2 = rest.lastIndexOf('\u0001');
                    boolean fromSum = sep2 > 0 && "1".equals(
                            rest.substring(sep2 + 1).trim());
                    String text = (sep2 > 0
                            ? rest.substring(0, sep2) : rest)
                                    .trim();
                    String dayOfAt =
                            new java.text.SimpleDateFormat(
                                    "yyyy-MM-dd",
                                    java.util.Locale.US)
                                            .format(
                                                    new java.util
                                                            .Date(at));
                    if (!text.isEmpty()
                            && today.equals(dayOfAt)) {
                        homeSummaryTitle.setText(fromSum
                                ? "今日摘要" : "今日心语");
                        homeSummaryBody.setText(text);
                        homeSummarySub.setText(
                                new java.text.SimpleDateFormat(
                                        "HH:mm",
                                        java.util.Locale.US)
                                                .format(
                                                        new java.util
                                                                .Date(at))
                                        + " 更新");
                        applyHomeSrcTag(src);
                        sumFilled = true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (!sumFilled) {
            homeSummaryTitle.setText("今日摘要");
            homeSummaryBody.setText("下午三点的高铁票已经"
                    + "出票了，记得提前到站；快递也到驿站"
                    + "了，回来顺路取一下。");
            homeSummarySub.setText("晴 18°C · 农历十月廿一"
                    + " · 今天没有别的安排");
            applyHomeSrcTag("free");
        }
        // ---- 镜像（light_mirror.txt）：音乐 / 收纳栈 /
        // 时光机计数 ----
        String musicSong = null;
        String musicArtist = null;
        int stackCount = 0;
        int recallCount = 0;
        java.util.ArrayList<String[]> stackRows =
                new java.util.ArrayList<>();
        try {
            String m = SettingsStore.readTextRobust(
                    "/sdcard/flymebobo/light_mirror.txt");
            if (m != null) {
                for (String line : m.split("\n")) {
                    String[] p = line.split("\t", -1);
                    if (p.length == 0) {
                        continue;
                    }
                    if ("M".equals(p[0]) && p.length >= 4) {
                        musicSong = homeUrlDec(p[2]);
                        musicArtist = homeUrlDec(p[3]);
                    } else if ("C".equals(p[0])) {
                        stackCount++;
                        if (stackRows.size() < 2
                                && p.length >= 5) {
                            stackRows.add(p);
                        }
                    } else if ("R".equals(p[0])) {
                        recallCount++;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (musicSong != null && !musicSong.isEmpty()) {
            homeMusicName.setText(musicSong);
            homeMusicSub.setText(musicArtist == null
                    ? "" : musicArtist);
            homeMusicSub.setVisibility(
                    musicArtist == null
                            || musicArtist.isEmpty()
                                    ? View.GONE : View.VISIBLE);
        } else {
            homeMusicName.setText("海阔天空 — Beyond");
            homeMusicSub.setText("原谅我这一生不羁放纵爱自由");
            homeMusicSub.setVisibility(View.VISIBLE);
        }
        homeNotifList.removeAllViews();
        if (!stackRows.isEmpty()) {
            for (int i = 0; i < stackRows.size(); i++) {
                String[] p = stackRows.get(i);
                String pkg = homeUrlDec(p[1]);
                String title = homeUrlDec(p[2]);
                String text = homeUrlDec(p[3]);
                long when = 0;
                try {
                    when = Long.parseLong(p[4].trim());
                } catch (Throwable ignored) {
                }
                String label = pkg;
                android.graphics.drawable.Drawable icon =
                        null;
                try {
                    android.content.pm.ApplicationInfo ai =
                            getPackageManager()
                                    .getApplicationInfo(pkg, 0);
                    CharSequence cs = getPackageManager()
                            .getApplicationLabel(ai);
                    if (cs != null) {
                        label = cs.toString();
                    }
                    icon = getPackageManager()
                            .getApplicationIcon(ai);
                } catch (Throwable ignored) {
                }
                String body = text.isEmpty() ? title
                        : (title.isEmpty()
                                || title.equals(text) ? text
                                : title + "：" + text);
                String timeText = when > 0
                        ? new java.text.SimpleDateFormat(
                                "HH:mm",
                                java.util.Locale.US).format(
                                        new java.util.Date(when))
                        : "";
                if (i > 0) {
                    homeNotifList.addView(
                            homeNotifDivider());
                }
                homeNotifList.addView(buildHomeNotifRow(
                        icon,
                        label.isEmpty() ? "?"
                                : label.substring(0, 1),
                        PILL_TEAL, label, body, timeText,
                        i > 0));
            }
        } else {
            homeNotifList.addView(buildHomeNotifRow(null,
                    "微", Color.rgb(47, 184, 77), "微信",
                    "妈妈：晚上回来吃饭吗，我炖了汤",
                    "14:32", false));
            homeNotifList.addView(homeNotifDivider());
            homeNotifList.addView(buildHomeNotifRow(null,
                    "邮", Color.rgb(62, 124, 177), "邮箱",
                    "您的高铁票订单已出票：G1234 次，"
                            + "二等座 06 车 12A",
                    "13:05", true));
        }
        homePanelFootCount.setText("收纳 " + stackCount
                + " 条");
        // ---- 今日收纳（journal 当日流水行数）----
        int collected = 0;
        try {
            String j = SettingsStore.readTextRobust(
                    SettingsStore.DIR_PUBLIC + "/journal-"
                            + today + ".txt");
            if (j != null) {
                for (String line : j.split("\n")) {
                    if (!line.trim().isEmpty()) {
                        collected++;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        homeStatCollected.setText(String.valueOf(collected));
        // ---- 今日已处理（today_handled.txt，与
        // BubbleWindow.todayHandledCount 同口径）----
        int handled = 0;
        try {
            String s = SettingsStore.readTextRobust(
                    SettingsStore.DIR_PUBLIC
                            + "/today_handled.txt");
            if (s != null) {
                String[] p = s.trim().split("\u0001", -1);
                if (p.length >= 2 && today.equals(p[0])) {
                    handled = Integer.parseInt(p[1].trim());
                }
            }
        } catch (Throwable ignored) {
        }
        homeStatHandled.setText(String.valueOf(handled));
        homeStatRecall.setText(String.valueOf(recallCount));
    }

    private View homeNotifDivider() {
        View div = new View(this);
        div.setBackgroundColor(Color.rgb(230, 236, 240));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.leftMargin = dp(48);
        div.setLayoutParams(lp);
        return div;
    }

    private void applyHomeSrcTag(String src) {
        if ("free".equals(src)) {
            homeSummaryTag.setText("免费");
            homeSummaryTag.setTextColor(PILL_TEAL);
            homeSummaryTag.setBackground(rounded(
                    PILL_TEAL_BG, dp(6)));
            homeSummaryTag.setVisibility(View.VISIBLE);
        } else if ("paid".equals(src)) {
            homeSummaryTag.setText("付费");
            homeSummaryTag.setTextColor(
                    Color.rgb(185, 106, 27));
            homeSummaryTag.setBackground(rounded(
                    Color.rgb(253, 240, 226), dp(6)));
            homeSummaryTag.setVisibility(View.VISIBLE);
        } else {
            homeSummaryTag.setVisibility(View.GONE);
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

    // ---- 主页 ⇄ 设置页切换（点按与手势共用）----

    private int pageWidth() {
        int w = scrollView != null ? scrollView.getWidth()
                : 0;
        if (w <= 0) {
            w = getResources().getDisplayMetrics()
                    .widthPixels;
        }
        return w;
    }

    private void showSettingsPage(boolean animate) {
        switchPage(false, animate);
    }

    private void showHomePage(boolean animate) {
        switchPage(true, animate);
    }

    private void switchPage(final boolean toHome,
            boolean animate) {
        if (homeRoot == null || settingsRoot == null
                || pageAnimating || onHomePage == toHome) {
            return;
        }
        final View incoming = toHome ? homeRoot
                : settingsRoot;
        final View outgoing = toHome ? settingsRoot
                : homeRoot;
        onHomePage = toHome;
        if (scrollView != null) {
            scrollView.scrollTo(0, 0);
        }
        if (!animate) {
            incoming.setVisibility(View.VISIBLE);
            incoming.setTranslationX(0f);
            outgoing.setVisibility(View.GONE);
            outgoing.setTranslationX(0f);
            return;
        }
        pageAnimating = true;
        final float dir = toHome ? -1f : 1f;
        final int w = pageWidth();
        incoming.setVisibility(View.VISIBLE);
        incoming.setTranslationX(dir * w);
        outgoing.setTranslationX(0f);
        outgoing.animate().translationX(-dir * w)
                .setDuration(240)
                .setInterpolator(
                        new android.view.animation
                                .DecelerateInterpolator())
                .start();
        incoming.animate().translationX(0f)
                .setDuration(240)
                .setInterpolator(
                        new android.view.animation
                                .DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        outgoing.setVisibility(View.GONE);
                        outgoing.setTranslationX(0f);
                        pageAnimating = false;
                    }
                }).start();
    }

    // ---- 左右滑翻页（PageScrollView 回调）----
    // 手势口径（wei 2026-12-02）：主页左滑进设置、
    // 设置右滑回主页；横向位移明显大于纵向才接管；
    // 起手落在横向控件（滑杆/输入框/可横滚区）上不
    // 抢。跟手位移，松手按 1/4 屏宽吸附或回弹。

    private View dragIncoming;
    private float dragDir = 1f;

    private void beginPageDrag() {
        if (homeRoot == null || settingsRoot == null
                || pageAnimating) {
            dragIncoming = null;
            return;
        }
        dragDir = onHomePage ? 1f : -1f;
        dragIncoming = onHomePage ? settingsRoot : homeRoot;
        View current = onHomePage ? homeRoot : settingsRoot;
        current.setTranslationX(0f);
        dragIncoming.setVisibility(View.VISIBLE);
        dragIncoming.setTranslationX(
                dragDir * pageWidth());
    }

    private void updatePageDrag(float dx) {
        if (dragIncoming == null) {
            return;
        }
        float w = pageWidth();
        float clamped = dragDir > 0
                ? Math.max(-w, Math.min(0f, dx))
                : Math.max(0f, Math.min(w, dx));
        View current = onHomePage ? homeRoot : settingsRoot;
        current.setTranslationX(clamped);
        dragIncoming.setTranslationX(clamped + dragDir * w);
    }

    private void endPageDrag(float dx) {
        if (dragIncoming == null) {
            return;
        }
        final View incoming = dragIncoming;
        dragIncoming = null;
        final View current = onHomePage ? homeRoot
                : settingsRoot;
        final float w = pageWidth();
        final boolean commit = Math.abs(dx) > w / 4f;
        pageAnimating = true;
        if (commit) {
            final boolean toHome = !onHomePage;
            onHomePage = toHome;
            if (scrollView != null) {
                scrollView.scrollTo(0, 0);
            }
            current.animate().translationX(-dragDir * w)
                    .setDuration(200)
                    .setInterpolator(
                            new android.view.animation
                                    .DecelerateInterpolator())
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            current.setVisibility(View.GONE);
                            current.setTranslationX(0f);
                            pageAnimating = false;
                        }
                    }).start();
            incoming.animate().translationX(0f)
                    .setDuration(200)
                    .setInterpolator(
                            new android.view.animation
                                    .DecelerateInterpolator())
                    .start();
        } else {
            current.animate().translationX(0f)
                    .setDuration(200)
                    .setInterpolator(
                            new android.view.animation
                                    .DecelerateInterpolator())
                    .start();
            incoming.animate()
                    .translationX(dragDir * w)
                    .setDuration(200)
                    .setInterpolator(
                            new android.view.animation
                                    .DecelerateInterpolator())
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            incoming.setVisibility(View.GONE);
                            incoming.setTranslationX(0f);
                            pageAnimating = false;
                        }
                    }).start();
        }
    }

    /** 起手命中横向控件判定：沿命中链找 SeekBar /
     * 横向滚动容器 / 输入框 / 可横滚视图，命中任一
     * 就不抢手势（滑杆拖动、chips 横滑、输入框选字
     * 都不受翻页影响）。 */
    private boolean pageDragBlockedAt(float x, float y) {
        if (scrollView == null
                || scrollView.getChildCount() == 0) {
            return false;
        }
        View rootV = scrollView.getChildAt(0);
        float cx = x - rootV.getLeft()
                + scrollView.getScrollX();
        float cy = y - rootV.getTop()
                + scrollView.getScrollY();
        return findPageDragBlocker(rootV, cx, cy);
    }

    private boolean findPageDragBlocker(View parent,
            float x, float y) {
        if (!(parent instanceof ViewGroup)) {
            return false;
        }
        ViewGroup vg = (ViewGroup) parent;
        for (int i = vg.getChildCount() - 1; i >= 0; i--) {
            View c = vg.getChildAt(i);
            if (c.getVisibility() != View.VISIBLE) {
                continue;
            }
            float lx = x - c.getLeft();
            float ly = y - c.getTop();
            if (lx < 0 || ly < 0 || lx > c.getWidth()
                    || ly > c.getHeight()) {
                continue;
            }
            if (isPageDragBlocker(c)) {
                return true;
            }
            return findPageDragBlocker(c, lx, ly);
        }
        return false;
    }

    private boolean isPageDragBlocker(View v) {
        if (v instanceof SeekBar
                || v instanceof android.widget
                        .HorizontalScrollView
                || v instanceof EditText) {
            return true;
        }
        try {
            return v.canScrollHorizontally(1)
                    || v.canScrollHorizontally(-1);
        } catch (Throwable t) {
            return false;
        }
    }

    /** v925: 主页 ⇄ 设置页左右滑的 ScrollView——只在
     * onInterceptTouchEvent 阶段做方向判定：纵向占优
     * 立刻放行给原纵向滚动；横向占优（|dx|>2|dy| 且
     * 超过 2 倍 touchSlop）且方向与当前页匹配、起手
     * 不在横向控件上才拦截转翻页拖动。 */
    private class PageScrollView extends ScrollView {
        private float downX;
        private float downY;
        private boolean gestureDead;
        private boolean gestureBlocked;
        private boolean pageDragging;

        PageScrollView(Context c) {
            super(c);
        }

        @Override
        public boolean onInterceptTouchEvent(
                android.view.MotionEvent ev) {
            switch (ev.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    downX = ev.getX();
                    downY = ev.getY();
                    gestureDead = false;
                    pageDragging = false;
                    gestureBlocked = pageDragBlockedAt(
                            ev.getX(), ev.getY());
                    break;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (pageDragging) {
                        return true;
                    }
                    if (!gestureDead && !gestureBlocked
                            && !pageAnimating) {
                        float dx = ev.getX() - downX;
                        float dy = ev.getY() - downY;
                        float adx = Math.abs(dx);
                        float ady = Math.abs(dy);
                        int slop = android.view
                                .ViewConfiguration.get(
                                        getContext())
                                        .getScaledTouchSlop();
                        if (ady > slop && ady >= adx) {
                            gestureDead = true;
                        } else if (adx > slop * 2
                                && adx > 2f * ady) {
                            boolean valid = onHomePage
                                    ? dx < 0 : dx > 0;
                            if (valid) {
                                pageDragging = true;
                                beginPageDrag();
                                return true;
                            }
                            gestureDead = true;
                        }
                    }
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    gestureDead = false;
                    break;
                default:
                    break;
            }
            return super.onInterceptTouchEvent(ev);
        }

        @Override
        public boolean onTouchEvent(
                android.view.MotionEvent ev) {
            if (pageDragging) {
                switch (ev.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_MOVE:
                        updatePageDrag(ev.getX() - downX);
                        return true;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent
                            .ACTION_CANCEL:
                        pageDragging = false;
                        endPageDrag(ev.getX() - downX);
                        return true;
                    default:
                        return true;
                }
            }
            return super.onTouchEvent(ev);
        }
    }

    @Override
    public void onBackPressed() {
        // v925: 设置页按返回先回主页，主页再按才是退出。
        if (!onHomePage) {
            showHomePage(true);
            return;
        }
        super.onBackPressed();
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

    /** v907: 卡内折叠组头——与「卡片透明度调整」同款
     * （标题 14sp 粗 + buildExpandChevron 中心旋转箭
     * 头），点按回调由调用方给（切本组展开态）。chevOut
     * 回带箭头引用，供 setChevronExpanded 刷状态。 */
    private LinearLayout buildFoldGroupHead(String title,
            TextView[] chevOut, View.OnClickListener onClick) {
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
        t.setTextSize(14);
        t.setTextColor(L_INK);
        t.setTypeface(t.getTypeface(),
                android.graphics.Typeface.BOLD);
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(t);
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

    /** v1027: 静默规则入口卡——合并页落地后主页只留
     *  一行导航（与「数据与关于」卡的功耗统计行同款：
     *  flatCard + flatNavRow + flatChevron），点开
     *  QuietRulesActivity 合并页。 */
    private View buildQuietRulesEntryCard() {
        LinearLayout card = flatCard();
        card.setPadding(dp(16), dp(6), dp(16), dp(6));
        LinearLayout row = flatNavRow("静默规则",
                "免打扰 · 场景 · 应用名单，都在这一页");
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
    private final View[] healthDots = new View[7];
    private final TextView[] healthVals = new TextView[7];
    private final TextView[] healthSubs = new TextView[7];
    private TextView healthFailBox;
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
        String[] names = {"借道连接", "自带 Key",
                "Agent 供血", "机器人换供血", "证余量",
                "上次唤醒 Aicy", "今日借道"};
        for (int i = 0; i < names.length; i++) {
            if (i > 0) {
                block.addView(hairline());
            }
            block.addView(buildHealthRow(i, names[i]));
        }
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
        // 失败原因框（预览 failbox：浅底圆角一段话，
        // 颜色随状态在 refreshHealthViews 里换）。
        healthFailBox = new TextView(this);
        healthFailBox.setTextSize(12.5f);
        healthFailBox.setLineSpacing(0, 1.65f);
        healthFailBox.setPadding(dp(13), dp(11),
                dp(13), dp(11));
        LinearLayout.LayoutParams fbLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        fbLp.topMargin = dp(10);
        healthFailBox.setLayoutParams(fbLp);
        block.addView(healthFailBox);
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
                "证快过期、借道断开或连续失败时，呼吸灯"
                        + "闪一轮、面板里留一行告知",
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
        } else if (lastAt > 0) {
            sb.append(" · ").append(timeLabel)
                    .append(fmtHealthClock(lastAt));
        } else {
            sb.append(" · 暂无记录");
        }
        setHealthSub(idx, sb.toString());
    }

    private void styleHealthFailBox(int style) {
        if (healthFailBox == null) {
            return;
        }
        if (style == 2) {
            healthFailBox.setBackground(rounded(
                    Color.rgb(254, 242, 242), dp(14)));
            healthFailBox.setTextColor(
                    Color.rgb(153, 27, 27));
        } else if (style == 1) {
            healthFailBox.setBackground(rounded(
                    Color.rgb(255, 251, 235), dp(14)));
            healthFailBox.setTextColor(
                    Color.rgb(146, 64, 14));
        } else {
            healthFailBox.setBackground(rounded(
                    Color.rgb(248, 250, 252), dp(14)));
            healthFailBox.setTextColor(
                    Color.rgb(71, 85, 105));
        }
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
        boolean keyActive = "byok".equals(
                aiP.getString("aiChannel", "aicy"))
                || (borrowBad && keyConfigured);
        // ---- 详情行 0：借道 ----
        if (healthVals[0] != null) {
            if (aiLampSysState == 1) {
                setHealthVal(0, "已连接", HV_OK);
                setHealthSub(0, "超级 Aicy 已连接");
            } else if (aiLampSysState == 2) {
                setHealthVal(0, "未连接", HV_BAD);
                setHealthSub(0, "超级 Aicy 未连接");
            } else {
                setHealthVal(0, "未检测", HV_DIM);
                setHealthSub(0, "展开通道组时自动检测");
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
                    sb.append(" · ")
                            .append(humanKeyErr(
                                    keyTestErr));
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
            } else if (tokenWarn) {
                setHealthVal(4, tokenDaysLeft <= 0
                        ? "还剩不到 1 天"
                        : "还剩 " + tokenDaysLeft + " 天",
                        HV_WARN);
                healthDots[4].setVisibility(
                        View.VISIBLE);
                setHealthDot(healthDots[4], 2);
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
            }
        }
        // ---- 详情行 6：今日借道 ----
        if (healthVals[6] != null) {
            setHealthSub(6, "与功耗统计同源");
            healthDots[6].setVisibility(View.GONE);
            long okN = h.todayOk();
            long failN = h.todayFail();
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
        // ---- 失败原因框 ----
        if (healthFailBox != null) {
            boolean hasFail = h.lastFailAt > 0
                    && h.lastFailCode != null
                    && !h.lastFailCode.isEmpty();
            if (borrowBad || hasFail) {
                String reason;
                if (hasFail) {
                    reason = humanBorrowFail(
                            h.lastFailCode,
                            h.lastFailDetail);
                } else if (tokenExpired) {
                    reason = humanBorrowFail(
                            BorrowHealth.CODE_TOKEN, "");
                } else {
                    reason = "借道未连接，打开一次 "
                            + "Aicy 或点立即体检再试。";
                }
                healthFailBox.setText(
                        "最近一次失败：" + reason);
                styleHealthFailBox(borrowBad ? 2 : 0);
            } else if (tokenWarn) {
                healthFailBox.setText("提醒：证还剩 "
                        + (tokenDaysLeft <= 0
                                ? "不到 1" : tokenDaysLeft)
                        + " 天（不足 3 天变橙）。借道侧"
                        + "会在临期时顺手续证，一般不用"
                        + "管；真过期了会自动清证、下次"
                        + "唤醒时重新换。");
                styleHealthFailBox(1);
            } else {
                healthFailBox.setText("最近一次失败：无");
                styleHealthFailBox(0);
            }
        }
        // ---- 主页摘要卡 ----
        if (healthSumVerdict != null) {
            int dBorrow = borrowBad ? 3
                    : tokenWarn ? 2
                            : aiLampSysState == 1 ? 1
                                    : aiLampSysState == 2
                                            ? 3 : 0;
            int dKey = !keyConfigured ? 0
                    : keyBad ? 3 : keyOk ? 1 : 0;
            int dAgent = !agentOn ? 0
                    : borrowBad ? 3 : 1;
            int dBrain = !brainOn ? 0
                    : borrowBad ? 3 : 1;
            int[] ds = {dBorrow, dKey, dAgent, dBrain};
            boolean anyRed = false;
            boolean anyOrange = false;
            for (int d : ds) {
                if (d == 3) {
                    anyRed = true;
                }
                if (d == 2) {
                    anyOrange = true;
                }
            }
            int totalState = anyRed ? 3
                    : anyOrange ? 2
                            : dBorrow == 1 ? 1 : 0;
            setHealthDot(healthSumTotalDot, totalState);
            for (int i = 0; i < 4; i++) {
                setHealthDot(healthSumDots[i], ds[i]);
            }
            if (borrowBad) {
                healthSumVerdict.setText(keyConfigured
                        ? "借道已断开，正在走自带 Key"
                        : "借道已断开，自带 Key 未配置");
                healthSumVerdict.setTextColor(HV_BAD);
            } else if (tokenWarn) {
                healthSumVerdict.setText("借道证剩 "
                        + (tokenDaysLeft <= 0
                                ? "不到 1" : tokenDaysLeft)
                        + " 天，留意");
                healthSumVerdict.setTextColor(HV_WARN);
            } else if (aiLampSysState == 1) {
                healthSumVerdict.setText("一切正常");
                healthSumVerdict.setTextColor(
                        Color.rgb(71, 85, 105));
            } else {
                healthSumVerdict.setText(
                        "点开查看通道状态");
                healthSumVerdict.setTextColor(
                        Color.rgb(71, 85, 105));
            }
        }
    }

    /** 「立即体检」：真跑一遍——借道试问 + Key 测
     *  试连接 + 供血见证重推，逐项回来逐项刷新；两
     *  路都收尾后恢复按钮文案。已有探测在跑的一路
     *  不重复发（它的回调照样刷新本块）。 */
    private void runHealthCheckNow() {
        if (healthCheckRunning) {
            return;
        }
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
        if (!aicyTestRunning) {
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
        if (!aiKeyProbeRunning) {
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

    /** 主页摘要卡点按：切设置页 + 展开 Ai 卡「AI
     *  通道」组 + 滚到体检块（沿主页早报入口的时序
     *  口径：切页后延时等布局完成再滚）。 */
    private void jumpToHealthDetail() {
        // v1061: 走到体检详情 = 借道异常「已看过」，
        // 当前异常降为只留条、不再闪（BorrowAlert
        // 防扰账）。
        BorrowAlert.markSeen(this);
        showSettingsPage(true);
        expandCard("aichannelfold");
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
        boolean aiRiskAicy = "aicy".equals(
                ctx.getSharedPreferences("flymebobo_ai",
                        android.content.Context.MODE_PRIVATE)
                        .getString(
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
            wlp.width = (int) (getResources()
                    .getDisplayMetrics().widthPixels * 0.88);
            win.setAttributes(wlp);
        }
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
        LinearLayout head = flatCardHead("Ai",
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

        body.addView(buildSubSwitch(new Feature(
                "aiEnabled", "AI 总开关",
                "收纳摘要与语义打标，默认关；开启后通知标题与正文会发送给 AI 服务",
                "", Color.rgb(37, 99, 235), "AI", false,
                null)));
        lightAiSubViews.clear();
        // v908: 五个折叠组先建头与块、按序入 body（总开
        // 关之下平铺只剩五组头），内容在下方各段构建时
        // 分别装进对应块（构建顺序不等于视觉顺序）。组
        // 头登记整卡置灰（refreshAiLinkage），块不登记
        // （块内各行照旧各自登记，防双重压暗）。
        TextView[] aiSumChevOut = new TextView[1];
        LinearLayout aiSumHead = buildFoldGroupHead(
                "摘要与打标", aiSumChevOut,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        setAiSumFoldExpanded(!aiSumFoldOpen[0]);
                    }
                });
        aiSumFoldChev = aiSumChevOut[0];
        body.addView(aiSumHead);
        lightAiSubViews.put("aiSumFoldHead", aiSumHead);
        aiSumFoldBlock = buildFoldGroupBlock();
        body.addView(aiSumFoldBlock);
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
        TextView[] aiMemChevOut = new TextView[1];
        LinearLayout aiMemHead = buildFoldGroupHead(
                "记忆与提示词", aiMemChevOut,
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
        // AI 通道组头是定制款：标题 + 右侧当前通道摘要
        // （aiChannelSummary，随通道切换刷新）+ 箭头。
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
        aiChTitle.setText("AI 通道");
        aiChTitle.setTextSize(14);
        aiChTitle.setTextColor(L_INK);
        aiChTitle.setTypeface(aiChTitle.getTypeface(),
                android.graphics.Typeface.BOLD);
        aiChHead.addView(aiChTitle);
        aiChannelSummary = new TextView(this);
        aiChannelSummary.setTextSize(12.5f);
        aiChannelSummary.setTextColor(PILL_TEAL);
        aiChannelSummary.setGravity(Gravity.RIGHT);
        LinearLayout.LayoutParams aiChSumLp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        aiChSumLp.rightMargin = dp(8);
        aiChannelSummary.setLayoutParams(aiChSumLp);
        aiChHead.addView(aiChannelSummary);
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
        aiSumFoldBlock.addView(aiShowBox);
        refreshAiShowChips();
        View aiSumRow = buildSubSwitch(new Feature(
                "aiSummary", "AI 摘要",
                "面板顶部一句话总结收纳里的通知",
                "", Color.rgb(37, 99, 235), "摘", true, null));
        lightAiSubViews.put("aiSummary", aiSumRow);
        aiSumFoldBlock.addView(aiSumRow);
        aiSumFoldBlock.addView(hairline());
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
        aiSumFoldBlock.addView(aiSumFastRow);
        aiSumFoldBlock.addView(hairline());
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
        aiSumFoldBlock.addView(aiTodayRow);
        aiSumFoldBlock.addView(hairline());
        View aiSceneFollowRow = buildSubSwitch(new Feature(
                "aiFlashSceneFollow", "跟随场景模式",
                "场景中摘要和心语不闪，开着更安静",
                "", Color.rgb(37, 99, 235), "景", true,
                null));
        lightAiSubViews.put("aiFlashSceneFollow",
                aiSceneFollowRow);
        aiSumFoldBlock.addView(aiSceneFollowRow);
        aiSumFoldBlock.addView(hairline());
        // v1010: 锁屏摘要（wei 定，默认关）——息屏/锁
        // 屏时也发 AI 生成请求，结果只存信息卡摘要槽、
        // 不在锁屏上闪；出声归语音播报的「锁屏播报」
        // 开关管。键 lockSummary，门在 BubbleWindow
        // （refreshLightDot 息屏早退分支补调请求 +
        // onAiResult 采用时锁屏压闪）；置灰随
        // lightAiSubViews 登记走 refreshAiLinkage。
        View aiLockSummaryRow = buildSubSwitch(new Feature(
                "lockSummary", "锁屏摘要",
                "锁屏时也生成摘要，解锁在面板里看",
                "", Color.rgb(37, 99, 235), "锁", false,
                null));
        lightAiSubViews.put("lockSummary",
                aiLockSummaryRow);
        aiSumFoldBlock.addView(aiLockSummaryRow);
        // v908: 提示词按钮挪去「记忆与提示词」组后，本
        // 行与下方语义打标之间补一条发丝线（原靠按钮
        // 的间距分隔）。
        aiSumFoldBlock.addView(hairline());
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
                "给收纳通知打疑似诈骗 / 促销 / 重要标签",
                "", Color.rgb(37, 99, 235), "标", true, null));
        lightAiSubViews.put("aiTags", aiTagRow);
        aiSumFoldBlock.addView(aiTagRow);
        aiSumFoldBlock.addView(hairline());
        View aiTagFastRow = buildSubSwitch(new Feature(
                "aiTagsFast", "打标快速模式",
                "关掉思考过程，打标出得更快",
                "", Color.rgb(37, 99, 235), "速", true,
                null));
        lightAiSubViews.put("aiTagsFast", aiTagFastRow);
        aiSumFoldBlock.addView(aiTagFastRow);
        // v1031: 打标自学状态行（wei 口径：不加开
        // 关——AI 打标开着就跟着学；这一行只读状态
        // + 清空重学）。不登记 lightAiSubViews：词
        // 表在 AI 全关时照样命中打标，计数与清空也
        // 必须在 AI 关着时可用，不随总开关置灰。
        aiSumFoldBlock.addView(hairline());
        LinearLayout learnedRow = new LinearLayout(this);
        learnedRow.setOrientation(
                LinearLayout.HORIZONTAL);
        learnedRow.setGravity(Gravity.CENTER_VERTICAL);
        learnedRow.setPadding(0, dp(11), 0, dp(11));
        LinearLayout learnedTexts = new LinearLayout(this);
        learnedTexts.setOrientation(LinearLayout.VERTICAL);
        learnedTexts.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        TextView learnedTitle = new TextView(this);
        learnedTitle.setText("本地打标词表");
        learnedTitle.setTextSize(15);
        learnedTitle.setTextColor(L_INK);
        learnedTitle.setTypeface(
                learnedTitle.getTypeface(),
                android.graphics.Typeface.BOLD);
        learnedTexts.addView(learnedTitle);
        TextView learnedSub = new TextView(this);
        learnedSub.setText("AI 打过的标会沉淀到这里，"
                + "之后同类通知本地直接打标，AI 关了也能用");
        learnedSub.setTextSize(12);
        learnedSub.setTextColor(L_SUB);
        learnedTexts.addView(learnedSub);
        learnedRow.addView(learnedTexts);
        learnedTagsCount = new TextView(this);
        learnedTagsCount.setTextSize(12.5f);
        learnedTagsCount.setTextColor(PILL_TEAL);
        learnedTagsCount.setGravity(Gravity.RIGHT);
        learnedRow.addView(learnedTagsCount);
        aiSumFoldBlock.addView(learnedRow);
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
                        LearnedTags.clear();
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
        aiSumFoldBlock.addView(learnedClearBtn);
        refreshLearnedTagsCount();
        // v1034: 标签类型开关入口行（wei 点定：每
        // 个标签类型一个开关）——紧挨词表行下方，
        // 点开整页 TagSwitchActivity 逐类拨开关。
        // 同词表行口径：不登记 lightAiSubViews——
        // 类型开关同时管本地词表命中，AI 全关时也
        // 要能进页拨动，不随总开关置灰。
        aiSumFoldBlock.addView(hairline());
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
        aiSumFoldBlock.addView(tagRow);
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
        tagPosLabel.setText("标签位置");
        tagPosLabel.setTextSize(15);
        tagPosLabel.setTextColor(L_INK);
        tagPosLabel.setTypeface(
                tagPosLabel.getTypeface(),
                android.graphics.Typeface.BOLD);
        tagPosBox.addView(tagPosLabel);
        TextView tagPosSub = new TextView(this);
        tagPosSub.setText("正文前：标签在正文开头；"
                + "右端：标签和时间叠在行尾");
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
        tagPosRow.addView(buildTagPosChip("body", "正文前"));
        tagPosRow.addView(buildTagPosChip("tail", "右端"));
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
                + "描边：透明底、彩色边和字");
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
        tagStyleBox.addView(tagStyleRow);
        this.tagStyleBox = tagStyleBox;
        aiSumFoldBlock.addView(tagStyleBox);
        refreshTagStyleChips();
        // v634: 昨日回顾 + 早报的 AI 开关（wei 定：
        // 都放 AI 卡里；用 AI 时走当前选的通道，不挑
        // 免费档；两个各有自己的快速模式开关，默认
        // 关——让它慢慢想，像 Kai 一样用心写）。
        // v908: 原「AI 管家」节题已由上方同名折叠组头
        // 取代（组头已登记整卡置灰），节题本体删除。
        View digestAiRow = buildSubSwitch(new Feature(
                "digestAi", "昨日回顾用 AI 写",
                "让 AI 读昨天的通知，像朋友一样写成一段回顾",
                "", Color.rgb(37, 99, 235), "顾", true,
                null));
        lightAiSubViews.put("digestAi", digestAiRow);
        aiButlerFoldBlock.addView(digestAiRow);
        aiButlerFoldBlock.addView(hairline());
        View morningAiRow = buildSubSwitch(new Feature(
                "morningAi", "早报用 AI 写",
                "天气数据不变，AI 把早报正文写成人话",
                "", Color.rgb(37, 99, 235), "报", true,
                null));
        lightAiSubViews.put("morningAi", morningAiRow);
        aiButlerFoldBlock.addView(morningAiRow);
        aiButlerFoldBlock.addView(hairline());
        // v635: 记忆本（wei 预览定版 + 扩围：记习惯、
        // 位置、家、日常）——开关 + 查看入口。
        View memRow = buildSubSwitch(new Feature(
                "aiMemory", "记忆本",
                "让它记住没了结的事、习惯、家和日常，写早报和回顾时带上",
                "", Color.rgb(37, 99, 235), "忆", true,
                null));
        lightAiSubViews.put("aiMemory", memRow);
        aiMemFoldBlock.addView(memRow);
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
        aiMemFoldBlock.addView(memBtn);
        // v908: 提示词按钮入组（本组末位，见上方构建
        // 处的 v908 注）。
        aiMemFoldBlock.addView(promptsBtn);
        // v873: 「查看记忆本」入口此前没登记联动——
        // AI 总开关关时它仍可点（wei：「其他全部灰
        // 色」）。登记进 lightAiSubViews 一并置灰。
        lightAiSubViews.put("aiMemoryView", memBtn);
        View nudgeRow = buildSubSwitch(new Feature(
                "aiNudge", "主动提醒",
                "傍晚时从没了结的事里挑一件，主动闪你一下",
                "", Color.rgb(37, 99, 235), "提", true,
                null));
        lightAiSubViews.put("aiNudge", nudgeRow);
        aiButlerFoldBlock.addView(nudgeRow);
        aiButlerFoldBlock.addView(hairline());
        View todoRow = buildSubSwitch(new Feature(
                "aiTodo", "待办提取",
                "从昨天的通知里摘出要办的事，记进记忆本盯着",
                "", Color.rgb(37, 99, 235), "办", true,
                null));
        lightAiSubViews.put("aiTodo", todoRow);
        aiButlerFoldBlock.addView(todoRow);
        aiButlerFoldBlock.addView(hairline());
        View weeklyRow = buildSubSwitch(new Feature(
                "aiWeekly", "每周回顾",
                "周一早报里附一段上周小结，AI 像朋友一样写",
                "", Color.rgb(37, 99, 235), "周", true,
                null));
        lightAiSubViews.put("aiWeekly", weeklyRow);
        aiButlerFoldBlock.addView(weeklyRow);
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
        final LinearLayout aiSysCard = new LinearLayout(this);
        aiSysCard.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams aiSysCardLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiSysCardLp.topMargin = dp(2);
        aiSysCard.setLayoutParams(aiSysCardLp);
        aiChannelFoldBlock.addView(aiSysCard);
        LinearLayout aiSysHead = new LinearLayout(this);
        aiSysHead.setOrientation(LinearLayout.HORIZONTAL);
        aiSysHead.setGravity(Gravity.CENTER_VERTICAL);
        aiSysHead.setPadding(dp(12), dp(10), dp(12), dp(10));
        aiSysCard.addView(aiSysHead);
        FrameLayout aiSysDot = new FrameLayout(this);
        LinearLayout.LayoutParams aiSysDotLp =
                new LinearLayout.LayoutParams(dp(20), dp(20));
        aiSysDotLp.rightMargin = dp(10);
        aiSysDot.setLayoutParams(aiSysDotLp);
        final View aiSysDotRing = new View(this);
        aiSysDotRing.setLayoutParams(
                new FrameLayout.LayoutParams(dp(20), dp(20)));
        aiSysDot.addView(aiSysDotRing);
        final View aiSysDotInner = new View(this);
        FrameLayout.LayoutParams aiSysDotInLp =
                new FrameLayout.LayoutParams(dp(10), dp(10));
        aiSysDotInLp.gravity = Gravity.CENTER;
        aiSysDotInner.setLayoutParams(aiSysDotInLp);
        android.graphics.drawable.GradientDrawable aiSysDotInG =
                new android.graphics.drawable.GradientDrawable();
        aiSysDotInG.setShape(
                android.graphics.drawable.GradientDrawable.OVAL);
        aiSysDotInG.setColor(PILL_TEAL);
        aiSysDotInner.setBackground(aiSysDotInG);
        aiSysDot.addView(aiSysDotInner);
        aiSysHead.addView(aiSysDot);
        LinearLayout aiSysTexts = new LinearLayout(this);
        aiSysTexts.setOrientation(LinearLayout.VERTICAL);
        aiSysTexts.setLayoutParams(
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        TextView aiSysName = new TextView(this);
        aiSysName.setText("系统 AI · 免费");
        aiSysName.setTextSize(14);
        aiSysName.setTextColor(L_INK);
        aiSysName.setTypeface(aiSysName.getTypeface(),
                android.graphics.Typeface.BOLD);
        aiSysTexts.addView(aiSysName);
        TextView aiSysSub = new TextView(this);
        aiSysSub.setText("借用 Aicy 免费通道，不用 Key");
        aiSysSub.setTextSize(12);
        aiSysSub.setTextColor(L_SUB);
        aiSysTexts.addView(aiSysSub);
        aiSysHead.addView(aiSysTexts);
        // v912: 通道指示灯原在此（卡头右上角小圆
        // 点）。v1023: wei 定所有连接绿灯整合进借道
        // 体检块——本卡头不再留灯，aiLampSys 字段改
        // 绑体检块「借道连接」行的灯（见
        // buildHealthBlock），探测与上色逻辑不动。
        final LinearLayout aiSysBody = new LinearLayout(this);
        aiSysBody.setOrientation(LinearLayout.VERTICAL);
        aiSysBody.setPadding(dp(12), 0, dp(12), dp(12));
        aiSysCard.addView(aiSysBody);
        final TextView aiAicyStatus = new TextView(this);
        aiAicyStatus.setText("正在检测超级 Aicy…");
        aiAicyStatus.setTextSize(14);
        aiAicyStatus.setTextColor(L_INK);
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
        // v908: 「风险说明」点开显示全文（v727 定稿两句
        // 合并，一字不改），默认收起。
        final TextView aiRiskFull = new TextView(this);
        aiRiskFull.setText("借用 Aicy 遗留免费通道，不涉及收费项目。本通道为借用通道，分析结果可能不准确，仅供参考。");
        aiRiskFull.setTextSize(12.5f);
        aiRiskFull.setTextColor(L_SUB);
        LinearLayout.LayoutParams aiRiskFullLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiRiskFullLp.topMargin = dp(4);
        aiRiskFull.setLayoutParams(aiRiskFullLp);
        aiRiskFull.setVisibility(View.GONE);
        aiSysBody.addView(aiRiskFull);
        LinearLayout aiSysFoot = new LinearLayout(this);
        aiSysFoot.setOrientation(LinearLayout.HORIZONTAL);
        aiSysFoot.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams aiSysFootLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        aiSysFootLp.topMargin = dp(8);
        aiSysFoot.setLayoutParams(aiSysFootLp);
        TextView aiRiskToggle = new TextView(this);
        aiRiskToggle.setText("风险说明");
        aiRiskToggle.setTextSize(13);
        aiRiskToggle.setTextColor(PILL_TEAL);
        aiRiskToggle.setPadding(dp(4), dp(4), dp(8), dp(4));
        aiRiskToggle.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        aiRiskFull.setVisibility(
                                aiRiskFull.getVisibility()
                                        == View.VISIBLE
                                        ? View.GONE
                                        : View.VISIBLE);
                    }
                });
        aiSysFoot.addView(aiRiskToggle);
        aiSysBody.addView(aiSysFoot);
        // v908: 系统 AI 卡整卡登记整卡置灰（卡内子件不
        // 单独登记，防双重压暗；同 v873 整卡口径）。
                lightAiSubViews.put("aiSysCard", aiSysCard);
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
        // v908: 通道刷新——按 aiChannel 选中态涂两卡
        // （选中青绿描边 + 浅青底 + 圆点实心、卡内展开；
        // 未选白底灰描边、卡内收起），并同步卡头通道标
        // 与组头摘要。选中即落盘在卡头点击里（照旧）。
        final Runnable refreshAiChannel = new Runnable() {
            @Override
            public void run() {
                boolean aicy = "aicy".equals(aiPrefs.getString(
                        "aiChannel", "aicy"));
                android.graphics.drawable.GradientDrawable
                        sysBg = new android.graphics.drawable
                                .GradientDrawable();
                sysBg.setColor(aicy ? PILL_TEAL_BG
                        : Color.WHITE);
                sysBg.setStroke(dp(1), aicy ? PILL_TEAL
                        : L_LINE);
                sysBg.setCornerRadius(dp(14));
                aiSysCard.setBackground(sysBg);
                android.graphics.drawable.GradientDrawable
                        keyBg = new android.graphics.drawable
                                .GradientDrawable();
                keyBg.setColor(aicy ? Color.WHITE
                        : PILL_TEAL_BG);
                keyBg.setStroke(dp(1), aicy ? L_LINE
                        : PILL_TEAL);
                keyBg.setCornerRadius(dp(14));
                aiKeyCard.setBackground(keyBg);
                android.graphics.drawable.GradientDrawable
                        sysRing = new android.graphics.drawable
                                .GradientDrawable();
                sysRing.setShape(android.graphics.drawable
                        .GradientDrawable.OVAL);
                sysRing.setColor(Color.TRANSPARENT);
                sysRing.setStroke(dp(2), aicy ? PILL_TEAL
                        : Color.rgb(148, 163, 184));
                aiSysDotRing.setBackground(sysRing);
                android.graphics.drawable.GradientDrawable
                        keyRing = new android.graphics.drawable
                                .GradientDrawable();
                keyRing.setShape(android.graphics.drawable
                        .GradientDrawable.OVAL);
                keyRing.setColor(Color.TRANSPARENT);
                keyRing.setStroke(dp(2), aicy
                        ? Color.rgb(148, 163, 184) : PILL_TEAL);
                aiKeyDotRing.setBackground(keyRing);
                aiSysDotInner.setVisibility(aicy
                        ? View.VISIBLE : View.INVISIBLE);
                aiKeyDotInner.setVisibility(aicy
                        ? View.INVISIBLE : View.VISIBLE);
                aiSysBody.setVisibility(aicy ? View.VISIBLE
                        : View.GONE);
                aiKeyBody.setVisibility(aicy ? View.GONE
                        : View.VISIBLE);
                if (aiHeadChannel != null) {
                    aiHeadChannel.setText(aicy
                            ? "系统 AI · 免费" : "自带 Key");
                }
                if (aiChannelSummary != null) {
                    aiChannelSummary.setText(aicy
                            ? "系统 AI · 免费" : "自带 Key");
                }
            }
        };
        View.OnClickListener aiCardPick =
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        boolean toAicy = v == aiSysHead;
                        aiPrefs.edit().putString("aiChannel",
                                toAicy ? "aicy" : "byok")
                                .apply();
                        refreshAiChannel.run();
                        // v912: 切通道后顺手重测（走节流，
                        // 刚测过的通道不重复发探测）。
                        maybeAutoProbeAi(false);
                        if (toAicy) {
                            pingAiAicyStatus(aiAicyStatus);
                        }
                    }
                };
        aiSysHead.setOnClickListener(aiCardPick);
        aiKeyHead.setOnClickListener(aiCardPick);
        refreshAiChannel.run();
        if ("aicy".equals(aiPrefs.getString(
                "aiChannel", "aicy"))) {
            pingAiAicyStatus(aiAicyStatus);
        }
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
                "摘要、心语和识别时标明用的是免费还是付费通道",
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
        LinearLayout agentSwapModeBoxV =
                new LinearLayout(this);
        agentSwapModeBoxV.setOrientation(
                LinearLayout.VERTICAL);
        agentSwapModeBoxV.setPadding(dp(2), dp(6), dp(2),
                dp(2));
        TextView agentSwapModeLabel = new TextView(this);
        agentSwapModeLabel.setText("供血模式");
        agentSwapModeLabel.setTextSize(13);
        agentSwapModeLabel.setTextColor(L_SUB);
        agentSwapModeBoxV.addView(agentSwapModeLabel);
        TextView agentSwapModeSub = new TextView(this);
        agentSwapModeSub.setText(
                "免费：走 Aicy 自家免费通道。自带 Key：用上方"
                        + "「自带 Key」卡的接口、Key 与摘要模型。");
        agentSwapModeSub.setTextSize(11);
        agentSwapModeSub.setTextColor(L_SUB);
        agentSwapModeSub.setPadding(0, dp(2), 0, dp(6));
        agentSwapModeBoxV.addView(agentSwapModeSub);
        LinearLayout agentSwapModeRow =
                new LinearLayout(this);
        agentSwapModeRow.setOrientation(
                LinearLayout.HORIZONTAL);
        agentSwapModeChips.clear();
        agentSwapModeRow.addView(buildAgentSwapModeChip(
                "free", "免费"));
        agentSwapModeRow.addView(buildAgentSwapModeChip(
                "key", "自带 Key"));
        agentSwapModeBoxV.addView(agentSwapModeRow);
        agentSwapModeBox = agentSwapModeBoxV;
        lightAiSubViews.put("agentSwapModeBox",
                agentSwapModeBoxV);
        aiSuperFoldBlock.addView(agentSwapModeBoxV);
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
        // v956: 换供血模式 chips（版式与供血模式
        // chips 同款：标签 + 说明 + 一行两钮）。
        LinearLayout robotBrainModeBoxV =
                new LinearLayout(this);
        robotBrainModeBoxV.setOrientation(
                LinearLayout.VERTICAL);
        robotBrainModeBoxV.setPadding(dp(2), dp(6), dp(2),
                dp(2));
        TextView robotBrainModeLabel = new TextView(this);
        robotBrainModeLabel.setText("供血模式");
        robotBrainModeLabel.setTextColor(
                Color.rgb(51, 65, 85));
        robotBrainModeLabel.setTextSize(13);
        robotBrainModeLabel.getPaint().setFakeBoldText(true);
        robotBrainModeBoxV.addView(robotBrainModeLabel);
        TextView robotBrainModeSub = new TextView(this);
        robotBrainModeSub.setText("免费：借 Aicy 的识图"
                + "通道决策。自带 Key：用自带 Key 的视觉"
                + "模型决策（模型同手动识别），失败自动"
                + "回退免费借道。");
        robotBrainModeSub.setTextColor(Color.rgb(100, 116, 139));
        robotBrainModeSub.setTextSize(11.5f);
        robotBrainModeSub.setPadding(0, dp(2), 0, dp(6));
        robotBrainModeBoxV.addView(robotBrainModeSub);
        LinearLayout robotBrainModeRow =
                new LinearLayout(this);
        robotBrainModeRow.setOrientation(
                LinearLayout.HORIZONTAL);
        robotBrainModeChips.clear();
        robotBrainModeRow.addView(
                buildRobotBrainModeChip("free", "免费"));
        robotBrainModeRow.addView(
                buildRobotBrainModeChip("paid", "自带 Key"));
        robotBrainModeBoxV.addView(robotBrainModeRow);
        robotBrainModeBox = robotBrainModeBoxV;
        lightAiSubViews.put("robotBrainModeBox",
                robotBrainModeBoxV);
        aiSuperFoldBlock.addView(robotBrainModeBoxV);
        refreshRobotBrainLinkage();
        refreshRobotBrainModeChips();
        refreshAgentSwapChips();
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
                "开着关掉思考过程，文字识别出得更快",
                "", Color.rgb(37, 99, 235), "速", true,
                null));
        aiManualFoldBlock.addView(manualTextFastRow);
        aiManualFoldBlock.addView(hairline());
        manualImageRow = buildSubSwitch(new Feature(
                "manualRecognizeImage", "图片识别",
                "识屏圈选图片后，点菜单里的识图键认图中的票和码",
                "", Color.rgb(37, 99, 235), "图", true,
                null));
        lightAiSubViews.put("manualRecognizeImage",
                manualImageRow);
        aiManualFoldBlock.addView(manualImageRow);
        aiManualFoldBlock.addView(hairline());
        manualImageFastRow = buildSubSwitch(new Feature(
                "manualImageFast", "图片识别快速思考",
                "开着关掉思考过程，图片识别出得更快",
                "", Color.rgb(37, 99, 235), "速", true,
                null));
        aiManualFoldBlock.addView(manualImageFastRow);
        refreshManualLinkage();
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
        aiSumFoldBlock.addView(personaLabel);
        // v873: 摘要形象整段（节题/头像名行/三个按
        // 钮/说明）此前没登记 AI 总开关联动——总开
        // 关关时照样能改形象。整段登记一并置灰。
        lightAiSubViews.put("personaLabel", personaLabel);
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
        aiSumFoldBlock.addView(personaRow);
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
        aiSumFoldBlock.addView(personaBtns);
        lightAiSubViews.put("personaBtns", personaBtns);
        TextView personaNote = new TextView(this);
        personaNote.setText("默认不设置就是现在这样：摘要卡和摘要药丸不带任何形象。设置后，新摘要会带上这个头像和名字出面。");
        personaNote.setTextSize(11.5f);
        personaNote.setTextColor(L_SUB);
        personaNote.setPadding(0, dp(4), 0, dp(2));
        aiSumFoldBlock.addView(personaNote);
        lightAiSubViews.put("personaNote", personaNote);
        refreshPersonaPreview();
        refreshAiLinkage();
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
        TextView pillShowSub = new TextView(this);
        pillShowSub.setText("新通知的药丸在边缘怎么闪");
        pillShowSub.setTextSize(12);
        pillShowSub.setTextColor(L_SUB);
        LinearLayout.LayoutParams psSubLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        psSubLp.topMargin = dp(2);
        pillShowSub.setLayoutParams(psSubLp);
        pillShowBox.addView(pillShowSub);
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
                "小签边缘的径向光晕，关了只剩签本体",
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
        TextView badgeStyleSub = new TextView(this);
        badgeStyleSub.setText("呼吸灯上未读角标的样子");
        badgeStyleSub.setTextSize(12);
        badgeStyleSub.setTextColor(L_SUB);
        LinearLayout.LayoutParams bsSubLp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        bsSubLp.topMargin = dp(2);
        badgeStyleSub.setLayoutParams(bsSubLp);
        badgeStyleBox.addView(badgeStyleSub);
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
        panelFoldBlock.addView(themeLabel);
        final SegControl themeSeg = new SegControl(
                new String[]{"黑色模式", "白色模式"},
                prefs.getBoolean("lightPanelWhite", false)
                        ? 1 : 0, PILL_TEAL);
        themeSeg.listener = new SegListener() {
            @Override
            public void onSelect(int idx) {
                // v1073 退出法（wei 定）：皮肤在场时手
                // 动切一次黑/白 = 撤下当前这节皮肤（本
                // 窗口不再自动盖回）——先落撤下标记，
                // 再照常翻深浅模式。
                dismissFestSkinIfActive();
                setFeatureFlag("lightPanelWhite", idx == 1);
            }
        };
        panelFoldBlock.addView(themeSeg.box);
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
        infoAlphaRow = buildLightStyleSliderRow(
                "信息卡透明度", 5, 0, 70, "%", true);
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
        LinearLayout head = flatCardHead("面板卡片",
                "信息卡片、信息卡、音乐卡片都在这一张卡里",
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
                "认出发车 / 起飞时间后，提前发一条提醒通知",
                "", Color.rgb(22, 163, 74), "醒", true,
                null));
        lightInfoSubViews.put("infoRemind", infoRemindRow);
        infoFoldBlock.addView(infoRemindRow);
        // v980: 实时天气背景（wei 预览定版）——信息
        // 卡整个框铺按天气 + 昼夜自动切的动态背景，
        // 默认开；渲染在 SystemUI 侧（FeatureFlags.
        // infoWxBg，镜像 + FEATURE_TOGGLE 通道）。
        infoFoldBlock.addView(hairline());
        infoWxBgRow = buildSubSwitch(new Feature(
                "infoWxBg", "实时天气背景",
                "信息卡整个框铺实时天气背景，晴雨雪与昼夜自动变，带轻动画",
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
                "开了就在收纳面板里显示，没开不显示",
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
        musicSubOpen[0] = open;
        if (musicSubBlock != null) {
            musicSubBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(musicSubChev, open);
    }

    /** v896: 「卡片透明度调整」折叠区展开/收起——主
     * 行点按与搜索跳转（expandCard "cardalpha"）共
     * 用，同音乐折叠区口径；默认收起。 */
    private void setCardAlphaExpanded(boolean open) {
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
        dotFoldOpen[0] = open;
        if (dotFoldBlock != null) {
            dotFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(dotFoldChev, open);
    }

    /** v907: 「气泡」折叠组展开/收起——组头点按与搜
     * 索跳转（expandCard "pillfold"）共用；默认收起。 */
    private void setPillFoldExpanded(boolean open) {
        pillFoldOpen[0] = open;
        if (pillFoldBlock != null) {
            pillFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(pillFoldChev, open);
    }

    /** v907: 「面板」折叠组展开/收起——组头点按与搜
     * 索跳转（expandCard "panelfold"）共用；默认收起。
     * 卡片透明度调整子组在组内、展开键 "cardalpha"
     * 连带展开本组。 */
    private void setPanelFoldExpanded(boolean open) {
        panelFoldOpen[0] = open;
        if (panelFoldBlock != null) {
            panelFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(panelFoldChev, open);
    }

    /** v907: 面板卡片卡「信息卡」折叠组展开/收起——
     * 组头点按与搜索跳转（expandCard "infofold"）共
     * 用；默认收起。 */
    private void setInfoFoldExpanded(boolean open) {
        infoFoldOpen[0] = open;
        if (infoFoldBlock != null) {
            infoFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(infoFoldChev, open);
    }

    /** v907: 面板卡片卡「通知卡」折叠组展开/收起——
     * 组头点按与搜索跳转（expandCard "notiffold"）
     * 共用；默认收起。 */
    private void setNotifFoldExpanded(boolean open) {
        notifFoldOpen[0] = open;
        if (notifFoldBlock != null) {
            notifFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(notifFoldChev, open);
    }

    /** v907: 面板卡片卡「其他」折叠组展开/收起——组
     * 头点按与搜索跳转（expandCard "otherfold"）共
     * 用；默认收起。 */
    private void setOtherFoldExpanded(boolean open) {
        otherFoldOpen[0] = open;
        if (otherFoldBlock != null) {
            otherFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(otherFoldChev, open);
    }

    /** v1012: 「早报与消息提醒」卡内「语音播报」折
     * 叠组展开/收起——组头点按与搜索跳转
     * （expandCard "voicefold"）共用；默认收起。 */
    private void setVoiceFoldExpanded(boolean open) {
        voiceFoldOpen[0] = open;
        if (voiceFoldBlock != null) {
            voiceFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(voiceFoldChev, open);
    }

    /** v1031: 打标自学词表计数刷新（已转正条数；
     * 词表文件由 LearnedTags 按改时间缓存，读一
     * 次很便宜）。 */
    private void refreshLearnedTagsCount() {
        if (learnedTagsCount != null) {
            learnedTagsCount.setText("已学 "
                    + LearnedTags.activeCount() + " 条");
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

    /** v908: Ai 卡「AI 管家」折叠组展开/收起——组头
     * 点按与搜索跳转（expandCard "aibutlerfold"）共
     * 用；默认收起。 */
    private void setAiButlerFoldExpanded(boolean open) {
        aiButlerFoldOpen[0] = open;
        if (aiButlerFoldBlock != null) {
            aiButlerFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(aiButlerFoldChev, open);
    }

    /** v908: Ai 卡「记忆与提示词」折叠组展开/收起——
     * 组头点按与搜索跳转（expandCard "aimemfold"）共
     * 用；默认收起。 */
    private void setAiMemFoldExpanded(boolean open) {
        aiMemFoldOpen[0] = open;
        if (aiMemFoldBlock != null) {
            aiMemFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(aiMemFoldChev, open);
    }

    /** v908: Ai 卡「手动识别」折叠组展开/收起——组
     * 头点按与搜索跳转（expandCard "aimanualfold"）
     * 共用；默认收起。 */
    private void setAiManualFoldExpanded(boolean open) {
        aiManualFoldOpen[0] = open;
        if (aiManualFoldBlock != null) {
            aiManualFoldBlock.setVisibility(open
                    ? View.VISIBLE : View.GONE);
        }
        setChevronExpanded(aiManualFoldChev, open);
    }

    /** v908: Ai 卡「AI 通道」折叠组展开/收起——组头
     * 点按与搜索跳转（expandCard "aichannelfold"）共
     * 用；默认收起。 */
    private void setAiChannelFoldExpanded(boolean open) {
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
    }

    /** v974: 「超级Aicy」大类头展开/收起——点头与搜
     * 索跳转（expandCard "aisuperfold"）共用；默认
     * 收起。展开顺手按现有见证刷一遍供血灯（同
     * v960「展开触发检测编排」口径：被动见证、不
     * 烧额度；供血小节自本版起套在本大类内，展开
     * 落点随之移到这里）。 */
    private void setAiSuperFoldExpanded(boolean open) {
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
     * 常显示、只禁交互，同 v578 口径）。
     * v873: wei 补定「ai开关不开其他全部灰色」——置
     * 灰口径改与其它卡一致（音乐卡 v578：alpha 0.45
     * + 整棵禁交互），v600 的不压透明度作废；且登
     * 记面扩到整卡（见 buildAiCard 的 v873 登记：
     * 通道段/BYOK 输入与按钮/记忆本入口/手动识别
     * 节题/形象段都进 lightAiSubViews）。 */
    private void refreshAiLinkage() {
        boolean master = isOn("aiEnabled");
        for (View w : lightAiSubViews.values()) {
            if (w == null) {
                continue;
            }
            w.setAlpha(master ? 1f : 0.45f);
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
            // v873: 置灰带透明度（与 refreshAiLinkage
            // 的整卡灰口径一致），不再恒 1f。
            manualTextFastRow.setAlpha(
                    on ? 1f : 0.45f);
            setViewTreeEnabled(manualTextFastRow, on);
        }
        if (manualImageFastRow != null) {
            boolean on = aiMaster
                    && isOn("manualRecognizeImage");
            manualImageFastRow.setAlpha(
                    on ? 1f : 0.45f);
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
    private TextView buildTagPosChip(final String id,
            String label) {
        TextView chip = buildRecallTtlChip(label);
        tagPosChips.put(id, chip);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setTagPos(id);
            }
        });
        return chip;
    }

    /** v1035: aiTagPos 类型安全读 + 存量毒值自愈
     * （同 badgeStylePref 口径）——异类值 remove 清
     * 掉按默认 body（正文前）走，绝不让 getString
     * 直抛。 */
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
        return "body";
    }

    private void refreshTagPosChips() {
        String cur = FeatureFlags.parseAiTagPos(
                tagPosPref());
        for (java.util.Map.Entry<String, TextView> e
                : tagPosChips.entrySet()) {
            paintAiShowChip(e.getValue(),
                    e.getKey().equals(cur));
        }
    }

    /** v1035: 标签位置落盘——与 setBadgeStyle 同路
     * （prefs + 备份 + FEATURE_TOGGLE 的 show
     * extra），键 aiTagPos，默认 body（正文前）。 */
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
        refreshTagPosChips();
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
            setViewTreeEnabled(agentSwapModeBox, on);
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
            setViewTreeEnabled(aicyRobotToolRow, on);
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
            setViewTreeEnabled(robotBrainSwapRow, on);
        }
        if (robotBrainModeBox != null) {
            robotBrainModeBox.setAlpha(on ? 1f : 0.45f);
            setViewTreeEnabled(robotBrainModeBox, on);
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
        final SeekBar seek = new SeekBar(this);
        seek.setMax((max - min) / step);
        seek.setProgress((cur - min) / step);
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
                        val.setText(String.format(
                                java.util.Locale.US,
                                "%.1f 秒",
                                (min + progress * step)
                                        / 1000f));
                    }

                    @Override
                    public void onStartTrackingTouch(
                            SeekBar sb) {
                    }

                    @Override
                    public void onStopTrackingTouch(
                            SeekBar sb) {
                        setLightBreathPeriodMs(min
                                + sb.getProgress() * step);
                    }
                });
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
                            applyLightPillYFrac(frac,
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
                        applyLightPillYFrac(frac, true);
                    }
                });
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

        final SeekBar seek = new SeekBar(this);
        seek.setMax(max - min);
        seek.setProgress(disp0 - min);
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
                        // v902: 翻转行——滑杆值是透明度，
                        // 写回内部不透明值 = 100 − 显示值。
                        int disp = progress + min;
                        lightStyleVals[idx] = flipAlpha
                                ? 100 - disp : disp;
                        val.setText(disp + unit);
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
            // v908: 「摘要与打标」组各项在 Ai 卡内本组
            // 里——先展开父卡、再展开本组，落点才定位
            // 得到（其余四组同理）。
            expandCard("ai");
            setAiSumFoldExpanded(true);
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

    /** v1027: 子页面型搜索条目（SearchEntry 的 activity
     *  构造器此前无调用方）——跳转 startActivity 并带
     *  highlight 锚点参数，子页面自理定位。 */
    private void addSearch(String title, String path, String keywords,
            Class<?> activity, String highlight) {
        searchIndex.add(new SearchEntry(title, path, keywords,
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
            addSearch("AI 总开关", "Ai",
                    "ai 助手 总开关 智能 摘要 打标 deepseek key",
                    aiCardView, "ai");
            addSearch("AI 摘要", "Ai › 摘要与打标 › AI 摘要",
                    "ai 摘要 收纳摘要 总结 一句话 概括",
                    lightAiSubViews.get("aiSummary"),
                    "aisumfold");
            addSearch("语义打标", "Ai › 摘要与打标 › 语义打标",
                    "ai 打标 标签 诈骗 促销 重要",
                    lightAiSubViews.get("aiTags"),
                    "aisumfold");
            // v1034: 标签类型开关入口行（词表行下方，
            // 点开整页逐类拨开关）。
            addSearch("标签类型开关",
                    "Ai › 摘要与打标 › 标签类型开关",
                    "标签 类型 开关 打标 关闭 停用 分类 普通",
                    tagSwitchRow, "aisumfold");
            // v1035: 标签位置分段（标签类型开关行
            // 下方，C 案正文前与原尾栈右端可换）。
            addSearch("标签位置",
                    "Ai › 摘要与打标 › 标签位置",
                    "标签 位置 布局 正文前 右端 尾栈 chip 摆放",
                    tagPosBox, "aisumfold");
            // v1039: 标签样式分段（标签位置行下方，
            // 浅底/饱和/描边三档可换，默认饱和）。
            addSearch("标签样式",
                    "Ai › 摘要与打标 › 标签样式",
                    "标签 样式 饱和 描边 浅底 chip 颜色 饱和色",
                    tagStyleBox, "aisumfold");
            // v839: 今日心语 / 跟随场景模式迁回本卡。
            // v908: 随改版入「摘要与打标」组，路径/展开
            // 键改记本组。
            addSearch("今日心语", "Ai › 摘要与打标 › 今日心语",
                    "心语 今日一句 叮咛 新鲜事 边缘闪",
                    lightAiSubViews.get("aiTodayLine"),
                    "aisumfold");
            addSearch("跟随场景模式",
                    "Ai › 摘要与打标 › 跟随场景模式",
                    "跟随 场景 场景模式 摘要 心语 不闪",
                    lightAiSubViews.get("aiFlashSceneFollow"),
                    "aisumfold");
            // v1010: 锁屏摘要随组登记搜索。
            addSearch("锁屏摘要",
                    "Ai › 摘要与打标 › 锁屏摘要",
                    "锁屏 摘要 息屏 生成 面板",
                    lightAiSubViews.get("lockSummary"),
                    "aisumfold");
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
                    "Ai › AI 通道 › 来源标签",
                    "来源 标签 免费 付费 通道 摘要 心语 识别 标明",
                    aiSrcTagRow, "aichannelfold");
            // v1023: 借道体检（AI 通道组内详情块）。
            addSearch("借道体检",
                    "Ai › AI 通道 › 借道体检",
                    "体检 借道 状态 证 余量 唤醒 通道状态 连接 绿灯 健康 biztoken",
                    healthBlockView, "aichannelfold");
            addSearch("通道状态",
                    "Ai › AI 通道 › 借道体检",
                    "通道 状态 体检 借道 连接 证 供血 key",
                    healthBlockView, "aichannelfold");
            // v928: Agent 供血（AI 通道组内小节）。
            addSearch("超级Aicy供血",
                    "Ai › AI 通道 › 超级Aicy供血",
                    "agent 供血 aicy 换供血 超级Aicy换供血 免费 自带key 对话 agentSwap",
                    agentSwapRow, "aisuperfold");
            addSearch("供血模式",
                    "Ai › AI 通道 › 超级Aicy供血 › 供血模式",
                    "供血 模式 免费 自带key 通道 agentSwapMode",
                    agentSwapModeBox, "aisuperfold");
            // v955: Aicy 任务机器人（AI 通道组内，
            // Agent 供血小节）。
            addSearch("Aicy 任务机器人",
                    "Ai › AI 通道 › 超级Aicy供血 › Aicy 任务机器人",
                    "任务机器人 机器人 派活 aicy dispatch aicyRobotTool",
                    aicyRobotToolRow, "aisuperfold");
            // v956: 任务机器人换供血（AI 通道组内，
            // Agent 供血小节）。
            addSearch("任务机器人换供血",
                    "Ai › AI 通道 › 超级Aicy供血 › 任务机器人换供血",
                    "任务机器人 换供血 换脑 大脑 决策 predict robotBrainSwap",
                    robotBrainSwapRow, "aisuperfold");
            addSearch("供血模式",
                    "Ai › AI 通道 › 超级Aicy供血 › 供血模式",
                    "换供血 模式 免费 自带 Key 视觉 决策 robotBrainMode",
                    robotBrainModeBox, "aisuperfold");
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
                "信息卡 透明度 不透明 今日卡 头卡 行程 早报 透明",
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
        addSearch("每日早报", "早报与消息提醒 › 每日早报",
                "早报 天气 每日 晨报 到点 置顶",
                "remindMorning", "remind");
        addSearch("早报时间与城市",
                "早报与消息提醒 › 早报时间与城市",
                "早报 时间 城市 天气 地点 几点",
                "remindMorningNav", "remind");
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
        addSearch("只在戴耳机时播报",
                "早报与消息提醒 › 语音播报 › 只在戴耳机时播报",
                "耳机 戴耳机 播报 只在耳机 蓝牙耳机 出声",
                "remindVoiceHeadphone", "voicefold");
        addSearch("指定耳机",
                "早报与消息提醒 › 语音播报 › 指定耳机",
                "耳机 指定耳机 蓝牙 配对 选耳机",
                "remindVoiceHeadphoneDevice", "voicefold");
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
        addSearch("场景模式", "静默规则 › 场景模式",
                "游戏 视频 全屏 场景 模式 排队 总开关 突破 横屏 场景例外 例外",
                QuietRulesActivity.class, "scene");
        // v555: 安静规则两件套（应用名单下方的突破区）。
        addSearch("连发突破", "静默规则 › 连发突破",
                "连发 突破 急事 连发三条 刷屏 排队",
                QuietRulesActivity.class, "burst");
        addSearch("@我突破", "静默规则 › @我突破",
                "@ 艾特 被@ 群聊 突破 提醒 排队",
                QuietRulesActivity.class, "mention");
        // 页脚 / 标题行
        // v916: 重启丸已随顶部状态行删除搬进标题行。
        addSearch("重启系统界面", "标题行",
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
        // v908: 页脚「功能引导」链接已删（wei 定），其搜
        // 索条目随之摘除。v924: showGuide 本体与首启自动
        // 引导整套摘除。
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
                "没有待处理通知时，细边也一直显示",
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
                "锁屏时到达的通知，原通知留在锁屏上显示（照样收进面板）",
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
                "同一应用的通知在面板里折成一簇，点开看全部",
                "", Color.rgb(59, 130, 246), "合", true,
                null));
        card.addView(burstMergeRow);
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

    /** 「提醒」板块——每日早报（开关/时间/城市）/ 昨
     * 日回顾 / 消息提醒（+带内容）。前四块原在呼吸灯
     * 与面板卡，整段搬过来：控件、落盘
     * （flymebobo_morning / flymebobo_features）不变。
     * v833: 按预览定稿——一张平白卡发丝线分隔：早报
     * 开关行、「早报时间与城市」导航行（点开在卡内展
     * 开时间/城市编辑，不再常驻占位）、昨日回顾、消息
     * 提醒、提醒带上内容。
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
        LinearLayout head = flatCardHead("早报与消息提醒",
                "早报、昨日回顾、消息提醒都在这一张卡里",
                null, remindChevOut);
        card.addView(head);
        final TextView chev = remindChevOut[0];
        final LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(2), dp(16), dp(12));
        body.setVisibility(View.GONE);
        card.addView(body);
        remindBody = body;
        remindChev = chev;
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
                        // v935: 开早报且天气位置是自动定位
                        // 时，缺定位权限借 v916 通道申请一
                        // 次（拒了不扰、走城市兜底）。
                        if (!on && !"city".equals(
                                morningPrefs.getString(
                                        "locMode", "auto"))) {
                            maybeRequestLocationPermission();
                        }
                    }
                });
        body.addView(morningRow);
        // v907: 搜索落点登记（提醒卡改折叠卡后补索引）。
        searchTargets.put("remindMorning", morningRow);
        body.addView(hairline());
        // ---- 「早报时间与城市」导航行 + 卡内展开编辑区 ----
        final Runnable paintMorningNav = new Runnable() {
            @Override
            public void run() {
                if (morningNavValue != null) {
                    // v935: 自动定位时右侧值显示「自动
                    // 定位」，手动模式仍显示设置城市。
                    boolean auto = !"city".equals(
                            morningPrefs.getString(
                                    "locMode", "auto"));
                    morningNavValue.setText(morningPrefs
                            .getString("time", "07:30")
                            + " · " + (auto ? "自动定位"
                                    : morningPrefs.getString(
                                            "city", "重庆")));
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
        body.addView(morningNav);
        searchTargets.put("remindMorningNav", morningNav);
        morningEditor = new LinearLayout(this);
        morningEditor.setOrientation(LinearLayout.VERTICAL);
        morningEditor.setVisibility(View.GONE);
        body.addView(morningEditor);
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
        // v935: 天气位置二选一（wei 定：默认自动定位
        // ——按城市太大；手动城市保留，自动模式下城市
        // 仍作兜底）。存 flymebobo_morning 的 locMode；
        // 切到自动且缺权限时借 v916 通道申请一次。
        android.widget.LinearLayout morningLocRow =
                new android.widget.LinearLayout(this);
        morningLocRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        morningLocRow.setGravity(
                android.view.Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams mlRowLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        mlRowLp.topMargin = dp(8);
        morningLocRow.setLayoutParams(mlRowLp);
        TextView morningLocLabel = new TextView(this);
        morningLocLabel.setText("天气位置");
        morningLocLabel.setTextSize(14);
        morningLocLabel.setTextColor(L_INK);
        morningLocRow.addView(morningLocLabel);
        SegControl morningLocSeg = new SegControl(
                new String[]{"自动定位", "手动城市"},
                "city".equals(morningPrefs.getString(
                        "locMode", "auto")) ? 1 : 0,
                PILL_TEAL);
        android.widget.LinearLayout.LayoutParams mlSegLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        mlSegLp.leftMargin = dp(10);
        morningLocSeg.box.setLayoutParams(mlSegLp);
        morningLocSeg.listener = new SegListener() {
            @Override
            public void onSelect(int idx) {
                morningPrefs.edit()
                        .putString("locMode",
                                idx == 0 ? "auto" : "city")
                        .apply();
                paintMorningNav.run();
                if (idx == 0) {
                    maybeRequestLocationPermission();
                }
            }
        };
        morningLocRow.addView(morningLocSeg.box);
        morningEditor.addView(morningLocRow);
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
        // v977: 天气接口二选一（wei 定：正式包默认
        // Open-Meteo 免费无 Key；「自定义」是用户自
        // 己选了才生效——粘贴完整接口地址，里面可带
        // 他自己的 Token、可用 {lat}/{lon} 占位符、
        // 顺序自己在地址里排，彩云就是经度在前）。
        // 选择存 flymebobo_morning 的 wxSrc 并外科同
        // 步镜像 f.wxSrc；地址整串走 AiKey 加密存
        // wxApiUrl（不进日志、不进备份导出）。
        android.widget.LinearLayout morningWxRow =
                new android.widget.LinearLayout(this);
        morningWxRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        morningWxRow.setGravity(
                android.view.Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams mwRowLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        mwRowLp.topMargin = dp(8);
        morningWxRow.setLayoutParams(mwRowLp);
        TextView morningWxLabel = new TextView(this);
        morningWxLabel.setText("天气接口");
        morningWxLabel.setTextSize(14);
        morningWxLabel.setTextColor(L_INK);
        morningWxRow.addView(morningWxLabel);
        final android.widget.LinearLayout morningWxUrlBox =
                new android.widget.LinearLayout(this);
        SegControl morningWxSeg = new SegControl(
                new String[]{"Open-Meteo（默认）", "自定义"},
                MorningReceiver.WX_SRC_CUSTOM.equals(
                        MorningReceiver.wxSource(this))
                        ? 1 : 0,
                PILL_TEAL);
        android.widget.LinearLayout.LayoutParams mwSegLp =
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f);
        mwSegLp.leftMargin = dp(10);
        morningWxSeg.box.setLayoutParams(mwSegLp);
        morningWxSeg.listener = new SegListener() {
            @Override
            public void onSelect(int idx) {
                String src = idx == 1
                        ? MorningReceiver.WX_SRC_CUSTOM
                        : MorningReceiver.WX_SRC_OPENMETEO;
                morningPrefs.edit()
                        .putString(
                                MorningReceiver.PREF_WX_SRC,
                                src)
                        .apply();
                SettingsStore.syncWxSrcMirror(
                        MainActivity.this, src, "app");
                morningWxUrlBox.setVisibility(idx == 1
                        ? View.VISIBLE : View.GONE);
                // 切源后旧源的天气缓存作废，别让今日
                // 卡吃上一源的数据（缓存源标记是第二
                // 道防线）。
                try {
                    new java.io.File(
                            SettingsStore.DIR_PUBLIC
                                    + "/weather_live.txt")
                            .delete();
                } catch (Throwable ignored) {
                }
            }
        };
        morningWxRow.addView(morningWxSeg.box);
        morningEditor.addView(morningWxRow);
        // 自定义地址展开区：输入框 + 示例说明 + 保存
        // （只在选了「自定义」时展开）。
        morningWxUrlBox.setOrientation(
                LinearLayout.VERTICAL);
        android.widget.LinearLayout.LayoutParams mwBoxLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        mwBoxLp.topMargin = dp(8);
        morningWxUrlBox.setLayoutParams(mwBoxLp);
        android.widget.LinearLayout morningWxUrlRow =
                new android.widget.LinearLayout(this);
        morningWxUrlRow.setOrientation(
                android.widget.LinearLayout.HORIZONTAL);
        morningWxUrlRow.setGravity(
                android.view.Gravity.CENTER_VERTICAL);
        final EditText morningWxUrlIn = new EditText(this);
        morningWxUrlIn.setHint("粘贴完整的接口地址，"
                + "可用 {lat}、{lon} 占位符");
        morningWxUrlIn.setSingleLine(true);
        morningWxUrlIn.setTextSize(14);
        morningWxUrlIn.setText(
                MorningReceiver.wxApiUrl(this));
        morningWxUrlIn.setBackground(rounded(
                Color.rgb(243, 244, 246), dp(10)));
        morningWxUrlIn.setPadding(dp(10), dp(7), dp(10),
                dp(7));
        morningWxUrlRow.addView(morningWxUrlIn,
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f));
        TextView morningWxUrlSave = buildWhitePillButton(
                "保存", PILL_TEAL);
        android.widget.LinearLayout.LayoutParams mwSaveLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        mwSaveLp.leftMargin = dp(8);
        morningWxUrlSave.setLayoutParams(mwSaveLp);
        morningWxUrlSave.setOnClickListener(
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String u = morningWxUrlIn.getText()
                                .toString().trim();
                        morningPrefs.edit()
                                .putString(
                                        MorningReceiver
                                                .PREF_WX_URL,
                                        AiKey.encrypt(u))
                                .apply();
                        // 日志只打长度，地址本串绝不落。
                        FileLog.i("Weather custom url "
                                + "saved len=" + u.length());
                        try {
                            new java.io.File(
                                    SettingsStore.DIR_PUBLIC
                                            + "/weather_live.txt")
                                    .delete();
                        } catch (Throwable ignored) {
                        }
                        Toast.makeText(MainActivity.this,
                                u.isEmpty()
                                        ? "接口地址已清空"
                                        : "接口地址已保存",
                                Toast.LENGTH_SHORT).show();
                    }
                });
        morningWxUrlRow.addView(morningWxUrlSave);
        morningWxUrlBox.addView(morningWxUrlRow);
        TextView morningWxUrlHint = new TextView(this);
        morningWxUrlHint.setText("例：https://api.caiyunapp.com/v2.6/你的Token/{lon},{lat}/weather"
                + "（彩云经度在前，占位符顺序按接口要求"
                + "自己排；地址含你的 Token，加密保存在"
                + "本机）");
        morningWxUrlHint.setTextSize(12);
        morningWxUrlHint.setTextColor(L_SUB);
        android.widget.LinearLayout.LayoutParams mwHintLp =
                new android.widget.LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        mwHintLp.topMargin = dp(6);
        morningWxUrlHint.setLayoutParams(mwHintLp);
        morningWxUrlBox.addView(morningWxUrlHint);
        morningWxUrlBox.setVisibility(
                MorningReceiver.WX_SRC_CUSTOM.equals(
                        MorningReceiver.wxSource(this))
                        ? View.VISIBLE : View.GONE);
        morningEditor.addView(morningWxUrlBox);
        paintMorningNav.run();
        body.addView(hairline());
        // v639: 昨日回顾——跟早报并列（原在呼吸灯与
        // 面板卡里、紧跟早报块），随早报一起搬来。
        View digestRow = buildSubSwitch(new Feature(
                "digestOn", "昨日回顾",
                "早报里附一段昨天的通知回顾（本地统计，不用 AI 也能出）",
                "", Color.rgb(37, 99, 235), "顾", true,
                null));
        body.addView(digestRow);
        searchTargets.put("remindDigest", digestRow);
        body.addView(hairline());
        // v631: 消息提醒两行（原在呼吸灯与面板卡里）。
        // v833: 第二行标题/副文案按预览定稿（键不变）。
        View msgRemindRow = buildSubSwitch(new Feature(
                "msgRemind", "消息提醒",
                "消息类应用到达时，药丸报一句「谁给你发消息了」",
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
        // 达/消息提醒/摘要/心语/主动提醒/早报/下载
        // 完成）；验证码永不播报是红线、不设开关。
        Feature voiceFeature = new Feature(
                "voiceAnnounce", "语音播报",
                "把通知和提醒用声音念出来",
                "开着：下面勾选的节点会出声播报。借道优先开着时先借 Aicy 的云端音色，失败自动回退手机自带的系统语音。\\n验证码永远不播；打码状态下的通知不念正文。",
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
        View voiceMasterSw = buildSwitch(voiceFeature,
                voiceFoldHead);
        voiceMasterSw.setLayoutParams(
                new LinearLayout.LayoutParams(dp(48), dp(28)));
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
        voiceFoldBlock.addView(hairline());
        View voiceBorrowRow = buildSubSwitch(new Feature(
                "voiceBorrow", "借道优先",
                "先借 Aicy 的声音念，借不到自动回退系统语音",
                "", Color.rgb(59, 130, 246), "借", true,
                "voiceAnnounce"));
        voiceFoldBlock.addView(voiceBorrowRow);
        searchTargets.put("remindVoiceBorrow",
                voiceBorrowRow);
        voiceFoldBlock.addView(hairline());
        View voiceLockRow = buildSubSwitch(new Feature(
                "voiceLockScreen", "锁屏播报",
                "锁屏、息屏时照常念；关掉后锁屏时不念",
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
                "voiceHeadphoneOnly", "只在戴耳机时播报",
                "开着时没戴耳机就不出声；试听照常出声",
                "", Color.rgb(59, 130, 246), "耳", false,
                "voiceAnnounce"));
        voiceFoldBlock.addView(voiceHpOnlyRow);
        searchTargets.put("remindVoiceHeadphone",
                voiceHpOnlyRow);
        View voiceHpDeviceRowV =
                buildVoiceHeadphoneDeviceRow();
        voiceFoldBlock.addView(voiceHpDeviceRowV);
        searchTargets.put("remindVoiceHeadphoneDevice",
                voiceHpDeviceRowV);
        voiceFoldBlock.addView(hairline());
        View voiceArrivalRow = buildSubSwitch(new Feature(
                "voiceScopeArrival", "播报普通通知",
                "普通通知到达时念应用名和内容",
                "", Color.rgb(59, 130, 246), "通", true,
                "voiceAnnounce"));
        voiceFoldBlock.addView(voiceArrivalRow);
        searchTargets.put("remindVoiceArrival",
                voiceArrivalRow);
        // v1011: 详细程度选择行——紧贴「播报普通通
        // 知」开关行下方（chips 三档），副文案随档
        // 位变（refreshVoiceArrivalSub）。
        View voiceDetailRow = buildVoiceDetailRow();
        voiceFoldBlock.addView(voiceDetailRow);
        searchTargets.put("remindVoiceDetail",
                voiceDetailRow);
        voiceFoldBlock.addView(hairline());
        View voiceMsgRow = buildSubSwitch(new Feature(
                "voiceScopeMsg", "播报消息提醒",
                "消息提醒那句「谁给你发消息了」也念出来",
                "", Color.rgb(59, 130, 246), "信", true,
                "voiceAnnounce"));
        voiceFoldBlock.addView(voiceMsgRow);
        searchTargets.put("remindVoiceMsg", voiceMsgRow);
        voiceFoldBlock.addView(hairline());
        View voiceSummaryRow = buildSubSwitch(new Feature(
                "voiceScopeSummary", "播报 AI 摘要",
                "新摘要出来时念一遍",
                "", Color.rgb(59, 130, 246), "摘", true,
                "voiceAnnounce"));
        voiceFoldBlock.addView(voiceSummaryRow);
        searchTargets.put("remindVoiceSummary",
                voiceSummaryRow);
        voiceFoldBlock.addView(hairline());
        View voiceTodayRow = buildSubSwitch(new Feature(
                "voiceScopeToday", "播报今日心语",
                "新心语生成时念一遍",
                "", Color.rgb(59, 130, 246), "心", true,
                "voiceAnnounce"));
        voiceFoldBlock.addView(voiceTodayRow);
        searchTargets.put("remindVoiceToday", voiceTodayRow);
        voiceFoldBlock.addView(hairline());
        View voiceNudgeRow = buildSubSwitch(new Feature(
                "voiceScopeNudge", "播报主动提醒",
                "傍晚主动提醒的那件事念一遍",
                "", Color.rgb(59, 130, 246), "醒", true,
                "voiceAnnounce"));
        voiceFoldBlock.addView(voiceNudgeRow);
        searchTargets.put("remindVoiceNudge", voiceNudgeRow);
        voiceFoldBlock.addView(hairline());
        View voiceMorningRow = buildSubSwitch(new Feature(
                "voiceScopeMorning", "播报早报",
                "早报到达时念标题那一句",
                "", Color.rgb(59, 130, 246), "报", true,
                "voiceAnnounce"));
        voiceFoldBlock.addView(voiceMorningRow);
        searchTargets.put("remindVoiceMorning",
                voiceMorningRow);
        voiceFoldBlock.addView(hairline());
        View voiceDownloadRow = buildSubSwitch(new Feature(
                "voiceScopeDownload", "播报下载完成",
                "下载完成时念一声是哪个文件",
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
        // v1002: 音色单选行（wei 令试字节公开音色
        // 库）——落盘/镜像/广播同语速口径，消费侧每
        // 次发声现读。随总开关联动置灰（行在构建
        // 处登记 voiceChildRows）。
        // v1003: 点开改走自家风格音色选择页
        // （VoiceSpeakerActivity），系统单选弹窗退
        // 役；页内点行即落盘 + 试听，回来 onResume
        // 刷新本行当前值。
        // v1007: 小节内归拢——音色由小节末尾提到试
        // 听正下方（试听→音色→语速→音调），行本体
        // 与接线一字未动。
        View voiceSpeakerRow = buildVoiceSpeakerRow();
        voiceFoldBlock.addView(voiceSpeakerRow);
        searchTargets.put("remindVoiceSpeaker",
                voiceSpeakerRow);
        voiceFoldBlock.addView(hairline());
        // v1000: 语速/音调滑杆（wei 点名加）——样式
        // 照呼吸周期行，落盘/镜像/广播同
        // lightBreathPeriodMs 口径，消费侧每次发声
        // 现读、改完下一条即生效（试听同样吃新
        // 值）。随总开关联动置灰（voiceChildRows
        // + refreshVoiceLinkage）。
        // v1007: 随小节归拢排到音色之后。
        View voiceRateRow = buildVoiceRateRow();
        voiceFoldBlock.addView(voiceRateRow);
        searchTargets.put("remindVoiceRate", voiceRateRow);
        voiceFoldBlock.addView(hairline());
        View voicePitchRow = buildVoicePitchRow();
        voiceFoldBlock.addView(voicePitchRow);
        searchTargets.put("remindVoicePitch", voicePitchRow);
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
        infoCalPermHint.setTextSize(12);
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
        final SeekBar seek = new SeekBar(this);
        seek.setMax(15);
        seek.setProgress(Math.round((cur - 0.5f) / 0.1f));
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
                        val.setText(String.format(
                                java.util.Locale.US,
                                "%.1f 倍",
                                0.5f + progress * 0.1f));
                    }

                    @Override
                    public void onStartTrackingTouch(
                            SeekBar sb) {
                    }

                    @Override
                    public void onStopTrackingTouch(
                            SeekBar sb) {
                        setVoiceRate(0.5f
                                + sb.getProgress() * 0.1f);
                    }
                });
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
        final SeekBar seek = new SeekBar(this);
        seek.setMax(4);
        seek.setProgress(Math.round((cur - 0.6f) / 0.2f));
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
                        val.setText(String.format(
                                java.util.Locale.US,
                                "%.1f",
                                0.6f + progress * 0.2f));
                    }

                    @Override
                    public void onStartTrackingTouch(
                            SeekBar sb) {
                    }

                    @Override
                    public void onStopTrackingTouch(
                            SeekBar sb) {
                        setVoicePitch(0.6f
                                + sb.getProgress() * 0.2f);
                    }
                });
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

    /** v1029: 指定耳机行联动（wei 的规矩）：语音
     *  总开关关、或耳机开关关 → 整行置灰禁点；
     *  两者都开才可点进选择页。refreshVoice-
     *  Linkage 末尾与耳机开关拨动时各调一次。 */
    private void refreshVoiceHeadphoneLinkage() {
        if (voiceHpDeviceRow == null || prefs == null) {
            return;
        }
        boolean link = isOn("voiceAnnounce")
                && isOn("voiceHeadphoneOnly");
        voiceHpDeviceRow.setAlpha(link ? 1f : 0.45f);
        setViewTreeEnabled(voiceHpDeviceRow, link);
    }

    /** v1011: 普通通知播报详细程度行——紧贴「播报
     *  普通通知」开关行下方：标签 + 三档 chips（只
     *  报来源/应用名+标题/应用名和内容），样式与
     *  气泡显示 chips 同构（buildRecallTtlChip +
     *  paintAiShowChip 青绿 painter），落盘走音色
     *  同路（prefs + SettingsStore 备份 +
     *  FEATURE_TOGGLE 的 detail extra）。随语音总
     *  开关联动置灰（登记 voiceChildRows）。 */
    private View buildVoiceDetailRow() {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(2), 0, dp(10));
        TextView label = new TextView(this);
        label.setText("详细程度");
        label.setTextSize(14);
        label.setTextColor(L_INK);
        label.setTypeface(label.getTypeface(),
                android.graphics.Typeface.BOLD);
        box.addView(label);
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams crlp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        crlp.topMargin = dp(6);
        chipRow.setLayoutParams(crlp);
        voiceDetailChips.clear();
        chipRow.addView(buildVoiceDetailChip(
                "app", "只报来源"));
        chipRow.addView(buildVoiceDetailChip(
                "title", "应用名+标题"));
        chipRow.addView(buildVoiceDetailChip(
                "full", "应用名和内容"));
        box.addView(chipRow);
        refreshVoiceDetailChips();
        voiceChildRows.add(box);
        return box;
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
                    "普通通知到达时只报来源应用名");
        } else if ("title".equals(cur)) {
            voiceArrivalSub.setText(
                    "普通通知到达时念应用名和标题");
        } else {
            voiceArrivalSub.setText(
                    "普通通知到达时念应用名和内容");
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
        // v1019: 功耗统计入口（v1014 定版恢复）——
        // 模块自记活动量 + 估算耗电页。
        LinearLayout powerRow = flatNavRow("功耗统计",
                "模块自记活动量与估算耗电");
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
        LinearLayout aboutRow = flatNavRow("关于轻气泡", null);
        aboutRow.addView(flatChevron());
        aboutRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAboutDialog();
            }
        });
        card.addView(aboutRow);
        card.addView(hairline());
        // v1064【临时调试行】节日皮肤强制指定——wei
        // 点名加的真机调试口径：皮肤本身全自动、无开
        // 关，本行只是把「当前强制生效哪套」写进单独
        // 的 override 键（festSkinOverride，默认
        // "auto"=跟随日期），选了立刻全九面换上，
        // 不用改系统日期逐个验。正式发版前是否摘除
        // 等 wei 后话。
        final LinearLayout festRow = flatNavRow(
                "节日皮肤（临时调试）",
                festOverrideSubText());
        // v1076: 抓住副文案 View，选完就地刷新（不
        // 再 recreate 整页——竞态修复，见
        // setFestSkinOverride 注）。flatNavRow 结
        // 构：行 → flatTexts 列 → [标题, 副文案]。
        try {
            android.view.ViewGroup texts =
                    (android.view.ViewGroup)
                            festRow.getChildAt(0);
            if (texts != null
                    && texts.getChildCount() > 1
                    && texts.getChildAt(1)
                            instanceof android.widget
                                    .TextView) {
                festRowSub = (android.widget.TextView)
                        texts.getChildAt(1);
            }
        } catch (Throwable ignored) {
        }
        festRow.addView(flatChevron());
        festRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showFestSkinPicker();
            }
        });
        card.addView(festRow);
        return card;
    }

    /** 调试行副文案（建行与选后就地刷新共用）。 */
    private String festOverrideSubText() {
        return "当前：" + FestSkin.nameOf(
                FeatureFlags.festSkinOverride)
                + " · 点选立即全界面换上，验完切回"
                + "「跟随日期」";
    }

    /** v1064: 节日皮肤调试选择器（13 节日 + 24 节气
     * + 跟随日期）。 */
    private void showFestSkinPicker() {
        final String[][] items = FestSkin.pickerItems();
        CharSequence[] labels = new CharSequence[items.length];
        int checked = 0;
        for (int i = 0; i < items.length; i++) {
            labels[i] = items[i][1];
            if (items[i][0].equals(
                    FeatureFlags.festSkinOverride)) {
                checked = i;
            }
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("节日皮肤 · 临时调试")
                .setSingleChoiceItems(labels, checked,
                        new android.content.DialogInterface
                                .OnClickListener() {
                            @Override
                            public void onClick(
                                    android.content.DialogInterface d,
                                    int which) {
                                setFestSkinOverride(
                                        items[which][0]);
                                d.dismiss();
                                // v1076 竞态修复：不再
                                // recreate()——重建的
                                // onCreate 会跑
                                // restoreToPrefs，未落
                                // 盘的旧镜像值曾把刚选
                                // 的新皮肤盖回去（审计
                                // 定根）。本行「当前：
                                // X」已由
                                // setFestSkinOverride
                                // 就地刷新。
                            }
                        })
                .setNegativeButton("取消", null)
                .show();
    }

    /** v1064: 写调试 override 并广播（与
     * setLightDotPos 同口径：prefs 落盘 +
     * SettingsStore 镜像 + FEATURE_TOGGLE 广播带
     * pos，SystemUI 当场重挂皮肤）。
     * v1076 竞态修复（审计定根，wei 真机「首切能
     * 成、次切起切不动」）：旧链是 prefs apply →
     * saveAll（v923 起异步登记、未必落盘）→ picker
     * 回调 recreate() → 新 Activity onCreate 无条
     * 件 restoreToPrefs（字符串键无条件以文件值覆
     * 盖并报 changed）→ 广播 RELOAD → SystemUI
     * FeatureFlags.load 文件优先读回旧值——新值被
     * 自己触发的恢复盖死；首切因镜像文件里还没这
     * 个键、restore 碰不到才幸免。修法：① 写值后
     * 先用 syncFestSkinMirrorNow 对该键同步补行落
     * 盘、再照常 saveAll + 广播（restore/load 此
     * 后读到的都是新值）；② picker 不再 recreate
     * （见 showFestSkinPicker），本行文案就地刷
     * 新。restore 全局语义不动（不误伤其他设置）。 */
    private void setFestSkinOverride(String id) {
        FeatureFlags.festSkinOverride =
                FeatureFlags.parseFestSkinOverride(id);
        getSharedPreferences("flymebobo_features",
                MODE_PRIVATE).edit()
                .putString("festSkinOverride",
                        FeatureFlags.festSkinOverride)
                .apply();
        SettingsStore.syncFestSkinMirrorNow(this,
                "festSkinOverride",
                FeatureFlags.festSkinOverride, "app");
        SettingsStore.saveAll(this);
        Intent it = new Intent(
                NotificationService.ACTION_FEATURE_TOGGLE);
        it.setPackage(getPackageName());
        it.putExtra("key", "festSkinOverride");
        it.putExtra("pos", FeatureFlags.festSkinOverride);
        sendBroadcast(it);
        // v1065: 桌面图标跟调试切换当场同步。
        FestIconSync.apply(this);
        // v1076: 本行「当前：X」就地刷新（代
        // recreate，见方法头竞态注）。
        if (festRowSub != null) {
            festRowSub.setText(festOverrideSubText());
        }
        Toast.makeText(this, "节日皮肤调试："
                + FestSkin.nameOf(
                        FeatureFlags.festSkinOverride),
                Toast.LENGTH_SHORT).show();
    }

    /** v1073: 切黑白撤下当前节日皮肤（wei 08:03 退
     * 出法定版）：把当前日期驱动实例的锚键写进
     * festSkinDismissed（prefs 落盘 + SettingsStore
     * 镜像 + FEATURE_TOGGLE 的 pos 广播，口径同
     * setFestSkinOverride）——本窗口内皮肤不再自动
     * 盖回，下个节日照常上身。无皮肤在场（或只有调
     * 试 override 强制的皮肤）时不写、零动作。首页
     * 提示行同步隐藏（撤下即不再提示）。 */
    private void dismissFestSkinIfActive() {
        String key = FestSkin.currentInstanceKey();
        if (key == null) {
            return;
        }
        FeatureFlags.festSkinDismissed = key;
        getSharedPreferences("flymebobo_features",
                MODE_PRIVATE).edit()
                .putString("festSkinDismissed",
                        FeatureFlags.festSkinDismissed)
                .apply();
        // v1076: 与 setFestSkinOverride 同款竞态
        // 防护——撤下标记也是「写键 + 广播」模式，
        // 黑白回调后若有重建/restore 或 RELOAD 全
        // 量重载读镜像，未落盘的旧文件（还没有这
        // 个标记）会让皮肤在本窗口内又盖回来。先
        // 同步补行、再广播。
        SettingsStore.syncFestSkinMirrorNow(this,
                "festSkinDismissed",
                FeatureFlags.festSkinDismissed, "app");
        SettingsStore.saveAll(this);
        Intent it = new Intent(
                NotificationService.ACTION_FEATURE_TOGGLE);
        it.setPackage(getPackageName());
        it.putExtra("key", "festSkinDismissed");
        it.putExtra("pos", FeatureFlags.festSkinDismissed);
        sendBroadcast(it);
        // 桌面图标当场切回默认。
        FestIconSync.apply(this);
        if (festHintRow != null) {
            festHintRow.setVisibility(View.GONE);
        }
        FileLog.i("FestSkin dismissed by theme toggle: "
                + key);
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
        bg.setCornerRadius(dp(16));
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
            wlp.width = (int) (getResources()
                    .getDisplayMetrics().widthPixels * 0.88);
            win.setAttributes(wlp);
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

    /** v916: 记忆本的位置数据源要 ACCESS_COARSE_
     * LOCATION——与日历同款：记忆本开启且缺权限时
     * 申请一次（9163）；已授权不扰，拒绝不再弹
     * （采样侧读不到自动跳过）。 */
    private void maybeRequestLocationPermission() {
        try {
            if (checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_COARSE_LOCATION)
                    != android.content.pm.PackageManager
                            .PERMISSION_GRANTED) {
                requestPermissions(
                        new String[]{android.Manifest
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
                // v998: 场景中隐藏呼吸灯同卡构建，同口径。
                || "sceneHideDot".equals(f.key)
                || "burstBreak".equals(f.key)
                || "mentionBreak".equals(f.key)
                || "longPressMenu".equals(f.key)
                || "lightMusicCard".equals(f.key)
                || "lightMusicScreen".equals(f.key)
                // v879: 飘音符两行同节口径换青绿。
                || "musicFloatCard".equals(f.key)
                || "musicFloatAll".equals(f.key)
                // v886: 飘音符 · 歌词同节口径换青绿。
                || "lyricPillFloat".equals(f.key)
                || "musicVideo".equals(f.key)
                || "musicLed".equals(f.key)
                || "infoCards".equals(f.key)
                || "infoRemind".equals(f.key)
                // v980: 实时天气背景同组口径换青绿。
                || "infoWxBg".equals(f.key)
                || "digestOn".equals(f.key)
                || "msgRemind".equals(f.key)
                || "msgRemindContent".equals(f.key)
                // v991: 语音播报整组同在「早报与消息提
                // 醒」卡构建，同卡口径换青绿。
                || "voiceAnnounce".equals(f.key)
                || "voiceLockScreen".equals(f.key)
                || "voiceBorrow".equals(f.key)
                || "voiceScopeArrival".equals(f.key)
                || "voiceScopeMsg".equals(f.key)
                || "voiceScopeSummary".equals(f.key)
                || "voiceScopeToday".equals(f.key)
                || "voiceScopeNudge".equals(f.key)
                || "voiceScopeMorning".equals(f.key)
                || "voiceScopeDownload".equals(f.key)
                // v1029: 耳机开关同组口径换青绿。
                || "voiceHeadphoneOnly".equals(f.key)
                // v877: 通知叠加同口径换青绿（v895
                // 迁「常用」卡，圈定按键名走、不受影响）。
                || "pillStack".equals(f.key)
                // v983: 锁屏显示通知同在「常用」卡平铺，
                // 同口径换青绿。
                || "lockShowNotif".equals(f.key)
                // v1026: 连发合同在「常用」卡平铺，
                // 同口径换青绿。
                || "burstMerge".equals(f.key)
                // v900: 通知卡大卡模式同口径换青绿。
                || "lightNotifBigCard".equals(f.key)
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
                || "aiFlashSceneFollow".equals(f.key)
                // v1010: 锁屏摘要同组口径换青绿。
                || "lockSummary".equals(f.key)
                // v914: 来源标签同卡口径换青绿。
                || "aiSrcTag".equals(f.key)
                // v929: Agent 供血同节口径换青绿
                // （wei 点名：开关蓝与下方供血模式
                // chip 青绿不统一，只补这一行）。
                || "agentSwap".equals(f.key)
                // v955: Aicy 任务机器人同节口径换青绿
                // （与供血开关同小节，同色）。
                || "aicyRobotTool".equals(f.key)
                // v956: 任务机器人换供血同节口径换青绿
                // （与供血开关同小节，同色）。
                || "robotBrainSwap".equals(f.key)
                // v873: 呼吸灯与面板卡新开关（弹出通知
                // 跟随呼吸灯）同卡口径换青绿。
                || "pillFollowDot".equals(f.key)
                // v883: 呼吸灯光效同卡口径换青绿。
                || "lightTabGlow".equals(f.key))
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
        // v991: 语音播报子行（锁屏/借道/范围七档）的
        // 开关登记，总开关关时 refreshVoiceLinkage
        // 统一置灰。
        if ("voiceLockScreen".equals(f.key)
                || "voiceBorrow".equals(f.key)
                || "voiceScopeArrival".equals(f.key)
                || "voiceScopeMsg".equals(f.key)
                || "voiceScopeSummary".equals(f.key)
                || "voiceScopeToday".equals(f.key)
                || "voiceScopeNudge".equals(f.key)
                || "voiceScopeMorning".equals(f.key)
                || "voiceHeadphoneOnly".equals(f.key)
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
                // v991: 语音播报总开关——拨它时九个子行
                // 开关同步置灰/恢复（联动，同 mask 口径）。
                if ("voiceAnnounce".equals(f.key)) {
                    refreshVoiceLinkage();
                }
                // v1029: 耳机开关——拨它时「指定耳机」
                // 行同步置灰/恢复（联动，同总开关口径；
                // refreshVoiceLinkage 末尾也会带一次）。
                if ("voiceHeadphoneOnly".equals(f.key)) {
                    refreshVoiceHeadphoneLinkage();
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
                    refreshAiLinkage();
                    // v805: 手动识别快速行的置灰还
                    // 叠一层 AI 总开关，一并刷新。
                    refreshManualLinkage();
                    // v928: 供血模式 chips 也叠 AI
                    // 总开关，一并刷新。
                    refreshAgentSwapLinkage();
                    // v955: 机器人开关行同样叠 AI 总
                    // 开关，一并刷新。
                    refreshRobotToolLinkage();
                    // v956: 机器人换供血行 + 模式盒同
                    // 样叠 AI 总开关，一并刷新。
                    refreshRobotBrainLinkage();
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
    // v916: 确认框换 App 自家样式（wei 定：不用系统
    // AlertDialog 的紫色文字钮）——与 showAiRiskDialog
    // 同款自绘 Dialog：白卡大圆角、标题/正文字色字号
    // 对齐设置页、「重启」青绿 #0D9F8A 主按钮、「取
    // 消」灰色文字钮；文案与重启逻辑一字不动。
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
        bg.setCornerRadius(dp(16));
        box.setBackground(bg);
        TextView title = new TextView(this);
        title.setText("重启系统界面");
        title.setTextSize(16);
        title.setTextColor(L_INK);
        title.getPaint().setFakeBoldText(true);
        box.addView(title);
        TextView body = new TextView(this);
        body.setText("状态栏和导航栏会黑几秒后恢复。确定重启吗？");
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
        android.widget.Button restart =
                new android.widget.Button(this);
        restart.setText("重启");
        restart.setTextSize(14);
        restart.setTextColor(Color.WHITE);
        android.graphics.drawable.GradientDrawable rBg =
                new android.graphics.drawable.GradientDrawable();
        rBg.setColor(Color.rgb(13, 159, 138));
        rBg.setCornerRadius(dp(10));
        restart.setBackground(rBg);
        restart.setLayoutParams(
                new android.widget.LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT,
                        2f));
        row.addView(restart);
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
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
            }
        });
        restart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dlg.dismiss();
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
