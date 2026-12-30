package com.chenan.flymebobo;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** v1253：早报线已摘除（wei 2026-12-14 定），本类只剩
 * 天气/家工作/巡检/待办/昨日维护等共享入口。设置存
 * flymebobo_morning（city/locMode/天气链配置）；
 * reschedule 只取消存量早报闹钟、不再重排。 */
public class MorningReceiver extends BroadcastReceiver {

    // v1253: 早报线已摘除（wei 2026-12-14 定）——
    // ACTION_FIRE / ACTION_REPORT /
    // ACTION_MORNING_PREP / ACTION_MORNING_TEST_GEN
    // 四常量已删。
    // v640: AI 管家——傍晚巡检（挑一件没了结的事
    // 主动提醒）三件套广播。
    public static final String ACTION_BUTLER_CHECK =
            "com.chenan.flymebobo.BUTLER_CHECK";
    public static final String ACTION_NUDGE_PREP =
            "com.chenan.flymebobo.NUDGE_PREP";
    public static final String ACTION_NUDGE =
            "com.chenan.flymebobo.BUTLER_NUDGE";
    // v1141: 工作/下班/通勤——WORK_TICK 是本类
    // 的巡检节拍闹钟（在司/离司/通勤边沿 + 下班
    // 提醒巡检都骑它）；WORKOFF_PREP 托 NS 生成
    // 下班提醒文本（主动提醒谱系）；WORKOFF 是
    // 生成结果回 SystemUI 的闪送广播（只闪不语
    // 音，BubbleWindow.onWorkOffNudge）。
    public static final String ACTION_WORK_TICK =
            "com.chenan.flymebobo.WORK_TICK";
    public static final String ACTION_WORKOFF_PREP =
            "com.chenan.flymebobo.WORKOFF_PREP";
    public static final String ACTION_WORKOFF =
            "com.chenan.flymebobo.WORKOFF";
    // v1143 / 2.6.0: 心语引擎（心语与主动提醒合
    // 并）——SCENE_PREP 是巡检侧把场景素材托 NS
    // 用心语主词生成的广播；SCENE 是生成结果回
    // SystemUI 的闪送（只闪不语音，
    // BubbleWindow.onSceneNudge），低电量/存储
    // 这类纯本地句也走这条。
    public static final String ACTION_SCENE_PREP =
            "com.chenan.flymebobo.SCENE_PREP";
    public static final String ACTION_SCENE =
            "com.chenan.flymebobo.SCENE";
    // v1257: 票务倒数播报（只念不闪）——App 进程的
    // InfoRemindReceiver 每 15 分钟一轮发来，SystemUI
    // 侧 BubbleWindow.speakTicketCountdown 只念、不闪。
    public static final String ACTION_TICKET_COUNTDOWN =
            "com.chenan.flymebobo.TICKET_COUNTDOWN";
    // v1268: 播报润色——固定模板播报先交心语写一句
    // 再念。PREP 从触发侧（App 进程）发到 NS，NS 生
    // 成后按 replyAction 回 SystemUI；8 秒看门狗
    // （POLISH_WATCHDOG，InfoRemindReceiver 收）防
    // NS 无回音时本轮漏念。NOTIF_POLISHED 是通知播
    // 报润色回 SystemUI 的动作。
    public static final String ACTION_POLISH_PREP =
            "com.chenan.flymebobo.POLISH_PREP";
    public static final String ACTION_POLISH_WATCHDOG =
            "com.chenan.flymebobo.POLISH_WATCHDOG";
    public static final String ACTION_NOTIF_POLISHED =
            "com.chenan.flymebobo.NOTIF_POLISHED";
    // v1268: 润色总预算 5 秒（借道＋付费合起来不超
    // 5 秒）；看门狗 8 秒（留 3 秒回程余量）。完成
    // 标记存档（触发侧与 NS 共用；只记本轮是否已
    // 回，看门狗到点凭它决定补不补念）。
    public static final long POLISH_BUDGET_SEC = 5L;
    public static final long POLISH_WATCHDOG_MS = 8000L;
    public static final String POLISH_PREFS =
            "flymebobo_polish";
    // v1207: 待办提醒三出口（办完了/晚点再提/不是
    // 待办）从面板回 App 进程落账。
    public static final String ACTION_TODO_ACTION =
            "com.chenan.flymebobo.TODO_ACTION";
    // v1246: 待办账有变（进账/确认/销账/撤下）后
    // App 进程通知面板进程立即重刷展示位，不等下
    // 一轮 prep、不等定时轮询、不等下次开面板。
    public static final String ACTION_TODO_CHANGED =
            "com.chenan.flymebobo.TODO_CHANGED";
    // v1367: 推荐卡队变了（补批新卡到了 / 备选写回 /
    // 主推换位 / 卡撤了）后 App 进程通知面板进程立
    // 即重刷展示位，不等下次开面板（10:03 换一首
    // 三下没换的根因：队变了没人告诉面板）。
    public static final String ACTION_RECO_CHANGED =
            "com.chenan.flymebobo.RECO_CHANGED";
    // v1226: 关系主动询问（面板内卡片点选）答复
    // 回 App 进程落账：teach/block/snooze。
    public static final String ACTION_RELATION_ACTION =
            "com.chenan.flymebobo.RELATION_ACTION";
    // v1227: 通用面板问答卡答复回 App 进程落账
    // （关系/标签/常去地/常点四类，PanelAsk 分发）。
    public static final String ACTION_PANEL_ASK_ACTION =
            "com.chenan.flymebobo.PANEL_ASK_ACTION";
    // v1271: 推荐动作卡答复回 App 进程执行（放/
    // 打开看看/不要三档，RecoCard 分发）。
    public static final String ACTION_RECO_ACTION =
            "com.chenan.flymebobo.RECO_ACTION";
    // v1271: 诊断「问答卡打开 App（测试）」手动
    // 测试（推荐歌·放/推荐店·打开看看/推荐东西·
    // 打开看看/第二次直达四档）。v1273: 落点曾
    // 改成直接把推荐卡上到面板（offerTest 直插，
    // testfb 当场回上卡结果）；v1282: 直插撤掉，
    // 改走真路——发 ACTION_SCENE_PREP 让 NS 按
    // 正常心语流程生成、闪药丸、经正常 offer()
    // 进队，成败由 NS 回 testfb；点卡上的「放」/
    // 「打开看看」再验播放与打开搜。v1272 看门
    // 狗早已撤掉。
    public static final String ACTION_RECO_TEST =
            "com.chenan.flymebobo.RECO_TEST";
    // v1189: 到家问候预生成（wei 定：问候语改
    // 心语现编、固定句退兜底）——判定引擎进入
    // 接近到家阶段（找家会话/证明态）或到家提
    // 醒出声后托 NS 现编一句，写进独立缓存账
    // flymebobo_greet（GreetCacheFile），落判
    // 当场念缓存、不等 AI（即时性不破）；本生
    // 成不查、也不计心语每日 4 次预算（与固
    // 定问候原豁免口径一致）。
    public static final String
            ACTION_HOME_GREET_PREP =
            "com.chenan.flymebobo.HOME_GREET_PREP";
    // v1143: 陌生来电黄页提醒（NS 侧响铃期查号、
    // 命中才发）——SystemUI 侧闪一行 + 按播报出
    // 口口径语音一句（VoiceAnnouncer
    // NODE_CALLERID）。
    public static final String ACTION_CALLERID =
            "com.chenan.flymebobo.CALLERID";
    // v1253: ACTION_MORNING_PREP /
    // ACTION_MORNING_TEST_GEN 已随早报线摘除。
    public static final String ACTION_DIGEST_PREP =
            "com.chenan.flymebobo.DIGEST_PREP";
    public static final String ACTION_DIGEST_REPORT =
            "com.chenan.flymebobo.DIGEST_REPORT";
    public static final String ACTION_DIGEST_TEST_GEN =
            "com.chenan.flymebobo.DIGEST_TEST_GEN";
    // v1262: 07:30 每日维护闹钟（只跑维护线、不带
    // 早报）→ digestFire；起床时间天气预报闹钟 →
    // WX_FORECAST_PREP 托 NS 组装播报。两个闹钟都
    // 是独立闹钟、setAndAllowWhileIdle 自续、开机
    // 重排（仿 scheduleSevereTick）。
    public static final String ACTION_DIGEST_TICK =
            "com.chenan.flymebobo.DIGEST_TICK";
    public static final String ACTION_WX_FORECAST_TICK =
            "com.chenan.flymebobo.WX_FORECAST_TICK";
    public static final String ACTION_WX_FORECAST_PREP =
            "com.chenan.flymebobo.WX_FORECAST_PREP";
    // v1262: 天气预报播报（NS 组装完发 SystemUI 只
    // 念不闪，走 NODE_MORNING 一个播报口）。
    public static final String ACTION_WX_FORECAST =
            "com.chenan.flymebobo.WX_FORECAST";
    // v1262: 睡点/起床自动学习开关（心语页行，住
    // flymebobo_features，默认关）与天气预报 AI 推
    // 荐开关（心语页行，同账，默认开）。
    public static final String KEY_BEDTIME_AUTO_LEARN =
            "bedtimeAutoLearn";
    public static final String KEY_WX_ADVICE =
            "aiWxAdvice";
    // v1262: 诊断天气预报手动按钮的 which 取值。
    public static final String EXTRA_WX_WHICH =
            "wxWhich";
    // v1264: 普版行手动按钮——播报跟 AI 开关走
    // （AI 推荐开关开着才带推荐句与新闻段，关着
    // 只报本地句；诊断行/自动播报不带本 extra，
    // 口径一字不动）。反馈行 tag（默认 wxtest）。
    public static final String EXTRA_WX_FOLLOW_ADVICE =
            "wxFollowAdvice";
    public static final String EXTRA_WX_TEST_TAG =
            "wxTestTag";
    // v735: 今日卡——实时天气（SystemUI 托 NS 代拉）
    // 与「今日一句」（后台随机自刷新：闹钟到点 →
    // ASK 敲 SystemUI 组上下文 → PREP 托 NS 生成 →
    // TODAY_LINE 回 SystemUI 落盘展示）。
    public static final String ACTION_TODAY_WEATHER_REQ =
            "com.chenan.flymebobo.TODAY_WEATHER_REQ";
    public static final String ACTION_TODAY_WEATHER =
            "com.chenan.flymebobo.TODAY_WEATHER";
    public static final String ACTION_TODAY_LINE_TICK =
            "com.chenan.flymebobo.TODAY_LINE_TICK";
    public static final String ACTION_TODAY_LINE_ASK =
            "com.chenan.flymebobo.TODAY_LINE_ASK";
    public static final String ACTION_TODAY_LINE_PREP =
            "com.chenan.flymebobo.TODAY_LINE_PREP";
    public static final String ACTION_TODAY_LINE =
            "com.chenan.flymebobo.TODAY_LINE";
    // v1099: 恶劣天气预警——每小时闹钟 TICK（本
    // 类排期/自续）→ 广播 PREP 托 NS 判断（SevereWx
    // .runTick：拉逐小时预报 + 粗筛 + 问 AI）。
    public static final String ACTION_SEVERE_TICK =
            "com.chenan.flymebobo.SEVERE_TICK";
    public static final String ACTION_SEVERE_PREP =
            "com.chenan.flymebobo.SEVERE_PREP";
    public static final String PREFS = "flymebobo_morning";
    private static final int REQ = 7717;

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS,
                Context.MODE_PRIVATE);
    }

    // v1253: isOn() / timeOf() 已随早报线摘除
    // （本类不再读 on/time；cityOf/locAuto 保留，
    // 天气链靠它们）。
    public static String cityOf(Context ctx) {
        String c = prefs(ctx).getString("city", "重庆");
        return c == null || c.trim().isEmpty()
                ? "重庆" : c.trim();
    }

    /** v935: 天气位置模式——存 flymebobo_morning 的
     * locMode（auto / city），没存过默认 auto（wei
     * 定：自动定位、按城市太大，城市留作兜底）。 */
    public static boolean locAuto(Context ctx) {
        return !"city".equals(
                prefs(ctx).getString("locMode", "auto"));
    }

    // ---- v977: 天气接口（wei 定：正式包默认
    // Open-Meteo 免费无 Key；「自定义」是用户自己
    // 在设置里选了、粘贴完整接口地址才生效——地址
    // 里可带用户自己的 Token、可用 {lat}/{lon} 占
    // 位符，顺序用户自己在地址里排）。两个 BUILTIN
    // 常量是出厂默认：正式包恒为 openmeteo + 空地址；
    // wei 自用包由 build/caiyun-selfuse.patch 在构
    // 建时改填（正式构建不打此 patch，主树永不带
    // 真值）。用户在设置里存过的值永远优先于默认。
    public static final String WX_SRC_OPENMETEO =
            "openmeteo";
    public static final String WX_SRC_CUSTOM = "custom";
    /** v1265: 自用（彩云）——底页自定义组里的显
     * 式选项：走他的彩云源（自用 Key，彩云优先、
     * 高德兜底），与内置链自用味同一条链，不另起
     * 链。存 wxSrc="selfuse"，取数腿按自用 flavor
     * 走，源标记按配置接口记。 */
    public static final String WX_SRC_SELFUSE = "selfuse";
    static final String WX_SRC_BUILTIN = "openmeteo";
    static final String WX_URL_BUILTIN = "";
    public static final String PREF_WX_SRC = "wxSrc";
    public static final String PREF_WX_URL = "wxApiUrl";

    // ---- v1149: 天气数据源版图（wei 定版，覆盖
    // v977 的出厂口径）：主链按「包里有没有彩云种
    // 子」双态自洽，运行时写进本机配置（PREF_WX_
    // FLAVOR，flymebobo_morning 私有存储）——有种
    // 子（自用/测试包）flavor=selfuse：实况/分钟级
    // /逐小时/按日/预警五段全以彩云为主源、高德只
    // 作彩云失败的兜底、恶劣天气逐小时第三级才是
    // Open-Meteo；无种子（正式包）flavor=release：
    // v1266 起和风主源、高德兜底（和风 Key 由
    // build/qweather-seed.patch 注入两味构建，见
    // qweatherKey 注），逐小时（仅恶劣天气）
    // Open-Meteo，彩云路径因无 Key 自然休眠（不
    // 请求、不报错、不编数）。v1266 自用双源对比
    // 开关（WxDualFile，默认关）：开着自用同时拉
    // 和风和彩云、降雨听彩云、温度听和风、其余字
    // 段默认跟彩云；关着自用回落彩云优先、高德兜
    // 底。天气代码运行时只读这份配置定链；
    // 配置缺失/与种子实况不一致（换包味）时按实
    // 况重写并打行「Weather cfg written flavor=
    // …」。彩云种子只进自用/测试构建（build/
    // caiyun-seed-selfuse.patch，untracked、与高
    // 德种子同级管理），正式构建不打。用户在设置
    // 里亲手选的「自定义」接口仍优先于本链（v977
    // 口径不变）。weather_live 尾字段的源标记仍
    // 按「配置接口」记（custom / 出厂=openmeteo，
    // SystemUI 侧 wxConfiguredSrc 同口径比对防旧
    // 缓存），实际命中源只进 FileLog 回执
    // 「Weather src=caiyun|amap|openmeteo-
    // fallback why=…」。
    public static final String PREF_WX_FLAVOR =
            "wxCfgFlavor";
    public static final String WX_FLAVOR_SELFUSE =
            "selfuse";
    public static final String WX_FLAVOR_RELEASE =
            "release";

    /** v1149: 彩云 Key——正式源码零种子：种子段
     * 由 build/caiyun-seed-selfuse.patch 只在自用
     * /测试构建的副本里注入（编码字节、非明文，
     * 与高德种子同法）；正式包里
     * caiyunSeedKey 恒空 → 本方法恒返回空串。 */
    public static String caiyunKey(Context ctx) {
        // v1150: 从设备先认主设备共享来的 Key
        // （配置共享：共享值在则以共享为准）。
        String shared = CfgShare.sharedCaiyunKey(ctx);
        if (shared != null && !shared.isEmpty()) {
            return shared;
        }
        return caiyunSeedKey(ctx);
    }

    /** v1149: 种子解码桩（正式源码恒空；构建期
     * patch 在副本里整段替换本方法并加种子字段，
     * 本桩即 patch 的锚点）。 */
    private static String caiyunSeedKey(
            Context ctx) {
        return "";
    }

    /** v1266: 和风 Key/Host——正式源码零种子：种
     * 子段由 build/qweather-seed.patch 在构建副
     * 本里注入（编码字节、非明文，与彩云种子同
     * 法，逐字节 XOR 0xA5+i*7）；正式源码的同名
     * 桩恒返回空串。wei 明确批准的例外（2026-12-15
     * 05:40–05:42）：他的和风 Key 打进发布包给
     * 用户免费用（Key 带每日次数限制，超了当天
     * 停用、不扣费）；与「Key 绝不能内置进 APK」
     * 的旧规矩冲突，他以每日限额为由接受了。
     * Key 与 Host 只拼进请求串、绝不进日志（get()
     * 的异常 message 只有「HTTP 码 @ 域名」，不
     * 带路径与参数）。 */
    public static String qweatherKey(Context ctx) {
        return qweatherSeedKey(ctx);
    }

    /** v1266: 和风专属 API Host（见 qweatherKey
     * 注；2026 年起和风不再用公共 API 地址，必
     * 须用账号专属 Host）。 */
    public static String qweatherHost(Context ctx) {
        return qweatherSeedHost(ctx);
    }

    /** v1266: 和风种子解码桩（正式源码恒空；构建
     * 期 patch 在副本里整段替换本方法并加种子字
     * 段，本桩即 patch 的锚点）。 */
    private static String qweatherSeedKey(
            Context ctx) {
        return "";
    }

    /** v1266: 和风 Host 种子解码桩（同 qweather-
     * SeedKey 锚点）。 */
    private static String qweatherSeedHost(
            Context ctx) {
        return "";
    }

    /** v1149: 生效中的数据源版图——读本机配置；
     * 缺失/损坏/与种子实况不一致时按实况（有 Key
     * =selfuse、无 Key=release）重写并打回执行。
     * 运行时定链只认本函数，不再各处自判。 */
    public static String wxFlavor(Context ctx) {
        // v1267: 发布味去彩云——版图恒为 release
        // （共享来的 selfuse 版图也不认）；自用味
        // 走原口径。if/else 单一 return（javac 实
        // 测：常量条件 if/else 两味都能编过、取
        // 消分支的字面量不进 class；if(true)
        // return 后接代码会报 unreachable，不能
        // 用那种写法）。
        String flavor;
        if (FeatureFlags.RELEASE_FLAVOR) {
            flavor = WX_FLAVOR_RELEASE;
        } else {
            // v1150: 从设备的版图跟主设备共享走
            // （配置共享：主设备的 flavor 即本机
            // 生效版图，镜像进本机配置保持回执口
            // 径一致）。
            String sharedFlavor = CfgShare.sharedFlavor(
                    ctx);
            if (WX_FLAVOR_SELFUSE.equals(sharedFlavor)
                    || WX_FLAVOR_RELEASE.equals(
                            sharedFlavor)) {
                try {
                    String cur = prefs(ctx).getString(
                            PREF_WX_FLAVOR, "");
                    if (!sharedFlavor.equals(cur)) {
                        prefs(ctx).edit().putString(
                                PREF_WX_FLAVOR,
                                sharedFlavor).apply();
                        FileLog.i("Weather cfg written "
                                + "flavor=" + sharedFlavor
                                + " src=shared");
                    }
                } catch (Throwable ignored) {
                }
                flavor = sharedFlavor;
            } else {
                String expect = caiyunKey(ctx).isEmpty()
                        ? WX_FLAVOR_RELEASE
                        : WX_FLAVOR_SELFUSE;
                try {
                    String cur = prefs(ctx).getString(
                            PREF_WX_FLAVOR, "");
                    if (!expect.equals(cur)) {
                        prefs(ctx).edit().putString(
                                PREF_WX_FLAVOR, expect)
                                .apply();
                        FileLog.i("Weather cfg written "
                                + "flavor=" + expect);
                    }
                } catch (Throwable ignored) {
                }
                flavor = expect;
            }
        }
        return flavor;
    }

    /** v1149: 最近一次彩云取数附带段（分钟级降雨
     * 原句 / 官方预警标题串）——只作早报与心语的
     * 天气素材（事实逐字来自接口），不单独成提醒
     * 通道。每次 fetchByLatLon 先清、彩云解析成功
     * 才写；lastWxExtraAt 是其新鲜度时刻，消费方
     * 超过 30 分钟不吃（防同进程旧值残留）。 */
    public static volatile String lastWxMinutely =
            "";
    public static volatile String lastWxAlertText =
            "";
    public static volatile long lastWxExtraAt = 0;
    private static volatile String lastCaiyunFail =
            "";
    private static volatile String lastAmapFail =
            "";
    /** v1266: 和风取数失败原因（脱敏：只留状态词/
     * 异常类名/HTTP 码@域名，与彩云/高德同口径）。 */
    private static volatile String lastQweatherFail =
            "";

    /** v1149: 分钟级原句值不值得进素材：带雨/雪
     * 且不是「不会下/无降」类的安心句才进（安心
     * 句是噪音，沉默即可）。 */
    public static boolean minutelyWorth(String d) {
        if (d == null || d.isEmpty()) {
            return false;
        }
        if (d.contains("无降") || d.contains("不会下")
                || d.contains("无雨")
                || d.contains("无雪")) {
            return false;
        }
        return d.contains("雨") || d.contains("雪");
    }

    /** v1149: 分钟级/预警素材是否还新鲜（30 分
     * 钟内由彩云取数写入）。 */
    public static boolean wxExtraFresh() {
        return System.currentTimeMillis()
                - lastWxExtraAt < 30L * 60000L;
    }

    /** v977: 生效中的天气接口——设置里存过听设置
     * 的，没存过用出厂默认（正式包 openmeteo）。 */
    public static String wxSource(Context ctx) {
        String s = prefs(ctx).getString(PREF_WX_SRC, "");
        if (WX_SRC_CUSTOM.equals(s)
                || WX_SRC_OPENMETEO.equals(s)
                || WX_SRC_SELFUSE.equals(s)) {
            // v1267: 发布味去彩云——存过的 selfuse
            // 选择（自用包升上来、或共享来的）在
            // 发布味视作内置链（和风→高德），不
            // 再认彩云。运行时守卫，无字面量问题。
            if (FeatureFlags.RELEASE_FLAVOR
                    && WX_SRC_SELFUSE.equals(s)) {
                return WX_SRC_BUILTIN;
            }
            return s;
        }
        return WX_SRC_BUILTIN;
    }

    /** v977: 自定义接口地址明文——prefs 里存的是
     * AiKey 密文（地址里含用户 Token，按 Key 同级
     * 加密），读时解密；没存过退回出厂默认（正式
     * 包为空串）。本串绝不进日志（只准打已填/长度
     * /域名）、不进配置备份导出。 */
    public static String wxApiUrl(Context ctx) {
        String enc = prefs(ctx).getString(PREF_WX_URL,
                "");
        if (enc != null && !enc.isEmpty()) {
            String plain = AiKey.decrypt(enc);
            if (plain != null && !plain.isEmpty()) {
                return plain;
            }
        }
        return WX_URL_BUILTIN;
    }

    /** v977: 自定义接口是否真能用（选了自定义且
     * 地址非空）。不满足时拉取侧直接走内置
     * Open-Meteo，用户无感。 */
    public static boolean wxCustomReady(Context ctx) {
        return WX_SRC_CUSTOM.equals(wxSource(ctx))
                && !wxApiUrl(ctx).isEmpty();
    }

    /** v977: 最近一次取数实际命中的数据源
     * （openmeteo / custom）——NS 落 weather_live
     * 时写进尾字段作源标记，切换接口后旧源缓存不
     * 再被吃。与 lastWeatherError 同口径的同进程
     * 静态。 */
    public static volatile String lastWeatherSrc =
            WX_SRC_OPENMETEO;

    /** v980: 最近一次成功取数里天气自带的日出/日
     * 落（当地时刻的分钟数 0–1439，拿不到 = -1）——
     * 信息卡实时天气背景判昼夜用：NS 随今日卡天气
     * 一起捎给 SystemUI（广播 extras + weather_
     * live 尾字段），没有时 SystemUI 侧用 6:00–
     * 18:30 粗判。每次 fetchByLatLon / 自定义取数
     * 先清 -1、解析成功才写，避免旧值残留。 */
    public static volatile int lastWxSunriseMin = -1;
    public static volatile int lastWxSunsetMin = -1;
    // v1156: 顶栏现况对账原料（WxNow 回执用）——
    // 最近一次彩云解析的 realtime skycon 原码、
    // 同响应 daily 今日段 skycon 原码、realtime
    // precipitation 的雷达最近雨区（距离 km / 强
    // 度）与本地强度；非彩云源/字段缺失留空/-1。
    // lastWxServedBy 记最近一份成品的实际来源腿
    // （caiyun/amap/custom/primary），lastWx-
    // Conflict 记交叉核对结论（无冲突为空串）。
    public static volatile String lastWxRtSkycon = "";
    public static volatile String lastWxDailySkycon =
            "";
    public static volatile double lastWxNearRainKm =
            -1;
    public static volatile double lastWxNearRainInt =
            -1;
    public static volatile double lastWxLocalPrecip =
            -1;
    public static volatile String lastWxServedBy = "";
    public static volatile String lastWxConflict = "";

    /** v1156: 内部天气代码是否降水类（雨/雪/冻
     * 雨/雷/雹/雨夹雪）——冲突核对规则的判定表，
     * 与 wxBgStateOf 的降水组同口径。 */
    static boolean wxCodeIsPrecip(int code) {
        switch (code) {
            case 51: case 53: case 55:
            case 56: case 57:
            case 61: case 63: case 65:
            case 66: case 67:
            case 71: case 73: case 75: case 77:
            case 80: case 81: case 82:
            case 85: case 86:
            case 95: case 96: case 99:
            case 100:
                return true;
            default:
                return false;
        }
    }

    /** v980: ISO 时刻串 → 当天分钟数：兼容
     * "2026-12-03T07:32"、"07:32"、带秒/时区后缀
     * 的形态；解析不了回 -1。 */
    private static int isoToMinutes(String iso) {
        if (iso == null) {
            return -1;
        }
        try {
            String s = iso.trim();
            int t = s.indexOf('T');
            if (t >= 0) {
                s = s.substring(t + 1);
            }
            if (s.length() < 5) {
                return -1;
            }
            int hh = Integer.parseInt(
                    s.substring(0, 2));
            int mm = Integer.parseInt(
                    s.substring(3, 5));
            if (hh < 0 || hh > 23 || mm < 0
                    || mm > 59) {
                return -1;
            }
            return hh * 60 + mm;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    /** v935: 最近一次取数实际用的显示地名（自动模式
     * 是区县名、城市模式是设置城市）；没解析过退回
     * 设置城市。NS 今日卡实时天气的标注同口径用。 */
    public static String placeOf(Context ctx) {
        String s = prefs(ctx).getString("lastPlace", "");
        return s == null || s.trim().isEmpty()
                ? cityOf(ctx) : s.trim();
    }

    /** v1253：早报线已摘除（wei 2026-12-14 定）——
     * 本方法只负责把存量早报闹钟取消干净，不再按
     * 时间重排、不再读 on/time。方法签名保留，各调
     * 用点（MainActivity/ConfigBackup/开机）保留
     * 调用、无害。 */
    public static void reschedule(Context ctx) {
        AlarmManager am = (AlarmManager) ctx.getSystemService(
                Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        try {
            Intent i = new Intent(ctx, MorningReceiver.class);
            i.setAction("com.chenan.flymebobo.MORNING_FIRE");
            PendingIntent pi = PendingIntent.getBroadcast(ctx,
                    REQ, i,
                    PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            am.cancel(pi);
        } catch (Throwable ignored) {
        }
        FileLog.i("Morning reschedule: morning line "
                + "removed, stale alarm cancelled");
    }

    @Override
    public void onReceive(final Context ctx, Intent intent) {
        if (intent == null) {
            return;
        }
        // v1143: 心语合并总闸一次性迁移（老用户以
        // 其原主动提醒 aiNudge 值落心语闸初始态）。
        migrateXinyuGate(ctx);
        // v1249: 重复开关合并一次性迁移（见
        // FeatureFlags.migrateVoiceSwitches1249）。
        FeatureFlags.migrateVoiceSwitches1249(ctx);
        // v1254: 发声开关合并一次性迁移（见
        // FeatureFlags.migrateVoiceSwitches1254）——
        // 必须排在 1249 之后（同 MainActivity.onCreate
        // 口径）。
        FeatureFlags.migrateVoiceSwitches1254(ctx);
        // v1278: TODO_ACTION 分发搬进 handlePanelAction
        // （与问答卡/推荐卡共用一条），onReceive 与
        // PanelActionReceiver 都走它，这里不再内联。
        if (ACTION_RELATION_ACTION.equals(
                intent.getAction())) {
            XinyuPeopleTodo.relationAskAnswer(ctx,
                    intent.getStringExtra("name"),
                    intent.getStringExtra("act"),
                    intent.getStringExtra("relation"));
            return;
        }
        // v1277: 面板动作两档（问答卡答复 / 推荐卡
        // 答复）改走 handlePanelAction——同一应用
        // 内直发与 PanelActionReceiver 转发共用
        // 这一条分发，不再各写一份。
        if (handlePanelAction(ctx, intent)) {
            return;
        }
        if (ACTION_RECO_TEST.equals(
                intent.getAction())) {
            recoTest(ctx, intent);
            return;
        }
        if (Intent.ACTION_POWER_CONNECTED.equals(
                intent.getAction())
                || Intent.ACTION_POWER_DISCONNECTED.equals(
                        intent.getAction())) {
            final Context appBat = ctx.getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    batteryTick(appBat);
                }
            }, "battery-tick").start();
            return;
        }
        if (Intent.ACTION_BOOT_COMPLETED.equals(
                intent.getAction())) {
            reschedule(ctx);
            scheduleSevereTick(ctx);
            scheduleWorkTick(ctx);
            // v1262: 07:30 维护闹钟与起床时间天气预报
            // 闹钟开机重排（与恶劣天气 tick 同口径）。
            scheduleDigestTick(ctx);
            scheduleWakeForecast(ctx);
            // v715: 开机自愈——不等用户打开 App，广播一到就先
            // 把设置镜像按当前 prefs 真值重写一次。saveAll 可能
            // 走 su 等待，放后台线程跑，不堵广播主线程。
            final Context bootCtx = ctx.getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    SettingsStore.bootHeal(bootCtx);
                }
            }, "boot-heal").start();
            return;
        }
        if (ACTION_BUTLER_CHECK.equals(
                intent.getAction())) {
            // v1143: 18:30 定时巡检退役——傍晚巡检
            // 改由心语引擎在晚间评估窗内条件触发
            // （sceneTick → butlerCheck），本广播只
            // 剩兼容直达（不再自续定时链）。
            final Context app2 =
                    ctx.getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    butlerCheck(app2);
                }
            }, "butler-check").start();
            return;
        }
        if (ACTION_TODAY_LINE_TICK.equals(
                intent.getAction())) {
            // v1143: 纯随机 1–200 分钟刷新整套退役
            // （wei 定）——闲话开口改由心语引擎按
            // 学到的作息/活跃节奏在巡检评估点挑时
            // （idleEval → ACTION_TODAY_LINE_ASK），
            // 本闹钟不再自续、到点即止（存量闹钟最
            // 多再响一次且不敲生成）。
            return;
        }
        if (ACTION_WORK_TICK.equals(
                intent.getAction())) {
            // v1141: 工作巡检节拍——先自续下一趟，
            // 再后台跑一轮在司/离司/通勤边沿与下班
            // 提醒巡检（workTick 内部按状态决定节
            // 奏，scheduleWorkTick 只是排期）。
            scheduleWorkTick(ctx);
            final Context app4 =
                    ctx.getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    workTick(app4);
                }
            }, "work-tick").start();
            return;
        }
        if (ACTION_SEVERE_TICK.equals(
                intent.getAction())) {
            // v1099: 恶劣天气每小时一判——先续上下
            // 一趟，再托 NS 判断（NS 侧查总开关/本
            // 功能开关，关着只记一行 skip off）。
            scheduleSevereTick(ctx);
            ctx.sendBroadcast(new Intent(
                    ACTION_SEVERE_PREP));
            return;
        }
        if (ACTION_DIGEST_TEST_GEN.equals(
                intent.getAction())) {
            // v1253: 早报线已摘除，测试现生成只剩
            // 昨日线（生成后落卡不播报）。
            final Context appT =
                    ctx.getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    digestFire(appT, true);
                }
            }, "digest-test-gen").start();
            return;
        }
        if (ACTION_DIGEST_TICK.equals(
                intent.getAction())) {
            // v1262: 07:30 每日维护闹钟——先续上下
            // 一趟，再跑 digestFire（记忆本更新＋待
            // 办 AI 摘取＋昨日回顾生成，周一顺带每
            // 周回顾）；静默跑，不发声、不落面板卡。
            scheduleDigestTick(ctx);
            final Context appT =
                    ctx.getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    digestFire(appT, false);
                }
            }, "digest-tick").start();
            return;
        }
        if (ACTION_WX_FORECAST_TICK.equals(
                intent.getAction())) {
            // v1262: 起床时间天气预报闹钟——先续上
            // 下一趟（按当时生效起床时间重算），再
            // 托 NS 组装播报（NS 侧查安静时段/心语
            // 总开关，关着只记一行 skip）。
            scheduleWakeForecast(ctx);
            ctx.sendBroadcast(new Intent(
                    ACTION_WX_FORECAST_PREP));
            return;
        }
        // v1253: 早报触发已摘除，未知 action 直接 return。
        return;
    }

    /** v735: 今日一句自刷新排期（随机 1–200 分钟）。
     * v1143: 整套退役（wei 定）——闲话开口改由心
     * 语引擎按学到的作息/活跃节奏在巡检评估点挑
     * 时（idleEval），不再有独立的随机刷新计时
     * 器；本方法只负责把存量闹钟取消干净（各调
     * 用点保留调用、无害）。 */
    public static void scheduleTodayLine(Context ctx) {
        try {
            android.app.AlarmManager am =
                    (android.app.AlarmManager)
                            ctx.getSystemService(
                                    Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent i = new Intent(ctx,
                    MorningReceiver.class);
            i.setAction(ACTION_TODAY_LINE_TICK);
            android.app.PendingIntent pi =
                    android.app.PendingIntent.getBroadcast(
                            ctx, 7719, i,
                            android.app.PendingIntent
                                    .FLAG_UPDATE_CURRENT
                                    | android.app.PendingIntent
                                            .FLAG_IMMUTABLE);
            am.cancel(pi);
        } catch (Throwable ignored) {
        }
    }

    /** v1099: 恶劣天气预警的每小时排期（wei 定
     * 节奏：每小时拉一次判一次；非精确即可，用
     * setAndAllowWhileIdle）。排到下个整点 +5 分
     * 钟（避开整点各家抢跑）；每次到点先自续下一
     * 趟，开机/早报/NS 启动都会顺手补排，自恢复。
     * 开关门在 NS 判断侧（handleSeverePrep），排
     * 期本身不查开关——与巡检链同口径。 */
    public static void scheduleSevereTick(Context ctx) {
        try {
            java.util.Calendar c =
                    java.util.Calendar.getInstance();
            c.add(java.util.Calendar.HOUR_OF_DAY, 1);
            c.set(java.util.Calendar.MINUTE, 5);
            c.set(java.util.Calendar.SECOND, 0);
            c.set(java.util.Calendar.MILLISECOND, 0);
            long at = c.getTimeInMillis();
            android.app.AlarmManager am =
                    (android.app.AlarmManager)
                            ctx.getSystemService(
                                    Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent i = new Intent(ctx,
                    MorningReceiver.class);
            i.setAction(ACTION_SEVERE_TICK);
            android.app.PendingIntent pi =
                    android.app.PendingIntent.getBroadcast(
                            ctx, 7720, i,
                            android.app.PendingIntent
                                    .FLAG_UPDATE_CURRENT
                                    | android.app.PendingIntent
                                            .FLAG_IMMUTABLE);
            am.setAndAllowWhileIdle(
                    android.app.AlarmManager.RTC_WAKEUP,
                    at, pi);
        } catch (Throwable ignored) {
        }
    }

    /** v1262: 07:30 每日维护闹钟（独立闹钟，只跑维
     * 护线、不带早报；仿 scheduleSevereTick 的
     * setAndAllowWhileIdle 自续写法，开机重排）。
     * 到点跑 digestFire。排期本身不查开关——维护
     * 线（记忆更新＋待办 AI 摘取）不随 digestOn/
     * digestAi 开关停（v1246 口径）。 */
    public static void scheduleDigestTick(Context ctx) {
        try {
            java.util.Calendar c =
                    java.util.Calendar.getInstance();
            c.set(java.util.Calendar.HOUR_OF_DAY, 7);
            c.set(java.util.Calendar.MINUTE, 30);
            c.set(java.util.Calendar.SECOND, 0);
            c.set(java.util.Calendar.MILLISECOND, 0);
            long at = c.getTimeInMillis();
            if (at <= System.currentTimeMillis()) {
                at += 86400000L;
            }
            android.app.AlarmManager am =
                    (android.app.AlarmManager)
                            ctx.getSystemService(
                                    Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent i = new Intent(ctx,
                    MorningReceiver.class);
            i.setAction(ACTION_DIGEST_TICK);
            android.app.PendingIntent pi =
                    android.app.PendingIntent.getBroadcast(
                            ctx, 7721, i,
                            android.app.PendingIntent
                                    .FLAG_UPDATE_CURRENT
                                    | android.app.PendingIntent
                                            .FLAG_IMMUTABLE);
            am.setAndAllowWhileIdle(
                    android.app.AlarmManager.RTC_WAKEUP,
                    at, pi);
        } catch (Throwable ignored) {
        }
    }

    /** v1262: 起床时间天气预报闹钟（独立闹钟，只
     * 报当天天气、不带早报；仿 scheduleSevereTick
     * 的 setAndAllowWhileIdle 自续写法，开机/NS
     * 启动/到点自续/自动学习开关拨动/起床账本更
     * 新时重排）。播报时间 = 生效起床时间（自动
     * 学习开关开着且学到起床时间后用学到的值，
     * 否则 07:30 暂设）；今天的已过就排明天。 */
    public static void scheduleWakeForecast(Context ctx) {
        try {
            android.content.SharedPreferences places =
                    ctx.getSharedPreferences(
                            "flymebobo_places",
                            Context.MODE_PRIVATE);
            // v1264: 早上那句只有一个闹钟，时间通用
            // 的（本地版与 AI 版共用）——读生效早上
            // 播报时间（手动优先，否则跟起床时间）。
            int wakeMin = effectiveWxMorningMin(ctx,
                    places);
            java.util.Calendar c =
                    java.util.Calendar.getInstance();
            c.set(java.util.Calendar.HOUR_OF_DAY,
                    wakeMin / 60);
            c.set(java.util.Calendar.MINUTE,
                    wakeMin % 60);
            c.set(java.util.Calendar.SECOND, 0);
            c.set(java.util.Calendar.MILLISECOND, 0);
            long at = c.getTimeInMillis();
            if (at <= System.currentTimeMillis()) {
                at += 86400000L;
            }
            android.app.AlarmManager am =
                    (android.app.AlarmManager)
                            ctx.getSystemService(
                                    Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent i = new Intent(ctx,
                    MorningReceiver.class);
            i.setAction(ACTION_WX_FORECAST_TICK);
            android.app.PendingIntent pi =
                    android.app.PendingIntent.getBroadcast(
                            ctx, 7722, i,
                            android.app.PendingIntent
                                    .FLAG_UPDATE_CURRENT
                                    | android.app.PendingIntent
                                            .FLAG_IMMUTABLE);
            am.setAndAllowWhileIdle(
                    android.app.AlarmManager.RTC_WAKEUP,
                    at, pi);
            FileLog.i("Wx forecast alarm at "
                    + hhmm(wakeMin) + " src="
                    + wxMorningSourceName(ctx, places));
        } catch (Throwable ignored) {
        }
    }    /** v640: 傍晚巡检闹钟（18:30，每天）——只负责
     * 敲 NS 来挑提醒，自己不说话。
     * v1143: 退役——18:30 定点巡检改为心语引擎在
     * 晚间评估窗内按条件触发（sceneTick →
     * butlerCheck：有没了结的事 + 预算有余才托
     * 生成），本方法只负责把存量闹钟取消干净，
     * 不再排期（各调用点保留调用、无害）。 */
    public static void scheduleNudge(Context ctx) {
        try {
            android.app.AlarmManager am =
                    (android.app.AlarmManager)
                            ctx.getSystemService(
                                    Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent i = new Intent(ctx,
                    MorningReceiver.class);
            i.setAction(ACTION_BUTLER_CHECK);
            android.app.PendingIntent pi =
                    android.app.PendingIntent.getBroadcast(
                            ctx, 7718, i,
                            android.app.PendingIntent
                                    .FLAG_UPDATE_CURRENT
                                    | android.app.PendingIntent
                                            .FLAG_IMMUTABLE);
            am.cancel(pi);
        } catch (Throwable ignored) {
        }
    }

    /** 巡检门槛：AI 开着、心语总闸开着、记忆里真
     * 有没了结的事——才值得敲 NS 问一句。
     * v1143: 本方法即心语引擎的「傍晚巡检」场景
     * （原主动提醒巡检）——触发改由 sceneTick 在
     * 晚间评估窗内调用（18:30 定时闹钟已退役）：
     * 每日一次（patrolDate 账）、共享每日预算、
     * 闸 = aiEnabled + aiTodayLine（心语总闸，
     * aiNudge 已并入）。 */
    void butlerCheck(Context ctx) {
        try {
            android.content.SharedPreferences features =
                    ctx.getSharedPreferences(
                            "flymebobo_features",
                            Context.MODE_PRIVATE);
            if (!features.getBoolean("aiEnabled", true)
                    || !features.getBoolean("aiTodayLine",
                            true)) {
                return;
            }
            SharedPreferences places =
                    ctx.getSharedPreferences(
                            "flymebobo_places",
                            Context.MODE_PRIVATE);
            String today = dateOfMs(
                    System.currentTimeMillis());
            if (today.equals(places.getString(
                    "patrolDate", ""))) {
                return;
            }
            if (XinyuEnh.inQuietHours(ctx)) {
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=patrol why=quiet-hours");
                return;
            }
            if (XinyuEnh.isTopicSilent(ctx,
                    XinyuEnh.topicOf("patrol"))) {
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=patrol why=topic-silent");
                return;
            }
            org.json.JSONObject mem = AiMemory.load(ctx);
            if (AiMemory.count(mem, "pending") == 0) {
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=patrol why=no-matter");
                return;
            }
            ctx.sendBroadcast(new Intent(ACTION_NUDGE_PREP));
            FileLog.i("Xinyu prep scene=patrol basis"
                    + " pending="
                    + AiMemory.count(mem, "pending"));
        } catch (Throwable ignored) {
        }
    }

    /** v1246: 待办账有变 → 通知面板进程立即重刷
     * 展示位（面板开着当场换，不等下次开面板）。
     * 发往 SystemUI（XposedEntry 侧接）。 */
    public static void notifyTodoChanged(Context ctx) {
        try {
            Intent i = new Intent(ACTION_TODO_CHANGED);
            i.setPackage("com.android.systemui");
            ctx.sendBroadcast(i);
        } catch (Throwable ignored) {
        }
    }

    /** v1367: 推荐卡队变了 → 通知面板进程立即重刷
     * 展示位（面板开着当场换，不等下次开面板）。
     * 发往 SystemUI（XposedEntry 侧接）。调用方是
     * RecoCard（队变四处：offer/remove/setSparesById/
     * swapMainById），notify 排在镜像写任务之后，
     * 面板重读到的是落盘后的新队（见 RecoCard.
     * notifyPanelChanged）。 */
    public static void notifyRecoChanged(Context ctx) {
        try {
            Intent i = new Intent(ACTION_RECO_CHANGED);
            i.setPackage("com.android.systemui");
            ctx.sendBroadcast(i);
        } catch (Throwable ignored) {
        }
    }

    /** v1232: 测试现生成入口（NS 动态接收器
     * 转交，跨 uid 可达）。v1253：早报线已摘除，
     * digestLane 为 false 时直接 return；为 true
     * 时只跑昨日线，任何一步抛错都兜底发空卡
     * DIGEST_REPORT 回反馈，不许无限生成中。 */
    public static void testGen(Context ctx,
            boolean digestLane) {
        if (!digestLane) {
            return;
        }
        MorningReceiver r = new MorningReceiver();
        try {
            r.digestFire(ctx, true);
        } catch (Throwable t) {
            FileLog.i("Morning test gen fail digest="
                    + digestLane + " " + t);
            try {
                // v1262: 失败只带 digestFail 标记、不
                // 带 digestText——失败文案绝不能当成
                // 回顾写进 yesterday_speak.txt。
                Intent rep = new Intent(
                        ACTION_DIGEST_REPORT);
                rep.putExtra("digestTest", true);
                rep.putExtra("digestFail", true);
                ctx.sendBroadcast(rep);
            } catch (Throwable ignored) {
            }
        }
    }



    /** v1246 wei 定：昨日回顾取消、周回顾只留 App
     * 内——昨日线改作记忆/待办维护线：记忆本更新 +
     * 待办 AI 摘取 + 周回顾（仅周一，App 内看、面
     * 板不落卡），全走昨日流水素材，与早报线互不
     * 拖累。digestOn/digestAi 开关行与昨日回顾测
     * 试行、搜索入口在设置页保留不动（本线不再读
     * 它们，维护不随开关停——停了待办 AI 确认链
     * 路就断了）。昨日回顾卡片不落、生成不跑。
     * v1262: 昨日回顾生成恢复（wei 2026-12-15 定，
     * 07:30 维护闹钟到点跑）——走原提示词
     * KEY_DIGEST、从昨日流水取数、AI 写成人话，
     * 落 yesterday_speak.txt 供首页周结卡读；恢复
     * 的只是生成＋落账，面板不落卡、不播报（硬约
     * 束，见 onDigestReport）。开关归属：昨日回
     * 顾生成本身走 digestOn（昨日回顾这功能开不
     * 开）与 digestAi（AI 写不写）两道门，都默认
     * 开；维护线（记忆更新＋待办 AI 摘取）照 v1246
     * 口径不随这两开关停。 */
    private void digestFire(Context ctx,
            boolean testGen) {
        try {
            android.content.SharedPreferences features =
                    ctx.getSharedPreferences(
                            "flymebobo_features",
                            Context.MODE_PRIVATE);
            // v1246 一次性销账：两条过期待办走正常
            // 销账留痕（跑过一次即落旗）。
            XinyuPeopleTodo.migrateStale1246(ctx);
            String blob = yesterdayBlob(ctx);
            samplePlace(ctx);
            Weekly wk = null;
            if (java.util.Calendar.getInstance().get(
                    java.util.Calendar.DAY_OF_WEEK)
                    == java.util.Calendar.MONDAY
                    && features.getBoolean("aiWeekly",
                            true)) {
                wk = buildWeekly(ctx);
            }
            String dateStr = new SimpleDateFormat(
                    "M月d日 E", Locale.CHINA)
                    .format(new java.util.Date());
            Intent report = new Intent(
                    ACTION_DIGEST_REPORT);
            report.putExtra("dateStr", dateStr);
            if (wk != null) {
                report.putExtra("weeklyHead", wk.head);
                report.putExtra("weeklyText", wk.text);
                report.putExtra("weeklyStats", wk.total
                        + "\u0001" + (wk.busiest == null
                                ? "" : wk.busiest)
                        + "\u0001" + (wk.topApps == null
                                ? "" : wk.topApps)
                        + "\u0001" + (wk.range == null
                                ? "" : wk.range));
            }
            boolean aiMaster = features.getBoolean(
                    "aiEnabled", true);
            boolean wantMem = aiMaster && blob != null
                    && features.getBoolean(
                            "aiMemory", true);
            boolean wantWeekly = aiMaster && wk != null;
            boolean wantTodo = aiMaster
                    && features.getBoolean(
                            "aiTodo", true);
            // v1262: 昨日回顾生成（AI 写成人话）——
            // 两道门：digestOn（昨日回顾功能本身）
            // 与 digestAi（AI 写），都默认开；没昨日
            // 流水（blob 空）不生成。维护线（记忆更
            // 新＋待办 AI 摘取）不走这两道门。
            boolean wantDigest = aiMaster && blob != null
                    && features.getBoolean(
                            "digestOn", true)
                    && features.getBoolean(
                            "digestAi", true);
            if (!wantMem && !wantWeekly
                    && !wantTodo && !wantDigest) {
                report.putExtra("digestTest", testGen);
                ctx.sendBroadcast(report);
                FileLog.i("Digest report sent (light)"
                        + " test=" + testGen);
                return;
            }
            final java.util.concurrent.CountDownLatch
                    latch = new java.util.concurrent
                            .CountDownLatch(1);
            android.content.BroadcastReceiver once =
                    new android.content
                            .BroadcastReceiver() {
                        @Override
                        public void onReceive(Context c,
                                Intent i) {
                            latch.countDown();
                        }
                    };
            try {
                android.content.IntentFilter f =
                        new android.content.IntentFilter(
                                ACTION_DIGEST_REPORT);
                try {
                    java.lang.reflect.Method m =
                            Context.class.getMethod(
                                    "registerReceiver",
                                    android.content
                                            .BroadcastReceiver
                                            .class,
                                    android.content
                                            .IntentFilter
                                            .class,
                                    Integer.TYPE);
                    m.invoke(ctx, once, f, 2);
                } catch (Throwable t) {
                    ctx.registerReceiver(once, f);
                }
            } catch (Throwable ignored) {
            }
            Intent prep = new Intent(ACTION_DIGEST_PREP);
            prep.putExtra("dateStr", dateStr);
            if (wk != null) {
                prep.putExtra("weeklyHead", wk.head);
                prep.putExtra("weeklyText", wk.text);
                prep.putExtra("weeklyBlob", wk.aiBlob);
                prep.putExtra("weeklyStats", wk.total
                        + "\u0001" + (wk.busiest == null
                                ? "" : wk.busiest)
                        + "\u0001" + (wk.topApps == null
                                ? "" : wk.topApps)
                        + "\u0001" + (wk.range == null
                                ? "" : wk.range));
            }
            prep.putExtra("wantWeekly", wantWeekly);
            prep.putExtra("wantMorningAi", false);
            prep.putExtra("wantMemory", wantMem);
            prep.putExtra("wantTodo", wantTodo);
            // v1262: 昨日回顾生成意愿与测试标记透传
            // 给 NS（NS 的 2.4 节生成 digestText 回
            // 报告；digestTest 供 SystemUI 侧测试行
            // 回成功/失败，不播回顾内容本身）。
            prep.putExtra("wantDigest", wantDigest);
            prep.putExtra("digestTest", testGen);
            if (blob != null) {
                prep.putExtra("aiBlob", blob);
            }
            prep.putExtra("yday", new SimpleDateFormat(
                    "yyyy-MM-dd", Locale.US)
                    .format(new java.util.Date(
                            System.currentTimeMillis()
                                    - 86400000L)));
            android.content.SharedPreferences places =
                    ctx.getSharedPreferences(
                            "flymebobo_places",
                            Context.MODE_PRIVATE);
            prep.putExtra("placeNow",
                    places.getString("placeNow", ""));
            prep.putExtra("homeText",
                    places.getString("homeText", ""));
            // v1246: 公司条目进早报/记忆素材（与工作判
            // 定同源：flymebobo_places 的 workText）。
            prep.putExtra("workText",
                    places.getString("workText", ""));
            ctx.sendBroadcast(prep);
            boolean got = false;
            try {
                got = latch.await(75,
                        java.util.concurrent.TimeUnit
                                .SECONDS);
            } catch (Throwable ignored) {
            }
            try {
                ctx.unregisterReceiver(once);
            } catch (Throwable ignored) {
            }
            if (got) {
                FileLog.i("Digest report via ai prep");
            } else {
                ctx.sendBroadcast(report);
                FileLog.i("Digest report sent"
                        + " (prep timeout)");
            }
        } catch (Throwable t) {
            FileLog.i("Digest fire fail " + t);
        }
    }


    private static String joinZh(
            java.util.List<String> xs) {
        StringBuilder sb = new StringBuilder();
        for (String x : xs) {
            if (sb.length() > 0) {
                sb.append("；");
            }
            sb.append(x);
        }
        return sb.toString();
    }


    /** v634: 昨日回顾的一份数据（本地统计产出）。 */
    /** v1246: 昨日流水素材（只给 AI 用）——昨日回顾
     * 取消后，记忆本更新 + 待办 AI 摘取仍需昨天的
     * 通知流水：读 journal-yday.txt，带码条目只计数
     * 不入文本，前 50 行拼成 blob；无流水返回 null。
     * 与旧 buildDigest 的 blob 段同口径，只是不再
     * 算统计、不再出卡。 */
    private String yesterdayBlob(Context ctx) {
        try {
            String yday = new SimpleDateFormat(
                    "yyyy-MM-dd", Locale.US)
                    .format(new java.util.Date(
                            System.currentTimeMillis()
                                    - 86400000L));
            String jPath = SettingsStore.DIR_PUBLIC
                    + "/journal-" + yday + ".txt";
            String jContent = SettingsStore.readTextRobust(jPath);
            if (jContent == null) {
                FileLog.i("Morning blob skip: journal missing");
                return null;
            }
            BufferedReader r = new BufferedReader(
                    new java.io.StringReader(jContent));
            StringBuilder blob = new StringBuilder();
            int blobLines = 0;
            String ln;
            while ((ln = r.readLine()) != null) {
                String[] parts = ln.split("\u0001", -1);
                if (parts.length < 6) {
                    continue;
                }
                if ("1".equals(parts[5])) {
                    continue;
                }
                if (blobLines < 50) {
                    blob.append(parts[2]).append("｜")
                            .append(parts[3]).append("｜")
                            .append(parts[4].length() > 80
                                    ? parts[4].substring(0, 80)
                                    : parts[4])
                            .append("\n");
                    blobLines++;
                }
            }
            r.close();
            if (blobLines == 0) {
                FileLog.i("Morning blob ok n=0");
                return null;
            }
            FileLog.i("Morning blob ok n=" + blobLines);
            return blob.toString();
        } catch (Throwable e) {
            FileLog.i("Morning blob fail " + e);
            return null;
        }
    }

    /** v971: 一次取数的命中结果——天气 + 显示名 +
     * 来源 + 实际坐标（早报要拿 label 落卡与快照）。 */
    private static class WeatherHit {
        String[] w;
        String label = "";
        String src = "";
        double lat;
        double lon;
    }

    /** v971: 天气取数兜底链（早报与今日卡共用）——
     * 逐腿试、每腿成败已在各腿内部落日志、同坐标不
     * 重复请求：
     * ① 现行目标（自动定位优先；定位不可用时
     *    weatherTarget 内部已退设置城市，即原口径）；
     * ② 上次成功坐标（历次取数成功落盘在 prefs 的
     *    lastLat/lastLon——注意 weather_live.txt 从
     *    来只存城市名+天气值+时间戳、没有坐标，所
     *    以缓存坐标存 prefs，与 lat:<城市> 同一本账）；
     * ③ 设置城市目标（cityLatLon 解析，腿内自报）；
     * ④ 缓存城市名（lastPlace / weather_live 首字
     *    段）对应的坐标。
     * 全腿失败返回 null，lastWeatherError 留最后
     * 一腿的原因。
     * v976: 每腿开跑/跳过都打 legN try/skip 行、全链
     * 失败时四腿结局在日志里看得全；腿③只准用设置
     * 城市（cityOf），且腿①已是城市兜底时直接复用
     * 其目标——v975 真机日志里同一坏串被 geocode
     * 两遍（腿①的 weatherTarget 一遍 + 腿③
     * cityTarget 又一遍）就是没复用的账；腿④的缓
     * 存名（多半是显示标签）先走归一化+内置表、
     * 再走完整解析，不再拿原串 exact 匹配碰运气。 */
    private WeatherHit fetchWeatherChain(Context ctx) {
        lastWeatherError = "unknown";
        java.util.HashSet<String> tried =
                new java.util.HashSet<>();
        // 腿①：现行目标。
        WeatherTarget t = weatherTarget(ctx);
        boolean cityResolved = !"auto".equals(t.src);
        if (t.ok) {
            FileLog.i("Weather chain leg1 try src="
                    + t.src + " label=" + t.label);
            tried.add(coordKey(t.lat, t.lon));
            String[] w = fetchByLatLon(ctx, t.lat, t.lon);
            if (w != null) {
                saveLastGood(ctx, t.lat, t.lon, t.label);
                return hit(w, t.label, t.src, t.lat, t.lon);
            }
        } else {
            lastWeatherError = "no target (city="
                    + cityOf(ctx)
                    + " coords unresolved) : "
                    + lastWeatherError;
            FileLog.i("Weather chain leg1 no target: "
                    + lastWeatherError);
        }
        // 腿②：上次成功坐标直拉 forecast。
        double[] last = lastGoodLatLon(ctx);
        if (last == null) {
            FileLog.i("Weather chain leg2 skip: no "
                    + "last-good coords");
        } else if (!tried.add(
                coordKey(last[0], last[1]))) {
            FileLog.i("Weather chain leg2 skip: coords "
                    + "already tried");
        } else {
            FileLog.i("Weather chain leg2 try last-good "
                    + "coords " + last[0] + "," + last[1]);
            String[] w = fetchByLatLon(ctx, last[0],
                    last[1]);
            if (w != null) {
                return hit(w, lastGoodPlace(ctx), "cache",
                        last[0], last[1]);
            }
        }
        // 腿③：设置城市目标（只准用设置城市；腿①已
        // 是城市兜底时复用其目标、不重复解析）。
        WeatherTarget c = cityResolved
                ? t : cityTarget(ctx);
        if (!c.ok) {
            FileLog.i("Weather chain leg3 skip: city "
                    + "unresolved : " + lastWeatherError);
        } else if (!tried.add(coordKey(c.lat, c.lon))) {
            FileLog.i("Weather chain leg3 skip: coords "
                    + "already tried city=" + c.label);
        } else {
            FileLog.i("Weather chain leg3 try city "
                    + c.label);
            String[] w = fetchByLatLon(ctx, c.lat, c.lon);
            if (w != null) {
                rememberPlace(ctx, c);
                saveLastGood(ctx, c.lat, c.lon, c.label);
                return hit(w, c.label, "city", c.lat,
                        c.lon);
            }
        }
        // 腿④：缓存城市名——先归一化本地解析（缓存/
        // 内置表），没命中且不是刚解析过的设置城市
        // 本人才走完整解析链。
        String cc = cachedCityName(ctx);
        if (cc == null || cc.isEmpty()) {
            FileLog.i("Weather chain leg4 skip: no "
                    + "cached city name");
        } else {
            FileLog.i("Weather chain leg4 try cached "
                    + "name=" + cc);
            double[] ll = cityCachedLatLon(ctx, cc);
            if (ll == null && !cc.equals(cityOf(ctx))) {
                ll = cityLatLon(ctx, cc);
            }
            if (ll == null) {
                FileLog.i("Weather chain leg4 fail: "
                        + "name unresolved name=" + cc
                        + " : " + lastWeatherError);
            } else if (!tried.add(
                    coordKey(ll[0], ll[1]))) {
                FileLog.i("Weather chain leg4 skip: "
                        + "coords already tried");
            } else {
                String[] w = fetchByLatLon(ctx, ll[0],
                        ll[1]);
                if (w != null) {
                    saveLastGood(ctx, ll[0], ll[1], cc);
                    return hit(w, cc, "citycache", ll[0],
                            ll[1]);
                }
            }
        }
        FileLog.i("Weather chain fail: "
                + lastWeatherError);
        return null;
    }

    private static WeatherHit hit(String[] w, String label,
            String src, double lat, double lon) {
        WeatherHit h = new WeatherHit();
        h.w = w;
        h.label = label == null ? "" : label;
        h.src = src;
        h.lat = lat;
        h.lon = lon;
        return h;
    }

    private static String coordKey(double lat, double lon) {
        return Math.round(lat * 1000.0) + ","
                + Math.round(lon * 1000.0);
    }

    /** v971: 取数成功就把坐标+地名落 prefs，供下次
     * auto/城市都拉不到时直拉 forecast（腿②）。 */
    private static void saveLastGood(Context ctx,
            double lat, double lon, String label) {
        try {
            prefs(ctx).edit()
                    .putLong("lastLat",
                            Double.doubleToLongBits(lat))
                    .putLong("lastLon",
                            Double.doubleToLongBits(lon))
                    .putString("lastGoodPlace",
                            label == null ? "" : label)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    private static double[] lastGoodLatLon(Context ctx) {
        try {
            SharedPreferences p = prefs(ctx);
            if (p.contains("lastLat")
                    && p.contains("lastLon")) {
                double lat = Double.longBitsToDouble(
                        p.getLong("lastLat", 0));
                double lon = Double.longBitsToDouble(
                        p.getLong("lastLon", 0));
                if ((lat != 0 || lon != 0)
                        && Math.abs(lat) <= 90
                        && Math.abs(lon) <= 180) {
                    return new double[]{lat, lon};
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String lastGoodPlace(Context ctx) {
        try {
            String s = prefs(ctx).getString(
                    "lastGoodPlace", "");
            if (s != null && !s.trim().isEmpty()) {
                return s.trim();
            }
        } catch (Throwable ignored) {
        }
        return placeOf(ctx);
    }

    /** v971: 缓存城市名——先 lastPlace，再退
     * weather_live.txt 首字段（上次成功落盘的城
     * 市名）。 */
    private static String cachedCityName(Context ctx) {
        try {
            String s = prefs(ctx).getString("lastPlace",
                    "");
            if (s != null && !s.trim().isEmpty()) {
                return s.trim();
            }
        } catch (Throwable ignored) {
        }
        try {
            String s = SettingsStore.readTextRobust(
                    SettingsStore.DIR_PUBLIC
                            + "/weather_live.txt");
            if (s != null) {
                String[] p = s.trim().split("\u0001", -1);
                if (p.length >= 1
                        && !p[0].trim().isEmpty()) {
                    return p[0].trim();
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** v735: 今日卡实时天气入口——NS 代拉时用，
     * 城市与经纬度缓存口径与早报完全一致。
     * v971: 改走 fetchWeatherChain 逐腿兜底。 */
    public static String[] fetchWeatherNow(Context ctx) {
        try {
            MorningReceiver self = new MorningReceiver();
            WeatherHit h = self.fetchWeatherChain(ctx);
            return h == null ? null : h.w;
        } catch (Throwable t) {
            lastWeatherError = "fetchWeatherNow : "
                    + describe(t);
            return null;
        }
    }

    /** v976: 城市名归一化级别——原串 → 市级（截到
     * 第一个「市」为止）→ 裸市名（去掉尾「市」）。
     * 例：「重庆市江北区」→ [重庆市江北区, 重庆市,
     * 重庆]；「重庆市」→ [重庆市, 重庆]；「重庆」
     * → [重庆]。解析链逐级尝试、任一级命中即用。 */
    private static java.util.List<String> cityNameLevels(
            String raw) {
        java.util.LinkedHashSet<String> set =
                new java.util.LinkedHashSet<>();
        if (raw != null) {
            String s = raw.trim();
            if (!s.isEmpty()) {
                set.add(s);
                int shi = s.indexOf('市');
                if (shi > 0 && shi < s.length() - 1) {
                    set.add(s.substring(0, shi + 1));
                }
                for (String n : new java.util.ArrayList<>(
                        set)) {
                    if (n.endsWith("市")
                            && n.length() > 2) {
                        set.add(n.substring(0,
                                n.length() - 1));
                    }
                }
            }
        }
        return new java.util.ArrayList<>(set);
    }

    /** prefs 里以往解析落盘的单名缓存坐标（lat:<名>
     * / lon:<名>），没有返回 null、不打日志（来源
     * 日志由调用方按 via 名补）。 */
    private static double[] prefsCachedLatLon(
            Context ctx, String name) {
        try {
            SharedPreferences p = prefs(ctx);
            if (p.contains("lat:" + name)
                    && p.contains("lon:" + name)) {
                double[] ll = new double[]{
                        Double.longBitsToDouble(
                                p.getLong("lat:" + name, 0)),
                        Double.longBitsToDouble(
                                p.getLong("lon:" + name, 0))};
                if (ll[0] != 0 || ll[1] != 0) {
                    return ll;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void cacheLatLon(Context ctx,
            String name, double[] ll) {
        try {
            prefs(ctx).edit()
                    .putLong("lat:" + name,
                            Double.doubleToLongBits(ll[0]))
                    .putLong("lon:" + name,
                            Double.doubleToLongBits(ll[1]))
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    /** v976: 内置坐标表——v845 的重庆兜底（wei 导
     * 出配置里的 lat/lon 29.56026, 106.55771）沿用，
     * 改按归一名比对：候选名与表内名相等或互相包
     * 含即命中（「重庆市」「重庆市江北区」剥级后
     * 的「重庆」都算）。 */
    private static final Object[][] BUILTIN_CITY = {
            {"重庆", 29.56026, 106.55771},
    };

    private static double[] builtinLatLon(String name) {
        if (name == null) {
            return null;
        }
        String n = name.trim();
        if (n.length() < 2) {
            return null;
        }
        for (Object[] row : BUILTIN_CITY) {
            String b = (String) row[0];
            if (n.equals(b) || n.contains(b)
                    || b.contains(n)) {
                return new double[]{
                        (Double) row[1], (Double) row[2]};
            }
        }
        return null;
    }

    /** v971: 城市名 → 已知坐标（只查本地），不走网
     * 络。兜底链最后一腿用。
     * v976: 改归一化逐级查——每一级先 prefs 缓存、
     * 再内置表（归一名比对）；原串 exact 匹配在
     * 「重庆市江北区」这类标签串上永远落空，就是
     * v975 日志里腿④全程沉默的原因。 */
    private static double[] cityCachedLatLon(
            Context ctx, String city) {
        for (String n : cityNameLevels(city)) {
            double[] ll = prefsCachedLatLon(ctx, n);
            if (ll != null) {
                FileLog.i("Weather city coords src="
                        + "cache city=" + city
                        + " via=" + n);
                return ll;
            }
            double[] b = builtinLatLon(n);
            if (b != null) {
                FileLog.i("Weather city coords src="
                        + "builtin city=" + city
                        + " via=" + n);
                return b;
            }
        }
        return null;
    }

    /** v976: Open-Meteo geocode 单名查询（容错版）
     * ——响应没有 results 字段 / results 为空 =
     * 「无匹配」回 null 并打 no match，不再把
     * JSONException("No value for results") 当整
     * 链死因（v975 真机死因实锤：「重庆市江北区」
     * 与「江北区」的响应根本没有 results 字段）。 */
    private static double[] geocodeLatLon(Context ctx,
            String name) {
        try {
            JSONObject g = new JSONObject(get(
                    "https://geocoding-api.open-meteo.com"
                            + "/v1/search?name="
                            + URLEncoder.encode(
                                    name, "UTF-8")
                            + "&count=1&language=zh"
                            + "&format=json"));
            org.json.JSONArray rs =
                    g.optJSONArray("results");
            if (rs == null || rs.length() == 0) {
                lastWeatherError = "geocode no match "
                        + "city=" + name;
                FileLog.i("Weather geocode no match "
                        + "city=" + name);
                return null;
            }
            JSONObject first = rs.getJSONObject(0);
            double lat = first.getDouble("latitude");
            double lon = first.getDouble("longitude");
            FileLog.i("Weather geocode ok city=" + name
                    + " -> " + lat + "," + lon);
            return new double[]{lat, lon};
        } catch (Throwable t) {
            lastWeatherError = "geocode city=" + name
                    + " : " + describe(t);
            FileLog.i("Weather geocode fail "
                    + lastWeatherError);
            return null;
        }
    }

    /** v976: Nominatim 按名解析（OpenStreetMap，
     * 免费无 Key）——「重庆市江北区」这类区县全名
     * Open-Meteo geocoding 查不到，Nominatim 能给
     * 区县级坐标。只借它做名字→坐标，天气数据仍
     * 走 Open-Meteo forecast 不变。命中坐标由调用
     * 方落 prefs 缓存，下次同名直吃缓存。 */
    private static double[] nominatimSearchLatLon(
            String name) {
        try {
            String url =
                    "https://nominatim.openstreetmap.org"
                            + "/search?format=json&limit=1"
                            + "&q=" + URLEncoder.encode(
                                    name, "UTF-8");
            HttpURLConnection c =
                    (HttpURLConnection) new URL(url)
                            .openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(10000);
            c.setRequestProperty("User-Agent",
                    "flymebobo/2.5.6 (morning weather)");
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(
                            c.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String ln;
            while ((ln = in.readLine()) != null) {
                sb.append(ln);
            }
            in.close();
            org.json.JSONArray arr =
                    new org.json.JSONArray(sb.toString());
            if (arr.length() == 0) {
                lastWeatherError = "nominatim no match "
                        + "name=" + name;
                FileLog.i("Weather nominatim no match "
                        + "name=" + name);
                return null;
            }
            JSONObject first = arr.getJSONObject(0);
            double lat = first.getDouble("lat");
            double lon = first.getDouble("lon");
            FileLog.i("Weather nominatim ok name=" + name
                    + " -> " + lat + "," + lon);
            return new double[]{lat, lon};
        } catch (Throwable t) {
            lastWeatherError = "nominatim name=" + name
                    + " : " + describe(t);
            FileLog.i("Weather nominatim fail "
                    + lastWeatherError);
            return null;
        }
    }

    /** v935: 城市名 → 经纬度，失败返回 null。
     * v976: 改逐级解析链（wei 定精度优先序）：归一
     * 化级别 = 原串 → 市级 → 裸市名；原串先 prefs
     * 缓存 → Nominatim 区县解析 → geocode（容
     * 错）；其余级别先缓存 → geocode；全级落空最
     * 后按归一名查内置表。每一级尝试都打日志，成
     * 功坐标落缓存（剥级命中的同时落原串名，下次
     * 原串直吃缓存）。 */
    // v1099: 放宽为包内可见——SevereWx 城市兜底
    // 解析坐标共用本方法（逻辑一字不动）。
    static double[] cityLatLon(Context ctx,
            String city) {
        java.util.List<String> names =
                cityNameLevels(city);
        for (int i = 0; i < names.size(); i++) {
            String n = names.get(i);
            double[] ll = prefsCachedLatLon(ctx, n);
            if (ll != null) {
                FileLog.i("Weather city coords src="
                        + "cache city=" + city
                        + " via=" + n);
                return ll;
            }
            if (i == 0) {
                ll = nominatimSearchLatLon(n);
                if (ll != null) {
                    cacheLatLon(ctx, city, ll);
                    return ll;
                }
            }
            ll = geocodeLatLon(ctx, n);
            if (ll != null) {
                cacheLatLon(ctx, n, ll);
                if (!n.equals(city)) {
                    cacheLatLon(ctx, city, ll);
                }
                return ll;
            }
        }
        for (String n : names) {
            double[] b = builtinLatLon(n);
            if (b != null) {
                FileLog.i("Weather city coords src="
                        + "builtin city=" + city
                        + " via=" + n);
                return b;
            }
        }
        lastWeatherError = "resolve city=" + city
                + " : all levels no match";
        FileLog.i("Weather resolve fail "
                + lastWeatherError);
        return null;
    }

    /** 拉天气：{状况, 最低, 最高, 降雨概率, AQI, 代码,
     * 当前温度(v735 加)}。 */
    private String[] fetchWeather(Context ctx, String city) {
        double[] ll = cityLatLon(ctx, city);
        if (ll == null) {
            return null;
        }
        return fetchByLatLon(ctx, ll[0], ll[1]);
    }

    /** v1150: 主设备代查天气成品（配置共享的数据
     * 服务口）：本机现查一份，连同日出日落/分钟
     * 级/预警附带段一并打包回从设备（从设备据此
     * 还原同一套静态素材口径）。失败回 null。 */
    static org.json.JSONObject serveWxProduct(
            Context ctx, double lat, double lon) {
        try {
            String[] w = new MorningReceiver()
                    .fetchByLatLon(ctx, lat, lon);
            if (w == null) {
                return null;
            }
            org.json.JSONObject o =
                    new org.json.JSONObject();
            org.json.JSONArray a =
                    new org.json.JSONArray();
            for (String s : w) {
                a.put(s == null ? "" : s);
            }
            o.put("arr", a);
            o.put("sr", lastWxSunriseMin);
            o.put("ss", lastWxSunsetMin);
            o.put("minutely", lastWxMinutely == null
                    ? "" : lastWxMinutely);
            o.put("alert", lastWxAlertText == null
                    ? "" : lastWxAlertText);
            o.put("at", System.currentTimeMillis());
            return o;
        } catch (Throwable t) {
            return null;
        }
    }

    /** v935: 按经纬度拉天气（自动定位与城市模式
     * 共用）。
     * v977: 接口选了「自定义」且地址非空时先走自
     * 定义接口（按响应形状认格式）；自定义任何失
     * 败都落日志后回退内置链，用户无感。
     * v1149: 内置链改按本机配置版图（wxFlavor）：
     * selfuse = 彩云 → 高德；release = 高德。两腿
     * 全失返回 null（上层逐腿/无数据不说话口径不
     * 变，绝不编数）。坐标解析链（哪组坐标）与本
     * 方法无关，仍由 fetchWeatherChain 逐腿决定。 */
    private String[] fetchByLatLon(Context ctx, double lat,
            double lon) {
        // v1156: 对账原料先清（防上一份的原码/冲
        // 突结论串到这一份非彩云成品上）。
        lastWxRtSkycon = "";
        lastWxConflict = "";
        lastWxServedBy = "";
        // v1150: 数据走主设备（从设备）——主设备成
        // 品优先，用户自定义接口仍优先于委托
        // （v977 口径不让）；成品带回的附带段与本
        // 机现查同口径落静态。
        if (!CfgShare.isServing()
                && !wxCustomReady(ctx)) {
            CfgShare.WxProduct wp = CfgShare.fetchWx(
                    ctx, lat, lon);
            if (wp != null && wp.arr != null) {
                lastWxSunriseMin = wp.sunrise;
                lastWxSunsetMin = wp.sunset;
                lastWxMinutely = wp.minutely == null
                        ? "" : wp.minutely;
                lastWxAlertText = wp.alert == null
                        ? "" : wp.alert;
                lastWxExtraAt =
                        System.currentTimeMillis();
                // v1265: 源标记按配置接口记（自用选
                // 项时记 selfuse，面板缓存按它匹配）。
                lastWeatherSrc = wxSource(ctx);
                lastWxServedBy = "primary";
                return wp.arr;
            }
        }
        // v980: 日出日落先清，成功解析才写（防旧值
        // 残留给下一份天气）。
        lastWxSunriseMin = -1;
        lastWxSunsetMin = -1;
        // v1149: 分钟级/预警素材同口径先清。
        lastWxMinutely = "";
        lastWxAlertText = "";
        if (wxCustomReady(ctx)) {
            String[] cw = fetchCustomWeather(ctx, lat,
                    lon);
            if (cw != null) {
                lastWeatherSrc = WX_SRC_CUSTOM;
                lastWxServedBy = "custom";
                // v1149: 自定义响应若是彩云形状，
                // parseCaiyun 已顺手落分钟级/预警
                // 素材——给它同口径的新鲜度时刻。
                lastWxExtraAt =
                        System.currentTimeMillis();
                return cw;
            }
        }
        // v1266: 显式选了自用（彩云）也走彩云优先
        // 腿（与内置链自用味同一条链；没 Key 时
        // fetchCaiyunWeather 自会失败、落到高德）。
        // v1267: 发布味去彩云——selfuse 分支只在自
        // 用味可达（版图与选源已在 wxFlavor /
        // wxSource 里双双锁死，这里再加一重常量
        // 守卫；发布味 selfuse 恒假，链只剩和风
        // →高德）。分支内只有拉丁日志串、无「彩
        // 云」中文，dex 层面不受影响。
        boolean selfuse = !FeatureFlags.RELEASE_FLAVOR
                && (WX_FLAVOR_SELFUSE.equals(
                        wxFlavor(ctx))
                || WX_SRC_SELFUSE.equals(wxSource(ctx)));
        if (selfuse) {
            // v1266: 双源对比开着——同时拉彩云和和
            // 风、按各取所长合并（见 fetchDual-
            // Merged）；关着走老链彩云优先、高德
            // 兜底，不变。
            if (WxDualFile.isDualOn(ctx)) {
                String[] merged = fetchDualMerged(ctx,
                        lat, lon);
                if (merged != null) {
                    return merged;
                }
            } else {
                String[] cw = fetchCaiyunWeather(ctx, lat,
                        lon);
                if (cw != null) {
                    // 源标记按配置接口记（见 v1149 注）；
                    // 实际命中源只进下面这行回执。
                    lastWeatherSrc = wxSource(ctx);
                    lastWxServedBy = "caiyun";
                    FileLog.i("Weather src=caiyun "
                            + "why=main lat=" + lat
                            + " lon=" + lon);
                    return cw;
                }
            }
            String[] aw = fetchAmapWeather(ctx, lat,
                    lon);
            if (aw != null) {
                lastWeatherSrc = wxSource(ctx);
                lastWxServedBy = "amap";
                lastWxRtSkycon = "";
                FileLog.i("Weather src=amap "
                        + "why=caiyun-fail:"
                        + lastCaiyunFail);
                return aw;
            }
            lastWeatherError = "chain lat=" + lat
                    + " lon=" + lon + " caiyun:"
                    + lastCaiyunFail + " amap:"
                    + lastAmapFail;
            FileLog.i("Weather chain-src fail "
                    + lastWeatherError);
            return null;
        }
        // v1266: 发布版——和风优先、高德兜底（和
        // 风失败/限额/无数据时自动落到高德，不硬
        // 失败、不循环重试）。
        String[] qw = fetchQWeatherWeather(ctx, lat,
                lon);
        if (qw != null) {
            lastWeatherSrc = wxSource(ctx);
            lastWxServedBy = "qweather";
            lastWxRtSkycon = "";
            FileLog.i("Weather src=qweather why=main "
                    + "lat=" + lat + " lon=" + lon);
            return qw;
        }
        String[] aw = fetchAmapWeather(ctx, lat, lon);
        if (aw != null) {
            lastWeatherSrc = wxSource(ctx);
            lastWxServedBy = "amap";
            lastWxRtSkycon = "";
            FileLog.i("Weather src=amap "
                    + "why=qweather-fail:"
                    + lastQweatherFail);
            return aw;
        }
        lastWeatherError = "chain lat=" + lat
                + " lon=" + lon + " qweather:"
                + lastQweatherFail + " amap:"
                + lastAmapFail;
        FileLog.i("Weather chain-src fail "
                + lastWeatherError);
        return null;
    }

    /** v1266: 自用双源对比取数——同时拉彩云和和
     * 风，各取所长：降雨（状况/代码/降水概率）
     * 听彩云，温度（高低温/实况温度）听和风，其
     * 余字段（AQI、日出日落、分钟级/预警素材）
     * 默认跟彩云。两路都成返回合并份
     * （lastWxServedBy="dual"）；只成一路用一
     * 路 whole；都不成回 null（上层落高德）。
     * 正式版无彩云 Key 时彩云腿秒败（no-key，
     * 不发请求），自然退化成和风 whole——与交
     * 付说明的诚实局限同口径。 */
    private String[] fetchDualMerged(Context ctx,
            double lat, double lon) {
        // 日出日落先记下彩云那份：和风 3d 也带日
        // 出日落，合并时其余字段默认跟彩云。
        String[] cw = fetchCaiyunWeather(ctx, lat, lon);
        int sr = lastWxSunriseMin;
        int ss = lastWxSunsetMin;
        String[] qw = fetchQWeatherWeather(ctx, lat,
                lon);
        if (cw != null && qw != null) {
            lastWxSunriseMin = sr;
            lastWxSunsetMin = ss;
            lastWeatherSrc = wxSource(ctx);
            lastWxServedBy = "dual";
            FileLog.i("Weather src=dual why=merge "
                    + "caiyun-cond=" + cw[0]
                    + " qweather-temp=" + qw[6]);
            return new String[]{cw[0], qw[1], qw[2],
                    cw[3], cw[4], cw[5], qw[6]};
        }
        if (cw != null) {
            lastWeatherSrc = wxSource(ctx);
            lastWxServedBy = "caiyun";
            FileLog.i("Weather src=caiyun "
                    + "why=dual-partial qweather-fail:"
                    + lastQweatherFail);
            return cw;
        }
        if (qw != null) {
            lastWeatherSrc = wxSource(ctx);
            lastWxServedBy = "qweather";
            lastWxRtSkycon = "";
            FileLog.i("Weather src=qweather "
                    + "why=dual-partial caiyun-fail:"
                    + lastCaiyunFail);
            return qw;
        }
        return null;
    }

    /** v1149: 彩云综合接口地址（v2.6 /weather 一
     * 次回 realtime/minutely/hourly/daily/alert
     * 五段）。坐标口径：彩云按经纬度直查、喂
     * WGS-84 原始坐标（GPS 系，与旧自用补丁的
     * {lon},{lat} 替换同口径；高德腿的 GCJ-02
     * 转换只在高德侧做，两边不串）。Key 只拼进
     * 请求串、绝不进日志（get() 的异常 message
     * 只有「HTTP 码 @ 域名」，不带路径与参数）。 */
    static String caiyunUrl(String key, double lat,
            double lon) {
        return "https://api.caiyunapp.com/v2.6/"
                + key + "/" + lon + "," + lat
                + "/weather?lang=zh_CN"
                + "&unit=metric:v2&alert=true";
    }

    /** v1149: 彩云取数（主链第一腿）→ 与历史完全
     * 相同的内部结果数组（parseCaiyun 共用）；顺
     * 手把分钟级原句/预警标题/日出日落经 parse-
     * Caiyun 落进静态素材。失败回 null 并记
     * lastCaiyunFail（脱敏：只留状态词/异常类名/
     * HTTP 码@域名）。 */
    private String[] fetchCaiyunWeather(Context ctx,
            double lat, double lon) {
        String key = caiyunKey(ctx);
        if (key.isEmpty()) {
            lastCaiyunFail = "no-key";
            return null;
        }
        String body;
        try {
            body = get(caiyunUrl(key, lat, lon));
        } catch (Throwable t) {
            lastCaiyunFail = customFailReason(t);
            FileLog.i("Weather caiyun fail: "
                    + lastCaiyunFail);
            return null;
        }
        try {
            JSONObject root = new JSONObject(body);
            if (root.has("status")
                    && !"ok".equals(root.optString(
                            "status", ""))) {
                lastCaiyunFail = "status="
                        + root.optString("status", "");
                FileLog.i("Weather caiyun fail: "
                        + lastCaiyunFail);
                return null;
            }
            lastWxConflict = "";
            String[] w = parseCaiyun(root);
            if (w == null) {
                lastCaiyunFail = "parse";
                FileLog.i("Weather caiyun fail: "
                        + "parse");
                return null;
            }
            // v1156: 实况/按日交叉核对（wei 实证案：
            // 彩云实况格点漏报雨——realtime=CLOUDY、
            // 本地降水强度 0，但同源 daily 今日段
            // LIGHT_RAIN、雷达最近雨区 3.16km/强度
            // 1.57，地面实际在下雨）。规则只许真实
            // 字段触发，三条全立才核对：① realtime
            // 现况非降水类；② 同响应 daily 今日段
            // 报降水；③ realtime precipitation 带
            // 最近雨区（距离有数且强度 >0）。触发
            // 后顶栏现况改拿第二源（高德 lives）核
            // 对定文案：高德报降水才换文案+代码，
            // 高德也报非降水则维持彩云文案。温度/
            // AQI 仍用彩云本份，不猜雨、不编数。
            try {
                int rtCode = Integer.parseInt(w[5]);
                int dCode = skyconCode(
                        lastWxDailySkycon);
                if (!wxCodeIsPrecip(rtCode)
                        && wxCodeIsPrecip(dCode)
                        && lastWxNearRainKm >= 0
                        && lastWxNearRainInt > 0) {
                    String[] aw = fetchAmapWeather(ctx,
                            lat, lon);
                    String amapText = aw == null
                            ? "fail" : aw[0];
                    lastWxConflict =
                            "caiyun-daily-rain vs "
                            + "realtime-cloudy, amap="
                            + amapText;
                    if (aw != null && wxCodeIsPrecip(
                            Integer.parseInt(aw[5]))) {
                        w[0] = aw[0];
                        w[5] = aw[5];
                    }
                    FileLog.i("WxNow conflict="
                            + lastWxConflict
                            + " daily="
                            + lastWxDailySkycon
                            + " nearKm="
                            + lastWxNearRainKm
                            + " nearInt="
                            + lastWxNearRainInt
                            + " localInt="
                            + lastWxLocalPrecip
                            + " final=" + w[0]);
                }
            } catch (Throwable ignored) {
            }
            lastWxExtraAt =
                    System.currentTimeMillis();
            FileLog.i("Weather caiyun ok lat=" + lat
                    + " lon=" + lon + " cond=" + w[0]);
            return w;
        } catch (Throwable t) {
            lastCaiyunFail = customFailReason(t);
            FileLog.i("Weather caiyun fail: "
                    + lastCaiyunFail);
            return null;
        }
    }

    /** v1266: 和风 v7 接口地址（location 是「经
     * 度,纬度」，与彩云 {lon},{lat} 同口径；Key
     * 只拼进请求串、绝不进日志）。 */
    static String qweatherUrl(String host, String key,
            double lat, double lon, String path) {
        return "https://" + host + path
                + "?location=" + lon + "," + lat
                + "&key=" + key;
    }

    /** v1266: 和风图标码（v7）→ 内部天气代码（与
     * skyconCode/amapWxCode 同一张表，见
     * wxBgStateOf）。码认不出时按状况文字走
     * amapWxCode 的包含口径。 */
    static int qweatherWxCode(String icon, String text) {
        if (icon != null && !icon.isEmpty()) {
            try {
                int n = Integer.parseInt(icon.trim());
                switch (n) {
                    case 100: case 150: return 0;
                    case 101: case 151: return 2;
                    case 102: case 152: case 103:
                    case 153: return 1;
                    case 104: return 3;
                    case 300: case 305: case 314:
                    case 350: case 399: return 61;
                    case 309: return 51;
                    case 301: case 306: case 315:
                    case 351: return 63;
                    case 307: case 316: return 65;
                    case 308: case 310: case 311:
                    case 312: case 317: case 318:
                        return 82;
                    case 313: case 404: case 405:
                    case 406: return 100;
                    case 302: case 303: return 95;
                    case 304: return 96;
                    case 400: case 407: case 499:
                        return 71;
                    case 401: case 408: return 73;
                    case 402: case 403: case 409:
                    case 410: return 75;
                    case 500: case 501: case 509:
                    case 510: case 514: case 515:
                        return 45;
                    case 502: case 503: case 504:
                    case 507: case 508: case 511:
                    case 512: case 513: return 3;
                    default: break;
                }
            } catch (Throwable ignored) {
            }
        }
        return amapWxCode(text);
    }

    /** v1266: 和风取数（发布版主源）——v7 now 实
     * 况 + 3d 按日预报（今日高低温/日出日落）。
     * 返回与 parseCaiyun/高德腿相同的内部结果数
     * 组：[状况, 最低温, 最高温, 降水概率, AQI,
     * 内部代码, 实况温度]；和风 3d 不给降水概率、
     * AQI 另在空气质量接口——对应位给 -1（与高
     * 德「拿不到」同口径，不编数）。now 与 3d
     * 任一不成整腿失败（上层落高德兜底）；失败
     * 回 null 并记 lastQweatherFail（脱敏同彩
     * 云）；限额/失败不重试。 */
    private String[] fetchQWeatherWeather(Context ctx,
            double lat, double lon) {
        String key = qweatherKey(ctx);
        String host = qweatherHost(ctx);
        if (key.isEmpty() || host.isEmpty()) {
            lastQweatherFail = "no-key";
            return null;
        }
        try {
            String nowBody = get(qweatherUrl(host, key,
                    lat, lon, "/v7/weather/now"));
            JSONObject nowRoot = new JSONObject(nowBody);
            if (!"200".equals(nowRoot.optString("code",
                    ""))) {
                lastQweatherFail = "status="
                        + nowRoot.optString("code", "");
                FileLog.i("Weather qweather fail: "
                        + lastQweatherFail);
                return null;
            }
            JSONObject now = nowRoot.optJSONObject(
                    "now");
            if (now == null) {
                lastQweatherFail = "shape";
                FileLog.i("Weather qweather fail: "
                        + lastQweatherFail);
                return null;
            }
            String body3d = get(qweatherUrl(host, key,
                    lat, lon, "/v7/weather/3d"));
            JSONObject root3d = new JSONObject(body3d);
            if (!"200".equals(root3d.optString("code",
                    ""))) {
                lastQweatherFail = "status="
                        + root3d.optString("code", "");
                FileLog.i("Weather qweather fail: "
                        + lastQweatherFail);
                return null;
            }
            org.json.JSONArray daily = root3d
                    .optJSONArray("daily");
            if (daily == null || daily.length() < 1
                    || daily.optJSONObject(0) == null) {
                lastQweatherFail = "shape";
                FileLog.i("Weather qweather fail: "
                        + lastQweatherFail);
                return null;
            }
            JSONObject d0 = daily.optJSONObject(0);
            double tmin = d0.optDouble("tempMin",
                    Double.NaN);
            double tmax = d0.optDouble("tempMax",
                    Double.NaN);
            double cur = now.optDouble("temp",
                    Double.NaN);
            String text = now.optString("text", "");
            String icon = now.optString("icon", "");
            if (text.isEmpty()
                    || Double.isNaN(tmin)
                    || Double.isNaN(tmax)) {
                lastQweatherFail = "shape";
                FileLog.i("Weather qweather fail: "
                        + lastQweatherFail);
                return null;
            }
            // v980: 日出日落（和风 3d 今日段
            // "HH:MM"，与彩云同口径落静态）。
            try {
                int sr = isoToMinutes(d0.optString(
                        "sunrise", ""));
                int ss = isoToMinutes(d0.optString(
                        "sunset", ""));
                if (sr >= 0) {
                    lastWxSunriseMin = sr;
                }
                if (ss >= 0) {
                    lastWxSunsetMin = ss;
                }
            } catch (Throwable ignored) {
            }
            double curUse = Double.isNaN(cur)
                    ? tmax : cur;
            FileLog.i("Weather qweather ok cond="
                    + text + " temp=" + curUse);
            return new String[]{text,
                    String.valueOf(Math.round(tmin)),
                    String.valueOf(Math.round(tmax)),
                    String.valueOf(-1),
                    String.valueOf(-1),
                    String.valueOf(qweatherWxCode(icon,
                            text)),
                    String.valueOf(Math.round(curUse))};
        } catch (Throwable t) {
            lastQweatherFail = customFailReason(t);
            FileLog.i("Weather qweather fail: "
                    + lastQweatherFail);
            return null;
        }
    }

    /** v1266: 和风 3d 按日对（今/明两天）——与
     * fetchDailyPair 的彩云/高德腿同口径的
     * double[7]：[今日代码, 今日最高温, 今日降
     * 水概率, 明日代码, 明日最高温, 明日最低温,
     * 明日降水概率]。和风 3d 不给降水概率，两位
     * 给 -1（拿不到，不编数）。失败回 null。 */
    static double[] fetchQWeatherDailyPair(
            Context ctx, double lat, double lon) {
        String key = qweatherKey(ctx);
        String host = qweatherHost(ctx);
        if (key.isEmpty() || host.isEmpty()) {
            return null;
        }
        try {
            String body = get(qweatherUrl(host, key,
                    lat, lon, "/v7/weather/3d"));
            JSONObject root = new JSONObject(body);
            if (!"200".equals(root.optString("code",
                    ""))) {
                return null;
            }
            org.json.JSONArray daily = root
                    .optJSONArray("daily");
            if (daily == null || daily.length() < 2
                    || daily.optJSONObject(0) == null
                    || daily.optJSONObject(1) == null) {
                return null;
            }
            JSONObject d0 = daily.optJSONObject(0);
            JSONObject d1 = daily.optJSONObject(1);
            double[] out = new double[7];
            out[0] = qweatherWxCode(
                    d0.optString("iconDay", ""),
                    d0.optString("textDay", ""));
            out[1] = d0.optDouble("tempMax",
                    Double.NaN);
            out[2] = -1;
            out[3] = qweatherWxCode(
                    d1.optString("iconDay", ""),
                    d1.optString("textDay", ""));
            out[4] = d1.optDouble("tempMax",
                    Double.NaN);
            out[5] = d1.optDouble("tempMin",
                    Double.NaN);
            out[6] = -1;
            if (Double.isNaN(out[1])
                    || Double.isNaN(out[4])
                    || Double.isNaN(out[5])) {
                return null;
            }
            FileLog.i("Weather src=qweather "
                    + "why=daily-pair");
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1149: 高德取数（兜底；v1266 起不再是
     * release 主源，主源换成和风）——
     * v3 weatherInfo：base=实况、all=按日预报。
     * 城市编码经 regeo 由坐标反查（先 WGS-84→
     * GCJ-02，高德坐标系口径），按 2 位小数坐标
     * 格缓存进 prefs 省调用。高德无降水概率/无
     * AQI/无日出日落：对应位给 -1（与历史「拿不
     * 到」同口径，消费方自有降级）。失败回 null
     * 并记 lastAmapFail（脱敏同彩云）。 */
    private String[] fetchAmapWeather(Context ctx,
            double lat, double lon) {
        String key = amapKey(ctx);
        if (key == null || key.isEmpty()) {
            lastAmapFail = "no-key";
            // v1269: 这条原来静默（2026-12-15 日志
            // 里 17 次 amap=fail、一次 "Weather amap
            // fail" 都没有，就是死在这）——自报，
            // 种子被旧标记拦下时种子侧另记一行。
            FileLog.i("Weather amap fail: "
                    + lastAmapFail);
            return null;
        }
        try {
            String adcode = amapAdcode(ctx, key, lat,
                    lon);
            if (adcode == null) {
                // lastAmapFail 已由 amapAdcode 记。
                return null;
            }
            String liveBody = get(
                    "https://restapi.amap.com/v3/"
                            + "weather/weatherInfo?key="
                            + URLEncoder.encode(key,
                                    "UTF-8")
                            + "&city=" + adcode
                            + "&extensions=base");
            JSONObject lj = new JSONObject(liveBody);
            if (!"1".equals(lj.optString("status",
                    ""))) {
                lastAmapFail = "live-status";
                FileLog.i("Weather amap fail: "
                        + lastAmapFail);
                return null;
            }
            org.json.JSONArray lives =
                    lj.optJSONArray("lives");
            if (lives == null || lives.length() == 0
                    || lives.optJSONObject(0)
                            == null) {
                lastAmapFail = "live-empty";
                FileLog.i("Weather amap fail: "
                        + lastAmapFail);
                return null;
            }
            JSONObject l0 = lives.optJSONObject(0);
            String cond = l0.optString("weather",
                    "");
            double cur = l0.optDouble("temperature",
                    Double.NaN);
            org.json.JSONArray casts =
                    amapForecastCasts(ctx, key, adcode);
            if (casts == null || casts.length() == 0
                    || casts.optJSONObject(0)
                            == null) {
                // lastAmapFail 已由 casts 侧记。
                return null;
            }
            JSONObject c0 = casts.optJSONObject(0);
            double tmax = c0.optDouble("daytemp",
                    Double.NaN);
            double tmin = c0.optDouble("nighttemp",
                    Double.NaN);
            if (cond.isEmpty()) {
                cond = c0.optString("dayweather",
                        "");
            }
            if (cond.isEmpty()
                    || Double.isNaN(tmin)
                    || Double.isNaN(tmax)) {
                lastAmapFail = "shape";
                FileLog.i("Weather amap fail: "
                        + lastAmapFail);
                return null;
            }
            double curUse = Double.isNaN(cur)
                    ? tmax : cur;
            FileLog.i("Weather amap ok adcode="
                    + adcode + " cond=" + cond);
            return new String[]{cond,
                    String.valueOf(Math.round(tmin)),
                    String.valueOf(Math.round(tmax)),
                    String.valueOf(-1),
                    String.valueOf(-1),
                    String.valueOf(amapWxCode(cond)),
                    String.valueOf(Math.round(curUse))};
        } catch (Throwable t) {
            lastAmapFail = customFailReason(t);
            FileLog.i("Weather amap fail: "
                    + lastAmapFail);
            return null;
        }
    }

    /** v1149: 高德按日预报 casts 数组（fetchAmap-
     * Weather 与 fetchDailyPair 共用）；失败回
     * null 并记 lastAmapFail。 */
    private static org.json.JSONArray
            amapForecastCasts(Context ctx, String key,
                    String adcode) {
        try {
            String body = get(
                    "https://restapi.amap.com/v3/"
                            + "weather/weatherInfo?key="
                            + URLEncoder.encode(key,
                                    "UTF-8")
                            + "&city=" + adcode
                            + "&extensions=all");
            JSONObject fj = new JSONObject(body);
            if (!"1".equals(fj.optString("status",
                    ""))) {
                lastAmapFail = "cast-status";
                FileLog.i("Weather amap fail: "
                        + lastAmapFail);
                return null;
            }
            org.json.JSONArray forecasts =
                    fj.optJSONArray("forecasts");
            if (forecasts == null
                    || forecasts.length() == 0
                    || forecasts.optJSONObject(0)
                            == null) {
                lastAmapFail = "cast-empty";
                FileLog.i("Weather amap fail: "
                        + lastAmapFail);
                return null;
            }
            return forecasts.optJSONObject(0)
                    .optJSONArray("casts");
        } catch (Throwable t) {
            lastAmapFail = customFailReason(t);
            FileLog.i("Weather amap fail: "
                    + lastAmapFail);
            return null;
        }
    }

    /** v1149: 坐标 → 高德城市编码（regeo；坐标
     * 先转 GCJ-02）。2 位小数坐标格缓存（家/公司
     * 两地反复拉不重复查）；编码须 6 位数字才认
     * （异常形态如空数组串一律判失败）。 */
    private static String amapAdcode(Context ctx,
            String key, double lat, double lon) {
        String ck = Math.round(lat * 100.0) + ","
                + Math.round(lon * 100.0);
        try {
            SharedPreferences p = prefs(ctx);
            if (ck.equals(p.getString(
                    "wxAmapAdcodeKey", ""))) {
                String a = p.getString("wxAmapAdcode",
                        "");
                if (a != null && !a.isEmpty()) {
                    return a;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            double[] g = wgs84ToGcj02(lat, lon);
            String body = get(
                    "https://restapi.amap.com/v3/"
                            + "geocode/regeo?key="
                            + URLEncoder.encode(key,
                                    "UTF-8")
                            + "&location=" + g[1]
                            + "," + g[0]);
            JSONObject root = new JSONObject(body);
            if (!"1".equals(root.optString("status",
                    ""))) {
                lastAmapFail = "regeo-status";
                FileLog.i("Weather amap fail: "
                        + lastAmapFail);
                return null;
            }
            JSONObject rg =
                    root.optJSONObject("regeocode");
            JSONObject ac = rg == null ? null
                    : rg.optJSONObject(
                            "addressComponent");
            String ad = ac == null ? ""
                    : ac.optString("adcode", "");
            if (ad == null || !ad.matches("\\d{6}")) {
                lastAmapFail = "regeo-shape";
                FileLog.i("Weather amap fail: "
                        + lastAmapFail);
                return null;
            }
            try {
                prefs(ctx).edit()
                        .putString("wxAmapAdcode", ad)
                        .putString("wxAmapAdcodeKey",
                                ck)
                        .apply();
            } catch (Throwable ignored) {
            }
            return ad;
        } catch (Throwable t) {
            lastAmapFail = customFailReason(t);
            FileLog.i("Weather amap fail: "
                    + lastAmapFail);
            return null;
        }
    }

    /** v1149: 高德天气文字 → 内部天气代码（与
     * skyconCode 同表口径，供 rainLikely/早报雾判
     * 断/信息卡背景消费）。复合文案（晴转多云）
     * 取「转」前主段；包含匹配按量级从重到轻排，
     * 防「暴雨」被「雨」先截。 */
    private static int amapWxCode(String w) {
        if (w == null || w.isEmpty()) {
            return 2;
        }
        String s = w;
        int ti = s.indexOf('转');
        if (ti > 0) {
            s = s.substring(0, ti);
        }
        if (s.contains("冰雹")) {
            return 96;
        }
        if (s.contains("雷阵雨")) {
            return 95;
        }
        if (s.contains("雨夹雪")) {
            return 100;
        }
        if (s.contains("暴雨")) {
            return 82;
        }
        if (s.contains("大雨")) {
            return 65;
        }
        if (s.contains("中雨")) {
            return 63;
        }
        if (s.contains("小雨") || s.contains("阵雨")
                || s.contains("毛毛雨")
                || s.contains("雨")) {
            return 61;
        }
        if (s.contains("暴雪") || s.contains("大雪")) {
            return 75;
        }
        if (s.contains("中雪")) {
            return 73;
        }
        if (s.contains("小雪") || s.contains("阵雪")
                || s.contains("雪")) {
            return 71;
        }
        if (s.contains("雾")) {
            return 45;
        }
        if (s.contains("霾") || s.contains("阴")) {
            return 3;
        }
        if (s.contains("多云")) {
            return 2;
        }
        if (s.contains("晴")) {
            return 0;
        }
        return 2;
    }

    /** v977: 自定义接口取数——用户粘贴的完整地址
     * 里 {lat}/{lon} 按当前坐标替换（顺序用户自己
     * 在地址里排，彩云就是经度在前写 {lon},{lat}）。
     * 响应按形状认格式：含 result.realtime 按彩云
     * 解析；含 current/current_weather/daily 按
     * Open-Meteo 解析；两种都不像判失败。任何失
     * 败返回 null，上层回退内置 Open-Meteo。地址
     * 本串绝不进日志：失败原因只留异常类名与
     * get() 自产的「HTTP 码 @ 域名」（不含路径与
     * 参数，天然不带 Token）。 */
    private String[] fetchCustomWeather(Context ctx,
            double lat, double lon) {
        String tpl = wxApiUrl(ctx);
        if (tpl == null || tpl.isEmpty()) {
            return null;
        }
        String url = tpl.replace("{lat}",
                String.valueOf(lat)).replace("{lon}",
                String.valueOf(lon));
        String body;
        try {
            body = get(url);
        } catch (Throwable t) {
            String why = customFailReason(t);
            lastWeatherError = "custom fetch : " + why;
            FileLog.i("Weather custom fail: " + why);
            return null;
        }
        try {
            JSONObject root = new JSONObject(body);
            JSONObject result =
                    root.optJSONObject("result");
            if (result != null
                    && result.optJSONObject("realtime")
                            != null) {
                if (root.has("status")
                        && !"ok".equals(root.optString(
                                "status", ""))) {
                    lastWeatherError =
                            "custom caiyun status="
                                    + root.optString(
                                            "status", "");
                    FileLog.i("Weather custom fail: "
                            + lastWeatherError);
                    return null;
                }
                String[] w = parseCaiyun(root);
                if (w != null) {
                    FileLog.i("Weather custom ok "
                            + "fmt=caiyun lat=" + lat
                            + " lon=" + lon + " cond="
                            + w[0]);
                    return w;
                }
                lastWeatherError =
                        "custom caiyun parse fail";
                FileLog.i("Weather custom fail: "
                        + "caiyun shape parse fail");
                return null;
            }
            if (root.has("current")
                    || root.has("current_weather")
                    || root.has("daily")) {
                String[] w = parseOpenMeteoJson(root);
                if (w != null) {
                    FileLog.i("Weather custom ok "
                            + "fmt=openmeteo lat=" + lat
                            + " lon=" + lon + " cond="
                            + w[0]);
                    return w;
                }
                lastWeatherError =
                        "custom openmeteo parse fail";
                FileLog.i("Weather custom fail: "
                        + "openmeteo shape parse fail");
                return null;
            }
            lastWeatherError =
                    "custom unrecognized shape";
            FileLog.i("Weather custom fail: "
                    + "unrecognized response shape");
            return null;
        } catch (Throwable t) {
            String why = customFailReason(t);
            lastWeatherError = "custom parse : " + why;
            FileLog.i("Weather custom fail: " + why);
            return null;
        }
    }

    /** v977: 自定义接口失败原因的脱敏一句话——只
     * 留异常类名；message 仅当是 get() 自产的
     * 「HTTP <码> @ <域名>」时才带（那种 message
     * 结构上不含路径/参数/Token），其余 message 一
     * 律丢弃（MalformedURLException 之类会把完整
     * 地址写进 message，绝不能落日志）。 */
    private static String customFailReason(Throwable t) {
        if (t == null) {
            return "null";
        }
        String m = t.getMessage();
        if (m != null && m.startsWith("HTTP ")) {
            return t.getClass().getSimpleName()
                    + ": " + m;
        }
        return t.getClass().getSimpleName();
    }

    /** v977: 彩云响应 → 与内置 Open-Meteo 路径完全
     * 相同的内部结果 {状况, 最低, 最高, 降雨概率%,
     * AQI, 内部代码, 当前温度}。daily.temperature
     * [0] 是今天（max/min）；降水概率优先 daily
     * .precipitation[0]，缺了退 realtime 的；AQI
     * 用 realtime.air_quality.aqi.chn（没有给 -1，
     * 与 Open-Meteo 拿不到 AQI 同口径）。关键字段
     * 缺失返回 null（上层回退）。 */
    private String[] parseCaiyun(JSONObject root) {
        try {
            JSONObject result =
                    root.optJSONObject("result");
            if (result == null) {
                return null;
            }
            JSONObject rt =
                    result.optJSONObject("realtime");
            if (rt == null) {
                return null;
            }
            // v1149: 分钟级降雨原句 + 官方预警标题
            // 顺手落静态素材（早报/心语消费，见
            // lastWxMinutely 注）。预警只取标题
            // （接口原文），正文详情不进素材。
            try {
                JSONObject mn =
                        result.optJSONObject("minutely");
                if (mn != null) {
                    lastWxMinutely = mn.optString(
                            "description", "").trim();
                }
                JSONObject al =
                        result.optJSONObject("alert");
                if (al != null) {
                    org.json.JSONArray content =
                            al.optJSONArray("content");
                    if (content != null) {
                        StringBuilder ab =
                                new StringBuilder();
                        for (int i = 0;
                                i < content.length();
                                i++) {
                            JSONObject a = content
                                    .optJSONObject(i);
                            if (a == null) {
                                continue;
                            }
                            String title = a
                                    .optString("title",
                                            "").trim();
                            if (!title.isEmpty()) {
                                if (ab.length() > 0) {
                                    ab.append("；");
                                }
                                ab.append(title);
                            }
                        }
                        lastWxAlertText =
                                ab.toString();
                    }
                }
            } catch (Throwable ignored) {
            }
            String sky = rt.optString("skycon", "");
            // v1156: 对账原料落静态（WxNow 回执与
            // 冲突核对规则用）：realtime skycon 原
            // 码 + precipitation 雷达字段（本地强
            // 度 / 最近雨区距离与强度，字段缺失留
            // -1，绝不臆造）。
            lastWxRtSkycon = sky;
            lastWxDailySkycon = "";
            lastWxNearRainKm = -1;
            lastWxNearRainInt = -1;
            lastWxLocalPrecip = -1;
            try {
                JSONObject pr0 =
                        rt.optJSONObject("precipitation");
                if (pr0 != null) {
                    JSONObject loc = pr0
                            .optJSONObject("local");
                    if (loc != null) {
                        lastWxLocalPrecip = loc
                                .optDouble("intensity",
                                        -1);
                    }
                    JSONObject near = pr0
                            .optJSONObject("nearest");
                    if (near != null) {
                        lastWxNearRainKm = near
                                .optDouble("distance",
                                        -1);
                        lastWxNearRainInt = near
                                .optDouble("intensity",
                                        -1);
                    }
                    if (lastWxNearRainKm < 0) {
                        lastWxNearRainKm = pr0
                                .optDouble(
                                        "nearest_distance",
                                        -1);
                    }
                    if (lastWxNearRainInt < 0) {
                        lastWxNearRainInt = pr0
                                .optDouble(
                                        "nearest_intensity",
                                        -1);
                    }
                }
            } catch (Throwable ignored) {
            }
            double cur = rt.optDouble("temperature",
                    Double.NaN);
            double tmin = Double.NaN;
            double tmax = Double.NaN;
            int pp = -1;
            JSONObject daily =
                    result.optJSONObject("daily");
            if (daily != null) {
                // v1156: 今日段 skycon 原码（冲突核
                // 对规则的同源按日证据）。
                try {
                    org.json.JSONArray dsk =
                            daily.optJSONArray("skycon");
                    if (dsk != null && dsk.length() > 0
                            && dsk.optJSONObject(0)
                                    != null) {
                        lastWxDailySkycon = dsk
                                .optJSONObject(0)
                                .optString("value", "");
                    }
                } catch (Throwable ignored) {
                }
                org.json.JSONArray temps =
                        daily.optJSONArray("temperature");
                if (temps != null
                        && temps.length() > 0) {
                    JSONObject d0 =
                            temps.optJSONObject(0);
                    if (d0 != null) {
                        tmax = d0.optDouble("max",
                                Double.NaN);
                        tmin = d0.optDouble("min",
                                Double.NaN);
                    }
                }
                org.json.JSONArray prec = daily
                        .optJSONArray("precipitation");
                if (prec != null && prec.length() > 0) {
                    JSONObject p0 =
                            prec.optJSONObject(0);
                    if (p0 != null) {
                        double pv = p0.optDouble(
                                "probability", -1);
                        if (pv >= 0) {
                            pp = (int) Math.round(
                                    pv * 100);
                        }
                    }
                }
                // v980: 日出日落（彩云 daily.sunrise/
                // sunset[0]，字段 time 是 "HH:MM"、
                // datetime 是 ISO 串，两者任一可解）。
                try {
                    org.json.JSONArray srs = daily
                            .optJSONArray("sunrise");
                    org.json.JSONArray sss = daily
                            .optJSONArray("sunset");
                    if (srs != null
                            && srs.length() > 0) {
                        JSONObject o =
                                srs.optJSONObject(0);
                        if (o != null) {
                            int m = isoToMinutes(
                                    o.optString("time",
                                            ""));
                            if (m < 0) {
                                m = isoToMinutes(o
                                        .optString(
                                        "datetime", ""));
                            }
                            lastWxSunriseMin = m;
                        }
                    }
                    if (sss != null
                            && sss.length() > 0) {
                        JSONObject o =
                                sss.optJSONObject(0);
                        if (o != null) {
                            int m = isoToMinutes(
                                    o.optString("time",
                                            ""));
                            if (m < 0) {
                                m = isoToMinutes(o
                                        .optString(
                                        "datetime", ""));
                            }
                            lastWxSunsetMin = m;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            if (pp < 0) {
                JSONObject pr =
                        rt.optJSONObject("precipitation");
                if (pr != null) {
                    double pv = pr.optDouble(
                            "probability", -1);
                    if (pv < 0) {
                        JSONObject local = pr
                                .optJSONObject("local");
                        if (local != null) {
                            pv = local.optDouble(
                                    "probability", -1);
                        }
                    }
                    if (pv >= 0) {
                        pp = (int) Math.round(pv * 100);
                    }
                }
            }
            int aqi = -1;
            JSONObject aq =
                    rt.optJSONObject("air_quality");
            if (aq != null) {
                JSONObject a =
                        aq.optJSONObject("aqi");
                if (a != null) {
                    aqi = a.optInt("chn", -1);
                }
            }
            if (Double.isNaN(tmin)
                    || Double.isNaN(tmax)) {
                return null;
            }
            double curUse = Double.isNaN(cur)
                    ? tmax : cur;
            return new String[]{skyconText(sky),
                    String.valueOf(Math.round(tmin)),
                    String.valueOf(Math.round(tmax)),
                    String.valueOf(pp),
                    String.valueOf(aqi),
                    String.valueOf(skyconCode(sky)),
                    String.valueOf(Math.round(curUse))};
        } catch (Throwable t) {
            return null;
        }
    }

    /** v977: Open-Meteo 形状的响应 → 内部结果（与
     * fetchByLatLon 的解析同口径，但只吃手里这份
     * JSON：自定义地址是一次调用，AQI 另在空气质
     * 量接口里、这里拿不到给 -1）。 */
    private String[] parseOpenMeteoJson(JSONObject f) {
        try {
            JSONObject daily =
                    f.optJSONObject("daily");
            if (daily == null) {
                return null;
            }
            int code = daily.getJSONArray("weather_code")
                    .optInt(0, -1);
            // v980: 用户地址里若带了 sunrise/sunset
            // 就顺手记下（信息卡背景判昼夜），没有
            // 就留 -1 走粗判。
            try {
                org.json.JSONArray srs = daily
                        .optJSONArray("sunrise");
                org.json.JSONArray sss = daily
                        .optJSONArray("sunset");
                if (srs != null && srs.length() > 0) {
                    lastWxSunriseMin = isoToMinutes(
                            srs.optString(0, ""));
                }
                if (sss != null && sss.length() > 0) {
                    lastWxSunsetMin = isoToMinutes(
                            sss.optString(0, ""));
                }
            } catch (Throwable ignored) {
            }
            double tmax = daily
                    .getJSONArray("temperature_2m_max")
                    .optDouble(0);
            double tmin = daily
                    .getJSONArray("temperature_2m_min")
                    .optDouble(0);
            int pp = daily.getJSONArray(
                    "precipitation_probability_max")
                    .optInt(0, -1);
            double cur = tmax;
            JSONObject curObj =
                    f.optJSONObject("current");
            if (curObj != null) {
                cur = curObj.optDouble(
                        "temperature_2m", tmax);
            } else {
                JSONObject cw = f.optJSONObject(
                        "current_weather");
                if (cw != null) {
                    cur = cw.optDouble("temperature",
                            tmax);
                    if (code < 0) {
                        code = cw.optInt("weathercode",
                                -1);
                    }
                }
            }
            return new String[]{condText(code),
                    String.valueOf(Math.round(tmin)),
                    String.valueOf(Math.round(tmax)),
                    String.valueOf(pp),
                    String.valueOf(-1),
                    String.valueOf(code),
                    String.valueOf(Math.round(cur))};
        } catch (Throwable t) {
            return null;
        }
    }

    /** v977: 彩云 skycon → 中文状况（按官方 skycon
     * 表；带 _DAY/_NIGHT 的先按全名对，未知值剥掉
     * 昼夜后缀再按大类兜底）。 */
    private static String skyconText(String sky) {
        if (sky == null) {
            return "多云";
        }
        switch (sky) {
            case "CLEAR_DAY": case "CLEAR_NIGHT":
            case "CLEAR":
                return "晴";
            case "PARTLY_CLOUDY_DAY":
            case "PARTLY_CLOUDY_NIGHT":
            case "PARTLY_CLOUDY":
                return "多云";
            case "CLOUDY_DAY": case "CLOUDY_NIGHT":
            case "CLOUDY":
                return "阴";
            case "LIGHT_HAZE": return "轻度霾";
            case "MODERATE_HAZE": return "中度霾";
            case "HEAVY_HAZE": return "重度霾";
            case "LIGHT_RAIN": return "小雨";
            case "MODERATE_RAIN": return "中雨";
            case "HEAVY_RAIN": return "大雨";
            case "STORM_RAIN": return "暴雨";
            case "THUNDER_SHOWER": return "雷阵雨";
            case "HAIL": return "冰雹";
            case "SLEET": return "雨夹雪";
            case "FOG": return "雾";
            case "LIGHT_SNOW": return "小雪";
            case "MODERATE_SNOW": return "中雪";
            case "HEAVY_SNOW": return "大雪";
            case "STORM_SNOW": return "暴雪";
            case "DUST": return "浮尘";
            case "SAND": return "沙尘";
            case "WIND": return "大风";
            default: break;
        }
        String b = sky.replace("_DAY", "")
                .replace("_NIGHT", "");
        if (b.contains("THUNDER")) {
            return "雷阵雨";
        }
        if (b.contains("RAIN")) {
            return "雨";
        }
        if (b.contains("SNOW")) {
            return "雪";
        }
        if (b.contains("HAZE")) {
            return "霾";
        }
        if (b.contains("FOG")) {
            return "雾";
        }
        if (b.contains("CLEAR")) {
            return "晴";
        }
        if (b.contains("CLOUD")) {
            return "阴";
        }
        return "多云";
    }

    /** v977: 彩云 skycon → 内部天气代码（只供
     * rainLikely 与早报的雾判断消费，与 condText
     * 的 WMO 代码同表：雨雪按量级对位、雾 45、霾
     * 归 3（状况文字本身已带「霾」，不触发雾话
     * 术）、雨夹雪归 61 让带伞判断成立）。
     * v982: 雨夹雪改归内部码 100（非 WMO 码）——
     * 信息卡天气背景要把雨夹雪与纯雨分开画
     * （BubbleWindow.wxBgStateOf 码 100 → SLEET
     * 态）；带伞判断由 rainLikely 补 100 保持成立，
     * 状况文字仍由 skyconText 出「雨夹雪」，不经
     * condText。 */
    // v1149: 放开为包内可见——SevereWx 逐小时彩云
    // 腿共用本表把 skycon 译回内部码，粗筛口径不
    // 因此多一份表。
    static int skyconCode(String sky) {
        if (sky == null) {
            return 2;
        }
        String b = sky.replace("_DAY", "")
                .replace("_NIGHT", "");
        switch (b) {
            case "CLEAR": return 0;
            case "PARTLY_CLOUDY": return 2;
            case "CLOUDY": return 3;
            case "LIGHT_HAZE":
            case "MODERATE_HAZE":
            case "HEAVY_HAZE": return 3;
            case "FOG": return 45;
            case "LIGHT_RAIN": return 61;
            case "MODERATE_RAIN": return 63;
            case "HEAVY_RAIN": return 65;
            case "STORM_RAIN": return 82;
            case "THUNDER_SHOWER": return 95;
            case "HAIL": return 96;
            case "SLEET": case "RAIN_SNOW":
                return 100;
            case "LIGHT_SNOW": return 71;
            case "MODERATE_SNOW": return 73;
            case "HEAVY_SNOW": return 75;
            case "STORM_SNOW": return 75;
            case "DUST": case "SAND":
            case "WIND": return 3;
            default: return 2;
        }
    }

    /** v971: 最近一次天气链失败的可读原因（异常类名
     * + message / HTTP 状态），供 NS「Today weather
     * fetch fail: …」与早报「Morning fetch fail: …」
     * 拼后缀；同进程静态，取数线程同步写、上层紧跟
     * 着读。 */
    public static volatile String lastWeatherError =
            "unknown";

    /** v971: 异常一句话（类名 + message，message 为
     * 空时不拼冒号）。 */
    private static String describe(Throwable t) {
        if (t == null) {
            return "null";
        }
        String m = t.getMessage();
        return t.getClass().getSimpleName()
                + (m == null || m.isEmpty() ? "" : ": " + m);
    }

    /** v935: 一次取数的目标——显示名 + 经纬度 + 来
     * 源（auto=自动定位 / city=设置城市）。 */
    private static class WeatherTarget {
        String label = "";
        String src = "city";
        double lat;
        double lon;
        boolean ok;
    }

    private static class AutoPlace {
        double lat;
        double lon;
        String label = "";
    }

    /** v935: 解析本次取数目标：自动模式先试定位，
     * 拿不到静默退设置城市；结果顺手记下显示名
     * （lastPlace），供今日卡实时天气标注同口径。 */
    private static WeatherTarget weatherTarget(
            Context ctx) {
        if (locAuto(ctx)) {
            AutoPlace p = resolveAutoPlace(ctx);
            if (p != null) {
                WeatherTarget t = new WeatherTarget();
                t.label = p.label;
                t.lat = p.lat;
                t.lon = p.lon;
                t.src = "auto";
                t.ok = true;
                rememberPlace(ctx, t);
                return t;
            }
            // v1369: 拿不到新点（退避中 / 刚超时 / 其
            // 他失败），先用上次记住的精确地点；它也
            // 没有才退设置城市。
            WeatherTarget remembered =
                    rememberedAutoTarget(ctx);
            if (remembered != null) {
                FileLog.i("Weather target remembered auto "
                        + "place label=" + remembered.label);
                return remembered;
            }
            FileLog.i("Morning weather auto unavailable,"
                    + " fallback city");
        } else {
            // v976: 手动城市模式这条路径原来全程零日
            // 志——v975 日志里 auto 腿日志一行没出
            // 现、腿①为什么没目标无从判断，这里补
            // 一行自报模式与设置城市。
            FileLog.i("Weather target mode=city city="
                    + cityOf(ctx));
        }
        WeatherTarget t = cityTarget(ctx);
        rememberPlace(ctx, t);
        return t;
    }

    private static WeatherTarget cityTarget(Context ctx) {
        WeatherTarget t = new WeatherTarget();
        t.label = cityOf(ctx);
        t.src = "city";
        double[] ll = cityLatLon(ctx, t.label);
        if (ll != null) {
            t.lat = ll[0];
            t.lon = ll[1];
            t.ok = true;
        }
        return t;
    }

    private static void rememberPlace(Context ctx,
            WeatherTarget t) {
        try {
            SharedPreferences.Editor e = prefs(ctx).edit()
                    .putString("lastPlace", t.label)
                    .putString("lastPlaceSrc", t.src);
            if ("auto".equals(t.src) && t.ok) {
                // v1369: 上次成功的自动定位地点单独记一
                // 份（label + 坐标）——拿不到新点时先
                // 用它；lastPlace 会被城市回落覆盖，不
                // 能当精确地点的账。
                e.putString("lastAutoPlace", t.label)
                        .putLong("lastAutoLat",
                                Double.doubleToLongBits(
                                        t.lat))
                        .putLong("lastAutoLon",
                                Double.doubleToLongBits(
                                        t.lon));
            }
            e.apply();
        } catch (Throwable ignored) {
        }
    }

    /** v1369: 60 分钟定位退避——一次单次定位等满超
     * 时后，60 分钟内不再发起定位（不再白等 30 秒）。
     * 只有等满超时的失败才进退避（无权限 / 无
     * LocationManager / 注册不上单次更新不进）。 */
    private static final long LOC_BACKOFF_MS =
            60L * 60L * 1000L;

    /** v1369: 上次单次定位等满超时的时刻（毫秒）。
     * 0 = 从没超时过。 */
    private static long lastLocTimeoutAt(Context ctx) {
        try {
            return prefs(ctx)
                    .getLong("lastLocTimeoutAt", 0);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static void noteLocTimeout(Context ctx) {
        try {
            prefs(ctx).edit()
                    .putLong("lastLocTimeoutAt",
                            System.currentTimeMillis())
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    /** v1369: 上次成功的自动定位地点（label + 坐标）。
     * 只在 auto 成功时记，城市回落不碰它；拿不到新
     * 点时先用它，天气能到街道级。 */
    private static WeatherTarget rememberedAutoTarget(
            Context ctx) {
        try {
            SharedPreferences p = prefs(ctx);
            String label = p.getString("lastAutoPlace",
                    "");
            if (label == null || label.trim().isEmpty()
                    || !p.contains("lastAutoLat")
                    || !p.contains("lastAutoLon")) {
                return null;
            }
            double lat = Double.longBitsToDouble(
                    p.getLong("lastAutoLat", 0));
            double lon = Double.longBitsToDouble(
                    p.getLong("lastAutoLon", 0));
            if ((lat == 0 && lon == 0)
                    || Math.abs(lat) > 90
                    || Math.abs(lon) > 180) {
                return null;
            }
            WeatherTarget t = new WeatherTarget();
            t.label = label.trim();
            t.lat = lat;
            t.lon = lon;
            t.src = "auto";
            t.ok = true;
            return t;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** v971: freshLocation 最近一次拿不到点的原因
     * （resolveAutoPlace 落日志用）。 */
    private static volatile String lastAutoFail = "";

    /** v1370: 前台定位权限——精确或粗任一授权
     * 即算有（用户只授粗权限时各采集点走粗值
     * 兜底，功能照常，不报错）。 */
    static boolean hasFgLocPerm(Context ctx) {
        try {
            return ctx.checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_FINE_LOCATION)
                    == android.content.pm.PackageManager
                            .PERMISSION_GRANTED
                    || ctx.checkSelfPermission(
                            android.Manifest.permission
                                    .ACCESS_COARSE_LOCATION)
                            == android.content.pm
                                    .PackageManager
                                    .PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1370: 后台定位权限——API 29+ 才有这档，
     * 须单独授权（Android 11 起只能去设置里
     * 改成「始终允许」）；29 以下没有这档权
     * 限、也不限后台，不查恒 true。 */
    static boolean hasBgLocPerm(Context ctx) {
        try {
            if (android.os.Build.VERSION.SDK_INT < 29) {
                return true;
            }
            return ctx.checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_BACKGROUND_LOCATION)
                    == android.content.pm.PackageManager
                            .PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1370: 本进程是否在前台——取数口判断后
     * 台定位权限用。读不到进程表时按后台算
     * （宁严勿松）。 */
    static boolean isAppForeground(Context ctx) {
        try {
            android.app.ActivityManager am =
                    (android.app.ActivityManager)
                            ctx.getSystemService(
                                    Context.ACTIVITY_SERVICE);
            if (am == null) {
                return false;
            }
            java.util.List<android.app.ActivityManager
                    .RunningAppProcessInfo> list =
                    am.getRunningAppProcesses();
            if (list == null) {
                return false;
            }
            int pid = android.os.Process.myPid();
            for (android.app.ActivityManager
                    .RunningAppProcessInfo p : list) {
                if (p.pid == pid) {
                    return p.importance
                            == android.app.ActivityManager
                                    .RunningAppProcessInfo
                                    .IMPORTANCE_FOREGROUND;
                }
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1135: 定位权限门——精确或粗任一授权即算
     * 有（用户只授粗权限时各采集点走粗值兜底，
     * 功能照常，不报错）。
     * v1370: 后台取数（API 29+）须另有后台定位
     * 权限才算有——只有前台定位权限时，系统在
     * 后台不给定位；App 在前台时前台定位权限
     * 照常够用。29 以下没有这档权限、不查。 */
    static boolean hasLocPerm(Context ctx) {
        try {
            if (!hasFgLocPerm(ctx)) {
                return false;
            }
            if (isAppForeground(ctx)) {
                return true;
            }
            return hasBgLocPerm(ctx);
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1135: 精度比较值（无自报精度按最差算）。 */
    static float accOf(android.location.Location l) {
        return l != null && l.hasAccuracy()
                ? l.getAccuracy() : Float.MAX_VALUE;
    }

    /** v935: 自动定位取点 + 反查地名；无权限/拿不到
     * 位置返回 null（上层退城市）。
     * v971: 原来四种失败（无权限 / 无 LocationManager
     * / last-known 过期 / 单次定位超时）全压成一个
     * null、只留一行 auto unavailable，分不清是哪
     * 种——现在逐项自报原因。 */
    private static AutoPlace resolveAutoPlace(
            Context ctx) {
        try {
            // v1369: 60 分钟退避——上次单次定位等满超
            // 时不到 60 分钟，不再发起定位（不再白等
            // 30 秒），直接走回落。
            long lastTimeout = lastLocTimeoutAt(ctx);
            if (lastTimeout > 0
                    && System.currentTimeMillis()
                            - lastTimeout < LOC_BACKOFF_MS) {
                FileLog.i("Weather auto backoff: last "
                        + "timeout "
                        + ((System.currentTimeMillis()
                                - lastTimeout) / 60000L)
                        + "m ago, skip fix");
                return null;
            }
            if (!hasLocPerm(ctx)) {
                // v1370: 后台无权限单独一行，别和
                // 没权限/超时混——只在有前台权限、
                // 在后台、又没后台权限时记这行。
                if (hasFgLocPerm(ctx)
                        && !isAppForeground(ctx)
                        && !hasBgLocPerm(ctx)) {
                    FileLog.i("Weather auto leg fail: no background location permission");
                } else {
                    FileLog.i("Weather auto leg fail: no "
                            + "location permission");
                }
                return null;
            }
            android.location.Location loc =
                    freshLocation(ctx);
            if (loc == null) {
                // v1369: 只有等满超时的失败才进退避
                // （无权限 / 无 LocationManager / 注
                // 册不上单次更新不进）。
                if (lastAutoFail != null
                        && lastAutoFail.contains(
                                "single update timeout")) {
                    noteLocTimeout(ctx);
                }
                FileLog.i("Weather auto leg fail: "
                        + lastAutoFail);
                return null;
            }
            AutoPlace p = new AutoPlace();
            p.lat = loc.getLatitude();
            p.lon = loc.getLongitude();
            p.label = geocodeLabel(ctx, p.lat, p.lon);
            FileLog.i("Weather auto leg ok lat=" + p.lat
                    + " lon=" + p.lon + " label="
                    + p.label);
            return p;
        } catch (Throwable t) {
            FileLog.i("Weather auto leg fail: "
                    + describe(t));
            return null;
        }
    }

    /** v935: 取一次定位——先用数小时内的 last-
     * known；没有再单次请求（总等约 30 秒）。
     * v1269: 10 秒 → 30 秒——2026-12-15 日志
     * 里早上 17 次 "no fix (no last-known, single
     * update timeout)"，都是隔夜闲置后冷启动、
     * last-known 为空又 10 秒内拿不到现 fix；到
     * 09:47 last-known 已是 age=0h，证明只是冷
     * 启动慢。≤100m 的点一到就提前收工（latch），
     * 30 秒只是上限，平常不受影响。
     * v1135: 精确口径——GPS 优先序、last-known 在
     * 新鲜窗内按精度择优、单次请求拿到 ≤100m 的点
     * 即收工（先到的粗点只作兜底、更准的后到点覆
     * 盖）。只给大概权限时全程退化为粗值、行为同
     * 旧版。调用方都在后台线程。 */
    private static android.location.Location
            freshLocation(Context ctx) {
        lastAutoFail = "";
        try {
            android.location.LocationManager lm =
                    (android.location.LocationManager)
                            ctx.getSystemService(
                                    Context.LOCATION_SERVICE);
            if (lm == null) {
                lastAutoFail = "no LocationManager";
                return null;
            }
            // v1135: GPS 优先序；24h 新鲜窗内按精度
            // 择优（精度相同取最新），newest 只留给
            // 失败自报（过期多久）。
            String[] providers = {
                    android.location.LocationManager
                            .GPS_PROVIDER,
                    android.location.LocationManager
                            .NETWORK_PROVIDER,
                    android.location.LocationManager
                            .PASSIVE_PROVIDER};
            android.location.Location best = null;
            android.location.Location newest = null;
            long nowMs = System.currentTimeMillis();
            for (String pr : providers) {
                try {
                    android.location.Location l =
                            lm.getLastKnownLocation(pr);
                    if (l == null) {
                        continue;
                    }
                    if (newest == null
                            || l.getTime()
                                    > newest.getTime()) {
                        newest = l;
                    }
                    if (nowMs - l.getTime()
                            >= 24L * 3600000L) {
                        continue;
                    }
                    if (best == null
                            || accOf(l) < accOf(best)
                            || (accOf(l) == accOf(best)
                                    && l.getTime()
                                            > best
                                                    .getTime())) {
                        best = l;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (best != null) {
                // v976: 新鲜度门槛 6h → 24h（wei 定：
                // 家里位置基本不变、天气不需要分钟级
                // 新鲜）；用的是多旧的点打进日志，超
                // 24h 才轮到下面的单次定位去现拿。
                FileLog.i("Weather auto leg last-known "
                        + "ok age="
                        + ((System.currentTimeMillis()
                                - best.getTime())
                                / 3600000L)
                        + "h provider="
                        + best.getProvider());
                return best;
            }
            final java.util.concurrent.CountDownLatch
                    latch = new java.util.concurrent
                            .CountDownLatch(1);
            final android.location.Location[] got =
                    new android.location.Location[1];
            android.os.HandlerThread ht =
                    new android.os.HandlerThread(
                            "morning-loc");
            ht.start();
            android.location.LocationListener ll =
                    new android.location.LocationListener() {
                        @Override
                        public void onLocationChanged(
                                android.location.Location l) {
                            if (l == null) {
                                return;
                            }
                            // v1135: 先到的粗点先存兜底，
                            // 更准的后到点覆盖；拿到
                            // ≤100m 的点即收工。
                            if (got[0] == null
                                    || accOf(l)
                                            < accOf(
                                                    got[0])) {
                                got[0] = l;
                            }
                            if (!l.hasAccuracy()
                                    || l.getAccuracy()
                                            <= 100f) {
                                latch.countDown();
                            }
                        }
                    };
            boolean any = false;
            String[] singles = {
                    android.location.LocationManager
                            .GPS_PROVIDER,
                    android.location.LocationManager
                            .NETWORK_PROVIDER};
            for (String pr : singles) {
                try {
                    lm.requestSingleUpdate(pr, ll,
                            ht.getLooper());
                    any = true;
                } catch (Throwable ignored) {
                }
            }
            if (any) {
                try {
                    latch.await(30,
                            java.util.concurrent
                                    .TimeUnit.SECONDS);
                } catch (Throwable ignored) {
                }
            } else {
                // v971: 两个 provider 都注册不上单次
                // 更新——原因单独记，别和超时混。
                lastAutoFail = "no provider accepted "
                        + "single update";
            }
            try {
                lm.removeUpdates(ll);
            } catch (Throwable ignored) {
            }
            try {
                ht.quitSafely();
            } catch (Throwable ignored) {
            }
            // 新定位拿不到、last-known 又超过 24 小
            // 时：宁可退城市，也别拿旧地点报天气。
            if (got[0] == null && lastAutoFail.isEmpty()) {
                // v971: 把「为什么没拿到」说清：有没有
                // last-known、过期多久。
                lastAutoFail = newest == null
                        ? "no fix (no last-known, single "
                                + "update timeout)"
                        : "no fix (last-known stale "
                                + ((System.currentTimeMillis()
                                        - newest.getTime())
                                        / 3600000L)
                                + "h, single update timeout)";
            }
            return got[0];
        } catch (Throwable t) {
            lastAutoFail = describe(t);
            return null;
        }
    }

    /** v937: 地名缓存版本——v935 落的缓存只有
     * 市名、v936 在同一位置直接命中、Nominatim
     * 根本没跑。版本不符就作废重查，查到后按本
     * 版本落缓存，之后同坐标照旧吃缓存。
     * v976: 升到 976——标签粒度改街区级，旧版区县
     * 级缓存作废一次、按新粒度重查。 */
    private static final int LABEL_VER = 976;

    /** v935: 系统 Geocoder 反查区县级地名（市 +
     * 区县），按坐标（约百米）缓存；反查不到返回
     * 「当前位置」。
     * v936: 国行 ROM 的 Geocoder 经常只给到市——
     * 没给出区县级（subLocality 空或与 locality
     * 相同）时再走 OpenStreetMap Nominatim 免费
     * 反查补区名，拼「市+区」；Nominatim 也拿不到
     * 就维持原显示。失败静默、不阻塞早报。
     * v937: 缓存加版本标记（LABEL_VER），旧版
     * 缓存作废一次、重走反查链；Nominatim 拼名
     * 市级优先用 state（见 nominatimPlace）。
     * v976: 标签细化到街区级（wei 定：精确到街
     * 区）——Geocoder 的 thoroughfare（街道/路）
     * 优先、featureName 兜底，拼「市+街区」；Geo-
     * coder 只给到区县时再用 Nominatim reverse
     * zoom=18 补 suburb/neighbourhood/road 级名
     * 字；两腿都只到区县就用区县、不硬凑。标签
     * 只管显示，绝不回流当查询城市（查询只走
     * cityOf 设置城市 + 归一化解析链）。 */
    // v1099: 放宽为包内可见——SevereWx 定位地名
    // 反查共用本方法（逻辑一字不动）。
    static String geocodeLabel(Context ctx,
            double lat, double lon) {
        String key = "geo:" + Math.round(lat * 1000.0)
                + "," + Math.round(lon * 1000.0);
        try {
            if (prefs(ctx).getInt("geoLabelVer", 0)
                    == LABEL_VER) {
                String cached = prefs(ctx).getString(
                        key, "");
                if (cached != null
                        && !cached.isEmpty()) {
                    return cached;
                }
            }
        } catch (Throwable ignored) {
        }
        String label = "";
        String src = "";
        String loc = "";
        String sub = "";
        String thor = "";
        String feat = "";
        try {
            if (android.location.Geocoder.isPresent()) {
                android.location.Geocoder g =
                        new android.location.Geocoder(
                                ctx, Locale.CHINA);
                java.util.List<android.location.Address>
                        list = g.getFromLocation(
                                lat, lon, 1);
                if (list != null && !list.isEmpty()) {
                    android.location.Address a =
                            list.get(0);
                    if (a.getLocality() != null) {
                        loc = a.getLocality().trim();
                    }
                    if (a.getSubLocality() != null) {
                        sub = a.getSubLocality().trim();
                    }
                    if (a.getThoroughfare() != null) {
                        thor = a.getThoroughfare()
                                .trim();
                    }
                    if (a.getFeatureName() != null) {
                        feat = a.getFeatureName()
                                .trim();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        boolean hasDistrict = !sub.isEmpty()
                && !sub.equals(loc);
        // v976: 街区级段——thoroughfare（街道/路）
        // 优先；featureName 是具体地点名，只在没
        // 有 thoroughfare 时兜底（纯数字门牌/与市
        // 或区同名的跳过，缺哪个跳哪个、不拼空段）。
        String street = "";
        if (!thor.isEmpty() && !thor.equals(loc)
                && !thor.equals(sub)) {
            street = thor;
        } else if (!feat.isEmpty() && !feat.equals(loc)
                && !feat.equals(sub)
                && !feat.matches("[0-9\\-\\s]+")) {
            street = feat;
        }
        if (street.isEmpty()) {
            // Geocoder 没给到街区级：Nominatim
            // zoom=18 补一腿（suburb/neighbourhood/
            // road/quarter）。
            street = nominatimStreet(lat, lon);
        }
        if (!loc.isEmpty() && !street.isEmpty()
                && !street.equals(loc)) {
            label = loc + street;
            src = "street";
        } else if (hasDistrict) {
            label = loc + sub;
            src = "geocoder";
        } else {
            // v936: Geocoder 只给到市（或全空）——
            // Nominatim 补区名。
            String[] nm = nominatimPlace(lat, lon);
            if (nm != null) {
                // v937: 市级优先用 Nominatim 的
                // state（如「重庆市」），Geocoder
                // 的 locality 只作兜底。
                String city = !nm[0].isEmpty()
                        ? nm[0] : loc;
                String dist = nm[1];
                if (!dist.isEmpty()
                        && !dist.equals(city)) {
                    label = city + dist;
                    src = "nominatim";
                } else if (!dist.isEmpty()) {
                    // 区级与市级同名：只出一个，
                    // 不拼成重复名。
                    label = dist;
                    src = "nominatim";
                } else if (!city.isEmpty()) {
                    label = city;
                    src = "nominatim";
                }
            }
            // v976: Nominatim 也只给到市级、但街区
            // 名（zoom=18 那腿）拿到了：拼「市+街
            // 区」，别停在光秃秃的市名。
            if (!street.isEmpty() && nm != null
                    && !label.isEmpty()) {
                String cityOnly = !nm[0].isEmpty()
                        ? nm[0] : loc;
                if (label.equals(cityOnly)
                        && !street.equals(label)) {
                    label = label + street;
                    src = "nominatim";
                }
            }
            if (label.isEmpty()) {
                // Nominatim 也没补到：维持 v935
                // 显示（市名 / 区县同名只出一个）。
                StringBuilder sb =
                        new StringBuilder();
                sb.append(loc);
                if (!sub.isEmpty()
                        && !sub.equals(loc)) {
                    sb.append(sub);
                }
                label = sb.toString().trim();
                src = "geocoder";
            }
        }
        if (label.isEmpty()) {
            return "当前位置";
        }
        FileLog.i("Morning geocode src=" + src
                + " label=" + label);
        try {
            prefs(ctx).edit().putString(key, label)
                    .putInt("geoLabelVer", LABEL_VER)
                    .apply();
        } catch (Throwable ignored) {
        }
        return label;
    }

    /** v976: Nominatim reverse zoom=18 街区级名
     * ——address 里 suburb / neighbourhood /
     * road / quarter 第一个非空的；拿不到返回
     * ""（静默，标签退回区县级）。与 nominatim-
     * Place（zoom=14 取市区）分工：这条只补街区
     * 粒度。 */
    private static String nominatimStreet(
            double lat, double lon) {
        try {
            String url =
                    "https://nominatim.openstreetmap.org"
                            + "/reverse?format=jsonv2"
                            + "&lat=" + lat
                            + "&lon=" + lon
                            + "&zoom=18&addressdetails=1"
                            + "&accept-language=zh-CN";
            HttpURLConnection c =
                    (HttpURLConnection) new URL(url)
                            .openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent",
                    "flymebobo/2.5.6 (morning weather)");
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(
                            c.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String ln;
            while ((ln = in.readLine()) != null) {
                sb.append(ln);
            }
            in.close();
            JSONObject addr = new JSONObject(
                    sb.toString()).optJSONObject(
                            "address");
            if (addr == null) {
                return "";
            }
            return firstOf(addr, "suburb",
                    "neighbourhood", "road", "quarter");
        } catch (Throwable t) {
            return "";
        }
    }

    /** v936: Nominatim 反查（免费）——返回
     * [市, 区]，区取 address 里 county/district/
     * suburb/town 第一个非空的。拿不到返回 null。
     * v937: 市级取 state/city 第一个非空的且
     * state 优先——city 字段在新区这类地方会与
     * district 同名（如都为「两江新区」），拿它
     * 当市级拼名会出重复，state 才是「重庆市」
     * 这一级。 */
    private static String[] nominatimPlace(
            double lat, double lon) {
        try {
            String url =
                    "https://nominatim.openstreetmap.org"
                            + "/reverse?format=jsonv2"
                            + "&lat=" + lat
                            + "&lon=" + lon
                            + "&zoom=14&addressdetails=1"
                            + "&accept-language=zh-CN";
            HttpURLConnection c =
                    (HttpURLConnection) new URL(url)
                            .openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent",
                    "flymebobo/2.5.6 (morning weather)");
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(
                            c.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String ln;
            while ((ln = in.readLine()) != null) {
                sb.append(ln);
            }
            in.close();
            JSONObject addr = new JSONObject(
                    sb.toString()).optJSONObject(
                            "address");
            if (addr == null) {
                return null;
            }
            String dist = firstOf(addr, "county",
                    "district", "suburb", "town");
            String city = firstOf(addr, "state",
                    "city");
            if (dist.isEmpty() && city.isEmpty()) {
                return null;
            }
            return new String[]{city, dist};
        } catch (Throwable t) {
            return null;
        }
    }

    private static String firstOf(JSONObject o,
            String... keys) {
        for (String k : keys) {
            String v = o.optString(k, "");
            if (v != null && !v.trim().isEmpty()) {
                return v.trim();
            }
        }
        return "";
    }

    private static boolean rainLikely(int code, int pp) {
        if (pp >= 50) {
            return true;
        }
        switch (code) {
            case 51: case 53: case 55:
            case 61: case 63: case 65:
            case 80: case 81: case 82:
            case 95: case 96: case 99:
            // v982: 内部码 100 = 彩云雨夹雪（原归
            // 61），带伞判断保持成立。
            case 100:
                return true;
            default:
                return false;
        }
    }

    private static String condText(int code) {
        switch (code) {
            case 0: return "晴";
            case 1: return "晴间多云";
            case 2: return "多云";
            case 3: return "阴";
            case 45: case 48: return "有雾";
            case 51: case 53: case 55: return "毛毛雨";
            case 56: case 57: case 66: case 67:
                return "冻雨";
            case 61: return "小雨";
            case 63: return "中雨";
            case 65: return "大雨";
            case 71: return "小雪";
            case 73: return "中雪";
            case 75: return "大雪";
            case 77: return "雪粒";
            case 80: case 81: return "阵雨";
            case 82: return "暴雨";
            case 85: case 86: return "阵雪";
            case 95: return "雷阵雨";
            case 96: case 99: return "冰雹";
            default: return "多云";
        }
    }

    /** v641: 一周统计（本地版）：过去 7 天流水的
     * 总数/应用 Top3/验证码次数 + 采样流水给 AI。 */
    static class Weekly {
        String head;
        String text;
        String aiBlob;
        // v753: 分页周总结页的统计段：total=上周收
        // 纳总数；busiest=最忙星期（按日流水行数最
        // 大的一天）；topApps=高频应用前二；range=
        // 周期起止。取不到留空，页面不排那段。
        int total = -1;
        String busiest;
        String topApps;
        String range;
    }

    private static Weekly buildWeekly(Context ctx) {
        try {
            SimpleDateFormat df = new SimpleDateFormat(
                    "yyyy-MM-dd", Locale.US);
            int total = 0;
            int codeCount = 0;
            Map<String, Integer> byLabel =
                    new LinkedHashMap<>();
            StringBuilder blob = new StringBuilder();
            int blobLines = 0;
            long dayMs = 86400000L;
            long now = System.currentTimeMillis();
            // v716: 同 buildDigest——7 天流水改走
            // readTextRobust（裸读会被分区存储拦、异常被
            // 吞、周回顾静默消失），并统计读到的天数打日志。
            int daysRead = 0;
            boolean anyFail = false;
            // v753: 按日计数，找最忙的一天。
            int bestDayTotal = 0;
            int bestDayBack = -1;
            for (int back = 7; back >= 1; back--) {
                String ds = df.format(new java.util.Date(
                        now - back * dayMs));
                String dayContent =
                        SettingsStore.readTextRobust(
                                SettingsStore.DIR_PUBLIC
                                        + "/journal-" + ds
                                        + ".txt");
                if (dayContent == null) {
                    if (SettingsStore.lastTextReadStatus()
                            == SettingsStore
                                    .TEXT_READ_FAIL) {
                        anyFail = true;
                    }
                    continue;
                }
                daysRead++;
                int dayTotal = 0;
                BufferedReader br = new BufferedReader(
                        new java.io.StringReader(
                                dayContent));
                String ln;
                while ((ln = br.readLine()) != null) {
                    String[] parts = ln.split("\u0001",
                            -1);
                    if (parts.length < 6) {
                        continue;
                    }
                    total++;
                    dayTotal++;
                    if ("1".equals(parts[5])) {
                        codeCount++;
                        continue;
                    }
                    Integer c = byLabel.get(parts[2]);
                    byLabel.put(parts[2],
                            c == null ? 1 : c + 1);
                    if (blobLines < 60) {
                        blob.append(parts[2]).append("｜")
                                .append(parts[3])
                                .append("｜")
                                .append(parts[4].length()
                                        > 60
                                        ? parts[4]
                                                .substring(0,
                                                        60)
                                        : parts[4])
                                .append("\n");
                        blobLines++;
                    }
                }
                br.close();
                if (dayTotal > bestDayTotal) {
                    bestDayTotal = dayTotal;
                    bestDayBack = back;
                }
            }
            if (total == 0) {
                if (daysRead == 0) {
                    FileLog.i(anyFail
                            ? "Morning weekly skip: read fail"
                            : "Morning weekly skip: journals missing");
                } else {
                    FileLog.i("Morning weekly ok days="
                            + daysRead);
                }
                return null;
            }
            Weekly w = new Weekly();
            java.text.SimpleDateFormat md =
                    new java.text.SimpleDateFormat(
                            "M月d日", Locale.US);
            w.head = "上周小结 · " + md.format(
                    new java.util.Date(now - 7 * dayMs))
                    + "–" + md.format(new java.util.Date(
                            now - dayMs));
            StringBuilder t = new StringBuilder();
            t.append("上周共收 ").append(total)
                    .append(" 条通知。");
            java.util.List<Map.Entry<String, Integer>>
                    top = new ArrayList<>(
                            byLabel.entrySet());
            for (int i = 0; i < 3 && i < top.size();
                    i++) {
                int best = i;
                for (int j = i + 1; j < top.size(); j++) {
                    if (top.get(j).getValue()
                            > top.get(best).getValue()) {
                        best = j;
                    }
                }
                Map.Entry<String, Integer> tmp =
                        top.get(i);
                top.set(i, top.get(best));
                top.set(best, tmp);
            }
            StringBuilder names = new StringBuilder();
            for (int i = 0; i < 3 && i < top.size();
                    i++) {
                if (i > 0) {
                    names.append("、");
                }
                names.append(top.get(i).getKey())
                        .append(" ")
                        .append(top.get(i).getValue())
                        .append(" 条");
            }
            if (!top.isEmpty()) {
                t.append(names).append(" 最多。");
            }
            if (codeCount > 0) {
                t.append("验证码 ").append(codeCount)
                        .append(" 次。");
            }
            w.text = t.toString();
            // v753: 统计段（现有流水口径现算）：总数、
            // 最忙星期、高频前二、周期起止。
            w.total = total;
            if (bestDayBack > 0) {
                java.util.Calendar bc =
                        java.util.Calendar.getInstance();
                bc.setTimeInMillis(now
                        - bestDayBack * dayMs);
                String[] dayNames = {"周日", "周一",
                        "周二", "周三", "周四", "周五",
                        "周六"};
                w.busiest = dayNames[bc.get(
                        java.util.Calendar.DAY_OF_WEEK)
                        - 1];
            }
            if (!top.isEmpty()) {
                StringBuilder ta = new StringBuilder();
                for (int i = 0; i < 2 && i < top.size();
                        i++) {
                    if (i > 0) {
                        ta.append(" / ");
                    }
                    ta.append(top.get(i).getKey());
                }
                w.topApps = ta.toString();
            }
            w.range = md.format(new java.util.Date(
                    now - 7 * dayMs)) + " – " + md.format(
                    new java.util.Date(now - dayMs));
            w.aiBlob = blob.toString();
            FileLog.i("Morning weekly ok days=" + daysRead);
            return w;
        } catch (Throwable t) {
            FileLog.i("Morning weekly skip: read fail");
            return null;
        }
    }

    /** v635: 位置采样——取一次最近位置（v1135 起
     * 精确定位口径，存档仍取 3 位小数网格键、只学
     * 地名不存轨迹），攒样本学「家」：凌晨 0-5 点出现
     * 最多的点（≥3 次）算家。结果存 flymebobo_places
     * （placeNow；学习家落 learnedHomeKey/learned-
     * HomeText，无手动家时才镜像 homeKey/homeText
     * 作判定身份，v1140），喂给 AI 记忆更新。权限
     * 没给或拿不到位置就静默跳过。NS 的 AI 分析路径
     * 也会调（3 小时节流），样本才攒得起来。 */
    public static void samplePlace(Context ctx) {
        // v1138: 到家提醒借采样节拍——每次采样调用
        // 先戳一下 SystemUI 侧的到家边沿检查（判定
        // 与播报链都在那侧，本进程只发广播、不碰
        // VoiceAnnouncer 本体，仿 ACTION_VCODE_AI_
        // RESULT 的跨进程叫法）。放在权限/节流检查
        // 之前：WiFi 路判定不需要定位权限，采样被
        // 节流跳过时边沿也该照常查。
        try {
            android.content.Intent poke =
                    new android.content.Intent(
                            "com.chenan.flymebobo"
                                    + ".HOME_REMIND_CHECK");
            poke.setPackage("com.android.systemui");
            ctx.sendBroadcast(poke);
        } catch (Throwable ignored) {
        }
        // v1151: 安全区「位置采样学习」门（预览定
        // 稿）。v1153: 逐项撤掉、只读安全开关——
        // 安全开时，位置采样学习整件停（样本不
        // 采、地名不学）。上方到家边沿戳不归采样、
        // 照常发（判定引擎的证据收集是功能判定、
        // 不是学习素材，不归此门）。
        // v1358（wei 2026-12-23：安全开关取消，
        // AI 总开关开了默认全部给予）：门改读 AI
        // 总开关——AI 关时采样学习整件停。
        if (!FeatureFlags.aiEnabled) {
            return;
        }
        try {
            if (!hasLocPerm(ctx)) {
                return;
            }
            android.content.SharedPreferences places =
                    ctx.getSharedPreferences(
                            "flymebobo_places",
                            Context.MODE_PRIVATE);
            long now = System.currentTimeMillis();
            if (now - places.getLong("lastSampleAt", 0)
                    < 3L * 3600000L) {
                return;
            }
            android.location.LocationManager lm =
                    (android.location.LocationManager)
                            ctx.getSystemService(
                                    Context.LOCATION_SERVICE);
            if (lm == null) {
                return;
            }
            // v1135: 三路 last-known 按精度择优（相
            // 同取最新）；只给大概权限时网络点照样
            // 入选走兜底。
            android.location.Location loc = null;
            String[] sampleProviders = {
                    android.location.LocationManager
                            .GPS_PROVIDER,
                    android.location.LocationManager
                            .NETWORK_PROVIDER,
                    android.location.LocationManager
                            .PASSIVE_PROVIDER};
            for (String pr : sampleProviders) {
                try {
                    android.location.Location l =
                            lm.getLastKnownLocation(pr);
                    if (l != null && (loc == null
                            || accOf(l) < accOf(loc)
                            || (accOf(l) == accOf(loc)
                                    && l.getTime()
                                            > loc
                                                    .getTime()))) {
                        loc = l;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (loc == null || now - loc.getTime()
                    > 24L * 3600000L) {
                return;
            }
            double la = Math.round(
                    loc.getLatitude() * 1000.0) / 1000.0;
            double lo = Math.round(
                    loc.getLongitude() * 1000.0) / 1000.0;
            String key = la + "," + lo;
            org.json.JSONArray arr;
            try {
                arr = new org.json.JSONArray(
                        places.getString("samples", "[]"));
            } catch (Throwable t) {
                arr = new org.json.JSONArray();
            }
            org.json.JSONObject one =
                    new org.json.JSONObject();
            one.put("t", now);
            one.put("k", key);
            arr.put(one);
            while (arr.length() > 80) {
                arr.remove(0);
            }
            android.content.SharedPreferences.Editor ed =
                    places.edit();
            ed.putString("samples", arr.toString());
            ed.putLong("lastSampleAt", now);
            // 现在的地名（按点缓存反查）
            // v1136: 产名统一走 geocodeLabel 全址
            // 解析（街道级）——旧缓存里存的可能是
            // 区级粗名，无条件以全址结果为准覆盖；
            // 全址失败（占位「当前位置」）才保留
            // 旧缓存值兜底。
            String geoKey = "geo:" + key;
            String placeText = places.getString(geoKey,
                    "");
            String full = geocodeLabel(ctx, la, lo);
            if (full != null && !full.isEmpty()
                    && !"当前位置".equals(full)) {
                placeText = full;
                ed.putString(geoKey, placeText);
            }
            if (!placeText.isEmpty()) {
                ed.putString("placeNow", placeText);
            }
            // 学家：凌晨样本最多的点
            java.util.Map<String, Integer> night =
                    new java.util.HashMap<>();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o =
                        arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                java.util.Calendar c =
                        java.util.Calendar.getInstance();
                c.setTimeInMillis(o.optLong("t", 0));
                int h = c.get(
                        java.util.Calendar.HOUR_OF_DAY);
                if (h >= 0 && h < 5) {
                    String k = o.optString("k", "");
                    Integer n = night.get(k);
                    night.put(k, n == null ? 1 : n + 1);
                }
            }
            String learnKey = null;
            int learnN = 2;
            for (java.util.Map.Entry<String, Integer> e
                    : night.entrySet()) {
                if (e.getValue() > learnN) {
                    learnN = e.getValue();
                    learnKey = e.getKey();
                }
            }
            // v1140（wei 定）：家的判定身份——手
            // 动设的优先，自动学习的只作辅助。手
            // 动家在场（homeManualKey 已设）时，
            // 学家永不改写判定身份字段（homeKey/
            // homeText 与 homeWifi 记录），不论学
            // 习点离手动家多远——v1137 的 ≤半径
            // 同址保护、v1139 的 60 米联动在这一
            // 环作废（判定半径本身仍 60 米、不
            // 动）：v1139 后凌晨学习点飘移 60 米
            // 外即可接管手动家、连带顶掉其 WiFi
            // 记录，wei 不接受。学家改落自己的独
            // 立台账键 learnedHomeKey/learned-
            // HomeText，与手动身份不共用键：没有
            // 手动家时才把学习成果镜像进 homeKey/
            // homeText 作判定回落（现行无手动家
            // 口径）；有手动家时学习成果不参与判
            // 定身份，只作采样台账展示（记忆本
            // 「自动学习」行）。真搬家靠用户重新
            // 手动设家（设家整体替换身份+WiFi），
            // 学习永不代劳。每次学家求值打一行
            // 回执（段末 FileLog），分因自证。
            String manualKey = places.getString(
                    "homeManualKey", "");
            boolean hasManual = manualKey != null
                    && !manualKey.isEmpty();
            String curHomeKey = places.getString(
                    "homeKey", "");
            String curLearnKey = places.getString(
                    "learnedHomeKey", "");
            String learnWhy;
            if (learnKey == null) {
                learnWhy = "idle winner=none"
                        + " manual="
                        + (hasManual ? "y" : "n");
            } else {
                boolean learnChanged = !learnKey
                        .equals(curLearnKey);
                boolean judgeChanged = !hasManual
                        && !learnKey.equals(
                                curHomeKey);
                String learnText = null;
                if (learnChanged || judgeChanged) {
                    // 产名同走 geocodeLabel 全址
                    // 解析；占位「当前位置」视同空。
                    String[] parts = learnKey
                            .split(",");
                    learnText = geocodeLabel(ctx,
                            Double.parseDouble(
                                    parts[0]),
                            Double.parseDouble(
                                    parts[1]));
                    if ("当前位置".equals(
                            learnText)) {
                        learnText = "";
                    }
                }
                if (learnChanged) {
                    ed.putString("learnedHomeKey",
                            learnKey);
                    if (learnText != null
                            && !learnText.isEmpty()) {
                        ed.putString(
                                "learnedHomeText",
                                learnText);
                    }
                }
                if (hasManual) {
                    // 护手动：判定身份字段一概不碰。
                    learnWhy = "manual-protected"
                            + " manual=" + manualKey
                            + " learned=" + learnKey
                            + (learnChanged
                                    ? " learned-updated"
                                    : " learned-same");
                } else if (judgeChanged) {
                    ed.putString("homeKey",
                            learnKey);
                    if (learnText != null
                            && !learnText.isEmpty()) {
                        ed.putString("homeText",
                                learnText);
                    }
                    learnWhy = "no-manual adopted"
                            + " learned=" + learnKey
                            + " name="
                            + (learnText == null
                                    ? "" : learnText);
                } else {
                    learnWhy = "no-manual"
                            + " learned=" + learnKey
                            + (learnChanged
                                    ? " learned-updated"
                                    : " no-change");
                }
            }
            // v1141: 学工作——白天（9-18 时）样本
            // 最多的点（≥3 次）算工作地点，与家
            // 同一套规矩：手动设的工作（workManu-
            // alKey 在场）永不被学习改写判定身份，
            // 学习成果落独立键 learnedWorkKey/
            // learnedWorkText，无手动工作时才镜像
            // 进 workKey/workText 作判定身份。家
            // 点（判定家与学习家）不算工作候选。
            java.util.Map<String, Integer> day =
                    new java.util.HashMap<>();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o =
                        arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                java.util.Calendar dc =
                        java.util.Calendar.getInstance();
                dc.setTimeInMillis(o.optLong("t", 0));
                int dh = dc.get(
                        java.util.Calendar.HOUR_OF_DAY);
                if (dh >= 9 && dh <= 18) {
                    String k = o.optString("k", "");
                    Integer n = day.get(k);
                    day.put(k, n == null ? 1 : n + 1);
                }
            }
            String workLearnKey = null;
            int workLearnN = 2;
            for (java.util.Map.Entry<String, Integer> e
                    : day.entrySet()) {
                String k = e.getKey();
                if (k.equals(curHomeKey)
                        || k.equals(curLearnKey)) {
                    continue;
                }
                if (e.getValue() > workLearnN) {
                    workLearnN = e.getValue();
                    workLearnKey = k;
                }
            }
            String workManualKey = places.getString(
                    "workManualKey", "");
            boolean hasWorkManual = workManualKey != null
                    && !workManualKey.isEmpty();
            String curWorkKey = places.getString(
                    "workKey", "");
            String curWorkLearnKey = places.getString(
                    "learnedWorkKey", "");
            String workWhy;
            if (workLearnKey == null) {
                workWhy = "idle winner=none manual="
                        + (hasWorkManual ? "y" : "n");
            } else {
                boolean wLearnChanged = !workLearnKey
                        .equals(curWorkLearnKey);
                boolean wJudgeChanged = !hasWorkManual
                        && !workLearnKey.equals(
                                curWorkKey);
                String workLearnText = null;
                if (wLearnChanged || wJudgeChanged) {
                    String[] parts = workLearnKey
                            .split(",");
                    workLearnText = geocodeLabel(ctx,
                            Double.parseDouble(
                                    parts[0]),
                            Double.parseDouble(
                                    parts[1]));
                    if ("当前位置".equals(
                            workLearnText)) {
                        workLearnText = "";
                    }
                }
                if (wLearnChanged) {
                    ed.putString("learnedWorkKey",
                            workLearnKey);
                    if (workLearnText != null
                            && !workLearnText.isEmpty()) {
                        ed.putString(
                                "learnedWorkText",
                                workLearnText);
                    }
                }
                if (hasWorkManual) {
                    workWhy = "manual-protected"
                            + " manual=" + workManualKey
                            + " learned=" + workLearnKey
                            + (wLearnChanged
                                    ? " learned-updated"
                                    : " learned-same");
                } else if (wJudgeChanged) {
                    ed.putString("workKey",
                            workLearnKey);
                    if (workLearnText != null
                            && !workLearnText.isEmpty()) {
                        ed.putString("workText",
                                workLearnText);
                    }
                    workWhy = "no-manual adopted"
                            + " learned=" + workLearnKey
                            + " name="
                            + (workLearnText == null
                                    ? "" : workLearnText);
                } else {
                    workWhy = "no-manual"
                            + " learned=" + workLearnKey
                            + (wLearnChanged
                                    ? " learned-updated"
                                    : " no-change");
                }
            }
            FileLog.i("Morning learn-work " + workWhy);
            FileLog.i("Morning learn-home "
                    + learnWhy);
            ed.apply();
            // v1136: 顺手给已存的无名/粗名家条目
            // 补一次全址名（内部有冷却，采样节流
            // 之外不会频发）。
            backfillHomeName(ctx);
            // v1141: 采样顺手把工作巡检链补排一
            // 次——学到工作地点后链能自起；已有闹
            // 钟时只是同键覆写，无副作用。
            scheduleWorkTick(ctx);
        } catch (Throwable ignored) {
        }
    }

    /** v1086: 手动设家结果（setHomeHere 填写）。 */
    public static final class HomeHere {
        /** 反查到的地名（不到为 ""）。 */
        public String placeName = "";
        /** 当时连着的 WiFi 是否记上了。 */
        public boolean wifiRecorded;
        /** 记下的 WiFi 名（SSID，读不到名为 ""）。 */
        public String wifiName = "";
    }

    public static final int SET_HOME_OK = 0;
    public static final int SET_HOME_NO_PERMISSION = 1;
    public static final int SET_HOME_NO_FIX = 2;
    /** v1136: 只有大概位置授权（粗授有、精确授
     * 无）——设家要精确，单独成码让 UI 明说并拉
     * 起精确授权，不再混进 NO_FIX 的含糊文案。 */
    public static final int SET_HOME_NEED_PRECISE = 3;
    /** v1136: 系统定位开关关着——单独成码，UI
     * 提示去开开关，与「信号不好」分开说。 */
    public static final int SET_HOME_LOCATION_OFF = 4;

    /** v1086（wei 点的快速法）：把当前位置直接定
     * 为「家」——记忆本位置组的「将当前位置设为
     * 家」按钮调它（须在后台线程调：现取定位 + 反
     * 查地名都走网络/等待）。
     * v1136（wei 令）取位改主动现取：用户主动点
     * 的入口不许默默拿陈旧 last-known 糊弄——先
     * GPS+网络双路单次请求现取一次（总等 15 秒、
     * 窗内精度择优、≤50m 提前收工），现取失败/
     * 超时才回落 last-known 三路精度择优（回落仍
     * 守旧门：旧过 3 小时不要、精度自报 >1km 不
     * 要），回落与否在回执里标 src。失败先分因：
     * 无授权 NO_PERMISSION / 只大概授权 NEED_
     * PRECISE / 定位关 LOCATION_OFF / 真取不到
     * NO_FIX，UI 按码给话。产名统一走 geocode-
     * Label 全址解析（与天气同套，v1136 起全工
     * 程产地名只此一套）。写入与学习管线完全同
     * 一形状：坐标取 3 位小数网格键，homeKey /
     * homeText / geo:<点> 落 flymebobo_places；
     * 另记 homeManualKey=<同键> 作「手动设定」
     * 标记——v1140 起标记在场即手动身份：学家
     * 永不改写判定身份（见 samplePlace 学家
     * 段），手动身份只被下一次手动设家整体替
     * 换，学习永不代劳。同
     * 时记当时连着的 WiFi（homeWifiBssid 以
     * BSSID 为准、homeWifiSsid 存显示名），供到
     * 家破例先走 WiFi 判定；没连/读不到就摘掉旧
     * WiFi 记录、只存坐标（out.wifiRecorded=
     * false）。只落本机台账、不外送。 */
    public static int setHomeHere(Context ctx,
            HomeHere out) {
        return setPlaceHere(ctx, out, "home");
    }

    /** v1141: 手动设工作——与设家同一条链（现
     * 取精确 + 全址产名 + 记 WiFi），只换落账前
     * 缀 work（workKey / workText / workManual-
     * Key / workWifiBssid / workWifiSsid），作
     * 工作锚点（下班学习 / 通勤 / 下班提醒）。
     * 结果码与 out 形状与设家共用。 */
    public static int setWorkHere(Context ctx,
            HomeHere out) {
        return setPlaceHere(ctx, out, "work");
    }

    /** 设家本体（v1141 起与设工作共用）：prefix
     * 定落账键前缀（home / work），其余取位、分
     * 因、产名、记 WiFi 的口径两边逐字一致。 */
    private static int setPlaceHere(Context ctx,
            HomeHere out, final String prefix) {
        int gpsCand = 0;
        int netCand = 0;
        int lkCand = 0;
        try {
            // v1136 分因先行：无授权与只有大概授
            // 权分开报——旧版两者都放行到取点、失
            // 败全压成 NO_FIX，UI 只能说「信号不
            // 好」，把当场能解决的缺授权藏了。
            boolean fine = ctx.checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_FINE_LOCATION)
                    == android.content.pm
                            .PackageManager
                            .PERMISSION_GRANTED;
            boolean coarse = ctx.checkSelfPermission(
                    android.Manifest.permission
                            .ACCESS_COARSE_LOCATION)
                    == android.content.pm
                            .PackageManager
                            .PERMISSION_GRANTED;
            if (!fine && !coarse) {
                logSetPlace(prefix, "NO_PERMISSION", "none",
                        null, 0, 0, 0);
                return SET_HOME_NO_PERMISSION;
            }
            if (!fine) {
                logSetPlace(prefix, "NEED_PRECISE", "none",
                        null, 0, 0, 0);
                return SET_HOME_NEED_PRECISE;
            }
            android.location.LocationManager lm =
                    (android.location.LocationManager)
                            ctx.getSystemService(
                                    Context.LOCATION_SERVICE);
            if (lm == null) {
                logSetPlace(prefix, "NO_FIX", "none", null,
                        0, 0, 0);
                return SET_HOME_NO_FIX;
            }
            if (!locationEnabled(lm)) {
                logSetPlace(prefix, "LOCATION_OFF", "none",
                        null, 0, 0, 0);
                return SET_HOME_LOCATION_OFF;
            }
            // v1136 主动现取：双路单次请求现拿一
            // 次（15 秒窗、精度择优）；现取的点是
            // 当刻真位置，不再过 last-known 的旧
            // 门。现取无果才回落 last-known 三路
            // 精度择优（旧门 3h / >1km 不要，只
            // 用于回落）。
            int[] cand = new int[2];
            android.location.Location best =
                    freshFixForHome(lm, cand);
            gpsCand = cand[0];
            netCand = cand[1];
            String src;
            if (best != null) {
                src = android.location.LocationManager
                        .GPS_PROVIDER.equals(
                                best.getProvider())
                        ? "fresh-gps" : "fresh-net";
            } else {
                String[] providers = {
                        android.location.LocationManager
                                .GPS_PROVIDER,
                        android.location.LocationManager
                                .NETWORK_PROVIDER,
                        android.location.LocationManager
                                .PASSIVE_PROVIDER};
                for (String pr : providers) {
                    try {
                        android.location.Location l =
                                lm.getLastKnownLocation(
                                        pr);
                        if (l == null) {
                            continue;
                        }
                        lkCand++;
                        if (best == null
                                || accOf(l)
                                        < accOf(best)
                                || (accOf(l)
                                        == accOf(best)
                                        && l.getTime()
                                                > best
                                                        .getTime())) {
                            best = l;
                        }
                    } catch (Throwable ignored) {
                    }
                }
                long now =
                        System.currentTimeMillis();
                if (best == null || now - best.getTime()
                        > 3L * 3600000L
                        || (best.hasAccuracy()
                                && best.getAccuracy()
                                        > 1000f)) {
                    logSetPlace(prefix, "NO_FIX", "none",
                            null, gpsCand, netCand,
                            lkCand);
                    return SET_HOME_NO_FIX;
                }
                src = "lastknown";
            }
            double la = Math.round(
                    best.getLatitude() * 1000.0)
                    / 1000.0;
            double lo = Math.round(
                    best.getLongitude() * 1000.0)
                    / 1000.0;
            String key = la + "," + lo;
            android.content.SharedPreferences places =
                    ctx.getSharedPreferences(
                            "flymebobo_places",
                            Context.MODE_PRIVATE);
            // 地名：v1136 起统一走 geocodeLabel
            // 全址解析（街道级，与天气同套）；它
            // 失败时返回占位「当前位置」，这时才
            // 退台账里同点的旧缓存（可能只是区级
            // 名，聊胜于无），再没有就留空等补名。
            String name = geocodeLabel(ctx, la, lo);
            if (name == null || name.isEmpty()
                    || "当前位置".equals(name)) {
                name = places.getString(
                        "geo:" + key, "");
            }
            if (name == null) {
                name = "";
            }
            String[] wifi = currentWifi(ctx);
            android.content.SharedPreferences.Editor
                    ed = places.edit();
            ed.putString(prefix + "Key", key);
            ed.putString(prefix + "Text", name);
            ed.putString(prefix + "ManualKey", key);
            if (!name.isEmpty()) {
                ed.putString("geo:" + key, name);
            }
            if (wifi != null) {
                ed.putString(prefix + "WifiBssid",
                        wifi[0]);
                ed.putString(prefix + "WifiSsid", wifi[1]);
            } else {
                ed.remove(prefix + "WifiBssid");
                ed.remove(prefix + "WifiSsid");
            }
            // v1146: 手动重设地点 = 身份基准重
            // 置——该地点的判定中心校准清零，
            // 双频学习集合、WiFi 扫描指纹、基
            // 站指纹、蓝牙指纹、气压基线一并
            // 清（都是旧地点的证据，留着会在
            // 新地点误投在场票）。家/工作同规
            // 矩、只清本 prefix 的键。
            ed.remove(prefix + "AnchorOff");
            ed.remove(prefix + "WifiBssidSet");
            ed.remove(prefix + "BssidCand");
            ed.putInt(prefix + "BssidCandCount",
                    0);
            ed.remove(prefix + "WifiFp");
            ed.putInt(prefix + "WifiFpSamples", 0);
            ed.putInt(prefix + "WifiFpHits", 0);
            ed.remove(prefix + "CellDays");
            ed.remove(prefix + "BtFp");
            // v1165: 手动登记基线是旧地点的环
            // 境证据，身份点重设时随学习证据一
            // 并清（基线只许用户手动动作改写：
            // 重登刷新、重设地点清除；自动学习
            // 与纠正路径永远不碰，见
            // VoiceAnnouncer.placeManSet）。
            // v1166: 登记连接 BSSID（铁证集来
            // 源之一）同为旧地点环境证据，一
            // 并清。
            // v1170: 登记账已迁册 flymebobo_
            // manreg——上面 v1165/v1166 那组
            // 对本册（places）的 Man* remove
            // 随迁摘除（旧册残留不再读、留着
            // 无害），清除落点改到新册，在
            // 本次 commit 之后单独执行（见
            // 下方 ManReg clear 段）。
            ed.remove(prefix + "BaroStats");
            ed.remove(prefix + "VerdictAwaySince");
            ed.commit();
            // v1170: 新册清除——摘掉本 prefix
            // 的 Man* 五键，并同写迁移标记：
            // 新册已被清除动作接管，旧册里可
            // 能残留的旧登记永不再被迁移逻辑
            // 抄回复活。
            try {
                android.content.SharedPreferences
                        msp = ManRegFile.prefs(ctx);
                if (msp != null) {
                    msp.edit()
                            .remove(prefix
                                    + "ManCellFp")
                            .remove(prefix
                                    + "ManWifiFp")
                            .remove(prefix
                                    + "ManBtFp")
                            .remove(prefix
                                    + "ManWifiBssid")
                            .remove(prefix
                                    + "ManRegAt")
                            .putBoolean(
                                    ManRegFile
                                            .MIGRATED_KEY,
                                    true)
                            .commit();
                    FileLog.i("ManReg clear"
                            + " place=" + prefix
                            + " why=identity-reset"
                            + " pid="
                            + ManRegFile.myPid()
                            + " proc="
                            + ManRegFile.procName());
                }
            } catch (Throwable ignored) {
            }
            FileLog.i("Morning manual " + prefix
                    + " evidence reset (v1146)");
            if (out != null) {
                out.placeName = name;
                out.wifiRecorded = wifi != null;
                out.wifiName = wifi == null ? ""
                        : wifi[1];
            }
            FileLog.i("Morning manual " + prefix
                    + " set key="
                    + key + " name=" + name + " wifi="
                    + (wifi == null ? "none"
                            : wifi[0]));
            if ("work".equals(prefix)) {
                // v1141: 设工作成功即把巡检链武装
                // 起来（在司/离司/通勤学习靠它）。
                scheduleWorkTick(ctx);
            }
            logSetPlace(prefix, "OK", src, best, gpsCand,
                    netCand, lkCand);
            return SET_HOME_OK;
        } catch (Throwable t) {
            FileLog.i("Morning manual " + prefix
                    + " set fail "
                    + t);
            logSetPlace(prefix, "NO_FIX", "none", null,
                    gpsCand, netCand, lkCand);
            return SET_HOME_NO_FIX;
        }
    }

    /** v1136: 设家回执——每次尝试一行：结果 +
     * fix 来源（fresh-gps / fresh-net / lastknown
     * / none）+ 采用点精度与年龄 + 各路候选数，
     * App 侧 FileLog 可导出对账。 */
    private static void logSetPlace(String prefix,
            String result,
            String src, android.location.Location loc,
            int gpsCand, int netCand, int lkCand) {
        try {
            String acc = "-";
            String age = "-";
            if (loc != null) {
                acc = loc.hasAccuracy()
                        ? String.valueOf(Math.round(
                                loc.getAccuracy()))
                        : "na";
                age = String.valueOf(
                        System.currentTimeMillis()
                                - loc.getTime());
            }
            FileLog.i("Morning set-" + prefix
                    + " result="
                    + result + " src=" + src
                    + " acc=" + acc + " ageMs=" + age
                    + " cand[gps=" + gpsCand
                    + ",net=" + netCand
                    + ",lk=" + lkCand + "]");
        } catch (Throwable ignored) {
        }
    }

    /** v1136: 系统定位总开关是否开着（判不出就
     * 当开着，别误拦）。 */
    private static boolean locationEnabled(
            android.location.LocationManager lm) {
        try {
            if (android.os.Build.VERSION.SDK_INT
                    >= 28) {
                return lm.isLocationEnabled();
            }
        } catch (Throwable ignored) {
        }
        try {
            return lm.isProviderEnabled(
                    android.location.LocationManager
                            .GPS_PROVIDER)
                    || lm.isProviderEnabled(
                            android.location.LocationManager
                                    .NETWORK_PROVIDER);
        } catch (Throwable t) {
            return true;
        }
    }

    /** v1136: 手动设家专用主动现取——GPS+网络
     * 双路单次请求同时挂监听，总等 15 秒，窗内
     * 按精度择优（后到更准的覆盖先到的），拿到
     * ≤50m 的点提前收工。返回 null 表示窗内一
     * 个点都没来。candOut[0]/[1] 回填两路各到
     * 过几个点（回执对账用）。须在后台线程调。 */
    private static android.location.Location
            freshFixForHome(
                    android.location.LocationManager lm,
                    final int[] candOut) {
        final java.util.concurrent.CountDownLatch
                latch = new java.util.concurrent
                        .CountDownLatch(1);
        final android.location.Location[] best =
                new android.location.Location[1];
        android.os.HandlerThread ht =
                new android.os.HandlerThread(
                        "set-home-loc");
        ht.start();
        android.location.LocationListener ll =
                new android.location.LocationListener() {
                    @Override
                    public void onLocationChanged(
                            android.location.Location l) {
                        if (l == null) {
                            return;
                        }
                        if (candOut != null) {
                            if (android.location
                                    .LocationManager
                                    .GPS_PROVIDER
                                    .equals(l
                                            .getProvider())) {
                                candOut[0]++;
                            } else if (android.location
                                    .LocationManager
                                    .NETWORK_PROVIDER
                                    .equals(l
                                            .getProvider())) {
                                candOut[1]++;
                            }
                        }
                        if (best[0] == null
                                || accOf(l)
                                        < accOf(best[0])) {
                            best[0] = l;
                        }
                        if (l.hasAccuracy()
                                && l.getAccuracy()
                                        <= 50f) {
                            latch.countDown();
                        }
                    }
                };
        boolean any = false;
        String[] singles = {
                android.location.LocationManager
                        .GPS_PROVIDER,
                android.location.LocationManager
                        .NETWORK_PROVIDER};
        for (String pr : singles) {
            try {
                lm.requestSingleUpdate(pr, ll,
                        ht.getLooper());
                any = true;
            } catch (Throwable ignored) {
            }
        }
        if (any) {
            try {
                latch.await(15,
                        java.util.concurrent
                                .TimeUnit.SECONDS);
            } catch (Throwable ignored) {
            }
        }
        try {
            lm.removeUpdates(ll);
        } catch (Throwable ignored) {
        }
        try {
            ht.quitSafely();
        } catch (Throwable ignored) {
        }
        return best[0];
    }

    /** v1136: 家地名补名——台账里有 homeKey 但
     * homeText 为空（落家时反查失败）或仍是旧的
     * 区级粗名时，用 geocodeLabel 全址解析重查，
     * 不同就回填 homeText + geo: 缓存。记忆本打
     * 开与位置采样各调一次（须在后台线程）；进
     * 行中/10 分钟冷却内直接返回 false 防抖。补
     * 上返回 true（调用方据此刷页）。 */
    private static final java.util.concurrent.atomic
            .AtomicBoolean HOME_NAME_FILLING =
            new java.util.concurrent.atomic
                    .AtomicBoolean(false);
    private static volatile long lastHomeNameTryMs =
            0;

    public static boolean backfillHomeName(
            Context ctx) {
        android.content.SharedPreferences places =
                ctx.getSharedPreferences(
                        "flymebobo_places",
                        Context.MODE_PRIVATE);
        String homeKey = places.getString("homeKey",
                "");
        if (homeKey == null || homeKey.isEmpty()) {
            return false;
        }
        if (!HOME_NAME_FILLING.compareAndSet(false,
                true)) {
            return false;
        }
        try {
            long now = System.currentTimeMillis();
            if (now - lastHomeNameTryMs
                    < 10L * 60000L) {
                return false;
            }
            lastHomeNameTryMs = now;
            String[] parts = homeKey.split(",");
            if (parts.length != 2) {
                return false;
            }
            double la = Double.parseDouble(parts[0]);
            double lo = Double.parseDouble(parts[1]);
            String label = geocodeLabel(ctx, la, lo);
            if (label == null || label.isEmpty()
                    || "当前位置".equals(label)) {
                return false;
            }
            String cur = places.getString("homeText",
                    "");
            if (label.equals(cur)) {
                return false;
            }
            android.content.SharedPreferences.Editor
                    ed = places.edit();
            ed.putString("homeText", label);
            ed.putString("geo:" + homeKey, label);
            ed.apply();
            FileLog.i("Morning home name backfilled "
                    + "key=" + homeKey + " name="
                    + label);
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            HOME_NAME_FILLING.set(false);
        }
    }

    /** v1086: 当前连着的 WiFi——返回 {BSSID 小
     * 写, SSID 显示名}；没连/读不到/BSSID 被系
     * 统打码返回 null。只读当前连接状态、不扫
     * 描周边。SSID 读不到名时给 ""（BSSID 仍有
     * 效）。 */
    private static String[] currentWifi(Context ctx) {
        try {
            android.net.wifi.WifiManager wm =
                    (android.net.wifi.WifiManager) ctx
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
            String bssid = wi.getBSSID();
            if (bssid == null) {
                return null;
            }
            bssid = bssid.trim().toLowerCase(
                    java.util.Locale.US);
            if (bssid.isEmpty()
                    || bssid.equals(
                            "02:00:00:00:00:00")) {
                return null;
            }
            String ssid = wi.getSSID();
            if (ssid != null) {
                ssid = ssid.trim();
                if (ssid.length() >= 2
                        && ssid.startsWith("\"")
                        && ssid.endsWith("\"")) {
                    ssid = ssid.substring(1,
                            ssid.length() - 1);
                }
                if (ssid.equals("<unknown ssid>")) {
                    ssid = "";
                }
            } else {
                ssid = "";
            }
            return new String[]{bssid, ssid};
        } catch (Throwable t) {
            return null;
        }
    }

    /* v1136: reversePlace（BigDataCloud 只拼
     * city+locality 的区级反查）已退役删除——全
     * 工程由坐标产地名统一走 geocodeLabel（系统
     * Geocoder 街道段 + Nominatim 补腿的全址解
     * 析）。原三处调用（采样 placeText / 学家
     * homeText / 手动设家）均已改调 geocodeLabel。 */

    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection)
                new URL(url).openConnection();
        // v971: 超时给足到 10s/10s（原 8s 单发一抖就
        // 死）；并显式查 HTTP 状态码——非 2xx 直接带
        // 码抛错，免得失败原因被 getInputStream 的模
        // 糊异常吞掉。
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        c.setRequestProperty("User-Agent",
                "flymebobo-morning");
        int status = c.getResponseCode();
        if (status < 200 || status >= 300) {
            throw new java.io.IOException(
                    "HTTP " + status + " @ "
                            + c.getURL().getHost());
        }
        BufferedReader in = new BufferedReader(
                new InputStreamReader(c.getInputStream(),
                        "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String ln;
        while ((ln = in.readLine()) != null) {
            sb.append(ln);
        }
        in.close();
        return sb.toString();
    }
    // ============ v1141: 工作 / 下班 / 通勤 ============
    // wei 逐句点定的链：工作地址与家平行（手动优
    // 先、学习辅助、WiFi 先行 + 坐标 60 米判
    // 定）；每日离司时刻落定成下班时间、维护通
    // 常值活估计（近 14 天中位/四分位，>=3 天才
    // 下结论、随作息漂移持续更新）；下班提前提
    // 醒治理并入主动提醒（开关从属 aiNudge、文
    // 案走说话组下班词、只闪不语音），且没有固
    // 定提前量——巡检窗口由学到的下班分布派
    // 生，窗口内何时开口、说什么由 NS 侧 AI 临
    // 场决定，无事可说就沉默。通勤只学与展示
    // （家<->公司两段出发/到达/耗时 + 通常值），
    // 提醒怎么用等 wei 后话，读口在 workFacts-
    // Text。状态全落 flymebobo_places（work-
    // State / workArriveAt / workDepartCandAt /
    // workVisitedDate / workOffHistory / work-
    // OffUsualMin / workOffQ1Min / workOff-
    // Samples / workRemindDate / workRemind-
    // DeclinedAt / homeState / commuteLeg /
    // commuteLegAt / commuteHomeCandAt /
    // commuteHistory / commuteOutUsualMin /
    // commuteHwDurMin / commuteWhDurMin /
    // commuteHomeArrUsualMin / commuteSamples /
    // workTrafficAt / workTrafficText /
    // workTrafficMatter）。

    private static final int WORK_TICK_REQ = 7721;

    private static String hhmmOfMs(long ms) {
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        c.setTimeInMillis(ms);
        return String.format(java.util.Locale.US,
                "%02d:%02d",
                c.get(java.util.Calendar.HOUR_OF_DAY),
                c.get(java.util.Calendar.MINUTE));
    }

    /** v1143: 心语引擎内共用的分钟→时刻短名。 */
    static String hhmm(int min) {
        return hhmmOfMin(min);
    }

    /** v1143: 引擎内共用的日期短名（M月d日）。 */
    static String dayLabel(long ms) {
        return new java.text.SimpleDateFormat(
                "M月d日", java.util.Locale.CHINA)
                        .format(new java.util.Date(ms));
    }

    private static String hhmmOfMin(int min) {
        if (min < 0) {
            return "--:--";
        }
        return String.format(java.util.Locale.US,
                "%02d:%02d", min / 60, min % 60);
    }

    private static String dateOfMs(long ms) {
        return new SimpleDateFormat("yyyy-MM-dd",
                Locale.US).format(
                        new java.util.Date(ms));
    }

    private static int minutesOfDayMs(long ms) {
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        c.setTimeInMillis(ms);
        return c.get(java.util.Calendar.HOUR_OF_DAY)
                * 60
                + c.get(java.util.Calendar.MINUTE);
    }

    private static double[] parsePlaceKeyStr(
            String key) {
        try {
            if (key == null) {
                return null;
            }
            String[] parts = key.split(",");
            if (parts.length != 2) {
                return null;
            }
            return new double[]{
                    Double.parseDouble(parts[0]),
                    Double.parseDouble(parts[1])};
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1141: 三路 last-known 按精度择优（与
     * samplePlace 同口径）；无权限/无点回
     * null。只读缓存点、不主动现取——巡检节拍
     * 要轻，不许为它点亮 GPS。 */
    private static android.location.Location
            bestLastKnownFix(Context ctx) {
        try {
            if (!hasLocPerm(ctx)) {
                return null;
            }
            android.location.LocationManager lm =
                    (android.location.LocationManager)
                            ctx.getSystemService(
                                    Context
                                            .LOCATION_SERVICE);
            if (lm == null) {
                return null;
            }
            android.location.Location loc = null;
            String[] providers = {
                    android.location.LocationManager
                            .GPS_PROVIDER,
                    android.location.LocationManager
                            .NETWORK_PROVIDER,
                    android.location.LocationManager
                            .PASSIVE_PROVIDER};
            for (String pr : providers) {
                try {
                    android.location.Location l =
                            lm.getLastKnownLocation(
                                    pr);
                    if (l != null && (loc == null
                            || accOf(l) < accOf(loc)
                            || (accOf(l) == accOf(loc)
                                    && l.getTime()
                                            > loc
                                                    .getTime()))) {
                        loc = l;
                    }
                } catch (Throwable ignored) {
                }
            }
            return loc;
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1141: 锚点 WiFi 判定（与到家 WiFi 同口
     * 径）：1 = 连着锚点记下的 WiFi、0 = 记了
     * 但连的是别的、-1 = 无从判定（没记 WiFi /
     * 手动标记对不上 / 当前 WiFi 读不到）。WiFi
     * 记录只属于手动设的锚点（学习锚点没
     * 有 WiFi 记录、走坐标路）。 */
    private static int wifiVerdictFor(Context ctx,
            SharedPreferences places, String prefix) {
        try {
            String bssid = places.getString(
                    prefix + "WifiBssid", "");
            String manualKey = places.getString(
                    prefix + "ManualKey", "");
            String key = places.getString(
                    prefix + "Key", "");
            if (bssid == null || bssid.isEmpty()) {
                return -1;
            }
            if (manualKey == null
                    || manualKey.isEmpty()
                    || !manualKey.equals(key)) {
                return -1;
            }
            String[] cur = currentWifi(ctx);
            if (cur == null) {
                return -1;
            }
            return cur[0].equalsIgnoreCase(
                    bssid.trim()) ? 1 : 0;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** v1141: 锚点在场判定（家/工作共用）。
     * v1146: 家与工作一并改委托 VoiceAnnouncer
     * 的证据制三态判定引擎（按地点通用化：
     * WiFi 连接/扫描指纹、基站指纹、蓝牙指
     * 纹、坐标四组证据 + 气压复核，四组中两
     * 组同向算到达、三态、出门严口径与迟滞
     * 同家口径；每个地点各自的指纹库/锚点/
     * 自校准按 prefix 分键、互不串扰）。返回
     * 值同编码（1 在 / 0 确信不在 / -1 不确
     * 定）——下班学习、通勤段、在岗关怀、下
     * 班提醒一律吃这本三态账：不确定时不下
     * 结论、不触发。本函数的双路老口径（WiFi
     * 先行 + 坐标兜底）整套退役。 */
    static int anchorVerdict(Context ctx,
            SharedPreferences places, String prefix) {
        try {
            return VoiceAnnouncer.placeVerdict(ctx,
                    prefix);
        } catch (Throwable t) {
            return -1;
        }
    }

    /** v1141: 高德 Key（用户自备）——存
     * flymebobo_ai 的 amapKey（AiKey 加密、与
     * aiKey 同级），读时解密；没填回 ""。本串
     * 绝不进日志；flymebobo_ai 不在设置备份的
     * features 镜像内，天然不导出。 */
    public static String amapKey(Context ctx) {
        // v1150: 从设备先认主设备共享来的 Key
        // （配置共享：共享值在则以共享为准）。
        try {
            String shared = CfgShare.sharedAmapKey(
                    ctx);
            if (shared != null && !shared.isEmpty()) {
                return shared;
            }
        } catch (Throwable ignored) {
        }
        try {
            String enc = ctx.getSharedPreferences(
                    "flymebobo_ai",
                    Context.MODE_PRIVATE).getString(
                            "amapKey", "");
            if (enc != null && !enc.isEmpty()) {
                String plain = AiKey.decrypt(enc);
                // v1269: 存值在但解出空串别直接回——
                // decrypt 失败回 "" 不是 null（跨进
                // 程/跨 UID 钥匙串对不上就会这样），
                // 原 `plain != null` 恒真，种子永无
                // 机会，裁判腿静默 no-key；空串掉到
                // 底下的种子路。
                if (plain != null
                        && !plain.trim().isEmpty()) {
                    return plain.trim();
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    /** v1141: 今天接下来的安排（下班提醒素
     * 材）：日历里今天还没结束的第一件（开始时
     * 间在 45 分钟前之后、今晚 24 点之前），返
     * 回「HH:mm 标题」；没权限/没有回 ""。与
     * MemoryFacts.calendarFacts 同源，只取
     * 今天。 */
    static String todayRemainingSchedule(
            Context ctx) {
        android.database.Cursor cur = null;
        try {
            if (ctx.checkSelfPermission(
                    android.Manifest.permission
                            .READ_CALENDAR)
                    != android.content.pm
                            .PackageManager
                            .PERMISSION_GRANTED) {
                return "";
            }
            long now = System.currentTimeMillis();
            java.util.Calendar c =
                    java.util.Calendar.getInstance();
            c.set(java.util.Calendar.HOUR_OF_DAY,
                    23);
            c.set(java.util.Calendar.MINUTE, 59);
            c.set(java.util.Calendar.SECOND, 59);
            c.set(java.util.Calendar.MILLISECOND,
                    999);
            long end = c.getTimeInMillis();
            android.net.Uri.Builder ub = android
                    .provider.CalendarContract
                    .Instances.CONTENT_URI.buildUpon();
            android.content.ContentUris.appendId(ub,
                    now - 45L * 60000L);
            android.content.ContentUris.appendId(ub,
                    end);
            cur = ctx.getContentResolver().query(
                    ub.build(),
                    new String[]{
                            android.provider
                                    .CalendarContract
                                    .Instances.TITLE,
                            android.provider
                                    .CalendarContract
                                    .Instances.BEGIN},
                    null, null,
                    android.provider.CalendarContract
                            .Instances.BEGIN + " ASC");
            if (cur == null) {
                return "";
            }
            while (cur.moveToNext()) {
                String title = cur.getString(0);
                if (title == null
                        || title.trim().isEmpty()) {
                    continue;
                }
                return hhmmOfMs(cur.getLong(1))
                        + " " + title.trim();
            }
            return "";
        } catch (Throwable t) {
            return "";
        } finally {
            if (cur != null) {
                try {
                    cur.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** v1141: 学到的下班巡检窗口（当天分钟数
     * [起, 止]）：由近 14 天下班时间分布派
     * 生——起点 = 第一四分位 - 分布散布、止点
     * = 中位 + 散布（散布 = 中位 - 四分位，下
     * 限 10 分钟防分布退化成一个点）。样本 <3
     * 天回 null（还不下结论）。这里没有写死的
     * 提前量：窗口只是巡检范围，开口时刻由 AI
     * 在窗口内临场决定（wei 定：不许把提醒做
     * 成定点闹钟、也不许给固定提前量旋钮）。 */
    private static int[] workWindowMin(
            SharedPreferences places) {
        int usual = places.getInt("workOffUsualMin",
                -1);
        int q1 = places.getInt("workOffQ1Min", -1);
        int n = places.getInt("workOffSamples", 0);
        if (usual < 0 || q1 < 0 || n < 3) {
            return null;
        }
        int spread = Math.max(usual - q1, 10);
        return new int[]{
                Math.max(0, q1 - spread),
                Math.min(1439, usual + spread)};
    }

    private static boolean nearWorkWindow(
            SharedPreferences places, long now) {
        int[] w = workWindowMin(places);
        if (w == null) {
            return false;
        }
        int nowMin = minutesOfDayMs(now);
        return nowMin >= w[0] - 30
                && nowMin <= w[1];
    }

    /** v1141: 工作巡检排期（自续链）——没有工
     * 作地点就不排（设工作/学到工作/开机/早
     * 报/采样都会补排）。节拍按状态浮动：在
     * 司/通勤途中/窗口附近 15 分钟、白天其余
     * 30 分钟、深夜睡到 7 点。非精确闹钟即
     * 可：时间只是巡检节拍、不是提醒时刻。 */
    public static void scheduleWorkTick(
            Context ctx) {
        try {
            SharedPreferences places =
                    ctx.getSharedPreferences(
                            "flymebobo_places",
                            Context.MODE_PRIVATE);
            android.app.AlarmManager am =
                    (android.app.AlarmManager)
                            ctx.getSystemService(
                                    Context
                                            .ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent i = new Intent(ctx,
                    MorningReceiver.class);
            i.setAction(ACTION_WORK_TICK);
            android.app.PendingIntent pi =
                    android.app.PendingIntent
                            .getBroadcast(ctx,
                                    WORK_TICK_REQ, i,
                                    android.app
                                            .PendingIntent
                                            .FLAG_UPDATE_CURRENT
                                            | android.app
                                                    .PendingIntent
                                                    .FLAG_IMMUTABLE);
            String workKey = places.getString(
                    "workKey", "");
            String homeKeyS = places.getString(
                    "homeKey", "");
            if ((workKey == null
                    || workKey.isEmpty())
                    && (homeKeyS == null
                            || homeKeyS.isEmpty())) {
                // v1143: 没有家/工作锚点也要续链——
                // 本链自此是心语引擎的统一评估步点
                // （闲话挑时/账单订阅台账/设备关心都
                // 不靠锚点），只剩早报闹钟一个步点
                // 不够用。节拍放宽到 30 分钟、深夜
                // 睡到 7 点（下方 hour<7 分支现成）。
                long now0 = System.currentTimeMillis();
                java.util.Calendar c0 =
                        java.util.Calendar.getInstance();
                int h0 = c0.get(
                        java.util.Calendar.HOUR_OF_DAY);
                long next0;
                if (h0 < 7) {
                    c0.set(java.util.Calendar
                            .HOUR_OF_DAY, 7);
                    c0.set(java.util.Calendar.MINUTE,
                            0);
                    c0.set(java.util.Calendar.SECOND,
                            0);
                    c0.set(java.util.Calendar
                            .MILLISECOND, 0);
                    next0 = c0.getTimeInMillis();
                    if (next0 <= now0) {
                        next0 = now0 + 30L * 60000L;
                    }
                } else {
                    next0 = now0 + 30L * 60000L;
                }
                am.setAndAllowWhileIdle(
                        android.app.AlarmManager
                                .RTC_WAKEUP,
                        next0, pi);
                return;
            }
            long now = System.currentTimeMillis();
            java.util.Calendar c =
                    java.util.Calendar.getInstance();
            int hour = c.get(
                    java.util.Calendar.HOUR_OF_DAY);
            long next;
            if (hour < 7) {
                c.set(java.util.Calendar.HOUR_OF_DAY,
                        7);
                c.set(java.util.Calendar.MINUTE, 0);
                c.set(java.util.Calendar.SECOND, 0);
                c.set(java.util.Calendar
                        .MILLISECOND, 0);
                next = c.getTimeInMillis();
                if (next <= now) {
                    next = now + 30L * 60000L;
                }
            } else {
                boolean busy = places.getInt(
                        "workState", 0) == 1
                        || places.getInt(
                                "commuteLeg", 0) != 0
                        || (places.getInt(
                                "homeState", 0) == 1
                                && hour < 12)
                        || nearWorkWindow(places, now);
                if (hour >= 23 && !busy) {
                    java.util.Calendar tm =
                            java.util.Calendar
                                    .getInstance();
                    tm.add(java.util.Calendar
                            .DAY_OF_YEAR, 1);
                    tm.set(java.util.Calendar
                            .HOUR_OF_DAY, 7);
                    tm.set(java.util.Calendar
                            .MINUTE, 0);
                    tm.set(java.util.Calendar
                            .SECOND, 0);
                    tm.set(java.util.Calendar
                            .MILLISECOND, 0);
                    next = tm.getTimeInMillis();
                } else {
                    next = now
                            + (busy ? 15L : 30L)
                                    * 60000L;
                }
            }
            am.setAndAllowWhileIdle(
                    android.app.AlarmManager
                            .RTC_WAKEUP,
                    next, pi);
        } catch (Throwable ignored) {
        }
    }

    /** v1141: 工作巡检一轮——在司/离司状态机 +
     * 离司落定（下班学习）+ 家锚点状态机（通
     * 勤两段）+ 下班提醒巡检。全程 fail-soft：
     * 单环异常只记一行、不拖垮节拍链。 */
    static void workTick(Context ctx) {
        try {
            SharedPreferences places =
                    ctx.getSharedPreferences(
                            "flymebobo_places",
                            Context.MODE_PRIVATE);
            String workKey = places.getString(
                    "workKey", "");
            // v1143: 无工作锚点不再整轮跳过——家锚
            // 点状态机与心语引擎评估（sceneTick）
            // 与工作无关、照常跑；工作专属段以
            // hasWork 哨兵落空（wv 恒 -1、两分支都
            // 不进）。
            boolean hasWork = workKey != null
                    && !workKey.isEmpty();
            int homeStateBefore = places.getInt(
                    "homeState", 0);
            long workCandBefore = places.getLong(
                    "workDepartCandAt", 0);
            long now = System.currentTimeMillis();
            String today = dateOfMs(now);
            // 通勤段超时先作废（去程 4 小时/回程
            // 5 小时没落到对面锚点，这段不是通勤）。
            int leg0 = places.getInt("commuteLeg",
                    0);
            long legAt0 = places.getLong(
                    "commuteLegAt", 0);
            if (hasWork && leg0 != 0 && legAt0 > 0
                    && now - legAt0 > (leg0 == 1
                            ? 4L * 3600000L
                            : 5L * 3600000L)) {
                places.edit().putInt("commuteLeg", 0)
                        .apply();
                FileLog.i("Work commute leg"
                        + " discarded (timeout) dir="
                        + leg0);
            }
            // ---- 工作锚点：在司/离司 ----
            SharedPreferences.Editor ed =
                    places.edit();
            int wv = hasWork
                    ? anchorVerdict(ctx, places,
                            "work")
                    : -1;
            int workState = places.getInt(
                    "workState", 0);
            long departCand = places.getLong(
                    "workDepartCandAt", 0);
            if (wv == 1) {
                ed.putString("workVisitedDate",
                        today);
                if (departCand > 0) {
                    if (now - departCand
                            >= 3600000L) {
                        // 候选已满 1 小时才回来（节
                        // 拍稀疏没赶上落定）：先把上
                        // 一次离司落定，再按新到岗
                        // 处理；悬着的回程通勤段一并
                        // 作废（人已回公司、没到家）。
                        finalizeOffWork(ctx, ed,
                                places, departCand);
                        if (places.getInt(
                                "commuteLeg", 0)
                                == 2) {
                            ed.putInt("commuteLeg",
                                    0);
                        }
                    } else {
                        // v1143: 1 小时内回司的外出段
                        // 是吃饭学习的样本（午间窗 →
                        // 午饭、傍晚窗 → 晚饭），落账
                        // 在作废之前。
                        recordMealSegment(ctx, places,
                                departCand, now);
                        FileLog.i("Work depart"
                                + " discarded (returned"
                                + " within the hour)");
                        if (places.getInt(
                                "commuteLeg", 0)
                                == 2) {
                            ed.putInt("commuteLeg",
                                    0);
                        }
                    }
                    ed.putLong("workDepartCandAt",
                            0);
                    departCand = 0;
                    workState = 0;
                }
                if (workState == 0) {
                    ed.putInt("workState", 1);
                    ed.putLong("workArriveAt", now);
                    workState = 1;
                    FileLog.i("Work arrive at="
                            + hhmmOfMs(now));
                    if (places.getInt("commuteLeg",
                            0) == 1) {
                        recordCommuteLeg(ctx, ed,
                                places, "hw",
                                places.getLong(
                                        "commuteLegAt",
                                        0),
                                now);
                        ed.putInt("commuteLeg", 0);
                    }
                }
            } else if (wv == 0) {
                if (workState == 1) {
                    if (departCand == 0) {
                        ed.putLong(
                                "workDepartCandAt",
                                now);
                        if (places.getInt(
                                "commuteLeg", 0)
                                == 0) {
                            ed.putInt("commuteLeg",
                                    2);
                            ed.putLong(
                                    "commuteLegAt",
                                    now);
                        }
                        FileLog.i("Work depart"
                                + " candidate at="
                                + hhmmOfMs(now));
                    } else if (now - departCand
                            >= 3600000L) {
                        finalizeOffWork(ctx, ed,
                                places, departCand);
                        ed.putInt("workState", 0);
                        ed.putLong(
                                "workDepartCandAt",
                                0);
                        ed.putLong("workArriveAt",
                                0);
                        workState = 0;
                    }
                }
            }
            ed.apply();
            // ---- 家锚点：通勤出发/到家 ----
            SharedPreferences.Editor ed2 =
                    places.edit();
            int hv = anchorVerdict(ctx, places,
                    "home");
            int homeState = places.getInt(
                    "homeState", 0);
            long homeCand = places.getLong(
                    "commuteHomeCandAt", 0);
            if (hv == 1) {
                if (homeState == 0) {
                    ed2.putInt("homeState", 1);
                    ed2.putLong(
                            "commuteHomeCandAt", 0);
                    int leg = places.getInt(
                            "commuteLeg", 0);
                    if (leg == 2) {
                        recordCommuteLeg(ctx, ed2,
                                places, "wh",
                                places.getLong(
                                        "commuteLegAt",
                                        0),
                                now);
                        ed2.putInt("commuteLeg",
                                0);
                    } else if (leg == 1) {
                        // 没去成公司又回了家：去
                        // 程作废，不记账。
                        // v1143: 傍晚离家又回的段是
                        // 晚饭外出样本（recordMeal-
                        // Segment 内按时窗过滤，晨间
                        // 折返不会误记）。
                        recordMealSegment(ctx, places,
                                places.getLong(
                                        "commuteLegAt",
                                        0),
                                now);
                        ed2.putInt("commuteLeg",
                                0);
                        FileLog.i("Work commute out"
                                + " discarded (back"
                                + " home)");
                    }
                    FileLog.i("Work commute home"
                            + " arrive="
                            + hhmmOfMs(now));
                } else if (homeCand != 0) {
                    ed2.putLong(
                            "commuteHomeCandAt", 0);
                }
            } else if (hv == 0) {
                if (homeState == 1) {
                    if (homeCand == 0) {
                        ed2.putLong(
                                "commuteHomeCandAt",
                                now);
                    } else if (now - homeCand
                            >= 600000L) {
                        // 离家持续 10 分钟才锁出
                        // 发（防抖：下楼取快递、门
                        // 口转一圈不算出门）。
                        ed2.putInt("homeState", 0);
                        ed2.putLong(
                                "commuteHomeCandAt",
                                0);
                        if (places.getInt(
                                "commuteLeg", 0)
                                == 0) {
                            ed2.putInt("commuteLeg",
                                    1);
                            ed2.putLong(
                                    "commuteLegAt",
                                    homeCand);
                            FileLog.i("Work commute"
                                    + " out depart="
                                    + hhmmOfMs(
                                            homeCand));
                        }
                    }
                }
            }
            ed2.apply();
            // ---- 下班提醒巡检 ----
            if (hasWork) {
                workOffCheck(ctx, places);
            }
            // ---- v1143: 心语引擎评估 ----
            boolean leftHomeEdge =
                    homeStateBefore == 1
                            && places.getInt(
                                    "homeState", 0)
                                    == 0;
            boolean arrivedHomeEdge =
                    homeStateBefore == 0
                            && places.getInt(
                                    "homeState", 0)
                                    == 1;
            boolean leftWorkEdge =
                    workCandBefore == 0
                            && places.getLong(
                                    "workDepartCandAt",
                                    0) > 0;
            sceneTick(ctx, places, leftHomeEdge,
                    leftWorkEdge, arrivedHomeEdge);
        } catch (Throwable t) {
            FileLog.i("Work tick fail " + t);
        }
    }

    /** v1141: 离司落定——候选离司时刻满 1 小
     * 时未回公司，当日下班时间就记那一刻（午
     * 间外出吃饭 1 小时内回来不落，防误记）。
     * 落 workOffHistory（近 14 天、同日重落覆
     * 盖），重算通常值（中位 + 第一四分位 + 样
     * 本天数），并进记忆本日常组一条（同日覆
     * 盖）。回执一行。 */
    private static void finalizeOffWork(
            Context ctx, SharedPreferences.Editor ed,
            SharedPreferences places, long candAt) {
        try {
            String date = dateOfMs(candAt);
            int offMin = minutesOfDayMs(candAt);
            org.json.JSONArray arr;
            try {
                arr = new org.json.JSONArray(
                        places.getString(
                                "workOffHistory",
                                "[]"));
            } catch (Throwable t) {
                arr = new org.json.JSONArray();
            }
            String cutoff = dateOfMs(
                    System.currentTimeMillis()
                            - 14L * 86400000L);
            org.json.JSONArray kept =
                    new org.json.JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o =
                        arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                String d = o.optString("d", "");
                if (d.compareTo(cutoff) < 0
                        || d.equals(date)) {
                    continue;
                }
                kept.put(o);
            }
            org.json.JSONObject one =
                    new org.json.JSONObject();
            one.put("d", date);
            one.put("off", offMin);
            kept.put(one);
            ed.putString("workOffHistory",
                    kept.toString());
            java.util.ArrayList<Integer> offs =
                    new java.util.ArrayList<>();
            for (int i = 0; i < kept.length(); i++) {
                org.json.JSONObject o =
                        kept.optJSONObject(i);
                if (o != null) {
                    int v = o.optInt("off", -1);
                    if (v >= 0) {
                        offs.add(v);
                    }
                }
            }
            java.util.Collections.sort(offs);
            int n = offs.size();
            int usual = n == 0 ? -1
                    : (n % 2 == 1 ? offs.get(n / 2)
                            : (offs.get(n / 2 - 1)
                                    + offs.get(n / 2))
                                            / 2);
            int q1 = n == 0 ? -1
                    : offs.get(Math.max(0,
                            (n - 1) / 4));
            // v1143: 结论漂移自动纠正留痕（通常下班
            // 时间整体挪移 ≥20 分钟时记一笔）。
            int oldUsualW = places.getInt(
                    "workOffUsualMin", -1);
            if (usual >= 0 && oldUsualW >= 0
                    && Math.abs(usual - oldUsualW) >= 20) {
                xinyuCorrect(places, "routine", "下班时间",
                        hhmm(oldUsualW), hhmm(usual),
                        "new-evidence-drift");
            }
            ed.putInt("workOffUsualMin", usual);
            ed.putInt("workOffQ1Min", q1);
            ed.putInt("workOffSamples", n);
            // 记忆本日常组：同日一条、覆盖重写。
            try {
                org.json.JSONObject mem =
                        AiMemory.load(ctx);
                org.json.JSONArray daily =
                        mem.optJSONArray("daily");
                if (daily != null) {
                    org.json.JSONArray nd =
                            new org.json.JSONArray();
                    int offCount = 0;
                    for (int i = 0;
                            i < daily.length();
                            i++) {
                        org.json.JSONObject e =
                                daily.optJSONObject(
                                        i);
                        if (e == null) {
                            continue;
                        }
                        if (date.equals(e.optString(
                                "offWork", ""))) {
                            continue;
                        }
                        nd.put(e);
                        if (!e.optString("offWork",
                                "").isEmpty()) {
                            offCount++;
                        }
                    }
                    org.json.JSONObject e =
                            new org.json.JSONObject();
                    e.put("text", "下班 "
                            + hhmmOfMin(offMin));
                    e.put("since", date);
                    e.put("offWork", date);
                    nd.put(e);
                    offCount++;
                    // v1157（wei 定）：记忆本不自动
                    // 删除——原「下班条目最多留 14
                    // 条、多摘最旧」已废，账本只增。
                    // 同日一条覆盖重写保留：那是同
                    // 一天这条记录自己的更新（按日
                    // 期键替换），不是按旧/按量淘汰。
                    mem.put("daily", nd);
                    AiMemory.save(ctx, mem);
                }
            } catch (Throwable ignored) {
            }
            FileLog.i("Work off recorded date="
                    + date + " off="
                    + hhmmOfMin(offMin) + " usual="
                    + hhmmOfMin(usual) + " samples="
                    + n);
        } catch (Throwable t) {
            FileLog.i("Work off finalize fail "
                    + t);
        }
    }

    /** v1141: 通勤一段落账——耗时 5 分钟到 4
     * 小时（回程放宽到 5 小时）才算数，之外当
     * 噪声丢弃并留一行。落 commuteHistory
     * （近 14 天，{d, dir, out, arr, dur} 均
     * 为当天分钟数）并重算通常值。 */
    private static void recordCommuteLeg(
            Context ctx, SharedPreferences.Editor ed,
            SharedPreferences places, String dir,
            long outMs, long arrMs) {
        try {
            long durMs = arrMs - outMs;
            if (outMs <= 0
                    || durMs < 5L * 60000L
                    || durMs > ("wh".equals(dir)
                            ? 5L * 3600000L
                            : 4L * 3600000L)) {
                FileLog.i("Work commute " + dir
                        + " discarded durMin="
                        + (durMs / 60000L));
                return;
            }
            org.json.JSONArray arr;
            try {
                arr = new org.json.JSONArray(
                        places.getString(
                                "commuteHistory",
                                "[]"));
            } catch (Throwable t) {
                arr = new org.json.JSONArray();
            }
            org.json.JSONObject one =
                    new org.json.JSONObject();
            one.put("d", dateOfMs(outMs));
            one.put("dir", dir);
            one.put("out", minutesOfDayMs(outMs));
            one.put("arr", minutesOfDayMs(arrMs));
            one.put("dur", (int) (durMs / 60000L));
            arr.put(one);
            String cutoff = dateOfMs(
                    System.currentTimeMillis()
                            - 14L * 86400000L);
            org.json.JSONArray kept =
                    new org.json.JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o =
                        arr.optJSONObject(i);
                if (o != null
                        && o.optString("d", "")
                                .compareTo(cutoff)
                                >= 0) {
                    kept.put(o);
                }
            }
            ed.putString("commuteHistory",
                    kept.toString());
            recomputeCommuteUsual(ed, kept);
            FileLog.i("Work commute " + dir
                    + " recorded out="
                    + hhmmOfMs(outMs) + " arr="
                    + hhmmOfMs(arrMs) + " durMin="
                    + (durMs / 60000L));
        } catch (Throwable t) {
            FileLog.i("Work commute record fail "
                    + t);
        }
    }

    private static void recomputeCommuteUsual(
            SharedPreferences.Editor ed,
            org.json.JSONArray hist) {
        java.util.ArrayList<Integer> outs =
                new java.util.ArrayList<>();
        java.util.ArrayList<Integer> hwDurs =
                new java.util.ArrayList<>();
        java.util.ArrayList<Integer> whDurs =
                new java.util.ArrayList<>();
        java.util.ArrayList<Integer> homeArrs =
                new java.util.ArrayList<>();
        java.util.HashSet<String> days =
                new java.util.HashSet<>();
        for (int i = 0; i < hist.length(); i++) {
            org.json.JSONObject o =
                    hist.optJSONObject(i);
            if (o == null) {
                continue;
            }
            days.add(o.optString("d", ""));
            if ("hw".equals(o.optString("dir",
                    ""))) {
                outs.add(o.optInt("out", -1));
                hwDurs.add(o.optInt("dur", -1));
            } else if ("wh".equals(o.optString(
                    "dir", ""))) {
                whDurs.add(o.optInt("dur", -1));
                homeArrs.add(o.optInt("arr", -1));
            }
        }
        outs.removeAll(java.util.Collections
                .singleton(-1));
        hwDurs.removeAll(java.util.Collections
                .singleton(-1));
        whDurs.removeAll(java.util.Collections
                .singleton(-1));
        homeArrs.removeAll(java.util.Collections
                .singleton(-1));
        ed.putInt("commuteOutUsualMin",
                medianOf(outs));
        ed.putInt("commuteHwDurMin",
                medianOf(hwDurs));
        ed.putInt("commuteWhDurMin",
                medianOf(whDurs));
        ed.putInt("commuteHomeArrUsualMin",
                medianOf(homeArrs));
        ed.putInt("commuteSamples", days.size());
    }

    private static int medianOf(
            java.util.ArrayList<Integer> vals) {
        if (vals.isEmpty()) {
            return -1;
        }
        java.util.Collections.sort(vals);
        int n = vals.size();
        return n % 2 == 1 ? vals.get(n / 2)
                : (vals.get(n / 2 - 1)
                        + vals.get(n / 2)) / 2;
    }

    /** v1141: 下班提醒巡检——治理并入主动提
     * 醒：开关从属（aiNudge 主动提醒 + aiEnabled
     * 总开关全开才查；v1142 独立开关 workOff-
     * Remind 已撤、无子开关），触发三条件同时成立（今天到过公
     * 司 / 此刻还在公司 / 有值得说的事），且落
     * 在学习分布派生的巡检窗口内才托 NS 生
     * 成；无事可说就沉默、不许到点硬响一记空
     * 提醒。分因回执只在窗口附近打（免得全天
     * 刷屏），托生成时打一行 basis 写清择时
     * 依据（学到的窗口/通常值/样本/命中的素
     * 材）。 */
    private static void workOffCheck(Context ctx,
            SharedPreferences places) {
        try {
            long now = System.currentTimeMillis();
            String today = dateOfMs(now);
            int nowMin = minutesOfDayMs(now);
            int[] win = workWindowMin(places);
            boolean nearWin = nearWorkWindow(places,
                    now);
            SharedPreferences features =
                    ctx.getSharedPreferences(
                            "flymebobo_features",
                            Context.MODE_PRIVATE);
            String why = null;
            // v1142: 独立开关已撤——是否启用只认
            // aiNudge 主动提醒 + aiEnabled 总开关
            // （原 workOffRemind/switch-off 一环摘
            // 除，偏好里残留的键值不再有人读）。
            // v1143: 总闸换心语——aiNudge 并入心语
            // 开关（aiTodayLine），分因改 gate-off。
            if (!features.getBoolean(
                    "aiTodayLine", true)) {
                why = "gate-off";
            } else if (!features.getBoolean(
                    "aiEnabled", true)) {
                why = "ai-off";
            } else if (!today.equals(places
                    .getString("workVisitedDate",
                            ""))) {
                why = "not-visited";
            } else if (places.getInt("workState",
                    0) != 1) {
                why = "not-at-work";
            } else if (today.equals(places
                    .getString("workRemindDate",
                            ""))) {
                why = "fired";
            } else if (win == null) {
                why = "no-usual";
            } else if (nowMin < win[0]
                    || nowMin > win[1]) {
                why = "outside-window";
            } else if (now - places.getLong(
                    "workRemindDeclinedAt", 0)
                    < 30L * 60000L) {
                why = "declined";
            }
            if (why != null) {
                if (nearWin) {
                    FileLog.i("Work off check skip"
                            + " why=" + why
                            + (win != null
                                    ? " window="
                                            + hhmmOfMin(win[0])
                                            + "-"
                                            + hhmmOfMin(win[1])
                                            + " usual="
                                            + hhmmOfMin(places.getInt(
                                                    "workOffUsualMin",
                                                    -1))
                                            + " samples="
                                            + places.getInt(
                                                    "workOffSamples",
                                                    0)
                                    : ""));
                }
                return;
            }
            // 素材池：未了结待办 / 今日接下来的
            // 安排 / 在司时长生活关心 / 回家路况。
            String todo = "";
            try {
                org.json.JSONObject mem =
                        AiMemory.load(ctx);
                org.json.JSONArray pending =
                        mem.optJSONArray("pending");
                if (pending != null
                        && pending.length() > 0) {
                    org.json.JSONObject e =
                            pending.optJSONObject(0);
                    if (e != null) {
                        todo = e.optString("text",
                                "");
                    }
                }
            } catch (Throwable ignored) {
            }
            String schedule =
                    todayRemainingSchedule(ctx);
            long arriveAt = places.getLong(
                    "workArriveAt", 0);
            long sitMin = arriveAt > 0
                    ? (now - arriveAt) / 60000L : 0;
            boolean sit = sitMin >= 120;
            String[] traffic = workTraffic(ctx,
                    places);
            boolean trafficMatter =
                    "1".equals(traffic[1]);
            if (todo.isEmpty()
                    && schedule.isEmpty() && !sit
                    && !trafficMatter) {
                FileLog.i("Work off check skip"
                        + " why=no-matter window="
                        + hhmmOfMin(win[0]) + "-"
                        + hhmmOfMin(win[1])
                        + " usual="
                        + hhmmOfMin(places.getInt(
                                "workOffUsualMin", -1))
                        + " samples="
                        + places.getInt(
                                "workOffSamples", 0));
                return;
            }
            Intent prep = new Intent(
                    ACTION_WORKOFF_PREP);
            prep.putExtra("todo", todo);
            prep.putExtra("schedule", schedule);
            prep.putExtra("sitMin",
                    (int) Math.min(sitMin, 999));
            prep.putExtra("usualMin",
                    places.getInt("workOffUsualMin",
                            -1));
            prep.putExtra("q1Min",
                    places.getInt("workOffQ1Min",
                            -1));
            prep.putExtra("arriveMin",
                    arriveAt > 0
                            ? minutesOfDayMs(arriveAt)
                            : -1);
            prep.putExtra("traffic", traffic[0]);
            ctx.sendBroadcast(prep);
            FileLog.i("Work off prep sent basis"
                    + " window=" + hhmmOfMin(win[0])
                    + "-" + hhmmOfMin(win[1])
                    + " usual="
                    + hhmmOfMin(places.getInt(
                            "workOffUsualMin", -1))
                    + " samples="
                    + places.getInt(
                            "workOffSamples", 0)
                    + " now=" + hhmmOfMin(nowMin)
                    + " matter="
                    + (!todo.isEmpty() ? "todo"
                            : !schedule.isEmpty()
                                    ? "schedule"
                                    : sit ? "sit"
                                            : "traffic"));
        } catch (Throwable t) {
            FileLog.i("Work off check fail " + t);
        }
    }

    /** v1141: 回家路况一槽——下班巡检触发时查
     * 一次公司→家驾车路线（高德路径规划，用
     * 户自备 Key、不内置；30 分钟内缓存复用，
     * 别每个节拍都打接口）。返回 {素材句, 是否
     * 算值得说的事 "1"/"0"}；查询分因打一行回
     * 执（ok / degraded / no-key / fail）。无
     * Key/查询失败一律回落学到的通常耗时话
     * 术，绝不编造实时拥堵结论。 */
    private static String[] workTraffic(
            Context ctx, SharedPreferences places) {
        try {
            long now = System.currentTimeMillis();
            String cached = places.getString(
                    "workTrafficText", "");
            long cachedAt = places.getLong(
                    "workTrafficAt", 0);
            if (cached != null && !cached.isEmpty()
                    && now - cachedAt
                            < 30L * 60000L) {
                return new String[]{cached,
                        places.getString(
                                "workTrafficMatter",
                                "0")};
            }
            int whDur = places.getInt(
                    "commuteWhDurMin", -1);
            int cSamples = places.getInt(
                    "commuteSamples", 0);
            boolean learnedOk = whDur > 0
                    && cSamples >= 3;
            String learned = learnedOk
                    ? "回家路上通常约 " + whDur
                            + " 分钟"
                    : "";
            String key = amapKey(ctx);
            if (key.isEmpty()
                    && !CfgShare.dataViaPrimary(ctx)) {
                FileLog.i("Work traffic"
                        + " result=no-key");
                return new String[]{learned, "0"};
            }
            double[] work = parsePlaceKeyStr(
                    places.getString("workKey",
                            ""));
            double[] home = parsePlaceKeyStr(
                    places.getString("homeKey",
                            ""));
            if (work == null || home == null) {
                FileLog.i("Work traffic"
                        + " result=fail"
                        + " why=no-anchor");
                return new String[]{learned, "0"};
            }
            String res = driveRoute(ctx, key, work,
                    home);
            if (res == null) {
                FileLog.i("Work traffic"
                        + " result=fail why=net");
                return new String[]{learned, "0"};
            }
            org.json.JSONObject root =
                    new org.json.JSONObject(res);
            if (!"1".equals(root.optString(
                    "status", ""))) {
                FileLog.i("Work traffic"
                        + " result=fail why=status"
                        + " info="
                        + root.optString("info",
                                ""));
                return new String[]{learned, "0"};
            }
            org.json.JSONObject route =
                    root.optJSONObject("route");
            org.json.JSONArray paths = route == null
                    ? null
                    : route.optJSONArray("paths");
            if (paths == null
                    || paths.length() == 0) {
                FileLog.i("Work traffic"
                        + " result=fail"
                        + " why=no-path");
                return new String[]{learned, "0"};
            }
            org.json.JSONObject path =
                    paths.optJSONObject(0);
            long durSec = path.optLong("duration",
                    -1);
            if (durSec < 0) {
                FileLog.i("Work traffic"
                        + " result=fail"
                        + " why=no-duration");
                return new String[]{learned, "0"};
            }
            int etaMin = (int) Math.round(
                    durSec / 60.0);
            // 路况聚合：steps.tmcs 按距离汇总各
            // 状态，取 500 米以上最重的一档。
            java.util.Map<String, Long> tmcDist =
                    new java.util.HashMap<>();
            org.json.JSONArray steps =
                    path.optJSONArray("steps");
            if (steps != null) {
                for (int i = 0; i < steps.length();
                        i++) {
                    org.json.JSONObject st =
                            steps.optJSONObject(i);
                    if (st == null) {
                        continue;
                    }
                    org.json.JSONArray tmcs =
                            st.optJSONArray("tmcs");
                    if (tmcs == null) {
                        continue;
                    }
                    for (int j = 0;
                            j < tmcs.length(); j++) {
                        org.json.JSONObject tm =
                                tmcs.optJSONObject(j);
                        if (tm == null) {
                            continue;
                        }
                        String status =
                                tm.optString(
                                        "status",
                                        "");
                        long d = tm.optLong(
                                "distance", 0);
                        Long curD = tmcDist.get(
                                status);
                        tmcDist.put(status,
                                (curD == null
                                        ? 0 : curD)
                                        + d);
                    }
                }
            }
            String level = null;
            String[] severity = {"严重拥堵", "拥堵",
                    "缓行", "畅通"};
            for (String s : severity) {
                Long d = tmcDist.get(s);
                if (d != null && d >= 500) {
                    level = s;
                    break;
                }
            }
            String text;
            boolean matter;
            if (level == null) {
                // 有耗时没路况段：只报预计耗时，
                // 不下拥堵结论（degraded）。
                text = "回家路程实时预计约 "
                        + etaMin + " 分钟"
                        + (learnedOk ? "（通常约 "
                                + whDur + " 分钟）"
                                : "");
                matter = learnedOk
                        && etaMin > whDur + 15;
                FileLog.i("Work traffic"
                        + " result=degraded"
                        + " etaMin=" + etaMin
                        + " usualMin=" + whDur);
            } else {
                text = "回家路况：" + level
                        + "，实时预计约 " + etaMin
                        + " 分钟"
                        + (learnedOk ? "（通常约 "
                                + whDur + " 分钟）"
                                : "");
                matter = !"畅通".equals(level)
                        || (learnedOk
                                && etaMin > whDur
                                        + 15);
                FileLog.i("Work traffic"
                        + " result=ok level=" + level
                        + " etaMin=" + etaMin
                        + " usualMin=" + whDur);
            }
            SharedPreferences.Editor ed =
                    places.edit();
            ed.putString("workTrafficText", text);
            ed.putString("workTrafficMatter",
                    matter ? "1" : "0");
            ed.putLong("workTrafficAt", now);
            ed.apply();
            return new String[]{text,
                    matter ? "1" : "0"};
        } catch (Throwable t) {
            FileLog.i("Work traffic result=fail"
                    + " why=" + t);
            return new String[]{"", "0"};
        }
    }

    /** v1141: 高德驾车路径规划一次查询（v3
     * direction/driving，extensions=all 才带
     * tmcs 路况段）。坐标先 WGS-84→GCJ-02（高
     * 德坐标系；源点是 GPS 原始系）。失败回
     * null，分因在调用方。Key 只拼进请求串、
     * 绝不进日志。 */
    /** v1156: 驾车路况的委托收口（WGS 口径）——
     *  数据走主设备时先委托主设备查（响应原文回
     *  带、调用方解析口径不变），委托不成/本机
     *  模式回落 queryAmapDrive 本机直查。 */
    static String driveRoute(Context ctx, String key,
            double[] from, double[] to) {
        if (!CfgShare.isServing()) {
            String via = CfgShare.driveViaPrimary(ctx,
                    from, to);
            if (via != null) {
                return via;
            }
        }
        return queryAmapDrive(key, from, to);
    }

    /** v1156: 驾车路况的委托收口（GCJ 口径）——
     *  同 driveRoute，主设备跑同一份 queryAmap-
     *  DriveGcj、解析结果回带。 */
    static org.json.JSONObject driveGcjRoute(
            Context ctx, String key, double[] fromGcj,
            double[] toGcj) {
        if (!CfgShare.isServing()) {
            org.json.JSONObject via = CfgShare
                    .driveGcjViaPrimary(ctx, fromGcj,
                            toGcj);
            if (via != null) {
                return via;
            }
        }
        return queryAmapDriveGcj(key, fromGcj, toGcj);
    }

    static String queryAmapDrive(
            String key, double[] from, double[] to) {
        try {
            double[] o = wgs84ToGcj02(from[0],
                    from[1]);
            double[] d = wgs84ToGcj02(to[0],
                    to[1]);
            String url = "https://restapi.amap.com"
                    + "/v3/direction/driving?key="
                    + URLEncoder.encode(key, "UTF-8")
                    + "&origin=" + o[1] + "," + o[0]
                    + "&destination=" + d[1] + ","
                    + d[0]
                    + "&extensions=all&strategy=0";
            return get(url);
        } catch (Throwable t) {
            return null;
        }
    }

    /** WGS-84 → GCJ-02（标准偏移算法；境外点
     * 原样返回）。 */
    private static double[] wgs84ToGcj02(
            double lat, double lng) {
        if (lng < 72.004 || lng > 137.8347
                || lat < 0.8293 || lat > 55.8271) {
            return new double[]{lat, lng};
        }
        double a = 6378245.0;
        double ee = 0.00669342162296594323;
        double dLat = transformLat(lng - 105.0,
                lat - 35.0);
        double dLng = transformLng(lng - 105.0,
                lat - 35.0);
        double radLat = lat / 180.0 * Math.PI;
        double magic = Math.sin(radLat);
        magic = 1 - ee * magic * magic;
        double sqrtMagic = Math.sqrt(magic);
        dLat = (dLat * 180.0)
                / ((a * (1 - ee))
                        / (magic * sqrtMagic)
                        * Math.PI);
        dLng = (dLng * 180.0)
                / (a / sqrtMagic
                        * Math.cos(radLat) * Math.PI);
        return new double[]{lat + dLat,
                lng + dLng};
    }

    private static double transformLat(double x,
            double y) {
        double ret = -100.0 + 2.0 * x + 3.0 * y
                + 0.2 * y * y + 0.1 * x * y
                + 0.2 * Math.sqrt(Math.abs(x));
        ret += (20.0 * Math.sin(6.0 * x * Math.PI)
                + 20.0 * Math.sin(
                        2.0 * x * Math.PI))
                * 2.0 / 3.0;
        ret += (20.0 * Math.sin(y * Math.PI)
                + 40.0 * Math.sin(
                        y / 3.0 * Math.PI))
                * 2.0 / 3.0;
        ret += (160.0 * Math.sin(y / 12.0
                * Math.PI)
                + 320.0 * Math.sin(y * Math.PI
                        / 30.0))
                * 2.0 / 3.0;
        return ret;
    }

    private static double transformLng(double x,
            double y) {
        double ret = 300.0 + x + 2.0 * y
                + 0.1 * x * x + 0.1 * x * y
                + 0.1 * Math.sqrt(Math.abs(x));
        ret += (20.0 * Math.sin(6.0 * x * Math.PI)
                + 20.0 * Math.sin(
                        2.0 * x * Math.PI))
                * 2.0 / 3.0;
        ret += (20.0 * Math.sin(x * Math.PI)
                + 40.0 * Math.sin(
                        x / 3.0 * Math.PI))
                * 2.0 / 3.0;
        ret += (150.0 * Math.sin(x / 12.0
                * Math.PI)
                + 300.0 * Math.sin(x / 30.0
                        * Math.PI))
                * 2.0 / 3.0;
        return ret;
    }


    // ================================================================
    // v1143 / 2.6.0 心语引擎（心语与主动提醒合并，wei 终定口径）
    // ----------------------------------------------------------------
    // 一个引擎、一个名头（心语）、一个总闸（心语开关 aiTodayLine，
    // AI 总开关 aiEnabled 在其上）。原主动提醒（aiNudge）整套退役：
    // 设置行删除、巡检/下班/到家/路况的从属闸统一改挂 aiTodayLine，
    // 存量 aiNudge 值一次性迁移为心语闸初始态（migrateXinyuGate）。
    // 原今日心语的纯随机 1–200 分钟刷新（v787）整套退役：闲话开口
    // 由 idleEval 按学到的作息/活跃节奏挑时；信息卡心语槽随引擎开
    // 口刷新（生成链 ACTION_TODAY_LINE_ASK→prep→槽 不变）。
    // 反定时器红线：本引擎唯一的周期步点是 WORK_TICK 闹钟链（既有
    // 工作巡检链，15/30 分钟或整夜），它只负责「醒来评估」——每次
    // 开口必须在回执里给出具体由头（trigger=scene 的场景边沿/条件
    // 成立，或 trigger=idle 的学到时机判断），到点本身永不构成开
    // 口理由；评估不成立就沉默（skip 分因落 FileLog）。
    // 频次纪律：全引擎共享每日预算 XINYU_DAILY_CAP（NS 在真正生成
    // 成功时落账 xinyuFireCount，MR 评估侧读同一账）；到家固定句
    // （v1138）与低电量等本地安全/设备句不占预算（trigger=local）。
    // ================================================================

    static final int XINYU_DAILY_CAP = 4;

    private static volatile boolean xinyuGateDone;

    /** 总闸迁移（一次性）：老用户以其原主动提醒开关值
     * （aiNudge）落合并后心语闸（aiTodayLine）的初始态；
     * 没存过 aiNudge 的（新装/从未动过）不动 aiTodayLine
     * （其默认开）。迁移标记落盘后永不重跑；镜像文件经
     * SettingsStore.saveAll 在后台线程同步（FeatureFlags
     * 先读镜像、后读 prefs——saveAll 前 SystemUI 侧可能
     * 读到旧镜像值，最迟下次保存/开机自愈对齐，与既有开
     * 关同步口径一致）。同时顺手取消两条退役闹钟。 */
    static void migrateXinyuGate(final Context ctx) {
        if (xinyuGateDone) {
            return;
        }
        xinyuGateDone = true;
        try {
            SharedPreferences f = ctx.getSharedPreferences(
                    "flymebobo_features", Context.MODE_PRIVATE);
            if (f.getBoolean("xinyuGateMigrated1143",
                    false)) {
                return;
            }
            boolean has = f.contains("aiNudge");
            boolean val = f.getBoolean("aiNudge", true);
            SharedPreferences.Editor e = f.edit();
            if (has) {
                e.putBoolean("aiTodayLine", val);
            }
            e.putBoolean("xinyuGateMigrated1143", true);
            e.commit();
            FileLog.i("Xinyu gate migrated from=aiNudge"
                    + " has=" + has + " value="
                    + (has ? String.valueOf(val)
                            : "default-on"));
            // v1143: 恶劣天气独立开关存量迁移——
            // 关过的人其意愿保留为 severeMergedOff
            // （治理并入心语闸后无 UI 行，此标记是
            // 唯一保留口；开着/没动过的不落标记）。
            try {
                if (f.contains("aiSevereWeather")
                        && !f.getBoolean(
                                "aiSevereWeather", true)
                        && !f.getBoolean(
                                "severeMergedOff", false)) {
                    f.edit().putBoolean(
                            "severeMergedOff", true)
                            .commit();
                    FileLog.i("Xinyu severe gate"
                            + " migrated legacy=off");
                }
            } catch (Throwable ignored) {
            }
            scheduleNudge(ctx);
            scheduleTodayLine(ctx);
            final Context app =
                    ctx.getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        SettingsStore.saveAll(app);
                    } catch (Throwable ignored) {
                    }
                }
            }, "xinyu-gate-mirror").start();
        } catch (Throwable ignored) {
        }
    }

    /** 引擎总闸：AI 总开关 + 心语开关（合并后唯一闸）。 */
    static boolean xinyuGate(Context ctx) {
        try {
            SharedPreferences f = ctx.getSharedPreferences(
                    "flymebobo_features", Context.MODE_PRIVATE);
            return f.getBoolean("aiEnabled", true)
                    && f.getBoolean("aiTodayLine", true);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 本地句闸（低电量/存储/久屏等纯本地设备关心不走
     * AI，只认心语总闸——一个引擎一个闸）。 */
    static boolean xinyuLocalGate(Context ctx) {
        try {
            SharedPreferences f = ctx.getSharedPreferences(
                    "flymebobo_features", Context.MODE_PRIVATE);
            return f.getBoolean("aiTodayLine", true);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 今日已开口数（NS 生成成功时落账；跨日自动归零）。 */
    static int xinyuFireCount(SharedPreferences places) {
        try {
            String today = dateOfMs(
                    System.currentTimeMillis());
            if (!today.equals(places.getString(
                    "xinyuFireDate", ""))) {
                return 0;
            }
            return places.getInt("xinyuFireCount", 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    // ---------- 自动纠正台账（记忆本可见） ----------

    /** 纠正留痕：学习结论被修订/摘除时记一笔（原值→
     * 新值+原因），记忆本「已自动纠正」区展示，上限
     * 30 条滚动。 */
    static void xinyuCorrect(SharedPreferences places,
            String kind, String label, String from,
            String to, String why) {
        try {
            org.json.JSONArray arr = jarr(places.getString(
                    "xinyuCorrections", "[]"));
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("ts", System.currentTimeMillis());
            o.put("kind", kind);
            o.put("label", label);
            o.put("from", from);
            o.put("to", to);
            o.put("why", why);
            arr.put(o);
            while (arr.length() > 30) {
                arr.remove(0);
            }
            places.edit().putString("xinyuCorrections",
                    arr.toString()).apply();
            FileLog.i("Xinyu corrected kind=" + kind
                    + " label=" + label + " from=" + from
                    + " to=" + to + " why=" + why);
        } catch (Throwable ignored) {
        }
    }

    /** 用户在记忆本里删/改过的学习结论进纠正拦截账：
     * 学习侧再学到同一结论时拦截不回（手动优先）。 */
    public static void xinyuBlock(Context ctx, String kind,
            String key) {
        try {
            SharedPreferences places =
                    ctx.getSharedPreferences(
                            "flymebobo_places",
                            Context.MODE_PRIVATE);
            org.json.JSONArray arr = jarr(places.getString(
                    "xinyuBlock", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o =
                        arr.optJSONObject(i);
                if (o != null && kind.equals(
                        o.optString("kind"))
                        && key.equals(o.optString("key"))) {
                    return;
                }
            }
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("kind", kind);
            o.put("key", key);
            o.put("ts", System.currentTimeMillis());
            arr.put(o);
            places.edit().putString("xinyuBlock",
                    arr.toString()).apply();
            FileLog.i("Xinyu blocklist add kind=" + kind
                    + " key=" + key);
        } catch (Throwable ignored) {
        }
    }

    static boolean xinyuBlocked(SharedPreferences places,
            String kind, String key) {
        try {
            org.json.JSONArray arr = jarr(places.getString(
                    "xinyuBlock", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o =
                        arr.optJSONObject(i);
                if (o != null && kind.equals(
                        o.optString("kind"))
                        && key.equals(o.optString("key"))) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    static org.json.JSONArray jarr(String s) {
        try {
            return new org.json.JSONArray(
                    s == null || s.isEmpty() ? "[]" : s);
        } catch (Throwable t) {
            return new org.json.JSONArray();
        }
    }

    // ---------- 打扰反馈学习（学会闭嘴） ----------

    /** 某类开口的历史反馈分：看了 +1、划掉/闪完没
     * 看 −1（BubbleWindow 经 xinyu_feedback.txt 回
     * 报，consumeFeedback 落账）。≤−3 该类降频到
     * learned-quiet（skip 不开口）；−2..−1 视为轻
     * 信号：prep 节流拉长（延后到更轻的时机）。 */
    static int xinyuKindScore(SharedPreferences places,
            String kind) {
        try {
            org.json.JSONObject st = new org.json.JSONObject(
                    places.getString("xinyuFbStats", "{}"));
            org.json.JSONObject o = st.optJSONObject(kind);
            if (o == null) {
                return 0;
            }
            return o.optInt("s", 0) - o.optInt("i", 0);
        } catch (Throwable t) {
            return 0;
        }
    }

    static void consumeFeedback(Context ctx,
            SharedPreferences places) {
        try {
            String all = SettingsStore.readTextRobust(
                    SettingsStore.DIR_PUBLIC
                            + "/xinyu_feedback.txt");
            if (all == null || all.isEmpty()) {
                return;
            }
            long pos = places.getLong("xinyuFbPos", 0);
            if (pos > all.length()) {
                pos = 0;
            }
            if (pos == all.length()) {
                return;
            }
            String fresh = all.substring((int) pos);
            org.json.JSONObject st = new org.json.JSONObject(
                    places.getString("xinyuFbStats", "{}"));
            org.json.JSONObject hours =
                    new org.json.JSONObject(places.getString(
                            "xinyuFbIdleHours", "{}"));
            int n = 0;
            for (String line : fresh.split("\n")) {
                String[] p = line.split("\t");
                if (p.length < 3) {
                    continue;
                }
                long ts;
                try {
                    ts = Long.parseLong(p[0].trim());
                } catch (Throwable t) {
                    continue;
                }
                String kind = p[1].trim();
                String outcome = p[2].trim();
                org.json.JSONObject o =
                        st.optJSONObject(kind);
                if (o == null) {
                    o = new org.json.JSONObject();
                    st.put(kind, o);
                }
                if ("seen".equals(outcome)) {
                    o.put("s", o.optInt("s", 0) + 1);
                } else if ("ignored".equals(outcome)) {
                    o.put("i", o.optInt("i", 0) + 1);
                    if ("idle".equals(kind)) {
                        int h = hourOfMs(ts);
                        String hk = String.valueOf(h);
                        hours.put(hk, hours.optInt(hk, 0)
                                + 1);
                    }
                }
                n++;
            }
            SharedPreferences.Editor ed = places.edit();
            ed.putString("xinyuFbStats", st.toString());
            ed.putString("xinyuFbIdleHours",
                    hours.toString());
            ed.putLong("xinyuFbPos", all.length());
            ed.apply();
            if (n > 0) {
                FileLog.i("Xinyu learn feedback new=" + n
                        + " stats=" + st.toString());
            }
        } catch (Throwable t) {
            FileLog.i("Xinyu feedback fail " + t);
        }
    }

    // ---------- 活跃节奏学习 ----------

    static int[] parseHist(String s) {
        int[] h = new int[24];
        if (s != null && !s.isEmpty()) {
            String[] p = s.split(",");
            for (int i = 0; i < 24 && i < p.length; i++) {
                try {
                    h[i] = Integer.parseInt(p[i].trim());
                } catch (Throwable ignored) {
                }
            }
        }
        return h;
    }

    static String joinHist(int[] h) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 24; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(h[i]);
        }
        return sb.toString();
    }

    static int hourOfMs(long ms) {
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        c.setTimeInMillis(ms);
        return c.get(java.util.Calendar.HOUR_OF_DAY);
    }

    /** 每个评估步点采样一次：亮屏（isInteractive）记
     * 当下小时活跃 +1、场景边沿 +2；直方图按周减半
     * （作息漂移跟随）；顺带维护连续亮屏起点（久屏
     * 护眼）与最近活跃时刻（睡点台账）。 */
    static void sampleActivity(Context ctx,
            SharedPreferences places, boolean edge) {
        try {
            long now = System.currentTimeMillis();
            int h = hourOfMs(now);
            SharedPreferences.Editor ed = places.edit();
            String wk = places.getString("xinyuActWeek",
                    "");
            java.util.Calendar c =
                    java.util.Calendar.getInstance();
            String thisWk = c.get(java.util.Calendar.YEAR)
                    + "w" + c.get(
                            java.util.Calendar.WEEK_OF_YEAR);
            int[] hist = parseHist(places.getString(
                    "xinyuActHist", ""));
            if (!thisWk.equals(wk)) {
                for (int i = 0; i < 24; i++) {
                    hist[i] = hist[i] / 2;
                }
                ed.putString("xinyuActWeek", thisWk);
            }
            boolean interactive = false;
            try {
                android.os.PowerManager pm =
                        (android.os.PowerManager)
                                ctx.getSystemService(
                                        Context.POWER_SERVICE);
                interactive = pm != null
                        && pm.isInteractive();
            } catch (Throwable ignored) {
            }
            if (interactive) {
                hist[h] += 1;
                ed.putLong("lastActiveTs", now);
                if (places.getLong("screenOnSince", 0)
                        == 0) {
                    ed.putLong("screenOnSince", now);
                }
                // v1262: 起床账本——4 点后首次亮屏记
                // 一笔（一天一次）；新样本落账后重排
                // 早上天气预报闹钟（学到的起床时间
                // 可能变了）。
                if (recordWakeFirst(places, now)) {
                    scheduleWakeForecast(ctx);
                }
            } else {
                ed.putLong("screenOnSince", 0);
            }
            if (edge) {
                hist[h] += 2;
            }
            ed.putString("xinyuActHist", joinHist(hist));
            ed.apply();
        } catch (Throwable ignored) {
        }
    }

    /** 学到的活跃跨度（样本直方图里活跃量 ≥ 峰值
     * 25% 的小时集合）；样本太少返回 null（回落
     * 8–22 点的保守跨度在调用方处理）。 */
    static int[] learnedActiveSpan(SharedPreferences places) {
        int[] hist = parseHist(places.getString(
                "xinyuActHist", ""));
        int total = 0;
        int peak = 0;
        for (int v : hist) {
            total += v;
            peak = Math.max(peak, v);
        }
        if (total < 40 || peak == 0) {
            return null;
        }
        int lo = 24;
        int hi = -1;
        for (int i = 0; i < 24; i++) {
            if (hist[i] * 4 >= peak) {
                lo = Math.min(lo, i);
                hi = Math.max(hi, i);
            }
        }
        if (hi < 0) {
            return null;
        }
        return new int[]{lo, hi, total};
    }

    /** 学到的通常睡点（分钟）：证据 = 通勤台账的晨
     * 间出门推睡前（不强求）+ 活跃直方图夜间塌陷点
     * ——取直方图里 18 点后活跃最后一次 ≥ 峰值 20%
     * 的小时 +1 小时为睡点近似；样本不足返回 -1。
     * 结论带样本数（xinyuFactsText 展示）。 */
    static int learnedBedtimeMin(SharedPreferences places) {
        int[] hist = parseHist(places.getString(
                "xinyuActHist", ""));
        int total = 0;
        int peak = 0;
        for (int v : hist) {
            total += v;
            peak = Math.max(peak, v);
        }
        if (total < 60 || peak == 0) {
            return -1;
        }
        int last = -1;
        for (int i = 18; i < 24; i++) {
            if (hist[i] * 5 >= peak) {
                last = i;
            }
        }
        for (int i = 0; i < 4; i++) {
            if (hist[i] * 5 >= peak) {
                last = 24 + i;
            }
        }
        if (last < 0) {
            return -1;
        }
        return (last + 1) * 60;
    }

    // ---------- 场景 prep 发送（统一节流/预算/降频） ----------

    /** 把一个场景的素材托 NS 生成（ACTION_SCENE_PREP）。
     * 前置纪律都在这里收口：每日预算、打扰反馈降频
     * （learned-quiet）、同场景 prep 节流（防评估步点
     * 密集重复托生成；被降频信号命中时节流拉长 =
     * 延后到更轻时机）。返回 true = 已托生成（本步
     * 点不再评估后续 AI 场景：一刻只说一件）。 */
    static boolean sendScenePrep(Context ctx,
            SharedPreferences places, String scene,
            String material, String matKind, String basis) {
        return sendScenePrep(ctx, places, scene,
                material, matKind, basis, null, null);
    }

    /** v1260: sendScenePrep 的带账本键版——dedupKey
     * （按条去重：补货按件、吃药按时间点、周末按周）
     * 与 shopKey（⑦⑨ 按店去重）随 ACTION_SCENE_PREP
     * 一起发到生成侧，生成成功后落对应的
     * sceneFiredKey_<scene>_<key> 账；不带键时与
     * 六参版完全一致。 */
    static boolean sendScenePrep(Context ctx,
            SharedPreferences places, String scene,
            String material, String matKind, String basis,
            String dedupKey, String shopKey) {
        long now = System.currentTimeMillis();
        // v1207: 次数/冷却取消，只剩安静时段 + 题材静默。
        if (XinyuEnh.inQuietHours(ctx)) {
            FileLog.i("Xinyu skip trigger=scene scene="
                    + scene + " why=quiet-hours");
            return false;
        }
        if (XinyuEnh.isTopicSilent(ctx,
                XinyuEnh.topicOf(scene))) {
            FileLog.i("Xinyu skip trigger=scene scene="
                    + scene + " why=topic-silent");
            return false;
        }
        int score = xinyuKindScore(places, scene);
        if (score <= -3) {
            FileLog.i("Xinyu skip trigger=scene scene="
                    + scene + " why=learned-quiet basis"
                    + " score=" + score
                    + " (repeated dismissals)");
            return false;
        }
        long throttle = score < 0
                ? 70L * 60000L : 25L * 60000L;
        long last = places.getLong("scenePrepAt_" + scene,
                0);
        if (now - last < throttle) {
            return false;
        }
        places.edit().putLong("scenePrepAt_" + scene, now)
                .apply();
        Intent prep = new Intent(ACTION_SCENE_PREP);
        prep.putExtra("scene", scene);
        prep.putExtra("material", material);
        prep.putExtra("matKind", matKind);
        if (dedupKey != null) {
            prep.putExtra(EXTRA_DEDUP_KEY, dedupKey);
        }
        if (shopKey != null) {
            prep.putExtra(EXTRA_SHOP_KEY, shopKey);
        }
        ctx.sendBroadcast(prep);
        FileLog.i("Xinyu prep trigger=scene scene=" + scene
                + " basis " + basis);
        return true;
    }

    /** v1271: sendScenePrep 的带推荐载荷版——补货
     * 提醒的品名与渠道 App 随 prep 一起发到生成
     * 侧挂推荐动作卡；不带载荷时与八参版完全一
     * 致。 */
    static boolean sendScenePrep(Context ctx,
            SharedPreferences places, String scene,
            String material, String matKind, String basis,
            String dedupKey, String shopKey,
            String recoName, String recoApp) {
        return sendScenePrep(ctx, places, scene,
                material, matKind, basis, dedupKey,
                shopKey, recoName, recoApp, null);
    }

    /** v1329: sendScenePrep 的带风格版——风格推荐
     * 的风格/类型随 prep 一起发到生成侧挂卡；不带
     * 风格时与十参版完全一致。 */
    static boolean sendScenePrep(Context ctx,
            SharedPreferences places, String scene,
            String material, String matKind, String basis,
            String dedupKey, String shopKey,
            String recoName, String recoApp,
            String style) {
        long now = System.currentTimeMillis();
        if (XinyuEnh.inQuietHours(ctx)) {
            FileLog.i("Xinyu skip trigger=scene scene="
                    + scene + " why=quiet-hours");
            return false;
        }
        if (XinyuEnh.isTopicSilent(ctx,
                XinyuEnh.topicOf(scene))) {
            FileLog.i("Xinyu skip trigger=scene scene="
                    + scene + " why=topic-silent");
            return false;
        }
        int score = xinyuKindScore(places, scene);
        if (score <= -3) {
            FileLog.i("Xinyu skip trigger=scene scene="
                    + scene + " why=learned-quiet basis"
                    + " score=" + score
                    + " (repeated dismissals)");
            return false;
        }
        long throttle = score < 0
                ? 70L * 60000L : 25L * 60000L;
        long last = places.getLong("scenePrepAt_" + scene,
                0);
        if (now - last < throttle) {
            return false;
        }
        places.edit().putLong("scenePrepAt_" + scene, now)
                .apply();
        Intent prep = new Intent(ACTION_SCENE_PREP);
        prep.putExtra("scene", scene);
        prep.putExtra("material", material);
        prep.putExtra("matKind", matKind);
        if (dedupKey != null) {
            prep.putExtra(EXTRA_DEDUP_KEY, dedupKey);
        }
        if (shopKey != null) {
            prep.putExtra(EXTRA_SHOP_KEY, shopKey);
        }
        if (recoName != null) {
            prep.putExtra(EXTRA_RECO_NAME, recoName);
        }
        if (recoApp != null) {
            prep.putExtra(EXTRA_RECO_APP, recoApp);
        }
        if (style != null) {
            prep.putExtra(EXTRA_STYLE, style);
        }
        ctx.sendBroadcast(prep);
        FileLog.i("Xinyu prep trigger=scene scene=" + scene
                + " basis " + basis);
        return true;
    }

    // ================= v1260: 10 条新功能触发入口
    // （wei 2026-12-15 02:25 定做） =================
    // 10 条就是心语（不是 10 个独立功能）：触发只调
    // sendScenePrep，走场景心语那条生成链；不另起
    // 闹钟链、不另起学习账本。时间点一律从记忆本
    // 里学（吃药时间点、发薪日、通勤时间、补货周
    // 期……），没学到就不触发、不编造。诊断「立即
    // 检测」与正常评估共用同一套 evalNewTrigger。
    /** v1260: 诊断测试开关——独立测试键文件，不混进
     * 别的 prefs（存储分册：不同入口写的键不混进
     * 同一本整表回写的账）。测试版才有，正式版整
     * 组摘掉（开关与读数点一起摘）。 */
    public static final String DIAG_TEST_PREFS =
            "flymebobo_diagtest";
    /** v1260: 解除拦截（测试）键，默认关。 */
    public static final String KEY_DIAG_BYPASS =
            "diagBypassGates";
    /** v1260: 关闭去重（测试）键，默认关。 */
    public static final String KEY_DIAG_NODEDUP =
            "diagNoDedup";
    /** v1260: 诊断测试广播 extra：解除拦截。 */
    public static final String EXTRA_DIAG_BYPASS =
            "diagBypass";
    /** v1260: 诊断测试广播 extra：关闭去重。 */
    public static final String EXTRA_DIAG_NODEDUP =
            "diagNoDedup";
    /** v1260: 手动测试广播 extra。 */
    public static final String EXTRA_MANUAL_TEST =
            "manualTest";
    /** v1282: 诊断真路测试广播 extra——这趟 prep
     * 是诊断「问答卡打开 App（测试）」点的真路
     * 测试（不是正常触发）：生成侧放行挂卡
     * （maybeOfferRecoCard 经正常 offer() 进队）、
     * 不写去重账，并把成败回 testfb。 */
    public static final String EXTRA_RECO_REAL_TEST =
            "recoRealTest";
    /** v1282: 诊断真路测试的 testTag（随 prep 发
     * 到 NS，生成完回 testfb 用；与 XposedEntry
     * 收 ACTION_SCENE 时读的 "testTag" 同一串）。 */
    public static final String EXTRA_TEST_TAG =
            "testTag";
    /** v1260: 店标识广播 extra（⑦⑨ 按店去重）。 */
    public static final String EXTRA_SHOP_KEY =
            "shopKey";
    /** v1271: 推荐品名广播 extra（补货提醒的品
     * 名，随 ACTION_SCENE_PREP 发到生成侧挂卡）。 */
    public static final String EXTRA_RECO_NAME =
            "recoName";
    /** v1271: 推荐渠道广播 extra（补货提醒上次
     * 在哪买的、对应 App 包名，随 prep 发）。 */
    public static final String EXTRA_RECO_APP =
            "recoApp";
    /** v1260: 按条去重键广播 extra。 */
    public static final String EXTRA_DEDUP_KEY =
            "dedupKey";
    /** v1329: 风格推荐广播 extra（歌剧风格体系：
     * 这次按哪个风格/类型推，随 prep 发到生成侧；
     * 空＝不是风格推荐）。 */
    public static final String EXTRA_STYLE = "style";

    public static boolean diagTestBypass(Context ctx) {
        try {
            return ctx.getSharedPreferences(
                    DIAG_TEST_PREFS,
                    Context.MODE_PRIVATE).getBoolean(
                    KEY_DIAG_BYPASS, false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean diagTestNoDedup(Context ctx) {
        try {
            return ctx.getSharedPreferences(
                    DIAG_TEST_PREFS,
                    Context.MODE_PRIVATE).getBoolean(
                    KEY_DIAG_NODEDUP, false);
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1260: 10 条新功能一次触发判断的结果。learned
     * 恒有值（没学到也写明「还没学到…」，不编造）；
     * fire=true 才带 material。 */
    public static class TrigResult {
        public boolean fire = false;
        public boolean condMet = false;
        public String reason = "";
        public String learned = "";
        public String material = "";
        public String matKind = "";
        public String shopKey = null;
        public String dedupKey = null;
        public String basis = "";
        public String note = null;
        public String todoId = null;
        public String todoWhy = null;
        public String todoTitle = null;
        // v1271: 推荐动作卡结构化载荷（补货提醒的
        // 品名与上次购买渠道的 App 包名，随 prep
        // 发到生成侧挂卡；别的场景不填）。
        public String recoName = null;
        public String recoApp = null;
        // v1329: 风格推荐载荷（这次按哪个风格/类
        // 型推，随 prep 发到生成侧；空＝不是风格
        // 推荐）。
        public String style = null;
    }

    private static TrigResult trigNo(String learned,
            String reason) {
        TrigResult r = new TrigResult();
        r.learned = learned;
        r.reason = reason;
        return r;
    }

    /** v1260: 10 条新功能共用的一次触发判断。
     * manual=false：正常后台评估（只判条件＋去重；
     * 安静时段/题材静默/安静分/节流由下游
     * sendScenePrep 复核，不在这里重复造闸）。
     * manual=true：诊断「立即检测」（开关由调用方
     * 读好传进来）：不计节流、不写节流账；安静时
     * 段不拦（note 写明「安静时段，手动测试仍播
     * 报」）；心语总开关与题材静默照常拦（解除拦
     * 截开着时题材静默也不拦）；安静分照常拦（解
     * 除拦截开着才放行）；去重照常拦（关闭去重开
     * 着才放行）。 */
    public static TrigResult evalNewTrigger(Context ctx,
            String scene, boolean manual,
            boolean bypassGates, boolean noDedup) {
        try {
            if (scene == null || !XinyuCls.isNewFeature(
                    scene)) {
                return trigNo("还没学到",
                        "不会触发：不是 10 条新功能");
            }
            SharedPreferences places =
                    ctx.getSharedPreferences(
                            "flymebobo_places",
                            Context.MODE_PRIVATE);
            long now = System.currentTimeMillis();
            org.json.JSONObject mem = AiMemory.load(ctx);
            TrigResult r = evalSceneCond(ctx, places,
                    mem, scene, now);
            if (r == null) {
                return trigNo("还没学到",
                        "不会触发：判断异常");
            }
            if (!r.condMet) {
                return r;
            }
            if (manual) {
                if (!xinyuGate(ctx)) {
                    r.fire = false;
                    r.reason = "不会触发：心语总开关"
                            + "关着";
                    return r;
                }
                if (!bypassGates && XinyuEnh.isTopicSilent(
                        ctx, XinyuEnh.topicOf(scene))) {
                    r.fire = false;
                    r.reason = "不会触发：题材静默（"
                            + XinyuEnh.topicOf(scene)
                            + "）";
                    return r;
                }
                if (!bypassGates
                        && xinyuKindScore(places, scene)
                                <= -3) {
                    r.fire = false;
                    r.reason = "不会触发：学到的安静分"
                            + "已静默这类";
                    return r;
                }
                if (XinyuEnh.inQuietHours(ctx)) {
                    r.note = "安静时段，手动测试仍播报";
                }
                if (!noDedup) {
                    String dw = dedupWhy(places, scene,
                            r.shopKey, r.dedupKey, now);
                    if (dw != null) {
                        r.fire = false;
                        r.reason = "不会触发：去重拦下（"
                                + dw + "）";
                        return r;
                    }
                }
                r.fire = true;
                r.reason = "会触发"
                        + (r.note != null
                                ? "（" + r.note + "）" : "");
                return r;
            }
            String dw = dedupWhy(places, scene,
                    r.shopKey, r.dedupKey, now);
            if (dw != null) {
                r.fire = false;
                r.reason = "去重拦下：" + dw;
                return r;
            }
            r.fire = true;
            r.reason = "条件到了";
            return r;
        } catch (Throwable t) {
            FileLog.i("Xinyu trig eval fail scene="
                    + scene + " " + t);
            return trigNo("还没学到",
                    "不会触发：判断异常");
        }
    }

    /** v1260: 诊断「立即检测」的入口（MainActivity
     * 后台线程调）：开关现读现传，不经过正常后台
     * 触发链。 */
    public static TrigResult evalNewTriggerForTest(
            Context ctx, String scene) {
        return evalNewTrigger(ctx, scene, true,
                diagTestBypass(ctx),
                diagTestNoDedup(ctx));
    }

    /** v1260: 诊断「立即检测」判断通过后的手动发送
     * ——只发 ACTION_SCENE_PREP，不写 scenePrepAt_
     * 节流账、不消耗 25/70 分钟节流、不写去重账、
     * 不 markReminded；生成侧（handleScenePrep）认
     * manualTest=true 跳过安静时段复核（题材静默
     * 与去重按两个测试开关的 extra 走）。出声走心
     * 语发声。 */
    public static boolean fireNewTriggerManual(
            Context ctx, String scene, TrigResult r) {
        try {
            if (r == null || !r.fire) {
                return false;
            }
            SharedPreferences places =
                    ctx.getSharedPreferences(
                            "flymebobo_places",
                            Context.MODE_PRIVATE);
            Intent prep = new Intent(ACTION_SCENE_PREP);
            prep.putExtra("scene", scene);
            prep.putExtra("material", r.material);
            prep.putExtra("matKind", r.matKind);
            prep.putExtra(EXTRA_MANUAL_TEST, true);
            prep.putExtra(EXTRA_DIAG_BYPASS,
                    diagTestBypass(ctx));
            prep.putExtra(EXTRA_DIAG_NODEDUP,
                    diagTestNoDedup(ctx));
            if (r.shopKey != null) {
                prep.putExtra(EXTRA_SHOP_KEY, r.shopKey);
            }
            if (r.dedupKey != null) {
                prep.putExtra(EXTRA_DEDUP_KEY,
                        r.dedupKey);
            }
            if (r.todoId != null) {
                prep.putExtra("todoId", r.todoId);
                prep.putExtra("todoWhy", r.todoWhy);
                prep.putExtra("todoTitle", r.todoTitle);
            }
            prep.putExtra("testTag", "trigtest:" + scene);
            ctx.sendBroadcast(prep);
            FileLog.i("Xinyu manual test trigger=scene"
                    + " scene=" + scene + " basis "
                    + r.basis + " bypass="
                    + diagTestBypass(ctx) + " noDedup="
                    + diagTestNoDedup(ctx));
            return true;
        } catch (Throwable t) {
            FileLog.i("Xinyu manual test fail scene="
                    + scene + " " + t);
            return false;
        }
    }

    // ================= v1277: 面板动作分发 ============
    /** v1277: 面板动作两档的分发——原问答卡答复
     * （PanelAsk）与推荐动作卡答复（放 / 打开看
     * 看 / 不要）。根因：面板（BubbleWindow）跑
     * 在 SystemUI 进程，MorningReceiver 在
     * Manifest 里 exported=false，面板发来的显
     * 式广播被系统静默丢掉（v1276 日志证实：点
     * 两次「放」，recoAction 零行）；RECO_TEST
     * 能通只因它是从同一应用的 MainActivity 发
     * 的。修法：新建导出的 PanelActionReceiver
     * （filter 只列这两个应用内自定义 action）
     * 接住面板广播，转调这里；同一应用内直发
     * 仍走 onReceive 同一条。MorningReceiver 本
     * 身保持不导出（BOOT / 电源动作不暴露）。
     * 返回 true = 已接住处理。 */
    public static boolean handlePanelAction(Context ctx,
            Intent intent) {
        if (intent == null) return false;
        if (ACTION_PANEL_ASK_ACTION.equals(
                intent.getAction())) {
            PanelAsk.Candidate c =
                    new PanelAsk.Candidate();
            c.id = intent.getStringExtra("id");
            c.kind = intent.getStringExtra("kind");
            c.name = intent.getStringExtra("name");
            c.pkg = intent.getStringExtra("pkg");
            c.word = intent.getStringExtra("word");
            c.tagA = intent.getStringExtra("tagA");
            c.tagB = intent.getStringExtra("tagB");
            c.text = intent.getStringExtra("text");
            PanelAsk.answer(ctx, c,
                    intent.getStringExtra("act"),
                    intent.getStringExtra("value"));
            return true;
        }
        // v1271: 推荐动作卡答复（放/打开看看/不要）
        // 与诊断「问答卡打开 App（测试）」手动测试。
        if (ACTION_RECO_ACTION.equals(
                intent.getAction())) {
            recoAction(ctx, intent);
            return true;
        }
        // v1278: 待办动作（提醒卡按钮 / 待办行圆圈
        // 销账）——与问答卡/推荐卡同一根因，面板跨
        // 进程发给不导出的 MorningReceiver 到不了
        // （v1277 漏的第三档，wei 06:11 定接进来）；
        // 原 onReceive 里那支内联分发搬到这里，
        // onReceive 与 PanelActionReceiver 共用一条。
        if (ACTION_TODO_ACTION.equals(
                intent.getAction())) {
            String id = intent.getStringExtra("todoId");
            String act = intent.getStringExtra("act");
            if ("done".equals(act)) {
                XinyuPeopleTodo.done(ctx, id, "提醒卡上点的");
            } else if ("snooze".equals(act)) {
                XinyuPeopleTodo.snooze(ctx, id);
            } else if ("reject".equals(act)) {
                XinyuPeopleTodo.reject(ctx, id);
            } else if ("confirm".equals(act)) {
                // v1246: 面板待办卡上点“确认进账”——
                // 暂定转正，与 App 里“对，盯着”同一
                // 个 confirmTodo。
                XinyuPeopleTodo.confirmTodo(ctx, id);
            }
            FileLog.i("XinyuTodo action=" + act);
            notifyTodoChanged(ctx);
            return true;
        }
        return false;
    }

    // ================= v1271: 推荐动作卡执行 ============
    // 面板点「放」/「打开看看」/「不要」与诊断四行
    // 手动测试共用这一套真执行入口（不只记日志）。

    /** v1271: 面板推荐卡答复——act: play（拉音乐
     * App 接着放）/ open（按两档打开）/ dismiss
     * （不要）。三档都撤卡（答完消失）。 */
    private static void recoAction(Context ctx,
            Intent intent) {
        try {
            String id = intent.getStringExtra("id");
            String act = intent.getStringExtra("act");
            RecoCard.Card c = new RecoCard.Card();
            c.id = id == null ? "" : id;
            c.scene = intent.getStringExtra("scene");
            c.kind = intent.getStringExtra("kind");
            c.name = intent.getStringExtra("name");
            c.pkg = intent.getStringExtra("pkg");
            c.keyword = intent.getStringExtra("keyword");
            c.text = intent.getStringExtra("text");
            c.style = intent.getStringExtra("style");
            c.directUri = intent.getStringExtra("directUri");
            c.directId = intent.getStringExtra("directId");
            c.directIdKind =
                    intent.getStringExtra("directIdKind");
            c.spares = intent.getStringExtra("spares");
            if (c.scene == null) c.scene = "";
            if (c.kind == null) c.kind = "";
            if (c.name == null) c.name = "";
            if (c.pkg == null) c.pkg = "";
            if (c.keyword == null) c.keyword = "";
            if (c.style == null) c.style = "";
            if (c.directUri == null) c.directUri = "";
            if (c.directId == null) c.directId = "";
            if (c.directIdKind == null) c.directIdKind = "";
            if (c.spares == null) c.spares = "";
            // v1351: 撤卡的动作各管各的（顶上统一先撤
            // 已摘掉——「换一首/换一部」点下去不能先
            // 撤卡，见下面各分支）。
            if ("dismiss".equals(act)) {
                RecoCard.remove(ctx, c.id);
                FileLog.i("RecoCard answer id=" + c.id
                        + " act=dismiss");
                return;
            }
            // v1368: 「不感兴趣」就是撤卡（wei
            // 2026-12-26 09:02 定，推翻 v1367「不喜欢
            // 走前进路」）：卡直接撤掉，不记负反馈、
            // 不切歌；正在补的那批直接作废（清在途记
            // 录，补批到了也不再推新卡——作废口在
            // NotificationService.refillVoid）。负反馈
            // 挪到换一首（见下面 next 分支）。
            if ("dislike".equals(act)) {
                RecoCard.remove(ctx, c.id);
                MediaPlay.clearRefillInflight(ctx, c.id);
                FileLog.i("RecoCard answer id=" + c.id
                        + " act=dislike remove");
                return;
            }
            // v1350: 「换一首/换一部」——先从这张卡同批
            // 多备的 5 首/5 部里取下一首（wei 2026-12-20
            // 02:32 定「还是由 AI 推荐」、02:33 定「推
            // 荐的时候就多备几首」、点「备 5 首」；备
            // 选在卡上，点换不用现问 AI）。备选走完了
            // 再找 AI 要新一批（托给 NS；v1351 起老
            // 卡没撤，NS 负责上新卡再撤老卡；AI 也没新
            // 的就把老卡带话留回来）。卡永远不静默消
            // 失（v1329 那路
            // nextPick 回空、卡直接没了，是这次修的
            // 根因；StyleReco.nextPick 不再走这条路）。
            if ("next".equals(act)) {
                if (!c.style.isEmpty()) {
                    // v1368: 换一首才是负反馈（wei
                    // 2026-12-26 09:02 定）——点换一首
                    // 就是这首不喜欢，先记一次负反馈
                    // （跟原来点不感兴趣记的那种一样，
                    // 同风格下次少推），再切下一首。
                    StyleReco.noteFeedback(ctx, c.style,
                            false);
                    String kind = "video".equals(c.kind)
                            ? StyleReco.KIND_DRAMA
                            : StyleReco.KIND_SONG;
                    MediaPlay.SpareTake take =
                            MediaPlay.takeSpare(c.spares);
                    if (take != null && take.spare != null
                            && take.spare.title != null
                            && !take.spare.title.trim()
                                    .isEmpty()) {
                        String next =
                                take.spare.title.trim();
                        // v1356: 文本去重（wei 2026-12-22
                        // 定「除非文本全部一样」）——新卡
                        // 与面板上那张（peek）标题完全一
                        // 样才跳过，不一样就放行。v1352
                        // 的 2 分钟同卡同备选已撤：v1355
                        // 真机 01:35 连点 7 下换一部，后
                        // 5 下全被它拦了。点按本身不再拦，
                        // 拦的是结果一样的卡（v1351 那次
                        // 连点两下取了两次「绿色」：第二
                        // 张「绿色」和面板上那张一样，所
                        // 以拦；备选不一样就轮着换）。
                        RecoCard.Card peek =
                                RecoCard.peek(ctx);
                        if (peek != null
                                && MediaPlay.sameRecoText(
                                        c.kind, next,
                                        peek.kind,
                                        peek.name)) {
                            FileLog.i("RecoCard answer id=" + c.id
                                    + " act=next dup-skip same-text spare="
                                    + next);
                            return;
                        }
                        StyleReco.noteSkipped(ctx, kind,
                                c.name);
                        RecoCard.Card nc =
                                new RecoCard.Card();
                        nc.scene = c.scene;
                        nc.kind = c.kind;
                        nc.name = next;
                        nc.keyword = next;
                        nc.pkg = c.pkg;
                        nc.style = c.style;
                        nc.spares = take.rest;
                        nc.createdAt = System
                                .currentTimeMillis();
                        nc.id = "reco-" + c.scene + "-"
                                + nc.createdAt;
                        boolean isDrama = StyleReco
                                .KIND_DRAMA.equals(kind);
                        nc.text = isDrama
                                ? "换一部「" + c.style
                                        + "」类型的：《" + next
                                        + "》，要不要打开看看？"
                                : "换一首「" + c.style
                                        + "」风格的：《" + next
                                        + "》，还没听过，要不要"
                                        + "放来听听？";
                        RecoCard.offer(ctx, nc);
                        // v1351: 新卡先上队，老卡再撤（同
                        // 一个 handler 里换卡，不留空窗）。
                        RecoCard.remove(ctx, c.id);
                        // v1337: 换出来的歌/剧卡也触发直放管线
                        // （托给 NS 执行；本进程不直接问 AI）。
                        // v1350: 备选的歌手也带过去（网页查
                        // ID 时当歌手锚点；视频没有歌手）。
                        // 查不到 ID 卡照样在，点卡走现成的
                        // 搜索回落（02:30 口径），不续播错歌。
                        if ("song".equals(nc.kind)
                                || "video".equals(nc.kind)) {
                            sendMediaIdAsk(ctx, nc.kind,
                                    nc.name,
                                    take.spare.singer == null
                                            ? ""
                                            : take.spare.singer,
                                    nc.pkg, null);
                        }
                        FileLog.i("RecoCard answer id="
                                + c.id + " act=next spare="
                                + next + " left=" + take.left);
                    } else {
                        // v1356: 补批那路点按不再去重——
                        // v1352 的 2 分钟同卡「refill」已
                        // 撤（v1355 真机：点换一部第二下
                        // 走补批、后面 5 下全被拦）。两次
                        // 点按各托一次 NS；NS 上卡前按文
                        // 本比对，推回同一首/同一部时第
                        // 二张一样的卡不上（见 NS
                        // finishMediaPlayRecoCard /
                        // finishMediaPlayRecoSearchCard），
                        // 老卡留着。
                        // v1359: 补批在路上的时候再点不
                        // 另发一批（2026-12-23 真机：15
                        // 下换一首各发一批，一起回来把
                        // 3 张卡队挤满、全被扔了）。在途
                        // 记录按卡记（见 MediaPlay 补批
                        // 在途记录，120 秒超时）；只拦补
                        // 批，不拦备选（备选那路在上面已
                        // 经走了）。
                        if (MediaPlay.isRefillInflight(
                                ctx, c.id)) {
                            FileLog.i("RecoCard answer id="
                                    + c.id
                                    + " act=next refill-inflight");
                            return;
                        }
                        MediaPlay.markRefillInflight(ctx,
                                c.id);
                        sendMediaRecoRefill(ctx, c);
                        FileLog.i("RecoCard answer id="
                                + c.id + " act=next refill");
                    }
                } else {
                    // v1351: 风格空的卡点换——不撤卡（卡
                    // 留在面板上），只记一行；面板只在
                    // style 非空时显示换一首/换一部，正常
                    // 点不到这里。
                    FileLog.i("RecoCard answer id=" + c.id
                            + " act=next no-style");
                }
                return;
            }
            // v1372: 「换一家」——美食卡（kind=shop，scene=meal）从轮换队里
            // 取下一家（排除当前卡）；没得换就留着老卡，不静默消失。
            // 新卡先上队、老卡再撤（同 v1351 换一首口径）；新卡那家排队尾。
            if ("foodnext".equals(act)) {
                String nextShop = foodOrderPickShop(ctx,
                        dateOfMs(System.currentTimeMillis()),
                        c.name);
                if (nextShop == null
                        || nextShop.isEmpty()) {
                    FileLog.i("FoodOrder answer id=" + c.id
                            + " act=foodnext none");
                    return;
                }
                RecoCard.Card peek = RecoCard.peek(ctx);
                if (peek != null
                        && nextShop.equals(peek.name)) {
                    FileLog.i("FoodOrder answer id=" + c.id
                            + " act=foodnext dup-skip shop="
                            + nextShop);
                    return;
                }
                RecoCard.Card nc = new RecoCard.Card();
                nc.scene = c.scene;
                nc.kind = c.kind;
                nc.name = nextShop;
                nc.keyword = nextShop;
                nc.pkg = c.pkg;
                nc.text = "换一家：「" + nextShop
                        + "」，要不要打开看看？";
                nc.createdAt = System.currentTimeMillis();
                nc.id = "reco-" + c.scene + "-"
                        + nc.createdAt;
                RecoCard.offer(ctx, nc);
                RecoCard.remove(ctx, c.id);
                foodRotatePush(ctx, nextShop);
                FileLog.i("FoodOrder answer id=" + c.id
                        + " act=foodnext shop=" + nextShop);
                return;
            }
            if ("play".equals(act)) {
                RecoCard.remove(ctx, c.id);
                // v1290: 面板侧已走搜歌深链时这里只记账，
                // 不再发 RECO_PLAY（不续队列按播放）。
                boolean panelOpen = intent.getBooleanExtra(
                        "panelOpen", false);
                if (panelOpen) {
                    // v1329: 点了「放」＝接受了这次风格
                    // 推荐（赞），下次同风格多推一点。
                    if (!c.style.isEmpty()) {
                        StyleReco.noteFeedback(ctx, c.style,
                                true);
                    }
                    // v1347: 面板已发出卡自带的直放链接，
                    // 武装播放证实（播对了才缓存这条 ID）。
                    MediaPlay.armPlayConfirm(c.kind, c.name,
                            c.pkg, c.directId, c.directIdKind,
                            c.directUri);
                    // v1353: 面板侧用的小窗值与窗口模式
                    // 结果（随广播来；没有就回落到本进程
                    // 静态值／空）——面板在 SystemUI 进程，
                    // 它的日志到不了导出文件，这里是唯一
                    // 能看见 mini 真值的行。
                    boolean panelMini = intent.getBooleanExtra(
                            "panelMini", FeatureFlags.miniwindow);
                    String panelWin = intent.getStringExtra(
                            "panelWin");
                    if (panelWin == null) {
                        panelWin = "";
                    }
                    FileLog.i("RecoCard answer id=" + c.id
                            + " act=play panelOpen deepLink"
                            + " mini=" + panelMini
                            + " win=" + panelWin);
                    return;
                }
                // v1290: 面板没走深链时这里也先试一次搜
                // 歌深链（resolveOpen，song 档；搜得到
                // 就直接打开搜索页、不发 RECO_PLAY；搜不
                // 到回落到原有前台拉起＋等 Session 按播放）。
                // v1337: 直放档（resolveOpen 读到记下的直放
                // 链接）与搜索档都先走深链；直放档直接播，
                // 不续队列。
                // v1345: 放也跟 miniwindow 设置走（wei
                // 2026-12-19 20:20 定「全部统一」；v1334
                // 的 false 全屏已撤）。面板没走深链时
                // 这里补发。
                // v1346: 卡自带的直放链接优先发（卡上没带
                // 才走下面 resolveOpen 找链接账；23:06 那
                // 次链接账读不到、回落续队列放了别的歌）。
                if (c.directUri != null
                        && !c.directUri.isEmpty()) {
                    RecoCard.OpenPlan p2 =
                            new RecoCard.OpenPlan();
                    p2.mode = "direct";
                    p2.uri = c.directUri;
                    p2.pkg = c.pkg;
                    p2.detail = "卡自带的直放链接";
                    boolean ok = openRecoPlan(ctx, p2, c,
                            FeatureFlags.miniwindow);
                    if (ok && !c.style.isEmpty()) {
                        StyleReco.noteFeedback(ctx, c.style,
                                true);
                    }
                    FileLog.i("RecoCard answer id=" + c.id
                            + " act=play deepLink mode=card-direct"
                            + " ok=" + ok + " mini="
                            + FeatureFlags.miniwindow);
                    return;
                }
                RecoCard.OpenPlan p =
                        RecoCard.resolveOpen(ctx, c);
                // v1346: resolveOpen 查账留一行（下次再 miss
                // 时日志里看得见 mode、有没有 uri、账里几条）。
                FileLog.i("RecoCard answer id=" + c.id
                        + " act=play resolveOpen mode="
                        + (p == null ? "null" : p.mode)
                        + " uriEmpty=" + (p == null
                                || p.uri == null
                                || p.uri.isEmpty())
                        + " links=" + RecoCard.linkCount(ctx));
                if (p != null && ("search".equals(p.mode)
                        || "direct".equals(p.mode))
                        && p.uri != null && !p.uri.isEmpty()) {
                    boolean ok = openRecoPlan(ctx, p, c,
                            FeatureFlags.miniwindow);
                    if (ok && !c.style.isEmpty()) {
                        StyleReco.noteFeedback(ctx, c.style,
                                true);
                    }
                    FileLog.i("RecoCard answer id=" + c.id
                            + " act=play deepLink mode=" + p.mode
                            + " ok=" + ok + " " + p.detail);
                    return;
                }
                // v1278: 面板侧已直接处理过（有 Session
                // 直接按了播放）时这里只武装等 Session
                // （tryRecoPlay 验包名，只放目标 App，
                // 是面板直按的兜底）。
                // v1284: 面板什么都没做成时改回前台拉
                // 起 App（wei 2026-12-16 07:44 定「改
                // 成前台唤醒播放吧」；后台播放已撤，
                // NS 侧不再发播放键）。面板已拉起时
                // 这里不再重复拉；面板没拉时这里补拉
                // 一次，再发 RECO_PLAY 武装等 Session。
                // 目标包是卡上的那家（pickMusicPkg 定
                // 的），五家音乐 App 都走同一条路。
                boolean panelDid = intent.getBooleanExtra(
                        "panelPlay", false)
                        || intent.getBooleanExtra(
                                "panelLaunched", false);
                String pkg = RecoCard.pickMusicPkg(ctx, c.pkg);
                if (pkg == null) {
                    FileLog.i("RecoCard play fail id="
                            + c.id + " no music app");
                    return;
                }
                boolean launched = panelDid;
                if (!panelDid) {
                    // v1345: 补拉也跟 miniwindow 设置走。
                    launched = launchAppPkg(ctx, pkg,
                            FeatureFlags.miniwindow);
                    FileLog.i("RecoPlay fgLaunch pkg="
                            + pkg + " ok=" + launched
                            + " via=app mini="
                            + FeatureFlags.miniwindow);
                }
                Intent play = new Intent(
                        NotificationService.ACTION_RECO_PLAY);
                play.putExtra("pkg", pkg);
                play.putExtra("song", c.name);
                ctx.sendBroadcast(play);
                // v1329: 点了「放」＝接受了这次风格推荐。
                if (!c.style.isEmpty()) {
                    StyleReco.noteFeedback(ctx, c.style,
                            true);
                }
                FileLog.i("RecoCard answer id=" + c.id
                        + " act=play pkg=" + pkg
                        + " song=" + c.name
                        + " launched=" + launched
                        + " panelDid=" + panelDid);
                return;
            }
            if ("open".equals(act)) {
                RecoCard.remove(ctx, c.id);
                RecoCard.OpenPlan p =
                        RecoCard.resolveOpen(ctx, c);
                boolean panelOpen = intent.getBooleanExtra(
                        "panelOpen", false);
                boolean ok;
                if (panelOpen) {
                    // v1278: 面板侧已直接发了深链（走
                    // 系统解析），这里只记账——直达档
                    // 刷新一次用过的链接；搜索档无账
                    // 可记。不再重复打开。
                    ok = true;
                    // v1347: 面板已发出直放/直达链接，武装
                    // 播放证实（播对了才缓存这条 ID；搜索
                    // 档没 ID，武装里提不到就不武装）。
                    MediaPlay.armPlayConfirm(c.kind, c.name,
                            c.pkg, c.directId, c.directIdKind,
                            c.directUri);
                    // v1329: 点了「打开看看」＝接受了
                    // 这次风格推荐。
                    if (!c.style.isEmpty()) {
                        StyleReco.noteFeedback(ctx, c.style,
                                true);
                    }
                    if ("direct".equals(p.mode)
                            && c != null) {
                        RecoCard.saveLink(ctx, c.name,
                                c.kind, p.pkg, p.uri);
                    }
                    // v1353: 面板侧用的小窗值与窗口模式
                    // 结果（同 play 分支）。
                    boolean panelMini = intent.getBooleanExtra(
                            "panelMini", FeatureFlags.miniwindow);
                    String panelWin = intent.getStringExtra(
                            "panelWin");
                    if (panelWin == null) {
                        panelWin = "";
                    }
                    FileLog.i("RecoCard answer id=" + c.id
                            + " act=open mode=" + p.mode
                            + " ok=" + ok + " panelOpen "
                            + p.detail
                            + " mini=" + panelMini
                            + " win=" + panelWin);
                } else if (c.directUri != null
                        && !c.directUri.isEmpty()) {
                    // v1346: 卡自带的直放链接优先发（同 play
                    // 分支；视频卡「打开看看」也走这里）。
                    RecoCard.OpenPlan p2 =
                            new RecoCard.OpenPlan();
                    p2.mode = "direct";
                    p2.uri = c.directUri;
                    p2.pkg = c.pkg;
                    p2.detail = "卡自带的直放链接";
                    ok = openRecoPlan(ctx, p2, c,
                            FeatureFlags.miniwindow);
                    if (ok && !c.style.isEmpty()) {
                        StyleReco.noteFeedback(ctx, c.style,
                                true);
                    }
                    FileLog.i("RecoCard answer id=" + c.id
                            + " act=open mode=card-direct"
                            + " ok=" + ok + " mini="
                            + FeatureFlags.miniwindow);
                } else {
                    ok = openRecoPlan(ctx, p, c,
                            FeatureFlags.miniwindow);
                    if (ok && !c.style.isEmpty()) {
                        StyleReco.noteFeedback(ctx, c.style,
                                true);
                    }
                    FileLog.i("RecoCard answer id=" + c.id
                            + " act=open mode=" + p.mode
                            + " ok=" + ok + " " + p.detail);
                }
                return;
            }
            RecoCard.remove(ctx, c.id);
            FileLog.i("RecoCard answer id=" + c.id
                    + " act=" + act + " unknown");
        } catch (Throwable t) {
            FileLog.i("RecoCard action fail " + t);
        }
    }

    /** v1271: 按打开方案真执行——direct/search 走
     * ACTION_VIEW（打不开回落到只打开 App），
     * launch 只打开 App；直达链用过一次就刷新
     * 时间戳。返回是否成功发出。 */
    private static boolean openRecoPlan(Context ctx,
            RecoCard.OpenPlan p, RecoCard.Card c,
            boolean freeform) {
        try {
            if (p == null || p.mode == null
                    || p.mode.isEmpty()) {
                return false;
            }
            if ("direct".equals(p.mode)
                    || "search".equals(p.mode)) {
                try {
                    Intent it = new Intent(
                            Intent.ACTION_VIEW,
                            android.net.Uri.parse(p.uri));
                    // v1334: 推荐卡「打开」跟普通通知同步
                    // 打开方式——走 MiniWindow 同款通道
                    // （miniwindow 设置：小窗/全屏），不再
                    // 裸 startActivity 恒全屏。失败回落到
                    // 只打开 App（老规矩）。
                    boolean ok = MiniWindow.startActivity(
                            ctx, it, p.pkg, freeform);
                    if (ok) {
                        FileLog.i("RecoCard open mode=" + p.mode
                                + " pkg=" + p.pkg + " mini="
                                + freeform);
                        if ("direct".equals(p.mode)
                                && c != null) {
                            RecoCard.saveLink(ctx, c.name,
                                    c.kind, p.pkg, p.uri);
                            // v1347: 直放链接发出，武装播放
                            // 证实（播对了才缓存这条 ID；
                            // 搜索档不走这里）。
                            MediaPlay.armPlayConfirm(c.kind,
                                    c.name, c.pkg, c.directId,
                                    c.directIdKind, p.uri);
                        }
                        return true;
                    }
                    FileLog.i("RecoCard open uri fail "
                            + p.mode + " mini open failed");
                } catch (Throwable t) {
                    FileLog.i("RecoCard open uri fail "
                            + p.mode + " " + t);
                }
                if (p.pkg != null
                        && !p.pkg.isEmpty()) {
                    return launchAppPkg(ctx, p.pkg, freeform);
                }
                return false;
            }
            if ("launch".equals(p.mode)) {
                return launchAppPkg(ctx, p.pkg, freeform);
            }
            return false;
        } catch (Throwable t) {
            FileLog.i("RecoCard open fail " + t);
            return false;
        }
    }

    /** v1271: 只打开 App（getLaunchIntentForPackage，
     * 与 BubbleWindow 现有四处同口径）。 */
    private static boolean launchAppPkg(Context ctx,
            String pkg, boolean freeform) {
        try {
            if (ctx == null || pkg == null
                    || pkg.isEmpty()) {
                return false;
            }
            Intent it = ctx.getPackageManager()
                    .getLaunchIntentForPackage(pkg);
            if (it == null) return false;
            // v1334: 与 openRecoPlan 同款——走 MiniWindow
            // 通道（miniwindow 设置），不再裸 startActivity。
            boolean ok = MiniWindow.startActivity(
                    ctx, it, pkg, freeform);
            if (ok) {
                FileLog.i("RecoCard launch pkg=" + pkg
                        + " mini=" + freeform);
            }
            return ok;
        } catch (Throwable t) {
            FileLog.i("RecoCard launch fail pkg=" + pkg
                    + " " + t);
            return false;
        }
    }

    /** v1271: 放歌用的音乐 App——卡上带的优先，
     * 没有就上次放歌那家，再没有就已装的已知音
     * 乐 App 第一家；都没有返回 null。 */
    // v1278: pickMusicPkg 搬到 RecoCard（面板侧直接
    // 放歌也要用，共用一份实现）。

    /** v1271: 诊断「问答卡打开 App（测试）」手动
     * 测试——点一下真执行、真打开、真放歌。规矩
     * 同 v1260 触发检测：手动点按不计节流，安静
     * 时段不拦手动测试，总开关与题材静默照常拦
     * （解除拦截开着时题材静默也不拦）。结果回
     * testfb（tag 由调用方给）。 */
/** v1282: 诊断「问答卡打开 App（测试）」真路
* 测试——不再直接插卡（v1273 的 offerTest 直
* 插口已撤）。点下去只做门检查（总开关、题
* 材静默、临时静默、场景压制、歌档须有认识
* 的音乐 App），通过就发 ACTION_SCENE_PREP
* 给 NS，让 NS 按正常心语流程真跑一遍：
* AI 生成推荐句 → ACTION_SCENE 闪药丸（药丸
* 走正常闪送链，testTag 随广播透传、语音漏
* 斗按诊断测试口径放行）→ maybeOfferReco-
* Card 经正常 offer() 进队（队尾、不插队首；
* 卡 id 仍带 reco-test- 前缀，只为面板侧认
* 手动测试卡、安静时段不拦显示）。成败由 NS
* 生成完回 testfb（本方法不再当场报结果）。
* 手动点按不计节流、不写去重账，安静时段
* 不拦手动测试，总开关与题材静默照常拦
* （与触发检测组同口径）。 */
/** v1340: 歌曲/视频直放随机测试（诊断页「立即测试」）。
 * v1337–v1339 是从池子里随机抽一首他听过的歌/看过
 * 的剧再问 ID；池子本来就脏（放歌记录里的署名行/
 * 歌词句），抽它就是打地鼠。wei 12:26–12:27 定诊
 * 断本来就是随机推荐（「本来就随机推荐」），改成
 * 让 AI 按他现在的风格＋常听/常看＋常听歌手随机
 * 推荐一首/一部（标题＋ID 一次给回来），托给 NS
 * 跑完整管线（问 AI 推荐 → 合成直放链接 → 真发
 * 出去播），结果由 NS 回 testfb。池子不再参与诊
 * 断（真实推荐流还用它，v1339 的过滤还在）。 */
/** v1351: 诊断视频兜底风格——诊断剧测试（recoTest
 * drama）固定写悬疑犯罪（见下）；视频诊断（直接问
 * AI 推荐那路）归纳没证据时用同一个值作锚点问 AI，
 * 不空手问（2026-12-20 05:49 日志：视频诊断
 * reco=noground、补批 AI 回 {}）。歌诊断没有对应
 * 的测试风格，传空、没数据时照旧 noground。
 * v1352: 诊断视频锚点剧——光给风格词不够，AI
 * 三次回 {}（06:24/06:25/06:50 日志）：风格词
 * 后面没有具体剧名可依。锚点用《白夜追凶》（剧
 * 测试那路推荐过、他也点过，是他看过的剧；凡
 * 人修仙传是修仙不是悬疑犯罪，配不上这个风格，
 * 不作锚点）。 */
private static final String DIAG_VIDEO_STYLE =
        "悬疑犯罪";
private static final String DIAG_VIDEO_ANCHOR =
        "白夜追凶";

private static void recoDirectPlayTest(Context ctx,
        String kind, String testTag) {
    try {
        boolean song = "songplay".equals(kind);
        String pkg = song
                ? RecoCard.pickMusicPkg(ctx, null)
                : RecoCard.videoAppPkg(ctx);
        if (pkg == null || pkg.isEmpty()) {
            VoiceAnnouncer.reportTestResult(ctx, testTag,
                    false, "没测成：手机上没装认识的"
                    + (song ? "音乐 App" : "视频 App"));
            return;
        }
        if (song) {
            sendMediaRecoAsk(ctx, "song", pkg, testTag);
        } else {
            // v1351: 视频诊断带兜底风格（与剧测试同值）。
            // v1352: 再带锚点剧（光给风格词 AI 回 {}，
            // 见 DIAG_VIDEO_ANCHOR）。
            sendMediaRecoAsk(ctx, "video", pkg, testTag,
                    DIAG_VIDEO_STYLE, DIAG_VIDEO_ANCHOR);
        }
    } catch (Throwable t) {
        FileLog.i("MediaPlay test fail kind=" + kind
                + " " + t);
        try {
            VoiceAnnouncer.reportTestResult(ctx, testTag,
                    false, "没测成：异常 " + t);
        } catch (Throwable ignored) {
        }
    }
}

/** v1348: 视频直放分平台测试——诊断页每家各一
 * 行，点哪家测哪家：先验这家装没装（没装报没测
 * 成，不托给 NS），装了托给 NS 跑完整管线（问 AI
 * 推荐一部 → 网页搜 ID → 合成直放链接 → 上面板
 * 一张卡；腾讯/芒果查 ID 不支持，卡上点开进 App
 * 搜）。v1356: 音乐也分平台（同形）：kind="song"
 * 时不带兜底风格/锚点（与通用歌曲诊断同路），kind
 * 的值是 sendMediaRecoAsk 要的 "song"/"video"。 */
private static void recoDirectPlayTestPkg(Context ctx,
        String kind, String pkg, String name,
        String testTag) {
    try {
        android.content.pm.PackageManager pm =
                ctx.getPackageManager();
        if (pm.getLaunchIntentForPackage(pkg) == null) {
            VoiceAnnouncer.reportTestResult(ctx, testTag,
                    false, "没测成：手机上没装" + name);
            return;
        }
        if ("song".equals(kind)) {
            sendMediaRecoAsk(ctx, "song", pkg, testTag);
        } else {
            // v1351: 视频诊断带兜底风格（与剧测试同值）。
            // v1352: 再带锚点剧（见 DIAG_VIDEO_ANCHOR）。
            sendMediaRecoAsk(ctx, "video", pkg, testTag,
                    DIAG_VIDEO_STYLE, DIAG_VIDEO_ANCHOR);
        }
    } catch (Throwable t) {
        FileLog.i("MediaPlay test fail pkg=" + pkg
                + " " + t);
        try {
            VoiceAnnouncer.reportTestResult(ctx, testTag,
                    false, "没测成：异常 " + t);
        } catch (Throwable ignored) {
        }
    }
}

/** v1340: 诊断随机推荐托给 NS（ACTION_MEDIA_RECO_ASK；
 * 不带标题——标题由 NS 里 AI 按风格＋常听/常看＋
 * 常听歌手随机推荐出来。仿 ACTION_SHOP_TITLE_ASK
 * 同形）。 */
private static void sendMediaRecoAsk(Context ctx,
        String kind, String pkg, String testTag) {
    sendMediaRecoAsk(ctx, kind, pkg, testTag, null);
}

/** v1351: 同上，带兜底风格——诊断归纳没结论、也
 * 没有常听/常看标题时，NS 用这个风格问 AI，不空
 * 手问（视频诊断传 DIAG_VIDEO_STYLE；歌诊断传
 * 空）。 */
private static void sendMediaRecoAsk(Context ctx,
        String kind, String pkg, String testTag,
        String fallbackStyle) {
    sendMediaRecoAsk(ctx, kind, pkg, testTag,
            fallbackStyle, null);
}

/** v1352: 同上，再带锚点剧——兜底风格后面没有具
 * 体剧名可依时，NS 把锚点剧拼进提示词（视频诊
 * 断传 DIAG_VIDEO_ANCHOR；歌诊断不传）。 */
private static void sendMediaRecoAsk(Context ctx,
        String kind, String pkg, String testTag,
        String fallbackStyle, String fallbackAnchor) {
    try {
        android.content.Intent ask =
                new android.content.Intent(
                        NotificationService
                                .ACTION_MEDIA_RECO_ASK);
        ask.putExtra("kind", kind);
        ask.putExtra("pkg", pkg);
        if (testTag != null) {
            ask.putExtra("testTag", testTag);
        }
        if (fallbackStyle != null
                && !fallbackStyle.isEmpty()) {
            ask.putExtra("fallbackStyle", fallbackStyle);
        }
        if (fallbackAnchor != null
                && !fallbackAnchor.isEmpty()) {
            ask.putExtra("fallbackAnchor", fallbackAnchor);
        }
        ctx.sendBroadcast(ask);
        FileLog.i("MediaPlay reco ask kind=" + kind
                + " pkg=" + pkg
                + (testTag == null ? ""
                        : " tag=" + testTag));
    } catch (Throwable ignored) {
    }
}

/** v1350: 备选走完了，找 AI 要新一批（同风格、同
 * 平台；托给 NS 跑推荐管线）。v1351 起老卡没撤
 * （点换时老卡留在面板上）——NS 负责：新一批到
 * 了上新卡再撤老卡，AI 没新的就把老卡带话留回来
 * （今天同风格的新歌就这一首了
 * / 新剧 / 新电影就这一部了）。老卡全貌带过去，
 * NS 才拼得回同一张卡；exclude 带上跳过的这首＋
 * 已备完那批的标题，新一批不再重复。 */
private static void sendMediaRecoRefill(Context ctx,
        RecoCard.Card c) {
    try {
        android.content.Intent ask =
                new android.content.Intent(
                        NotificationService
                                .ACTION_MEDIA_RECO_ASK);
        ask.putExtra("kind", c.kind);
        ask.putExtra("pkg", c.pkg);
        ask.putExtra("refillId", c.id);
        ask.putExtra("refillScene", c.scene);
        ask.putExtra("refillName", c.name);
        ask.putExtra("refillKeyword", c.keyword);
        ask.putExtra("refillText", c.text);
        ask.putExtra("refillStyle", c.style);
        ask.putExtra("refillDirectUri", c.directUri);
        ask.putExtra("refillDirectId", c.directId);
        ask.putExtra("refillDirectIdKind", c.directIdKind);
        MediaPlay.SpareBatch b =
                MediaPlay.decodeSpares(c.spares);
        ask.putExtra("refillMedia", b.media);
        StringBuilder ex = new StringBuilder();
        ex.append(c.name);
        for (MediaPlay.Reco r : b.spares) {
            if (r == null || r.title == null
                    || r.title.trim().isEmpty()) continue;
            ex.append('\n').append(r.title.trim());
        }
        ask.putExtra("refillExclude", ex.toString());
        ctx.sendBroadcast(ask);
        FileLog.i("MediaPlay reco refill kind=" + c.kind
                + " pkg=" + c.pkg + " style=" + c.style);
    } catch (Throwable ignored) {
    }
}

/** v1337: 直放问询托给 NS（「换一首/换一部」用；仿
 * ACTION_SHOP_TITLE_ASK 同形）。v1340：诊断随机测
 * 试改走 sendMediaRecoAsk，不再托这条。 */
private static void sendMediaIdAsk(Context ctx,
        String kind, String title, String artist,
        String pkg, String testTag) {
    try {
        android.content.Intent ask =
                new android.content.Intent(
                        NotificationService
                                .ACTION_MEDIA_ID_ASK);
        ask.putExtra("kind", kind);
        ask.putExtra("title", title);
        ask.putExtra("artist", artist);
        ask.putExtra("pkg", pkg);
        if (testTag != null) {
            ask.putExtra("testTag", testTag);
        }
        ctx.sendBroadcast(ask);
        FileLog.i("MediaPlay ask kind=" + kind
                + " title=" + title + " pkg=" + pkg
                + (testTag == null ? ""
                        : " tag=" + testTag));
    } catch (Throwable ignored) {
    }
}

private static void recoTest(Context ctx,
Intent intent) {
String kind = intent.getStringExtra("kind");
String testTag = intent.getStringExtra("testTag");
boolean bypass = intent.getBooleanExtra(
EXTRA_DIAG_BYPASS, false);
boolean noDedup = intent.getBooleanExtra(
EXTRA_DIAG_NODEDUP, false);
if (kind == null) kind = "";
if (testTag == null || testTag.isEmpty()) return;
// v1337: 歌曲/视频直放随机测试——不走心语生成路：
// 从池子里随机抽一首/一部（不写死），托给 NS 跑完
// 整管线（问 AI 要 ID → 合成直放链接 → 上面板一
// 张卡，点卡才播；v1344 起诊断不再直接发播放），
// 结果由 NS 回 testfb。
if ("songplay".equals(kind) || "videoplay".equals(kind)) {
    recoDirectPlayTest(ctx, kind, testTag);
    return;
}
// v1348: 视频直放分平台测试（诊断页每家各一行）。
if ("videoplay_iqiyi".equals(kind)) {
    recoDirectPlayTestPkg(ctx, "video",
            "com.qiyi.video", "爱奇艺", testTag);
    return;
}
if ("videoplay_qqlive".equals(kind)) {
    recoDirectPlayTestPkg(ctx, "video",
            "com.tencent.qqlive", "腾讯视频", testTag);
    return;
}
if ("videoplay_youku".equals(kind)) {
    recoDirectPlayTestPkg(ctx, "video",
            "com.youku.phone", "优酷", testTag);
    return;
}
if ("videoplay_mango".equals(kind)) {
    recoDirectPlayTestPkg(ctx, "video",
            "com.hunantv.imgo.activity", "芒果TV",
            testTag);
    return;
}
// v1356: 音乐直放分平台测试（诊断页每家各一行，
 // 照视频分平台那行的样子；点哪家测哪家，走同一
 // 套歌曲直放管线：风格推荐 → 该平台网页搜候选 →
 // 本地挑 ID → AI 核验 → 过了合成链接上卡）。
if ("songplay_meizu".equals(kind)) {
    recoDirectPlayTestPkg(ctx, "song",
            "com.meizu.media.music", "QQ音乐/魅族音乐",
            testTag);
    return;
}
if ("songplay_netease".equals(kind)) {
    recoDirectPlayTestPkg(ctx, "song",
            "com.netease.cloudmusic", "网易云音乐",
            testTag);
    return;
}
if ("songplay_kugou".equals(kind)) {
    recoDirectPlayTestPkg(ctx, "song",
            "com.kugou.android", "酷狗音乐", testTag);
    return;
}
if ("songplay_kuwo".equals(kind)) {
    recoDirectPlayTestPkg(ctx, "song",
            "cn.kuwo.player", "酷我音乐", testTag);
    return;
}
if ("songplay_migu".equals(kind)) {
    recoDirectPlayTestPkg(ctx, "song",
            "cmccwm.mobilemusic", "咪咕音乐", testTag);
    return;
}
if ("songplay_apple".equals(kind)) {
    recoDirectPlayTestPkg(ctx, "song",
            "com.apple.android.music", "Apple Music",
            testTag);
    return;
}
if ("songplay_qishui".equals(kind)) {
    recoDirectPlayTestPkg(ctx, "song",
            "com.luna.music", "汽水音乐", testTag);
    return;
}
try {
if (!xinyuGate(ctx)) {
VoiceAnnouncer.reportTestResult(ctx,
testTag, false,
"没测成：心语总开关关着");
return;
}
String scene = "song".equals(kind)? "listen"
: "drama".equals(kind)? "drama"
: "food".equals(kind)? "meal"
: "item".equals(kind)? "restock"
: "shop-visit";
if (!bypass && XinyuEnh.isTopicSilent(ctx,
XinyuEnh.topicOf(scene))) {
VoiceAnnouncer.reportTestResult(ctx,
testTag, false,
"没测成：题材静默（"
+ XinyuEnh.topicOf(scene) + "）");
return;
}
// v1273: 面板侧同门（场景/临时静默照常
// 管）——卡上去了面板也不露，不如当场
// 说没测成；安静时段手动测试照常。
if (TempSilence.suppressionOn(ctx)) {
VoiceAnnouncer.reportTestResult(ctx,
testTag, false,
"没测成：临时静默开着");
return;
}
if (SceneStateFile.sceneSuppressed()) {
VoiceAnnouncer.reportTestResult(ctx,
testTag, false,
"没测成：场景模式压制中");
return;
}
String material;
String matKind = scene;
String recoName = null;
String recoApp = null;
String shopKey = null;
String style = null;
if ("song".equals(kind)) {
String pkg = RecoCard.pickMusicPkg(ctx, null);
if (pkg == null) {
VoiceAnnouncer.reportTestResult(ctx,
testTag, false,
"没测成：手机上没装认识的"
+ "音乐 App");
return;
}
material = ""
+ "常听推荐：推荐《退后》这首歌。";
// v1282: 歌名兜底——AI 生成句里没取
// 到《》时挂卡用这个名（见 NS 侧
// maybeOfferRecoCard listen 分支）。
recoName = "退后";
} else if ("drama".equals(kind)) {
// v1329: 追剧推荐测试——风格固定写悬疑犯罪，
// 验 drama 场景整条路（生成→卡→视频 App 搜剧）。
material = ""
+ "追剧推荐：推荐《白夜追凶》这部剧。";
recoName = "白夜追凶";
style = DIAG_VIDEO_STYLE;
} else if ("food".equals(kind)) {
// v1329: 附近美食测试——现调一次高德周边餐饮
// POI，按口味挑一家；没位置/没匹配到当场报
// 没测成（不编店名）。
String[] pick = testFoodPoi(ctx);
if (pick == null) {
VoiceAnnouncer.reportTestResult(ctx,
testTag, false,
"没测成：附近没有按他口味匹配到的店"
+ "（或没记下家/公司位置）");
return;
}
material = "到饭点了，他在公司附近。附近推荐："
+ pick[0];
recoName = pick[1];
recoApp = RecoCard.PKG_AMAP;
} else if ("direct".equals(kind)) {
// v1346: 第二次直达必须测直达——从记忆里挑一家已记
// 下链接的店（23:11 两次都拿写死的「老街砂锅米线」
// 跑搜索档，记忆里没它链接，直达那档一次没测到）。
// 记忆里还没有可直达的店就不跑（不拿搜索卡充数）。
org.json.JSONObject remembered = null;
try {
java.util.List<org.json.JSONObject> links =
RecoCard.allLinks(ctx);
for (org.json.JSONObject o : links) {
if (o != null && "shop".equals(
o.optString("kind", ""))) {
remembered = o;
break;
}
}
} catch (Throwable ignored) {
}
if (remembered == null) {
VoiceAnnouncer.reportTestResult(ctx,
testTag, false,
"没测成：记忆里还没有可直达的店，"
+ "先用一次再测");
return;
}
shopKey = remembered.optString("name", "");
recoApp = remembered.optString("pkg", "");
if (shopKey.isEmpty() || recoApp.isEmpty()) {
VoiceAnnouncer.reportTestResult(ctx,
testTag, false,
"没测成：记下的直达店缺名字或包名");
return;
}
material = ""
+ "常去的店推荐：" + shopKey + "。";
} else if ("shop".equals(kind)) {
material = ""
+ "常去的店推荐：老街砂锅米线。";
shopKey = "老街砂锅米线";
// v1328: 这条测试场景是美团点单习惯（「再点一份」），
// 不是附近推荐——带来源 App=美团，卡应走美团搜，
// 不走高德导航（见 NS 侧 shop 分支 recoApp 优先）。
recoApp = RecoCard.PKG_MEITUAN;
} else if ("item".equals(kind)) {
material = ""
+ "补货提醒：抽纸快用完了。";
recoName = "抽纸";
recoApp = RecoCard.PKG_TAOBAO;
} else {
VoiceAnnouncer.reportTestResult(ctx, testTag,
false, "没测成：未知的测试项 " + kind);
return;
}
// v1282: 真路——发场景 prep 给 NS（与
// fireNewTriggerManual 同形：手动测试，
// 不计节流、不写去重账；另带 recoReal-
// Test，生成侧才放行挂卡并回 testfb）。
Intent prep = new Intent(ACTION_SCENE_PREP);
prep.putExtra("scene", scene);
prep.putExtra("material", material);
prep.putExtra("matKind", matKind);
prep.putExtra(EXTRA_MANUAL_TEST, true);
prep.putExtra(EXTRA_DIAG_BYPASS, bypass);
prep.putExtra(EXTRA_DIAG_NODEDUP, noDedup);
prep.putExtra(EXTRA_RECO_REAL_TEST, true);
prep.putExtra(EXTRA_TEST_TAG, testTag);
if (shopKey!= null) {
prep.putExtra(EXTRA_SHOP_KEY, shopKey);
}
if (recoName!= null) {
prep.putExtra(EXTRA_RECO_NAME, recoName);
}
if (recoApp!= null) {
prep.putExtra(EXTRA_RECO_APP, recoApp);
}
if (style!= null) {
prep.putExtra(EXTRA_STYLE, style);
}
ctx.sendBroadcast(prep);
FileLog.i("RecoTest real-flow fired kind=" + kind
+ " scene=" + scene + " tag=" + testTag);
} catch (Throwable t) {
FileLog.i("RecoTest fail kind=" + kind + " " + t);
try {
VoiceAnnouncer.reportTestResult(ctx,
testTag, false, "没测成：异常 " + t);
} catch (Throwable ignored) {
}
}
}

    /** v1260: 去重判断（触发侧；生成侧 handleScene-
     * Prep 另有复核，手动测试不写账）。返回 null =
     * 放行，否则为拦下的原因。 */
    private static String dedupWhy(
            SharedPreferences places, String scene,
            String shopKey, String dedupKey, long now) {
        String today = dateOfMs(now);
        if ("listen".equals(scene)) {
            if (today.equals(places.getString(
                    "sceneFiredDay_listen", ""))) {
                return "今天已经推过常听了";
            }
            return null;
        }
        // v1329: 追剧推荐当天只推一次（账由生成侧
        // 通用落账写 sceneFiredDay_drama）。
        if ("drama".equals(scene)) {
            if (today.equals(places.getString(
                    "sceneFiredDay_drama", ""))) {
                return "今天已经推过追剧了";
            }
            return null;
        }
        if ("restock".equals(scene)) {
            if (dedupKey != null && today.equals(
                    places.getString("sceneFiredKey_"
                            + "restock_" + dedupKey,
                            ""))) {
                return "这件今天已经提醒过了";
            }
            return null;
        }
        if ("gowork".equals(scene)) {
            if (today.equals(places.getString(
                    "sceneFiredDay_gowork", ""))) {
                return "今天已经提醒过通勤了";
            }
            return null;
        }
        if ("meds".equals(scene)) {
            if (dedupKey != null && today.equals(
                    places.getString("sceneFiredKey_"
                            + "meds_" + dedupKey, ""))) {
                return "这个时间点今天已经提醒过了";
            }
            return null;
        }
        if ("weekend".equals(scene)) {
            if (dedupKey != null && !places.getString(
                    "sceneFiredKey_weekend_" + dedupKey,
                    "").isEmpty()) {
                return "这周已经推荐过了";
            }
            return null;
        }
        if ("payday".equals(scene)) {
            if (today.equals(places.getString(
                    "sceneFiredDay_payday", ""))) {
                return "今天已经提醒过发薪了";
            }
            return null;
        }
        if ("shop-arrive".equals(scene)) {
            if (shopKey != null && today.equals(
                    places.getString("sceneFiredKey_"
                            + "shop-arrive_" + shopKey,
                            ""))) {
                return "这家店今天已经转告过了";
            }
            return null;
        }
        if ("shop-visit".equals(scene)) {
            if (shopKey != null && today.equals(
                    places.getString("sceneFiredKey_"
                            + "shop-visit_" + shopKey,
                            ""))) {
                return "这家店今天已经提醒过了";
            }
            if (shopKey != null && today.equals(
                    places.getString("sceneFiredKey_"
                            + "shop-arrive_" + shopKey,
                            ""))) {
                return "商家到达今天已经提过这家店，"
                        + "商家优先";
            }
            return null;
        }
        if ("sit-long".equals(scene)) {
            long sitAt = places.getLong(
                    "sceneFiredAt_sit-long", 0);
            if (now - sitAt < 60L * 60000L) {
                return "一小时内已经提醒过久坐了";
            }
            long careAt = places.getLong(
                    "sceneFiredAt_care", 0);
            if (now - careAt < 60L * 60000L) {
                return "一小时内在司关心已经说过了";
            }
            return null;
        }
        return null;
    }

    /** v1260: 按场景 id 取已转正的记忆条目（只走该
     * 场景自己的读数口，与 promptTextFor 同口径）。 */
    private static java.util.List<org.json.JSONObject>
            confirmedFor(org.json.JSONObject mem,
                    String clsId) {
        java.util.List<org.json.JSONObject> out =
                new java.util.ArrayList<>();
        if (mem == null) {
            return out;
        }
        String[] groups = {MemorySub.G_PEOPLE,
                MemorySub.G_HABITS, MemorySub.G_PLACES,
                MemorySub.G_DAILY, MemorySub.G_TODO,
                MemorySub.G_EXPENSE, MemorySub.G_INCOME};
        for (String g : groups) {
            org.json.JSONArray a = mem.optJSONArray(g);
            if (a == null) {
                continue;
            }
            for (int i = 0; i < a.length(); i++) {
                org.json.JSONObject e = a.optJSONObject(i);
                if (e == null
                        || !MemorySub.isConfirmed(e)) {
                    continue;
                }
                String sub = MemorySub.subOf(g, e, null,
                        null);
                if (!MemorySub.readsSub(clsId, g, sub)) {
                    continue;
                }
                out.add(e);
            }
        }
        return out;
    }

    /** v1260: 某记忆组里已转正、且该场景读数口认的
     * 条目（组内取数：跨组场景不在这里混派生 sub，
     * 避免把别组的条目错认进本组小类）。 */
    private static java.util.List<org.json.JSONObject>
            confirmedIn(org.json.JSONObject mem,
                    String group, String clsId) {
        java.util.List<org.json.JSONObject> out =
                new java.util.ArrayList<>();
        if (mem == null) {
            return out;
        }
        org.json.JSONArray a = mem.optJSONArray(group);
        if (a == null) {
            return out;
        }
        for (int i = 0; i < a.length(); i++) {
            org.json.JSONObject e = a.optJSONObject(i);
            if (e == null || !MemorySub.isConfirmed(e)) {
                continue;
            }
            String sub = MemorySub.subOf(group, e, null,
                    null);
            if (!MemorySub.readsSub(clsId, group, sub)) {
                continue;
            }
            out.add(e);
        }
        return out;
    }

    /** v1260: 从条目文本里抠「N 天一买」周期（常买
     * 条目是「约 N 天一买」写法）；抠不到回 -1。 */
    private static int parseCycleDays(String text) {
        if (text == null) {
            return -1;
        }
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile(
                        "(\\d+)\\s*天一买").matcher(text);
        if (m.find()) {
            try {
                int d = Integer.parseInt(m.group(1));
                return d > 0 ? d : -1;
            } catch (Throwable ignored) {
            }
        }
        return -1;
    }

    /** v1260: 从收入条目文本里抠「每月 N 号发」（发
     * 薪日）；抠不到回 -1。 */
    private static int parsePayday(String text) {
        if (text == null) {
            return -1;
        }
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile(
                        "每月\\s*(\\d{1,2})\\s*号")
                        .matcher(text);
        if (m.find()) {
            try {
                int d = Integer.parseInt(m.group(1));
                return d >= 1 && d <= 31 ? d : -1;
            } catch (Throwable ignored) {
            }
        }
        m = java.util.regex.Pattern.compile(
                "(\\d{1,2})\\s*号发").matcher(text);
        if (m.find()) {
            try {
                int d = Integer.parseInt(m.group(1));
                return d >= 1 && d <= 31 ? d : -1;
            } catch (Throwable ignored) {
            }
        }
        return -1;
    }

    /** v1260: 从健康档条目文本里抠时间点（分钟数，
     * 已排重排序）。认三种写法：「8:00」「8点半」
     * 「下午3点」；没写时间点的条目不产出时间点、
     * 不编造。 */
    private static java.util.List<Integer> parseTimePoints(
            String text) {
        java.util.TreeSet<Integer> out =
                new java.util.TreeSet<>();
        if (text == null) {
            return new java.util.ArrayList<>(out);
        }
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile(
                        "(\\d{1,2}):(\\d{2})").matcher(text);
        while (m.find()) {
            try {
                int h = Integer.parseInt(m.group(1));
                int mi = Integer.parseInt(m.group(2));
                if (h >= 0 && h < 24 && mi >= 0
                        && mi < 60) {
                    out.add(h * 60 + mi);
                }
            } catch (Throwable ignored) {
            }
        }
        m = java.util.regex.Pattern.compile(
                "([上下中晚早凌午]午?|夜里|半夜)\\s*"
                        + "(\\d{1,2})\\s*点(半)?")
                        .matcher(text);
        while (m.find()) {
            try {
                String ap = m.group(1);
                int h = Integer.parseInt(m.group(2));
                boolean half = m.group(3) != null;
                if (h < 1 || h > 12) {
                    continue;
                }
                if ("下午".equals(ap) || "晚上".equals(ap)
                        || "夜里".equals(ap)
                        || "半夜".equals(ap)) {
                    if (h < 12) {
                        h += 12;
                    }
                } else if ("凌晨".equals(ap)) {
                    if (h == 12) {
                        h = 0;
                    }
                }
                out.add(h * 60 + (half ? 30 : 0));
            } catch (Throwable ignored) {
            }
        }
        m = java.util.regex.Pattern.compile(
                "(\\d{1,2})\\s*点(半)?").matcher(text);
        while (m.find()) {
            try {
                int h = Integer.parseInt(m.group(1));
                boolean half = m.group(2) != null;
                if (h >= 0 && h < 24) {
                    out.add(h * 60 + (half ? 30 : 0));
                }
            } catch (Throwable ignored) {
            }
        }
        return new java.util.ArrayList<>(out);
    }

    private static String hhmmList(
            java.util.List<Integer> mins) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < mins.size(); i++) {
            if (i > 0) {
                sb.append("、");
            }
            sb.append(hhmmOfMin(mins.get(i)));
        }
        return sb.toString();
    }

    private static boolean screenInteractiveNow(
            Context ctx) {
        try {
            android.os.PowerManager pm =
                    (android.os.PowerManager) ctx
                            .getSystemService(
                                    Context.POWER_SERVICE);
            return pm != null && pm.isInteractive();
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1260: 各场景的条件判断（只判条件＋组装素材；
     * 闸门与去重由 evalNewTrigger 统一走）。 */
    private static TrigResult evalSceneCond(Context ctx,
            SharedPreferences places,
            org.json.JSONObject mem, String scene,
            long now) {
        if ("listen".equals(scene)) {
            return evalListen(ctx, places, mem, now);
        }
        // v1329: 追剧推荐（歌剧风格体系·剧那路）。
        if ("drama".equals(scene)) {
            return evalDrama(ctx, places, mem, now);
        }
        if ("restock".equals(scene)) {
            return evalRestock(ctx, places, mem, now);
        }
        if ("gowork".equals(scene)) {
            return evalGoWork(ctx, places, mem, now);
        }
        if ("meds".equals(scene)) {
            return evalMeds(ctx, places, mem, now);
        }
        if ("weekend".equals(scene)) {
            return evalWeekend(ctx, places, mem, now);
        }
        if ("payday".equals(scene)) {
            return evalPayday(ctx, places, mem, now);
        }
        if ("shop-arrive".equals(scene)) {
            return evalShop(ctx, places, mem, now, true);
        }
        if ("shop-visit".equals(scene)) {
            return evalShop(ctx, places, mem, now, false);
        }
        if ("sit-long".equals(scene)) {
            return evalSitLong(ctx, places, mem, now);
        }
        if ("relay".equals(scene)) {
            return evalRelay(ctx, places, mem, now);
        }
        return trigNo("还没学到", "不会触发：未知场景");
    }

    /** v1260 ① 常听推荐：只读习惯·常听；空闲时段
     * （亮屏＋学到的活跃跨度内）＋当天未推过。
     * 常听时段没有单独的学时账——时段就是学到的
     * 活跃跨度，不编造小时。 */
    private static TrigResult evalListen(Context ctx,
            SharedPreferences places,
            org.json.JSONObject mem, long now) {
        java.util.List<org.json.JSONObject> es =
                confirmedFor(mem, "listen");
        int[] span = learnedActiveSpan(places);
        int lo = span != null ? span[0] : 8;
        int hi = span != null ? span[1] : 22;
        if (es.isEmpty()) {
            return trigNo("还没学到：记忆本里没有已转正"
                    + "的常听条目", "不会触发：没学到常听");
        }
        String first = MemorySub.stripMoney(
                es.get(0).optString("text", ""));
        String learned = "常听：" + first + "；活跃时段 "
                + lo + ":00–" + hi + ":00"
                + (span != null ? "（学到的）" : "（暂无"
                        + "活跃样本，用 8:00–22:00）");
        if (!screenInteractiveNow(ctx)) {
            return trigNo(learned,
                    "不会触发：现在不是空闲亮屏时段");
        }
        int h = hourOfMs(now);
        if (h < lo || h > hi) {
            return trigNo(learned,
                    "不会触发：不在学到的活跃时段内");
        }
        TrigResult r = new TrigResult();
        r.condMet = true;
        r.learned = learned;
        r.material = MemorySub.promptTextFor(mem,
                "listen", null, null);
        r.matKind = "listen";
        r.basis = "idle-in-span hour=" + h;
        return r;
    }

    /** v1329 ①' 追剧推荐：只读习惯·常看；周末
     * 10:00–23:00 或平日 19:00–23:00、亮屏空闲
     * 时才提；当天未推过（dedupWhy drama 分支）。
     * 风格结论由 scDrama 占名额时再接（见
     * attachStylePick），这里只给常看素材。 */
    private static TrigResult evalDrama(Context ctx,
            SharedPreferences places,
            org.json.JSONObject mem, long now) {
        java.util.List<org.json.JSONObject> es =
                confirmedFor(mem, "watch");
        if (es.isEmpty()) {
            return trigNo("还没学到：记忆本里没有已转正"
                    + "的常看条目", "不会触发：没学到常看");
        }
        String first = MemorySub.stripMoney(
                es.get(0).optString("text", ""));
        int h = hourOfMs(now);
        int dow = java.util.Calendar.getInstance().get(
                java.util.Calendar.DAY_OF_WEEK);
        boolean weekend = dow == java.util.Calendar.SATURDAY
                || dow == java.util.Calendar.SUNDAY;
        int lo = weekend ? 10 : 19;
        int hi = 23;
        String learned = "常看：" + first + "；"
                + (weekend ? "周末" : "平日")
                + " " + lo + ":00–" + hi + ":00";
        if (!screenInteractiveNow(ctx)) {
            return trigNo(learned,
                    "不会触发：现在不是空闲亮屏时段");
        }
        if (h < lo || h > hi) {
            return trigNo(learned,
                    "不会触发：不在追剧时段内");
        }
        TrigResult r = new TrigResult();
        r.condMet = true;
        r.learned = learned;
        r.material = MemorySub.promptTextFor(mem,
                "watch", null, null);
        r.matKind = "drama";
        r.basis = "idle-drama hour=" + h
                + (weekend ? " weekend" : " weekday");
        return r;
    }

    /** v1260 ② 补货提醒：只读习惯·常买＋支出·渠道
     * （只读在哪买的，不读金额）。周期从常买条目
     * 「约 N 天一买」或 shopLedger 的 intervalDays
     * 学；上次购买从 shopLedger 的 lastTs 学（没
     * 有再从支出账按店名匹配）。距上次购买 ≥ 周期
     * 80% 才提，每天每件最多一次，买过（lastTs
     * 更新）即消。 */
    private static TrigResult evalRestock(Context ctx,
            SharedPreferences places,
            org.json.JSONObject mem, long now) {
        java.util.List<org.json.JSONObject> es =
                confirmedIn(mem, MemorySub.G_HABITS,
                        "restock");
        org.json.JSONArray shops = jarr(places.getString(
                "shopLedger", "[]"));
        String bestLearned = "还没学到：记忆本里没有"
                + "已转正的常买条目";
        boolean anyReady = false;
        int bestSlack = Integer.MAX_VALUE;
        for (org.json.JSONObject e : es) {
            if (!MemorySub.H_BUY.equals(MemorySub.subOf(
                    MemorySub.G_HABITS, e, null, null))) {
                continue;
            }
            String text = MemorySub.stripMoney(
                    e.optString("text", ""));
            if (text.isEmpty()) {
                continue;
            }
            String shopKey = e.optString("shopKey", "");
            String label = text;
            int cycle = parseCycleDays(text);
            long lastTs = 0;
            String where = "";
            for (int i = 0; i < shops.length(); i++) {
                org.json.JSONObject s =
                        shops.optJSONObject(i);
                if (s == null) {
                    continue;
                }
                boolean match = !shopKey.isEmpty()
                        && shopKey.equals(
                                s.optString("key", ""));
                if (!match) {
                    String sl = s.optString("label", "");
                    match = !sl.isEmpty()
                            && (text.contains(sl)
                                    || sl.contains(label
                                            .replace("常买：",
                                                    "")));
                }
                if (!match) {
                    continue;
                }
                if (cycle <= 0) {
                    cycle = s.optInt("intervalDays", 0);
                }
                lastTs = s.optLong("lastTs", 0);
                where = s.optString("label", "");
                break;
            }
            if (cycle <= 0) {
                bestLearned = "常买：" + text + "；还没学"
                        + "到购买周期";
                continue;
            }
            if (lastTs <= 0) {
                lastTs = lastExpenseTs(ctx, label);
            }
            if (lastTs <= 0) {
                bestLearned = "常买：" + text + "；周期 "
                        + cycle + " 天；还没学到上次购买"
                        + "时间";
                continue;
            }
            long elapsedDays = (now - lastTs)
                    / 86400000L;
            int threshold = (int) Math.ceil(
                    cycle * 0.8);
            int slack = threshold - (int) elapsedDays;
            anyReady = true;
            String learned = "常买：" + text + "；周期 "
                    + cycle + " 天；距上次购买 "
                    + elapsedDays + " 天；到 80%（"
                    + threshold + " 天）还差 "
                    + Math.max(0, slack) + " 天"
                    + (where.isEmpty() ? ""
                            : "；上次在" + where + "买");
            // v1292: 订单账里有这家店最近买的菜，
            // 写进 learned，补货提醒就能写明菜名
            // （通知里没有菜名，菜名只在订单库里）。
            String dish1292 = RootAppDb
                    .latestDishForShop(ctx, shopKey, where);
            // v1329: 订单账里没这家店的菜时，看菜
            // 名是不是就藏在店名里（老街砂锅米线→
            // 砂锅米线）；还是没有就不写菜名、不编。
            if (dish1292 == null || dish1292.isEmpty()) {
                dish1292 = StyleReco.dishForShop(ctx,
                        shopKey.isEmpty() ? where
                                : shopKey);
            }
            if (dish1292 != null && !dish1292.isEmpty()) {
                learned += "；上次买了「" + dish1292 + "」";
            }
            if (elapsedDays < threshold) {
                if (slack < bestSlack) {
                    bestSlack = slack;
                    bestLearned = learned;
                }
                continue;
            }
            TrigResult r = new TrigResult();
            r.condMet = true;
            r.learned = learned;
            // 去重键要稳：条目文本里的「已出现 N 次」
            // 会变，不能当键——用店键，没有就用去括号
            // 后的品名（与 lastExpenseTs 的 key 同口径）。
            r.dedupKey = shopKey.isEmpty()
                    ? text.replace("常买：", "")
                            .replaceAll("（.*", "").trim()
                    : shopKey;
            r.material = MemorySub.promptTextFor(mem,
                    "restock", null, null)
                    + "\n距上次购买 " + elapsedDays
                    + " 天，周期 " + cycle + " 天";
            r.matKind = "restock";
            r.basis = "elapsed=" + elapsedDays
                    + "d cycle=" + cycle + "d";
            // v1271: 推荐动作卡载荷——品名（去「常
            // 买：」与括号备注）与上次购买渠道的
            // App（对不上渠道时空着，生成侧默认
            // 走淘宝搜）。
            r.recoName = text.replace("常买：", "")
                    .replaceAll("（.*", "").trim();
            // v1292: 有菜名时推荐动作直接搜这道菜
            // （点「打开看看」进店里搜出这道菜），
            // 简报里也补一句，AI 写话写明菜名。
            if (dish1292 != null && !dish1292.isEmpty()) {
                r.recoName = dish1292;
                r.material += "\n上次买了「" + dish1292
                        + "」";
            }
            r.recoApp = RecoCard.pkgForShopLabel(where);
            return r;
        }
        if (anyReady) {
            return trigNo(bestLearned,
                    "不会触发：还没到补货周期 80%");
        }
        return trigNo(bestLearned,
                "不会触发：没学到周期或上次购买时间");
    }

    /** v1260: 支出账里按店名/物品名找最近一笔的时
     * 间（只取时间，不读金额）。 */
    private static long lastExpenseTs(Context ctx,
            String label) {
        try {
            String key = label.replace("常买：", "")
                    .replaceAll("（.*", "").trim();
            if (key.isEmpty()) {
                return 0;
            }
            long best = 0;
            for (MoneyLedger.Entry en
                    : MoneyLedger.expenses(ctx)) {
                if (en == null || en.ts <= 0) {
                    continue;
                }
                String shop = en.shop == null
                        ? "" : en.shop;
                if (shop.contains(key)
                        || key.contains(shop)) {
                    best = Math.max(best, en.ts);
                }
            }
            return best;
        } catch (Throwable t) {
            return 0;
        }
    }

    /** v1260 ③ 出门前通勤提醒：只读日常·出行＋位
     * 置·公司。出门时间从通勤记录学（中位出门时
     * 刻，需 ≥3 天样本）；工作日（周一至周五）在
     * 出门前 25 分钟到出门时刻的窗口内提一次，家
     * 里才提。节假日：树里没有节假日数据源（没
     * 有节假日表/接口），目前只按周一至周五判，
     * 法定节假日当天仍会提——缺口如实写进交付说
     * 明，等 wei 定节假日来源。 */
    private static TrigResult evalGoWork(Context ctx,
            SharedPreferences places,
            org.json.JSONObject mem, long now) {
        int dep = learnedOutDepMin(places);
        if (dep < 0) {
            return trigNo("还没学到出门时间：通勤记录不"
                    + "足 3 天", "不会触发：没学到出门时间");
        }
        String learned = "出门 " + hhmmOfMin(dep)
                + "（通勤记录学到的中位时间），提前 "
                + "15 分钟提醒";
        // v1261: 休息日表（自主选择，不走学习机制
        // ——节假日是日历事实，行为学只能事后认、
        // 当天仍提醒，且没去公司也可能是请假/在家
        // 办公）：休息日那天不上班、不提；调休工作
        // 日那天按工作日提（哪怕周末）；都不在按原
        // 规则（周一至周五）。撞上休息优先。
        String today = dateOfMs(now);
        boolean rest = RestDayFile.isRestDay(ctx, today);
        boolean makeUp = !rest
                && RestDayFile.isWorkDay(ctx, today);
        if (rest) {
            return trigNo(learned + "；今天按休息日表："
                    + "不上班",
                    "不会触发：今天在休息日表里");
        }
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        c.setTimeInMillis(now);
        int dow = c.get(java.util.Calendar.DAY_OF_WEEK);
        if (!makeUp && (dow == java.util.Calendar.SATURDAY
                || dow == java.util.Calendar.SUNDAY)) {
            return trigNo(learned + "；今天是周末",
                    "不会触发：今天是周末");
        }
        learned += makeUp ? "；今天按调休工作日表：上班"
                : "；今天是工作日（周一至周五）";
        int nowMin = minutesOfDayMs(now);
        if (nowMin < dep - 25 || nowMin > dep) {
            return trigNo(learned,
                    "不会触发：不在出门前 25 分钟窗口内"
                            + "（现在 " + hhmmOfMin(nowMin)
                            + "）");
        }
        if (places.getInt("homeState", 0) != 1) {
            return trigNo(learned,
                    "不会触发：现在不在家里（或还没"
                            + "登记家）");
        }
        TrigResult r = new TrigResult();
        r.condMet = true;
        r.learned = learned;
        r.material = MemorySub.promptTextFor(mem,
                "gowork", null, null)
                + "\n平时出门 " + hhmmOfMin(dep)
                + "，提前 15 分钟提醒";
        r.matKind = "gowork";
        r.basis = "dep=" + hhmmOfMin(dep)
                + " nowMin=" + nowMin;
        return r;
    }

    /** v1260 ④ 吃药喝水提醒：只读日常·健康。时间
     * 点从健康档条目文本里学（「8:00」「8点半」
     * 「下午3点」写法）；到了时间点 20 分钟内提，
     * 每个时间点每天最多一次。 */
    private static TrigResult evalMeds(Context ctx,
            SharedPreferences places,
            org.json.JSONObject mem, long now) {
        java.util.List<org.json.JSONObject> es =
                confirmedFor(mem, "meds");
        java.util.TreeSet<Integer> points =
                new java.util.TreeSet<>();
        for (org.json.JSONObject e : es) {
            points.addAll(parseTimePoints(
                    e.optString("text", "")));
        }
        if (points.isEmpty()) {
            return trigNo("还没学到：健康档里没记时间点",
                    "不会触发：没学到吃药时间点");
        }
        String learned = "吃药时间点："
                + hhmmList(
                        new java.util.ArrayList<>(points));
        int nowMin = minutesOfDayMs(now);
        for (int p : points) {
            if (nowMin >= p && nowMin < p + 20) {
                TrigResult r = new TrigResult();
                r.condMet = true;
                r.learned = learned;
                r.dedupKey = hhmmOfMin(p);
                r.material = MemorySub.promptTextFor(mem,
                        "meds", null, null)
                        + "\n到了 " + hhmmOfMin(p)
                        + " 这个时间点";
                r.matKind = "meds";
                r.basis = "point=" + hhmmOfMin(p);
                return r;
            }
        }
        return trigNo(learned,
                "不会触发：没到健康档里记的时间点（现在 "
                        + hhmmOfMin(nowMin) + "）");
    }

    /** v1260 ⑤ 周末休闲推荐：只读习惯·常玩＋位置·
     * 常去的地方。周六/周日上午、亮屏空闲，每周最
     * 多一次。 */
    private static TrigResult evalWeekend(Context ctx,
            SharedPreferences places,
            org.json.JSONObject mem, long now) {
        java.util.List<org.json.JSONObject> es =
                confirmedFor(mem, "weekend");
        if (es.isEmpty()) {
            return trigNo("还没学到：记忆本里没有已转正"
                    + "的常玩/常去地方条目",
                    "不会触发：没学到周末素材");
        }
        String first = MemorySub.stripMoney(
                es.get(0).optString("text", ""));
        String learned = "常玩/常去：" + first
                + "；周末上午空闲时推荐，每周一次";
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        c.setTimeInMillis(now);
        int dow = c.get(java.util.Calendar.DAY_OF_WEEK);
        if (dow != java.util.Calendar.SATURDAY
                && dow != java.util.Calendar.SUNDAY) {
            return trigNo(learned,
                    "不会触发：今天不是周末");
        }
        int nowMin = minutesOfDayMs(now);
        int[] span = learnedActiveSpan(places);
        int lo = span != null ? span[0] * 60 : 8 * 60;
        if (nowMin < lo || nowMin >= 12 * 60) {
            return trigNo(learned,
                    "不会触发：不在周末上午时段内");
        }
        if (!screenInteractiveNow(ctx)) {
            return trigNo(learned,
                    "不会触发：现在不是空闲亮屏时段");
        }
        TrigResult r = new TrigResult();
        r.condMet = true;
        r.learned = learned;
        r.dedupKey = c.get(java.util.Calendar.YEAR)
                + "-W" + c.get(
                        java.util.Calendar.WEEK_OF_YEAR);
        r.material = MemorySub.promptTextFor(mem,
                "weekend", null, null);
        r.matKind = "weekend";
        r.basis = "weekend-morning";
        return r;
    }

    /** v1260 ⑥ 发薪日提醒：只读收入·渠道（只读哪
     * 天发薪，不读金额）。发薪日从收入条目「每月
     * N 号发」学，学不到再从收入账工资笔的日期学
     * （只取日期、不读金额）；发薪日当天上午提一
     * 次。 */
    private static TrigResult evalPayday(Context ctx,
            SharedPreferences places,
            org.json.JSONObject mem, long now) {
        java.util.List<org.json.JSONObject> es =
                confirmedFor(mem, "payday");
        int day = -1;
        for (org.json.JSONObject e : es) {
            day = parsePayday(e.optString("text", ""));
            if (day > 0) {
                break;
            }
        }
        if (day <= 0) {
            day = paydayFromLedger(ctx);
        }
        if (day <= 0) {
            return trigNo("还没学到：收入档里没记发薪日",
                    "不会触发：没学到发薪日");
        }
        String learned = "每月 " + day + " 号发薪";
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        c.setTimeInMillis(now);
        if (c.get(java.util.Calendar.DAY_OF_MONTH)
                != day) {
            return trigNo(learned,
                    "不会触发：今天不是发薪日");
        }
        int nowMin = minutesOfDayMs(now);
        int[] span = learnedActiveSpan(places);
        int lo = span != null ? span[0] * 60 : 8 * 60;
        if (nowMin < lo || nowMin >= 12 * 60) {
            return trigNo(learned,
                    "不会触发：不在发薪日上午时段内");
        }
        TrigResult r = new TrigResult();
        r.condMet = true;
        r.learned = learned;
        r.material = MemorySub.promptTextFor(mem,
                "payday", null, null);
        r.matKind = "payday";
        r.basis = "payday=" + day;
        return r;
    }

    /** v1260: 收入账里找工资笔最常见的发薪日（只取
     * 日期众数，不读金额）；没有回 -1。 */
    private static int paydayFromLedger(Context ctx) {
        try {
            int[] cnt = new int[32];
            for (MoneyLedger.Entry en
                    : MoneyLedger.incomes(ctx)) {
                if (en == null || en.ts <= 0) {
                    continue;
                }
                String p = en.purpose == null
                        ? "" : en.purpose;
                if (!p.contains("工资")) {
                    continue;
                }
                java.util.Calendar c =
                        java.util.Calendar.getInstance();
                c.setTimeInMillis(en.ts);
                int d = c.get(
                        java.util.Calendar.DAY_OF_MONTH);
                if (d >= 1 && d <= 31) {
                    cnt[d]++;
                }
            }
            int best = -1;
            int bestN = 0;
            for (int d = 1; d <= 31; d++) {
                if (cnt[d] > bestN) {
                    bestN = cnt[d];
                    best = d;
                }
            }
            return bestN > 0 ? best : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** v1260 ⑦⑨ 商家到达 / 常去的店：只读按人·商
     * 家服务＋位置·常去的地方（⑦）、位置·常去的
     * 地方＋习惯·常买/常点（⑨）。店名从记忆本里
     * 学，坐标用高德地理编码现解（geocodeCached，
     * 命中落缓存 newShopPoints；解不出的店名到不
     * 了、就不触发，不编造坐标）。到达判据与取件
     * 同口径：新鲜定位（30 分钟内）＋距店 ≤60 米
     * ＋定位精度。同店每天最多一次，⑦ 优先于 ⑨
     * （按店去重，见 dedupWhy 与生成侧复核）。 */
    private static TrigResult evalShop(Context ctx,
            SharedPreferences places,
            org.json.JSONObject mem, long now,
            boolean merchant) {
        String scene = merchant ? "shop-arrive"
                : "shop-visit";
        // 组内取数：地点名只从位置组取，商家服务
        // 只从按人组取，不跨组派生 sub（否则别组
        // 条目可能被错认进本组小类）。
        java.util.List<org.json.JSONObject> es =
                confirmedIn(mem, MemorySub.G_PLACES,
                        scene);
        java.util.List<String> names =
                new java.util.ArrayList<>();
        for (org.json.JSONObject e : es) {
            String sub = MemorySub.subOf(
                    MemorySub.G_PLACES, e, null, null);
            if (!MemorySub.L_SHOP.equals(sub)
                    && !MemorySub.L_SERVICE.equals(sub)
                    && !MemorySub.L_LEISURE.equals(sub)) {
                continue;
            }
            String t = MemorySub.stripMoney(
                    e.optString("text", "")).trim();
            if (t.isEmpty()) {
                continue;
            }
            // 地名可能带小类前缀（「常去的店：X」）
            // 或括号备注，先剥掉再当店名。
            int colon = t.indexOf('：');
            if (colon > 0 && colon < 10) {
                String pre = t.substring(0, colon);
                if (MemorySub.L_SHOP.equals(pre)
                        || MemorySub.L_SERVICE.equals(pre)
                        || MemorySub.L_LEISURE.equals(pre)
                        || "常去".equals(pre)) {
                    t = t.substring(colon + 1).trim();
                }
            }
            String name = t.split("（")[0].split("\\(")[0]
                    .trim();
            if (!name.isEmpty()
                    && !names.contains(name)) {
                names.add(name);
            }
        }
        if (names.isEmpty()) {
            return trigNo("还没学到：记忆本里没有已转正"
                    + "的常去地点条目",
                    "不会触发：没学到常去地点");
        }
        int resolved = 0;
        for (String n : names) {
            if (shopPointFor(ctx, places, n) != null) {
                resolved++;
            }
        }
        String learned = "常去的店："
                + android.text.TextUtils.join("、", names)
                + "（已定位到坐标 " + resolved + " 家"
                + (resolved < names.size()
                        ? "，其余解不出坐标、到达判不了"
                        : "")
                + "）";
        if (resolved == 0) {
            return trigNo(learned,
                    "不会触发：常去的店都没定位到坐标");
        }
        if (merchant) {
            boolean anyService = false;
            for (org.json.JSONObject e : confirmedIn(mem,
                    MemorySub.G_PEOPLE, "shop-arrive")) {
                String sub = MemorySub.subOf(
                        MemorySub.G_PEOPLE, e, null, null);
                if (MemorySub.P_SERVICE.equals(sub)) {
                    anyService = true;
                    break;
                }
            }
            if (!anyService) {
                return trigNo(learned,
                        "不会触发：按人档里没有商家服务"
                                + "条目");
            }
        }
        android.location.Location fix =
                bestLastKnownFix(ctx);
        if (fix == null || now - fix.getTime()
                > 30L * 60000L) {
            return trigNo(learned,
                    "不会触发：没有新鲜定位（30 分钟内）");
        }
        float acc = fix.hasAccuracy()
                ? fix.getAccuracy() : 30f;
        String bestName = null;
        double bestDist = Double.MAX_VALUE;
        for (String n : names) {
            double[] pt = shopPointFor(ctx, places, n);
            if (pt == null) {
                continue;
            }
            float[] res = new float[1];
            android.location.Location.distanceBetween(
                    fix.getLatitude(), fix.getLongitude(),
                    pt[0], pt[1], res);
            if (res[0] < bestDist) {
                bestDist = res[0];
                bestName = n;
            }
        }
        if (bestName == null || bestDist > 60f + acc) {
            return trigNo(learned,
                    "不会触发：现在不在常去的店附近（最近 "
                            + (bestName == null ? "无"
                                    : bestName + " "
                                            + (int) bestDist
                                            + " 米") + "）");
        }
        TrigResult r = new TrigResult();
        r.condMet = true;
        r.learned = learned;
        r.shopKey = bestName;
        r.material = MemorySub.promptTextFor(mem, scene,
                null, null)
                + "\n到了 " + bestName + " 附近";
        r.matKind = scene;
        r.basis = "arrive shop=" + bestName
                + " dist=" + (int) bestDist + "m";
        return r;
    }

    /** v1260: 店名 → 坐标（newShopPoints 缓存：解出
     * 来永久缓存，解不出 24 小时内不重试，避免每
     * 步点重复联网）。 */
    private static double[] shopPointFor(Context ctx,
            SharedPreferences places, String name) {
        try {
            org.json.JSONArray pts = jarr(places.getString(
                    "newShopPoints", "[]"));
            long now = System.currentTimeMillis();
            boolean changed = false;
            for (int i = 0; i < pts.length(); i++) {
                org.json.JSONObject o =
                        pts.optJSONObject(i);
                if (o == null || !name.equals(
                        o.optString("name", ""))) {
                    continue;
                }
                double lat = o.optDouble("lat", 0);
                double lon = o.optDouble("lon", 0);
                if (lat != 0 && lon != 0) {
                    o.put("lastTs", now);
                    places.edit().putString(
                            "newShopPoints",
                            pts.toString()).apply();
                    return new double[]{lat, lon};
                }
                if (now - o.optLong("failAt", 0)
                        < 24L * 3600000L) {
                    return null;
                }
                break;
            }
            double[] g = geocodeCached(ctx, places, name);
            if (g == null) {
                org.json.JSONObject o =
                        new org.json.JSONObject();
                o.put("name", name);
                o.put("failAt", now);
                boolean found = false;
                for (int i = 0; i < pts.length(); i++) {
                    org.json.JSONObject p =
                            pts.optJSONObject(i);
                    if (p != null && name.equals(
                            p.optString("name", ""))) {
                        p.put("failAt", now);
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    pts.put(o);
                }
                places.edit().putString("newShopPoints",
                        pts.toString()).apply();
                return null;
            }
            org.json.JSONObject o =
                    new org.json.JSONObject();
            o.put("name", name);
            o.put("lat", g[0]);
            o.put("lon", g[1]);
            o.put("lastTs", now);
            boolean found = false;
            for (int i = 0; i < pts.length(); i++) {
                org.json.JSONObject p =
                        pts.optJSONObject(i);
                if (p != null && name.equals(
                        p.optString("name", ""))) {
                    pts.put(i, o);
                    found = true;
                    break;
                }
            }
            if (!found) {
                pts.put(o);
            }
            for (int i = pts.length() - 1; i >= 0; i--) {
                org.json.JSONObject p =
                        pts.optJSONObject(i);
                if (p != null && now - p.optLong(
                        "lastTs", 0) > 30L * 86400000L
                        && p.optLong("failAt", 0) == 0) {
                    pts.remove(i);
                    changed = true;
                }
            }
            places.edit().putString("newShopPoints",
                    pts.toString()).apply();
            return g;
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1260 ⑧ 久坐提醒：只读日常·作息＋习惯·常玩。
     * v1261 改走真步数：60 分钟内无新增步数才算久
     * 坐（TYPE_STEP_COUNTER 累计步数，见 sitLong-
     * Tick／sitLongStepState）；无传感器或权限被拒
     * 回落到亮屏静止代理，诊断行注明当前来源。每
     * 小时最多一次，与 CARE 同一小时只说一个（去
     * 重见 dedupWhy 与生成侧复核）。 */
    private static TrigResult evalSitLong(Context ctx,
            SharedPreferences places,
            org.json.JSONObject mem, long now) {
        long stillSince = places.getLong(
                "sitLongStillSince", 0);
        long stillMin = stillSince > 0
                ? (now - stillSince) / 60000L : 0;
        int st = sitLongStepState(ctx, places);
        String src;
        if (st == STEP_ON) {
            src = "步数：60 分钟内无新增步数才算";
        } else if (st == STEP_COLLECTING) {
            src = "步数采集中，暂用亮屏计时";
        } else if (st == STEP_OFF_PERM) {
            src = "亮屏计时，熄屏/走动会重置（步数权限未授权）";
        } else {
            src = "亮屏计时，熄屏/走动会重置（无计步传感器）";
        }
        String learned = (st == STEP_ON
                ? "已连续无新增步数 " + stillMin + " 分钟（"
                : "已连续静止 " + stillMin + " 分钟（")
                + src + "）";
        if (stillSince <= 0 || stillMin < 60) {
            return trigNo(learned,
                    "不会触发：还没连续坐够 60 分钟");
        }
        TrigResult r = new TrigResult();
        r.condMet = true;
        r.learned = learned;
        r.material = MemorySub.promptTextFor(mem,
                "sit-long", null, null)
                + "\n已连续坐了 " + stillMin + " 分钟";
        r.matKind = "sit-long";
        r.basis = "still=" + stillMin + "m";
        return r;
    }

    /** v1261: 久坐步数来源状态。STEP_ON＝步数在用
     * （权限已给＋有计步传感器＋基线已采到）；
     * STEP_COLLECTING＝步数可用、首采未回，暂走
     * 代理；STEP_OFF_PERM＝权限未授权；STEP_OFF_
     * NOSENSOR＝无计步传感器。诊断行用此口径注明
     * 当前来源。 */
    private static final int STEP_OFF_PERM = 0;
    private static final int STEP_OFF_NOSENSOR = 1;
    private static final int STEP_COLLECTING = 2;
    private static final int STEP_ON = 3;

    private static int sitLongStepState(Context ctx,
            SharedPreferences places) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29
                    && ctx.checkSelfPermission(
                            android.Manifest.permission
                                    .ACTIVITY_RECOGNITION)
                            != android.content.pm.PackageManager
                                    .PERMISSION_GRANTED) {
                return STEP_OFF_PERM;
            }
            android.hardware.SensorManager sm =
                    (android.hardware.SensorManager)
                            ctx.getSystemService(
                                    Context.SENSOR_SERVICE);
            if (sm == null || sm.getDefaultSensor(
                    android.hardware.Sensor
                            .TYPE_STEP_COUNTER) == null) {
                return STEP_OFF_NOSENSOR;
            }
            return places.getLong("sitLongStepBaseTs", 0)
                    > 0 ? STEP_ON : STEP_COLLECTING;
        } catch (Throwable t) {
            return STEP_OFF_NOSENSOR;
        }
    }

    /** v1261: 步数一次性采样（沿用 VoiceAnnouncer
     * 气压计的口径：主线程监听、首值即撤、3 秒兜
     * 底撤，进程内静态守卫防重复挂监听）。TYPE_
     * STEP_COUNTER 给的是自开机累计步数，落基线
     * 账见 onStepSample。 */
    private static volatile boolean sStepReading = false;

    private static void requestStepSample(
            final Context ctx,
            final SharedPreferences places) {
        try {
            if (sStepReading) {
                return;
            }
            final android.hardware.SensorManager sm =
                    (android.hardware.SensorManager)
                            ctx.getSystemService(
                                    Context.SENSOR_SERVICE);
            if (sm == null) {
                return;
            }
            final android.hardware.Sensor sensor =
                    sm.getDefaultSensor(
                            android.hardware.Sensor
                                    .TYPE_STEP_COUNTER);
            if (sensor == null) {
                return;
            }
            sStepReading = true;
            final android.content.Context app =
                    ctx.getApplicationContext() != null
                            ? ctx.getApplicationContext()
                            : ctx;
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
                            sStepReading = false;
                            try {
                                if (e.values != null
                                        && e.values
                                                .length > 0) {
                                    onStepSample(app,
                                            places,
                                            (long) e.values[0]);
                                }
                            } catch (Throwable
                                    ignored) {
                            }
                        }

                        @Override
                        public void onAccuracyChanged(
                                android.hardware.Sensor s,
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
                            if (sStepReading) {
                                try {
                                    sm.unregisterListener(
                                            fl);
                                } catch (Throwable
                                        ignored) {
                                }
                                sStepReading = false;
                            }
                        }
                    }, 3000L);
        } catch (Throwable t) {
            sStepReading = false;
        }
    }

    /** v1261: 步数采样落基线账（sitLongStepBase／
     * sitLongStepBaseTs／sitLongStepLast，存
     * flymebobo_places——与 sitLongStillSince 同
     * 一本久坐账）。S＝自开机累计步数：S < 上次
     * 见到的步数 → 计数器重启（手机重启过），基
     * 线重设；S > 基线 → 走动了，基线移到现在；
     * S == 基线 → 还在坐着，基线不动。 */
    private static void onStepSample(Context ctx,
            SharedPreferences places, long steps) {
        try {
            long now = System.currentTimeMillis();
            long base =
                    places.getLong("sitLongStepBase", -1);
            long last =
                    places.getLong("sitLongStepLast", -1);
            SharedPreferences.Editor ed = places.edit();
            if (last < 0 || steps < last) {
                ed.putLong("sitLongStepBase", steps)
                        .putLong("sitLongStepBaseTs", now);
            } else if (base < 0 || steps > base) {
                ed.putLong("sitLongStepBase", steps)
                        .putLong("sitLongStepBaseTs", now);
            }
            ed.putLong("sitLongStepLast", steps).apply();
        } catch (Throwable t) {
            FileLog.i("Xinyu sitlong step fail " + t);
        }
    }

    /** v1260: 久坐静止计时（sceneTick 每步点跑，不
     * 在场景链里——链里前面的场景先发了，后面的
     * 计时就断档）。v1261: 步数来源优先——有步数
     * 时静止计时走步数基线（60 分钟内无新增步数），
     * 熄屏坐着也计，不再用亮屏/定位代理；没基线
     * （首采未回）前暂走代理。亮屏起点
     * screenOnSince：熄屏清零；移动 >200 米重置
     * 计时起点（只在代理时用）。 */
    private static void sitLongTick(Context ctx,
            SharedPreferences places, long now) {
        try {
            // v1261: 步数在用（或采集中）先采一步
            // 数；基线已采到时静止起点＝上次走动
            // 时刻（sitLongStepBaseTs），直接同步
            // 给 sitLongStillSince，evalSitLong 照
            // 常读它，不用改判断。
            if (sitLongStepState(ctx, places)
                    >= STEP_COLLECTING) {
                requestStepSample(ctx, places);
                long baseTs = places.getLong(
                        "sitLongStepBaseTs", 0);
                if (baseTs > 0) {
                    if (places.getLong(
                            "sitLongStillSince", 0)
                            != baseTs) {
                        places.edit().putLong(
                                "sitLongStillSince",
                                baseTs).apply();
                    }
                    return;
                }
            }
            long since = places.getLong("screenOnSince",
                    0);
            if (since <= 0) {
                if (places.getLong("sitLongStillSince",
                        0) != 0) {
                    places.edit().putLong(
                            "sitLongStillSince", 0)
                            .apply();
                }
                return;
            }
            long still = places.getLong(
                    "sitLongStillSince", 0);
            boolean reset = false;
            if (still == 0 || still < since) {
                still = since;
                reset = true;
            }
            android.location.Location fix =
                    bestLastKnownFix(ctx);
            if (fix != null) {
                float rlat = places.getFloat(
                        "sitLongRefLat", 0f);
                float rlon = places.getFloat(
                        "sitLongRefLon", 0f);
                if (rlat == 0f && rlon == 0f) {
                    reset = true;
                } else {
                    float[] res = new float[1];
                    android.location.Location
                            .distanceBetween(
                                    fix.getLatitude(),
                                    fix.getLongitude(),
                                    rlat, rlon, res);
                    if (res[0] > 200f) {
                        still = now;
                        reset = true;
                    }
                }
                if (reset) {
                    places.edit()
                            .putLong("sitLongStillSince",
                                    still)
                            .putFloat("sitLongRefLat",
                                    (float) fix
                                            .getLatitude())
                            .putFloat("sitLongRefLon",
                                    (float) fix
                                            .getLongitude())
                            .apply();
                    return;
                }
            }
            if (still != places.getLong(
                    "sitLongStillSince", 0)) {
                places.edit().putLong("sitLongStillSince",
                        still).apply();
            }
        } catch (Throwable t) {
            FileLog.i("Xinyu sitlong tick fail " + t);
        }
    }

    /** v1260 ⑩ 提醒别人复述：只读按人档＋待办·提醒。
     * 待办·提醒到时（与 dueTodo 同口径：到时、未
     * 挂起、催过后隔 2 小时），转告确认后消掉（确
     * 认走既有待办流程，这里只 markReminded、不标
     * 完成）。 */
    private static TrigResult evalRelay(Context ctx,
            SharedPreferences places,
            org.json.JSONObject mem, long now) {
        XinyuPeopleTodo.Todo todo = dueRelayTodo(ctx);
        if (todo == null) {
            return trigNo("还没学到：没有到时的提醒别人"
                    + "待办", "不会触发：没有到时的提醒"
                            + "别人待办");
        }
        String learned = "待办·提醒：" + todo.title
                + "（转告给 " + todo.person + "），到时 "
                + XinyuPeopleTodo.dueLabel(todo.dueAt);
        String why = todo.lead + "；截止 "
                + XinyuPeopleTodo.dueLabel(todo.dueAt);
        TrigResult r = new TrigResult();
        r.condMet = true;
        r.learned = learned;
        r.todoId = todo.id;
        r.todoWhy = why;
        r.todoTitle = todo.title;
        r.material = "要转告给 " + todo.person + " 的事："
                + todo.title + "\n来源：" + todo.sourceKind
                + "\n为什么这时候提醒：" + why;
        r.matKind = "relay";
        r.basis = "todo=" + todo.id;
        return r;
    }

    /** v1260: 到时的提醒别人待办（todoSubOfTodo ==
     * T_REMIND），取最早到时的那件；口径与 dueTodo
     * 同（到时、未挂起、催过后隔 2 小时）。 */
    private static XinyuPeopleTodo.Todo dueRelayTodo(
            Context ctx) {
        try {
            long now = System.currentTimeMillis();
            XinyuPeopleTodo.Todo best = null;
            for (XinyuPeopleTodo.Todo t
                    : XinyuPeopleTodo.todos(ctx)) {
                if (!"open".equals(t.status)) {
                    continue;
                }
                if (t.remindAt <= 0
                        || t.remindAt > now) {
                    continue;
                }
                if (t.snoozeUntil > now) {
                    continue;
                }
                if (t.lastRemindAt > 0 && now
                        - t.lastRemindAt
                        < 2L * 3600000L) {
                    continue;
                }
                if (!MemorySub.T_REMIND.equals(
                        MemorySub.todoSubOfTodo(t))) {
                    continue;
                }
                if (best == null
                        || t.remindAt < best.remindAt) {
                    best = t;
                }
            }
            return best;
        } catch (Throwable t) {
            return null;
        }
    }

    // ---------- v1260: 10 条场景链入口（各调一次
    // sendScenePrep；relay 不进链，见 todoEval） ----------
    private static boolean scListen(Context ctx,
            SharedPreferences places) {
        TrigResult r = evalNewTrigger(ctx, "listen",
                false, false, false);
        if (r == null || !r.fire) {
            return false;
        }
        // v1329: 风格推荐——占今天歌＋剧合计一次
        // 的名额，占到了才在素材里加风格行、发风
        // 格 extra；占不到照常推常听（不拦）。
        attachStylePick(ctx, r, StyleReco.KIND_SONG);
        return sendScenePrep(ctx, places, "listen",
                r.material, r.matKind, r.basis, null,
                null, null, null, r.style);
    }

    /** v1329: 追剧推荐触发入口（与 scListen 同
     * 形：风格名额在 attachStylePick 里占）。 */
    private static boolean scDrama(Context ctx,
            SharedPreferences places) {
        TrigResult r = evalNewTrigger(ctx, "drama",
                false, false, false);
        if (r == null || !r.fire) {
            return false;
        }
        attachStylePick(ctx, r, StyleReco.KIND_DRAMA);
        return sendScenePrep(ctx, places, "drama",
                r.material, r.matKind, r.basis, null,
                null, null, null, r.style);
    }

    /** v1329: 给一次已通过的触发接风格推荐——归
     * 纳一次（样本不够/占比不够就不写结论）、占
     * 今天歌＋剧合计一次的名额；占到了在素材末
     * 尾加「风格推荐」行并把风格记进 r.style，
     * 生成侧再从新鲜事里挑最新那部/那首。占不
     * 到（今天已推过、没结论、风格被停推）不拦
     * 原触发，只是不带风格。 */
    private static void attachStylePick(Context ctx,
            TrigResult r, String kind) {
        try {
            StyleReco.Induct in = StyleReco.induct(ctx,
                    kind);
            // v1330: 归纳里还有信号词认不出、缓存里
            // 没有的条目时，托 NS 跑一轮 AI 补标（下
            // 次归纳直接用缓存，不拦这次推荐）。
            try {
                if (StyleReco.needsAiTag(ctx, kind)) {
                    android.content.Intent ask =
                            new android.content.Intent(
                                    NotificationService
                                            .ACTION_STYLE_AITAG_ASK);
                    ask.putExtra("kind", kind);
                    ctx.sendBroadcast(ask);
                    FileLog.i("StyleReco aiTag ask kind="
                            + kind);
                }
            } catch (Throwable ignored) {
            }
            if (in == null || !in.concluded) {
                return;
            }
            String style = StyleReco.tryClaimDailyPick(
                    ctx, kind, in);
            if (style == null || style.isEmpty()) {
                return;
            }
            r.style = style;
            String verb = StyleReco.KIND_DRAMA.equals(kind)
                    ? "爱看" : "爱听";
            String unit = StyleReco.KIND_DRAMA.equals(kind)
                    ? "部" : "首";
            r.material = (r.material == null
                    ? "" : r.material)
                    + "\n风格推荐：" + verb + style
                    + "（占比 " + in.topShare + "%，依据："
                    + in.basis + "；每天最多主动推一次，"
                    + "今天就这一次）。最新可推的歌/剧"
                    + "在素材【最近的新鲜事】里找同风格、"
                    + "没听过/没看过的那" + unit + "，没有"
                    + "合适的最新歌/剧时、从你知道的同"
                    + "风格热门里挑一" + unit + "没听过/没"
                    + "看过的。";
            FileLog.i("StyleReco attach kind=" + kind
                    + " style=" + style + " share="
                    + in.topShare);
        } catch (Throwable t) {
            FileLog.i("StyleReco attach fail " + t);
        }
    }

    private static boolean scRestock(Context ctx,
            SharedPreferences places) {
        TrigResult r = evalNewTrigger(ctx, "restock",
                false, false, false);
        if (r == null || !r.fire) {
            return false;
        }
        // v1373: 美食类补货提醒也要过时间门（预览规矩 3）——
        // 旧补货提醒路 2026-12-30 19:46、21:24 两次推了同一家
        // 冒大仙，以后没到点拦下；非美食补货（日用品等）不走
        // 这道门，原样。拦下不消费触发（evalNewTrigger 只读
        // 去重、sendScenePrep 之前 return），到点那餐还能推。
        long now = System.currentTimeMillis();
        String foodKind = foodRestockMealKind(ctx, r, now);
        boolean sent;
        if (foodKind == null) {
            sent = sendScenePrep(ctx, places, "restock",
                    r.material, r.matKind, r.basis,
                    r.dedupKey, null, r.recoName, r.recoApp);
        } else {
            if (!foodMealWindowOpen(ctx, places, now,
                    foodKind)) {
                FileLog.i("FoodOrder skip trigger=scene"
                        + " scene=restock why=time-gate"
                        + " meal=" + foodKind);
                return false;
            }
            sent = sendScenePrep(ctx, places, "restock",
                    r.material, r.matKind, r.basis,
                    r.dedupKey, null, r.recoName, r.recoApp);
            if (sent) {
                // v1373: 美食补货推了算一次该餐推荐（一天一餐
                // 只推一次，与 scMeal 共用 sceneMeal*Date）。
                bumpMealCount(places, dateOfMs(now),
                        foodKind);
            }
        }
        return sent;
    }

    private static boolean scGoWork(Context ctx,
            SharedPreferences places) {
        TrigResult r = evalNewTrigger(ctx, "gowork",
                false, false, false);
        if (r == null || !r.fire) {
            return false;
        }
        return sendScenePrep(ctx, places, "gowork",
                r.material, r.matKind, r.basis, null,
                null);
    }

    private static boolean scMeds(Context ctx,
            SharedPreferences places) {
        TrigResult r = evalNewTrigger(ctx, "meds",
                false, false, false);
        if (r == null || !r.fire) {
            return false;
        }
        return sendScenePrep(ctx, places, "meds",
                r.material, r.matKind, r.basis,
                r.dedupKey, null);
    }

    private static boolean scWeekend(Context ctx,
            SharedPreferences places) {
        TrigResult r = evalNewTrigger(ctx, "weekend",
                false, false, false);
        if (r == null || !r.fire) {
            return false;
        }
        return sendScenePrep(ctx, places, "weekend",
                r.material, r.matKind, r.basis,
                r.dedupKey, null);
    }

    private static boolean scPayday(Context ctx,
            SharedPreferences places) {
        TrigResult r = evalNewTrigger(ctx, "payday",
                false, false, false);
        if (r == null || !r.fire) {
            return false;
        }
        return sendScenePrep(ctx, places, "payday",
                r.material, r.matKind, r.basis, null,
                null);
    }

    private static boolean scShopArrive(Context ctx,
            SharedPreferences places) {
        TrigResult r = evalNewTrigger(ctx, "shop-arrive",
                false, false, false);
        if (r == null || !r.fire) {
            return false;
        }
        return sendScenePrep(ctx, places, "shop-arrive",
                r.material, r.matKind, r.basis, null,
                r.shopKey);
    }

    private static boolean scShopVisit(Context ctx,
            SharedPreferences places) {
        TrigResult r = evalNewTrigger(ctx, "shop-visit",
                false, false, false);
        if (r == null || !r.fire) {
            return false;
        }
        return sendScenePrep(ctx, places, "shop-visit",
                r.material, r.matKind, r.basis, null,
                r.shopKey);
    }

    private static boolean scSitLong(Context ctx,
            SharedPreferences places) {
        TrigResult r = evalNewTrigger(ctx, "sit-long",
                false, false, false);
        if (r == null || !r.fire) {
            return false;
        }
        return sendScenePrep(ctx, places, "sit-long",
                r.material, r.matKind, r.basis, null,
                null);
    }

    static boolean sendTodoPrep(Context ctx,
            XinyuPeopleTodo.Todo todo, String why) {
        if (XinyuEnh.inQuietHours(ctx) || dndOn(ctx)
                || SceneStateFile.sceneSuppressed()
                || inCallNow(ctx)) {
            FileLog.i("XinyuTodo skip why=timing-gate");
            return false;
        }
        String material = "待办：" + todo.title
                + "\n截止：" + XinyuPeopleTodo.dueLabel(todo.dueAt)
                + "\n来源：" + todo.sourceKind
                + (todo.person == null || todo.person.isEmpty()
                        ? "" : "\n相关的人：" + todo.person)
                + "\n为什么这时候提醒：" + why;
        Intent prep = new Intent(ACTION_SCENE_PREP);
        prep.putExtra("scene", "todo");
        prep.putExtra("material", material);
        prep.putExtra("matKind", "todo");
        prep.putExtra("todoId", todo.id);
        prep.putExtra("todoWhy", why);
        prep.putExtra("todoTitle", todo.title);
        ctx.sendBroadcast(prep);
        XinyuPeopleTodo.markReminded(ctx, todo.id);
        FileLog.i("XinyuTodo prep sent");
        return true;
    }

    static boolean dndOn(Context ctx) {
        try {
            TempSilence.State st = TempSilence.readState(ctx);
            return st.active() || TempSilence.isSystemDndOn(ctx);
        } catch (Throwable t) {
            return false;
        }
    }

    static boolean timingGateBlocked(Context ctx) {
        return XinyuEnh.inQuietHours(ctx) || dndOn(ctx)
                || SceneStateFile.sceneSuppressed()
                || inCallNow(ctx);
    }

    private static boolean todoEval(Context ctx) {
        try {
            if (!xinyuLocalGate(ctx)) return false;
            XinyuPeopleTodo.Todo todo =
                    XinyuPeopleTodo.dueTodo(ctx);
            if (todo == null) return false;
            if (timingGateBlocked(ctx)) {
                FileLog.i("XinyuTodo held why=timing-gate");
                return false;
            }
            // v1260 ⑩ 提醒别人复述：待办·提醒档到时，
            // 不走通用 todo 档，走场景心语 relay 场景
            // （AI 生成档）。心语总开关关着时不拦这
            // 里、落到下面通用口径（固定句提醒）。
            if (xinyuGate(ctx)
                    && MemorySub.T_REMIND.equals(
                            MemorySub.todoSubOfTodo(todo))) {
                TrigResult r = evalNewTrigger(ctx, "relay",
                        false, false, false);
                if (r == null || !r.fire) {
                    return false;
                }
                SharedPreferences places =
                        ctx.getSharedPreferences(
                                "flymebobo_places",
                                Context.MODE_PRIVATE);
                boolean sent = sendScenePrep(ctx, places,
                        "relay", r.material, r.matKind,
                        r.basis, null, null);
                if (sent) {
                    XinyuPeopleTodo.markReminded(ctx,
                            todo.id);
                }
                return sent;
            }
            String why = todo.lead + "；截止 "
                    + XinyuPeopleTodo.dueLabel(todo.dueAt)
                    + "；现在不在免打扰、安静时段和游戏影视场景里。";
            if (xinyuGate(ctx)) {
                return sendTodoPrep(ctx, todo, why);
            }
            Intent i = new Intent(ACTION_SCENE);
            i.setPackage("com.android.systemui");
            i.putExtra("text", "提醒你一下：" + todo.title
                    + "，" + XinyuPeopleTodo.dueLabel(todo.dueAt)
                    + "前办完。");
            i.putExtra("kind", "todo");
            i.putExtra("xid", "todo-" + todo.id + "-"
                    + System.currentTimeMillis());
            i.putExtra("todoId", todo.id);
            i.putExtra("todoWhy", why);
            ctx.sendBroadcast(i);
            XinyuPeopleTodo.markReminded(ctx, todo.id);
            JSONObject mats = XinyuEnh.materialsOf(null, null,
                    todo.sourceText, null, todo.title, null);
            XinyuEnh.recordHistory(ctx, "todo",
                    "提醒你一下：" + todo.title, "free", mats);
            return true;
        } catch (Throwable t) {
            FileLog.i("XinyuTodo eval fail " + t);
            return false;
        }
    }

    /** 纯本地句直达 SystemUI 闪（低电量/存储/久屏）：
     * 走 ACTION_SCENE 的 kind 通道，不经 AI、不占
     * 每日预算（trigger=local），回执在此落行。 */
    static void sendSceneFlash(Context ctx, String kind,
            String text, String basis) {
        Intent i = new Intent(ACTION_SCENE);
        i.setPackage("com.android.systemui");
        i.putExtra("text", text);
        i.putExtra("kind", kind);
        i.putExtra("xid", "local-" + kind + "-"
                + System.currentTimeMillis());
        ctx.sendBroadcast(i);
        FileLog.i("Xinyu fired trigger=local scene=" + kind
                + " basis " + basis + " text=" + text);
    }

    /** v1268: 播报润色 PREP——触发侧只发一次，NS 生成
     * 后按 replyAction 回 SystemUI（润色句或本地句，
     * 必回一次）；8 秒看门狗防 NS 无回音。material
     * 是给 AI 的事实（数字以本地算好的为准），
     * localText 是 AI 关/失败时的本地句。checkNums
     * 是润色句必须原样含着的数字（逗号隔开，如分钟/
     * 电量/存储/亮屏小时，防 AI 编数字）。matsJson
     * 非空且 histKind 非空时，NS 用终稿句记一条心语
     * 历史（只记 AI 路，本地路触发侧自己记）。 */
    static void sendPolishPrep(Context ctx,
            String polishKind, String material,
            String localText, String checkNums,
            String replyAction, String replyKind,
            String replyXid, String roundKey,
            String histKind, String matsJson) {
        try {
            Intent prep = new Intent(ACTION_POLISH_PREP);
            prep.putExtra("polishKind", polishKind);
            prep.putExtra("material", material);
            prep.putExtra("localText", localText);
            prep.putExtra("checkNums", checkNums);
            prep.putExtra("replyAction", replyAction);
            prep.putExtra("replyKind", replyKind);
            prep.putExtra("replyXid", replyXid);
            prep.putExtra("roundKey", roundKey);
            prep.putExtra("histKind", histKind);
            prep.putExtra("matsJson", matsJson);
            ctx.sendBroadcast(prep);
            // 看门狗：NS 回音到点前先排好，8 秒后凭
            // 完成标记决定补不补念。
            schedulePolishWatchdog(ctx, roundKey, localText,
                    replyAction, replyKind, replyXid);
            FileLog.i("Xinyu polish prep kind=" + polishKind
                    + " round=" + roundKey);
        } catch (Throwable ignored) {
        }
    }

    /** v1268: 润色看门狗——一轮只排一次，8 秒后由
     * InfoRemindReceiver 收：NS 已回（state=replied）
     * 就清标记走人；没回就补念本地句（不空轮）。 */
    static void schedulePolishWatchdog(Context ctx,
            String roundKey, String localText,
            String replyAction, String replyKind,
            String replyXid) {
        try {
            if (roundKey == null || roundKey.isEmpty()) {
                return;
            }
            android.app.AlarmManager am =
                    (android.app.AlarmManager)
                            ctx.getSystemService(
                                    Context.ALARM_SERVICE);
            if (am == null) {
                return;
            }
            Intent i = new Intent(ctx,
                    InfoRemindReceiver.class);
            i.setAction(ACTION_POLISH_WATCHDOG);
            i.putExtra("roundKey", roundKey);
            i.putExtra("localText", localText);
            i.putExtra("replyAction", replyAction);
            i.putExtra("replyKind", replyKind);
            i.putExtra("replyXid", replyXid);
            android.app.PendingIntent pi =
                    android.app.PendingIntent.getBroadcast(ctx,
                            roundKey.hashCode(), i,
                            android.app.PendingIntent
                                    .FLAG_UPDATE_CURRENT
                                    | android.app.PendingIntent
                                            .FLAG_IMMUTABLE);
            long trigger = System.currentTimeMillis()
                    + POLISH_WATCHDOG_MS;
            try {
                am.setExactAndAllowWhileIdle(
                        android.app.AlarmManager.RTC_WAKEUP,
                        trigger, pi);
            } catch (Throwable t) {
                am.setAndAllowWhileIdle(
                        android.app.AlarmManager.RTC_WAKEUP,
                        trigger, pi);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 通话中引擎不开口（Kai 自加·未接来电件的红线
     * 延伸到全引擎）：best-effort 查通话状态，无权限
     * 时按不在通话处理（闪本身无声、低风险）。 */
    static boolean inCallNow(Context ctx) {
        try {
            android.telephony.TelephonyManager tm =
                    (android.telephony.TelephonyManager)
                            ctx.getSystemService(
                                    Context.TELEPHONY_SERVICE);
            return tm != null
                    && tm.getCallState()
                            == android.telephony
                                    .TelephonyManager
                                            .CALL_STATE_OFFHOOK;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------- 引擎主评估（workTick 尾部，每步点一次） ----------

    static void sceneTick(Context ctx,
            SharedPreferences places, boolean leftHomeEdge,
            boolean leftWorkEdge, boolean arrivedHomeEdge) {
        try {
            long now = System.currentTimeMillis();
            String today = dateOfMs(now);
            sampleActivity(ctx, places, leftHomeEdge
                    || leftWorkEdge || arrivedHomeEdge);
            // v1260: 久坐静止计时每步点跑（不进场景链
            // ——链里前面的场景先发了，后面的计时就
            // 断档）。
            sitLongTick(ctx, places, now);
            consumeFeedback(ctx, places);
            scanLedgers(ctx, places);
            scanFoodOrderTimes(ctx, places);
            updateTravelMode(ctx, places);
            sleepLedgerTick(ctx, places);
            if (inCallNow(ctx)) {
                if (!today.equals(places.getString(
                        "inCallLogDate", ""))) {
                    places.edit().putString("inCallLogDate",
                            today).apply();
                    FileLog.i("Xinyu skip trigger=scene"
                            + " why=in-call");
                }
                return;
            }
            // 本地设备关心先行评估。v1207 充电提醒每
            // 步点都判边沿（低电/充满），不再只等离家。
            batteryCare(ctx, places, leftHomeEdge,
                    leftWorkEdge);
            if (todoEval(ctx)) {
                return;
            }
            screenCareLocal(ctx, places);
            storageCare(ctx, places);
            boolean sent = false;
            if (xinyuGate(ctx)) {
                sent = scDepart(ctx, places, leftHomeEdge)
                        || scTravel(ctx, places)
                        || scRush(ctx, places)
                        || scPickup(ctx, places)
                        || scMeal(ctx, places)
                        || scCare(ctx, places)
                        || scBillSub(ctx, places)
                        || scReturns(ctx, places)
                        || scCommute(ctx, places)
                        || scGoWork(ctx, places)
                        || scMeds(ctx, places)
                        || scFestival(ctx, places)
                        || scLocalWx(ctx, places)
                        || scBedtime(ctx, places)
                        || scStayUp(ctx, places)
                        || scLeisure(ctx, places)
                        || scShopArrive(ctx, places)
                        || scShopVisit(ctx, places)
                        || scSitLong(ctx, places)
                        || scRestock(ctx, places)
                        || scPayday(ctx, places)
                        || scWeekend(ctx, places)
                        || scListen(ctx, places)
                        || scDrama(ctx, places)
                        || scLowPriority(ctx, places);
                if (!sent) {
                    patrolEval(ctx, places);
                }
            } else if (!today.equals(places.getString(
                    "xinyuGateLogDate", ""))) {
                places.edit().putString("xinyuGateLogDate",
                        today).apply();
                FileLog.i("Xinyu skip trigger=scene"
                        + " why=gate-off");
            }
            if (!sent) {
                idleEval(ctx, places);
            }
        } catch (Throwable t) {
            FileLog.i("Xinyu tick fail " + t);
        }
    }

    // ---------- 本地设备关心（纯本地、不走 AI） ----------

    private static void batteryCare(Context ctx,
            SharedPreferences places, boolean leftHome,
            boolean leftWork) {
        batteryTick(ctx);
    }

    /** v1207 充电提醒归心语：无单独开关，随心语总
     * 开关；低电/充满阈值可调（默认 20%/100%），
     * 边沿触发、不限次数，时机拦截照常（被拦不落
     * 已提醒，拦截过去再判）。素材落心语历史。 */
    static void batteryTick(Context ctx) {
        try {
            if (!xinyuLocalGate(ctx)) return;
            android.content.IntentFilter bf =
                    new android.content.IntentFilter(
                            Intent.ACTION_BATTERY_CHANGED);
            Intent bat = ctx.registerReceiver(null, bf);
            if (bat == null) return;
            int level = bat.getIntExtra("level", -1);
            int scale = bat.getIntExtra("scale", 100);
            int status = bat.getIntExtra("status", -1);
            int plugged = bat.getIntExtra("plugged", 0);
            if (level < 0 || scale <= 0) return;
            int pct = level * 100 / scale;
            boolean charging = plugged != 0
                    || status == android.os.BatteryManager
                            .BATTERY_STATUS_CHARGING
                    || status == android.os.BatteryManager
                            .BATTERY_STATUS_FULL;
            boolean fullStatus = status
                    == android.os.BatteryManager
                            .BATTERY_STATUS_FULL;
            int low = XinyuPeopleTodo.batteryLowPct(ctx);
            int full = XinyuPeopleTodo.batteryFullPct(ctx);
            SharedPreferences enh = XinyuEnh.prefs(ctx);
            int lastPct = enh.getInt("batteryLastPct", -1);
            boolean lastCharging = enh.getBoolean(
                    "batteryLastCharging", false);
            boolean lowFired = enh.getBoolean(
                    "batteryLowFired", false);
            boolean fullFired = enh.getBoolean(
                    "batteryFullFired", false);
            if (charging || pct > low + 5) lowFired = false;
            if (!charging || pct < full - 5) fullFired = false;

            String kind = null;
            String text = null;
            if (!charging && pct <= low && !lowFired) {
                kind = "battery-low";
                text = "电量只剩 " + pct + "% 了，记得充电。";
            } else if (charging && pct >= full && !fullFired
                    && (fullStatus || lastPct < full
                            || !lastCharging)) {
                kind = "battery-full";
                text = pct >= 100
                        ? "已经充满了，可以拔掉充电器了。"
                        : "已经充到 " + pct + "% 了，可以拔掉充电器了。";
            }
            // v1327: 插上边沿（刚插上那一刻）——心语现编
            // 一句（与低电/充满同属充电提醒组，门与
            // 交付都在 ChargePlugLine.fire 里；低电/
            // 充满已发本轮时不另发，一刻只说一件；
            // lastPct>=0 防全新安装后第一次 tick（还
            // 没见过电量样本）把“本来就充着电”当成
            // 刚插上）。
            if (kind == null && charging && !lastCharging
                    && lastPct >= 0) {
                ChargePlugLine.fire(ctx, pct);
            }
            if (kind != null) {
                if (timingGateBlocked(ctx)) {
                    FileLog.i("XinyuBattery held kind=" + kind
                            + " pct=" + pct + " why=timing-gate");
                } else {
                    JSONObject mats = XinyuEnh.materialsOf(
                            null, null, null, null, null,
                            "电量 " + pct + "% · "
                                    + (charging ? "充电中" : "未充电")
                                    + " · 阈值低电 " + low
                                    + "% / 充满 " + full + "%");
                    // 关系素材键复用展示位不合适，改走
                    // scene 键明说设备素材。
                    try {
                        mats.put("scene", mats.optString("relation"));
                        mats.remove("relation");
                    } catch (Throwable ignored) {
                    }
                    if (XinyuCls.polishOn(ctx)) {
                        // v1268: 开了心语 AI——先交 NS 写
                        // 一句再念（NS 回本地句兜底、8 秒
                        // 看门狗补念）；历史由 NS 用终稿
                        // 句记，触发侧不再记。
                        String xid = "local-" + kind + "-"
                                + System.currentTimeMillis();
                        sendPolishPrep(ctx, kind,
                                "电量 " + pct + "% · "
                                        + (charging ? "充电中" : "未充电")
                                        + " · 阈值低电 " + low
                                        + "% / 充满 " + full + "%",
                                text, String.valueOf(pct),
                                ACTION_SCENE, kind, xid, xid,
                                kind, mats.toString());
                    } else {
                        sendSceneFlash(ctx, kind, text,
                                "pct=" + pct + " low=" + low
                                        + " full=" + full);
                        XinyuEnh.recordHistory(ctx, kind, text,
                                "free", mats);
                    }
                    if ("battery-low".equals(kind)) {
                        lowFired = true;
                    } else {
                        fullFired = true;
                    }
                }
            }
            enh.edit().putInt("batteryLastPct", pct)
                    .putBoolean("batteryLastCharging", charging)
                    .putBoolean("batteryLowFired", lowFired)
                    .putBoolean("batteryFullFired", fullFired)
                    .apply();
        } catch (Throwable t) {
            FileLog.i("XinyuBattery fail " + t);
        }
    }

    private static void storageCare(Context ctx,
            SharedPreferences places) {
        try {
            if (!xinyuLocalGate(ctx)) {
                return;
            }
            String today = dateOfMs(
                    System.currentTimeMillis());
            if (today.equals(places.getString(
                    "sceneStorageDate", ""))) {
                return;
            }
            android.os.PowerManager pm =
                    (android.os.PowerManager)
                            ctx.getSystemService(
                                    Context.POWER_SERVICE);
            if (pm == null || !pm.isInteractive()) {
                return;
            }
            android.os.StatFs sf = new android.os.StatFs(
                    android.os.Environment
                            .getDataDirectory().getPath());
            long free = sf.getAvailableBytes();
            if (free >= 1024L * 1024L * 1024L) {
                return;
            }
            places.edit().putString("sceneStorageDate",
                    today).apply();
            long freeMB = free / 1048576L;
            String localText = "手机存储只剩 " + freeMB
                    + " MB 了，抽空清一清吧。";
            if (XinyuCls.polishOn(ctx)) {
                // v1268: 开了心语 AI——先交 NS 写一句
                // 再念（NS 回本地句兜底、8 秒看门狗补念）。
                String xid = "local-storage-"
                        + System.currentTimeMillis();
                sendPolishPrep(ctx, "storage",
                        "手机剩余存储 " + freeMB + " MB",
                        localText, String.valueOf(freeMB),
                        ACTION_SCENE, "storage", xid, xid,
                        null, null);
            } else {
                sendSceneFlash(ctx, "storage", localText,
                        "freeMB=" + freeMB);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 久屏护眼（本地句）：连续亮屏 ≥2 小时且在司/
     * 在家，与 AI 久坐关心共用 care 每日名额
     * （sceneCareCount），不叠报。 */
    private static void screenCareLocal(Context ctx,
            SharedPreferences places) {
        try {
            if (!xinyuLocalGate(ctx)) {
                return;
            }
            long now = System.currentTimeMillis();
            String today = dateOfMs(now);
            if (today.equals(places.getString(
                    "sceneScreenDate", ""))) {
                return;
            }
            long since = places.getLong("screenOnSince", 0);
            if (since <= 0 || now - since < 2L * 3600000L) {
                return;
            }
            boolean atWork = places.getInt("workState", 0)
                    == 1;
            boolean atHome = places.getInt("homeState", 0)
                    == 1;
            if (!atWork && !atHome) {
                FileLog.i("Xinyu skip trigger=local"
                        + " scene=screen why=not-anchored");
                return;
            }
            if (today.equals(places.getString(
                    "sceneCareDate", ""))
                    && places.getInt("sceneCareCount", 0)
                            >= 2) {
                FileLog.i("Xinyu skip trigger=local"
                        + " scene=screen why=care-shared-cap");
                return;
            }
            SharedPreferences.Editor ed = places.edit();
            ed.putString("sceneScreenDate", today);
            ed.putString("sceneCareDate", today);
            ed.putInt("sceneCareCount",
                    (today.equals(places.getString(
                            "sceneCareDate", ""))
                            ? places.getInt(
                                    "sceneCareCount", 0)
                            : 0) + 1);
            ed.apply();
            long hours = (now - since) / 3600000L;
            String localText = "盯屏幕快 " + hours
                    + " 小时了，起来活动活动、看看远处吧。";
            if (XinyuCls.polishOn(ctx)) {
                // v1268: 开了心语 AI——先交 NS 写一句
                // 再念（NS 回本地句兜底、8 秒看门狗补念）。
                String xid = "local-screen-"
                        + System.currentTimeMillis();
                sendPolishPrep(ctx, "screen",
                        "连续亮屏 " + hours + " 小时 · "
                                + (atWork ? "在公司" : "在家"),
                        localText, String.valueOf(hours),
                        ACTION_SCENE, "screen", xid, xid,
                        null, null);
            } else {
                sendSceneFlash(ctx, "screen", localText,
                        "screenOnMin="
                                + ((now - since) / 60000L)
                                + " at=" + (atWork ? "work"
                                        : "home"));
            }
        } catch (Throwable ignored) {
        }
    }

    // ---------- 出行日模式 ----------

    /** 当日有火车票/机票信息卡（eventTime 在今天且未
     * 过点 2 小时）→ 出行日模式：引擎当日提级（出行
     * 出发提醒 scTravel 优先评估、闲话自动让路
     * idleEval 查 travelDate）；行程过点/次日自动退
     * 出。on/off 都打行。信息卡文件由 BubbleWindow
     * 落盘在公共目录，App 侧直读（与取件同源）。 */
    static void updateTravelMode(Context ctx,
            SharedPreferences places) {
        try {
            long now = System.currentTimeMillis();
            String today = dateOfMs(now);
            org.json.JSONArray cards = readInfoCards();
            String found = "";
            long foundAt = 0;
            for (int i = 0; i < cards.length(); i++) {
                org.json.JSONObject c =
                        cards.optJSONObject(i);
                if (c == null) {
                    continue;
                }
                String kind = c.optString("kind");
                if (!"train".equals(kind)
                        && !"flight".equals(kind)) {
                    continue;
                }
                long et = c.optLong("eventTime", 0);
                if (et <= 0 || !today.equals(dateOfMs(et))) {
                    continue;
                }
                if (now > et + 2L * 3600000L) {
                    continue;
                }
                found = c.optString("title");
                foundAt = et;
                break;
            }
            String cur = places.getString("travelDate", "");
            SharedPreferences.Editor ed = places.edit();
            if (!found.isEmpty()) {
                if (!today.equals(cur)) {
                    ed.putString("travelDate", today);
                    ed.putString("travelTitle", found);
                    ed.putLong("travelEventAt", foundAt);
                    ed.apply();
                    FileLog.i("Xinyu travel-mode on basis "
                            + found + " at "
                            + hhmm(minutesOfDayMs(foundAt)));
                }
            } else if (!cur.isEmpty()) {
                ed.putString("travelDate", "");
                ed.apply();
                FileLog.i("Xinyu travel-mode off");
            }
        } catch (Throwable ignored) {
        }
    }

    /** 读 /sdcard/flymebobo/info_cards.txt 的 I 行
     * （字段序与 BubbleWindow 落盘对齐：1 id、2
     * kind、3 title、4 sub、5 extra、6 copyText、
     * 7 eventTime、9 createdAt、12 code、13
     * codeLabel、14 cabinet）。 */
    static org.json.JSONArray readInfoCards() {
        org.json.JSONArray out = new org.json.JSONArray();
        try {
            String all = SettingsStore.readTextRobust(
                    SettingsStore.DIR_PUBLIC
                            + "/info_cards.txt");
            if (all == null) {
                return out;
            }
            for (String line : all.split("\n")) {
                String[] p = line.split("\t", -1);
                if (p.length < 10 || !"I".equals(p[0])) {
                    continue;
                }
                org.json.JSONObject o =
                        new org.json.JSONObject();
                o.put("id", p[1]);
                o.put("kind", p[2]);
                o.put("title", p[3]);
                o.put("sub", p[4]);
                o.put("extra", p[5]);
                o.put("copyText", p[6]);
                try {
                    o.put("eventTime",
                            Long.parseLong(p[7]));
                    o.put("createdAt",
                            Long.parseLong(p[9]));
                } catch (Throwable ignored) {
                }
                if (p.length > 16) {
                    o.put("code", p[12]);
                    o.put("codeLabel", p[13]);
                    o.put("cabinet", p[14]);
                    o.put("source", p[8]);
                }
                out.put(o);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    // ---------- 场景：出门 ----------

    private static boolean scDepart(Context ctx,
            SharedPreferences places, boolean leftHomeEdge) {
        long now = System.currentTimeMillis();
        String today = dateOfMs(now);
        if (today.equals(places.getString(
                "sceneDepartDate", ""))) {
            return false;
        }
        int nowMin = minutesOfDayMs(now);
        if (nowMin < 240 || nowMin > 840) {
            if (leftHomeEdge) {
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=depart why=odd-hour");
            }
            return false;
        }
        // 两个由头：① 真离家边沿；② 规律出门点——
        // 学到的固定出门时段（通勤台账出门时刻中
        // 位）临近、他还家、且天气值得说（要下雨/
        // 骤冷骤热/强对流）才在出门前轻提；天气平
        // 平无奇不出声（窗口来自学到的习惯、开口
        // 条件是天气值得说——不是到点必说）。
        boolean windowed = false;
        if (!leftHomeEdge) {
            int dep = learnedOutDepMin(places);
            if (dep < 0
                    || places.getInt("homeState", 0) != 1
                    || nowMin < dep - 25
                    || nowMin > dep + 5) {
                return false;
            }
            if (!departWeatherWorthy(ctx, places)) {
                if (!today.equals(places.getString(
                        "departPlainLogDate", ""))) {
                    places.edit().putString(
                            "departPlainLogDate", today)
                            .apply();
                    FileLog.i("Xinyu skip trigger=scene"
                            + " scene=depart why=weather"
                            + "-plain (learned window "
                            + hhmm(dep) + ")");
                }
                return false;
            }
            windowed = true;
        }
        StringBuilder mat = new StringBuilder();
        mat.append("现在是 ").append(hhmm(nowMin))
                .append("，他刚要出门。");
        String wx = todayWeatherText(ctx, places);
        if (!wx.isEmpty()) {
            mat.append("今天天气：").append(wx).append("。");
        }
        // v1149: 分钟级降雨/官方预警素材（新鲜才
        // 吃——todayWeatherText 可能走的是缓存文
        // 件、没刚拉过数，静态素材超 30 分钟不认）。
        if (wxExtraFresh()) {
            if (!lastWxMinutely.isEmpty()
                    && minutelyWorth(lastWxMinutely)) {
                mat.append("分钟级降雨：")
                        .append(lastWxMinutely)
                        .append("。");
            }
            if (!lastWxAlertText.isEmpty()) {
                mat.append("气象预警：")
                        .append(lastWxAlertText)
                        .append("。");
            }
        }
        String tr = departTraffic(ctx, places);
        if (!tr.isEmpty()) {
            mat.append(tr);
        }
        String ev = todayRemainingSchedule(ctx);
        if (ev != null && !ev.isEmpty()) {
            mat.append("今天接下来的安排：").append(ev)
                    .append("。");
        }
        int hw = places.getInt("commuteOutUsualMin", -1);
        if (hw > 0) {
            mat.append("平常去公司路上约 ").append(hw)
                    .append(" 分钟。");
        }
        boolean sent = sendScenePrep(ctx, places, "depart",
                mat.toString(), "weather/traffic/schedule",
                "trigger=" + (windowed ? "learned-window"
                        : "edge") + " wx=" + !wx.isEmpty()
                        + " traffic=" + !tr.isEmpty());
        if (sent) {
            places.edit().putString("sceneDepartDate",
                    today).apply();
        }
        return sent;
    }


    /** 学到的固定出门时刻（分钟）：通勤台账去程
     * 出发时刻的中位，≥3 个样本才成立。 */
    private static int learnedOutDepMin(
            SharedPreferences places) {
        try {
            org.json.JSONArray arr = jarr(places.getString(
                    "commuteHistory", "[]"));
            java.util.List<Integer> deps =
                    new java.util.ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject day =
                        arr.optJSONObject(i);
                if (day == null) {
                    continue;
                }
                org.json.JSONObject out =
                        day.optJSONObject("out");
                if (out == null) {
                    continue;
                }
                long dep = out.optLong("dep", 0);
                if (dep > 0) {
                    deps.add(minutesOfDayMs(dep));
                }
            }
            if (deps.size() < 3) {
                return -1;
            }
            java.util.Collections.sort(deps);
            return deps.get(deps.size() / 2);
        } catch (Throwable t) {
            return -1;
        }
    }

    /** 出门天气是否值得说：要下雨/骤冷/骤热/强对
     * 流（复用早报同源的 w[] 与 rainLikely）。 */
    private static boolean departWeatherWorthy(Context ctx,
            SharedPreferences places) {
        try {
            WeatherHit hit = new MorningReceiver()
                    .fetchWeatherChain(ctx);
            if (hit == null || hit.w == null
                    || hit.w.length < 6) {
                return false;
            }
            int code = Integer.parseInt(hit.w[5]);
            int pp = Integer.parseInt(hit.w[3]);
            int tmin = Integer.parseInt(hit.w[1]);
            int tmax = Integer.parseInt(hit.w[2]);
            return rainLikely(code, pp) || tmin <= 2
                    || tmax >= 33 || code == 95
                    || code == 96 || code == 99;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 今日天气短文：优先早报缓存文件（city\u0001
     * cond\u0001tmin\u0001tmax\u0001date），过期/缺失
     * 时现拉一次（fetchWeatherChain 是实例方法，借
     * 一个临时实例——与 onReceive 同类无状态）。 */
    private static String todayWeatherText(Context ctx,
            SharedPreferences places) {
        try {
            String today = dateOfMs(
                    System.currentTimeMillis());
            if (today.equals(places.getString(
                    "sceneWxDate", ""))) {
                return places.getString("sceneWxText", "");
            }
            String text = "";
            String cache = SettingsStore.readTextRobust(
                    SettingsStore.DIR_PUBLIC
                            + "/weather_cache.txt");
            if (cache != null) {
                String[] p = cache.split("");
                if (p.length >= 5 && today.equals(p[4])) {
                    text = p[1] + "，" + p[2] + "~" + p[3]
                            + "°C";
                }
            }
            if (text.isEmpty()) {
                WeatherHit hit = new MorningReceiver()
                        .fetchWeatherChain(ctx);
                if (hit != null && hit.w != null
                        && hit.w.length >= 4) {
                    text = hit.w[0] + "，" + hit.w[1]
                            + "~" + hit.w[2] + "°C";
                }
            }
            places.edit().putString("sceneWxDate", today)
                    .putString("sceneWxText", text).apply();
            return text;
        } catch (Throwable t) {
            return "";
        }
    }

    /** 出门路况（家→公司）：高德实时（30 分钟缓存，
     * 与回程 workTraffic 分开记账）；无 Key 时回落
     * 学到的通常耗时（在 scDepart 里拼），这里只出
     * 实时结论。 */
    private static String departTraffic(Context ctx,
            SharedPreferences places) {
        try {
            String hk = places.getString("homeKey", "");
            String wk = places.getString("workKey", "");
            double[] home = parsePlaceKeyStr(hk);
            double[] work = parsePlaceKeyStr(wk);
            if (home == null || work == null) {
                return "";
            }
            long now = System.currentTimeMillis();
            if (now - places.getLong("sceneTrafficHWAt", 0)
                    < 30L * 60000L) {
                return places.getString(
                        "sceneTrafficHWText", "");
            }
            String key = amapKey(ctx);
            String text = "";
            if (!key.isEmpty()
                    || CfgShare.dataViaPrimary(ctx)) {
                String res = driveRoute(ctx, key, home,
                        work);
                if (res != null) {
                    try {
                        org.json.JSONObject root =
                                new org.json.JSONObject(
                                        res);
                        org.json.JSONObject route =
                                root.optJSONObject("route");
                        org.json.JSONArray paths =
                                route == null ? null
                                        : route.optJSONArray(
                                                "paths");
                        if ("1".equals(root.optString(
                                "status", ""))
                                && paths != null
                                && paths.length() > 0) {
                            org.json.JSONObject path =
                                    paths.optJSONObject(0);
                            long durSec = path.optLong(
                                    "duration", -1);
                            if (durSec > 0) {
                                int dur = (int) Math.round(
                                        durSec / 60.0);
                                boolean jam = res.contains(
                                        "拥堵");
                                boolean slow = res.contains(
                                        "缓行");
                                text = "去公司路上现在约 "
                                        + dur + " 分钟"
                                        + (jam ? "，有点堵"
                                                : slow
                                                        ? "，车流偏多"
                                                        : "")
                                        + "。";
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            places.edit()
                    .putLong("sceneTrafficHWAt", now)
                    .putString("sceneTrafficHWText", text)
                    .apply();
            return text;
        } catch (Throwable t) {
            return "";
        }
    }

    // ---------- 场景：出行出发（出行日提级） ----------

    private static boolean scTravel(Context ctx,
            SharedPreferences places) {
        long now = System.currentTimeMillis();
        String today = dateOfMs(now);
        if (!today.equals(places.getString("travelDate",
                ""))) {
            return false;
        }
        long et = places.getLong("travelEventAt", 0);
        if (et <= 0 || now > et) {
            return false;
        }
        if (today.equals(places.getString(
                "sceneTravelDate", ""))) {
            return false;
        }
        // 出发地：家锚点（默认从家走）；目的地：行程
        // 卡标题/副文里的车站名——抠不出站名或没 Key
        // 查不到路况就沉默（不猜）。
        String title = places.getString("travelTitle", "");
        String station = extractStation(title);
        String key = amapKey(ctx);
        if (station.isEmpty()) {
            FileLog.i("Xinyu skip trigger=scene"
                    + " scene=travel why=no-station");
            return false;
        }
        if (key.isEmpty()
                && !CfgShare.dataViaPrimary(ctx)) {
            FileLog.i("Xinyu skip trigger=scene"
                    + " scene=travel why=no-key");
            return false;
        }
        double[] dest = geocodeCached(ctx, places, station);
        double[] home = parsePlaceKeyStr(
                places.getString("homeKey", ""));
        if (dest == null || home == null) {
            FileLog.i("Xinyu skip trigger=scene"
                    + " scene=travel why=geocode-fail");
            return false;
        }
        org.json.JSONObject r = driveGcjRoute(ctx, key,
                wgs84ToGcj02(home[0], home[1]),
                wgs84ToGcj02(dest[0], dest[1]));
        if (r == null || r.optInt("durMin", 0) <= 0) {
            FileLog.i("Xinyu skip trigger=scene"
                    + " scene=travel why=no-route");
            return false;
        }
        int eta = r.optInt("durMin", 0);
        long departAt = et - (long) (eta + 25) * 60000L;
        if (now < departAt - 10L * 60000L
                || now > departAt + 12L * 60000L) {
            return false;
        }
        String mat = "今天有行程：" + title + "，"
                + hhmm(minutesOfDayMs(et)) + " 出发。去 "
                + station + " 路上现在约 " + eta
                + " 分钟，差不多该动身了。";
        boolean sent = sendScenePrep(ctx, places, "travel",
                mat, "trip/traffic",
                "eta=" + eta + " departAt="
                        + hhmm(minutesOfDayMs(departAt)));
        if (sent) {
            places.edit().putString("sceneTravelDate",
                    today).apply();
        }
        return sent;
    }

    /** 从行程卡标题里抠车站/机场名（…站/…机场）。 */
    private static String extractStation(String title) {
        if (title == null) {
            return "";
        }
        java.util.regex.Matcher m =
                java.util.regex.Pattern.compile(
                        "([\\u4e00-\\u9fa5A-Za-z]{2,10}"
                                + "(?:站|机场))")
                        .matcher(title);
        return m.find() ? m.group(1) : "";
    }

    // ---------- 场景：赶场出发 ----------

    private static boolean scRush(Context ctx,
            SharedPreferences places) {
        long now = System.currentTimeMillis();
        org.json.JSONArray evs = queryInstances(ctx, now,
                now + 4L * 3600000L);
        org.json.JSONObject target = null;
        for (int i = 0; i < evs.length(); i++) {
            org.json.JSONObject e = evs.optJSONObject(i);
            if (e == null) {
                continue;
            }
            String loc = e.optString("loc", "");
            long begin = e.optLong("begin", 0);
            if (!loc.isEmpty() && begin > now + 600000L) {
                target = e;
                break;
            }
        }
        if (target == null) {
            return false;
        }
        String key = amapKey(ctx);
        if (key.isEmpty()
                && !CfgShare.dataViaPrimary(ctx)) {
            FileLog.i("Xinyu skip trigger=scene scene=rush"
                    + " why=no-key");
            return false;
        }
        String loc = target.optString("loc");
        String fireKey = target.optString("title") + "@"
                + target.optLong("begin");
        if (fireKey.equals(places.getString("rushFiredKey",
                ""))) {
            return false;
        }
        double[] dest = geocodeCached(ctx, places, loc);
        if (dest == null) {
            FileLog.i("Xinyu skip trigger=scene scene=rush"
                    + " why=geocode-fail");
            return false;
        }
        double[] origin = null;
        android.location.Location fix =
                bestLastKnownFix(ctx);
        if (fix != null && now - fix.getTime()
                < 30L * 60000L) {
            origin = new double[]{fix.getLatitude(),
                    fix.getLongitude()};
        }
        if (origin == null
                && places.getInt("homeState", 0) == 1) {
            origin = parsePlaceKeyStr(places.getString("homeKey",
                    ""));
        }
        if (origin == null
                && places.getInt("workState", 0) == 1) {
            origin = parsePlaceKeyStr(places.getString("workKey",
                    ""));
        }
        if (origin == null) {
            FileLog.i("Xinyu skip trigger=scene scene=rush"
                    + " why=no-origin");
            return false;
        }
        org.json.JSONObject r = driveGcjRoute(ctx, key,
                wgs84ToGcj02(origin[0], origin[1]),
                wgs84ToGcj02(dest[0], dest[1]));
        if (r == null || r.optInt("durMin", 0) <= 0) {
            FileLog.i("Xinyu skip trigger=scene scene=rush"
                    + " why=no-route");
            return false;
        }
        int eta = r.optInt("durMin", 0);
        long begin = target.optLong("begin");
        long departAt = begin - (long) (eta + 10) * 60000L;
        if (now < departAt - 10L * 60000L
                || now > departAt + 12L * 60000L
                || begin - now <= (long) eta * 60000L) {
            return false;
        }
        String mat = "安排「" + target.optString("title")
                + "」" + hhmm(minutesOfDayMs(begin))
                + " 在 " + loc + "，从现在的位置过去路上约 "
                + eta + " 分钟，差不多该出发了。";
        boolean sent = sendScenePrep(ctx, places, "rush",
                mat, "calendar/traffic",
                "eta=" + eta + " event="
                        + target.optString("title"));
        if (sent) {
            places.edit().putString("rushFiredKey", fireKey)
                    .apply();
        }
        return sent;
    }

    /** 日历事件查询（Instances，需日历读权限，失败
     * 返回空表——赶场/睡前/节日件都靠它，拿不到就
     * 沉默，不猜）。 */
    static org.json.JSONArray queryInstances(Context ctx,
            long from, long to) {
        org.json.JSONArray out = new org.json.JSONArray();
        android.database.Cursor cur = null;
        try {
            android.net.Uri uri =
                    android.provider.CalendarContract
                            .Instances.CONTENT_URI
                                    .buildUpon()
                                    .appendPath(String.valueOf(from))
                                    .appendPath(String.valueOf(to))
                                    .build();
            cur = ctx.getContentResolver().query(uri,
                    new String[]{
                            android.provider.CalendarContract
                                    .Instances.TITLE,
                            android.provider.CalendarContract
                                    .Instances.BEGIN,
                            android.provider.CalendarContract
                                    .Instances.EVENT_LOCATION},
                    null, null,
                    android.provider.CalendarContract
                            .Instances.BEGIN + " ASC");
            if (cur != null) {
                while (cur.moveToNext()) {
                    org.json.JSONObject o =
                            new org.json.JSONObject();
                    o.put("title", cur.getString(0) == null
                            ? "" : cur.getString(0));
                    o.put("begin", cur.getLong(1));
                    o.put("loc", cur.getString(2) == null
                            ? "" : cur.getString(2));
                    out.put(o);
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
        return out;
    }

    /** 高德地理编码（带本地缓存）：返回 WGS84 坐标
     * （高德结果是 GCJ-02，用正向偏移的镜像近似反
     * 推——赶场/取件只需百米级精度，与 queryAmap-
     * Drive 的 WGS 入口口径一致）。 */
    static double[] geocodeCached(Context ctx,
            SharedPreferences places, String addr) {
        try {
            org.json.JSONObject cache =
                    new org.json.JSONObject(places.getString(
                            "geoCache", "{}"));
            org.json.JSONObject hit = cache.optJSONObject(
                    addr);
            if (hit != null) {
                return new double[]{hit.optDouble("lat"),
                        hit.optDouble("lon")};
            }
            // v1156: 数据走主设备——地址解析先委托
            // 主设备（同一份高德 geo），命中同样落
            // 本机缓存；委托不成回落本机直查。
            if (!CfgShare.isServing()) {
                double[] via = CfgShare
                        .geocodeViaPrimary(ctx, addr);
                if (via != null) {
                    try {
                        org.json.JSONObject e =
                                new org.json.JSONObject();
                        e.put("lat", via[0]);
                        e.put("lon", via[1]);
                        cache.put(addr, e);
                        places.edit().putString(
                                "geoCache",
                                cache.toString()).apply();
                    } catch (Throwable ignored) {
                    }
                    return via;
                }
            }
            String key = amapKey(ctx);
            if (key.isEmpty()) {
                return null;
            }
            String city = lastGoodPlace(ctx);
            String url = "https://restapi.amap.com/v3/"
                    + "geocode/geo?key=" + key + "&address="
                    + java.net.URLEncoder.encode(addr,
                            "UTF-8")
                    + (city == null || city.isEmpty()
                            ? ""
                            : "&city=" + java.net.URLEncoder
                                    .encode(city, "UTF-8"));
            String resp = get(url);
            if (resp == null) {
                return null;
            }
            org.json.JSONObject j =
                    new org.json.JSONObject(resp);
            if (!"1".equals(j.optString("status"))) {
                return null;
            }
            org.json.JSONArray g = j.optJSONArray("geocodes");
            if (g == null || g.length() == 0) {
                return null;
            }
            String loc = g.optJSONObject(0)
                    .optString("location", "");
            String[] p = loc.split(",");
            if (p.length != 2) {
                return null;
            }
            double glon = Double.parseDouble(p[0]);
            double glat = Double.parseDouble(p[1]);
            double[] fwd = wgs84ToGcj02(glat, glon);
            double wlat = glat * 2 - fwd[0];
            double wlon = glon * 2 - fwd[1];
            org.json.JSONObject e = new org.json.JSONObject();
            e.put("lat", wlat);
            e.put("lon", wlon);
            cache.put(addr, e);
            places.edit().putString("geoCache",
                    cache.toString()).apply();
            return new double[]{wlat, wlon};
        } catch (Throwable t) {
            return null;
        }
    }

    /** GCJ 入口的驾车查询（起点/终点已是 GCJ 时用，
     * 与 queryAmapDrive 同回执口径）。 */
    static org.json.JSONObject queryAmapDriveGcj(
            String key, double[] fromGcj, double[] toGcj) {
        org.json.JSONObject out = new org.json.JSONObject();
        try {
            String url = "https://restapi.amap.com/v3/"
                    + "direction/driving?key=" + key
                    + "&origin=" + fromGcj[1] + ","
                    + fromGcj[0]
                    + "&destination=" + toGcj[1] + ","
                    + toGcj[0]
                    + "&extensions=all&strategy=0";
            String resp = get(url);
            if (resp == null) {
                return null;
            }
            org.json.JSONObject j =
                    new org.json.JSONObject(resp);
            if (!"1".equals(j.optString("status"))) {
                return null;
            }
            org.json.JSONObject path = j.optJSONObject(
                    "route").optJSONArray("paths")
                    .optJSONObject(0);
            long durSec = path.optLong("duration", 0);
            out.put("durMin",
                    (int) Math.ceil(durSec / 60.0));
            out.put("distM", (int) path.optLong("distance",
                    0));
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    // ---------- 场景：顺路取快递 ----------

    private static boolean scPickup(Context ctx,
            SharedPreferences places) {
        org.json.JSONArray pend = jarr(places.getString(
                "pickupPending", "[]"));
        if (pend.length() == 0) {
            return false;
        }
        long now = System.currentTimeMillis();
        android.location.Location fix =
                bestLastKnownFix(ctx);
        if (fix == null || now - fix.getTime()
                > 30L * 60000L) {
            return false;
        }
        boolean anyPoint = false;
        for (int i = 0; i < pend.length(); i++) {
            org.json.JSONObject o = pend.optJSONObject(i);
            if (o == null || o.optBoolean("reminded")) {
                continue;
            }
            double lat = o.optDouble("lat", 0);
            double lon = o.optDouble("lon", 0);
            if (lat == 0 && lon == 0) {
                continue;
            }
            anyPoint = true;
            float[] res = new float[1];
            android.location.Location.distanceBetween(
                    fix.getLatitude(), fix.getLongitude(),
                    lat, lon, res);
            float acc = fix.hasAccuracy()
                    ? fix.getAccuracy() : 30f;
            if (res[0] <= 60f + acc) {
                String mat = "他到了 "
                        + o.optString("point")
                        + " 附近，有个包裹还没取："
                        + o.optString("label") + "。";
                boolean sent = sendScenePrep(ctx, places,
                        "pickup", mat, "pickup/place",
                        "dist=" + (int) res[0] + "m point="
                                + o.optString("point"));
                if (sent) {
                    try {
                        o.put("reminded", true);
                    } catch (Throwable ignored) {
                    }
                    places.edit().putString("pickupPending",
                            pend.toString()).apply();
                }
                return sent;
            }
        }
        if (!anyPoint && !dateOfMs(now).equals(
                places.getString("pickupNoPointLogDate",
                        ""))) {
            places.edit().putString("pickupNoPointLogDate",
                    dateOfMs(now)).apply();
            FileLog.i("Xinyu skip trigger=scene"
                    + " scene=pickup why=no-point pending="
                    + pend.length());
        }
        return false;
    }

    // ---------- 场景：吃饭（在司关心族） ----------

    private static boolean scMeal(Context ctx,
            SharedPreferences places) {
        // v1226 wei 定：饭点推荐常点走既有闸门——
        // 场景/免打扰/安静时段/通话中不打扰。
        if (timingGateBlocked(ctx)) {
            return false;
        }
        long now = System.currentTimeMillis();
        String today = dateOfMs(now);
        // v1373: 美食推荐归场景心语管——场景心语开关关了不推
        // （生成侧 aiCls_scene 同门）；单独的总开关已撤
        // （预览：单独页面整页拿掉）。一天只记一行。
        if (!XinyuCls.aiOn(ctx, XinyuCls.SCENE)) {
            if (!today.equals(places.getString(
                    "foodSceneOffLogDate", ""))) {
                places.edit().putString("foodSceneOffLogDate",
                        today).apply();
                FileLog.i("FoodOrder skip trigger=scene"
                        + " scene=meal why=scene-off");
            }
            return false;
        }
        boolean atWork = places.getInt("workState", 0) == 1
                && today.equals(places.getString(
                        "workVisitedDate", ""));
        boolean atHome = places.getInt("homeState", 0) == 1;
        if (!atWork && !atHome) {
            return false;
        }
        int nowMin = minutesOfDayMs(now);
        // 关心族共享名额：care（≤2）+ meal 合计 ≤3。
        int careN = today.equals(places.getString(
                "sceneCareDate", ""))
                ? places.getInt("sceneCareCount", 0) : 0;
        int mealN = today.equals(places.getString(
                "sceneMealDate", ""))
                ? places.getInt("sceneMealCount", 0) : 0;
        // v1373: 午/晚/夜宵三餐只按订单时间走（单侧窗，到点就推）；
        // 没定点不推，不回落固定窗／外出段学得点（预览规矩 2）。
        int ol = places.getInt("orderLunchUsualMin", -1);
        int olN = places.getInt("orderLunchSamples", 0);
        int lunchOrderUsual = -1;
        int lunchTrigger = -1;
        boolean lunchWin = false;
        if (ol >= 0 && olN >= 3) {
            lunchOrderUsual = ol;
            lunchTrigger = foodTriggerMin(ol);
            lunchWin = foodInOrderWindow(nowMin, ol, false);
        }
        if (lunchWin
                && !today.equals(places.getString(
                        "sceneMealLunchDate", ""))) {
            if (today.equals(places.getString(
                    "mealOutDate", ""))
                    || orderedTakeoutToday(today, true)) {
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=meal why=already-ate meal"
                        + "=lunch");
                places.edit().putString("sceneMealLunchDate",
                        today).apply();
                return false;
            }
            if (careN + mealN >= 3) {
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=meal why=care-cap");
                return false;
            }
            // v1372: 到点触发时选店一次（单点选择，供心语话与卡共用）。
            String lunchShop = foodOrderPickShop(ctx, today,
                    null);
            String lunchRec = "";
            if (lunchShop != null) {
                lunchRec = "他记忆本里记着：常点："
                        + lunchShop
                        + "。可以顺口推荐一句，问他今天还点"
                        + "不点常点那家；不代下单，口味价格"
                        + "素材没给不许编。";
            } else {
                FileLog.i("FoodOrder meal=lunch"
                        + " no-shop voice-only");
            }
            // v1373: 只按订单时间推（到点就推），地图挑店
            // 那路随旧固定窗一起撤了。
            String mat = "到他平常点外卖的点了（通常 "
                    + hhmm(lunchOrderUsual)
                    + "），"
                    + (atWork ? "他还在工位上没出去吃。"
                            : "他在家。");
            String rec = lunchRec;
            boolean sent = sendScenePrep(ctx, places, "meal",
                    mat + rec, "meal/poi",
                    "meal=lunch usual="
                            + (lunchTrigger >= 0
                                    ? "order"
                                            + hhmm(lunchTrigger)
                                    : "order-none")
                            + " samples="
                            + places.getInt(
                                    "orderLunchSamples", 0)
                            + " poi=home rec="
                            + (rec.isEmpty() ? "none" : "yes")
                            + " pick="
                            + (lunchShop == null
                                    ? "none" : lunchShop),
                    null, null,
                    lunchShop,
                    lunchShop == null ? null
                            : RecoCard.PKG_MEITUAN);
            if (sent) {
                bumpMealCount(places, today, "lunch");
            }
            return sent;
        }
        // 晚饭：只按订单时间走（同午饭口径）。
        int od = places.getInt("orderDinnerUsualMin", -1);
        int odN = places.getInt("orderDinnerSamples", 0);
        int dinnerOrderUsual = -1;
        int dinnerTrigger = -1;
        boolean dinnerWin = false;
        if (od >= 0 && odN >= 3) {
            dinnerOrderUsual = od;
            dinnerTrigger = foodTriggerMin(od);
            dinnerWin = foodInOrderWindow(nowMin, od, true);
        }
        if (dinnerWin
                && !today.equals(places.getString(
                        "sceneMealDinnerDate", ""))) {
            if (today.equals(places.getString(
                    "mealDinnerOutDate", ""))
                    || orderedTakeoutToday(today, false)) {
                places.edit().putString(
                        "sceneMealDinnerDate", today).apply();
                return false;
            }
            if (careN + mealN >= 3) {
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=meal why=care-cap");
                return false;
            }
            // v1372: 到点触发时选店一次（单点选择，供心语话与卡共用）。
            String dinnerShop = foodOrderPickShop(ctx, today,
                    null);
            String dinnerRec = "";
            if (dinnerShop != null) {
                dinnerRec = "他记忆本里记着：常点："
                        + dinnerShop
                        + "。可以顺口推荐一句，问他今天还点"
                        + "不点常点那家；不代下单，口味价格"
                        + "素材没给不许编。";
            } else {
                FileLog.i("FoodOrder meal=dinner"
                        + " no-shop voice-only");
            }
            // v1373: 只按订单时间推（到点就推），地图挑店
            // 那路随旧固定窗一起撤了。
            String mat = "到他平常点外卖的点了（通常 "
                    + hhmm(dinnerOrderUsual)
                    + "），"
                    + (atWork ? "他还钉在工位上。"
                            : "他在家。");
            String rec = dinnerRec;
            boolean sent = sendScenePrep(ctx, places, "meal",
                    mat + rec, "meal/poi",
                    "meal=dinner usual="
                            + (dinnerTrigger >= 0
                                    ? "order"
                                            + hhmm(dinnerTrigger)
                                    : "order-none")
                            + " samples="
                            + places.getInt(
                                    "orderDinnerSamples", 0)
                            + " poi=home rec="
                            + (rec.isEmpty() ? "none" : "yes")
                            + " pick="
                            + (dinnerShop == null
                                    ? "none" : dinnerShop),
                    null, null,
                    dinnerShop,
                    dinnerShop == null ? null
                            : RecoCard.PKG_MEITUAN);
            if (sent) {
                bumpMealCount(places, today, "dinner");
            }
            return sent;
        }
        // v1373: 夜宵——只有该餐攒够 3 次才推；没有旧固定窗可回落。
        int snack = places.getInt("orderSnackUsualMin",
                -1);
        int snackN = places.getInt("orderSnackSamples",
                0);
        boolean snackUsual = snack >= 0 && snackN >= 3;
        int snackTrigger = snackUsual
                ? foodTriggerMin(snack) : -1;
        boolean snackWin = snackUsual
                && nowMin >= snackTrigger
                && nowMin <= snackTrigger + 40;
        if (snackWin
                && !today.equals(places.getString(
                        "sceneMealSnackDate", ""))) {
            if (orderedTakeoutSnack(today, now)) {
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=meal why=already-ate meal"
                        + "=snack");
                places.edit().putString(
                        "sceneMealSnackDate", today)
                        .apply();
                return false;
            }
            if (careN + mealN >= 3) {
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=meal why=care-cap");
                return false;
            }
            String snackShop = foodOrderPickShop(ctx,
                    today, null);
            String snackRec = "";
            if (snackShop != null) {
                snackRec = "他记忆本里记着：常点："
                        + snackShop
                        + "。可以顺口推荐一句，问他今天还点"
                        + "不点常点那家；不代下单，口味价格"
                        + "素材没给不许编。";
            } else {
                FileLog.i("FoodOrder meal=snack"
                        + " no-shop voice-only");
            }
            boolean sent = sendScenePrep(ctx, places,
                    "meal",
                    "到他平常点夜宵的点了（通常 "
                            + hhmm(snack)
                            + "），"
                            + (atWork
                                    ? "他还在工位上没出去吃。"
                                    : "他在家。")
                            + snackRec,
                    "meal/poi",
                    "meal=snack usual=order"
                            + hhmm(snackTrigger)
                            + " samples=" + snackN
                            + " poi=home rec="
                            + (snackRec.isEmpty()
                                    ? "none" : "yes")
                            + " pick="
                            + (snackShop == null
                                    ? "none" : snackShop),
                    null, null, snackShop,
                    snackShop == null ? null
                            : RecoCard.PKG_MEITUAN);
            if (sent) {
                bumpMealCount(places, today, "snack");
            }
            return sent;
        }
        return false;
    }

    /** v1329: 饭点地图挑店——poiAround 的文案按他
     * 的口味（常点/常买）挑一家，返回 {挑店行，
     * 店名}；没匹配到返回 null（不硬推）。只在公
     * 司饭点用（在家是点外卖主场景，不走地图）。 */
    private static String[] mealPoiPick(Context ctx,
            String poiText) {
        try {
            String[][] words = StyleReco.foodWords(ctx);
            StyleReco.FoodPick p = StyleReco.pickFoodPoi(
                    poiText,
                    java.util.Arrays.asList(words[0]),
                    java.util.Arrays.asList(words[1]));
            if (p == null) return null;
            String line = "附近推荐：" + p.name + "（"
                    + p.cat + "，" + p.dist + " 米"
                    + (p.rating > 0 ? "，评分 " + p.rating
                            : "")
                    + "），按他的口味挑的（常点「"
                    + p.matchWord + "」）——卡上导航去这家。";
            FileLog.i("StyleReco meal pick name=" + p.name
                    + " match=" + p.matchWord + " dist="
                    + p.dist);
            return new String[]{line, p.name};
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1329: 诊断「附近美食」测试用的挑店——用家/
     * 公司位置（上班时间用公司、其余用家）现调一
     * 次 poiAround，按口味挑一家；返回 {挑店行，
     * 店名}，没位置/没匹配到返回 null。 */
    static String[] testFoodPoi(Context ctx) {
        try {
            SharedPreferences places =
                    ctx.getSharedPreferences(
                            "flymebobo_places",
                            Context.MODE_PRIVATE);
            int h = hourOfMs(System.currentTimeMillis());
            String home = places.getString("homeKey", "");
            String work = places.getString("workKey", "");
            String use = (h >= 9 && h <= 18
                    && !work.isEmpty()) ? work : home;
            if (use.isEmpty()) {
                use = work.isEmpty() ? home : work;
            }
            if (use.isEmpty()) return null;
            double[] at = parsePlaceKeyStr(use);
            if (at == null) return null;
            String[] poi = poiAround(ctx, places,
                    "lunch", at, "050000");
            if (poi == null || poi[0] == null) {
                return null;
            }
            return mealPoiPick(ctx, poi[0]);
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1226 wei 定：饭点推荐常点素材。只用记忆本
     * habits 里非暂定的「常点」真条目，没有就不编、
     * 返回空（素材保持普通吃饭关心）；推荐冷却
     * 2 天（不天天念）；多条按日期轮换。推荐句由
     * 心语 AI 按素材生成，不代下单。 */

    /** v1226：当天已点外卖证据——今日通知流水里
     * 美团/饿了么的订单进程通知（促销不算）。午餐
     * 窗 10:00-14:00、晚餐窗 16:00-21:00 分开压。
     * 流水漏收则无证据、照常推荐（fail-open）。 */
    private static boolean orderedTakeoutToday(
            String today, boolean lunch) {
        try {
            String all = SettingsStore.readTextRobust(
                    SettingsStore.DIR_PUBLIC
                            + "/journal-" + today + ".txt");
            if (all == null) {
                return false;
            }
            String[] orderWords = {"已接单", "骑手",
                    "取餐", "已送达", "订单已", "正在配送",
                    "商家已接单"};
            String[] promoWords = {"优惠", "红包",
                    "满减", "立减", "券"};
            for (String line : all.split("\n")) {
                if (line.isEmpty()) {
                    continue;
                }
                String[] p = line.split("\u0001", -1);
                if (p.length < 5) {
                    continue;
                }
                if (!"com.sankuai.meituan".equals(p[1])
                        && !"me.ele".equals(p[1])) {
                    continue;
                }
                long ts;
                try {
                    ts = Long.parseLong(p[0]);
                } catch (Throwable t) {
                    continue;
                }
                int min = minutesOfDayMs(ts);
                if (lunch ? (min < 600 || min > 840)
                        : (min < 960 || min > 1260)) {
                    continue;
                }
                String hay = p[3] + " " + p[4];
                boolean promo = false;
                for (String w : promoWords) {
                    if (hay.contains(w)) {
                        promo = true;
                        break;
                    }
                }
                if (promo) {
                    continue;
                }
                for (String w : orderWords) {
                    if (hay.contains(w)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void bumpMealCount(
            SharedPreferences places, String today,
            String which) {
        SharedPreferences.Editor ed = places.edit();
        int mealN = today.equals(places.getString(
                "sceneMealDate", ""))
                ? places.getInt("sceneMealCount", 0) : 0;
        ed.putString("sceneMealDate", today);
        ed.putInt("sceneMealCount", mealN + 1);
        ed.putString("lunch".equals(which)
                ? "sceneMealLunchDate"
                : ("dinner".equals(which)
                        ? "sceneMealDinnerDate"
                        : "sceneMealSnackDate"), today);
        ed.apply();
    }

    /** 高德周边搜索（餐饮 050000 / 玩乐 110000|
     * 080000）：当日同锚点缓存；返回 {文案, 状态
     * ok|no-key|fail|empty}——文案只含店名/品类/
     * 距离/评分原文事实，AI 不许在此之外编口味。 */
    static String[] poiAround(Context ctx,
            SharedPreferences places, String slot,
            double[] wgs, String types) {
        try {
            if (wgs == null) {
                return new String[]{"", "fail"};
            }
            String today = dateOfMs(
                    System.currentTimeMillis());
            String anchor = slot + "@"
                    + String.format(java.util.Locale.US,
                            "%.3f,%.3f", wgs[0], wgs[1]);
            if (today.equals(places.getString(
                    "poiDate_" + slot, ""))
                    && anchor.equals(places.getString(
                            "poiAnchor_" + slot, ""))) {
                return new String[]{
                        places.getString("poiText_" + slot,
                                ""),
                        places.getString("poiStat_" + slot,
                                "ok")};
            }
            // v1156: 数据走主设备——周边 POI 先委
            // 托主设备查（它用自己的高德 Key 跑同
            // 一份 place/around），成品文案回带后
            // 同口径落本机当日缓存；委托不成回落
            // 下面本机直查。
            if (!CfgShare.isServing()) {
                String[] via = CfgShare.poiViaPrimary(
                        ctx, slot, wgs[0], wgs[1], types);
                if (via != null) {
                    places.edit()
                            .putString("poiDate_" + slot,
                                    today)
                            .putString("poiAnchor_"
                                    + slot, anchor)
                            .putString("poiText_" + slot,
                                    via[0])
                            .putString("poiStat_" + slot,
                                    via[1])
                            .apply();
                    return via;
                }
            }
            String key = amapKey(ctx);
            String[] res;
            if (key.isEmpty()) {
                res = new String[]{"", "no-key"};
            } else {
                double[] gcj = wgs84ToGcj02(wgs[0], wgs[1]);
                String url = "https://restapi.amap.com/v3/"
                        + "place/around?key=" + key
                        + "&location=" + gcj[1] + "," + gcj[0]
                        + "&types=" + java.net.URLEncoder
                                .encode(types, "UTF-8")
                        + "&radius=1000&sortrule=distance"
                        + "&extensions=all&offset=25&page=1";
                String resp = get(url);
                if (resp == null) {
                    res = new String[]{"", "fail"};
                } else {
                    org.json.JSONObject j =
                            new org.json.JSONObject(resp);
                    org.json.JSONArray pois =
                            j.optJSONArray("pois");
                    if (!"1".equals(j.optString("status"))
                            || pois == null
                            || pois.length() == 0) {
                        res = new String[]{"", "empty"};
                    } else {
                        java.util.List<double[]> sc =
                                new java.util.ArrayList<>();
                        java.util.List<String> tx =
                                new java.util.ArrayList<>();
                        for (int i = 0; i < pois.length();
                                i++) {
                            org.json.JSONObject p =
                                    pois.optJSONObject(i);
                            if (p == null) {
                                continue;
                            }
                            String name = p.optString(
                                    "name", "");
                            if (name.isEmpty()) {
                                continue;
                            }
                            String type = p.optString(
                                    "type", "");
                            String[] tp = type.split(";");
                            String cat = tp.length >= 2
                                    ? tp[1]
                                    : tp.length == 1
                                            ? tp[0] : "";
                            int dist = 0;
                            try {
                                dist = Integer.parseInt(
                                        p.optString("distance",
                                                "0"));
                            } catch (Throwable ignored) {
                            }
                            double rating = -1;
                            org.json.JSONObject biz =
                                    p.optJSONObject("biz_ext");
                            if (biz != null) {
                                try {
                                    rating = Double.parseDouble(
                                            biz.optString(
                                                    "rating", ""));
                                } catch (Throwable ignored) {
                                }
                            }
                            double score = (rating > 0
                                    ? rating : 2.5)
                                    - dist / 2500.0;
                            sc.add(new double[]{score});
                            tx.add(name + "（" + cat + "，"
                                    + dist + " 米"
                                    + (rating > 0
                                            ? "，评分 " + rating
                                            : "")
                                    + "）");
                        }
                        java.util.List<Integer> idx =
                                new java.util.ArrayList<>();
                        for (int i = 0; i < tx.size(); i++) {
                            idx.add(i);
                        }
                        final java.util.List<double[]> fsc =
                                sc;
                        java.util.Collections.sort(idx,
                                new java.util.Comparator<
                                        Integer>() {
                                    @Override
                                    public int compare(
                                            Integer a,
                                            Integer b) {
                                        return Double.compare(
                                                fsc.get(b)[0],
                                                fsc.get(a)[0]);
                                    }
                                });
                        StringBuilder sb = new StringBuilder(
                                "附近有：");
                        int take = Math.min(3, idx.size());
                        for (int i = 0; i < take; i++) {
                            if (i > 0) {
                                sb.append("；");
                            }
                            sb.append(tx.get(idx.get(i)));
                        }
                        sb.append("。");
                        res = new String[]{sb.toString(),
                                "ok"};
                    }
                }
            }
            places.edit()
                    .putString("poiDate_" + slot, today)
                    .putString("poiAnchor_" + slot, anchor)
                    .putString("poiText_" + slot, res[0])
                    .putString("poiStat_" + slot, res[1])
                    .apply();
            return res;
        } catch (Throwable t) {
            return new String[]{"", "fail"};
        }
    }

    // ---------- 场景：在司生活关心（AI 久坐） ----------

    private static boolean scCare(Context ctx,
            SharedPreferences places) {
        long now = System.currentTimeMillis();
        String today = dateOfMs(now);
        if (places.getInt("workState", 0) != 1
                || !today.equals(places.getString(
                        "workVisitedDate", ""))) {
            return false;
        }
        long arriveAt = places.getLong("workArriveAt", 0);
        if (arriveAt <= 0) {
            return false;
        }
        long sitMin = (now - arriveAt) / 60000L;
        int careN = today.equals(places.getString(
                "sceneCareDate", ""))
                ? places.getInt("sceneCareCount", 0) : 0;
        int mealN = today.equals(places.getString(
                "sceneMealDate", ""))
                ? places.getInt("sceneMealCount", 0) : 0;
        long nextAt = places.getLong("sceneCareNextAt", 0);
        if (nextAt == 0) {
            nextAt = arriveAt + 120L * 60000L;
            places.edit().putLong("sceneCareNextAt", nextAt)
                    .apply();
        }
        if (now < nextAt) {
            return false;
        }
        if (careN >= 2 || careN + mealN >= 3) {
            FileLog.i("Xinyu skip trigger=scene scene=care"
                    + " why=care-cap care=" + careN
                    + " meal=" + mealN);
            return false;
        }
        String mat = "他在公司已经坐了约 " + (sitMin / 60)
                + " 小时 " + (sitMin % 60) + " 分钟了。";
        boolean sent = sendScenePrep(ctx, places, "care",
                mat, "life-care",
                "sitMin=" + sitMin + " round=" + (careN + 1));
        if (sent) {
            SharedPreferences.Editor ed = places.edit();
            ed.putString("sceneCareDate", today);
            ed.putInt("sceneCareCount", careN + 1);
            ed.putLong("sceneCareNextAt",
                    now + 150L * 60000L);
            ed.apply();
        }
        return sent;
    }

    // ---------- 场景：账单到期 / 订阅续费 ----------

    private static boolean scBillSub(Context ctx,
            SharedPreferences places) {
        long now = System.currentTimeMillis();
        String today = dateOfMs(now);
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        int dom = c.get(java.util.Calendar.DAY_OF_MONTH);
        int dim = c.getActualMaximum(
                java.util.Calendar.DAY_OF_MONTH);
        // 账单：台账结论（≥2 个月样本才成立）
        org.json.JSONArray bills = jarr(places.getString(
                "billLedger", "[]"));
        for (int i = 0; i < bills.length(); i++) {
            org.json.JSONObject b = bills.optJSONObject(i);
            if (b == null || b.optInt("months", 0) < 2) {
                continue;
            }
            int due = Math.min(b.optInt("dueDay", 0), dim);
            int until = due - dom;
            if (until < 0 || until > 2) {
                continue;
            }
            String rk = b.optString("obj") + "@"
                    + c.get(java.util.Calendar.YEAR) + "-"
                    + (c.get(java.util.Calendar.MONTH) + 1)
                    + "-" + due;
            if (rk.equals(places.getString(
                    "billRemindedKey", ""))) {
                continue;
            }
            String mat = "「" + b.optString("obj")
                    + "」的账单快到期了：他每月约 " + due
                    + " 号缴费（台账样本 "
                    + b.optInt("months", 0) + " 期），"
                    + (until == 0 ? "就是今天"
                            : "还有 " + until + " 天")
                    + "。";
            boolean sent = sendScenePrep(ctx, places, "bill",
                    mat, "bill-ledger",
                    "obj=" + b.optString("obj") + " dueDay="
                            + due + " until=" + until
                            + " months="
                            + b.optInt("months", 0));
            if (sent) {
                places.edit().putString("billRemindedKey",
                        rk).apply();
            }
            return sent;
        }
        // 订阅：≥2 期样本才预告（台账结论在 scanLedgers
        // 里以 periods 标记，<2 期不入预告）
        org.json.JSONArray subs = jarr(places.getString(
                "subLedger", "[]"));
        for (int i = 0; i < subs.length(); i++) {
            org.json.JSONObject s = subs.optJSONObject(i);
            if (s == null || s.optInt("periods", 0) < 2) {
                continue;
            }
            long next = s.optLong("nextTs", 0);
            if (next <= 0) {
                continue;
            }
            long days = (long) Math.ceil(
                    (next - now) / 86400000.0);
            if (days < 1 || days > 3) {
                continue;
            }
            String rk = s.optString("obj") + "@" + next;
            if (rk.equals(places.getString("subRemindedKey",
                    ""))) {
                continue;
            }
            String mat = "「" + s.optString("obj")
                    + "」的订阅将在 " + dayLabel(next)
                    + " 续费扣款 " + s.optString("amount")
                    + "（金额照扣费通知原文，周期约 "
                    + s.optInt("intervalDays", 0) + " 天）。";
            boolean sent = sendScenePrep(ctx, places, "subs",
                    mat, "sub-ledger",
                    "obj=" + s.optString("obj") + " days="
                            + days + " periods="
                            + s.optInt("periods", 0));
            if (sent) {
                places.edit().putString("subRemindedKey", rk)
                        .apply();
            }
            return sent;
        }
        return false;
    }

    // ---------- 场景：退货期（Kai 自加在第二桌口径内） ----------

    private static boolean scReturns(Context ctx,
            SharedPreferences places) {
        long now = System.currentTimeMillis();
        org.json.JSONArray arr = jarr(places.getString(
                "returnLedger", "[]"));
        for (int i = 0; i < arr.length(); i++) {
            org.json.JSONObject r = arr.optJSONObject(i);
            if (r == null || r.optBoolean("acted")) {
                continue;
            }
            long dl = r.optLong("deadline", 0);
            if (dl <= 0) {
                continue;
            }
            long days = (long) Math.ceil(
                    (dl - now) / 86400000.0);
            if (days != 1) {
                continue;
            }
            String rk = r.optString("key") + "@" + dl;
            if (rk.equals(places.getString(
                    "returnRemindedKey", ""))) {
                continue;
            }
            String mat = "他有个订单的退货/售后期快到了："
                    + r.optString("label") + "，期限是 "
                    + dayLabel(dl)
                    + "（照订单通知原文），还没见他退货或"
                    + "确认收货。";
            boolean sent = sendScenePrep(ctx, places,
                    "returns", mat, "return-ledger",
                    "deadline=" + dayLabel(dl));
            if (sent) {
                places.edit().putString("returnRemindedKey",
                        rk).apply();
            }
            return sent;
        }
        return false;
    }

    // ---------- 场景：回家路上 ----------

    private static boolean scCommute(Context ctx,
            SharedPreferences places) {
        long now = System.currentTimeMillis();
        String today = dateOfMs(now);
        if (!today.equals(places.getString(
                "workVisitedDate", ""))
                || places.getInt("workState", 0) != 0
                || places.getInt("commuteLeg", 0) != 2
                || places.getInt("homeState", 0) != 0) {
            return false;
        }
        if (today.equals(places.getString(
                "sceneCommuteDate", ""))) {
            return false;
        }
        long legAt = places.getLong("commuteLegAt", 0);
        if (legAt <= 0 || now - legAt < 5L * 60000L) {
            return false;
        }
        StringBuilder mat = new StringBuilder(
                "他已经下班在回家路上了。");
        String todo = firstPendingText(ctx);
        if (!todo.isEmpty()) {
            mat.append("今天没了结的一件事：").append(todo)
                    .append("。");
        }
        String tmr = tomorrowFirstEvent(ctx);
        if (!tmr.isEmpty()) {
            mat.append("明天最早的安排：").append(tmr)
                    .append("。");
        }
        String[] tr = null;
        try {
            tr = workTraffic(ctx, places);
        } catch (Throwable ignored) {
        }
        if (tr != null && "1".equals(tr[1])
                && !tr[0].isEmpty()) {
            mat.append(tr[0]).append("。");
        }
        int wh = places.getInt("commuteHomeUsualMin", -1);
        if (wh > 0) {
            mat.append("平常回家路上约 ").append(wh)
                    .append(" 分钟。");
        }
        boolean sent = sendScenePrep(ctx, places, "commute",
                mat.toString(), "todo/schedule/traffic",
                "leg=home todo=" + !todo.isEmpty()
                        + " tmr=" + !tmr.isEmpty());
        if (sent) {
            places.edit().putString("sceneCommuteDate",
                    today).apply();
        }
        return sent;
    }

    private static String firstPendingText(Context ctx) {
        try {
            org.json.JSONObject mem = AiMemory.load(ctx);
            org.json.JSONArray arr =
                    mem.optJSONArray("pending");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    org.json.JSONObject e =
                            arr.optJSONObject(i);
                    if (e != null) {
                        String t = e.optString("text", "")
                                .trim();
                        if (!t.isEmpty()) {
                            return t;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    // ---------- 场景：节日人情 ----------

    private static final String[] FEST_IDS = {
            "spring", "laba", "yuanxiao", "qingming",
            "duanwu", "qixi", "zhongqiu", "chongyang",
            "newyear", "labour", "children", "national",
            "christmas"};

    private static boolean scFestival(Context ctx,
            SharedPreferences places) {
        long now = System.currentTimeMillis();
        int nowMin = minutesOfDayMs(now);
        if (nowMin < 420 || nowMin > 630) {
            return false;
        }
        String today = dateOfMs(now);
        if (today.equals(places.getString(
                "sceneFestivalDate", ""))) {
            return false;
        }
        String festName = "";
        try {
            FestSkin.Skin s = FestSkin.current();
            if (s != null) {
                for (String id : FEST_IDS) {
                    if (id.equals(s.id)) {
                        festName = s.name;
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        String birthday = "";
        org.json.JSONArray evs = queryInstances(ctx,
                dayStartMs(now), dayStartMs(now) + 86400000L);
        for (int i = 0; i < evs.length(); i++) {
            String t = evs.optJSONObject(i) == null
                    ? ""
                    : evs.optJSONObject(i).optString("title",
                            "");
            if (t.contains("生日")) {
                birthday = t;
                break;
            }
        }
        if (festName.isEmpty() && birthday.isEmpty()) {
            return false;
        }
        String people = topPeopleNames(places, 3);
        String mat = "今天是"
                + (!festName.isEmpty() ? festName : birthday)
                + "。"
                + (people.isEmpty()
                        ? "可以给常联系的人发句问候。"
                        : "常联系的人里可以问候： " + people
                                + "。只提醒他问候，不替他发。");
        boolean sent = sendScenePrep(ctx, places, "festival",
                mat, "festival/people",
                "fest=" + festName + " birthday="
                        + !birthday.isEmpty());
        if (sent) {
            places.edit().putString("sceneFestivalDate",
                    today).apply();
        }
        return sent;
    }

    private static String topPeopleNames(
            SharedPreferences places, int n) {
        try {
            org.json.JSONArray arr = jarr(places.getString(
                    "peopleLedger", "[]"));
            java.util.List<org.json.JSONObject> list =
                    new java.util.ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o =
                        arr.optJSONObject(i);
                if (o != null) {
                    list.add(o);
                }
            }
            java.util.Collections.sort(list,
                    new java.util.Comparator<
                            org.json.JSONObject>() {
                        @Override
                        public int compare(
                                org.json.JSONObject a,
                                org.json.JSONObject b) {
                            return b.optInt("count", 0)
                                    - a.optInt("count", 0);
                        }
                    });
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(n, list.size());
                    i++) {
                if (i > 0) {
                    sb.append("、");
                }
                sb.append(list.get(i).optString("name"));
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    static long dayStartMs(long ms) {
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        c.setTimeInMillis(ms);
        c.set(java.util.Calendar.HOUR_OF_DAY, 0);
        c.set(java.util.Calendar.MINUTE, 0);
        c.set(java.util.Calendar.SECOND, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    // ---------- 场景：睡前 ----------

    private static boolean scBedtime(Context ctx,
            SharedPreferences places) {
        long now = System.currentTimeMillis();
        String today = dateOfMs(now);
        if (places.getInt("homeState", 0) != 1) {
            return false;
        }
        if (today.equals(places.getString("sceneBedDate",
                ""))) {
            return false;
        }
        int nowMin = minutesOfDayMs(now);
        // v1262: 生效睡点（手动/已学到/暂设 21:30）；
        // 窗口 [睡点-60, 睡点+30]、一天一次口径不变。
        int bed = effectiveBedtimeMin(ctx, places);
        int src = bedtimeSource(ctx, places);
        int b = bed % 1440;
        int w0 = b - 60;
        int w1 = b + 30;
        int nm = nowMin;
        if (w0 < 0 && nm >= 720) {
            nm -= 1440;
        }
        if (nm < w0 || nm > w1) {
            return false;
        }
        String[] twx = tomorrowWx(ctx, places);
        String tmr = tomorrowFirstEvent(ctx);
        // v1262: 暂设睡点且没内容可说（没明天天气、
        // 没明天第一件事）才跳过——与旧「没学到且没
        // 事」同口径；手动/已学到的睡点照常提。
        if (src == 0 && twx[0].isEmpty() && tmr.isEmpty()) {
            FileLog.i("Xinyu skip trigger=scene"
                    + " scene=bedtime why=no-matter"
                    + " (bedtime temp, nothing to say)");
            places.edit().putString("sceneBedDate", today)
                    .apply();
            return false;
        }
        // v1262: 睡前提醒那句里带上生效的睡点时间。
        StringBuilder mat = new StringBuilder("夜里了，他平常 "
                + hhmm(b) + " 睡，");
        if (!twx[0].isEmpty()) {
            mat.append(twx[0]).append("。");
        }
        if (!tmr.isEmpty()) {
            mat.append("明天第一件事：").append(tmr)
                    .append("。");
        }
        boolean sent = sendScenePrep(ctx, places, "bedtime",
                mat.toString(), "weather/schedule",
                "bedSrc=" + bedtimeSourceName(ctx, places)
                        + " wxChange=" + twx[1]);
        if (sent) {
            places.edit().putString("sceneBedDate", today)
                    .apply();
        }
        return sent;
    }

    /** v1149: 今/明日尺度数据（链主源一趟）：返回
     * {今码, 今高, 今降水概率%, 明码, 明高, 明低,
     * 明降水概率%}；概率无数据给 -1（高德按日无
     * 此项）。selfuse 走彩云 daily、release 走高
     * 德 casts；全失回 null。 */
    static double[] fetchDailyPair(
            Context ctx, double lat, double lon) {
        // v1156: 数据走主设备——今/明日段补进委托
        // 面（此前只共钥匙、查询仍在本机跑）：主设
        // 备按它的链现查回带，委托不成回落下面本
        // 机链。改 package-private 供 CfgShare 主
        // 设备侧 serve 直调（isServing 守卫防自委
        // 托）。
        if (!CfgShare.isServing()) {
            double[] via = CfgShare.dailyViaPrimary(
                    ctx, lat, lon);
            if (via != null) {
                return via;
            }
        }
        try {
            if (WX_FLAVOR_SELFUSE.equals(
                    wxFlavor(ctx))) {
                // v1266: 双源对比开着——彩云与和风
                // 各取所长合并（降雨听彩云、温度听
                // 和风）；只成一路用一路 whole；都
                // 不成回 null（与老链同口径，不落
                // 高德）。
                if (WxDualFile.isDualOn(ctx)) {
                    double[] cp = fetchCaiyunDailyPair(
                            ctx, lat, lon);
                    double[] qp = fetchQWeatherDailyPair(
                            ctx, lat, lon);
                    if (cp != null && qp != null) {
                        double[] out = new double[7];
                        out[0] = cp[0];
                        out[1] = qp[1];
                        out[2] = cp[2];
                        out[3] = cp[3];
                        out[4] = qp[4];
                        out[5] = qp[5];
                        out[6] = cp[6];
                        FileLog.i("Weather src=dual "
                                + "why=daily-pair");
                        return out;
                    }
                    if (cp != null) {
                        FileLog.i("Weather src=caiyun "
                                + "why=daily-pair-dual-"
                                + "partial");
                        return cp;
                    }
                    if (qp != null) {
                        FileLog.i("Weather src=qweather "
                                + "why=daily-pair-dual-"
                                + "partial");
                        return qp;
                    }
                    return null;
                }
                return fetchCaiyunDailyPair(ctx, lat,
                        lon);
            }
            // v1266: 发布版——和风 3d 优先、高德
            // casts 兜底。
            double[] qp = fetchQWeatherDailyPair(
                    ctx, lat, lon);
            if (qp != null) {
                return qp;
            }
            String key = amapKey(ctx);
            if (key == null || key.isEmpty()) {
                return null;
            }
            String adcode = amapAdcode(ctx, key, lat,
                    lon);
            if (adcode == null) {
                return null;
            }
            org.json.JSONArray casts =
                    amapForecastCasts(ctx, key, adcode);
            if (casts == null || casts.length() < 2
                    || casts.optJSONObject(0) == null
                    || casts.optJSONObject(1) == null) {
                return null;
            }
            JSONObject c0 = casts.optJSONObject(0);
            JSONObject c1 = casts.optJSONObject(1);
            double[] out = new double[7];
            out[0] = amapWxCode(c0.optString(
                    "dayweather", ""));
            out[1] = c0.optDouble("daytemp",
                    Double.NaN);
            out[2] = -1;
            out[3] = amapWxCode(c1.optString(
                    "dayweather", ""));
            out[4] = c1.optDouble("daytemp",
                    Double.NaN);
            out[5] = c1.optDouble("nighttemp",
                    Double.NaN);
            out[6] = -1;
            if (Double.isNaN(out[1])
                    || Double.isNaN(out[4])
                    || Double.isNaN(out[5])) {
                return null;
            }
            FileLog.i("Weather src=amap why=daily-pair");
            return out;
        } catch (Throwable t) {
            FileLog.i("Weather daily-pair fail "
                    + t.getClass().getSimpleName());
            return null;
        }
    }

    /** v1266: 彩云按日对（今/明两天）——原
     * fetchDailyPair 自用分支的本体，原样抽出
     * 供双源合并复用；失败回 null。 */
    static double[] fetchCaiyunDailyPair(
            Context ctx, double lat, double lon) {
        try {
            String key = caiyunKey(ctx);
            if (key.isEmpty()) {
                return null;
            }
            JSONObject root = new JSONObject(
                    get(caiyunUrl(key, lat, lon)));
            if (root.has("status")
                    && !"ok".equals(root.optString(
                            "status", ""))) {
                return null;
            }
            JSONObject result =
                    root.optJSONObject("result");
            JSONObject daily = result == null
                    ? null
                    : result.optJSONObject(
                            "daily");
            if (daily == null) {
                return null;
            }
            org.json.JSONArray temps = daily
                    .optJSONArray("temperature");
            org.json.JSONArray skys = daily
                    .optJSONArray("skycon");
            org.json.JSONArray precs = daily
                    .optJSONArray("precipitation");
            if (temps == null || temps.length() < 2
                    || skys == null
                    || skys.length() < 2) {
                return null;
            }
            double[] out = new double[7];
            JSONObject t0 = temps.optJSONObject(0);
            JSONObject t1 = temps.optJSONObject(1);
            JSONObject s1 = skys.optJSONObject(1);
            if (t0 == null || t1 == null
                    || s1 == null) {
                return null;
            }
            out[0] = skyconCode(skys
                    .optJSONObject(0) == null ? ""
                    : skys.optJSONObject(0)
                            .optString("value",
                                    ""));
            out[1] = t0.optDouble("max",
                    Double.NaN);
            out[2] = dailyProb(precs, 0);
            out[3] = skyconCode(s1.optString(
                    "value", ""));
            out[4] = t1.optDouble("max",
                    Double.NaN);
            out[5] = t1.optDouble("min",
                    Double.NaN);
            out[6] = dailyProb(precs, 1);
            if (Double.isNaN(out[1])
                    || Double.isNaN(out[4])
                    || Double.isNaN(out[5])) {
                return null;
            }
            FileLog.i("Weather src=caiyun "
                    + "why=daily-pair");
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1149: 彩云 daily.precipitation[i] 的概率
     * （0–1）→ 百分数；缺失给 -1。 */
    private static double dailyProb(
            org.json.JSONArray precs, int i) {
        if (precs == null || precs.length() <= i) {
            return -1;
        }
        JSONObject p = precs.optJSONObject(i);
        if (p == null) {
            return -1;
        }
        double pv = p.optDouble("probability", -1);
        return pv < 0 ? -1 : pv * 100.0;
    }

    /** 明日天气（v1149: 改吃链主源日尺度——彩云
     * daily / 高德 casts，见 fetchDailyPair；6 小
     * 时缓存）：{文案, 是否显著变化 1/0}。 */
    private static String[] tomorrowWx(Context ctx,
            SharedPreferences places) {
        try {
            long now = System.currentTimeMillis();
            if (now - places.getLong("sceneWxTmrwAt", 0)
                    < 6L * 3600000L) {
                return new String[]{
                        places.getString("sceneWxTmrwText",
                                ""),
                        places.getString("sceneWxTmrwChange",
                                "0")};
            }
            String text = "";
            String change = "0";
            // v1262: 街道级——GPS 优先精确定位（拿不
            // 到回落上次好坐标），预报句里带街名。
            double[] ll = streetLatLon(ctx);
            if (ll != null) {
                double[] d = fetchDailyPair(ctx, ll[0],
                        ll[1]);
                if (d != null) {
                    int c1 = (int) d[3];
                    double hi1 = d[4];
                    double lo1 = d[5];
                    double pp1 = d[6] < 0 ? 0 : d[6];
                    double hi0 = d[1];
                    double pp0 = d[2] < 0 ? 0 : d[2];
                    String place = streetPlaceLabel(ctx,
                            ll[0], ll[1]);
                    text = "明天" + place + condText(c1)
                            + "，" + Math.round(lo1)
                            + "~" + Math.round(hi1)
                            + "°C"
                            + (pp1 >= 40
                                    ? "，降雨概率 "
                                            + Math.round(pp1)
                                            + "%"
                                    : "");
                    if ((pp1 >= 50 && pp0 < 50)
                            || Math.abs(hi1 - hi0)
                                    >= 8) {
                        change = "1";
                    }
                }
            }
            places.edit()
                    .putLong("sceneWxTmrwAt", now)
                    .putString("sceneWxTmrwText", text)
                    .putString("sceneWxTmrwChange", change)
                    .apply();
            return new String[]{text, change};
        } catch (Throwable t) {
            return new String[]{"", "0"};
        }
    }

    // v1262: 改包可见——NS 的天气预报组装也要读明
    // 天第一件事（与睡前提醒同源）。
    static String tomorrowFirstEvent(Context ctx) {
        try {
            long start = dayStartMs(
                    System.currentTimeMillis()) + 86400000L;
            org.json.JSONArray evs = queryInstances(ctx,
                    start, start + 86400000L);
            if (evs.length() > 0) {
                org.json.JSONObject e =
                        evs.optJSONObject(0);
                return hhmm(minutesOfDayMs(
                        e.optLong("begin"))) + " "
                        + e.optString("title");
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    // ---------- 场景：熬夜 ----------

    private static boolean scStayUp(Context ctx,
            SharedPreferences places) {
        // v1262: 熬夜提醒按生效睡点走（手动/已学到/
        // 暂设 21:30，不再没学到就停）。
        int bed = effectiveBedtimeMin(ctx, places);
        long now = System.currentTimeMillis();
        int nowMin = minutesOfDayMs(now);
        int b = bed % 1440;
        int nm = nowMin;
        if (b >= 720 && nm < 720) {
            nm += 1440;
        }
        int bb = b >= 720 ? b : b + 1440;
        if (nm <= bb + 30) {
            return false;
        }
        String night = dateOfMs(now - (nowMin < 720
                ? 86400000L : 0));
        if (night.equals(places.getString(
                "sceneStayUpDate", ""))) {
            return false;
        }
        android.os.PowerManager pm =
                (android.os.PowerManager) ctx.getSystemService(
                        Context.POWER_SERVICE);
        if (pm == null || !pm.isInteractive()) {
            return false;
        }
        String mat = "已经过了他平常睡的点了（通常 "
                + hhmm(b) + "），他还亮着屏幕在用手机。";
        boolean sent = sendScenePrep(ctx, places, "stayup",
                mat, "routine",
                "bed=" + hhmm(b) + " now=" + hhmm(nowMin));
        if (sent) {
            places.edit().putString("sceneStayUpDate", night)
                    .apply();
        }
        return sent;
    }

    // ---------- 场景：附近玩乐推荐 ----------

    private static boolean scLeisure(Context ctx,
            SharedPreferences places) {
        long now = System.currentTimeMillis();
        String today = dateOfMs(now);
        if (today.equals(places.getString(
                "sceneLeisureDate", ""))) {
            return false;
        }
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        String wk = c.get(java.util.Calendar.YEAR) + "w"
                + c.get(java.util.Calendar.WEEK_OF_YEAR);
        if (wk.equals(places.getString("leisureWeek", ""))
                && places.getInt("leisureWeekCount", 0)
                        >= 2) {
            return false;
        }
        int dow = c.get(java.util.Calendar.DAY_OF_WEEK);
        int nowMin = minutesOfDayMs(now);
        boolean weekend = dow == java.util.Calendar.SATURDAY
                || dow == java.util.Calendar.SUNDAY;
        double[] anchor = null;
        String mode = "";
        if (weekend && nowMin >= 480 && nowMin <= 690
                && places.getInt("homeState", 0) == 1) {
            anchor = parsePlaceKeyStr(places.getString("homeKey",
                    ""));
            mode = "weekend-home";
        } else if (!weekend
                && today.equals(places.getString(
                        "mealOutDate", ""))
                && places.getInt("workState", 0) == 1) {
            long ret = places.getLong("mealLunchReturnAt",
                    0);
            if (ret > 0 && now - ret < 75L * 60000L) {
                anchor = parsePlaceKeyStr(places.getString(
                        "workKey", ""));
                mode = "after-lunch";
            }
        } else if (!weekend && nowMin >= 1050
                && nowMin <= 1260
                && places.getInt("homeState", 0) == 1
                && today.equals(places.getString(
                        "workVisitedDate", ""))) {
            anchor = parsePlaceKeyStr(places.getString("homeKey",
                    ""));
            mode = "evening-home";
        }
        if (anchor == null || mode.isEmpty()) {
            return false;
        }
        String[] poi = poiAround(ctx, places, "fun" + mode,
                anchor, "110000|080000");
        if (poi[0].isEmpty()) {
            FileLog.i("Xinyu skip trigger=scene"
                    + " scene=leisure why=poi-" + poi[1]
                    + " mode=" + mode);
            places.edit().putString("sceneLeisureDate",
                    today).apply();
            return false;
        }
        String mat = "这会儿他有空闲。" + poi[0];
        boolean sent = sendScenePrep(ctx, places, "leisure",
                mat, "poi/fun",
                "mode=" + mode + " poi=ok cat=fun");
        if (sent) {
            SharedPreferences.Editor ed = places.edit();
            ed.putString("sceneLeisureDate", today);
            if (!wk.equals(places.getString("leisureWeek",
                    ""))) {
                ed.putString("leisureWeek", wk);
                ed.putInt("leisureWeekCount", 1);
            } else {
                ed.putInt("leisureWeekCount",
                        places.getInt("leisureWeekCount", 0)
                                + 1);
            }
            ed.apply();
        }
        return sent;
    }

    // ---------- 低优先组：补货/关注降价/久未联系/未接回电/追更/睡眠趋势 ----------

    private static boolean scLowPriority(Context ctx,
            SharedPreferences places) {
        long now = System.currentTimeMillis();
        String today = dateOfMs(now);
        // 补货（购物习惯台账：≥3 次购买、≥2 个间隔）
        org.json.JSONArray shops = jarr(places.getString(
                "shopLedger", "[]"));
        for (int i = 0; i < shops.length(); i++) {
            org.json.JSONObject s = shops.optJSONObject(i);
            if (s == null || s.optInt("intervals", 0) < 2) {
                continue;
            }
            long last = s.optLong("lastTs", 0);
            int iv = s.optInt("intervalDays", 0);
            if (last <= 0 || iv <= 0) {
                continue;
            }
            long daysSince = (now - last) / 86400000L;
            if (daysSince < iv - 2 || daysSince > iv + 3) {
                continue;
            }
            String rk = s.optString("key") + "@" + last;
            if (rk.equals(places.getString(
                    "restockRemindedKey", ""))) {
                continue;
            }
            String mat = "「" + s.optString("label")
                    + "」他差不多 " + iv + " 天买一次，上次是 "
                    + dayLabel(last) + "，快到补货的点了。";
            boolean sent = sendScenePrep(ctx, places,
                    "restock", mat, "shop-ledger",
                    "interval=" + iv + "d daysSince="
                            + daysSince);
            if (sent) {
                places.edit().putString("restockRemindedKey",
                        rk).apply();
            }
            return sent;
        }
        // 关注商品降价（显著才提：跌破历史低价/累计
        // 降幅 ≥15%，价格照通知原文）
        org.json.JSONArray watch = jarr(places.getString(
                "watchLedger", "[]"));
        for (int i = 0; i < watch.length(); i++) {
            org.json.JSONObject w = watch.optJSONObject(i);
            if (w == null) {
                continue;
            }
            long dropTs = w.optLong("lastDropTs", 0);
            if (dropTs <= 0 || now - dropTs > 36L * 3600000L
                    || w.optLong("remindedTs", 0) >= dropTs) {
                continue;
            }
            boolean broke = w.optBoolean("brokeLow");
            double cum = w.optDouble("cumDropPct", 0);
            if (!broke && cum < 15) {
                FileLog.i("Xinyu skip trigger=scene"
                        + " scene=watch why=watch-small drop"
                        + "Pct=" + String.format(
                                java.util.Locale.US, "%.1f",
                                cum));
                continue;
            }
            String mat = "他关注的「" + w.optString("name")
                    + "」（" + w.optString("platform")
                    + "）又降价了：现在 " + w.optString(
                            "lastPriceText")
                    + "，已经是第 " + w.optInt("drops", 0)
                    + " 次降价，累计降了约 "
                    + String.format(java.util.Locale.US,
                            "%.0f", cum)
                    + "%（价格照通知原文）。";
            boolean sent = sendScenePrep(ctx, places, "watch",
                    mat, "watch-ledger",
                    "watch=" + (broke ? "broke-low"
                            : "cum-drop"));
            if (sent) {
                try {
                    w.put("remindedTs", dropTs);
                } catch (Throwable ignored) {
                }
                places.edit().putString("watchLedger",
                        watch.toString()).apply();
            }
            return sent;
        }
        // 重要的人久没联系（只用频次，不下关系结论）
        org.json.JSONArray people = jarr(places.getString(
                "peopleLedger", "[]"));
        org.json.JSONObject best = null;
        double bestRatio = 0;
        for (int i = 0; i < people.length(); i++) {
            org.json.JSONObject p = people.optJSONObject(i);
            if (p == null || p.optInt("count", 0) < 5) {
                continue;
            }
            double gapH = p.optDouble("medianGapH", 0);
            long last = p.optLong("lastTs", 0);
            if (gapH <= 0 || last <= 0) {
                continue;
            }
            double silenceH = (now - last) / 3600000.0;
            double ratio = silenceH / gapH;
            if (ratio > 2 && silenceH > 72
                    && ratio > bestRatio) {
                String rk = places.getString(
                        "peopleReminded_" + p.optString(
                                "name"), "");
                if (today.equals(rk)) {
                    continue;
                }
                best = p;
                bestRatio = ratio;
            }
        }
        if (best != null) {
            long days = (now - best.optLong("lastTs", 0))
                    / 86400000L;
            String mat = "「" + best.optString("name")
                    + "」有阵子没消息了：上次是 "
                    + dayLabel(best.optLong("lastTs", 0))
                    + "，隔了 " + days
                    + " 天（平常约 "
                    + Math.round(best.optDouble("medianGapH",
                            0))
                    + " 小时就有一回往来）。";
            boolean sent = sendScenePrep(ctx, places,
                    "people", mat, "people-ledger",
                    "silenceDays=" + days + " ratio="
                            + String.format(
                                    java.util.Locale.US, "%.1f",
                                    bestRatio));
            if (sent) {
                places.edit().putString("peopleReminded_"
                        + best.optString("name"), today)
                        .apply();
            }
            return sent;
        }
        // 未接重要来电回电（Kai 自加）：常联系人基线
        // 内的未接来电、未见回拨，闲时轻提
        org.json.JSONArray missed = jarr(places.getString(
                "missedLedger", "[]"));
        for (int i = 0; i < missed.length(); i++) {
            org.json.JSONObject m = missed.optJSONObject(i);
            if (m == null || m.optBoolean("returned")
                    || m.optBoolean("reminded")) {
                continue;
            }
            long ts = m.optLong("ts", 0);
            if (ts <= 0 || now - ts > 24L * 3600000L) {
                continue;
            }
            String who = m.optString("name", "");
            boolean baseline = who.length() > 0
                    && !who.matches("\\d+");
            int sameDay = m.optInt("count", 1);
            if (!baseline && sameDay < 2) {
                FileLog.i("Xinyu skip trigger=idle"
                        + " scene=callback why=missed-call"
                        + "=not-baseline");
                try {
                    m.put("reminded", true);
                } catch (Throwable ignored) {
                }
                places.edit().putString("missedLedger",
                        missed.toString()).apply();
                continue;
            }
            String mat = "「" + (baseline ? who
                    : m.optString("number"))
                    + "」之前来过电话没接到（"
                    + dayLabel(ts) + " "
                    + hhmm(minutesOfDayMs(ts)) + "，共 "
                    + sameDay + " 次），还没见他回过去。";
            boolean sent = sendScenePrep(ctx, places,
                    "callback", mat, "call-ledger",
                    "missed-call=" + (baseline ? "baseline"
                            : "repeat") + " count=" + sameDay);
            if (sent) {
                try {
                    m.put("reminded", true);
                } catch (Throwable ignored) {
                }
                places.edit().putString("missedLedger",
                        missed.toString()).apply();
            }
            return sent;
        }
        // 追更与新歌（台账里的新鲜信号 <48h）
        org.json.JSONArray sigs = jarr(places.getString(
                "followSignals", "[]"));
        for (int i = sigs.length() - 1; i >= 0; i--) {
            org.json.JSONObject s = sigs.optJSONObject(i);
            if (s == null || s.optBoolean("used")) {
                continue;
            }
            long ts = s.optLong("ts", 0);
            if (ts <= 0 || now - ts > 48L * 3600000L) {
                continue;
            }
            boolean sent = sendScenePrep(ctx, places,
                    "follow", s.optString("text"),
                    "follow-signal",
                    "follow=" + s.optString("kind"));
            if (sent) {
                try {
                    s.put("used", true);
                } catch (Throwable ignored) {
                }
                places.edit().putString("followSignals",
                        sigs.toString()).apply();
            }
            return sent;
        }
        // 睡眠趋势（周末闲时，本周中位睡点较上周晚移
        // ≥40 分钟才提，只陈述趋势）
        java.util.Calendar c =
                java.util.Calendar.getInstance();
        int dow = c.get(java.util.Calendar.DAY_OF_WEEK);
        if (dow == java.util.Calendar.SATURDAY
                || dow == java.util.Calendar.SUNDAY) {
            String wk = c.get(java.util.Calendar.YEAR)
                    + "w" + c.get(
                            java.util.Calendar.WEEK_OF_YEAR);
            if (!wk.equals(places.getString(
                    "sleepTrendWeek", ""))) {
                int[] med = sleepWeekMedians(places);
                if (med != null && med[0] - med[1] >= 40) {
                    String mat = "这周他睡得比上周晚了些："
                            + "通常睡点从 " + hhmm(med[1])
                            + " 挪到了 " + hhmm(med[0])
                            + "（按周对比的作息台账，只说"
                            + "趋势）。";
                    boolean sent = sendScenePrep(ctx, places,
                            "sleep", mat, "sleep-ledger",
                            "shiftMin=" + (med[0] - med[1]));
                    if (sent) {
                        places.edit().putString(
                                "sleepTrendWeek", wk).apply();
                    }
                    return sent;
                }
            }
        }
        return false;
    }

    /** 傍晚巡检（原主动提醒 18:30 定时件的合并
     * 落点）：晚间评估窗内由 sceneTick 调用，条件
     * 全在 butlerCheck 里（有没了结的事+预算+每日
     * 一次），窗口外/无事即沉默。 */
    private static void patrolEval(Context ctx,
            SharedPreferences places) {
        int nowMin = minutesOfDayMs(
                System.currentTimeMillis());
        if (nowMin < 1020 || nowMin > 1290) {
            return;
        }
        new MorningReceiver().butlerCheck(ctx);
    }

    // ---------- 闲话挑时（trigger=idle） ----------

    /** 没由头的闲话：不再有随机计时器——只在本评估
     * 步点上按学到的节奏判断「此刻像不像他会看一
     * 眼的闲时」：在学到的活跃跨度内、亮屏中、距上
     * 次开口够久、该小时没被反复划掉过、闲话类反馈
     * 没被学到静默、非出行日（出行日闲话让路）。
     * 成立才敲 ACTION_TODAY_LINE_ASK 走既有心语生
     * 成链；不成立逐项 skip 分因（节流打行防刷屏：
     * 同因同小时只记一行）。 */
    private static void idleEval(Context ctx,
            SharedPreferences places) {
        long now = System.currentTimeMillis();
        String today = dateOfMs(now);
        if (!xinyuGate(ctx)) {
            return;
        }
        if (today.equals(places.getString("travelDate",
                ""))) {
            idleSkipLog(places, "travel-mode");
            return;
        }
        // v1207: 次数/冷却取消，安静时段 + 题材静默照常。
        if (XinyuEnh.inQuietHours(ctx)) {
            idleSkipLog(places, "quiet-hours");
            return;
        }
        if (XinyuEnh.isTopicSilent(ctx,
                XinyuEnh.topicOf("idle"))) {
            idleSkipLog(places, "topic-silent");
            return;
        }
        int score = xinyuKindScore(places, "idle");
        if (score <= -4) {
            idleSkipLog(places, "learned-quiet");
            return;
        }
        android.os.PowerManager pm =
                (android.os.PowerManager) ctx.getSystemService(
                        Context.POWER_SERVICE);
        if (pm == null || !pm.isInteractive()) {
            idleSkipLog(places, "screen-off");
            return;
        }
        int h = hourOfMs(now);
        int[] span = learnedActiveSpan(places);
        int lo = span != null ? span[0] : 8;
        int hi = span != null ? span[1] : 22;
        if (h < lo || h > hi) {
            idleSkipLog(places, "outside-active-span");
            return;
        }
        try {
            org.json.JSONObject hours =
                    new org.json.JSONObject(places.getString(
                            "xinyuFbIdleHours", "{}"));
            if (hours.optInt(String.valueOf(h), 0) >= 2) {
                idleSkipLog(places, "learned-quiet-hour");
                return;
            }
        } catch (Throwable ignored) {
        }
        places.edit().putLong("xinyuLastAskAt", now).apply();
        ctx.sendBroadcast(new Intent(ACTION_TODAY_LINE_ASK));
        FileLog.i("Xinyu ask trigger=idle basis hour=" + h
                + " span=" + lo + "-" + hi
                + (span != null
                        ? " samples=" + span[2] : " span=fallback")
                + " score=" + score);
    }

    private static void idleSkipLog(
            SharedPreferences places, String why) {
        try {
            String key = why + "@" + hourOfMs(
                    System.currentTimeMillis());
            if (key.equals(places.getString("idleSkipKey",
                    ""))) {
                return;
            }
            places.edit().putString("idleSkipKey", key)
                    .apply();
            FileLog.i("Xinyu skip trigger=idle why=" + why);
        } catch (Throwable ignored) {
        }
    }

    // ---------- 场景：所在地天气 ----------

    /** 抵达家/公司之外的新停留点（停留 ≥20 分钟、
     * 离家与公司都 >3km）→ 查当地天气（复用既有
     * Open-Meteo 查询机制、只换坐标参数）：与家里
     * 明显不同（温差 ≥6°/这边要下雨家里不下）或当
     * 地接下来几小时有变天（转雨/大风）才值得说；
     * 同地点同日至多一次，按地名缓存。 */
    private static boolean scLocalWx(Context ctx,
            SharedPreferences places) {
        long now = System.currentTimeMillis();
        android.location.Location fix =
                bestLastKnownFix(ctx);
        if (fix == null || now - fix.getTime()
                > 30L * 60000L) {
            return false;
        }
        double lat = fix.getLatitude();
        double lon = fix.getLongitude();
        // 停留点跟踪：移动 >500m 视为换点重计。
        double sLat = places.getFloat("stayLat", 0);
        double sLon = places.getFloat("stayLon", 0);
        long sSince = places.getLong("staySince", 0);
        boolean moved = true;
        if (sLat != 0 || sLon != 0) {
            float[] rr = new float[1];
            android.location.Location.distanceBetween(lat,
                    lon, sLat, sLon, rr);
            moved = rr[0] > 500f;
        }
        if (moved) {
            places.edit()
                    .putFloat("stayLat", (float) lat)
                    .putFloat("stayLon", (float) lon)
                    .putLong("staySince", now).apply();
            return false;
        }
        if (now - sSince < 20L * 60000L) {
            return false;
        }
        double[] home = parsePlaceKeyStr(places.getString(
                "homeKey", ""));
        double[] work = parsePlaceKeyStr(places.getString(
                "workKey", ""));
        if (home != null && distM(lat, lon, home) < 3000) {
            return false;
        }
        if (work != null && distM(lat, lon, work) < 3000) {
            return false;
        }
        String place = geocodeLabel(ctx, lat, lon);
        if (place == null || place.isEmpty()) {
            place = "当前位置";
        }
        String today = dateOfMs(now);
        String cacheKey = place + "@" + today;
        if (cacheKey.equals(places.getString(
                "localWxFiredKey", ""))) {
            return false;
        }
        // 当地今日 + 未来几小时（v1149: 逐小时改吃
        // SevereWx 的链——selfuse 彩云、兜底/release
        // Open-Meteo，与恶劣天气同源同缓存；判据由
        // 「降水概率 ≥50%」换成链内 Hour 的实测口
        // 径：任一小时降水 ≥1.0mm 或阵风 ≥50km/h）。
        String localText = "";
        boolean localRain = false;
        double localTmax = Double.NaN;
        try {
            String[] w = new MorningReceiver()
                    .fetchByLatLon(ctx, lat, lon);
            if (w != null && w.length >= 7) {
                localText = w[0] + "，" + w[1] + "~"
                        + w[2] + "°C";
                localTmax = Double.parseDouble(w[2]);
            }
            SevereWx.Loc sloc = new SevereWx.Loc();
            sloc.lat = lat;
            sloc.lon = lon;
            sloc.src = "localwx";
            sloc.name = place;
            java.util.List<SevereWx.Hour> hs =
                    SevereWx.fetchHourly(ctx, sloc);
            if (hs != null) {
                long h0 = now / 3600000L * 3600000L;
                for (SevereWx.Hour h : hs) {
                    if (h.t >= h0 && h.t < h0
                            + 6L * 3600000L
                            && (h.precip >= 1.0
                                    || h.gust >= 50)) {
                        localRain = true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (localText.isEmpty()) {
            return false;
        }
        // 家里天气作对照（今日缓存口径）。
        String homeWx = todayWeatherText(ctx, places);
        boolean diff = false;
        String why = "";
        try {
            java.util.regex.Matcher m =
                    java.util.regex.Pattern.compile(
                            "~(-?\\d+)°C").matcher(homeWx);
            if (m.find() && !Double.isNaN(localTmax)) {
                double homeTmax = Double.parseDouble(
                        m.group(1));
                if (Math.abs(localTmax - homeTmax) >= 6) {
                    diff = true;
                    why = "temp-diff";
                }
            }
        } catch (Throwable ignored) {
        }
        if (localRain) {
            diff = true;
            why = why.isEmpty() ? "change-soon" : why;
        }
        if (!diff) {
            FileLog.i("Xinyu skip trigger=scene"
                    + " scene=localwx why=weather-local"
                    + "=nothing-notable place=" + place);
            places.edit().putString("localWxFiredKey",
                    cacheKey).apply();
            return false;
        }
        String mat = "他现在在 " + place
                + "（不在家附近）。当地今天" + localText
                + (homeWx.isEmpty() ? ""
                        : "；家里是" + homeWx)
                + (localRain ? "；接下来几小时当地可能"
                        + "转雨或起大风。" : "。");
        // v1149: 当地分钟级降雨/预警素材（刚以当地
        // 坐标拉过 fetchByLatLon，素材即当地口径；
        // 仍验新鲜度防兜底腿命中时素材为空/旧）。
        if (wxExtraFresh()) {
            if (!lastWxMinutely.isEmpty()
                    && minutelyWorth(lastWxMinutely)) {
                mat += "分钟级降雨：" + lastWxMinutely
                        + "。";
            }
            if (!lastWxAlertText.isEmpty()) {
                mat += "气象预警：" + lastWxAlertText
                        + "。";
            }
        }
        boolean sent = sendScenePrep(ctx, places, "localwx",
                mat, "weather/local",
                "weather-local=" + why + " place=" + place);
        if (sent) {
            places.edit().putString("localWxFiredKey",
                    cacheKey).apply();
        }
        return sent;
    }

    private static float distM(double lat, double lon,
            double[] other) {
        float[] r = new float[1];
        android.location.Location.distanceBetween(lat, lon,
                other[0], other[1], r);
        return r[0];
    }

    // ---------- 吃饭学习 ----------

    /** 饭点样本落账：工作锚点「1 小时内回司」的作废
     * 段（午间窗）与家锚点「傍晚离家又回」的作废段
     * （晚饭窗）——与下班/通勤台账同源。段长 15–
     * 180 分钟、同日同餐去重；通常饭点 = 近 14 天
     * 中位（≥3 个样本才成立，低置信不驱动开口）；
     * 结论漂移 ≥20 分钟记自动纠正。 */
    static void recordMealSegment(Context ctx,
            SharedPreferences places, long startMs,
            long endMs) {
        try {
            if (startMs <= 0 || endMs <= startMs) {
                return;
            }
            long durMin = (endMs - startMs) / 60000L;
            if (durMin < 15 || durMin > 180) {
                return;
            }
            int startMin = minutesOfDayMs(startMs);
            String kind;
            if (startMin >= 630 && startMin <= 870) {
                kind = "lunch";
            } else if (startMin >= 990
                    && startMin <= 1290) {
                kind = "dinner";
            } else {
                return;
            }
            String date = dateOfMs(startMs);
            org.json.JSONArray arr = jarr(places.getString(
                    "mealHistory", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o =
                        arr.optJSONObject(i);
                if (o != null && date.equals(
                        o.optString("d"))
                        && kind.equals(o.optString("k"))) {
                    if ("lunch".equals(kind)) {
                        places.edit().putLong(
                                "mealLunchReturnAt", endMs)
                                .apply();
                    }
                    return;
                }
            }
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("d", date);
            o.put("k", kind);
            o.put("s", startMin);
            arr.put(o);
            long cutoff = System.currentTimeMillis()
                    - 14L * 86400000L;
            org.json.JSONArray kept = new org.json.JSONArray();
            java.util.List<Integer> starts =
                    new java.util.ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject e =
                        arr.optJSONObject(i);
                if (e == null) {
                    continue;
                }
                long dayMs = dayStartMsOf(e.optString("d"));
                if (dayMs > 0
                        && dayMs < cutoff - 86400000L) {
                    continue;
                }
                kept.put(e);
                if (kind.equals(e.optString("k"))) {
                    starts.add(e.optInt("s", 0));
                }
            }
            java.util.Collections.sort(starts);
            int usual = starts.isEmpty() ? -1
                    : starts.get(starts.size() / 2);
            SharedPreferences.Editor ed = places.edit();
            ed.putString("mealHistory", kept.toString());
            if ("lunch".equals(kind)) {
                int old = places.getInt("mealLunchUsualMin",
                        -1);
                ed.putInt("mealLunchUsualMin", usual);
                ed.putInt("mealLunchSamples", starts.size());
                ed.putString("mealOutDate", date);
                ed.putLong("mealLunchReturnAt", endMs);
                if (old >= 0 && usual >= 0
                        && Math.abs(usual - old) >= 20) {
                    xinyuCorrect(places, "routine", "午饭点",
                            hhmm(old), hhmm(usual),
                            "new-evidence-drift");
                }
            } else {
                int old = places.getInt(
                        "mealDinnerUsualMin", -1);
                ed.putInt("mealDinnerUsualMin", usual);
                ed.putInt("mealDinnerSamples",
                        starts.size());
                ed.putString("mealDinnerOutDate", date);
                if (old >= 0 && usual >= 0
                        && Math.abs(usual - old) >= 20) {
                    xinyuCorrect(places, "routine", "晚饭点",
                            hhmm(old), hhmm(usual),
                            "new-evidence-drift");
                }
            }
            ed.apply();
            FileLog.i("Meal segment recorded kind=" + kind
                    + " start=" + hhmm(startMin) + " usual="
                    + (usual >= 0 ? hhmm(usual) : "-")
                    + " samples=" + starts.size());
        } catch (Throwable t) {
            FileLog.i("Meal segment fail " + t);
        }
    }

    // ---------- v1372: 外卖点单时间 ----------
    // v1373: 四个开关 helper 已撤——单独页面整页拿掉，开关不单列：
    // 推不推归场景心语（XinyuCls.SCENE），学时间常开，到点就推，
    // 换着推常开。

    /** v1372: 分钟→分餐。午 10:00–14:00，晚 16:00–
     * 21:00，夜宵 21:00–次日 01:00（21:00 整点归晚餐）。
     * 其它时间不学。 */
    static String foodMealKind(int min) {
        if (min >= 600 && min <= 840) return "lunch";
        if (min >= 960 && min <= 1260) return "dinner";
        if (min > 1260 || min < 60) return "snack";
        return null;
    }

    /** v1372: 中位数（与 recordMealSegment 同口径：
     * 排序后取 size/2）。 */
    static int foodMedian(java.util.List<Integer> v) {
        if (v == null || v.isEmpty()) return -1;
        java.util.Collections.sort(v);
        return v.get(v.size() / 2);
    }

    /** v1372: 历史里某日某餐已有首单没有。 */
    static boolean foodOrderHas(String json, String date,
            String kind) {
        try {
            org.json.JSONArray arr = jarr(json);
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o =
                        arr.optJSONObject(i);
                if (o != null && date.equals(
                        o.optString("d"))
                        && kind.equals(o.optString("k"))) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** v1372: 点单历史加一条（{d,k,m}；同日同餐只留
     * 首单；14 天窗外清掉，与 recordMealSegment 同
     * 口径）。返回新 JSON。 */
    static String foodOrderAddHistory(String json,
            String date, String kind, int min, long nowMs) {
        try {
            org.json.JSONArray arr = jarr(json);
            if (foodOrderHas(json, date, kind)) {
                return arr.toString();
            }
            org.json.JSONObject o =
                    new org.json.JSONObject();
            o.put("d", date);
            o.put("k", kind);
            o.put("m", min);
            arr.put(o);
            long cutoff = nowMs - 14L * 86400000L;
            org.json.JSONArray kept =
                    new org.json.JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject e =
                        arr.optJSONObject(i);
                if (e == null) continue;
                long dayMs = dayStartMsOf(
                        e.optString("d"));
                if (dayMs > 0
                        && dayMs < cutoff - 86400000L) {
                    continue;
                }
                kept.put(e);
            }
            return kept.toString();
        } catch (Throwable t) {
            return json == null ? "[]" : json;
        }
    }

    /** v1372: 从历史里算某餐的中位点与样本数。
     * 返回 {usualMin, samples}。 */
    static int[] foodOrderUsual(String json, String kind) {
        java.util.List<Integer> mins =
                new java.util.ArrayList<>();
        try {
            org.json.JSONArray arr = jarr(json);
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o =
                        arr.optJSONObject(i);
                if (o != null
                        && kind.equals(o.optString("k"))) {
                    mins.add(o.optInt("m", 0));
                }
            }
        } catch (Throwable ignored) {
        }
        return new int[]{foodMedian(mins), mins.size()};
    }

    /** v1373: 到点推的触发分钟——到点就推，触发分钟就是
     * 学到的点（提前 30 分钟档已撤）。 */
    static int foodTriggerMin(int usual) {
        return usual;
    }

    /** v1373: 单侧窗口 [trigger, trigger+span]（午/
     * 夜宵 40 分钟、晚饭 45 分钟）。 */
    static boolean foodInOrderWindow(int nowMin, int usual,
            boolean dinner) {
        if (usual < 0) return false;
        int t = foodTriggerMin(usual);
        return nowMin >= t
                && nowMin <= t + (dinner ? 45 : 40);
    }

    /** v1373: 补货提醒是不是美食类。是返回现在对应的
     * 那一餐（lunch/dinner/snack），不是返回 null。
     * 认两路：推荐渠道是外卖平台（美团外卖／美团／
     * 饿了么），或推荐的店／品名在常点池里。 */
    static String foodRestockMealKind(Context ctx,
            TrigResult r, long now) {
        if (r == null) return null;
        boolean food = false;
        String app = r.recoApp;
        if (RecoCard.PKG_WAIMAI.equals(app)
                || RecoCard.PKG_MEITUAN.equals(app)
                || "me.ele".equals(app)) {
            food = true;
        }
        if (!food) {
            food = foodRestockNameHit(ctx, r.dedupKey)
                    || foodRestockNameHit(ctx, r.recoName);
        }
        if (!food) return null;
        return foodMealKind(minutesOfDayMs(now));
    }

    /** v1373: 品名／店键是不是常点池里的外卖店（任一
     * 方向包含就算——菜名也可能藏在店名里）。 */
    static boolean foodRestockNameHit(Context ctx,
            String key) {
        if (key == null || key.isEmpty()) return false;
        try {
            for (String s : foodOrderShops(ctx)) {
                if (!s.isEmpty()
                        && (key.contains(s)
                                || s.contains(key))) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** v1373: 当前那一餐的推窗开没开——该餐已定点
     * （样本 ≥3）、现在在 [trigger, trigger+40/45]
     * 内、今天这餐还没推过、今天这餐还没点过。
     * 任一不满足都拦下（过点不补）。 */
    static boolean foodMealWindowOpen(Context ctx,
            SharedPreferences places, long now,
            String kind) {
        if (kind == null) return false;
        int nowMin = minutesOfDayMs(now);
        String today = dateOfMs(now);
        int usual;
        int samples;
        boolean dinner;
        String dateKey;
        if ("lunch".equals(kind)) {
            usual = places.getInt("orderLunchUsualMin",
                    -1);
            samples = places.getInt("orderLunchSamples",
                    0);
            dinner = false;
            dateKey = "sceneMealLunchDate";
        } else if ("dinner".equals(kind)) {
            usual = places.getInt("orderDinnerUsualMin",
                    -1);
            samples = places.getInt("orderDinnerSamples",
                    0);
            dinner = true;
            dateKey = "sceneMealDinnerDate";
        } else if ("snack".equals(kind)) {
            usual = places.getInt("orderSnackUsualMin",
                    -1);
            samples = places.getInt("orderSnackSamples",
                    0);
            dinner = false;
            dateKey = "sceneMealSnackDate";
        } else {
            return false;
        }
        if (usual < 0 || samples < 3) return false;
        if (!foodInOrderWindow(nowMin, usual, dinner)) {
            return false;
        }
        if (today.equals(places.getString(dateKey, ""))) {
            return false;
        }
        if ("lunch".equals(kind)) {
            if (orderedTakeoutToday(today, true)) {
                return false;
            }
        } else if ("dinner".equals(kind)) {
            if (orderedTakeoutToday(today, false)) {
                return false;
            }
        } else {
            if (orderedTakeoutSnack(today, now)) {
                return false;
            }
        }
        return true;
    }

    static final String FOOD_ROTATE_PATH =
            SettingsStore.DIR_PUBLIC
                    + "/flymebobo_food_rotate.txt";
    static final int FOOD_ROTATE_MAX = 32;

    /** v1372: 轮换队读盘（每行一家，先推的在前）。 */
    static java.util.List<String> foodRotateRead() {
        java.util.List<String> q =
                new java.util.ArrayList<>();
        try {
            String all = SettingsStore.readTextRobust(
                    FOOD_ROTATE_PATH);
            if (all == null) return q;
            for (String line : all.split("\n")) {
                String s = line.trim();
                if (!s.isEmpty() && !q.contains(s)) {
                    q.add(s);
                }
            }
        } catch (Throwable ignored) {
        }
        return q;
    }

    static void foodRotateWrite(Context ctx,
            java.util.List<String> q) {
        try {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < q.size(); i++) {
                if (i > 0) sb.append('\n');
                sb.append(q.get(i));
            }
            if (!SettingsStore.writeTextRobust(ctx,
                    new java.io.File(FOOD_ROTATE_PATH),
                    sb.toString())) {
                FileLog.i("FoodOrder rotate write fail");
            }
        } catch (Throwable ignored) {
        }
    }

    /** v1372: 推过/点过的店排队尾（队里已有先摘掉
     * 再追加，超 32 条丢最旧的）。 */
    static void foodRotatePush(Context ctx, String name) {
        if (name == null || name.trim().isEmpty()) return;
        try {
            java.util.List<String> q = foodRotateRead();
            q.remove(name.trim());
            q.add(name.trim());
            while (q.size() > FOOD_ROTATE_MAX) {
                q.remove(0);
            }
            foodRotateWrite(ctx, q);
            FileLog.i("FoodOrder rotate push shop="
                    + name.trim() + " queue=" + q.size());
        } catch (Throwable ignored) {
        }
    }

    /** v1372: 轮换取下一家——队里没推过的优先；都推过
     * 一轮了从头换（当前卡那家除外）；只剩当前卡那
     * 一家返回 null（没得换，老卡留着）。 */
    static String foodRotateNext(
            java.util.List<String> pool,
            java.util.List<String> queue, String exclude) {
        if (pool == null || pool.isEmpty()) return null;
        for (String s : pool) {
            if (s.equals(exclude)) continue;
            if (!queue.contains(s)) return s;
        }
        for (String s : pool) {
            if (!s.equals(exclude)) return s;
        }
        return null;
    }

    /** v1372: 候选池——记忆本 habits 里已转正的「常点」
     * 条目，取 bare 名、去「（已出现…）」尾巴、去重。 */
    static java.util.List<String> foodOrderShops(
            Context ctx) {
        java.util.List<String> shops =
                new java.util.ArrayList<>();
        try {
            org.json.JSONObject mem = AiMemory.load(ctx);
            org.json.JSONArray habits = mem == null ? null
                    : mem.optJSONArray("habits");
            if (habits == null) return shops;
            for (int i = 0; i < habits.length(); i++) {
                org.json.JSONObject h =
                        habits.optJSONObject(i);
                if (h == null) continue;
                String text = h.optString("text", "");
                if (!text.contains("常点")) continue;
                if (XinyuEnh.isTentative(ctx, "habits",
                        text)) {
                    continue;
                }
                String bare =
                        XinyuEnh.habitBareName(text);
                int cut = bare.indexOf("（已出现");
                if (cut >= 0) {
                    bare = bare.substring(0, cut).trim();
                }
                int dot = bare.indexOf(" · ");
                if (dot >= 0) {
                    bare = bare.substring(dot + 3).trim();
                }
                if (bare.isEmpty()
                        || shops.contains(bare)) {
                    continue;
                }
                shops.add(bare);
            }
        } catch (Throwable ignored) {
        }
        return shops;
    }

    /** v1372: 按轮换选一家（供心语话与卡共用，单点选择）。
     * v1373: 换着推常开，走轮换队（单独开关已撤）。空池返回 null。 */
    static String foodOrderPickShop(Context ctx,
            String today, String exclude) {
        try {
            java.util.List<String> pool =
                    foodOrderShops(ctx);
            if (pool.isEmpty()) return null;
            java.util.List<String> q = foodRotateRead();
            String next = foodRotateNext(pool, q, exclude);
            if (next == null) return null;
            boolean fresh = true;
            for (String s : pool) {
                if (!s.equals(exclude)
                        && !q.contains(s)) {
                    fresh = false;
                    break;
                }
            }
            if (fresh) {
                q.clear();
                foodRotateWrite(ctx, q);
                FileLog.i("FoodOrder rotate fresh round");
            }
            return next;
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1372: 外卖点单时间学习——扫最近 7 天流水，
     * 美团下单/付款通知按 getPostTime() 记点。自有水
     * 位线 foodOrderWatermark（初值 now-7d，与账本口
     * 径同）；每小时最多扫一轮。只记时间，不记店名、
     * 不记金额；被 xinyuBlocked 拦住的那餐不重学。 */
    static void scanFoodOrderTimes(Context ctx,
            SharedPreferences places) {
        try {
            // v1373: 学时间常开（单独开关已撤），每小时最多扫一轮。
            long now = System.currentTimeMillis();
            if (now - places.getLong("foodOrderScanAt", 0)
                    < 3600000L) {
                return;
            }
            places.edit().putLong("foodOrderScanAt", now)
                    .apply();
            long wm = places.getLong("foodOrderWatermark",
                    0);
            if (wm == 0) {
                wm = now - 7L * 86400000L;
            }
            String hist = places.getString(
                    "foodOrderHistory", "[]");
            long maxTs = wm;
            int added = 0;
            java.util.List<String> pool =
                    foodOrderShops(ctx);
            for (int back = 6; back >= 0; back--) {
                String date = dateOfMs(now
                        - back * 86400000L);
                String all = SettingsStore.readTextRobust(
                        SettingsStore.DIR_PUBLIC
                                + "/journal-" + date
                                + ".txt");
                if (all == null) continue;
                for (String line : all.split("\n")) {
                    if (line.isEmpty()) continue;
                    String[] p = line.split("\u0001", -1);
                    if (p.length < 6) continue;
                    long ts;
                    try {
                        ts = Long.parseLong(p[0]);
                    } catch (Throwable t) {
                        continue;
                    }
                    if (ts <= wm || ts > now) continue;
                    maxTs = Math.max(maxTs, ts);
                    if (!isMeituanTakeout(p[1],
                            p[3] + " " + p[4])) {
                        continue;
                    }
                    int min = minutesOfDayMs(ts);
                    String kind = foodMealKind(min);
                    if (kind == null) continue;
                    // 夜宵 00:00–01:00 归前一日。
                    String day = dateOfMs(ts);
                    if ("snack".equals(kind) && min < 60) {
                        day = dateOfMs(ts - 86400000L);
                    }
                    String blockKey = "lunch".equals(kind)
                            ? "orderLunch"
                            : "dinner".equals(kind)
                                    ? "orderDinner"
                                    : "orderSnack";
                    if (xinyuBlocked(places, "routine",
                            blockKey)) {
                        continue;
                    }
                    if (foodOrderHas(hist, day, kind)) {
                        continue;
                    }
                    hist = foodOrderAddHistory(hist, day,
                            kind, min, now);
                    added++;
                    // 点过的店：流水里能认出店名才排
                    // 队尾（美团付款通知多半无店名，
                    // 认不出不记）。
                    String both = p[3] + " " + p[4];
                    for (String shop : pool) {
                        if (!shop.isEmpty()
                                && both.contains(shop)) {
                            foodRotatePush(ctx, shop);
                            FileLog.i("FoodOrder ordered"
                                    + " shop=" + shop
                                    + " meal=" + kind);
                            break;
                        }
                    }
                    int[] us = foodOrderUsual(hist, kind);
                    int usual = us[0];
                    int samples = us[1];
                    String usualKey = "lunch".equals(kind)
                            ? "orderLunchUsualMin"
                            : "dinner".equals(kind)
                                    ? "orderDinnerUsualMin"
                                    : "orderSnackUsualMin";
                    String samplesKey = "lunch".equals(kind)
                            ? "orderLunchSamples"
                            : "dinner".equals(kind)
                                    ? "orderDinnerSamples"
                                    : "orderSnackSamples";
                    int old = places.getInt(usualKey, -1);
                    SharedPreferences.Editor ed =
                            places.edit();
                    ed.putString("foodOrderHistory", hist);
                    ed.putInt(usualKey, usual);
                    ed.putInt(samplesKey, samples);
                    ed.apply();
                    if (old >= 0 && usual >= 0
                            && Math.abs(usual - old) >= 20) {
                        xinyuCorrect(places, "routine",
                                "lunch".equals(kind)
                                        ? "午餐点单时间"
                                        : "dinner".equals(kind)
                                                ? "晚餐点单时间"
                                                : "夜宵点单时间",
                                hhmm(old), hhmm(usual),
                                "new-evidence-drift");
                    }
                    FileLog.i("FoodOrder learn meal=" + kind
                            + " min=" + hhmm(min)
                            + " usual="
                            + (usual >= 0 ? hhmm(usual)
                                    : "-")
                            + " samples=" + samples);
                }
            }
            places.edit().putLong("foodOrderWatermark",
                    maxTs).apply();
            if (added > 0) {
                FileLog.i("FoodOrder scan new=" + added);
            }
        } catch (Throwable t) {
            FileLog.i("FoodOrder scan fail " + t);
        }
    }

    /** v1372: 记忆本里删掉一餐的点单时间——删两键＋
     * 清历史里该餐样本＋拦截防学回。 */
    public static void clearFoodOrderTime(Context ctx,
            String kind) {
        try {
            SharedPreferences places =
                    ctx.getSharedPreferences(
                            "flymebobo_places",
                            Context.MODE_PRIVATE);
            String usualKey = "lunch".equals(kind)
                    ? "orderLunchUsualMin"
                    : "dinner".equals(kind)
                            ? "orderDinnerUsualMin"
                            : "orderSnackUsualMin";
            String samplesKey = "lunch".equals(kind)
                    ? "orderLunchSamples"
                    : "dinner".equals(kind)
                            ? "orderDinnerSamples"
                            : "orderSnackSamples";
            String blockKey = "lunch".equals(kind)
                    ? "orderLunch"
                    : "dinner".equals(kind)
                            ? "orderDinner" : "orderSnack";
            org.json.JSONArray arr = jarr(places.getString(
                    "foodOrderHistory", "[]"));
            org.json.JSONArray kept =
                    new org.json.JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o =
                        arr.optJSONObject(i);
                if (o == null) continue;
                if (kind.equals(o.optString("k"))) continue;
                kept.put(o);
            }
            places.edit()
                    .putString("foodOrderHistory",
                            kept.toString())
                    .remove(usualKey).remove(samplesKey)
                    .apply();
            xinyuBlock(ctx, "routine", blockKey);
            FileLog.i("FoodOrder clear meal=" + kind);
        } catch (Throwable ignored) {
        }
    }

    /** v1372: 一天某时段流水里有没有美团/饿了么的订
     * 单进程通知（促销不算；与 orderedTakeoutToday
     * 同词表）。 */
    private static boolean takeoutOrderIn(String date,
            int fromMin, int toMin) {
        try {
            String all = SettingsStore.readTextRobust(
                    SettingsStore.DIR_PUBLIC + "/journal-"
                            + date + ".txt");
            if (all == null) return false;
            String[] orderWords = {"已接单", "骑手",
                    "取餐", "已送达", "订单已", "正在配送",
                    "商家已接单"};
            String[] promoWords = {"优惠", "红包",
                    "满减", "立减", "券"};
            for (String line : all.split("\n")) {
                if (line.isEmpty()) continue;
                String[] p = line.split("\u0001", -1);
                if (p.length < 5) continue;
                if (!"com.sankuai.meituan".equals(p[1])
                        && !"me.ele".equals(p[1])) {
                    continue;
                }
                long ts;
                try {
                    ts = Long.parseLong(p[0]);
                } catch (Throwable t) {
                    continue;
                }
                int min = minutesOfDayMs(ts);
                if (min < fromMin || min > toMin) continue;
                String hay = p[3] + " " + p[4];
                boolean promo = false;
                for (String w : promoWords) {
                    if (hay.contains(w)) {
                        promo = true;
                        break;
                    }
                }
                if (promo) continue;
                for (String w : orderWords) {
                    if (hay.contains(w)) return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** v1372: 今天这顿夜宵已点过——夜宵窗 21:00–次日
     * 01:00，跨两天流水（21:00 后查今天，00:00–01:00
     * 查昨天 21:00 后＋今天 00:00–01:00）。 */
    private static boolean orderedTakeoutSnack(
            String today, long nowMs) {
        int min = minutesOfDayMs(nowMs);
        if (min >= 1260) {
            return takeoutOrderIn(today, 1260, 1440);
        }
        String yesterday = dateOfMs(
                nowMs - 86400000L);
        return takeoutOrderIn(yesterday, 1260, 1440)
                || takeoutOrderIn(today, 0, 60);
    }


    static long dayStartMsOf(String dateStr) {
        try {
            java.text.SimpleDateFormat f =
                    new java.text.SimpleDateFormat(
                            "yyyy-MM-dd",
                            java.util.Locale.US);
            f.setLenient(false);
            return f.parse(dateStr).getTime();
        } catch (Throwable t) {
            return 0;
        }
    }

    // ---------- 睡眠台账 ----------

    /** 每日落一笔：昨夜睡点近似 = 18:00 后最后活跃
     * 时刻（lastActiveTs 在采样时维护）；今晨起床
     * 点 = 4 点后首次亮屏。供睡眠趋势周对比。 */
    static void sleepLedgerTick(Context ctx,
            SharedPreferences places) {
        try {
            long now = System.currentTimeMillis();
            String today = dateOfMs(now);
            if (today.equals(places.getString(
                    "sleepLedgerDate", ""))) {
                return;
            }
            long last = places.getLong("lastActiveTs", 0);
            if (last <= 0) {
                return;
            }
            // v1265 根因：原来只看 lastActive，不看
            // 步点跑在几点——白天步点跑时 lastActive
            // 已是早上起床后的活动（例如 07:04），
            // 也通过了 18:00 下限，被记成当夜睡点
            // （+1440 折后中位 07:04），普版行晚上
            // 时间跟着错。只在凌晨 0–6 点抓一次：
            // 这时 lastActive 还是昨夜睡前的最后活
            // 动；白天步点不记、也不标日期（等凌晨
            // 步点，宁可缺样本、不记毒样本）。
            long dayStart = dayStartMs(now);
            if (now - dayStart >= 6L * 3600000L) {
                return;
            }
            // 睡点归属昨夜：lastActive 在今天 0–6 点
            // 之间也算昨夜（熬夜跨零点）。
            long eveningStart = dayStart
                    - 6L * 3600000L;
            if (last < eveningStart) {
                places.edit().putString("sleepLedgerDate",
                        today).apply();
                return;
            }
            int onset = minutesOfDayMs(last);
            if (onset < 720) {
                onset += 1440;
            }
            org.json.JSONArray arr = jarr(places.getString(
                    "sleepLedger", "[]"));
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("d", dateOfMs(now - 86400000L));
            o.put("onset", onset);
            arr.put(o);
            while (arr.length() > 21) {
                arr.remove(0);
            }
            places.edit()
                    .putString("sleepLedger", arr.toString())
                    .putString("sleepLedgerDate", today)
                    .apply();
            FileLog.i("Sleep ledger onset="
                    + hhmm(onset % 1440) + " samples="
                    + arr.length());
        } catch (Throwable ignored) {
        }
    }

    /** {本周中位睡点, 上周中位睡点}（分钟，跨零点
     * 已折算）；任一周样本 <4 返回 null。 */
    static int[] sleepWeekMedians(SharedPreferences places) {
        try {
            org.json.JSONArray arr = jarr(places.getString(
                    "sleepLedger", "[]"));
            java.util.List<Integer> thisW =
                    new java.util.ArrayList<>();
            java.util.List<Integer> lastW =
                    new java.util.ArrayList<>();
            long now = System.currentTimeMillis();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o =
                        arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                long dayMs = dayStartMsOf(o.optString("d"));
                if (dayMs <= 0) {
                    continue;
                }
                long age = (now - dayMs) / 86400000L;
                // v1265: 毒样本读时滤掉（见
                // isValidLedgerOnset），与中位口径一致。
                int onset = o.optInt("onset", 0);
                if (!isValidLedgerOnset(onset)) {
                    continue;
                }
                if (age < 7) {
                    thisW.add(onset);
                } else if (age < 14) {
                    lastW.add(onset);
                }
            }
            if (thisW.size() < 4 || lastW.size() < 4) {
                return null;
            }
            java.util.Collections.sort(thisW);
            java.util.Collections.sort(lastW);
            return new int[]{
                    thisW.get(thisW.size() / 2) % 1440,
                    lastW.get(lastW.size() / 2) % 1440};
        } catch (Throwable t) {
            return null;
        }
    }

    /** v1262: 起床账本——4 点后首次亮屏（首次交互
     * 采样）记一笔 {d, wake} 进 flymebobo_places
     * 的 wakeLedger（21 天封顶，一天只记一次）；
     * 样本不够（<4）算没学到。采样按评估节拍走，
     * 记的是节拍时刻、非精确亮屏时刻；通宵未睡
     * （4 点前已亮屏、过 4 点仍在用）会记一笔偏
     * 早的样本，中位抗几个离群值。返回 true = 本
     * 次新记了一笔。 */
    private static boolean recordWakeFirst(
            SharedPreferences places, long now) {
        try {
            int nowMin = minutesOfDayMs(now);
            if (nowMin < 240) {
                return false;
            }
            String today = dateOfMs(now);
            org.json.JSONArray arr = jarr(places.getString(
                    "wakeLedger", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o = arr.optJSONObject(i);
                if (o != null && today.equals(
                        o.optString("d"))) {
                    return false;
                }
            }
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("d", today);
            o.put("wake", nowMin);
            arr.put(o);
            while (arr.length() > 21) {
                arr.remove(0);
            }
            places.edit()
                    .putString("wakeLedger", arr.toString())
                    .apply();
            FileLog.i("Wake ledger wake="
                    + hhmm(nowMin) + " samples="
                    + arr.length());
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** v1265: 睡眠账本里合法的睡点（分钟，跨零点
     * 已折）：原始活动时间须在夜间窗口 [18:00,
     * 06:00)，即 onset%1440 >= 1080 或 < 360。
     * [360,1080) 是白天活动（6:00–18:00），是
     * v1265 之前没上限的记账记进来的毒样本，读
     * 时滤掉、账本文件本身不动。 */
    static boolean isValidLedgerOnset(int onset) {
        int m = onset % 1440;
        if (m < 0) {
            m += 1440;
        }
        return m >= 1080 || m < 360;
    }

    /** v1262: 学到的睡点（分钟）——睡眠账本 21 天
     * 取中位（与睡点同口径）；样本 <4 返回 -1（没
     * 学到）。onset 跨零点已折 +1440，中位后再
     * %1440。注意：直方图版 learnedBedtimeMin 仍
     * 留给诊断/其他处用，生效睡点只认账本中位。 */
    static int learnedBedtimeFromLedger(
            SharedPreferences places) {
        try {
            org.json.JSONArray arr = jarr(places.getString(
                    "sleepLedger", "[]"));
            java.util.List<Integer> vs =
                    new java.util.ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o = arr.optJSONObject(i);
                if (o != null) {
                    int onset = o.optInt("onset", 0);
                    if (isValidLedgerOnset(onset)) {
                        vs.add(onset);
                    }
                }
            }
            if (vs.size() < 4) {
                return -1;
            }
            java.util.Collections.sort(vs);
            return vs.get(vs.size() / 2) % 1440;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** v1262: 学到的起床时间（分钟）——起床账本
     * 21 天取中位；样本 <4 返回 -1（没学到）。 */
    static int learnedWakeMin(SharedPreferences places) {
        try {
            org.json.JSONArray arr = jarr(places.getString(
                    "wakeLedger", "[]"));
            java.util.List<Integer> vs =
                    new java.util.ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o = arr.optJSONObject(i);
                if (o != null) {
                    vs.add(o.optInt("wake", 0));
                }
            }
            if (vs.size() < 4) {
                return -1;
            }
            java.util.Collections.sort(vs);
            return vs.get(vs.size() / 2);
        } catch (Throwable t) {
            return -1;
        }
    }

    /** v1262: 自动学习开关（心语页行，默认关）——
     * 一个开关管睡点与起床时间两处学习值的生效；
     * 关着只用手动暂设值，账本记录本身不停。 */
    static boolean autoLearnOn(Context ctx) {
        try {
            return ctx.getSharedPreferences(
                    "flymebobo_features",
                    Context.MODE_PRIVATE).getBoolean(
                    KEY_BEDTIME_AUTO_LEARN, false);
        } catch (Throwable t) {
            return false;
        }
    }

    /** v1262: 天气预报 AI 推荐开关（心语页行，默认
     * 开）——关着不送天气/日程给 AI（数据总纲），
     * 只报本地句。 */
    static boolean wxAdviceOn(Context ctx) {
        try {
            return ctx.getSharedPreferences(
                    "flymebobo_features",
                    Context.MODE_PRIVATE).getBoolean(
                    KEY_WX_ADVICE, true);
        } catch (Throwable t) {
            return true;
        }
    }

    /** v1262: 生效睡点来源：0 = 暂设 21:30，1 = 手
     * 动设定，2 = 已学到（自动学习开着且账本够样
     * 本）。 */
    static int bedtimeSource(Context ctx,
            SharedPreferences places) {
        if (BedtimeFile.isManualSet(ctx)) {
            return 1;
        }
        if (autoLearnOn(ctx)
                && learnedBedtimeFromLedger(places) > 0) {
            return 2;
        }
        return 0;
    }

    static String bedtimeSourceName(Context ctx,
            SharedPreferences places) {
        int s = bedtimeSource(ctx, places);
        if (s == 1) {
            return "手动";
        }
        if (s == 2) {
            return "已学到";
        }
        return "暂设";
    }

    /** v1262: 生效睡点（分钟）——手动设了按手动
     * 的，没设按学的（自动学习开着且学到），都没
     * 有回落 21:30 暂设（不回落 22:00–23:30 旧兜
     * 底）。scBedtime 与 scStayUp 都按它走。 */
    static int effectiveBedtimeMin(Context ctx,
            SharedPreferences places) {
        int s = bedtimeSource(ctx, places);
        if (s == 1) {
            return BedtimeFile.manualMin(ctx);
        }
        if (s == 2) {
            return learnedBedtimeFromLedger(places);
        }
        return BedtimeFile.TEMP_MIN;
    }

    /** v1262: 生效起床时间来源：0 = 暂设 07:30，
     * 2 = 已学到（自动学习开着且账本够样本）。起
     * 床时间没有手动设，只有暂设与学到两档。 */
    static int wakeSource(Context ctx,
            SharedPreferences places) {
        if (autoLearnOn(ctx)
                && learnedWakeMin(places) > 0) {
            return 2;
        }
        return 0;
    }

    static String wakeSourceName(Context ctx,
            SharedPreferences places) {
        return wakeSource(ctx, places) == 2
                ? "已学到" : "暂设";
    }

    /** v1262: 生效起床时间（分钟）——自动学习开
     * 着且学到起床时间后用学到的值，否则 07:30
     * 暂设。早上天气预报播报按它走。 */
    static int effectiveWakeMin(Context ctx,
            SharedPreferences places) {
        if (wakeSource(ctx, places) == 2) {
            return learnedWakeMin(places);
        }
        return 7 * 60 + 30;
    }

    /** v1264: 生效早上播报时间来源：1 = 手动设定
     * （普版行上亲手设的早上播报时间），否则跟起
     * 床时间走（2 = 已学到，0 = 暂设）。时间通用
     * 的（wei 05:05 定）：早上那句播报只有一个，
     * 本地版与 AI 版共用这一个时间。 */
    static int wxMorningSource(Context ctx,
            SharedPreferences places) {
        if (WxMorningFile.isManualSet(ctx)) {
            return 1;
        }
        return wakeSource(ctx, places);
    }

    static String wxMorningSourceName(Context ctx,
            SharedPreferences places) {
        int s = wxMorningSource(ctx, places);
        if (s == 1) {
            return "手动";
        }
        return wakeSourceName(ctx, places);
    }

    /** v1264: 生效早上播报时间（分钟）——手动设
     * 了按手动的，否则跟生效起床时间（学到的起床
     * 时间，没学到 07:30）。只管早上那句预报的播
     * 报时间，不改起床账本与起床时间的学习值。 */
    static int effectiveWxMorningMin(Context ctx,
            SharedPreferences places) {
        if (WxMorningFile.isManualSet(ctx)) {
            return WxMorningFile.manualMin(ctx);
        }
        return effectiveWakeMin(ctx, places);
    }

    /** v1263: 安静开始来源：0 = 暂设 23:00，1 =
     * 手动设定，2 = 已学到（自动学习开着且睡眠账
     * 本够样本，开始跟学到的睡点）。 */
    static int quietStartSource(Context ctx,
            SharedPreferences places) {
        if (QuietHoursFile.isManualStartSet(ctx)) {
            return 1;
        }
        if (autoLearnOn(ctx)
                && learnedBedtimeFromLedger(places) > 0) {
            return 2;
        }
        return 0;
    }

    static String quietStartSourceName(Context ctx,
            SharedPreferences places) {
        int s = quietStartSource(ctx, places);
        if (s == 1) {
            return "手动";
        }
        if (s == 2) {
            return "已学到";
        }
        return "暂设";
    }

    /** v1263: 生效安静开始（分钟）——手动设了按
     * 手动的，没设按学的（自动学习开着且学到睡
     * 点），都没有回落 23:00 暂设。 */
    static int effectiveQuietStartMin(Context ctx,
            SharedPreferences places) {
        int s = quietStartSource(ctx, places);
        if (s == 1) {
            return QuietHoursFile.manualStartMin(ctx);
        }
        if (s == 2) {
            return learnedBedtimeFromLedger(places);
        }
        return QuietHoursFile.TEMP_START_MIN;
    }

    /** v1263: 安静结束来源：0 = 暂设 07:00，1 =
     * 手动设定，2 = 已学到（自动学习开着且起床账
     * 本够样本，结束跟学到的起床时间）。 */
    static int quietEndSource(Context ctx,
            SharedPreferences places) {
        if (QuietHoursFile.isManualEndSet(ctx)) {
            return 1;
        }
        if (autoLearnOn(ctx)
                && learnedWakeMin(places) > 0) {
            return 2;
        }
        return 0;
    }

    static String quietEndSourceName(Context ctx,
            SharedPreferences places) {
        int s = quietEndSource(ctx, places);
        if (s == 1) {
            return "手动";
        }
        if (s == 2) {
            return "已学到";
        }
        return "暂设";
    }

    /** v1263: 生效安静结束（分钟）——手动设了按
     * 手动的，没设按学的（自动学习开着且学到起床
     * 时间），都没有回落 07:00 暂设。学到的起床
     * 时间早于 07:00 时，安静结束跟着早走，早上
     * 播报不再被安静时段拦住。 */
    static int effectiveQuietEndMin(Context ctx,
            SharedPreferences places) {
        int s = quietEndSource(ctx, places);
        if (s == 1) {
            return QuietHoursFile.manualEndMin(ctx);
        }
        if (s == 2) {
            return learnedWakeMin(places);
        }
        return QuietHoursFile.TEMP_END_MIN;
    }

    /** v1262: 街道级取数用坐标——GPS 优先精确定
     * 位（freshLocation：24h 新鲜窗内按精度择优，
     * 过期才单次现拿），拿不到回落上次好坐标；
     * 都没有回 null（调用方再退城市/缓存）。 */
    static double[] streetLatLon(Context ctx) {
        try {
            android.location.Location loc =
                    freshLocation(ctx);
            if (loc != null) {
                return new double[]{loc.getLatitude(),
                        loc.getLongitude()};
            }
        } catch (Throwable ignored) {
        }
        return lastGoodLatLon(ctx);
    }

    /** v1262: 街道级地名（Geocoder 街名，空回 ""；
     * 调用方拼进预报句）。 */
    static String streetPlaceLabel(Context ctx,
            double lat, double lon) {
        try {
            String s = geocodeLabel(ctx, lat, lon);
            return s == null ? "" : s;
        } catch (Throwable t) {
            return "";
        }
    }

    /** v1262: 今天街道级预报规则句——「今天{地名}
     * {天气}，{低温}~{高温}°C」＋降水概率 ≥40%
     * 时一句带伞提醒。取数：fetchWeatherChain（街
     * 道级地名＋气温）＋ fetchDailyPair（今日降
     * 水概率）；取不到回落今日缓存句（today-
     * WeatherText）。空回 ""（调用方不播）。 */
    static String todayForecastLine(Context ctx,
            SharedPreferences places) {
        try {
            WeatherHit hit = new MorningReceiver()
                    .fetchWeatherChain(ctx);
            if (hit != null && hit.w != null
                    && hit.w.length >= 4) {
                StringBuilder sb = new StringBuilder("今天");
                if (hit.label != null
                        && !hit.label.isEmpty()) {
                    sb.append(hit.label);
                }
                sb.append(hit.w[0]).append("，")
                        .append(hit.w[1]).append("~")
                        .append(hit.w[2]).append("°C");
                try {
                    double[] d = fetchDailyPair(ctx,
                            hit.lat, hit.lon);
                    if (d != null && d[2] >= 40) {
                        sb.append("，降雨概率 ")
                                .append(Math.round(d[2]))
                                .append("%，出门记得带伞");
                    }
                } catch (Throwable ignored) {
                }
                return sb.toString();
            }
            String cached = todayWeatherText(ctx, places);
            if (cached != null && !cached.isEmpty()) {
                return "今天" + cached;
            }
            return "";
        } catch (Throwable t) {
            return "";
        }
    }

    /** v1262: 明天街道级预报规则句——「明天{地名}
     * {天气}，{低温}~{高温}°C」＋降水概率 ≥40%
     * 时一句带伞提醒。取数：街道级坐标 ＋
     * fetchDailyPair；取不到回落 tomorrowWx 缓存
     * 句。空回 ""（调用方不播）。 */
    static String tomorrowForecastLine(Context ctx,
            SharedPreferences places) {
        try {
            double[] ll = streetLatLon(ctx);
            if (ll != null) {
                double[] d = fetchDailyPair(ctx,
                        ll[0], ll[1]);
                if (d != null) {
                    int c1 = (int) d[3];
                    double hi1 = d[4];
                    double lo1 = d[5];
                    double pp1 = d[6] < 0 ? 0 : d[6];
                    StringBuilder sb =
                            new StringBuilder("明天");
                    String place = streetPlaceLabel(ctx,
                            ll[0], ll[1]);
                    if (!place.isEmpty()) {
                        sb.append(place);
                    }
                    sb.append(condText(c1)).append("，")
                            .append(Math.round(lo1))
                            .append("~")
                            .append(Math.round(hi1))
                            .append("°C");
                    if (pp1 >= 40) {
                        sb.append("，降雨概率 ")
                                .append(Math.round(pp1))
                                .append("%，出门记得带伞");
                    }
                    return sb.toString();
                }
            }
            String[] twx = tomorrowWx(ctx, places);
            if (twx != null && !twx[0].isEmpty()) {
                return twx[0];
            }
            return "";
        } catch (Throwable t) {
            return "";
        }
    }

// ---------- 台账扫描（通知流水/信息卡 → 持久台账） ----------

private static final String[] IM_PKGS = {
"com.tencent.mm", "com.tencent.mobileqq",
"com.alibaba.android.rimet",
"com.ss.android.lark", "com.tencent.wework"};

private static final String[] BILL_CLASSES = {
"话费", "宽带", "水费", "电费", "燃气",
"物业", "信用卡", "水电"};

private static final String[] BILL_HINTS = {
"账单", "缴费", "到期", "欠费", "应缴",
"待缴", "缴纳"};

private static final String[] SUB_HINTS = {
"自动续费", "续费成功", "订阅续费",
"会员续费", "续费扣款", "续费"};

private static final String[] SHOP_HINTS = {
"订单", "下单成功", "付款成功", "支付成功",
"已发货", "已签收", "购买成功"};

/** 台账增量蒸馏（3 小时节流）：通知流水只留 7
* 天，账单/订阅这类月级周期靠水位线增量把事
* 件沉进持久台账（billLedger/subLedger/
* peopleLedger/shopLedger/watchLedger/
* returnLedger/missedLedger/followSignals），
* 结论（周期/中位/基线）在此统一重算；低置信
* 结论只入账不驱动开口（各场景按样本门槛自
* 判）；用户删过的结论经 blocklist 拦截不回；
* 结论漂移/摘除走 xinyuCorrect 留痕。验证码
* 行（codeFlag=1）一律跳过、不入任何台账。 */
static void scanLedgers(Context ctx,
SharedPreferences places) {
try {
long now = System.currentTimeMillis();
if (now - places.getLong("ledgerScanAt", 0)
< 3L * 3600000L) {
rebuildPickups(ctx, places);
return;
}
places.edit().putLong("ledgerScanAt", now)
.apply();
// v1246 一次性迁移（美团外卖习惯去金额/补来源、
// 学错习惯摘除、支出补记）：放扫描前跑，跑过落旗。
migrateShopHabits1246(ctx, places);
MoneyLedger.ensureBooks(ctx);
// v1364: 默认短信 App 包名（银行卡靠短信那路认
// 包用，运行时取，不用新权限）。
try {
LedgerNotify.setSmsPackage(
android.provider.Telephony.Sms
.getDefaultSmsPackage(ctx));
} catch (Throwable ignored) {
}
// v1364: 一次性补记——装包后第一轮扫描把过去 7 天
// 的付款/入账通知逐行进核验队（水位线已过那 7 天，
// 前向扫描看不到；补记与前向共用同一本地识别、
// 同一核验队，不直接进账）。旗名 ledgerBackfill1363Done
// 不改名——wei 手机上它已是 true，改名会让补记
// 重跑、把旧条目重新排队。
if (!places.getBoolean("ledgerBackfill1363Done",
false)) {
backfillLedgerPayments(ctx);
places.edit().putBoolean("ledgerBackfill1363Done",
true).apply();
}
long wm = places.getLong("ledgerWatermark", 0);
if (wm == 0) {
wm = now - 7L * 86400000L;
}
org.json.JSONArray bills = jarr(
places.getString("billLedger", "[]"));
org.json.JSONArray subs = jarr(
places.getString("subLedger", "[]"));
org.json.JSONArray people = jarr(
places.getString("peopleLedger", "[]"));
org.json.JSONArray shops = jarr(
places.getString("shopLedger", "[]"));
org.json.JSONArray watch = jarr(
places.getString("watchLedger", "[]"));
org.json.JSONArray returns = jarr(
places.getString("returnLedger", "[]"));
org.json.JSONArray missed = jarr(
places.getString("missedLedger", "[]"));
org.json.JSONArray follows = jarr(
places.getString("followLedger", "[]"));
org.json.JSONArray signals = jarr(
places.getString("followSignals", "[]"));
int added = 0;
long maxTs = wm;
for (int back = 6; back >= 0; back--) {
String date = dateOfMs(now
- back * 86400000L);
String all = SettingsStore.readTextRobust(
SettingsStore.DIR_PUBLIC
+ "/journal-" + date
+ ".txt");
if (all == null) {
continue;
}
for (String line: all.split("\n")) {
if (line.isEmpty()) {
continue;
}
String[] p = line.split("", -1);
if (p.length < 6) {
continue;
}
long ts;
try {
ts = Long.parseLong(p[0]);
} catch (Throwable t) {
continue;
}
if (ts <= wm || ts > now) {
continue;
}
maxTs = Math.max(maxTs, ts);
if ("1".equals(p[5])) {
continue;
}
added += classifyLine(ctx, places, p,
ts, bills, subs, people, shops,
watch, returns, missed, follows,
signals);
}
}
mergeCallLog(ctx, places, missed, people);
recomputeLedgers(places, bills, subs, people,
shops, watch, now);
SharedPreferences.Editor ed = places.edit();
ed.putString("billLedger", bills.toString());
ed.putString("subLedger", subs.toString());
ed.putString("peopleLedger", people.toString());
ed.putString("shopLedger", shops.toString());
ed.putString("watchLedger", watch.toString());
ed.putString("returnLedger",
returns.toString());
ed.putString("missedLedger",
missed.toString());
ed.putString("followLedger",
follows.toString());
ed.putString("followSignals",
signals.toString());
ed.putLong("ledgerWatermark", maxTs);
ed.apply();
cleanupJunkShopTitles(ctx, places, shops);
syncShopHabits(ctx, places, shops);
rebuildPickups(ctx, places);
FileLog.i("Xinyu ledger scan new=" + added
+ " bills=" + bills.length() + " subs="
+ subs.length() + " people="
+ people.length() + " shops="
+ shops.length() + " watch="
+ watch.length());
// v1364: 本轮有新条目进了核验队，叫
// NotificationService 起来校验（显式发给 SystemUI
// 进程，v840 口径；服务没在跑时它下次启动自排队）。
if (sLedgerVerifyQueued1364) {
sLedgerVerifyQueued1364 = false;
try {
android.content.Intent lv =
new android.content.Intent(
NotificationService.ACTION_LEDGER_VERIFY);
lv.setPackage("com.android.systemui");
ctx.sendBroadcast(lv);
} catch (Throwable ignored) {
}
}
} catch (Throwable t) {
FileLog.i("Xinyu ledger scan fail " + t);
}
}

private static org.json.JSONObject ledgerFind(
org.json.JSONArray arr, String field,
String value) {
for (int i = 0; i < arr.length(); i++) {
org.json.JSONObject o = arr.optJSONObject(i);
if (o!= null && value.equals(
o.optString(field))) {
return o;
}
}
return null;
}

private static void ledgerEvent(
org.json.JSONObject entry, long ts,
long dedupeMs) {
try {
org.json.JSONArray ev = entry.optJSONArray(
"events");
if (ev == null) {
ev = new org.json.JSONArray();
entry.put("events", ev);
}
for (int i = 0; i < ev.length(); i++) {
if (Math.abs(ev.optLong(i) - ts) < dedupeMs) {
return;
}
}
ev.put(ts);
while (ev.length() > 60) {
ev.remove(0);
}
entry.put("lastTs", ts);
} catch (Throwable ignored) {
}
}

private static String stemOf(String title) {
if (title == null) {
return "";
}
String t = title.replaceAll(
"\\[.*?\\]|", "").trim();
String[] stops = {"降价", "直降", "：", ":", "，",
",", "！", "!"};
for (String s: stops) {
int i = t.indexOf(s);
if (i > 2) {
t = t.substring(0, i);
break;
}
}
return t.length() > 16? t.substring(0, 16): t;
}

private static String amountOf(String text) {
java.util.regex.Matcher m =
java.util.regex.Pattern.compile(
"(?:¥|￥)\\s*\\d+(?:\\.\\d+)?|\\d+"
+ "(?:\\.\\d+)?\\s*元")
.matcher(text);
return m.find()? m.group(0): "";
}

private static double amountVal(String amountText) {
try {
java.util.regex.Matcher m =
java.util.regex.Pattern.compile(
"\\d+(?:\\.\\d+)?")
.matcher(amountText);
return m.find()
? Double.parseDouble(m.group(0)): 0;
} catch (Throwable t) {
return 0;
}
}

/** v1246: 美团点外卖判定——仅限美团包 + 订单状态
* 词（付款/接单/送达三类或外卖/骑手/配送等外卖
* 特征），且不含非外卖标记（酒店/机票/单车/买菜
* 等）与促销词。付款通知本身无外卖特征词时，按
* “无非外卖标记即算外卖”收（wei 的美团付款示例
* 均属外卖；酒店/门票等带标记的走原口径）。 */
private static boolean isMeituanTakeout(String pkg,
String both) {
if (!"com.sankuai.meituan".equals(pkg)
|| both == null) return false;
String[] nonTakeout = {"酒店", "民宿", "机票",
"火车票", "门票", "景点", "单车", "打车",
"买菜", "买药", "跑腿", "充电宝"};
for (String w: nonTakeout) {
if (both.contains(w)) return false;
}
String[] promo = {"优惠", "红包", "满减", "立减"};
for (String w: promo) {
if (both.contains(w)) return false;
}
String[] takeout = {"外卖", "已接单", "商家已接单",
"骑手", "取餐", "送餐", "正在配送", "配送中",
"已送达", "订单已", "付款", "支付"};
for (String w: takeout) {
if (both.contains(w)) return true;
}
return false;
}

/** v1246: 订单状态词——标题茎里带这些就不当
* 习惯（整句原文）；美团外卖例外走
* cleanTakeoutShop，不走这里。 */
private static boolean hasOrderStatusWords(String s) {
if (s == null) return false;
String[] words = {"付款", "支付", "接单", "送达",
"已发货", "已签收", "订单", "购买成功",
"下单成功", "商家已", "商品已", "已成功"};
for (String w: words) {
if (s.contains(w)) return true;
}
return false;
}

/** v1246: 去金额——¥/元金额段整段摘掉（习惯标
* 题与店名里都不留钱）。 */
private static String stripAmount(String s) {
if (s == null) return "";
String r = s.replaceAll(
"(?:¥|￥)\\s*\\d+(?:\\.\\d+)?|\\d+(?:\\.\\d+)?\\s*元",
"");
r = r.replaceAll("（[^）]*）", "");
return r.trim();
}

/** v1315: 商家账记一条通知原文样本（供 AI 判
* 标题时读；只留最新一条、截 300 字；样本只
* 用于标题判定，不进习惯、不学标签）。 */
private static void noteShopSample(
org.json.JSONObject s, String title, String text) {
try {
if (s == null) return;
String sample = (title == null ? "" : title)
+ "\n" + (text == null ? "" : text);
if (sample.length() > 300) {
sample = sample.substring(0, 300);
}
s.put("sample", sample);
} catch (Throwable ignored) {
}
}

/** v1315: 垃圾标题清理（随本次一起）：记忆本里
* label 是通知整句的常买/常点标题（如含「您的
* 订单预计」「已从…取到」这类整句，或店名段超
* 12 字），送分析通道改写或撤掉（每条每天最多
* 问一次；干净的店名标题不动）。结果回来由 NS
* 侧改标题，下次扫描生效。 */
private static void cleanupJunkShopTitles(Context ctx,
SharedPreferences places,
org.json.JSONArray shops) {
try {
org.json.JSONObject mem = AiMemory.load(ctx);
org.json.JSONArray habits =
mem.optJSONArray("habits");
if (habits == null) return;
String today = dateOfMs(System.currentTimeMillis());
String[] junk = {"预计", "您的订单", "已从", "取到",
"送达", "骑手", "配送", "付款", "支付", "已接单",
"商家已", "订单已", "正在", "取餐", "送餐",
"请", "已成功", "成功付款"};
boolean changed = false;
for (int i = 0; i < habits.length(); i++) {
org.json.JSONObject h = habits.optJSONObject(i);
if (h == null) continue;
String full = h.optString("text", "");
String prefix = "";
if (full.startsWith("常用APP：")) prefix = "常用APP：";
else if (full.startsWith("常买：")) prefix = "常买：";
else if (full.startsWith("常点：")) prefix = "常点：";
else if (full.startsWith("常用")) prefix = "常用";
else continue;
String rest = full.substring(prefix.length());
int cut = rest.indexOf("（已出现");
String label = cut >= 0
? rest.substring(0, cut).trim() : rest.trim();
if (label.isEmpty()) continue;
String core = label;
int dot = core.indexOf(" · ");
if (dot >= 0) core = core.substring(dot + 3);
boolean isJunk = core.length() > 12;
if (!isJunk) {
for (String w : junk) {
if (label.contains(w)) { isJunk = true; break; }
}
}
if (!isJunk) continue;
if (today.equals(h.optString("aiAskedDay", ""))) {
continue;
}
String shopKey = h.optString("shopKey", "");
String sample = "";
String pkg = "";
if (!shopKey.isEmpty()) {
for (int j = 0; j < shops.length(); j++) {
org.json.JSONObject s = shops.optJSONObject(j);
if (s != null && shopKey.equals(
s.optString("key", ""))) {
sample = s.optString("sample", "");
break;
}
}
int bar = shopKey.indexOf('|');
if (bar > 0) pkg = shopKey.substring(0, bar);
}
try {
android.content.Intent ask =
new android.content.Intent(
NotificationService.ACTION_SHOP_TITLE_ASK);
ask.putExtra("key", shopKey);
ask.putExtra("pkg", pkg);
ask.putExtra("label", label);
ask.putExtra("text", sample.isEmpty()
? label : sample);
ctx.sendBroadcast(ask);
h.put("aiAskedDay", today);
changed = true;
FileLog.i("ShopTitle cleanup ask label="
+ label);
} catch (Throwable ignored) {
}
}
if (changed) AiMemory.save(ctx, mem);
} catch (Throwable ignored) {
}
}

/** v1246: 美团外卖店名清洗——标题/正文里去掉金
* 额与订单状态词后，取剩下的最长一段干净词作店
* 名；抠不出店名返回空（调用方用“美团外卖”兜
* 底）。 */
private static String cleanTakeoutShop(String title,
String text) {
try {
String hay = (title == null? "": title) + " "
+ (text == null? "": text);
hay = stripAmount(hay);
String[] status = {"您已成功付款", "付款成功",
"支付成功", "已付款", "商家已接单", "已接单",
"商品已送达", "已送达", "正在配送", "配送中",
"骑手正在", "骑手已", "订单已", "取餐", "送餐",
"外卖", "美团"};
for (String w: status) {
hay = hay.replace(w, " ");
}
hay = hay.replaceAll(
"[\\[\\]：:，,！!。·\\-\\d\\s]+", " ");
String best = "";
for (String part: hay.split(" ")) {
String p = part.trim();
if (p.length() >= 2 && p.length() <= 12
&& p.length() > best.length()) {
best = p;
}
}
return best;
} catch (Throwable ignored) {
return "";
}
}

/** 单行流水分类（一行可能命中多类，各归各账；
* 返回新增事件数）。 */
private static int classifyLine(Context ctx,
SharedPreferences places, String[] p, long ts,
org.json.JSONArray bills,
org.json.JSONArray subs,
org.json.JSONArray people,
org.json.JSONArray shops,
org.json.JSONArray watch,
org.json.JSONArray returns,
org.json.JSONArray missed,
org.json.JSONArray follows,
org.json.JSONArray signals) {
int added = 0;
try {
String pkg = p[1];
String label = p[2];
String title = p[3];
String text = p[4];
String both = title + " " + text;
// —— 关注商品降价 ——
if (both.contains("取关") || both.contains(
"已下架") || both.contains("售罄")) {
String stem = stemOf(title);
for (int i = watch.length() - 1; i >= 0;
i--) {
org.json.JSONObject w =
watch.optJSONObject(i);
if (w!= null && w.optString("name")
.equals(stem)) {
watch.remove(i);
xinyuCorrect(places, "watch", stem,
"在册", "摘除",
"unfollow-or-delisted");
}
}
} else if (both.contains("降价")
|| both.contains("直降")
|| both.contains("跌破")) {
String amt = amountOf(both);
double val = amountVal(amt);
String stem = stemOf(title);
if (val > 0 &&!stem.isEmpty()
&&!xinyuBlocked(places, "watch",
pkg + "|" + stem)) {
String key = pkg + "|" + stem;
org.json.JSONObject w = ledgerFind(
watch, "key", key);
if (w == null) {
w = new org.json.JSONObject();
w.put("key", key);
w.put("name", stem);
w.put("platform", label);
w.put("firstTs", ts);
w.put("drops", 0);
watch.put(w);
}
double first = w.optDouble(
"firstPrice", 0);
double last = w.optDouble("lastPrice",
0);
double min = w.optDouble("minPrice",
0);
if (first == 0) {
w.put("firstPrice", val);
w.put("minPrice", val);
w.put("lastPrice", val);
w.put("lastPriceText", amt);
} else if (val < last) {
w.put("drops",
w.optInt("drops", 0) + 1);
w.put("brokeLow", val < min);
w.put("minPrice",
Math.min(min, val));
w.put("lastPrice", val);
w.put("lastPriceText", amt);
w.put("lastDropTs", ts);
w.put("cumDropPct",
(first - val) * 100.0
/ first);
}
w.put("lastTs", ts);
added++;
}
}
// —— 账单 ——
String billClass = "";
for (String cw: BILL_CLASSES) {
if (both.contains(cw)) {
billClass = cw;
break;
}
}
boolean billHint = false;
for (String h: BILL_HINTS) {
if (both.contains(h)) {
billHint = true;
break;
}
}
if (!billClass.isEmpty() && billHint) {
String obj = label + "·" + billClass;
if (!xinyuBlocked(places, "bill", obj)) {
org.json.JSONObject b = ledgerFind(
bills, "obj", obj);
if (b == null) {
b = new org.json.JSONObject();
b.put("obj", obj);
bills.put(b);
}
ledgerEvent(b, ts, 20L * 3600000L);
added++;
}
}
// —— 订阅续费 ——
boolean subHint = false;
for (String h: SUB_HINTS) {
if (both.contains(h)) {
subHint = true;
break;
}
}
String amt = amountOf(both);
if (subHint &&!amt.isEmpty()) {
String obj = label + "·" + amt;
if (!xinyuBlocked(places, "sub", obj)) {
org.json.JSONObject s = ledgerFind(
subs, "obj", obj);
if (s == null) {
s = new org.json.JSONObject();
s.put("obj", obj);
s.put("amount", amt);
subs.put(s);
}
ledgerEvent(s, ts, 20L * 3600000L);
added++;
}
}
// —— 常联系人（消息频次） ——
boolean isIm = false;
for (String im: IM_PKGS) {
if (im.equals(pkg)) {
isIm = true;
break;
}
}
if (isIm) {
String sender = title.replaceAll(
"[（(]\\d+条[)）]", "").trim();
if (!sender.isEmpty()
&&!sender.contains("公众号")
&&!sender.contains("订阅号")
&&!xinyuBlocked(places, "people",
sender)) {
org.json.JSONObject pe = ledgerFind(
people, "name", sender);
if (pe == null) {
pe = new org.json.JSONObject();
pe.put("name", sender);
people.put(pe);
}
ledgerEvent(pe, ts, 10L * 60000L);
added++;
}
}
// —— 未接来电（拨号器通知通道） ——
if ((pkg.contains("dialer")
|| pkg.contains("incall"))
&& (both.contains("未接来电")
|| both.contains("未接电话")
|| both.contains("未接"))) {
java.util.regex.Matcher nm =
java.util.regex.Pattern.compile(
"1[3-9]\\d{9}|\\d{3,4}-?\\d"
+ "{7,8}")
.matcher(both);
if (nm.find()) {
String num = nm.group(0);
String nmTitle = title.replaceAll(
"[（(]\\d+[)）]", "").trim();
String who = nmTitle.matches(
"\\d[\\d\\-\\s]*")? "": nmTitle;
boolean merged = false;
for (int i = 0; i < missed.length();
i++) {
org.json.JSONObject m =
missed.optJSONObject(i);
if (m!= null && num.equals(
m.optString("number"))
&& dateOfMs(ts).equals(
dateOfMs(m.optLong(
"ts", 0)))) {
m.put("count",
m.optInt("count", 1)
+ 1);
m.put("ts", ts);
if (!who.isEmpty()) {
m.put("name", who);
}
merged = true;
break;
}
}
if (!merged) {
org.json.JSONObject m =
new org.json.JSONObject();
m.put("number", num);
m.put("name", who);
m.put("ts", ts);
m.put("count", 1);
m.put("returned", false);
m.put("reminded", false);
missed.put(m);
}
added++;
}
}
// —— 退货期 ——
if (both.contains("退货") || both.contains(
"售后") || both.contains("换货")) {
long deadline = 0;
java.util.regex.Matcher dm =
java.util.regex.Pattern.compile(
"(\\d{1,2})月(\\d{1,2})日")
.matcher(both);
if (dm.find()) {
java.util.Calendar dc =
java.util.Calendar.getInstance();
dc.setTimeInMillis(ts);
dc.set(java.util.Calendar.MONTH,
Integer.parseInt(dm.group(1))
- 1);
dc.set(java.util.Calendar.DAY_OF_MONTH,
Integer.parseInt(dm.group(2)));
dc.set(java.util.Calendar.HOUR_OF_DAY,
23);
dc.set(java.util.Calendar.MINUTE, 59);
if (dc.getTimeInMillis() > ts) {
deadline = dc.getTimeInMillis();
}
} else {
java.util.regex.Matcher nm2 =
java.util.regex.Pattern.compile(
"(\\d{1,2})\\s*天内")
.matcher(both);
if (nm2.find()) {
deadline = ts + Long.parseLong(
nm2.group(1)) * 86400000L;
}
}
if (deadline > 0) {
String key = pkg + "|" + stemOf(title);
if (ledgerFind(returns, "key", key)
== null
&&!xinyuBlocked(places,
"return", key)) {
org.json.JSONObject r =
new org.json.JSONObject();
r.put("key", key);
r.put("label", title.length() > 24
? title.substring(0, 24)
: title);
r.put("deadline", deadline);
r.put("ts", ts);
r.put("acted", false);
returns.put(r);
added++;
}
}
}
if (both.contains("退货成功") || both.contains(
"已退款") || both.contains("退款成功")
|| both.contains("确认收货")) {
for (int i = 0; i < returns.length(); i++) {
org.json.JSONObject r =
returns.optJSONObject(i);
if (r!= null && r.optString("key")
.startsWith(pkg + "|")) {
r.put("acted", true);
}
}
}
// —— 购物习惯 ——
boolean shopHint = false;
for (String h: SHOP_HINTS) {
if (both.contains(h)) {
shopHint = true;
break;
}
}
if (shopHint && billClass.isEmpty()
&&!subHint) {
// v1246: 美团点外卖例外（wei 定）——付款/接单/
// 送达三类订单状态通知学成「常买」习惯可以保
// 留，但标题只留店名与外卖这件事、不带金额，
// 金额拆去支出账；其他应用与非点外卖的美团通
// 知按原口径：订单状态整句不当习惯、常点只学
// 店名，带金额/状态词的茎不进账。
if (isMeituanTakeout(pkg, both)) {
String shop = cleanTakeoutShop(title, text);
String shopLabel = shop.isEmpty()
? "美团外卖" : "美团外卖 · " + shop;
String key = pkg + "|takeout|"
+ (shop.isEmpty() ? "外卖" : shop);
if (!xinyuBlocked(places, "shop",
key)) {
org.json.JSONObject s = ledgerFind(
shops, "key", key);
if (s == null) {
s = new org.json.JSONObject();
s.put("key", key);
s.put("label", shopLabel);
shops.put(s);
}
noteShopSample(s, title, text);
ledgerEvent(s, ts, 20L * 3600000L);
added++;
}
// v1363: 美团不再进支出账（预览口径：付款渠道
// 只记银行卡/支付宝/微信；美团习惯侧只学店名，
// 金额不记）。旧的美团记录不动。
} else {
String stem = stemOf(title);
stem = stripAmount(stem);
// 只看茎（标题抠出的名字）：带订单状态词/
// 金额的茎不进账；正文含状态词是触发条件本
// 身，不拦（否则所有购物通知都学不成）。
if (!stem.isEmpty()
&& !hasOrderStatusWords(stem)) {
String key = pkg + "|" + stem;
if (!xinyuBlocked(places, "shop",
key)) {
org.json.JSONObject s = ledgerFind(
shops, "key", key);
if (s == null) {
s = new org.json.JSONObject();
s.put("key", key);
s.put("label",
label + " " + stem);
shops.put(s);
}
noteShopSample(s, title, text);
ledgerEvent(s, ts, 20L * 3600000L);
added++;
}
}
}
}
// —— v1364: 统一通知记账管线（预览
// zhang-ben-tong-zhi-he-yan-yu-lan） ——
// 不按平台分路：任何 App 的付款/收款/退款通知
// 都进同一条管线；本地识别后入核验队、等 AI
// 校验完再进账。美团那路上面已排除在习惯学习
// 外，这里不排除——美团通知也进管线，AI 判重
// 合时跟微信/支付宝那条合并、只记一条。
// v1363 的直接记账与 5 分钟窗口去重整件撤掉。
ledgerNotifyCandidate(ctx, pkg, label, title, text,
ts);
// —— 追更与新歌 ——
String followName = "";
String followKind = "";
java.util.regex.Matcher fm =
java.util.regex.Pattern.compile(
"《(.+?)》").matcher(both);
if ("com.netease.cloudmusic".equals(pkg)
|| "com.tencent.qqmusic".equals(pkg)
|| "com.kugou.android".equals(pkg)
|| "cn.kuwo.player".equals(pkg)
|| "com.spotify.music".equals(pkg)) {
java.util.regex.Matcher sm =
java.util.regex.Pattern.compile(
"(.{2,12})的新歌|(.{2,12})"
+ "新专辑")
.matcher(both);
if (sm.find()) {
followName = sm.group(1)!= null
? sm.group(1): sm.group(2);
followKind = "singer";
}
} else if ("tv.danmaku.bili".equals(pkg)
|| "com.tencent.qqlive".equals(pkg)
|| "com.qiyi.video".equals(pkg)
|| "com.youku.phone".equals(pkg)) {
if (fm.find() && (both.contains("更新")
|| both.contains("新一集")
|| both.contains("集"))) {
followName = fm.group(1);
followKind = "drama";
}
}
if (!followName.isEmpty()
&&!xinyuBlocked(places, "follow",
followName)) {
org.json.JSONObject f = ledgerFind(follows,
"name", followName);
if (f == null) {
f = new org.json.JSONObject();
f.put("name", followName);
f.put("kind", followKind);
follows.put(f);
}
ledgerEvent(f, ts, 20L * 3600000L);
org.json.JSONObject sig =
new org.json.JSONObject();
sig.put("ts", ts);
sig.put("kind", followKind);
sig.put("text", "他关注的"
+ ("singer".equals(followKind)
? "歌手 ": "剧 ")
+ followName
+ " 有新动态（照通知原文）："
+ (both.length() > 60
? both.substring(0, 60)
: both));
sig.put("used", false);
signals.put(sig);
while (signals.length() > 10) {
signals.remove(0);
}
added++;
}
} catch (Throwable ignored) {
}
return added;
}

/** 通话记录合并（需 READ_CALL_LOG 权限，无权限
* 静默跳过）：未接来电补进 missedLedger（与通
* 知通道按号+日去重）、去电标记已回拨、通话频
* 次并入常联系人基线（≥2 次往来才立条目）。只
* 读状态与号码/缓存名，永不碰通话内容。 */
private static void mergeCallLog(Context ctx,
SharedPreferences places,
org.json.JSONArray missed,
org.json.JSONArray people) {
android.database.Cursor cur = null;
try {
// v1151: 安全区「通讯录与通话记录读取」门
// （预览定稿）。v1153: 逐项撤掉、只读安全
// v1358（wei 2026-12-23：安全开关取消，AI 总
// 开关开了默认全部给予）：门改读 AI 总开关——
// AI 关时不读通话记录：未接台账与常联系人学习
// 本轮不合并（既有台账原样保留、不清）。
if (!FeatureFlags.aiEnabled) {
return;
}
if (ctx.checkSelfPermission(
"android.permission.READ_CALL_LOG")
!= android.content.pm.PackageManager
.PERMISSION_GRANTED) {
return;
}
long since = System.currentTimeMillis()
- 7L * 86400000L;
cur = ctx.getContentResolver().query(
android.provider.CallLog.Calls
.CONTENT_URI,
new String[]{
android.provider.CallLog.Calls
.NUMBER,
android.provider.CallLog.Calls
.CACHED_NAME,
android.provider.CallLog.Calls
.TYPE,
android.provider.CallLog.Calls
.DATE},
android.provider.CallLog.Calls.DATE
+ " >?",
new String[]{String.valueOf(since)},
android.provider.CallLog.Calls.DATE
+ " ASC");
if (cur == null) {
return;
}
org.json.JSONObject callStats =
new org.json.JSONObject(places.getString(
"callStats", "{}"));
while (cur.moveToNext()) {
String num = cur.getString(0);
String cname = cur.getString(1);
int type = cur.getInt(2);
long ts = cur.getLong(3);
if (num == null || num.isEmpty()) {
continue;
}
org.json.JSONObject st =
callStats.optJSONObject(num);
if (st == null) {
st = new org.json.JSONObject();
callStats.put(num, st);
}
st.put("count", st.optInt("count", 0) + 1);
st.put("lastTs", ts);
if (cname!= null &&!cname.isEmpty()) {
st.put("name", cname);
}
if (type == android.provider.CallLog.Calls
.MISSED_TYPE) {
boolean exists = false;
for (int i = 0; i < missed.length();
i++) {
org.json.JSONObject m =
missed.optJSONObject(i);
if (m!= null && num.equals(
m.optString("number"))
&& dateOfMs(ts).equals(
dateOfMs(m.optLong(
"ts", 0)))) {
exists = true;
if (cname!= null
&&!cname.isEmpty()) {
m.put("name", cname);
}
break;
}
}
if (!exists) {
org.json.JSONObject m =
new org.json.JSONObject();
m.put("number", num);
m.put("name", cname == null
? "": cname);
m.put("ts", ts);
m.put("count", 1);
m.put("returned", false);
m.put("reminded", false);
missed.put(m);
}
} else if (type
== android.provider.CallLog.Calls
.OUTGOING_TYPE) {
for (int i = 0; i < missed.length();
i++) {
org.json.JSONObject m =
missed.optJSONObject(i);
if (m!= null && num.equals(
m.optString("number"))
&& m.optLong("ts", 0) < ts) {
m.put("returned", true);
}
}
}
}
places.edit().putString("callStats",
callStats.toString()).apply();
// 通话频次 ≥2 次且有名字 → 并入常联系人
// 基线（事件以通话时刻记账）。
java.util.Iterator<String> keys =
callStats.keys();
while (keys.hasNext()) {
String num = keys.next();
org.json.JSONObject st =
callStats.optJSONObject(num);
if (st == null || st.optInt("count", 0)
< 2) {
continue;
}
String nm = st.optString("name", "");
if (nm.isEmpty() || xinyuBlocked(places,
"people", nm)) {
continue;
}
org.json.JSONObject pe = ledgerFind(people,
"name", nm);
if (pe == null) {
pe = new org.json.JSONObject();
pe.put("name", nm);
people.put(pe);
}
ledgerEvent(pe, st.optLong("lastTs", 0),
24L * 3600000L);
}
} catch (Throwable ignored) {
} finally {
if (cur!= null) {
try {
cur.close();
} catch (Throwable ignored) {
}
}
}
}

/** 台账结论重算：账单（月样本数+到期日中位）、
* 订阅（间隔中位+下一期+过期摘除）、联系人
* （中位间隔）、购物（间隔中位）。 */
private static void recomputeLedgers(
SharedPreferences places,
org.json.JSONArray bills,
org.json.JSONArray subs,
org.json.JSONArray people,
org.json.JSONArray shops,
org.json.JSONArray watch, long now) {
try {
for (int i = 0; i < bills.length(); i++) {
org.json.JSONObject b =
bills.optJSONObject(i);
if (b == null) {
continue;
}
org.json.JSONArray ev = b.optJSONArray(
"events");
if (ev == null) {
continue;
}
java.util.Set<String> months =
new java.util.HashSet<>();
java.util.List<Integer> doms =
new java.util.ArrayList<>();
for (int j = 0; j < ev.length(); j++) {
long ts = ev.optLong(j);
java.util.Calendar cc =
java.util.Calendar.getInstance();
cc.setTimeInMillis(ts);
months.add(cc.get(
java.util.Calendar.YEAR) + "-"
+ cc.get(java.util.Calendar
.MONTH));
doms.add(cc.get(java.util.Calendar
.DAY_OF_MONTH));
}
java.util.Collections.sort(doms);
b.put("months", months.size());
if (!doms.isEmpty()) {
b.put("dueDay",
doms.get(doms.size() / 2));
}
}
for (int i = subs.length() - 1; i >= 0; i--) {
org.json.JSONObject s =
subs.optJSONObject(i);
if (s == null) {
continue;
}
org.json.JSONArray ev = s.optJSONArray(
"events");
if (ev == null || ev.length() == 0) {
continue;
}
java.util.List<Long> ts =
new java.util.ArrayList<>();
for (int j = 0; j < ev.length(); j++) {
ts.add(ev.optLong(j));
}
java.util.Collections.sort(ts);
java.util.List<Long> ivs =
new java.util.ArrayList<>();
for (int j = 1; j < ts.size(); j++) {
long d = (ts.get(j) - ts.get(j - 1))
/ 86400000L;
if (d >= 20 && d <= 400) {
ivs.add(d);
}
}
if (!ivs.isEmpty()) {
java.util.Collections.sort(ivs);
long iv = ivs.get(ivs.size() / 2);
s.put("intervalDays", (int) iv);
s.put("periods", ivs.size());
s.put("nextTs", ts.get(ts.size() - 1)
+ iv * 86400000L);
// 过期两期未再扣 → 结论失效摘除
long next = s.optLong("nextTs", 0);
if (now > next + iv * 86400000L / 2) {
int miss = s.optInt("misses", 0)
+ 1;
s.put("misses", miss);
if (miss >= 2) {
subs.remove(i);
xinyuCorrect(places, "sub",
s.optString("obj"),
"在册", "摘除",
"two-cycles-missed");
}
} else {
s.put("misses", 0);
}
}
}
for (int i = 0; i < people.length(); i++) {
org.json.JSONObject p =
people.optJSONObject(i);
if (p == null) {
continue;
}
org.json.JSONArray ev = p.optJSONArray(
"events");
if (ev == null) {
continue;
}
p.put("count", ev.length());
java.util.List<Long> ts =
new java.util.ArrayList<>();
for (int j = 0; j < ev.length(); j++) {
ts.add(ev.optLong(j));
}
java.util.Collections.sort(ts);
java.util.List<Double> gaps =
new java.util.ArrayList<>();
for (int j = 1; j < ts.size(); j++) {
gaps.add((ts.get(j) - ts.get(j - 1))
/ 3600000.0);
}
if (!gaps.isEmpty()) {
java.util.Collections.sort(gaps);
p.put("medianGapH",
gaps.get(gaps.size() / 2));
}
}
for (int i = 0; i < shops.length(); i++) {
org.json.JSONObject s =
shops.optJSONObject(i);
if (s == null) {
continue;
}
org.json.JSONArray ev = s.optJSONArray(
"events");
if (ev == null) {
continue;
}
java.util.List<Long> ts =
new java.util.ArrayList<>();
for (int j = 0; j < ev.length(); j++) {
ts.add(ev.optLong(j));
}
java.util.Collections.sort(ts);
java.util.List<Long> ivs =
new java.util.ArrayList<>();
for (int j = 1; j < ts.size(); j++) {
long d = (ts.get(j) - ts.get(j - 1))
/ 86400000L;
if (d >= 2 && d <= 180) {
ivs.add(d);
}
}
if (!ivs.isEmpty()) {
java.util.Collections.sort(ivs);
s.put("intervalDays",
(int) (long) ivs.get(
ivs.size() / 2));
s.put("intervals", ivs.size());
}
}
} catch (Throwable ignored) {
}
}

/** v1246 一次性迁移：美团外卖习惯标题去金额、只留
* 店名/外卖事件、补来源；其他应用带金额/订单状态
* 词/促销 junk 的习惯摘除（矫正留痕 + 拦截不学
* 回）；过去 7 天流水里的美团外卖付款补记进支出
* 账。跑过一次即落旗。 */
private static void migrateShopHabits1246(Context ctx,
SharedPreferences places) {
try {
if (places.getBoolean("shopHabit1246Done", false)) {
return;
}
MoneyLedger.ensureBooks(ctx);
org.json.JSONArray shops = jarr(
places.getString("shopLedger", "[]"));
org.json.JSONObject mem = AiMemory.load(ctx);
org.json.JSONArray habits =
mem.optJSONArray("habits");
if (habits == null) {
habits = new org.json.JSONArray();
mem.put("habits", habits);
}
String[] nonTakeout = {"酒店", "民宿", "机票",
"火车票", "门票", "景点", "单车", "打车",
"买菜", "买药", "跑腿", "充电宝"};
String[] junk = {"养你", "优惠", "红包", "满减",
"立减", "领券", "点击", "查看详情", "促销",
"拼单", "分享"};
boolean shopsChanged = false;
boolean habitsChanged = false;
for (int i = 0; i < shops.length(); i++) {
org.json.JSONObject s = shops.optJSONObject(i);
if (s == null) continue;
String key = s.optString("key");
String label = s.optString("label");
if (key == null || key.isEmpty()) continue;
String pkg = key.contains("|")
? key.substring(0, key.indexOf('|')) : "";
if ("com.sankuai.meituan".equals(pkg)) {
String shop = cleanTakeoutShop(label, "");
boolean looksTakeout =
hasOrderStatusWords(label)
|| label.contains("外卖")
|| label.contains("骑手")
|| label.contains("配送")
|| label.contains("取餐");
boolean isNonTakeout = false;
for (String w: nonTakeout) {
if (label.contains(w)) isNonTakeout = true;
}
if (looksTakeout && !isNonTakeout) {
String newLabel = shop.isEmpty()
? "美团外卖" : "美团外卖 · " + shop;
String newKey = pkg + "|takeout|"
+ (shop.isEmpty() ? "外卖" : shop);
if (!newLabel.equals(label)
|| !newKey.equals(key)) {
for (int j = 0; j < habits.length(); j++) {
org.json.JSONObject h =
habits.optJSONObject(j);
if (h != null && key.equals(
h.optString("shopKey"))) {
String oldText =
h.optString("text");
String newText = "常买：" + newLabel;
if (!newText.equals(oldText)) {
h.put("text", newText);
XinyuEnh.noteCorrection(ctx,
"habits", oldText, newText,
"v1246：美团外卖习惯标题去金额、"
+ "只留店名/外卖事件");
habitsChanged = true;
}
h.put("shopKey", newKey);
XinyuEnh.noteSource(ctx, "habits",
newText, "美团外卖通知");
habitsChanged = true;
}
}
s.put("label", newLabel);
s.put("key", newKey);
shopsChanged = true;
}
continue;
}
// 非外卖美团：落到下面通用分支处理。
}
boolean bad = hasOrderStatusWords(label)
|| !stripAmount(label).equals(label);
if (!bad) {
for (String w: junk) {
if (label.contains(w)) bad = true;
}
}
if (bad) {
for (int j = habits.length() - 1; j >= 0; j--) {
org.json.JSONObject h =
habits.optJSONObject(j);
if (h != null && key.equals(
h.optString("shopKey"))) {
String oldText = h.optString("text");
habits.remove(j);
habitsChanged = true;
XinyuEnh.noteCorrection(ctx, "habits",
oldText, "（矫正后不再记这条）",
"v1246：订单状态原文不当习惯，已摘除");
}
}
xinyuBlock(ctx, "shop", key);
shops.remove(i);
i--;
shopsChanged = true;
} else {
for (int j = 0; j < habits.length(); j++) {
org.json.JSONObject h =
habits.optJSONObject(j);
if (h != null && key.equals(
h.optString("shopKey"))) {
String app = label.contains(" ")
? label.substring(0,
label.indexOf(' ')) : label;
XinyuEnh.noteSource(ctx, "habits",
h.optString("text"),
"通知流水（" + app + "）");
}
}
}
}
if (shopsChanged) {
places.edit().putString("shopLedger",
shops.toString()).apply();
}
if (habitsChanged) {
AiMemory.save(ctx, mem);
}
backfillLedgerPayments(ctx);
places.edit().putBoolean("shopHabit1246Done",
true).apply();
FileLog.i("Xinyu shop habit 1246 migration done");
} catch (Throwable t) {
FileLog.i("Xinyu shop habit 1246 migration fail "
+ t);
}
}

/** v1364: 本轮扫描有新条目进了核验队（进程内标
* 志；扫描结束时由 scanLedgers 发广播叫
* NotificationService 起来校验——扫描每 3 小时
* 一轮，核验不等人手点）。 */
private static volatile boolean sLedgerVerifyQueued1364 =
        false;

/** v1364: 统一通知记账管线入口（前向分流与补记
* 共用）——本地识别一条通知，识别完的进核验队
* 等 AI 校验；不是付款通知返回 false（调用方当
* 没这回事）；金额缺失、内部转账不进队（金额缺
* 失不硬记、内部转账不进收支账）；券提醒标
* suspect 照样进队、AI 判完再决定丢不丢。返回
* true 表示已入队。 */
private static boolean ledgerNotifyCandidate(Context ctx,
        String pkg, String label, String title,
        String text, long ts) {
    try {
        LedgerNotify.Local loc = LedgerNotify.recognize(
                pkg, label, title, text, ts,
                LedgerNotify.smsPackage);
        if (loc == null) return false;
        if (loc.status == LedgerNotify.LOCAL_NO_AMOUNT) {
            FileLog.i("LedgerNotify local=no-amount skip"
                    + " pkg=" + pkg);
            return false;
        }
        if (loc.status == LedgerNotify.LOCAL_SKIP) {
            FileLog.i("LedgerNotify local=skip"
                    + " internal-transfer pkg=" + pkg);
            return false;
        }
        org.json.JSONObject item =
                LedgerVerify.itemFromLocal(loc, pkg, label,
                        title, text, ts);
        if (item == null) return false;
        if (!LedgerVerify.enqueue(ctx, item)) {
            return false;
        }
        sLedgerVerifyQueued1364 = true;
        FileLog.i("LedgerNotify local="
                + LedgerNotify.statusName(loc.status)
                + " shop=" + loc.shop
                + (loc.shopBad.isEmpty() ? ""
                        : " shopBad=" + loc.shopBad)
                + " amt=" + loc.amount
                + " pay=" + loc.pay
                + " payTimeMissing=" + loc.payTimeMissing
                + " cat=" + loc.category
                + " pkg=" + pkg);
        return true;
    } catch (Throwable ignored) {
        return false;
    }
}

/** v1364: 支出/收入补记——过去 7 天流水里的付款与
* 入账通知逐行进核验队；与前向分流共用
* LedgerNotify.recognize，不直接进账，等 AI 校验
* 完再记。美团通知也进队（预览口径：不按平台分
* 路，AI 判重合时合并）。 */
private static void backfillLedgerPayments(Context ctx) {
try {
long now = System.currentTimeMillis();
SimpleDateFormat df = new SimpleDateFormat(
"yyyy-MM-dd", Locale.US);
int added = 0;
for (int back = 0; back < 7; back++) {
String ds = df.format(new java.util.Date(
now - back * 86400000L));
String all = SettingsStore.readTextRobust(
SettingsStore.DIR_PUBLIC
+ "/journal-" + ds + ".txt");
if (all == null) continue;
for (String line: all.split("\\n")) {
if (line.isEmpty()) continue;
String[] p = line.split("\\u0001", -1);
if (p.length < 6) continue;
if ("1".equals(p[5])) continue;
long ts;
try {
ts = Long.parseLong(p[0]);
} catch (Throwable t) {
continue;
}
LedgerNotify.Local loc =
LedgerNotify.recognize(p[1], p[2], p[3], p[4],
ts, LedgerNotify.smsPackage);
if (loc == null) continue;
if (loc.status == LedgerNotify.LOCAL_SKIP) continue;
if (loc.status == LedgerNotify.LOCAL_NO_AMOUNT) {
continue;
}
org.json.JSONObject item =
LedgerVerify.itemFromLocal(loc, p[1], p[2],
p[3], p[4], ts);
if (item == null) continue;
if (LedgerVerify.enqueue(ctx, item)) added++;
}
}
FileLog.i("Xinyu ledger backfill1363 queued=" + added);
} catch (Throwable ignored) {
}
}

/** 购物习惯同步进记忆本习惯组（≥2 个不同日
* 购买才立条目；条目带 shopKey 供删除联动拦
* 截账；一次性购买不沉淀）。 */
private static void syncShopHabits(Context ctx,
SharedPreferences places,
org.json.JSONArray shops) {
try {
org.json.JSONObject mem = AiMemory.load(ctx);
org.json.JSONArray habits =
mem.optJSONArray("habits");
if (habits == null) {
habits = new org.json.JSONArray();
mem.put("habits", habits);
}
boolean changed = false;
for (int i = 0; i < shops.length(); i++) {
org.json.JSONObject s =
shops.optJSONObject(i);
if (s == null) {
continue;
}
org.json.JSONArray ev = s.optJSONArray(
"events");
if (ev == null || ev.length() < 2) {
continue;
}
String key = s.optString("key");
if (xinyuBlocked(places, "shop", key)) {
continue;
}
// v1315: AI 判过不是习惯的，不再同步成标题。
if (s.optBoolean("aiSkip", false)) {
continue;
}
// v1315: AI 判定过的标题按判定写（前缀按 sub、
// label 用 AI 干净标题）；没判定过的先用本地
// label，下面的 ASK 问完下次扫描生效。
// v1316: 标题不再嵌「（已出现 N 次…）」后缀——
// 次数/最近时间/购买周期改存元数据 obs/ts/
// intervalDays；同一条只留一条，后面只更新元
// 数据。App 本身的归常用APP，前缀「常用APP：」。
String prefix = "常买：";
if (s.has("aiTitle")) {
String aiSub = s.optString("aiSub", "常买");
prefix = "常用APP".equals(aiSub)
? "常用APP：" : aiSub + "：";
}
String text = prefix
+ s.optString("label");
boolean found = false;
for (int j = 0; j < habits.length(); j++) {
org.json.JSONObject h =
habits.optJSONObject(j);
if (h!= null && key.equals(
h.optString("shopKey"))) {
if (!text.equals(
h.optString("text"))) {
h.put("text", text);
changed = true;
}
found = true;
break;
}
}
if (!found) {
org.json.JSONObject h =
new org.json.JSONObject();
h.put("text", text);
h.put("shopKey", key);
h.put("since", dateOfMs(
s.optLong("lastTs", 0)));
habits.put(h);
changed = true;
}
// v1246: 来源标清——台账类习惯此前不写来源，
// 记忆本里一律显示“早先记下的（来源未标注）”。
// 美团外卖标通知来源，其他标应用通知来源；
// noteSource 只补来源、不改转正状态。
String src = key.startsWith(
"com.sankuai.meituan|takeout|")
? "美团外卖通知"
: "通知流水（" + s.optString("label", "")
.split(" ")[0] + "）";
XinyuEnh.noteSource(ctx, "habits", text, src);
// v1316: 次数/最近时间/购买周期进元数据（标题
// 不再嵌后缀；同一条只更新元数据，不再反复记）。
XinyuEnh.updateShopMeta(ctx, "habits", text,
ev.length(), s.optLong("lastTs", 0),
s.optInt("intervalDays", 0));
// v1315: 还没 AI 判定过的商家，送分析通道问一
// 次标题（每天每键最多一次；结果回来改 label
// 与记忆本标题，下次扫描生效）。
String today = dateOfMs(System.currentTimeMillis());
if (!s.has("aiTitle")
&& !today.equals(s.optString("aiAskedDay", ""))) {
try {
android.content.Intent ask =
new android.content.Intent(
NotificationService.ACTION_SHOP_TITLE_ASK);
ask.putExtra("key", key);
String pkg = key;
int bar = key.indexOf('|');
if (bar > 0) pkg = key.substring(0, bar);
ask.putExtra("pkg", pkg);
ask.putExtra("label", s.optString("label", ""));
ask.putExtra("text", s.optString("sample", ""));
ctx.sendBroadcast(ask);
s.put("aiAskedDay", today);
FileLog.i("ShopTitle ask key=" + key);
} catch (Throwable ignored) {
}
}
}
if (changed) {
AiMemory.save(ctx, mem);
}
} catch (Throwable ignored) {
}
}

/** 取件台账重建（每次扫描/节流间隙都跑）：信
* 息卡里的 courier 卡（带取件码）= 待取；取件
* 点从卡文案抠地点短语、高德地理编码落坐标
* （无 Key 则点为空、scPickup 打 no-point）；
* 取件点台账统计使用次数，一次性点位 30 天未
* 再现自动摘除（纠正留痕）。 */
private static void rebuildPickups(Context ctx,
SharedPreferences places) {
try {
org.json.JSONArray cards = readInfoCards();
org.json.JSONArray prev = jarr(
places.getString("pickupPending", "[]"));
org.json.JSONArray points = jarr(
places.getString("pickupPoints", "[]"));
org.json.JSONArray pend =
new org.json.JSONArray();
long now = System.currentTimeMillis();
for (int i = 0; i < cards.length(); i++) {
org.json.JSONObject c =
cards.optJSONObject(i);
if (c == null ||!"courier".equals(
c.optString("kind"))) {
continue;
}
String code = c.optString("code", "");
if (code.isEmpty()) {
continue;
}
String hay = c.optString("title") + " "
+ c.optString("sub") + " "
+ c.optString("extra");
String phrase = "";
java.util.regex.Matcher m =
java.util.regex.Pattern.compile(
"([\\u4e00-\\u9fa5A-Za-z0-9·]"
+ "{2,24}(?:驿站|快递"
+ "柜|丰巢|菜鸟|超市|"
+ "门卫|服务站|自提点"
+ "|代收点))")
.matcher(hay);
if (m.find()) {
phrase = m.group(1);
}
org.json.JSONObject o =
new org.json.JSONObject();
o.put("id", c.optString("id"));
o.put("label", c.optString("title")
+ (c.optString("cabinet").isEmpty()
? ""
: " " + c.optString(
"cabinet")));
o.put("point", phrase);
for (int j = 0; j < prev.length(); j++) {
org.json.JSONObject pv =
prev.optJSONObject(j);
if (pv!= null && c.optString("id")
.equals(pv.optString("id"))) {
o.put("reminded",
pv.optBoolean("reminded"));
break;
}
}
if (!phrase.isEmpty()) {
org.json.JSONObject pt = ledgerFind(
points, "name", phrase);
if (pt == null) {
pt = new org.json.JSONObject();
pt.put("name", phrase);
double[] g = geocodeCached(ctx,
places, phrase);
if (g!= null) {
pt.put("lat", g[0]);
pt.put("lon", g[1]);
}
points.put(pt);
}
pt.put("uses",
pt.optInt("uses", 0) + 1);
pt.put("lastTs", now);
o.put("lat", pt.optDouble("lat", 0));
o.put("lon", pt.optDouble("lon", 0));
}
pend.put(o);
}
for (int i = points.length() - 1; i >= 0;
i--) {
org.json.JSONObject pt =
points.optJSONObject(i);
if (pt!= null && pt.optInt("uses", 0)
<= 1
&& now - pt.optLong("lastTs", 0)
> 30L * 86400000L) {
points.remove(i);
xinyuCorrect(places, "pickup",
pt.optString("name"), "在册",
"摘除", "one-off-point-expired");
}
}
places.edit()
.putString("pickupPending",
pend.toString())
.putString("pickupPoints",
points.toString())
.apply();
} catch (Throwable ignored) {
}
}

// ---------- 记忆本总览读口 ----------

/** 「心语学到的」总览（记忆本顶部展示）：哪几
* 类、各自样本/条数、低置信标注、降频结论、
* 纠正笔数——wei 一眼验收管家底细用。 */
public static String xinyuFactsText(Context ctx) {
try {
SharedPreferences places =
ctx.getSharedPreferences(
"flymebobo_places",
Context.MODE_PRIVATE);
java.util.List<String> parts =
new java.util.ArrayList<>();
int wo = places.getInt("workOffUsualMin", -1);
if (wo >= 0) {
parts.add("通常 " + hhmm(wo) + " 下班（"
+ places.getInt("workOffSamples", 0)
+ " 天样本）");
}
int co = places.getInt("commuteOutUsualMin",
-1);
if (co > 0) {
parts.add("去公司约 " + co + " 分钟");
}
int ml = places.getInt("mealLunchUsualMin", -1);
if (ml >= 0) {
parts.add("午饭点 " + hhmm(ml) + "（"
+ places.getInt("mealLunchSamples",
0)
+ " 次样本）");
}
int md = places.getInt("mealDinnerUsualMin",
-1);
if (md >= 0) {
parts.add("晚饭点 " + hhmm(md) + "（"
+ places.getInt("mealDinnerSamples",
0)
+ " 次样本）");
}
int bed = learnedBedtimeMin(places);
if (bed > 0) {
parts.add("通常 " + hhmm(bed % 1440)
+ " 睡");
}
int nb = 0;
org.json.JSONArray bills = jarr(
places.getString("billLedger", "[]"));
for (int i = 0; i < bills.length(); i++) {
org.json.JSONObject b =
bills.optJSONObject(i);
if (b!= null && b.optInt("months", 0)
>= 2) {
nb++;
}
}
if (nb > 0) {
parts.add("账单 " + nb + " 个在册");
}
int ns = 0;
org.json.JSONArray subs = jarr(
places.getString("subLedger", "[]"));
for (int i = 0; i < subs.length(); i++) {
org.json.JSONObject s =
subs.optJSONObject(i);
if (s!= null && s.optInt("periods", 0)
>= 2) {
ns++;
}
}
if (ns > 0) {
parts.add("订阅 " + ns + " 个在册");
}
int np = 0;
org.json.JSONArray people = jarr(
places.getString("peopleLedger", "[]"));
for (int i = 0; i < people.length(); i++) {
org.json.JSONObject p =
people.optJSONObject(i);
if (p!= null && p.optInt("count", 0)
>= 5) {
np++;
}
}
if (np > 0) {
parts.add("常联系人 " + np + " 位");
}
int nw = jarr(places.getString("watchLedger",
"[]")).length();
if (nw > 0) {
parts.add("关注商品 " + nw + " 件");
}
int nk = jarr(places.getString("pickupPoints",
"[]")).length();
if (nk > 0) {
parts.add("取件点 " + nk + " 处");
}
org.json.JSONObject stats =
new org.json.JSONObject(places.getString(
"xinyuFbStats", "{}"));
java.util.Iterator<String> kit = stats.keys();
while (kit.hasNext()) {
String k = kit.next();
org.json.JSONObject o =
stats.optJSONObject(k);
if (o!= null && o.optInt("s", 0)
- o.optInt("i", 0) <= -3) {
parts.add("「" + k
+ "」类被划掉较多、已自动降频");
}
}
int nc = jarr(places.getString(
"xinyuCorrections", "[]")).length();
if (nc > 0) {
parts.add("自动纠正 " + nc + " 笔（见下方）");
}
if (parts.isEmpty()) {
return "";
}
StringBuilder sb = new StringBuilder();
for (int i = 0; i < parts.size(); i++) {
if (i > 0) {
sb.append("；");
}
sb.append(parts.get(i));
}
return sb.toString();
} catch (Throwable t) {
return "";
}
}

    /** v1141: 地点学习读口（给日后主动提醒 /
     * 早报 prep 取用）：下班通常值 + 通勤通常
     * 值拼成一句话；样本不够（<3 天）的段不出
     * 现，全不够回 ""。本版只学与展示、提醒侧
     * 暂不调用，字段口径在此定死。 */
    public static String workFactsText(
            Context ctx) {
        try {
            SharedPreferences places =
                    ctx.getSharedPreferences(
                            "flymebobo_places",
                            Context.MODE_PRIVATE);
            java.util.ArrayList<String> parts =
                    new java.util.ArrayList<>();
            int usual = places.getInt(
                    "workOffUsualMin", -1);
            int offN = places.getInt(
                    "workOffSamples", 0);
            if (usual >= 0 && offN >= 3) {
                parts.add("通常 " + hhmmOfMin(usual)
                        + " 下班（近 14 天 " + offN
                        + " 天样本）");
            }
            int cN = places.getInt("commuteSamples",
                    0);
            if (cN >= 3) {
                java.util.ArrayList<String> cp =
                        new java.util.ArrayList<>();
                int out = places.getInt(
                        "commuteOutUsualMin", -1);
                int hwDur = places.getInt(
                        "commuteHwDurMin", -1);
                int whDur = places.getInt(
                        "commuteWhDurMin", -1);
                int homeArr = places.getInt(
                        "commuteHomeArrUsualMin",
                        -1);
                if (out >= 0) {
                    cp.add("通常 " + hhmmOfMin(out)
                            + " 从家出发");
                }
                if (hwDur > 0) {
                    cp.add("约 " + hwDur
                            + " 分钟到公司");
                }
                if (homeArr >= 0) {
                    cp.add("通常 "
                            + hhmmOfMin(homeArr)
                            + " 到家");
                }
                if (whDur > 0) {
                    cp.add("回程约 " + whDur
                            + " 分钟");
                }
                if (!cp.isEmpty()) {
                    StringBuilder cb =
                            new StringBuilder(
                                    "通勤：");
                    for (int i = 0; i < cp.size();
                            i++) {
                        if (i > 0) {
                            cb.append("，");
                        }
                        cb.append(cp.get(i));
                    }
                    cb.append("（近 14 天 ").append(
                            cN).append(" 天样本）");
                    parts.add(cb.toString());
                }
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts.size(); i++) {
                if (i > 0) {
                    sb.append("；");
                }
                sb.append(parts.get(i));
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

}
