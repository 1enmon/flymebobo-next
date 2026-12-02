#!/bin/bash
# v955 / 2.5.6（只出测试包、不上线）：基线=
# v954 工作树。改动：探针 v0.66 真机验通的机
# 器人工具 dispatch_task_robot 搬进模块
# （wei 定：探针毕业、模块是正式落点）。新
# 增 RobotTool.java（Aicy 侧注册/定义/执行全
# 套：注册表轮询自愈、U 代理、c0 回执「已交
# 给任务机器人执行」、MCP 识别真值集）与
# RobotDispatch.java（sceneengine 侧瘦身派
# 发线：仅响应模块自家 ROBOT_DISPATCH 广
# 播，调 AppOperationActionAbility.
# Companion.doAppOperation 直发 + ACK 回
# 执，无 UI/无分诊/无队列）；SwapCore 接双
# 广告×双模式（fork/flip 点提示词广告 +
# finishClean 两分支 MCP 屏蔽 + tools 数组
# 注入）；AgentSwap 装机挂 RobotTool + Z 构
# 造捕获定位；开关键 aicyRobotTool 默认关
# （Ai 卡「Agent 供血」小节供血模式 chips 下
# 叠加「Aicy 任务机器人」行，agentSwap 关时
# 置灰），门控 = agentSwap && aicyRobotTool；
# 配置复用 AICY_SWAPCFG 推送多带 robotTool
# 一位，镜像新键按 v953 两行外科同步同法
# （SettingsStore.syncRobotToolMirror）；
# scope.list 复加 com.flyme.sceneengine。
# 红线未动：换供血本体、借道、借识图
# （v952 通道门）；v954 摘除的派活台不复活。
# 不 commit/push。其下为 v953 沿革说明——
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v955-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb955-classes /tmp/bb955-dex /tmp/bb955-stubs /tmp/bb955-driver-classes /tmp/bb955-driver-dex && mkdir -p /tmp/bb955-classes /tmp/bb955-dex /tmp/bb955-stubs /tmp/bb955-driver-classes /tmp/bb955-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb955-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb955-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb955-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb955-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb955-driver-classes && $JDK/bin/jar --create --file /tmp/bb955-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb955-driver-dex /tmp/bb955-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb955-classes && $JDK/bin/jar --create --file /tmp/bb955-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb955-dex /tmp/bb955-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb955-apktool && cp -r $APKTOOL_DIR /tmp/bb955-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 955/' /tmp/bb955-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb955-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb955-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb955-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb955-base.apk")
zo = zipfile.ZipFile("/tmp/bb955-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb955-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb955-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb955-unsigned.apk /tmp/bb955-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb955-signed.apk /tmp/bb955-aligned.apk
$BT/apksigner verify --verbose /tmp/bb955-signed.apk
cp /tmp/bb955-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
