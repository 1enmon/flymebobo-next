# 字体判定区（shade）

- **职责**：采样一个面背后的真实像素，按所在带的明暗给面上的文字
  与矢量图标定色。只管这一件事。（v1120 起由「通知行」扩到全部
  悬浮面，见下方 v1120 登记。）
- **住**：SystemUI 进程（由面板/各面适配器在排版时机调用）。
- **配色口径（wei 2026-12-07 定版）**：字体只有纯黑白两色——暗带
  纯白 0xFFFFFFFF、亮带纯黑 0xFF000000，层级只靠字号/粗细；
  mapColor 是全模块唯一配色点。
- **行为基准**：判定公式/阈值/步进源自 v1111 的 NotifShade（真机
  验证版）逐条移植，至今一字未动；历版变的只是采样来源与配色
  表（v1111 实测语义注记见 FontShade.java 类内注记：bandDark
  左/上钳位极性、mapColor 角色表为死代码）。
- **对外公开入口**：`FontShade.compute(Params) -> List<Assignment>`；
  v1118 起另有带回执的 `FontShade.computeEx(Params) -> Result`
  （配色表 + 逐行判定 `RowVerdict`（L25/L75/判暗/是否实采）+ 采样
  来源 usedComposite），compute 保留为 computeEx 的薄包装；
  v1120 起另有单面入口 `computeUnit(UnitParams) -> Result`（配色
  表 + 图标配色表 + 恒一项 kind=2 的判定）与只判不收色的
  `judgeOwnBackground`，详见下方 v1120 登记。
  - 入参（面板备齐）：panelBox、rowsRoot、whiteMode、alphaPct、skinId、
    bgBitmap（v1117 起：面板已合成背景快照——行隐藏后整盒绘制的结果，
    是主采样源；缺失/尺寸不合时模块回落旧法单渲盒背景 Drawable）。
  - 出参：配色表（TextView → 目标色），由面板负责落色；失败返回 null。
  - 回执的拼行与广播中继归面板侧适配器（`FontShade relay …` 锚，
    经 NS 落 FileLog）：本区只出数据，仍不发广播、不碰日志。
- **v1117 采样修正**（判定公式/阈值/两遍时序未动）：采样源改面板已合成
  快照；bandDark 采样带改回行自身矩形（原 v1111 smali 左/上钳位极性反
  转、带恒从面板左上起算，面板上半浅色区会灌满每一行——v1116 深红景
  行字判反的根因）。
- **v1118 数组修复**（判定公式/阈值/步进/时序仍未动）：样本数组原定长
  1240，而步进整除截断使实际采样点数系统性超出（真机行带 1250–1450
  点），越界异常被 compute 兜底静默吞掉——本区在真机上自 v1116 起从
  未落过色（行字一直是 builder 的 lp 原色）。改按网格实算点数开数组，
  采样点与分位口径不变。离线复算（wei 截图当合成画面）：三行 L25/L75
  = 28/152、20/43、9/34（千分），全判暗带→白字。
- **v1119 调度与回执修复**（本区代码未动，改的是面板侧适配器）：
  真机定案——v1118 回执只在天气刷新重建时出现过，开面板路径零回执：
  shadeNotifRows 在 addView 的同一同步栈里执行、新盒未过首帧、
  `box.post()` 落进 View 的 RunQueue，盒在首帧前被丢弃则 runnable
  永不执行、`fontShadePending` 永卡（dismiss 不复位），此后每次调用
  死在 pending 静默守卫。修法：调度改走面板自有 handler（两遍时序
  立即 + 350ms 不变）+ 1500ms pending 看门狗（清卡并发
  `skip=pendingStuck`）；回执全覆盖——shadeNotifRows 每个出口都发
  一行 relay（`skip=noBox / noRows / notAdded / pending /
  pendingStuck / err`），applyFontShadeNow 任何出口必发结果行或
  fail 行；relay 行尾加 `tagged=<n>`（面板侧自数的容器内
  fb-notifrow 标行数）与模块的 `rows=` 交叉对账。
