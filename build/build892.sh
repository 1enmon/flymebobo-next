#!/bin/bash
# v892: 暂停冻结必须是全冻（wei 实测 v891：暂停时
# 飘音符还在左右摆）。病根：两层飘层的摆动相位
# sin(now/1700+phase) 用的是全局 uptimeMillis——
# 冻结只把 dt 置 0 冻住了上飘（p.y），x 的相位随
# 全局时钟照走。本版：面板飘层（MusicFloatView）
# 与药丸飘层（PillNoteFloatView）各加累计动画时
# 钟 floatAnimMs/pillAnimMs，只按帧 dt 推进（冻结
# dt=0 即停摆），摆动相位改走它；恢复播放从冻住
# 的位置/相位接着走，音乐没了淡出逻辑不变（淡出
# 中 dt 非 0、照旧轻飘消散）。已核：两层再无其他
# 按帧时间源（宿主只喊 start/freeze/fade/stop，
# 无外部动画器）。含 v891 全部改动。未 commit/push。
# versionCode 892。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v892-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb892-classes /tmp/bb892-dex /tmp/bb892-stubs && mkdir -p /tmp/bb892-classes /tmp/bb892-dex /tmp/bb892-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb892-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb892-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb892-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb892-classes && $JDK/bin/jar --create --file /tmp/bb892-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb892-dex /tmp/bb892-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb892-apktool && cp -r $APKTOOL_DIR /tmp/bb892-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 892/' /tmp/bb892-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb892-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb892-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb892-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb892-base.apk")
zo = zipfile.ZipFile("/tmp/bb892-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb892-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb892-unsigned.apk /tmp/bb892-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb892-signed.apk /tmp/bb892-aligned.apk
$BT/apksigner verify --verbose /tmp/bb892-signed.apk
cp /tmp/bb892-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


