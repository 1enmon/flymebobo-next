#!/bin/bash
# v882: 「面板卡片」卡里音乐卡片组改折叠展开（wei 令：这几个
# 折叠）。改动（只动 MainActivity）：
#  1) 音乐主行行尾加展开箭头（共用 buildExpandChevron），点主行
#     展开/收起子项区；主开关本体自带监听先消费点击，拨开关不
#     触发展开。七个子行（音乐卡光幕/隐藏通知栏音乐卡/飘音符·
#     音乐卡/飘音符·全卡/飘歌词/视频App/反方向的钟）搬进新容器
#     musicSubBlock，默认 GONE 收起；子行构建/登记
#     （lightMusicSubViews）与总开关置灰联动一字未动。
#  2) 搜索：七个子行条目的展开键由 "panel" 改 "music"——
#     expandCard 新分支先展开「面板卡片」父卡、再经
#     setMusicSubExpanded(true) 展开音乐区，跳转落点带展开态。
# 各功能行为不变。未 commit/push（wei 先测）。
# versionCode 882。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v882-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb882-classes /tmp/bb882-dex /tmp/bb882-stubs && mkdir -p /tmp/bb882-classes /tmp/bb882-dex /tmp/bb882-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb882-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb882-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb882-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb882-classes && $JDK/bin/jar --create --file /tmp/bb882-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb882-dex /tmp/bb882-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb882-apktool && cp -r $APKTOOL_DIR /tmp/bb882-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 882/' /tmp/bb882-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb882-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb882-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb882-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb882-base.apk")
zo = zipfile.ZipFile("/tmp/bb882-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb882-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb882-unsigned.apk /tmp/bb882-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb882-signed.apk /tmp/bb882-aligned.apk
$BT/apksigner verify --verbose /tmp/bb882-signed.apk
cp /tmp/bb882-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


