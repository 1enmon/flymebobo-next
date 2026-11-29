#!/bin/bash
# v725: 只删一件（wei 2026-11-29 晚拍板）：v724 刚加的
# 「模型档位」整套删除——实测证明借道三档同落点，档位
# 是摆设。MainActivity 档位节（三档单选行 + 节内合并
# 「快速思考」开关 + 节末小字 + BYOK 置灰挂钩）整节移
# 除；NotificationService.aicyAsk 不再带 "tier" extra；
# AicyBorrow.buildRequest 不再填 tierId（param 3）、
# ask-ok 日志去掉 reqTier 字段。pref aiTier 留着没人读。
# 保留不动：v724 摘兜底（aiChatOnce no fallback 原样）、
# 摘要快速/打标快速两个独立开关行（v721 口径完好）、
# v723 的 OrigSound / 保留原通知同源读 / 目录导出。
# 累积 v564-v724 内容。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v725-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb725-classes /tmp/bb725-dex && mkdir -p /tmp/bb725-classes /tmp/bb725-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb725-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb725-classes && $JDK/bin/jar --create --file /tmp/bb725-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb725-dex /tmp/bb725-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb725-apktool && cp -r $APKTOOL_DIR /tmp/bb725-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 725/' /tmp/bb725-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb725-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb725-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb725-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb725-base.apk")
zo = zipfile.ZipFile("/tmp/bb725-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb725-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb725-unsigned.apk /tmp/bb725-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb725-signed.apk /tmp/bb725-aligned.apk
$BT/apksigner verify --verbose /tmp/bb725-signed.apk
cp /tmp/bb725-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
