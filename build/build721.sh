#!/bin/bash
# v721: 摘要/打标快速模式默认开（wei 2026-11-29 定：
# 当日实验证实 Aicy 快速 = 不思考的云端轻量档、快且
# 省额度，遂拍板默认打开）。改动四处：① MainActivity
# 两个开关行 Feature 声明默认 false→true；② MainActivity
# .defaultFor 对 aiSummaryFast/aiTagsFast 不再承接已下
# 线的旧全局 aiAicyFast（存量值会把快速悄悄压成关），
# 无存值时直接 true；③ NotificationService.aiFastFor
# 同口径（与 UI 显示一致）；④ 两个开关从开拨到关时
# Toast 提醒「已关闭快速模式：将改走云端思考，速度
# 变慢、需要联网，可能会消耗 token。」（拨开不提示）。
# 语义只改“无已存值时的默认”，手动拨过的值不动；
# 其他 AI 开关默认（总开关、摘要/打标本身、早报/回顾
# 快速默认关）一律未动。累积 v564-v720 全部内容。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v721-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb721-classes /tmp/bb721-dex && mkdir -p /tmp/bb721-classes /tmp/bb721-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb721-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb721-classes && $JDK/bin/jar --create --file /tmp/bb721-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb721-dex /tmp/bb721-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb721-apktool && cp -r $APKTOOL_DIR /tmp/bb721-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 721/' /tmp/bb721-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb721-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb721-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb721-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb721-base.apk")
zo = zipfile.ZipFile("/tmp/bb721-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb721-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb721-unsigned.apk /tmp/bb721-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb721-signed.apk /tmp/bb721-aligned.apk
$BT/apksigner verify --verbose /tmp/bb721-signed.apk
cp /tmp/bb721-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
