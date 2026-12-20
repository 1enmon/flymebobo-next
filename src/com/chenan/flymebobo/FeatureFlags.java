package com.chenan.flymebobo;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Feature switches for the module APP (v259).
 *
 * The APP (MainActivity) stores each switch in its own
 * SharedPreferences ("flymebobo_features") and broadcasts
 * ACTION_FEATURE_TOGGLE when one flips. This class lives in the
 * SystemUI process: it holds the live flags, reads the initial
 * state from the APP's prefs on start, and updates a flag when a
 * toggle broadcast arrives. BubbleWindow.popCapsule checks these
 * flags before popping anything, so a flipped switch takes effect
 * immediately with no SystemUI restart.
 *
 * All flags default to true: if the prefs cannot be read, every
 * feature keeps working exactly as before.
 */
public class FeatureFlags {

    public static volatile boolean notif = true;
    public static volatile boolean music = true;
    public static volatile boolean dl = true;
    // v989(P4): 韧性三开关（默认全开）——看门狗自救 /
    // NS 假死时 hook 侧兜底撤除 / 药丸续闪守卫。设置
    // 行挂「下载与安装」卡（本批与下载链重设计同批
    // 落地），读写走既有开关通道（prefs + 镜像文件 +
    // FEATURE_TOGGLE），NS 与 hook 侧都现读文件值。
    public static volatile boolean wdRescue = true;
    public static volatile boolean nsFallbackCancel = true;
    public static volatile boolean pillLoopGuard = true;
    public static volatile boolean code = true;
    public static volatile boolean manualRecognize = true;
    // v805: 手动识别拆分——图片入口独立开关 +
    // 文字/图片各自快速思考开关（wei 定：四开关
    // 默认全开；文字入口沿用 manualRecognize 老
    // pref，老用户已存值直接继承）。
    public static volatile boolean manualRecognizeImage = true;
    public static volatile boolean manualTextFast = true;
    public static volatile boolean manualImageFast = true;
    public static volatile boolean scroll = true;
    public static volatile boolean miniwindow = true;
    // v478: 反方向的钟——音乐跑马灯（用户 2026-11-23 定名）。
    // 放音乐时屏幕边缘一圈 LED 灯珠，像 00 年代金立/中天/天语
    // 老按键机机身上的跑马灯：灯珠密密嵌满一圈，追逐、齐闪、
    // 交替、随机闪几个花样轮着来。默认关（用户 2026-11-23
    // “默认关闭”）。只响应开关翻动 + 播放状态；音乐停了就灭。
    public static volatile boolean musicLed = false;
    // v524: 敏感打码——锁屏/录屏/投屏时验证码、取件码只显示
    // 应用名 +「验证码 ••••••」，不露码（用户 2026-11-26
    // 早上定：先做打码，总开关 + 锁屏、录屏/投屏分开关）。
    // 默认全开：隐私功能，开着才是它的本意。
    public static volatile boolean mask = true;
    public static volatile boolean maskLock = true;
    public static volatile boolean maskRecord = true;
    // v526: 普通应用也打码——开启后，敏感场景下普通应用通知
    // 的内容也隐藏（只显示应用名 +「内容已隐藏」）。v845:
    // 默认改开（wei 令：以他导出的配置为新装默认，导出值
    // true；v526 的默认关作废）。验证码/取件码不受这个开关
    // 管，走它们自己的逻辑。
    public static volatile boolean maskApps = true;
    // v530: 场景模式总开关——游戏/视频全屏时通知排队（场景门）。
    // 默认开（保持一直以来的行为）；关掉后 BubbleWindow 的场景
    // 门整体跳过，全屏里通知照常弹，场景例外名单同时失效。
    // v1059: 场景拆成游戏/影视两个子开关后（见 sceneGame /
    // sceneVideo），本字段降为派生总闸 = sceneGame ||
    // sceneVideo——load 与 set 两处统一维护，旧读点（场景门、
    // 场景动画门）语义不变：两个子开关都关才整体不生效。
    public static volatile boolean sceneMode = true;
    // v1059: 游戏模式 / 影视模式子开关（wei 定：场景主卡展
    // 开三子卡、游戏与影视是两个开关、默认都开启、突破名单
    // 共用一份）。守卫 detect 分辨出游戏/影视后按各自开关
    // 放行。迁移：新键无存量时以老 sceneMode 的存量值播种
    // （老开→都开、老关→都关），新装默认都开。
    public static volatile boolean sceneGame = true;
    public static volatile boolean sceneVideo = true;
    // v998: 场景中隐藏呼吸灯——独立开关，默认关。与
    // sceneMode（只管消息排队/突破）脱钩：开着时进场
    // 景（守卫判定 immersive）把呼吸灯藏起来（两形态
    // 都管、含光晕），出场景按 refreshLightDot 现行
    // 规则恢复；关着时场景对呼吸灯零干预。
    public static volatile boolean sceneHideDot = false;
    // v1061: 借道异常主动提醒总开关（默认开）——证
    // 临期/过期、借道断开、连续失败时呼吸灯琥珀双
    // 闪 + 面板告知条；关掉后只剩体检页被动看。评
    // 估在 BorrowAlert（App 进程读 prefs 同键），本
    // 字段供 SystemUI 显示侧（告知条/闪的门）读。
    public static volatile boolean borrowAlert = true;
    // v1061: 夜间也闪灯（默认关）——关时 23:00–7:00
    // 异常只留告知条、不闪灯；开时夜间照常闪。
    public static volatile boolean borrowAlertNight = false;
    // v532: 视频App开关——视频 App（B站/抖音/腾讯视频等）播放
    // 时的播放器通知要不要收成音乐胶囊。音乐识别链路靠的是
    // CATEGORY_TRANSPORT / MediaSession token 这类通用信号，
    // 不分音频视频，所以视频 App 播放目前也会进音乐胶囊。
    // v845: 默认改关（wei 令：以他导出的配置为新装默认，
    // 导出值 false）；关掉后视频 App 的播放不进音乐
    // 胶囊，按普通通知走（判别口径见
    // NotifCollectionHook.isVideoApp / NotificationService
    // .isVideoApp 的内置视频包名集合）。
    public static volatile boolean musicVideo = false;
    // v723: 气泡提示音（v534–v722 的模块自有音效）整个取消
    // （wei 拍板）：相关字段与全部读取点已删。通知到达的
    // 声音改走 OrigSound 原声回放
    // （原通知自带的声音）。旧 prefs 里残留的同名键无人再
    // 读，无害。
    // v540: 自动复制验证码——识别出验证码时自动写剪贴板
    // （v244 起的老行为）。默认开（= 现状）；关掉后验证码
    // 只显示、不复制（BubbleWindow.autoCopyVerifyCode 入口
    // 查这个开关）。取件码本来就不自动复制，不归它管。
    // 开关嵌在「验证码与隐私」卡里（parent=code）。
    public static volatile boolean autoCopyCode = true;
    // v546: 长按菜单——长按普通胶囊约 0.4 秒弹出菜单（快捷
    // 回复为核心，菜单项按通知实际能力自适应出现）。默认开
    // （= 新功能即生效；关掉时长按无反应——v454 起长按本来
    // 就无动作）。开关嵌在「通知气泡」卡里（parent=notif）。
    public static volatile boolean longPressMenu = true;
    // v555: 安静规则三件套（wei 定：整合进安静规则卡，不另开
    // 卡片）——连发突破 / @我突破。两个开关都只
    // 影响场景/静默两个排队闸门的决定，别的路径一律不碰。
    // 连发突破：同一发送者（pkg + 会话标题）5 分钟内连发到
    // 第 3 条时，本要排队的改为直接弹，并把该发送者已排队
    // 的旧条目一并补弹。默认开。计数在 BubbleWindow（SystemUI
    // 侧滚动时间窗，按通知 key 去重防双投递重复计数）。
    public static volatile boolean burstBreak = true;
    // @我突破：通知标题+正文命中 @ 模式（@我/有人@我/@了你
    // 等，含全角＠）时，本要排队的直接弹。默认开。
    public static volatile boolean mentionBreak = true;
    // 轻气泡是唯一模式（经典模式已整体下线）：此字段恒为
    // true——字段与全部下游读点保留不动（经典分支自然走
    // 不到、回滚只需改回这一处），加载/切换路径一律强制
    // true，旧 prefs / 镜像里的 false 残值不再生效（与
    // lightSlimDot v784、lightSummonSwipe v786 同款硬接线）。
    public static volatile boolean lightMode = true;
    // v572: 轻气泡黑 / 白双模式（wei 定）——false = 黑色
    // 模式（深色面板/药丸，现行长相）；true = 白色模式
    // （白底 + 黑色描边，文字转深色）。布尔键
    // "lightPanelWhite"，文件镜像同 lightMode 口径。
    // v1125（wei 定版「去掉原来的黑白模式」）：黑/白
    // 分段取消——曜石/月白已是通用皮肤里的深/浅两
    // 款，底色选择统一由通用皮肤选中款承担。本字
    // 段自此只是【派生缓存】：值恒由当前选中通用
    // 皮肤的 lightSide 派生（曜石/深海/星夜=深、
    // 月白/青岚/睡莲=浅，与 v1124 字色声明定侧一
    // 致），在 load 与 applyCommonSkinSelection 两
    // 处统一回填；消费点一律走 panelWhite() 派生，
    // 不再有独立模式值。存量键 "lightPanelWhite"
    // 只在 load 迁移时读一次（见 load 内 v1125 迁
    // 移段），之后无人再写。
    public static volatile boolean lightPanelWhite = false;

    /** v1125: 面板深浅的唯一判定——由当前选中通
     * 用皮肤的 lightSide 派生。选中款为空（迁移前
     * 的瞬时态）回落派生缓存字段。全部消费点（
     * BubbleWindow.lpWhite 等）走本派生。 */
    public static boolean panelWhite() {
        FestSkin.Skin cs = FestSkin.commonById(
                commonSkin);
        if (cs != null) {
            return cs.lightSide;
        }
        return lightPanelWhite;
    }

    /** v1125: 通用皮肤选中款的统一写入（字段层）：
     * 落选中款 + 按其 lightSide 回填派生缓存。广播
     * 接收（XposedEntry）与加载迁移共用，保证两进
     * 程派生一致。 */
    public static void applyCommonSkinSelection(
            String id) {
        commonSkin = parseCommonSkin(id);
        FestSkin.Skin cs = FestSkin.commonById(
                commonSkin);
        if (cs != null) {
            lightPanelWhite = cs.lightSide;
        }
    }
    // v578: 轻气泡「音乐卡片」总开关（wei 定名）——默认开：
    // 开了音乐显示在收纳面板的卡片里；关了不显示卡片，
    // 音乐按普通通知收纳。布尔键 "lightMusicCard"，文件
    // 镜像同 lightMode 口径。
    public static volatile boolean lightMusicCard = true;
    // v865: 音乐卡光幕（wei 定，预览 yin-le-qia-chang-
    // pian-ji-yu-lan 定版）——开了音乐卡渲染成无底
    // 座、无背景板的光幕形态；关了回现行音乐卡。默
    // 认开。布尔键 "lightMusicScreen"，文件镜像同
    // lightMusicCard 口径。
    public static volatile boolean lightMusicScreen = true;
    // v886: 「隐藏通知栏音乐卡」已按 wei 令整项删除
    // （他判没效果、「不做了」）——开关/钩子/NS 自撤
    // 路径全摘，勿再加回。
    // v879: 飘音符（wei 定，两开关各默认关）——
    // 面板打开且音乐在播时，面板里挂一层飘层（在所
    // 有卡片之后、只在卡间空当露面）：musicFloatCard
    // = 音符只在音乐卡周围飘；musicFloatAll = 音符在
    // 整个面板飘（与 Card 同开时以 All 的范围为准）。
    // 布尔键 "musicFloatCard"/"musicFloatAll"，文件
    // 镜像同 lightMusicCard 口径。
    // v891: 飘歌词（原第三开关 musicFloatLyric）按
    // wei 令整项删除——字段/set/load 与面板飘层的歌
    // 词粒子一并摘除，勿再加回。
    public static volatile boolean musicFloatCard = false;
    // v914: wei 定「飘音符 · 全卡」默认改开（出厂
    // 默认 true，已存值不覆盖）；音乐卡那颗仍默认关。
    public static volatile boolean musicFloatAll = true;
    // v886: 歌词药丸飘音符（wei 定，默认关）——词跟
    // 随药丸在边缘亮着时，小音符在药丸里外轻飘（与
    // 面板飘层同一套视觉语言）。生命周期三态（wei
    // 定版）：播放 = 飘；暂停 = 冻在原地、保持可见；
    // 音乐结束 = 才淡出消散。布尔键 "lyricPillFloat"，
    // 文件镜像同 lightMusicCard 口径。
    public static volatile boolean lyricPillFloat = false;
    // v969: 歌词渐变流转（wei 点名，默认关）——词跟
    // 随歌词药丸的文字改吃六色渐变流转着色（与细边
    // 流转同调色板、同相位口径，节奏跟呼吸周期等
    // 比），且明暗跟呼吸灯同周期起伏（流转+呼吸双
    // 叠加）。只染歌词药丸文字；面板歌词行与光幕卡
    // 歌词行不动。布尔键 "lyricFlow"，文件镜像同
    // lightMusicCard 口径。
    public static volatile boolean lyricFlow = false;
    // v970: 歌词胶囊流光边框（wei 点名，默认关）——
    // 词跟随歌词药丸的边框改吃六色渐变流光（与
    // lyricFlow 同调色板、同相位口径，节奏跟呼吸
    // 周期等比、明暗同周期起伏）。与歌词渐变流转
    // （染文字）互相独立、可单独开也可同开。只动
    // 歌词药丸边框；面板歌词行与光幕卡歌词行不
    // 动。布尔键 "lyricBorderFlow"，文件镜像同
    // lightMusicCard 口径。
    public static volatile boolean lyricBorderFlow = false;
    // v873: 弹出通知跟随呼吸灯（wei 定，默认开）——
    // 开：所有边缘药丸（到达/AI 摘要/今日心语/主动
    // 提醒/早报/歌词/消息提醒/副药丸，共用 Bubble
    // Window 的 lightPill 一条通道）的纵向锚点跟呼
    // 吸灯当前位置走（拖动/滑杆改位都实时跟随）；
    // 关：药丸按 lightPillY 独立落位。左右（贴哪
    // 边）恒跟呼吸灯同边、不吃本开关（药丸与呼吸
    // 灯本就同窗同侧）。布尔键 "pillFollowDot"，
    // 文件镜像同 lightMusicCard 口径。
    public static volatile boolean pillFollowDot = true;
    // v873: 弹出通知独立位置（药丸顶边占屏高比例
    // 文本，字符串 prefs + 文件镜像，同 lightDotY
    // 通道）——跟随关时生效，跟随开时设置页滑杆置
    // 灰。空 = 回默认 0.122（与呼吸灯出厂默认同
    // 高，关掉跟随药丸不跳位）。
    public static volatile String lightPillY = "";
    // v877: 普通到达药丸「气泡显示」三档（wei 定：
    // 与 AI 那边同名同款，挂「面板卡片」卡）——
    // always = 一直闪到打开面板为止（论坛用户要的
    // 强提醒形态，但不叫强提醒）；few = 现行行为
    // （闪一轮约 11 秒自己落回）；never = 边缘不
    // 闪、只收纳 + 角标。字符串键 "pillShow"，编
    // 码与 aiSummaryShow 同（always/few/never），
    // 默认 few —— 现有用户行为一字不变。走镜像
    // 文件 + FEATURE_TOGGLE 的 show extra 通道
    // （同 aiSummaryShow 口径）。射程 = 到达闪通
    // 道（flashLightPill + 消息提醒药丸，两者共用
    // lightFlashKey 一条命）。
    public static volatile String pillShow = "few";
    // v911: 呼吸灯角标样式二选一（wei 定：原版数字
    // 角标加回来、默认数字，与 v869 的红点在设置里
    // 选）——字符串键 "badgeStyle"，编码 num = 数字
    // （原版小一号：高 13dp / 字 8sp，计数照原版：
    // 收纳栈条数、>9 显 9+）；dot = 红点（v869 的
    // 5dp 纯红点，一字不变）。走镜像文件 +
    // FEATURE_TOGGLE 的 show extra 通道（同 pillShow
    // 口径），位置/显隐规矩（v632）不变。
    public static volatile String badgeStyle = "num";
    // v877: 通知叠加（wei 定，默认关）；v893 改并
    // 入一颗药丸（wei 定版）——开：多条到达并进同
    // 一颗主药丸（图标牌堆 + 最新条文字，最多 3
    // 条）；关：现行行为（主药丸一条、后来者顶
    // 替）。布尔键 "pillStack"，文件镜像同
    // lightMusicCard 口径。
    public static volatile boolean pillStack = false;
    // v1026: 连发合并（wei 预览定版，默认开）；
    // v1037: 开关改名「同应用折叠」——面板侧改
    // 同应用折叠（同 pkg ≥2 条即成簇、不再要求
    // 30 秒链 ≥3）；边缘药丸侧仍是连发合并（30
    // 秒链 ≥3 出汇总药丸），随同一开关一起关。
    // 只管展示层（到达账/消息提醒/语音播报一字
    // 不动），信息卡与带码条目不参与。布尔键
    // "burstMerge"（键名不变、存量值不丢），文
    // 件镜像同 pillStack 口径。
    public static volatile boolean burstMerge = true;
    // v900: 通知卡大卡模式（wei 预览定版，默认关）
    // ——面板普通通知一条一张大卡（高 = 2 倍普通
    // 行高、图标 50dp、标题 17.5 粗、正文 15、塞
    // 不下滚动播放、同屏最多 3 张）。布尔键
    // "lightNotifBigCard"，文件镜像同 pillStack
    // 口径（SettingsStore.saveAll 通用落盘）。
    public static volatile boolean lightNotifBigCard = false;
    // v840: lightDotGlow（呼吸灯边缘发光）已随开关审
    // 计 §5 清理——发光本体 v828 已按 wei 令取消、设
    // 置行已删，字段/set/load 与唯一读点（细贴边恒
    // 先 return 的不可达分支）一并摘除，键正式退役。
    // v673: 细贴边呼吸灯——开了小签换成 4dp 宽、56dp
    // 长的贴边细条，光晕同步调淡。布尔键
    // "lightSlimDot"，文件镜像同 lightDotGlow 口径。
    // v784: wei 拍板去掉小签形态（「小签没有细的好
    // 看」+ 小签触摸扩区吃视频亮度手势）——呼吸灯只
    // 留细贴边一种。此字段自 v784 起恒为 true：字段
    // 与全部下游读点保留不动（小签分支自然走不到、
    // 回滚只需改回这一处），设置里的形态开关已删，
    // 加载/切换路径也一律强制 true，旧 prefs 残值
    // 不再生效。
    // v876: wei 令把小签加回来当形态选项——本键恢
    // 复真值直收（true=细边、false=小签），设置页
    // 「呼吸灯形态」chips 写它。默认值仍是 true
    // （细边）：v784 之后装机的用户没有这个键、落
    // 到默认即细边，老用户读到的残值就是他当年最
    // 后选的形态，现有用户形态不变。
    public static volatile boolean lightSlimDot = true;
    // v883: 呼吸灯光效（wei 令给小签的光晕加个开关）
    // ——只管小签形态的径向光晕（syncLightGlow 在非
    // 细边分支里读它，关了签只剩本体）；细边恒无光
    // 晕（v828 口径不变、与本开关无关，设置行也只
    // 在选了小签时才出现）。布尔键 "lightTabGlow"，
    // 默认开，文件镜像同 lightSlimDot 口径。
    public static volatile boolean lightTabGlow = true;
    // v596: 呼吸灯常亮开关（wei 点名）——v597 定正语
    // 义：常亮 = 一直显示（栈空也不隐藏），不是不呼
    // 吸；呼吸与发光都照旧。v845: 默认改开（wei 令：
    // 以他导出的配置为新装默认，导出值 true）。布尔
    // 键 "lightDotSteady"，文件镜像同 lightDotGlow
    // 口径。
    public static volatile boolean lightDotSteady = true;
    // v631: 消息提醒（wei 定版）——消息类应用到达时形
    // 象药丸报「X 给你发消息了」，取代该应用的到达闪；
    // msgRemindContent 子开关决定带不带内容（默认不带）。
    public static volatile boolean msgRemind = true;
    // v845: 带内容默认改开（wei 令：以他导出的配置为
    // 新装默认，导出值 true；v631 的默认关作废。打码
    // 的消息永不带内容那条红线不变）。
    public static volatile boolean msgRemindContent = true;
    // v653: 保留原通知（wei 转达用户需求）——开了之后
    // 被收纳的通知在通知栏也留一份，音乐/下载同理；
    // 默认关，保持现行「收进来就藏」的干净口径。
    // v841: 这个静态（以及 notif / dl）自重写起只剩
    // UI 显示用途——一切裁决走 KeepDecision + 裁决点
    // 现读（NS 读 prefs、SystemUI 读镜像文件），禁止
    // 再拿静态值做裁决（广播维护的静态会与落盘分裂，
    // 四轮补丁的病根）。
    public static volatile boolean keepOriginal = false;
    // v655: 今日卡（面板顶部常驻）与边缘滑动呼出。
    public static volatile boolean lightTodayCard = true;
    // v840: lightSummonSwipe（边缘滑动呼出）已随开
    // 关审计 §5 清理——呼出带 v786 改常开后全仓无消
    // 费点，字段/set/load 一并摘除，键正式退役（呼
    // 出带常开行为不变，守卫早已摘除）。
    // v772: 「中段分页卡片」开关下线（wei：「不做分离
    // 式了，就保留这一种」）——分页是唯一布局，原开
    // 关的键不再读取，旧 prefs 值忽略。

