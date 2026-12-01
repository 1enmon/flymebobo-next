#!/bin/bash
# v885: 飘层改画在卡面之上 + 在场自检诊断（wei 实
# 测 v883「飘音符/飘歌词没有用」）。审计结论：设
# 置→镜像→FeatureFlags→FEATURE_TOGGLE 链路完整
# 无断点，断点在渲染——v879 的「垫在卡片后面、
# 每帧 clipOut 全部卡片矩形」只剩盒内边距 10dp 与
# 卡间约 10dp 缝可露，13–22dp 粒子大半时间被卡
# 片盖住、只在缝里露细条，实际等于看不见。wei
# 改定：飘层画在面板内容之上（本层 z 序本就在盒
# 之上），去掉挖洞、只按范围裁剪，低透明轻飘、
# 不接手势不变；三开关/范围/在场条件不变。另加
# 去重诊断行「Music float check card=.. all=..
# lyric=.. playing=.. music=.. -> start|skip:<原
# 因>」，syncMusicFloatLayer 每次喊到都自检落
# 行。只动 BubbleWindow（MusicFloatView 绘制 +
# sync 自检）。未 commit/push（wei 先测）。
# versionCode 885。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v885-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb885-classes /tmp/bb885-dex /tmp/bb885-stubs && mkdir -p /tmp/bb885-classes /tmp/bb885-dex /tmp/bb885-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb885-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb885-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb885-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb885-classes && $JDK/bin/jar --create --file /tmp/bb885-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb885-dex /tmp/bb885-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb885-apktool && cp -r $APKTOOL_DIR /tmp/bb885-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 885/' /tmp/bb885-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb885-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb885-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb885-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb885-base.apk")
zo = zipfile.ZipFile("/tmp/bb885-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb885-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb885-unsigned.apk /tmp/bb885-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb885-signed.apk /tmp/bb885-aligned.apk
$BT/apksigner verify --verbose /tmp/bb885-signed.apk
cp /tmp/bb885-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


