#!/bin/bash
# v726: 只做一件（wei 2026-11-29 晚拍板）：把 v724 测
# 试期摘掉的 AI 通道回退兜底加回去。NotificationService
# .aiChatOnce 恢复 v626 原行为——通道=系统 AI 时借道失
# 败且填过 Key，打 "Light ai aicy fallback to byok"
# 落穿下方 HTTP 直连；没填 Key 才干净失败。设置页
# Aicy 状态框文案同步改回「分析时会自动回退自带 Key
# 通道（填过的话）」。追加：AI 卡自带 Key 区加「测试
# 连接」按钮——拿当前填的地址+Key+摘要模型发最小 chat
# 请求（ping、max_tokens 16）验连通，成功报耗时+回复
# 首段、失败报状态码/异常，不落盘不改设置，日志记
# API test ok/fail。其余一律不动：v725 删档位状态、
# 快速开关两行、v723 OrigSound / 保留原通知同源读 /
# 目录导出全部保持。累积 v564-v725 内容。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v726-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb726-classes /tmp/bb726-dex && mkdir -p /tmp/bb726-classes /tmp/bb726-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb726-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb726-classes && $JDK/bin/jar --create --file /tmp/bb726-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb726-dex /tmp/bb726-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb726-apktool && cp -r $APKTOOL_DIR /tmp/bb726-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 726/' /tmp/bb726-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb726-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb726-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb726-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb726-base.apk")
zo = zipfile.ZipFile("/tmp/bb726-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb726-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb726-unsigned.apk /tmp/bb726-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb726-signed.apk /tmp/bb726-aligned.apk
$BT/apksigner verify --verbose /tmp/bb726-signed.apk
cp /tmp/bb726-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
