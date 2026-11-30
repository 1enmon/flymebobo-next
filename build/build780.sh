#!/bin/bash
# v780: 三件事（wei 04:33-04:35 实测后
# 定版），其余全保留 v779（K0.a 点击截
# 获、守 MenuInflater 改名、四项撤销）：
# (1) src=explain 链去悬浮框——点「识
# 别」识别完成后不再弹原磁贴那套「识别
# 结果」ManualCard：认出照常静默落卡+
# 通知，没认出/失败只发一条通知。分叉
# 在 BubbleWindow.onScreenOcrAiResult：
# 来源靠 onScreenOcrDeliver 送 AI 时暂
# 存的 ocrAiSrc 认（广播本身不带 src），
# 日志锚 "Manual card skipped
# src=explain"；其他来源悬浮框不动。
# (2) 标题改回图标+「识别」——ImageSpan
# 图标真机已验渲染成功、图标本身就是
# 牌子，文字只要两字（OUR_TITLE 改
# 「识别」，认人纯文本同步）；标题短了
# 被挤进 ⋮ 的「翻译」能回主排。
# (3) 图标对齐改中线居中（ImageSpan
# ALIGN_CENTER 代替基线对齐，原先真机
# 看着偏高）、尺寸 18sp 放大一档到约
# 22sp（×1.2，略大于字面、不撑行高）。
# 累积 v564-v779。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v780-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb780-classes /tmp/bb780-dex && mkdir -p /tmp/bb780-classes /tmp/bb780-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb780-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb780-classes && $JDK/bin/jar --create --file /tmp/bb780-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb780-dex /tmp/bb780-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb780-apktool && cp -r $APKTOOL_DIR /tmp/bb780-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 780/' /tmp/bb780-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb780-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb780-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb780-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb780-base.apk")
zo = zipfile.ZipFile("/tmp/bb780-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb780-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb780-unsigned.apk /tmp/bb780-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb780-signed.apk /tmp/bb780-aligned.apk
$BT/apksigner verify --verbose /tmp/bb780-signed.apk
cp /tmp/bb780-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

