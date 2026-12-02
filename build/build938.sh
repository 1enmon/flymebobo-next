#!/bin/bash
# v938 / 2.5.6（只出测试包、不上线）：基线=
# v937 工作树。派活分诊加速（wei：「分诊能不
# 能快一点」）：v930 起分诊每次都走
# aiChatOnce 模型往返（借道/Key），秒级延
# 迟。只动 NotificationService 分诊链 +
# DispatchActivity 一行等待文案：
# ① 顺序翻转——handleDispatchClassify 先跑
# 本地分类器 localClassifyDispatch，有把握
# 直接回结果、不碰模型；没把握才走原模型路
# 径（DISPATCH_CLASSIFY_PROMPT 一字不动）。
# ② 本地分类器三层：应用内动词表（原派活页
# 兜底 uiVerbs 保留并扩充）；工具领地表（按
# TOOL-CATALOG 已提取的 48 个 Aicy 工具的
# 名字/描述/参数词收强触发词）；机器人领地
# 信号（应用名+应用内动词→ui）。置信口径：
# 强命中才本地直出，弱信号/双命中冲突/带应
# 用名还有别的动作一律下沉模型，宁慢勿错。
# ③ 走了哪条看得见：reason 前缀 [本地] /
# [模型]，NS 日志 Dispatch classify
# via=local|model ms=N。用户确认/改派、
# agentDispatch 开关、队列、两腿派发不动；
# App 侧本地兜底（NS 回 ok=false 时）保留
# 原样。不 commit/push。
set -e
export JDK=$HOME/workspace/tools/android-build/jdk
export BT=$HOME/workspace/tools/android-build/sdk/build-tools/34.0.0
export PATH=$JDK/bin:$BT:$PATH
SRC=$HOME/workspace/flymebobo-next/src
APKTOOL_DIR=$HOME/workspace/flymebobo-next/build/apktool
OUT=$HOME/workspace/flymebobo-2.5.6-v938-test.apk
KOTLIN_STDLIB=$HOME/workspace/tools/android-build/sdk/cmdline-tools/latest/lib/external/org/jetbrains/kotlin/kotlin-stdlib/1.9.0/kotlin-stdlib-1.9.0.jar

# 1. Compile (javac must use -source 17 -target 17; JDK 21 default is
# class version 65 which d8 cannot eat).
# v816: InputChannel/InputEventReceiver 是 @hide 类、不在 android.jar
# 里——src-stubs 下有同名编译期桩，单独编译后只进 -cp 对符号，绝不
# 打包（主编译的源文件列表里没有它们，产物目录里也不会有）。
rm -rf /tmp/bb938-classes /tmp/bb938-dex /tmp/bb938-stubs /tmp/bb938-driver-classes /tmp/bb938-driver-dex && mkdir -p /tmp/bb938-classes /tmp/bb938-dex /tmp/bb938-stubs /tmp/bb938-driver-classes /tmp/bb938-driver-dex
$JDK/bin/javac -nowarn -encoding UTF-8 -d /tmp/bb938-stubs \
  -cp "$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar" \
  $HOME/workspace/flymebobo-next/src-stubs/android/view/*.java
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "/tmp/bb938-stubs:$HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar:$HOME/workspace/tools/android-build/libxposed-api.jar" \
  -d /tmp/bb938-classes $SRC/com/chenan/flymebobo/*.java

# 1b. StreamDriver（借识图收流驱动）：照探针
# driver-src 做法——单独编译+单独 dex，运行期
# 以 dex 字节定义进 Aicy 宿主 classloader（其
# 父加载器解析宿主的 kotlin 运行时）。kotlin-
# stdlib 只作编译期符号，不打包。
$JDK/bin/javac -nowarn -encoding UTF-8 -source 17 -target 17 \
  -cp "$KOTLIN_STDLIB" \
  -d /tmp/bb938-driver-classes \
  $HOME/workspace/flymebobo-next/driver-src/com/kai/probe/driver/StreamDriver.java
cd /tmp/bb938-driver-classes && $JDK/bin/jar --create --file /tmp/bb938-driver.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --output /tmp/bb938-driver-dex /tmp/bb938-driver.jar

# 2. Dex (must use r8 8.5.35 D8; build-tools r34's own d8 8.2.2 NPEs on
# anonymous classes in field initializers).
cd /tmp/bb938-classes && $JDK/bin/jar --create --file /tmp/bb938-classes.jar .
$JDK/bin/java -cp $HOME/workspace/tools/android-build/r8.jar com.android.tools.r8.D8 --min-api 26 \
  --lib $HOME/workspace/tools/android-build/sdk/platforms/android-34/android.jar \
  --output /tmp/bb938-dex /tmp/bb938-classes.jar

# 2b. Temp apktool copy: bump versionName to 2.4.5 (versionCode stays
# 538) in the COPY only; the repo apktool.yml keeps 2.4.4.
rm -rf /tmp/bb938-apktool && cp -r $APKTOOL_DIR /tmp/bb938-apktool
sed -i -e 's/versionName: 2.4.4/versionName: 2.5.6/' -e 's/versionCode: 538/versionCode: 938/' /tmp/bb938-apktool/apktool.yml
grep -E "versionCode|versionName" /tmp/bb938-apktool/apktool.yml
APKTOOL_DIR=/tmp/bb938-apktool

# 3. Resources (apktool must use --use-aapt2, else it falls back to the
# system aapt1 and dies with "First type is not attr!").
$JDK/bin/java -jar $HOME/workspace/tools/apktool.jar b --use-aapt2 $APKTOOL_DIR -o /tmp/bb938-base.apk

# 4. Assemble: replace dex + add META-INF/xposed from project files.
# (zipfile append mode never replaces a same-name entry, so the whole
# zip must be rebuilt — otherwise the APK ends up with two classes.dex.)
python3 - <<'EOF'
import zipfile, os
zb = zipfile.ZipFile("/tmp/bb938-base.apk")
zo = zipfile.ZipFile("/tmp/bb938-unsigned.apk", "w", zipfile.ZIP_DEFLATED)
for item in zb.infolist():
    if item.filename != "classes.dex":
        zo.writestr(item, zb.read(item.filename))
zo.write("/tmp/bb938-dex/classes.dex", "classes.dex")
zo.write("/tmp/bb938-driver-dex/classes.dex", "assets/stream_driver.bin")
xposed_dir = os.path.expanduser("~/workspace/flymebobo-next/build/apktool/original/META-INF/xposed")
for name in ["module.prop", "scope.list", "java_init.list"]:
    zo.write(os.path.join(xposed_dir, name), "META-INF/xposed/" + name)
zo.close()
EOF

# 5. Align + sign (debug keystore, password android) + verify.
$BT/zipalign -f 4 /tmp/bb938-unsigned.apk /tmp/bb938-aligned.apk
$BT/apksigner sign --ks $HOME/workspace/tools/android-build/debug.keystore \
  --ks-pass pass:android --key-pass pass:android \
  --out /tmp/bb938-signed.apk /tmp/bb938-aligned.apk
$BT/apksigner verify --verbose /tmp/bb938-signed.apk
cp /tmp/bb938-signed.apk "$OUT"
echo "DONE: $OUT"
$BT/aapt2 dump badging "$OUT" | grep -E "package:|application-label"
