#!/bin/bash
# v756: 只修分页机票页两处（wei 00:17 截图实测）：
# ① 登机口竖排——机票/火车票票面页的「日期+口」
# 行里，日期与口两个 WRAP_CONTENT 子视图并排，
# LinearLayout 宽度不够时先挤最后一个，登机口
# 被压成逐字竖排。改：有口时日期段改带权（0dp+
# weight 1）单行省略收缩、口段 setSingleLine
# 保底整词，宽度先让给口段，两页同治。
# ② 出发时间「漂移」核查结论（代码全线核完，
# 本版无代码改动）：eventTime 全程绝对值——
# InfoParse.buildTime 按原文绝对日期时间拼、
# 落盘 p[7] 原样回读、同票合并（v606 改签并
# 卡）用新短信的绝对时间覆盖、AI 只在本地无时
# 间时补、提醒闹钟 = eventTime-提前量。倒计时
# 在 buildPagerFlightTicket 里每次重建以
# eventTime-now 现算。00:17 的「漂移」实为
# TestNotify 样例在点击时现算 now+75 分钟写进
# 文案：23:46 点→01:01，00:16 重测 v753 再点
# →01:31，同指纹并卡更新原卡（设计行为）；
# 两张截图都拍在发送后约 1 分钟，倒计时同为
# 1 小时 13 分，看着像冻住。累积 v564-v755。
# 未 commit/push。
# ---- 以下为 v755 头注（存档）----
# v755: 系统文本选择栏加煤气泡「识别」入口（wei
# 定版：「不如在这里加个我们的」「本身系统已经
# 识别好了」；wei 实测 v754 时选择栏里没咱家的
# 入口——PROCESS_TEXT 注册其实 v647 就在，只是
# 挂在 RecognizeActivity 上、label 还是
# 「flymebobo 识别」且下游走悬浮卡手动管线）。
# 本版三件事：
# ① Manifest: RecognizeActivity 的 label 改
# 「识别」、显式 android:icon=@mipmap/
# ic_launcher（煤气泡图标）——标准文本选择栏
# （短信/订单页等）里就是咱家的「识别」。
# Activity 本就透明中转、onCreate 交活立刻
# finish、不进 App 界面，口径不变。
# ② 下游换「收」的口径：PROCESS_TEXT 在
# RecognizeActivity 里改发新广播 ACTION_
# PICK_TEXT（分享 ACTION_SEND 仍走原
# ACTION_MANUAL_TEXT 手动管线，不动）；
# SystemUI 新 BubbleWindow.onPickedText：
# 本地规则先认（InfoParse.tryParse + extract
# Code）→ 认出票/码照识屏链口径落卡进面板
# （landOcrInfoCard/landOcrCodeEntry）+ 发
# 新通知告知（sendOcrCardNotice）；本地没认
# 出才托 OCR 专线 AI 兜底（ACTION_OCR_AI_
# RECOGNIZE，结果走 onScreenOcrAiResult 同
# 一套落卡）。验证码红线不变：本地能收则收、
# looksLikeOcrVcode 命中整段不外送 AI。
# manualRecognize 开关仍在 RecognizeActivity
# 入口把门（关了 Toast 提示并 finish）。
# ③ 与 AiBar「识别」钮分工不变：那个管整屏
# OCR 缓存，这个管选中段。累积 v564-v754。
# 未 commit/push。
# ---- 以下为 v753 头注（存档）----
# v753: 分页区条目型页全部两行独占（wei 定版：
# 「都设计成2行吧」+ 预览 qi-ta-qia-pian 点准三
# 类、hui-gu 点准回顾两页、wei 亲口补验证码/取
# 餐码同等待遇）：
# ① 取件码/快递/账单从其余行程页拆出单页（与
# 火车票/机票 v751 同等待遇）：快递票面页（左
# 栏公司简称大字、右栏运单尾号+状态词+物流一
# 句、并入码段仍在卡内底部、底部到达时间+删
# 除）；账单票面页（左栏金额大字、右栏银行·账
# 单名+附带信息、底部日期时间+删除）；取件码
# 页（左栏码大字、右栏驿站名/货架位、底部来源
# +出示大码/复制+删除）。关键字段门：快递要公
# 司+单号、账单要解得出金额，解不出退回其余行
# 程页走紧凑行；字段有才排、不编造。
# ② 验证码/取餐码也独占一页、与取件码同图纸：
# 验证码左栏码大字、右栏来源应用+真实倒计时
# （原文有有效期才排，注册码卡同一套 tick）、
# 底部复制+到达时间+删除，打码口径照旧；取餐
# 码右栏店名+取餐口/柜号（有才排）、底部来源+
# 时间+删除。未并入卡的码条目至此全单页。
# ③ 昨日回顾/周总结页改票面式两行版（替换长
# 文页）：左栏大字（回顾=昨日已处理，today_
# handled.txt 日期验真下发，取不到退收纳总数
# 并改标「收纳」；周总结=上周收纳总数——已处
# 理无按周存档），右栏正文最多两行（AI 缺失
# 时规则版句天然退回），下行统计（回顾：收纳/
# 待办有哪项排哪项，时光机无按日数据不排；周
# 总结：最忙周X/高频应用，统计现算下发），底
# 部日期/周期+看全文（点卡展开 v742 长文全
# 文、带收起）。统计走 MorningReceiver 现有流
# 水管线新下发 digestStats/weeklyStats，NS 透
# 传（待办数在待办合并处追加尾段）。早报页/
# 下载页/分页关旧摆法/v750 时间上下行/v749
# 横屏锚点不动。累积 v564-v751（v752 未出）。
# 未 commit/push。
# ---- 以下为 v751 头注（存档）----
# v751: 行程拆页——火车票/机票各自独占外层分页
# 一页（wei 定版：「火车票这个单独站了2行之后
# 其他的就不要和他一起占了」「机票也设计一下，
# 也是2行」）：
# ① 拆嵌套：删 v748 的 TicketPagerView 与
# buildPagerTrainGroup、停留页 lightTicket
# PageIdx；PagerSpec 加 card 与 key（票页
# key=kind:卡id，停留页精确认页，lightPager
# CurKind 存 key）。collectPagerPages 分流：
# 能解出区间的火车票、能解出航段的机票各成一
# 页（时间戳 = max(createdAt, codeTime)，与其
# 他页一起 newest-first 排序）；其余行程条目
# （解不出的票/快递/账单卡/独立取件码）合为
# 「trip」一页，时间戳取其内最新；只有票时不
# 出空的其余行程页，反之亦然。
# ② buildPagerTripPage 只剩其余条目（码在前、
# 卡随后，纵排两行口径不变）；票页不套
# ScrollView，分页器按票面自身高度量（独占整
# 页、按 2 行计的效果）。
# ③ 机票票面式 buildPagerFlightTicket，与火
# 车票 B 同构：左栏航班号大字（栏宽放宽到
# 80dp，防 JD5712 这类 6 字符截断）+「航班」+
# 日期词；右栏出发/到达地对排、全名不截断，
# 起飞时间贴出发侧下方（到达时间 InfoParse
# 没解析——整段不排、不编造）；完整日期（带
# 星期）与登机口单独一行；座位与「距起飞」倒
# 计时（文案沿用信息卡的算法）收底部行，删除
# 入口保留。解不出航段的机票退回紧凑行、留
# 在其余行程页（flightRouteOf 反解标题「航班
# 号 · 出发 → 到达」，无航段返回 null）。
# 今日卡头部行程提示、行程时间戳来源等数据
# 管线不动；分页关旧摆法、v750 时间上下行、
# v749 横屏锚点不动。累积 v564-v750。
# 未 commit/push。
# ---- 以下为 v750 头注（存档）----
# v750: 收纳行时间呈现改版（wei 定版：「标签后
# 面的通知时间显示具体通知时间」「把时间换个地
# 方」「和标签上下行」「就上下行吧」）。只改
# BubbleWindow.buildLightRow 右端：原来 [标签
# chip][相对时间「刚刚/N分钟前」] 并排，改为竖
# 向小栈——上行标签 chip、下行具体时间（新
# lightClockText：HH:mm，跨天加「M月d日 」前缀），
# 11sp 灰字、右对齐、两行间隔 2dp，不再用相对时
# 间。时光机行与收纳行共用 buildLightRow（recall
# 参数区分），不打标、栈里只有时间一行，样式自
# 然一致。码卡片/分页码卡头/今日卡等其他
# lightAgoText 调用点一律不动；行高因此略增属
# 预期，列表封顶 5 条、长按菜单、左滑不变；经典
# 模式不动。累积 v564-v749。
# 未 commit/push。
# ---- 以下为 v749 头注（存档）----
# v749: 横屏呼吸灯钉死左上（wei 定版：「横屏呼吸
# 灯，给他固定显示，在左上角，再往上一段，不贴
# 紧」）。只改横屏锚点，竖屏一字不动：
# ① 横屏判定 lightLandscapeNow()：窗口管理器边
# 界宽>高（与 v711 落位同源）。实际方向
# lightDotRightEff()：横屏恒左、竖屏照设置——
# applyLightDotPos/光晕/角标/细条带四处落位共用，
# 小签与细贴边两形态同口径。
# ② 横屏锚点：lightDotParams.x=离左 10dp（悬浮
# 不贴边；面板卡离边 14dp 的量级、灯小略收），
# 签顶离顶 56dp（y=56-触摸扩区 12）——比竖屏上
# 档 0.16 换到横屏高约合 73dp 再往上提一段，又
# 不顶角。横屏不吃 lightDotY 自由停放、不吃档位。
# 横屏挖孔在长边中段（离顶约半屏高），56dp 处
# 与之不相干；窗口本就 CUTOUT_MODE_ALWAYS。
# ③ 横屏不解锁拖动（armDragRunnable 守卫）+
# persistLightPosFromDrag 横屏不落盘：钉死锚点，
# 且防横屏屏高算出的比例污染竖屏自由停放。
# ④ 光晕 x 同步离边 10dp；细条带 gravity 在落位
# 时顺带对齐（旋转立刻跟上）。显隐/呼吸/常亮/
# 栈空隐藏/手势方向/面板锚点（读 dotLiveY 自动
# 跟随）一律不动。旋转切换走 v711 既有回调重落位。
# 未 commit/push。
# ---- 以下为 v748 头注（存档）----
# ---- 以下为 v747 头注（存档）----
# ---- 以下为 v746 头注（存档）----
# ---- 以下为 v745 头注（存档）----
# v745: 今日卡内部版式三调整 + 音乐卡单独（wei
# 碎片定版）：① 摘要与行程换位——今日卡内今日一
# 句（摘要框）移到分页区之上（头部→今日一句→分
# 页区）。② 分页区不钉死高度——取消 v742 的
# 114dp 固定高，LightPagerView 按当前页实际条数
# 自适应：可视高 = min(条数, 2) 行（列表页累前两
# 条行高，长文页标题+正文前两行），不够两条就一
# 条高、不留白，多的页内纵向滚；0 条不建页（原
# 口径）。③ 音乐退出分页区恢复独立卡——collect
# PagerPages 不再建音乐页，rebuildLightPanelRows
# 两种摆法都在今日卡正下方挂 buildLightMusic
# Card（普通通知列表之上），内容行为沿用、不受
# 「最多两条」影响；分页区只剩行程/下载/早报/昨
# 日回顾/周总结五类页。其余（最新页排序、计数沉
# 底、全部清除贴卡下、常驻完整形态、总开关）全
# 部不动。累积 v564-v745。
# 未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v756-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb756-classes /tmp/bb756-dex && mkdir -p /tmp/bb756-classes /tmp/bb756-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb756-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb756-classes && $JDK/bin/jar --create --file /tmp/bb756-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb756-dex /tmp/bb756-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb756-apktool && cp -r $APKTOOL_DIR /tmp/bb756-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 756/' /tmp/bb756-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb756-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb756-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb756-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb756-base.apk")
zo = zipfile.ZipFile("/tmp/bb756-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb756-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb756-unsigned.apk /tmp/bb756-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb756-signed.apk /tmp/bb756-aligned.apk
$BT/apksigner verify --verbose /tmp/bb756-signed.apk
cp /tmp/bb756-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

