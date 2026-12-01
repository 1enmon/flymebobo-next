#!/bin/bash
# v911: 角标样式二选一（wei 2026-12-02 00:38-00:39
# 定：原版数字角标加回来、默认数字，与 v869 红点
# 在设置里选；数字角标比原版小一号、但比 5dp 红
# 点大、数字要看得清）。
# 1) 设置：外观卡「呼吸灯」折叠组末（颜色行下）加
#    「角标样式」chips（数字/红点，与气泡显示同
#    款），键 badgeStyle=num|dot、默认 num；落盘走
#    prefs + SettingsStore.saveAll 镜像文件 +
#    FEATURE_TOGGLE 的 show extra（同 pillShow 口
#    径），搜索索引加一条。
# 2) FeatureFlags：badgeStyle 字段 + parseBadge
#    Style + load() 走 fileOrPrefsString（文件优
#    先、再 prefs），SystemUI 重启后照常读到。
# 3) XposedEntry：FEATURE_TOGGLE 新增 badgeStyle
#    分支——解析 show extra 置 FeatureFlags 后调
#    BubbleWindow.onBadgeStyleChanged 当场换样式，
#    无需重启。
# 4) BubbleWindow：角标本体改恒 TextView，样式由
#    applyLightBadgeStyle 按 FeatureFlags 切换：
#    num = 基线 a8da0d0 原版数字角标小一号（高
#    15dp→13dp、最小宽 15dp→13dp、左右内距
#    3dp→2dp、字 9sp→8sp 白字加粗；计数照原版：
#    收纳栈条数、>9 显 9+）；dot = v869 的 5dp 纯
#    红点、一字不变（切回 dot 时清掉 num 档的最小
#    宽/内距）。位置（恒外侧上角、左/右 margin
#    5dp）与显隐规矩（v632：仅收起态显示、任一药
#    丸展开即隐藏、栈空隐藏）一律不变。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v911-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb911-classes /tmp/bb911-dex /tmp/bb911-stubs && mkdir -p /tmp/bb911-classes /tmp/bb911-dex /tmp/bb911-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb911-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb911-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb911-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb911-classes && $JDK/bin/jar --create --file /tmp/bb911-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb911-dex /tmp/bb911-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb911-apktool && cp -r $APKTOOL_DIR /tmp/bb911-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 911/' /tmp/bb911-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb911-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb911-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb911-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb911-base.apk")
zo = zipfile.ZipFile("/tmp/bb911-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb911-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb911-unsigned.apk /tmp/bb911-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb911-signed.apk /tmp/bb911-aligned.apk
$BT/apksigner verify --verbose /tmp/bb911-signed.apk
cp /tmp/bb911-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
