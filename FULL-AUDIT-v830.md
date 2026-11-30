# flymebobo 全盘代码审计总报告（v830 树）

- 审计对象：`~/workspace/flymebobo-next` 当前工作树（v830，未提交部分含 v813–v830 全部改动），63 个源文件、约 82,000 行。
- 构成：**第一部分 = 开关送达链审计**（已单独成报：[SWITCH-AUDIT-v829.md](sandbox://workspace/flymebobo-next/SWITCH-AUDIT-v829.md)，63 个开关逐项追完）；**第二部分 = 本报告**，8 个区分头并行审完其余全部代码：BubbleWindow 窗口层 / BubbleWindow 轻气泡状态机 / NotificationService / 全部 Hook / 状态与存储 / AI 管线 / MainActivity 与设置 UI / Manifest 与构建杂项。各区底稿在 `~/workspace/full-audit-parts/01…08-*.md`，本报告的每条发现都可在底稿里找到完整机制推导。
- 计数：原始发现 **高 16 · 中 46 · 低 46 = 108 条**；同根合并后本报告列 **高 15 · 中 43 · 低 44 = 102 个条目**。
- 性质：只读审计，只给结论与修法建议，未改任何代码、未打包。

---

## 一页摘要（给 wei）

这次把整个模块翻了一遍。先说好消息：**你的 AI 密钥查遍了所有出口，没有任何一条泄漏路径**（不进日志、不进广播、不进备份文件，落盘只有加密一条路）；AI 的钱也没有失控打转的地方，该有的超时全有；大部分状态文件的条数上限都真实达标；摘要/识别那套「逐字验真」的防编造口径是成体系的。模块的骨架比想象中结实。

要紧的问题有这么几类：

1. **验证码红线有一个入口漏了**（高）：从分享/输入窗走的手动识别，本地没认出来时不查验证码就把原文送去搜索和 AI——你定的「验证码永不外送」在这条路上不成立。其他识别链的门都在，就漏了这一条。
2. **来电那块有个硬编码**（高）：通话页面的两个钩子写死了「这是来电」，外拨电话和紧急呼叫的通话界面也可能被关掉/吞掉。需要你真机外拨一通确认。
3. **隐私打码有两处绕过**（高+中）：取件码卡片上大码打了码、紧下面「原文一行」却是明文；面板的时光机里删掉的验证码也是明文躺着。
4. **删票卡有个复活 bug**（高）：删掉信息卡之后，那条源通知没被摘出收纳栈，会立刻以普通行回到面板里，时光机里还多一份，角标重复计数。
5. **模块内部广播没上锁**（高）：监听服务的一批控制广播任何 App 都能伪造——最重的一条能让别的 App 借我们的手取消你的微信通知；反过来，我们发出的广播带着全部通知正文，任何 App 都能偷听。这是全仓一个模式问题，不是一处。
6. **「保留原通知」还没修干净**（高）：v827 的现读修复只覆盖了主裁决点，它前面的 13 个过滤分支（判重复/摘要/stale 就撤）仍然不认这个开关——开着保留，仍会丢一小类通知。
7. **更新下载有个死结**（高）：下载的安装包不做完整性校验，弱网截断一次，坏包会被当成「已下载」永久复用，之后每次更新都装不上、也永不重下。
8. **设置存盘有两个老毛病**（高）：存设置时可能走一条要等管理员授权（su）又没有超时的路，还在主线程上跑——授权弹窗没处理时，拨开关、开 App 都可能卡住数秒；设置镜像文件的写法不是原子的，多方同时写时偶发读到「一半新一半旧」的设置。顺带，你念叨过的日志里满屏 `v?` 版本戳，这次坐实了原因并写好了修法（只差动手）。
9. **总开关那笔账（第一部分已报）**：关掉「通知气泡」总开关不清已收的存量、NS 那边还照撤通知——你截图里问的那个现象，根子都在第一部分报告里，这次其他区又添了旁证（音乐藏匿也不查总开关）。

建议动手顺序：先堵验证码外送（1）和来电硬编码（2）——一个是你定的红线、一个关系到能不能打电话；再修删卡复活（4）、打码绕过（3）；广播上锁（5）和 keepOriginal 补全（6）是一类活、可以一起做；更新校验（7）和存盘两件（8）随后。细节和修法都在下面各条里。

---

## 高severity（15 条）

### 高-1手动识别链全链无验证码门 — 验证码原文会被送去 Bing + AI
- 位置：`BubbleWindow.java:28944`（onScreenOcrText，本地没认出后:28984 直接广播识别，全程无 `looksLikeOcrVcode`）；`NotificationService.java:5389`（handleManualRecognize 入口同样无门）；`NotificationService.java:5462/3945`（fetchPickSearchRef 先把原文截 ~60 字当 Bing 查询词）。
- 机制：识屏/选字/复核/OCR 四条链都有验证码门（OCR 链还是 BW+NS 双层），唯独分享（ACTION_SEND）/桌面输入窗进来的这条链两侧都漏。本地规则没认成卡、抠码没抠出（格式不合模式即可）时，整段文字先被送 Bing 搜索、再全文（截 1500 字）经借道或 BYOK 送出。提示词里「验证码不算 code」只是让 AI 别落卡，拦不住外送本身。另：本链 code 分支还缺图片链那道「label 含验证码→只展示」检查。
- 后果：分享一条验证码短信给「识别」即可复现外送——wei 定的「验证码永不外送」在这条入口被击穿。
- 修法建议：入口两侧补与 OCR 链同款 `looksLikeOcrVcode` 门（命中即本地展示、不外送），code 分支补 label 检查。

### 高-2InCallUiHide 页面/广播两钩把 incoming 硬编码为 true — 外拨与紧急呼叫的通话页会被 finish/吞掉
- 位置：`InCallUiHide.java:176-190`（页面钩）、`:205-220`（广播钩）；对照 `:233-245` Presenter 钩正确现查 `hasIncomingCall()`。
- 机制：另两钩传字面量 `true` 给 shouldYield，于是任何 InCallActivity.onCreate（外拨、通话中切回通话页、紧急呼叫经 InCallUI 拉起）只要亮屏未锁屏，页面建好即被 finish、fullscreen-intent 广播被丢；finish 在 proceed 之后，还必有闪烁。
- 后果：经典模式 + 来电总开关开时，外拨电话的通话界面可能一闪即灭、无法挂断/操作；紧急呼叫同路，风险最高一档。**代码路径确凿，触发频率疑似**——需真机外拨一通看界面存活与日志确认。
- 修法建议：两钩改与 Presenter 钩同口径现查 `hasIncomingCall()`，查不到/无来电即不干预；紧急呼叫号码段加显式豁免。

### 高-3CallNotifSuppress / CallBannerSuppress 识别无紧急/外拨区分，门控默认即抑制
- 位置：`CallNotifSuppress.java:96-139`、`CallBannerSuppress.java:86-139`。
- 机制：识别只看包名/channel/类别（call 类别即 drop），不看通话状态，紧急呼叫的外拨通知无豁免（全仓无 emergency 判断）；抑制是 return null 不 proceed，横幅/通知栏/控制中心通话卡全灭，只剩模块气泡兜底；门控读 SystemUI 进程静态，默认值恰是「抑制开」（live=true、lightMode=false），豁免送达失败时失败方向不安全。
- 后果：正常来电是设计内；风险在边缘场景——紧急/外拨的系统通话通知被吞且无系统 UI 兜底。识别无豁免确凿；豁免失效疑似（SystemUI 广播链已被 v829 审计验为可用，概率低于 NS 侧）。
- 修法建议：与高-2 一并处理：加通话状态/紧急豁免，门控默认值改向「不抑制」一侧 fail-safe。

### 高-4NS 控制类接收器全部 RECEIVER_EXPORTED 且无权限校验 — 任意 App 可伪造广播
- 位置：`NotificationService.java:3027-3035`（callControlReceiver）、`:3048`（FEATURE_TOGGLE）、`:3135/:3159/:3187/:3321/:3454/:3481/:3519`（歌词/AI 分析/提醒/Aicy/OCR/手动识别/早报 prep）。
- 机制：伪造 `ACTION_DISMISS` + 自造 key，`cancelByKey`（:713）会用 key 里解析出的 pkg/tag/id 做三参取消——不需要真 key 即可取消任意应用的通知；`ACTION_SET_APP_RULE` 可改应用规则；通话命令可代点扬声器 PendingIntent；AI_ANALYZE/MANUAL_RECOGNIZE 可反复触发烧用户 AI 额度；FEATURE_TOGGLE 可改写功能开关（包括关掉 keepOriginal，与高-6 叠加放大）。
- 后果：装了流氓 App 后，通知莫名消失、规则被改、额度被烧，且日志看起来全是「正常」调用，无从溯源。
- 修法建议：内部控制广播统一改签名级权限或显式包名 + 发送方校验；`cancelByKey` 的三参发落点加「key 必须在本模块已见集合」校验。

### 高-5出站广播全隐式 — 全部通知正文 + contentIntent 令牌对任何注册者可见（AI 广播同病）
- 位置：`NotificationService.java` 全文件 31 处 sendBroadcast 无一 setPackage/带权限；主通道 `ACTION_NOTIFY`（:7707-7779）带 key/pkg/标题/正文/bigText 及原通知的 `contentIntent` PendingIntent 对象；AI 侧 `AicyBorrow.java:322` 的 REPLY、NS 的 AI 结果/识别结果广播（含取件码明文）同为隐式（AI 区 F3）。
- 机制：任何 App 注册同 action 即可被动收齐用户全部应用的通知内容与来电姓名号码；拿到的 PendingIntent 可直接 send()（以原应用身份点开任意通知）；伪造 ACTION_AICY_ASK 还能白嫖借道额度。工程内已有反例（sendOcrCardNotice 已改显式投递），其余没跟上。
- 后果：任一普通 App 可零权限静默建一份用户通知/来电档案。机制实锤，利用需恶意 App 在场。
- 修法建议：与高-4 同批治理：出站广播一律 setPackage 到目标进程或带签名权限；contentIntent 不随广播外发，改为点击时回查。

### 高-6v827 keepOriginal 现读修复只覆盖主路径 — 13 个前置过滤分支照旧撤通知、且不认「放行」档
- 位置：`NotificationService.java:7438-7603` 的 13 个分支（空文本/stale/flags/指纹重复/key 重复/冗余消息/推送副本/群组摘要/聚合摘要等），各自只看 `FeatureFlags.notif` 就 `cancelNotif`；主裁决的 keepOrigShade 现读在:7676、放行档 z14 在:7689 才计算，都在其后。
- 后果：开着「保留原通知」（或该应用设为轻气泡「放行」），通知被判重复/摘要/stale 时原通知仍被撤——用户会觉得开关失灵，与 v827 修的是同一类口径分裂，只漏了这一半裁决点。其中群组摘要类撤除是否属有意（防通知栏双份）标**疑似**，需 wei 定口径；stale/重复类与开关字面承诺冲突是实锤。
- 修法建议：13 个分支的撤除前统一过一道 `keepOrigShade || 放行` 现读门（与主裁决共用一个现读方法）。

### 高-7删信息卡漏摘源通知 — 删掉的卡以普通行在面板「复活」，且双计
- 位置：`BubbleWindow.java:13603-13650`（onInfoCardDelete）及内联副本 `:8854-8895`。
- 机制：对并入的码条目规规矩矩 lightRemove + lightPushRecall；对源通知只 lightPushRecall（该函数本身不摘收纳栈），而卡映射又被它摘掉，面板重建时源通知不再被「信息卡源通知跳过」规则挡住，当场以普通行回到收纳列表，同时又在时光机里有一份，角标与镜像双计。其他所有调用方都是先摘栈再进时光机，唯独删卡这两处漏了。
- 后果：用户删票卡后，那条短信立刻回到收纳列表（还双份存在），与注释自述「源通知进时光机」的口径不符。确认法：删一张本地票卡，看收纳列表是否立刻多出该短信普通行。
- 修法建议：两处对源通知补 lightRemove(src)（在 lightPushRecall 之前），与全仓同口径对齐。

### 高-8码卡「原文一行」未打码 — 大码是圆点、下面一行正文是明文码
- 位置：`BubbleWindow.java:3391`（buildLightCodeCard；大码在:3370 已正确按 masked 显示圆点）。
- 机制：`ctx.setText(d.text)` 无打码分支，而验证码/取件码通知的正文几乎必然含码原文。
- 后果：打码场景（锁屏/录屏）下打开面板，v524 打码被同卡内一行字绕过。与中-28（面板行不走 PrivacyMask、时光机露码）同族，建议同批修。
- 修法建议：masked 时正文一行同走打码（或整行隐藏），与大码同口径。

### 高-9UpdateChecker 下载零完整性校验 + 坏包毒化缓存
- 位置：`UpdateChecker.java:341-488`（下载）、`:352`（复用判定）、`:117-206`（checkSync 未保存 asset size/digest）。
- 机制：下载结束不比对 done 与 ContentLength、不用 GitHub 返回的 asset size、无哈希/签名预检，截断包照样 rename 成正式文件送安装；复用判定只有「文件存在且 >0」，坏包落盘后每次更新都拿它去装、失败、永不重下，用户无自愈入口（只能手动清缓存）。最终兜底只剩系统安装器的同签名校验，所以装上被篡改包的风险低，但「装不上且修不好」是实害。
- 修法建议：下载完比对 ContentLength 与 API 的 asset size，不符删.part 重下；复用前先验 size；可选加 SHA256（GitHub API 提供 digest 字段时）。

### 高-10设置镜像写入非原子 + 无锁并发整表重写 + 读者逐键重读 — 可读出撕裂/混代设置
- 位置：`SettingsStore.java:352-367`（writeFile 直接截断写）、`:370-395`（su 路 cp 同样非原子，共用同一临时名）、`:214-349`（saveAll 无同步）；读者侧 `FeatureFlags.load` 逐键调 readAll（约 60 次全文件解析，SettingsStore.java:490-500、755-794）。
- 机制：写一半进程被杀 = 半截镜像；UI/NS/拉取多线程并发 saveAll 时截断互踩、su 临时文件互相覆盖；load 期间恰逢 saveAll，前半键读旧、后半键读新，单次载入自相矛盾。
- 后果：偶发「改了设置重启后一半生效一半没」「刚改的又变回去」，概率低但极难复现定位。机制实锤，真机命中**疑似**。
- 修法建议：writeFile 改 temp+rename 原子落盘；saveAll 加进程内锁 + 临时名带线程/时间戳；load 入口读一次快照 Map 全程复用（同时解决中-25 的 I/O 放大）。

### 高-11FileLog 版本戳 bug 坐实 — 失败结果被缓存终身（附修复规格）
- 位置：`FileLog.java:54-79`，关键 `:57`（失败初值 "v?"）、`:77`（无条件回写 cachedVersion）；同病 `processName()` 的 "?" 缓存（:124-154，:152）。
- 机制：进程早期首次查 PackageManager 失败 → "v?" 被存进缓存，余生不再重试——这就是日志里成片 v? 的原因（2026-11-30 已诊断，本次代码坐实）。
- **修复规格**：① 只缓存成功值，失败返回 "v?" 但不落缓存；② 下次 write 再试，直到成功（可加 ≥5 秒节流）；③ processName 同规格处理。验收：冷启 SystemUI 后第一条可为 v?，其后任意通知日志必须带真实版本号，全文件不应再有成片 v?。
- 后果：不修则每次给用户答疑都要多问一句版本号，长驻进程重启前永不自愈。

### 高-12saveAll 在主线程同步三写 + su 兜底 waitFor() 无超时（05-S3 与 07-H1 同根合并）
- 位置：`SettingsStore.java:385-386`（`p.waitFor()` 无超时）；调用点 `MainActivity.java:764`（onCreate）、`:9058`（每次拨开关）、`:1484`（onPause）及全部 UI 写点、`AppRules.setRule`、`NotificationService.java:270`。
- 机制：分区存储下普通写 /sdcard 失败是常态，su 路即常态路径；su 授权弹窗未处理/守护进程卡住时，主线程无限等。对照：同文件 su 读有 10 秒超时、MorningReceiver 已明确把 bootHeal 放后台线程（注释自陈怕 su 等待）——正确范式在仓内存在，只是没推广到 App 侧。
- 后果：冷启白屏、拨开关冻结数秒乃至 ANR；是每一次拨动都付的成本。代码实锤，卡顿时长**疑似**（取决于设备 su 状态）。
- 修法建议：saveAll 整体挪后台线程串行队列 + waitFor 加超时（对齐 readTextRobust 的 10 秒）。

### 高-13轻气泡音乐藏匿漏查总开关 — 关总开关时音乐通知两头不到
- 位置：`NotifCollectionHook.java:127-156`（音乐藏匿块门只有 `lightMode &&!keepOriginal`）；同文件下载块（:160-188）齐全地查了 `notif && dl`，不对称证明是漏门。与 SWITCH-AUDIT-v829 §0.4 双证，**已确认**非疑似。
- 后果：关掉通知总开关（或关音乐/音乐卡）时，音乐通知被藏出通知栏、面板又不收，凭空消失。
- 修法建议：音乐块补 `&& FeatureFlags.notif && FeatureFlags.music && lightMusicCard`，与下载块对齐。

### 高-14LandGestureMonitor 的 ok 一次成功永久有效 — 监听死后横屏手势整体失灵且无自愈（疑似）
- 位置：`LandGestureMonitor.java:120-176`（start 成功置 ok=true、无健康检查、stop 常态不调）；消费方 `BubbleWindow.java:6500/7559`（isOk 为真即给横屏窗口加 FLAG_NOT_TOUCHABLE）。
- 机制：InputChannel 被回收/HandlerThread 死亡等中途死亡没有任何检测与重注册，宿主继续按陈旧的 ok=true 把窗口设成不吃触摸——窗口不接、monitor 也不接，那块屏幕的手势无人管，不重启 SystemUI 不恢复，全程静默。死亡概率低，后果静默 + 永久，故列高并标**疑似**。确认法：横屏时日志有 `Light land monitor on` 而后续 pilfer/pass 日志全无、手势无响应。
- 修法建议：给 monitor 加存活心跳/事件计数，长时间无事件且窗口在场时重注册一次；重注册失败即把 ok 打回 false 让窗口恢复可触。

### 高-15总开关 notif 在 NS 侧冻结（第一部分 §0.2 的跨区旁证）
- 本报告 NS 区复核确认：NS 的撤除裁决读其内存静态 `FeatureFlags.notif`（NotificationService.java:7698 公式 + 经典分支 13 处），其 FEATURE_TOGGLE 接收器实际不送达，静态冻结在监听连接时 load 的值（常态 true）。即关掉总开关后 NS 仍按「开」撤原通知、ACTION_NOTIFY 与流水记录也不以 notif 为闸——只关了显示，没关拦截。与高-6 同属「执行进程读冻结值」一类，修法同为裁决点现读。此条为索引，完整分析在 SWITCH-AUDIT-v829.md §0。

---

## 中severity（43 条）

### 窗口与动画（BubbleWindow 生命周期）
- **中-1 场景静默面纱只有一条摘除路径 + 句柄丢失路径**：`SilenceAnim.java:488-503`、`BubbleWindow.java:19979-20010` 等四处。摘除只靠 onAnimationEnd（onAnimationCancel 空实现、无看门狗；菜单淡出有 260ms 身份看门狗、面纱没有）；四处调用点 catch 只置 `veil=null` 不 removeView——addView 成功后 play() 抛异常，全屏面纱永久留屏且可再叠一块。与 v557 菜单事故同型，菜单已修、面纱未修。息屏处理也不认识面纱。
- **中-2 充电窗被锁屏换型漏掉、params 类型首次构建冻死**：`BubbleWindow.java:722-754` vs `:1187-1244`。v818 注释名单含充电动画，applyPersistentWindowTypes 实际没它；chargingParams 只在首次构建求值、hide 只摘窗复用。后果镜像二选一：锁屏看不到充电动画，或解锁态全屏充电动画以 SYSTEM_ERROR 在场、复发 v818 的亮度病约 1 秒。
- **中-3 验证码舞台无超时、无息屏自摘、遮罩冻结在出示时刻（疑似）**：`BubbleWindow.java:3559-3732`。MATCH_PARENT 白窗、亮度写死 1f，只能点击关；解锁态出示大码后直接锁屏，舞台仍浮在锁屏之上、明文码可见，绕过锁屏遮罩语义。确认法：出示大码→锁屏→亮屏看舞台与码。

### 轻气泡状态机
- **中-4 下载完成撤卡不清理 lightDlSeen 等 5 张表**：`BubbleWindow.java:3125`（撤卡）、`:16916`（手动删）、`:21198`（通知撤除）、`:4030`（切经典）都不清 seen/bars/titles/texts/pcts，唯一删除点是退休清扫。SystemUI 长驻进程里按历史下载数线性只进不出；视图 map 残留要等下次面板重建才释放。
- **中-5 完成撤卡 3 秒定时器不可撤销 —「假完成」误判后真续传救不回卡（疑似）**：`BubbleWindow.java:3122-3145`、`:3010-3035`。完成判定是文案/百分比启发式，命中一次即 3 秒后无条件摘卡；后续 progress tick 在卡已摘时直接 return，卡要等源应用整条重投才回来。
- **中-6 暂停豁免无期限 + 纯子串判定 + 清扫轮询永不停**：`BubbleWindow.java:2929-2933`、`:3045-3059`、`:2028-2048`。文案含「暂停」即永久豁免 12 秒退休（v813 的僵尸卡换个文案即复现）；文件名含「暂停」的正常下载会被误判并改显「已暂停」；只要有一张暂停卡，sweep 每 4 秒无限轮询。
- **中-7 已删名单 prune 只在 load/save 时跑（吸收 05-S13）**：`BubbleWindow.java:5652-5718`。长驻进程里过期拦截不随时间解除，与注释「过 24 小时清」的口径有漂移（方向保守、多拦不少拦）。附带疑似：源 key 清空会整条摘名，开保留原通知时删卡后划掉原通知再重投同 key，卡可能复活（:5845-5870），与 v769 定版口径冲突，需构造场景确认。
- **中-8 早报「看过」按页被构建记账、不按被看到**：`BubbleWindow.java:9239-9242`、`:12846-12870`、`:8560-8563`。早报页只要进了分页器就算 built，用户先看到更新的下载/票页、没滑到早报就关面板，早报照样被标 seen、闪停且当日不再出现。
- **中-9 时光机恢复顶替旧卡时不撤旧卡提醒（疑似）**：`BubbleWindow.java:6127-6175`。被顶替旧卡若排过行程提醒，恢复后卡没了提醒还在，到点弹一条指向不存在卡片的提醒。附带低：恢复不校验 eventTime 是否已过，过期票照样落回面板。

### NotificationService
- **中-10 无 onListenerDisconnected/onDestroy，重连重复注册约 6 个匿名接收器**：`NotificationService.java:3020` 起。监听断开重连后 AI_ANALYZE 等接收器只增不减，同一分析广播被处理 N 次、AI 线程与额度成倍烧；断开期间三个 tick 按旧状态继续跑。确认法：反复开关通知使用权后数同一 sig 的日志行数。
- **中-11 ensure\* 接收器 ready 标志在注册前置位**：`NotificationService.java:3501/3470/3443`。注册失败（回退注册在 Android 14+ 会抛 SecurityException 被吞）后 ready 已是 true，早报 prep/手动识别/识屏 OCR 任一链可整条静默死亡到进程重建。对照 ensureAicyReceiver 是成功后才置位，口径不一。
- **中-12 onNotificationPosted 顶层 catch 空吞**：`NotificationService.java:7852` 附近；全文件 196 处 catch Throwable。单条通知处理抛任何未预料异常即整条静默丢失：不广播、不撤除、不留痕，与可导出对账的设计初衷相悖。建议顶层至少补一行失败日志（本次只报不改）。
- **中-13 三个主线程 tick 无总停机**：`NotificationService.java` 歌词 500ms（:176/:1007）、下载 500ms 全量扫活跃通知（:201/:2530）、音乐 1s（:204/:2760）。广播侧去重是好的，但轮询本身不停：暂停数小时的下载照样 500ms 全量扫描；监听断开后 musicListening 标志无人清，歌词轮询空转到进程死。慢性耗电，无崩溃表现。
- **中-14 ACTION_NOTIFY 对进度/音乐类高频发送（疑似）**：`NotificationService.java:7779`、`:7755`。带进度通知跳过包/内容指纹去重，音乐每次还现缩放 128×128 专辑图塞进广播；与 500ms tick 是两条平行通道叠加。SystemUI 侧有无节流不在本文件范围，量级疑似。
- **中-15 手动/OCR/图片识别结果无请求关联 ID**：`NotificationService.java:5663/5949/6295`（对照 AI 分析有 seq 透传，是正面例子）。并发两次识别时迟到的旧结果可能贴到新上下文；图片链错误归因字段 `pickImageCallErr`（:6365）是全局单槽，并发时张冠李戴。
- **中-16 cancelNotif 第三发可能误伤同包另一条通知（疑似）**：`NotificationService.java:643-671`、`:746`。key 包与发帖包不一致（推送代发形态）时，第三发用「发帖包+目标 tag/id」撤除，可能带走该包另一条同 id（大量 App 恒用 id=1/0）的无关通知。确认法见底稿 03。

### Hook 层
- **中-17 主钩只认单一精确签名**：`NotifCollectionHook.java:81-90` 只 getDeclaredMethod 一个签名；同仓 CallNotifSuppress 等都是遍历全部重载。Flyme 给 onNotificationPosted 加参即整钩安装失败——有广播降级兜底不至全灭，但 v176 要消灭的双投递风险随之回归且无显性提示。当前 ROM 已验通，属**疑似**（取决于签名是否已变）。
- **中-18 onPosted 在 SystemUI 通知管线线程同步做重活**：`NotifCollectionHook.java:190-199`、`:301-940`。每条 post 全额执行：多次 PackageManager 查询、MediaSession 重复读、图标解码、push 的同步反射取消、每条至少一行同步 FileLog；音乐/实况每秒重发把成本变每秒一轮。阻塞点即全系统通知入库延迟。结构确凿，量级**疑似**（建议加耗时日志看 p95）。
- **中-19 主钩拦截体 catch 全静默**：`NotifCollectionHook.java:199` 等。proceed 已完成、系统通知照常，唯独模块侧 onPosted 若系统性每条都抛，异常被完全吞掉：无计数、无首错日志、无降级标记，用户只见「不弹了」而日志显示钩子在工作——高流量 + 静默的最差组合。
- **中-20 AiBarButtonHook 锚点几乎全是 Aicy 13.0.82 混淆产物**：混淆类名（K0.a、picker.view.j、A0）、单字母字段、写死资源 id（2131689474/5）、写死菜单下标（index==4=关闭），无版本探测无第二候选；找不到字段时退化为「第一个 View 型字段」，可能取错控件取错字。Aicy 一次更新可同时废掉解释替换/识图/取字三链。姿势是好的（全 fail-open + 日志回传），脆弱在锚点本身；当前版本真机验过可用。
- **中-21 进程门不对称**：`XposedEntry.java:44-128` 只有 SystemUI 主进程有进程名守卫。高德多进程每个子进程都试装导航钩；Aicy 每个子进程各装一份借道/OCR（OCR 接收器多进程重复注册，进程内 busy 标志互斥不住，**疑似**双识别）；QQFreeMode 的 install 本体不查进程，子进程也会排领取挂广告钩。结构确凿，双发疑似。
- **中-22 InCallUiHide 豁免的失败方向不安全**：`InCallUiHide.java:262-281` 本身是全仓现读范本（已确认），但镜像文件读不到时 fileFeature 返回 null 被当作「轻气泡关、经典开」= 继续藏——豁免静默丢失，正是 v656 修过的未接来电事故换个触发条件复发。另每次判定做 1–2 次整文件 readAll，来电频率低可接受。与高-3 的静态门同族。
- **中-23 AmapNaviHook 安装耦合 + 云控改值副作用面**：`AmapNaviHook.java:37-72` 主钩抛异常则全部子钩不装，且 cloud/notifyChange 两钩失败在用户日志里不可见（高德进程 FileLog 不落盘）；云控钩对 ride_walk_ongoing 直接 return "1" 篡改返回值迫使推送，高德若复用该 key 做其他分支影响面随之扩大；Foot Label 全量钩 setText 每秒数十次过拦截，内层 catch 静默，解析系统性失败时步行胶囊永不更新且无日志。
- **中-24 QQFreeMode 反射目标零候选 + 拦截体无 try**：`QQFreeMode.java:96-122`、`:518-560`。XOR 混淆名运行时单发命中，QQ 音乐一更新即整链失效（有日志、功能非关键）；广告拦截体没有内层 try 包住，签名漂移时 ClassCast/IndexOutOfBounds 直接冒泡进宿主调用栈，与全仓 fail-open 口径不一致。

### 状态与存储
- **中-25 saveAll 整表重写、无代次标记：旧快照可盖新值**：`SettingsStore.java:119-200`、`:214-349`。线程 A 先拼表（含旧值）后落盘即可把 B 的新值整表盖回（连无关键一起回滚），下一次 saveAll 才自愈；三副本顺序写中途被杀则新旧不一，readAll 按固定优先级取第一个非空、旧副本可永久遮蔽新副本。机制实锤，命中疑似。与高-10 同批修。
- **中-26 restoreToPrefs 无条件以文件覆盖 prefs**：`SettingsStore.java:581-755`，调用点 `MainActivity.java:722`（每次打开 App 都跑）。镜像陈旧/撕裂时开一次 App 就把 prefs 现值回滚；布尔解析「非 true 即 false」，值被截断成 `tr` 时开关被静默写成关、还发重载广播正式生效。与 v715「重启后变经典」同族，多了一个不重启的触发入口。
- **中-27 SystemUI 侧状态文件全是非原子截断写 + 懒加载只读一次**：`BubbleWindow.java:5495/5719/5985/4338/11962/2590` 等。写一半被杀 = 文件截断，解析器逐行跳坏行不崩，但条目静默消失且本进程永不重读：info_deleted 条目丢失 = 删过的票卡被 AI/识屏回递补回（v769 的「删卡复活」以存储撕裂形式复发）；ai_done 撕裂 = 重复烧 AI 请求。机制实锤，命中疑似（需强杀 SystemUI 压测坐实）。
- **中-28 AiBarButtonHook 私有解析器与落盘格式对不上 — Aicy 侧识别入口门恒开**：`AiBarButtonHook.java:237-258` 用子串 `=0` 猜镜像布尔值，而落盘格式是 `true/false`，contains 恒 false、mirrorOn 恒 true。设置里关掉文字/图片识别后，识屏栏「识别」入口仍出现仍可点。根因是绕开 readAll 自创解析器，属格式一致性问题，代码对账即可判定。
- **中-29（与 AI 区 F6 合并）AiMemory 存储层不设防**：`AiMemory.java:29-52`（load 单次 read 不循环，短读→解析失败→整本清空且无日志）、`:76-85`（save 非原子截断）；≤8/组只在 NS 替换路径执行，手动添加（MemoryActivity.java:141-165）不守上限；「3 天过期/办完删除」只有提示词、没有代码执法（since 由 AI 填写，保存前无日期过滤）；AI 回包漏给某组时该组被补空数组整组抹掉（NotificationService.java:4440-4466）。后果：记忆偶发整本消失、过期待办被傍晚巡检反复拿去提醒。

### AI 管线
- **中-30 信息核对链 AI 字段未逐字段验真即可落卡**：`NotificationService.java:6770`、`:~6920`；`BubbleWindow.java:~5330`。本链只有 `aiCardPlausible` 种类门（验原文里有该类硬证据），不验 AI 回的 title/sub/copy/event 是否逐字在原文——与手动/识屏链 assembleAiCard 的逐字段验真 + 四核心口径不一致。原文有任一单号，AI 幻觉的另一个单号、编造的发车时间都能落卡排提醒；LearnedRules 还会把误判沉淀成本地规则自我固化。门缺口实锤，触发需 AI 实际看错。
- **中-31 v809 first-reply-wins 在 NS 接收侧不完整（疑似）**：`NotificationService.java:3259-3330`。REPLY 分支对非 no-client 回包无条件覆写 slot 再 countDown，无「已定案」守卫；第一包落锤后、等待线程读 slot 前，第二包（哪怕是 err 包）可覆写结果。窗口很窄，偶发摘要/打标莫名失败，难复现。借道侧闭嘴 + PONG 口径两半是完整的（见 SOLID）。
- **中-32 多 Aicy 进程重复执行同一 ASK（疑似）**：`AicyBorrow.java:260/337`。借道侧无 id 去重，每个持客户端的 Aicy 进程各跑一遍完整 LLM 调用，NS 只取一份、其余白烧，免费额度按进程数倍增，并放大中-31 的覆写竞态；借道侧 120s 流式等待比 NS 的 90s 还长，NS 超时回退后借道仍把调用跑完广播一份无人收的 REPLY。取决于真机持客户端进程数。

### 设置 UI 与更新
- **中-33 更新检查零节流 + 弹窗不去重**：`MainActivity.java:1237`、`UpdateChecker.java:91-115`。每次 onCreate（含模式切换 recreate）都打 GitHub API，有新版每次都弹 dialog（notifiedCode 只去重通知不去重弹窗），点「稍后」下次打开立刻再弹；GitHub 未认证限额 60 次/小时，高频开关 App 可打满后静默失败。
- **中-34 Aicy PONG/测试接收器不在 onDestroy 注销**：`MainActivity.java:2660-2940`、`:650-656`。检测/测试窗口内退出页面，接收器与 Handler 继续持已销毁 Activity 最长 30 秒，超时回调还会对死页面按钮 setText/弹 Toast。不崩（处处 try 兜底），同文件 silenceFlushedReceiver 有注销，证明是遗漏非约定。
- **中-35 下载线程强持 Activity + 全局 static 取消标志（疑似）**：`UpdateChecker.java:322`、`:341-488`。下载不绑生命周期，旋转/退出后线程仍写文件、完成后拿旧 Activity 起安装；static 取消标志全类共享，一处取消误伤另一处；两入口并发可同写一个 .part 互相踩坏，再叠加高-9 的无校验，坏包直接进正式文件。概率低，代码路径成立。
- **中-36 经典外观滑杆每 tick 发一条 APPEARANCE 广播**：`MainActivity.java:9440-9507`。十余根滑杆共用此 builder，拖动中每个 progress 变化一条广播、SystemUI 每条重排一遍；同文件轻气泡位置滑杆明明做了 ≥0.003 节流（注释自陈怕广播风暴），两处口径自相矛盾。App 侧无落盘放大（松手才落盘，这点是对的）；SystemUI 侧开销疑似。
- **中-37 App 侧三个导出接收器无发送方校验**：`MainActivity.java:659-682`、`:2684-2880`。伪造 TEMP_SILENCE_FLUSHED 最多假触发一次退出动画；伪造 AICY_PONG 可让状态行假报「已连接」（仅展示、无功能门）；伪造 AICY_REPLY（id 为时间戳、可预测性中等）可让「测试连接」假报成功。当前无一处能改设置或外发数据，故中偏低；但与高-4 同属一个模式，将来有接收器据广播落盘/外发即升级。

### 隐私与闹钟
- **中-38 面板行完全不走 PrivacyMask + 时光机行露码**：`BubbleWindow.java:9990-10052`、`:9214-9216`、`:3781`。buildLightRow 标题/正文原样 setText：① maskApps 开时普通通知在面板行全明文（经典侧 CapsuleView 有完整处理）；② 主列表特意跳过带码条目，时光机列表不过滤，而 lightPushRecall 不排除带码通知——被删进时光机的验证码在时光机行里明文露码。与高-8 同族同批修。
- **中-39 精确闹钟权限从未校验/引导**：`InfoRemindReceiver.java:83-97`、`MorningReceiver.java:118-123`；全仓无 canScheduleExactAlarms。targetSdk 34 下该权限默认不授予，setExact 抛异常后静默降级 inexact，Doze 下发车/起飞提醒与早报可迟到，且 App 内无任何提示引导用户去开。机制实锤，迟到幅度依 Flyme Doze 实现属疑似量级。
- **中-40 信息卡提醒广播入口可伪造/取消（同高-4 模式串）**：`NotificationService.java:3167-3192`，发送方隐式广播无 setPackage。任意 App 发 INFO_REMIND 可排假行程提醒、发 INFO_REMIND_CANCEL 可取消真实提醒。根治在高-4 的统一治理，单修此处不彻底。

### 文件与日志（跨区合并）
- **中-41 FileLog 每行同步写 4 个文件、压在调用线程（含 SystemUI 主线程）**（01-中3 + 03-#8 + 05-S6 合并）：`FileLog.java:96-135`。每行 = 4 路径各一次 open/append/close + stat，持进程内静态锁；BubbleWindow 260 处、NS 121 处调用点，高峰时日志 I/O 直接压主线程帧路径。跨进程面：LOCK 跨不了进程，2MB 上限靠「查长→删整文件」，多进程竞态可把别家刚写的新行陪葬，出事时最需要的历史恰好可能被轮换删掉。机制实锤，卡顿量级**疑似**（需 systrace 对账）。
- **中-42 FeatureFlags.load 逐键 readAll 是 I/O 放大器**：一次 load ≈ 60+ 次全文件打开解析，AppRules/SceneExceptions/SoundRules/GamePackages/TempSilence 各自 load 再各读一遍，InCallUiHide 每次来电还整表重读两次。镜像只有几 KB，绝对量不大；与高-10 合并修（一次快照）可同时解决。
- **中-43 手动识别结果等待无整体截止的链外一环**：与高-3（NS 侧 3 分 48 秒）配套的 SystemUI 侧面——结果广播无请求序号已列中-15；此处补记：借道 90s 等待本身是现状（砍到 15s 的提案未定版，本次仅记录不评判），但「第一腿判死后第二腿再等一遍借道」属链路结构问题，与总截止无关，建议随高-3 一并处理。

---

## 低severity（44 条）

### BubbleWindow 生命周期
- **低-1** init() 首次 addView 失败无重试：`BubbleWindow.java:757-760`、`:891-901`。瞬时失败后 app 已赋值挡回所有后续 init，root/pile 无补挂路径，该 SystemUI 进程内模块整体不可见直到重启。概率低。
- **低-2** applyPersistentWindowTypes 对 root 换型失败无恢复：`BubbleWindow.java:695-720`。双重失败时 windowAdded 仍为 true，root 不像 pile/小签有自愈重挂，经典胶囊坞永久消失到 SystemUI 重启。极小概率。
- **低-3** 音乐 LED 窗类型写死 OVERLAY 且 params 首次定格：`BubbleWindow.java:1263-1300`。锁屏时 LED 大概率在锁屏下层不显示——若产品预期锁屏也要跑马灯即缺陷，预期只在解锁态亮则无问题，待 wei 口径。
- **低-4** 逐帧/逐绘小额分配：`SilenceAnim.java:234-252`（每帧 new LinearGradient）、`BubbleWindow.java:8013-8055`（放歌逐帧 new float[3] + setColors）、`:10668`、`:15431`、`:29571`（onDraw 内 new Paint/RectF）。量级小，记录备查。
- **低-5** 信息卡/时光机落盘与懒加载在主线程同步做：`BubbleWindow.java:5495`（全量重写、约 20 个主线程调用点）、`:5554`、`:5877`、`:2162`（persona 每次闪/重建 stat + 主线程解码裁图）。文件小、常态无感，与中-41 同源合并治理。
- **低-6** showManualCard 的 catch 清句柄（中-1 小号版）：`BubbleWindow.java:30023-30070`。addView 后、赋值前抛异常则卡已上窗但句柄被清、45s 兜底未挂，悬浮卡永久留屏且挡操作。概率很低，属同一坏模式，建议随中-1 一并改序。

### 轻气泡状态机
- **低-7** 低核心挂起 45 秒兜底可被同 key 更新无限续杯（疑似）：`BubbleWindow.java:4877-4917`。源应用周期性更新同一通知时 AI 已沉默、兜底被不断推迟，卡迟迟不落，直到更新停 45 秒。
- **低-8** 指纹并卡更新不刷新 createdAt：`BubbleWindow.java:4780-4812`、`:28680-28720`、`:12770-12782`。改签/改时间后的票按最初创建序排页，打开面板初始页不是它；同刻并列的页序与注释宣称的固定次序不完全一致（仅同刻可见，无功能伤害）。
- **低-9** 角标计数 = 收纳栈原始条数，与面板可见行数系统性不一致：`BubbleWindow.java:7986-7992`。栈里含已成卡的源通知与码条目（在分页里），角标 9+ 时普通列表可能只有 2 行。属口径选择（未处理总数），但无任何一处向用户解释差额。
- **低-10** 心语刷新写 lightAiLastFlashAt 殃及摘要静默判定（疑似）：`BubbleWindow.java:12097-12107`、`:4545`。心语闪后 2 分钟内到达的新摘要会被判「recent flash」静默采用、不再边缘闪，用户从未见过其内容。
- **低-11** lightTodayLineSeen 只写不读的死状态：`BubbleWindow.java:2099` 等三处写、零读取。v801 后让路机制已废，此旗残留易误导维护者，建议清理（仅记录）。
- **低-12** 经典场景队列上限淘汰无声：`BubbleWindow.java:1628-1643`。超 20 条 FIFO 丢最老一条，无日志、不进回看/时光机；轻气泡同队列丢的条目从未进过栈，无兜底。

### NotificationService
- **低-13** selfCancelledKeys 是死字段：`NotificationService.java:241` 声明后全文件无读写。onNotificationRemoved 分不清自撤与用户划掉，目前各分支恰好幂等未出事；将来给 removed 加「用户主动清除」语义会先踩到自撤回声。
- **低-14**（与 05-S16 合并）NS 多张去重 Map 永不淘汰：`NotificationService.java:232-237`、`:895-927`（lastPostTimeByKey/lastTitleByPkg/lastTextByPkg/lastShownAtByPkg/lastSummarySenderAt 只 put 不 remove）。同文件其余表都有修剪，这几张漏网；周级进程才显形。附带：NS 重建后内存去重全丢，靠重连播种补活跃通知基线，已消失的历史指纹无从恢复，短时内同内容新通知可能被当首发再弹一次，属可接受权衡。
- **低-15** Aicy 应答槽 slot[3] 超时路径无 happens-before 保证（疑似）：`NotificationService.java:3279-3308`、`:4790`。ping 等满超时后读 slot[3] 与广播线程的写之间无同步原语，极端时序可把已到的 ok=true 读成旧值、误判借道死亡。概率低、后果轻。
- **低-16** handleAiAnalyze 在广播主线程做解密与位置采样：`NotificationService.java:4902-4931`。单次成本不大，与中-10 的重复接收器叠加后成倍放大。线程纪律瑕疵，非现行故障。

### Hook 层
- **低-17** LightQsMediaSuppress 已卸载但类内留雷：`LightQsMediaSuppress.java:57-99`。done 无条件置位、attach 时吞全部媒体数据；v566 已不再安装、当前无影响，将来复活须先修。
- **低-18** 启动器分支 onCreate 钩安装失败完全静默：`XposedEntry.java:218-241`。其余五分支同位置都有 log 留痕，唯独此支吞掉；概览让位整体失效时用户日志只能看到 probes=0，看不到原因。
- **低-19** OcrDirectProbe 取字解析靠单字母字段 + toString 兜底：`OcrDirectProbe.java:271-306`。Aicy vision 库改格式即返回空串，上层当「识别到空」转发，失败与真空结果不可区分。爆炸半径限于机会主义 A 路。
- **低-20** ImmersiveSceneGuard 800ms 轮询读前台：`ImmersiveSceneGuard.java:227-438`。每轮 getRunningTasks + PM 查询无缓存，常驻小成本；新版系统收紧时 fail-open 恒 false（场景永不触发，方向安全）。
- **低-21** 崩溃哨兵双层静默边角：`XposedEntry.java:52-76`、`AicyCrashGuard.java:51-84`。prev 正常不为 null 故实际无碍；哨兵自身 FileLog 写入被 catch 包住，落盘失败时哨兵等于不存在且无痕迹。Aicy 侧有 stash 兜底，口径较好。

### 状态与存储
- **低-22** 跨进程读 journal/light_mirror 的撕裂读被解析器吞掉：`MainActivity.java:6255` 等。读到写者半截行时逐行校验丢弃，偶发少几条/漏计一条，无日志，下次刷新自愈，视觉闪烁级。
- **低-23** info_cards.txt 无条数上限、无事件时间的卡永不过期：`BubbleWindow.java:5554`。eventTime==0 的快递/账单卡无任何过期路径，内存表无容量检查，靠 id 去重与手删兜底，增速慢但老卡无限期占分页与文件。
- **低-24** LearnedRules 用 mtime 单独做缓存键 + 非原子写：`LearnedRules.java:27-53`、`:100-130`。同 mtime 改写读旧表；撕裂一次解析失败返回空表，随后 learn 以空表为基底覆写，已学规则一次丢光。上限 30 条 FIFO 已核实。单写者为主，故低。
- **低-25** journal 清理触发苛刻 + 单日文件无上限：`BubbleWindow.java:2682-2760`。prune 只在跨天追加时触发，连续多日无新通知时超期文件一直躺着（按日期点名读，不受害，仅占空间）；单日逐条追加无封顶，重度用户一天可观。
- **低-26** TempSilence 的 t.source 在 restoreToPrefs 白名单外：`SettingsStore.java` t. 分支不认 source 字符串，重装恢复后静默来源标记丢失（影响退出动画收据路由），状态本体无恙。
- **低-27** OcrTextCache 与「LRU 200」说法对不上：`OcrTextCache.java:62-66` 实为单槽易失缓存（真正的 200 LRU 是 NS 歌词文件缓存，已核实达标）；`cacheSeq++`（:118）volatile 非原子自增，并发可丢增，最坏本次识别回落老链路；freshText() 已无调用方（死方法）。

### AI 管线
- **低-28** 早报 prep 超时后双份 REPORT（疑似）：`MorningReceiver.java:629`、NS handleMorningPrep。NS 多段串行 AI 调用总时长可远超 75s 超时，规则版先亮相、AI 版几分钟后覆盖重闪一次。仅 AI 普遍超时时发生，低频。
- **低-29** 日期/时间「数字序列等价」验真可被跨界数字串蒙混：`InfoParse.java` verifyMode（~1493）。bodyDigits 全文数字拼接后子串放行排在更严的分量比对之前，长数字串拼接处可凑出不存在的日期。仅限 date/time 两类字段且仍需过四核心与种类门，属 v805 已知松紧权衡，记录备查。
- **低-30** AiKey 加密失败静默退回明文落盘：`AiKey.java:57-72`。KeyStore 不可用的设备上 Key 明文存 prefs 且用户无提示（注释自承「功能优先」）。decrypt 失败返回 "" 的行为是对的。
- **低-31** 图片识别链字段先天不可验真（定版备案）：`InfoParse.java:1924`。图片无原文，只过格式门 + 四核心，AI 看错一位单号数字格式仍合法即可落卡。此为 wei 定版口径（v802）非缺陷；仅建议 UI 信任等级与文本链区别对待（现状未区别）。

### 设置 UI
- **低-32** 配置导入/导出 + GitHub 云端备份确认未实现：全仓检索零命中，与「预览已批、排队未开工」口径一致。现存本地镜像为明文、644 世界可读，含全部功能开关与应用规则（已核查不含 AI Key，这条边界守住了），任何能读公共存储的 App 可窥配置。
- **低-33** buildLightShell 整套死代码留树：`MainActivity.java:6046-6200+` 定义零调用，onPause 还在对恒 null 的接收器走注销分支（:1481-1495）。v594 停用决策有注释自洽，非故障；风险在后人误接线与维护成本。
- **低-34** RGB 取色弹窗滑杆无数值读数：`MainActivity.java:5739-5760`。注释称「标签+滑杆+数值」，实现只有标签+滑杆，拖动只能看预览块猜数值；双向同步/确定才落盘本身是对的（见 SOLID）。
- **低-35** 开关视觉状态只在建页快照、onResume 不全量对账（疑似）：`MainActivity.java:8950`、`:1498-1510`。后台期间 prefs 被其他路径改动再切回，个别开关点位/置灰可与 prefs 短暂不符，直到 recreate。仓内并发改 features 的路径很少，故低。
- **低-36** 子 Activity 主线程小 IO 与全量行构建：`MemoryActivity.java:33-45`（onCreate 主线程读记忆 JSON）；AppRules/SceneExceptions 应用列表后台加载是对的，但回主线程一次性构建数百行含图标，首帧后可能一段卡顿。

### Manifest / 构建 / 杂项
- **低-37** 构建脚本版本戳靠 sed 锚定旧值、无断言：`build/build830.sh` 2b 步。apktool.yml 版本漂移时 sed 静默不匹配，产物文件名是新版、内里 versionCode 却是旧值；同段注释还停在 2.4.5/538，与实际 sed 内容对不上，漂移已在发生。
- **低-38** allowBackup=true 且无备份排除规则：`AndroidManifest.xml:15`。AI 记忆本（习惯、家的位置）、功能 prefs、状态文件为明文，会随系统云备份/换机迁移被复制；AI Key 是 KeyStore 密文，备份无钥匙不可解，没问题。备份通道是用户自己的账号，故低，但值得知情。
- **低-39** RecognizeActivity 导出面偏宽：`AndroidManifest.xml:47-53`、`RecognizeActivity.java:56-108`。ACTION_SEND 是分享本意，但 ACTION_INPUT/ACTION_SCREEN 两条内部分支同样对外可达，且转发文字用隐式广播可被同 action 注册者截听。骚扰级 + 少量额度消耗面。
- **低-40** QuietRulesActivity 是已下线死代码仍编译进包：整文件 + `MainActivity.java:1805` 注释自证（v528 已撤 Manifest 与入口）。不可达，仅占体积、误导审计。
- **低-41** CapsuleView 跑马灯未设无限重复：`CapsuleView.java:948/967` 标题/正文 MARQUEE 默认只滚 3 遍停住，歌词行（:988/:998）明确设了 -1 恒滚动，同文件两种口径并存，观感不一致（疑似非预期）。
- **低-42** InfoRemindReceiver 小瑕疵三则：`InfoRemindReceiver.java:54-60/165/179`。① requestCode 与通知 id 都用 id.hashCode()，两卡碰撞时后排提醒覆盖先排（多卡同日出行正是并存场景）；② 开机重排时已过事件只跳过不删，prefs 永久留存（量极小）；③ 触发时刻已过但事件未到时只存清单不排闹钟（如事件在 30 分钟后、提前量 60 分钟），提醒永不触发且无提示。
- **低-43** 绘制路径小分配 + MusicLedView 缺 detach 兜底：`EdgeBorderDrawable.java:114/146-168`（draw 内 new Path/RectF）；MusicLedView 无 onDetachedFromWindow，同类 View 都有——目前唯一移除路径先 stop 再 removeView，实际不可达，属防御性缺口。
- **低-44** 元数据文案陈旧 + 权限备注：`AndroidManifest.xml:17` xposeddescription 与 module.prop 仍写 2.0 首版口径，LSPosed 里易让用户误判装错包，无功能影响。权限面经核：QUERY_ALL_PACKAGES 为 v505 用户知情取舍、REQUEST_INSTALL_PACKAGES 与自更新用途相符、只要粗定位属克制，其余权限均有对应功能（详见底稿 08-L4）。

---

## 已验证 SOLID（按区汇总，详情在各底稿）

- **窗口层**：v557 摘窗协议（摘失败保留句柄等下次）被面板/菜单严格执行；菜单淡出有 260ms 身份看门狗；全部窗口 added 标志纪律 + wm 调用全 try 包裹，未发现无守卫的 updateViewLayout；三个自续期 tick 都以状态谓词收尾，无无限空转；呼吸动画生死绑定单一收口；换型实现本身正确（只改 type、失败退回旧类型重挂），问题只在名单不全。
- **轻气泡状态机**（12 项验证）：角标 v632 门落实干净；栈空隐藏 vs 常亮四空判定正确；入栈同 key 去重 + 溢出进时光机不静默丢；自家 AI 通知双层认亲断自循环；下载退休视图/数据分离、退休不进 dismissed 可自愈；四核心挂起的五路作废齐全；已删名单四条落卡路拦截齐全；面板排序/分区定版落地；分页器会话语义（开面板停最新页、停留页认回）正确；共享槽 v801 规则单一且落盘可恢复；摘要闪优先级续闪 + 12 秒看门狗不误杀；经典组钉住排序口径一致。
- **NotificationService**：Aicy 借道仲裁（v809）多实例抢答处理正确、pending 三路 remove 无泄漏；BYOK 超时齐全、摘 thinking 重试一次无风暴；验证码红线在 OCR 链是 NS+SystemUI 双层把关；广播前六层去重过滤；重连播种不重弹存量；AI 结果带 seq 防迟到 + via/miss/model/ms 全套记账；通话状态机防呆细致。
- **Hook 层**：InCallUiHide 三钩独立重试安装（5s×24）是全仓安装韧性最好的一处、yield 全现读已确认；CallNotif/BannerSuppress 重载遍历口径；主钩装不上不抛不置位、广播降级自动继续；LandGestureMonitor 失败回退契约逐字回退现状（问题只在成功后存活监测）；AiBarButtonHook fail-open 纪律（双合认人、失败放行原键）；Amap/Bus 安装状态广播回 SystemUI 落盘；XposedEntry 进程级幂等（接收器静态单例 + 先注销后注册）；全仓 proceed 纪律经 grep 核对无重复 proceed、无参数回写型钩。
- **状态存储**：readOne/readAll 容错解析（坏一份不崩）；readTextRobust 双路超时 + 状态分类；restoreToPrefs 分型白名单（ClassCast 教训已系统性防住，问题只在布尔新鲜度）；规则四件套「commit 后广播 + 广播自带全量」是送达模范；GamePackages 拉取防毒化（坏下载绝不清空旧缓存）；info_* 落盘格式（制表符 + URL 编码 + 字段数门槛）天然防污染。上限逐项对账达标：light_ai_done 50 FIFO、info_deleted（24h/7d/200）、info_timemachine 200、journal 7 天滚动、歌词缓存 200 真 LRU、LearnedRules 30 FIFO、FileLog 2MB/路径上限。
- **AI 管线**：**Key 安全专项全过**——唯一落盘点写前必经 AES-GCM 加密、Key 只进 Authorization 头不进 URL、全仓 FileLog/广播/状态文件零命中、HTTP 错误分支只记状态码丢弃错误体、decrypt 失败返空不误发；v809 借道闭嘴 + PONG 口径两半完整；心语自循环修复完整（生成源只剩闹钟 + 首建一次性催生）；文本验真体系成套（逐字/等价/词元/四核心/种类门/code 原文命中）；请求去重成体系（done-sig 落盘 + 在途 90s + seq）；三条闹钟链 requestCode/action 各异 + 覆盖式重排无重复；AiPrompts 兜底回默认词且改词改不坏解析骨架；早报 prep 任何成败都回 REPORT 不开天窗；mergeTodos 有代码侧执法（判重/≤40 字/≤8 条）。
- **设置 UI**：AI 风险告知 10 秒门经专项核查无绕过无死循环（含 aiSave 重广播、子开关整树禁用两条旁路）；开关拨动 commit 同步落盘、视觉按同一值重绘无分歧窗口；面板/位置滑杆均松手才落盘、拖动有节流（放大在 saveAll 本身与经典外观广播，已分别立案）；子页面重活走后台线程；RGB 取色器双向同步防回环、确定才落盘；更新永不静默安装、全链保留用户决定权；快捷方式入口不携带外部数据。
- **Manifest/构建**：NotificationService 声明由 BIND_NOTIFICATION_LISTENER_SERVICE 守门，是唯一正确写法；其余组件全 exported=false、无深链接；ApkFileProvider 只读单目录 + canonical 前缀校验双重防穿越；LSPosed scope 恰为预期 6 包不多不少；构建脚本有防重复 dex 与验签步骤；PrivacyMask 在 CapsuleView/消息提醒/复制 Toast 等路径覆盖完整（缺口只在轻气泡面板行与码卡原文行，已立案）。

---

## 建议修复顺序（仅建议，未动手）

1. **红线与通话安全**：高-1（验证码门补齐手动链）→ 高-2 + 高-3（来电钩现查 incoming + 紧急豁免；需 wei 先真机外拨一通确认触发面）。
2. **用户天天见的**：高-7（删卡复活，一行摘栈）→ 高-8 + 中-38（打码同族两处）→ 高-13（音乐藏匿补门，与第一部分总开关修复同批）。
3. **广播治理一揽子**：高-4 + 高-5 + 中-37 + 中-40（签名权限/显式投递统一改造，含 contentIntent 不外发）。
4. **keepOriginal 补全**：高-6（13 分支统一过现读门；群组摘要类先等 wei 定口径）。
5. **存盘与日志**：高-12（saveAll 后台化 + waitFor 超时）→ 高-10 + 中-25/26/42（原子写 + 快照读 + restore 新鲜度）→ 高-11（FileLog 版本戳，按规格三行改动）→ 中-41（FileLog 降为单文件或异步）。
6. **更新链**：高-9（size 校验 + 坏包不复用）+ 中-33（检查节流/弹窗去重）。
7. **其余中低**：按区拣取——中-1（面纱看门狗，照菜单样板）、中-2（充电窗进换型名单）、中-3（舞台息屏硬摘，先等真机确认）、中-10/11（NS 接收器注销与 ready 置位顺序）、中-20/21（Aicy/高德锚点与进程门，属抗版本漂移的长线活）、高-14（手势监听存活心跳）可随手势相关版本一并做。

## 附：计数对账

| 区 | 底稿 | 高 | 中 | 低 |
|---|---|---|---|---|
| 01 BubbleWindow 生命周期 | 01-bubblewindow-lifecycle.md | 0 | 4 | 6 |
| 02 BubbleWindow 轻气泡状态机 | 02-bubblewindow-light-state.md | 1 | 6 | 6 |
| 03 NotificationService | 03-notificationservice.md | 4 | 8 | 4 |
| 04 Hook 层 | 04-hooks.md | 4 | 8 | 5 |
| 05 状态与存储 | 05-state-storage.md | 3 | 7 | 8 |
| 06 AI 管线 | 06-ai-pipeline.md | 1 | 5 | 4 |
| 07 MainActivity/UI | 07-mainactivity-ui.md | 2 | 5 | 5 |
| 08 Manifest/构建/杂项 | 08-manifest-build-misc.md | 1 | 3 | 8 |
| **合计（原始）** | | **16** | **46** | **46** |

合并说明：高-12 = 05-S3 + 07-H1（同根）；中-41 = 01-中3 + 03-#8 + 05-S6（同根）；中-29 = 05-S9 + 06-F6（同对象）；中-7 吸收 05-S13；低-14 = 03-#14 + 05-S16；高-15 与中-43 为跨报告/跨条索引，不占新计数。故正文条目为高 15 · 中 43 · 低 44 = 102。

另：开关链问题（总开关不清存量、NS 侧 notif/musicVideo/lightMode 冻结、v370 放行豁免缺失、僵尸键等）见第一部分 SWITCH-AUDIT-v829.md，本报告除高-15/高-13 索引与旁证外不重复计数。