    // v600: 轻气泡 AI 助手（wei 定：收纳摘要 + 语义打
    // 标进轻气泡，DeepSeek 预设、自带 Key）——总开关
    // 默认开（v1239 wei 定，supersede v845「恒默认关」
    // 口径）；摘要/打标子开关默认开（依附总开关）。
    // Key 只存 App 进程私有 prefs（flymebobo_ai），
    // 不进本类（SystemUI 不碰 Key）。
    public static volatile boolean aiEnabled = true;
    public static volatile boolean aiSummary = true;
    // v1268: 场景心语 AI 开关（aiCls_scene）的 SystemUI
    // 镜像——通知播报润色在 SystemUI 侧先判这道门
    // （App 进程侧读 XinyuCls.polishOn，同键同口径；
    // 拨动走 FEATURE_TOGGLE 的 aiCls_scene 分支）。
    public static volatile boolean aiClsScene = true;
    // v1151: 安全区两级显形（wei 定，取代 v1096
    // 的点版本号 7 次隐秘解锁——暗门整套取消）。
    // v1153: wei 改定，九项逐项开关全部撤掉、叠
    // 成一个安全开关（覆盖 v1151 逐项设计）：
    // safetyMaster = 安全开关，默认开。开 = 防
    // 护状态：九类敏感能力（原九项清单范围）整
    // 体锁定——功能页对应开关不显形、消费点不
    // 放行；关 = 先过强制 10 秒风险告知（总闸定
    // 稿文案）、确认后九类能力整体开放（功能页
    // 全显形可用，各功能自己的日常开关照常管自
    // 己）；关→开恢复防护不弹、无摩擦。九项的
    // 消费点门控自此只读这一个开关（原逐项键
    // secAiOut / secVcodeAi / secVcodeSpeak /
    // secCallerId / secDataVia / secContacts /
    // secLocation / secUsage / secCfgKeys 全部
    // 退役：字段、set/load 分支、UI 行一并摘除，
    // load 里仅为存量承接判定只读一次）。
    // v1184: wei 定版——只把「AI 素材外送」一
    // 类拿出安全开关：借道与自带 Key 两条 AI
    // 腿的 safety 拦点摘除，摘要/打标/心语等
    // AI 生成不再读本开关（AI 总开关照旧管）。
    // 其余八类（验证码兜底/播报、黄页、通讯录
    // 与通话记录、位置采样、使用采样、配置共
    // 享带钥匙、数据走主设备）门控一字未动；
    // 落盘值与承接推导不变。
    public static volatile boolean safetyMaster =
            true;
    // v1153: 存量承接标记——v1151 时代九项逐项
    // 全开的用户，升级后 safetyMaster 初值承接
    // 为关（已开放，不夺已有），本标记置 true 供
    // 安全区灰字注明状态来源；用户亲手拨过安全
    // 开关后由 UI 侧清 prefs 标记、本字段不再置。
    public static volatile boolean
            safetyOpenInherited = false;
    private static boolean safetyInheritLogged =
            false;
    // v1096: 验证码 AI 兜底（默认关）——本地提码
    // 没提出、且红线谓词判像验证码类时，才把文本
    // 送当前所选 AI 通道提取一次；提出后与本地码
    // 同一下游。其余红线不变（不播报归播报开关
    // 管、不进记忆本、不打标沉淀）。
    public static volatile boolean aiVcodeFallback =
            false;
    // v991: 语音播报（wei 定版）——总开关默认关；锁屏
    // 播报默认开（关 = 锁屏时不念、解锁也不补）；借道
    // 优先默认开（先借 Aicy 云端音色、失败/超时自动
    // 回退系统 TTS；关 = 只用系统 TTS）。范围四档 =
    // 现有出声节点逐个一颗：普通通知 / 消息提醒 /
    // 主动提醒 / 下载完成，默认全开（依附总开关）。
    // v1249: AI 摘要 / 今日心语 / 早报三档已合进
    // voiceCls_*（同路两道门只留一套，见 load 迁
    // 移）；v1254：voiceCls_* 8 键＋voiceScopeNudge
    // 再合进 voiceXinyu／voiceSummary（见 load 迁
    // 移）。判定全在 VoiceAnnouncer（SystemUI
    // 侧），NS 不读这些键。
    public static volatile boolean voiceAnnounce = false;
    public static volatile boolean voiceLockScreen = true;
    public static volatile boolean voiceBorrow = true;
    public static volatile boolean voiceScopeArrival = true;
    public static volatile boolean voiceScopeMsg = true;
    // v1254: voiceScopeNudge 已合进 voiceXinyu
    // （做法 A：NODE_NUDGE 漏斗总闸随心语发声走；
    // 字段/apply/load 三份一并清掉，见 migrate-
    // VoiceSwitches1254）。
    public static volatile boolean voiceScopeDownload = true;
    // v1000: 语速/音调（wei 点名加滑杆）——倍率以字
    // 符串存键 "voiceRate"/"voicePitch"（镜像/
    // FEATURE_TOGGLE 同 lightBreathPeriodMs 口径，
    // 广播带 rate/pitch extra）。语速 0.5–2.0、默
    // 认 1.0；音调 0.6–1.4 步进 0.2、默认 1.0。消
    // 费在 VoiceAnnouncer 每次发声时现读（改完下
    // 一条即生效、不用重启）：直连按 AicyDirectTts
    // 的实锤映射换算 speech_rate / pitch，系统
    // TTS 回退走 setSpeechRate / setPitch。
    public static volatile float voiceRate = 1.0f;
    public static volatile float voicePitch = 1.0f;
    // v1002: 音色（wei 令试字节公开音色库在 Aicy
    // 网关上认不认）——字符串键 "voiceSpeaker"
    // 存 speaker ID（镜像/FEATURE_TOGGLE 同语速
    // 口径，广播带 speaker extra）。默认微微（唯
    // 一真机验通的一款）；候选表是字节豆包 2.0
    // 公开名单（uranus 代）+ 网关自家的云舟
    // （jupiter），网关认不认逐款靠真机试听清点
    // （直连日志带 speaker 与结果）。消费在
    // AicyDirectTts 每次发声时现读；系统 TTS 回
    // 退不分音色（回退了就是没认，一听便知）。
    public static final String VOICE_SPEAKER_DEFAULT =
            "zh_female_vv_uranus_bigtts";
    public static final String[] VOICE_SPEAKER_NAMES = {
            "微微", "云舟", "小何", "知性灿灿", "邻家女孩",
            "甜美小源", "甜美桃子", "爽快思思", "撒娇学妹",
            "清新女声", "魅力女友", "流畅女声", "高冷御姐",
            "温柔淑女", "开朗姐姐", "樱桃丸子", "婆婆",
            "云舟2.0", "小天", "刘飞", "儒雅逸辰",
            "少年梓辛"};
    public static final String[] VOICE_SPEAKER_IDS = {
            "zh_female_vv_uranus_bigtts",
            "zh_male_yunzhou_jupiter_bigtts",
            "zh_female_xiaohe_uranus_bigtts",
            "zh_female_cancan_uranus_bigtts",
            "zh_female_linjianvhai_uranus_bigtts",
            "zh_female_tianmeixiaoyuan_uranus_bigtts",
            "zh_female_tianmeitaozi_uranus_bigtts",
            "zh_female_shuangkuaisisi_uranus_bigtts",
            "zh_female_sajiaoxuemei_uranus_bigtts",
            "zh_female_qingxinnvsheng_uranus_bigtts",
            "zh_female_meilinvyou_uranus_bigtts",
            "zh_female_liuchangnv_uranus_bigtts",
            "zh_female_gaolengyujie_uranus_bigtts",
            "zh_female_wenroushunv_uranus_bigtts",
            "zh_female_kailangjiejie_uranus_bigtts",
            "zh_female_yingtaowanzi_uranus_bigtts",
            "zh_female_popo_uranus_bigtts",
            "zh_male_m191_uranus_bigtts",
            "zh_male_taocheng_uranus_bigtts",
            "zh_male_liufei_uranus_bigtts",
            "zh_male_ruyayichen_uranus_bigtts",
            "zh_male_shaonianzixin_uranus_bigtts"};
    public static volatile String voiceSpeaker =
            VOICE_SPEAKER_DEFAULT;
    // v1154: 自带 Key 通道语音的非密镜像四值（真
    // 配置住 App 进程 flymebobo_ai 的 aiTtsModel/
    // aiTtsVoice/aiTtsClones + aiBase/aiKey）——
    // SystemUI 不碰 Key（v600 口径），VoiceAnnouncer
    // 只凭这四值判「自带 Key 语音可不可用」与打回
    // 执：aiTtsReady = App 进程按「Key 非空 + 地址
    // 非空」算好的就绪位，经 SettingsStore.sync-
    // AiTtsMirror 外科同步进镜像文件、load 时读。
    // 合成动作回 App 进程做（OwnKeyTtsBridge），
    // 本类不存 Key、不存克隆名单（名单只在 App 进
    // 程的设置页与合成侧用）。
    public static volatile String aiTtsBase = "";
    public static volatile String aiTtsModel =
            OwnKeyTts.MODEL_DEFAULT;
    public static volatile String aiTtsVoice =
            OwnKeyTts.VOICE_DEFAULT;
    public static volatile boolean aiTtsReady =
            false;
    // v1156: 语音播报委托主设备的启用态（数据走
    // 主设备·语音腿）——与 aiTts 四值同路：App
    // 进程的 CfgShare 按「本机是从设备 + 安全关」
    // 算好、经 SettingsStore.syncCfgShareMirror
    // 同步进镜像、load 时读。VoiceAnnouncer 只
    // 凭它决定播报先走委托腿；链路在不在、主设
    // 备应不应答由 App 进程接单时实时判，委托不
    // 成回落本机腿序（借道→自带 Key→系统）。
    public static volatile boolean ttsViaPrimary =
            false;
    // v1011: 普通通知播报详细程度（wei 定三档，
    // 句式为来源打头的成句播报）——字符串键
    // "voiceNormalDetail"（镜像/FEATURE_TOGGLE
    // 同音色口径，广播带 detail extra）。app =
    // 只报来源（v1189 起转告腔「{应用名}来消息
    // 了」；同应用连来多条在播报队列里合并成
    // 「{应用名}来了 N 条消息」只念一次）；
    // title = 「{应用名}那边说，{标题}」（v1189
    // 起，原「提醒你，{标题}」）、不念正文；
    // full = 标题
    // 是人走「{应用名}里，{标题}说，{正文}」、
    // 是事由走「{应用名}提醒你，{标题}，{正
    // 文}」。默认 full。消费在 BubbleWindow.
    // speakArrival 每次组词时现读本字段；只管
    // 普通到达节点，其余播报节点（消息提醒/摘
    // 要/心语/主动提醒/早报/下载）不受此档位
    // 影响。
    public static volatile String voiceNormalDetail =
            "full";
    // v1029: 只在戴耳机时播报（wei 定版）——开关默
    // 认关；关 = 现行行为照常播；开 = 自动播报只在
    // 耳机连着时才出声，没连耳机一律不播（试听是
    // 用户主动点的，不受此门限制）。判定在
    // VoiceAnnouncer 出口漏斗（与锁屏门同层），出
    // 声前现查音频输出设备、排队条目真正出声时再
    // 查一次。
    public static volatile boolean voiceHeadphoneOnly =
            false;
    // v1085: 到家破例开关（wei 令加，原 v1030 破例
    // 无开关）——默认开 = v1030 现行行为（耳机门开
    // 着时人在熟地方照常外放）；关 = 取消破例、在
    // 家也按耳机门原判。判定在 VoiceAnnouncer
    // .headphoneGatePass，与耳机门同漏斗现读本字段。
    public static volatile boolean voiceHomeBypass =
            true;
    // v1143: 到家扬声器与耳机解绑（wei 定改，覆
    // 盖 v1137/v1138 的耦合口径）——voiceHome-
    // Speaker 是独立家规的闸：判定在家 → 播报强
    // 制走扬声器，与耳机门开没开无关。存量取值
    // 一次性从 voiceHomeBypass 迁移（load 时新键
    // 缺席则读旧键值，见下方 load 处）。旧
    // voiceHomeBypass 字段保留只为迁移读值，本
    // 版起无人再以它判出口。
    public static volatile boolean voiceHomeSpeaker =
            true;
    private static volatile boolean
            voiceHomeSpeakerMigratedLogged;
    // v1181: 面板手动开关常驻（wei 令）——默认
    // 关 = v1179 现行口径（面板底条出口片只在
    // 插着耳机时出现）；开 = 出口片常驻显示、
    // 不论插没插耳机。只管显形，片的点按行为
    // 与出口优先级一字不动。消费在
    // BubbleWindow.buildLightCountsStrip 建片
    // 判定（可见性 = 本键 || 插着耳机）。
    public static volatile boolean
            voiceChipAlways = false;
    // v1193: 构建味标记（发版口径，wei 15:40–
    // 15:43 连定）——仓库源码恒 false；build 脚
    // 本只在 release 味的构建副本里翻成 true
    // （与 COLLECTION_ALL_UNLOCKED 的自用翻转
    // 同族、方向相反；运行时不许有任何写入
    // 方）。消费点三处：① MainActivity「数据与
    // 关于」三个测试行（到家提醒测试/主设备委
    // 托回放测试/原通知音效测试）与到家判定测
    // 试组七个开关行的显形守卫——release 不渲
    // 染，常量假分支由 javac 整段消除、行标题
    // 不进 release dex（构建脚本有 dex 标题断
    // 言把关）；② TestFlagsFile.refresh 的
    // release 短路（判定测试标记一律按启用解
    // 析、判定恒全启用）。selfuse 味全 false，
    // 行为与此前一字不差。
    public static final boolean RELEASE_FLAVOR =
            false;
    // v1167: 到家播报冷却开关（wei 定，临时先
    // 行）——默认开 = 现行 2 小时冷却；关 =
    // VoiceAnnouncer.checkHomeArriveRemind 跳
    // 过冷却闸、每次到家边沿都报（其余闸门照
    // 旧）。行在「数据与关于 › 到家判定测试」。
    public static volatile boolean
            voiceHomeRemindCooldown = true;
    // v1237: 到家问候总开关（wei 补：到家问候页首加总
    // 开关，默认开）——开＝到家问候启用；关＝不到家问
    // 候，到家问候管线全停（判定取证/预生成/冷却/播
    // 报，见 VoiceAnnouncer.checkHomeArriveRemind
    // 与 deliverHomeRemind、NotificationService.
    // handleHomeGreetPrep）。共享判定引擎（基站会
    // 话/证明态）不停——播报出口、判定状态、心语位
    // 置场景还靠它。v1142 撤掉的独立开关是旧字段
    // voiceHomeArriveRemind（已退役），本键是新键。
    public static volatile boolean voiceHomeHello =
            true;
    // v1167: 判定测试开关组（wei 定，默认全开
    // = 现行行为，存量无感）：verdictEnabled
    // 关 = verdictEval 一律回 UNKNOWN；四组证
    // 据开关 verdictEvGps/Wifi/Cell/Bt 关 =
    // 该组不取数不投票、ev 记 off；verdict-
    // Quorum2of4 关 = 1 取 1 仲裁（任一 Y 即
    // 在家、气压破局不触发、确信出门严口径不
    // 变）。判定在 VoiceAnnouncer.verdictEval
    // 现读本组字段。行在「数据与关于 › 到家
    // 判定测试」。
    public static volatile boolean verdictEnabled =
            true;
    public static volatile boolean verdictEvGps =
            true;
    public static volatile boolean verdictEvWifi =
            true;
    public static volatile boolean verdictEvCell =
            true;
    public static volatile boolean verdictEvBt =
            true;
    public static volatile boolean
            verdictQuorum2of4 = true;
    // v1142: 到家提醒独立开关已撤（wei 定：这些
    // 不加开关）——voiceHomeArriveRemind 字段整套
    // 退役；到家提醒只随主动提醒总闸（aiNudge，
    // 触发侧 VoiceAnnouncer 直读 features 偏好）
    // + 到家破例 + 播报链既有门控走，见
    // VoiceAnnouncer.checkHomeArriveRemind。
    // v1096: 验证码播报（隐秘行，默认关）——开 =
    // 验证码与普通通知完全同等待遇走正常播报全
    // 管线（来源档位 / 耳机门 / 免打扰 / 场景等
    // 既有闸照常过）；关 = 维持现行「验证码永不
    // 播报」（speakArrival 结构化前置门 +
    // VoiceAnnouncer 文本红线两道）。判定在
    // BubbleWindow.speakArrival 与 Voice-
    // Announcer 漏斗现读本字段。
    public static volatile boolean voiceVcodeSpeak =
            false;
    // v1091: 播报出口手动选择（字符串键
    // "voiceOutletManual"）——面板出口片点按落
    // 下。wei 定「手动优先、自动靠后」：手动在
    // 场时播报门按手动定出口，到家破例只在未设
    // 时自动定；清零走面板恢复钮或设置页拨耳机
    // 门/到家开关（回自动）。
    // v1182: 取值三类（wei 定死单钮两态）——
    // "" = 未设/自动、"speaker" = 手动钉扬声
    // 器、"headphone" = 手动钉耳机（= 手动进
    // 入仅耳机播报同一套门：指定耳机扫描、没
    // 耳机不出声，由手动值触发，不另造耳机逻
    // 辑；只经面板手动片状态钮到达）。旧存值
    // 同名直迁。本键收编 v1089 的 voiceHome-
    // Suppress 压制布尔——旧压制在场等价于
    // 「在家手动选了耳机」，load 时一次性折
    // 算迁移，此后旧键不再读。判定在
    // VoiceAnnouncer 出口漏斗现读本字段。
    public static volatile String voiceOutletManual =
            "";
    // v1029: 指定耳机（字符串键 "voiceHeadphone-
    // Addr"/"voiceHeadphoneName"，镜像/FEATURE_
    // TOGGLE 同音色口径，广播带 addr/name extra）。
    // addr 为空 = 任何耳机（有线/蓝牙/USB 任一耳
    // 机连着都算）；addr 非空 = 只有连上这一副蓝
    // 牙耳机才算数。选择页 VoiceHeadphoneActivity
    // 落盘，VoiceAnnouncer 每次判定现读本字段。
    public static volatile String voiceHeadphoneAddr =
            "";
    public static volatile String voiceHeadphoneName =
            "";

