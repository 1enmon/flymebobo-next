#!/bin/bash
# v829: 修「保留原通知开着、锁屏却没原通知」——
# NotifCollectionHook 里 v370 那块在 FeatureFlags
# .notif 开时把每条通知的 visibility 一律改成
# VISIBILITY_SECRET(锁屏只留气泡),从没看
# keepOriginal: v827 让 NS 不撤了,它还被我们自
# 己的手改成锁屏不可见。现门改为 notif &&
# !keepOriginal: 开着保留原通知时可见性完全按发
# 通知应用自己的设置,原通知在锁屏/通知栏与普通
# 通知无异;关时与旧行为一字不变。原有豁免(本包
# /systemui/android/美团实况/来电)不动。v828 的
# 取消边缘发光、v827 两修及之前全部改进照旧。
# 未 commit/push。
# versionName 仍 2.5.5(versionCode 829)。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v829-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb829-classes /tmp/bb829-dex /tmp/bb829-stubs && mkdir -p /tmp/bb829-classes /tmp/bb829-dex /tmp/bb829-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb829-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb829-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb829-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb829-classes && $JDK/bin/jar --create --file /tmp/bb829-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb829-dex /tmp/bb829-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb829-apktool && cp -r $APKTOOL_DIR /tmp/bb829-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 829/' /tmp/bb829-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb829-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb829-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb829-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb829-base.apk")
zo = zipfile.ZipFile("/tmp/bb829-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb829-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb829-unsigned.apk /tmp/bb829-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb829-signed.apk /tmp/bb829-aligned.apk
$BT/apksigner verify --verbose /tmp/bb829-signed.apk
cp /tmp/bb829-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


