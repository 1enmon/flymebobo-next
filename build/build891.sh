#!/bin/bash
# v891: 光幕「词」与经典「词」合一（wei 澄清三轮
# 后的定版）：他要的一直是胶囊歌词——光幕卡点
# 「词」要和经典卡一样带起边缘歌词药丸跟随。
# v874 把两件事拆开（光幕词只管卡上行、不置
# lightLyricFollow）就是他连着三轮报的「光幕歌
# 词开关无效」。本版：光幕键直接走共用开关
# onLightLyricToggle（翻 lightLyricFollow + 武
# 装监听 + 胶囊闪 + 关时收药丸，一套语义）；光
# 幕自家状态字段/screenLyricOn()/专用开关处理
# 全删，卡上行显隐/建卡占位/重武装一律改认跟随
# 字段；跟随新值由共用开关顺带广播落盘，只供
# NS 自愈判据（v888 保留）、SystemUI 永不回读
# （v890 纪律保留）；诊断行 Music screen lyric
# state 保留（on= 现报跟随）。另两件 wei 令：
# ① 飘歌词（musicFloatLyric）整项删除——设置行/
# FeatureFlags/面板飘层歌词粒子全摘，飘音符两
# 档与药丸飘层不动；② 药丸飘开关改名「飘音符 ·
# 歌词」（键 lyricPillFloat 不变，副文案与搜索
# 条目同步、本行文案不写「药丸」）。含 v890 全
# 部改动。未 commit/push。
# versionCode 891。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v891-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb891-classes /tmp/bb891-dex /tmp/bb891-stubs && mkdir -p /tmp/bb891-classes /tmp/bb891-dex /tmp/bb891-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb891-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb891-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb891-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb891-classes && $JDK/bin/jar --create --file /tmp/bb891-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb891-dex /tmp/bb891-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb891-apktool && cp -r $APKTOOL_DIR /tmp/bb891-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 891/' /tmp/bb891-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb891-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb891-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb891-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb891-base.apk")
zo = zipfile.ZipFile("/tmp/bb891-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb891-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb891-unsigned.apk /tmp/bb891-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb891-signed.apk /tmp/bb891-aligned.apk
$BT/apksigner verify --verbose /tmp/bb891-signed.apk
cp /tmp/bb891-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


