#!/bin/bash
# v759: 只修 v757 票面页「排版还是挤挤的」
# （wei 01:01 实测截图：座位被 fallback 挤
# 到日期行与检票口抢一行溢出截断、底行倒
# 计时带日期尾巴也被截断；主列被固定存根
# 64/80dp + 各层边距吃到只剩约 200dp）：
# ① ticketCountdown 未过点去掉「 · MM-dd
# HH:mm」日期尾巴（上面两行已有、纯冗余，
# 一刀省约 90dp；已过点「时间：…（已过）」
# 支保留完整时间）。
# ② 存根栏宽改按内容量测 ticketStubWidth
# （22sp 粗实测 + 左右各 6dp，火车票封顶
# 68dp / 机票 76dp），省出的宽还给主列；
# 座位回底行，fallback 阈值随新可用宽与短
# 倒计时自然重算；真触发时日期行先舍星期
# 再单行省略，口段仍保底整词。
# ③ 票面盒右内边距归零（撕线缺口贴边需
# 要），改由主体列自带右内边距 12dp——各
# 行右端距票面右缘至少 12dp、不贴边不被
# 裁；ticketRightWidth 公式同步（盒左 12
# + 主体右 12 替代旧的盒左右 24）。
# 只动 BubbleWindow 票面页，其余不动。
# 累积 v564-v758。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v759-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb759-classes /tmp/bb759-dex && mkdir -p /tmp/bb759-classes /tmp/bb759-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb759-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb759-classes && $JDK/bin/jar --create --file /tmp/bb759-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb759-dex /tmp/bb759-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb759-apktool && cp -r $APKTOOL_DIR /tmp/bb759-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 759/' /tmp/bb759-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb759-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb759-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb759-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb759-base.apk")
zo = zipfile.ZipFile("/tmp/bb759-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb759-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb759-unsigned.apk /tmp/bb759-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb759-signed.apk /tmp/bb759-aligned.apk
$BT/apksigner verify --verbose /tmp/bb759-signed.apk
cp /tmp/bb759-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

