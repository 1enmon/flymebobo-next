#!/bin/bash
# v815: 在 v814（下载暂停检测）基础上加横屏呼吸
# 灯位置可调（wei 2026-11-30 定：横屏细边太细、
# 长按抓不住，改走设置页滑杆）。新键
# lightDotYLand（签顶占屏高比例 0.06–0.94，字符
# 串 prefs + SettingsStore 镜像 + FEATURE_TOGGLE
# yfrac 广播，与竖屏 lightDotY 同款通道）；
# BubbleWindow 横屏分支 x 仍钉 0 贴边、y 改读该
# 比例（没设过回默认 0.052 ≈ v812 写死的离顶
# 56dp），落位变化时打一行对账日志；设置页横屏
# 滑杆就放在竖屏「上下位置」滑杆正下方（标签
# 「横屏上下位置」）。竖屏分支与拖动不动，横屏
# 仍不开放拖动。累积 v564-v814。
# 未 commit/push。
# versionName 仍 2.5.5（versionCode 815）。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v815-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb815-classes /tmp/bb815-dex && mkdir -p /tmp/bb815-classes /tmp/bb815-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb815-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb815-classes && $JDK/bin/jar --create --file /tmp/bb815-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb815-dex /tmp/bb815-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb815-apktool && cp -r $APKTOOL_DIR /tmp/bb815-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 815/' /tmp/bb815-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb815-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb815-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb815-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb815-base.apk")
zo = zipfile.ZipFile("/tmp/bb815-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb815-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb815-unsigned.apk /tmp/bb815-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb815-signed.apk /tmp/bb815-aligned.apk
$BT/apksigner verify --verbose /tmp/bb815-signed.apk
cp /tmp/bb815-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


