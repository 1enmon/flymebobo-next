#!/bin/bash
# v729: 修 v728 识屏探针的两个真机问题：
# ① AiBar 塞钮把 Aicy 搞成崩溃循环（日志实证：
# 入参 List 只读、原地 add 抛 Unsupported-
# OperationException；手工 J0 一堆 null 字段
# 渲染期带崩进程）→ AiBarButtonHook 严格
# fail-open：只许新 ArrayList 整体替换入参，
# 替换不了打 inject skip readonly 放弃；J0
# 改克隆原生建议项（全字段照抄，只改 id/文
# 案/图标）；A0.M 点击钩子同样 fail-open。
# ② OCR 主次对调：B 广播中继 v728 已实证可
# 用，升为默认主路；A 直调引擎降为机会主义
# ——先探截屏文件可读/非空/新鲜（shot probe
# readable/len 落日志）才试，不可读直接走 B。
# 其余链路（双入口、扫光、回执、日志锚点）
# 不动。累积 v564-v728 内容。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v729-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb729-classes /tmp/bb729-dex && mkdir -p /tmp/bb729-classes /tmp/bb729-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb729-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb729-classes && $JDK/bin/jar --create --file /tmp/bb729-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb729-dex /tmp/bb729-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb729-apktool && cp -r $APKTOOL_DIR /tmp/bb729-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 729/' /tmp/bb729-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb729-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb729-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb729-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb729-base.apk")
zo = zipfile.ZipFile("/tmp/bb729-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb729-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb729-unsigned.apk /tmp/bb729-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb729-signed.apk /tmp/bb729-aligned.apk
$BT/apksigner verify --verbose /tmp/bb729-signed.apk
cp /tmp/bb729-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
