#!/bin/bash
# v890: 光幕卡「词」开关与普通音乐卡对齐（wei
# 令「保持和普通音乐卡那边一样」）。日志 70 实
# 锤：歌词行一直在流、点「词」行也出来过，但
# v888 的建卡镜像对账 refreshScreenLyricFrom-
# Mirror 把刚翻的字段读回旧值（镜像由 NS 跨进
# 程落盘、滞后于广播；20:53:04 on=true why=
# build → 0.3s 后 on=false），wei 评「开关无
# 效、歌词行不出现」。普通卡的 lightLyricFollow
# 是纯进程内字段：点键翻字段、建卡读字段、从
# 不落盘也从不回读。本版照此：删对账方法与其
# 建卡调用点，光幕字段回归「首次懒加载一次、
# 此后只由点键翻写」；持久化广播（NS 落盘供重
# 启与 NS 自愈 screenLyricWanted 读）保留、只
# 不再反向喂回本进程。v888 的 NS 自愈武装与建
# 卡重武装发送（是命令不是状态）保留，诊断行
# Music screen lyric state 保留。含 v889 全部
# 改动。未 commit/push。
# versionCode 890。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v890-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb890-classes /tmp/bb890-dex /tmp/bb890-stubs && mkdir -p /tmp/bb890-classes /tmp/bb890-dex /tmp/bb890-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb890-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb890-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb890-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb890-classes && $JDK/bin/jar --create --file /tmp/bb890-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb890-dex /tmp/bb890-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb890-apktool && cp -r $APKTOOL_DIR /tmp/bb890-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 890/' /tmp/bb890-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb890-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb890-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb890-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb890-base.apk")
zo = zipfile.ZipFile("/tmp/bb890-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb890-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb890-unsigned.apk /tmp/bb890-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb890-signed.apk /tmp/bb890-aligned.apk
$BT/apksigner verify --verbose /tmp/bb890-signed.apk
cp /tmp/bb890-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


