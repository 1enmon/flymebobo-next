#!/bin/bash
# v954 / 2.5.6（只出测试包、不上线）：基线=
# v953 工作树。唯一改动：摘除模块自带派活
# 分诊台整套（wei 定：Aicy 已是唯一入口，
# 模块内部不再留派单台）。删除：Dispatch
# Activity.java/SceneDispatch.java/Tool
# Bridge.java 三文件、主页「派」入口、搜索
# 索引「派活分诊台」、Ai 卡「派活」节与
# agentDispatch 开关（设置行/镜像保底行/
# 青绿名单/defaultFor 特判）、NS 派活全区
# （分类/本地优先/模型补缺/待选组装/纯聊天
# 自答/工具目录与本地匹配器全家 + DISPATCH
# 广播对与接收器）、Aicy 侧 ToolBridge 装机
# 点与 AICY_TOOL_CALL/RESULT 常量、清单
# DispatchActivity 注册、scope.list 的
# com.flyme.sceneengine、asset tool_
# catalog.txt。红线未动：AgentSwap 换供血
# 整套、借识图（v952 通道门）、借道、手动
# 识别。不 commit/push。其下为 v953 沿革
# 说明——
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v954-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb954-classes /tmp/bb954-dex /tmp/bb954-stubs /tmp/bb954-driver-classes /tmp/bb954-driver-dex && mkdir -p /tmp/bb954-classes /tmp/bb954-dex /tmp/bb954-stubs /tmp/bb954-driver-classes /tmp/bb954-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb954-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb954-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb954-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb954-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb954-driver-classes && $JDK/bin/jar --create --file /tmp/bb954-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb954-driver-dex /tmp/bb954-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb954-classes && $JDK/bin/jar --create --file /tmp/bb954-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb954-dex /tmp/bb954-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb954-apktool && cp -r $APKTOOL_DIR /tmp/bb954-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 954/' /tmp/bb954-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb954-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb954-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb954-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb954-base.apk")
zo = zipfile.ZipFile("/tmp/bb954-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb954-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb954-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb954-unsigned.apk /tmp/bb954-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb954-signed.apk /tmp/bb954-aligned.apk
$BT/apksigner verify --verbose /tmp/bb954-signed.apk
cp /tmp/bb954-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
