#!/bin/bash
# v880: 音乐卡片组置灰联动审计（wei 令：音乐卡片展开里的每一项都归
# 「音乐卡片」总开关管）。审计结论：组内七行（音乐卡光幕/隐藏通知栏
# 音乐卡/飘音符·音乐卡/飘音符·全卡/飘歌词/视频App/反方向的钟）本来就
# 全部登记在 lightMusicSubViews、由 refreshLightMusicLinkage 统一置灰
# （alpha 0.45 + 整棵禁交互，建卡时与拨总开关时各刷一次）；反方向的
# 钟计数器长在行内、随行置灰。本版改动只有一处兜底：buildPanelCard
# 音乐组名单外再扫一遍 FEATURES，parent="music" 漏名单者自动补登，
# 以后新加音乐选项不会漏置灰。仅动 MainActivity（设置 UI）。
# 未 commit/push（wei 先测）。versionCode 880。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v880-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb880-classes /tmp/bb880-dex /tmp/bb880-stubs && mkdir -p /tmp/bb880-classes /tmp/bb880-dex /tmp/bb880-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb880-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb880-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb880-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb880-classes && $JDK/bin/jar --create --file /tmp/bb880-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb880-dex /tmp/bb880-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb880-apktool && cp -r $APKTOOL_DIR /tmp/bb880-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 880/' /tmp/bb880-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb880-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb880-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb880-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb880-base.apk")
zo = zipfile.ZipFile("/tmp/bb880-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb880-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb880-unsigned.apk /tmp/bb880-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb880-signed.apk /tmp/bb880-aligned.apk
$BT/apksigner verify --verbose /tmp/bb880-signed.apk
cp /tmp/bb880-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


