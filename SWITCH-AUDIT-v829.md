# flymebobo 开关全量审计（v829 树）

审计缘起：「保留原通知」假开关事件——开关值在 SystemUI 更新了，却没送达真正执行撤除的
NotificationService（NS）进程（NS 内存里的 FeatureFlags 静态冻结，FEATURE_TOGGLE 广播
接收器在 NS 侧实际不送达），外加第二道门（v370 锁屏可见性改写）压根不看这个开关。
wei 令「检查全部代码」，本报告把每个开关按同一解剖口径过一遍。

审计方法：静态代码审计。开关清单取自 FeatureFlags.java 全部字段 + MainActivity
FEATURES 数组与各 buildSubSwitch 行 + SettingsStore 镜像键，逐个追
「UI 拨动 → 落盘 → 镜像文件 → 实时送达 → 各进程消费点 → 读的是现读值 / 实时静态 /
载入一次的静态」。未改任何代码、未打包。

图例：落盘 = MainActivity 拨动时 commit 进 flymebobo_features；
镜像 = SettingsStore.saveAll 是否把该键写进 /sdcard/flymebobo/flymebobo_settings.txt；
SystemUI 读取 / NS 读取 = 该进程消费点的取值方式。

---

## 0. 头条专题：`notif` 通知气泡总开关（wei 2026-11-30 16:35 点名）

现象（wei 截图）：总开关已关，轻气泡面板照样能开、摘要照样出现。

### 0.1 显示侧入口——是好的

BubbleWindow.onNotification 的轻气泡分支（SystemUI 进程，静态由 SystemUI 侧广播实时更新）：

| 入口 | 查 notif 的位置 | 关时行为 |
|---|---|---|
| 普通通知收纳 | BubbleWindow.java:21636 `if (!FeatureFlags.notif) { logIntakeDecision(data,false); return;}` | 不收纳 ✅ |
| 音乐（音乐卡开） | BubbleWindow.java:21597 `FeatureFlags.notif && FeatureFlags.music` 才 lightMusicIn | 不进卡 ✅ |
| 音乐（音乐卡关） | BubbleWindow.java:21606 `if (!FeatureFlags.notif) return;` | 丢弃 ✅ |
| 下载 | BubbleWindow.java:21618 `FeatureFlags.notif && FeatureFlags.dl` 才 lightDownloadIn | 不进卡 ✅ |
| 经典胶囊 | BubbleWindow.java:21703 `if (!FeatureFlags.notif) return;` | 不弹 ✅ |

Hook 路径（NotifCollectionHook.onPosted）与 NS 广播路径（ACTION_NOTIFY →
XposedEntry → BubbleWindow.onNotification）**汇流到同一个 onNotification**，
两个入口的普通/音乐/下载分支都过上面这张表。所以「关了还收新通知」在显示侧不成立。

### 0.2 关掉的那一刻——只收浮层，存量一概不清

XposedEntry 对 notif 翻关的唯一动作（XposedEntry.java:1240-1246）：

```java
if ("notif".equals(fkey) &&!fenabled) bw.onNotifMasterDisabled();
```

`onNotifMasterDisabled()`（BubbleWindow.java:19635-19638）只调 `closeOverlays()`
——收掉长按菜单和正开着的面板。**不清收纳栈、不清今日卡、不清已存的摘要行
（today_line.txt 落盘）、不收呼吸灯**。于是关掉后：

- 已收纳的栈还在 → 呼吸灯照旧呼吸（栈非空）；
- 面板照样能呼出（呼出路径 showLightPanel / 滑动带 / 点药丸都不查 notif），
里面就是关开关之前收的那一栈 + 今日卡 + 摘要行 —— **这正是 wei 截图里的画面**；
- 摘要闪的门是 aiEnabled/aiSummaryShow，不是 notif；今日心语的生成
（MorningReceiver 定时链）**全程不查 notif**（MorningReceiver.java 内
`"notif"`/FeatureFlags.notif 零命中）——关着总开关，心语照样生成、照样进今日卡共享槽。

判定：这一段不是「开关失效」，是「关开关不清存量」——但用户视角与失效无异。

### 0.3 NS 侧——总开关在 NS 是冻结的（与 keepOriginal 同病，未修）

NS 的 intake 全程不以 notif 为总闸，且关键裁决读的是 NS 内存静态：

