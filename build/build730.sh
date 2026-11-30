#!/bin/bash
# v730: 只修 AiBar 塞钮，换缝。v729 真机实
# 证现行打法已死：本版 libxposed 的 Chain
# Args 只读，getArgs().set() 替换入参抛
# UnsupportedOperationException；且 u(List)
# 被调时入参常为空表，「分词」模板在入参里
# 找不到（日志固定 no-template 与 readonly
# 两类跳过交替，fail-open 保住了页面不崩）。
# 反编译定缝（AiBarActivity/X0/T0/Y0 逐类
# 核对）：u() 不保存入参，它把组装好的建议
# 集逐个包成 T0 后 clear+addAll 进 Activity
# 字段 f（X0）的字段 a——Compose
# SnapshotStateList<T0>，即建议行 UI 的活
# 数据源；「分词」由上游经 Y0 的 LiveData b
# 异步送入，u() 自己只造「问AI助手」。
# v730 改 after-hook：先原样 proceed，再往
# X0.a 里 insert 克隆钮（模板从 X0.a 现找
# 「分词」，全字段照抄只改 id/文案/图标，插
# 在模板后一位；按 id 去重；下一次 u() 重
# 建后自动再补）。日志锚点换 inject via
# field-append ok/skip。OCR（B 主 A 辅）与
# 其余功能原样不动。累积 v564-v729 内容。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v730-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb730-classes /tmp/bb730-dex && mkdir -p /tmp/bb730-classes /tmp/bb730-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb730-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb730-classes && $JDK/bin/jar --create --file /tmp/bb730-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb730-dex /tmp/bb730-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb730-apktool && cp -r $APKTOOL_DIR /tmp/bb730-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 730/' /tmp/bb730-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb730-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb730-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb730-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb730-base.apk")
zo = zipfile.ZipFile("/tmp/bb730-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb730-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb730-unsigned.apk /tmp/bb730-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb730-signed.apk /tmp/bb730-aligned.apk
$BT/apksigner verify --verbose /tmp/bb730-signed.apk
cp /tmp/bb730-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
