#!/bin/bash
# v942 / 2.5.6（只出测试包、不上线）：基线=
# v942 工作树（派活去确认、自动执行）。本版
# 给两条腿补「确定性路走不通交大模型补缺」：
# ①本地匹配补隐含调节模板（抱怨式指令：亮度
# 太高/太亮/刺眼→down、太低/太暗→up；音量太
# 大声/太吵→down、太小声/听不见→up；目录
# up/down 一档动作组装，排显式模板后、打分
# 兜底前）；②AI 腿本地对不上（nomatch 形态）
# 升级模型翻译（指令+紧凑目录→{tool,args}）；
# ③UI 腿认不出应用时模型从已装名单选应用。
# ④模型不独断：唯一候选自动执行、任务行标
# [模型]；多候选停「待选」、候选可点，用户
# 点选后回喂模型腿组装最终调用（工具补参/
# 应用组任务文本），不本地硬拼。补缺通道：
# 借道 15 秒不通走付费 Key（dispatchModel
# Ask 专段口径；分诊模型段 borrow-only 不
# 变）。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v942-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb942-classes /tmp/bb942-dex /tmp/bb942-stubs /tmp/bb942-driver-classes /tmp/bb942-driver-dex && mkdir -p /tmp/bb942-classes /tmp/bb942-dex /tmp/bb942-stubs /tmp/bb942-driver-classes /tmp/bb942-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb942-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb942-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb942-classes $SRC/com/chenan/flymebobo/*.java

# 1b. 驱动类（借识图收流 StreamDriver + v939
# 工具直调 CallDriver）：照探针 driver-src 做
# 法——单独编译+单独 dex 打成一个
# stream_driver.bin，运行期以 dex 字节定义进
# Aicy 宿主 classloader（其父加载器解析宿主的
# kotlin 运行时）。kotlin-stdlib 只作编译期
# 符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb942-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/CallDriver.java
cd /tmp/bb942-driver-classes && $JDK/bin/jar --create --file /tmp/bb942-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb942-driver-dex /tmp/bb942-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb942-classes && $JDK/bin/jar --create --file /tmp/bb942-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb942-dex /tmp/bb942-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb942-apktool && cp -r $APKTOOL_DIR /tmp/bb942-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 942/' /tmp/bb942-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb942-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb942-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb942-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb942-base.apk")
zo = zipfile.ZipFile("/tmp/bb942-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb942-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb942-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb942-unsigned.apk /tmp/bb942-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb942-signed.apk /tmp/bb942-aligned.apk
$BT/apksigner verify --verbose /tmp/bb942-signed.apk
cp /tmp/bb942-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
