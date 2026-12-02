#!/bin/bash
# v943 / 2.5.6（只出测试包、不上线）：基线=
# v942 工作树（两腿模型补缺）。本版按 wei 真
# 机拍板改「两边都过一下 AI」：①本地腿工具
# 确定改模型主路——分诊判 ai 且 nomatch 形态
# 先走模型翻译（dispatchModelTranslate）定工
# 具/参数、标 [模型]，本地模板降为末路兜底
# （模型两腿全败或 AI 关时才用，标 [本地]
# （本地兜底），回复带 toolFallback）；纯聊
# 天仍回落剪贴板。②顺手修本地兜底方向 bug：
# matchVolume「太大」单独出现→down、「太小」
# →up，抱怨优先于泛方向词（真机「声音太大
# 了」被误读成调高）；implicitAdjustMatch 同
# 口径；matchBrightness 核对无误（太高→down
# 已有）。③UI 腿必过 AI 组装：应用定下来后
# （指令带/模型选/待选点选都算）派发前一律
# 走 DISPATCH_FINALIZE 组装最终任务文本，
# 成功行上注明「任务已经 AI 组装」；组装失
# 败/超时/中断才用原始指令直派并注明未组
# 装。分诊本身不动（本地规则先判+借道-only
# 模型段兜底）。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v943-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb943-classes /tmp/bb943-dex /tmp/bb943-stubs /tmp/bb943-driver-classes /tmp/bb943-driver-dex && mkdir -p /tmp/bb943-classes /tmp/bb943-dex /tmp/bb943-stubs /tmp/bb943-driver-classes /tmp/bb943-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb943-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb943-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb943-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb943-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb943-driver-classes && $JDK/bin/jar --create --file /tmp/bb943-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb943-driver-dex /tmp/bb943-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb943-classes && $JDK/bin/jar --create --file /tmp/bb943-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb943-dex /tmp/bb943-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb943-apktool && cp -r $APKTOOL_DIR /tmp/bb943-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 943/' /tmp/bb943-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb943-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb943-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb943-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb943-base.apk")
zo = zipfile.ZipFile("/tmp/bb943-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb943-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb943-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb943-unsigned.apk /tmp/bb943-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb943-signed.apk /tmp/bb943-aligned.apk
$BT/apksigner verify --verbose /tmp/bb943-signed.apk
cp /tmp/bb943-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
