#!/bin/bash
# v814: 在 v813（下载卡 12 秒无刷新自动退休）
# 基础上加下载暂停检测（wei 2026-11-30 点头）。
# 只动 BubbleWindow.java：标题/正文命中「已暂
# 停/暂停/Paused」即判暂停（信号词集中在
# lightDlTextPaused；通知 action 按钮信号在
# SystemUI 进气口拿不到 SBN，不硬造通道）；
# 暂停状态存 lightDlPaused 集，进/出各一行日
# 志；暂停卡不被 12 秒清扫退休，卡面状态文案
# 显「已暂停」（源文案已带则不改），暂停解除
# 恢复普通口径；卡移除/退休/完成/手动删/切模
# 式时同步清名防泄漏。累积 v564-v813。
# 未 commit/push。
# versionName 仍 2.5.5（versionCode 814）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v814-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb814-classes /tmp/bb814-dex && mkdir -p /tmp/bb814-classes /tmp/bb814-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb814-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb814-classes && $JDK/bin/jar --create --file /tmp/bb814-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb814-dex /tmp/bb814-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb814-apktool && cp -r $APKTOOL_DIR /tmp/bb814-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 814/' /tmp/bb814-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb814-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb814-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb814-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb814-base.apk")
zo = zipfile.ZipFile("/tmp/bb814-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb814-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb814-unsigned.apk /tmp/bb814-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb814-signed.apk /tmp/bb814-aligned.apk
$BT/apksigner verify --verbose /tmp/bb814-signed.apk
cp /tmp/bb814-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


