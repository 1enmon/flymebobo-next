#!/bin/bash
# v760: 按 wei 逐条点准的最终版式重写火车票页
# 与机票页渲染（预览 huo-che-piao-yu-ji-piao-
# mian-zai-she-ji-yu-lan-jian-ji-gu-jia-ban
# 最终版，wei 01:30「做出来」）：
# ① 骨架求稳——废 v757/v759 量宽挪位机制
# （ticketStubWidth/ticketSeatToDate/
# ticketRightWidth 整套删除），票面宽随分页
# 页宽（与摘要框同列同宽），存根定宽 74dp，
# 主体普通纵向堆叠，两页共用 buildTicketFace。
# ② 存根四段：号大字 + 型/航司 + 日期词
# （琥珀）+ 检票口/登机口（没解析到整段塌
# 陷）；撕线沿 v757 TearView。
# ③ 主体四行：站名对排（超宽跑马灯，下方紧
# 贴发车/起飞时间，到达侧时间没解析不排）、
# 日期行只放日期带星期、座位行（座位靠左超
# 宽跑马灯 + 右端撕口小标签「检票」，点它走
# 删卡口径 onInfoCardDelete——自 buildInfo-
# DeleteView 点击体抽出共用）、倒计时独占一
# 行（琥珀左对齐、现算）。卡高约 140dp，分
# 页器按页自身高度量、不裁。
# 只动 BubbleWindow 票面页，其余不动。
# 累积 v564-v759。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v760-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb760-classes /tmp/bb760-dex && mkdir -p /tmp/bb760-classes /tmp/bb760-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb760-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb760-classes && $JDK/bin/jar --create --file /tmp/bb760-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb760-dex /tmp/bb760-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb760-apktool && cp -r $APKTOOL_DIR /tmp/bb760-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 760/' /tmp/bb760-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb760-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb760-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb760-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb760-base.apk")
zo = zipfile.ZipFile("/tmp/bb760-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb760-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb760-unsigned.apk /tmp/bb760-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb760-signed.apk /tmp/bb760-aligned.apk
$BT/apksigner verify --verbose /tmp/bb760-signed.apk
cp /tmp/bb760-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

