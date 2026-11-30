#!/bin/bash
# v765: 只修检票动画一个视觉问题——票面背景
# 拆两块（wei 实测 v763「票根背景没有撕开
# 啊」）：box 去掉整块 ticketFace 背景，存根
# 内容列（宽 86dp=内容 74+左内边距 12，原
# box 左内边距挪入）+撕线打包成存根单元
# （宽 99dp）自带左半块背景，主体自带右半块
# 背景（新增 TicketHalfDrawable：同色同圆角
# 14dp、外侧圆角接缝直切，白模式描边只走外
# 轮廓不描接缝）。检票动画改滑存根单元，连
# 底一起撕走、原位透出面板底成真缺口；拼合
# 时与整块无差别。v763 动画时序/移除口径、
# v764 检票 TouchDelegate 不变。只动
# BubbleWindow 票面，其余不动。
# 累积 v564-v764。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v765-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb765-classes /tmp/bb765-dex && mkdir -p /tmp/bb765-classes /tmp/bb765-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb765-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb765-classes && $JDK/bin/jar --create --file /tmp/bb765-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb765-dex /tmp/bb765-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb765-apktool && cp -r $APKTOOL_DIR /tmp/bb765-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 765/' /tmp/bb765-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb765-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb765-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb765-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb765-base.apk")
zo = zipfile.ZipFile("/tmp/bb765-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb765-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb765-unsigned.apk /tmp/bb765-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb765-signed.apk /tmp/bb765-aligned.apk
$BT/apksigner verify --verbose /tmp/bb765-signed.apk
cp /tmp/bb765-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

