#!/bin/bash
# v935 / 2.5.6（只出测试包、不上线）：基线=
# v934 工作树。wei 新定：早报天气位置改自动
# 定位（原 v631 口径是设置里填城市、不开定位，
# 他嫌按城市太大）——城市留作兜底。
# MorningReceiver：新增 locMode（flymebobo_
# morning，auto/city，默认 auto）。weatherTarget
# 统一解析取数目标：auto 时先取粗定位（数小时
# 内 last-known 优先，否则单次请求约 10s 超
# 时），经纬度照旧调 Open-Meteo；显示地名用系
# 统 Geocoder 反查 locality+subLocality（区县
# 级、按坐标缓存），反查不到显示「当前位置」。
# 定位失败/无权限/超时静默退设置城市并打日志
# （Morning weather src=auto/city place=…）；
# auto 拉数失败再退城市重试一次。fetchWeather
# 拆 cityLatLon + fetchByLatLon，fetchWeatherNow
# 与早报同路；lastPlace 落 morning prefs，NS
# 今日卡实时天气标注改用 placeOf 同口径。
# MainActivity：「早报时间与城市」展开区加
# 「天气位置」分段（自动定位/手动城市，默认自
# 动），导航行右侧值 auto 时显示「自动定位」；
# 切到自动或开早报（auto 模式）且缺定位权限
# 时借 v916 通道（maybeRequestLocation
# Permission，9163）申请一次，拒了走城市兜底。
# 早报卡其余行为一字未动。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v935-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb935-classes /tmp/bb935-dex /tmp/bb935-stubs /tmp/bb935-driver-classes /tmp/bb935-driver-dex && mkdir -p /tmp/bb935-classes /tmp/bb935-dex /tmp/bb935-stubs /tmp/bb935-driver-classes /tmp/bb935-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb935-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb935-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb935-classes $SRC/com/chenan/flymebobo/*.java

# 1b. StreamDriver（借识图收流驱动）：照探针
# driver-src 做法——单独编译+单独 dex，运行期
# 以 dex 字节定义进 Aicy 宿主 classloader（其
# 父加载器解析宿主的 kotlin 运行时）。kotlin-
# stdlib 只作编译期符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb935-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java
cd /tmp/bb935-driver-classes && $JDK/bin/jar --create --file /tmp/bb935-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb935-driver-dex /tmp/bb935-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb935-classes && $JDK/bin/jar --create --file /tmp/bb935-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb935-dex /tmp/bb935-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb935-apktool && cp -r $APKTOOL_DIR /tmp/bb935-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 935/' /tmp/bb935-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb935-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb935-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb935-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb935-base.apk")
zo = zipfile.ZipFile("/tmp/bb935-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb935-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb935-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb935-unsigned.apk /tmp/bb935-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb935-signed.apk /tmp/bb935-aligned.apk
$BT/apksigner verify --verbose /tmp/bb935-signed.apk
cp /tmp/bb935-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
