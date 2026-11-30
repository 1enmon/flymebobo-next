#!/bin/bash
# v731: 只补 AiBar 塞钮的最后一寸——T0 的
# 构造方式。v730 真机实证：after-hook 字段
# 追加缝已通、模板也找到，每次固定失败在
# NoSuchMethodException: T0.<init> []（代
# 码用了无参构造而它没有）。dex 逐指令核
# 对（aicy classes4.dex，AiBarActivity.u
# 的造 T0 处）：T0 在发布 dex 里没有任何
# 构造器——R8 把只做 super()+写字段 a 的
# 构造器剥掉并内联进调用点，宿主自己造
# T0 就是 new-instance + Object.<init> +
# iput 字段 a。v731 的 buildT0 三路依次
# 试：(J0) 构造器 -> 无参构造器 ->
# Unsafe.allocateInstance 分配实例再写字
# 段 a（与宿主字节码等价）。field-append
# 缝、克隆分词模板、插模板后一位、id 去
# 重、fail-open、点击钩子、OCR（B 主 A
# 辅）全部保持 v730 口径。累积 v564-v730。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.2-v731-test.apk

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
rm -rf /tmp/bb731-classes /tmp/bb731-dex && mkdir -p /tmp/bb731-classes /tmp/bb731-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb731-classes $SRC/com/chenan/flymebobo/*.java

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb731-classes && $JDK/bin/jar --create --file /tmp/bb731-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb731-dex /tmp/bb731-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb731-apktool && cp -r $APKTOOL_DIR /tmp/bb731-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.2/' -e 's/versionCode: 538/versionCode: 731/' /tmp/bb731-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb731-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb731-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb731-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb731-base.apk")
zo = zipfile.ZipFile("/tmp/bb731-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb731-dex/classes.dex", "classes.dex")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb731-unsigned.apk /tmp/bb731-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb731-signed.apk /tmp/bb731-aligned.apk
$BT/apksigner verify --verbose /tmp/bb731-signed.apk
cp /tmp/bb731-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
