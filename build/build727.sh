#!/bin/bash
# v727: 两件（wei 2026-11-29 晚）：① 系统 AI 侧加
# 「测试连接」按钮（与 v726 自带 Key 侧对称）——先
# PING 借道（3.5s），通了再走现有 ACTION_AICY_ASK
# 协议发最小真实请求（user=ping、快速模式、ask 上
# 限 30s），成功 Toast 报耗时+回复首段，失败报原因
# （借道未响应/Aicy 未就绪/借道错误原文），日志记
# Aicy test ok/fail；按钮不随通道显隐、不落盘不改
# 设置，等待期间置灰防连点。② Aicy 状态框说明行
# 文案定稿（wei 亲定）：整句换为「借用 Aicy 遗留
# 免费通道，不涉及收费项目。」（原「免费档」说法
# 不准——借道不分档、走遗留免费线），其下再加一
# 行风险提示小字「本通道为借用通道，分析结果可能
# 不准确，仅供参考。」。
# 其余一律不动：v726 兜底已恢复、v725 删档位状态、
# 快速开关两行、BYOK 测试连接全部保持。
# 累积 v564-v726 内容。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v727-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb727-classes /tmp/bb727-dex && mkdir -p /tmp/bb727-classes /tmp/bb727-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb727-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb727-classes && $JDK/bin/jar --create --file /tmp/bb727-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb727-dex /tmp/bb727-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb727-apktool && cp -r $APKTOOL_DIR /tmp/bb727-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 727/' /tmp/bb727-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb727-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb727-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb727-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb727-base.apk")
zo = zipfile.ZipFile("/tmp/bb727-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb727-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb727-unsigned.apk /tmp/bb727-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb727-signed.apk /tmp/bb727-aligned.apk
$BT/apksigner verify --verbose /tmp/bb727-signed.apk
cp /tmp/bb727-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
