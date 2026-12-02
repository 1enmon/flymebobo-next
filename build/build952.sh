#!/bin/bash
# v952 / 2.5.6（只出测试包、不上线）：基线=
# v951 工作树（内容=v951 全部 + 本条）。唯一
# 改动：识图通道跟随全局通道选择（wei 定：
# 同步一下，万一有人不要免费）。此前 v928 写
# 死双通道——手动图片识别无条件先借 Aicy 多
# 模态、空/失败才落 BYOK，不看 aiChannel。
# 本版在 NotificationService 图片链借道腿前
# 加通道门，与文字链同口径 aiUseAicy() 读
# prefs flymebobo_ai 的 aiChannel（默认
# "aicy"）：="byok" 时跳过借道腿、直走原
# BYOK 视觉链（aiChatOnceVisionTimed，25s
# 口径不变），药丸来源标一开始就发 paid，
# 日志打「Pick image channel=byok ->
# direct paid vision」，没 Key 时沿用既有
# noKey 回执（判空点随借道腿跳过相应前移）；
# ="aicy" 时 v928 现行行为一字不动。其余
# （25s 硬超时、结果 UI、manualNoteNoRetry、
# 验证码门）全部不动。不 commit/push。其下
# 为 v951 沿革说明——
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v952-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb952-classes /tmp/bb952-dex /tmp/bb952-stubs /tmp/bb952-driver-classes /tmp/bb952-driver-dex && mkdir -p /tmp/bb952-classes /tmp/bb952-dex /tmp/bb952-stubs /tmp/bb952-driver-classes /tmp/bb952-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb952-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb952-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb952-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb952-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb952-driver-classes && $JDK/bin/jar --create --file /tmp/bb952-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb952-driver-dex /tmp/bb952-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb952-classes && $JDK/bin/jar --create --file /tmp/bb952-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb952-dex /tmp/bb952-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb952-apktool && cp -r $APKTOOL_DIR /tmp/bb952-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 952/' /tmp/bb952-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb952-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb952-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb952-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb952-base.apk")
zo = zipfile.ZipFile("/tmp/bb952-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb952-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb952-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb952-unsigned.apk /tmp/bb952-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb952-signed.apk /tmp/bb952-aligned.apk
$BT/apksigner verify --verbose /tmp/bb952-signed.apk
cp /tmp/bb952-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