1. **流水照记**：NotificationService.java:7610 `recordNotif(...)`（昨日回顾/流水的
数据源）在 onNotificationPosted 主干上无门执行，总开关关着照样记。
2. **广播照发**：ACTION_NOTIFY 广播在 NotificationService.java:7779
`sendBroadcast(intent3)` **无条件发送**——notif 只出现在 origCancelled /
origReplay 两个公式里（NS:7698、NS:7708），不是发送闸。歌词广播
ACTION_LYRIC（NS:7626、7652 等）同样无 notif 门。
（显示无害：SystemUI 侧 onNotification 会按自己的 notif 拦下；但 NS 的
处理链——分组记录、流水、OrigSound 解析——关着总开关全量空转。）
3. **撤除裁决读冻结静态**：`origCancelled =!z6 &&!z13 && FeatureFlags.notif
&&!z14 &&!keepOrigShade`（NS:7697-7698）。这里的 FeatureFlags.notif 是
NS 进程的内存静态：只在 onListenerConnected 时 load 一次（NS:3046），
之后只靠 FEATURE_TOGGLE 接收器更新——而该接收器在 NS 侧实际不送达
（见 §1.3）。**若 NS 连接时 notif=true（默认/常态），用户关掉总开关后，
NS 仍按 true 算 origCancelled，继续 cancelNotif 撤原通知**——总开关关了，
原通知照样被撤，与 keepOriginal 事件同一病灶，只是这个键还没做现读修复。
经典分支的 13 处撤除裁决同读这个静态（NS:7434、7466、7479、7491、7503、
7515、7527、7539、7551、7563、7575、7587、7599，均为
`z6 || z10 ||!FeatureFlags.notif` 形态）。
4. 坐实方法（设备日志）：关掉 notif 后发一条普通通知，导出日志里若仍出现
该通知的 `CancelDiag... stillActive=false`（SystemUI 侧可见），即 NS 仍在
撤 = 静态冻结实锤；SystemUI 侧正常形态应是 `Intake light=true collected=false`。

### 0.4 音乐原通知被 Hook 藏匿的路径漏查总开关（详见 §4 第 2 条）

NotifCollectionHook.java:127-147 的轻气泡音乐藏匿（不 proceed → 不进系统集合）
只查 `lightMode &&!keepOriginal`，**不查 notif、不查 music、不查
lightMusicCard**。总开关关着时：音乐通知被藏出通知栏，面板又不收
（§0.1 入口 return）——两头不到，用户视角就是「音乐通知凭空消失」。

### 0.5 notif 专题结论

- 显示入口：正常（两条投递路径汇流后统一查 notif）。
- 关开关不清存量：面板/摘要/呼吸灯照旧 —— wei 截图现象的主因，属行为缺失。
- NS 撤除裁决：**已失效**（冻结静态，同 keepOriginal 病，未修）。
- 音乐藏匿路径：**漏查总开关**（门缺失）。

---

## 1. 送达通道总览（全开关共用解剖）

### 1.1 写入侧——全开关统一且健康

MainActivity 通用拨动路径（MainActivity.java:9052-9066）：

```
prefs.edit().putBoolean(f.key, now).commit(); // 落盘 flymebobo_features
SettingsStore.saveAll(MainActivity.this); // 写镜像文件
sendBroadcast(FEATURE_TOGGLE, key, enabled); // 实时广播
```

setFeatureFlag（MainActivity.java:1569-1577）与各字符串键的专用 setter
（5181/5197/5325/5470/5505/5698/5946 等）同路。**没有任何 Feature 开关缺落盘或缺广播。**

镜像文件：SettingsStore.buildContent（SettingsStore.java:214-237）把
flymebobo_features 的**全部条目**泛写成 `f.<key>=<value>`（仅排除计数器
musicLed_taps；keepOriginal 自 v827 起另有显式保底行，SettingsStore.java:249-256）。
结论：**凡是存进 flymebobo_features 的键，都在镜像文件里**——落盘/镜像两列全表统一为 ✅，
下文表格不再逐行重复，只标注例外。

### 1.2 SystemUI 进程——广播通道是活的

