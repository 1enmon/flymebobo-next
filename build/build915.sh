#!/bin/bash
# v915: 边缘呼出带穿透化（wei 2026-12-02
# 01:10–01:14 连定），只作用于细边形态：
# 栈空呼出带不再用 24×150 吃触摸的实体窗口，
# 改走新手势监听 BandSwipeMonitor（Input-
# Manager.monitorGestureInput，只观察不消费；
# 起手落判定区、向内横移过 18dp 才 pilfer 呼
# 出，纵向偏移不限——01:14 改令去掉 |dy|<60）。
# 判定区宽 40dp、高 = 细条本体长（lightSlim-
# Len）、顶与签顶对齐，落位/改长/旋转经
# applyLightDotPos 末尾 syncLightBandRect 同
# 步；监听注册失败回落实体带窗口。小签形态一
# 律原样（实体带 + 点签开面板不动）；呼吸灯本
# 体横划呼出（36dp/<40dp）不动；横屏同口径。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v915-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb915-classes /tmp/bb915-dex /tmp/bb915-stubs && mkdir -p /tmp/bb915-classes /tmp/bb915-dex /tmp/bb915-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb915-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb915-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb915-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb915-classes && $JDK/bin/jar --create --file /tmp/bb915-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb915-dex /tmp/bb915-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb915-apktool && cp -r $APKTOOL_DIR /tmp/bb915-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 915/' /tmp/bb915-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb915-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb915-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb915-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb915-base.apk")
zo = zipfile.ZipFile("/tmp/bb915-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb915-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb915-unsigned.apk /tmp/bb915-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb915-signed.apk /tmp/bb915-aligned.apk
$BT/apksigner verify --verbose /tmp/bb915-signed.apk
cp /tmp/bb915-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
