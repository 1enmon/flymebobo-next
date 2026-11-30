#!/bin/bash
# v779: 补 v778 两个尾巴。真机日志
# (BubbleNotify_106) 实锤：改名成功
# (menu inflate res=2131689474 <-
# K0.a.onCreateActionMode)，但点击没截
# 住——真回调类是 K0.a 不是 h。v779：
# (1) hook K0.a 的 onActionItemClicked
# 补点击截获（与 h 版共用 makeClickHooker
# 口径；其体内向 wd/b.q(I)V 的转发在截
# 获点内侧，不另设第二道）；(2) 标题改
# 「煤气泡识别」并做图文混排——
# SpannableString 首字嵌与文字等高、基
# 线对齐的煤气泡图标 ImageSpan，渲染不
# 出则退纯文字（日志锚 explain title
# span ok/fail）；认人比对先剥 U+FFFC
# 占位符再比纯文本。h 的旧 hook 留作摆
# 设。其余口径同 v778（守 MenuInflater
# 改名、四项撤销、只改解释、fail-open、
# featureOn 开关门）。累积 v564-v778。
# 未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v779-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb779-classes /tmp/bb779-dex && mkdir -p /tmp/bb779-classes /tmp/bb779-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb779-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb779-classes && $JDK/bin/jar --create --file /tmp/bb779-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb779-dex /tmp/bb779-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb779-apktool && cp -r $APKTOOL_DIR /tmp/bb779-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 779/' /tmp/bb779-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb779-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb779-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb779-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb779-base.apk")
zo = zipfile.ZipFile("/tmp/bb779-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb779-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb779-unsigned.apk /tmp/bb779-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb779-signed.apk /tmp/bb779-aligned.apk
$BT/apksigner verify --verbose /tmp/bb779-signed.apk
cp /tmp/bb779-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

