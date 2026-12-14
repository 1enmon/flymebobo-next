# v1095 / 2.5.9 续修（只出测试包、不上线）：
# 只修一件（wei 实证）：一条标准验证码短信没被本
# 地识别出是验证码。样本（中国移动云盘登录短信）：
# 「【中移互联网】（验证密码）尊敬的用户，您好！
# 您正在使用短信验证码登录中国移动云盘，验证码：
# 061047，5分钟内有效，请勿泄露或转发他人。」
#  · 审计定根（本地提码全链逐项回放）：提码只有
#    BubbleWindow.extractCode 一份实现，轻气泡
#    intake 以 (title, fullText) 喂入、对普通通
#    知不设应用门——载体与文本源都没问题；数字
#    模式 [0-9]{4,8} 不杀 0 开头（「验证码：
#    061047」单独出现能认）、无日期/金额过滤，
#    嫌疑①③证伪。真凶②：findCodeNear 对每个关
#    键词只查第一次出现——样本首现是描述性的
#    「短信验证码登录」，真码挂在第二次出现
#    「验证码：061047」上；从首现往后数真码在
#    第 13 字、刚好越过 12 字后窗，前窗又无数字
#    → 两窗皆空、整链返回 null（红线谓词
#    looksLikeOcrVcode 反而认它，提码与红线口
#    径打架）。
#  · 修：findCodeNear 改遍历关键词的全部出现位
#    置，每处沿用原三探针（后窗 <12 / 前窗 <16 /
#    取件字母码）与原窗口，首现命中行为逐值不
#    变、只扩覆盖。红线一字未动（验证码永不送
#    AI / 不播报 / 不入信息卡）。
#  · 离线回归 20 例全过：样本三种标题/正文拼法
#    全认出 061047；既有好样本（后置/前置/0 开
#    头/校验码/取件/凭码/连字符码/取餐/英文
#    OTP）不回归；坏样本（订单号/手机号/金额/
#    普通通知/纯描述性提及无码）仍不误报。
# 验收：再收到同类短信——验证码自动复制、码药
# 丸/面板码条目照常出（修复前毫无动静）。
# 底子仍是 v1093（小签撒雪纪律对齐），其余逐值
# 一致。脚本由 build1093.sh 复制、只换版本号与
# 临时目录。
# —— 以下为 v1093 原注：
# v1093 / 2.5.9 续修（只出测试包、不上线）：
# 只做一件（wei 令「小签和细边都修」）：把
# v1092 给细边撒雪层的纪律（独立窗/全穿透/
# 随藏随撤）对小签形态完整对齐一遍。细边侧
# v1092 已落、本版复核完整性未动一字；小签
# 侧逐路径审计结论：
#  · 本来就齐的：场景视觉隐藏入口 hideLight-
#    DotVisualOnly 调 removeLightGlow、隐藏期
#    间 syncLightGlow 被 lightSceneDotOff 门
#    拦；面板门（v1088）居 sync 首位；栈空总
#    闸/息屏/模式关/概览让位全走 hideLightDot
#    撤光晕；撒种（festShedOnBreath 小签侧）
#    与呼吸逐帧写光晕 alpha 都认 lightGlow-
#    Added；光晕窗 flags 建窗即 NOT_TOUCH-
#    ABLE+NOT_FOCUSABLE、全仓无改写点、锁屏
#    换型只改 type 不动 flags。
#  · 补的两处纪律漂移：① syncLightGlow 此前
#    没有直查 lightDotVisualOff 的门——角标
#    与细边撒雪窗都直查这个标记，光晕只靠
#    lightSceneDotOff 代理推断本体藏没藏；
#    本版在场景门后补直查门，三处装饰层（角
#    标/细边撒雪/光晕连窗内小签撒雪）同查一
#    标记：本体藏则装饰必撤、任何 sync 路径
#    不许把光晕单独挂回来（含皮肤强制点亮
#    门排其后、压不过）。② restoreLightDot-
#    Visual 此前只补 sync 细边撒雪窗、光晕
#    靠随后 refresh 顺路——借道闪入口也会
#    restore 视觉、其后无 refresh，光晕回不
#    来（闪的光晕腿缺位）；本版在同一恢复出
#    口补 syncLightGlow，两形态的装饰层随本
#    体同进同退收编到一处（sync 幂等、该不
#    亮仍不亮）。
# 验收：小签形态 + 大雪在场 + 开「场景中隐藏
# 呼吸灯」进游戏——签、光晕、撒雪一并消失
# （修复前靠代理门、纪律不齐）；出场恢复后
# 光晕/撒雪按原口径回来；面板展开光晕停
# （v1088）不回归；细边形态 v1092 验收项照
# 旧。底子仍是 v1092，其余逐值一致。脚本由
# build1092.sh 复制、只换版本号与临时目录。
# —— 以下为 v1092 原注：
# v1092 / 2.5.9 续修（只出测试包、不上线）：
# 只修一件（wei 问「皮肤元素没做点击穿透吗？
# 掉落雪花哪些」）：皮肤装饰层点击穿透审计 +
# 细边撒雪层真凶修复。
#  · 审计结论（逐层）：小签侧撒雪层住光晕窗
#    （FLAG_NOT_TOUCHABLE）全穿透；面板飘层
#    MusicFloatView / 药丸飘层 PillNoteFloat-
#    View 均显式 clickable=false + onTouch-
#    Event 恒 false；PanelBg / PillSceneBg /
#    OuterSkinBg / CardBg / SignElemBg 全是
#    Drawable、无触摸面；角挂件 OrnamentView
#    与页头徽 BadgeView 原靠 View 默认不可点
#    （本版构造里显式钉死、防误改）。唯一真
#    凶 = 细边撒雪层 festSlimShed：它以写死
#    12dp 宽子视图住在 WRAP_CONTENT 的呼吸
#    灯根窗里、参与根窗测量——细边待机（栈
#    空、无药丸）时根窗本应只有细条芯 3dp 宽
#    （v688 内侧扩区归零、v702 点按只认本
#    体），皮肤一在场窗口被撑到 12dp，多出
#    的 3–12dp 带（高 = 窗高）点击全被呼吸
#    灯窗根监听吃掉、透不到后面的应用（根
#    监听 DOWN 恒 return true，v702 只在 UP
#    判定层不动作、不还点击）。
#  · 修：细边撒雪层改挂独立窗口（flymebobo-
#    festshed，FLAG_NOT_TOUCHABLE + NOT_
#    FOCUSABLE，与光晕窗同口径）——几何逐值
#    镜像呼吸灯窗（同 gravity/x/y/高、宽
#    12dp），收敛点 syncFestSlimShedWin 挂
#    applyFestDotAndPill / applyLightDotPos
#    末尾 / 拖动 MOVE / restoreLightDot-
#    Visual，撤除跟 hideLightDot / hide-
#    LightDotVisualOnly / 锁屏换型登记齐全；
#    撒种改认窗口挂载位，源矩形仍走屏上位置
#    作差（festRelRect），落点/飘程/节律逐值
#    不变。呼吸灯本体触摸（点按/横划/拖动）
#    一字未动。
#  · 2.5.8 已发布版（f91f420 原文）同缺陷存
#    在：细条芯 dp(3)、innerExt 细边归零、
#    festSlimShed 同款 12dp LP 挂根窗，三点
#    逐值一致——大雪窗口内（12/6–12/8）细边
#    用户同样中招；2.5.8 线要不要出修复包等
#    wei 定，本版未动 2.5.8 代码与发布。
# 验收：细边 + 大雪（或调试皮）在场、栈空待
# 机时，在细条旁 3–12dp 带内点后面的应用——
# 点击应直达应用（修复前被呼吸灯窗吞掉无反
# 应）；细条本体点按/横划呼出/长按拖动照
# 旧；呼吸峰值掉雪照旧（独立窗里飘、落点不
# 变）；切小签形态，光晕窗撒雪照旧。
# 底子仍是 v1091（出口片点按语义纠正），其
# 余逐值一致。脚本由 build1091.sh 复制、只
# 换版本号与临时目录。
# —— 以下为 v1091 原注：
# v1091 / 2.5.9 续修（只出测试包、不上线）：
# 只修一件（wei 真机纠正 v1089 点按语义）：面板
# 出口片点按【不是】关耳机门——耳机模式本体只
# 在设置页开关，片是耳机模式内的出口手动选择。
#  · 状态合并成一套：新字符串键 voiceOutlet-
#    Manual（""=未设/自动、headphone、speaker）
#    收编 v1089 的 voiceHomeSuppress 压制布尔
#    （字段/set 分支/load/NS 两条旧广播 ACTION_
#    SET_VOICE_HEADPHONE_ONLY + ACTION_SET_
#    VOICE_HOME_SUPPRESS/面板拨门与压制函数/
#    设置页清压制，整套退役）；旧压制 prefs 值
#    若为 true 且新键未设，FeatureFlags.load 一
#    次性折算成手动耳机，此后旧键不再读。
#  · 有效出口（VoiceAnnouncer.effectiveOutlet
#    + headphoneGatePass 同口径）：手动 speaker
#    → 扬声器直接放行（锚 Voice gate outlet
#    manual speaker）；手动 headphone → 破例整
#    路不走、落耳机扫描原判（没戴指定耳机照旧
#    不播）；未设才走自动——到家破例（WiFi 优
#    先、坐标 150m，锚逐值不变）定扬声器，否
#    则耳机。手动优先、自动靠后（wei 既定）。
#  · 片：可见性不变（只耳机模式开时出现，单点
#    收口保留）；图标改问有效出口（扬声器显喇
#    叭、耳机显耳机，戴/没戴的青绿/转灰口径不
#    变）；点按 = 翻到另一侧落手动键——片留在
#    原地、图标跟着翻，绝不再写 voiceHead-
#    phoneOnly。写路：面板本地先落值 + 新广播
#    SET_VOICE_OUTLET_MANUAL → NS 一口落盘
#    （setVoiceOutletManual：prefs + 镜像 +
#    FEATURE_TOGGLE 带 pos）→ XposedEntry /
#    NS 接收链同口径更新内存 + 重建底条。
#  · 清零回自动只有一路：设置页拨耳机门/到家
#    开关任一 → MainActivity.clearVoiceOutlet-
#    Manual 写空 + pos 广播。v1089 的「离家自
#    动解除压制」随压制退役一并取消——手动选
#    择离家不清（人在外面手动选了耳机，回家不
#    许自动抢回扬声器，正是手动优先）。
# 验收：耳机模式开、在家（破例生效）开面板：
# 片显喇叭 → 点它：片不消失、翻成耳机，在家播
# 报只走耳机（没戴不播）；再点：翻回喇叭走扬声
# 器。在外面点成手动耳机后回家：仍走耳机（自
# 动不抢）。设置页拨一下到家开关：手动清零、
# 回自动（在家片显喇叭）。全程设置页耳机模式
# 开关纹丝不动。
# 底子仍是 v1090（借道确认制 + 自费站下），其
# 余逐值一致。脚本由 build1090.sh 复制、只换
# 版本号与临时目录。
# —— 以下为 v1090 原注：
# v1090 / 2.5.9 续修（只出测试包、不上线）：
# 两件（wei 真机连报）：
#  · 借道告知条点过不消失：v1061 的 markSeen 只
#    降闪、条留到恢复才撤。改确认制——点条跳体
#    检详情＝确认知晓：BorrowAlert 把当前异常集
#    签名（种类+锚：过期/临期认证 exp、断开认本
#    波起点 downSince、连败认当日；倒计时天数变
#    签名不变）记进 borrow_alert.txt 的 ackSig，
#    evaluate 对已确认签名对外按无异常广播（条
#    立即撤、面板重建不复活、同波不再闪）；签名
#    变了（新种类出现）或全部恢复（ackSig 随恢
#    复作废）后再异常才重新挂条。恢复自动撤条
#    与免打扰/场景/夜间门一字不动。日志锚：
#    BorrowAlert ack sig=。
#  · 自费档借道提醒站下（wei 平板实测：通道已
#    选自带 Key、红条还一直冒）：通道判定走既
#    有键 flymebobo_ai/aiChannel（aicy/byok，
#    不新造状态）——byok 时 BorrowAlert 整
#    体站下（不挂条不闪，对外按无异常广播、已
#    挂的条随之撤），通道切换点（aiCardPick）
#    当场调 evaluate + refreshHealthViews 即
#    时收敛，切回 aicy 按原判定重挂；Ai 卡体
#    检块「借道连接」行 byok 时改灰字「未启
#    用 / 自费模式 · 借道未启用」、灯转灰，不
#    再红字「未连接」；证余量/供血受影响注记
#    等其余行如实显示不动。日志锚：Borrow-
#    Alert standdown (byok channel)。
# 底子仍是 v1089（出口片终版 + 角标三件），其
# 余逐值一致。脚本由 build1089.sh 复制、只换
# 版本号与临时目录。
# —— 以下为 v1089 原注：
# v1089 / 2.5.9 续修（只出测试包、不上线）：
# 只做一件（wei 定为优先项、排在 v1088 角标三
# 件之前交付）：面板底条播报出口片终版语义。
#  · 单图标显有效出口（覆盖 v1087 双图标分段
#    与「破例不上片」）：耳机门开 + 到家破例生
#    效中 → 显喇叭（青绿实底白图标）；门开、
#    破例未生效 → 显耳机（戴着青绿实底、没戴
#    转灰）；门关 → 片不出现（可见性单点收在
#    voiceHeadphoneOnly 上，破例态只选图标、
#    绝不单独带出片，wei 硬约束）。
#  · 点按切另一侧、手动压自动：显喇叭点按 →
#    切回耳机 + 记手动压制（新键 voiceHome-
#    Suppress，面板经新广播 SET_VOICE_HOME_
#    SUPPRESS 请 NS 落盘收敛）；压制在场时门
#    漏斗破例整路不走，离家（homeVerdict 明确
#    AWAY）当场自动解除、判不出不解除；显耳
#    机点按 → 关耳机门（同 v1087）。压制不动
#    耳机门/到家开关本体；设置页拨两开关任一
#    （含面板关门经 NS 通道）即清零。日志锚：
#    Voice bypass suppress ON/OFF（panel
#    chip / left home / settings change /
#    gate toggle 分来源）。
#  · 破例问法 VoiceAnnouncer.homeBypass-
#    Effective 与三态 homeVerdict（WiFi 优先、
#    坐标次之，与门漏斗同口径）；片宽占位
#    86dp → 50dp（单段 36 + padding 4 +
#    margin 10）。
# 底子仍是 v1088（展开面板角标消失/光晕停 +
# 原皮角标样式重建修复），其余逐值一致。脚
# 本由 build1088.sh 复制、只换版本号与临时
# 目录。
# —— 以下为 v1088 原注：
# v1088 / 2.5.9 续修（只出测试包、不上线）：
# 三件（wei 连报）：
#  · 展开面板角标消失、光效停（大雪期真机截图
#    坐实）：角标是呼吸灯根窗的直挂子视图、藏签
#    带不走它，updateLightBadge 加面板打开门
#    （lightPanelAdded 时 GONE）；光晕是独立窗
#    口、syncLightGlow 的撤除门原本没有面板这
#    一项（皮肤期还被强制点亮），在皮肤强制门之
#    前加面板打开门（整窗撤下、呼吸逐帧写入自
#    落空、撒雪层随窗摘除）；showLightPanel-
#    Internal 打开当场顺 syncLightTabPanelHide
#    补调两门、dismissLightPanel 两出口补恢复
#    重算（按既有口径，该不亮仍不亮）。
#  · 原皮角标渲染错误（wei 切黑白撤大雪皮后复
#    现）：黑/白翻动整窗拆建小签、新 lightBadge
#    是全新 TextView，而样式备忘 lightBadge-
#    StyleApplied 还留旧值、applyLightBadge-
#    Style 被「没变返回」守卫拦死——新角标从没
#    配上红底白字。修：ensureLightDot 建角标时
#    先把备忘清零再 apply，尺寸口径（v916)不
#    动。
# 其余一字不动；底子仍是 v1087（面板底条出口
# 片），其余逐值一致。脚本由 build1087.sh 复
# 制、只换版本号与临时目录。
# —— 以下为 v1087 原注：
# v1087 / 2.5.9 续修（只出测试包、不上线）：
# 只做一件（wei 点 A 案 + 补定显示口径）：面板
# 底条右端加播报出口片，与设置页「只在戴耳机
# 时播报」（voiceHeadphoneOnly）同键镜像——
#  · 显隐：门关着片根本不出现、底条与从前一字
#    不差；门开了片才出现在底条（今日已处理 ·
#    时光机同行）右端、时光机段之后，零新增行。
#  · 片面（wei 两轮补定形态）：分段式双图标、
#    不要任何文字——左喇叭、右耳机并排，自绘
#    线条矢量（SegIconView，与 App 既有图标同
#    一套描线语言、不用 emoji 字形）。门开着
#    耳机段即生效侧：戴着 = 青绿实底白图标；
#    没戴 = 耳机图标转灰表达（不写字）。喇叭
#    段恒安静描边。在耳判定走 VoiceAnnouncer
#    新抽的共用扫描 scanHeadphones（播报门
#    headphoneGatePass 同一套，日志锚逐值不
#    变），不另立判定；到家破例不上片。
#  · 点按拨门：点喇叭 = 关门（片消失、底条回
#    原样），点耳机 = 开门（已开无变化）。点按
#    先本地落值 + 当场重建底条，再发广播
#    ACTION_SET_VOICE_HEADPHONE_ONLY 请 NS
#    写 prefs + 镜像 + 回广播 FEATURE_TOGGLE
#    收敛各进程（同 SET_LIGHT_DOT_POS 通道
#    先例）。
#  · 同步：设置页翻门经 FEATURE_TOGGLE 分发
#    （XposedEntry 新分支 → onVoiceHeadphone-
#    OnlyChanged），面板开着当场重建、关着下次
#    打开按新值建。
#  · 窄面板：整行装不下时计数缩成只显数字（文
#    本宽按字体实测算，片占位定值 86dp 保
#    住），片高与既有段同高、钉高行不长。
#  · 皮肤期/横屏：片是底条成员，跟随底条既有
#    规则，不另设。
# 其余一字不动；底子仍是 v1086（手动设家 /
# WiFi 判定 / 半径 150 米），其余逐值一致。脚
# 本由 build1086.sh 复制、只换版本号与临时目录。
# —— 以下为 v1086 原注：
# v1086 / 2.5.9 续修（只出测试包、不上线）：
# 三件（wei 连点）：手动设家 + 到家 WiFi 判定 +
# 破例半径改 150 米。
#  · 手动设家：记忆本「位置」组挂台账「家」行
#    （直读 flymebobo_places，与破例判定同源）
#    +「将当前位置设为家」按钮——后台调
#    MorningReceiver.setHomeHere：取点与破例
#    判定同口径（last-known 三路取最新、旧过
#    3 小时不要、精度 >1km 不要），写入与学
#    习管线完全同形状（3 位小数网格键、
#    homeKey/homeText/geo:<点>），另记
#    homeManualKey 作「手动设定」标记（学习
#    把 homeKey 改到别的点，标记自然失效）；
#    没权限/取不到点行内提示原因、不静默。
#  · WiFi 判定：设家时同时记当时连着的 WiFi
#    （homeWifiBssid 为准、homeWifiSsid 存显
#    示名；没连就摘旧记录、只存坐标，提示说
#    明）。破例判定顺序 wei 定死：家记了
#    BSSID 且当前 WiFi 读得到 → 以 BSSID 一
#    致定到家（对上放行、日志锚 Voice gate
#    place bypass wifi；对不上算不在家、不
#    再看坐标，锚 Voice gate place wifi
#    miss）；没记/读不到才走坐标路。只读当
#    前连接状态、不扫描；WiFi 记录只属手动
#    家（homeManualKey 与 homeKey 对不上即
#    失效）。清单加 ACCESS_WIFI_STATE（读连
#    接状态用，常量权限不弹窗）。
#  · 半径：破例坐标判定 300 米 → 150 米——全
#    仓只有 VoiceAnnouncer.familiarPlaceName
#    一处字面量、无共用常量，学习台账与其他
#    距离口径不跟。
# 消费端除上述判定外零改动；底子仍是 v1085
# （到家破例开关），其余逐值一致。脚本由
# build1085.sh 复制、只换版本号与临时目录。
# —— 以下为 v1085 原注：
# v1085 / 2.5.9 续修（只出测试包、不上线）：
# 只加一件（wei 刚令）：给「到家破例」加开关。
# v1030 的破例原本无开关、无设置行——耳机门
# （voiceHeadphoneOnly）开着时，人在已学「家」/
# 常去地 300m 内就戴着耳机也走扬声器播报。wei
# 令给它一个开关：
#  · 设置行：「早报与消息提醒」卡语音播报小节、
#    耳机门开关紧下方加一行「到家时走扬声器播
#    报」（键 voiceHomeBypass，副文案「戴着耳
#    机、人在家附近时，仍用扬声器播报」），默认
#    开 = v1030 现行行为不变，关了才取消破例。
#  · 判定：VoiceAnnouncer.headphoneGatePass 的
#    熟地方破例先读 FeatureFlags.voiceHomeBypass
#    ——关则不查熟地方、按耳机门原判；开则半径
#    300m / 定位新鲜度 / 精度门槛一字不动，日志
#    锚 Voice gate place bypass 不变。
#  · 联动置灰：新行随语音总开关 AND 耳机门两
#    层口径（refreshVoiceHeadphoneLinkage，同
#    指定耳机行）——耳机门关着时置灰禁拨。
#  · 落盘/广播走通用开关路（prefs commit +
#    saveAll + FEATURE_TOGGLE），FeatureFlags
#    加字段（默认 true）/ 拨动分支 / load 一行。
# 其余一字不动；底子仍是 v1084（会议卡两行
# 脸），其余逐值一致。脚本由 build1084.sh 复
# 制、只换版本号与临时目录。
# —— 以下为 v1084 原注：
# v1084 / 2.5.9 续修（只出测试包、不上线）：
# 只改一件（wei 刚定）：会议信息卡卡面改回标准
# 两行。v1063 会议页用的是临时 A 议程风脸
# （buildPagerMeetingPage 专属排版：左时间块 +
# 竖线 + 右侧纵列 + 会议号复制片）。wei 定：
# 卡面依旧是 2 行——与既有信息卡完全同规格。
# 落法：会议页改走与快递页相同的两行构建路径
# （pagerTicketBox + pagerLeftCol + 分隔 +
# pagerRightCol 两行 + pagerBottomRow，复用同
# 一套建行函数与字号间距）：
#  · 左栏大字 = 开始时刻 HH:mm（17.5sp、宽
#    64dp 与快递左栏同值）、种类词「会议」；
#  · 右栏首行 = 主题（title，15sp 粗、跑马
#    灯）；次行 = sub 原文（日期 时间 开始 ·
#    地点）后接发起人（extra 反解），13sp、
#    最多两行、超出走既有省略口径；
#  · 底部细行 = 到达时间 + 删除签（与快递页同
#    口径），点卡打开源通知；
#  · 会议号/入会链接复制片与倒计时不进两行
#    （点卡开原文可见）；种类色 teal 与「会
#    议」名签在种类强调色函数与独立信息卡处
#    保留、本页不另设专属元素。
# A/B/C 预览三案就此作废：议程脸函数整段摘
# 除、分派注释与独立信息卡注释同步改口，不再
# 保留专属脸代码。其余 v1063 管道（识别/指纹/
# 改期/取消/入日历）一字未动；底子仍是 v1083
# （收藏手动皮优先），其余逐值一致。脚本由
# build1083.sh 复制、只换版本号与临时目录。
# —— 以下为 v1083 原注：
# v1083 / 2.5.9 续修（只出测试包、不上线）：
# 只改一件（wei 点明口径）：收藏手动皮优先于节日
# 窗口自动皮。v1080 的优先级是「窗口自动皮 ＞ 手
# 动皮」，大雪窗口期（12/6-12/8）在收藏里点任何
# 一套「使用」都被窗口皮盖着不露面——wei 真机实
# 测「切了没用」，且与定版⑯「用户一切换、皮肤
# 就失效让位」的精神冲突。改：
#  · FestSkin.current() 优先级翻转为 手动皮 ＞
#    窗口自动皮 ＞ 普通皮肤：点「使用」即刻上身，
#    节日窗口在手动皮在场时不盖。
#  · 手动皮死亡判定收窄：摘掉 v1080「启用日之后
#    有节日窗口开过即已被盖掉」的日期推导
#    （computeManualSkin 只剩 byId 直查）——手动
#    皮只被两个动作撤下：①切一次黑/白（dismiss
#    照旧清手动键 + 连本窗口实例锚一并标记，故
#    撤下后本窗口自动皮不补盖）；②收藏里点别的
#    皮换穿（键被覆盖）。下个节日窗口锚不同、照
#    常自动上身。
#  · 收藏页判定对齐：状态条改手动皮在场即显示
#    （不再要求无窗口）；进行中横幅在手动皮盖着
#    窗口皮时徽标改「进行中 · 暂未上身」、说明
#    注明被盖（手动皮本人即窗口皮时不算被盖）。
#  · 首页提示行、桌面图标跟随 current() 不变。
# 验收（大雪窗口内）：收藏点中秋「使用」→ 面板/
# 药丸/图标即刻中秋 → 切一次黑白 → 回普通皮、
# 大雪本窗口不再回来。
# 底子仍是 v1082（LanSync 闪退修复），其余逐值
# 一致。脚本由 build1082.sh 复制、只换版本号与
# 临时目录。
# —— 以下为 v1082 原注：
# v1082 / 2.5.9 紧急修复（只出测试包、不上线）：
# 设置页点「面板同步」一点就闪退——wei 真机日志
# 实锤：LanSyncActivity.rebuildDynamic:284 抛
# ArrayIndexOutOfBoundsException length=3 index=3。
# 真凶 = 两边契约不一致：LanSync.peersForUi 只回
# 三元素 {名字, 副文案, 在线}，Activity 按四元素
# {标记, 名字, 在线, 尾文案} 读、r[3] 恒越界，
# onCreate 首帧即崩（与开关状态无关、本机行就有）。
# 修：① peersForUi 统一四元素契约（本机行标记
# "self"、p.name 空值兜底回 dev）；② Activity
# 打开路径加固——onCreate 埋日志锚 LanSync UI
# open step 1..4；rebuildDynamic 状态段/设备段
# 各自 fail-open 包住（一段坏只降级兜底文案、
# 整页不崩），字段一律经 cell() 防御读取。顺审
# 无同类崩点：开关翻动 setSyncEnabled 三步各自
# try/catch、设备行无点击监听、本页不注册广播、
# 打开路径不读 state.json（引擎内存态 + prefs）。
# 底子仍是 v1081（局域网面板同步 + 撤调试选择
# 器），其余逐值一致。脚本由 build1081.sh 复制、
# 只换版本号与临时目录。
# —— 以下为 v1081 原注（脚本头误写收藏、实为下条）：
# v1081 / 2.5.9 节日皮肤收藏（只出测试包、不上线）：
# 定版⑮落地（设计 = fest-collection-preview.html，
# wei 已点头）：窗口一过自动解锁进收藏、之后随时
# 手动穿上。
#  · 解锁判定（FestSkin 收藏节）：纯本地按内置日
#    期引擎枚举每套皮窗口（春节除夕..正月十四、
#    元宵十五/十六、余皆锚日 ±1，与命中引擎同公
#    式）——最近一次窗口结束次日起解锁；正处窗
#    口的算「进行中」不算已解锁；正式口径另要求
#    那次窗口在「收藏纪元日」（本机第一次跑到本
#    版那天、落盘 festCollectionEpoch）之后结
#    束，新装/新升级从空收藏逐套点亮。
#  · 入口行：「数据与关于」卡尾、现调试行之后加
#    「节日皮肤收藏」行（副文案「过完的节日，皮
#    肤都收在这里」、右端青绿计数「已解锁 N
#    套」、onResume 刷新）；本测试包调试行保留
#    （正式版裁剪时摘调试行、本行顶上）。
#  · 收藏页 FestCollectionActivity（新页，照预
#    览三状态）：窗口中皮置顶横幅「进行中 · 自
#    动上身」无使用钮；已解锁网格（本体景缩略
#    FestSkin.drawSceneThumb + 节名 + 短语 +
#    「使用」）；未解锁灰态 + 解锁日期；空收藏
#    态 + 最近将解锁。
#  · 手动皮：新键 festSkinManual / festSkin-
#    ManualDay（启用日 epoch day）——优先级 节
#    日窗口自动皮 ＞ 手动皮 ＞ 普通皮肤（Fest-
#    Skin.current 无窗口时回落 manualSkin）；
#    退出并入现有切黑白 dismiss 口径（Main-
#    Activity.dismissFestSkinIfActive 一并清手
#    动选择、不另设开关/按钮）；手动皮启用日之
#    后有任何节日窗口开过即已被盖掉、窗口过后
#    不自动恢复（纯日期推导的死亡判定）；桌面
#    图标跟随身上那套（FestIconSync 读 current
#    自动跟随）；写入走 prefs + syncFestSkin-
#    MirrorNow 同步镜像 + FEATURE_TOGGLE 广播
#    （v1076 竞态口径，绝不 recreate 盖回）。
#  · 首页提示行：手动皮在场时 FestSkin.current()
#    非空、提示行照常显示（文案复用既有「节日皮
#    肤已开启 · …切一次黑白模式即可」）。
#  · 自用全解锁：正式口径常量 FestSkin.
#    COLLECTION_ALL_UNLOCKED=false 写死在仓库
#    源码；本脚本在构建期副本里翻成 true（wei
#    自用全解锁，照 v1074/1075 构建期裁剪法，
#    仓库源码保持正式口径、脚本内双向断言）。
#  · v1079 在线规格表已由 wei 砍掉：本版无 fest-
#    skins.json、无 FestSpec 拉取代码/日志锚，
#    皮肤日期全走内置引擎（开工前已查工作树无
#    残留）。
# —— 以下为 v1078 原注：
# v1078 / 2.5.9 全量精修（只出测试包、不上线）：
# wei 令「都精加工一遍」——剩下 36 套皮肤全部按
# 腊八 v1076 的精修标准过一遍（大雪、腊八已精修、
# 一字不动）：
#  · 面板景：新 drawRefinedScene 分派——12 节日逐
#    套独立构图专属景（春节双灯笼+爆竹光、元宵灯海
#    +汤圆碗、清明柳+青团、端午龙舟水面+粽、七夕银
#    河鹊桥、中秋大月+桂枝+月饼、重阳菊丛+茱萸、
#    圣诞树+礼物+雪原、元旦旭日+飞鸟、劳动节齿轮日
#    +麦田、儿童节气球+纸飞机、国庆旗+礼花+城楼剪
#    影）；24 节气走季节模板 drawTermScene + 逐节标
#    志前景精画（芽/涟漪/桃枝/燕/柳/牡丹/荷/麦/蝉/
#    竹/晚霞/桐叶/雁阵/芦苇露珠/稻田/枫菊/柿枝……），
#    立冬/小雪复用 drawSnowScene（各自景色定值）、
#    冬至专属饺子碗景。色与元素对齐完整预览设计表。
#  · 桌面图标：36 张全部按腊八/大雪同工艺重画
#    （PIL 4x 超采样、渐变底 + 元素实物形 + 高光，
#    脚本 build/gen_fest_icons_1078.py），弃 PIL 简
#    笔版；大雪/腊八原图不动。
#  · 不动：皮边/四角（v1077 口径）、便签纸面、飘
#    音符形态、机制与一切功能逻辑。
# —— 以下为 v1077 原注：
# v1077 / 2.5.9 全量线续修（只出测试包、不上线）：
# 只修一件（wei 真机截图实锤、全皮通病）：皮角元
# 素出界 + 底部两角没盖住。审计定根两条——
# ① 飘出面板的那只碗是角挂件 OrnamentView：它按
# 盒的【布局坐标】落位，但盒带整体缩放（入场动画
# 终点 scale = 外观比例、支点 (right ? 盒宽 : 0,
# 0)），左锚 + 比例 <1 时渲染右缘比布局右缘内收
# 盒宽×(1−比例)，挂件被甩到渲染面板之外、飘在底
# 下页面上（右锚支点钉右缘、旧公式恰好无碍）。修：
# 落位改按渲染后轮廓算（布局左 + 支点×(1−比例) +
# 盒宽×比例，与 MusicFloatView.boxLocalToViewRect
# 同套换算），统一左上锚点、按渲染右缘内收 13dp
# （v1065 设计口径不变）。
# ② 面板底部两角没覆盖：drawSkinRim 不规则款与
# drawSnowRim 的角元素锚在【方角】（入 0.42·s、
# 上/下 0.30·s），而面板景按 24–26dp 圆角弧裁
# 剪——元素中心离弧心约 30dp > 半径，落进弧外未
# 上漆的透明三角（底角边带波形相位最薄、遮不住），
# 只剩白色亮垫层发虚、等于没盖；且字形探出矩形
# 顶边 3dp / 底边 2.6dp、雪壳左框中段松探出左缘
# 2.2dp。修：新共用 rimCornerCenter——角元素中
# 心落圆角弧 45° 点（骑皮轮廓线）再按字形边长钳
# 回轮廓矩形内（运行时按实测半径/字形尺寸算、不
# 写死数值）；规整款原手算与新口径逐值等价、仅
# 多小半径防越界钳制；drawSnowRim 加 radiusPx
# 入参（三调用点各传本面半径）。一处修、37 套皮
# 全受益，不逐皮打补丁。
# 顺查无同类越界：药丸皮外轮廓探枝与右边线元素
# （≤4.5dp）是 v1068 定版设计、在药丸窗余量内，
# 不动；OuterSkinBg 有圆角裁剪兜底；小签元素居
# 中于签面；飘浮层走盒坐标换算 + 与盒求交。
# 其余与 v1076 逐值一致（切换器竞态修复 / 腊八样
# 板 / 四角口径本体不动）。
# —— 以下为 v1076 原注（基线说明与历史口径）：
# 三件事——
# ① 切换器竞态修复（审计定根，照修法 1+3+4 落，
# restore 全局语义不动）：picker 选完 recreate()
# 触发 onCreate 的 restoreToPrefs、拿未落盘的旧镜
# 像值把 festSkinOverride 盖回、RELOAD 再让
# SystemUI load 回旧皮肤（首切因文件里还没这个键
# 幸免、次切起必被打回）。修：SettingsStore 新增
# syncFestSkinMirrorNow（同步外科补行、调用线程当
# 场落盘），setFestSkinOverride 与
# dismissFestSkinIfActive 均改为写值后先同步补行
# 再广播；picker 不再 recreate、本行「当前：X」
# 就地刷新（festRowSub）；XposedEntry.
# reloadSettingsFull 末尾补 bw.onFestSkinChanged()
# 让面板开着时换/撤皮当场生效。
# ② 腊八样板重做（wei 真机点名：通用景是平带子、
# 图标是白碗简笔画）：新增 drawLabaScene 专属整幅
# 景（陶土暖天三段渐变 + 右上暖晕 + 远山暖影带琥
# 珀亮线 + 近岭深暖剪影 + 暖土地面 + 前景精画腊
# 八粥碗（红棕漆碗体/粥面/红枣桂圆莲子花生枸杞料
# 点/三缕热气）+ 右侧小剪影碗 + 热气微光上浮），
# 腊八 dynamic 改 DYN_GLOW 借 PanelBg 动画节律、
# sceneTop/Bottom 手工定值（深暖陶土）；桌面图标
# ic_fest_laba.png 重画（PIL 4x 超采样：陶土渐变圆
# 角底 + 红棕漆碗 + 粥面料点 + 热气，与大雪图标同
# 精度口径）。其余 36 节不动。
# ③ 面板四角口径（wei 定「加上面板的四个角、覆
# 盖一下原面板」）：drawSkinRim 规则/不规则两路四
# 角各补一枚当节元素骑角收尾（rimCornerElem；规
# 则款骑圆角弧 45° 点、不规则款四角与原右上角同
# 技法）；drawSnowRim fullRim 路其余三角各补一枝
# 骑角小松（雪垫 + 松色）。皮肤在场时原面板的角
# 与框一律不露头。
# —— 以下为 v1073 原注（基线说明与历史口径）：

