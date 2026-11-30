#!/bin/bash
# v782: 只改一件事，其余 v781 状态全保留
# （wei 04:44 改定「结果框加回来」）：
# 撤销 v780 在 BubbleWindow.
# onScreenOcrAiResult 里的 src=explain
# 跳卡分叉——explain 链恢复成和其他
# 来源一样：识别完照常弹结果框
# （ManualCard），落卡+通知照旧；
# 仅为该分叉存在的 ocrAiSrc 字段一并
# 清理，日志锚 "Manual card skipped"
# 不再出现。
# 保留不动：v781 的去蓝框（src=
# explain 跳过 showScanAnimation，
# 日志锚 "Scan frame skipped
# src=explain" 在位，点识别时无蓝色
# 扫光框）+ VisualCenterImageSpan
# 文字基线对齐修复（getSize 不碰
# FontMetrics、ICON_VIS_CENTER_
# FRAC=0.50f、22sp）+ 标题图标+
# 「识别」+ K0.a 点击截获 + 守
# MenuInflater 改名。
# 累积 v564-v781。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v782-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb782-classes /tmp/bb782-dex && mkdir -p /tmp/bb782-classes /tmp/bb782-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb782-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb782-classes && $JDK/bin/jar --create --file /tmp/bb782-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb782-dex /tmp/bb782-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb782-apktool && cp -r $APKTOOL_DIR /tmp/bb782-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 782/' /tmp/bb782-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb782-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb782-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb782-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb782-base.apk")
zo = zipfile.ZipFile("/tmp/bb782-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb782-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb782-unsigned.apk /tmp/bb782-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb782-signed.apk /tmp/bb782-aligned.apk
$BT/apksigner verify --verbose /tmp/bb782-signed.apk
cp /tmp/bb782-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

