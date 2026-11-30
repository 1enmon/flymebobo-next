#!/bin/bash
# v812: 横屏呼吸灯改贴边（wei 2026-11-30
# 指出平板横屏呼吸灯离边悬着不是他定的）。
# 只动 BubbleWindow 的 applyLightDotPos 横屏
# 分支一处：lightDotParams.x 由 dp(10) 改 0，
# 与竖屏贴边一致。【来由】v749 横屏钉左上时
# 实现自作主张留了离左 10dp 的悬浮边，wei
# 明确说没定过这条、要贴边。【不动】纵向锚
# 点离顶 56dp、横屏不可拖、竖屏自由停放
# （lightDotY)、细条本体/光晕/呼吸行为、光
# 晕窗口口径（与竖屏 x=0 同口径，不新开窗口
# 层）。累积 v564-v811。未 commit/push。
# versionName 仍 2.5.5（versionCode 812）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v812-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb812-classes /tmp/bb812-dex && mkdir -p /tmp/bb812-classes /tmp/bb812-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb812-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb812-classes && $JDK/bin/jar --create --file /tmp/bb812-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb812-dex /tmp/bb812-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb812-apktool && cp -r $APKTOOL_DIR /tmp/bb812-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 812/' /tmp/bb812-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb812-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb812-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb812-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb812-base.apk")
zo = zipfile.ZipFile("/tmp/bb812-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb812-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb812-unsigned.apk /tmp/bb812-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb812-signed.apk /tmp/bb812-aligned.apk
$BT/apksigner verify --verbose /tmp/bb812-signed.apk
cp /tmp/bb812-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


