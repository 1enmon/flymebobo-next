#!/bin/bash
# v837: 在 v836 之上（wei 逐项定，静默规则卡之后轮到
# 「外观」呼吸灯与面板卡）——只做颜色统一，结构/顺序/
# 文案/默认值/键/接线一字不动，Feature 定义与 v836
# 逐字全等（已自动比对 41 条零差异）：
# 青绿口径 = 预览取色 PILL_TEAL #0D9F8A（浅青底
# PILL_TEAL_BG #E6F5F2、未选灰 #EEEEEE 沿用既有）。
# 1. 卡内全部开关开态：buildSwitch 的青绿圈定扩七
#    键（lightTodayCard/longPressMenu/lightMusicCard/
#    musicVideo/musicLed/infoCards/infoRemind，均只在
#    本卡 buildSubSwitch，不误染别卡）。
# 2. 面板颜色分段 themeSeg：accent 蓝 -> 青绿（构造
#    参数圈定本卡，SegControl 共用轨道色不动，与
#    v835 静默规则分段同口径）。
# 3. 八条滑杆（面板五杆 buildLightStyleSliderRow +
#    细条长度/上下位置/横屏位置）：值标 + 进度/拇指
#    着色蓝 -> 青绿（四构建器只在本卡用）。
# 4. 呼吸灯色点选中描边：paintLightColorChip 与自
#    定义点的选中环 L_INK -> 青绿。
# 5. 卡头右侧摘要标：flatCardHead 与 AI 卡共用不
#    动，本卡建后单独覆写 lightHeadSummary 为青绿。
# 本卡未在本轮清单内的蓝点保留原样、已报备：打开
# 方式两示意图卡、呼吸灯位置 chips（共用
# paintRecallTtlChip）、信息卡提醒提前量 chips。
# 提醒/AI/数据与关于三卡仍维持蓝，等后续逐卡统一。
# 未 commit/push。versionCode 837。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v837-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb837-classes /tmp/bb837-dex /tmp/bb837-stubs && mkdir -p /tmp/bb837-classes /tmp/bb837-dex /tmp/bb837-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb837-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb837-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb837-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb837-classes && $JDK/bin/jar --create --file /tmp/bb837-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb837-dex /tmp/bb837-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb837-apktool && cp -r $APKTOOL_DIR /tmp/bb837-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 837/' /tmp/bb837-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb837-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb837-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb837-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb837-base.apk")
zo = zipfile.ZipFile("/tmp/bb837-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb837-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb837-unsigned.apk /tmp/bb837-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb837-signed.apk /tmp/bb837-aligned.apk
$BT/apksigner verify --verbose /tmp/bb837-signed.apk
cp /tmp/bb837-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


