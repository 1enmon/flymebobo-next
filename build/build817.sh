#!/bin/bash
# v817: 窗口类型实验包（排查视频亮度被压）：在
# v816 基础上加实验开关 winTypeOverlay（默认
# 关）——开后经典胶囊坞/堆叠、轻气泡呼吸灯、呼
# 出带四个常驻窗口的窗口类型从 TYPE_SYSTEM_
# ERROR 换成 TYPE_APPLICATION_OVERLAY，验证
# Flyme 是不是按 SYSTEM_ERROR 注册把咱们的窗
# 口当亮度权威（只要有咱们的窗口在屏幕上，视
# 频应用写在自己窗口上的亮度就被无视）。瞬时
# 窗口（面板/菜单/舞台/来电/光晕等）不动。开
# 关在设置「通知气泡」卡底部「窗口类型实验
# （悬浮窗型）」，拨动只落盘+广播，重启生效；
# SystemUI 侧 init 打一行 WinType exp overlay=
# 对账。累积 v564-v816。
# 未 commit/push。
# versionName 仍 2.5.5（versionCode 817）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v817-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb817-classes /tmp/bb817-dex /tmp/bb817-stubs && mkdir -p /tmp/bb817-classes /tmp/bb817-dex /tmp/bb817-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb817-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb817-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb817-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb817-classes && $JDK/bin/jar --create --file /tmp/bb817-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb817-dex /tmp/bb817-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb817-apktool && cp -r $APKTOOL_DIR /tmp/bb817-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 817/' /tmp/bb817-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb817-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb817-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb817-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb817-base.apk")
zo = zipfile.ZipFile("/tmp/bb817-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb817-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb817-unsigned.apk /tmp/bb817-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb817-signed.apk /tmp/bb817-aligned.apk
$BT/apksigner verify --verbose /tmp/bb817-signed.apk
cp /tmp/bb817-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