XposedEntry 在 SystemUI 注册 FEATURE_TOGGLE 接收器（XposedEntry.java:652、
1005），收到即 `FeatureFlags.set(key, enabled)` 更新静态，并对约 20 个键做即时
副作用分发（刷新呼吸灯、清栈、换挡、收菜单等，XposedEntry.java:1013-1330）。
字符串键走 extras 通道（pos/yfrac/len/style/color/show/words/minutes）逐个有
分发分支。SystemUI 启动时 FeatureFlags.load（XposedEntry.java:2149）文件优先
读镜像（FeatureFlags.java:947-955 fileOrPrefsBool/fileOrPrefsString），读不到
再读 prefs。**SystemUI 侧所有 FeatureFlags 静态 = 实时值，本审计中记为「静态·实时」。**

### 1.3 NS 进程——广播通道实际不送达（本病的根）

NS 在 onListenerConnected 里（NotificationService.java:3026 起）：

- L3046 `FeatureFlags.load(this)`：连接时读一次（文件优先，值是当时的真值）；
- L3048-3065：反射 `registerReceiver(receiver, filter, 2)` 注册 FEATURE_TOGGLE
接收器；失败落 L3067-3087 的无 flag 注册兜底——在 targetSdk 34 上无 flag 注册
非系统广播会抛 SecurityException，被 th4 静默吞掉，即**两个分支都可能没注册上，
且全程无一行失败日志**。

行为实锤（v827 修 keepOriginal 时坐实）：wei 连日日志里 NS 侧验收行
「NS keepOriginal ->」零出现；且 v827 把 NS 撤除裁决改成现读 prefs 后，
设备行为立刻恢复正常——反证 NS 内存静态此前一直是冻结的。具体死在反射注册
还是兜底注册，代码层无法再细分（两处 catch 都吞异常），记为**疑似注册环节、
行为已实锤**。NS 进程的 FeatureFlags 静态因此只在「监听器重连 / 进程重启 /
升级重装」时刷新，日常拨动一律冻结——下文记为「静态·冻结」。

NS 也并非全靠静态：它对一批键是**现读 prefs** 的健康写法——keepOriginal
（NS:7676-7679，v827）、manualRecognize / manualRecognizeImage /
manualTextFast / manualImageFast（NS:5401、5493、5727、5815、6090、6125）、
aiSummaryFast / aiTagsFast（aiFastFor，NS:4799-4807）、aiChannel
（aiUseAicy，NS:3226，读 flymebobo_ai）。这批键不受冻结影响。

### 1.4 App 进程与其它进程

- App 进程（MainActivity / MorningReceiver）：一律现读 prefs，天然实时。
AI 管家诸键（digestOn、morningAi、digestAi、aiMemory、aiNudge、aiTodo、
aiWeekly）由 MorningReceiver 每次运行时现读 flymebobo_features
（MorningReceiver.java:340-341、421-429、439、492-497、578）✅。
- 来电进程侧判定 InCallUiHide：**现读镜像文件**——每次来电事件调
SettingsStore.fileFeature("lightMode") / fileFeature("live")
（InCallUiHide.java:268、273），是全仓最稳的读法（v656 定的口径）。
- QQFreeMode（QQ 音乐进程）：自己 load + 注册了 FEATURE_TOGGLE 接收器
（QQFreeMode.java:134、183-195），但 qqFree 已恒开（见 §5），该通道无实际意义。

---

## 2. 全开关逐项表

落盘/镜像两列全表统一 ✅（§1.1），表中只列读取方式与判定。
「SUI」= SystemUI 进程；「—」= 该进程不消费此键。

