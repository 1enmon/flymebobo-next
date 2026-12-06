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
    public static volatile boolean lightPanelWhite = false;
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
    // 默认关（v845 wei 再次确认：不按导出值改，恒默认
    // 关）；摘要/打标子开关默认开（依附总开关）。
    // Key 只存 App 进程私有 prefs（flymebobo_ai），
    // 不进本类（SystemUI 不碰 Key）。
    public static volatile boolean aiEnabled = false;
    public static volatile boolean aiSummary = true;
    // v991: 语音播报（wei 定版）——总开关默认关；锁屏
    // 播报默认开（关 = 锁屏时不念、解锁也不补）；借道
    // 优先默认开（先借 Aicy 云端音色、失败/超时自动
    // 回退系统 TTS；关 = 只用系统 TTS）。范围七档 =
    // 现有出声节点逐个一颗：普通通知 / 消息提醒 /
    // AI 摘要 / 今日心语 / 主动提醒 / 早报 / 下载完
    // 成，默认全开（依附总开关）。判定全在
    // VoiceAnnouncer（SystemUI 侧），NS 不读这些键。
    public static volatile boolean voiceAnnounce = false;
    public static volatile boolean voiceLockScreen = true;
    public static volatile boolean voiceBorrow = true;
    public static volatile boolean voiceScopeArrival = true;
    public static volatile boolean voiceScopeMsg = true;
    public static volatile boolean voiceScopeSummary = true;
    public static volatile boolean voiceScopeToday = true;
    public static volatile boolean voiceScopeNudge = true;
    public static volatile boolean voiceScopeMorning = true;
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
    // v1011: 普通通知播报详细程度（wei 定三档，
    // 句式为来源打头的成句播报）——字符串键
    // "voiceNormalDetail"（镜像/FEATURE_TOGGLE
    // 同音色口径，广播带 detail extra）。app =
    // 只报来源「{应用名}有一条新通知」（同应用
    // 连来多条在播报队列里合并成「{应用名}有 N
    // 条新通知」只念一次）；title = 「{应用名}
    // 提醒你，{标题}」、不念正文；full = 标题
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

    // v1035: 标签位置两档（字符串键 "aiTagPos"，
    // wei 点定设置里可换）： "body" = 正文前
    // （v1034 C 案，默认——保持 v1034 现状、老用
    // 户升级不跳变）/ "tail" = 右端（v1032 原尾
    // 栈：chip 在上、时间在下、右对齐）。存储/同
    // 步同 aiTagsDisabled 口径（镜像 + FEATURE_
    // TOGGLE 的 show extra）；消费只在 SystemUI
    // 的 BubbleWindow.buildLightRow 建行分流，
    // NS 本端只记活值。
    public static volatile String aiTagPos = "body";

    /** v1035: 标签位置解析（只有精确 tail 才走
     * 尾栈，其余一律 body = 正文前）。 */
    public static String parseAiTagPos(String raw) {
        if (raw != null && "tail".equals(raw.trim()
                .toLowerCase(java.util.Locale.US))) {
            return "tail";
        }
        return "body";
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

    /** v1039: 标签样式解析（只有精确 light /
     * outline 才走那两档，其余一律 sat = 饱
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
        }
        return "sat";
    }

    // v601: 信息卡片（本地解析火车票/机票/快递/账单，
    // 只在轻气泡面板成卡）——本地功能无隐私成本，总
    // 开关与自动提醒默认都开。
    public static volatile boolean infoCards = true;
    public static volatile boolean infoRemind = true;
    // v1062: 信息卡自动入日历总开关（默认开；裁
    // 决在 NS 接收处读 prefs，此字段供同口径读
    // 取/日志）。
    public static volatile boolean infoCalAuto = true;
    // v564: 轻气泡小签位置——与已移除的两点同格式同刻度
    // （字符串 prefs + 文件镜像，fileOrPrefsString）：首字
    // L/R=贴左边/右边，尾数 0/1/2=靠上/中间/靠下。改位置
    // 走 FEATURE_TOGGLE 带 pos extra（设置页）或拖动经
    // NotificationService.ACTION_SET_LIGHT_DOT_POS 落盘回推。
    // v845: 默认改 "L0"（左·靠上）+ 自由高度默认
    // "0.122"（wei 令：以他导出的配置为新装默认）。
    public static volatile String lightDotPos = "L0";
    // v1064: 节日皮肤【临时调试】强制指定（wei 点名加
    // 的调试口径，不是皮肤开关——皮肤本身全自动、无
    // 开关）：值 = FestSkin 的皮肤 id（节日/节气），
    // "auto" = 跟随日期（默认）。设置页「数据与关于」
    // 卡尾的临时调试行写入，走 FEATURE_TOGGLE 的 pos
    // 通道同 lightDotPos 口径；正式发版前是否摘除等
    // wei 后话。
    public static volatile String festSkinOverride = "auto";
    // v1073: 节日皮肤【撤下标记】（wei 08:03 退出法
    // 定版）：值 = 被用户切黑白撤下的皮肤实例键
    // （"皮肤id@锚日dayNum"，FestSkin 锚键口径）。
    // 用户在皮肤在场时手动切一次黑/白，MainActivity
    // 把当前实例键写进本键（prefs + 镜像 + FEATURE_
    // TOGGLE 的 pos 广播），FestSkin.current() 命中
    // 即不再返回该皮肤——本窗口内不自动盖回，下个
    // 节日锚日不同、照常上身。空 = 无撤下记录。
    public static volatile String festSkinDismissed = "";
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
        int[] out = {292, 5, 18, 79, 80, 100, 100, 100, 0};
        int[] min = {240, 3, 0, 30, 80, 30, 30, 30, 0};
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

    /** v1064: 节日皮肤调试 override 解析：合法皮肤
     * id 直收，其余一律回 "auto"（跟随日期）。 */
    public static String parseFestSkinOverride(String raw) {
        if (raw != null) {
            String s = raw.trim();
            if (FestSkin.isKnownId(s)) {
                return s;
            }
        }
        return "auto";
    }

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
            lightPanelWhite = enabled;
            FileLog.i("Light panelWhite -> "
                    + (enabled ? "on" : "off"));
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
        } else if ("voiceScopeSummary".equals(key)) {
            voiceScopeSummary = enabled;
            FileLog.i("Light voiceScopeSummary -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceScopeToday".equals(key)) {
            voiceScopeToday = enabled;
            FileLog.i("Light voiceScopeToday -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceScopeNudge".equals(key)) {
            voiceScopeNudge = enabled;
            FileLog.i("Light voiceScopeNudge -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceScopeMorning".equals(key)) {
            voiceScopeMorning = enabled;
            FileLog.i("Light voiceScopeMorning -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceScopeDownload".equals(key)) {
            voiceScopeDownload = enabled;
            FileLog.i("Light voiceScopeDownload -> "
                    + (enabled ? "on" : "off"));
        } else if ("voiceHeadphoneOnly".equals(key)) {
            voiceHeadphoneOnly = enabled;
            FileLog.i("Light voiceHeadphoneOnly -> "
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
            aiEnabled = fileOrPrefsBool(
                    "aiEnabled", prefs, false);
            aiSummary = fileOrPrefsBool(
                    "aiSummary", prefs, true);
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
            voiceScopeSummary = fileOrPrefsBool(
                    "voiceScopeSummary", prefs, true);
            voiceScopeToday = fileOrPrefsBool(
                    "voiceScopeToday", prefs, true);
            voiceScopeNudge = fileOrPrefsBool(
                    "voiceScopeNudge", prefs, true);
            voiceScopeMorning = fileOrPrefsBool(
                    "voiceScopeMorning", prefs, true);
            voiceScopeDownload = fileOrPrefsBool(
                    "voiceScopeDownload", prefs, true);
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
            // v1035: 标签位置（字符串键，口径见字段
            // 处注；默认 body = 正文前）。
            aiTagPos = parseAiTagPos(
                    fileOrPrefsString("aiTagPos",
                            prefs, "body"));
            // v1039: 标签样式（字符串键，口径见字段
            // 处注；默认 sat = 饱和）。
            aiTagStyle = parseAiTagStyle(
                    fileOrPrefsString("aiTagStyle",
                            prefs, "sat"));
            infoCards = fileOrPrefsBool(
                    "infoCards", prefs, true);
            infoRemind = fileOrPrefsBool(
                    "infoRemind", prefs, true);
            infoCalAuto = fileOrPrefsBool(
                    "infoCalAuto", prefs, true);
            // v980: 信息卡实时天气背景，默认开。
            infoWxBg = fileOrPrefsBool(
                    "infoWxBg", prefs, true);
            lightDotPos = parseLightDotPos(
                    fileOrPrefsString("lightDotPos", prefs, "L0"));
            festSkinOverride = parseFestSkinOverride(
                    fileOrPrefsString("festSkinOverride", prefs,
                            "auto"));
            festSkinDismissed = fileOrPrefsString(
                    "festSkinDismissed", prefs, "");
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

    /** v464: 文件优先，文件里没有再读 prefs。 */
    private static boolean fileOrPrefsBool(String key,
            SharedPreferences prefs, boolean def) {
        Boolean v = SettingsStore.fileFeature(key);
        if (v != null) {
            return v;
        }
        return prefs.getBoolean(key, def);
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
