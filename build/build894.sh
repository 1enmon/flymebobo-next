#!/bin/bash
# v894: 通知卡滚动回老口径（wei：「以前没搞这些
# 的时候为什么可以」「以前也有高度限制啊」）。
# 审计（对 v812/a05f9f0 老树）：老列表能滚靠的
# 是三条——① 原装 ScrollView；② 行容器
# LayoutParams 从没人写、高由 ScrollView 按真实
# 宽 UNSPECIFIED 自然实测；③ 视口高只有
# capLightScrollHeight 的 post 一个写手。本轮退
# 役的加码机器：v893 行容器钉高（猜测宽重测求
# 和、与真实布局宽不一致时差整一个行高单位，
# 日志 684↔855 跳帧；钉小了末行被容器 clip 死）
# ——删除，容器高回自然实测；v884 重建同步落值
# applyLightScrollHeightNow——删除，cap post 恢
# 复唯一写手；v875 可用高钳制
# lightPanelScrollAvail——删除（重测固定件把视
# 口压到公式以下），菜单路只留老有的屏高 72%
# 上限；v881 dispatchDraw 硬裁 ScrollView 子
# 类——回原装。保留：v887 账（行数 = 设定 −
# 其他卡各 2 行、封顶 5、下限 1）、v889 列表区
# （全部清除行独立一行、审计认定非病灶：日志里
# 滚动层 lpH 恒稳 513）、固定行钉高、v887 底
# padding。含 v893 全部改动。未 commit/push。
# versionCode 894。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v894-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb894-classes /tmp/bb894-dex /tmp/bb894-stubs && mkdir -p /tmp/bb894-classes /tmp/bb894-dex /tmp/bb894-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb894-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb894-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb894-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb894-classes && $JDK/bin/jar --create --file /tmp/bb894-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb894-dex /tmp/bb894-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb894-apktool && cp -r $APKTOOL_DIR /tmp/bb894-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 894/' /tmp/bb894-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb894-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb894-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb894-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb894-base.apk")
zo = zipfile.ZipFile("/tmp/bb894-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb894-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb894-unsigned.apk /tmp/bb894-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb894-signed.apk /tmp/bb894-aligned.apk
$BT/apksigner verify --verbose /tmp/bb894-signed.apk
cp /tmp/bb894-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


