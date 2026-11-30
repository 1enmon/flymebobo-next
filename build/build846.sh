#!/bin/bash
# v846: wei 2026-11-30 定「识别时间过长就换通道」——
# 手动识别文字链（handleManualRecognize）借道腿
# 改 15 秒赛跑：aicyAskInternal 加 awaitSec 上限
# 重载（默认 90 秒口径不变，摘要/打标等其它调用
# 方一字未动），文字链经 aicyAskDirectTimed 等
# 15 秒；没定案即摘除 aicyPending 槽（迟到回包被
# 接收器 slot==null 丢弃，不二次落卡、不覆盖回
# 退结果）、置位 aicyAwaitTimedOut，调用方按
# miss=borrow-timeout15s 立即走原摘要路线回退
# （与 borrow-null 同路、归因分开）。图片链不走
# 借道、未碰；OCR 链（handleOcrAiRecognize）未
# 碰。保留 v845 全部（导出配置作默认等）。未
# commit/push。versionCode 846。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.5-v846-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb846-classes /tmp/bb846-dex /tmp/bb846-stubs && mkdir -p /tmp/bb846-classes /tmp/bb846-dex /tmp/bb846-stubs
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb846-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb846-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb846-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb846-classes && $JDK/bin/jar --create --file /tmp/bb846-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb846-dex /tmp/bb846-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb846-apktool && cp -r $APKTOOL_DIR /tmp/bb846-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.5/' -e 's/versionCode: 538/versionCode: 846/' /tmp/bb846-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb846-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb846-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb846-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb846-base.apk")
zo = zipfile.ZipFile("/tmp/bb846-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb846-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb846-unsigned.apk /tmp/bb846-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb846-signed.apk /tmp/bb846-aligned.apk
$BT/apksigner verify --verbose /tmp/bb846-signed.apk
cp /tmp/bb846-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"


