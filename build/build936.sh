#!/bin/bash
# v936 / 2.5.6（只出测试包、不上线）：基线=
# v935 工作树。wei 追问：天气地名要能具体到
# 哪个区。只动 MorningReceiver 的反查地名环
# 节（geocodeLabel）：系统 Geocoder 若没给出
# 区县级（subLocality 空、或与 locality 相
# 同），再走 OpenStreetMap Nominatim 免费反
# 查（reverse?format=jsonv2&zoom=14&
# addressdetails=1&accept-language=zh-CN，正
# 常 UA、超时 8s），从 address 取 county/
# district/suburb/town 第一个非空的作区名，
# 拼「市+区」显示（如 重庆市渝北区）；只给到
# 市就用市名；Nominatim 也拿不到维持 v935 显
# 示（当前位置/市名）。坐标缓存口径不变（约
# 百米内不重复反查），日志行注明地名来源
# （Morning geocode src=geocoder/nominatim）。
# 取数/坐标/兜底全不动。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v936-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb936-classes /tmp/bb936-dex /tmp/bb936-stubs /tmp/bb936-driver-classes /tmp/bb936-driver-dex && mkdir -p /tmp/bb936-classes /tmp/bb936-dex /tmp/bb936-stubs /tmp/bb936-driver-classes /tmp/bb936-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb936-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb936-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb936-classes $SRC/com/chenan/flymebobo/*.java

# 1b. StreamDriver（借识图收流驱动）：照探针
# driver-src 做法——单独编译+单独 dex，运行期
# 以 dex 字节定义进 Aicy 宿主 classloader（其
# 父加载器解析宿主的 kotlin 运行时）。kotlin-
# stdlib 只作编译期符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb936-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java
cd /tmp/bb936-driver-classes && $JDK/bin/jar --create --file /tmp/bb936-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb936-driver-dex /tmp/bb936-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb936-classes && $JDK/bin/jar --create --file /tmp/bb936-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb936-dex /tmp/bb936-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb936-apktool && cp -r $APKTOOL_DIR /tmp/bb936-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 936/' /tmp/bb936-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb936-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb936-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb936-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb936-base.apk")
zo = zipfile.ZipFile("/tmp/bb936-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb936-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb936-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb936-unsigned.apk /tmp/bb936-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb936-signed.apk /tmp/bb936-aligned.apk
$BT/apksigner verify --verbose /tmp/bb936-signed.apk
cp /tmp/bb936-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
