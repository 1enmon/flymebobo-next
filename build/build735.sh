#!/bin/bash
# v735: 今日卡改版（wei 预览定稿）+ 摘要卡下线。
# 今日卡：头部时间+日期（含农历）照旧；天气改
# 实时拉（打开面板托 NS 代拉 Open-Meteo，30
# 分钟缓存，不读早报快照）；中段行程（最近未来
# 信息卡）+待取件（码大字直给）两行；「今日一
# 句」与摘要生成合并——后台随机自刷新（25–100
# 分钟随机、深夜暂停、开机/NS 起来自恢复排
# 期），摘要为主料揉今日上下文，新摘要产生立
# 即顺带刷；没事时 AI 说闲时句，AI 不可用且有
# 事时退摘要原文；卡脚收纳/时光机/今日已处理
# 计数；全空清闲版；细条仍 v658 透明无底。摘
# 要卡下线：生成照旧，面板不再单独渲染，音乐
# 卡升为今日卡下第一张；摘要闪烁已看判定仍挂
# 开面板（stopLightSummaryFlash）。其余全同
# v734（黑匣子、塞钮、OCR 全链）。累积 v564-v734。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v735-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb735-classes /tmp/bb735-dex && mkdir -p /tmp/bb735-classes /tmp/bb735-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb735-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb735-classes && $JDK/bin/jar --create --file /tmp/bb735-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb735-dex /tmp/bb735-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb735-apktool && cp -r $APKTOOL_DIR /tmp/bb735-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 735/' /tmp/bb735-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb735-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb735-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb735-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb735-base.apk")
zo = zipfile.ZipFile("/tmp/bb735-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb735-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb735-unsigned.apk /tmp/bb735-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb735-signed.apk /tmp/bb735-aligned.apk
$BT/apksigner verify --verbose /tmp/bb735-signed.apk
cp /tmp/bb735-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