- **v1120 全面扩展登记**（wei 点单「扩到全部面」）：新增公开入口
  `FontShade.computeUnit(UnitParams) -> Result`（单面判定：空间
  视图 + 单位根 + 快照 + 采样式三值——SAMPLE_SNAPSHOT 快照带 /
  SAMPLE_OWN_BG 自身背景 / SAMPLE_OWN_OVER_SNAPSHOT 自身背景
  压快照带）与 `FontShade.judgeOwnBackground(View, whiteMode)`
  （只判不收色，给构建期定色、特效逐帧接管的面用——歌词流光
  字）。Result 新增 `iconAssignments`（ICON_TAG 标记的矢量图标
  ImageView → tint 色；位图图标永不打标永不碰）。collect 口径：
  带背景的 TextView 先对自己的底判定（背景按自身尺寸整幅采样，
  平均 alpha ≥ 200 才算数，半透底回落带判定）——标签 chip、便
  签 chip、种类字徽、带底按钮字全走这一路，不另设 chip 专用
  路。walk 认 NOTE_TAG（`fb-shadenote`，便签列工厂
  manualNoteColumn 统一打标）：便签单位对自身纸面判定，回执
  kind=1、relay 里记 n1/n2…。已接面（适配器在 BubbleWindow，
  每面独立 Throwable + 一行 surf 回执）：面板内 info（今日卡全
  卡含分页）/ music（音乐卡 + 三键 tint）/ bottom（计数条 + 时
  光机入口行）/ clearall / tmhead（时光机页头）/ menu（内嵌菜单
  + 横屏菜单页，OWN_OVER_SNAPSHOT 式）；行走查内 note（便签
  行）/ chip（自底）/ tm 行（buildLightInfoTmRow 补打行标）；
  面板外 pill（到达）/ pill.burst / pill.merged / pill.sub /
  pill.msg / pill.summary / pill.morning / pill.nudge /
  pill.lyric / pill.manual / busypill / floatcard（识别浮卡，
  OWN_BG 式）。**不纳入**：角标（红底白字数字，固定设计）、出
  口片图标（SegIconView 自绘状态语义色：在耳青绿/未戴灰是状
  态信号、非对比色，翻色会毁信号）、App 自身设置界面（非悬浮
  面，口径同前）。
- **歌词流光字口径（v1120 定）**：特效开时 paint shader 压过
  textColor、setTextColor 无效——走构建期判定：歌词药丸升起时
  pill.lyric 面判定落适配器缓存（fontShadeLyricDark），帧循环
  按判定选流光明暗侧（暗皮原式、亮皮整组 ×0.45 压暗）；特效
  关时字色由 pill.lyric 面判定直接落 setTextColor。两路判定
  同源（药丸自身皮采样）。
- **硬边界**：本包不引用 com.chenan.flymebobo 其他模块的任何类
  （只许 android.* / java.*）；不发不收广播；不读设置、不碰文件；
  调用方向只有调用方 → 本区，本区永不反向够调用方的视图树之
  外的东西。v1120 成品复核：shade 包单独编译的常量池只引用自
  家 7 个类，零跨区引用保持。
- **总闸**：本步未设用户开关（v1111 本无此开关，保持行为基准）。
  本区的「关」等价态 = 模块失败，已由面板侧 Throwable 兜底吸收
  （模块全死、面板无感）。正式总闸键随设置区归户步登记（拟
  `shade.*` 前缀），届时面板在调用前读闸即可，本区代码不用动。
- **名下设置键**：无（黑白模式/透明度/皮肤 id 都是别区的值，经入参递入）。
- **v1122 声明制收口（适配器侧，本区代码一字未动）**：wei 定版
  「皮在场字色只认皮声明」后，声明制与本区采样在普通行/药丸上
  双头管辖——面板侧适配器（BubbleWindow）加两道门：皮在场时
  行走查（applyFontShadeNow）与药丸面（shadePillNow，含
  busypill）不调用本区落色，回执记 `skip=skinDecl`；歌词流光判
  定缓存（fontShadeLyricDark）皮下由适配器按声明定死亮侧。本
  区判定公式/阈值/配色表未动，无皮路径逐字不变；本区仍不读
  FestSkin——皮在场与否由适配器判断，符合「入参递入」边界。
- **v1123 补门（适配器侧）**：shadePanelSurfaces 对信息卡/原音乐
  卡两面（带底、字色与模式成对）在皮在场时整面跳过采样落色，
  回执记 `skip=skinSelfBg`；无皮照旧 v1120 采样路。
- **v1124 判据扩展（适配器侧，本区代码仍一字未动）**：通用皮肤
  六款回归后，上述三道门的「皮在场」判据由 FestSkin.current()
  扩为 effective()（节日皮 ?? 选中通用皮）——通用皮在场时行/
  药丸同走 `skip=skinDecl`、信息卡/音乐卡同走 `skip=skinSelfBg`；
  歌词流光判定缓存改按皮 lightSide 定侧（节日皮与深景通用皮恒
  亮侧、与 v1122 逐值一致；浅景通用三款定暗侧）。
