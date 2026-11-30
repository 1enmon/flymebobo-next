#!/bin/bash
# v825: wei 验 v824 终定三处——①「太细」：细条
# 芯宽 2dp 回 4dp（白芯横向渐变不变，整圆头半径
# 随半宽改 2dp；药丸间距等派生量跟 4dp 走）。②
# 「太长」指细条本体：wei 亲令「把呼吸灯两头缩
# 一点」——渲染长在名义条长上固定两头各缩 8dp
# （渲染长 = 条长 - 16、topMargin 8dp 居中），
# 窗口/锚点/光晕仍按名义条长。光晕没问题、全保
# 留 v824（位图/窗高 = 条长 + 48、上下各漫
# 24dp、宽 72dp、SRC_IN 色调与强度乘子呼吸）。
# ③细边长度量程下限从 64 放宽到 44dp（滑杆
# min、parseLightStripLen 夹取、resolveStripLen
# 旧键回落夹取、落盘夹取四处），默认 96、上限
# 140 不变，存量值照旧赢。
# 其余全从 v824（alpha 位图光云 + SRC_IN 色调、
# 强度乘子呼吸、v820 位置即时、v818 窗口类型）。
# 累积 v564-v824。未 commit/push。
# versionName 仍 2.5.5（versionCode 825）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v825-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb825-classes /tmp/bb825-dex /tmp/bb825-stubs && mkdir -p /tmp/bb825-classes /tmp/bb825-dex /tmp/bb825-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb825-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb825-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb825-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb825-classes && $JDK/bin/jar --create --file /tmp/bb825-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb825-dex /tmp/bb825-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb825-apktool && cp -r $APKTOOL_DIR /tmp/bb825-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 825/' /tmp/bb825-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb825-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb825-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb825-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb825-base.apk")
zo = zipfile.ZipFile("/tmp/bb825-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb825-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb825-unsigned.apk /tmp/bb825-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb825-signed.apk /tmp/bb825-aligned.apk
$BT/apksigner verify --verbose /tmp/bb825-signed.apk
cp /tmp/bb825-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


