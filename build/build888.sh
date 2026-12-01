#!/bin/bash
# v888: 光幕卡歌词链追断（wei 20:24 截图实锤：光幕
# 卡在播、无歌词行）。逐环查实：① 截图放大——光幕
# 「词」键是灭态（holo 低透明渲染），即落盘值
# lightMusicScreenLyric=false（多半 v874 时期点
# 词试错留下的关态），行按关态口径 GONE 本身是
# 「对的」，但状态无处对账、键面灭态太隐晦，看着
# 就像坏了。② 真断点在武装保活：NS 侧监听会被
# NS 重绑/音乐通知移除打回未武装，SystemUI 侧只
# 靠「音乐到达」重武装——面板先于新歌打开（或重
# 绑后原地开面板）就永远等不到行；且 screenLy-
# ricOn 的镜像值进程内只读一次，进程外改值不回
# 读。本版修：建卡先跟镜像对账 + 词开着建卡即重
# 武装；NS 音乐到达自愈重武装（光幕形态+落盘词
# 开，判据同 lightMusicIn）；全链落诊断行（Sys-
# temUI 侧去重行 Music screen lyric state on=/
# armed=/line=/rowVis=，NS 侧 Lyric listen ->
# on/off、setup skip 原因、auto-arm 行）。未
# commit/push（wei 先测）。
# versionCode 888。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v888-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb888-classes /tmp/bb888-dex /tmp/bb888-stubs && mkdir -p /tmp/bb888-classes /tmp/bb888-dex /tmp/bb888-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb888-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb888-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb888-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb888-classes && $JDK/bin/jar --create --file /tmp/bb888-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb888-dex /tmp/bb888-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb888-apktool && cp -r $APKTOOL_DIR /tmp/bb888-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 888/' /tmp/bb888-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb888-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb888-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb888-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb888-base.apk")
zo = zipfile.ZipFile("/tmp/bb888-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb888-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb888-unsigned.apk /tmp/bb888-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb888-signed.apk /tmp/bb888-aligned.apk
$BT/apksigner verify --verbose /tmp/bb888-signed.apk
cp /tmp/bb888-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


