#!/bin/bash
# v984 / 2.5.6（只出测试包、不上线）：基线=v983 工作树。
# 本版唯一改动（wei 点版）：票面改半透明，让天气背景
# 透出来。落点收口在 BubbleWindow.ticketHalf()（现行
# 票面两块拼合的唯一产色处）+ ticketFace()（备查老
# 方法、同口径对齐）：新增状态位 todayWxBgActive
# （= buildLightTodayCard 的 wxBgOn：infoWxBg 开且
# 有天气、本卡末尾真组装出 InfoWxBgView 时为真，建
# 卡时落值、分页区在其后生成）。为真时票面填充
# alpha 在 v896 信息卡不透明度基础上再乘 0.60（默
# 认 100% → 153/255 ≈ 60% 不透明）；只透填充——描
# 边（结构线）原值、票面文字/二维码/存根文字全不
# 透明原色不动、检票滑存根同理只透其底。覆盖全部
# 走 buildTicketFace 骨架的票页：火车票/机票/电影
# 票/演出票/汽车票/门票；码页 buildPagerCodePage
# 不在范围、未动。天气背景关时不进分流支，票面回
# v896/v765 实色原值一字不改。
# ---- 以下沿革见 build983.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v984-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb984-classes /tmp/bb984-dex /tmp/bb984-stubs /tmp/bb984-driver-classes /tmp/bb984-driver-dex && mkdir -p /tmp/bb984-classes /tmp/bb984-dex /tmp/bb984-stubs /tmp/bb984-driver-classes /tmp/bb984-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb984-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb984-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb984-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb984-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb984-driver-classes && $JDK/bin/jar --create --file /tmp/bb984-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb984-driver-dex /tmp/bb984-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb984-classes && $JDK/bin/jar --create --file /tmp/bb984-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb984-dex /tmp/bb984-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb984-apktool && cp -r $APKTOOL_DIR /tmp/bb984-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 984/' /tmp/bb984-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb984-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb984-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb984-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb984-base.apk")
zo = zipfile.ZipFile("/tmp/bb984-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb984-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb984-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb984-unsigned.apk /tmp/bb984-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb984-signed.apk /tmp/bb984-aligned.apk
$BT/apksigner verify --verbose /tmp/bb984-signed.apk
cp /tmp/bb984-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
