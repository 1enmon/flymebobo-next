#!/bin/bash
# v842: 诊断版（在 v841 之上只加两件仪表，零行为
# 变化）——追「保留原通知」谜案：监听开着时收纳的
# 通知在通知栏消失且无声，但两边 KeepDecide 都是
# keep=true、NS 自家日志里也没有 cancelNotif /
# cancelByKey；关掉监听则一切正常、气泡照走钩子路。
# NS 代码里没有别的撤除调用，缺的是「系统给的撤除
# 理由」。两件仪表都在 NotificationService：
# - 三参版 onNotificationRemoved(sbn, RankingMap,
#   reason) 覆写：每条移除落一行 RemoveReason
#   key/pkg/reason；super 默认实现链回原一参版，
#   原有移除处理（导航结束/下载/音乐善后）原样执行。
# - KeepAlive 探针：KeepDecide src=ns 裁决为保留
#   （!origCancelled）时，在 +800ms / +2500ms 各扫
#   一次 getActiveNotifications，落 KeepAlive
#   key/t/active，定死这条是何时消失的。
# v841 重写与其余审计修复全部保留；设置/UI 未动。
# 未 commit/push。versionCode 842。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v842-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb842-classes /tmp/bb842-dex /tmp/bb842-stubs && mkdir -p /tmp/bb842-classes /tmp/bb842-dex /tmp/bb842-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb842-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb842-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb842-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb842-classes && $JDK/bin/jar --create --file /tmp/bb842-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb842-dex /tmp/bb842-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb842-apktool && cp -r $APKTOOL_DIR /tmp/bb842-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 842/' /tmp/bb842-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb842-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb842-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb842-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb842-base.apk")
zo = zipfile.ZipFile("/tmp/bb842-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb842-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb842-unsigned.apk /tmp/bb842-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb842-signed.apk /tmp/bb842-aligned.apk
$BT/apksigner verify --verbose /tmp/bb842-signed.apk
cp /tmp/bb842-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


