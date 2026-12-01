#!/bin/bash
# v887: 两件事（wei 定）。① 通知区模型定版：普通
# 通知整体算一个无背景的卡——面板行数预算先记其
# 他卡的账（分页页卡/音乐卡/每张便签各 2 行，
# lightRowsCap 账面口径不变），通知卡拿剩余行
# 数，封顶 5 行、有通知时最少 1 行，卡高 = 行数
# × 单行实测高一次落定（lightNotifCardRows /
# lightNotifCardHeight 一处公式，重建同步落值、
# cap 的 post 只复核同值、菜单撑高同账）；多的
# 在卡内滚、行不外溢（v881 硬裁 ScrollView 留在
# 卡内）。退役 v881 布局落定终校 exact-fix（连
# 内嵌的 v884 落定自检）与 v868「扣到 0 一行不
# 露」旧口径；v884 固定行钉高（全部清除行/计数
# 行/标题行）保留。今日卡不入账、时光机照旧。
# ② 底部留白收紧：计数行（今日已处理/时光机）
# 之下空白由 18dp（strip 下边距 8 + 盒底
# padding 10）收为 8dp（2 + 6），面板贴计数行
# 收尾；可用高钳制的 padding 账同步 20 → 16。
# 未 commit/push（wei 先测）。
# versionCode 887。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v887-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb887-classes /tmp/bb887-dex /tmp/bb887-stubs && mkdir -p /tmp/bb887-classes /tmp/bb887-dex /tmp/bb887-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb887-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb887-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb887-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb887-classes && $JDK/bin/jar --create --file /tmp/bb887-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb887-dex /tmp/bb887-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb887-apktool && cp -r $APKTOOL_DIR /tmp/bb887-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 887/' /tmp/bb887-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb887-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb887-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb887-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb887-base.apk")
zo = zipfile.ZipFile("/tmp/bb887-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb887-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb887-unsigned.apk /tmp/bb887-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb887-signed.apk /tmp/bb887-aligned.apk
$BT/apksigner verify --verbose /tmp/bb887-signed.apk
cp /tmp/bb887-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