    /** v1011: 详细程度解析：只认 app/title，其
     *  余（含 null/坏值）一律回 full。 */
    public static String parseVoiceNormalDetail(
            String raw) {
        if (raw != null) {
            String v = raw.trim();
            if ("app".equals(v) || "title".equals(v)) {
                return v;
            }
        }
        return "full";
    }

    /** v1091: 出口手动选择解析：只认
     *  speaker/headphone，其余（含 null/空串）
     *  一律回 ""（未设 = 自动）。v1182 中间稿
     *  的 mute 值已作废（wei 改定不用静音），
     *  万一有残留串经本函数折回未设。 */
    public static String parseVoiceOutletManual(
            String raw) {
        if (raw != null) {
            String v = raw.trim();
            if ("speaker".equals(v)
                    || "headphone".equals(v)) {
                return v;
            }
        }
        return "";
    }

    /** v1002: 音色解析：候选表之外的 ID 一律回
     *  默认微微（防坏值/手改串发给网关）。 */
    public static String parseVoiceSpeaker(String raw) {
        if (raw != null) {
            String v = raw.trim();
            for (String id : VOICE_SPEAKER_IDS) {
                if (id.equals(v)) {
                    return v;
                }
            }
        }
        return VOICE_SPEAKER_DEFAULT;
    }

    /** v1002: 音色 ID → 显示名（不在表内回 ID 本身）。 */
    public static String voiceSpeakerName(String id) {
        if (id != null) {
            for (int i = 0; i < VOICE_SPEAKER_IDS.length;
                    i++) {
                if (VOICE_SPEAKER_IDS[i].equals(id)) {
                    return VOICE_SPEAKER_NAMES[i];
                }
            }
        }
        return id == null ? "" : id;
    }

    /** v1002: 音色 ID 在候选表中的下标（不在回 0）。 */
    public static int voiceSpeakerIndex(String id) {
        if (id != null) {
            for (int i = 0; i < VOICE_SPEAKER_IDS.length;
                    i++) {
                if (VOICE_SPEAKER_IDS[i].equals(id)) {
                    return i;
                }
            }
        }
        return 0;
    }

    /** v1000: 语速解析：夹在 0.5–2.0，坏值回 1.0。 */
    public static float parseVoiceRate(String raw) {
        if (raw != null) {
            try {
                float v = Float.parseFloat(raw.trim());
                if (v < 0.5f) {
                    return 0.5f;
                }
                if (v > 2.0f) {
                    return 2.0f;
                }
                return v;
            } catch (Throwable ignored) {
            }
        }
        return 1.0f;
    }

    /** v1000: 音调解析：夹在 0.6–1.4 并吸附到 0.2
     *  档（0.6/0.8/1.0/1.2/1.4），坏值回 1.0。按
     *  十分之一整数吸附——浮点直接除 0.2 会被尘埃
     *  把临界值（1.1/1.3 这类正中点）推翻档，整数
     *  域里档位精确、滑杆存值（一位小数）往返不
     *  漂。 */
    public static float parseVoicePitch(String raw) {
        if (raw != null) {
            try {
                float v = Float.parseFloat(raw.trim());
                int tenths = Math.round(v * 10f);
                int idx = (tenths - 6 + 1) / 2;
                if (idx < 0) {
                    idx = 0;
                }
                if (idx > 4) {
                    idx = 4;
                }
                return (6 + 2 * idx) / 10f;
            } catch (Throwable ignored) {
            }
        }
        return 1.0f;
    }
    // v738: 今日一句独立开关（wei 定：与摘要分开
    // 关）——默认开；关掉不生成、不显示、不刷新、
    // 不弹通知，摘要本体照常。键 "aiTodayLine"。
    public static volatile boolean aiTodayLine = true;
    // v914: 来源标签（wei 定）——面板共享槽的摘要/
    // 心语右上角与识别忙碌药丸上标明实际生成通道
    // （免费=借道 / 付费=自带 Key）。键 "aiSrcTag"，
    // 默认开；关了两处标都不显示（判定在
    // BubbleWindow，NS 照常回传来源）。
    public static volatile boolean aiSrcTag = true;
    // v980: 信息卡实时天气背景（wei 预览定版）——
    // 信息卡整个框铺一层按天气状况 + 昼夜自动切的
    // 自绘背景（晴/多云/阴/雨/雪/雾霾 × 昼/夜，带轻
    // 动画），渲染在 SystemUI 侧（InfoWxBgView）。
    // 键 "infoWxBg"，默认开；走镜像文件 +
    // FEATURE_TOGGLE 通道（同本类其余开关口径）。
    public static volatile boolean infoWxBg = true;
    // v983: 锁屏显示通知（wei 定，设置「常用」组）——
    // 开时锁屏期间到达的普通通知原通知保留在锁屏上
    // 显示（NS 不撤、SystemUI 钩子不降 visibility），
    // 关时完全现行行为。键 "lockShowNotif"，默认关；
    // 消费在 NS 裁决点（freshFeatureBool 现读 prefs）
    // 与 NotifCollectionHook（liveFeature 现读镜像），
    // 本静态只剩 UI 显示/兜底（v841 口径）。
    public static volatile boolean lockShowNotif = false;
    // v928: Agent 换供血（wei 定双通道：免费走不通
    // 就走 Key；本版按设置二选一、不做自动回退）——
    // 给超级 Aicy 的 Agent 换数据源。开关键
    // "agentSwap" 默认关；模式键 "agentSwapMode"
    // 字符串（free/key）默认 free，走镜像文件 +
    // FEATURE_TOGGLE 的 show extra 通道（同
    // badgeStyle 口径）。真正的分叉/翻转在 Aicy
    // 进程（AgentSwap/SwapCore），配置由 NS 整包
    // 广播推送；本类是 App/SystemUI 侧的状态镜像。
    public static volatile boolean agentSwap = false;
    public static volatile String agentSwapMode = "free";
    // v955: 「Aicy 任务机器人」开关——机器人工具
    // dispatch_task_robot 的门控第二位（门 =
    // agentSwap && agentRobotTool）。键
    // "aicyRobotTool" 默认关；通道与 agentSwap 同
    // 路（镜像文件 + FEATURE_TOGGLE），配置由 NS
    // 随供血整包推送给 Aicy 进程（AgentSwapConfig
    // .robotTool）。本类是 App/SystemUI/NS 侧的状
    // 态镜像。
    public static volatile boolean agentRobotTool = false;
    // v956: 「任务机器人换供血」——机器人逐步决策
    // 的原装 GUI 大脑改走我们的通道。开关键
    // "robotBrainSwap" 默认关（与 aicyRobotTool 互
    // 不从属）；模式键 "robotBrainMode" 字符串
    // （free 免费借识图 / paid 自费 Key 视觉）默认
    // free。通道与 agentSwap 同路（镜像文件 +
    // FEATURE_TOGGLE 的 show extra），配置由 NS
    // 随供血整包推送（AgentSwapConfig 三位）并同
    // 发一份 BRAIN_CFG 给 taskagent 进程
    // （PredictBrain）。本类是 App/SystemUI/NS 侧
    // 的状态镜像。
    public static volatile boolean robotBrainSwap = false;
    public static volatile String robotBrainMode = "free";

    /** v928: agentSwapMode 解析：key 之外一律 free。 */
    public static String parseAgentSwapMode(String raw) {
        return "key".equals(raw) ? "key" : "free";
    }

    /** v956: robotBrainMode 解析：paid 之外一律 free。 */
    public static String parseRobotBrainMode(String raw) {
        return "paid".equals(raw) ? "paid" : "free";
    }
    // v798: v770 今日心语刷新间隔固定档的整条死
    // 链已摘除（原字段/原解析点/镜像键/广播对齐
    // 全部撤下）——v787 起刷新纯随机，排期在
    // MorningReceiver.scheduleTodayLine，只剩
    // 随机 1–200 分钟一条路。
    // v701: 摘要显示三档（wei 定：有些人不喜欢一直
    // 显示）——always 一直闪到打开面板（原行为）/
    // few 闪三轮自己收 / never 边缘不出现、只进面
    // 板。字符串键走镜像文件 + FEATURE_TOGGLE 的
    // show extra 通道（同 lightDotPos 口径）。
    public static volatile String aiSummaryShow = "always";

    // v788: 摘要/心语边缘闪「跟随场景模式」（wei
    // 定，默认开）——开：游戏、视频等场景里摘要闪
    // 与心语闪（v787 起心语并入摘要通道，同一颗开
    // 关管）不在边缘闪；关：照常闪（v787 及以前行
    // 为）。门只加在 BubbleWindow 的摘要闪入口，
    // 生成/落卡/今日卡显示不受影响。键
    // "aiFlashSceneFollow"，布尔走镜像文件通道。
    public static volatile boolean aiFlashSceneFollow = true;

    // v1010: 锁屏摘要（wei 定，默认关）——开时息屏/
    // 锁屏期间通知进栈也照常发 AI 生成请求：请求点
    // 本在 refreshLightDot 末尾，息屏早退永远走不
    // 到，故早退分支里开时补调一次 maybeRequestAi
    // （自带新面孔/签名/在途三重去重，多调无害）。
    // 结果采用时若仍息屏/锁屏：不闪药丸，摘要只存
    // 信息卡摘要槽；出声仍归 VoiceAnnouncer 的锁屏
    // 门（voiceLockScreen）管，本开关不另加出声逻
    // 辑。关时行为与 v1009 完全一致。键
    // "lockSummary"，布尔走镜像文件通道。
    public static volatile boolean lockSummary = false;

    // v706: 细贴边呼吸灯长度（dp，wei 点名自定义长
    // 短）——细条本体、光带画布（+8）、窗口高（+24）
    // 三处绑同一个数，光晕按层边距收分、跟着等比拉
    // 长，浓度与柔边不变（wei 问过影不影响光效）。
    // v845: 默认长度改 61（wei 令：以他导出的配置为
    // 新装默认，导出值 "61"）。
    public static volatile int lightSlimLen = 61;

    /** v706: 细条长度解析：夹在 36–160，坏值回默认
     * （v845 起 61）。 */
    public static int parseLightSlimLen(String raw) {
        if (raw != null) {
            try {
                int v = Integer.parseInt(raw.trim());
                if (v < 36) {
                    return 36;
                }
                if (v > 160) {
                    return 160;
                }
                return v;
            } catch (Throwable ignored) {
            }
        }
        return 61;
    }

    // v969: 呼吸周期（毫秒，wei 点名可调）——存的是
    // 全程周期：现行呼吸动画半程 1600ms + REVERSE，
    // 全程 3200ms 即默认值，老用户无感。呼吸动画本
    // 体只有一台（BubbleWindow.startLightBreathing
    // 驱动 lightDotBody 透明度），细边/小签两形态同
    // 吃；动画半程 = 本值 / 2。字符串键
    // "lightBreathPeriodMs"，镜像/FEATURE_TOGGLE 同
    // lightSlimLen 口径（period extra）。
    public static volatile int lightBreathPeriodMs = 3200;

    /** v969: 呼吸周期解析：夹在 1200–6000，坏值回
     * 默认 3200（现行周期）。 */
    public static int parseLightBreathPeriodMs(
            String raw) {
        if (raw != null) {
            try {
                int v = Integer.parseInt(raw.trim());
                if (v < 1200) {
                    return 1200;
                }
                if (v > 6000) {
                    return 6000;
                }
                return v;
            } catch (Throwable ignored) {
            }
        }
        return 3200;
    }

    /** v969: 渐变流转一圈时长——与呼吸周期成比例
     * 缩放（周期慢、流转也慢）：默认周期 3200 时为
     * 9000ms，与放歌色相流转一圈（现行 9 秒）同节
     * 奏。细边渐变与歌词渐变共用。 */
    public static int lightFlowCycleMs() {
        return (int) (lightBreathPeriodMs * 45L / 16L);
    }

    /** v701: 摘要显示档解析：坏值回默认 always。 */
    public static String parseAiSummaryShow(String raw) {
        if (raw != null) {
            String v = raw.trim().toLowerCase(
                    java.util.Locale.US);
            if ("few".equals(v) || "never".equals(v)) {
                return v;
            }
        }
        return "always";
    }

    /** v877: 到达药丸显示档解析（与 parseAiSummary
     * Show 同编码，默认回 few = 现行行为）。 */
    public static String parsePillShow(String raw) {
        if (raw != null) {
            String v = raw.trim().toLowerCase(
                    java.util.Locale.US);
            if ("always".equals(v) || "never".equals(v)) {
                return v;
            }
        }
        return "few";
    }

    /** v911: 角标样式解析（默认回 num = 原版数字角标，
     * wei 定默认数字）。 */
    public static String parseBadgeStyle(String raw) {
        if (raw != null && "dot".equals(raw.trim()
                .toLowerCase(java.util.Locale.US))) {
            return "dot";
        }
        return "num";
    }
    public static volatile boolean aiTags = true;

    // v1034: 标签类型开关的被关集（字符串键
    // "aiTagsDisabled"，逗号拼被关 tag key、空 =
    // 全开；镜像/FEATURE_TOGGLE 的 show extra 同
    // 音色/供血模式口径，规范化在 TagSwitches）。
    // 消费：NS 打标提示词组装 + 解析兜底、Learned-
    // Tags 的 learn/match 门（两进程都现读本字段）。
    // normal 是兜底、永不入集（parse 强制剔除）。
    public static volatile String aiTagsDisabled = "";

