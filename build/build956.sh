#!/bin/bash
# v956 / 2.5.6（只出测试包、不上线）：基线=
# v955 工作树。改动：探针 BrainSwap 的 v0.57
# 状态搬进模块，做成「任务机器人换供血」
# （wei 定：机器人逐步决策的原装 GUI 大脑改
# 走我们的通道，免费/自费两档）。只搬 v0.57
# 状态——v0.58–v0.62 的换手/TypeFix/提速短
# 路一律不搬。新增 PredictBrain.java
# （taskagent 进程侧：Gson.n 解析点两段式替
# 换 + D0.K 原地改写回读校验 VERIFY-OK、步
# 图经 BrainStoreProvider 落 /sdcard/
# flymebobo-brain、录像默认关、fail-open 原
# 装 predict）、RobotBrain.java（Aicy 侧决
# 策层：会话记忆 + 无变化检测 + 改道规则，
# 免费走 AicyVision 借识图、自费走
# RobotKeyVision 失败回退借道一次）、
# RobotKeyVision.java（BYOK 视觉直问，模型
# = aiManualModel 口径）、BrainStore-
# Provider.java（com.chenan.flymebobo.
# brain）。开关 robotBrainSwap 默认关 +
# 模式 robotBrainMode 默认 free，叠在 Ai 卡
# 「Agent 供血」小节「Aicy 任务机器人」行下
# 面（agentSwap 关时整段置灰，门控与
# aicyRobotTool 互不从属）；配置复用
# AICY_SWAPCFG 推送多带 brainSwap/brain-
# Mode/visionModel 三位 + 同发 BRAIN_CFG 给
# taskagent；镜像新键按 v953 外科同步同法
# （SettingsStore.syncRobotBrainMirror）；
# scope.list 加 com.flyme.ai.taskagent（模
# 块首次进驻机器人进程）；manifest 加
# BrainStoreProvider。红线未动：换供血本
# 体、借道、借识图（v952 通道门）、机器人
# 工具（v955）；v954 摘除的派活台不复活。
# 不 commit/push。其下为 v953 沿革说明——
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v956-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb956-classes /tmp/bb956-dex /tmp/bb956-stubs /tmp/bb956-driver-classes /tmp/bb956-driver-dex && mkdir -p /tmp/bb956-classes /tmp/bb956-dex /tmp/bb956-stubs /tmp/bb956-driver-classes /tmp/bb956-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb956-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb956-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb956-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb956-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb956-driver-classes && $JDK/bin/jar --create --file /tmp/bb956-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb956-driver-dex /tmp/bb956-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb956-classes && $JDK/bin/jar --create --file /tmp/bb956-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb956-dex /tmp/bb956-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb956-apktool && cp -r $APKTOOL_DIR /tmp/bb956-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 956/' /tmp/bb956-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb956-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb956-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb956-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb956-base.apk")
zo = zipfile.ZipFile("/tmp/bb956-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb956-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb956-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb956-unsigned.apk /tmp/bb956-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb956-signed.apk /tmp/bb956-aligned.apk
$BT/apksigner verify --verbose /tmp/bb956-signed.apk
cp /tmp/bb956-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
