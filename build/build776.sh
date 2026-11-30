#!/bin/bash
# v776: 选字工具栏新增独立条目「煤气泡识屏」
# （wei 03:54 定：识屏栏 AiBar 一律不动，品牌
# 入口立在顶部系统选字工具栏）。manifest 给
# RecognizeActivity 加 activity-alias
# （.RecognizeScreenAlias，label=煤气泡识屏，
# 图标=应用图标，PROCESS_TEXT+text/plain），
# 与现有「识别」条目并列出现在选字菜单（含
# ⋮ 溢出），互不影响。RecognizeActivity 按
# component 判别名拉起 → 不处理选中文字，
# 直接广播 ACTION_TILE_RECOGNIZE（src=pick）
# 走识屏全链（截屏 OCR→本地/AI 识别→落卡+
# 新通知），与磁贴/识屏栏「识别」同一条链，
# 去重/红线/落卡口径全同现行。AiBar 注入
# 代码零改动。
# 累积 v564-v775。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v776-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb776-classes /tmp/bb776-dex && mkdir -p /tmp/bb776-classes /tmp/bb776-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb776-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb776-classes && $JDK/bin/jar --create --file /tmp/bb776-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb776-dex /tmp/bb776-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb776-apktool && cp -r $APKTOOL_DIR /tmp/bb776-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 776/' /tmp/bb776-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb776-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb776-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb776-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb776-base.apk")
zo = zipfile.ZipFile("/tmp/bb776-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb776-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb776-unsigned.apk /tmp/bb776-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb776-signed.apk /tmp/bb776-aligned.apk
$BT/apksigner verify --verbose /tmp/bb776-signed.apk
cp /tmp/bb776-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

