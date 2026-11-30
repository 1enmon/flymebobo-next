#!/bin/bash
# v757: 火车票/机票票面式重写（预览 huo-che-piao-
# yu-ji-piao-piao-mian-zhong-she-ji 点准，wei
# 00:29「做出来看看」；wei 00:33 补：火车票底行
# 也加倒计时）：
# ① 同图纸：左存根（火车票=车次大字+车型+日期
# 词；机票=航班号大字+航司+日期词，航司按航班
# 号 IATA 前缀查、查不到退「航班」）+ 虚线撕线
# （TearView 自绘 DashPathEffect，上下半圆缺口
# 用今日卡底色盖圆；票面自带微提亮的脸
# ticketFace，缺口才咬得出来；盒竖内边距归零、
# 由存根/主体列自带，撕线贴满票面上下边）。
# ② 主体三行：站名对排（单行+面板通用跑马灯
# applyLightScroll——wei 00:29「站名那点可以
# 用滚动播放」，超宽才滚、放得下静止；各带下
# 方发车/起飞时间；到达时间 InfoParse 没解
# 析，整段不排不编造）／日期+检票口/登机口整
# 行横排（v756 口段保底口径保留）／底行座位靠
# 左+琥珀倒计时居中+删除靠右——火车票「距发
# 车」、机票「距起飞」同算法（ticketCountdown，
# 按当前时刻与绝对 eventTime 现算、已过走「已
# 过」口径）。
# ③ 塞不下铁律（wei 00:28）：底行先量宽（座
# 位+倒计时+删除 vs 右栏可用宽）——放不下座
# 位挪去日期行尾、倒计时优先保；字段缺失整段
# 塌陷；全页无竖排无压字。其余页/旧摆法不动。
# 累积 v564-v756。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v757-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb757-classes /tmp/bb757-dex && mkdir -p /tmp/bb757-classes /tmp/bb757-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb757-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb757-classes && $JDK/bin/jar --create --file /tmp/bb757-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb757-dex /tmp/bb757-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb757-apktool && cp -r $APKTOOL_DIR /tmp/bb757-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 757/' /tmp/bb757-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb757-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb757-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb757-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb757-base.apk")
zo = zipfile.ZipFile("/tmp/bb757-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb757-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb757-unsigned.apk /tmp/bb757-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb757-signed.apk /tmp/bb757-aligned.apk
$BT/apksigner verify --verbose /tmp/bb757-signed.apk
cp /tmp/bb757-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

