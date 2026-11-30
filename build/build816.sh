#!/bin/bash
# v816: 在 v815 基础上加横屏手势监听（wei
# 2026-11-30 拍板试一版）：横屏全屏视频里左边缘
# 竖划调亮度被呼吸灯细条窗口吃掉 DOWN 的问题，
# 改走 LandGestureMonitor——横屏时呼吸灯窗口与
# 呼出带加 FLAG_NOT_TOUCHABLE 只显示，手势由
# InputManager.monitorGestureInput 旁听：药丸
# DOWN 立刻 pilfer 回灌根触摸监听（行为逐字不
# 变）、细条/呼出带先观察、向内横划够格才
# pilfer（细条回灌走既有横划呼出、呼出带直走
# 既有呼出路径）、先竖划够格整串放行。注册失败
# 记 unavailable 并整体回退现状；竖屏路径分毫
# 不动。累积 v564-v815。
# 未 commit/push。
# versionName 仍 2.5.5（versionCode 816）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v816-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb816-classes /tmp/bb816-dex /tmp/bb816-stubs && mkdir -p /tmp/bb816-classes /tmp/bb816-dex /tmp/bb816-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb816-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb816-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb816-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb816-classes && $JDK/bin/jar --create --file /tmp/bb816-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb816-dex /tmp/bb816-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb816-apktool && cp -r $APKTOOL_DIR /tmp/bb816-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 816/' /tmp/bb816-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb816-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb816-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb816-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb816-base.apk")
zo = zipfile.ZipFile("/tmp/bb816-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb816-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb816-unsigned.apk /tmp/bb816-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb816-signed.apk /tmp/bb816-aligned.apk
$BT/apksigner verify --verbose /tmp/bb816-signed.apk
cp /tmp/bb816-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


