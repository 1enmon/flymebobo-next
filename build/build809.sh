#!/bin/bash
# v809: 修借道探活「抢答」故障（深查代码实证）。
# 病根：AicyBorrow 在 Aicy 每个进程各装一份、各有
# 一张 clients 表；PING/ASK 是隐式广播、全员作答，
# 而等待方只认第一个回包。没截获到 LLM 客户端的短
# 命进程（如识屏 picker 进程）即时回 ok=false /
# err=no-client，抢在真正干活的实例前面把结果毒
# 掉。文字识别由识屏触发、正撞 picker 进程活着，
# 所以文字腿与「测试连接」总输；摘要的 ping 发生
# 在无关时刻故全通。【组合拳四招】① 借道侧闭嘴：
# AicyBorrow 的 ASK 接收——本实例 clients 为空时
# 不回 REPLY、只记 Aicy ask ignored (no client
# here)（经既有日志中继进导出日志，可数清几个进
# 程在场）；PING 照常回 ok=false 靠第③条兜底。
# 没选「接收器延迟到首次 capture 后才注册」：那
# 会动 install() 里接收器注册与目录导出触发的既
# 有时序（PING/ASK 顺带 scheduleCatalogExport），
# 闭嘴+等待方收集已能定案，不冒险。handleAsk 内
# 的 no-client 分支保留作安全网。② 文字链第一腿
# 跳过 ping、直接 ASK：NS 新增 aicyAskDirect
# （aicyAskInternal withPing=false），两条文字链
# （handleManualRecognize / handleOcrAiRecognize
# 含复核腿）的借道调用改走它；问本身就是探活，
# 失败/超时维持现有回退摘要线口径（真没回包才
# borrow-null；只收到 no-client 抢答也回 null、
# 日志记 only no-client replies 区分）。摘要/打
# 标等其余 aicyAsk 调用方的 ping 门一字不动。
# ③ 等待方不让第一个回包定案：NS 接收器 PONG 只
# 认 ok=true 落锤（ok=false 只记下、窗口内继续收
# 集，aicyPing 判活口径随之 = 窗口内任一 ok=true
# 即活）；REPLY 收到 err=no-client 不定案、继续
# 等同 id 真回包，真回包后来居上落 Aicy reply
# late-win id=<id> 对账行。MainActivity 状态
# ping（pingAiAicyStatus）同口径收集：ok=false
# 只记 gotFalse 继续等，3.5 秒到点按「有回音没
# 准备好 / 完全没回音」分开说文案；状态行仅展
# 示、不作任何功能的门。④ 测试按钮改真 ASK 探
# 活：testAicyConnection 删 PING 段，进门直接发
# ACTION_AICY_ASK（user=ping、fast=true）等
# REPLY（30 秒窗），no-client 抢答同样不定案继
# 续等，超时按 sawNoClient 区分文案（no-client /
# 模型请求超时）。【不动】借道数据通道本体、摘
# 要/打标、图片链、文字链验真组卡与回退口径、
# 验证码不外送红线、v808 面板自动弹、v807 通道
# 跟随、v806 横幅渠道全保留。累积 v564-v808。
# 未 commit/push。
# v808: 只加一件事（wei 2026-11-30 09:24 定：
# 「识别成功了也弹个面板」）。背景：落卡成功
# 通知在 Flyme 上始终不弹横幅（v806 已换
# HIGH 渠道 ocr_card_notice2 仍未见弹，wei
# 实测），他改要自家反馈：手动识别新落卡直
# 接打开轻气泡面板、亲眼看见卡落位，系统通
# 知保留作通知栏记录、不再追横幅。【触发】
# 只限用户主动发起的手动识别链——识屏选字
# 「识别」(onPickedText 本地落卡 + onScreen
# OcrAiResult 的 AI 落卡）、识屏识图
# (onPickImageResult）、分享/长按图标（同走
# 上述两处理器的部分），且必须是新落一张卡：
# landOcrInfoCard 返回值 boolean 改 int
# （0 没落/1 指纹并卡或同 id 更新/2 新落
# 卡），landOcrCodeEntry 改返回是否新落（同
# key 顶替算更新；手动链条目 key 为时间戳、
# 实际恒新）。三处理器共六个落点（票卡+码）
# 在新落卡时调 autoOpenPanelForPickLand：
# 面板没开着才 showLightPanel()（与点药丸/
# 横划呼吸灯同一条路，场景中只读等规矩都在
# 里面），落日志 Light panel auto-open
# (pick landed kind=<kind>)。【不触发】并
# 卡/更新、本地已落卡的 AI 复核补字段
# (handlePickAiReview 在 onScreenOcrAi
# Result 入口按 review 标记先行分流、走不到
# 落卡点）、通知链自动认出的票/码（走
# maybeMakeInfoCard、与本次落点无关）、识
# 别失败/未识别（维持结果卡/药丸反馈）、
# onScreenOcrText/onManualResult 的结果卡
# 「收进面板」手点路（本就不自动落卡）。
# ocr_card_notice2 通知一行未动。v807 其
# 余成果（文字链借道腿跟随全局通道、
# channel-byok 对账）不回退。累积
# v564-v807。未 commit/push。
# v807: 只改一处路由口径（wei 2026-11-30 09:21 定版：
# 「所有通道都是正常走付费的吧」→ 所有通道正常跟随
# 选择，不搞文字链例外）。v806 的文字链借道第一腿
# 不看全局通道（通道切成自带 Key 也先走借道）——
# 本包改掉：两条文字链（handleManualRecognize /
# handleOcrAiRecognize，含复核腿）的借道腿加
# useBorrow 门 = NotificationService.aiUseAicy()
# （全局通道 aiChannel==aicy 才为真）。通道=aicy
# 时维持 v806 行为（借道优先、fast 随
# manualTextFast，回 none/解析失败/被门拦/不活
# → 回退摘要路线，miss 仍记 borrow-null/-parse/
# -none/-rejected）；通道=byok 时整腿跳过、不碰
# 借道，直走第二腿摘要路线（aiChatOnce 常规口
# 径、BYOK 摘要模型 aiModel），对账 via=summary、
# miss=channel-byok，日志行 Pick text borrow
# skipped -> summary route (channel-byok)（借道
# 真回退时仍是 Pick text borrow miss 原行）。通
# 道=byok 且没 Key 时维持旧收口（手动链回
# none、识屏链 aiOff=true）。v806 其余成果一行
# 不动：ocr_card_notice2 横幅渠道、aiManual
# Model 只服务图片链、设置文案；图片链不动。
# 累积 v564-v806。未 commit/push。
# v806: 两件。【一、文字链借道优先（wei 09:10/
# 09:11 定版「文字先走免费，不行就走摘要的」）】
# 手动文字链（handleManualRecognize /
# handleOcrAiRecognize，含本地已落卡的 AI 复
# 核腿）改两腿路由：① 第一腿借道免费——不看
# 全局通道开关（通道切成「自带 Key」也先走借
# 道，这是 wei 为文字链单独定的口径）；借道
# 活着先发同一份手动识别提示词（aicyAsk 先
# ping 3s 判活、ASK 等 90s），fast 随
# manualTextFast（aiFastOverride 显式置位开/
# 关）。② 借道回 none、解析失败、被本地验真
# 门拦下、或超时/不活 → 第二腿回摘要路线
# （aiChatOnce 常规口径：按全局通道、BYOK
# 用摘要模型 aiModel；思考口径随摘要侧现
# 状，manualTextFast 不再往这条腿塞 enable_
# thinking——v805 的 aiNoThinking 置位撤销、
# 机制保留当前无置位方）。两腿回包共用新抽
# 出的 parseManualAiReply（v794/v805 的解
# 析/验真/组卡原样搬家，口径一字未改，保证
# 两腿同一套管线）。aiManualModel 自此只服
# 务图片链（文字链不再读它）；设置页文案同
# 步改图片专用（字段 hint「图片识别模型（能
# 识图，可留空）」、按钮与选模型弹窗改「选图
# 片识别模型」，内部键 aiManualModel 不动）。
# 对账：回执加 aiVia/aiMiss extras，SystemUI
# 两处 Pick text reply 行加 via=borrow|
# summary 与 miss=borrow-null/-parse/-none/
# -rejected；ms 为两腿总耗时；借道出结果时
# model=aicy-borrow，那次不产生硅基流动扣
# 费。验证码前置门（handleOcrAiRecognize 入
# 口 looksLikeOcrVcode、SystemUI 投递口各
# 道）仍在两腿之前，红线不变；无 Key 且借道
# 没成维持旧 noKey/aiOff 口径（入口不再先
# 拦、识别线程内收口）。图片链一行未动。
# 【二、落卡通知弹横幅（wei 09:14 实报、日志
# 169 实锤：通知发出且到达 SystemUI、躺通知
# 栏就是不弹横幅）】ocr_card_notice 渠道是
# IMPORTANCE_DEFAULT——安卓渠道重要性一经
# 创建即锁死、删后用同 id 重建还会还原旧设
# 置，只能换新 id：NS 改发 ocr_card_notice2
# + IMPORTANCE_HIGH，并顺手 deleteNotifi
# cationChannel(旧 id) 免设置里留双份；Bub
# bleWindow 的 v800 自家通知认亲名单同步加
# 新 id（旧 id 保留防在途通知漏网），断环口
# 径不变。其他自家渠道（today_line_notice /
# info_remind / morning_report / 更新提示）
# 一律不动。累积 v564-v805。未 commit/push。
# v805: 只修文字识别链（wei 真机 v804 对照：同一张
# 大麦电影票，图片链 6s 认出落卡，文字链选字两次
# 都回未识别）。【通道嫌疑撤销】原疑借道抢答——wei
# 08:32 硅基流动账单实锤：通道是自带 Key、两次调
# 用都扣 qwen/qwen3-vl-8b-thinking 的费，文字链本
# 就直连 BYOK，aiChatOnce 通道逻辑未动。【真断点
# 三处】①逐字验真误杀：v794 要求 AI 字段在原文逐
# 字出现，thinking 模型爱改格式（日期横杠↔中文、
# 座位带顿号）→ 字段逐个丢、四核心掉线。修：日
# 期/时间加格式等价（数字序列 + findDate/findTime
# 分量比对；编造的日期时间数字对不上照样丢）；座
# 位加词元级等价（每个「几排几座」仍须逐字命中，
# 只放过顿号分隔）；标识类（车次/单号等）保持逐
# 字。②电影可信度门误杀：详情页碎片没有开场/场
# 次/取票码/影厅/观影任一词（「4号厅」≠影厅），
# 字段全集也拦死。修：排座格式同列为硬证据；名
# 称侧无语境时认组合——排座+号厅同现即放映语
# 境；地点核认 venue 或 hall 居一（wei 实选标本
# 《乔妍的心事》独缺影院名：片名+影厅+日期+时
# 间+座位，harness 证明落卡 cores=4；去影厅行/
# 编造座位词元仍拦）。③thinking 回包 JSON 摘取
# 加固：extractAiJson 逐 { 做括号配平扫描（字符
# 串/转义感知），取第一个可解析且带 kind 的对
# 象；{ 存在但无可解析对象 → aiFail，不把思考文
# 本当回复。【对账】字段去留逐个记 fieldReport
# （key✓逐字/≈等价/✗丢弃），经回执 extras 到
# SystemUI 落 Pick text reply kind=… aiKind=…
# fv=… 一行定罪。【识别开关搬家+拆分】「手动识
# 别入口」行从轻气泡卡删，AI 卡手动识别模型下
# 方设四行（wei 定，四开关默认全开）：文字识别
# （沿用 pref manualRecognize，老值继承；管识
# 屏「识别」/分享/长按图标）、文字识别快速思
# 考（manualTextFast）、图片识别（新 pref
# manualRecognizeImage，只管识图键：hook 换图
# 标/点按、SystemUI 结果门、NS 三处改判它）、
# 图片识别快速思考（manualImageFast）；快速行
# 从属入口行置灰；搜索四行全登记（搜「手动识
# 别」可命中）。【关思考按开关执行】快速开 →
# 该链关思考：BYOK 请求体带 enable_thinking=
# false（文字链 aiChatOnce 靠 aiNoThinking 标
# 记、只手动链置位；图片链 aiChatOnceVision 按
# 参），接口因该参数回 4xx 自动摘参数重试一次
# 并落日志；借道侧文字链 fast 强制 true
# （aiFastOverride）；快速关 → 不干预思考。回
# 包耗时 ms= 与本次 fast= 取值经回执进
# SystemUI 对账行，与此前 29s 对照。摘要/打
# 标/心语思考口径不动。【不动】图片链组卡/落
# 卡、通知链 v605 核对、验证码不外送红线。
# harness 28/28（InfoParse 独立编译实测，含
# wei 标本向量与反例）。累积 v564-v804。未
# commit/push。
# v804: 只改图片识别的传输方式（wei 真机 v803 日志
# 定罪）：Pick image reply err=read:
# FileNotFoundException … EACCES——落盘的裁图归
# Aicy 应用身份所有，NS（模块 App 进程、无特权）
# 被分区存储直读拒绝；recv ok 已证广播链全通，问
# 题只在图怎么过河。【修】图不过文件了：Aicy hook
# 侧裁图当场压成 JPEG 字节随广播 PICK_IMAGE 的
# byte[] extra（"img"）+ 圈选尺寸（rx/ry/rw/rh）
# 直达 NS，不再落盘、不再传 path。防爆：字节硬上
# 限 700KB（Binder 约 1MB 留余量），长边阶梯
# 1920/1600/1280/1024/800/640/480 × 画质阶梯
# 85/72/60/48/36/28 逐级压到线下（实测裁图
# 87–113KB，通常第一档即过）；发送成败记
# Pick image send bytes=<n> / broadcast fail。
# NS handlePickImage 改从 extra 取字节 → base64
# → aiChatOnceVision 原链，读文件分支删除，extra
# 为空回 err=no bytes。【不动】v803 的 recv 回执
# 与 err 透传全保留；门控/组卡/落卡/结果卡不动；
# 文字链、v801 共享槽、v800 断环不回退；/sdcard
# 里 v802/v803 遗留的 pick_image_*.jpg 不处理
# （模块删不动，不写删除代码）。累积 v564-v803。
# 未 commit/push。
# v803: 只修图片识别后半段「断链」假象（wei 08:07 真机
# + 日志 156 + 08:09 补充证据）。【查实结论】链没断：
# wei 点「识图」立刻弹的「识别没成功，再试一次」是我们
# 自己的药丸原文（BubbleWindow onPickImageResult 的
# aiFail 分支，另两处同串在文字链无关点位；Aicy 反编
# 译源/资源里无此串）——它能弹出来，本身就证明
# PICK_IMAGE 广播到了 NS、handlePickImage 跑完、
# PICK_IMAGE_RESULT 回执回到了 SystemUI。接收注册与
# 文字链同一 ocrAiReceiver/同一 filter（新 action 已
# 在册）、onListenerConnected 注册、入口无吞异常点；
# hook 侧 saved→sendBroadcast 之间每步都有失败日志
# （broadcast fail / tap err 均未在日志出现）。真断点
# 在 NS 内部快速失败：已过 aiEnabled 与 Key 两门（否
# 则弹的是 aiOff/noKey 别的 UI），倒在读图或识图
# HTTP 调用上，而 v802 回执只有一个 aiFail 布尔值，
# 原因原文全留在 NS 本地日志（不进导出）——SystemUI
# 侧零信息，看着像断链。【修】① NS handlePickImage
# 入口先回 stage=recv，SystemUI 落行 Pick image
# recv ok（广播到没到 NS 一眼可判）；② 失败原因透
# 传：sendPickImageResult 加 err extra——读图异常
# 原文 / HTTP status + body 前 200 字（aiChatOnce
# Vision 失败时写 pickImageCallErr 持有者）/ 调用与
# 解析异常原文，SystemUI 在 onPickImageResult 落行
# Pick image reply kind=… aiFail=… err=<原文>，不
# 许再静默；成功回包同行对账。【不动】前半段（换
# 键/取图/裁图/落盘）已真机验通一行未动；文字链、
# v801 共享槽、v800 断环不回退。累积 v564-v802。
# 未 commit/push。
# v802: 新功能「图片识别」（预览 tu-pian-shi-bie-yu-lan
# wei 点准后正式实现）。路线 wei 定版：Aicy 识屏只出
# 图，识别走用户自己的识图大模型。
# 【换键】AiBarButtonHook 新增 hookImageMenu：圈选后
# 图片菜单（ImageMenuLayout）五键经 com.meizu.ai
# .picker.view.j（字段 a=index、b=layout；dex 实证）
# invoke 分发，最后一键「关闭」index=4（现行只取消
# 圈选）——构造 hook（index=4 那次）把 iv_image_close
# 图标换成煤气泡图标，invoke hook 在 index=4 且「手
# 动识别入口」开着时截获不放行；其余 index/开关关时
# 原样放行，Aicy 自家行为不动。
# 【取图】截获时 getRectF() 取圈选矩形（与截图同坐标
# 系），顺 layout.f→x0.a 拿 A0 调 y() 取识屏截图（兜
# 底扫字段/FragmentManager），createBitmap 裁图压
# JPEG(85) 落盘 /sdcard/flymebobo/pick_image_<ts>
# .jpg，广播 ACTION_PICK_IMAGE（显式包名）只传路径。
# 任一步失败记日志并放行原关闭不吞键；Aicy 进程写共
# 享目录权限在此验（失败记 Pick image save fail）——
# ContentProvider 流式兜底未加，写不通下一包再启用。
# 【识别】NS 新增 handlePickImage（挂 ocrAiReceiver
# 同一注册）：门控同手动识别现行口径（aiEnabled 总
# 开关；入口开关 manualRecognize 在 hook 换键侧门
# 过）；先回 stage=start 让 SystemUI 亮识别中药丸。
# 读图 base64（用完即删）→ 新图文变体
# aiChatOnceVision（user content 数组 text +
# image_url data URI，OpenAI 兼容口径；直连 BYOK、
# 绕开 aiChatOnce 的借道优先分支——借道纯文本会吞
# 图；模型 aiManualModel 优先、空回退 aiModel，v795
# 口径；读取超时放宽 60s）。没 Key 回 noKey（借道带
# 不了图、不降级），SystemUI 出提示卡指去设置填
# Key/手动识别模型，不静默。提示词
# imagePromptSkeleton = manualPromptSkeleton 的图
# 片口径版 + AiPrompts.KEY_MANUAL，字段协议与文字
# 链共用（v794 扁平 JSON）。
# 【组卡】图片无原文、不做逐字验真：InfoParse
# .assembleAiImageCard——字段格式合理性门
# aiImagePlausible（aiCardPlausible 的图片版：车
# 次/航班号/运单号/金额等标识格式硬证据）+ 票类四
# 核心 ≥4（v774 同套计数；bill 只过合理性门），组
# 卡复用 composeAiCard。code 类凭 code+label；AI
# 报 code 且 label 为验证码类 → kind=vcode 只展示
# 不落卡（预览第⑤条）。
# 【回执】ACTION_PICK_IMAGE_RESULT 回 SystemUI
# （XposedEntry 注册）→ BubbleWindow
# .onPickImageResult：落卡走 landOcrInfoCard/
# landOcrCodeEntry + 落卡通知 + 药丸反馈（文字链同
# 口径），结果卡照预览出——来源 chip 新增
# MANUAL_SRC_IMAGE「图片识别」（紫片）；已落卡时
# pending=null 防主按钮重复收。
# 【日志】全程 Pick image … 对账：tap rect/bmp、
# saved kb、recv path、load kb、send model=、reply
# kind/aiKind/fields/cores/model、save fail/read
# fail/no key 各有行。
# 【不动】文字识别链（识屏「识别」/分享/快捷方
# 式）、v801 共享槽、v800 断环。累积 v564-v801。
# 未 commit/push。
# v801: 今日卡合并框纠正（wei 07:37 改单 +
# 【版本号】wei 07:40 定：自本包起 versionName
# 改 2.5.4（versionCode 仍 801），APK 名随之
# 为 flymebobo-2.5.4-v801-test.apk。
# 07:39 定版；原早报调度单作废——wei 已确
# 认早报「倒是刷了」，调度未动，本包与早报
# 无关）。只动 BubbleWindow.java。
# 【背景】今日卡那行是摘要与心语合一的共享
# 槽。v800 把跟刷整条取消后框只剩心语，方
# 向不对：wei 的真诉求是两样都进框、各放原
# 文、不许重生成。
# 【规则（07:39 定版，就两句）】谁后到谁
# 进，后到覆盖先到；两者同一批/同一时刻落
# 地时摘要占槽、心语那次作罢。上一版口径
# 的「没看过不覆盖」让步状态机已作废、未
# 实现（dex 里不应有 TodayLine yield）。
# 【落点】① 摘要进框（直放）：onAiResult
# 采用新摘要（非空且与上一份不同，含迟到/
# 重启领回的采用路）后调 putSummaryInto
# TodayLine——摘要原文直接写槽：内存句 +
# lightTodayLineFromSummary=true + 落盘
# today_line.txt（尾标 1），面板开着即时重
# 建换字；不调 fireTodayLinePrep、不闪（摘
# 要在药丸上自己那遍闪 Light ai summary
# flash start 在上方原样）、不发新句通
# 知。摘要是 NS 成品句，不再过 washToday
# LineText（那道洗带 100 字上限、是给心
# 语生成原文兜底的）；只压平换行与分隔
# 符。写槽门与 onTodayLine 同口径：ai
# TodayLine 关着不写。日志 Today line
# in (summary) len=N。② 心语进框（照
# 旧）：onTodayLine 原路——随机闹钟/首建
# 催生的生成结果写槽、落盘（尾标 0）、按
# v787 通道闪 + 发新句通知，全不动；日
# 志仍是 Today line in (ai) ... from
# Summary=false（v800 标记收口保留）。
# ③ 同批优先：fireTodayLinePrep 发出时
# 记 lightTodayLinePrepSentAt；onToday
# Line 落槽前若槽里是摘要且其落槽时刻
# >= 本次生成发出时刻，判同批、心语作
# 罢，记 Today line drop (summary
# same batch)。摘要先到、心语后到（非
# 同批）照常覆盖——后到者赢。
# 【跟刷重生成保持下线】fireTodayLine
# Prep 调用点核验（全工程）：Bubble
# Window 内仅两处——onTodayLineAsk（随
# 机闹钟 7719 → ACTION_TODAY_LINE_ASK
# → XposedEntry 转发）与今日卡构建首建
# 催生（buildLightTodayCard，槽空且未
# 催过）；NS handleTodayLinePrep 只被
# ACTION_TODAY_LINE_PREP 广播触达，唯
# 一发送方就是 fireTodayLinePrep。摘要
# 到达路径（onAiResult）不调它。
# 【保留】v800 断环（自家通知不进栈不进
# 签名）、v799 去跟闪的日志收口、ai
# SummaryShow 三档、v788 跟随场景开关、
# 心语强制关快速 + 联网素材，全不动。
# 累积 v564-v800。未 commit/push。
# v800: 两件（wei 07:24/07:27 拍板，并一个包）。
# 【一、断环】今日心语自循环：心语新句通知（渠道
# today_line_notice）被当普通通知收进轻气泡栈 →
# 栈变触发新 AI 请求 → 新摘要跟刷再生一句 → 又发
# 一条自家通知，15–35 秒一轮、签名每轮都变（v796
# 去重拦不住），栈里自家心语越积越多（日志 149 实
# 锤，n 从 1 涨到 4）。断法：自家 AI 类通知不进收
# 纳栈、不进 AI 签名、不触发 AI 请求——认亲 = 包
# 名 com.chenan.flymebobo + 渠道 ID（NotifData 新
# 增 channelId 字段，NotifCollectionHook 直读 /
# NS 广播带 channelId extra 两路都填）。拦的渠道
# 共三：today_line_notice（今日心语）、ocr_card_
# notice（落卡通知）、info_remind（行程提醒）——
# 后两同为自家 AI 功能产物，进栈进签名只会让 AI
# 摘自己（与 maybeMakeInfoCard 的「自家通知不解
# 析」同口径）。落点：onNotification 轻气泡 intake
# 分支入口 + lightCollect 入口各一道（日志 Light
# intake skip own ai-notif ch=<渠道>）。不拦的：
# 更新提示 flymebobo_update（正经自家通知，维持
# 现状）；早报 morning_report 只在经典模式发、轻
# 气泡下不发系统通知，无需拦；主动提醒不发系统
# 通知（只有边缘药丸闪），无此问题。被拦通知本
# 身照常显示/留在通知栏，模块只是不收自己；顺带
# 不再污染按日流水（昨日回顾数据源）。时光机里
# 已有的自家心语旧条目不处理。
# 【二、取消跟刷】wei「别跟着了」：删 onAiResult
# 里 v735 的跟刷触发（新摘要 → fireTodayLine
# Prep 整段删除）；今日卡那行从此只由心语自己
# 的生成更新——随机 1–200 分钟闹钟（onToday
# LineAsk）+ 今日卡首建催生，两路保留；行文本
# 落盘 today_line.txt 保留。连带下线：onToday
# Line 的 v738「摘要优先让路」（idle yield）、
# v799 的跟刷不闪分支（dex 里 TodayLine follow
# (no flash) 应消失）、displayTodayLine 的摘
# 要原文兜底（摘要不再占用这行，没心语就不显
# 示）；NS handleTodayLinePrep 的 fromSummary
# 标记改恒 false（原按「请求带没带摘要素材」
# 定，跟刷没了标记只剩心语本体语义，摘要仍作
# 生成素材照常带）。摘要本体不受影响：照常生
# 成、照常药丸闪（Light ai summary flash
# start）、aiSummaryShow 三档不动。心语本体
# 的闪（maybeFlashTodayLine）与新句通知
# （sendTodayLineNotice）保留——通知靠断环那
# 半不再回流进栈。
# 累积 v564-v799。未 commit/push。
# v799: 只改一件——去掉「跟闪」（wei 07:22
# 拍板）。现状（日志 145 实锤）：新摘要到达
# 后闪两遍——① 摘要本体在 onAiResult 闪
# （Light ai summary flash start）；② 今日
# 卡那行跟刷时（onTodayLine fromSummary=
# true）又经 maybeFlashTodayLine 走摘要通
# 道再闪一遍（v787 设计，日志 TodayLine
# flash via summary channel），wei 觉得像
# 一直是心语在发通知，烦的就是这第二遍。
# 改法：onTodayLine 调用点按 fromSummary
# 分流——跟刷只换字（内存/落盘 today_line
# .txt/面板重建全不变）+ 记对账日志
# TodayLine follow (no flash)，不再调
# maybeFlashTodayLine；心语本体（from
# Summary=false，随机定时生成）照 v787 原
# 设计走 maybeFlashTodayLine 闪，不动——
# 故 dex 里 TodayLine flash via summary
# channel 字符串仍在，但自此只在心语本体
# 路径出现（日志对账：Today line in 的
# fromSummary=false 后面跟它 = 心语在闪；
# fromSummary=true 后面跟 follow (no
# flash) = 跟刷没闪）。摘要本体闪、ai
# SummaryShow 三档、v788 跟随场景模式的门
# 全不动；v798 面板重建合并路径不动。
# 累积 v564-v798。未 commit/push。
# v798: 清欠账四件（wei 07:10 拍板一次清掉）。
# ① v770 刷新间隔死代码链整表摘除（v796 审
# 核遗留①）：字段/解析点（恒回 0）/加载/
# XposedEntry 广播对齐分支/SettingsStore 恢
# 复白名单/MorningReceiver 间隔读取方法全
# 删；行为不变——scheduleTodayLine 排期只
# 剩随机 1–200 分钟 + 深夜顺延一条路，日志
# mode= 恒 random。② NS 结果双回递去重
# （v796 审核遗留②）：NS 打标/摘要两线程各
# 广播一份 ACTION_AI_RESULT 的格局不动（合
# 并回递会让快的等慢的，弃）；SystemUI 侧
# onAiResult 两份仍各自即时落地（标签/摘要/
# 闪/心语跟刷时序不变），只把面板全量重建
# 改走 scheduleAiResultPanelRebuild 250ms
# 合并——连发两份只重建一遍，间隔远时各自
# 到点重建、可见延迟 ≤250ms；applied 日志
# 加 part=tags/summary 供对账。③ 删 v746
# 面板子 View 高度诊断日志整段（根因 v747
# 已定，wei 早说要删）。④ 识屏落卡通知发不
# 出来（wei 05:47 报）：逐环查实——发送方四
# 个落卡分支都接了 sendOcrCardNotice、接收
# 器与 AI_RECOGNIZE 共用同一注册（flag 2 导
# 出、onListenerConnected 注册）且该路实证
# 通、handleOcrCardNotice 内无开关门；两处
# 真嫌疑：(a) 这条广播是全工程少数不带包名
# 的隐式跨进程广播之一 → 改显式 setPackage
# （与 sendCallControl 同款）+ 发送落点日志
# OCR card notice sent；(b) targetSdk 34 而
# POST_NOTIFICATIONS 全工程从未申请过——没
# 授权时 notify() 静默丢弃不报错，自发通知
# （落卡告知/票提醒/早报/更新）全受影响 →
# MainActivity.onCreate 未授权时补申请一
# 次，NS 侧接收入口加 OCR card notice recv
# 对账日志、发通知前查 areNotifications
# Enabled，没开记 blocked 日志。注：wei 历
# 次导出日志只含 SystemUI 等特权进程的行、
# NS 进程行从不入导出，「日志无 id 行」本
# 身不构成广播未达的证据，故双侧日志都留。
# 累积 v564-v797。未 commit/push。
# v797: 只修一件——ManualCard 测量对了、渲染
# 还是撑大（wei 07:00 真机实锤，v795 修复未
# 治住）。根因（日志 BubbleNotify_139 第
# 1516 行 measure h=609 head=110 body=155
# row=161 + wei 07:00 截图像素级对账）：v795
# 把窗口高写对了——截图实测窗口恰 609px、
# 居中无误，背景只在卡片本体上，没有全屏触
# 摸层，lp.height 也没被后续路径覆盖（任务
# 单嫌疑①②排除）；坏在窗口内部布局那一
# 遍：卡头行被撑成根列全部内高（518 = 窗高
# 609 − 上下 padding 91），卡头内容在里面
# 垂直居中（图标中心与窗口中心实测差 1px），
# 正文与按钮行被顶到窗口底边之外裁掉——即
# 嫌疑③的居中表象，真正的病灶是卡头吸满
# 内高。手工实测那遍高 UNSPECIFIED、
# 卡头自然高 110，两遍不一致才藏得住；
# v791 的 WRAP_CONTENT 窗口（约 94% 屏高）
# 里卡头同样吸满内高居中，同一病。修法：
# showManualCard 实测后把卡头/正文/按钮行
# 三个子件的高全部钉死为实测值再上窗（钉
# 死总高 601 ≤ 窗高 609，余量按根重力 TOP
# 落底部），窗口布局那遍没得再撑；日志保
# 留 Manual card measure h= 并加 Manual
# card window h=<lp.height> 与布局后对账
# 行 Manual card laid（子件 top/高），供下
# 一份日志验渲染=测量。45 秒自收/按钮行为/
# 来源 chip/内容构建（buildManualInfo
# Content / buildLightCodeCard）全不动。
# 累积 v564-v796。未 commit/push。
# v796: 先审核后修复（wei 06:49 拍板修、06:52
# 令仔细审核代码、疑今日一句遗留 bug）。
# 【审核：触发源清单】AI 预备请求（Light ai
# request / ACTION_AI_ANALYZE，发送方只有
# BubbleWindow.sendAiRequest）共四条路：
# P1 栈变化主链——收纳进出栈/音乐/下载等一
# 切栈变动汇合 refreshLightDot →
# maybeRequestAi（v663 新面孔门 + reqSig
# 门）→ 防抖 1.2s → sendAiRequest；P2 开面
# 板即刷（v602）——showLightPanelInternal 在
# 打出 "Light panel open" 前把 lightAi
# Debounce 字段里的 Runnable 立即 run；
# P3 AI 设置翻动——XposedEntry FEATURE_
# TOGGLE（aiEnabled/aiSummary/aiTags/
# aiSummaryShow）→ onAiSettingsChanged 清
# reqSig/inFlight 后 maybeRequestAi；P4 进
# 程重启——新进程 reqSig 为空、栈刷新后 P1
# 首发，上一代在途结果走 v668 adopt 领回
# （不发新请求）。今日心语链是另一条广播
# （ACTION_TODAY_LINE_PREP），三个触发点
# （onAiResult 新摘要跟刷 v735 / Morning
# Receiver 随机闹钟 7719 经 ASK 转发 / 今
# 日卡首建 boot 催一次），不发 analyze 请
# 求，与本次重复无关——但重复请求回来的结
# 果会经跟刷再换一遍今日卡文字，放大了
# 「连换两遍」的观感。
# 【重复根因】不是今日一句遗留，是 v602
# flush 的防抖字段生命周期病：lightAi
# Debounce 的 Runnable 自然执行后从不清
# 回字段，P2 只判非空就 removeCallbacks +
# run——把已执行过的 Runnable 又执行一
# 遍，绕过 maybeRequestAi 两道门直达
# sendAiRequest；彼时结果早已回来、v693
# 在途标记已清，sendAiRequest 无门可拦。
# 与日志 136 全对上：每个签名恰好两遍、
# 第二遍恒在 "Light panel open" 前 8–28
# 毫秒、栈已清空时签名 size 后缀不同被
# sendAiRequest 首行拦下（n=0 开面板无重
# 复）、flush 后字段置 null 故无第三遍。
# 对照：信息卡链 sendInfoAiRequest 入口
# 第一行就自清防抖字段，无此病。
# 【修复】① 根因：防抖 Runnable 执行即摘
# 牌（run 首行 if (lightAiDebounce ==
# this) 置 null，与信息卡链同款）——flush
# 从此只能提前执行真挂起的防抖。② 请求侧
# 签名去重总闸：新增已办签名集 lightAi
# DoneSigs——onAiResult 采用结果（正常回
# 递/重启领回/迟到摘要三路都经的落点）即
# 记入并落盘 /sdcard/flymebobo/light_ai_
# done.txt（与 today_line.txt 同目录同存
# 法，封顶 50 条先进先出，懒加载读回、重
# 启后仍记得）；sendAiRequest 单点查集
# （所有发送路径必经），命中记 Light ai
# request skipped (dup sig) 跳过；maybe
# RequestAi 的 reqSig 门旁同步加查（命中
# 不排防抖）；onAiSettingsChanged 清集并
# 落盘（与清 reqSig 同口径，开关翻动后能
# 重新请求）。边界：签名一变不在集里照常
# 跑；面板打开时签名变了照常刷；v693 在
# 途去重（90 秒）不动；v668 重启领回只记
# 已办、不依赖再发请求，不受影响；AI 调
# 用失败时 NS 无结果回递 → 不记已办，后
# 续触发仍可重试，不毒化去重。
# 【审核顺手发现（只记录、未改）】a) v770
# 刷新间隔死链：间隔 chips 已删（v787），
# 但 MorningReceiver.todayLineRefresh
# Minutes 每次排期仍读镜像/prefs 的
# aiTodayLineRefresh → FeatureFlags.
# parseAiTodayLineRefresh 单点恒回 0（恒
# 走随机），连带 FeatureFlags.aiTodayLine
# Refresh 字段、XposedEntry 的 aiToday
# LineRefresh fkey 分支、SettingsStore
# 键白名单、MainActivity 注释残留——整条
# 残影是无害死代码。b) NS 结果双回递：
# 打标/摘要拆两条线程、各广播一份
# ACTION_AI_RESULT（NS 4914/4972），
# onAiResult 每请求跑两遍（日志 "Light
# ai applied tags=" 成对出现），面板开着
# 时 rebuildLightPanelRows 跟着跑两遍，
# 无害冗余。c) 签名重复计算：maybe
# RequestAi 与 sendAiRequest 各算一遍
# lightAiSignature（后者是防抖窗口内栈
# 变的复检，有意保留，仅记录）。
# 累积 v564-v795。未 commit/push。
# v795: 三件事。① 识别结果卡尺寸修复（wei
# 06:30 真机截图实证：v791 新卡被撑成约 94%
# 屏高、卡头飘在正中、内容与按钮不见）：窗口
# 高不再写 WRAP_CONTENT 托给系统在 SystemUI
# 里走 AT_MOST 全屏高测量（v791 复合卡头下量
# 出的高失控）——showManualCard 改为按卡宽
# EXACTLY、高 UNSPECIFIED 先实测整棵树自然
# 高，窗口高写实测值（封顶 90% 屏高），根重
# 力钉 TOP、卡头与时间改显式 LayoutParams，
# 子件高记日志 Manual card measure h= 供对
# 账。样式口径不回退（底色/圆角/不透明度跟随
# 面板、来源 chip、主按钮呼吸灯色、票类「收
# 进行程」）。② 摘要/心语药丸还是挤着的（wei
# 06:36 截图实证，v794）：根因不在 label——
# v791 的 setMaxLines(MAX_VALUE) 确实在位，
# 但药丸住的呼吸灯窗口高被 applyLightDotPos
# 按细条长写死（slimLen+24 / 64），根视图被
# 窗口固定高 EXACTLY 测量、层层 AT_MOST 传
# 到 label，窗口就是天花板，第三行被窗框齐
# 切。改法：applyLightDotPos 药丸感知——药丸
# 可见时实测药丸列自然高，窗口高取 max(签
# 高, 药丸列高+24)；六条显示路径（到达/歌词
# /消息提醒/摘要/主动提醒/早报）亮起后各补
# 一次 applyLightDotPos，四个收尾路径补收
# 回，收尾走 refreshLightDot 的自动收回。
# ③ AI 设置加「手动识别模型」（wei 06:38
# 定）：BYOK 区在摘要/打标模型之外加手动识
# 别模型字段（pref aiManualModel，可留空）+
# 「选手动识别模型」按钮，选模型交互三者同
# 款（kind 0/1/2，手动识别推荐按视觉/多模
# 态命名挑）；NS 两条手动链读模型改读它、
# 留空回退 aiModel，Pick ai reply 日志加
# model=；借道不吃 model、仍是主通道，此
# 字段只管 BYOK 兜底，也是后面图片识别的兜
# 底模型（识图本体不开工）。累积 v564-v794。
# 未 commit/push。
# v794: 手动识别 AI 协议升级（wei 06:17/
# 06:18/06:20/06:21 定）——AI 不只判种类，
# 要按种类把卡面字段原样摘回：① NS 两条手
# 动链（handleOcrAiRecognize/handleManual
# Recognize）共用新骨架 manualPrompt
# Skeleton：平铺 JSON 除 kind/code/label/
# reply 外带 title/from/to/date/time/seat/
# gate/order/amount/venue/hall/tail/ttype/
# status/source，骨架按 kind 列清各自字段
# 集（train 车次+双站+日期+发车+座位连车厢
# +检票口+订单号；flight 航班号+双机场+日
# 期+起飞+座位+登机口；courier 公司+单号+
# 状态+驿站+关联取件码；bill 银行+金额+日
# 期+卡尾号；movie 片名+影院+影厅+开场+座
# 位+取票码；show 演出名+场馆+开演+座位/
# 区域+取票码；bus 班次+双站+发车+座位+
# 检票口+码；ticket 名称+场馆/地点+使用日
# 期+票种+入园码；code 码+label+出处），
# 明写只摘原文有的、原样摘录不许改写推
# 算。② InfoParse.assembleAiCard 逐字段
# 验真（去空白后必须在原文里找到，与 v791
# 复核纠正同口径）后组卡：本地 tryParseAs
# 认出以本地为准、AI 字段补空缺/纠残缺
# （座位词元纠正、检票口/订单号/场馆/影
# 厅/票种/卡尾号补段、金额对齐、事件时间
# 优先 AI date/time）；本地没认出纯 AI 组
# 卡先过 aiCardPlausible 可信度门，票类
# （train/flight/movie/show/bus/ticket）
# 与 courier 再过四核心 ≥4（v774 同套计
# 数，courier 按单号/公司/状态/地点自己
# 的字段集），bill 只过可信度门；不足不
# 落卡按没认出走 reply。③ code 类不套四
# 核心（码在原文+label 即可，出处有就带
# 上），日志 Pick ai reply 行加 fields=
# <验真通过摘录数> cores=<验真后核心
# 数>（码类按码/label/出处计数）。红线不
# 变：验证码不外送、通知入口 v605 核对不
# 动、AiPrompts.KEY_MANUAL 种类词不动。
# harness 41/41 全过（v793 的 23 条 +
# v794 新 18 条：合并组卡/假座位被弃/纯
# AI 组卡/四核心门拦卡/courier 落卡与假
# 单号拦卡）。累积 v564-v793。未 commit/
# push。
# v793: 只修一件（wei 06:16 真机指出）：无座
# 票的座位丢车厢——G3474 贵阳北-息烽原文座位
# 是「05车无座」，落卡后票面只剩「无座」。原
# 因：座位提取靠「车+数字」形态，「车」后直
# 接跟「无座」时数字形态不成立，无座被
# seatClass 另一路认走、车厢丢了。修法：
# InfoParse tryTrain 数字座位落空时补一条
# 「X车(厢)无座」提取，座位=「05车无座」；
# sub 拼装防重复（座位已含无座时 seatClass
# 的裸「无座」不再拼第二次）；无车厢的裸
# 「无座」仍走 seatClass 保持现状。v792 全
# 形态回归不回退（14车021、07车14号下铺、
# 08车08C、05车09A号、03车05号、07车厢14
# 号下铺）。harness 23/23 全过（v792 的 19
# 条 + G3474 新样例 3 条 + 裸无座回归 1 条）。
# 累积 v564-v792。未 commit/push。
# v792: 只修一件（wei 06:13 真机实证）：火车票
# 裸座位被 v791 防乱认门槛误挡——K4693 常州-
# 秀山的座位原文是「14车021」（车厢+三位数字，
# 无「号」、无字母、无铺位），v791 座位正则要
# 求字母/号/铺位至少居一，整段座位被丢、面板
# 票面没有座位行。修法：InfoParse tryTrain 座
# 位提取放开裸数字形态——「车(厢)」前缀本身
# 就是强锚点，带「车」锚点的座位允许纯数字，
# 组装原样输出不补「号」（14车021）；无「车」
# 锚点的裸数字仍不认。v791 形态全回归：07车
# 14号下铺、08车08C、05车09A号→05车09A、
# 03车05号、07车厢14号下铺。harness 19/19
# 全过（v791 的 16 条 + K4693 新样例 3 条）。
# 累积 v564-v791。未 commit/push。
# v791: 四件事（wei 定）。① 摘要药丸框放大：
# setLightPillLyricMode(true) 的 setMaxLines
# (3) 改 Integer.MAX_VALUE，去行数上限、框随
# 文字自动长高整段装完（wei 05:57 截图实证三
# 行仍被切）；宽度与单行模式不动，歌词同模式
# 共用、行短无影响。② 识别结果卡按预览
# shi-bie-jie-guo-qia-zhong-xin-she-ji-yu-lan
# 落地（wei 05:57 点「可以」）：卡面底色/圆角/
# 不透明度跟随面板外观（manualResultBg 与面
# 板同款取值：黑 rgb(20,24,38)/白底 + alpha=
# 面板不透明度 + 圆角=面板圆角 + 白款黑描边
# dp(2)），宽=面板宽；卡头 = 呼吸灯色圆角方
# 图标（白色放大镜）+「识别结果」+ 来源 chip
# （本地识别/本地 + AI 核对=绿、AI 概括=蓝、
# 未识别=红）+ 右端 HH:mm；主按钮跟随呼吸灯
# 色、票类文案「收进行程」，「完成」面板式轻
# 底，圆角 16、按压 0.97。内容四形态：文本整
# 段折行（行距 1.25 不截断）、票类平排（
# buildManualInfoContent：title 大字行 + sub/
# extra 元行 + 倒计时行呼吸灯色 + 单号行，不
# 再套面板白底内卡）、码类沿用面板码卡
# buildLightCodeCard（大号码字）、没认出走
# 未识别 chip + 一句结果话。调用点与数据来源
# 不变（onScreenOcrText/onPickedText 本地=
# LOCAL；onScreenOcrAiResult/onManualResult
# 的 AI 卡=BOTH；none 有 AI 回复=AI_TEXT、无
# 回复=NONE）；出场/45 秒自收/收进落点/复核
# 静默等行为不回退。③ 火车票座位提取统一口
# 径（wei 05:59/06:00/06:01 三张真票定）：
# 座位串 = 车厢 + 号 + 铺位（上/中/下铺）/座
# 位字母（A–F，可带「号」字、输出不带），席
# 别词（一等座/商务座/硬卧…）不进座位串；
# 字母/号/铺位至少居一才认。票面座位行与指
# 纹都用补全后的座位串（同一 seat 变量）。
# harness 16 条全过（V171 07车14号下铺 落卡
# 且 sub/fp 含完整座位、G8646 08车08C、09A
# 号/硬座/车厢写法/商务座回归、负例双拦）。
# ④ AI 复核升级「核查纠正」（wei 06:00 定）：
# v790 只补空字段，补不到「非空但被截断」的
# 字段——handlePickAiReview 在补空后加纠正
# 阶段：种类一致时，title/sub/extra/copyText
# 逐字段过 InfoParse.reviewCorrectField（AI
# 值完整出现在原文 + 本地值是其子串/前缀才
# 采，词元级纠正先剥席别词尾），替换记 Pick
# ai review correct kind=X field=<字段名>
# （只记字段名）；种类冲突仍不翻卡、AI 值不
# 在原文一律不采。eventTime 是派生长整型、
# 其文本载体 sub 已纳入纠正，本身仍只补空。
# 累积 v564-v790。未 commit/push。
# v790: 只修一个已定位 bug（wei 真机测 v789
# 识屏识别 + 日志 BubbleNotify_116 + 截图
# 三证）：飞猪火车票车次 V171（上海松江-
# 秀山）认不出——InfoParse 车次字母表不含
# V，本地提不出车次 → 硬门（车次+时间）不
# 过；AI 就算认出，aiCardPlausible 原文核对
# 用同一套字母表也会拦下，两道门同一个盲
# 点。字母类最终按 wei 05:48 更正泛化（白
# 名单作废、认格式不认字母）：车次 = 单个
# 大写字母 + 1–4 位数字，全工程五处字母类
# 统一改 [A-Z]——tryTrain 带「次」提取
# ([A-Z]\d{1,4})\s*次、「车次」标签提取、
# v790 裸车次兜底提取，aiCardPlausible 带
# 「次」核对 [A-Z]\d{1,4}\s*次 与 v790 放宽
# 核对。grep GDCZ 全工程清零；tryTrain 的
# 标题拼装与同票指纹都用提取出的 trainNo
# 变量、无写死字母，已查无其他小地方。防
# 乱认靠硬门（时间等核心字段）与不带「次」
# 时的铁路语境门，不靠字母表。本地样例验
# 过：V171（带/不带「次」）、Y936、G1234
# 及假设新字母 W888/Q666 均落卡且核对放
# 行，无语境负例双拦。
# 追加三件（wei 05:43 定）：① AI 检测加联
# 网搜索（实验）：手动识别两条 AI 兜底
# （handleManualRecognize 与 handleOcrAi
# Recognize，Pick/分享/explain 共用口径）
# 在送 AI 前先拿原文（压平空白、截前 60
# 字）走 bingSearchTitles 搜 Bing zh-CN，
# 前 3 条标题+摘要拼成「联网搜索参考」段，
# 插在手动识别提示词（KEY_MANUAL）之后、
# 原文之前，与原文分段标明只供判断参考；
# fail-open、短超时、只在本来就要送 AI 时
# 同行拉；锚点 Pick ai search n=N / fail。
# ② AI 回包记账：两条兜底收到回复统一记
# Pick ai reply kind=<最终种类> aiKind=
# <AI 自报种类>，kind=none 时带回包前 120
# 字（压平），分清 AI 没认出还是被本地核
# 对拦了。③ 火车票核对放宽「次」字：
# aiCardPlausible train 分支在带「次」直过
# 之外，车次号（[A-Z] 格式）裸现原文 + 铁路
# 语境词（火车票/火车/高铁/动车/列车/出
# 发）也算过；tryTrain 同步补裸车次兜底提
# 取（同语境门）。本地验过：无「次」票面
# 落卡、核对放行、无语境负例双拦。
# 追加第四件（wei 05:46，日志 117 定位）：
# Pick 成功路径补屏幕可见反馈——本地落卡
# 成功此前只有一条静默通知（轻气泡下毫无
# 动静，看着像没触发；D1835 落卡/并卡实测
# 中招）。onPickedText 的信息卡与码两个落
# 卡成功分支在 sendOcrCardNotice 之外再
# showManualPill 同文案（「识别到X，已添
# 加到面板」），并卡与新落卡同等对待；通
# 知保留，其他路径反馈不动。
# 追加第五件（wei 05:49 定「本地和 AI 共同
# 判断」）：Pick 管线（onPickedText）本地认
# 出落卡后，再把原文经既有 ACTION_OCR_AI
# _RECOGNIZE 通道加 review 标记送 AI 复核
# （带联网搜索参考，NS 判断逻辑不变、结果
# 透传 review 标记）。结果在 onScreenOcr
# AiResult 按 review 标记静默分流到
# handlePickAiReview：种类一致 → 只补已落
# 卡的空字段（eventTime/sub/extra/copy
# Text），落盘+面板刷新，事件时间变化按并
# 卡 evChanged 规矩重排提醒，记 Pick ai
# review supplement kind=X；冲突 → 不翻
# 卡，记 conflict local=A ai=B keep
# local；none/码 → 不动，记 none (keep
# local)。不弹第二次反馈、不发第二次通
# 知；验证码类不送复核；本地没认出维持现
# 状（AI 判断+核对）；通知入口 v605 共同
# 判断不动。
# 追加第六件（wei 05:52 定）：摘要药丸放宽
# 到三行——setLightPillLyricMode(true) 里
# lightPillLabel.setMaxLines(2→3)（Bubble
# Window 17241 行），歌词/摘要/心语共用此
# 模式一处受益；宽度与单行模式（false 分
# 支 setMaxLines(1)）不动。
# 累积 v564-v789。未 commit/push。
# v789: 只改一件事（wei 05:31/05:32/05:33 三连
# 纠正）：识屏菜单「解释」换成的「识别」不再
# 把点击当整屏识别开关——用户长按时已经选中
# 了一段文字，要认的是选中文字本身，且这条
# 链不需要 OCR。侦察原 explain 处理方式
# （Aicy 13.0.82 jadx+dex 双证）：菜单回调
# （K0.a / h）的 onActionItemClicked 只把
# itemId 转发给控件菜单监听 wd.b.q(I)；AiBar
# 侧分发实现 com.meizu.ai.picker.t.q(I) 的
# explain 分支调控件公开 getter
# getSelectedText() 取选中文字（两控件该
# getter 都只拼当前选中的行/段）、另调
# getAllText() 取全文作上下文，再 F3.l(选中,
# 全文, 回调) 交 Aicy 自己的 AI 出解释。
# 本版复用同一个取字点：AiBarButtonHook 点
# 击截获时从回调持有的控件本体（K0.a 字段
# b = TextSlideSelectorView / h 字段 a =
# TextLongPressSelectorView）反射调
# getSelectedText()，下游换成手动识别管
# 线：广播 NotificationService
# .ACTION_PICK_TEXT → SystemUI
# onPickedText（本地先行落卡、没认出送
# AI、ManualCard 反馈、验证码不外送）。
# 与 OCR 零关系：explain 点击不再调
# startScreenRecognize、不再广播
# TILE_RECOGNIZE、不读 OcrTextCache——
# 旧等字链（onRecognizeTap/sendSession
# Text/tapBusy）与会话标记钩子整段删除；
# 取不到选中文字记 Explain recognize no
# selection 并借空 PICK_TEXT 弹「没拿到
# 文字」，绝不回退整屏。取到记 Explain
# recognize selected len=<n>。改名/图标/
# 基线对齐等 v777-v788 一切不回退。
# 累积 v564-v788。未 commit/push。
# v788: 三件事（wei 定）。① 新开关「跟随场景
# 模式」（AI 卡，摘要/心语行下方，键
# aiFlashSceneFollow，默认开）：开 = 游戏/视频
# 等场景里 AI 摘要与今日心语不在边缘闪，关 =
# 照常闪。门加在 BubbleWindow.maybeFlashLight
# Summary 单点（喂入源只有摘要与心语两个——主
# 动提醒走 nudge 通道、早报走 morning 通道，不
# 受门）；进场时正闪着的药丸由 pauseLight
# SummaryFlashForScene 收下（留文本），出场续
# 闪；日志锚点 Summary flash skipped (scene
# follow)。② 今日心语默认提示词换新稿（wei
# 改定方向：想到什么就说什么，不挑最要紧、不
# 结构化；素材含联网新鲜事），只换
# AiPrompts.TODAY_DEFAULT 常量，自定义过的不
# 动。③ 心语素材放宽 + 两道门：生成前用 Bing
# （zh-CN，AicyChat v0.2 同款 App 侧搜索）搜
# 三方向（今日新闻热点带日期/最近新歌/新上映
# 电影·热播剧），每方向前 3 条、按类别标注、
# 标题去重、共 8 条封顶拼成「最近的新鲜事」
# 段；fail-open（全空记 TodayLine news fail、
# 有数记 TodayLine news n=N），4s 短超时，只
# 跟心语生成同行；两个通道都搜（wei 05:23 拍
# 板，不分系统 AI/自带 Key）；心语这次 AI 调用强制 fast=false
# （aiFastOverride 改正为 FALSE，记 TodayLine
# fast forced off），不受 aiSummaryFast 影响。
# 累积 v564-v787。未 commit/push。
# v787: 三件事（wei 定）。① 改名：「今日一
# 句」改叫「今日心语」（Kai 定名）——只改用
# 户可见文字 4 处字面量（MainActivity 开关
# 标题+行图标字「句→语」/ PromptSettings
# 条目名 / NotificationService 新句通知渠道
# 名+标题），内部键 aiTodayLine/KEY_TODAY、
# 注释、日志不动。② 今日心语的闪 = 摘要闪
# 本身（wei 纠正口径：和摘要一模一样、只是
# 刷新机制不一样）：BubbleWindow.maybeFlash
# TodayLine 摘掉 v738 的 120 秒让行，新心语
# 文本（与旧文不同才触发）直接喂进摘要闪同
# 一通道（lightAiFlashText + maybeFlashLight
# Summary）——呈现/循环到开面板/三档/占位让
# 行全同摘要，单通道后到覆盖、不做双队列；
# 喂入处日志锚点 TodayLine flash via summary
# channel。③ 刷新纯随机（wei 定）：删
# MainActivity 的 v770 间隔 chips 整行（三
# 个方法+字段一并删，搜索索引无指向条目）；
# FeatureFlags.parseAiTodayLineRefresh 单点
# 恒回 0（全工程唯一解析点，存量固定档残值
# 越过）；MorningReceiver 随机区间 25–100
# 改 1–200 分钟（日志 mode=random 照旧打实
# 际分钟数）；深夜 0–6 顺延、新摘要跟刷、
# aiTodayLine 开关本体不动。累积 v564-v786。
# 未 commit/push。
# v786: 两件事（wei 定）。① 去「边缘滑动
# 呼出」开关、呼出带改常开：今日卡常驻面
# 板，没通知时也有理由开面板，呼出能力不
# 该被开关挡着——MainActivity 开关行删除
# （搜索索引无指向此行的条目，无需清）；
# BubbleWindow.showLightSwipeZone 摘掉
# lightSummonSwipe 守卫（其余守卫含 v783
# 场景让位全保留）；FeatureFlags 该键三处
# 恒真（字段/加载/广播切换），防旧 prefs
# false 残值与备份恢复翻回。② 纯文案：功
# 能名「安静规则」改叫「静默规则」——只改
# 用户可见文字共 12 处（主页分区标题/卡标
# 题/QuietRulesActivity 页标题/搜索索引 8
# 条路径+临时静默关键词/搜索框 hint 示例
# 词），内部 quiet 键名、类名、代码注释、
# 日志一律不动。累积 v564-v785。
# 未 commit/push。
# v785: 纯文案变更（wei 04:58 对着设置页截图定）：
# 全 App 用户可见文案里的「小签」全部改成
# 「呼吸灯」——只动 MainActivity 字符串字面量
# 共 11 处（模式卡简介/轻气泡卡内各行副标题/
# 位置标签/早报行/设置搜索索引）；其中轻气泡
# 卡副标题按 wei 04:59 追加定版整句替换为
# 「简洁收纳 · 横划呼吸灯或点药丸打开面板」
# （非字面换词）。代码注释/变量名/日志里的
# 「小签」84 处一律不动。功能与 v784 完全
# 一致（去小签恒真 + 上下位置滑杆原样保留）。
# 累积 v564-v784。未 commit/push。
# v784: wei 拍板去掉小签形态，呼吸灯只留
# 细贴边一种（「小签没有细的好看」+ 小签
# 触摸扩区吃视频亮度手势 TC_MENG 反馈）。
# 单点收口：FeatureFlags.lightSlimDot 恒
# 为 true（字段默认/加载/广播切换三处强制，
# 下游 BubbleWindow 全部读点零改动，小签
# 分支自然走不到，回滚只改这一处）；设置
# 里「细贴边呼吸灯」形态开关整行删除，细
# 条长度滑杆常显、标签改「细条长度」。旧
# 用户位置/颜色/常亮 prefs 照旧生效。
# 追加（wei 04:55）：细边加「上下位置」滑
# 杆（紧挨长度滑杆）——与长按拖动同源：
# 写同一个 prefs 键 lightDotY（签顶占屏高
# 比例 %.3f），档位按拖动同款算法同步，走
# FEATURE_TOGGLE pos/yfrac 通道 SystemUI
# 即时 refreshLightDot；量程 6%–94% 千分
# 刻度，拖动中节流广播实时跟随、松手落盘。
# 横屏不吃此值（v749 钉左上不变）。
# v783 的小签场景隐藏分支因 !lightSlimDot
# 永假自然失效（细边在视频里照旧，符合
# wei「细边不管」），呼出带场景撤除保留。
# 保留不动：v782 识屏三件 + v783 呼出带
# 让位 + 药丸/角标/拖动/常亮/横屏钉位。
# 累积 v564-v783。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.4-v809-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb809-classes /tmp/bb809-dex && mkdir -p /tmp/bb809-classes /tmp/bb809-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb809-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb809-classes && $JDK/bin/jar --create --file /tmp/bb809-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb809-dex /tmp/bb809-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb809-apktool && cp -r $APKTOOL_DIR /tmp/bb809-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.4/' -e 's/versionCode: 538/versionCode: 809/' /tmp/bb809-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb809-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb809-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb809-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb809-base.apk")
zo = zipfile.ZipFile("/tmp/bb809-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb809-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb809-unsigned.apk /tmp/bb809-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb809-signed.apk /tmp/bb809-aligned.apk
$BT/apksigner verify --verbose /tmp/bb809-signed.apk
cp /tmp/bb809-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


