#!/bin/bash
# v964 / 2.5.6（只出测试包、不上线）：基线=v963 工作树
# （含 v960 供血灯 + v962 识图结构定位 + v963 审计修复，
# 全部原样保留）。
# ⚠ 本包仍含 v961 自用 99h（QQFreeMode TARGET 99h /
# MAX_ATTEMPTS 350 只进 wei 自用线，正式提交/发版前须按
# build/qqfree-99h-selfuse.patch 剥离）。
# 本版只做一件 UI 改动（wei 2026-12-03 03:09-03:12 定）：
# 识图「识别不出/失败」提示改便签形态。原状：图片链
# onPickImageResult 的 aiFail 分支弹边缘药丸「识别没
# 成功，再试一次」。改后：与识字（文字链）一样的结果
# 呈现——走 showManualCard(MANUAL_SRC_NONE) → 既有悬浮
# 便签 showManualNoteCard（黄便签纸+胶带+手绘红叉，
# 未识别便签：manualNote=2、正文=失败文案、manualNote-
# NoRetry 无原文不出再试一次按钮），浮在屏幕上、不自
# 动进面板（收进面板仍靠便签上既有按钮、用户点才进，
# 与识字结果便签同待遇）；便签构建失败回落面板式卡面
# （ftv 承接正文），同文字链兜底。范围只限图片链这一
# 条失败路径：识图成功呈现、文字链两处同名药丸、其他
# 药丸一律不动。只改 BubbleWindow.java 一处。
# 不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v964-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb964-classes /tmp/bb964-dex /tmp/bb964-stubs /tmp/bb964-driver-classes /tmp/bb964-driver-dex && mkdir -p /tmp/bb964-classes /tmp/bb964-dex /tmp/bb964-stubs /tmp/bb964-driver-classes /tmp/bb964-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb964-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb964-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb964-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb964-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb964-driver-classes && $JDK/bin/jar --create --file /tmp/bb964-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb964-driver-dex /tmp/bb964-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb964-classes && $JDK/bin/jar --create --file /tmp/bb964-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb964-dex /tmp/bb964-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb964-apktool && cp -r $APKTOOL_DIR /tmp/bb964-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 964/' /tmp/bb964-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb964-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb964-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb964-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb964-base.apk")
zo = zipfile.ZipFile("/tmp/bb964-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb964-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb964-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb964-unsigned.apk /tmp/bb964-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb964-signed.apk /tmp/bb964-aligned.apk
$BT/apksigner verify --verbose /tmp/bb964-signed.apk
cp /tmp/bb964-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
