#!/bin/bash
# v728: 识屏取字探针（wei 2026-11-29 晚拍板，
# 只验「借 Aicy OCR 取字通不通」，不接识别管线）：
# 两个入口共用一条链——① 控制中心磁贴「识别
# 屏幕」恢复触发（经 RecognizeActivity 中转收
# 起面板）；② Flyme 识屏栏新增「识别」钮
# （AiBarButtonHook 塞 J0 进 AiBarActivity 建
# 议行、A0.M 截点击，src=aibar）。
# 链路：扫光动画 → SystemUI 内截屏（ScreenCapture
# 反射 captureDisplay / 老 screenshot 兜底）存
# PNG 到 /sdcard/flymebobo/ocr_probe.png → 广播
# OCR_REQUEST(src+shot) → Aicy 进程 OcrDirectProbe：
# 方案 A 直调 PlatformOcrEngine
# .recognizeTextFromBitmap（Proxy 续体接
# OcrResult.text），快速失败退方案 B
# ScreenOcrRelay 广播中继；结果经 OCR_TEXT 回
# SystemUI，onScreenOcrProbeResult 只落日志
# （OCR relay got len= + 前 200 字样本）+ 药丸
# 报「识别到 N 字」。每步留痕、16s 超时兜底。
# 其余一律不动。累积 v564-v727 内容。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v728-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb728-classes /tmp/bb728-dex && mkdir -p /tmp/bb728-classes /tmp/bb728-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb728-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb728-classes && $JDK/bin/jar --create --file /tmp/bb728-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb728-dex /tmp/bb728-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb728-apktool && cp -r $APKTOOL_DIR /tmp/bb728-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 728/' /tmp/bb728-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb728-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb728-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb728-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb728-base.apk")
zo = zipfile.ZipFile("/tmp/bb728-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb728-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb728-unsigned.apk /tmp/bb728-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb728-signed.apk /tmp/bb728-aligned.apk
$BT/apksigner verify --verbose /tmp/bb728-signed.apk
cp /tmp/bb728-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
