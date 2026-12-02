#!/bin/bash
# v971 / 2.5.6（只出测试包、不上线）：基线=v970 工作树
# （含 v960 供血灯 + v961 自用 99h + v962 识图结构定位
# + v963 审计修复 + v964 识图失败便签 + v965 类路线 +
# v966 克隆供体换芯 + v967 RobotTool 形状解析 U +
# v968 识字取字多腿 + v969 流转/呼吸周期/歌词渐变 +
# v970 歌词流光边框/呼吸灯变色，全部原样保留）。
# ⚠ 本包仍含 v961 自用 99h（QQFreeMode TARGET 99h /
# MAX_ATTEMPTS 350 只进 wei 自用线，正式提交/发版前须按
# build/qqfree-99h-selfuse.patch 剥离）。
# 本版只修一件事：今日卡常驻天气整晚拉不到（12-03
# 00:40 起每场次 auto unavailable + Today weather
# fetch fail、零成功；最后成功是 12-02 凌晨手动城市
# 模式）。断案结论：旧链异常全吞、零现场（fetchByLatLon
# catch 后只回 null、get() 不查 HTTP 状态）；自动腿四
# 种失败（无权限/无 LM/last-known 过期/单次定位超时）
# 全压成一个 null；城市兜底对重庆是写死坐标、失败点
# 在 forecast 这一次 HTTP 本身，而旧 fetchWeatherNow
# 的重试分支要求 src==auto、auto 不可用时目标早被换
# 成 city，重试永远轮不到——全链实际只有一发；且从
# 来没有「上次成功坐标」缓存（weather_live.txt 只存
# 城市名+天气值+时间戳、无坐标）。
# 改动（只动 MorningReceiver 天气链 + NS 失败行）：
# ① 失败日志打全：auto 腿逐项自报原因（Weather auto
# leg fail: …）、geocode 腿自报成败（Weather geocode
# ok/fail city=… : 异常类名+message）、forecast 腿自
# 报坐标与原因（Weather forecast ok/fail lat=… lon=…
# : …）；get() 显式查 HTTP 状态码并带码抛错、超时
# 8s→10s/10s；NS「Today weather fetch fail」与早报
# 「Morning fetch fail」都拼 lastWeatherError 后缀。
# ② 新增 fetchWeatherChain 逐腿兜底（早报 fire 与
# 今日卡 fetchWeatherNow 共用，同坐标去重不重复请
# 求）：腿1 现行目标（auto 优先、不可用退城市，原口
# 径不变）→ 腿2 上次成功坐标直拉（取数成功时把坐标
# +地名落 prefs lastLat/lastLon/lastGoodPlace）→ 腿3
# 设置城市目标（cityLatLon 本地缓存/内置优先、未命
# 中才 geocode）→ 腿4 缓存城市名（lastPlace /
# weather_live 首字段）的已知坐标纯本地直拉。失败
# 节流不变（SystemUI 侧 60s 请求节流 + 30 分钟缓存
# 原样），源仍 Open-Meteo、自动定位默认+城市兜底口
# 径不变。driver-dex 清单未变。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v971-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb971-classes /tmp/bb971-dex /tmp/bb971-stubs /tmp/bb971-driver-classes /tmp/bb971-driver-dex && mkdir -p /tmp/bb971-classes /tmp/bb971-dex /tmp/bb971-stubs /tmp/bb971-driver-classes /tmp/bb971-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb971-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb971-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb971-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb971-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb971-driver-classes && $JDK/bin/jar --create --file /tmp/bb971-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb971-driver-dex /tmp/bb971-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb971-classes && $JDK/bin/jar --create --file /tmp/bb971-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb971-dex /tmp/bb971-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb971-apktool && cp -r $APKTOOL_DIR /tmp/bb971-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 971/' /tmp/bb971-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb971-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb971-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb971-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb971-base.apk")
zo = zipfile.ZipFile("/tmp/bb971-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb971-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb971-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb971-unsigned.apk /tmp/bb971-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb971-signed.apk /tmp/bb971-aligned.apk
$BT/apksigner verify --verbose /tmp/bb971-signed.apk
cp /tmp/bb971-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
