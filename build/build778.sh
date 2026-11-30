#!/bin/bash
# v778: 修 v777「解释」替换真机不触发。
# 真机日志：explain hook ok 有，但
# explain replaced 一次都没有——h 的
# onCreateActionMode after 回调从未执行
# 到改名（类可能对不上，反编译只有
# 61%）。v778 改打法「守菜单不守类」：
# 在 voiceassistant 进程 hook
# MenuInflater.inflate(int, Menu)，
# resId 为 picker_menu_text(2131689474)
# 或 _english(2131689475) 时 proceed 后
# 对成品 Menu 改名「解释」→「识别」+
# 煤气泡图标，并打调用栈日志
# (menu inflate res= by <frames>) 看清
# 谁在建菜单；栈里 com.meizu.picker 包
# 其他声明 onActionItemClicked 的类顺
# 手补同口径点击截获。h 的两个 hook 保
# 留，onCreateActionMode 先无条件打
# h create fired 判定 h 活不活。其余口
# 径同 v777（四项撤销保留、只改解释、
# fail-open、featureOn 开关门）。
# 累积 v564-v777。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v778-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb778-classes /tmp/bb778-dex && mkdir -p /tmp/bb778-classes /tmp/bb778-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb778-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb778-classes && $JDK/bin/jar --create --file /tmp/bb778-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb778-dex /tmp/bb778-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb778-apktool && cp -r $APKTOOL_DIR /tmp/bb778-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 778/' /tmp/bb778-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb778-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb778-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb778-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb778-base.apk")
zo = zipfile.ZipFile("/tmp/bb778-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb778-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb778-unsigned.apk /tmp/bb778-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb778-signed.apk /tmp/bb778-aligned.apk
$BT/apksigner verify --verbose /tmp/bb778-signed.apk
cp /tmp/bb778-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