| 开关（key） | 默认 | SUI 读取 | NS 读取 | 判定 |
|---|---|---|---|---|
| notif 通知气泡总开关 | 开 | 静态·实时（BW:21597/21606/21618/21636/21703） | **静态·冻结**（NS:7434-7599 共 13 处、7698、7708） | **已失效（NS 侧）** + 关不清存量，见 §0 |
| music 音乐胶囊 | 开 | 静态·实时（BubbleWindow） | —（NS 分类不看此键） | 正常 |
| dl 下载与安装 | 开 | 静态·实时（BubbleWindow、Hook:169） | — | 正常 |
| code 验证码与隐私 | 开 | 静态·实时（BubbleWindow） | — | 正常 |
| manualRecognize 文字识别 | 开 | 静态·实时（BW:28015 等 8 处） | 现读 prefs（NS:5401、5727） | 正常（双通道） |
| manualRecognizeImage 图片识别 | 开 | 静态·实时（BW:28447、28453） | 现读 prefs（NS:6090） | 正常（双通道） |
| manualTextFast 文字快速思考 | 开 | 不直读（经 NS 广播 extra aiFast） | 现读 prefs（NS:5493、5815） | 正常 |
| manualImageFast 图片快速思考 | 开 | 不直读 | 现读 prefs（NS:6125） | 正常 |
| live 来电 | 开 | 静态·实时（BubbleWindow、CallBannerSuppress、CallNotifSuppress） | —；InCallUiHide 现读镜像文件（:268、273） | 正常 |
| card 展开卡片 | 开 | 静态·实时 | — | 正常 |
| scroll 胶囊滚动 | 开 | 静态·实时（BubbleWindow、CapsuleView）+ 分发 refreshLyricsScroll | — | 正常 |
| miniwindow 点卡片打开 App | 开 | 静态·实时 | — | 正常 |
| blankDissipate 自动消散 | 开 | 静态·实时 | — | 正常 |
| autoDestroy 自动销毁 | 关 | 静态·实时 | — | 正常 |
| musicCard 音乐卡片（经典） | 开 | 静态·实时 | — | 正常 |
| bigCard 大卡片模式 | 关 | 静态·实时 | — | 正常 |
| callRight 来电放右边 | 关 | 静态·实时 + 分发 onCallRightChanged | — | 正常 |
| simCall 模拟来电 | 关 | **无静态读者**，仅广播动作 setSimCall | — | 疑似（见 §3-4） |
| simMusic 模拟音乐 | 关 | **无静态读者**，仅广播动作 setSimMusic | — | 疑似（见 §3-4） |
| fanAutoDim 扇子自动变淡 | 开 | 静态·实时 + 分发 | — | 正常 |
| autoTint 胶囊自动取色 | 开 | 静态·实时（CapsuleView）+ 分发 refreshCapsuleTint | — | 正常 |
| musicLed 反方向的钟 | 关 | 静态·实时 + 分发 setMusicLed | — | 正常 |
| mask 敏感打码 | 开 | 静态·实时（PrivacyMask） | — | 正常 |
| maskLock 锁屏打码 | 开 | 静态·实时（PrivacyMask） | — | 正常 |
| maskRecord 录屏打码 | 开 | 静态·实时（PrivacyMask） | — | 正常 |
| maskApps 普通应用也打码 | 关 | 静态·实时（PrivacyMask、CapsuleView） | — | 正常 |
| sceneMode 场景模式 | 开 | 静态·实时（BubbleWindow） | —（场景判定在 SUI） | 正常 |
| musicVideo 视频App进音乐 | 开 | 静态·实时（NotifCollectionHook） | **静态·冻结**（NS:7277 分类裁决） | **可能失效（NS 侧）** |
| recallCapsule 时光机胶囊 | 关 | 静态·实时 + 分发关时清栈 | — | 正常 |
| autoCopyCode 自动复制验证码 | 开 | 静态·实时 | — | 正常 |
| longPressMenu 长按菜单 | 开 | 静态·实时 + 分发关时硬摘菜单 | — | 正常 |
| burstBreak 连发突破 | 开 | 静态·实时 | — | 正常 |
| mentionBreak @我突破 | 开 | 静态·实时 | — | 正常 |
| keywordFilter 关键词过滤 | 关 | 静态·实时 | — | 正常 |
| filterWords 词表（字符串） | 6 词 | 静态·实时（filterWordList）+ 分发 words extra | — | 正常 |
| recallTtlMin 时光机时长（字符串） | 3 分 | 静态·实时 + 分发 minutes extra | — | 正常 |
| lightMode 轻气泡模式 | 关 | 静态·实时 + 分发 onLightModeChanged；InCallUiHide 现读文件 | **静态·冻结**（NS:7687，仅放行 z14 计算） | **可能失效（NS 侧，影响面小）** |
| lightPanelWhite 面板黑白 | 关 | 静态·实时 + 分发重画 | — | 正常 |
| lightMusicCard 轻气泡音乐卡片 | 开 | 静态·实时 + 分发 onLightMusicCardChanged | —（但 Hook 藏匿不查它，见 §4-2） | 正常（另见 §4） |
| lightDotGlow 呼吸灯边缘发光 | 开 | 唯一读者在不可达分支（BW:6364，slim 恒先 return） | — | **已失效·僵尸**（UI 已于 v828 删除，见 §5） |
| lightSlimDot 形态（细贴边） | 恒真 | 静态（set/load 强制 true，FeatureFlags.java:746、866） | — | 僵尸（设计保留，见 §5） |
| lightDotSteady 呼吸灯常亮 | 关 | 静态·实时 + 分发 refreshLightDot | — | 正常 |
| msgRemind 消息提醒 | 开 | 静态·实时 | — | 正常 |
| msgRemindContent 提醒带内容 | 关 | 静态·实时 | — | 正常 |
| keepOriginal 保留原通知 | 关 | 静态·实时（Hook:109 v370 门、:129/:169 藏匿门、:906 公式） | **现读 prefs（NS:7676-7679，v827 已修）** | 正常（已修复；残留见 §4-1） |
| lightTodayCard 今日卡 | 开 | 静态·实时 | — | 正常 |
| lightSummonSwipe 边缘滑动呼出 | 恒真 | **无消费者**（守卫已摘，BW:6471 仅注释） | — | 僵尸（UI 已于 v786 删除，见 §5） |
| aiEnabled AI 总开关 | 关 | 静态·实时 + 分发 onAiSettingsChanged | NS 的 AI 链走 flymebobo_ai / 现读键，不读此静态 | 正常 |
| aiSummary 收纳摘要 | 开 | 静态·实时 + 分发 | — | 正常 |
| aiTags 语义打标 | 开 | 静态·实时 + 分发 | — | 正常 |
| aiTodayLine 今日心语 | 开 | 静态·实时（BubbleWindow 显示/入口） | MorningReceiver/NS 无此键读取（生成侧门未见，见 §5 注） | 正常（显示侧） |
| aiFlashSceneFollow 闪跟随场景 | 开 | 静态·实时 | — | 正常 |
| aiSummaryShow 摘要显示三档（字符串） | always | 静态·实时 + 分发 show extra | — | 正常 |
| infoCards 信息卡片 | 开 | 静态·实时 + 分发 onInfoCardsChanged | — | 正常 |
| infoRemind 信息卡提醒 | 开 | 静态·实时 | — | 正常 |
| lightDotPos 呼吸灯位置（字符串） | L1 | 静态·实时 + 分发 pos/yfrac；NS 经 ACTION_SET_LIGHT_DOT_POS 落盘回推 | 落盘中转 | 正常 |
| lightDotY 自由停放高度（字符串） | 空 | 静态·实时（lightDotYFrac） | 同上 | 正常 |
| lightDotYLand 横屏高度（字符串） | 空 | 静态·实时（lightDotYLandFrac）+ 分发 yfrac + v820 直达落位 | — | 正常 |
| lightSlimLen 细条长度（字符串） | 72 | 静态·实时 + 分发 len extra | — | 正常 |
| lightPanelStyle 面板外观（字符串） | 292,5,18,94,100 | 静态·实时（lightPanel* 解析）+ 分发 style extra | — | 正常 |
| lightDotColor 呼吸灯颜色（字符串） | blue | 静态·实时（lightDotColorInt）+ 分发 color extra | — | 正常 |
| aiSummaryFast 摘要快速（非 FF 键） | 开 | 不直读（extra aiFast） | 现读 prefs（aiFastFor NS:5035） | 正常 |
| aiTagsFast 打标快速（非 FF 键） | 开 | 不直读 | 现读 prefs（aiFastFor NS:4963） | 正常 |
| digestOn 昨日回顾 | 开 | — | App 进程 MorningReceiver 现读（:429） | 正常 |
| morningAi 早报 AI 写 | 关 | — | MorningReceiver 现读（:492） | 正常 |
| digestAi 回顾 AI 写 | 关 | — | MorningReceiver 现读（:494） | 正常 |
| aiMemory AI 记忆本 | 关 | — | MorningReceiver 现读（:497） | 正常 |
| aiNudge 主动提醒 | 关 | — | MorningReceiver 现读（:345） | 正常 |
| aiTodo 待办提取 | 关 | — | MorningReceiver 现读（:578） | 正常 |
| aiWeekly 每周回顾 | 关 | — | MorningReceiver 现读（:439） | 正常 |
| aiChannel / 模型名 / AiKey | — | — | NS 现读 flymebobo_ai（aiUseAicy NS:3226 等） | 正常（非本表范围，附记） |
| qqFree | 恒开 | **无读者**（QQFreeMode 无条件安装） | — | 非开关（展示行），见 §5 |

