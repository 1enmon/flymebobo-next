# v874: 一件事——光幕音乐卡「词」打不开歌词的根
# 因修复（wei：「怎么打不开歌词」）。只动
# BubbleWindow。查清的链：光幕「词」（v865）只翻
# 持久化显隐标志 lightMusicScreenLyric，歌词行显
# 隐门是 lightMusicLyric 非空；而当前行靠 NS 歌
# 词级联（ACTION_LYRIC）喂，级联只在 NS 歌词监
# 听被武装（ACTION_LYRIC_LISTEN）时跑——此前唯
# 一武装入口是现行卡的「词」（歌词跟随
# onLightLyricToggle）。光幕卡顶掉现行卡后没人
# 武装，lightMusicLyric 恒空、门永不过：点「词」
# 只有键面辉光翻面、行永不出现（且标志默认开，
# 首点反而关掉）。修：① 点「词」开即
# sendLightLyricListen(true, key) 武装数据通道
# （不置 lightLyricFollow，边缘歌词药丸不跟着
# 闪，两件事仍分开）；关时仅在跟随没开时撤监听。
# ② lightMusicIn 重武装条件扩到「光幕形态且
# 『词』开」，切歌/换 key 后行不断流。③ 行还没
# 到时先挂占位「歌词加载中…」亮行
# （lightScreenLyricPending），点下去立刻有反
# 应；新行到达（updateMusicLyric）撤占位并按光
# 幕开关收口显隐（原无条件 VISIBLE 作废，关着
# 时新行不能把行顶出来）；建卡/tick 显隐统一走
# refreshScreenLyricRow。④ 点按日志定版
# 「Music screen lyric on/off」。现行卡、歌词跟
# 随、药丸闪现一字未动。未 commit/push（wei 先
# 测）。versionCode 874。
# （以下为 v873 头注，存档）
# v873: 三件事——
# ① 弹出通知跟随呼吸灯（wei 定，开关 pillFollowDot
# 默认开，呼吸灯与面板卡，紧挨位置滑杆组）+ 弹出
# 通知位置滑杆（键 lightPillY，药丸顶边 6%–94%，
# 千分刻度，同横屏滑杆口径；跟随开时置灰）。查清
# 的现行结构：药丸（lightPill）与呼吸灯同住一个窗
# 口（lightDotRoot），药丸列在 body 里对呼吸灯竖
# 向居中、窗口顶按呼吸灯比例（lightDotY /
# lightDotYLand）落位——「跟随」本是原生状态，所
# 以跟随开 = 零改动（拖动/滑杆改位药丸天然同步移
# 动）；跟随关时在 applyLightDotPos（所有药丸亮起
# 的唯一收口：到达/摘要/心语/主动提醒/早报/歌词/
# 消息提醒/副药丸全走它）里给药丸列算独立锚：
# 目标顶（屏高 × lightPillYFrac）与自然顶的差
# delta → 列平移 delta、窗口按 |delta| 纵向长高
# （药丸在上方时窗口顶上移、body 反向平移保呼吸
# 灯原地）。左右恒跟呼吸灯同边（同窗同 gravity，
# 开关只管上下）。对账日志 Light pill anchor
# follow=<bool> stripY=<n> pillY=<n>（签名去重）。
# ② AI 卡整卡置灰（wei：「ai开关不开其他全部灰
# 色」）：refreshAiLinkage 改为 alpha 0.45 + 整棵
# 禁交互（同音乐卡口径，v600 不压透明度作废）；
# 此前没登记联动的全部补进 lightAiSubViews：通
# 道节题/分段/状态框/测试钮、byokViews 全员（Key
# /邀请/地址/三模型框/三选钮/测试/保存）、查看记
# 忆本入口、手动识别节题、AI 说明、形象整段（节
# 题/头像名行/三钮/说明）；手动识别快速行置灰补
# alpha（refreshManualLinkage）。纯设置 UI，不动
# AI 管线。
# ③ 滚动条那件按 wei 纠正作废（「上下滑动条」实
# 为弹出通知位置滑杆，已在 ① 里）——本版没有面
# 板滚动条改动。
# 动 FeatureFlags / SettingsStore / XposedEntry /
# BubbleWindow / MainActivity。未 commit/push
# （wei 先测）。
# versionCode 873。
# （以下为 v872 头注，存档）
# v872: 一件纠正——光幕音乐卡电源键的点按热区恢复
# 38dp。v871 把键面从 38dp 缩到 32dp，wei 补定
# 「点击范围不变」：只缩可见字形、不缩热区。本版
# buildLightMusicScreenCard 里电源键 buildLight-
# MusicBtn(POWER, 0, dp(38))，glyphScale 0.8 不
# 动（可见字形仍约 17dp）；v871 其余两件（删媒体
# 管线钩、「隐藏通知栏音乐卡」走 NS 自撤通知路）
# 一字未动。只动 BubbleWindow。未 commit/push
# （wei 先测）。
# versionCode 872。
# （以下为 v871 头注，存档）
# v871: 三件事——
# ① v870 的媒体管线钩整段删除（wei：「勾错了」+
# 真机日志 ShadeMedia: no candidate class found
# 实锤）：钩的是 QS 媒体轮播那层、四个 AOSP 候选
# 类在本机 Flyme 全不存在。NotifCollectionHook 只
# 留一段 v871 说明注释，installMediaCardHook /
# mediaDataPackage / mediaHookDone 与 install()
# 里的调用全清。
# ② 「隐藏状态栏音乐卡」改名「隐藏通知栏音乐卡」
# （键 hideShadeMusic 不变、默认关、位置不变），
# 实现改走通知路。先查清的现行流：Flyme 音乐
# （com.meizu.media.music）的播放通知根本不经
# NotifCollection.onNotificationPosted（钩子侧
# HookPosted 对音乐包零记录、v226 注释早有「the
# hook never sees Flyme」）——所以 v564 的集合藏
# 匿对它永远不触发；它的通知栏行能留着，是因为
# NS 主裁决对音乐恒免撤（KeepDecision.
# origCancelled 对 isMusic 恒 false）。面板音乐
# 卡的数据全程走 NS 广播 + 媒体会话（令牌在
# onPosted 里先摘、MediaController 回调推歌词/
# 进度），与通知栏行无关。v871 在 NS 的
# onNotificationPosted 里、广播发出后补一段：
# hideShadeMusic 开 + 总开关开 + 是音乐 → 走
# 既有 cancelNotif 自撤这条通知（只撤栏里行、
# 不撤会话）；当前会话那条记自撤记号
# （shadeHiddenMusicKeys）+ 置 musicShadeHidden，
# onNotificationRemoved 靠记号认自撤（不发
# MUSIC_GONE、不拆会话）；真结束（停播后 App
# 再撤通知时那条早已不在、没有移除回调）改由
# MediaController.Callback.onSessionDestroyed
# 兜底：musicShadeHidden 在册时按移除同口径发
# MUSIC_GONE + 拆会话。开关关 = 一切原样；开着
# 时对「保留原通知」也照样藏（音乐专属口径，
# 设置页说明已写明）。锁屏说明：NS 自撤是整条
# 通知撤除，锁屏上的同一张音乐卡会跟着一起不
# 显示（与普通通知被收纳时同理）——本开关射程
# 名义是通知栏，锁屏同源同灭，需 wei 知晓。
# ③ 面板光幕音乐卡的电源键缩小（wei：「面板那边
# 音乐卡的关机按钮小一点」）：键面 38dp → 32dp
# （点按热区），LightMusicBtn 加 glyphScale、
# 电源键设 0.8，可见字形约 17dp；位置（右上
# 角）与行为（关机 = 暂停 + CRT）不变，其它键
# 未动。未 commit/push（wei 先测）。
# versionCode 871。
# （以下为 v870 头注，存档）
# v870: 一件事——新开关「隐藏状态栏音乐卡」
# hideShadeMusic（默认关，面板卡片 › 音乐卡片区，
# 随音乐总开关置灰，青绿）。wei：「能不能隐藏状态
# 栏的音乐卡」→ 指明是「媒体那个」（会话驱动的系
# 统媒体播放卡，不是音乐 App 的普通通知）。改动：
# FeatureFlags 加字段/set/load（默认 false）；
# MainActivity 加 Feature 条目 + 子开关排 + 青绿
# 名单 + 搜索登记；NotifCollectionHook 加
# installMediaCardHook——钩 MediaDataManager
# .onNotificationAdded（音乐通知在媒体数据产出前
# 拦，isMusic 同 v564 口径）与 MediaDataFilter /
# MediaCarouselController 的 onMediaDataLoaded
# （管线产出的媒体条目在转发/建卡处拦，包名可辨
# 且非内置视频 App 才拦），类名 A14/A13 两套包名
# 挨个试、挂上哪个日志留痕（ShadeMedia:）。开关
# 现读镜像判定；数据被拦 = 轮播无卡可建、整张不
# 见。面板音乐卡数据路独立、不受影响；开关关 =
# 全部原样。未 commit/push（wei 先测）。
# versionCode 870。
# （以下为 v869 头注，存档）
# v869: 一件事——呼吸灯角标改小圆点（wei：「角标换成
# 小圆点，不要数字了」+「小一点」）。lightBadge 从带
# 数字的红色胶囊 TextView 改成纯 View + OVAL 红填充，
# 直径约 5dp，不再渲染任何文字（updateLightBadge 删
# setText，栈数 n 只判显隐）。位置恒定贴呼吸灯外侧上
# 角（positionLightBadge，v632）、显隐口径（只在收起
# 态、栈非空时出现，任一药丸展开即隐）全不变；面板里
# 「收纳 N 条」文字计数是另一路、未动。只动
# BubbleWindow。未 commit/push（wei 先测）。
# versionCode 869。
# （以下为 v868 头注，存档）
#!/bin/bash
# v868: 三件事，都只动 BubbleWindow——
# ① 行数预算（wei：「这个卡一张就算2行」+
# 「下面普通通知出现要减去」）：普通通知可视行
# 数 = 设定行数（lightRowsBase：分页口径 5 / 今
# 日卡关走滑杆）− 2·音乐卡在场 − 2·便签张数，
# 扣到 0 为止（0 = 视口高落 0、一行不露，行本
# 体还在）。lightRowsCap 重构为实扣口径并打预
# 算账（Light rows budget set= music= notes=
# pageCards= notifCap=，签名去重）；capLight-
# ScrollHeight 时光机模式不入账、走 base。
# ② 分页页也入账（wei：「包括行程卡那些」）：
# 当前停留页在屏的每张卡再各扣 2 行——独占页
# （票/独立码）与长文页（早报/回顾/周总结）1
# 张、下载页首块行权 2 一屏 1 张、行程页列表
# 一屏最多 2 条（pagerPageCardCount 与入页过
# 滤/行权口径对齐）；buildLightTodayZone 落每
# 页卡数表，翻页 goTo 更新当前页值并
# applyLightScrollCap 重套列表高。今日卡是固
# 定卡头、不入账。
# ③ 音乐卡关机撤销提示移除（wei：「音乐卡关
# 闭的那个提示，撤销吧」）：v865 的 5 秒撤销浮
# 条（showMusicUndoBar/hideMusicUndoBar/字段/
# 定时 Runnable/四处调用）整套删除——左滑/电
# 源键关机只剩暂停 + CRT 动画 + 卡缺席，
# crtOff 到播放恢复/切歌/音乐消失才清的生命
# 周期原样。未 commit/push（wei 先测）。
# versionCode 868。
# （以下为 v867 头注，存档）
# v867: 一件事——面板纵向顺序提级（wei：「这两种
# 卡片往上提一级」）。rebuildLightPanelRows 里
# 「全部清除」行（buildLightClearAllRow）从今日卡
# 正下方挪到音乐卡与便签区之后：新顺序 = 今日卡
# （含分页）→ 音乐卡 → 便签区（新到旧）→「全部
# 清除」行 → 其余卡/普通通知 → 底部计数行。门槛
# 不变（完整形态 countsStripBuilt 且栈非空才挂）；
# 行本体、左段「收纳 N 条」= lightStack.size()
# 计数、lightClearAll(true) 豁免便签/音乐（v864）
# 全不变，只动渲染位置。只动 BubbleWindow。未
# commit/push（wei 先测）。
# versionCode 867。
# （以下为 v866 头注，存档）
# v866: 两件小改，都只动 BubbleWindow——① 光幕
# 音乐卡控制行「词」挪到最右边（wei 真机定）：
# 顺序 = 收藏（最左）/ 上一首 / 播放暂停 / 下一
# 首 / 词（最右），v865 的词紧跟收藏作废；只动
# 光幕形态 buildLightMusicScreenCard，现行卡未
# 碰。② 收藏点亮不用红（wei：「收藏点亮不要
# 红」）：LightMusicBtn 的 FAV 实心色在光幕口径
# （glyphTintOverride != 0）下改填本卡墨色——深
# 色面板青白、白色模式深青 #065A4E，辉光层本就
# 按光色走，状态靠实心/空心区分、不靠变色；非
# 光幕（现行卡）仍走原粉 rgb(255,64,129)，口径
# 未动。未 commit/push（wei 先测）。
# versionCode 866。
# （以下为 v865 头注，存档）
# v865: 预览定版三件套上线（wei「完美/上线吧」）——
# ① 音乐卡光幕（预览 yin-le-qia-chang-pian-ji-yu-lan
# 定版）：新开关「音乐卡光幕」lightMusicScreen（面板
# 卡片 › 音乐卡片区，默认开）。开：音乐卡无底座、无
# 背景板，封面带霓虹光环缓转（播 14s/圈、环 22s/圈
# 反向）、歌名/歌手/歌词光字（setShadowLayer 辉光）、
# 进度 HUD 光轨（一线一光点）、按钮无外框光字形
# （LightMusicBtn 加 holo 口径：字形光色 + saveLayer
# SRC_IN 模糊辉光层），顺序 = 收藏/词/上一首/播放/
# 下一首 + 右上角电源键（新 POWER 字形）。配色两
# 套：深色面板青白辉光、白色模式深青 #065A4E。收
# 藏沿用会话 favorite 通道 + 本地状态按歌目身份
# （歌名|歌手）存 lightMusicFavLocal；「词」只管光
# 幕卡歌词行显隐，持久化键 lightMusicScreenLyric
# （广播 ACTION_SET_MUSIC_SCREEN_LYRIC → NS 落盘，
# 同 SET_LIGHT_DOT_POS 通道）。关：现行卡一字未动。
# ② 关法（预览 bian-qian-yu-yin-le-qia-dan-du-guan-
# bi-she-ji 定版）：音乐卡两形态都长左滑——左滑/
# 电源键 = 先暂停（NS handleMusicControl 新增
# pause 命令，只停不切）再跑 CRT 关机动画 620ms
# 三段（纵压成亮线 → 横收成亮点 → 闪灭；scale +
# ColorMatrix 去饱和/增亮逐帧驱动），crtOff 拦重
# 建，播放恢复/切歌/会话切歌自动回来；关后挂面
# 板根 5 秒撤销浮条（只恢复卡、音乐保持暂停）。
# 便签右上角加手绘红叉——wei 补定「要手画那种」：
# NoteHandX 现画两笔带状路径（贝塞尔采样、宽度两
# 头收锋、两笔不对称、#D92D20、-7°），非字体字
# 形；点叉/左滑 = 撕掉离场 480ms（60ms 回顿 +
# 420ms 加速扯出带旋转/缩 0.92/淡出），不进时光
# 机（时光机里的便签行撕掉 = 真删）。悬浮便签原
# 文字按钮不动。未 commit/push（wei 先测）。
# versionCode 865。
# （以下为 v864 头注，存档）
# v864: 一件事——面板「全部清除」不带走便签和音乐卡（wei 定）。
# lightClearAll 拆两口径：面板两个入口（卡下独立行 buildLight-
# ClearAllRow + 收纳标题行回落）改调 lightClearAll(true)——栈里
# 便签条目（manualNote != 0）不进时光机、不出栈，按原相对序留
# 栈，清除后重建继续在音乐卡下方固定区渲染；音乐卡走
# lightMusicData 独立状态、本就不进栈，全程不碰、照旧渲染。
# 「今日已处理」只记实际清掉的条数（留下的便签不计）；「收纳
# N 条」仍是 lightStack.size()，便签留栈照旧计入（音乐卡从不
# 计入栈数，口径不变）。总开关关（onNotifMasterDisabled）仍调
# 无参 lightClearAll() 全清口径（v840 不变，便签进时光机可找
# 回）。便签自身手势删除、音乐自身生命周期未动。只动
# BubbleWindow。未 commit/push（wei 先测）。versionCode 864。
# （以下为 v863 头注，存档）
# v863: 手动识别请求级结算（迟到回复永不弹）+ 自用版 Kai 形象种子（seedKaiPersona847 / assets/kai_persona.png / personaKaiSeeded847，正式版提交前须剥离）。
# （以下为 v862 头注，存档）
# v862: 一件事——便签和音乐卡一样（wei 拍板）。
# 识别便签退出普通通知行列，改 standalone 卡片
# 固定区：rebuildLightPanelRows 在音乐卡 addView
# 之后按 postTime 从新到旧逐张挂 buildLight-
# NoteRow（音乐卡不在时占音乐卡的位置、贴「全
# 部清除」行之下）；普通行循环跳过 manualNote
# 条目，便签不再混进滚动列表、也不再占
# lightRowsCap 可视行数的账。便签本体（倾角/
# 左下折角/手写体/落款/手势/translationZ 8dp）
# 原样；盒层 lightPanelBox 补 clipChildren/
# clipToPadding=false，保住 v860 的出边压行效
# 果（新父级不裁）。分页器页表（collectPager-
# Pages）本就不含便签、未动；时光机模式照旧走
# buildLightRow 分流、未动。未 commit/push
# （wei 先测）。versionCode 862。
# （以下为 v861 头注，存档）
# v861: 一件事——今日卡共享槽标记（SlotLeadSpan）
# 回到首行旁、文字继续环绕。wei 看 v860 截
# 图后选项拍板：「图标回到第一行旁，文字继
# 续环绕」——v855/v857 的整块居中把画出的标
# 记压到第二行字形上（环绕流式下标记只占首
# 行行内空间，与整块居中天生冲突），整块居
# 中分支撤销；v859 的旧版 Layout 临时重排
# StaticLayout + 定型补刷（OnLayoutChange-
# Listener/post invalidate）一并撤掉。draw
# 只用回调参数：y 即首行基线（与正在画的
# Layout 恒一致），标记对首行字形居中（中
# 心 = 基线 + (ascent+descent)/2），不分行
# 数、不读宿主 Layout 算位置；attach 只留给
# 探针读行数，探针缩为「Slot lead lines=
# firstCenter= markerH=」（指纹去重）。环绕
# 流式（首行在标记右侧、后续行满宽回左缘）、
# 标记尺寸、三态规则与 v860 其余内容（便签
# 卷角/压行/手写体/文字按钮）原样。未
# commit/push（wei 先测）。versionCode 861。
# （以下为 v860 头注，存档）
# v860: 两件事，都只动 BubbleWindow——① 便签
# 左下角改卷起折角（wei 看 v858 截图：「被
# 切了」+「你改成弯曲折上来那种」）。纸面
# 背景换自绘 NotePaperDrawable（manual-
# NoteColumn 一处换，悬浮+面板行共用）：
# 纸面路径在左下角沿对角折线收口（折腿
# 30dp），掀走的角不着色透出底面成三角缺
# 口；折回的三角是纸背——折线→尖端深→浅
# 暖黄渐变 + 细边，本体前先垫一层朝右上
# 偏的模糊柔影；其余三边 6dp 圆角、上下
# 渐变不变，悬浮 elevation 轮廓按纸面路
# 径走（API29+，兜底圆角矩形）。② 便签
# 行压住后续行：v858 只放开行 root/frame
# 两层 clip，行容器/滚动层还在裁、后续行
# 按序画上来盖角——rebuildLightPanelRows
# 两处（普通+时光机）的 rows 与 ScrollView
# 各补 clipChildren/clipToPadding=false，
# 便签行 root 再加 translationZ 8dp 抬 Z
# （不用 bringToFront、轮廓置空防矩形行
# 影）。无布局/高度改动，手势/滚动/后续行
# 渲染不变。未 commit/push（wei 先测）。
# versionCode 860。
# （以下为 v859 头注，存档）
# v859: 一件事——今日卡共享槽标记（摘要框
# 槽头）多行仍「没对齐啊」的定型时机修复。
# wei 验 v858：两行摘要时标记仍贴首行中心
# （15:35 截图）。v857 字形居中公式没错，
# 错在时机：面板打开/测量途中 span 首画时
# 宿主 Layout 可能还没按最终宽定型（旧宽
# 下的一行版），单行回落被用掉、事后没人
# 喊重绘。修法（只动 BubbleWindow）：①
# 建槽处给槽 TextView 挂 OnLayoutChange-
# Listener，宽/高定型后 post 一次
# invalidate 按定型 Layout 重画，建好时
# 也 post 一次兜底；② SlotLeadSpan.draw
# 查 Layout 宽度与宿主当前可用宽（宽减
# compoundPadding），不符即旧版——临时按
# 当前宽现排 StaticLayout 顶上算行数/块
# 界（本帧即对，真 Layout 已换行就走多行
# 字形公式），并按（文本+宽）指纹去重排
# 一次 postInvalidate 等定型后复核；③ 探
# 针「Slot lead lines= blockTop= blockBot=
# markerH=」按内容指纹去重打（不逐帧），
# 供 log 验。环绕流式、标记尺寸、三态规
# 则、单行观感不变，其余 v858 内容原样。
# 未 commit/push（wei 先测）。
# versionCode 859。
# （以下为 v858 头注，存档）
# v858: 一件事——面板便签行也斜着。wei：
# 「也要斜着」+「出边也没事」——
# buildLightNoteRow 的纸面 note 加
# setRotation(-1.3f)（与悬浮便签同角，
# v851 面板不倾斜的定版被推翻）；不做
# 防裁边距，只把 root/frame 两层
# clipChildren/clipToPadding 放开让倾
# 角微微出边；手势仍挂未旋转的 root，
# 点按/滑动/长按不变。悬浮便签未动，
# v857 其余内容原样。未 commit/push
# （wei 先测）。versionCode 858。
# （以下为 v857 头注，存档）
# v857: 三件事——① 今日卡共享槽标记
# （SlotLeadSpan）多行居中改对可见字形。
# v855 对 Layout 行框（首行顶→末行底）
# 居中，但槽行行距 1.45、行框带行间空
# 白，末行字形下方那截空白把中心拽低，
# wei 验后说「下滑了」。v857 多行分支
# 改为：块顶 = 首行基线 + ascent、块底
# = 末行基线 + descent（基线取自
# Layout、伸量取自文本画笔字体系数），
# 对字形本身居中；单行分支仍走首行行
# 框公式、像素级不变。环绕流式、标记
# 尺寸、三态规则不动。② wei：「下面的
# 按钮也换成文字版」——悬浮便签按钮去
# 胶囊底改纯文字：主按钮墨字加粗+下划
# 线、次按钮墨字 70%，标签/顺序/行为/
# 位置不变。③ wei：「便签都换成手写字
# 体」——站酷快乐体（ZCOOL KuaiLe，免
# 费商用）子集 assets/note_hand.ttf
# （GB2312+ASCII+常用标点；原字体本身
# 即 GB2312 级覆盖，子集 1,441,380 B、
# 仅比原 1,514,968 B 小 74 KB），便签
# 全部文字（标题/chip/正文/垫话/落款时
# 间/按钮，悬浮+面板行）经 noteHand-
# Typeface() 套用（createPackageContext
# 同 aiSlotIcon 路，静态缓存，读不到静
# 默回落原字体；加粗处传 BOLD 保强调）。
# 未 commit/push（wei 先测）。
# versionCode 857。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v874-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb874-classes /tmp/bb874-dex /tmp/bb874-stubs && mkdir -p /tmp/bb874-classes /tmp/bb874-dex /tmp/bb874-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb874-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb874-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb874-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb874-classes && $JDK/bin/jar --create --file /tmp/bb874-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb874-dex /tmp/bb874-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb874-apktool && cp -r $APKTOOL_DIR /tmp/bb874-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 874/' /tmp/bb874-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb874-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb874-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb874-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb874-base.apk")
zo = zipfile.ZipFile("/tmp/bb874-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb874-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb874-unsigned.apk /tmp/bb874-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb874-signed.apk /tmp/bb874-aligned.apk
$BT/apksigner verify --verbose /tmp/bb874-signed.apk
cp /tmp/bb874-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


