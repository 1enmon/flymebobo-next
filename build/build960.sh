#!/bin/bash
# v960 / 2.5.6（只出测试包、不上线）：基线=
# v959 工作树。改动一件（wei 点名）：「Agent
# 供血」小节两个供血行各加一盏自动检测灯（与
# v912 通道灯同款 10dp 圆点、共用 setAiLamp 上
# 色：绿=通、红=不通、暗灰=未测/不适用），灯挂
# 在开关行标题行右端（开关右侧，随整行从属置
# 灰）。语义：开关关=灰；开+对端报活=绿；开+没
# 报活=红。检测全程被动见证、不真发模型请求、
# 不烧额度：新类 SupplyWitness 做见证簿——NS
# 在现有 ACTION_AICY_LOG 中继处摘录对端现成
# 日志行落成 files 目录小状态文件，App 读文件
# 裁决。见证来源：AgentSwap 每收一次配置整包
# 推送回一声新加的「SWAP2 config ack enabled=
# … hooks=ok/miss brainSwap=…」（hooks 结论由
# AgentSwap 在 fork hook / clean hook 装好时
# 经 AgentSwapConfig.noteForkHookOk / note-
# CleanHookOk 打点；ack 只加一行日志，不动换
# 供血任何工作逻辑），外加安装期「SWAP2 IN-
# STALL chatStream fork hook: OK / resolve:
# layout OK」装配见证；机器人半边用 Predict-
# Brain 现成的「PREDICT-BRAIN cfg applied:
# swap=ON/OFF」行（每次 BRAIN_CFG 推送都回）。
# 见证有效期 10 分钟（SupplyWitness.VALID_
# MS）：活对端在每次灯检测的 SWAPREQ 重推后
# 秒级刷新，死对端过期即按未报活。触发点与
# v912 同口径：展开 Ai 卡、展开 AI 通道组
# （走 30 秒节流）、拨动任一供血开关（force
# 直测）；编排先即时评估上色，再发 SWAPREQ
# nudging NS 整包重推，4.5 秒后重读见证定
# 色。改动文件：SupplyWitness.java（新）、
# AgentSwapConfig.java（见证位 + ack 行）、
# AgentSwap.java（两处打点）、Notification-
# Service.java（中继处一行摘录调用）、Main-
# Activity.java（灯体/评估/编排/触发点）。不
# commit/push。其下为 v959 沿革说明（见
# build959.sh）——
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v960-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb960-classes /tmp/bb960-dex /tmp/bb960-stubs /tmp/bb960-driver-classes /tmp/bb960-driver-dex && mkdir -p /tmp/bb960-classes /tmp/bb960-dex /tmp/bb960-stubs /tmp/bb960-driver-classes /tmp/bb960-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb960-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb960-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb960-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb960-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb960-driver-classes && $JDK/bin/jar --create --file /tmp/bb960-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb960-driver-dex /tmp/bb960-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb960-classes && $JDK/bin/jar --create --file /tmp/bb960-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb960-dex /tmp/bb960-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb960-apktool && cp -r $APKTOOL_DIR /tmp/bb960-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 960/' /tmp/bb960-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb960-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb960-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb960-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb960-base.apk")
zo = zipfile.ZipFile("/tmp/bb960-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb960-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb960-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb960-unsigned.apk /tmp/bb960-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb960-signed.apk /tmp/bb960-aligned.apk
$BT/apksigner verify --verbose /tmp/bb960-signed.apk
cp /tmp/bb960-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