相邻系统（非 Feature 开关，审计顺带确认，均为现读/文件通道，无冻结问题）：
AppRules 按应用规则（NS 每条通知 AppRules.load 现读，NS:7688；SUI 经规则广播
XposedEntry:1466 刷新）、SceneExceptions、SoundRules、TempSilence——都走各自
prefs + 镜像文件（r./x./s./t. 前缀），不在本次冻结面内。

---

## 3. 已确认 / 高疑似的假开关与冻结开关（按严重度排序）

### 3-1`notif` 在 NS 的撤除裁决 —— 与 keepOriginal 完全同病，未修
- 消费点：NotificationService.java:7698（origCancelled 公式）、7708（origReplay
公式）、7434-7599（经典分支 13 处 cancelNotif 裁决）。
- 机制：读 NS 内存静态 FeatureFlags.notif；NS 接收器不送达（§1.3），静态冻结
在 onListenerConnected 时 load 的值。常态冻结值 = true（默认开）。
- 用户后果：关掉总开关后，SystemUI 不显示了，但 NS 仍按「开」撤原通知
（origCancelled=true → cancelNotif）；若再叠加 keepOriginal 的旧行为即全程
无原通知。关开关只关掉了「显示」，没关掉「拦截」。
- 坐实日志：关 notif 后发通知，仍见该通知 CancelDiag stillActive=false。

