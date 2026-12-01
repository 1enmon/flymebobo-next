#!/bin/bash
# v879: 飘音符/飘歌词（wei 定稿，三开关各默认
# 关，挂面板卡片卡「音乐卡片」一节、随总开关置
# 灰）：musicFloatCard 音符只在音乐卡周围飘 /
# musicFloatAll 音符全卡飘（同开以全卡为准）/
# musicFloatLyric 当前歌词行也飘（单独开关，范
# 围跟音符：全卡开走全卡、否则音乐卡周围，音符
# 没开时歌词自己在音乐卡周围飘）。实现：面板根
# 里加一层 MusicFloatView（盖盒绘制、每帧把卡片
# 渲染矩形从裁剪区挖掉，只在卡间空当露面 = 垫在
# 卡片之后）；面板开 + 音乐在播才在场，粒子自管
# （7 颗音符 + 1 颗歌词，慢速上飘/轻摆/淡入淡
# 出，只 invalidate 不触发布局），不接手势；不
# 绑音乐卡形态。动 FeatureFlags / MainActivity /
# BubbleWindow / XposedEntry。未 commit/push
# （wei 先测）。versionCode 879。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v879-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb879-classes /tmp/bb879-dex /tmp/bb879-stubs && mkdir -p /tmp/bb879-classes /tmp/bb879-dex /tmp/bb879-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb879-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb879-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb879-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb879-classes && $JDK/bin/jar --create --file /tmp/bb879-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb879-dex /tmp/bb879-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb879-apktool && cp -r $APKTOOL_DIR /tmp/bb879-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 879/' /tmp/bb879-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb879-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb879-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb879-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb879-base.apk")
zo = zipfile.ZipFile("/tmp/bb879-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb879-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb879-unsigned.apk /tmp/bb879-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb879-signed.apk /tmp/bb879-aligned.apk
$BT/apksigner verify --verbose /tmp/bb879-signed.apk
cp /tmp/bb879-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