# v1073 / 2.5.9 全量节日皮肤（只出测试包、不上线）：
# wei 07:59 令「做出来 / 2.5.9 / 加上开关我好看看」。
# 基线 = main@7b4ec74 + v1072 未提交改动（识别浮卡
# 摘层，本版含它）。内容：① FestSkin 从大雪专版扩
# 回 13 节日 + 24 节气全名单与日期引擎（固定公历 +
# 农历 ChineseCalendar + 寿星公式 24 常数，大雪
# C=7.18 已验值；窗口各节 ±1 天，春节除夕..正月十
# 四、元宵十五/十六单列；节日优先于节气、清明双身
# 份以节日为准）；② 全部按现行定版结构：面板整幅
# 景（节气共用模板骨架换色换元素、节日派生景）+
# 皮边（规整/不规则逐节按预览）、便签纸、飘音符当
# 节形态、呼吸掉落当节形态（ShedView 按 shedKind
# 泛化）；卡/通知/音乐/时光机全复原 + 透明定值不
# 变；③ 覆盖机制三补（wei 08:02-08:05）：单一规格
# 覆盖黑白（渲染链深浅分支皮肤期恒走皮肤规格）、
# 切黑白即撤下本节实例（festSkinDismissed 锚键标
# 记、本窗口不再盖回）、首页皮肤在场提示行；④ 设
# 置调试选择器恢复全量（auto + 37 节）；⑤ 桌面图
# 标 37 别名 + 36 张新图标（PIL 按当节景色/元素
# 生成，大雪原图不动）。
# v1072 / 2.5.8 大雪专版续修（只出测试包、不上线）：
# 只此一件——识别结果浮卡边框叠印修复（wei 看
# 真机截图点「便签有边框」、问「你确定这个是自
# 带的」，审计后令「去掉吧」）：浮卡背景链
# showManualNoteCard 在 manualNoteBg()（CardBg
# MODE_NOTE，便签纸面自带雾蓝双线边＝设计本体）
# 之外还包了一层 FestSkin.OuterSkinBg，其整圈
# 规格描边（内缩 0.5dp、#33506E、alpha 215）与
# 纸面外线（内缩 0.7dp）几乎重合叠成粗线、其雪
# 壳 drawSnowRim 面板便签行也没有——浮卡比设计
# 多出一层。修：showManualNoteCard 的外皮包装整
# 段摘除，浮卡背景回 manualNoteBg() 本体、与面
# 板内便签行逐值一致（只剩纸面双线边）。另一处
# OuterSkinBg 调用 festBusyBg（识别忙碌药丸、
# 底为药丸本底非便签纸面）不在本条范围、一字未
# 动；无皮肤时行为零变化。FestSkin.OuterSkinBg
# 类本体保留（药丸仍在用），仅类注释同步。
# 验收：大雪窗口内触发一次识别看结果浮卡——边
# 框只剩便签纸面那圈双线边、无粗外线无雪壳，与
# 面板里便签行观感一致；忙碌药丸套皮照旧。
# —— 以下为 v1071 原注：
# v1071 / 2.5.8 大雪专版续修（只出测试包、不上线）：
# 口径升级（wei 连点「信息卡普通通知这些全部复
# 原」）：信息卡与普通通知（含簇头/抽屉/时光机
# 行）在皮肤期间全部复原成无皮肤时的原样——这
# 两类面上的一切皮肤覆写统统摘除：
#  · 普通行/大卡行：rowAlphaPct 规格接管摘（恒
#    读通知滑杆）、填充 TRANSPARENT 整撤摘、限
#    定色描边覆写摘；recall 行的规格描边背景摘
#    （回无底原样）。
#  · 大小卡簇头行：同上三项全摘，恒走原公式。
#  · 折叠抽屉：填充整撤 + 限定淡档描边摘，回原
#    浅底浅边。
#  · 时光机信息快照行：规格描边背景摘（回无底）。
#  · 信息卡：天气背景的皮肤门（festSkinFace）摘
#    （天气路全回原判定）、卡面 alpha 的
#    cardAlphaPct 接管摘（恒读信息卡滑杆）、
#    CardBg 信息模式包装摘（恒挂原 bg 本体）；
#    FestSkin.CardBg 信息分支内的 v1070 75% 底
#    衬、rim 雪皮、整圈规格描边一并摘除；分页
#    缺口/票面 alpha 的 cardAlphaPct 接管摘；
#    横屏两行条摘要气泡的规格描边摘。
#  · 不动：面板本体皮肤（整幅景实底 + 整圈雪壳
#    皮边）、便签纸面、药丸/歌词胶囊/识别面等其
#    余皮肤落点；标签饱和覆写保留（wei 07:04
#    单独点、属打标口径，不在本次复原范围）。
# —— 追加补令（同版一并落）：
#  · 音乐卡也全部复原（wei 点第 4 条）：alpha 规
#    格接管、透明填充覆写、限定描边覆写、CardBg
#    音乐模式包装（音符皮造型）全摘，恒挂原 bg。
#  · 信息卡定值例外（wei 点「信息卡固定40%透
#    明」）：皮肤期信息卡背景固定 40% 透明（不
#    透明度 60%、alpha≈153、不跟滑杆）——落点
#    lightInfoAlphaPctEff，卡面/撕线缺口/票面三
#    处同源同值（v896 一致口径）；v1070 的 75%
#    底衬口径作废换成本条；描边/天气/排布仍全
#    复原。
#  · 普通通知定值（wei 点「普通卡100%」）：皮肤
#    期普通通知卡固定 100% 透明（生效不透明度
#    压 0、不跟滑杆）——普通行 bgPct 与大小卡簇
#    头 notifPct 三处同口径；描边颜色/公式等其
#    余仍按复原回原样（alpha 随公式同归 0）。
#  · 长按菜单定值（wei 截图点「长按40%透明」）：
#    皮肤期内嵌长按菜单背景固定 40% 透明（填
#    充 alpha 153、白模式描边同压 153），内容/
#    排布不动，窗口过后恢复原值。
#  · 呼吸掉雪（wei 定版，连点「细边呼吸的时候
#    掉点雪花」「包括小签呼吸」，supersede 同日
#    沿线漂移口径——SlimElemBg 已撤）：新
#    FestSkin.ShedView 撒雪层——呼吸值冲峰值
#    （≥0.97）每轮呼吸撒一簇 3 粒（回落 ≤0.80
#    重新武装，默认约 3.2 秒一簇）、从线身/签
#    身随机位置脱落、向内缓漂 + 缓降、2.8 秒淡
#    入淡出（alpha 峰 140）；细边层挂呼吸灯根
#    窗 12dp 钉宽带内（飘程约 8dp，钉宽所限）、
#    小签层挂光晕窗内（根改容器：光晕层 + 撒雪
#    层，飘程约 18dp）；两种形态各自在场各自
#    掉，线身/签体/签面元素一字不动，皮肤不在
#    场不撒。
# 验收：切大雪开面板——只有面板底与面板边是雪
# 的，信息卡（半透定值）和通知行（全透定值）、
# 音乐卡跟没过节时一模一样；呼吸灯每亮到峰值
# 附近掉几粒雪花；长按任意行，菜单底是 60% 不
# 透明的定值。
# —— 以下为 v1070 原注：
# v1070 / 2.5.8 大雪专版续修（只出测试包、不上线）：
# wei 连点两条透明度定版：
#  · 面板改不透明：大雪 panelAlpha 204（80%）
#    → 255 全不透实底，supersede v1069 的 80%
#    口径；面板式识别结果卡同读此值、一并实底
#    （PanelBg/manualResultBg 均直读规格值，落
#    点只在 FestSkin 大雪表后覆写块一处）。
#  · 信息卡 75% 不透明：CardBg 信息模式在面板
#    景之上、皮边框之下铺一层底衬——底色用信
#    息卡原底色口径（白模式纯白 / 深色 rgb
#    (19,28,46)，与 BubbleWindow 建 base 同
#    值），只改不透明度为 75%（alpha 191），
#    圆角 16dp 与 base 同形；文字区有衬底保清
#    楚、又隐约透出面板景；内容排布/边框口径
#    不动。音乐卡/通知卡维持全透明、便签纸面
#    不动、药丸实底不动。横屏两行条按 v1057
#    定案本就是透明条、不走 CardBg，本版未动。
#  · 补项（wei 点「打标用饱和」）：皮肤期间标
#    签 chip 一律走饱和档——落点在 Bubble-
#    Window.buildTagChipSized 的样式读取处加
#    FestSkin.current() 门（chip 唯一工厂，
#    普通行/大卡/头行并列标/抽屉明细全覆盖）；
#    只覆写建 chip 时的有效档，aiTagStyle 存
#    档值不写、窗口过后逐值恢复。
# —— 以下为 v1069 原注：
# v1069 / 2.5.8 大雪专版续修（只出测试包、不上线）：
#  · 面板边框审计定根（wei 装 v1068 浅色截图问「为
#    什么还有边框」）：全路径审计结论——面板根容
#    器 lightPanelRoot 无背景、盒 boxBg 皮肤期已被
#    PanelBg 整替不画、底条 strip 无背景无分隔线；
#    那圈边就是 PanelBg.draw 末尾沿盒轮廓的规格描
#    边本身（skin.border，大雪=0xFF33506E）：浅色
#    分支 1.5dp/alpha215 压提亮浅景、对比强成规整
#    深线；深色分支 1dp/alpha210 同色压深景不显
#    眼，故深色验过没露。修：带整幅景的皮肤
#    （sceneTop 非 0）PanelBg 整段停画该描边，面
#    板边框只剩 drawSnowRim 整圈雪壳；无景皮肤保
#    留旧路。皮肤不在场 PanelBg 不挂、原 boxBg
#    （含白模式 2dp 黑边）逐值恢复。
#  · 数值定版（wei 点「背景改成不透明度80%」）：
#    大雪 panelAlpha 250 → 204（255×0.8），覆盖
#    v1068 的 250；面板式识别结果卡同读此值。
#  · 卡层口径放松（wei 点）：信息卡/音乐卡皮肤期
#    只保全透明，背景边框不做要求，本版不动卡。
# —— 以下为 v1068 原注：
#    抽屉填充整撤（TRANSPARENT），透出面板整幅雪
#    景，行只剩当节限定描边与字；收纳压暗保留；皮
#    肤不在场逐值恢复（通知区容器层本无底、未动）。
#  · 药丸只剩套皮：PillSceneBg 原色内胶囊（白 245/
#    深 240）整颗撤掉，整幅雪夜景填满全颗药丸、文
#    字直接压景上（景中段三段渐变平滑深底保可读）；
#    松枝锚点改到外皮右缘；padding 加厚值逐值保留
#    （内容排布/尺寸与 v1067 不变）。
#  · 面板背景改实：大雪 panelAlpha 232 → 250（规
#    格字段改非 final、大雪表后覆写），近实底不再
#    透出桌面图标；其余面固定 alpha 不动。
#  · 面板边框整圈套皮：drawSnowRim 加 fullRim 参
#    数（面板传 true）——左右底三边沿框雪壳（厚薄
#    不匀、只占边框带）+ 左框小松；卡面/识别面传
#    false 维持顶冠口径。
#  · 边框二选一：皮肤边框在场时原边框不露——面板
#    盒背景整替（原 boxBg 不挂）+ PanelBg 规格描
#    边；药丸底整替 PillSceneBg；信息卡 base 整撤
#    不画；音乐卡原描边被限定描边覆写；通知行/簇
#    头原描边被限定描边覆写；抽屉原浅边换限定淡
#    边；识别面 OuterSkinBg 在 rim 下先压一圈整圈
#    规格描边盖掉 base 原描边；时光机 recall 行皮
#    肤期本就是透明底+规格边。
#  · 面板只留一幅景：信息卡 CardBg 场景分支停用
#    （不上自己的景、不画 base、填充全透明，只剩
#    rim 雪皮+规格描边+节气签，内容浮在面板景
#    上，天气背景仍挡）；音乐卡填充整撤同透明；
#    便签豁免（wei 点「便签不管」）保持 v1067 纸
#    面；票面/缺口等内容脸未动（撕线设计依赖票面
#    与底对比、且历条点名的是卡本体）。
#  · 歌词胶囊套皮：皮肤期流光边框整退场（帧循环
#    加 FestSkin 门 + applyLyricBorderFrame 防御
#    门），胶囊只显示 PillSceneBg 套皮、原底不
#    露；窗口过后流光逐帧重刷逐值恢复；歌词文字
#    渐变（lyricFlow 染字）非边框、不动。
#  · 大雪专属飘雪花：飘音符两层（面板 MusicFloat-
#    View / 药丸 PillNoteFloatView）大雪期间新粒
#    子生为雪花——FestSkin.drawSnowflake 自绘矢
#    量（六臂分叉），自上而下飘落（音符为上飘、
#    镜像出界/包络），大小/速度/摆幅/密度沿用音
#    符参数，三态语义（播放飘/暂停冻/没了消散）
#    不变；深色模式雪花走雪白、白模式沿用 ink；
#    窗口过后新粒子恢复音符。
# —— 以下为 v1067 原注（1067 脚本头）：
# v1066 / 2.5.8 大雪专版（只出测试包、不上线）：
# wei 定「去掉其他的，只给我大雪版本，用 2.5.8」
# ——FestSkin 名单只剩大雪：13 节日 + 23 节气规格
# 表项、公历/农历节日日期逻辑、36 个图标别名与
# 图标资源全部摘除；调试切换器收为「跟随日期 /
# 大雪」两项；大雪日期公式 C 值修正为 7.18（2026
# 大雪 = 12/7、窗口 12/6–12/8）。v1065 其余口径
# （三处修复/全部不跟随/双形态/时光机/便签/整幅
# 雪景/App 内不变/图标自动换回）全保留。
# v1067 / 2.5.8 大雪专版续修（只出测试包、不上线）：
#  · 双形态同显整套摘除（wei 看后定「去掉两个标
#    签显示」）：伴随视图/落位/窗口高加长/伴随宽
#    窗口下限全摘，呼吸灯恢复用户所选单一形态；
#    皮肤对呼吸灯的其余接管（限定色/流转停摆/
#    小签光晕强制开/细边不强制点亮）不变。
#  · 大雪整幅画（wei「整张设计」）：面板/信息卡/
#    通知行改 drawSnowScene 一幅完整雪夜景（天/
#    月/远山/近岭/雪原/松/动态落雪），代 v1065
#    渐变+定籽雪点+压纹拼贴；构图分工：整幅画只
#    作背景/卡面，小元素只落边框（drawSnowRim
#    雪冠/冰挂/角枝）与呼吸灯；药丸文首徽摘除。
#  · 皮肤优先于实时天气背景（wei 定版）：皮肤带
#    整幅景时 wxBgOn 挡下，信息卡面就是皮肤景本
#    身，v1065 叠层口径（CardBg overlay）整套摘除；
#    窗口过后天气背景原样回来。
#  · 药丸外皮（wei 收官口径）：PillSceneBg——不
#    规则雪夜外皮套在规整内胶囊外（padding 撑皮
#    厚、内容排布不动），松枝骑内胶囊边线、冠上
#    微幅飘雪；歌词流光退场按皮肤口径还原景底。
#  · 整幅景全动态：面板/信息卡（CardBg 节律）/
#    通知行（SceneBg 节律）/药丸皮（微幅）落雪
#    飘移，callback 守门、不在场停跑。
#  · 识别两面补皮（wei 点）：忙碌药丸（边缘/居中
#    两路）与识别结果浮卡（含失败黄便签）套
#    OuterSkinBg 边框雪皮，浮卡雪冠避顶部胶带。
#  · 普通通知行不重新设计（wei 边界）：v1065 的
#    行面整幅 SceneBg 撤掉、SceneBg 类整类摘除，
#    行面回原 rowBg，皮肤只到边框层（限定描边）；
#    时光机 recall 行同为边框层（透明底+规格边）。
#  · 透明度收尾（wei 点「都固定一下」）：逐面核
#    对后堵三处漏网——大小卡簇头行 alpha 改走规
#    格 rowAlphaPct+限定描边、信息卡缺口/票面跟
#    卡面走 cardAlphaPct、面板式识别结果卡走规格
#    panelAlpha；其余面 v1065 已走规格定值。
#  · 小签翻案（wei 点）：变形签 SignBg 整套撤下
#    （灯笼/满月/铃/圆灯造型全摘），小签保持原形，
#    节日待遇只剩签面居中压当节小元素（SignElemBg
#    包原签底）+ 限定色/光晕强制开（不变）。
# —— 以下为 v1065 原注：
# v1064 皮肤修复+口径收口（wei 截图与连点）：
#  · 信息卡天气背景开着也上皮肤（叠层 CardBg：罩
#    层+描边+印章，天气底保留）；大雪等场景皮信息
#    卡/通知行整幅雪景卡面（SceneBg/drawSceneFace）。
#  · 面板灯笼改挂盒内右上角（按断言后盒 LP 实测
#    落位）；呼吸灯：流转/放歌流转在皮肤期停摆走
#    限定纯色、伴随签窗口宽下限托底防裁。
#  · 总接管（wei「全部不跟随」）：皮肤期面板/各卡
#    alpha/圆角、呼吸灯色/光效全走 FestSkin 规格
#    值，用户设置只存不用、过期原样恢复。
#  · 节气面板整幅换当季景（大雪青灰蓝雪夜+松枝+
#    落雪定值，余节气按主色推景）；便签重设计
#    （规格染纸+压纹+描边，大雪冷白纸雾蓝双线边
#    精做）；时光机上皮肤（页头徽+recall 行描边；
#    页底即面板盒）；横屏条摘要气泡规格描边。
#  · App 本体摘出皮肤（lightCardBg 还原）；桌面
#    图标随节换装（activity-alias 38 别名 +
#    FestIconSync 对账，图标 ic_fest_<id> 自绘）。
#  · 在线下发本版不做（wei 撤下），规格保持内置。
# —— 以下为 v1064 原注（皮肤系统本体）：
# 节日/节气自动换肤系统（wei 点「开始做」，规格=
# festival-skin-preview.html 图鉴 + 宪法口径）：
#  · 新类 FestSkin：日期引擎（农历 ICU 换算/节气
#    寿星公式本地算/不联网；日期表=代码内数据表，
#    结构留在线更新口子）+ 13 节日独立规格 + 24 节
#    气一副模板 + 31 种元素全自绘矢量 + 面板水印/
#    动态背景 + 卡片印章/节气签 + 小签变形签。
#  · 九面落点：面板(PanelBg+角挂件)/药丸(底染色+
#    描边+文首徽，春节特例不变形——本版全节药丸都
#    不变形)/信息卡/音乐卡(描边+音符)/光幕卡(光色
#    一口)/便签(纸面罩染+角印)/普通通知(描边)/App
#    本体(设置卡底)/呼吸灯(限定色经 lightDotColor
#    Int 一口接管；细边只换色沿线不变形，小签变形)。
#  · 光效强制：窗口期小签光晕强制开（syncLightGlow
#    的 lightTabGlow 门加 FestSkin.activeNow 豁免；
#    细边在 slim 分支先行返回、永不被点亮），过期
#    回落用户原值。
#  · 临时调试切换器（wei 点名）：设置页「数据与关
#    于」卡尾行「节日皮肤（临时调试）」，键
#    festSkinOverride（默认 auto=跟随日期），走
#    FEATURE_TOGGLE 的 pos 通道（同 lightDotPos）。
#  · 皮肤本身全自动、无开关；内容区几何逐像素不
#    动（总纲）。管道沿 v1063（会议卡）不变。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
REPO_SRC=$HOME/workspace/flymebobo-next/src
SRC=/tmp/bb1095-src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1095-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 0. Build-time copy + self-use flip: copy src to
# /tmp and flip COLLECTION_ALL_UNLOCKED to true in
# the COPY only (wei self-use = all 37 skins
# unlocked). The repo source keeps the formal
# value false; both directions asserted.
rm -rf /tmp/bb1095-src && cp -r $REPO_SRC /tmp/bb1095-src
python3 - <<'PYEOF'
p = "/tmp/bb1095-src/com/chenan/flymebobo/FestSkin.java"
t = open(p, encoding="utf-8").read()
old = "public static final boolean COLLECTION_ALL_UNLOCKED = false;"
new = "public static final boolean COLLECTION_ALL_UNLOCKED = true;"
assert t.count(old) == 1, "COLLECTION_ALL_UNLOCKED=false not found exactly once in copy"
t = t.replace(old, new)
open(p, "w", encoding="utf-8").write(t)
print("build-time flip OK: COLLECTION_ALL_UNLOCKED=true in build copy")
PYEOF
grep -q "COLLECTION_ALL_UNLOCKED = false" $REPO_SRC/com/chenan/flymebobo/FestSkin.java \
  || { echo "ASSERT FAIL: repo source must keep COLLECTION_ALL_UNLOCKED=false"; exit 1; }

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1095-classes /tmp/bb1095-dex /tmp/bb1095-stubs /tmp/bb1095-driver-classes /tmp/bb1095-driver-dex && mkdir -p /tmp/bb1095-classes /tmp/bb1095-dex /tmp/bb1095-stubs /tmp/bb1095-driver-classes /tmp/bb1095-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1095-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1095-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1095-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1095-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1095-driver-classes && $JDK/bin/jar --create --file /tmp/bb1095-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1095-driver-dex /tmp/bb1095-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1095-classes && $JDK/bin/jar --create --file /tmp/bb1095-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1095-dex /tmp/bb1095-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1095-apktool && cp -r $APKTOOL_DIR /tmp/bb1095-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1095/' /tmp/bb1095-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1095-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1095-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1095-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1095-base.apk")
zo = zipfile.ZipFile("/tmp/bb1095-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1095-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1095-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1095-unsigned.apk /tmp/bb1095-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1095-signed.apk /tmp/bb1095-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1095-signed.apk
cp /tmp/bb1095-signed.apk "$OUT"
$BT/apksigner verify --print-certs "$OUT" | grep -q "926879cd3f0f1f75c5140fd40d7ab079e63ed1e3d431aa0321ad31f8691c5877" \
  || { echo "ASSERT FAIL: signer SHA-256 mismatch"; exit 1; }
echo "SIGNER SHA-256 OK: 926879cd...5877"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