### 3-2`musicVideo` 在 NS 的音乐分类裁决
- 消费点：NotificationService.java:7277
`if (z6 &&!FeatureFlags.musicVideo && isVideoApp(pkg))`——决定视频 App
播放算不算音乐（z6），进而决定走音乐链还是普通通知链。
- 机制：同 3-1，NS 静态冻结。SystemUI 侧 NotifCollectionHook 也读此键
（静态·实时，正常），于是两进程可分裂：用户关掉「视频App」后，NS 仍按
音乐分类投递，SystemUI 侧按普通通知处理（或反之），行为拧巴且难复现。
- 坐实方法：关 musicVideo 后播 B 站视频，看日志里该通知 isMusic 分类是否
仍为 true（HookPosted 行）且 NS 重连后才变。

### 3-3`lightMode` 在 NS 的放行计算
- 消费点：NotificationService.java:7687 —— 仅用于算 z14（该应用是否
「弹出/放行」mode 3），喂 origCancelled/origReplay 公式。
- 机制：同 3-1。模式切换后 NS 若未重连，z14 按旧模式算：轻气泡刚关时
NS 仍按轻气泡口径判放行（经典模式下 AppRules.modeFor 本会被读到，
但被包在 `if (FeatureFlags.lightMode)` 冻结值里），放行应用的原通知
可能被误撤或误留。影响面限于「切换模式后、NS 重连前」窗口内的放行应用。
- 注：InCallUiHide 的 lightMode 是现读文件（:268），不受影响——同一键两种
读法，恰好对照出 NS 这处是洼地。

### 3-4`simCall` / `simMusic` —— 纯广播动作开关，无状态消费者
- FeatureFlags.simCall / simMusic 在全仓**没有任何读取点**（grep 零命中，
仅 set() 写入）。生效完全靠 XposedEntry 分发分支在收到广播的那一刻调
setSimCall/setSimMusic（XposedEntry.java:1283、1290）。
- 后果：广播若恰逢 SystemUI 重启窗口丢失，开关显示开、假胶囊不出现，
且 SystemUI 之后重启也不会补（load 只写静态、无人读）——哑一次直到重拨。
这是注释里写明的设计（「只响应开关翻动」），但与 3-1 同属「广播单点」
脆弱面，故列疑似。坐实方法：开着 simCall 重启 SystemUI，假来电不出现即证。

