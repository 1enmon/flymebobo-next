#!/bin/bash
# v901: 修 v900 大卡模式卡下大片空白（wei 实测截图几何对
# 账）——根因：视口公式的卡单位高用 lightRowUnitHeight
# 直接 measure 第一张大卡，直接 measure 走 UNSPECIFIED
# 不认卡 LayoutParams 里的显式高（lightBigCardH = 普通
# 行单位 ×2 ≈ 325px），量出的是卡内容自然高（meta 行 +
# 17.5 标题 + 两行正文窗 + 内距 ≈ 500px），视口 = 3 ×
# 自然高 − 间隔，比三张卡真实总高多约 390px，全成视口
# 内死空白（面板 WRAP_CONTENT、总高只随滚动层 lp 高，
# 无第二处预留）。修法只动 lightNotifCardHeight 大卡分
# 支一处公式：单位高 = 建行显式高 lightBigCardH + 10dp
# 间隔，视口 = 张数 × 单位 − 间隔（张数走
# lightBigCardVisible：min(3, 实际条数)，占位账扣减、
# 保底 1）；探针失败走自然高兜底时保留逐卡求和。仍只有
# cap 的 post 一个写手（v894 纪律），普通模式一字未动。
# versionCode 901。

set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v901-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb901-classes /tmp/bb901-dex /tmp/bb901-stubs && mkdir -p /tmp/bb901-classes /tmp/bb901-dex /tmp/bb901-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb901-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb901-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb901-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb901-classes && $JDK/bin/jar --create --file /tmp/bb901-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb901-dex /tmp/bb901-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb901-apktool && cp -r $APKTOOL_DIR /tmp/bb901-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 901/' /tmp/bb901-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb901-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb901-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb901-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb901-base.apk")
zo = zipfile.ZipFile("/tmp/bb901-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb901-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb901-unsigned.apk /tmp/bb901-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb901-signed.apk /tmp/bb901-aligned.apk
$BT/apksigner verify --verbose /tmp/bb901-signed.apk
cp /tmp/bb901-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


