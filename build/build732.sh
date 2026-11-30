#!/bin/bash
# v732: 只收紧 AiBar 塞钮的模板条件。v731
# 机械上塞进去了（t0 build via unsafe +
# field-append ok 都打出），但每次都是
# tpl=last、stateSize 1->2：proceed 后状
# 态列表里只有宿主自造的「问AI助手」一项
# （LiveData 首发半表，含「分词」的完整
# 表还没到），代码退到 last 兜底克隆了
# 它，改名换图后渲染端随即把 Aicy 进程
# 带崩（崩溃循环复发，与 v728 空字段 J0
# 同族）。v732 删除位图/last 两级兜底，
# 模板只认「分词」：找不到、或
# stateSize < 2，一律跳过并记
# inject skip waiting-fenci，等后续 u()
# 带完整表重建时再塞。field-append 缝、
# Unsafe 造 T0、克隆分词全字段只改
# id/文案/图标、插模板后一位、id 去重、
# fail-open、点击钩子、OCR（B 主 A 辅）
# 全部保持 v731 口径。累积 v564-v731。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v732-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb732-classes /tmp/bb732-dex && mkdir -p /tmp/bb732-classes /tmp/bb732-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb732-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb732-classes && $JDK/bin/jar --create --file /tmp/bb732-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb732-dex /tmp/bb732-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb732-apktool && cp -r $APKTOOL_DIR /tmp/bb732-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 732/' /tmp/bb732-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb732-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb732-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb732-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb732-base.apk")
zo = zipfile.ZipFile("/tmp/bb732-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb732-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb732-unsigned.apk /tmp/bb732-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb732-signed.apk /tmp/bb732-aligned.apk
$BT/apksigner verify --verbose /tmp/bb732-signed.apk
cp /tmp/bb732-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