### 3-5`keepOriginal`（v827）
- 原病灶：NS:7674 一带读冻结静态。本次审计确认修复形态：NS:7676-7679
裁决点现读 prefs、静态只作缺省；镜像文件显式保底行（SettingsStore:249-256）；
SystemUI 侧 v370 门于 v829 补查 keepOriginal（Hook:109）。三处齐了，判正常。
它同时是 §6 推荐修法的样板。

---

## 4. 漏查开关的拦截/藏匿路径（v370 同型）

v370 的教训是：拦截路径只认自己的主条件，不认豁免开关。同型清点：

### 4-1 v370 锁屏可见性改写（NotifCollectionHook.java:95-118）
- 现门（v829 后）：`FeatureFlags.notif &&!FeatureFlags.keepOriginal`
（Hook:109）——总开关与保留原通知都查了 ✅。
- **仍漏：per-app「弹出/放行」（AppRules mode 3）**。放行应用的原通知被
NS 保留（z14），却仍被这里改成 VISIBILITY_SECRET——锁屏上不显示。
用户给某应用设了「放行系统正常通知」，锁屏行为仍被我们改过，与放行
语义不符。影响面：轻气泡下设了放行的应用 + 锁屏场景。

### 4-2 轻气泡音乐藏匿（NotifCollectionHook.java:127-147）
- 现门：`lightMode &&!keepOriginal`（Hook:128-129）。**漏查 notif、
music、lightMusicCard 三键**（见 §0.4）。其中 notif 漏查后果最重：
总开关关时音乐通知两头不到。lightMusicCard 漏查相对轻：关卡片时
BubbleWindow 把音乐按普通通知收纳，藏匿与收纳口径恰好一致，仅
「通知栏留一份」的预期落空。

### 4-3 轻气泡下载藏匿（NotifCollectionHook.java:159-176）
- 现门：`lightMode &&!keepOriginal && notif && dl`（Hook:168-170）——
四键齐全 ✅。仅漏 per-app 放行（下载多来自浏览器/下载器，放行该应用时
其下载仍被藏），影响面小，记为次要。

### 4-4 NS 的 ACTION_NOTIFY 广播与流水（NotificationService.java:7610、7779）
- 无 notif 门（§0.3-2）。显示被 SystemUI 拦下，无用户可见后果；
但「总开关关 = 模块对普通通知完全放手」的语义在 NS 侧不成立：
流水照记、广播照发、OrigSound 照解析。若将来有路径绕过 SystemUI
的 onNotification 闸（如新入口忘了查 notif），这里会直接漏出去。
记为架构性观察，非现行故障。

### 4-5 关 notif 不清存量（BubbleWindow.java:19635-19638）
- 见 §0.2。与拦截路径相反的一面：该停的没停。onNotifMasterDisabled
只收浮层，不清栈/不清今日卡/不停摘要闪与心语。

---

## 5. 死开关 / 僵尸键

| 键 | 状态 | 说明 |
|---|---|---|
| lightDotGlow | **已失效·僵尸** | 设置行已于 v828 删除（wei 令取消发光）；FeatureFlags 字段、set()、load() 仍在，唯一消费点 BubbleWindow:6364 位于非 slim 分支内，而 lightSlimDot 恒真使该分支永不可达。prefs 里冻着什么值都无任何效果，也无处可改。无害，建议清理。 |
| lightSummonSwipe | 僵尸 | 设置行 v786 删除；全仓无消费点（BubbleWindow:6471 仅剩注释，守卫已摘）。字段恒真。无害。 |
| lightSlimDot | 僵尸（设计保留） | 设置行 v784 删除；set()/load() 强制 true（FeatureFlags.java:746、866）；BubbleWindow 内分支按它走但永不取 false。注释写明是回滚点，保留合理。 |
| qqFree | 非开关 | 设置里是 noSwitch 展示行（「常开，无需设置」）；FeatureFlags.qqFree 无任何读取点，QQFreeMode 无条件安装并自带 load/接收器（QQFreeMode.java:134、183-195，属闲置通道）。功能本身正常（恒开），只是字段与接收器是空转。 |
| digestAiFast / morningAiFast | **死键** | 仅出现在 MainActivity 默认值函数（MainActivity.java:9197-9198），无 UI 行写入、无任何消费点。与 v637 定版「早报/回顾不用快速」一致——是从未接线的残留键。 |
| bubbleSoundId / bubbleCustomName / bubbleCustomPath | 死 prefs 键 | v723 已删字段与全部读点；仅剩 SettingsStore.restoreToPrefs 的字符串恢复名单（SettingsStore.java:598-600）会把旧备份里的值写回 prefs，无人再读。无害残留。 |
| aiTodayLine（生成侧附注） | 疑似 | 消费点只有 BubbleWindow 的 FeatureFlags 静态（显示/入口侧）；MorningReceiver 与 NS 均无 "aiTodayLine" 读取。若心语生成调度在 App/NS 侧另有入口，关此开关可能只关显示不关生成——本次未定位到生成侧的门，记疑似待核（坐实：关 aiTodayLine 后看日志是否仍有心语生成行）。 |

