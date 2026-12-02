#!/bin/bash
# v937 / 2.5.6（只出测试包、不上线）：基线=
# v936 工作树。修 v936 真机「还是只显示地级
# 市」：主因=v935 把只有市名的旧地名按坐标
# 缓存进了 morning prefs，v936 在同一位置直
# 接命中缓存、Nominatim 根本没跑（源本身没
# 问题：wei 坐标实测 Nominatim 返回 district=
# 两江新区、state=重庆市）。只动
# MorningReceiver 地名环节两点：① 地名缓存
# 加版本标记 geoLabelVer=937（LABEL_VER），
# 读缓存版本不符就作废、重走反查链，查到后
# 按新版本落缓存，之后同坐标照旧吃缓存；
# ② Nominatim 拼名校准：市级优先用 state、
# district 作区级，拼「重庆市两江新区」；
# city 字段与 district 同名（如都为两江新
# 区）时不拼重复名、用 state+district。
# Geocoder 路口径不变。不 commit/push。
# 取数/坐标/兜底全不动。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v937-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb937-classes /tmp/bb937-dex /tmp/bb937-stubs /tmp/bb937-driver-classes /tmp/bb937-driver-dex && mkdir -p /tmp/bb937-classes /tmp/bb937-dex /tmp/bb937-stubs /tmp/bb937-driver-classes /tmp/bb937-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb937-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb937-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb937-classes $SRC/com/chenan/flymebobo/*.java

# 1b. StreamDriver（借识图收流驱动）：照探针
# driver-src 做法——单独编译+单独 dex，运行期
# 以 dex 字节定义进 Aicy 宿主 classloader（其
# 父加载器解析宿主的 kotlin 运行时）。kotlin-
# stdlib 只作编译期符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb937-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java
cd /tmp/bb937-driver-classes && $JDK/bin/jar --create --file /tmp/bb937-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb937-driver-dex /tmp/bb937-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb937-classes && $JDK/bin/jar --create --file /tmp/bb937-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb937-dex /tmp/bb937-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb937-apktool && cp -r $APKTOOL_DIR /tmp/bb937-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 937/' /tmp/bb937-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb937-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb937-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb937-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb937-base.apk")
zo = zipfile.ZipFile("/tmp/bb937-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb937-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb937-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb937-unsigned.apk /tmp/bb937-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb937-signed.apk /tmp/bb937-aligned.apk
$BT/apksigner verify --verbose /tmp/bb937-signed.apk
cp /tmp/bb937-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
