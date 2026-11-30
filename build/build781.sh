#!/bin/bash
# v781: 两处补（wei 04:40 复验 v780
# 后），其余全保留 v780（去结果框、标
# 题图标+「识别」、四项撤销、K0.a 点
# 击截获、守 MenuInflater 改名）：
# (1) src=explain 链去扫光蓝框——点识
# 屏菜单「识别」启动识别时不再显示整
# 屏蓝色扫光框 overlay。wei 说的「识
# 别框」就是这个框（结果卡 v780 已去
# 掉、那部分对了）。分叉在
# BubbleWindow.startScreenRecognize：
# src=explain 跳过 showScanAnimation，
# 日志锚 "Scan frame skipped
# src=explain"；识别本体（取字→送
# AI→落卡+通知）照常。其他来源的框
# 不动。
# (2) 对齐口径纠正——偏的是文字不是
# 图标：v780 的 ALIGN_CENTER 在
# getSize 里按图标高度改写 Font
# Metrics，把本项行高/基线撑得与同
# 排纯文字项（复制/全选/翻译）不一
# 致。换自定义 VisualCenterImage
# Span（AiBarButtonHook）：getSize
# 绝不碰 FontMetrics（本项与邻项同
# 高同基线），draw 时按 Paint 的
# FontMetrics 把图标图形本体的视觉
# 中心画到文字视觉中心上，平移比例
# 常量 ICON_VIS_CENTER_FRAC=0.50
# （实测图标背景铺满画布、前景 bbox
# 中心恰在 0.50；真机差一两像素只
# 改这个常量）。尺寸维持 22sp 档。
# 累积 v564-v780。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v781-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb781-classes /tmp/bb781-dex && mkdir -p /tmp/bb781-classes /tmp/bb781-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb781-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb781-classes && $JDK/bin/jar --create --file /tmp/bb781-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb781-dex /tmp/bb781-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb781-apktool && cp -r $APKTOOL_DIR /tmp/bb781-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 781/' /tmp/bb781-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb781-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb781-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb781-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb781-base.apk")
zo = zipfile.ZipFile("/tmp/bb781-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb781-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb781-unsigned.apk /tmp/bb781-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb781-signed.apk /tmp/bb781-aligned.apk
$BT/apksigner verify --verbose /tmp/bb781-signed.apk
cp /tmp/bb781-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

