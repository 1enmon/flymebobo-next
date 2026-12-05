# v1063 / 2.5.9 测试版（只出测试包、不上线）：
# 新增「会议」类信息卡（wei 点名完善，补齐信息
# 卡家族缺的会议种类），叠在 v1063 树上。管道全
# 部按票类同一套模式扩展，不另起炉灶：
#
#  1) 新种类 meeting：InfoParse.tryMeeting——
#     上下文门（会议/例会/评审会/面试邀请/研讨
#     会等明确会议语义）+ 硬门（可解析的开始时
#     间，日期可缺省或今天/明天/后天相对日）才
#     落卡；字段 title=主题、sub 首段「日期 时
#     间 开始」+ 地点/线上会议段、extra=发起人/
#     会议号/入会链接、copyText=会议号或链接；
#     Card 新增 endTime（原文给了时间段/结束时
#     刻/时长才有，落盘尾部追加字段、旧文件容
#     错）。指纹 meeting|主题归一|日期 时间（无
#     主题退来源+时间）；同会议新通知走同指纹
#     并卡；取消强信号（已取消/会议取消等）走
#     既有撤卡支；改期/延期强信号因指纹含时间
#     对不上，走新改期支按主题归一找原卡更新
#     （先按旧指纹删日历旧事件再建新，防孤儿）。
#  2) AI 同等待遇：aiCardPlausible 加 meeting
#     门（会议语义+可解析时间）、aiCores 会议
#     四核心（主题/时间/地点/发起人）、
#     assembleAiCard/ImageCard 组卡与合理性门、
#     mergeAiIntoLocal 补地点/发起人；NS 通知
#     核对提示词与手动/图片骨架加 meeting 种类
#     与字段摘录规格，AiPrompts 两份默认词同步；
#     OCR 回递补 cEnd 透传。打标侧不动。
#  3) 日历联动：InfoCalendar.eligible 加
#     meeting，提前提醒 30 分钟（预览会议档）；
#     upsert 加 endTime 入参——带真结束时间用
#     真的、没带按 60 分钟估（估算说明只在真
#     估时写进备注）；地点从 sub 第二段反解。
#     sendInfoCalendar 广播补 end extra。
#  4) 卡面【临时脸】：wei 改口径——会议不套票
#     务面板设计、单独出预览（meeting-card-
#     preview.html，3 个方向）；包里先用推荐方
#     向 A「议程风」的临时实现 buildPager-
#     MeetingPage（左时间块+主题/地点/发起人/
#     来源/倒计时+会议号复制片，不走
#     buildTicketFace），wei 点定方向后另版对
#     齐定稿。种类视觉：名「会议」、时光机色
#     青绿 teal rgb(13,148,136)、日历 emoji 📅、
#     紧凑卡白卡青绿描边、日历事件/提醒标题
#     「会议提醒」（InfoRemindReceiver）。
# 改动文件：InfoParse / BubbleWindow /
# NotificationService / InfoCalendar /
# InfoRemindReceiver / AiPrompts。
# versionName 2.5.9，versionCode 1063。
# ---- v1063 沿革见 build1063.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.9-v1063-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb1063-classes /tmp/bb1063-dex /tmp/bb1063-stubs /tmp/bb1063-driver-classes /tmp/bb1063-driver-dex && mkdir -p /tmp/bb1063-classes /tmp/bb1063-dex /tmp/bb1063-stubs /tmp/bb1063-driver-classes /tmp/bb1063-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb1063-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb1063-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb1063-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb1063-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb1063-driver-classes && $JDK/bin/jar --create --file /tmp/bb1063-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb1063-driver-dex /tmp/bb1063-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb1063-classes && $JDK/bin/jar --create --file /tmp/bb1063-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb1063-dex /tmp/bb1063-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb1063-apktool && cp -r $APKTOOL_DIR /tmp/bb1063-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.9/' -e 's/versionCode: 538/versionCode: 1063/' /tmp/bb1063-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb1063-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb1063-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb1063-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb1063-base.apk")
zo = zipfile.ZipFile("/tmp/bb1063-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb1063-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb1063-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb1063-unsigned.apk /tmp/bb1063-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb1063-signed.apk /tmp/bb1063-aligned.apk
$BT/apksigner verify --verbose /tmp/bb1063-signed.apk
cp /tmp/bb1063-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
