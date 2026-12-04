#!/bin/bash
# v985 / 2.5.6（只出测试包、不上线）：基线=v984 工作树。
# 本版唯一改动（审计定案 + wei 确认现象=边缘药丸不
# 消失）：面板已开着（lightPanelAdded）时新到的通
# 知，lightCollect / lightCollectMusicOff 原照常闪
# 药丸——药丸在面板背后空闪，关面板后余闪，「气泡
# 显示=一直显示」档下 lightPillLoopData 记名后无限
# 续闪、只有下次开面板才停。修法=源头守卫：两处闪
# 分发点加 lightPanelAdded && !lightPanelRecallMode
# 守卫，命中时跳过闪药丸三路（flashLightPill /
# flashLightMsgRemind / offerLightMergedPill——后者
# 只经前两路进入），只入栈 + rebuildLightPanelRows
# 刷行 + refreshLightDot 角标，其余逻辑（流水、信
# 息卡、AI 打标）一字不动；回看模式保持原样照闪。
# ---- 以下沿革见 build984.sh 脚本头 ----
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v985-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb985-classes /tmp/bb985-dex /tmp/bb985-stubs /tmp/bb985-driver-classes /tmp/bb985-driver-dex && mkdir -p /tmp/bb985-classes /tmp/bb985-dex /tmp/bb985-stubs /tmp/bb985-driver-classes /tmp/bb985-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb985-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb985-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb985-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb985-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb985-driver-classes && $JDK/bin/jar --create --file /tmp/bb985-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb985-driver-dex /tmp/bb985-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb985-classes && $JDK/bin/jar --create --file /tmp/bb985-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb985-dex /tmp/bb985-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb985-apktool && cp -r $APKTOOL_DIR /tmp/bb985-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 985/' /tmp/bb985-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb985-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb985-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb985-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb985-base.apk")
zo = zipfile.ZipFile("/tmp/bb985-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb985-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb985-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb985-unsigned.apk /tmp/bb985-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb985-signed.apk /tmp/bb985-aligned.apk
$BT/apksigner verify --verbose /tmp/bb985-signed.apk
cp /tmp/bb985-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
