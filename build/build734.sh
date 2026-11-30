#!/bin/bash
# v734: 抓崩实锤 + 减变量（不盲改）。
# v733 实证：塞钮模板/位置全对
# （tpl=fenci at=2 stateSize 2->3）渲染
# 期仍带崩 Aicy 进程，崩栈不在咱们日志
# 里。本版两件事：① 黑匣子 AicyCrash
# Guard——onPackageLoaded 的 voice
# assistant 分支尽量早包一层未捕获异常
# 记录器（先落盘 Aicy 私有目录 + 广播，
# 再放行原 handler），下次启动回放，
# 日志锚点 AicyCrash captured/replay；
# ② 克隆钮图标改照抄「分词」原图标，只
# 改 id/文案两处，摘掉自画位图变量。
# 其余全同 v733（waiting-fenci、field-
# append、Unsafe 造 T0、点击钩子、OCR
# 缓存/AI 直喂/落卡/新通知）。累积
# v564-v733。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v734-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb734-classes /tmp/bb734-dex && mkdir -p /tmp/bb734-classes /tmp/bb734-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb734-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb734-classes && $JDK/bin/jar --create --file /tmp/bb734-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb734-dex /tmp/bb734-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb734-apktool && cp -r $APKTOOL_DIR /tmp/bb734-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 734/' /tmp/bb734-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb734-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb734-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb734-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb734-base.apk")
zo = zipfile.ZipFile("/tmp/bb734-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb734-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb734-unsigned.apk /tmp/bb734-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb734-signed.apk /tmp/bb734-aligned.apk
$BT/apksigner verify --verbose /tmp/bb734-signed.apk
cp /tmp/bb734-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