---

## 6. 推荐修法（仅建议，未动代码）

按病灶分三类，样板都已在仓内存在：

**A. NS 静态冻结类（§3-1、3-2、3-3：notif / musicVideo / lightMode-in-NS）**
- 首选样板 = keepOriginal 的 v827 修法：**裁决点现读 prefs**
（`getSharedPreferences("flymebobo_features",0).getBoolean(key, FeatureFlags.同名静态)`）。
notif 的 15 处裁决建议收敛成一个 NS 侧私有方法 `freshNotif()` 之类统一现读，
避免逐处改漏；musicVideo（NS:7277）、lightMode（NS:7687）各一处，照抄即可。
- 备选 = 修接收器：给两个注册分支各加一行失败日志先坐实死点，再改用
ContextCompat.registerReceiver 或显式 RECEIVER_EXPORTED 常量注册；
但即便修好，广播仍是单点（进程重启窗口丢广播），不如现读稳。
若两者都做，现读为主、广播为辅。
- 验收口径沿用 v827：每个键留一行裁决见证日志（如 notif 的 CancelDiag
已是现成见证）。

**B. 门缺失类（§4-1、4-2、4-3）**
- 音乐藏匿（Hook:128-129）：补 `&& FeatureFlags.notif` 为最低限度；
是否再补 lightMusicCard 需先定口径（关卡片=按普通通知收纳时，藏匿
与收纳一致，可不补；若期望关卡片时原通知回通知栏，则补
`&& FeatureFlags.lightMusicCard` 并同步 BubbleWindow 的 music-off 分支）。
- v370（Hook:109）：补 per-app 放行豁免——`AppRules.modeFor(pkg)!= 3`
才改写（AppRules 在 SUI 侧有现成 load/广播刷新，读 modeFor 成本低）。
- 下载藏匿（Hook:168-170）：同上补放行豁免，优先级低。

**C. 存量不清类（§0.2 / §4-5）**
- onNotifMasterDisabled 扩权：关总开关时一并清轻气泡收纳栈、收呼吸灯、
清今日卡摘要行显示（today_line 落盘可保留、仅不再闪/不再占槽），
与 lightMode 翻关时 onLightModeChanged 的清场口径对齐——现成样板在
同文件内（onLightModeChanged 已做「关：面板与小签立即收、音乐状态清」）。
- 心语/摘要与 notif 的关系需 wei 先定口径（总开关关时还许不许心语闪），
再决定 MorningReceiver 侧是否补查 notif，本报告不预设。

**D. 僵尸清理类（§5）**
- lightDotGlow、lightSummonSwipe、digestAiFast、morningAiFast、
bubbleSound* 残留键：删字段/删恢复名单即可，无行为变化；
lightSlimDot 与 qqFree 按注释的设计意图保留，不动。

---

## 7. 审计边界

- 本次为静态审计：SystemUI 广播通道「活」与 NS 通道「死」均有真机日志/
v827 修复的旁证；§3-2、3-3、3-4、aiTodayLine 生成侧为代码推定，
已逐项给出坐实所需的日志行，标「可能失效/疑似」者请按坐实方法验后再修。
- Appearance 外观值（a. 前缀，ACTION_APPEARANCE 通道）不在本次开关清单内：
其 SystemUI 侧同为「load + 广播更新静态」，广播通道与 FEATURE_TOGGLE
共用 XposedEntry 接收器（活），NS 不消费，未发现同病，附记于此。
- 未审计：各开关在经典/轻气泡两种模式下的产品语义是否合理（只查送达与门）。
