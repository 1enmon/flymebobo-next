#!/bin/bash
# v902: 全部「不透明度」统一改「透明度」（wei 定：名字
# 和数值一起翻、效果不变）。只翻 UI 层、只改
# MainActivity：buildLightStyleSliderRow 加 flipAlpha
# 重载——五根滑杆（面板「透明度」idx3、信息卡/音乐卡/
# 便签/通知卡透明度 idx5–8）显示值 = 100 − 内部不透明
# 值，拖动写回 = 100 − 显示值；范围按翻转后给（主杆与
# 信息/音乐/便签：透明 0–70；通知卡：透明 0–100），默
# 认显示面板 21、信息/音乐/便签 0、通知卡 100。内部存
# 储恒为不透明值：lightPanelStyle 打包串、FeatureFlags
# 解析/钳位、BubbleWindow 全部消费点、导入导出与出厂
# 默认串一字未动，老配置无损、装上不碰滑杆效果与
# v901 完全一致。搜索索引四条名字/路径同步改，旧词
# 「不透明」留在同义词里仍可搜到。
# versionCode 902。

set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v902-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb902-classes /tmp/bb902-dex /tmp/bb902-stubs && mkdir -p /tmp/bb902-classes /tmp/bb902-dex /tmp/bb902-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb902-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb902-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb902-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb902-classes && $JDK/bin/jar --create --file /tmp/bb902-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb902-dex /tmp/bb902-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb902-apktool && cp -r $APKTOOL_DIR /tmp/bb902-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 902/' /tmp/bb902-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb902-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb902-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb902-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb902-base.apk")
zo = zipfile.ZipFile("/tmp/bb902-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb902-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb902-unsigned.apk /tmp/bb902-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb902-signed.apk /tmp/bb902-aligned.apk
$BT/apksigner verify --verbose /tmp/bb902-signed.apk
cp /tmp/bb902-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