    // 标签位置两档（字符串键 "aiTagPos"，wei
    // 定设置里可换）： "after" = 应用名后面（默
    // 认，紧跟应用名、尾部只留时间）/ "bottom"
    // = 底部单独一排（v1211 B 案形态）。存量旧
    // 值（body/tail/before）一律落默认 after。存储/同步同
    // aiTagsDisabled 口径（镜像 + FEATURE_TOGGLE
    // 的 show extra）；消费只在 SystemUI 的
    // BubbleWindow 建行分流，NS 本端只记活值。
    public static volatile String aiTagPos = "after";

    /** 标签位置解析（只有精确 bottom 才走底部
     * 一排，其余一律 after = 应用名后）。 */
    public static String parseAiTagPos(String raw) {
        if (raw != null && "bottom".equals(raw.trim()
                .toLowerCase(java.util.Locale.US))) {
            return "bottom";
        }
        return "after";
    }

    // v1039: 标签样式三档（字符串键 "aiTagStyle"，
    // wei 点定设置里可换）： "sat" = 饱和（预览款
    // 2：饱和底 + 白字，默认——wei 本次点定款 2）/
    // "light" = 浅底（现行款，预览款 1：浅底深
    // 字）/ "outline" = 描边（预览款 3：透明底 +
    // 标签色边与字）。存储/同步同 aiTagPos 口径
    // （镜像 + FEATURE_TOGGLE 的 show extra）；
    // 消费只在 SystemUI 的 BubbleWindow
    // .buildTagChip 一处（位置逻辑不动，只换
    // chip 本体的底/边/字画法），NS 本端只记活
    // 值。
    public static volatile String aiTagStyle = "sat";
    // v1211: 通知重要度排序（wei 定：默认开、只管
    // 面板不管药丸）+ 重要度小标按类被关集（逗号
    // 拼类 id、空=全显，默认全显）。标签位置见上
    // aiTagPos 两档（应用名前/后）。
    public static volatile boolean impSort = true;
    public static volatile String impBadgesDisabled = "";

    // v1244: 通知播报区分（wei 点头、预览定版，
    // 进 2.6.4）——分级与重要度排序同一套，只取预览
    // 四类（突破名单/家人/@提及/打标重要）；普通
    // 不念、只在面板显示。只念重要的总开关默认关
    // （关 = 回到全部都念；开 = 只念四类里开关开
    // 着的）；四类开关默认全开（关掉的那类按普通
    // 对待）。v1245: 震动整套摘除（震动卡/试震/
    // 滑竿/裁决全删，重要通知不再震动）；新增验
    // 证码播报开关 readVcode，默认开。
    public static volatile boolean readImpOnly = false;
    public static volatile boolean readGradeExcept = true;
    public static volatile boolean readGradeFamily = true;
    public static volatile boolean readGradeMention = true;
    public static volatile boolean readGradeTag = true;
    public static volatile boolean readVcode = true;
    // v1254: 发声开关只留两个（wei 2026-12-14 定
    // 「直接就写个心语发声和摘要发声」）——心语
    // 发声管心语大类下面所有小类（场景心语、今日
    // 闲话、到家问候、巡检提醒、下班提醒、恶劣天
    // 气、待办提醒·AI 生成档）＋10 条新功能＋播
    // 报主动提醒（NODE_NUDGE 总闸，见 §三.5 后
    // 果：关了心语发声，到时提醒也不念，通知照
    // 弹）；摘要发声管摘要大类（收纳／锁屏／快速
    // 摘要）。两键同级、各管各的大类，互不隶属、
    // 不互相拦（心语和摘要同级，wei 2026-12-15
    // 补充）。旧 8 个 voiceCls_*＋voiceScopeNudge
    // 字段已删（一次性迁移见 migrateVoiceSwitches-
    // 1254，老键值 AND 后落新键、老键删除；字段
    // 与 flymebobo_features prefs 同名，load/
    // apply 同口径）。
    public static volatile boolean voiceXinyu = true;
    public static volatile boolean voiceSummary = true;
    // v1248: 到时提醒六小类出声开关
    // （voiceTimed_<小类>，默认全开）——只管该
    // 小类出不出声：待办固定句档/充电/存储/长屏/
    // 票务/下载完成。票务闹钟线本身只发通知不直
    // 接播报（回流再念时走通知线分级），开关管
    // 的是经到时提醒口径直念的那一路。
    // v1249: voiceTimed_download 已删——下载完成
    // 与念什么的 voiceScopeDownload 同路两道门，
    // 合进 voiceScopeDownload（到时提醒剩五小类）。
    public static volatile boolean voiceTimed_todo = true;
    public static volatile boolean voiceTimed_charge = true;
    public static volatile boolean voiceTimed_storage = true;
    public static volatile boolean voiceTimed_screen = true;
    public static volatile boolean voiceTimed_ticket = true;
    // v1257: 票务倒数播报开关（默认开）。
    public static volatile boolean voiceTicketCountdown = true;

    /** 标签样式解析（light 浅底 / outline 描边
     * / simple 简洁一字，其余一律 sat = 饱
     * 和）。 */
    public static String parseAiTagStyle(String raw) {
        if (raw != null) {
            String v = raw.trim()
                    .toLowerCase(java.util.Locale.US);
            if ("light".equals(v)) {
                return "light";
            }
            if ("outline".equals(v)) {
                return "outline";
            }
            if ("simple".equals(v)) {
                return "simple";
            }
        }
        return "sat";
    }

    // v601: 信息卡片（本地解析火车票/机票/快递/账单，
    // 只在轻气泡面板成卡）——本地功能无隐私成本，总
    // 开关与自动提醒默认都开。
    public static volatile boolean infoCards = true;
    public static volatile boolean infoRemind = true;
    // v1257: 票务精确闹钟开关（默认关）／倒数开关（默认开）。
    public static volatile boolean infoRemindExact = false;
    public static volatile boolean infoRemindCountdown = true;
    // v1062: 信息卡自动入日历总开关（默认开；裁
    // 决在 NS 接收处读 prefs，此字段供同口径读
    // 取/日志）。
    public static volatile boolean infoCalAuto = true;
    // v1081: 局域网面板同步总开关（默认**关**——wei
    // 定版）。引擎在 App 进程（LanSync，宿主
    // NotificationService），开关的写方是
    // LanSyncActivity（prefs + 广播直达 NS）；本字
    // 段供双进程 load 后备查/日志，SystemUI 侧不靠
    // 它裁决（同步行只由 NS 的 LANSYNC_REMOTE 广播
    // 驱动，关开关时 NS 停引擎并发 purge 清行）。
    public static volatile boolean lanSync = false;
    // v564: 轻气泡小签位置——与已移除的两点同格式同刻度
    // （字符串 prefs + 文件镜像，fileOrPrefsString）：首字
    // L/R=贴左边/右边，尾数 0/1/2=靠上/中间/靠下。改位置
    // 走 FEATURE_TOGGLE 带 pos extra（设置页）或拖动经
    // NotificationService.ACTION_SET_LIGHT_DOT_POS 落盘回推。
    // v845: 默认改 "L0"（左·靠上）+ 自由高度默认
    // "0.122"（wei 令：以他导出的配置为新装默认）。
    public static volatile String lightDotPos = "L0";
    // v1081: 节日皮肤【临时调试】override 已按 wei
    // 令正式撤除（字段/解析/load/广播分支源码摘
    // 净）——皮肤全自动 + 收藏页手动启用是仅有的
    // 两条上身路径，festSkinOverride 键自此无人读
    // 写（老 prefs/镜像里的存量值成惰性残留、无
    // 害）。
    // v1073: 节日皮肤【撤下标记】（wei 08:03 退出法
    // 定版）：值 = 被用户切黑白撤下的皮肤实例键
    // （"皮肤id@锚日dayNum"，FestSkin 锚键口径）。
    // 用户在皮肤在场时手动切一次黑/白，MainActivity
    // 把当前实例键写进本键（prefs + 镜像 + FEATURE_
    // TOGGLE 的 pos 广播），FestSkin.current() 命中
    // 即不再返回该皮肤——本窗口内不自动盖回，下个
    // 节日锚日不同、照常上身。空 = 无撤下记录。
    public static volatile String festSkinDismissed = "";
    // v1080: 节日皮肤【手动启用】（定版⑮收藏落地）：
    // 值 = 用户在「节日皮肤收藏」页点「使用」选中的
    // 皮肤 id（空 = 没穿手动皮）。收藏页写入（prefs +
    // 镜像 + FEATURE_TOGGLE 的 pos 广播，口径同
    // override/撤下两键）。v1083 优先级翻转（wei 点
    // 明）：FestSkin.current() 先看它（优先级：手动
    // 皮 ＞ 窗口自动皮 ＞ 普通皮肤），节日窗口在手
    // 动皮在场时不盖；退出只有切黑白清键与收藏里
    // 换穿两条路，都在 FestSkin/MainActivity 侧处理。
    public static volatile String festSkinManual = "";
    // v1080: 手动皮的启用日（epoch day 的十进制文
    // 本，空 = 没穿/无日戳）。v1083 起死亡判定不再
    // 靠它推导（窗口盖死已作废），仅作记录/缓存键
    // 用。与 festSkinManual 同写同步（字符串键、
    // pos 广播另发一发）。
    public static volatile String festSkinManualDay = "";
    // v1124: 通用皮肤【选中款】（wei 令按现行口径
    // 加回六款：曜石/月白/青岚/深海/睡莲/星夜）：
    // 值 = 用户在「通用皮肤」页选中的通用皮 id
    // （空 = 没穿通用皮、走普通黑/白基线）。常驻
    // 可选、不按日期自动上身；优先级与 FestSkin
    // .effective 收敛（手动皮 ＞ 窗口自动皮 ＞ 普
    // 通皮肤）。写入走皮肤键同口径（prefs + 同步
    // 镜像 + FEATURE_TOGGLE 的 pos 广播）。本键
    // 名在 v1111 回退期被一次性迁移垫片占用过，
    // v1124 起恢复功能含义（垫片已摘除）。
    public static volatile String commonSkin = "";
    // v666: 拖动自由停放的高度（签顶占屏高比例的文
    // 本，空 = 用档位）——wei 选自由停放、不再吸附。
    // v845: 没存过值时默认 "0.122"（wei 导出值）。
    public static volatile String lightDotY = "0.122";

    // v815: 横屏呼吸灯高度（签顶占屏高比例的文本，
    // 与竖屏 lightDotY 同口径同通道：字符串 prefs +
    // 文件镜像）。横屏细边太细、长按抓不住（wei
    // 13:13 反馈），不在签上拖，改设置页滑杆调（滑
    // 杆在竖屏「上下位置」滑杆正下方）。空 = 用默
    // 认 LIGHT_DOT_Y_LAND_DEFAULT。
    public static volatile String lightDotYLand = "";

    /** v815: 横屏高度默认值——来历：v749/v812 横屏
     * 锚点写死「签顶离顶 56dp」；56dp 在约 1080dp
     * 高的常见横屏屏高下约合 0.052。没设过滑杆时
     * 回这个值，行为与 v812 写死 56dp 一致或接近。 */
    public static final float LIGHT_DOT_Y_LAND_DEFAULT =
            0.052f;

    // v567: 收纳面板外观（wei 定：面板要能调整大小——
    // 圆角、长宽、透明度、比例都要能调）。五项打包成一个
    // 字符串键 "lightPanelStyle" = "宽dp,可见行数,圆角dp,
    // 不透明%,比例%"，走字符串 prefs + 文件镜像（同
    // lightDotPos 口径）；设置页滑条经 FEATURE_TOGGLE 的
    // style extra 即时同步 SystemUI，下次开面板生效。
    // v896: 同串尾加四项卡片不透明%（信息卡/音乐卡/便签/
    // 通知卡），共九项；解析缺项回默认，老存值无损。
    // v845: 默认改 "292,5,18,79,80"（wei 令：以他导出
    // 的配置为新装默认——不透明度 79、比例 80）。
    public static volatile String lightPanelStyle =
            "292,5,18,79,80";

    // v595: 呼吸灯颜色（wei 点名）——小签签身底色六色可
    // 选，默认 "blue"（现行蓝）。字符串键 "lightDotColor"，
    // 文件镜像同 lightDotPos 口径；设置页色点经
    // FEATURE_TOGGLE 的 color extra 即时同步。放歌时签
    // 色仍按色相流转（v564 口径），不受此设置影响。
    public static volatile String lightDotColor = "blue";

    /** v595: 呼吸灯颜色解析：坏值回默认蓝。v819: 值
     * 域扩成两轨——能按十进制解析出整数的（设置页自
     * 定义色与预设色点新写入的 ARGB 十进制串）原样保
     * 留；六个预设名（存量用户的值）继续认；其余回蓝。 */
    public static String parseLightDotColor(String raw) {
        if (raw != null) {
            String s = raw.trim();
            if (parseDotColorNumber(s) != null) {
                return s;
            }
            s = s.toLowerCase(java.util.Locale.US);
            if ("blue".equals(s) || "green".equals(s)
                    || "purple".equals(s) || "orange".equals(s)
                    || "pink".equals(s) || "cyan".equals(s)
                    || "flow".equals(s)
                    || "shift".equals(s)) {
                return s;
            }
        }
        return "blue";
    }

