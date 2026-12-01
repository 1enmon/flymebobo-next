#!/bin/bash
# v903: 大卡正文末行被截修复 + 图标对文字块居中（只改
# BubbleWindow）。截断根因（数值对账）：卡显式高约
# 325px（探针单位 162.5×2），原栈 meta 约 60px + 标
# 题约 81px + 正文窗约 187px（15sp 行距倍率 1.35、单
# 行约 94px）+ 间隔/内距后合计约 461px，溢出约 136px
# 全压在正文窗上（只露出约 51px），末行字形底部约
# 9px 被 mid 的 clip 边切掉。修法（卡高不变、全在卡
# 内）：正文行距倍率 1.35→1.0，窗高改按字体度量算足
# = 2×getLineHeight（descent−ascent）+2px 余量（窗
# 约 187→141px）；纵向内距 14→4dp（横向不动）、标
# 题上间隔 5→2dp、正文上间隔 5→1dp；新栈约 293px ≤
# 卡内可用 297px。纵滚行为不变（超两行照旧滚、单/
# 两行静止且完整），普通行一字未动。图标居中（wei
# 纠正定版）：图标仍在左，与文字块 mid 同设 lp.
# gravity=CENTER_VERTICAL 对卡内盒居中——图标中心
# 对齐右边三行文字整体的垂直中心，不是整卡几何中
# 心。
# versionCode 903。

set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v903-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb903-classes /tmp/bb903-dex /tmp/bb903-stubs && mkdir -p /tmp/bb903-classes /tmp/bb903-dex /tmp/bb903-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb903-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb903-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb903-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb903-classes && $JDK/bin/jar --create --file /tmp/bb903-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb903-dex /tmp/bb903-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb903-apktool && cp -r $APKTOOL_DIR /tmp/bb903-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 903/' /tmp/bb903-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb903-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb903-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb903-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb903-base.apk")
zo = zipfile.ZipFile("/tmp/bb903-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb903-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb903-unsigned.apk /tmp/bb903-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb903-signed.apk /tmp/bb903-aligned.apk
$BT/apksigner verify --verbose /tmp/bb903-signed.apk
cp /tmp/bb903-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


