#!/bin/bash
# v741: 只改今日卡下方那片区域的摆法，其余全同 v740——
# wei 22:17 截图里完整形态下三行纵向紧叠（计数行「今日
# 已处理 N 条」/ 收纳标题行「收纳 N 条」/ 底部时光机入
# 口行「时光机 N 条 ›」），wei 原话「这三个不能并排吗」：
# 三行并成一行横排贴今日卡下方（buildLightCountsStrip：
# 今日已处理 · 收纳 · 时光机，段间「·」细隔，12sp 一行
# 小字；时光机段可点进时光机、为空时灰字；收纳段纯展
# 示、列表照旧在原位置展开；栈非空时行末保留原标题行
# 的「全部清除」）。只在今日卡完整形态出（细条不带，沿
# v738 口径）；strip 在场时原收纳标题行与底部时光机入
# 口行不再建，细条形态/今日卡关时两者照旧。计数口径
# 全不变。累积 v564-v741。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v741-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb741-classes /tmp/bb741-dex && mkdir -p /tmp/bb741-classes /tmp/bb741-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb741-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb741-classes && $JDK/bin/jar --create --file /tmp/bb741-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb741-dex /tmp/bb741-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb741-apktool && cp -r $APKTOOL_DIR /tmp/bb741-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 741/' /tmp/bb741-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb741-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb741-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb741-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb741-base.apk")
zo = zipfile.ZipFile("/tmp/bb741-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb741-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb741-unsigned.apk /tmp/bb741-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb741-signed.apk /tmp/bb741-aligned.apk
$BT/apksigner verify --verbose /tmp/bb741-signed.apk
cp /tmp/bb741-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
