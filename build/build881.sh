#!/bin/bash
# v881: 普通通知列表可视行数凑整 + 滚动硬裁（wei 录屏诊断：设定 5 行、
# 音乐卡在场按 v868 预算扣 2 行应只露 3 行，实露 3 行半，滚动时行还画
# 出视口盖住全部清除行与底部计数行；v875 的 clip 恢复 + 可用高钳制没
# 把行数凑准）。改动（只动 BubbleWindow）：
#  1) 视口高口径改「条数 × 单行实测高」：新 lightRowUnitHeight 拿已建
#     好的第一条真实行显式 measure 作行高单位，lightRowsTargetHeight
#     统一供 capLightScrollHeight / applyLightScrollCap 取高，取代逐行
#     求和（求和读到的未附着行高与布局后真实行高对不齐，视口多出一截、
#     第 n+1 行半露）。
#  2) 布局落定终校 armLightRowsExactFix：首帧布局后按前 n 行真实布局
#     高求和终校一次（仍受 v875 可用高钳制），不多不少正好 n 行。
#  3) 滚动硬裁 newLightPanelScroll：面板盒/根为便签出边放行 clip，祖
#     先链不兜底——滚动层在 dispatchDraw 里自裁画布到视口，普通/时光
#     机两个列表创建点都换它，滚动时内容永不出视口。
#  4) 预算日志一行补 rowH=（单行实测高）/ viewH=（最终视口高）。
# v868 预算与 v875 可用高钳制口径不变。未 commit/push（wei 先测）。
# versionCode 881。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v881-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb881-classes /tmp/bb881-dex /tmp/bb881-stubs && mkdir -p /tmp/bb881-classes /tmp/bb881-dex /tmp/bb881-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb881-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb881-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb881-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb881-classes && $JDK/bin/jar --create --file /tmp/bb881-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb881-dex /tmp/bb881-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb881-apktool && cp -r $APKTOOL_DIR /tmp/bb881-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 881/' /tmp/bb881-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb881-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb881-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb881-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb881-base.apk")
zo = zipfile.ZipFile("/tmp/bb881-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb881-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb881-unsigned.apk /tmp/bb881-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb881-signed.apk /tmp/bb881-aligned.apk
$BT/apksigner verify --verbose /tmp/bb881-signed.apk
cp /tmp/bb881-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


