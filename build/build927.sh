#!/bin/bash
# v927 / 2.5.6（wei 2026-12-02 定，先不上线、只出测
# 试包）：叠在 v926 之上两件——① 图片识别链补
# 25 秒硬超时：aiChatOnceVisionTimed（与文字链
# aiChatOnceTimed 同款摘槽），到点没成按未识别
# 结算（kind=none 空回复落未识别便签），迟到回包
# 摘槽+claimManualSend 双保险不二出；SystemUI
# 35 秒看门狗不给图片链设防是定版（合并一套）。
# ② 图片链结果界面与文字链统一：落卡成功只发
# 通知+新卡自动开面板、不再弹结果卡（没落成才
# 回落兜底）；AI 概括/未识别走便签（无原文：正
# 文放概括文/未识别文案，NotifData.manualNote-
# NoRetry 标记使便签不出再试一次）。文字链
# 15s+15s、摘要/打标 90s 口径一字不动。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v927-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb927-classes /tmp/bb927-dex /tmp/bb927-stubs && mkdir -p /tmp/bb927-classes /tmp/bb927-dex /tmp/bb927-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb927-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb927-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb927-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb927-classes && $JDK/bin/jar --create --file /tmp/bb927-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb927-dex /tmp/bb927-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb927-apktool && cp -r $APKTOOL_DIR /tmp/bb927-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 927/' /tmp/bb927-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb927-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb927-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb927-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb927-base.apk")
zo = zipfile.ZipFile("/tmp/bb927-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb927-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb927-unsigned.apk /tmp/bb927-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb927-signed.apk /tmp/bb927-aligned.apk
$BT/apksigner verify --verbose /tmp/bb927-signed.apk
cp /tmp/bb927-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
