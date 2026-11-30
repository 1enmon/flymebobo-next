#!/bin/bash
# v736: 只修今日一句的回包解析（v735 真机截图
# 实证：天气/农历/清闲版/计数全对，唯独 AI 按
# JSON 形状回包还带 markdown 围栏，旧解析只挡
# { 开头、围栏货整坨上了卡）。口径：要纯文本
# 一句——TODAY_DEFAULT 末尾明确「只输出这一句
# 话，不要 JSON、不要代码块、不要引号包裹」；
# 解析端防御性拆包 cleanTodayLineReply：剥围
# 栏 → JSON 取 message/summary/text 等字段 →
# 正则抽最像句子的中文段 → 终检，全失败回
# ok=false 保留上一句并打 Today line parse
# fallback，原文绝不上卡。其余全同 v735（今日
# 卡改版 + 摘要卡下线 + 黑匣子/塞钮/OCR 全链）。
# 累积 v564-v736。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v736-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb736-classes /tmp/bb736-dex && mkdir -p /tmp/bb736-classes /tmp/bb736-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb736-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb736-classes && $JDK/bin/jar --create --file /tmp/bb736-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb736-dex /tmp/bb736-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb736-apktool && cp -r $APKTOOL_DIR /tmp/bb736-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 736/' /tmp/bb736-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb736-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb736-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb736-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb736-base.apk")
zo = zipfile.ZipFile("/tmp/bb736-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb736-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb736-unsigned.apk /tmp/bb736-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb736-signed.apk /tmp/bb736-aligned.apk
$BT/apksigner verify --verbose /tmp/bb736-signed.apk
cp /tmp/bb736-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
