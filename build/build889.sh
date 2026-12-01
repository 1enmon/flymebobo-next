#!/bin/bash
# v889: 全部清除行与通知卡改结构隔离（wei 20:52
# 截图：v888 上「收纳4条/全部清除」仍画进第一条
# 通知的正文行；wei 定版：全部清除行是独立一行、
# 不归通知卡）。审计实锤：行在 rebuildLight-
# PanelRows 里是盒的直子、排在滚动层之前，
# pinFixedRowHeight 在本分支确实执行——但盒是
# WRAP_CONTENT 高的纵向 LinearLayout、量子按剩
# 余高 AT_MOST 逐个走，钉高只是算术防线，v884
# 的布局落定复写又在 v887 随 exact-fix 一并退役，
# 设备上行带仍塌进滚动层带内（截图逐像素：清除
# 行文字带与第一条通知正文行同带、滚动层首行图
# 标自音乐卡底边起排，中间没有清除行的带）。
# 本版改结构：全部清除行 + 通知卡滚动层装进独
# 立的「列表区」纵向容器再入盒——区内只有这两
# 个显式定高的孩子（行高钉死、卡高 v887 公式写
# 死），滚动层顶由结构恒等于清除行底；区高
# WRAP_CONTENT 随两孩子高自动合拢，cap/菜单改
# 卡高不用同步。配套：lightPanelScrollAvail 对
# 列表区只记清除行钉死高（不整区实测）；清除行
# 自身 clip 住子视图；几何日志打区内绝对带 +
# adj（滚动层顶 − 清除行底，恒 0）+ 偏离 WARN，
# 另加同步装配账 Light panel stack 与落定帧
# settle 对账。v887 高度公式（账面实扣、1–5
# 行）与时光机分支不动。未 commit/push。
# versionCode 889。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v889-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb889-classes /tmp/bb889-dex /tmp/bb889-stubs && mkdir -p /tmp/bb889-classes /tmp/bb889-dex /tmp/bb889-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb889-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb889-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb889-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb889-classes && $JDK/bin/jar --create --file /tmp/bb889-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb889-dex /tmp/bb889-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb889-apktool && cp -r $APKTOOL_DIR /tmp/bb889-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 889/' /tmp/bb889-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb889-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb889-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb889-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb889-base.apk")
zo = zipfile.ZipFile("/tmp/bb889-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb889-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb889-unsigned.apk /tmp/bb889-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb889-signed.apk /tmp/bb889-aligned.apk
$BT/apksigner verify --verbose /tmp/bb889-signed.apk
cp /tmp/bb889-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


