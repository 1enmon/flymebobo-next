#!/bin/bash
# v987 / 2.5.6（只出测试包、不上线）：基线=v986
# （下载链重设计 P1 已交付）。本版主体 = 下载链重
# 设计 P2（状态层）：新建 DownloadTracker（NS 内按
# key 一下载一格：帧签名去重、300ms 合并广播、完
# 成帧即时发、速度按 key 计算、v957 翻卡两规则搬
# 入、条目带入场时间护栏）；删 250ms 全量重扫
# tick（refreshDownloadProgress/startDownloadTick
# 整簇），改 5 秒只扫自家表的安全扫（源消失以
# onNotificationRemoved 主导）；NS 单槽状态
# （downloadKey/downloadPkg/last* 一组）整体迁入
# Tracker；P1 保留的旧判定/解析函数簇在 NS 与
# hook 两侧本期删净（瘦身兑现）。广播协议
# （ACTION_DOWNLOAD / ACTION_DOWNLOAD_REMOVE +
# 原 payload）不变，SystemUI 侧零改动。不做
# P3–P5（双路收口/韧性/规则线上层）。
# ---- 以下沿革见 build986.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v987-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb987-classes /tmp/bb987-dex /tmp/bb987-stubs /tmp/bb987-driver-classes /tmp/bb987-driver-dex && mkdir -p /tmp/bb987-classes /tmp/bb987-dex /tmp/bb987-stubs /tmp/bb987-driver-classes /tmp/bb987-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb987-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb987-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb987-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb987-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb987-driver-classes && $JDK/bin/jar --create --file /tmp/bb987-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb987-driver-dex /tmp/bb987-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb987-classes && $JDK/bin/jar --create --file /tmp/bb987-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb987-dex /tmp/bb987-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb987-apktool && cp -r $APKTOOL_DIR /tmp/bb987-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 987/' /tmp/bb987-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb987-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb987-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb987-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb987-base.apk")
zo = zipfile.ZipFile("/tmp/bb987-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb987-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb987-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb987-unsigned.apk /tmp/bb987-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb987-signed.apk /tmp/bb987-aligned.apk
$BT/apksigner verify --verbose /tmp/bb987-signed.apk
cp /tmp/bb987-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
