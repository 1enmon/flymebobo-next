#!/bin/bash
# v761: 缩小歌词药丸与摘要药丸的点击范围
# （wei 01:31 原话）。小签窗口新增 OnCompute-
# InternalInsetsListener：主药丸被歌词（脉冲显
# 示且无到达钥匙/提醒/早报标记）或 AI 摘要
# （lightAiPillShowing）占着时，窗口可触区收回
# 到可见本体并集（签+主药丸+副药丸+角标），根
# padding 的透明扩圈（上下/内侧各 12dp）不再
# 吃点击、穿透给下层；其余时候整窗照旧——呼
# 吸灯本人的 +12dp 扩区口径（v596/v702）、到
# 达闪与消息提醒药丸均不动。
# 只动 BubbleWindow 小签窗口触摸，其余不动。
# 累积 v564-v760。未 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v761-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb761-classes /tmp/bb761-dex && mkdir -p /tmp/bb761-classes /tmp/bb761-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb761-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb761-classes && $JDK/bin/jar --create --file /tmp/bb761-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb761-dex /tmp/bb761-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb761-apktool && cp -r $APKTOOL_DIR /tmp/bb761-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 761/' /tmp/bb761-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb761-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb761-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb761-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb761-base.apk")
zo = zipfile.ZipFile("/tmp/bb761-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb761-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb761-unsigned.apk /tmp/bb761-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb761-signed.apk /tmp/bb761-aligned.apk
$BT/apksigner verify --verbose /tmp/bb761-signed.apk
cp /tmp/bb761-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"

