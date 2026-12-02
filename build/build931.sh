#!/bin/bash
# v931 / 2.5.6（只出测试包、不上线）：基线=
# v930 工作树。修真机实锤 bug——NS 侧日志里每
# 条 AgentSwap cfg push 都是 enabled=false
# （mode 与 keyLen=51 都对）：pushAgentSwap-
# Config() 用 NS 进程自己的 prefs 读 agentSwap
# 读到旧缓存 false，Aicy 侧整包以 enabled 为
# 准把换供血关掉，Key 模式从没分叉。修法：
# agentSwap/agentSwapMode 改走 SettingsStore
# 镜像文件优先（fileFeature/fileFeature-
# String，与 FeatureFlags 同口径）、镜像没有
# 再退 prefs；key/base/model 读法不动。顺带
# ensureAgentSwapPusher 接收器加收 ACTION_
# AICY_LOG，SwapLog 的 msg 原样落 NS 侧
# FileLog（SWAP2 行此前无处可查）。分叉/清洗/
# 翻转本体一字未动。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v931-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb931-classes /tmp/bb931-dex /tmp/bb931-stubs /tmp/bb931-driver-classes /tmp/bb931-driver-dex && mkdir -p /tmp/bb931-classes /tmp/bb931-dex /tmp/bb931-stubs /tmp/bb931-driver-classes /tmp/bb931-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb931-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb931-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb931-classes $SRC/com/chenan/flymebobo/*.java

# 1b. StreamDriver（借识图收流驱动）：照探针
# driver-src 做法——单独编译+单独 dex，运行期
# 以 dex 字节定义进 Aicy 宿主 classloader（其
# 父加载器解析宿主的 kotlin 运行时）。kotlin-
# stdlib 只作编译期符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb931-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java
cd /tmp/bb931-driver-classes && $JDK/bin/jar --create --file /tmp/bb931-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb931-driver-dex /tmp/bb931-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb931-classes && $JDK/bin/jar --create --file /tmp/bb931-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb931-dex /tmp/bb931-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb931-apktool && cp -r $APKTOOL_DIR /tmp/bb931-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 931/' /tmp/bb931-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb931-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb931-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb931-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb931-base.apk")
zo = zipfile.ZipFile("/tmp/bb931-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb931-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb931-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb931-unsigned.apk /tmp/bb931-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb931-signed.apk /tmp/bb931-aligned.apk
$BT/apksigner verify --verbose /tmp/bb931-signed.apk
cp /tmp/bb931-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