    /** v819: 把颜色值按 ARGB 十进制串解析（带符号
     * int 或无符号长整都认）；不是数字返回 null。 */
    public static Integer parseDotColorNumber(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            long v = Long.parseLong(raw.trim());
            return Integer.valueOf((int) v);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** v595: 颜色 id → 签身底色（App 进程画色点也用）。 */
    public static int lightDotColorValue(String id) {
        if ("green".equals(id)) {
            return android.graphics.Color.rgb(34, 197, 94);
        }
        if ("purple".equals(id)) {
            return android.graphics.Color.rgb(168, 85, 247);
        }
        if ("orange".equals(id)) {
            return android.graphics.Color.rgb(249, 115, 22);
        }
        if ("pink".equals(id)) {
            return android.graphics.Color.rgb(236, 72, 153);
        }
        if ("cyan".equals(id)) {
            return android.graphics.Color.rgb(6, 182, 212);
        }
        return android.graphics.Color.rgb(59, 130, 246);
    }

    /** v595: 当前呼吸灯底色。v819: 全模块唯一的颜色
     * 解析口——存量是数字串（自定义/新写入）直接用；
     * 是预设名（老存量）走名→色映射，老用户颜色不
     * 变。芯/辉光/软晕/药丸点缀/停歌回落色全从这里取。 */
    public static int lightDotColorInt() {
        // v1064: 节日/节气窗口期（含调试强制指定）限
        // 定色接管——本口是全模块唯一的颜色解析口，
        // 在此一处接管即全灯（签/光晕/回落色）同换；
        // 窗口一过自动回落用户自选色，存量值不改动。
        // v1168: 接管分流在 FestSkin.dotColor-
        // OrMinus1 内按档位判（1 级皮回 -1 不接
        // 管、2/3/4 级才回 dot 色），本口以下回
        // 落链（变色采样/用户自选）口径不变。
        int festDot = FestSkin.dotColorOrMinus1();
        if (festDot != -1) {
            return festDot;
        }
        // v970: 变色模式下整灯底色 = 当前呼吸相位采样
        // 色（全模块共用这个取值口，谁读到的都是此刻
        // 的颜色；逐帧推进由 BubbleWindow 呼吸动画回
        // 调把采样色写进签底/光晕）。
        if (lightDotShift()) {
            return lightShiftColorNow();
        }
        return resolveDotColorInt(lightDotColor);
    }

    /** v1168: lightDotColorInt 的来源标注（回执
     * 对账用，与 lightDotColorInt 同序判定）：
     * skin-takeover＝2/3/4 级皮 dot 接管；
     * shift＝变色模式采样；user-custom＝用户自
     * 选（含流转回落与 1 级皮下回落自选）。 */
    public static String lightDotColorSource() {
        if (FestSkin.dotColorOrMinus1() != -1) {
            return "skin-takeover";
        }
        if (lightDotShift()) {
            return "shift";
        }
        return "user-custom";
    }

    /** v970: 当前是否选了「变色」（wei 点名）——整条
     * 呼吸灯同一时刻只有一个颜色，颜色跟着呼吸节奏
     * 在六色调色板上轮换（细边/小签两形态同吃，它本
     * 质就是底色随时间变）。与「流转」（同刻多色渐
     * 变）是两个模式，键值同存 lightDotColor、字面
     * "shift"。 */
    public static boolean lightDotShift() {
        return "shift".equals(lightDotColor);
    }

    /** v970: 「变色」当前色——以呼吸周期为步长在六
     * 色调色板上连续采样：一个呼吸周期正好平滑过渡
     * 到下一个颜色，呼吸慢变色也慢。采样口与流转共
     * 用 lightFlowColorAt（只是步长不同：流转一圈 =
     * 若干周期、变色一步 = 一周期）。纯时间函数、无
     * 状态，设置页与 SystemUI 采样同口径；过渡由呼
     * 吸动画逐帧写色驱动，不另起定时器。 */
    public static int lightShiftColorNow() {
        int period = lightBreathPeriodMs > 0
                ? lightBreathPeriodMs : 3200;
        // 整圈 = 6 个周期（六色各占一步）；先对整圈
        // 取模再除周期得相位（直接拿毫秒除会丢小数
        // 相位、颜色成段跳变）。
        long circle = (long) period * 6L;
        return lightFlowColorAt(
                (System.currentTimeMillis() % circle)
                        / (float) period);
    }

    /** v969: 当前是否选了「流转」（wei 点名）——细边
     * 呼吸灯走六色渐变流动（BubbleWindow 细边分支消
     * 费）；小签不扩围：flow 值在小签下经
     * lightDotColorInt 回落默认蓝、照旧单色。歌词药
     * 丸的渐变流转是另一个开关（lyricFlow），与本值
     * 无关。 */
    public static boolean lightDotFlow() {
        return "flow".equals(lightDotColor);
    }

    /** v969: 流转渐变的六色调色板（按色相序：橙→绿
     * →青→蓝→紫→粉，首尾色相邻接可闭环）——细边渐
     * 变采样、歌词药丸渐变采样与设置页「流转」色点
     * 底纹共用同一个口。 */
    public static int[] lightDotFlowColors() {
        return new int[]{
                lightDotColorValue("orange"),
                lightDotColorValue("green"),
                lightDotColorValue("cyan"),
                lightDotColorValue("blue"),
                lightDotColorValue("purple"),
                lightDotColorValue("pink")};
    }

    /** v969: 任意相位（调色板圈数，可带小数）处的流
     * 转色——相邻两色线性插值，细边渐变色标与歌词
     * 渐变色标共用，保证两处流转同款。 */
    public static int lightFlowColorAt(float u) {
        int[] pal = lightDotFlowColors();
        int k = (int) u % pal.length;
        if (k < 0) {
            k += pal.length;
        }
        float f = u - (int) u;
        if (f < 0) {
            f += 1f;
        }
        int c0 = pal[k];
        int c1 = pal[(k + 1) % pal.length];
        return android.graphics.Color.argb(
                (int) (android.graphics.Color.alpha(c0)
                        + (android.graphics.Color.alpha(c1)
                                - android.graphics.Color.alpha(c0)) * f),
                (int) (android.graphics.Color.red(c0)
                        + (android.graphics.Color.red(c1)
                                - android.graphics.Color.red(c0)) * f),
                (int) (android.graphics.Color.green(c0)
                        + (android.graphics.Color.green(c1)
                                - android.graphics.Color.green(c0)) * f),
                (int) (android.graphics.Color.blue(c0)
                        + (android.graphics.Color.blue(c1)
                                - android.graphics.Color.blue(c0)) * f));
    }

    /** v819: 任意原始颜色值 → ARGB（App 进程读 prefs
     * 算当前色也用本函数，纯函数不依赖静态加载）。 */
    public static int resolveDotColorInt(String raw) {
        Integer n = parseDotColorNumber(raw);
        if (n != null) {
            return n.intValue();
        }
        return lightDotColorValue(
                raw == null ? null : raw.trim());
    }

    /** v567: 面板外观解析+钳位，返回 [宽,可见行数,圆角,
     * 不透明%,比例%]；坏值逐项回默认。纯函数，App 进程
     * 读 prefs 时也可直接用。 */
    public static int[] lightPanelStyleValues(String raw) {
        // v843: wei 定新默认——不透明度 75%、比例 80%；
        // v845: 再按 wei 导出配置改不透明度 79%（比例
        // 80% 不变）。只管没存过值的新装/重置，已存值
        // 不动。
        // v896: 尾加四项卡片不透明%（[5]信息卡 [6]音乐卡
        // [7]便签 [8]通知卡），默认 100、范围 30–100；
        // 老存值只有五项，缺项逐项回默认 100，不动旧值。
        // v898: wei 定版——[8]通知卡单项改默认 0、范围
        // 0–100（0 = 行无背景、回 v896 前的透明观感；
        // 已存值不动），其余三项仍默认 100、范围 30–100。
        // v1129: wei 定——[5]信息卡单项量程放开：内部
        // 不透明下限 30→0（显示透明度 0–100 全量程），
        // [6][7]音乐/便签仍 30–100 不动；映射恒为显示
        // =100−内部、逐值对应、无错位。
        int[] out = {292, 5, 18, 79, 80, 100, 100, 100, 0};
        int[] min = {240, 3, 0, 30, 80, 0, 30, 30, 0};
        int[] max = {360, 8, 36, 100, 120, 100, 100, 100, 100};
        if (raw != null) {
            String[] parts = raw.split(",");
            for (int i = 0; i < out.length && i < parts.length;
                    i++) {
                try {
                    out[i] = Integer.parseInt(parts[i].trim());
                } catch (Throwable ignored) {
                }
            }
        }
        for (int i = 0; i < out.length; i++) {
            if (out[i] < min[i]) {
                out[i] = min[i];
            }
            if (out[i] > max[i]) {
                out[i] = max[i];
            }
        }
        return out;
    }

    /** v567: 规范化打包（解析→钳位→重组），落盘/广播
     * 都用这个形态。 */
    public static String parseLightPanelStyle(String raw) {
        int[] v = lightPanelStyleValues(raw);
        return v[0] + "," + v[1] + "," + v[2] + "," + v[3]
                + "," + v[4] + "," + v[5] + "," + v[6]
                + "," + v[7] + "," + v[8];
    }

    public static int lightPanelWidthDp() {
        return lightPanelStyleValues(lightPanelStyle)[0];
    }

    public static int lightPanelRows() {
        return lightPanelStyleValues(lightPanelStyle)[1];
    }

    public static int lightPanelRadiusDp() {
        return lightPanelStyleValues(lightPanelStyle)[2];
    }

    public static int lightPanelAlphaPct() {
        return lightPanelStyleValues(lightPanelStyle)[3];
    }

    public static int lightPanelScalePct() {
        return lightPanelStyleValues(lightPanelStyle)[4];
    }

    /** v896: 信息卡（原今日卡整块，含挂在它上面的
     * 分页卡）背景不透明%。 */
    public static int lightInfoCardAlphaPct() {
        return lightPanelStyleValues(lightPanelStyle)[5];
    }

    /** v896: 音乐卡背景不透明%。v905: wei 改口径
     * ——光幕不用调整、光幕卡不归本滑杆管（恒满
     * alpha，v896 的光幕整卡 alpha 联动已摘除），
     * 本值只作用于经典音乐卡的卡面。 */
    public static int lightMusicCardAlphaPct() {
        return lightPanelStyleValues(lightPanelStyle)[6];
    }

    /** v896: 便签纸面不透明%。 */
    public static int lightNoteCardAlphaPct() {
        return lightPanelStyleValues(lightPanelStyle)[7];
    }

    /** v896: 通知卡（普通通知行）背景不透明%。 */
    public static int lightNotifCardAlphaPct() {
        return lightPanelStyleValues(lightPanelStyle)[8];
    }

    /** v564: 小签位置解析：坏值回默认（v845 起 "L0"，
     * wei 导出值）。 */
    public static String parseLightDotPos(String raw) {
        if (raw != null) {
            String s = raw.trim().toUpperCase(
                    java.util.Locale.US);
            if (s.length() == 2
                    && (s.charAt(0) == 'L' || s.charAt(0) == 'R')
                    && s.charAt(1) >= '0' && s.charAt(1) <= '2') {
                return s;
            }
        }
        return "L0";
    }

    /** v1080: 手动皮 id 解析：合法皮肤 id 直收，
     * 其余一律回空（没穿手动皮）。 */
    public static String parseFestSkinManual(String raw) {
        if (raw != null) {
            String s = raw.trim();
            if (FestSkin.byId(s) != null) {
                return s;
            }
        }
        return "";
    }

    /** v1124: 通用皮肤 id 解析：合法通用皮 id 直
     * 收，其余一律回空（没穿通用皮）。与 parse-
     * FestSkinManual 同口径、查表走 COMMON。 */
    public static String parseCommonSkin(String raw) {
        if (raw != null) {
            String s = raw.trim();
            if (FestSkin.commonById(s) != null) {
                return s;
            }
        }
        return "";
    }

    // v1124: v1111 的 retiredSkinLightSide 存量迁
    // 移垫片已随迁移块一并摘除（通用皮回归后六个
    // id 恢复为活值、深浅归属改由 FestSkin 表内
    // lightSide 字段承载）。

    /** v564: 小签贴右边？ */
    public static boolean lightDotRight() {
        return lightDotPos != null && lightDotPos.startsWith("R");
    }

    /** v564: 小签高度档位：0=靠上、1=中间、2=靠下。 */
    public static int lightDotBand() {
        return parseLightDotPos(lightDotPos).charAt(1) - '0';
    }

    /** v564: 档位 → 小签顶边占屏高的比例（与两点共用刻度）。 */
    public static float posYFrac(int band) {
        switch (band) {
            case 0:
                return 0.16f;
            case 2:
                return 0.72f;
            default:
                return 0.46f;
        }
    }

    /** v564: 小签顶边占屏高比例。v666: 拖出来的
     * 自定义高度优先于档位。 */
    public static float lightDotYFrac() {
        if (lightDotY != null && !lightDotY.isEmpty()) {
            try {
                float f = Float.parseFloat(
                        lightDotY.trim());
                if (f >= 0.01f && f <= 0.97f) {
                    return f;
                }
            } catch (Throwable ignored) {
            }
        }
        return posYFrac(lightDotBand());
    }

    /** v815: 横屏签顶占屏高比例。存量优先（0.06–
     * 0.94 有效，与设置页滑杆量程同口径），空/坏值
     * 回默认（见 LIGHT_DOT_Y_LAND_DEFAULT 来历）。 */
    public static float lightDotYLandFrac() {
        if (lightDotYLand != null
                && !lightDotYLand.isEmpty()) {
            try {
                float f = Float.parseFloat(
                        lightDotYLand.trim());
                if (f >= 0.06f && f <= 0.94f) {
                    return f;
                }
            } catch (Throwable ignored) {
            }
        }
        return LIGHT_DOT_Y_LAND_DEFAULT;
    }

    /** v873: 弹出通知（药丸）顶边占屏高比例。存量
     * 优先（0.06–0.94 有效，与设置页滑杆量程同口
     * 径），空/坏值回 0.122（呼吸灯出厂默认同高）。 */
    public static float lightPillYFrac() {
        if (lightPillY != null && !lightPillY.isEmpty()) {
            try {
                float f = Float.parseFloat(
                        lightPillY.trim());
                if (f >= 0.06f && f <= 0.94f) {
                    return f;
                }
            } catch (Throwable ignored) {
            }
        }
        return 0.122f;
    }

    // v543: 回看保留时长（分钟）——回看栈/边缘把手没人点时
    // 保留多久自动清掉。v539 时写死 3 分钟，wei 要求可自定义。
    // 存 flymebobo_features prefs 的 "recallTtlMin"（字符串，
    // SettingsStore 恢复按字符串回，
    // 不混布尔恢复防 ClassCast）。默认 10（v845: wei
    // 令以他导出的配置为新装默认，导出值 "10"；原
    // 默认 3 作废），范围 1–120，所有写入/读入都过
    // clampRecallTtlMin。
    public static final int RECALL_TTL_MIN_DEFAULT = 10;
    public static final int RECALL_TTL_MIN_FLOOR = 1;
    public static final int RECALL_TTL_MIN_CEIL = 120;
    public static volatile int recallTtlMin = RECALL_TTL_MIN_DEFAULT;

    /** v543: 回看保留时长夹紧到 1–120 分钟。 */
    public static int clampRecallTtlMin(int minutes) {
        if (minutes < RECALL_TTL_MIN_FLOOR) {
            return RECALL_TTL_MIN_FLOOR;
        }
        if (minutes > RECALL_TTL_MIN_CEIL) {
            return RECALL_TTL_MIN_CEIL;
        }
        return minutes;
    }

    /** v543: 解析 prefs 里的回看保留时长字符串；坏值回
     * 默认（RECALL_TTL_MIN_DEFAULT，v845 起 10）。 */
    public static int parseRecallTtlMin(String raw) {
        if (raw != null) {
            try {
                return clampRecallTtlMin(Integer.parseInt(raw.trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        return RECALL_TTL_MIN_DEFAULT;
    }

    public static void set(String key, boolean enabled) {
        if (key == null) {
            return;
        }
        if ("notif".equals(key)) {
            notif = enabled;
        } else if ("music".equals(key)) {
            music = enabled;
        } else if ("dl".equals(key)) {
            dl = enabled;
        } else if ("wdRescue".equals(key)) {
            wdRescue = enabled;
        } else if ("nsFallbackCancel".equals(key)) {
            nsFallbackCancel = enabled;
        } else if ("pillLoopGuard".equals(key)) {
            pillLoopGuard = enabled;
        } else if ("code".equals(key)) {
            code = enabled;
        } else if ("manualRecognize".equals(key)) {
            manualRecognize = enabled;
        } else if ("manualRecognizeImage".equals(key)) {
            manualRecognizeImage = enabled;
        } else if ("manualTextFast".equals(key)) {
            manualTextFast = enabled;
        } else if ("manualImageFast".equals(key)) {
            manualImageFast = enabled;
        } else if ("scroll".equals(key)) {
            scroll = enabled;
        } else if ("miniwindow".equals(key)) {
            miniwindow = enabled;
        } else if ("musicLed".equals(key)) {
            musicLed = enabled;
        } else if ("mask".equals(key)) {
            mask = enabled;
        } else if ("maskLock".equals(key)) {
            maskLock = enabled;
        } else if ("maskRecord".equals(key)) {
            maskRecord = enabled;
        } else if ("maskApps".equals(key)) {
            maskApps = enabled;
        } else if ("sceneMode".equals(key)) {
            // v1059: 老总开关被拨动（旧路径/旧备份）→ 两个
            // 子开关跟随同值，总闸即该值本身。
            sceneMode = enabled;
            sceneGame = enabled;
            sceneVideo = enabled;
            FileLog.i("SceneMode -> " + (enabled ? "on" : "off"));
        } else if ("sceneGame".equals(key)) {
            // v1059: 子开关拨动 → 总闸按「任一开即开」派生。
            sceneGame = enabled;
            sceneMode = sceneGame || sceneVideo;
            FileLog.i("SceneGame -> " + (enabled ? "on" : "off"));
        } else if ("sceneVideo".equals(key)) {
            sceneVideo = enabled;
            sceneMode = sceneGame || sceneVideo;
            FileLog.i("SceneVideo -> " + (enabled ? "on" : "off"));
        } else if ("sceneHideDot".equals(key)) {
            sceneHideDot = enabled;
            FileLog.i("SceneHideDot -> " + (enabled ? "on" : "off"));
        } else if ("borrowAlert".equals(key)) {
            borrowAlert = enabled;
            FileLog.i("BorrowAlert -> " + (enabled ? "on" : "off"));
        } else if ("borrowAlertNight".equals(key)) {
            borrowAlertNight = enabled;
            FileLog.i("BorrowAlertNight -> "
                    + (enabled ? "on" : "off"));
        } else if ("musicVideo".equals(key)) {
            musicVideo = enabled;
            FileLog.i("MusicVideo -> " + (enabled ? "on" : "off"));
        } else if ("autoCopyCode".equals(key)) {
            autoCopyCode = enabled;
            FileLog.i("AutoCopyCode -> " + (enabled ? "on" : "off"));
        } else if ("longPressMenu".equals(key)) {
            longPressMenu = enabled;
            FileLog.i("LongPressMenu -> " + (enabled ? "on" : "off"));
        } else if ("burstBreak".equals(key)) {
            burstBreak = enabled;
            FileLog.i("BurstBreak -> " + (enabled ? "on" : "off"));
        } else if ("mentionBreak".equals(key)) {
            mentionBreak = enabled;
            FileLog.i("MentionBreak -> " + (enabled ? "on" : "off"));
        } else if ("lightMode".equals(key)) {
            // 轻气泡是唯一模式，此键恒真——就算旧备份/旧
            // 广播把 false 送进来也不许翻回去。
            lightMode = true;
            FileLog.i("Light mode -> on (forced)");
        } else if ("lightPanelWhite".equals(key)) {
            // v1125: 黑/白模式已取消——本键不再是模
            // 式开关（设置页分段已摘、广播不会再
            // 来；旧备份/旧广播万一送达也不许复活
            // 独立模式值），一律按当前通用皮肤选中
            // 款的 lightSide 重新派生。
            lightPanelWhite = panelWhite();
            FileLog.i("Light panelWhite -> derived "
                    + (lightPanelWhite ? "light" : "dark")
                    + " (from commonSkin=" + commonSkin
                    + ")");
        } else if ("lightMusicCard".equals(key)) {
            lightMusicCard = enabled;
            FileLog.i("Light musicCard -> "
                    + (enabled ? "on" : "off"));
        } else if ("lightMusicScreen".equals(key)) {
            lightMusicScreen = enabled;
            FileLog.i("Light musicScreen -> "
                    + (enabled ? "on" : "off"));
        } else if ("lyricPillFloat".equals(key)) {
            lyricPillFloat = enabled;
            FileLog.i("Lyric pillFloat -> "
                    + (enabled ? "on" : "off"));
        } else if ("lyricFlow".equals(key)) {
            lyricFlow = enabled;
            FileLog.i("Lyric flow -> "
                    + (enabled ? "on" : "off"));
        } else if ("lyricBorderFlow".equals(key)) {
            lyricBorderFlow = enabled;
            FileLog.i("Lyric borderFlow -> "
                    + (enabled ? "on" : "off"));
        } else if ("musicFloatCard".equals(key)) {
            musicFloatCard = enabled;
            FileLog.i("Music floatCard -> "
                    + (enabled ? "on" : "off"));
        } else if ("musicFloatAll".equals(key)) {
            musicFloatAll = enabled;
            FileLog.i("Music floatAll -> "
                    + (enabled ? "on" : "off"));
        } else if ("pillFollowDot".equals(key)) {
            pillFollowDot = enabled;
            FileLog.i("Light pillFollowDot -> "
                    + (enabled ? "on" : "off"));
        } else if ("pillStack".equals(key)) {
            pillStack = enabled;
            FileLog.i("Light pillStack -> "
                    + (enabled ? "on" : "off"));
        } else if ("impSort".equals(key)) {
            impSort = enabled;
            FileLog.i("Light impSort -> "
                    + (enabled ? "on" : "off"));
        } else if ("readImpOnly".equals(key)) {
            readImpOnly = enabled;
            FileLog.i("Voice readImpOnly -> "
                    + (enabled ? "on" : "off"));
        } else if ("readGradeExcept".equals(key)) {
            readGradeExcept = enabled;
            FileLog.i("Voice readGradeExcept -> "
                    + (enabled ? "on" : "off"));
        } else if ("readGradeFamily".equals(key)) {
            readGradeFamily = enabled;
            FileLog.i("Voice readGradeFamily -> "
                    + (enabled ? "on" : "off"));
        } else if ("readGradeMention".equals(key)) {
            readGradeMention = enabled;
            FileLog.i("Voice readGradeMention -> "
                    + (enabled ? "on" : "off"));
        } else if ("readGradeTag".equals(key)) {
            readGradeTag = enabled;
            FileLog.i("Voice readGradeTag -> "
                    + (enabled ? "on" : "off"));
        } else if ("readVcode".equals(key)) {
            readVcode = enabled;
            FileLog.i("Voice readVcode -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceXinyu".equals(key)) {
            voiceXinyu = enabled;
            FileLog.i("Voice voiceXinyu -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceSummary".equals(key)) {
            voiceSummary = enabled;
            FileLog.i("Voice voiceSummary -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceTimed_todo".equals(key)) {
            voiceTimed_todo = enabled;
            FileLog.i("Voice voiceTimed_todo -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceTimed_charge".equals(key)) {
            voiceTimed_charge = enabled;
            FileLog.i("Voice voiceTimed_charge -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceTimed_storage".equals(key)) {
            voiceTimed_storage = enabled;
            FileLog.i("Voice voiceTimed_storage -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceTimed_screen".equals(key)) {
            voiceTimed_screen = enabled;
            FileLog.i("Voice voiceTimed_screen -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceTimed_ticket".equals(key)) {
            voiceTimed_ticket = enabled;
            FileLog.i("Voice voiceTimed_ticket -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceTicketCountdown".equals(key)) {
            voiceTicketCountdown = enabled;
            FileLog.i("Voice voiceTicketCountdown -> "
                    + (enabled ? "on" : "off"));
        } else if ("burstMerge".equals(key)) {
            burstMerge = enabled;
            FileLog.i("Light burstMerge -> "
                    + (enabled ? "on" : "off"));
        } else if ("lightNotifBigCard".equals(key)) {
            lightNotifBigCard = enabled;
            FileLog.i("Light notifBigCard -> "
                    + (enabled ? "on" : "off"));
        } else if ("lightSlimDot".equals(key)) {
            // v876: 形态选择恢复（v784 的强制 true 作
            // 废）——true=细边、false=小签，真值直收。
            lightSlimDot = enabled;
            FileLog.i("Light slimDot -> "
                    + (enabled ? "slim" : "tab"));
        } else if ("lightTabGlow".equals(key)) {
            // v883: 小签光晕开关——真值直收，细边形
            // 态读不到（syncLightGlow 先行 return）。
            lightTabGlow = enabled;
            FileLog.i("Light tabGlow -> "
                    + (enabled ? "on" : "off"));
        } else if ("lightDotSteady".equals(key)) {
            lightDotSteady = enabled;
            FileLog.i("Light dotSteady -> "
                    + (enabled ? "on" : "off"));
        } else if ("msgRemind".equals(key)) {
            msgRemind = enabled;
            FileLog.i("Light msgRemind -> "
                    + (enabled ? "on" : "off"));
        } else if ("msgRemindContent".equals(key)) {
            msgRemindContent = enabled;
            FileLog.i("Light msgRemindContent -> "
                    + (enabled ? "on" : "off"));
        } else if ("keepOriginal".equals(key)) {
            keepOriginal = enabled;
            FileLog.i("Light keepOriginal -> "
                    + (enabled ? "on" : "off"));
        } else if ("lightTodayCard".equals(key)) {
            // v896: 信息卡（原今日卡）开关已摘除、常驻
            // 默认开——本键从此恒真，任何写入（含旧版
            // 备份导入的关值）都不再关得掉它。
            lightTodayCard = true;
            FileLog.i("Light todayCard -> on (v896 常驻)");
        } else if ("aiEnabled".equals(key)) {
            aiEnabled = enabled;
            FileLog.i("Light ai -> "
                    + (enabled ? "on" : "off"));
        } else if ("aiCls_scene".equals(key)) {
            // v1268: 场景心语 AI 开关（播报润色门）。
            aiClsScene = enabled;
            FileLog.i("Light aiCls_scene -> "
                    + (enabled ? "on" : "off"));
        } else if ("aiSummary".equals(key)) {
            aiSummary = enabled;
            FileLog.i("Light aiSummary -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceAnnounce".equals(key)) {
            voiceAnnounce = enabled;
            FileLog.i("Light voiceAnnounce -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceLockScreen".equals(key)) {
            voiceLockScreen = enabled;
            FileLog.i("Light voiceLockScreen -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceBorrow".equals(key)) {
            voiceBorrow = enabled;
            FileLog.i("Light voiceBorrow -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceScopeArrival".equals(key)) {
            voiceScopeArrival = enabled;
            FileLog.i("Light voiceScopeArrival -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceScopeMsg".equals(key)) {
            voiceScopeMsg = enabled;
            FileLog.i("Light voiceScopeMsg -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceScopeDownload".equals(key)) {
            voiceScopeDownload = enabled;
            FileLog.i("Light voiceScopeDownload -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceHeadphoneOnly".equals(key)) {
            voiceHeadphoneOnly = enabled;
            FileLog.i("Light voiceHeadphoneOnly -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceHomeBypass".equals(key)) {
            voiceHomeBypass = enabled;
            FileLog.i("Light voiceHomeBypass -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceHomeSpeaker".equals(key)) {
            voiceHomeSpeaker = enabled;
            FileLog.i("Light voiceHomeSpeaker -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceChipAlways".equals(key)) {
            voiceChipAlways = enabled;
            FileLog.i("Light voiceChipAlways -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceHomeRemindCooldown"
                .equals(key)) {
            voiceHomeRemindCooldown = enabled;
            FileLog.i("Light voiceHomeRemind"
                    + "Cooldown -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceHomeHello".equals(key)) {
            voiceHomeHello = enabled;
            FileLog.i("Light voiceHomeHello -> "
                    + (enabled ? "on" : "off"));
        } else if ("verdictEnabled".equals(key)) {
            verdictEnabled = enabled;
            FileLog.i("Light verdictEnabled -> "
                    + (enabled ? "on" : "off"));
        } else if ("verdictEvGps".equals(key)) {
            verdictEvGps = enabled;
            FileLog.i("Light verdictEvGps -> "
                    + (enabled ? "on" : "off"));
        } else if ("verdictEvWifi".equals(key)) {
            verdictEvWifi = enabled;
            FileLog.i("Light verdictEvWifi -> "
                    + (enabled ? "on" : "off"));
        } else if ("verdictEvCell".equals(key)) {
            verdictEvCell = enabled;
            FileLog.i("Light verdictEvCell -> "
                    + (enabled ? "on" : "off"));
        } else if ("verdictEvBt".equals(key)) {
            verdictEvBt = enabled;
            FileLog.i("Light verdictEvBt -> "
                    + (enabled ? "on" : "off"));
        } else if ("verdictQuorum2of4".equals(key)) {
            verdictQuorum2of4 = enabled;
            FileLog.i("Light verdictQuorum2of4 -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceVcodeSpeak".equals(key)) {
            voiceVcodeSpeak = enabled;
            FileLog.i("Light voiceVcodeSpeak -> "
                    + (enabled ? "on" : "off"));
        } else if ("aiVcodeFallback".equals(key)) {
            aiVcodeFallback = enabled;
            FileLog.i("Light aiVcodeFallback -> "
                    + (enabled ? "on" : "off"));
        } else if ("safetyMaster".equals(key)) {
            safetyMaster = enabled;
            FileLog.i("Light safetyMaster -> "
                    + (enabled ? "on" : "off"));
        } else if ("aiTodayLine".equals(key)) {
            aiTodayLine = enabled;
            FileLog.i("Light aiTodayLine -> "
                    + (enabled ? "on" : "off"));
        } else if ("aiSrcTag".equals(key)) {
            aiSrcTag = enabled;
            FileLog.i("Light aiSrcTag -> "
                    + (enabled ? "on" : "off"));
        } else if ("agentSwap".equals(key)) {
            agentSwap = enabled;
            FileLog.i("Light agentSwap -> "
                    + (enabled ? "on" : "off"));
        } else if ("aicyRobotTool".equals(key)) {
            agentRobotTool = enabled;
            FileLog.i("Light aicyRobotTool -> "
                    + (enabled ? "on" : "off"));
        } else if ("robotBrainSwap".equals(key)) {
            robotBrainSwap = enabled;
            FileLog.i("Light robotBrainSwap -> "
                    + (enabled ? "on" : "off"));
        } else if ("aiFlashSceneFollow".equals(key)) {
            aiFlashSceneFollow = enabled;
            FileLog.i("Light aiFlashSceneFollow -> "
                    + (enabled ? "on" : "off"));
        } else if ("lockSummary".equals(key)) {
            lockSummary = enabled;
            FileLog.i("Light lockSummary -> "
                    + (enabled ? "on" : "off"));
        } else if ("aiTags".equals(key)) {
            aiTags = enabled;
            FileLog.i("Light aiTags -> "
                    + (enabled ? "on" : "off"));
        } else if ("infoCards".equals(key)) {
            infoCards = enabled;
            FileLog.i("Light infoCards -> "
                    + (enabled ? "on" : "off"));
        } else if ("infoRemind".equals(key)) {
            infoRemind = enabled;
            FileLog.i("Light infoRemind -> "
                    + (enabled ? "on" : "off"));
        } else if ("infoRemindExact".equals(key)) {
            infoRemindExact = enabled;
            FileLog.i("Light infoRemindExact -> "
                    + (enabled ? "on" : "off"));
        } else if ("infoRemindCountdown".equals(key)) {
            infoRemindCountdown = enabled;
            FileLog.i("Light infoRemindCountdown -> "
                    + (enabled ? "on" : "off"));
        } else if ("infoCalAuto".equals(key)) {
            infoCalAuto = enabled;
            FileLog.i("Light infoCalAuto -> "
                    + (enabled ? "on" : "off"));
        } else if ("infoWxBg".equals(key)) {
            infoWxBg = enabled;
            FileLog.i("Light infoWxBg -> "
                    + (enabled ? "on" : "off"));
        } else if ("lockShowNotif".equals(key)) {
            lockShowNotif = enabled;
            FileLog.i("Light lockShowNotif -> "
                    + (enabled ? "on" : "off"));
        }
    }

    /** v1353: 点卡片那一刻现读小窗设置——镜像文件
     * （SettingsStore.fileFeature，App 拨开关时
     * saveAll 落盘）优先于静态活值：静态值只靠
     * FEATURE_TOGGLE 广播更新，广播一旦没送达就
     * 陈旧（wei 2026-12-20 07:39「没有同步吗」）；
     * 文件里没值再回落到静态值。两进程同款。 */
    public static boolean miniwindowNow() {
        Boolean v = SettingsStore.fileFeature("miniwindow");
        if (v != null) {
            return v.booleanValue();
        }
        return miniwindow;
    }

    // v1249: 重复开关合并一次性迁移（标记
    // voiceSwitchMigrated1249 防重）。三组合并，
    // 新值 = 老键值 AND 新键值（两道门都开着才
    // 算开——合并前同一句话要过两道门，AND 才保
    // 住用户已设的关）：
    // voiceScopeSummary → voiceCls_summary、
    // voiceScopeToday → voiceCls_chat、
    // voiceTimed_download → voiceScopeDownload。
    // v1253：早报线摘除，voiceScopeMorning →
    // voiceCls_morning 与 morningAi → aiCls_morning
    // 两组合并已随早报摘除删掉。
    // 老键写完即删（此后无任何读方）；新值写进
    // prefs。App 进程入口（MainActivity/Morning-
    // Receiver）调一参版，迁移后推一把镜像
    // （SettingsStore.saveAll）；SystemUI 进程的
    // load() 调二参版、不直接推镜像（镜像改由
    // App 侧下次 saveAll——打开 App 再退出即推，
    // 与 v1143 迁移同口径）。返回刚算出的合并值
    // [summary, chat, download]，
    // 已迁移过返回 null。
    private static volatile boolean voiceSwitchMigrated1249Done;

    public static boolean[] migrateVoiceSwitches1249(
            Context ctx) {
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(
                    "flymebobo_features",
                    Context.MODE_PRIVATE);
            boolean[] merged =
                    migrateVoiceSwitches1249(prefs);
            if (merged != null) {
                try {
                    SettingsStore.saveAll(ctx);
                } catch (Throwable ignored) {
                }
            }
            return merged;
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean[] migrateVoiceSwitches1249(
            SharedPreferences prefs) {
        if (voiceSwitchMigrated1249Done) {
            return null;
        }
        try {
            if (prefs.getBoolean(
                    "voiceSwitchMigrated1249", false)) {
                voiceSwitchMigrated1249Done = true;
                return null;
            }
            boolean[] merged = new boolean[]{
                    fileOrPrefsBool("voiceCls_summary",
                            prefs, true)
                            && fileOrPrefsBool(
                                    "voiceScopeSummary",
                                    prefs, true),
                    fileOrPrefsBool("voiceCls_chat",
                            prefs, true)
                            && fileOrPrefsBool(
                                    "voiceScopeToday",
                                    prefs, true),
                    fileOrPrefsBool("voiceScopeDownload",
                            prefs, true)
                            && fileOrPrefsBool(
                                    "voiceTimed_download",
                                    prefs, true)};
            SharedPreferences.Editor e = prefs.edit();
            e.putBoolean("voiceCls_summary", merged[0]);
            e.putBoolean("voiceCls_chat", merged[1]);
            e.putBoolean("voiceScopeDownload", merged[2]);
            e.remove("voiceScopeSummary");
            e.remove("voiceScopeToday");
            e.remove("voiceTimed_download");
            e.putBoolean("voiceSwitchMigrated1249", true);
            e.commit();
            voiceSwitchMigrated1249Done = true;
            FileLog.i("Voice switches merged 1249: "
                    + "summary=" + merged[0]
                    + " chat=" + merged[1]
                    + " download=" + merged[2]);
            return merged;
        } catch (Throwable t) {
            return null;
        }
    }

    // v1254: 发声开关合并一次性迁移（标记
    // voiceSwitchMigrated1254 防重）。8＋1 行
    // 合成 2 个键，新值 = 老键值 AND（保住用户
    // 已设的关）：
    // voiceXinyu = voiceCls_scene AND voiceCls_
    // chat AND voiceCls_home AND voiceCls_patrol
    // AND voiceCls_offwork AND voiceCls_weather
    // AND voiceCls_todoai AND voiceScopeNudge
    // （8 个全开才开，任一关过＝关）；
    // voiceSummary = voiceCls_summary（原值照搬）。
    // 老键写完即删（此后无任何读方，只剩本迁移
    // 方法里的字面量）；新值写进 prefs。App 进程
    // 入口（MainActivity/MorningReceiver）调一
    // 参版，迁移后推一把镜像（SettingsStore.
    // saveAll）；SystemUI 进程的 load() 调二参版、
    // 不直接推镜像（镜像改由 App 侧下次 saveAll，
    // 与 v1143／v1249 同口径）。返回刚算出的合
    // 并值 [xinyu, summary]，已迁移过返回 null。
    // 顺序：必须在 migrateVoiceSwitches1249 之后
    // 调（1249 先把 voiceScopeSummary/Today 的
    // 值并进 voiceCls_summary/chat，1254 再读它
    // 们算 AND）。
    private static volatile boolean voiceSwitchMigrated1254Done;

    public static boolean[] migrateVoiceSwitches1254(
            Context ctx) {
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(
                    "flymebobo_features",
                    Context.MODE_PRIVATE);
            boolean[] merged =
                    migrateVoiceSwitches1254(prefs);
            if (merged != null) {
                try {
                    SettingsStore.saveAll(ctx);
                } catch (Throwable ignored) {
                }
            }
            return merged;
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean[] migrateVoiceSwitches1254(
            SharedPreferences prefs) {
        if (voiceSwitchMigrated1254Done) {
            return null;
        }
        try {
            if (prefs.getBoolean(
                    "voiceSwitchMigrated1254", false)) {
                voiceSwitchMigrated1254Done = true;
                return null;
            }
            boolean[] merged = new boolean[]{
                    fileOrPrefsBool("voiceCls_scene",
                            prefs, true)
                            && fileOrPrefsBool("voiceCls_chat",
                                    prefs, true)
                            && fileOrPrefsBool("voiceCls_home",
                                    prefs, true)
                            && fileOrPrefsBool("voiceCls_patrol",
                                    prefs, true)
                            && fileOrPrefsBool("voiceCls_offwork",
                                    prefs, true)
                            && fileOrPrefsBool("voiceCls_weather",
                                    prefs, true)
                            && fileOrPrefsBool("voiceCls_todoai",
                                    prefs, true)
                            && fileOrPrefsBool("voiceScopeNudge",
                                    prefs, true),
                    fileOrPrefsBool("voiceCls_summary",
                            prefs, true)};
            SharedPreferences.Editor e = prefs.edit();
            e.putBoolean("voiceXinyu", merged[0]);
            e.putBoolean("voiceSummary", merged[1]);
            e.remove("voiceCls_scene");
            e.remove("voiceCls_chat");
            e.remove("voiceCls_home");
            e.remove("voiceCls_patrol");
            e.remove("voiceCls_offwork");
            e.remove("voiceCls_weather");
            e.remove("voiceCls_summary");
            e.remove("voiceCls_todoai");
            e.remove("voiceScopeNudge");
            e.putBoolean("voiceSwitchMigrated1254", true);
            e.commit();
            voiceSwitchMigrated1254Done = true;
            FileLog.i("Voice switches merged 1254: "
                    + "xinyu=" + merged[0]
                    + " summary=" + merged[1]);
            return merged;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Read the APP's saved switches (best effort; on any failure
     * the flags stay at their defaults, i.e. everything on).
     * v464: 先读本地备份文件（/data/local/tmp/，重装不删），文件
     * 里有值就用文件的，没值才读 prefs——文件是普通文件，
     * SystemUI 直接读，不走 createPackageContext，更新后开关
     * 显示记住了、功能却没记住的问题就出在这层读不到。 */
    public static void load(Context systemUiContext) {
        try {
            Context app = systemUiContext.createPackageContext(
                    "com.chenan.flymebobo",
                    Context.CONTEXT_IGNORE_SECURITY);
            SharedPreferences prefs = app.getSharedPreferences(
                    "flymebobo_features", Context.MODE_PRIVATE);
            // v1249: 重复开关合并一次性迁移（见
            // migrateVoiceSwitches1249）——老键值 AND
            // 后落新键、老键删除；返回刚算出的合并值
            // （已迁移过返回 null），下面 voiceCls_* /
            // voiceScopeDownload 赋值用它，免得刚落盘
            // 的新值又被镜像旧值盖回去。
            boolean[] merged1249 =
                    migrateVoiceSwitches1249(prefs);
            // v1254: 发声开关 8＋1 行合成 2 个键（见
            // migrateVoiceSwitches1254）——必须排在
            // 1249 之后（1249 先把旧值并进 voiceCls_
            // summary/chat）；返回刚算出的合并值
            // （已迁移过返回 null），下面 voiceXinyu
            // / voiceSummary 赋值用它，免得刚落盘
            // 的新值又被镜像旧值盖回去。
            boolean[] merged1254 =
                    migrateVoiceSwitches1254(prefs);
            notif = fileOrPrefsBool("notif", prefs, true);
            music = fileOrPrefsBool("music", prefs, true);
            dl = fileOrPrefsBool("dl", prefs, true);
            // v989(P4): 韧性三开关——默认开。
            wdRescue = fileOrPrefsBool("wdRescue", prefs, true);
            nsFallbackCancel = fileOrPrefsBool(
                    "nsFallbackCancel", prefs, true);
            pillLoopGuard = fileOrPrefsBool(
                    "pillLoopGuard", prefs, true);
            code = fileOrPrefsBool("code", prefs, true);
            manualRecognize = fileOrPrefsBool(
                    "manualRecognize", prefs, true);
            manualRecognizeImage = fileOrPrefsBool(
                    "manualRecognizeImage", prefs, true);
            manualTextFast = fileOrPrefsBool(
                    "manualTextFast", prefs, true);
            manualImageFast = fileOrPrefsBool(
                    "manualImageFast", prefs, true);
            scroll = fileOrPrefsBool("scroll", prefs, true);
            miniwindow = fileOrPrefsBool("miniwindow", prefs, true);
            // v478: 反方向的钟——默认关（用户 2026-11-23 “默认关闭”）。
            musicLed = fileOrPrefsBool("musicLed", prefs, false);
            // v524: 敏感打码——总开关 + 锁屏、录屏/投屏分开关，默认全开。
            mask = fileOrPrefsBool("mask", prefs, true);
            maskLock = fileOrPrefsBool("maskLock", prefs, true);
            maskRecord = fileOrPrefsBool("maskRecord", prefs, true);
            // v526: 普通应用也打码——v845 起默认开（wei 导出值）。
            maskApps = fileOrPrefsBool("maskApps", prefs, true);
            // v530: 场景模式总开关——默认开。
            // v1059: 先读老总开关作播种源，再读两个子开关
            // （无存量→用老值播种），最后总闸按派生口径
            // 重算——老用户 sceneMode=false 时两子开关同
            // 步为关、true 时都开，新装默认都开。
            boolean sceneSeed = fileOrPrefsBool(
                    "sceneMode", prefs, true);
            sceneGame = fileOrPrefsBoolSeeded(
                    "sceneGame", prefs, sceneSeed);
            sceneVideo = fileOrPrefsBoolSeeded(
                    "sceneVideo", prefs, sceneSeed);
            sceneMode = sceneGame || sceneVideo;
            FileLog.i("Scene load -> game=" + sceneGame
                    + " video=" + sceneVideo
                    + " seed=" + sceneSeed);
            // v998: 场景中隐藏呼吸灯——默认关。
            sceneHideDot = fileOrPrefsBool("sceneHideDot", prefs, false);
            // v1061: 借道异常主动提醒——总开关默认开、
            // 夜间也闪默认关。
            borrowAlert = fileOrPrefsBool("borrowAlert", prefs, true);
            borrowAlertNight = fileOrPrefsBool(
                    "borrowAlertNight", prefs, false);
            // v532: 视频App进不进音乐胶囊——v845 起默认关（wei 导出值）。
            musicVideo = fileOrPrefsBool("musicVideo", prefs, false);
            // v540: 自动复制验证码——默认开（= v244 起的老行为）。
            autoCopyCode = fileOrPrefsBool("autoCopyCode", prefs, true);
            // v546: 长按菜单——默认开。
            longPressMenu = fileOrPrefsBool("longPressMenu", prefs, true);
            // v555: 安静规则——连发/@我突破默认开。
            burstBreak = fileOrPrefsBool("burstBreak", prefs, true);
            mentionBreak = fileOrPrefsBool("mentionBreak", prefs, true);
            // v543: 回看保留时长（字符串 prefs，默认
            // "10" 分钟，v845 按 wei 导出值）。
            // v545: 跟布尔开关同路改走文件优先——只读 prefs 时
            // SystemUI 重启后读到的是旧快照（wei 实测：界面显
            // 示 1 分钟、实际按默认过期）。
            recallTtlMin = parseRecallTtlMin(
                    fileOrPrefsString("recallTtlMin", prefs, "10"));
            // 轻气泡是唯一模式：不读存量值（旧用户 false
            // 残值直接越过），恒为 true。
            lightMode = true;
            lightPanelWhite = fileOrPrefsBool(
                    "lightPanelWhite", prefs, false);
            lightMusicCard = fileOrPrefsBool(
                    "lightMusicCard", prefs, true);
            lightMusicScreen = fileOrPrefsBool(
                    "lightMusicScreen", prefs, true);
            // v879: 飘音符两开关（v891 飘歌词已删，
            // 落盘旧键无人再读）。v914: 全卡默认改开、
            // 音乐卡仍默认关（已存值不覆盖）。
            musicFloatCard = fileOrPrefsBool(
                    "musicFloatCard", prefs, false);
            musicFloatAll = fileOrPrefsBool(
                    "musicFloatAll", prefs, true);
            // v886: 歌词药丸飘音符（默认关）。
            lyricPillFloat = fileOrPrefsBool(
                    "lyricPillFloat", prefs, false);
            // v969: 歌词渐变流转（默认关）。
            lyricFlow = fileOrPrefsBool(
                    "lyricFlow", prefs, false);
            // v970: 歌词胶囊流光边框（默认关）。
            lyricBorderFlow = fileOrPrefsBool(
                    "lyricBorderFlow", prefs, false);
            // v873: 弹出通知跟随呼吸灯（默认开）+ 独
            // 立位置（字符串，空 = 默认 0.122）。
            pillFollowDot = fileOrPrefsBool(
                    "pillFollowDot", prefs, true);
            lightPillY = fileOrPrefsString(
                    "lightPillY", prefs, "");
            // v877: 到达药丸显示三档（默认 few）+ 通
            // 知叠加（默认关）。
            pillShow = parsePillShow(
                    fileOrPrefsString("pillShow",
                            prefs, "few"));
            // v911: 角标样式（默认 num = 数字）。
            badgeStyle = parseBadgeStyle(
                    fileOrPrefsString("badgeStyle",
                            prefs, "num"));
            pillStack = fileOrPrefsBool(
                    "pillStack", prefs, false);
            // v1026: 连发合并，默认开（wei 预览定版）。
            burstMerge = fileOrPrefsBool(
                    "burstMerge", prefs, true);
            impSort = fileOrPrefsBool(
                    "impSort", prefs, true);
            impBadgesDisabled = fileOrPrefsString(
                    "impBadgesDisabled", prefs, "");
            // v1244: 播报区分（默认：只念重要的
            // 关、四类全开）；v1245: 只念重要的
            // 默认改关（关 = 全部都念），震动整套
            // 摘除，新增验证码播报开关默认开。
            readImpOnly = fileOrPrefsBool(
                    "readImpOnly", prefs, false);
            readGradeExcept = fileOrPrefsBool(
                    "readGradeExcept", prefs, true);
            readGradeFamily = fileOrPrefsBool(
                    "readGradeFamily", prefs, true);
            readGradeMention = fileOrPrefsBool(
                    "readGradeMention", prefs, true);
            readGradeTag = fileOrPrefsBool(
                    "readGradeTag", prefs, true);
            readVcode = fileOrPrefsBool(
                    "readVcode", prefs, true);
            // v1254: 发声开关只留两个键（心语发声／
            // 摘要发声，默认全开；旧 8 个 voiceCls_*
            // ＋voiceScopeNudge 已合进它们，见上
            // migrate 调用与迁移方法）。
            voiceXinyu = merged1254 != null ? merged1254[0]
                    : fileOrPrefsBool(
                            "voiceXinyu", prefs, true);
            voiceSummary = merged1254 != null ? merged1254[1]
                    : fileOrPrefsBool(
                            "voiceSummary", prefs, true);
            // v1248: 到时提醒六小类出声开关，默认全开。
            voiceTimed_todo = fileOrPrefsBool(
                    "voiceTimed_todo", prefs, true);
            voiceTimed_charge = fileOrPrefsBool(
                    "voiceTimed_charge", prefs, true);
            voiceTimed_storage = fileOrPrefsBool(
                    "voiceTimed_storage", prefs, true);
            voiceTimed_screen = fileOrPrefsBool(
                    "voiceTimed_screen", prefs, true);
            voiceTimed_ticket = fileOrPrefsBool(
                    "voiceTimed_ticket", prefs, true);
            // v1257: 票务倒数播报开关，默认开。
            voiceTicketCountdown = fileOrPrefsBool(
                    "voiceTicketCountdown", prefs, true);
            // v900: 通知卡大卡模式，默认关（wei 定）。
            lightNotifBigCard = fileOrPrefsBool(
                    "lightNotifBigCard", prefs, false);
            // v876: 形态恢复可选——读存量值，默认
            // true（细边，见字段注）：现有用户形态
            // 不变，想换小签去设置里点。
            lightSlimDot = fileOrPrefsBool(
                    "lightSlimDot", prefs, true);
            // v883: 小签光晕开关，默认开（关了的使用
            // 者是少数，存量无此键时保持 v876 恢复
            // 小签时的原样：带光晕）。
            lightTabGlow = fileOrPrefsBool(
                    "lightTabGlow", prefs, true);
            lightDotSteady = fileOrPrefsBool(
                    "lightDotSteady", prefs, true);
            msgRemind = fileOrPrefsBool(
                    "msgRemind", prefs, true);
            msgRemindContent = fileOrPrefsBool(
                    "msgRemindContent", prefs, true);
            keepOriginal = fileOrPrefsBool(
                    "keepOriginal", prefs, false);
            // v983: 锁屏显示通知，默认关（=现行行为）。
            lockShowNotif = fileOrPrefsBool(
                    "lockShowNotif", prefs, false);
            // v896: 信息卡常驻默认开（开关已摘除）——
            // 不再读存值，存量关值一律按开走，共享槽
            // 与今日心语生成从此无开关可关。
            lightTodayCard = true;
            // v1239: 总开关默认开（同字段口径）。
            aiEnabled = fileOrPrefsBool(
                    "aiEnabled", prefs, true);
            aiSummary = fileOrPrefsBool(
                    "aiSummary", prefs, true);
            // v1268: 场景心语 AI 开关（aiCls_scene）
            // 镜像——默认开。
            aiClsScene = fileOrPrefsBool(
                    "aiCls_scene", prefs, true);
            // v991: 语音播报十键（总开关默认关，其余
            // 默认开；口径见字段处注）。
            voiceAnnounce = fileOrPrefsBool(
                    "voiceAnnounce", prefs, false);
            voiceLockScreen = fileOrPrefsBool(
                    "voiceLockScreen", prefs, true);
            voiceBorrow = fileOrPrefsBool(
                    "voiceBorrow", prefs, true);
            voiceScopeArrival = fileOrPrefsBool(
                    "voiceScopeArrival", prefs, true);
            voiceScopeMsg = fileOrPrefsBool(
                    "voiceScopeMsg", prefs, true);
            // v1249: voiceScopeSummary/Today
            // 已合进 voiceCls_*（见上 migrate 调用
            // 与迁移方法），这里不再读老键。
            // v1254: voiceScopeNudge 已合进 voiceXinyu
            // （见上 migrate 调用与迁移方法），这里
            // 不再读老键。
            voiceScopeDownload = merged1249 != null
                    ? merged1249[2]
                    : fileOrPrefsBool(
                            "voiceScopeDownload",
                            prefs, true);
            // v1000: 语速/音调倍率（字符串键，口径见
            // 字段处注）。
            voiceRate = parseVoiceRate(
                    fileOrPrefsString("voiceRate",
                            prefs, "1.0"));
            voicePitch = parseVoicePitch(
                    fileOrPrefsString("voicePitch",
                            prefs, "1.0"));
            // v1002: 音色（字符串键，口径见字段处注）。
            voiceSpeaker = parseVoiceSpeaker(
                    fileOrPrefsString("voiceSpeaker",
                            prefs, VOICE_SPEAKER_DEFAULT));
            // v1154: 自带 Key 语音非密四值——只认镜
            // 像文件（真配置在 App 进程私有 prefs，
            // 本进程 prefs 快照里没有、也不许有）。
            String ttsBase = SettingsStore
                    .fileFeatureString("aiTtsBase");
            aiTtsBase = ttsBase == null ? ""
                    : ttsBase.trim();
            aiTtsModel = OwnKeyTts.parseModel(
                    SettingsStore.fileFeatureString(
                            "aiTtsModel"));
            aiTtsVoice = OwnKeyTts.parseVoiceForModel(
                    aiTtsModel,
                    SettingsStore.fileFeatureString(
                            "aiTtsVoice"));
            Boolean ttsReady = SettingsStore
                    .fileFeature("aiTtsReady");
            aiTtsReady = ttsReady != null
                    && ttsReady.booleanValue();
            // v1156: 语音委托启用态（镜像单键，
            // CfgShare 算好递来；缺省关）。
            Boolean viaP = SettingsStore
                    .fileFeature("ttsViaPrimary");
            ttsViaPrimary = viaP != null
                    && viaP.booleanValue();
            // v1011: 普通通知播报详细程度（字符串
            // 键，口径见字段处注）。
            voiceNormalDetail = parseVoiceNormalDetail(
                    fileOrPrefsString("voiceNormalDetail",
                            prefs, "full"));
            // v1029: 只在戴耳机时播报（默认关）与指
            // 定耳机（字符串键，addr 空 = 任何耳机）。
            voiceHeadphoneOnly = fileOrPrefsBool(
                    "voiceHeadphoneOnly", prefs, false);
            voiceHeadphoneAddr = fileOrPrefsString(
                    "voiceHeadphoneAddr", prefs, "");
            voiceHeadphoneName = fileOrPrefsString(
                    "voiceHeadphoneName", prefs, "");
            // v1085: 到家破例开关（默认开 = v1030
            // 现行行为，关了才取消破例）。
            voiceHomeBypass = fileOrPrefsBool(
                    "voiceHomeBypass", prefs, true);
            // v1143: 独立家规 voiceHomeSpeaker——
            // 新键没存过时以旧 voiceHomeBypass 的
            // 存量值落初始态（一次性迁移，读穿式：
            // 用户拨过新行后新键落盘、此后以新键
            // 为准）；迁移只打一行日志（静态哨兵
            // 防多进程重复打）。
            voiceHomeSpeaker = fileOrPrefsBool(
                    "voiceHomeSpeaker", prefs,
                    voiceHomeBypass);
            if (!voiceHomeSpeakerMigratedLogged) {
                voiceHomeSpeakerMigratedLogged = true;
                FileLog.i("Light voiceHomeSpeaker"
                        + " init=" + voiceHomeSpeaker
                        + " (migrated from"
                        + " voiceHomeBypass)");
            }
            // v1181: 面板手动开关常驻（默认关 =
            // v1179 现行显形口径：只在插着耳机时
            // 出片）。
            voiceChipAlways = fileOrPrefsBool(
                    "voiceChipAlways", prefs, false);
            // v1167: 到家播报冷却 + 判定测试开关
            // 组（默认全开 = 现行行为）。
            voiceHomeRemindCooldown = fileOrPrefsBool(
                    "voiceHomeRemindCooldown", prefs,
                    true);
            // v1237: 到家问候总开关（默认开 = 现行行为）。
            voiceHomeHello = fileOrPrefsBool(
                    "voiceHomeHello", prefs, true);
            verdictEnabled = fileOrPrefsBool(
                    "verdictEnabled", prefs, true);
            verdictEvGps = fileOrPrefsBool(
                    "verdictEvGps", prefs, true);
            verdictEvWifi = fileOrPrefsBool(
                    "verdictEvWifi", prefs, true);
            verdictEvCell = fileOrPrefsBool(
                    "verdictEvCell", prefs, true);
            verdictEvBt = fileOrPrefsBool(
                    "verdictEvBt", prefs, true);
            verdictQuorum2of4 = fileOrPrefsBool(
                    "verdictQuorum2of4", prefs, true);
            // v1153: 安全开关初值（覆盖 v1151 的逐
            // 项 load）——存量承接按不夺已有：①
            // safetyMaster 已落盘（用户亲手拨过或导
            // 入恢复过）→ 以落盘值为准；② 未落盘且
            // v1151 九项逐项的有效值全开（两验证码
            // 项的有效值带 v1096 点版本号解锁承接、
            // 与 v1151 load 同口径）→ 承接为关（已
            // 开放），safetyOpenInherited 置 true
            // 供安全区灰字注明来源；③ 其余 → 默认
            // 开（防护）。九项旧键自此只读不写、键
            // 本身退役。
            // v1155: 初值计算收进 safetyMaster-
            // Effective / safetyLegacyAllNineOpen
            // 两个静态助手（全树唯一口径——各进
            // 程 load 与 CfgShare / MorningReceiver
            // / MemoryFacts / UsageFacts 的直读点
            // 同走这一处，不再各读各的裸 prefs，
            // 杜绝门控值分叉）。
            boolean masterStored =
                    safetyMasterStored(prefs);
            if (masterStored) {
                safetyMaster = fileOrPrefsBool(
                        "safetyMaster", prefs, true);
                safetyOpenInherited = false;
            } else {
                boolean allNineOpen =
                        safetyLegacyAllNineOpen(prefs);
                safetyMaster = !allNineOpen;
                safetyOpenInherited = allNineOpen;
                if (allNineOpen
                        && !safetyInheritLogged) {
                    safetyInheritLogged = true;
                    FileLog.i("Light safetyMaster init"
                            + "=off (inherited: v1151"
                            + " all nine items open)");
                }
            }
            aiVcodeFallback = fileOrPrefsBool(
                    "aiVcodeFallback", prefs, false);
            voiceVcodeSpeak = fileOrPrefsBool(
                    "voiceVcodeSpeak", prefs, false);
            // v1091: 出口手动选择（字符串键，默认
            // "" = 自动）；v1089 压制布尔若还留着
            // true 且本键未设，一次性折算成手动耳
            // 机（旧压制语义 = 在家手动选了耳机），
            // 此后旧键不再读。v1182: 取值仍三类
            // （未设/扬声器/耳机），本块口径不变。
            voiceOutletManual = parseVoiceOutletManual(
                    fileOrPrefsString(
                            "voiceOutletManual", prefs,
                            ""));
            if (voiceOutletManual.isEmpty()
                    && fileOrPrefsBool(
                            "voiceHomeSuppress", prefs,
                            false)) {
                voiceOutletManual = "headphone";
            }
            aiTodayLine = fileOrPrefsBool(
                    "aiTodayLine", prefs, true);
            aiSrcTag = fileOrPrefsBool(
                    "aiSrcTag", prefs, true);
            agentSwap = fileOrPrefsBool(
                    "agentSwap", prefs, false);
            agentSwapMode = parseAgentSwapMode(
                    fileOrPrefsString("agentSwapMode",
                            prefs, "free"));
            agentRobotTool = fileOrPrefsBool(
                    "aicyRobotTool", prefs, false);
            robotBrainSwap = fileOrPrefsBool(
                    "robotBrainSwap", prefs, false);
            robotBrainMode = parseRobotBrainMode(
                    fileOrPrefsString("robotBrainMode",
                            prefs, "free"));
            aiFlashSceneFollow = fileOrPrefsBool(
                    "aiFlashSceneFollow", prefs, true);
            // v1010: 锁屏摘要，默认关（=现行行为）。
            lockSummary = fileOrPrefsBool(
                    "lockSummary", prefs, false);
            lightSlimLen = parseLightSlimLen(
                    fileOrPrefsString("lightSlimLen",
                            prefs, "61"));
            lightBreathPeriodMs = parseLightBreathPeriodMs(
                    fileOrPrefsString("lightBreathPeriodMs",
                            prefs, "3200"));
            aiSummaryShow = parseAiSummaryShow(
                    fileOrPrefsString("aiSummaryShow",
                            prefs, "always"));
            aiTags = fileOrPrefsBool("aiTags", prefs, true);
            // v1034: 标签类型开关被关集（字符串键，
            // 口径见字段处注）。
            aiTagsDisabled = TagSwitches.normalize(
                    fileOrPrefsString("aiTagsDisabled",
                            prefs, ""));
            // 标签位置（字符串键，口径见字段处注；
            // 默认 after = 应用名后面）。
            aiTagPos = parseAiTagPos(
                    fileOrPrefsString("aiTagPos",
                            prefs, "after"));
            // v1039: 标签样式（字符串键，口径见字段
            // 处注；默认 sat = 饱和）。
            aiTagStyle = parseAiTagStyle(
                    fileOrPrefsString("aiTagStyle",
                            prefs, "sat"));
            infoCards = fileOrPrefsBool(
                    "infoCards", prefs, true);
            infoRemind = fileOrPrefsBool(
                    "infoRemind", prefs, true);
            // v1257: 票务精确闹钟开关默认关、倒数开关默认开。
            infoRemindExact = fileOrPrefsBool(
                    "infoRemindExact", prefs, false);
            infoRemindCountdown = fileOrPrefsBool(
                    "infoRemindCountdown", prefs, true);
            infoCalAuto = fileOrPrefsBool(
                    "infoCalAuto", prefs, true);
            lanSync = fileOrPrefsBool(
                    "lanSync", prefs, false);
            // v980: 信息卡实时天气背景，默认开。
            infoWxBg = fileOrPrefsBool(
                    "infoWxBg", prefs, true);
            lightDotPos = parseLightDotPos(
                    fileOrPrefsString("lightDotPos", prefs, "L0"));
            festSkinDismissed = fileOrPrefsString(
                    "festSkinDismissed", prefs, "");
            festSkinManual = parseFestSkinManual(
                    fileOrPrefsString("festSkinManual",
                            prefs, ""));
            festSkinManualDay = fileOrPrefsString(
                    "festSkinManualDay", prefs, "");
            // v1124: 通用皮肤选中款恢复为功能键
            // （v1111 的一次性迁移垫片已摘除——它
            // 若留着会把活键误当残值删掉；该垫片
            // 在 v1111–v1123 期间早已对存量机器执
            // 行完毕，摘除无回溯影响）。自此本键
            // 与 festSkinManual 同口径加载。
            commonSkin = parseCommonSkin(
                    fileOrPrefsString("commonSkin",
                            prefs, ""));
            // v1125 存量迁移（黑/白模式取消）：没
            // 选过通用皮肤的存量用户，按升级前存
            // 的 lightPanelWhite 值映射——原黑模式
            // →曜石、原白模式→月白，升级后第一眼
            // 视觉与升级前一致；新装用户（两键都
            // 缺省）落曜石（原黑模式缺省口径）。
            // 本段只做内存态迁移（两进程同输入同
            // 结果、确定性一致）；落盘由 App 进程
            // MainActivity 的一次性迁移补齐（见
            // migrateSkinBaselineIfNeeded）。
            // v1128（wei 定）：默认皮改星夜——无已
            // 存选择（新装/未选过/迁移无值）时兜底
            // 不再按旧黑白映射，一律落 xingye；已
            // 存选择（parseCommonSkin 已收的合法值，
            // 含 v1125 迁移已落盘的曜石/月白）在本
            // 段之前已定，不进本分支、绝不覆盖。
            if (commonSkin == null
                    || commonSkin.length() == 0) {
                commonSkin = "xingye";
                FileLog.i("CommonSkin migrate -> "
                        + commonSkin + " (from legacy"
                        + " lightPanelWhite="
                        + lightPanelWhite + ")");
                FileLog.i("CommonSkin default -> "
                        + "xingye (no stored selection"
                        + ", legacyWhite="
                        + lightPanelWhite + ")");
            }
            // 派生回填：深浅恒认选中款 lightSide。
            FestSkin.Skin migSkin = FestSkin
                    .commonById(commonSkin);
            if (migSkin != null) {
                lightPanelWhite = migSkin.lightSide;
            }
            lightDotY = fileOrPrefsString(
                    "lightDotY", prefs, "0.122");
            lightDotYLand = fileOrPrefsString(
                    "lightDotYLand", prefs, "");
            lightPanelStyle = parseLightPanelStyle(
                    fileOrPrefsString("lightPanelStyle", prefs,
                            "292,5,18,79,80"));
            lightDotColor = parseLightDotColor(
                    fileOrPrefsString("lightDotColor", prefs,
                            "blue"));
            FileLog.i("Light load -> mode=" + lightMode
                    + " pos=" + lightDotPos
                    + " style=" + lightPanelStyle
                    + " dotColor=" + lightDotColor
                    // v1027: 设置转储带上气泡显示档与叠
                    // 加开关现值——药丸久挂类反馈先对这
                    // 行（档位决定收尾语义）。
                    + " pillShow=" + pillShow
                    + " pillStack=" + pillStack);
            // v715: 记下这次载入实际读到的设置镜像位置（没读到
            // 文件就是 none，说明走的是 prefs——SystemUI 侧的
            // prefs 可能是旧快照）。用户反馈“重启后变经典”时，
            // 对着这行和 SettingsStore save 行就能定位断在哪环。
            FileLog.i("SettingsStore read src="
                    + (SettingsStore.lastReadPath() == null
                            ? "none"
                            : SettingsStore.lastReadPath()));
            // v545: 载入值打一行日志，下轮日志核对重启后读对没。
            FileLog.i("RecallTtl load -> " + recallTtlMin
                    + " min");
        } catch (Throwable ignored) {
            // Defaults (all on) stand.
        }
    }

    /** v535: 逐键安全读字符串 prefs：类型不对（被旧备份写成
     * 布尔等）就回默认值，不抛、不连累其它键。 */
    private static String stringPref(SharedPreferences prefs,
            String key, String def) {
        try {
            String v = prefs.getString(key, def);
            return v == null ? def : v;
        } catch (Throwable ignored) {
            return def;
        }
    }

    // v1243: 面板开关快照（wei 定：修 v1242 面板开关
    // 不同步——新装后存档缺键，面板第一次按启动默认
    // 开画，付费标与实时天气卡片凭空出现，重进 App
    // 才恢复）。面板渲染只认本次打开时读到的存档快
    // 照：reloadPanelSwitches 在每次开面板时重读存
    // 档回填；App 广播（set）只改静态活值（药丸等
    // 非面板消费点照常用），绝不直接改这两枚快照；
    // 缺键时快照按关（不按默认开画），等存档落盘后
    // 再画——App 侧启动补种见 MainActivity v335 段
    // v1243 补丁。快照初值关：只在开面板重读后才被
    // 读到，读前无面板可画。
    public static volatile boolean panelAiSrcTag = false;
    public static volatile boolean panelInfoWxBg = false;

    /** v1243: 只认落盘值——镜像文件有就用镜像的；
     * 没有再看 prefs 是否含键；两处都没有回 null
     * （缺键），调用方按「不画」处理，绝不回默认开。 */
    private static Boolean storedBool(String key,
            SharedPreferences prefs) {
        Boolean v = SettingsStore.fileFeature(key);
        if (v != null) {
            return v;
        }
        try {
            if (prefs != null && prefs.contains(key)) {
                return Boolean.valueOf(
                        prefs.getBoolean(key, false));
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** v1243: 面板每次打开重读一遍开关存档（Bubble-
     * Window.showLightPanelInternal 入口调用），不吃
     * 启动时缓存的静态值。两枚点名开关（aiSrcTag /
     * infoWxBg）只认落盘值、缺键按关，快照与静态同
     * 值回填；其余面板内容开关同 load 口径重读（缺
     * 键走既有默认）。读不到存档（异常）时静态与快
     * 照原地不动，本次开面板按旧值画、不崩。 */
    public static void reloadPanelSwitches(
            Context systemUiContext) {
        if (systemUiContext == null) {
            return;
        }
        try {
            Context app = systemUiContext
                    .createPackageContext(
                            "com.chenan.flymebobo",
                            Context.CONTEXT_IGNORE_SECURITY);
            SharedPreferences prefs = app
                    .getSharedPreferences(
                            "flymebobo_features",
                            Context.MODE_PRIVATE);
            Boolean srcTag = storedBool("aiSrcTag", prefs);
            Boolean wxBg = storedBool("infoWxBg", prefs);
            aiSrcTag = srcTag != null
                    && srcTag.booleanValue();
            infoWxBg = wxBg != null
                    && wxBg.booleanValue();
            panelAiSrcTag = aiSrcTag;
            panelInfoWxBg = infoWxBg;
            lightMusicCard = fileOrPrefsBool(
                    "lightMusicCard", prefs, true);
            lightMusicScreen = fileOrPrefsBool(
                    "lightMusicScreen", prefs, true);
            musicFloatCard = fileOrPrefsBool(
                    "musicFloatCard", prefs, false);
            musicFloatAll = fileOrPrefsBool(
                    "musicFloatAll", prefs, true);
            impSort = fileOrPrefsBool(
                    "impSort", prefs, true);
            burstMerge = fileOrPrefsBool(
                    "burstMerge", prefs, true);
            lightNotifBigCard = fileOrPrefsBool(
                    "lightNotifBigCard", prefs, false);
            aiTags = fileOrPrefsBool(
                    "aiTags", prefs, true);
            aiTagsDisabled = TagSwitches.normalize(
                    fileOrPrefsString("aiTagsDisabled",
                            prefs, ""));
            aiTagPos = parseAiTagPos(
                    fileOrPrefsString("aiTagPos",
                            prefs, "after"));
            aiTagStyle = parseAiTagStyle(
                    fileOrPrefsString("aiTagStyle",
                            prefs, "sat"));
            impBadgesDisabled = fileOrPrefsString(
                    "impBadgesDisabled", prefs, "");
            lightPanelStyle = parseLightPanelStyle(
                    fileOrPrefsString("lightPanelStyle",
                            prefs, "292,5,18,79,80"));
            FileLog.i("PanelSwitch reload -> aiSrcTag="
                    + aiSrcTag
                    + (srcTag == null ? "(absent)"
                            : "(stored)")
                    + " infoWxBg=" + infoWxBg
                    + (wxBg == null ? "(absent)"
                            : "(stored)"));
        } catch (Throwable ignored) {
        }
    }

    /** v464: 文件优先，文件里没有再读 prefs。 */
    private static boolean fileOrPrefsBool(String key,
            SharedPreferences prefs, boolean def) {
        Boolean v = SettingsStore.fileFeature(key);
        if (v != null) {
            return v;
        }
        return prefs.getBoolean(key, def);
    }

    /** v1155: safetyMaster 是否已落盘（镜像文件
     *  或 prefs 任一有键）——落盘值永远优先于承
     *  接推导（用户亲手拨过/导入恢复过）。 */
    public static boolean safetyMasterStored(
            SharedPreferences prefs) {
        return SettingsStore.fileFeature(
                        "safetyMaster") != null
                || (prefs != null && prefs.contains(
                        "safetyMaster"));
    }

    /** v1155: v1151 九项逐项有效值是否全开（承接
     *  推导的输入；两验证码项带 v1096 解锁兜底，
     *  与 v1153 load 原口径一字不动）。 */
    public static boolean safetyLegacyAllNineOpen(
            SharedPreferences prefs) {
        if (prefs == null) {
            return false;
        }
        boolean legacyVcodeUnlock = fileOrPrefsBool(
                "vcodeSecretUnlocked", prefs, false);
        return fileOrPrefsBool("secAiOut", prefs,
                        false)
                && fileOrPrefsBool("secVcodeAi",
                        prefs, legacyVcodeUnlock)
                && fileOrPrefsBool("secVcodeSpeak",
                        prefs, legacyVcodeUnlock)
                && fileOrPrefsBool("secCallerId",
                        prefs, false)
                && fileOrPrefsBool("secDataVia",
                        prefs, false)
                && fileOrPrefsBool("secContacts",
                        prefs, false)
                && fileOrPrefsBool("secLocation",
                        prefs, false)
                && fileOrPrefsBool("secUsage",
                        prefs, false)
                && fileOrPrefsBool("secCfgKeys",
                        prefs, false);
    }

    /** v1155: 安全开关有效值——全树唯一口径。安
     *  全区（MainActivity 物化后读 prefs）、各进
     *  程 FeatureFlags.safetyMaster（load 同此计
     *  算）、CfgShare / MorningReceiver /
     *  MemoryFacts / UsageFacts 的直读点都收敛
     *  到这里：已落盘 → 落盘值；未落盘 → 九项全
     *  开承接为关（开放）、其余默认开（防护）。
     *  prefs 可为 null（只剩镜像/默认兜底）。 */
    public static boolean safetyMasterEffective(
            SharedPreferences prefs) {
        if (safetyMasterStored(prefs)) {
            Boolean v = SettingsStore.fileFeature(
                    "safetyMaster");
            if (v != null) {
                return v.booleanValue();
            }
            return prefs != null
                    && prefs.getBoolean(
                            "safetyMaster", true);
        }
        return !safetyLegacyAllNineOpen(prefs);
    }

    /** v1059: 带播种的读法——文件与 prefs 两处都没有该键
     * 的存量时回 seed（迁移播种用，如 sceneGame/sceneVideo
     * 以老 sceneMode 存量播种）；任一处有存量就按存量。 */
    private static boolean fileOrPrefsBoolSeeded(String key,
            SharedPreferences prefs, boolean seed) {
        Boolean v = SettingsStore.fileFeature(key);
        if (v != null) {
            return v;
        }
        try {
            if (prefs != null && prefs.contains(key)) {
                return prefs.getBoolean(key, seed);
            }
        } catch (Throwable ignored) {
        }
        return seed;
    }

    /** v545: 字符串键的文件优先版（与 fileOrPrefsBool 同路）：
     * 文件里有原始字符串就用文件的，没有再逐键安全读 prefs。 */
    private static String fileOrPrefsString(String key,
            SharedPreferences prefs, String def) {
        String v = SettingsStore.fileFeatureString(key);
        if (v != null) {
            return v;
        }
        return stringPref(prefs, key, def);
    }
}
