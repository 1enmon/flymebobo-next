#!/bin/bash
# v979-selfuse / 2.5.6（wei 自用测试包、不上线）：与正式
# v979 同一棵树、同一 versionCode 979（含 v978 天气地名
# 行单行跑马灯 + v979 天气列定界修时钟折行，见
# build979.sh 脚本头），差别只有两处
# 自用预置（构建时对源码副本打 patch，主树不带）：
# ① v961 自用 99h（基线工作树本就含，见 build979.sh
#    脚本头；正式提交/发版前须按 qqfree-99h-selfuse.patch
#    剥离）。
# ② 彩云天气内置（build/caiyun-selfuse.patch）：天气接口
#    出厂默认预置为「自定义」、自定义地址内置 wei 本人的
#    彩云地址（含他的 Token，只准进本自用包；正式包
#    build979.sh 不打此 patch、默认恒为 Open-Meteo 免费
#    无 Key）。用户在设置里改了地址/接口仍以用户值为准，
#    内置值只是出厂默认。
# ⚠ 本脚本产物只给 wei 本人，绝不进正式 Release；正式
# 发版前 99h 与彩云内置都要剥离。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v979-selfuse-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 自用包专用：把主树源码复制到临时目录再打彩云 patch
# （主树源码与正式包永不带真值；patch 只改 MorningReceiver
# 的两个出厂默认常量 WX_SRC_BUILTIN/WX_URL_BUILTIN）。
rm -rf /tmp/bb979s-src && cp -r $SRC /tmp/bb979s-src
patch -p1 -d /tmp/bb979s-src < $HOME/workspace/flymebobo-next/build/caiyun-selfuse.patch
SRC=/tmp/bb979s-src

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb979s-classes /tmp/bb979s-dex /tmp/bb979s-stubs /tmp/bb979s-driver-classes /tmp/bb979s-driver-dex && mkdir -p /tmp/bb979s-classes /tmp/bb979s-dex /tmp/bb979s-stubs /tmp/bb979s-driver-classes /tmp/bb979s-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb979s-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb979s-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb979s-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb979s-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb979s-driver-classes && $JDK/bin/jar --create --file /tmp/bb979s-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb979s-driver-dex /tmp/bb979s-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb979s-classes && $JDK/bin/jar --create --file /tmp/bb979s-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb979s-dex /tmp/bb979s-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb979s-apktool && cp -r $APKTOOL_DIR /tmp/bb979s-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 979/' /tmp/bb979s-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb979s-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb979s-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb979s-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb979s-base.apk")
zo = zipfile.ZipFile("/tmp/bb979s-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb979s-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb979s-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb979s-unsigned.apk /tmp/bb979s-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb979s-signed.apk /tmp/bb979s-aligned.apk
$BT/apksigner verify --verbose /tmp/bb979s-signed.apk
cp /tmp/bb979s-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
